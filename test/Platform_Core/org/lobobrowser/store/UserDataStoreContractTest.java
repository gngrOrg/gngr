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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

public abstract class UserDataStoreContractTest {

  protected abstract UserDataStore createStore() throws Exception;

  @Test
  void globalsPermissionsInitializedDefaultsToFalseAndPersistsTrue() throws Exception {
    try (final UserDataStore store = createStore()) {
      assertFalse(store.isPermissionsInitialized());

      store.setPermissionsInitialized(true);
      assertTrue(store.isPermissionsInitialized());

      store.setPermissionsInitialized(false);
      assertFalse(store.isPermissionsInitialized());
    }
  }

  @Test
  void permissionMaskSupportsMissingInsertAndOverwrite() throws Exception {
    try (final UserDataStore store = createStore()) {
      assertEquals(OptionalInt.empty(), store.getPermissionMask("a.example", "b.example"));

      store.putPermissionMask("a.example", "b.example", 0b1011);
      assertEquals(OptionalInt.of(0b1011), store.getPermissionMask("a.example", "b.example"));

      store.putPermissionMask("a.example", "b.example", 0b1110);
      assertEquals(OptionalInt.of(0b1110), store.getPermissionMask("a.example", "b.example"));
    }
  }

  @Test
  void cookiesSupportPutOverwriteHostFilteringDeleteAndFlags() throws Exception {
    try (final UserDataStore store = createStore()) {
      assertTrue(store.getCookiesForHost("example.com").isEmpty());

      final StoredCookie c1 = new StoredCookie("example.com", "ff", "1", "/", false, false, true, 100L, Optional.of(2000L));
      final StoredCookie c1Sub = new StoredCookie("example.com", "ff", "sub", "/sub", true, false, false, 105L, Optional.of(2005L));
      final StoredCookie c2 = new StoredCookie("example.com", "tf", "2", "/a", true, false, false, 101L, Optional.of(2001L));
      final StoredCookie c3 = new StoredCookie("example.com", "ft", "3", "/b", false, true, true, 102L, Optional.of(2002L));
      final StoredCookie c4 = new StoredCookie("example.com", "tt", "4", "/c", true, true, false, 103L, Optional.empty());
      final StoredCookie other = new StoredCookie("other.example", "ff", "9", "/", false, false, true, 104L, Optional.of(2004L));
      final StoredCookie subSecure = new StoredCookie("app.example.com", "ff", "sec", "/", true, false, true, 106L, Optional.of(2006L));

      store.putCookie(c1);
      store.putCookie(c1Sub);
      store.putCookie(c2);
      store.putCookie(c3);
      store.putCookie(c4);
      store.putCookie(other);
      store.putCookie(subSecure);

      final List<StoredCookie> hostCookies = store.getCookiesForHost("example.com");
      assertEquals(5, hostCookies.size());
      assertTrue(hostCookies.containsAll(List.of(c1, c1Sub, c2, c3, c4)));

      // getSecureCookiesByName returns only secure rows matching the name across hosts.
      final List<StoredCookie> secureByName = store.getSecureCookiesByName("ff");
      assertEquals(2, secureByName.size());
      assertTrue(secureByName.containsAll(List.of(c1Sub, subSecure)));
      assertTrue(store.getSecureCookiesByName("ft").isEmpty());

      // Overwrite existing (hostName, name, path) without disturbing sibling path.
      final StoredCookie c1Updated = new StoredCookie("example.com", "ff", "updated", "/", true, true, false, 200L, Optional.empty());
      store.putCookie(c1Updated);
      final List<StoredCookie> afterUpdate = store.getCookiesForHost("example.com");
      assertEquals(5, afterUpdate.size());
      assertTrue(afterUpdate.contains(c1Updated));
      assertTrue(afterUpdate.contains(c1Sub));
      assertFalse(afterUpdate.contains(c1));

      // Verify empty expiration and hostOnly round-trip accurately.
      final StoredCookie reloadedUpdated = afterUpdate.stream()
          .filter(c -> c.getName().equals("ff") && c.getPath().equals("/"))
          .findFirst()
          .orElseThrow();
      assertEquals(Optional.empty(), reloadedUpdated.getExpirationTime());
      assertFalse(reloadedUpdated.isHostOnly());

      // Delete only the matching (hostName, name, path).
      store.deleteCookie("example.com", "ff", "/");
      final List<StoredCookie> afterDeletePath = store.getCookiesForHost("example.com");
      assertEquals(4, afterDeletePath.size());
      assertTrue(afterDeletePath.contains(c1Sub));
      assertFalse(afterDeletePath.contains(c1Updated));

      store.deleteCookie("example.com", "tf", "/a");
      final List<StoredCookie> afterDelete = store.getCookiesForHost("example.com");
      assertEquals(3, afterDelete.size());
      assertFalse(afterDelete.stream().anyMatch(c -> c.getName().equals("tf")));
      assertEquals(List.of(other), store.getCookiesForHost("other.example"));
    }
  }
}
