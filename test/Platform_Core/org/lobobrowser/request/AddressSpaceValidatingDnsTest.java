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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.InetAddress;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.security.LocalAccessBlockedException;

import okhttp3.Dns;

class AddressSpaceValidatingDnsTest {

  private static Stream<byte[]> nonPublicAddresses() {
    return Stream.of(
        new byte[] { 127, 0, 0, 1 },
        new byte[] { 0, 0, 0, 0 },
        new byte[] { (byte) 192, (byte) 168, 1, 1 },
        new byte[] { (byte) 169, (byte) 254, (byte) 169, (byte) 254 },
        new byte[] { 100, 64, 0, 1 },
        ipv6(0, 0, 0, 0, 0, 0, 0, 1),
        ipv6(0xFC00, 0, 0, 0, 0, 0, 0, 1),
        ipv6(0xFE80, 0, 0, 0, 0, 0, 0, 1));
  }

  @ParameterizedTest
  @MethodSource("nonPublicAddresses")
  void publicContextRejectsResolvedNonPublicAddresses(final byte[] bytes) throws Exception {
    final InetAddress resolved = InetAddress.getByAddress(bytes);
    final Dns delegate = hostname -> List.of(resolved);
    final AddressSpaceValidatingDns dns = new AddressSpaceValidatingDns(
        AddressSpace.PUBLIC, delegate, new URL("http://rebind.test/secret"));

    final UnknownHostException ex = assertThrows(UnknownHostException.class, () -> dns.lookup("rebind.test"));
    assertInstanceOf(LocalAccessBlockedException.class, ex.getCause());
  }

  @Test
  void publicContextRejectsMixedPublicAndLoopbackResults() throws Exception {
    final InetAddress publicIp = InetAddress.getByAddress(new byte[] { 93, (byte) 184, (byte) 216, 34 });
    final InetAddress loopbackIp = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
    final Dns delegate = hostname -> List.of(publicIp, loopbackIp);
    final AddressSpaceValidatingDns dns = new AddressSpaceValidatingDns(
        AddressSpace.PUBLIC, delegate, new URL("http://mixed.test/"));

    final UnknownHostException ex = assertThrows(UnknownHostException.class, () -> dns.lookup("mixed.test"));
    assertInstanceOf(LocalAccessBlockedException.class, ex.getCause());
  }

  @ParameterizedTest
  @ValueSource(strings = { "localhost", "sub.localhost", "printer.local" })
  void publicContextRejectsLiteralLocalHostnamesWithoutCallingDelegate(final String host) throws Exception {
    final AtomicInteger calls = new AtomicInteger();
    final Dns delegate = hostname -> {
      calls.incrementAndGet();
      return List.of();
    };
    final AddressSpaceValidatingDns dns = new AddressSpaceValidatingDns(
        AddressSpace.PUBLIC, delegate, new URL("http://" + host + "/"));

    final UnknownHostException ex = assertThrows(UnknownHostException.class, () -> dns.lookup(host));
    assertInstanceOf(LocalAccessBlockedException.class, ex.getCause());
    assertEquals(0, calls.get());
  }

  @Test
  void publicContextAllowsPublicIpv4AndIpv6() throws Exception {
    final InetAddress publicV4 = InetAddress.getByAddress(new byte[] { 93, (byte) 184, (byte) 216, 34 });
    final InetAddress publicV6 = InetAddress.getByAddress(ipv6(0x2001, 0x4860, 0x4860, 0, 0, 0, 0, 0x8888));
    final Dns delegate = hostname -> List.of(publicV4, publicV6);
    final AddressSpaceValidatingDns dns = new AddressSpaceValidatingDns(
        AddressSpace.PUBLIC, delegate, new URL("https://example.test/"));

    assertEquals(List.of(publicV4, publicV6), dns.lookup("example.test"));
  }

  @Test
  void privateContextAllowsPrivateAndPublicButRejectsLoopback() throws Exception {
    final InetAddress publicIp = InetAddress.getByAddress(new byte[] { 93, (byte) 184, (byte) 216, 34 });
    final InetAddress privateIp = InetAddress.getByAddress(new byte[] { (byte) 192, (byte) 168, 1, 1 });
    final InetAddress loopbackV4 = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
    final InetAddress loopbackV6 = InetAddress.getByAddress(ipv6(0, 0, 0, 0, 0, 0, 0, 1));

    final AddressSpaceValidatingDns allowedDns = new AddressSpaceValidatingDns(
        AddressSpace.PRIVATE, hostname -> List.of(privateIp, publicIp), new URL("http://lan.test/"));
    assertEquals(List.of(privateIp, publicIp), allowedDns.lookup("lan.test"));

    final AddressSpaceValidatingDns blockedV4 = new AddressSpaceValidatingDns(
        AddressSpace.PRIVATE, hostname -> List.of(loopbackV4), new URL("http://rebind.test/"));
    assertInstanceOf(LocalAccessBlockedException.class,
        assertThrows(UnknownHostException.class, () -> blockedV4.lookup("rebind.test")).getCause());

    final AddressSpaceValidatingDns blockedV6 = new AddressSpaceValidatingDns(
        AddressSpace.PRIVATE, hostname -> List.of(loopbackV6), new URL("http://rebind6.test/"));
    assertInstanceOf(LocalAccessBlockedException.class,
        assertThrows(UnknownHostException.class, () -> blockedV6.lookup("rebind6.test")).getCause());
  }

  @Test
  void loopbackContextAllowsLoopbackPrivateAndPublic() throws Exception {
    final InetAddress publicIp = InetAddress.getByAddress(new byte[] { 93, (byte) 184, (byte) 216, 34 });
    final InetAddress privateIp = InetAddress.getByAddress(new byte[] { (byte) 192, (byte) 168, 1, 1 });
    final InetAddress loopbackIp = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
    final List<InetAddress> all = List.of(loopbackIp, privateIp, publicIp);

    final AddressSpaceValidatingDns dns = new AddressSpaceValidatingDns(
        AddressSpace.LOOPBACK, hostname -> all, new URL("http://dev.test/"));
    assertEquals(all, dns.lookup("dev.test"));
  }

  private static byte[] ipv6(final int... groups) {
    final byte[] bytes = new byte[16];
    for (int i = 0; i < 8; i++) {
      bytes[i * 2] = (byte) ((groups[i] >>> 8) & 0xFF);
      bytes[(i * 2) + 1] = (byte) (groups[i] & 0xFF);
    }
    return bytes;
  }
}
