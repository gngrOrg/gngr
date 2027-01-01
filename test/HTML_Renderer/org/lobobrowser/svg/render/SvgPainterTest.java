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
package org.lobobrowser.svg.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.SvgRenderer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgPainterTest {

  private static Element parseSvg(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static BufferedImage render(final String xml, final int w, final int h, final SvgHostContext host) throws Exception {
    final Element root = parseSvg(xml);
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      SvgRenderer.paint(root, g, w, h, host);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static int alpha(final BufferedImage img, final int x, final int y) {
    return (img.getRGB(x, y) >>> 24) & 0xFF;
  }

  private static Color pixel(final BufferedImage img, final int x, final int y) {
    return new Color(img.getRGB(x, y), true);
  }

  private static SvgHostContext customHost(final Color inheritedColor, final double dpr) {
    return new SvgHostContext() {
      @Override
      public Color getInheritedColor(final Element svgRoot) {
        return inheritedColor;
      }

      @Override
      public @Nullable Color getDeclaredCssColor(final Element element) {
        return null;
      }

      @Override
      public double getFontSize(final Element element) {
        return 16.0;
      }

      @Override
      public double getRootFontSize() {
        return 16.0;
      }

      @Override
      public double getDevicePixelsPerCssPixel() {
        return dpr;
      }

      @Override
      public boolean isDisplayNone(final Element element) {
        return false;
      }

      @Override
      public @Nullable Boolean isVisible(final Element element) {
        return null;
      }

      @Override
      public @Nullable Double getDeclaredOpacity(final Element element) {
        return null;
      }

      @Override
      public boolean isOverflowVisible(final Element element) {
        return false;
      }
    };
  }

  @Test
  void rendersBasicShapesAndRoundedRect() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 100 100">
          <rect x="0" y="0" width="40" height="40" rx="10" ry="10" fill="#ff0000"/>
          <circle cx="70" cy="20" r="15" fill="#00ff00"/>
          <ellipse cx="20" cy="75" rx="15" ry="8" fill="#0000ff"/>
          <line x1="50" y1="60" x2="90" y2="60" stroke="#ffff00" stroke-width="4" fill="#ff00ff"/>
          <polygon points="60,70 90,70 75,95" fill="#00ffff"/>
          <polyline points="50,90 55,95 60,90" fill="none" stroke="#ffffff" stroke-width="2"/>
        </svg>
        """, 100, 100, SvgHostContext.STANDALONE);

    // Rounded rect: corner transparent, center red.
    assertEquals(0, alpha(img, 0, 0));
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(img, 20, 20));
    // Circle center green, outside transparent.
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(img, 70, 20));
    assertEquals(0, alpha(img, 95, 5));
    // Ellipse center blue.
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), pixel(img, 20, 75));
    // Line stroked yellow.
    assertEquals(new Color(0xff, 0xff, 0x00, 0xff), pixel(img, 70, 60));
    // Polygon filled cyan.
    assertEquals(new Color(0x00, 0xff, 0xff, 0xff), pixel(img, 75, 80));
  }

  @Test
  void rendersPathEvenOddVsNonZeroAndStrokes() throws Exception {
    final String hollowSquare = "M 10 10 H 50 V 50 H 10 Z M 20 20 V 40 H 40 V 20 Z";
    final BufferedImage evenOdd = render(
        "<svg viewBox=\"0 0 60 60\"><path d=\"" + hollowSquare + "\" fill-rule=\"evenodd\" fill=\"#ff0000\"/></svg>",
        60, 60, SvgHostContext.STANDALONE);
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(evenOdd, 15, 30));
    assertEquals(0, alpha(evenOdd, 30, 30));

    final String sameWinding = "M 10 10 H 50 V 50 H 10 Z M 20 20 H 40 V 40 H 20 Z";
    final BufferedImage nonZero = render(
        "<svg viewBox=\"0 0 60 60\"><path d=\"" + sameWinding + "\" fill-rule=\"nonzero\" fill=\"#0000ff\"/></svg>",
        60, 60, SvgHostContext.STANDALONE);
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), pixel(nonZero, 30, 30));

    // Dashed stroke with negative dashoffset must not throw and should alternate painted/unpainted pixels.
    final BufferedImage dashed = render("""
        <svg viewBox="0 0 100 20">
          <line x1="0" y1="10" x2="100" y2="10" stroke="#000000" stroke-width="4"
                stroke-dasharray="10 10" stroke-dashoffset="-5"/>
        </svg>
        """, 100, 20, SvgHostContext.STANDALONE);
    assertTrue(alpha(dashed, 10, 10) > 0);
    assertEquals(0, alpha(dashed, 20, 10));
    assertTrue(alpha(dashed, 30, 10) > 0);
  }

  @Test
  void appliesTransformsViewBoxAndDprWithoutViewBox() throws Exception {
    final BufferedImage transformed = render("""
        <svg viewBox="0 0 100 100">
          <g transform="translate(20, 30) scale(2)">
            <rect x="0" y="0" width="10" height="10" fill="#ff0000"/>
          </g>
        </svg>
        """, 100, 100, SvgHostContext.STANDALONE);
    assertEquals(0, alpha(transformed, 10, 10));
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(transformed, 25, 35));
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(transformed, 38, 48));
    assertEquals(0, alpha(transformed, 42, 52));

    // Without viewBox at 72 DPI (0.75): 40x40 user rect maps to 30x30 device pixels.
    final BufferedImage dprScaled = render(
        "<svg><rect x=\"0\" y=\"0\" width=\"40\" height=\"40\" fill=\"#00ff00\"/></svg>",
        60, 60, customHost(Color.BLACK, 0.75));
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(dprScaled, 28, 28));
    assertEquals(0, alpha(dprScaled, 32, 32));

    // Letterboxed xMidYMid meet: 50x50 viewBox in 100x50 viewport centers horizontally [25..75].
    final BufferedImage letterbox = render(
        "<svg viewBox=\"0 0 50 50\"><rect x=\"0\" y=\"0\" width=\"50\" height=\"50\" fill=\"#0000ff\"/></svg>",
        100, 50, SvgHostContext.STANDALONE);
    assertEquals(0, alpha(letterbox, 10, 25));
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), pixel(letterbox, 50, 25));
    assertEquals(0, alpha(letterbox, 90, 25));
  }

  @Test
  void currentColorInheritsFromHostAndGroup() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 40 20">
          <rect x="0" y="0" width="20" height="20" fill="currentColor"/>
          <g color="#008000">
            <rect x="20" y="0" width="20" height="20" fill="currentColor"/>
          </g>
        </svg>
        """, 40, 20, customHost(Color.RED, 1.0));
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(img, 10, 10));
    assertEquals(new Color(0x00, 0x80, 0x00, 0xff), pixel(img, 30, 10));
  }

  @Test
  void groupOpacityCompositesOverlappingChildrenOnceIncludingTranslatedGraphics() throws Exception {
    final Element root = parseSvg("""
        <svg viewBox="0 0 40 40">
          <g opacity="0.5">
            <rect x="0" y="0" width="30" height="30" fill="#ff0000"/>
            <rect x="10" y="10" width="30" height="30" fill="#ff0000"/>
          </g>
        </svg>
        """);

    final BufferedImage img = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      g.translate(20, 30);
      SvgRenderer.paint(root, g, 40, 40, SvgHostContext.STANDALONE);
    } finally {
      g.dispose();
    }

    // Translated origin is (20, 30), so overlap [10..30, 10..30] lands at [30..50, 40..60].
    assertEquals(0, alpha(img, 10, 10));
    final int overlapAlpha = alpha(img, 40, 50);
    // Group compositing gives ~128 alpha (0.5), NOT ~191 (1 - 0.5*0.5).
    assertTrue(overlapAlpha >= 125 && overlapAlpha <= 131,
        "Expected group-composited alpha ~128, got " + overlapAlpha);
  }

  @Test
  void suppressesNonRenderedHiddenEmptyViewBoxAndClipsNestedSvg() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 60 60">
          <defs><rect x="0" y="0" width="60" height="60" fill="#ff0000"/></defs>
          <title>Ignored</title>
          <desc>Ignored</desc>
          <metadata><foo/></metadata>
          <g display="none"><rect x="0" y="0" width="60" height="60" fill="#ff0000"/></g>
          <g visibility="hidden">
            <rect x="0" y="0" width="20" height="20" fill="#ff0000"/>
            <rect x="0" y="0" width="10" height="10" fill="#00ff00" visibility="visible"/>
          </g>
          <svg x="20" y="20" width="20" height="20">
            <rect x="0" y="0" width="50" height="50" fill="#0000ff"/>
          </svg>
        </svg>
        """, 60, 60, SvgHostContext.STANDALONE);

    // Child visibility="visible" overrides parent visibility="hidden".
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(img, 5, 5));
    // Hidden sibling stays transparent.
    assertEquals(0, alpha(img, 15, 15));
    // Nested SVG fills inside [20..40, 20..40] and clips outside.
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), pixel(img, 30, 30));
    assertEquals(0, alpha(img, 45, 45));

    // Empty viewBox disables rendering entirely.
    final BufferedImage empty = render(
        "<svg viewBox=\"0 0 0 50\"><rect x=\"0\" y=\"0\" width=\"50\" height=\"50\" fill=\"#ff0000\"/></svg>",
        50, 50, SvgHostContext.STANDALONE);
    assertEquals(0, alpha(empty, 25, 25));
  }
}
