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

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import info.gngr.db.tables.Cookies;
import info.gngr.db.tables.records.CookiesRecord;

@Tag("db")
class CookieStoreTest {

  @TempDir
  Path tempDir;

  private Connection openDatabase(final Path dbPath, final boolean initSchema) throws SQLException, IOException, ClassNotFoundException {
    Class.forName("org.h2.Driver");
    final Connection conn = DriverManager.getConnection("jdbc:h2:" + dbPath.toAbsolutePath(), "sa", "");
    if (initSchema) {
      try (final InputStream schemaStream = getClass().getResourceAsStream("/info/gngr/schema.sql")) {
        final String sql = new String(schemaStream.readAllBytes(), StandardCharsets.UTF_8);
        DSL.using(conn).execute(sql);
      }
    }
    return conn;
  }

  private static Map<String, String> toMap(final Collection<Cookie> cookies) {
    return cookies.stream().collect(Collectors.toMap(Cookie::getName, Cookie::getValue));
  }

  @Test
  void persistsAndReloadsAllSecureAndHttpOnlyCombinations() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-flags.h2");
    final URI url = URI.create("https://example.com/");

    try (final Connection conn = openDatabase(dbPath, true)) {
      final DSLContext db = DSL.using(conn);
      final CookieStore store = new CookieStore(db);

      store.saveCookie(url, "c_ff=1; Path=/; Max-Age=3600");
      store.saveCookie(url, "c_tf=2; Path=/; Max-Age=3600; Secure");
      store.saveCookie(url, "c_ft=3; Path=/; Max-Age=3600; HttpOnly");
      store.saveCookie(url, "c_tt=4; Path=/; Max-Age=3600; Secure; HttpOnly");

      final Map<String, CookiesRecord> rows = db.selectFrom(Cookies.COOKIES)
          .where(Cookies.COOKIES.HOSTNAME.eq("example.com"))
          .fetchMap(Cookies.COOKIES.NAME);

      assertEquals(4, rows.size());

      assertNotNull(rows.get("c_ff"));
      assertFalse(rows.get("c_ff").getSecure());
      assertFalse(rows.get("c_ff").getHttponly());

      assertNotNull(rows.get("c_tf"));
      assertTrue(rows.get("c_tf").getSecure());
      assertFalse(rows.get("c_tf").getHttponly());

      assertNotNull(rows.get("c_ft"));
      assertFalse(rows.get("c_ft").getSecure());
      assertTrue(rows.get("c_ft").getHttponly());

      assertNotNull(rows.get("c_tt"));
      assertTrue(rows.get("c_tt").getSecure());
      assertTrue(rows.get("c_tt").getHttponly());
    }

    try (final Connection reopened = openDatabase(dbPath, false)) {
      final CookieStore reloadedStore = new CookieStore(DSL.using(reopened));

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

    try (final Connection conn = openDatabase(dbPath, true)) {
      final DSLContext db = DSL.using(conn);
      final CookieStore store = new CookieStore(db);

      store.saveCookie(url, "a=1; Path=/; Max-Age=3600");
      store.saveCookie(url, "b=2; Path=/; Max-Age=3600");
      store.saveCookie(url, "c=3; Path=/; Max-Age=3600");

      db.insertInto(Cookies.COOKIES)
          .values("example.com", "expired", "gone", "/", false, false, 1L, System.currentTimeMillis() - 10_000L)
          .execute();
    }

    try (final Connection reopened = openDatabase(dbPath, false)) {
      final DSLContext reopenedDb = DSL.using(reopened);
      final CookieStore reloadedStore = new CookieStore(reopenedDb);

      final Map<String, String> firstLoad = toMap(reloadedStore.getCookies("https", "Example.COM", "/"));
      assertEquals(Map.of("a", "1", "b", "2", "c", "3"), firstLoad);

      assertEquals(0, reopenedDb.selectCount()
          .from(Cookies.COOKIES)
          .where(Cookies.COOKIES.HOSTNAME.eq("example.com").and(Cookies.COOKIES.NAME.eq("expired")))
          .fetchOne(0, Integer.class));

      // Verify second lookup hits the lower-cased in-memory cache cleanly.
      reopenedDb.delete(Cookies.COOKIES).where(Cookies.COOKIES.HOSTNAME.eq("example.com")).execute();
      final Map<String, String> secondLoad = toMap(reloadedStore.getCookies("https", "example.com", "/"));
      assertEquals(Map.of("a", "1", "b", "2", "c", "3"), secondLoad);
    }
  }

  @Test
  void inMemorySecureSessionCookieShadowsStaleNonSecureDbCookie() throws Exception {
    final Path dbPath = tempDir.resolve("cookies-shadow.h2");
    final URI url = URI.create("https://example.com/");

    try (final Connection conn = openDatabase(dbPath, true)) {
      final CookieStore store = new CookieStore(DSL.using(conn));
      store.saveCookie(url, "tok=old; Path=/; Max-Age=3600");
      store.saveCookie(url, "tok=new; Path=/; Secure");

      assertTrue(store.getCookies("http", "example.com", "/").isEmpty());
      assertEquals(Map.of("tok", "new"), toMap(store.getCookies("https", "example.com", "/")));
    }
  }
}
