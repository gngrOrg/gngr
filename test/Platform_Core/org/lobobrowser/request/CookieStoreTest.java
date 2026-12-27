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
          "example.com", "expired", "gone", "/", false, false, 1L, Optional.of(System.currentTimeMillis() - 10_000L)));
    }

    try (final UserDataStore reopenedDataStore = openStore(dbPath)) {
      final CookieStore reloadedStore = new CookieStore(reopenedDataStore);

      final Map<String, String> firstLoad = toMap(reloadedStore.getCookies("https", "Example.COM", "/"));
      assertEquals(Map.of("a", "1", "b", "2", "c", "3"), firstLoad);

      assertFalse(reopenedDataStore.getCookiesForHost("example.com").stream()
          .anyMatch(c -> c.getName().equals("expired")));

      // Verify second lookup hits the lower-cased in-memory cache cleanly.
      reopenedDataStore.deleteCookie("example.com", "a");
      reopenedDataStore.deleteCookie("example.com", "b");
      reopenedDataStore.deleteCookie("example.com", "c");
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
    }
  }
}
