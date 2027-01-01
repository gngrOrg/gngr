/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lobobrowser.store.JdbcUserDataStore;
import org.lobobrowser.store.StoredCookie;
import org.lobobrowser.store.UserDataStore;

@Tag("db")
class CookieStoreTest {

  @TempDir
  Path tempDir;

  private UserDataStore openStore(final Path dbPath) {
    return JdbcUserDataStore.openH2(dbPath.toAbsolutePath().toString());
  }

  private static Map<String, String> toMap(final Collection<Cookie> cookies) {
    return cookies.stream().collect(Collectors.toMap(Cookie::getName, Cookie::getValue));
  }

  @Test
  void persistsAndReloadsAllSecureAndHttpOnlyCombinations() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-flags.h2");
    final URI url = URI.create("https://example.com/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);

      store.saveCookie(url, "c_ff=1; Path=/; Max-Age=3600");
      store.saveCookie(url, "c_tf=2; Path=/; Max-Age=3600; Secure");
      store.saveCookie(url, "c_ft=3; Path=/; Max-Age=3600; HttpOnly");
      store.saveCookie(url, "c_tt=4; Path=/; Max-Age=3600; Secure; HttpOnly");

      final Map<String, StoredCookie> rows = dataStore.getCookiesForHost("example.com").stream()
          .collect(Collectors.toMap(StoredCookie::getName, Function.identity()));

      assertEquals(4, rows.size());

      assertNotNull(rows.get("c_ff"));
      assertFalse(rows.get("c_ff").isSecure());
      assertFalse(rows.get("c_ff").isHttpOnly());

      assertNotNull(rows.get("c_tf"));
      assertTrue(rows.get("c_tf").isSecure());
      assertFalse(rows.get("c_tf").isHttpOnly());

      assertNotNull(rows.get("c_ft"));
      assertFalse(rows.get("c_ft").isSecure());
      assertTrue(rows.get("c_ft").isHttpOnly());

      assertNotNull(rows.get("c_tt"));
      assertTrue(rows.get("c_tt").isSecure());
      assertTrue(rows.get("c_tt").isHttpOnly());
    }

    try (final UserDataStore reopened = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopened);

      final Map<String, String> httpCookies = toMap(reloadedStore.getCookies("http", "example.com", "/"));
      assertEquals(Map.of("c_ff", "1", "c_ft", "3"), httpCookies);

      final Map<String, String> httpsCookies = toMap(reloadedStore.getCookies("https", "example.com", "/"));
      assertEquals(Map.of("c_ff", "1", "c_tf", "2", "c_ft", "3", "c_tt", "4"), httpsCookies);
    }
  }

  @Test
  void reloadsAllMatchingCookiesForHostCaseInsensitivelyAndDeletesExpired() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-multi.h2");
    final URI url = URI.create("https://example.com/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);

      store.saveCookie(url, "a=1; Path=/; Max-Age=3600");
      store.saveCookie(url, "b=2; Path=/; Max-Age=3600");
      store.saveCookie(url, "c=3; Path=/; Max-Age=3600");

      dataStore.putCookie(new StoredCookie(
          "example.com", "expired", "gone", "/", false, false, true, 1L, Optional.of(System.currentTimeMillis() - 10_000L)));
    }

    try (final UserDataStore reopenedDataStore = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopenedDataStore);

      final Map<String, String> firstLoad = toMap(reloadedStore.getCookies("https", "Example.COM", "/"));
      assertEquals(Map.of("a", "1", "b", "2", "c", "3"), firstLoad);

      assertFalse(reopenedDataStore.getCookiesForHost("example.com").stream()
          .anyMatch(c -> c.getName().equals("expired")));

      // Verify second lookup hits the lower-cased in-memory cache cleanly.
      reopenedDataStore.deleteCookie("example.com", "a", "/");
      reopenedDataStore.deleteCookie("example.com", "b", "/");
      reopenedDataStore.deleteCookie("example.com", "c", "/");
      final Map<String, String> secondLoad = toMap(reloadedStore.getCookies("https", "example.com", "/"));
      assertEquals(Map.of("a", "1", "b", "2", "c", "3"), secondLoad);
    }
  }

  @Test
  void inMemorySecureSessionCookieShadowsStaleNonSecureDbCookie() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-shadow.h2");
    final URI url = URI.create("https://example.com/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);
      store.saveCookie(url, "tok=old; Path=/; Max-Age=3600");
      store.saveCookie(url, "tok=new; Path=/; Secure");

      assertTrue(store.getCookies("http", "example.com", "/").isEmpty());
      assertEquals(Map.of("tok", "new"), toMap(store.getCookies("https", "example.com", "/")));
      // Session override also removes the stale persistent row.
      assertTrue(dataStore.getCookiesForHost("example.com").isEmpty());
    }
  }

  @Test
  void httpOriginCannotSetOverwriteShadowOrExpireSecureCookies() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-strict-secure.h2");
    final URI httpUrl = URI.create("http://example.com/");
    final URI httpsUrl = URI.create("https://example.com/");
    final URI httpLoginUrl = URI.create("http://example.com/login");
    final URI httpsAdminUrl = URI.create("https://example.com/admin");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);

      // http:// cannot set a Secure cookie via HTTP or non-HTTP API.
      store.saveCookie(httpUrl, "s1=bad; Path=/; Max-Age=3600; Secure", true);
      store.saveCookie(httpUrl, "s2=bad; Path=/; Max-Age=3600; Secure", false);
      assertTrue(store.getCookies("https", "example.com", "/").isEmpty());

      // Set Secure cookies from https://.
      store.saveCookie(httpsUrl, "sid=good; Path=/; Max-Age=3600; Secure");
      store.saveCookie(httpsAdminUrl, "adm=secret; Path=/admin; Max-Age=3600; Secure");

      // http:// cannot overwrite, expire (Max-Age=0 or past Expires), or shadow on a more-specific path.
      store.saveCookie(httpUrl, "sid=evil; Path=/; Max-Age=3600");
      store.saveCookie(httpUrl, "sid=gone; Path=/; Max-Age=0");
      store.saveCookie(httpUrl, "sid=gone2; Path=/; Expires=Thu, 01 Jan 1970 00:00:00 GMT");
      store.saveCookie(httpLoginUrl, "sid=shadow; Path=/login; Max-Age=3600");

      assertEquals(Map.of("sid", "good"), toMap(store.getCookies("https", "example.com", "/login")));
      assertTrue(store.getCookies("http", "example.com", "/").isEmpty());

      // http:// CAN set a non-Secure cookie on / when a Secure cookie exists only on /admin.
      store.saveCookie(httpUrl, "adm=broad; Path=/; Max-Age=3600");
      assertEquals(Map.of("adm", "broad"), toMap(store.getCookies("http", "example.com", "/")));
      assertEquals(Map.of("adm", "secret"), toMap(store.getCookies("https", "example.com", "/admin").stream()
          .filter(c -> c.getName().equals("adm"))
          .toList()
          .subList(0, 1)));
    }

    // Verify protections hold against persistent DB rows after reopen (before loading into RAM).
    try (final UserDataStore reopened = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopened);

      reloadedStore.saveCookie(httpUrl, "sid=evil-reopen; Path=/; Max-Age=3600");
      reloadedStore.saveCookie(httpUrl, "sid=gone-reopen; Path=/; Max-Age=0");
      reloadedStore.saveCookie(httpLoginUrl, "sid=shadow-reopen; Path=/login; Max-Age=3600");
      reloadedStore.saveCookie(httpUrl, "adm=broad-reopen; Path=/; Max-Age=3600");

      assertEquals(Map.of("sid", "good", "adm", "broad-reopen"), toMap(reloadedStore.getCookies("https", "example.com", "/")));
      final var adminCookies = reloadedStore.getCookies("https", "example.com", "/admin").stream()
          .filter(c -> c.getName().equals("adm"))
          .toList();
      assertEquals(2, adminCookies.size());
      assertEquals("secret", adminCookies.get(0).getValue());
      assertEquals("broad-reopen", adminCookies.get(1).getValue());

      // https:// CAN expire its own Secure cookie, after which http:// may set that name.
      reloadedStore.saveCookie(httpsUrl, "sid=bye; Path=/; Max-Age=0; Secure");
      assertTrue(reloadedStore.getCookies("https", "example.com", "/").stream()
          .noneMatch(c -> c.getName().equals("sid")));
      reloadedStore.saveCookie(httpUrl, "sid=after-expiry; Path=/; Max-Age=3600");
      assertEquals("after-expiry", toMap(reloadedStore.getCookies("http", "example.com", "/")).get("sid"));
    }
  }

  @Test
  void httpOriginCannotConflictWithSecureCookiesAcrossOverlappingDomains() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-strict-domain.h2");
    final URI httpsAppUrl = URI.create("https://app.example.com/");
    final URI httpsDomainUrl = URI.create("https://example.com/");
    final URI httpParentUrl = URI.create("http://example.com/");
    final URI httpSiblingUrl = URI.create("http://other.example.com/");
    final URI httpSubUrl = URI.create("http://sub.example.com/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);
      store.saveCookie(httpsAppUrl, "appsec=1; Path=/; Max-Age=3600; Secure");
      store.saveCookie(httpsDomainUrl, "domsec=2; Domain=example.com; Path=/; Max-Age=3600; Secure");

      // In-memory checks across parent, sibling-with-Domain, and subdomain.
      store.saveCookie(httpParentUrl, "appsec=evil1; Domain=example.com; Path=/; Max-Age=3600");
      store.saveCookie(httpParentUrl, "appsec=evil2; Path=/; Max-Age=3600");
      store.saveCookie(httpSiblingUrl, "appsec=evil3; Domain=example.com; Path=/; Max-Age=3600");
      store.saveCookie(httpSubUrl, "domsec=evil4; Path=/; Max-Age=3600");
      store.saveCookie(httpSubUrl, "domsec=evil5; Domain=example.com; Path=/; Max-Age=3600");

      assertEquals(Map.of("appsec", "1", "domsec", "2"), toMap(store.getCookies("https", "app.example.com", "/")));
      assertTrue(store.getCookies("http", "example.com", "/").isEmpty());
      assertTrue(store.getCookies("http", "sub.example.com", "/").isEmpty());
    }

    // Reopen fresh store with empty RAM cache and verify DB-backed overlap check blocks writes.
    try (final UserDataStore reopened = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopened);

      reloadedStore.saveCookie(httpParentUrl, "appsec=db-evil1; Path=/; Max-Age=3600");
      reloadedStore.saveCookie(httpSiblingUrl, "appsec=db-evil2; Domain=example.com; Path=/; Max-Age=3600");
      reloadedStore.saveCookie(httpSubUrl, "domsec=db-evil3; Path=/; Max-Age=3600");

      assertEquals(Map.of("appsec", "1", "domsec", "2"), toMap(reloadedStore.getCookies("https", "app.example.com", "/")));
      assertTrue(reloadedStore.getCookies("http", "example.com", "/").isEmpty());
      assertTrue(reloadedStore.getCookies("http", "sub.example.com", "/").isEmpty());
    }
  }

  @Test
  void enforcesSecureAndHostCookiePrefixesCaseInsensitively() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-prefixes.h2");
    final URI httpsUrl = URI.create("https://example.com/app/");
    final URI httpUrl = URI.create("http://example.com/");
    final URI httpsPublicSuffixUrl = URI.create("https://github.io/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);

      // __Secure- variants
      store.saveCookie(httpsUrl, "__Secure-ok=1; Path=/; Secure");
      store.saveCookie(httpsUrl, "__SECURE-ok2=2; Path=/; Secure");
      store.saveCookie(httpsUrl, "__secure-ok3=3; Path=/; Secure");
      store.saveCookie(httpsUrl, "__Secure-nosec=bad; Path=/");
      store.saveCookie(httpsUrl, "__SECURE-nosec2=bad; Path=/");
      store.saveCookie(httpUrl, "__Secure-http=bad; Path=/; Secure");
      store.saveCookie(httpUrl, "__secure-http2=bad; Path=/");

      // __Host- variants
      store.saveCookie(httpsUrl, "__Host-ok=1; Path=/; Secure");
      store.saveCookie(httpsUrl, "__HOST-ok2=2; Path=/; Secure");
      store.saveCookie(httpsUrl, "__host-ok3=3; Path=/; Secure");
      store.saveCookie(httpsUrl, "__Host-emptyDom=4; Domain=; Path=/; Secure");
      store.saveCookie(httpsUrl, "__Host-dotDom=5; Domain=.; Path=/; Secure");
      // Invalid __Host- cookies
      store.saveCookie(httpsUrl, "__Host-nosec=bad; Path=/");
      store.saveCookie(httpUrl, "__Host-http=bad; Path=/; Secure");
      store.saveCookie(httpsUrl, "__Host-nopath=bad; Secure");
      store.saveCookie(httpsUrl, "__Host-subpath=bad; Path=/sub; Secure");
      store.saveCookie(httpsUrl, "__Host-withdom=bad; Domain=example.com; Path=/; Secure");
      store.saveCookie(httpsPublicSuffixUrl, "__Host-psl=bad; Domain=github.io; Path=/; Secure");

      final Map<String, String> exact = toMap(store.getCookies("https", "example.com", "/"));
      assertEquals(Map.of(
          "__Secure-ok", "1",
          "__SECURE-ok2", "2",
          "__secure-ok3", "3",
          "__Host-ok", "1",
          "__HOST-ok2", "2",
          "__host-ok3", "3",
          "__Host-emptyDom", "4",
          "__Host-dotDom", "5"), exact);

      // __Host- cookies are strictly host-only and must not leak to subdomains.
      final Map<String, String> sub = toMap(store.getCookies("https", "sub.example.com", "/"));
      assertTrue(sub.isEmpty());
      assertTrue(store.getCookies("https", "github.io", "/").isEmpty());
    }
  }

  @Test
  void enforcesHostOnlyDomainCookiesPublicSuffixDowngradeIpLiteralsAndMultiPathExpiry() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-scope.h2");
    final URI httpsUrl = URI.create("https://example.com/");
    final URI httpsGithubIo = URI.create("https://github.io/");
    final URI httpsUserGithubIo = URI.create("https://a.github.io/");
    final URI httpIpv4 = URI.create("http://127.0.0.1/");
    final URI httpIpv6 = URI.create("http://[::1]/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);

      store.saveCookie(httpsUrl, "hostonly=1; Path=/; Max-Age=3600");
      store.saveCookie(httpsUrl, "dom=2; Domain=example.com; Path=/; Max-Age=3600");
      // Public suffix exact-host match downgrades to host-only.
      store.saveCookie(httpsGithubIo, "pslExact=3; Domain=github.io; Path=/; Max-Age=3600");
      // Public suffix mismatch is rejected.
      store.saveCookie(httpsUserGithubIo, "pslReject=bad; Domain=github.io; Path=/; Max-Age=3600");
      // IP literals reject Domain attributes but allow host-only cookies.
      store.saveCookie(httpIpv4, "ipdom=bad; Domain=127.0.0.1; Path=/");
      store.saveCookie(httpIpv4, "iphost=ok4; Path=/; Max-Age=3600");
      store.saveCookie(httpIpv6, "ip6dom=bad; Domain=[::1]; Path=/");
      store.saveCookie(httpIpv6, "ip6host=ok6; Path=/; Max-Age=3600");
      // Multi-path persistent cookies where one is already expired.
      store.saveCookie(httpsUrl, "mp=root; Path=/; Max-Age=3600");
      store.saveCookie(httpsUrl, "mp=sub; Path=/sub; Max-Age=3600");
      dataStore.putCookie(new StoredCookie(
          "example.com", "mp", "old", "/old", false, false, true, 1L, Optional.of(System.currentTimeMillis() - 10_000L)));

      assertEquals(Map.of("hostonly", "1", "dom", "2", "mp", "root"), toMap(store.getCookies("https", "example.com", "/")));
      assertEquals(Map.of("dom", "2"), toMap(store.getCookies("https", "sub.example.com", "/")));
      assertEquals(Map.of("pslExact", "3"), toMap(store.getCookies("https", "github.io", "/")));
      assertTrue(store.getCookies("https", "a.github.io", "/").isEmpty());
      assertEquals(Map.of("iphost", "ok4"), toMap(store.getCookies("http", "127.0.0.1", "/")));
      assertEquals(Map.of("ip6host", "ok6"), toMap(store.getCookies("http", "[::1]", "/")));
    }

    // Verify all scoping rules and multi-path expiry deletion survive H2 reopen.
    try (final UserDataStore reopened = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopened);

      assertEquals(Map.of("hostonly", "1", "dom", "2", "mp", "root"), toMap(reloadedStore.getCookies("https", "example.com", "/")));
      assertEquals(Map.of("dom", "2"), toMap(reloadedStore.getCookies("https", "sub.example.com", "/")));
      final var mpSub = reloadedStore.getCookies("https", "example.com", "/sub").stream()
          .filter(c -> c.getName().equals("mp"))
          .toList();
      assertEquals(2, mpSub.size());
      assertEquals("sub", mpSub.get(0).getValue());
      assertEquals("root", mpSub.get(1).getValue());
      assertEquals(Map.of("pslExact", "3"), toMap(reloadedStore.getCookies("https", "github.io", "/")));
      assertTrue(reloadedStore.getCookies("https", "a.github.io", "/").isEmpty());

      // Trigger expiry deletion on /old and ensure / and /sub remain intact.
      reloadedStore.getCookies("https", "example.com", "/old");
      final var remainingPaths = reopened.getCookiesForHost("example.com").stream()
          .filter(c -> c.getName().equals("mp"))
          .map(StoredCookie::getPath)
          .collect(Collectors.toSet());
      assertEquals(java.util.Set.of("/", "/sub"), remainingPaths);
    }
  }

  @Test
  void isolatesHttpOnlyCookiesFromNonHttpApiInMemoryAndAcrossReopen() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-httponly.h2");
    final URI httpsUrl = URI.create("https://example.com/");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final CookieStore store = new CookieStore(dataStore);

      store.saveCookie(httpsUrl, "ho=secret; Path=/; Max-Age=3600; HttpOnly", true);
      store.saveCookie(httpsUrl, "js=visible; Path=/; Max-Age=3600", true);
      store.saveCookie(httpsUrl, "jsNew=bad; Path=/; Max-Age=3600; HttpOnly", false);

      // Non-HTTP API hides HttpOnly cookies; HTTP API sees both.
      assertEquals(Map.of("js", "visible"), toMap(store.getCookies("https", "example.com", "/", false)));
      assertEquals(Map.of("ho", "secret", "js", "visible"), toMap(store.getCookies("https", "example.com", "/", true)));

      // Non-HTTP API cannot overwrite or expire existing HttpOnly cookie.
      store.saveCookie(httpsUrl, "ho=evil; Path=/; Max-Age=3600", false);
      store.saveCookie(httpsUrl, "ho=gone; Path=/; Max-Age=0", false);
      assertEquals(Map.of("ho", "secret", "js", "visible"), toMap(store.getCookies("https", "example.com", "/", true)));
    }

    try (final UserDataStore reopened = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopened);

      // Try non-HTTP overwrite/expire before loading into memory.
      reloadedStore.saveCookie(httpsUrl, "ho=evil-reopen; Path=/; Max-Age=3600", false);
      reloadedStore.saveCookie(httpsUrl, "ho=gone-reopen; Path=/; Max-Age=0", false);

      assertEquals(Map.of("js", "visible"), toMap(reloadedStore.getCookies("https", "example.com", "/", false)));
      assertEquals(Map.of("ho", "secret", "js", "visible"), toMap(reloadedStore.getCookies("https", "example.com", "/", true)));
    }
  }
}
