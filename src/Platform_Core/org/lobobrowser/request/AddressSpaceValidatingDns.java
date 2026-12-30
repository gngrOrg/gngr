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
package org.lobobrowser.request;

import java.net.InetAddress;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Objects;

import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.security.LocalAccessBlockedException;
import org.lobobrowser.security.LocalAccessPolicy;

import okhttp3.Dns;

/**
 * {@link Dns} wrapper that blocks resolutions targeting an {@link AddressSpace}
 * more local than the request's initiator space, defending against DNS
 * rebinding before any socket connection is opened.
 */
final class AddressSpaceValidatingDns implements Dns {
  private final AddressSpace initiatorSpace;
  private final Dns delegate;
  private final URL requestUrl;

  AddressSpaceValidatingDns(final AddressSpace initiatorSpace, final Dns delegate, final URL requestUrl) {
    this.initiatorSpace = Objects.requireNonNull(initiatorSpace, "initiatorSpace");
    this.delegate = delegate != null ? delegate : Dns.SYSTEM;
    this.requestUrl = requestUrl;
  }

  @Override
  public List<InetAddress> lookup(final String hostname) throws UnknownHostException {
    final AddressSpace hostSpace = AddressSpace.classifyHost(hostname);
    if (hostSpace.isMoreLocalThan(this.initiatorSpace)) {
      throw blockedException(hostSpace);
    }
    final List<InetAddress> addresses = this.delegate.lookup(hostname);
    for (final InetAddress address : addresses) {
      if (!LocalAccessPolicy.isResolvedAddressAllowed(this.initiatorSpace, address)) {
        throw blockedException(AddressSpace.classify(address));
      }
    }
    return addresses;
  }

  private UnknownHostException blockedException(final AddressSpace targetSpace) {
    final LocalAccessBlockedException blocked = new LocalAccessBlockedException(
        this.requestUrl, this.initiatorSpace, targetSpace);
    final UnknownHostException uhe = new UnknownHostException(blocked.getMessage());
    uhe.initCause(blocked);
    return uhe;
  }
}
