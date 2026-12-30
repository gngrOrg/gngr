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

import java.io.IOException;
import java.net.URL;

/**
 * Thrown when a request or navigation is denied because it crosses from a
 * less-local {@link AddressSpace} into a more-local one.
 */
public final class LocalAccessBlockedException extends IOException {
  private static final long serialVersionUID = 1L;

  private final URL targetUrl;
  private final AddressSpace initiatorSpace;
  private final AddressSpace targetSpace;

  public LocalAccessBlockedException(final URL targetUrl, final AddressSpace initiatorSpace, final AddressSpace targetSpace) {
    super("Blocked access from " + initiatorSpace + " context to local target (" + targetSpace + "): " + targetUrl);
    this.targetUrl = targetUrl;
    this.initiatorSpace = initiatorSpace;
    this.targetSpace = targetSpace;
  }

  public URL getTargetUrl() {
    return this.targetUrl;
  }

  public AddressSpace getInitiatorSpace() {
    return this.initiatorSpace;
  }

  public AddressSpace getTargetSpace() {
    return this.targetSpace;
  }
}
