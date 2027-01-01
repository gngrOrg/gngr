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

class SvgUseClipMaskTest {

  private static Element parseXml(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static BufferedImage renderElement(final Element svgRoot, final int w, final int h) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      SvgRenderer.paint(svgRoot, g, w, h, SvgHostContext.STANDALONE);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static BufferedImage render(final String xml, final int w, final int h) throws Exception {
    return renderElement(parseXml(xml), w, h);
  }

  private static Color pixel(final BufferedImage img, final int x, final int y) {
    return new Color(img.getRGB(x, y), true);
  }

  @Test
  void useInstantiatesDefsShapesSymbolsInheritsStyleAndBreaksCycles() throws Exception {
    final BufferedImage img = render("""
        <svg xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 100 60">
          <defs>
            <rect id="r" x="0" y="0" width="15" height="15"/>
            <symbol id="sym" viewBox="0 0 10 10">
              <rect x="0" y="0" width="10" height="10" fill="#0000ff"/>
            </symbol>
            <g id="cycA"><use href="#cycB"/></g>
            <g id="cycB"><use href="#cycA"/></g>
          </defs>
          <use href="#r" x="10" y="10" fill="#00ff00"/>
          <use xlink:href="#r" x="30" y="10" color="#ff0000" fill="currentColor"/>
          <use href="#sym" x="50" y="10" width="40" height="40"/>
          <use href="#cycA"/>
        </svg>
        """, 100, 60);

    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(img, 17, 17));
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(img, 37, 17));
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), pixel(img, 70, 30));
    assertEquals(0, pixel(img, 95, 30).getAlpha());
  }

  @Test
  void useResolvesCrossSvgSpriteSymbolFromOwnerDocument() throws Exception {
    final Element root = parseXml("""
        <div>
          <svg width="0" height="0">
            <defs>
              <symbol id="spriteBox" viewBox="0 0 10 10">
                <rect x="0" y="0" width="10" height="10" fill="#008000"/>
              </symbol>
            </defs>
          </svg>
          <svg id="target" viewBox="0 0 40 40">
            <use href="#spriteBox" x="10" y="10" width="20" height="20"/>
          </svg>
        </div>
        """);
    final Element target = (Element) root.getElementsByTagName("svg").item(1);
    final BufferedImage img = renderElement(target, 40, 40);
    assertEquals(new Color(0x00, 0x80, 0x00, 0xff), pixel(img, 20, 20));
    assertEquals(0, pixel(img, 5, 5).getAlpha());
  }

  @Test
  void clipPathSupportsUserSpaceObjectBoundingBoxClipRuleEmptyAndMissing() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 100 100">
          <defs>
            <clipPath id="userClip">
              <rect x="10" y="10" width="20" height="20"/>
            </clipPath>
            <clipPath id="obbClip" clipPathUnits="objectBoundingBox">
              <rect x="0" y="0" width="0.5" height="1"/>
            </clipPath>
            <clipPath id="holeClip">
              <path clip-rule="evenodd" d="M 10 50 H 50 V 90 H 10 Z M 20 60 V 80 H 40 V 60 Z"/>
            </clipPath>
            <clipPath id="emptyClip"/>
          </defs>
          <rect x="0" y="0" width="40" height="40" fill="#ff0000" clip-path="url(#userClip)"/>
          <rect x="50" y="10" width="40" height="30" fill="#00ff00" clip-path="url(#obbClip)"/>
          <rect x="0" y="45" width="55" height="50" fill="#0000ff" clip-path="url(#holeClip)"/>
          <rect x="60" y="60" width="30" height="30" fill="#ff00ff" clip-path="url(#emptyClip)"/>
          <rect x="80" y="80" width="15" height="15" fill="#00ffff" clip-path="url(#missing)"/>
        </svg>
        """, 100, 100);

    // userSpaceOnUse clip.
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), pixel(img, 20, 20));
    assertEquals(0, pixel(img, 5, 5).getAlpha());

    // objectBoundingBox clip: left half [50..70] visible, right half [70..90] clipped.
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(img, 60, 25));
    assertEquals(0, pixel(img, 80, 25).getAlpha());

    // clip-rule="evenodd" hollow square.
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), pixel(img, 15, 70));
    assertEquals(0, pixel(img, 30, 70).getAlpha());

    // Empty clipPath hides element completely.
    assertEquals(0, pixel(img, 70, 70).getAlpha());

    // Missing clipPath leaves element unclipped.
    assertEquals(new Color(0x00, 0xff, 0xff, 0xff), pixel(img, 87, 87));
  }

  @Test
  void maskSupportsLuminanceAlphaObjectBoundingBoxAndBreaksCycles() throws Exception {
    final BufferedImage img = render("""
        <svg viewBox="0 0 120 80">
          <defs>
            <mask id="lumMask" maskUnits="userSpaceOnUse" x="0" y="0" width="120" height="40">
              <rect x="0" y="0" width="40" height="40" fill="#ffffff"/>
              <rect x="40" y="0" width="40" height="40" fill="#808080"/>
              <rect x="80" y="0" width="40" height="40" fill="#000000"/>
            </mask>
            <mask id="alphaMask" mask-type="alpha" maskUnits="userSpaceOnUse" x="0" y="40" width="60" height="40">
              <rect x="0" y="40" width="30" height="40" fill="#000000"/>
              <rect x="30" y="40" width="30" height="40" fill="#000000" fill-opacity="0.5"/>
            </mask>
            <mask id="obbMask" maskContentUnits="objectBoundingBox">
              <rect x="0" y="0" width="0.5" height="1" fill="#ffffff"/>
            </mask>
            <mask id="cycMask">
              <rect x="0" y="0" width="20" height="20" fill="#ffffff" mask="url(#cycMask)"/>
            </mask>
          </defs>
          <rect x="0" y="0" width="120" height="40" fill="#ff0000" mask="url(#lumMask)"/>
          <rect x="0" y="40" width="60" height="40" fill="#0000ff" mask="url(#alphaMask)"/>
          <rect x="70" y="45" width="40" height="30" fill="#00ff00" mask="url(#obbMask)"/>
          <rect x="0" y="0" width="10" height="10" fill="#ffff00" mask="url(#cycMask)"/>
        </svg>
        """, 120, 80);

    // Luminance mask: white=255, gray~128, black=0.
    assertEquals(255, pixel(img, 20, 20).getAlpha());
    final int grayAlpha = pixel(img, 60, 20).getAlpha();
    assertTrue(grayAlpha >= 125 && grayAlpha <= 131, "Expected ~128 luminance alpha, got " + grayAlpha);
    assertEquals(0, pixel(img, 100, 20).getAlpha());

    // Alpha mask: opaque black=255, 50% black~128.
    assertEquals(255, pixel(img, 15, 60).getAlpha());
    final int halfAlpha = pixel(img, 45, 60).getAlpha();
    assertTrue(halfAlpha >= 125 && halfAlpha <= 131, "Expected ~128 alpha-mask alpha, got " + halfAlpha);

    // maskContentUnits="objectBoundingBox": left half [70..90] visible, right half [90..110] masked out.
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), pixel(img, 80, 60));
    assertEquals(0, pixel(img, 100, 60).getAlpha());
  }
}
