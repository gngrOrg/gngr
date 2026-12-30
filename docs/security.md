# Security: Local-Access Isolation

This document describes the defense-in-depth architecture that prevents less-local web content from accessing more-local resources in `gngr`—including `localhost`/loopback services, LAN/private-network hosts, link-local and cloud-metadata endpoints, `file://` URLs, and internal browser schemes.

It blocks these crossings across subresource loading, DNS resolution (rebinding), HTTP caches, proxy bypasses, HTTP redirects, and content-initiated navigations. Local-access isolation is a **hard, non-overridable security boundary** (Request Manager rules cannot override it).

## 1. Address-Space Classification (`AddressSpace`)

Every origin, resolved IP address, and navigation context is mapped onto a strict 5-tier monotonic locality lattice defined in `org.lobobrowser.security.AddressSpace`:

| Rank | `AddressSpace` | Matches |
|---:|---|---|
| 4 | `BROWSER_INTERNAL` | Browser chrome actions (`ADDRESS_BAR`, `CHROME`, `HISTORY`, `SOFT_RELOAD`, `HARD_RELOAD`) and privileged `about:` pages (e.g., `about:welcome`, `about:bookmarks`, `about:bookmark-search`, `about:confirmSearch`, `about:java-properties`, `about:error`) |
| 3 | `LOCAL_FILE` | Non-HTTP(S) schemes (`file:`, `jar:`, `res:`, `vc:`, `zipentry:`, and unknown schemes); also fail-closed fallback for blank/malformed HTTP(S) host strings and unparseable IPv6 literals |
| 2 | `LOOPBACK` | `http(s):` targeting `localhost`, `*.localhost` (trailing dots stripped), `127.0.0.0/8`, `0.0.0.0/8`, `::`, `::1`, and IPv4-mapped equivalents (`::ffff:127.0.0.0/104`, `::ffff:0.0.0.0/104`) |
| 1 | `PRIVATE` | `http(s):` targeting `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16` (link-local / cloud metadata), `100.64.0.0/10` (RFC 6598 CGNAT), `fc00::/7` (ULA), `fe80::/10` (link-local), `fec0::/10` (site-local), `*.local`, and IPv4-mapped equivalents |
| 0 | `PUBLIC` | All other `http(s):` hostnames and globally routable IP addresses |

**Core invariant:** An initiator at space $A$ may never access a target at space $B$ when `B.isMoreLocalThan(A)` ($B > A$). In particular:
- `PUBLIC` cannot access `PRIVATE`, `LOOPBACK`, `LOCAL_FILE`, or `BROWSER_INTERNAL`.
- `PRIVATE` cannot access `LOOPBACK`, `LOCAL_FILE`, or `BROWSER_INTERNAL`.
- `LOOPBACK` cannot access `LOCAL_FILE` or `BROWSER_INTERNAL`.
- `LOCAL_FILE` cannot access `BROWSER_INTERNAL`.

### Key Classification Properties
- **Pure in-memory host parsing (no DNS lookups):** `AddressSpace.classifyHost(String)` never calls `InetAddress.getByName()`. It normalizes case, unwraps IPv6 brackets, strips zone IDs (`%...`) and trailing dots, parses IPv6 literals (including `::` compression and trailing dotted-quad IPv4), and parses POSIX/shorthand IPv4 forms (`127.1`, `2130706433`, `0x7f000001`, `0177.0.0.1`, `0`). Normal domain names containing digits (e.g., `123.example.com`) fall through to `PUBLIC`.
- **IPv4-mapped IPv6 unwrapping:** `AddressSpace.classifyIpv6(byte[])` detects `::ffff:0:0/96` and delegates bytes `12..15` to `classifyIpv4`, so raw 16-byte addresses parsed from literals like `[::ffff:127.0.0.1]` classify identically to `Inet4Address`.
- **Inherited contexts:** `about:blank` and `data:` URLs inherit the initiator's `AddressSpace` via `AddressSpace.classifyUrl(URL, AddressSpace)` (defaulting to `PUBLIC` when none is supplied), preventing pages from laundering their origin through blank or `data:` frames/popups.
- **Resolved-IP promotion:** When a browser-initiated navigation loads a hostname that resolves to a LAN or loopback IP (e.g., an intranet router hostname), `FramePanel.updateResolvedAddressSpace(AddressSpace)` updates the frame's `AddressSpace` from the connected remote IP so the page can load its own same-tier subresources while remaining blocked from more-local tiers.

## 2. Defense-in-Depth Enforcement Layers

```
Content / Chrome Action
  │
  ├─ 1. Navigation Gate (FramePanel + LocalAccessPolicy.evaluateNavigation)
  │      ├─ ALLOW / BLOCK (hard-block + error page) / PROMPT_USER (modal Cancel/Proceed)
  │      └─ Propagates initiator AddressSpace & inherits for child frames / about:blank / data:
  │
  ├─ 2. Subresource Gate (RequestManager.isRequestPermitted)
  │      └─ Checks LocalAccessPolicy.isSubresourceAllowed BEFORE PermissionSystem
  │
  ├─ 3. Pre-Cache & Request-Engine Gate (RequestEngine.processHandler)
  │      └─ Enforces URL-level LocalAccessPolicy BEFORE CacheManager lookup
  │
  ├─ 4. DNS, Socket & Proxy Gate (AddressSpaceValidatingDns + OkHttpClientManager + ConnectionSettings)
  │      ├─ Rejects literal local hostnames & mixed/local DNS records before TCP connect
  │      ├─ Records direct remote IP & enforces ConstrainedAddressSpace (skips proxy sockets)
  │      └─ Disables local-address proxy bypass for PUBLIC / PRIVATE requests
  │
  └─ 5. Redirect Gate (RequestEngine + RedirectRequestHandler)
         ├─ Blocks HTTP(S) → non-HTTP(S) redirects (file:, about:, data:, res:, vc:, jar:)
         ├─ Clamps effectiveRedirectorSpace = stricter(initiatorSpace, responseSpace)
         └─ Re-checks RequestKind permissions & XHR same-origin
```

### 2.1 Subresource Gate (`RequestManager`)
- `RequestManager.reset(URL, AddressSpace)` stores both `frameUrl` and `frameAddressSpace` directly on the manager (avoiding stale `NavigationEntry` reads during initial `<head>` parsing).
- `RequestManager.isRequestPermitted(Request)` calls `LocalAccessPolicy.isSubresourceAllowed(frameAddressSpace, request.url)` **before** consulting `PermissionSystem`.
  - Denies non-HTTP(S) subresources except `data:` and `about:blank` (matching existing protocol rules).
  - Denies HTTP(S) targets more local than `frameAddressSpace`, regardless of default `Image`/`CSS` allow rules or explicit per-host allow rules in H2.
  - Increments `RequestStats.blocked` without adding a host row to `PermissionSystem`, keeping blocked local targets non-overridable in the Request Manager UI.
- `RequestManager.setInitialAddressSpace(AddressSpace)` lets child frames inherit their parent's space without eagerly initializing H2. When neither `frameUrl` nor an initial space has been set yet, `getFrameAddressSpace()` falls back to the current `NavigationEntry` URL if present, or `PUBLIC` for a fresh empty frame.

### 2.2 Pre-Cache & Request-Engine Gate (`RequestEngine`)
- In `RequestEngine.processHandler()`, URL-level `LocalAccessPolicy` checks run **before** `getCacheInfo(...)` and before opening any connection. A `PUBLIC` context cannot read a previously cached response for a loopback or private URL.
- Failures throw `LocalAccessBlockedException` (an `IOException` subclass carrying `targetUrl`, `initiatorSpace`, and `targetSpace`).
- `RequestHandler.getRequestKind()` is preserved through `NetworkRequestImpl.LocalRequestHandler` and `RedirectRequestHandler` so `RequestEngine` can distinguish subresource requests and re-enforce their permissions across redirects.
- **Trusted internal resource loads:** `RequestEngine.loadBytes(urlOrPath, uaContext, initiatorSpace)` allows browser chrome callers to supply an explicit `AddressSpace`, capturing and rethrowing failures via `AtomicReference<Throwable>` (rather than throwing out of `handleException()`, which `processHandler()` swallows). `DefaultWindowFactory.getDefaultImageIcon()` passes `AddressSpace.BROWSER_INTERNAL` to load `res:/images/gngrLogo.png` on a fresh (default `PUBLIC`) `FramePanel`, while caller-supplied window `iconText` URLs remain constrained.

### 2.3 DNS, Socket & Proxy Gate
- **Anti-DNS-rebinding (`AddressSpaceValidatingDns`):** For constrained requests (`PUBLIC` or `PRIVATE`), `RequestEngine.buildPerRequestClient()` wraps OkHttp's `Dns` with `AddressSpaceValidatingDns`. It rejects literal local hostnames without invoking the delegate and rejects the lookup if **any** returned `InetAddress` (including mixed public + local records) violates `LocalAccessPolicy.isResolvedAddressAllowed()`. Because `Dns.lookup` only permits `UnknownHostException`, it attaches `LocalAccessBlockedException` as the cause; `RequestEngine` unwraps it around `okCall.execute()`.
- **Network interceptor & remote IP capture (`OkHttpClientManager` / `OkHttpResponseConnection`):** `LOCAL_ACCESS_NETWORK_INTERCEPTOR` inspects `chain.connection()` only when `conn.route().proxy().type() == Proxy.Type.DIRECT` (avoiding false positives when a user configures a local proxy on `127.0.0.1`). For direct connections it:
  1. Stores the socket's `InetAddress` in a per-call `ResolvedAddressHolder` tag, passed into `OkHttpResponseConnection`.
  2. Re-checks any `ConstrainedAddressSpace` tag against the actual connected IP, throwing `LocalAccessBlockedException` before forwarding the request.
- **Proxy bypass guard (`ConnectionSettings`):** `ConnectionSettings.getProxy(host, allowLocalBypass)` only honors `disableProxyForLocalAddresses` when `allowLocalBypass` is `true`. `RequestEngine.buildPerRequestClient()` passes `false` for `PUBLIC`/`PRIVATE` requests so a local-address proxy bypass cannot silently route constrained traffic directly to a local IP.
- **Context rotation on space change (`FramePanel`):** On non-redirect, non-download top-level OkHttp document responses, `RequestEngine` calls `frame.updateResolvedAddressSpace(okConn.getResolvedAddressSpace())`. If the top-level frame's resolved `AddressSpace` changes, `FramePanel` rotates its `NetworkContext` (disposing the old context asynchronously) so pooled TCP/TLS connections are never reused across address spaces.
- **`ClientletRequestHandler` default:** Document navigations store an explicit `initiatorAddressSpace` (defaulting to `AddressSpace.BROWSER_INTERNAL` when constructed without one) rather than reading the target frame's pre-navigation space, so user-initiated visits to intranet hostnames are not self-blocked before DNS resolves.

### 2.4 Redirect Gate (`RequestEngine` & `RedirectRequestHandler`)
On `301`/`302`/`303`/`307`/`308` responses with a `Location` header, `RequestEngine` validates the redirect **before** rotating `NetworkContext` or recursing:
1. **Effective redirector space:** Computes `effectiveRedirectorSpace = AddressSpace.stricter(initiatorSpace, responseSpace)` (where `responseSpace` comes from `OkHttpResponseConnection.getResolvedAddressSpace()`, falling back to `AddressSpace.classifyUrl`). Thus even a browser-initiated visit to a public site cannot `302` redirect to `127.0.0.1`, a private IP, or a DNS-rebinding host.
2. **Scheme & address-space check:** `LocalAccessPolicy.isRedirectAllowed()` forbids `http(s)` responses from redirecting to any non-HTTP(S) scheme (`file:`, `about:`, `data:`, `res:`, `vc:`, `jar:`) and forbids upward address-space transitions.
3. **Subresource & XHR re-check:** When `getRequestKind()` is present:
   - `RequestKind.XHR` redirects must remain same-origin relative to the root handler URL (`RedirectRequestHandler.isSameOrigin`).
   - `UserAgentContext.isRequestPermitted(new Request(redirectTargetUrl, kind))` is re-checked on the redirect target (also preventing `https` → `http` mixed-content redirect bypasses).
4. **Cleanup & propagation:** Denied redirects call `closeHttpResponseQuietly(hconnection)` before throwing. Allowed redirects construct `RedirectRequestHandler` with `effectiveRedirectorSpace`, propagating the stricter space to every subsequent hop (including pre-cache, proxy, and DNS validation).

### 2.5 Navigation Provenance, Gating & Modal Confirmation

`RequestType.CHROME` separates trusted browser-chrome and automation navigations from content-initiated `RequestType.PROGRAMMATIC` navigations (such as `<meta http-equiv="refresh">` and `location.href`).

`LocalAccessPolicy.isBrowserInitiated(RequestType)` returns `true` for: `ADDRESS_BAR`, `CHROME`, `HISTORY`, `SOFT_RELOAD`, and `HARD_RELOAD`.

`LocalAccessPolicy.evaluateNavigation(initiator, target, requestType, isTopLevelNavigation, method)` returns one of three decisions:

| Initiator / Request | Target | Decision |
|---|---|---|
| Browser-initiated `RequestType` | Any | `ALLOW` |
| `BROWSER_INTERNAL` initiator (e.g., `about:bookmarks`, `about:confirmSearch`, `about:welcome`) | Any | `ALLOW` |
| Any content initiator | `about:blank` or `data:` | `ALLOW` (target frame inherits initiator's `AddressSpace`) |
| Content initiator | Non-HTTP(S) scheme more local than initiator (e.g., `file:`, `res:`, `vc:`, `jar:`, privileged `about:`) | `BLOCK` |
| Content initiator | HTTP(S) target at same or less-local tier (or `LOCAL_FILE` → `file:`) | `ALLOW` |
| Top-level `GET` `RequestType.CLICK` (incl. `_blank`, middle-click, context-menu open) | More-local HTTP(S) target (`PUBLIC` → `PRIVATE`/`LOOPBACK`, `PRIVATE` → `LOOPBACK`) | `PROMPT_USER` |
| `FORM` (GET/POST), `PROGRAMMATIC`, `OPEN_WINDOW`, `FRAME`, `DOWNLOAD`, non-GET `CLICK`, or subframe `SELF` `CLICK` | More-local HTTP(S) target | `BLOCK` |

- **Modal confirmation dialog (`FramePanel`):** On `PROMPT_USER`, `FramePanel` displays a warning modal dialog (marshaled onto the Swing EDT) showing the source URL and target URL with **"Cancel"** (default) and **"Proceed"** buttons. In headless environments it safely returns `false`. Clicking Cancel leaves the user on the current page without showing an error page; clicking Proceed continues with `AddressSpace.BROWSER_INTERNAL` (and `RequestType.CHROME` for new tabs/windows). `FramePanel.setLocalNavigationPrompt(LocalNavigationPrompt)` provides a package-private test seam.
- **Hard-blocked navigations:** Top-level hard blocks report `LocalAccessBlockedException` via `WindowCallback.handleError()` without resetting `RequestManager`. `ExtensionImpl.getExceptionMeaning()` matches `LocalAccessBlockedException` before `IOException` to display *"Access to a local or private network address from a non-local page was blocked for security."*, and renders the blocked URL as plain non-clickable text.
- **Provenance propagation:**
  - `FramePanel(FramePanel parentFrame)` copies the parent frame's `AddressSpace` via `RequestManager.setInitialAddressSpace()`.
  - `FramePanel.open()` blocks non-`ALLOW` `window.open()` targets and returns `null`; `openWindow()` carries an explicit `initiatorSpace` (7-arg overload).
  - `WindowCallback.openInTab(..., RequestType)` preserves `CHROME` vs. `OPEN_WINDOW` provenance for tabs.
  - Chrome callers (`NavigatorWindowImpl`, `BrowserPanel`, `GrinderServer`, `ComponentSource`, `ActionPool`) pass `RequestType.CHROME` / `AddressSpace.BROWSER_INTERNAL`.
  - `BrowserFrameImpl` and `HtmlRendererContextImpl` forward the originating frame on named-frame loads and gate middle-click / context-menu tab and window opens through `FramePanel.approveUserClickNavigation(URL)` (preserving inherited spaces for `data:` / `about:blank` opens).

## 3. Source & Test Reference Index

### Production Classes

| Module | File | Role |
|---|---|---|
| `Platform_Public_API` | `org/lobobrowser/ua/RequestType.java` | Adds `RequestType.CHROME` for chrome/automation provenance |
| `Platform_Core` | `org/lobobrowser/security/AddressSpace.java` | 5-tier lattice, pure in-memory IPv4/IPv6/host/URL classification |
| `Platform_Core` | `org/lobobrowser/security/LocalAccessPolicy.java` | Subresource, resolved-IP, redirect, and navigation decision rules |
| `Platform_Core` | `org/lobobrowser/security/LocalAccessBlockedException.java` | `IOException` carrying target URL, initiator space, and target space |
| `Platform_Core` | `org/lobobrowser/security/RequestManager.java` | Tracks `frameUrl`/`frameAddressSpace`; non-overridable subresource gate |
| `Platform_Core` | `org/lobobrowser/request/AddressSpaceValidatingDns.java` | OkHttp `Dns` wrapper defeating DNS rebinding before TCP connect |
| `Platform_Core` | `org/lobobrowser/request/OkHttpClientManager.java` | Direct-socket network interceptor and request tag holders |
| `Platform_Core` | `org/lobobrowser/request/OkHttpResponseConnection.java` | Exposes captured remote `InetAddress` and resolved `AddressSpace` |
| `Platform_Core` | `org/lobobrowser/request/RequestEngine.java` | Pre-cache gate, DNS/proxy wiring, redirect checks, `loadBytes` overload |
| `Platform_Core` | `org/lobobrowser/request/RequestHandler.java` | Default `getRequestKind()` and `getInitiatorAddressSpace()` |
| `Platform_Core` | `org/lobobrowser/request/ClientletRequestHandler.java` | Explicit `initiatorAddressSpace` (defaults to `BROWSER_INTERNAL`) |
| `Platform_Core` | `org/lobobrowser/request/RedirectRequestHandler.java` | Propagates `effectiveAddressSpace`, `RequestKind`, and package-private `isSameOrigin()` |
| `Platform_Core` | `org/lobobrowser/context/NetworkRequestImpl.java` | Preserves `RequestKind` on `LocalRequestHandler` |
| `Platform_Core` | `org/lobobrowser/request/SilentUserAgentContextImpl.java` | Exposes `getFrameAddressSpace()` |
| `Platform_Core` | `org/lobobrowser/settings/ConnectionSettings.java` | `getProxy(host, allowLocalBypass)` guard |
| `Platform_Core` | `org/lobobrowser/gui/FramePanel.java` | Navigation gating, modal Cancel/Proceed dialog, child inheritance, resolved-space rotation |
| `Platform_Core` | `org/lobobrowser/gui/WindowCallback.java` | 7-arg `openInTab(..., RequestType)` overload |
| `Platform_Core` | `org/lobobrowser/gui/NavigatorWindowImpl.java`, `BrowserPanel.java`, `DefaultWindowFactory.java` | Chrome `RequestType.CHROME` and `BROWSER_INTERNAL` icon load |
| `Platform_Core` | `org/lobobrowser/main/GrinderServer.java` | Uses `RequestType.CHROME` for automation `TO` navigations |
| `Primary_Extension` | `org/lobobrowser/primary/ext/ComponentSource.java`, `ActionPool.java` | Chrome `RequestType.CHROME` and `BROWSER_INTERNAL` window opens |
| `Primary_Extension` | `org/lobobrowser/primary/clientlets/html/BrowserFrameImpl.java`, `HtmlRendererContextImpl.java` | Named-frame provenance and click-gated tab/window opens |
| `Primary_Extension` | `org/lobobrowser/primary/ext/ExtensionImpl.java` | User-facing error message and non-clickable URL for `LocalAccessBlockedException` |

### Unit Tests

| Module | Test Class | Coverage |
|---|---|---|
| `Platform_Core` | `org/lobobrowser/security/AddressSpaceTest.java` | IPv4/IPv6/IPv4-mapped/shorthand literals, hostnames, schemes, inheritance, locality ordering |
| `Platform_Core` | `org/lobobrowser/security/LocalAccessPolicyTest.java` | Subresource, resolved-address, redirect, `isBrowserInitiated`, and `evaluateNavigation` matrices |
| `Platform_Core` | `org/lobobrowser/security/RequestManagerLocalAccessTest.java` | Non-overridable subresource blocks, stats/row behavior, inheritance, promotion, `RequestKind` preservation |
| `Platform_Core` | `org/lobobrowser/request/AddressSpaceValidatingDnsTest.java` | Literal local hostnames, mixed DNS records, `PUBLIC`/`PRIVATE`/`LOOPBACK` resolution rules |
| `Platform_Core` | `org/lobobrowser/request/RequestEngineLocalAccessTest.java` | DNS rebinding, redirect escapes, pre-cache gate, XHR/subresource redirect checks, resolved IP capture, proxy bypass guard, `loadBytes` |
| `Platform_Core` | `org/lobobrowser/gui/FramePanelLocalAccessTest.java` | Hard blocks, Cancel/Proceed prompt, `PRIVATE` → `LOOPBACK` prompt, `_blank` prompt, chrome bypass, child/`about:blank` inheritance |
| `Primary_Extension` | `org/lobobrowser/primary/ext/ExtensionImplLocalAccessErrorTest.java` | Direct & wrapped `LocalAccessBlockedException` error HTML and non-clickable URL rendering |
