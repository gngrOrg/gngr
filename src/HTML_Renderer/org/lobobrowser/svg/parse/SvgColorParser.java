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
    COLOR,
    URL
  }

  public record PaintValue(
      Kind kind,
      @Nullable Color color,
      @Nullable String urlId,
      @Nullable PaintValue fallback) {
    public static final PaintValue NONE = new PaintValue(Kind.NONE, null, null, null);
    public static final PaintValue CURRENT_COLOR = new PaintValue(Kind.CURRENT_COLOR, null, null, null);
    public static final PaintValue INHERIT = new PaintValue(Kind.INHERIT, null, null, null);

    public static PaintValue ofColor(final Color color) {
      return new PaintValue(Kind.COLOR, color, null, null);
    }

    public static PaintValue ofUrl(final String urlId, final @Nullable PaintValue fallback) {
      return new PaintValue(Kind.URL, null, urlId, fallback);
    }
  }

  private SvgColorParser() {
  }

  /**
   * Parses an SVG paint value ({@code fill} / {@code stroke}), retaining
   * {@code url(#id)} fragment references and optional fallback paints.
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
      final String inner = unquote(trimmed.substring(4, closeParen).trim());
      final int hash = inner.indexOf('#');
      final String urlId = hash >= 0 ? inner.substring(hash + 1).trim() : "";

      final String fallbackText = trimmed.substring(closeParen + 1).trim();
      final PaintValue fallback;
      if (!fallbackText.isEmpty() && !fallbackText.toLowerCase(Locale.ROOT).startsWith("url(")) {
        fallback = parsePaint(fallbackText);
      } else {
        fallback = null;
      }

      if (!urlId.isEmpty()) {
        return PaintValue.ofUrl(urlId, fallback);
      }
      return fallback != null ? fallback : PaintValue.NONE;
    }

    final Color color = parseColor(trimmed);
    return color == null ? null : PaintValue.ofColor(color);
  }

  private static String unquote(final String value) {
    final int len = value.length();
    if (len >= 2) {
      final char first = value.charAt(0);
      final char last = value.charAt(len - 1);
      if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
        return value.substring(1, len - 1).trim();
      }
    }
    return value;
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
