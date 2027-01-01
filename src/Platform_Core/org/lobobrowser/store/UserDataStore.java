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

import java.util.List;
import java.util.OptionalInt;

public interface UserDataStore extends AutoCloseable {
  boolean isPermissionsInitialized();

  void setPermissionsInitialized(boolean initialized);

  OptionalInt getPermissionMask(String frameHost, String requestHost);

  void putPermissionMask(String frameHost, String requestHost, int mask);

  List<StoredCookie> getCookiesForHost(String hostName);

  List<StoredCookie> getSecureCookiesByName(String name);

  void putCookie(StoredCookie cookie);

  void deleteCookie(String hostName, String name, String path);

  @Override
  void close();
}
