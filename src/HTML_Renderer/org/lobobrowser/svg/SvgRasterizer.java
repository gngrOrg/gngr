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
package org.lobobrowser.svg;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.parse.SvgDom;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Decodes standalone SVG byte payloads into ARGB {@link BufferedImage}s at CSS
 * pixel dimensions using a hardened, XXE-safe XML parser and
 * {@link SvgHostContext#STANDALONE}.
 */
public final class SvgRasterizer {

  public static final int DEFAULT_MAX_DIMENSION = 2048;

  private static final int SNIFF_MAX_BYTES = 4096;
  private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
      "image/svg+xml",
      "application/xml",
      "text/xml",
      "content/unknown",
      "application/octet-stream",
      "text/plain");

  private static final ErrorHandler SILENT_ERROR_HANDLER = new ErrorHandler() {
    @Override
    public void warning(final SAXParseException exception) {
    }

    @Override
    public void error(final SAXParseException exception) {
    }

    @Override
    public void fatalError(final SAXParseException exception) throws SAXException {
      throw exception;
    }
  };

  private SvgRasterizer() {
  }

  /**
   * Returns {@code true} if {@code bytes} look like an SVG document whose
   * optional {@code contentType} is compatible with SVG/XML sniffing.
   */
  public static boolean isSvgDocument(
      final byte @Nullable [] bytes,
      final @Nullable String contentType,
      final @Nullable String url) {
    if (bytes == null || bytes.length == 0) {
      return false;
    }
    if (contentType != null) {
      final String essence = extractMimeEssence(contentType);
      if (!essence.isEmpty() && !ALLOWED_MIME_TYPES.contains(essence)) {
        return false;
      }
    }

    int offset = 0;
    if (bytes.length >= 3
        && (bytes[0] & 0xFF) == 0xEF
        && (bytes[1] & 0xFF) == 0xBB
        && (bytes[2] & 0xFF) == 0xBF) {
      offset = 3;
    }
    while (offset < bytes.length && isAsciiWhitespace(bytes[offset])) {
      offset++;
    }
    if (offset >= bytes.length || bytes[offset] != '<') {
      return false;
    }

    final int sniffLen = Math.min(bytes.length - offset, SNIFF_MAX_BYTES);
    final String head = new String(bytes, offset, sniffLen, StandardCharsets.UTF_8);
    return startsWithSvgRootTag(head);
  }

  /**
   * Rasterizes an SVG document into an ARGB {@link BufferedImage} at CSS
   * pixel dimensions, clamped to {@link #DEFAULT_MAX_DIMENSION}.
   */
  public static @Nullable BufferedImage decode(final byte @Nullable [] bytes) {
    return decode(bytes, DEFAULT_MAX_DIMENSION);
  }

  /**
   * Rasterizes an SVG document into an ARGB {@link BufferedImage} at CSS
   * pixel dimensions ({@code dpr = 1.0}), clamped to {@code maxDimension}
   * while preserving aspect ratio. Returns {@code null} on invalid, empty,
   * non-SVG, or zero-sized inputs.
   */
  public static @Nullable BufferedImage decode(final byte @Nullable [] bytes, final int maxDimension) {
    if (bytes == null || bytes.length == 0) {
      return null;
    }
    try {
      final DocumentBuilder builder = createSafeDocumentBuilder();
      final Document doc = builder.parse(new ByteArrayInputStream(bytes));
      final Element root = doc.getDocumentElement();
      if (root == null || !"svg".equals(SvgDom.localTagName(root))) {
        return null;
      }

      final SvgSizing.IntrinsicMetrics metrics = SvgSizing.measure(root, SvgHostContext.STANDALONE);
      final SvgSizing.ResolvedSize resolved = SvgSizing.resolveBoxCssPx(metrics, null, null, 0.0, 0.0);
      double w = resolved.widthCssPx();
      double h = resolved.heightCssPx();
      if (!Double.isFinite(w) || !Double.isFinite(h) || w <= 0.0 || h <= 0.0) {
        return null;
      }

      final int effectiveMax = Math.max(1, maxDimension);
      if (w > effectiveMax || h > effectiveMax) {
        final double scale = Math.min(effectiveMax / w, effectiveMax / h);
        w *= scale;
        h *= scale;
      }
      final int imgW = Math.max(1, (int) Math.round(w));
      final int imgH = Math.max(1, (int) Math.round(h));

      final BufferedImage image = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
      final Graphics2D g2 = image.createGraphics();
      try {
        SvgRenderer.paint(root, g2, imgW, imgH, SvgHostContext.STANDALONE);
      } finally {
        g2.dispose();
      }
      return image;
    } catch (final Exception e) {
      return null;
    }
  }

  private static DocumentBuilder createSafeDocumentBuilder() throws ParserConfigurationException {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(false);
    trySetFeature(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
    trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
    trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
    trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    trySetAttribute(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
    trySetAttribute(factory, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

    final DocumentBuilder builder = factory.newDocumentBuilder();
    builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
    builder.setErrorHandler(SILENT_ERROR_HANDLER);
    return builder;
  }

  private static void trySetFeature(
      final DocumentBuilderFactory factory,
      final String feature,
      final boolean value) {
    try {
      factory.setFeature(feature, value);
    } catch (final ParserConfigurationException ignored) {
    }
  }

  private static void trySetAttribute(
      final DocumentBuilderFactory factory,
      final String name,
      final Object value) {
    try {
      factory.setAttribute(name, value);
    } catch (final IllegalArgumentException ignored) {
    }
  }

  private static String extractMimeEssence(final String contentType) {
    final int semi = contentType.indexOf(';');
    final String raw = semi == -1 ? contentType : contentType.substring(0, semi);
    return raw.trim().toLowerCase(Locale.ROOT);
  }

  private static boolean isAsciiWhitespace(final byte b) {
    return (b & 0xFF) <= 0x20;
  }

  private static boolean startsWithSvgRootTag(final String text) {
    final int len = text.length();
    int i = 0;
    while (i < len) {
      while (i < len && text.charAt(i) <= 0x20) {
        i++;
      }
      if (i >= len || text.charAt(i) != '<') {
        return false;
      }
      if (text.startsWith("<?", i)) {
        final int end = text.indexOf("?>", i + 2);
        if (end == -1) {
          return false;
        }
        i = end + 2;
      } else if (text.startsWith("<!--", i)) {
        final int end = text.indexOf("-->", i + 4);
        if (end == -1) {
          return false;
        }
        i = end + 3;
      } else if (regionMatchesIgnoreCase(text, i, "<!DOCTYPE")) {
        final int end = skipDoctype(text, i + 9);
        if (end == -1) {
          return false;
        }
        i = end;
      } else {
        return matchesSvgOpeningTag(text, i + 1);
      }
    }
    return false;
  }

  private static int skipDoctype(final String text, final int start) {
    final int len = text.length();
    int i = start;
    int bracketDepth = 0;
    char quote = 0;
    while (i < len) {
      final char ch = text.charAt(i);
      if (quote != 0) {
        if (ch == quote) {
          quote = 0;
        }
      } else if (ch == '"' || ch == '\'') {
        quote = ch;
      } else if (ch == '[') {
        bracketDepth++;
      } else if (ch == ']') {
        if (bracketDepth > 0) {
          bracketDepth--;
        }
      } else if (ch == '>' && bracketDepth == 0) {
        return i + 1;
      }
      i++;
    }
    return -1;
  }

  private static boolean matchesSvgOpeningTag(final String text, final int start) {
    final int len = text.length();
    int i = start;
    int colonIndex = -1;
    while (i < len) {
      final char ch = text.charAt(i);
      if (ch <= 0x20 || ch == '>' || ch == '/') {
        break;
      }
      if (ch == ':') {
        if (colonIndex != -1 || i == start) {
          return false;
        }
        colonIndex = i;
      } else if (!isValidTagNameChar(ch)) {
        return false;
      }
      i++;
    }
    if (i == start || i >= len) {
      return false;
    }
    final char term = text.charAt(i);
    if (term > 0x20 && term != '>' && term != '/') {
      return false;
    }
    final int localStart = colonIndex == -1 ? start : colonIndex + 1;
    return (i - localStart == 3) && regionMatchesIgnoreCase(text, localStart, "svg");
  }

  private static boolean isValidTagNameChar(final char ch) {
    return (ch >= 'a' && ch <= 'z')
        || (ch >= 'A' && ch <= 'Z')
        || (ch >= '0' && ch <= '9')
        || ch == '-'
        || ch == '_'
        || ch == '.';
  }

  private static boolean regionMatchesIgnoreCase(final String text, final int offset, final String target) {
    return text.regionMatches(true, offset, target, 0, target.length());
  }
}
