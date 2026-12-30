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
import org.lobobrowser.security.LocalAccessPolicy.NavigationDecision;
import org.lobobrowser.ua.RequestType;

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

  @ParameterizedTest
  @CsvSource({
      "ADDRESS_BAR, true",
      "CHROME, true",
      "HISTORY, true",
      "SOFT_RELOAD, true",
      "HARD_RELOAD, true",
      "CLICK, false",
      "PROGRAMMATIC, false",
      "PROGRAMMATIC_FROM_CLICK, false",
      "OPEN_WINDOW, false",
      "OPEN_WINDOW_FROM_CLICK, false",
      "FRAME, false",
      "FORM, false",
      "DOWNLOAD, false",
      "ELEMENT, false",
      "NONE, false"
  })
  void classifiesBrowserInitiatedRequestTypes(final RequestType requestType, final boolean expected) {
    assertEquals(expected, LocalAccessPolicy.isBrowserInitiated(requestType));
  }

  @ParameterizedTest
  @CsvSource({
      // Browser-initiated request types always allowed regardless of initiator or target
      "PUBLIC, file:///etc/passwd, ADDRESS_BAR, true, GET, ALLOW",
      "PUBLIC, about:bookmarks, CHROME, true, GET, ALLOW",
      "PUBLIC, http://localhost:8000/, HISTORY, true, GET, ALLOW",
      "PUBLIC, http://192.168.1.1/, SOFT_RELOAD, true, GET, ALLOW",
      "PUBLIC, http://127.0.0.1/, HARD_RELOAD, true, GET, ALLOW",
      // BROWSER_INTERNAL initiator allows clicking links on about:bookmarks etc.
      "BROWSER_INTERNAL, file:///etc/passwd, CLICK, true, GET, ALLOW",
      "BROWSER_INTERNAL, http://localhost:8000/, CLICK, true, GET, ALLOW",
      "BROWSER_INTERNAL, http://192.168.1.1/, CLICK, true, GET, ALLOW",
      // PUBLIC initiator
      "PUBLIC, http://localhost:8000/, CLICK, true, GET, PROMPT_USER",
      "PUBLIC, https://127.0.0.1/, CLICK, true, GET, PROMPT_USER",
      "PUBLIC, http://192.168.1.1/, CLICK, true, GET, PROMPT_USER",
      "PUBLIC, http://169.254.169.254/latest, CLICK, true, GET, PROMPT_USER",
      "PUBLIC, file:///etc/passwd, CLICK, true, GET, BLOCK",
      "PUBLIC, about:bookmarks, CLICK, true, GET, BLOCK",
      "PUBLIC, res:/img.png, CLICK, true, GET, BLOCK",
      "PUBLIC, http://localhost:8000/, CLICK, false, GET, BLOCK",
      "PUBLIC, http://localhost:8000/, CLICK, true, POST, BLOCK",
      "PUBLIC, http://localhost:8000/, FORM, true, GET, BLOCK",
      "PUBLIC, http://localhost:8000/, FORM, true, POST, BLOCK",
      "PUBLIC, http://localhost:8000/, PROGRAMMATIC, true, GET, BLOCK",
      "PUBLIC, http://localhost:8000/, OPEN_WINDOW, true, GET, BLOCK",
      "PUBLIC, http://localhost:8000/, FRAME, false, GET, BLOCK",
      "PUBLIC, http://localhost:8000/, DOWNLOAD, true, GET, BLOCK",
      "PUBLIC, http://192.168.1.1/, PROGRAMMATIC, true, GET, BLOCK",
      "PUBLIC, file:///etc/passwd, PROGRAMMATIC, true, GET, BLOCK",
      "PUBLIC, about:blank, CLICK, true, GET, ALLOW",
      "PUBLIC, 'data:text/html,hi', CLICK, true, GET, ALLOW",
      // PRIVATE initiator
      "PRIVATE, http://127.0.0.1/, CLICK, true, GET, PROMPT_USER",
      "PRIVATE, http://127.0.0.1/, FORM, true, GET, BLOCK",
      "PRIVATE, http://127.0.0.1/, PROGRAMMATIC, true, GET, BLOCK",
      "PRIVATE, http://127.0.0.1/, FRAME, false, GET, BLOCK",
      "PRIVATE, http://192.168.1.20/, CLICK, true, GET, ALLOW",
      "PRIVATE, http://192.168.1.20/, FORM, true, POST, ALLOW",
      // LOOPBACK initiator
      "LOOPBACK, file:///etc/passwd, CLICK, true, GET, BLOCK",
      "LOOPBACK, http://127.0.0.1:9000/, CLICK, true, GET, ALLOW",
      "LOOPBACK, http://192.168.1.1/, CLICK, true, GET, ALLOW",
      // LOCAL_FILE initiator
      "LOCAL_FILE, file:///other.html, CLICK, true, GET, ALLOW",
      "LOCAL_FILE, about:bookmarks, CLICK, true, GET, BLOCK"
  })
  void evaluatesNavigationDecisionMatrix(final AddressSpace initiator, final String targetUrl,
      final RequestType requestType, final boolean isTopLevel, final String method,
      final NavigationDecision expected) throws Exception {
    assertEquals(expected, LocalAccessPolicy.evaluateNavigation(
        initiator, AddressSpaceTest.testUrl(targetUrl), requestType, isTopLevel, method));
  }
}
