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

import java.awt.geom.AffineTransform;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Immutable SVG {@code viewBox} and {@code preserveAspectRatio} model with
 * viewport transform calculation.
 */
public record SvgViewBox(double minX, double minY, double width, double height) {

  public enum Align {
    NONE,
    X_MIN_Y_MIN,
    X_MID_Y_MIN,
    X_MAX_Y_MIN,
    X_MIN_Y_MID,
    X_MID_Y_MID,
    X_MAX_Y_MID,
    X_MIN_Y_MAX,
    X_MID_Y_MAX,
    X_MAX_Y_MAX
  }

  public enum MeetOrSlice {
    MEET,
    SLICE
  }

  public record PreserveAspectRatio(Align align, MeetOrSlice meetOrSlice) {
    public static final PreserveAspectRatio DEFAULT = new PreserveAspectRatio(Align.X_MID_Y_MID, MeetOrSlice.MEET);
  }

  public boolean isEmpty() {
    return this.width <= 0.0 || this.height <= 0.0;
  }

  /**
   * Parses an SVG {@code viewBox} string of four {@code comma-wsp}-separated
   * numbers. Negative width or height or trailing tokens return {@code null};
   * zero width or height is returned so {@link #isEmpty()} can suppress
   * rendering.
   */
  public static @Nullable SvgViewBox parseViewBox(final @Nullable String raw) {
    if (raw == null) {
      return null;
    }
    final SvgNumberScanner scanner = new SvgNumberScanner(raw);
    scanner.skipWhitespace();
    if (!scanner.hasMore()) {
      return null;
    }

    final double minX = scanner.readNumber();
    if (!Double.isFinite(minX)) {
      return null;
    }
    scanner.skipCommaWhitespace();
    final double minY = scanner.readNumber();
    if (!Double.isFinite(minY)) {
      return null;
    }
    scanner.skipCommaWhitespace();
    final double width = scanner.readNumber();
    if (!Double.isFinite(width) || width < 0.0) {
      return null;
    }
    scanner.skipCommaWhitespace();
    final double height = scanner.readNumber();
    if (!Double.isFinite(height) || height < 0.0) {
      return null;
    }
    scanner.skipWhitespace();
    if (scanner.hasMore()) {
      return null;
    }
    return new SvgViewBox(minX, minY, width, height);
  }

  /**
   * Parses an SVG {@code preserveAspectRatio} attribute, ignoring an optional
   * leading {@code defer} token and falling back to
   * {@link PreserveAspectRatio#DEFAULT} on invalid or missing input.
   */
  public static PreserveAspectRatio parsePreserveAspectRatio(final @Nullable String raw) {
    if (raw == null) {
      return PreserveAspectRatio.DEFAULT;
    }
    final String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return PreserveAspectRatio.DEFAULT;
    }
    final String[] tokens = trimmed.split("[\\s]+");
    int idx = 0;
    if ("defer".equals(tokens[idx])) {
      idx++;
      if (idx >= tokens.length) {
        return PreserveAspectRatio.DEFAULT;
      }
    }

    final Align align = parseAlign(tokens[idx]);
    if (align == null) {
      return PreserveAspectRatio.DEFAULT;
    }
    idx++;

    MeetOrSlice meetOrSlice = MeetOrSlice.MEET;
    if (idx < tokens.length) {
      if (align == Align.NONE) {
        // Optional meet/slice after 'none' is ignored; invalid extra tokens fall back.
        if (!"meet".equals(tokens[idx]) && !"slice".equals(tokens[idx])) {
          return PreserveAspectRatio.DEFAULT;
        }
        idx++;
      } else {
        if ("meet".equals(tokens[idx])) {
          meetOrSlice = MeetOrSlice.MEET;
          idx++;
        } else if ("slice".equals(tokens[idx])) {
          meetOrSlice = MeetOrSlice.SLICE;
          idx++;
        } else {
          return PreserveAspectRatio.DEFAULT;
        }
      }
    }

    if (idx != tokens.length) {
      return PreserveAspectRatio.DEFAULT;
    }
    return new PreserveAspectRatio(align, meetOrSlice);
  }

  /**
   * Computes the {@link AffineTransform} mapping this {@code viewBox} into a
   * viewport of {@code (0, 0, viewportWidth, viewportHeight)}.
   */
  public AffineTransform computeTransform(
      final double viewportWidth,
      final double viewportHeight,
      final PreserveAspectRatio par) {
    if (isEmpty() || viewportWidth <= 0.0 || viewportHeight <= 0.0) {
      return new AffineTransform();
    }
    final PreserveAspectRatio effective = par == null ? PreserveAspectRatio.DEFAULT : par;
    double sx = viewportWidth / this.width;
    double sy = viewportHeight / this.height;
    final Align align = effective.align();
    if (align == Align.NONE) {
      return new AffineTransform(sx, 0.0, 0.0, sy, -this.minX * sx, -this.minY * sy);
    }

    final double s = effective.meetOrSlice() == MeetOrSlice.MEET ? Math.min(sx, sy) : Math.max(sx, sy);
    sx = s;
    sy = s;

    final double tx = switch (align) {
      case X_MIN_Y_MIN, X_MIN_Y_MID, X_MIN_Y_MAX -> 0.0;
      case X_MID_Y_MIN, X_MID_Y_MID, X_MID_Y_MAX -> (viewportWidth - this.width * s) / 2.0;
      case X_MAX_Y_MIN, X_MAX_Y_MID, X_MAX_Y_MAX -> viewportWidth - this.width * s;
      case NONE -> 0.0;
    };

    final double ty = switch (align) {
      case X_MIN_Y_MIN, X_MID_Y_MIN, X_MAX_Y_MIN -> 0.0;
      case X_MIN_Y_MID, X_MID_Y_MID, X_MAX_Y_MID -> (viewportHeight - this.height * s) / 2.0;
      case X_MIN_Y_MAX, X_MID_Y_MAX, X_MAX_Y_MAX -> viewportHeight - this.height * s;
      case NONE -> 0.0;
    };

    return new AffineTransform(sx, 0.0, 0.0, sy, tx - this.minX * sx, ty - this.minY * sy);
  }

  private static @Nullable Align parseAlign(final String token) {
    return switch (token) {
      case "none" -> Align.NONE;
      case "xMinYMin" -> Align.X_MIN_Y_MIN;
      case "xMidYMin" -> Align.X_MID_Y_MIN;
      case "xMaxYMin" -> Align.X_MAX_Y_MIN;
      case "xMinYMid" -> Align.X_MIN_Y_MID;
      case "xMidYMid" -> Align.X_MID_Y_MID;
      case "xMaxYMid" -> Align.X_MAX_Y_MID;
      case "xMinYMax" -> Align.X_MIN_Y_MAX;
      case "xMidYMax" -> Align.X_MID_Y_MAX;
      case "xMaxYMax" -> Align.X_MAX_Y_MAX;
      default -> null;
    };
  }
}
