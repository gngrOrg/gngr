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
package org.lobobrowser.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lobobrowser.security.PermissionSystem.Permission;
import org.lobobrowser.store.JdbcUserDataStore;
import org.lobobrowser.store.UserDataStore;
import org.lobobrowser.ua.UserAgentContext.RequestKind;

@Tag("db")
class DBRequestRuleStoreTest {

  @TempDir
  Path tempDir;

  private UserDataStore openStore(final Path dbPath) {
    return JdbcUserDataStore.openH2(dbPath.toAbsolutePath().toString());
  }

  @Test
  void initializesDefaultsOnceAndPersistsFlagAcrossRestarts() throws Exception {
    final Path dbPath = tempDir.resolve("user.h2");

    try (final UserDataStore dataStore = openStore(dbPath)) {
      final DBRequestRuleStore store = new DBRequestRuleStore(dataStore);

      assertTrue(dataStore.isPermissionsInitialized());

      final var initial = store.getPermissions("*", "");
      assertEquals(Permission.Deny, initial.getValue0());
      assertEquals(Permission.Allow, initial.getValue1()[RequestKind.Image.ordinal()]);
      assertEquals(Permission.Allow, initial.getValue1()[RequestKind.CSS.ordinal()]);

      // Customize global defaults.
      store.storePermissions("*", "", Optional.empty(), Permission.Allow);
      store.storePermissions("*", "", Optional.of(RequestKind.Image), Permission.Deny);
    }

    try (final UserDataStore reopenedDataStore = openStore(dbPath)) {
      final DBRequestRuleStore reopenedStore = new DBRequestRuleStore(reopenedDataStore);

      assertTrue(reopenedDataStore.isPermissionsInitialized());

      final var afterRestart = reopenedStore.getPermissions("*", "");
      assertEquals(Permission.Allow, afterRestart.getValue0());
      assertEquals(Permission.Deny, afterRestart.getValue1()[RequestKind.Image.ordinal()]);
      assertEquals(Permission.Allow, afterRestart.getValue1()[RequestKind.CSS.ordinal()]);
    }
  }

  @Test
  void upgradesLegacyUninitializedFlagWithoutOverwritingExistingGlobalDefaults() throws Exception {
    final Path dbPath = tempDir.resolve("legacy.h2");

    final int hostAllowMask = DBRequestRuleStore.makeBitSetMask(Optional.empty(), Permission.Allow);
    final int imageDenyMask = DBRequestRuleStore.makeBitSetMask(Optional.of(RequestKind.Image), Permission.Deny);
    final int cssDenyMask = DBRequestRuleStore.makeBitSetMask(Optional.of(RequestKind.CSS), Permission.Deny);
    final int customMask = hostAllowMask | imageDenyMask | cssDenyMask;

    try (final UserDataStore dataStore = openStore(dbPath)) {
      dataStore.putPermissionMask("*", "", customMask);
      // Schema initializes PERMISSIONSINITIALIZED to FALSE (simulating pre-fix DB).
      new DBRequestRuleStore(dataStore);
      assertTrue(dataStore.isPermissionsInitialized());
    }

    try (final UserDataStore reopenedDataStore = openStore(dbPath)) {
      final DBRequestRuleStore reopenedStore = new DBRequestRuleStore(reopenedDataStore);

      assertTrue(reopenedDataStore.isPermissionsInitialized());

      final var permissions = reopenedStore.getPermissions("*", "");
      assertEquals(Permission.Allow, permissions.getValue0());
      assertEquals(Permission.Deny, permissions.getValue1()[RequestKind.Image.ordinal()]);
      assertEquals(Permission.Deny, permissions.getValue1()[RequestKind.CSS.ordinal()]);
    }
  }
}
