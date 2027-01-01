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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.geom.Path2D;
import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.SvgHostContext;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgStyleTest {

  private static Element parseSvg(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static SvgHostContext colorHost(final Color inherited, final @Nullable Color declaredOnTarget, final Element target) {
    return new SvgHostContext() {
      @Override
      public Color getInheritedColor(final Element svgRoot) {
        return inherited;
      }

      @Override
      public @Nullable Color getDeclaredCssColor(final Element element) {
        return element == target ? declaredOnTarget : null;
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
    };
  }

  @Test
  void defaultsMatchSvgSpec() throws Exception {
    final Element svg = parseSvg("<svg/>");
    final SvgStyle style = SvgStyle.root(svg, SvgHostContext.STANDALONE, 100, 100);
    assertEquals(Color.BLACK, style.resolveFillColor());
    assertNull(style.resolveStrokeColor());
    assertEquals(1.0, style.strokeWidth(), 1e-9);
    assertEquals(Path2D.WIND_NON_ZERO, style.fillRule());
    assertEquals(4.0f, style.strokeMiterLimit(), 1e-6f);
    assertTrue(style.visible());
    assertFalse(style.displayNone());
    assertEquals(1.0, style.opacity(), 1e-9);
  }

  @Test
  void inlineStyleOverridesAttributesAndSupportsInherit() throws Exception {
    final Element svg = parseSvg("""
        <svg fill="red" stroke="blue" stroke-width="2" fill-rule="evenodd">
          <g fill="green" style="fill: #0000ff">
            <rect fill="inherit" stroke="inherit"/>
          </g>
        </svg>
        """);
    final Element g = (Element) svg.getElementsByTagName("g").item(0);
    final Element rect = (Element) svg.getElementsByTagName("rect").item(0);

    final SvgStyle rootStyle = SvgStyle.root(svg, SvgHostContext.STANDALONE, 100, 100);
    final SvgStyle gStyle = rootStyle.deriveFor(g, SvgHostContext.STANDALONE, 100, 100);
    final SvgStyle rectStyle = gStyle.deriveFor(rect, SvgHostContext.STANDALONE, 100, 100);

    assertEquals(Color.RED, rootStyle.resolveFillColor());
    assertEquals(Color.BLUE, gStyle.resolveFillColor());
    assertEquals(Color.BLUE, rectStyle.resolveFillColor());
    assertEquals(Color.BLUE, rectStyle.resolveStrokeColor());
    assertEquals(Path2D.WIND_EVEN_ODD, rectStyle.fillRule());
  }

  @Test
  void currentColorFollowsHostAndDeclaredOverrides() throws Exception {
    final Element svg = parseSvg("""
        <svg fill="currentColor">
          <g color="green">
            <rect/>
          </g>
        </svg>
        """);
    final Element g = (Element) svg.getElementsByTagName("g").item(0);
    final Element rect = (Element) svg.getElementsByTagName("rect").item(0);

    final SvgHostContext host = colorHost(Color.ORANGE, Color.MAGENTA, rect);
    final SvgStyle rootStyle = SvgStyle.root(svg, host, 100, 100);
    final SvgStyle gStyle = rootStyle.deriveFor(g, host, 100, 100);
    final SvgStyle rectStyle = gStyle.deriveFor(rect, host, 100, 100);

    assertEquals(Color.ORANGE, rootStyle.resolveFillColor());
    assertEquals(new Color(0x008000), gStyle.resolveFillColor());
    assertEquals(Color.MAGENTA, rectStyle.resolveFillColor());
  }

  @Test
  void dashArraySanitizesOddZeroNegativeOffsetAndMiterLimit() throws Exception {
    final Element svg = parseSvg("""
        <svg>
          <path id="odd" stroke="black" stroke-dasharray="4, 2, 1" stroke-dashoffset="-3" stroke-miterlimit="0.5"/>
          <path id="zero" stroke="black" stroke-dasharray="0 0"/>
        </svg>
        """);
    final Element odd = (Element) svg.getElementsByTagName("path").item(0);
    final Element zero = (Element) svg.getElementsByTagName("path").item(1);

    final SvgStyle root = SvgStyle.root(svg, SvgHostContext.STANDALONE, 100, 100);
    final SvgStyle oddStyle = root.deriveFor(odd, SvgHostContext.STANDALONE, 100, 100);
    assertArrayEquals(new float[] { 4f, 2f, 1f, 4f, 2f, 1f }, oddStyle.strokeDashArray(), 1e-6f);
    assertEquals(4.0f, oddStyle.strokeMiterLimit(), 1e-6f);
    final BasicStroke oddStroke = oddStyle.createStroke();
    assertNotNull(oddStroke);
    assertEquals(11.0f, oddStroke.getDashPhase(), 1e-5f);

    final SvgStyle zeroStyle = root.deriveFor(zero, SvgHostContext.STANDALONE, 100, 100);
    assertNull(zeroStyle.strokeDashArray());
    assertNotNull(zeroStyle.createStroke());
  }

  @Test
  void visibilityOverrideAndDisplayNone() throws Exception {
    final Element svg = parseSvg("""
        <svg visibility="hidden">
          <rect visibility="visible" display="none"/>
        </svg>
        """);
    final Element rect = (Element) svg.getElementsByTagName("rect").item(0);
    final SvgStyle root = SvgStyle.root(svg, SvgHostContext.STANDALONE, 100, 100);
    final SvgStyle rectStyle = root.deriveFor(rect, SvgHostContext.STANDALONE, 100, 100);
    assertFalse(root.visible());
    assertTrue(rectStyle.visible());
    assertTrue(rectStyle.displayNone());
  }
}
