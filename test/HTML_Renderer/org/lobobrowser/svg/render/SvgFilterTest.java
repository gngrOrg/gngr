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

import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.SvgRenderer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgFilterTest {

  private static BufferedImage render(final String xml, final int w, final int h) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    final Element root = doc.getDocumentElement();
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      SvgRenderer.paint(root, g, w, h, SvgHostContext.STANDALONE);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static Color pixel(final BufferedImage img, final int x, final int y) {
    return new Color(img.getRGB(x, y), true);
  }

  @Test
  void feGaussianBlurSpreadsAlphaWithoutDarkPremultiplicationFringe() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 80 80">
          <defs>
            <filter id="blur" x="-50%" y="-50%" width="200%" height="200%">
              <feGaussianBlur stdDeviation="3"/>
            </filter>
          </defs>
          <rect x="25" y="25" width="30" height="30" fill="#ff0000" filter="url(#blur)"/>
        </svg>
        """, 80, 80);

    final Color center = pixel(img, 40, 40);
    assertTrue(center.getAlpha() > 240);
    assertTrue(center.getRed() > 240);

    // Outside the original rect bounds (x=23), blur spreads red without dark RGB fringe.
    final Color edge = pixel(img, 23, 40);
    assertTrue(edge.getAlpha() > 20 && edge.getAlpha() < 200, "edge alpha=" + edge.getAlpha());
    assertTrue(edge.getRed() > 240, "premultiplied blur must keep pure red, got " + edge);
    assertEquals(0, edge.getGreen());
    assertEquals(0, edge.getBlue());
  }

  @Test
  void feOffsetShiftsShapeInUserSpaceAndUnderViewportScaling() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 60 60">
          <defs>
            <filter id="off" filterUnits="userSpaceOnUse" x="0" y="0" width="60" height="60">
              <feOffset dx="10" dy="5"/>
            </filter>
          </defs>
          <rect x="10" y="10" width="10" height="10" fill="#00ff00" filter="url(#off)"/>
        </svg>
        """, 120, 120);

    // At 2x viewport scale: rect moved to user (20,15)-(30,25) => device (40,30)-(60,50).
    assertEquals(0, pixel(img, 25, 25).getAlpha());
    assertEquals(Color.GREEN, pixel(img, 50, 40));
  }

  @Test
  void feFloodSupportsFloodColorOpacityAndCurrentColor() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 60 40" color="#00ffff">
          <defs>
            <filter id="fl" filterUnits="userSpaceOnUse" x="0" y="0" width="60" height="40">
              <feFlood x="10" y="10" width="20" height="20" flood-color="#ff0000" flood-opacity="0.5"/>
            </filter>
            <filter id="flcc" filterUnits="userSpaceOnUse" x="0" y="0" width="60" height="40">
              <feFlood x="35" y="10" width="15" height="20" flood-color="currentColor"/>
            </filter>
          </defs>
          <rect x="0" y="0" width="30" height="40" filter="url(#fl)"/>
          <rect x="30" y="0" width="30" height="40" filter="url(#flcc)"/>
        </svg>
        """, 60, 40);

    final Color flooded = pixel(img, 20, 20);
    assertEquals(255, flooded.getRed());
    assertEquals(0, flooded.getGreen());
    assertTrue(flooded.getAlpha() >= 120 && flooded.getAlpha() <= 135);
    assertEquals(0, pixel(img, 5, 5).getAlpha());

    assertEquals(Color.CYAN, pixel(img, 42, 20));
  }

  @Test
  void feColorMatrixModesMatrixSaturateHueRotateAndLuminanceToAlpha() throws Exception {
    final BufferedImage mat = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <filter id="m">
              <feColorMatrix type="matrix" values="0 0 0 0 0  1 0 0 0 0  0 0 0 0 0  0 0 0 1 0"/>
            </filter>
          </defs>
          <rect x="5" y="5" width="30" height="30" fill="#ff0000" filter="url(#m)"/>
        </svg>
        """, 40, 40);
    assertEquals(Color.GREEN, pixel(mat, 20, 20));

    final BufferedImage desat = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <filter id="s">
              <feColorMatrix type="saturate" values="0"/>
            </filter>
          </defs>
          <rect x="5" y="5" width="30" height="30" fill="#ff0000" filter="url(#s)"/>
        </svg>
        """, 40, 40);
    final Color gray = pixel(desat, 20, 20);
    assertEquals(gray.getRed(), gray.getGreen());
    assertEquals(gray.getGreen(), gray.getBlue());
    assertTrue(gray.getRed() >= 50 && gray.getRed() <= 60);

    final BufferedImage hue = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <filter id="h">
              <feColorMatrix type="hueRotate" values="120"/>
            </filter>
          </defs>
          <rect x="5" y="5" width="30" height="30" fill="#ff0000" filter="url(#h)"/>
        </svg>
        """, 40, 40);
    final Color rotated = pixel(hue, 20, 20);
    assertTrue(rotated.getGreen() > rotated.getRed() && rotated.getGreen() > rotated.getBlue(),
        "120deg hue rotation of red should be green-dominant, got " + rotated);

    final BufferedImage luma = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <filter id="l">
              <feColorMatrix type="luminanceToAlpha"/>
            </filter>
          </defs>
          <rect x="5" y="5" width="30" height="30" fill="#ffffff" filter="url(#l)"/>
        </svg>
        """, 40, 40);
    final Color lumaPx = pixel(luma, 20, 20);
    assertEquals(0, lumaPx.getRed());
    assertEquals(0, lumaPx.getGreen());
    assertEquals(0, lumaPx.getBlue());
    assertEquals(255, lumaPx.getAlpha());
  }

  @Test
  void feCompositeSupportsPorterDuffAndArithmeticOperators() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 120 40">
          <defs>
            <filter id="cin" filterUnits="userSpaceOnUse" x="0" y="0" width="40" height="40">
              <feFlood x="0" y="0" width="20" height="40" flood-color="#ff0000" result="a"/>
              <feFlood x="10" y="0" width="20" height="40" flood-color="#0000ff" result="b"/>
              <feComposite in="a" in2="b" operator="in"/>
            </filter>
            <filter id="cxor" filterUnits="userSpaceOnUse" x="40" y="0" width="40" height="40">
              <feFlood x="40" y="0" width="20" height="40" flood-color="#ff0000" result="a"/>
              <feFlood x="50" y="0" width="20" height="40" flood-color="#0000ff" result="b"/>
              <feComposite in="a" in2="b" operator="xor"/>
            </filter>
            <filter id="carith" filterUnits="userSpaceOnUse" x="80" y="0" width="40" height="40">
              <feFlood x="80" y="0" width="40" height="40" flood-color="#ff0000" result="a"/>
              <feFlood x="80" y="0" width="40" height="40" flood-color="#00ff00" result="b"/>
              <feComposite in="a" in2="b" operator="arithmetic" k1="0" k2="1" k3="1" k4="0"/>
            </filter>
          </defs>
          <rect x="0" y="0" width="40" height="40" filter="url(#cin)"/>
          <rect x="40" y="0" width="40" height="40" filter="url(#cxor)"/>
          <rect x="80" y="0" width="40" height="40" filter="url(#carith)"/>
        </svg>
        """, 120, 40);

    // operator="in": overlap is red, non-overlap transparent.
    assertEquals(0, pixel(img, 5, 20).getAlpha());
    assertEquals(Color.RED, pixel(img, 15, 20));
    assertEquals(0, pixel(img, 25, 20).getAlpha());

    // operator="xor": non-overlap colored, overlap transparent.
    assertEquals(Color.RED, pixel(img, 45, 20));
    assertEquals(0, pixel(img, 55, 20).getAlpha());
    assertEquals(Color.BLUE, pixel(img, 65, 20));

    // operator="arithmetic" k2=1, k3=1: red + green = yellow.
    assertEquals(Color.YELLOW, pixel(img, 100, 20));
  }

  @Test
  void feMergeCombinesSourceAlphaOffsetWithSourceGraphic() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 60 60">
          <defs>
            <filter id="shadow" filterUnits="userSpaceOnUse" x="0" y="0" width="60" height="60">
              <feOffset in="SourceAlpha" dx="8" dy="8" result="off"/>
              <feMerge>
                <feMergeNode in="off"/>
                <feMergeNode in="SourceGraphic"/>
              </feMerge>
            </filter>
          </defs>
          <rect x="10" y="10" width="20" height="20" fill="#ff0000" filter="url(#shadow)"/>
        </svg>
        """, 60, 60);

    assertEquals(Color.RED, pixel(img, 15, 15));
    assertEquals(Color.BLACK, pixel(img, 34, 34));
    assertEquals(0, pixel(img, 5, 5).getAlpha());
  }

  @Test
  void feDropShadowDrawsBlurredOffsetShadowBehindSource() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 80 80">
          <defs>
            <filter id="ds" x="-50%" y="-50%" width="200%" height="200%">
              <feDropShadow dx="10" dy="10" stdDeviation="2" flood-color="#0000ff" flood-opacity="1"/>
            </filter>
          </defs>
          <rect x="15" y="15" width="25" height="25" fill="#00ff00" filter="url(#ds)"/>
        </svg>
        """, 80, 80);

    // Foreground remains intact green.
    assertEquals(Color.GREEN, pixel(img, 20, 20));
    // Offset shadow region (outside foreground rect) is blue.
    final Color shadow = pixel(img, 45, 45);
    assertTrue(shadow.getAlpha() > 150, "shadow alpha=" + shadow.getAlpha());
    assertEquals(255, shadow.getBlue());
    assertEquals(0, shadow.getGreen());
  }

  @Test
  void primitiveUnitsEmptyMissingFilterAndEffectCompositingOrder() throws Exception {
    final BufferedImage empty = render("""
        <svg viewBox="0 0 40 40">
          <defs><filter id="empty"/></defs>
          <rect x="0" y="0" width="40" height="40" fill="#ff0000" filter="url(#empty)"/>
        </svg>
        """, 40, 40);
    assertEquals(0, pixel(empty, 20, 20).getAlpha());

    final BufferedImage missing = render("""
        <svg viewBox="0 0 40 40">
          <rect x="0" y="0" width="40" height="40" fill="#00ff00" filter="url(#nope)"/>
        </svg>
        """, 40, 40);
    assertEquals(Color.GREEN, pixel(missing, 20, 20));

    final BufferedImage primUnits = render("""
        <svg viewBox="0 0 100 100">
          <defs>
            <filter id="pu" filterUnits="userSpaceOnUse" primitiveUnits="objectBoundingBox" x="0" y="0" width="100" height="100">
              <feOffset dx="1" dy="0"/>
            </filter>
          </defs>
          <rect x="10" y="10" width="20" height="20" fill="#0000ff" filter="url(#pu)"/>
        </svg>
        """, 100, 100);
    // dx=1 in objectBoundingBox shifts a 20px-wide rect by +20px to [30, 50).
    assertEquals(0, pixel(primUnits, 20, 20).getAlpha());
    assertEquals(Color.BLUE, pixel(primUnits, 40, 20));

    final BufferedImage composed = render("""
        <svg viewBox="0 0 60 60">
          <defs>
            <filter id="toGreen">
              <feColorMatrix type="matrix" values="0 0 0 0 0  1 0 0 0 0  0 0 0 0 0  0 0 0 1 0"/>
            </filter>
            <clipPath id="cp"><rect x="0" y="0" width="30" height="60"/></clipPath>
            <mask id="mk"><rect x="0" y="0" width="20" height="60" fill="#ffffff"/></mask>
          </defs>
          <rect x="0" y="0" width="60" height="60" fill="#ff0000"
                filter="url(#toGreen)" clip-path="url(#cp)" mask="url(#mk)" opacity="0.5"/>
        </svg>
        """, 60, 60);
    final Color inside = pixel(composed, 10, 30);
    assertEquals(0, inside.getRed());
    assertEquals(255, inside.getGreen());
    assertTrue(inside.getAlpha() >= 120 && inside.getAlpha() <= 135);
    assertEquals(0, pixel(composed, 25, 30).getAlpha());
    assertEquals(0, pixel(composed, 40, 30).getAlpha());
  }
}
