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
package org.lobobrowser.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("db")
class JdbcUserDataStoreTest extends UserDataStoreContractTest {

  private static final AtomicInteger DB_COUNTER = new AtomicInteger();

  @TempDir
  Path tempDir;

  @Override
  protected UserDataStore createStore() {
    final Path dbPath = tempDir.resolve("contract-" + DB_COUNTER.incrementAndGet() + ".h2");
    return JdbcUserDataStore.openH2(dbPath.toAbsolutePath().toString());
  }

  @Test
  void openH2InitializesSchemaAndPersistsAcrossReopen() {
    final String dbPath = tempDir.resolve("reopen.h2").toAbsolutePath().toString();
    final StoredCookie cookie = new StoredCookie(
        "example.com", "sid", "abc", "/", true, true, 123L, Optional.of(99999L));

    try (final JdbcUserDataStore store = JdbcUserDataStore.openH2(dbPath)) {
      store.setPermissionsInitialized(true);
      store.putPermissionMask("*", "example.com", 0x3A);
      store.putCookie(cookie);
    }

    try (final JdbcUserDataStore reopened = JdbcUserDataStore.openH2(dbPath)) {
      assertTrue(reopened.isPermissionsInitialized());
      assertEquals(OptionalInt.of(0x3A), reopened.getPermissionMask("*", "example.com"));
      assertEquals(List.of(cookie), reopened.getCookiesForHost("example.com"));
    }
  }

  @Test
  void nullCreationAndExpirationTimesMapToZeroAndEmpty() throws Exception {
    final String dbPath = tempDir.resolve("nulls.h2").toAbsolutePath().toString();

    try (final JdbcUserDataStore store = JdbcUserDataStore.openH2(dbPath)) {
      // Ensure schema exists before inserting raw SQL NULLs.
      assertTrue(store.getCookiesForHost("example.com").isEmpty());
    }

    try (final Connection conn = DriverManager.getConnection("jdbc:h2:" + dbPath, "sa", "");
        final PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO COOKIES (hostName, name, value, path, secure, httpOnly, creationTime, expirationTime)"
                + " VALUES (?, ?, ?, ?, ?, ?, NULL, NULL)")) {
      ps.setString(1, "example.com");
      ps.setString(2, "nulltimes");
      ps.setString(3, "v");
      ps.setString(4, "/");
      ps.setBoolean(5, false);
      ps.setBoolean(6, false);
      ps.executeUpdate();
    }

    try (final JdbcUserDataStore reopened = JdbcUserDataStore.openH2(dbPath)) {
      final List<StoredCookie> cookies = reopened.getCookiesForHost("example.com");
      assertEquals(1, cookies.size());
      final StoredCookie cookie = cookies.get(0);
      assertEquals(0L, cookie.getCreationTime());
      assertEquals(Optional.empty(), cookie.getExpirationTime());
    }
  }
}
