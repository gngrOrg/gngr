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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.Color;
import java.awt.Image;
import java.awt.geom.Rectangle2D;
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

class SvgHitTesterTest {

  private static Element parseSvg(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static Element byId(final Element root, final String id) {
    final var list = root.getElementsByTagName("*");
    for (int i = 0; i < list.getLength(); i++) {
      final Element el = (Element) list.item(i);
      if (id.equals(el.getAttribute("id"))) {
        return el;
      }
    }
    throw new AssertionError("Element not found: " + id);
  }

  @Test
  void topmostOverlappingShapeWinsAndEmptySpaceReturnsNull() throws Exception {
    final Element svg = parseSvg("""
        <svg width="100" height="100" viewBox="0 0 100 100">
          <rect id="back" x="10" y="10" width="60" height="60" fill="#ff0000"/>
          <rect id="front" x="30" y="30" width="60" height="60" fill="#00ff00"/>
        </svg>
        """);
    assertSame(byId(svg, "back"), SvgRenderer.hitTest(svg, 100, 100, 15, 15));
    assertSame(byId(svg, "front"), SvgRenderer.hitTest(svg, 100, 100, 50, 50));
    assertSame(byId(svg, "front"), SvgRenderer.hitTest(svg, 100, 100, 80, 80));
    assertNull(SvgRenderer.hitTest(svg, 100, 100, 5, 5));
    assertNull(SvgRenderer.hitTest(svg, 100, 100, 120, 50));
  }

  @Test
  void respectsViewBoxTransformsNestedSvgAndClipPath() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="200" viewBox="0 0 100 100">
          <defs>
            <clipPath id="cp">
              <rect x="0" y="0" width="20" height="20"/>
            </clipPath>
          </defs>
          <g transform="translate(10, 10)">
            <rect id="clipped" x="0" y="0" width="40" height="40" fill="#ff0000" clip-path="url(#cp)"/>
          </g>
          <svg x="50" y="50" width="40" height="40" viewBox="0 0 20 20">
            <rect id="nested" x="0" y="0" width="10" height="10" fill="#0000ff"/>
          </svg>
        </svg>
        """);
    // Inside clip (user 15,15 -> device 30,30)
    assertSame(byId(svg, "clipped"), SvgRenderer.hitTest(svg, 200, 200, 30, 30));
    // Outside clip (user 35,35 -> device 70,70)
    assertNull(SvgRenderer.hitTest(svg, 200, 200, 70, 70));
    // Inside nested svg rect (nested user 5,5 -> outer user 60,60 -> device 120,120)
    assertSame(byId(svg, "nested"), SvgRenderer.hitTest(svg, 200, 200, 120, 120));
    // Outside nested svg rect (outer user 80,80 -> device 160,160)
    assertNull(SvgRenderer.hitTest(svg, 200, 200, 160, 160));
  }

  @Test
  void strokeOnlyShapeHitsStrokeRingAndMissesInterior() throws Exception {
    final Element svg = parseSvg("""
        <svg width="100" height="100" viewBox="0 0 100 100">
          <rect id="ring" x="20" y="20" width="60" height="60" fill="none" stroke="#000000" stroke-width="6"/>
        </svg>
        """);
    assertSame(byId(svg, "ring"), SvgRenderer.hitTest(svg, 100, 100, 20, 50));
    assertNull(SvgRenderer.hitTest(svg, 100, 100, 50, 50));
  }

  @Test
  void pointerEventsModesControlHitSensitivity() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="100" viewBox="0 0 200 100">
          <rect id="none" x="0" y="0" width="20" height="20" fill="#ff0000" pointer-events="none"/>
          <rect id="hiddenPainted" x="25" y="0" width="20" height="20" fill="#ff0000" visibility="hidden"/>
          <rect id="hiddenAll" x="50" y="0" width="20" height="20" fill="none" visibility="hidden" pointer-events="all"/>
          <rect id="fillOnly" x="75" y="0" width="20" height="20" fill="none" stroke="#000000" stroke-width="6" pointer-events="fill"/>
          <rect id="strokeOnly" x="100" y="0" width="20" height="20" fill="#00ff00" stroke="#000000" stroke-width="6" pointer-events="stroke"/>
          <path id="bbox" d="M 140 10 L 180 10 L 140 50 Z" fill="none" pointer-events="bounding-box"/>
        </svg>
        """);
    assertNull(SvgRenderer.hitTest(svg, 200, 100, 10, 10));
    assertNull(SvgRenderer.hitTest(svg, 200, 100, 35, 10));
    assertSame(byId(svg, "hiddenAll"), SvgRenderer.hitTest(svg, 200, 100, 60, 10));
    assertSame(byId(svg, "fillOnly"), SvgRenderer.hitTest(svg, 200, 100, 85, 10));
    assertNull(SvgRenderer.hitTest(svg, 200, 100, 110, 10));
    assertSame(byId(svg, "strokeOnly"), SvgRenderer.hitTest(svg, 200, 100, 100, 10));
    // Inside bounding box of triangle but outside its filled area
    assertSame(byId(svg, "bbox"), SvgRenderer.hitTest(svg, 200, 100, 175, 45));
  }

  @Test
  void textTspanAndInlineAnchorReturnInnerOwnerElement() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="80" viewBox="0 0 200 80">
          <text id="txt" x="10" y="45" font-size="24">
            <a id="lnk" href="https://example.invalid"><tspan id="sp">Click</tspan></a>
          </text>
        </svg>
        """);
    final Element sp = byId(svg, "sp");
    final SvgStyle style = SvgStyle.root(svg, SvgHostContext.STANDALONE, 200, 80);
    final Rectangle2D bounds = SvgTextLayout.computeBounds(byId(svg, "txt"), style, SvgHostContext.STANDALONE, 200, 80);
    assertNotNull(bounds);
    final Element hit = SvgRenderer.hitTest(svg, 200, 80, bounds.getCenterX(), bounds.getCenterY());
    assertSame(sp, hit);
  }

  @Test
  void useElementReportsUseNodeAndImageHitsWithinBounds() throws Exception {
    final Element svg = parseSvg("""
        <svg width="160" height="80" viewBox="0 0 160 80">
          <defs>
            <rect id="proto" x="0" y="0" width="30" height="30" fill="#ff0000"/>
          </defs>
          <use id="inst" href="#proto" x="10" y="10"/>
          <image id="pic" href="p.png" x="80" y="10" width="40" height="30"/>
        </svg>
        """);
    final SvgHostContext host = new SvgHostContext() {
      @Override
      public Color getInheritedColor(final Element svgRoot) {
        return Color.BLACK;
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
        return 1.0;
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

      @Override
      public @Nullable Image resolveImage(final Element imageElement, final String href) {
        return new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
      }
    };

    assertSame(byId(svg, "inst"), SvgRenderer.hitTest(svg, 160, 80, 25, 25, host));
    assertSame(byId(svg, "pic"), SvgRenderer.hitTest(svg, 160, 80, 100, 25, host));
    assertNull(SvgRenderer.hitTest(svg, 160, 80, 60, 25, host));
    assertEquals("inst", SvgRenderer.hitTest(svg, 160, 80, 20, 20, host).getAttribute("id"));
  }
}
