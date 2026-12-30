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

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.security;

import java.net.InetAddress;
import java.net.URL;
import java.util.Locale;

/**
 * Policy checks preventing less-local origins from accessing more-local
 * addresses, files, or internal browser resources.
 */
public final class LocalAccessPolicy {

  private LocalAccessPolicy() {
  }

  /**
   * Returns whether a subresource request from {@code initiator} to
   * {@code target} is permitted under the local-access boundary.
   */
  public static boolean isSubresourceAllowed(final AddressSpace initiator, final URL target) {
    if (target == null) {
      return false;
    }
    final AddressSpace effectiveInitiator = initiator != null ? initiator : AddressSpace.PUBLIC;
    final String protocolRaw = target.getProtocol();
    final String protocol = protocolRaw == null ? "" : protocolRaw.toLowerCase(Locale.ROOT);
    if ("data".equals(protocol)) {
      return true;
    }
    if ("about".equals(protocol)) {
      return AddressSpace.isAboutBlank(target);
    }
    if (!"http".equals(protocol) && !"https".equals(protocol)) {
      return false;
    }
    final AddressSpace targetSpace = AddressSpace.classifyUrl(target);
    return !targetSpace.isMoreLocalThan(effectiveInitiator);
  }

  /**
   * Returns whether connecting to {@code resolved} is permitted for a request
   * originating from {@code initiator}.
   */
  public static boolean isResolvedAddressAllowed(final AddressSpace initiator, final InetAddress resolved) {
    if (resolved == null) {
      return false;
    }
    final AddressSpace effectiveInitiator = initiator != null ? initiator : AddressSpace.PUBLIC;
    return !AddressSpace.classify(resolved).isMoreLocalThan(effectiveInitiator);
  }

  /**
   * Returns whether an HTTP redirect from {@code fromUrl} to {@code targetUrl}
   * is permitted for {@code effectiveInitiator}.
   */
  public static boolean isRedirectAllowed(final AddressSpace effectiveInitiator, final URL fromUrl, final URL targetUrl) {
    if ((fromUrl == null) || (targetUrl == null)) {
      return false;
    }
    final String fromProtoRaw = fromUrl.getProtocol();
    final String fromProto = fromProtoRaw == null ? "" : fromProtoRaw.toLowerCase(Locale.ROOT);
    final String targetProtoRaw = targetUrl.getProtocol();
    final String targetProto = targetProtoRaw == null ? "" : targetProtoRaw.toLowerCase(Locale.ROOT);
    if (("http".equals(fromProto) || "https".equals(fromProto))
        && !("http".equals(targetProto) || "https".equals(targetProto))) {
      return false;
    }
    final AddressSpace effectiveSpace = effectiveInitiator != null ? effectiveInitiator : AddressSpace.PUBLIC;
    final AddressSpace targetSpace = AddressSpace.classifyUrl(targetUrl);
    return !targetSpace.isMoreLocalThan(effectiveSpace);
  }
}
