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

import java.awt.Color;
import java.util.Locale;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.util.gui.ColorFactory;

/**
 * Parses SVG paint and color values, delegating named/hex/rgb colors to
 * {@link ColorFactory}.
 */
public final class SvgColorParser {

  public enum Kind {
    NONE,
    CURRENT_COLOR,
    INHERIT,
    COLOR
  }

  public record PaintValue(Kind kind, @Nullable Color color) {
    public static final PaintValue NONE = new PaintValue(Kind.NONE, null);
    public static final PaintValue CURRENT_COLOR = new PaintValue(Kind.CURRENT_COLOR, null);
    public static final PaintValue INHERIT = new PaintValue(Kind.INHERIT, null);

    public static PaintValue ofColor(final Color color) {
      return new PaintValue(Kind.COLOR, color);
    }
  }

  private SvgColorParser() {
  }

  /**
   * Parses an SVG paint value ({@code fill} / {@code stroke}). Unimplemented
   * {@code url(...)} paint servers degrade gracefully to their fallback paint
   * or {@link PaintValue#NONE}.
   */
  public static @Nullable PaintValue parsePaint(final @Nullable String raw) {
    if (raw == null) {
      return null;
    }
    final String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    final String lower = trimmed.toLowerCase(Locale.ROOT);
    if ("none".equals(lower)) {
      return PaintValue.NONE;
    }
    if ("currentcolor".equals(lower)) {
      return PaintValue.CURRENT_COLOR;
    }
    if ("inherit".equals(lower)) {
      return PaintValue.INHERIT;
    }
    if (lower.startsWith("url(")) {
      final int closeParen = trimmed.indexOf(')');
      if (closeParen < 0) {
        return null;
      }
      final String fallback = trimmed.substring(closeParen + 1).trim();
      if (fallback.isEmpty() || fallback.toLowerCase(Locale.ROOT).startsWith("url(")) {
        return PaintValue.NONE;
      }
      final PaintValue parsedFallback = parsePaint(fallback);
      return parsedFallback == null ? PaintValue.NONE : parsedFallback;
    }

    final Color color = parseColor(trimmed);
    return color == null ? null : PaintValue.ofColor(color);
  }

  /**
   * Parses an SVG color specification using {@link ColorFactory}, checking
   * {@link ColorFactory#isColor(String)} first to avoid warning logs on invalid
   * values.
   */
  public static @Nullable Color parseColor(final @Nullable String raw) {
    if (raw == null) {
      return null;
    }
    final String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    final ColorFactory factory = ColorFactory.getInstance();
    if (!factory.isColor(trimmed)) {
      return null;
    }
    return factory.getColor(trimmed);
  }
}
