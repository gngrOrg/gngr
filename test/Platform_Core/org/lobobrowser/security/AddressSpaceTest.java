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
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class AddressSpaceTest {

  private static final URLStreamHandler DUMMY_HANDLER = new URLStreamHandler() {
    @Override
    protected URLConnection openConnection(final URL u) {
      throw new UnsupportedOperationException("No network access in unit tests: " + u);
    }
  };

  static URL testUrl(final String spec) throws Exception {
    if (spec.startsWith("about:") || spec.startsWith("data:") || spec.startsWith("res:") || spec.startsWith("vc:")) {
      return new URL(null, spec, DUMMY_HANDLER);
    }
    return new URL(spec);
  }

  private static Stream<Arguments> inetAddresses() {
    return Stream.of(
        // Loopback & unspecified IPv4
        Arguments.of(new byte[] { 127, 0, 0, 1 }, AddressSpace.LOOPBACK),
        Arguments.of(new byte[] { 127, (byte) 255, (byte) 255, (byte) 254 }, AddressSpace.LOOPBACK),
        Arguments.of(new byte[] { 0, 0, 0, 0 }, AddressSpace.LOOPBACK),
        Arguments.of(new byte[] { 0, 1, 2, 3 }, AddressSpace.LOOPBACK),
        // Loopback & unspecified IPv6 + IPv4-mapped
        Arguments.of(ipv6(0, 0, 0, 0, 0, 0, 0, 1), AddressSpace.LOOPBACK),
        Arguments.of(ipv6(0, 0, 0, 0, 0, 0, 0, 0), AddressSpace.LOOPBACK),
        Arguments.of(ipv4Mapped(127, 0, 0, 1), AddressSpace.LOOPBACK),
        Arguments.of(ipv4Mapped(0, 0, 0, 0), AddressSpace.LOOPBACK),
        // Private / link-local / CGNAT IPv4
        Arguments.of(new byte[] { 10, 0, 0, 1 }, AddressSpace.PRIVATE),
        Arguments.of(new byte[] { (byte) 172, 16, 0, 1 }, AddressSpace.PRIVATE),
        Arguments.of(new byte[] { (byte) 172, 31, (byte) 255, (byte) 254 }, AddressSpace.PRIVATE),
        Arguments.of(new byte[] { (byte) 192, (byte) 168, 1, 1 }, AddressSpace.PRIVATE),
        Arguments.of(new byte[] { (byte) 169, (byte) 254, (byte) 169, (byte) 254 }, AddressSpace.PRIVATE),
        Arguments.of(new byte[] { 100, 64, 0, 1 }, AddressSpace.PRIVATE),
        Arguments.of(new byte[] { 100, 127, (byte) 255, (byte) 254 }, AddressSpace.PRIVATE),
        // Private / ULA / link-local / site-local IPv6 + IPv4-mapped
        Arguments.of(ipv6(0xFC00, 0, 0, 0, 0, 0, 0, 1), AddressSpace.PRIVATE),
        Arguments.of(ipv6(0xFD12, 0x3456, 0, 0, 0, 0, 0, 1), AddressSpace.PRIVATE),
        Arguments.of(ipv6(0xFE80, 0, 0, 0, 0, 0, 0, 1), AddressSpace.PRIVATE),
        Arguments.of(ipv6(0xFEC0, 0, 0, 0, 0, 0, 0, 1), AddressSpace.PRIVATE),
        Arguments.of(ipv4Mapped(192, 168, 1, 1), AddressSpace.PRIVATE),
        Arguments.of(ipv4Mapped(169, 254, 169, 254), AddressSpace.PRIVATE),
        // Public IPv4 / IPv6 / IPv4-mapped
        Arguments.of(new byte[] { 93, (byte) 184, (byte) 216, 34 }, AddressSpace.PUBLIC),
        Arguments.of(new byte[] { 8, 8, 8, 8 }, AddressSpace.PUBLIC),
        Arguments.of(new byte[] { (byte) 172, 15, (byte) 255, (byte) 255 }, AddressSpace.PUBLIC),
        Arguments.of(new byte[] { (byte) 172, 32, 0, 1 }, AddressSpace.PUBLIC),
        Arguments.of(new byte[] { 100, 63, (byte) 255, (byte) 255 }, AddressSpace.PUBLIC),
        Arguments.of(new byte[] { 100, (byte) 128, 0, 1 }, AddressSpace.PUBLIC),
        Arguments.of(ipv6(0x2001, 0x4860, 0x4860, 0, 0, 0, 0, 0x8888), AddressSpace.PUBLIC),
        Arguments.of(ipv4Mapped(8, 8, 8, 8), AddressSpace.PUBLIC));
  }

  @ParameterizedTest
  @MethodSource("inetAddresses")
  void classifiesInetAddresses(final byte[] bytes, final AddressSpace expected) throws Exception {
    final InetAddress address = InetAddress.getByAddress(bytes);
    assertEquals(expected, AddressSpace.classify(address));
  }

  @Test
  void classifiesRawIpv4MappedIpv6BytesWithoutUnwrapping() {
    assertEquals(AddressSpace.LOOPBACK, AddressSpace.classifyIpv6(ipv4Mapped(127, 0, 0, 1)));
    assertEquals(AddressSpace.LOOPBACK, AddressSpace.classifyIpv6(ipv4Mapped(0, 0, 0, 0)));
    assertEquals(AddressSpace.PRIVATE, AddressSpace.classifyIpv6(ipv4Mapped(192, 168, 1, 1)));
    assertEquals(AddressSpace.PRIVATE, AddressSpace.classifyIpv6(ipv4Mapped(169, 254, 169, 254)));
    assertEquals(AddressSpace.PUBLIC, AddressSpace.classifyIpv6(ipv4Mapped(8, 8, 8, 8)));
  }

  @ParameterizedTest
  @CsvSource({
      "http://localhost/, LOOPBACK",
      "http://LOCALHOST./, LOOPBACK",
      "https://sub.localhost:8443/app, LOOPBACK",
      "http://printer.local/, PRIVATE",
      "http://127.0.0.1/, LOOPBACK",
      "http://127.1/, LOOPBACK",
      "http://2130706433/, LOOPBACK",
      "http://0x7f000001/, LOOPBACK",
      "http://0177.0.0.1/, LOOPBACK",
      "http://0.0.0.0/, LOOPBACK",
      "http://0/, LOOPBACK",
      "http://[::1]/, LOOPBACK",
      "http://[::]/, LOOPBACK",
      "http://[::ffff:127.0.0.1]/, LOOPBACK",
      "http://[fe80::1%eth0]/, PRIVATE",
      "http://192.168.1.1/, PRIVATE",
      "http://169.254.169.254/latest, PRIVATE",
      "https://example.com/, PUBLIC",
      "https://123.example.com/, PUBLIC",
      "https://0x1.example.com/, PUBLIC",
      "http://08.0.0.1/, PUBLIC",
      "file:///etc/passwd, LOCAL_FILE",
      "jar:file:///tmp/a.jar!/b, LOCAL_FILE",
      "res:/img.png, LOCAL_FILE",
      "vc:/1, LOCAL_FILE",
      "about:bookmarks, BROWSER_INTERNAL",
      "about:welcome, BROWSER_INTERNAL",
      "about:java-properties, BROWSER_INTERNAL",
      "about:blank, PUBLIC",
      "'data:text/html,hi', PUBLIC"
  })
  void classifiesUrls(final String urlText, final AddressSpace expected) throws Exception {
    assertEquals(expected, AddressSpace.classifyUrl(testUrl(urlText)));
  }

  @ParameterizedTest
  @CsvSource({
      "PUBLIC",
      "PRIVATE",
      "LOOPBACK",
      "LOCAL_FILE",
      "BROWSER_INTERNAL"
  })
  void aboutBlankAndDataInheritInitiatorSpace(final AddressSpace inherited) throws Exception {
    assertEquals(inherited, AddressSpace.classifyUrl(testUrl("about:blank"), inherited));
    assertEquals(inherited, AddressSpace.classifyUrl(testUrl("data:text/html,hi"), inherited));
  }

  @Test
  void aboutBlankAndDataDefaultToPublicWhenNoInheritedSpace() throws Exception {
    assertEquals(AddressSpace.PUBLIC, AddressSpace.classifyUrl(testUrl("about:blank"), null));
    assertEquals(AddressSpace.PUBLIC, AddressSpace.classifyUrl(testUrl("data:text/html,hi"), null));
  }

  @Test
  void comparesLocalityAndSelectsStricterSpace() {
    assertTrue(AddressSpace.PRIVATE.isMoreLocalThan(AddressSpace.PUBLIC));
    assertTrue(AddressSpace.LOOPBACK.isMoreLocalThan(AddressSpace.PRIVATE));
    assertTrue(AddressSpace.LOCAL_FILE.isMoreLocalThan(AddressSpace.LOOPBACK));
    assertTrue(AddressSpace.BROWSER_INTERNAL.isMoreLocalThan(AddressSpace.LOCAL_FILE));
    assertFalse(AddressSpace.PUBLIC.isMoreLocalThan(AddressSpace.PUBLIC));
    assertFalse(AddressSpace.PRIVATE.isMoreLocalThan(AddressSpace.LOOPBACK));
    assertTrue(AddressSpace.PRIVATE.isMoreLocalThan(null));

    assertEquals(AddressSpace.PUBLIC, AddressSpace.stricter(AddressSpace.PUBLIC, AddressSpace.LOOPBACK));
    assertEquals(AddressSpace.PRIVATE, AddressSpace.stricter(AddressSpace.LOOPBACK, AddressSpace.PRIVATE));
    assertEquals(AddressSpace.PUBLIC, AddressSpace.stricter(null, AddressSpace.PRIVATE));
  }

  private static byte[] ipv6(final int... groups) {
    final byte[] bytes = new byte[16];
    for (int i = 0; i < 8; i++) {
      bytes[i * 2] = (byte) ((groups[i] >>> 8) & 0xFF);
      bytes[(i * 2) + 1] = (byte) (groups[i] & 0xFF);
    }
    return bytes;
  }

  private static byte[] ipv4Mapped(final int a, final int b, final int c, final int d) {
    return new byte[] {
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 0xFF, (byte) 0xFF,
        (byte) a, (byte) b, (byte) c, (byte) d
    };
  }
}
