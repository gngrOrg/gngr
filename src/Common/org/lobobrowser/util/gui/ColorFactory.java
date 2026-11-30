/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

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

    Contact info: lobochief@users.sourceforge.net
 */
/*
 * Created on Apr 17, 2005
 */
package org.lobobrowser.util.gui;

import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * @author J. H. S.
 */
public class ColorFactory {
  private static final Logger logger = Logger.getLogger(ColorFactory.class.getName());
  public static final Color TRANSPARENT = new Color(0, 0, 0, 0);
  static final int DEFAULT_MAX_CACHE_SIZE = 1024;
  private static final String RGB_START = "rgb(";
  private static final String RGBA_START = "rgba(";
  // https://www.w3.org/TR/css-color-3/#svg-color + CSS Color Level 4 rebeccapurple
  private static final Map<String, Color> NAMED_COLORS = Map.ofEntries(
      Map.entry("transparent", TRANSPARENT),
      Map.entry("aliceblue", new Color(0xf0f8ff)),
      Map.entry("antiquewhite", new Color(0xfaebd7)),
      Map.entry("aqua", new Color(0x00ffff)),
      Map.entry("aquamarine", new Color(0x7fffd4)),
      Map.entry("azure", new Color(0xf0ffff)),
      Map.entry("beige", new Color(0xf5f5dc)),
      Map.entry("bisque", new Color(0xffe4c4)),
      Map.entry("black", new Color(0x000000)),
      Map.entry("blanchedalmond", new Color(0xffebcd)),
      Map.entry("blue", new Color(0x0000ff)),
      Map.entry("blueviolet", new Color(0x8a2be2)),
      Map.entry("brown", new Color(0xa52a2a)),
      Map.entry("burlywood", new Color(0xdeb887)),
      Map.entry("cadetblue", new Color(0x5f9ea0)),
      Map.entry("chartreuse", new Color(0x7fff00)),
      Map.entry("chocolate", new Color(0xd2691e)),
      Map.entry("coral", new Color(0xff7f50)),
      Map.entry("cornflowerblue", new Color(0x6495ed)),
      Map.entry("cornsilk", new Color(0xfff8dc)),
      Map.entry("crimson", new Color(0xdc143c)),
      Map.entry("cyan", new Color(0x00ffff)),
      Map.entry("darkblue", new Color(0x00008b)),
      Map.entry("darkcyan", new Color(0x008b8b)),
      Map.entry("darkgoldenrod", new Color(0xb8860b)),
      Map.entry("darkgray", new Color(0xa9a9a9)),
      Map.entry("darkgrey", new Color(0xa9a9a9)),
      Map.entry("darkgreen", new Color(0x006400)),
      Map.entry("darkkhaki", new Color(0xbdb76b)),
      Map.entry("darkmagenta", new Color(0x8b008b)),
      Map.entry("darkolivegreen", new Color(0x556b2f)),
      Map.entry("darkorange", new Color(0xff8c00)),
      Map.entry("darkorchid", new Color(0x9932cc)),
      Map.entry("darkred", new Color(0x8b0000)),
      Map.entry("darksalmon", new Color(0xe9967a)),
      Map.entry("darkseagreen", new Color(0x8fbc8f)),
      Map.entry("darkslateblue", new Color(0x483d8b)),
      Map.entry("darkslategray", new Color(0x2f4f4f)),
      Map.entry("darkslategrey", new Color(0x2f4f4f)),
      Map.entry("darkturquoise", new Color(0x00ced1)),
      Map.entry("darkviolet", new Color(0x9400d3)),
      Map.entry("deeppink", new Color(0xff1493)),
      Map.entry("deepskyblue", new Color(0x00bfff)),
      Map.entry("dimgray", new Color(0x696969)),
      Map.entry("dimgrey", new Color(0x696969)),
      Map.entry("dodgerblue", new Color(0x1e90ff)),
      Map.entry("firebrick", new Color(0xb22222)),
      Map.entry("floralwhite", new Color(0xfffaf0)),
      Map.entry("forestgreen", new Color(0x228b22)),
      Map.entry("fuchsia", new Color(0xff00ff)),
      Map.entry("gainsboro", new Color(0xdcdcdc)),
      Map.entry("ghostwhite", new Color(0xf8f8ff)),
      Map.entry("gold", new Color(0xffd700)),
      Map.entry("goldenrod", new Color(0xdaa520)),
      Map.entry("gray", new Color(0x808080)),
      Map.entry("grey", new Color(0x808080)),
      Map.entry("green", new Color(0x008000)),
      Map.entry("greenyellow", new Color(0xadff2f)),
      Map.entry("honeydew", new Color(0xf0fff0)),
      Map.entry("hotpink", new Color(0xff69b4)),
      Map.entry("indianred", new Color(0xcd5c5c)),
      Map.entry("indigo", new Color(0x4b0082)),
      Map.entry("ivory", new Color(0xfffff0)),
      Map.entry("khaki", new Color(0xf0e68c)),
      Map.entry("lavender", new Color(0xe6e6fa)),
      Map.entry("lavenderblush", new Color(0xfff0f5)),
      Map.entry("lawngreen", new Color(0x7cfc00)),
      Map.entry("lemonchiffon", new Color(0xfffacd)),
      Map.entry("lightblue", new Color(0xadd8e6)),
      Map.entry("lightcoral", new Color(0xf08080)),
      Map.entry("lightcyan", new Color(0xe0ffff)),
      Map.entry("lightgoldenrodyellow", new Color(0xfafad2)),
      Map.entry("lightgray", new Color(0xd3d3d3)),
      Map.entry("lightgrey", new Color(0xd3d3d3)),
      Map.entry("lightgreen", new Color(0x90ee90)),
      Map.entry("lightpink", new Color(0xffb6c1)),
      Map.entry("lightsalmon", new Color(0xffa07a)),
      Map.entry("lightseagreen", new Color(0x20b2aa)),
      Map.entry("lightskyblue", new Color(0x87cefa)),
      Map.entry("lightslategray", new Color(0x778899)),
      Map.entry("lightslategrey", new Color(0x778899)),
      Map.entry("lightsteelblue", new Color(0xb0c4de)),
      Map.entry("lightyellow", new Color(0xffffe0)),
      Map.entry("lime", new Color(0x00ff00)),
      Map.entry("limegreen", new Color(0x32cd32)),
      Map.entry("linen", new Color(0xfaf0e6)),
      Map.entry("magenta", new Color(0xff00ff)),
      Map.entry("maroon", new Color(0x800000)),
      Map.entry("mediumaquamarine", new Color(0x66cdaa)),
      Map.entry("mediumblue", new Color(0x0000cd)),
      Map.entry("mediumorchid", new Color(0xba55d3)),
      Map.entry("mediumpurple", new Color(0x9370d8)),
      Map.entry("mediumseagreen", new Color(0x3cb371)),
      Map.entry("mediumslateblue", new Color(0x7b68ee)),
      Map.entry("mediumspringgreen", new Color(0x00fa9a)),
      Map.entry("mediumturquoise", new Color(0x48d1cc)),
      Map.entry("mediumvioletred", new Color(0xc71585)),
      Map.entry("midnightblue", new Color(0x191970)),
      Map.entry("mintcream", new Color(0xf5fffa)),
      Map.entry("mistyrose", new Color(0xffe4e1)),
      Map.entry("moccasin", new Color(0xffe4b5)),
      Map.entry("navajowhite", new Color(0xffdead)),
      Map.entry("navy", new Color(0x000080)),
      Map.entry("oldlace", new Color(0xfdf5e6)),
      Map.entry("olive", new Color(0x808000)),
      Map.entry("olivedrab", new Color(0x6b8e23)),
      Map.entry("orange", new Color(0xffa500)),
      Map.entry("orangered", new Color(0xff4500)),
      Map.entry("orchid", new Color(0xda70d6)),
      Map.entry("palegoldenrod", new Color(0xeee8aa)),
      Map.entry("palegreen", new Color(0x98fb98)),
      Map.entry("paleturquoise", new Color(0xafeeee)),
      Map.entry("palevioletred", new Color(0xd87093)),
      Map.entry("papayawhip", new Color(0xffefd5)),
      Map.entry("peachpuff", new Color(0xffdab9)),
      Map.entry("peru", new Color(0xcd853f)),
      Map.entry("pink", new Color(0xffc0cb)),
      Map.entry("plum", new Color(0xdda0dd)),
      Map.entry("powderblue", new Color(0xb0e0e6)),
      Map.entry("purple", new Color(0x800080)),
      Map.entry("rebeccapurple", new Color(0x663399)),
      Map.entry("red", new Color(0xff0000)),
      Map.entry("rosybrown", new Color(0xbc8f8f)),
      Map.entry("royalblue", new Color(0x4169e1)),
      Map.entry("saddlebrown", new Color(0x8b4513)),
      Map.entry("salmon", new Color(0xfa8072)),
      Map.entry("sandybrown", new Color(0xf4a460)),
      Map.entry("seagreen", new Color(0x2e8b57)),
      Map.entry("seashell", new Color(0xfff5ee)),
      Map.entry("sienna", new Color(0xa0522d)),
      Map.entry("silver", new Color(0xc0c0c0)),
      Map.entry("skyblue", new Color(0x87ceeb)),
      Map.entry("slateblue", new Color(0x6a5acd)),
      Map.entry("slategray", new Color(0x708090)),
      Map.entry("slategrey", new Color(0x708090)),
      Map.entry("snow", new Color(0xfffafa)),
      Map.entry("springgreen", new Color(0x00ff7f)),
      Map.entry("steelblue", new Color(0x4682b4)),
      Map.entry("tan", new Color(0xd2b48c)),
      Map.entry("teal", new Color(0x008080)),
      Map.entry("thistle", new Color(0xd8bfd8)),
      Map.entry("tomato", new Color(0xff6347)),
      Map.entry("turquoise", new Color(0x40e0d0)),
      Map.entry("violet", new Color(0xee82ee)),
      Map.entry("wheat", new Color(0xf5deb3)),
      Map.entry("white", new Color(0xffffff)),
      Map.entry("whitesmoke", new Color(0xf5f5f5)),
      Map.entry("yellow", new Color(0xffff00)),
      Map.entry("yellowgreen", new Color(0x9acd32)));

  private static final class InstanceHolder {
    static final ColorFactory INSTANCE = new ColorFactory();
  }

  private final int maxCacheSize;
  private final Map<String, Color> colorCache;

  private ColorFactory() {
    this(DEFAULT_MAX_CACHE_SIZE);
  }

  ColorFactory(final int maxCacheSize) {
    if (maxCacheSize < 0) {
      throw new IllegalArgumentException("maxCacheSize cannot be negative: " + maxCacheSize);
    }
    this.maxCacheSize = maxCacheSize;
    this.colorCache = new LinkedHashMap<String, Color>(64, 0.75f, true) {
      private static final long serialVersionUID = 1L;

      @Override
      protected boolean removeEldestEntry(final Map.Entry<String, Color> eldest) {
        return size() > ColorFactory.this.maxCacheSize;
      }
    };
  }

  public static final ColorFactory getInstance() {
    return InstanceHolder.INSTANCE;
  }

  int getCacheSize() {
    synchronized (this.colorCache) {
      return this.colorCache.size();
    }
  }

  public boolean isColor(final String colorSpec) {
    if (colorSpec == null) {
      return false;
    }
    final String normalSpec = colorSpec.trim().toLowerCase(Locale.ROOT);
    if (normalSpec.isEmpty()) {
      return false;
    }
    if (NAMED_COLORS.containsKey(normalSpec)) {
      return true;
    }
    synchronized (this.colorCache) {
      if (this.colorCache.containsKey(normalSpec)) {
        return true;
      }
    }
    return parseColor(normalSpec) != null;
  }

  public Color getColor(final String colorSpec) {
    if (colorSpec == null) {
      return null;
    }
    final String normalSpec = colorSpec.trim().toLowerCase(Locale.ROOT);
    if (normalSpec.isEmpty()) {
      return null;
    }
    final Color named = NAMED_COLORS.get(normalSpec);
    if (named != null) {
      return named;
    }
    synchronized (this.colorCache) {
      final Color cached = this.colorCache.get(normalSpec);
      if (cached != null) {
        return cached;
      }
      final Color parsed = parseColor(normalSpec);
      if (parsed != null) {
        if (this.maxCacheSize > 0) {
          this.colorCache.put(normalSpec, parsed);
        }
        return parsed;
      }
    }
    if (logger.isLoggable(Level.INFO)) {
      logger.warning("getColor(): Color spec [" + normalSpec + "] unknown.");
    }
    return null;
  }

  private static Color parseColor(final String normalSpec) {
    if (normalSpec == null || normalSpec.isEmpty()) {
      return null;
    }
    final Color named = NAMED_COLORS.get(normalSpec);
    if (named != null) {
      return named;
    }
    if (normalSpec.startsWith("#")) {
      return parseHexColor(normalSpec);
    }
    if (normalSpec.startsWith(RGB_START) && normalSpec.endsWith(")")) {
      return parseRgbColor(normalSpec);
    }
    if (normalSpec.startsWith(RGBA_START) && normalSpec.endsWith(")")) {
      return parseRgbaColor(normalSpec);
    }
    return null;
  }

  private static Color parseHexColor(final String normalSpec) {
    final int hexLen = normalSpec.length() - 1;
    if (hexLen == 3 || hexLen == 4) {
      final int r = hexDigit(normalSpec.charAt(1));
      final int g = hexDigit(normalSpec.charAt(2));
      final int b = hexDigit(normalSpec.charAt(3));
      final int a = hexLen == 4 ? hexDigit(normalSpec.charAt(4)) : 15;
      if ((r | g | b | a) < 0) {
        return null;
      }
      return new Color((r << 4) | r, (g << 4) | g, (b << 4) | b, (a << 4) | a);
    }
    if (hexLen == 6 || hexLen == 8) {
      final int r = hexByte(normalSpec, 1);
      final int g = hexByte(normalSpec, 3);
      final int b = hexByte(normalSpec, 5);
      final int a = hexLen == 8 ? hexByte(normalSpec, 7) : 255;
      if ((r | g | b | a) < 0) {
        return null;
      }
      return new Color(r, g, b, a);
    }
    return null;
  }

  private static int hexByte(final String spec, final int offset) {
    final int hi = hexDigit(spec.charAt(offset));
    final int lo = hexDigit(spec.charAt(offset + 1));
    if (hi < 0 || lo < 0) {
      return -1;
    }
    return (hi << 4) | lo;
  }

  private static int hexDigit(final char ch) {
    if (ch >= '0' && ch <= '9') {
      return ch - '0';
    }
    if (ch >= 'a' && ch <= 'f') {
      return (ch - 'a') + 10;
    }
    if (ch >= 'A' && ch <= 'F') {
      return (ch - 'A') + 10;
    }
    return -1;
  }

  private static Color parseRgbColor(final String normalSpec) {
    final String inner = normalSpec.substring(RGB_START.length(), normalSpec.length() - 1);
    final String[] parts = inner.split(",", -1);
    if (parts.length != 3) {
      return null;
    }
    final Integer r = parseRgbChannel(parts[0]);
    final Integer g = parseRgbChannel(parts[1]);
    final Integer b = parseRgbChannel(parts[2]);
    if (r == null || g == null || b == null) {
      return null;
    }
    return new Color(r.intValue(), g.intValue(), b.intValue());
  }

  private static Color parseRgbaColor(final String normalSpec) {
    final String inner = normalSpec.substring(RGBA_START.length(), normalSpec.length() - 1);
    final String[] parts = inner.split(",", -1);
    if (parts.length != 4) {
      return null;
    }
    final Integer r = parseRgbChannel(parts[0]);
    final Integer g = parseRgbChannel(parts[1]);
    final Integer b = parseRgbChannel(parts[2]);
    final Integer a = parseAlphaChannel(parts[3]);
    if (r == null || g == null || b == null || a == null) {
      return null;
    }
    return new Color(r.intValue(), g.intValue(), b.intValue(), a.intValue());
  }

  private static Integer parseRgbChannel(final String part) {
    final String trimmed = part.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.endsWith("%")) {
      final Float pct = parseCssFloat(trimmed.substring(0, trimmed.length() - 1));
      if (pct == null) {
        return null;
      }
      final float clamped = Math.max(0.0f, Math.min(100.0f, pct.floatValue()));
      return Integer.valueOf(Math.round(clamped * 2.55f));
    }
    try {
      final int value = Integer.parseInt(trimmed);
      final int clamped = Math.max(0, Math.min(255, value));
      return Integer.valueOf(clamped);
    } catch (final NumberFormatException nfe) {
      return null;
    }
  }

  private static Integer parseAlphaChannel(final String part) {
    final String trimmed = part.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    final boolean percent = trimmed.endsWith("%");
    final String numberPart = percent ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    final Float parsed = parseCssFloat(numberPart);
    if (parsed == null) {
      return null;
    }
    final float alpha = percent ? parsed.floatValue() / 100.0f : parsed.floatValue();
    final float clamped = Math.max(0.0f, Math.min(1.0f, alpha));
    return Integer.valueOf(Math.round(clamped * 255.0f));
  }

  private static Float parseCssFloat(final String text) {
    final String trimmed = text.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    final char lastChar = trimmed.charAt(trimmed.length() - 1);
    if (lastChar == 'f' || lastChar == 'F' || lastChar == 'd' || lastChar == 'D') {
      return null;
    }
    if (trimmed.indexOf('x') >= 0 || trimmed.indexOf('X') >= 0) {
      return null;
    }
    try {
      final float value = Float.parseFloat(trimmed);
      if (Float.isNaN(value) || Float.isInfinite(value)) {
        return null;
      }
      return Float.valueOf(value);
    } catch (final NumberFormatException nfe) {
      return null;
    }
  }
}
