# Writing a Grinder Client for gngr

This guide specifies the local TCP protocol spoken by gngr's Grinder test interface and shows how to write a single-window or multi-worker client against either the full browser or the standalone `Render_Harness`.

---

## 1. Overview & Target Modes

Both targets implement the exact same wire protocol and support multiple concurrent windows multiplexed over a single Grinder control port:

| Target | Launch command | What it runs |
|---|---|---|
| Full browser (`Platform_Core`) | `ant -f src/build.xml run` | Full browser shell, Swing `FramePanel`s, OkHttp, H2/jOOQ storage, cookies, cache, RequestManager firewall, JS (`ReuseServer` + `GrinderServer`). |
| Render Harness (`Render_Harness`) | `ant -f src/build.xml run-harness` | Standalone offscreen `HtmlPanel`s without browser chrome, cookies, cache, firewall, or JS (`RenderHarnessMain` + `HarnessServer`). |

> [!WARNING]
> Grinder is a local test-control mechanism, not a general-purpose automation API. Always use a fresh, unpredictable `-grinder-key` and a disposable `-Dgngr.profile` directory, and never expose Grinder ports beyond `127.0.0.1`.

---

## 2. Launching & Port Discovery

1. Generate a random Grinder key (`GRINDER_KEY`), e.g. 32 random bytes hex-encoded.
2. Choose a clean disposable profile directory (`PROFILE_DIR`).
3. Launch gngr or `Render_Harness` under Xvfb (do **not** pass `-Djava.awt.headless=true`, as Swing/font metrics require a display server):

   ```sh
   GRINDER_KEY="$(python3 -c 'import secrets; print(secrets.token_hex(32))')"
   PROFILE_DIR="/tmp/gngr-grinder-profile"
   rm -rf "$PROFILE_DIR" && mkdir -p "$PROFILE_DIR"

   xvfb-run -a -s "-dpi 96 -screen 0 900x900x24" \
     ant -f src/build.xml -Dgngr.grinder.key="$GRINDER_KEY" -Dgngr.profile="$PROFILE_DIR" run-harness
   ```

   *(Use target `run` instead of `run-harness` for the full browser. `RenderHarnessMain` also accepts `-grinder-key=...`, `-profile=...`, `-width=...`, and `-height=...` directly.)*

4. Poll for `<PROFILE_DIR>/port.dat` to appear and contain exactly 4 bytes. Those 4 bytes are a **big-endian signed 32-bit integer** giving `reusePort` (`1..65535`) on `127.0.0.1`.

---

## 3. Transport & Wire Framing

- **Bind address:** `127.0.0.1` only.
- **Connection model:** **One command per short-lived TCP connection.** Open a socket to `127.0.0.1:<port>`, send one command line, read the response, send the `\r\n` ACK when required, and close the socket. Do not pipeline multiple commands on one connection.
- **Line encoding:** UTF-8 text line terminated by `\r\n` (the servers use `BufferedReader.readLine()`, so `\n` also works).
- **Integers:** 4-byte big-endian signed `int32` (network byte order, `DataOutputStream.writeInt` / `struct.pack("!i", ...)`).
- **Recommended timeouts:** ~5 s connect timeout, `TCP_NODELAY` enabled, and ~120 s read timeout (matching the server's `120_000` ms socket read timeout).

---

## 4. Authentication Handshake (on `reusePort`)

Before sending browser commands, authenticate once against `reusePort` (read from `port.dat`) to start the Grinder control server and obtain its single `gsPort`:

1. Compute the base64 passkey over the UTF-8 concatenation of `grinderKey` and the decimal string of `reusePort`:

   ```text
   passkey = Base64(SHA-256(UTF-8(grinderKey + str(reusePort))))
   ```

   Use standard Base64 with `=` padding (matching `java.util.Base64.getEncoder()`).

2. Connect to `127.0.0.1:<reusePort>` and send:

   ```text
   GRINDER <passkey>\r\n
   ```

3. Read a 4-byte big-endian `int32` (`gsPort`):
   - If `gsPort < 1 || gsPort > 65535` (specifically `-1`), authentication failed or no key was configured; close the socket and abort.
   - If `1 <= gsPort <= 65535`, send a 2-byte ACK (`\r\n`), flush, and close the handshake socket.

4. The server immediately opens one initial blank window and registers it as **default window ID `0`**.

> [!NOTE]
> In full gngr (`ReuseServer`), each `GRINDER <passkey>` connection spawns a new `GrinderServer` on a new ephemeral port. A multi-worker client should authenticate **once** and share the single returned `gsPort` across all its workers.

---

## 5. Command Reference (on `gsPort`)

All commands below are sent to `127.0.0.1:<gsPort>`. Each `GRINDER` session starts with window `0` already open.

### Summary Table

| Command | Target | Binary Response | Client ACK (`\r\n`)? |
|---|---|---|---|
| `NEW_WINDOW` | Server-global | `int windowId` (`>= 1`, or `-1` on error/shutdown) | Yes if `windowId >= 0`; **no** on `-1` |
| `WIN <id> TO <url>` | Window `<id>` | `int status` (`0` = ok, `1` = error/unknown/closed) | Yes |
| `WIN <id> SET_SIZE <w> <h>` | Window `<id>` | `int status` (`0` = ok, `1` = error/unknown/closed) | Yes |
| `WIN <id> SCREENSHOT` | Window `<id>` | `int len` + `byte[len]` PNG (or `int -1`) | Yes if `len > 0`; **no** on `-1` |
| `WIN <id> CLOSE` | Window `<id>` | `int status` (`0` = closed, `1` = unknown/already closed) | Yes |
| `TO <url>` | Default window `0` | Same as `WIN 0 TO <url>` | Yes |
| `SET_SIZE <w> <h>` | Default window `0` | Same as `WIN 0 SET_SIZE <w> <h>` | Yes |
| `SCREENSHOT` | Default window `0` | Same as `WIN 0 SCREENSHOT` | Yes if `len > 0`; **no** on `-1` |
| `CLOSE` | Server-global (legacy) | None (closes all windows & stops `gsPort` server, not JVM) | **No** |
| `QUIT` | Server-global | None (closes all windows, stops server, exits JVM) | **No** |

### Command Details & Framing Rules

- **`NEW_WINDOW`**:
  - Must have no arguments (`NEW_WINDOW <anything>` returns `-1` with no ACK).
  - Opens a new blank window, waits for initial blank settle/layout, assigns a monotonically increasing `windowId >= 1`, writes `windowId`, and waits for ACK `\r\n` if `windowId >= 0`.
- **`WIN <id> TO <url>` / `TO <url>`**:
  - `<id>` must be a non-negative base-10 integer (`>= 0`).
  - Navigates the target window and waits for navigation, content installation, deferred layout completion, and `isReadyToPaint()` (plus zero in-flight requests in `Render_Harness`, or `allowAllFirstPartyRequests()` in full gngr).
  - Writes `int 0` on success or `int 1` on invalid URL, timeout, unknown/closed window, or navigation failure, then reads ACK `\r\n`.
- **`WIN <id> SET_SIZE <w> <h>` / `SET_SIZE <w> <h>`**:
  - `<w>` and `<h>` are positive integers separated by whitespace or a comma (e.g. `SET_SIZE 800 600` or `SET_SIZE 800,600`).
  - In full gngr, resizes the Swing window so the **content viewport** matches `<w>x<h>` (accounting for chrome insets and un-maximizing if needed). In `Render_Harness`, resizes and lays out the offscreen `HtmlPanel`.
  - Writes `int 0` on success or `int 1` on invalid/non-positive dimensions or unknown/closed window, then reads ACK `\r\n`.
- **`WIN <id> SCREENSHOT` / `SCREENSHOT`**:
  - Waits for `isReadyToPaint()`, disables render hints, paints the page content component into an ARGB PNG, writes `int len` followed by `len` PNG bytes, and reads ACK `\r\n`.
  - On any error—including readiness timeout, zero-size component, closed/unknown `<id>`, or non-numeric/negative `<id>` (e.g. `WIN abc SCREENSHOT`)—writes `int -1`, skips PNG bytes, and **does not** wait for ACK. Callers must check `len <= 0` before reading payload bytes or sending ACK.
- **`WIN <id> CLOSE`**:
  - Closes/clears only window `<id>` and removes it from the server's window map while keeping `gsPort` open for other windows.
  - Writes `int 0` if closed or `int 1` if `<id>` was unknown or already closed, then reads ACK `\r\n`.
- **`CLOSE` (unprefixed) and `QUIT`**:
  - Both close all remaining open windows and shut down the Grinder server (`gsPort`).
  - `CLOSE` stops only the Grinder server (leaving the host JVM/reuse server running); `QUIT` also invokes process shutdown (`PlatformInit.shutdown()` / `RenderHarnessMain.shutdown()`) and deletes `port.dat`.
  - Neither writes a response integer nor reads an ACK; send the line and close the socket.
- **Invalid commands / subcommands**:
  - `WIN <id> QUIT` and `WIN <id> NEW_WINDOW` are rejected as invalid window subcommands (`int 1` + ACK).
  - Any unknown command returns `int 1` + ACK.

---

## 6. Multi-Worker Client Architecture

### Recommended Lifecycle

1. **Bootstrap once:** Wait for `port.dat`, run the `GRINDER <passkey>` handshake once, and store `gsPort`.
2. **Allocate one window per worker:**
   - Either reuse default window `0` for worker `0` and call `NEW_WINDOW` for workers `1..N-1`, or have every worker call `NEW_WINDOW` during setup.
   - Keep each worker bound to its own `windowId` across a queue of URLs (`WIN <id> SET_SIZE ...`, `WIN <id> TO ...`, `WIN <id> SCREENSHOT`) rather than opening a fresh window per URL.
3. **Teardown:** When a worker finishes its queue, send `WIN <id> CLOSE`. Once all worker threads/tasks have joined, send `QUIT` once to cleanly shut down the server and remove `port.dat`.

### Concurrency Guarantees & Caveats

- **Server-side parallelism:** Both `GrinderServer` and `HarnessServer` accept connections into a cached worker thread pool and guard each window with its own `ReentrantLock`. Commands targeting **different** windows execute in parallel (only brief Swing EDT resize/paint steps serialize on the EDT), while concurrent commands targeting the **same** window ID are serialized cleanly.
- **`Render_Harness` isolation:** Each window gets an independent `HtmlPanel`, `HarnessUserAgentContext`, `HarnessHtmlRendererContext`, and per-context active-request counter, so slow subresources or `<iframe>` loads in one window do not block readiness checks in another window. `Render_Harness` also resolves local filesystem paths in `TO` (unlike full gngr), but does not support `about:` URLs, JS, cookies, or HTTP caching.
- **Full browser (`Platform_Core`) shared profile state:** Each `FramePanel` has its own `NavigationEngine` and per-page `RequestManager`, but all windows in one gngr instance share the profile's `CookieStore`, `CacheManager`, `RequestEngine` thread pool (3–5 threads), and H2 permission database (note that `TO` invokes `frame.allowAllFirstPartyRequests()`, which affects persisted first-party host rules in that profile).
- **Worker sizing:** Set the worker count to `number of processors + 2` (`(os.cpu_count() or 1) + 2`) to overlap HTTP/disk I/O and readiness waits with CPU work.

---

## 7. Reference Implementation

For a minimal single-window Java client using only the JDK standard library, see [misc/GrinderTestClient.java](../misc/GrinderTestClient.java).

The following self-contained Python 3 example demonstrates the handshake, concurrent workers using `NEW_WINDOW` and `WIN <id> ...`, PNG screenshot framing, `WIN <id> CLOSE`, and final `QUIT`:

```python
import base64
import concurrent.futures
import hashlib
import os
import pathlib
import socket
import struct


def _recv_exact(sock: socket.socket, n: int) -> bytes:
    chunks = []
    remaining = n
    while remaining > 0:
        chunk = sock.recv(remaining)
        if not chunk:
            raise EOFError(f"Socket closed with {remaining} bytes remaining")
        chunks.append(chunk)
        remaining -= len(chunk)
    return b"".join(chunks)


def _recv_int32(sock: socket.socket) -> int:
    return struct.unpack("!i", _recv_exact(sock, 4))[0]


class GrinderClient:
    def __init__(self, profile_dir: str | os.PathLike, grinder_key: str, timeout: float = 120.0):
        self.timeout = timeout
        port_file = pathlib.Path(profile_dir) / "port.dat"
        reuse_port = struct.unpack("!i", port_file.read_bytes())[0]

        digest = hashlib.sha256(f"{grinder_key}{reuse_port}".encode("utf-8")).digest()
        passkey = base64.b64encode(digest).decode("ascii")

        with self._connect(reuse_port) as sock:
            sock.sendall(f"GRINDER {passkey}\r\n".encode("utf-8"))
            gs_port = _recv_int32(sock)
            if not (1 <= gs_port <= 65535):
                raise RuntimeError(f"Grinder handshake rejected (returned {gs_port})")
            sock.sendall(b"\r\n")
        self.port = gs_port

    def _connect(self, port: int | None = None) -> socket.socket:
        sock = socket.create_connection(("127.0.0.1", port or self.port), timeout=5.0)
        sock.settimeout(self.timeout)
        sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        return sock

    def _send_int_cmd(self, command: str) -> int:
        with self._connect() as sock:
            sock.sendall(f"{command}\r\n".encode("utf-8"))
            value = _recv_int32(sock)
            if value >= 0:
                sock.sendall(b"\r\n")
            return value

    def new_window(self) -> int:
        win_id = self._send_int_cmd("NEW_WINDOW")
        if win_id < 1:
            raise RuntimeError(f"NEW_WINDOW failed (returned {win_id})")
        return win_id

    def set_size(self, win_id: int, width: int, height: int) -> None:
        status = self._send_int_cmd(f"WIN {win_id} SET_SIZE {width} {height}")
        if status != 0:
            raise RuntimeError(f"SET_SIZE failed on window {win_id} (status {status})")

    def to(self, win_id: int, url: str) -> None:
        status = self._send_int_cmd(f"WIN {win_id} TO {url}")
        if status != 0:
            raise RuntimeError(f"TO {url} failed on window {win_id} (status {status})")

    def screenshot(self, win_id: int) -> bytes:
        with self._connect() as sock:
            sock.sendall(f"WIN {win_id} SCREENSHOT\r\n".encode("utf-8"))
            length = _recv_int32(sock)
            if length <= 0:
                raise RuntimeError(f"SCREENSHOT failed on window {win_id} (returned {length})")
            png = _recv_exact(sock, length)
            sock.sendall(b"\r\n")
            return png

    def close_window(self, win_id: int) -> None:
        status = self._send_int_cmd(f"WIN {win_id} CLOSE")
        if status != 0:
            raise RuntimeError(f"CLOSE failed on window {win_id} (status {status})")

    def quit(self) -> None:
        with self._connect() as sock:
            sock.sendall(b"QUIT\r\n")


def run_batch(profile_dir: str, grinder_key: str, urls: list[str], workers: int = (os.cpu_count() or 1) + 2) -> dict[str, bytes]:
    workers = max(1, workers)
    client = GrinderClient(profile_dir, grinder_key)
    results: dict[str, bytes] = {}
    try:
        # Partition URLs across workers; each worker owns one dedicated window.
        buckets = [urls[i::workers] for i in range(workers) if urls[i::workers]]

        def worker_task(worker_urls: list[str]) -> dict[str, bytes]:
            win_id = client.new_window()
            out: dict[str, bytes] = {}
            try:
                client.set_size(win_id, 800, 600)
                for url in worker_urls:
                    client.to(win_id, url)
                    out[url] = client.screenshot(win_id)
            finally:
                client.close_window(win_id)
            return out

        with concurrent.futures.ThreadPoolExecutor(max_workers=len(buckets)) as pool:
            for partial in pool.map(worker_task, buckets):
                results.update(partial)
    finally:
        client.quit()
    return results
```
