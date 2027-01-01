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

import java.util.Objects;
import java.util.Optional;

public final class StoredCookie {
  private final String hostName;
  private final String name;
  private final String value;
  private final String path;
  private final boolean secure;
  private final boolean httpOnly;
  private final boolean hostOnly;
  private final long creationTime;
  private final Optional<Long> expirationTime;

  public StoredCookie(
      final String hostName,
      final String name,
      final String value,
      final String path,
      final boolean secure,
      final boolean httpOnly,
      final boolean hostOnly,
      final long creationTime,
      final Optional<Long> expirationTime) {
    this.hostName = Objects.requireNonNull(hostName, "hostName");
    this.name = Objects.requireNonNull(name, "name");
    this.value = Objects.requireNonNull(value, "value");
    this.path = Objects.requireNonNull(path, "path");
    this.secure = secure;
    this.httpOnly = httpOnly;
    this.hostOnly = hostOnly;
    this.creationTime = creationTime;
    this.expirationTime = expirationTime != null ? expirationTime : Optional.empty();
  }

  public String getHostName() {
    return hostName;
  }

  public String getName() {
    return name;
  }

  public String getValue() {
    return value;
  }

  public String getPath() {
    return path;
  }

  public boolean isSecure() {
    return secure;
  }

  public boolean isHttpOnly() {
    return httpOnly;
  }

  public boolean isHostOnly() {
    return hostOnly;
  }

  public long getCreationTime() {
    return creationTime;
  }

  public Optional<Long> getExpirationTime() {
    return expirationTime;
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (!(obj instanceof StoredCookie)) {
      return false;
    }
    final StoredCookie other = (StoredCookie) obj;
    return secure == other.secure
        && httpOnly == other.httpOnly
        && hostOnly == other.hostOnly
        && creationTime == other.creationTime
        && hostName.equals(other.hostName)
        && name.equals(other.name)
        && value.equals(other.value)
        && path.equals(other.path)
        && expirationTime.equals(other.expirationTime);
  }

  @Override
  public int hashCode() {
    return Objects.hash(hostName, name, value, path, secure, httpOnly, hostOnly, creationTime, expirationTime);
  }

  @Override
  public String toString() {
    return "StoredCookie[hostName=" + hostName
        + ", name=" + name
        + ", value=" + value
        + ", path=" + path
        + ", secure=" + secure
        + ", httpOnly=" + httpOnly
        + ", hostOnly=" + hostOnly
        + ", creationTime=" + creationTime
        + ", expirationTime=" + expirationTime + "]";
  }
}
