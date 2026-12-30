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
import java.util.Objects;

/**
 * Monotonic address-space classification used to prevent less-local content
 * from accessing more-local resources.
 * <p>
 * All host classification is strictly in-memory and never performs DNS lookups.
 */
public enum AddressSpace {
  PUBLIC(0),
  PRIVATE(1),
  LOOPBACK(2),
  LOCAL_FILE(3),
  BROWSER_INTERNAL(4);

  private final int localityRank;

  AddressSpace(final int localityRank) {
    this.localityRank = localityRank;
  }

  /**
   * Returns {@code true} if {@code this} address space is strictly more local
   * than {@code other}. A {@code null} {@code other} is treated as
   * {@link #PUBLIC}.
   */
  public boolean isMoreLocalThan(final AddressSpace other) {
    final AddressSpace effectiveOther = other != null ? other : PUBLIC;
    return this.localityRank > effectiveOther.localityRank;
  }

  /**
   * Returns the stricter (less-local) of the two address spaces. A {@code null}
   * argument is treated as {@link #PUBLIC}.
   */
  public static AddressSpace stricter(final AddressSpace a, final AddressSpace b) {
    final AddressSpace effectiveA = a != null ? a : PUBLIC;
    final AddressSpace effectiveB = b != null ? b : PUBLIC;
    return effectiveA.localityRank <= effectiveB.localityRank ? effectiveA : effectiveB;
  }

  /**
   * Classifies a resolved {@link InetAddress} into an {@link AddressSpace}.
   */
  public static AddressSpace classify(final InetAddress address) {
    Objects.requireNonNull(address, "address");
    final byte[] bytes = address.getAddress();
    if (bytes.length == 4) {
      return classifyIpv4(bytes, 0);
    }
    if (bytes.length == 16) {
      return classifyIpv6(bytes);
    }
    return LOCAL_FILE;
  }

  static AddressSpace classifyIpv4(final byte[] bytes) {
    return classifyIpv4(bytes, 0);
  }

  private static AddressSpace classifyIpv4(final byte[] bytes, final int offset) {
    final int b0 = bytes[offset] & 0xFF;
    final int b1 = bytes[offset + 1] & 0xFF;
    if ((b0 == 0) || (b0 == 127)) {
      return LOOPBACK;
    }
    if (b0 == 10) {
      return PRIVATE;
    }
    if ((b0 == 172) && ((b1 & 0xF0) == 16)) {
      return PRIVATE;
    }
    if ((b0 == 192) && (b1 == 168)) {
      return PRIVATE;
    }
    if ((b0 == 169) && (b1 == 254)) {
      return PRIVATE;
    }
    if ((b0 == 100) && ((b1 & 0xC0) == 64)) {
      return PRIVATE;
    }
    return PUBLIC;
  }

  static AddressSpace classifyIpv6(final byte[] bytes) {
    boolean allZero = true;
    for (int i = 0; i < 16; i++) {
      if (bytes[i] != 0) {
        allZero = false;
        break;
      }
    }
    if (allZero) {
      return LOOPBACK;
    }

    boolean loopback = true;
    for (int i = 0; i < 15; i++) {
      if (bytes[i] != 0) {
        loopback = false;
        break;
      }
    }
    if (loopback && ((bytes[15] & 0xFF) == 1)) {
      return LOOPBACK;
    }

    boolean ipv4Mapped = true;
    for (int i = 0; i < 10; i++) {
      if (bytes[i] != 0) {
        ipv4Mapped = false;
        break;
      }
    }
    if (ipv4Mapped && ((bytes[10] & 0xFF) == 0xFF) && ((bytes[11] & 0xFF) == 0xFF)) {
      return classifyIpv4(bytes, 12);
    }

    final int b0 = bytes[0] & 0xFF;
    final int b1 = bytes[1] & 0xFF;
    if ((b0 & 0xFE) == 0xFC) {
      return PRIVATE;
    }
    if ((b0 == 0xFE) && ((b1 & 0xC0) == 0x80)) {
      return PRIVATE;
    }
    if ((b0 == 0xFE) && ((b1 & 0xC0) == 0xC0)) {
      return PRIVATE;
    }
    return PUBLIC;
  }

  /**
   * Classifies a {@link URL} without an inherited initiator address space.
   */
  public static AddressSpace classifyUrl(final URL url) {
    return classifyUrl(url, null);
  }

  /**
   * Classifies a {@link URL}, allowing {@code about:blank} and {@code data:}
   * URLs to inherit {@code inheritedSpace} (defaulting to {@link #PUBLIC}).
   */
  public static AddressSpace classifyUrl(final URL url, final AddressSpace inheritedSpace) {
    if (url == null) {
      return inheritedSpace != null ? inheritedSpace : PUBLIC;
    }
    final String protocolRaw = url.getProtocol();
    final String protocol = protocolRaw == null ? "" : protocolRaw.toLowerCase(Locale.ROOT);
    if ("data".equals(protocol)) {
      return inheritedSpace != null ? inheritedSpace : PUBLIC;
    }
    if ("about".equals(protocol)) {
      if (isAboutBlank(url)) {
        return inheritedSpace != null ? inheritedSpace : PUBLIC;
      }
      return BROWSER_INTERNAL;
    }
    if ("http".equals(protocol) || "https".equals(protocol)) {
      return classifyHost(url.getHost());
    }
    return LOCAL_FILE;
  }

  static boolean isAboutBlank(final URL url) {
    if (url == null) {
      return false;
    }
    final String protocol = url.getProtocol();
    if ((protocol == null) || !"about".equalsIgnoreCase(protocol)) {
      return false;
    }
    if ("about:blank".equalsIgnoreCase(url.toExternalForm())) {
      return true;
    }
    final String host = url.getHost();
    final String query = url.getQuery();
    final String path = url.getPath();
    return ((host == null) || host.isEmpty())
        && ((query == null) || query.isEmpty())
        && "blank".equalsIgnoreCase(path);
  }

  /**
   * Classifies an HTTP(S) host string purely in memory without DNS lookups.
   */
  public static AddressSpace classifyHost(final String rawHost) {
    if ((rawHost == null) || rawHost.isBlank()) {
      return LOCAL_FILE;
    }
    String host = rawHost.trim().toLowerCase(Locale.ROOT);
    if (host.startsWith("[") && host.endsWith("]") && (host.length() >= 2)) {
      host = host.substring(1, host.length() - 1);
    }
    final int zoneIdx = host.indexOf('%');
    if (zoneIdx >= 0) {
      host = host.substring(0, zoneIdx);
    }
    while (host.endsWith(".")) {
      host = host.substring(0, host.length() - 1);
    }
    if (host.isEmpty()) {
      return LOCAL_FILE;
    }
    if ("localhost".equals(host) || host.endsWith(".localhost")) {
      return LOOPBACK;
    }
    if (host.endsWith(".local")) {
      return PRIVATE;
    }
    if (host.indexOf(':') >= 0) {
      final byte[] ipv6 = parseIpv6Literal(host);
      return ipv6 != null ? classifyIpv6(ipv6) : LOCAL_FILE;
    }
    final byte[] ipv4 = parseIpv4Literal(host);
    if (ipv4 != null) {
      return classifyIpv4(ipv4, 0);
    }
    return PUBLIC;
  }

  private static byte[] parseIpv4Literal(final String host) {
    final String[] parts = host.split("\\.", -1);
    if ((parts.length < 1) || (parts.length > 4)) {
      return null;
    }
    final long[] values = new long[parts.length];
    for (int i = 0; i < parts.length; i++) {
      final long parsed = parseIpv4Part(parts[i]);
      if (parsed < 0) {
        return null;
      }
      values[i] = parsed;
    }
    for (int i = 0; i < parts.length - 1; i++) {
      if (values[i] > 255L) {
        return null;
      }
    }
    final int lastPartBits = 8 * (5 - parts.length);
    final long maxLastValue = (1L << lastPartBits) - 1L;
    final long lastValue = values[parts.length - 1];
    if (lastValue > maxLastValue) {
      return null;
    }

    long combined = lastValue;
    for (int i = 0; i < parts.length - 1; i++) {
      final int shift = 8 * (3 - i);
      combined |= values[i] << shift;
    }
    return new byte[] {
        (byte) ((combined >>> 24) & 0xFFL),
        (byte) ((combined >>> 16) & 0xFFL),
        (byte) ((combined >>> 8) & 0xFFL),
        (byte) (combined & 0xFFL)
    };
  }

  private static long parseIpv4Part(final String part) {
    if (part.isEmpty()) {
      return -1L;
    }
    final int radix;
    final int startIdx;
    if ((part.length() >= 2) && (part.charAt(0) == '0') && ((part.charAt(1) == 'x') || (part.charAt(1) == 'X'))) {
      radix = 16;
      startIdx = 2;
      if (startIdx >= part.length()) {
        return -1L;
      }
    } else if ((part.length() >= 2) && (part.charAt(0) == '0')) {
      radix = 8;
      startIdx = 1;
    } else {
      radix = 10;
      startIdx = 0;
    }
    long value = 0L;
    for (int i = startIdx; i < part.length(); i++) {
      final char c = part.charAt(i);
      final int digit = Character.digit(c, radix);
      if (digit < 0) {
        return -1L;
      }
      if (value > ((0xFFFFFFFFL - digit) / radix)) {
        return -1L;
      }
      value = (value * radix) + digit;
    }
    return value;
  }

  private static byte[] parseIpv6Literal(final String host) {
    if (host.isEmpty()) {
      return null;
    }
    final int doubleColonIdx = host.indexOf("::");
    if ((doubleColonIdx >= 0) && (host.indexOf("::", doubleColonIdx + 2) >= 0)) {
      return null;
    }

    final int[] leftGroups;
    final int[] rightGroups;
    if (doubleColonIdx >= 0) {
      final String left = host.substring(0, doubleColonIdx);
      final String right = host.substring(doubleColonIdx + 2);
      leftGroups = parseIpv6Side(left, false);
      if (leftGroups == null) {
        return null;
      }
      rightGroups = parseIpv6Side(right, true);
      if (rightGroups == null) {
        return null;
      }
      if ((leftGroups.length + rightGroups.length) >= 8) {
        return null;
      }
    } else {
      leftGroups = parseIpv6Side(host, true);
      if ((leftGroups == null) || (leftGroups.length != 8)) {
        return null;
      }
      rightGroups = new int[0];
    }

    final byte[] result = new byte[16];
    int groupIdx = 0;
    for (final int group : leftGroups) {
      result[groupIdx * 2] = (byte) ((group >>> 8) & 0xFF);
      result[(groupIdx * 2) + 1] = (byte) (group & 0xFF);
      groupIdx++;
    }
    groupIdx = 8 - rightGroups.length;
    for (final int group : rightGroups) {
      result[groupIdx * 2] = (byte) ((group >>> 8) & 0xFF);
      result[(groupIdx * 2) + 1] = (byte) (group & 0xFF);
      groupIdx++;
    }
    return result;
  }

  private static int[] parseIpv6Side(final String side, final boolean allowTrailingIpv4) {
    if (side.isEmpty()) {
      return new int[0];
    }
    final String[] tokens = side.split(":", -1);
    final int lastTokenIdx = tokens.length - 1;
    final boolean hasIpv4 = allowTrailingIpv4 && (tokens[lastTokenIdx].indexOf('.') >= 0);
    final int hexCount = hasIpv4 ? tokens.length - 1 : tokens.length;
    final int[] groups = new int[hexCount + (hasIpv4 ? 2 : 0)];
    for (int i = 0; i < hexCount; i++) {
      final int group = parseIpv6Group(tokens[i]);
      if (group < 0) {
        return null;
      }
      groups[i] = group;
    }
    if (hasIpv4) {
      final byte[] ipv4 = parseStrictDottedIpv4(tokens[lastTokenIdx]);
      if (ipv4 == null) {
        return null;
      }
      groups[hexCount] = ((ipv4[0] & 0xFF) << 8) | (ipv4[1] & 0xFF);
      groups[hexCount + 1] = ((ipv4[2] & 0xFF) << 8) | (ipv4[3] & 0xFF);
    }
    return groups;
  }

  private static int parseIpv6Group(final String token) {
    if (token.isEmpty() || (token.length() > 4)) {
      return -1;
    }
    int value = 0;
    for (int i = 0; i < token.length(); i++) {
      final int digit = Character.digit(token.charAt(i), 16);
      if (digit < 0) {
        return -1;
      }
      value = (value << 4) | digit;
    }
    return value;
  }

  private static byte[] parseStrictDottedIpv4(final String token) {
    final String[] parts = token.split("\\.", -1);
    if (parts.length != 4) {
      return null;
    }
    final byte[] bytes = new byte[4];
    for (int i = 0; i < 4; i++) {
      final String part = parts[i];
      if (part.isEmpty() || (part.length() > 3)) {
        return null;
      }
      if ((part.length() > 1) && (part.charAt(0) == '0')) {
        return null;
      }
      int value = 0;
      for (int j = 0; j < part.length(); j++) {
        final char c = part.charAt(j);
        if ((c < '0') || (c > '9')) {
          return null;
        }
        value = (value * 10) + (c - '0');
      }
      if (value > 255) {
        return null;
      }
      bytes[i] = (byte) value;
    }
    return bytes;
  }
}
