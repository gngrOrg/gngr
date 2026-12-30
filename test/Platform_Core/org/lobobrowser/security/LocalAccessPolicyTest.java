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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.URL;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LocalAccessPolicyTest {

  @ParameterizedTest
  @CsvSource({
      // PUBLIC initiator
      "PUBLIC, https://cdn.example.com/a.png, true",
      "PUBLIC, http://192.168.1.1/a.png, false",
      "PUBLIC, http://169.254.169.254/latest, false",
      "PUBLIC, http://localhost:8080/a.png, false",
      "PUBLIC, http://127.0.0.1:8080/a.png, false",
      "PUBLIC, file:///etc/passwd, false",
      "PUBLIC, about:blank, true",
      "PUBLIC, about:bookmarks, false",
      "PUBLIC, 'data:image/png;base64,abc', true",
      // PRIVATE initiator
      "PRIVATE, https://cdn.example.com/a.png, true",
      "PRIVATE, http://192.168.1.20/a.png, true",
      "PRIVATE, http://127.0.0.1/a.png, false",
      "PRIVATE, http://localhost/a.png, false",
      "PRIVATE, file:///etc/passwd, false",
      "PRIVATE, about:blank, true",
      "PRIVATE, about:bookmarks, false",
      "PRIVATE, 'data:text/css,body{}', true",
      // LOOPBACK initiator
      "LOOPBACK, https://cdn.example.com/a.png, true",
      "LOOPBACK, http://192.168.1.20/a.png, true",
      "LOOPBACK, http://127.0.0.1:9000/a.png, true",
      "LOOPBACK, http://localhost:9000/a.png, true",
      "LOOPBACK, file:///etc/passwd, false",
      "LOOPBACK, about:blank, true",
      "LOOPBACK, about:bookmarks, false",
      "LOOPBACK, 'data:image/png;base64,abc', true",
      // LOCAL_FILE initiator
      "LOCAL_FILE, https://cdn.example.com/a.png, true",
      "LOCAL_FILE, http://192.168.1.20/a.png, true",
      "LOCAL_FILE, http://127.0.0.1/a.png, true",
      "LOCAL_FILE, file:///etc/passwd, false",
      "LOCAL_FILE, res:/img.png, false",
      "LOCAL_FILE, about:blank, true",
      "LOCAL_FILE, about:bookmarks, false",
      "LOCAL_FILE, 'data:text/plain,hi', true",
      // BROWSER_INTERNAL initiator
      "BROWSER_INTERNAL, https://cdn.example.com/a.png, true",
      "BROWSER_INTERNAL, http://192.168.1.20/a.png, true",
      "BROWSER_INTERNAL, http://127.0.0.1/a.png, true",
      "BROWSER_INTERNAL, file:///etc/passwd, false",
      "BROWSER_INTERNAL, about:blank, true",
      "BROWSER_INTERNAL, about:bookmarks, false",
      "BROWSER_INTERNAL, 'data:text/plain,hi', true"
  })
  void checksSubresourceAccessMatrix(final AddressSpace initiator, final String targetUrl, final boolean expected)
      throws Exception {
    assertEquals(expected, LocalAccessPolicy.isSubresourceAllowed(initiator, AddressSpaceTest.testUrl(targetUrl)));
  }

  @Test
  void checksResolvedAddressAllowed() throws Exception {
    final InetAddress publicIp = InetAddress.getByAddress(new byte[] { 93, (byte) 184, (byte) 216, 34 });
    final InetAddress privateIp = InetAddress.getByAddress(new byte[] { (byte) 192, (byte) 168, 1, 1 });
    final InetAddress loopbackIp = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });

    assertTrue(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PUBLIC, publicIp));
    assertFalse(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PUBLIC, privateIp));
    assertFalse(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PUBLIC, loopbackIp));

    assertTrue(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PRIVATE, publicIp));
    assertTrue(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PRIVATE, privateIp));
    assertFalse(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PRIVATE, loopbackIp));

    assertTrue(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.LOOPBACK, publicIp));
    assertTrue(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.LOOPBACK, privateIp));
    assertTrue(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.LOOPBACK, loopbackIp));

    assertFalse(LocalAccessPolicy.isResolvedAddressAllowed(AddressSpace.PUBLIC, null));
  }

  @Test
  void checksRedirectAllowed() throws Exception {
    final URL httpPublic = new URL("http://example.com/start");
    final URL httpsPublic = new URL("https://example.com/start");
    final URL httpLoopback = new URL("http://127.0.0.1:8080/target");
    final URL httpPrivate = new URL("http://192.168.1.1/target");
    final URL fileUrl = new URL("file:///etc/passwd");
    final URL aboutBookmarks = AddressSpaceTest.testUrl("about:bookmarks");
    final URL dataUrl = AddressSpaceTest.testUrl("data:text/html,hi");

    // Scheme downgrades/escapes are always blocked from HTTP(S).
    assertFalse(LocalAccessPolicy.isRedirectAllowed(AddressSpace.BROWSER_INTERNAL, httpPublic, fileUrl));
    assertFalse(LocalAccessPolicy.isRedirectAllowed(AddressSpace.BROWSER_INTERNAL, httpsPublic, aboutBookmarks));
    assertFalse(LocalAccessPolicy.isRedirectAllowed(AddressSpace.BROWSER_INTERNAL, httpPublic, dataUrl));

    // Upward address-space redirects are blocked.
    assertFalse(LocalAccessPolicy.isRedirectAllowed(AddressSpace.PUBLIC, httpPublic, httpLoopback));
    assertFalse(LocalAccessPolicy.isRedirectAllowed(AddressSpace.PUBLIC, httpPublic, httpPrivate));
    assertFalse(LocalAccessPolicy.isRedirectAllowed(AddressSpace.PRIVATE, httpPrivate, httpLoopback));

    // Same-space and downward HTTP(S) redirects are permitted.
    assertTrue(LocalAccessPolicy.isRedirectAllowed(AddressSpace.PUBLIC, httpPublic, httpsPublic));
    assertTrue(LocalAccessPolicy.isRedirectAllowed(AddressSpace.PRIVATE, httpPrivate, httpPublic));
    assertTrue(LocalAccessPolicy.isRedirectAllowed(AddressSpace.LOOPBACK, httpLoopback, httpLoopback));
    assertTrue(LocalAccessPolicy.isRedirectAllowed(AddressSpace.LOOPBACK, httpLoopback, httpPrivate));
    assertTrue(LocalAccessPolicy.isRedirectAllowed(AddressSpace.LOOPBACK, httpLoopback, httpPublic));
  }
}
