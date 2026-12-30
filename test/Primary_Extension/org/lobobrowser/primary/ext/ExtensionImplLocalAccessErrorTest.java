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
package org.lobobrowser.primary.ext;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;

import org.junit.jupiter.api.Test;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.request.ErrorClientletResponse;
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.security.LocalAccessBlockedException;
import org.lobobrowser.ua.RequestType;

class ExtensionImplLocalAccessErrorTest {

  @Test
  void rendersClearNonClickableMessageForDirectLocalAccessBlockedException() throws Exception {
    final URL targetUrl = new URL("http://127.0.0.1:8080/secret");
    final LocalAccessBlockedException blocked = new LocalAccessBlockedException(
        targetUrl, AddressSpace.PUBLIC, AddressSpace.LOOPBACK);
    final ErrorClientletResponse response = new ErrorClientletResponse(
        targetUrl, "GET", RequestType.PROGRAMMATIC, blocked);

    final String html = ExtensionImpl.getErrorHtml(response, blocked);

    assertTrue(html.contains("Access to a local or private network address from a non-local page was blocked for security."));
    assertTrue(html.contains("http://127.0.0.1:8080/secret"));
    assertFalse(html.contains("<a href="));
  }

  @Test
  void rendersClearNonClickableMessageForWrappedLocalAccessBlockedException() throws Exception {
    final URL targetUrl = new URL("http://192.168.1.1/admin");
    final LocalAccessBlockedException blocked = new LocalAccessBlockedException(
        targetUrl, AddressSpace.PUBLIC, AddressSpace.PRIVATE);
    final ClientletException wrapped = new ClientletException(blocked);
    final ErrorClientletResponse response = new ErrorClientletResponse(
        targetUrl, "GET", RequestType.PROGRAMMATIC, wrapped);

    final String html = ExtensionImpl.getErrorHtml(response, wrapped);

    assertTrue(html.contains("Access to a local or private network address from a non-local page was blocked for security."));
    assertTrue(html.contains("http://192.168.1.1/admin"));
    assertFalse(html.contains("<a href="));
  }
}
