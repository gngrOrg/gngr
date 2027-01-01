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

class SvgGradientTest {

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
  void rendersHorizontalAndVerticalLinearGradients() throws Exception {
    final BufferedImage horiz = render("""
        <svg viewBox="0 0 100 20">
          <defs>
            <linearGradient id="g">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="100%" stop-color="#0000ff"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="100" height="20" fill="url(#g)"/>
        </svg>
        """, 100, 20);
    final Color left = pixel(horiz, 1, 10);
    final Color mid = pixel(horiz, 50, 10);
    final Color right = pixel(horiz, 98, 10);
    assertTrue(left.getRed() > 240 && left.getBlue() < 15);
    assertTrue(mid.getRed() > 100 && mid.getBlue() > 100);
    assertTrue(right.getBlue() > 240 && right.getRed() < 15);

    final BufferedImage vert = render("""
        <svg viewBox="0 0 20 100">
          <defs>
            <linearGradient id="v" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0" stop-color="#00ff00"/>
              <stop offset="1" stop-color="#000000"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="20" height="100" fill="url(#v)"/>
        </svg>
        """, 20, 100);
    assertTrue(pixel(vert, 10, 1).getGreen() > 240);
    assertTrue(pixel(vert, 10, 98).getGreen() < 15);
  }

  @Test
  void supportsUserSpaceOnUseGradientTransformAndSpreadMethods() throws Exception {
    final BufferedImage rotated = render("""
        <svg viewBox="0 0 100 100">
          <defs>
            <linearGradient id="r" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="100" y2="0"
                            gradientTransform="rotate(90, 50, 50)">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="100%" stop-color="#00ff00"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="100" height="100" fill="url(#r)"/>
        </svg>
        """, 100, 100);
    // Rotated 90 deg around (50, 50): top is red, bottom is green.
    assertTrue(pixel(rotated, 50, 2).getRed() > 230);
    assertTrue(pixel(rotated, 50, 97).getGreen() > 230);

    final BufferedImage repeat = render("""
        <svg viewBox="0 0 100 20">
          <defs>
            <linearGradient id="rep" x1="0" y1="0" x2="0.5" y2="0" spreadMethod="repeat">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="90%" stop-color="#0000ff"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="100" height="20" fill="url(#rep)"/>
        </svg>
        """, 100, 20);
    // Repeat wraps back to red shortly after x=50.
    assertTrue(pixel(repeat, 52, 10).getRed() > 200);

    final BufferedImage reflect = render("""
        <svg viewBox="0 0 100 20">
          <defs>
            <linearGradient id="ref" x1="0" y1="0" x2="0.5" y2="0" spreadMethod="reflect">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="100%" stop-color="#0000ff"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="100" height="20" fill="url(#ref)"/>
        </svg>
        """, 100, 20);
    // Reflect stays blue right after x=50 and returns to red near x=100.
    assertTrue(pixel(reflect, 52, 10).getBlue() > 200);
    assertTrue(pixel(reflect, 98, 10).getRed() > 200);
  }

  @Test
  void rendersRadialGradientAndClampsOutOfBoundsFocalPoint() throws Exception {
    final BufferedImage radial = render("""
        <svg viewBox="0 0 100 100">
          <defs>
            <radialGradient id="rg" cx="50%" cy="50%" r="50%">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="100%" stop-color="#0000ff"/>
            </radialGradient>
          </defs>
          <rect x="0" y="0" width="100" height="100" fill="url(#rg)"/>
        </svg>
        """, 100, 100);
    assertTrue(pixel(radial, 50, 50).getRed() > 230);
    assertTrue(pixel(radial, 2, 2).getBlue() > 230);

    // Shifted focal point outside radius must be clamped without throwing.
    final BufferedImage clamped = render("""
        <svg viewBox="0 0 100 100">
          <defs>
            <radialGradient id="rg2" cx="50%" cy="50%" r="40%" fx="200%" fy="50%">
              <stop offset="0%" stop-color="#00ff00"/>
              <stop offset="100%" stop-color="#000000"/>
            </radialGradient>
          </defs>
          <rect x="0" y="0" width="100" height="100" fill="url(#rg2)"/>
        </svg>
        """, 100, 100);
    assertTrue(pixel(clamped, 88, 50).getGreen() > 150);
  }

  @Test
  void supportsHrefAndXlinkHrefInheritanceAndBreaksCycles() throws Exception {
    final BufferedImage inherited = render("""
        <svg xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 100 20">
          <defs>
            <linearGradient id="base">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="100%" stop-color="#00ff00"/>
            </linearGradient>
            <linearGradient id="child" xlink:href="#base" x1="1" y1="0" x2="0" y2="0"/>
          </defs>
          <rect x="0" y="0" width="100" height="20" fill="url(#child)"/>
        </svg>
        """, 100, 20);
    // Overridden direction flips left=green, right=red.
    assertTrue(pixel(inherited, 2, 10).getGreen() > 230);
    assertTrue(pixel(inherited, 97, 10).getRed() > 230);

    // Cyclic href terminates cleanly and renders nothing (no stops).
    final BufferedImage cyclic = render("""
        <svg viewBox="0 0 40 40">
          <defs>
            <linearGradient id="a" href="#b"/>
            <linearGradient id="b" href="#a"/>
          </defs>
          <rect x="0" y="0" width="40" height="40" fill="url(#a)"/>
        </svg>
        """, 40, 40);
    assertEquals(0, pixel(cyclic, 20, 20).getAlpha());
  }

  @Test
  void handlesStopEdgeCasesOpacityCurrentColorStrokeFallbackAndDegenerateBounds() throws Exception {
    // 0 stops -> transparent, 1 stop -> solid, duplicate 50% -> hard stop without exception.
    final BufferedImage edge = render("""
        <svg viewBox="0 0 120 40">
          <defs>
            <linearGradient id="empty"/>
            <linearGradient id="single">
              <stop offset="0%" stop-color="#00ff00"/>
            </linearGradient>
            <linearGradient id="hard">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="50%" stop-color="#ff0000"/>
              <stop offset="50%" stop-color="#0000ff"/>
              <stop offset="100%" stop-color="#0000ff"/>
            </linearGradient>
            <linearGradient id="curr">
              <stop offset="0%" stop-color="currentColor" stop-opacity="0.5"/>
              <stop offset="100%" stop-color="currentColor" stop-opacity="0.5"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="20" height="40" fill="url(#empty)"/>
          <rect x="20" y="0" width="20" height="40" fill="url(#single)"/>
          <rect x="40" y="0" width="40" height="40" fill="url(#hard)"/>
          <rect x="80" y="0" width="40" height="40" color="#ff0000" fill="url(#curr)"/>
        </svg>
        """, 120, 40);
    assertEquals(0, pixel(edge, 10, 20).getAlpha());
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(edge, 30, 20));
    assertTrue(pixel(edge, 50, 20).getRed() > 240);
    assertTrue(pixel(edge, 70, 20).getBlue() > 240);
    final Color currPixel = pixel(edge, 100, 20);
    assertTrue(currPixel.getRed() > 240 && currPixel.getAlpha() >= 125 && currPixel.getAlpha() <= 131);

    // Gradient stroke, missing fallback, and degenerate horizontal line (no throw).
    final BufferedImage misc = render("""
        <svg viewBox="0 0 100 40">
          <defs>
            <linearGradient id="sg">
              <stop offset="0%" stop-color="#ff0000"/>
              <stop offset="100%" stop-color="#00ff00"/>
            </linearGradient>
          </defs>
          <rect x="5" y="5" width="40" height="30" fill="none" stroke="url(#sg)" stroke-width="6"/>
          <rect x="55" y="5" width="20" height="20" fill="url(#missing) #00ff00"/>
          <rect x="80" y="5" width="15" height="20" fill="url(#missing)"/>
          <line x1="0" y1="35" x2="100" y2="35" stroke="url(#sg)" stroke-width="2"/>
        </svg>
        """, 100, 40);
    assertTrue(pixel(misc, 5, 20).getRed() > 220);
    assertTrue(pixel(misc, 45, 20).getGreen() > 220);
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(misc, 65, 15));
    assertEquals(0, pixel(misc, 88, 15).getAlpha());
  }
}
