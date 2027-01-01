/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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
package org.lobobrowser.svg.parse;

import java.awt.geom.Path2D;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Parses SVG {@code points} attributes for {@code <polyline>} and
 * {@code <polygon>} elements.
 */
public final class SvgPointsParser {

  private SvgPointsParser() {
  }

  /**
   * Parses coordinate pairs into a {@link Path2D.Double}, closing the path when
   * {@code close} is {@code true}. Truncates cleanly at any odd trailing
   * coordinate or malformed token, returning {@code null} if no complete pair
   * could be parsed.
   */
  public static Path2D.@Nullable Double parse(final @Nullable String raw, final boolean close) {
    if (raw == null) {
      return null;
    }
    final SvgNumberScanner scanner = new SvgNumberScanner(raw);
    final Path2D.Double path = new Path2D.Double();
    boolean hasPoints = false;

    while (scanner.hasMore()) {
      scanner.skipCommaWhitespace();
      if (!scanner.hasMore()) {
        break;
      }
      final double x = scanner.readNumber();
      if (!Double.isFinite(x)) {
        break;
      }
      scanner.skipCommaWhitespace();
      final double y = scanner.readNumber();
      if (!Double.isFinite(y)) {
        break;
      }
      if (!hasPoints) {
        path.moveTo(x, y);
        hasPoints = true;
      } else {
        path.lineTo(x, y);
      }
    }

    if (!hasPoints) {
      return null;
    }
    if (close) {
      path.closePath();
    }
    return path;
  }
}
