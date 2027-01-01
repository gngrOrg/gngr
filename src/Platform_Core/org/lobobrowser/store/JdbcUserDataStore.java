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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.AccessController;
import java.security.PrivilegedAction;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.logging.Level;
import java.util.logging.Logger;

public class JdbcUserDataStore implements UserDataStore {
  private static final Logger logger = Logger.getLogger(JdbcUserDataStore.class.getName());

  private static final String TABLE_COUNT_SQL =
      "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'";
  private static final String SELECT_PERMISSIONS_INITIALIZED_SQL =
      "SELECT permissionsInitialized FROM GLOBALS";
  private static final String UPDATE_PERMISSIONS_INITIALIZED_SQL =
      "UPDATE GLOBALS SET permissionsInitialized = ?";
  private static final String INSERT_GLOBALS_SQL =
      "INSERT INTO GLOBALS (notacolumn, schemaVersion, permissionsInitialized) VALUES ('', 0, ?)";
  private static final String SELECT_PERMISSION_MASK_SQL =
      "SELECT permissions FROM PERMISSIONS WHERE frameHost = ? AND requestHost = ?";
  private static final String MERGE_PERMISSION_MASK_SQL =
      "MERGE INTO PERMISSIONS (frameHost, requestHost, permissions) KEY (frameHost, requestHost) VALUES (?, ?, ?)";
  private static final String SELECT_COOKIES_FOR_HOST_SQL =
      "SELECT hostName, name, value, path, secure, httpOnly, hostOnly, creationTime, expirationTime FROM COOKIES WHERE hostName = ?";
  private static final String SELECT_SECURE_COOKIES_BY_NAME_SQL =
      "SELECT hostName, name, value, path, secure, httpOnly, hostOnly, creationTime, expirationTime"
          + " FROM COOKIES WHERE name = ? AND secure = TRUE";
  private static final String MERGE_COOKIE_SQL =
      "MERGE INTO COOKIES (hostName, name, value, path, secure, httpOnly, hostOnly, creationTime, expirationTime)"
          + " KEY (hostName, name, path) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
  private static final String DELETE_COOKIE_SQL =
      "DELETE FROM COOKIES WHERE hostName = ? AND name = ? AND path = ?";
  private static final String SELECT_HOSTONLY_COLUMN_SQL =
      "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS"
          + " WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'COOKIES' AND COLUMN_NAME = 'HOSTONLY'";
  private static final String SELECT_COOKIES_PK_COLUMNS_SQL =
      "SELECT COLUMN_LIST FROM INFORMATION_SCHEMA.CONSTRAINTS"
          + " WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'COOKIES' AND CONSTRAINT_TYPE = 'PRIMARY KEY'";

  private final Connection connection;

  public JdbcUserDataStore(final Connection connection) {
    this.connection = connection;
  }

  public static JdbcUserDataStore openH2(final String dbPath) {
    return doPrivileged(() -> {
      try {
        Class.forName("org.h2.Driver");
        final Connection conn = DriverManager.getConnection("jdbc:h2:" + dbPath, "sa", "");
        initSchemaIfNeeded(conn);
        migrateSchemaIfNeeded(conn);
        return new JdbcUserDataStore(conn);
      } catch (final SQLException | ClassNotFoundException | IOException e) {
        throw new RuntimeException(e);
      }
    });
  }

  private static void initSchemaIfNeeded(final Connection conn) throws SQLException, IOException {
    if (getTableCount(conn) == 0) {
      try (final InputStream schemaStream = JdbcUserDataStore.class.getResourceAsStream("/info/gngr/schema.sql")) {
        if (schemaStream == null) {
          throw new IOException("Resource /info/gngr/schema.sql not found");
        }
        final String text = new String(schemaStream.readAllBytes(), StandardCharsets.UTF_8);
        try (final Statement stmt = conn.createStatement()) {
          stmt.execute(text);
        }
      }
    }
  }

  private static int getTableCount(final Connection conn) throws SQLException {
    try (final Statement stmt = conn.createStatement();
        final ResultSet rs = stmt.executeQuery(TABLE_COUNT_SQL)) {
      if (rs.next()) {
        return rs.getInt(1);
      }
      return 0;
    }
  }

  @FunctionalInterface
  private interface SqlSupplier<T> {
    T get() throws SQLException;
  }

  @FunctionalInterface
  private interface SqlRunnable {
    void run() throws SQLException;
  }

  private static <T> T doPrivileged(final PrivilegedAction<T> action) {
    return AccessController.doPrivileged(action);
  }

  private <T> T query(final SqlSupplier<T> action) {
    return doPrivileged(() -> {
      try {
        return action.get();
      } catch (final SQLException e) {
        throw new RuntimeException(e);
      }
    });
  }

  private void execute(final SqlRunnable action) {
    doPrivileged((PrivilegedAction<Void>) () -> {
      try {
        action.run();
        return null;
      } catch (final SQLException e) {
        throw new RuntimeException(e);
      }
    });
  }

  @Override
  public boolean isPermissionsInitialized() {
    return query(() -> {
      try (final PreparedStatement ps = connection.prepareStatement(SELECT_PERMISSIONS_INITIALIZED_SQL);
          final ResultSet rs = ps.executeQuery()) {
        return rs.next() && rs.getBoolean(1);
      }
    });
  }

  @Override
  public void setPermissionsInitialized(final boolean initialized) {
    execute(() -> {
      final int updated;
      try (final PreparedStatement ps = connection.prepareStatement(UPDATE_PERMISSIONS_INITIALIZED_SQL)) {
        ps.setBoolean(1, initialized);
        updated = ps.executeUpdate();
      }
      if (updated == 0) {
        try (final PreparedStatement ps = connection.prepareStatement(INSERT_GLOBALS_SQL)) {
          ps.setBoolean(1, initialized);
          ps.executeUpdate();
        }
      }
    });
  }

  @Override
  public OptionalInt getPermissionMask(final String frameHost, final String requestHost) {
    return query(() -> {
      try (final PreparedStatement ps = connection.prepareStatement(SELECT_PERMISSION_MASK_SQL)) {
        ps.setString(1, frameHost);
        ps.setString(2, requestHost);
        try (final ResultSet rs = ps.executeQuery()) {
          if (!rs.next()) {
            return OptionalInt.empty();
          }
          final int mask = rs.getInt(1);
          return rs.wasNull() ? OptionalInt.empty() : OptionalInt.of(mask);
        }
      }
    });
  }

  @Override
  public void putPermissionMask(final String frameHost, final String requestHost, final int mask) {
    execute(() -> {
      try (final PreparedStatement ps = connection.prepareStatement(MERGE_PERMISSION_MASK_SQL)) {
        ps.setString(1, frameHost);
        ps.setString(2, requestHost);
        ps.setInt(3, mask);
        ps.executeUpdate();
      }
    });
  }

  private static void migrateSchemaIfNeeded(final Connection conn) throws SQLException {
    boolean hasHostOnly;
    try (final Statement stmt = conn.createStatement();
        final ResultSet rs = stmt.executeQuery(SELECT_HOSTONLY_COLUMN_SQL)) {
      hasHostOnly = rs.next() && rs.getInt(1) > 0;
    }
    if (!hasHostOnly) {
      try (final Statement stmt = conn.createStatement()) {
        stmt.execute("ALTER TABLE COOKIES ADD COLUMN HOSTONLY BOOLEAN NOT NULL DEFAULT(TRUE)");
      }
    }

    String pkColumns = null;
    try (final Statement stmt = conn.createStatement();
        final ResultSet rs = stmt.executeQuery(SELECT_COOKIES_PK_COLUMNS_SQL)) {
      if (rs.next()) {
        pkColumns = rs.getString(1);
      }
    }
    final boolean pkMatches = pkColumns != null
        && pkColumns.replace(" ", "").equalsIgnoreCase("HOSTNAME,NAME,PATH");
    if (!pkMatches) {
      try (final Statement stmt = conn.createStatement()) {
        if (pkColumns != null) {
          stmt.execute("ALTER TABLE COOKIES DROP PRIMARY KEY");
        }
        stmt.execute("ALTER TABLE COOKIES ADD PRIMARY KEY (HOSTNAME, NAME, PATH)");
      }
    }
  }

  private static StoredCookie readCookieRow(final ResultSet rs) throws SQLException {
    final String rowHost = rs.getString(1);
    final String name = rs.getString(2);
    final String value = rs.getString(3);
    final String path = rs.getString(4);
    final boolean secure = rs.getBoolean(5);
    final boolean httpOnly = rs.getBoolean(6);
    final boolean hostOnly = rs.getBoolean(7);
    long creationTime = rs.getLong(8);
    if (rs.wasNull()) {
      creationTime = 0L;
    }
    final long expiration = rs.getLong(9);
    final Optional<Long> expirationOpt = rs.wasNull() ? Optional.empty() : Optional.of(expiration);
    return new StoredCookie(rowHost, name, value, path, secure, httpOnly, hostOnly, creationTime, expirationOpt);
  }

  @Override
  public List<StoredCookie> getCookiesForHost(final String hostName) {
    return query(() -> {
      final List<StoredCookie> result = new ArrayList<>();
      try (final PreparedStatement ps = connection.prepareStatement(SELECT_COOKIES_FOR_HOST_SQL)) {
        ps.setString(1, hostName);
        try (final ResultSet rs = ps.executeQuery()) {
          while (rs.next()) {
            result.add(readCookieRow(rs));
          }
        }
      }
      return result;
    });
  }

  @Override
  public List<StoredCookie> getSecureCookiesByName(final String name) {
    return query(() -> {
      final List<StoredCookie> result = new ArrayList<>();
      try (final PreparedStatement ps = connection.prepareStatement(SELECT_SECURE_COOKIES_BY_NAME_SQL)) {
        ps.setString(1, name);
        try (final ResultSet rs = ps.executeQuery()) {
          while (rs.next()) {
            result.add(readCookieRow(rs));
          }
        }
      }
      return result;
    });
  }

  @Override
  public void putCookie(final StoredCookie cookie) {
    execute(() -> {
      try (final PreparedStatement ps = connection.prepareStatement(MERGE_COOKIE_SQL)) {
        ps.setString(1, cookie.getHostName());
        ps.setString(2, cookie.getName());
        ps.setString(3, cookie.getValue());
        ps.setString(4, cookie.getPath());
        ps.setBoolean(5, cookie.isSecure());
        ps.setBoolean(6, cookie.isHttpOnly());
        ps.setBoolean(7, cookie.isHostOnly());
        ps.setLong(8, cookie.getCreationTime());
        final Optional<Long> expirationOpt = cookie.getExpirationTime();
        if (expirationOpt.isPresent()) {
          ps.setLong(9, expirationOpt.get());
        } else {
          ps.setNull(9, Types.BIGINT);
        }
        ps.executeUpdate();
      }
    });
  }

  @Override
  public void deleteCookie(final String hostName, final String name, final String path) {
    execute(() -> {
      try (final PreparedStatement ps = connection.prepareStatement(DELETE_COOKIE_SQL)) {
        ps.setString(1, hostName);
        ps.setString(2, name);
        ps.setString(3, path);
        ps.executeUpdate();
      }
    });
  }

  @Override
  public void close() {
    if (connection != null) {
      doPrivileged((PrivilegedAction<Void>) () -> {
        try {
          if (!connection.isClosed()) {
            connection.close();
          }
        } catch (final SQLException e) {
          logger.log(Level.WARNING, "Failed to close user database connection.", e);
        }
        return null;
      });
    }
  }
}
