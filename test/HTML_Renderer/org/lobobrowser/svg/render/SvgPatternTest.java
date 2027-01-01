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

class SvgPatternTest {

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
  void userSpaceOnUsePatternTilesAcrossShape() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 80 40">
          <defs>
            <pattern id="checker" patternUnits="userSpaceOnUse" width="20" height="20">
              <rect x="0" y="0" width="10" height="20" fill="#ff0000"/>
              <rect x="10" y="0" width="10" height="20" fill="#0000ff"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="80" height="40" fill="url(#checker)"/>
        </svg>
        """, 80, 40);

    assertEquals(Color.RED, pixel(img, 5, 10));
    assertEquals(Color.BLUE, pixel(img, 15, 10));
    assertEquals(Color.RED, pixel(img, 25, 30));
    assertEquals(Color.BLUE, pixel(img, 35, 30));
    assertEquals(Color.RED, pixel(img, 65, 10));
    assertEquals(Color.BLUE, pixel(img, 75, 10));
  }

  @Test
  void objectBoundingBoxPatternUnitsAndContentUnits() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 100 100">
          <defs>
            <pattern id="p" patternUnits="objectBoundingBox" patternContentUnits="objectBoundingBox" width="0.5" height="0.5">
              <rect x="0" y="0" width="0.25" height="0.5" fill="#00ff00"/>
              <rect x="0.25" y="0" width="0.25" height="0.5" fill="#ff00ff"/>
            </pattern>
          </defs>
          <rect x="20" y="20" width="60" height="60" fill="url(#p)"/>
        </svg>
        """, 100, 100);

    // Tile size is 30x30 starting at (20, 20); left 15px green, right 15px magenta.
    assertEquals(Color.GREEN, pixel(img, 25, 30));
    assertEquals(Color.MAGENTA, pixel(img, 42, 30));
    assertEquals(Color.GREEN, pixel(img, 55, 65));
    assertEquals(Color.MAGENTA, pixel(img, 72, 65));
    assertEquals(0, pixel(img, 10, 10).getAlpha());
  }

  @Test
  void patternViewBoxTakesPrecedenceOverContentUnits() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 80 40">
          <defs>
            <pattern id="vb" patternUnits="userSpaceOnUse" width="40" height="40"
                     viewBox="0 0 10 10" preserveAspectRatio="none" patternContentUnits="objectBoundingBox">
              <rect x="0" y="0" width="5" height="10" fill="#0000ff"/>
              <rect x="5" y="0" width="5" height="10" fill="#ffff00"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="80" height="40" fill="url(#vb)"/>
        </svg>
        """, 80, 40);

    assertEquals(Color.BLUE, pixel(img, 10, 20));
    assertEquals(Color.YELLOW, pixel(img, 30, 20));
    assertEquals(Color.BLUE, pixel(img, 50, 20));
    assertEquals(Color.YELLOW, pixel(img, 70, 20));
  }

  @Test
  void patternTransformTranslateRotateScaleAndNonInvertibleFallback() throws Exception {
    final BufferedImage translated = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <pattern id="pt" patternUnits="userSpaceOnUse" width="20" height="20"
                     patternTransform="translate(10, 0)">
              <rect x="0" y="0" width="10" height="20" fill="#ff0000"/>
              <rect x="10" y="0" width="10" height="20" fill="#00ff00"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="40" height="40" fill="url(#pt)"/>
        </svg>
        """, 40, 40);
    // Shift by +10px turns [0,10) into green and [10,20) into red.
    assertEquals(Color.GREEN, pixel(translated, 5, 10));
    assertEquals(Color.RED, pixel(translated, 15, 10));

    final BufferedImage rotated = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <pattern id="pr" patternUnits="userSpaceOnUse" width="20" height="20"
                     patternTransform="rotate(90)">
              <rect x="0" y="0" width="10" height="20" fill="#ff0000"/>
              <rect x="10" y="0" width="10" height="20" fill="#0000ff"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="40" height="40" fill="url(#pr)"/>
        </svg>
        """, 40, 40);
    // Rotating vertical stripes 90° creates horizontal bands.
    assertEquals(pixel(rotated, 5, 5), pixel(rotated, 15, 5));
    assertEquals(Color.RED, pixel(rotated, 10, 5));
    assertEquals(Color.BLUE, pixel(rotated, 10, 15));

    final BufferedImage scaled = render("""
        <svg viewBox="0 0 80 40">
          <defs>
            <pattern id="ps" patternUnits="userSpaceOnUse" width="20" height="20"
                     patternTransform="scale(2, 1)">
              <rect x="0" y="0" width="10" height="20" fill="#ff0000"/>
              <rect x="10" y="0" width="10" height="20" fill="#00ff00"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="80" height="40" fill="url(#ps)"/>
        </svg>
        """, 80, 40);
    assertEquals(Color.RED, pixel(scaled, 15, 10));
    assertEquals(Color.GREEN, pixel(scaled, 30, 10));

    final BufferedImage singular = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <pattern id="bad" patternUnits="userSpaceOnUse" width="10" height="10"
                     patternTransform="scale(0)">
              <rect x="0" y="0" width="10" height="10" fill="#ff0000"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="40" height="40" fill="url(#bad)"/>
        </svg>
        """, 40, 40);
    assertEquals(0, pixel(singular, 20, 20).getAlpha());
  }

  @Test
  void patternHrefAndXlinkHrefInheritAttributesAndChildren() throws Exception {
    final BufferedImage img = render("""
        <svg xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 60 40">
          <defs>
            <pattern id="base" patternUnits="userSpaceOnUse" width="20" height="20">
              <rect x="0" y="0" width="10" height="20" fill="#ff0000"/>
              <rect x="10" y="0" width="10" height="20" fill="#00ff00"/>
            </pattern>
            <pattern id="mid" href="#base"/>
            <pattern id="leaf" xlink:href="#mid" patternTransform="translate(10, 0)"/>
          </defs>
          <rect x="0" y="0" width="60" height="40" fill="url(#leaf)"/>
        </svg>
        """, 60, 40);

    assertEquals(Color.GREEN, pixel(img, 5, 10));
    assertEquals(Color.RED, pixel(img, 15, 10));
  }

  @Test
  void patternSupportsFillOpacityStrokeAndBreaksSelfCycles() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 80 40">
          <defs>
            <pattern id="solidBlue" patternUnits="userSpaceOnUse" width="10" height="10">
              <rect width="10" height="10" fill="#0000ff"/>
            </pattern>
            <pattern id="self" patternUnits="userSpaceOnUse" width="20" height="20">
              <rect x="0" y="0" width="10" height="20" fill="url(#self)"/>
              <rect x="10" y="0" width="10" height="20" fill="#00ff00"/>
            </pattern>
          </defs>
          <rect x="0" y="0" width="20" height="20" fill="url(#solidBlue)" fill-opacity="0.5"/>
          <rect x="30" y="10" width="20" height="20" fill="none" stroke="url(#solidBlue)" stroke-width="6"/>
          <rect x="60" y="0" width="20" height="20" fill="url(#self)"/>
        </svg>
        """, 80, 40);

    final Color halfBlue = pixel(img, 10, 10);
    assertEquals(0, halfBlue.getRed());
    assertEquals(255, halfBlue.getBlue());
    assertTrue(halfBlue.getAlpha() >= 120 && halfBlue.getAlpha() <= 135, "alpha=" + halfBlue.getAlpha());

    // Stroke painted with pattern.
    assertEquals(Color.BLUE, pixel(img, 30, 20));
    // Self-referential child is skipped while sibling renders.
    assertEquals(0, pixel(img, 65, 10).getAlpha());
    assertEquals(Color.GREEN, pixel(img, 75, 10));
  }
}
