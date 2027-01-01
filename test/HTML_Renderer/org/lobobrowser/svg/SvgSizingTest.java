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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.SvgSizing.IntrinsicMetrics;
import org.lobobrowser.svg.SvgSizing.ResolvedSize;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgSizingTest {

  private static Element parseSvg(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static SvgHostContext hostWith(final double fontSize, final double rootFontSize, final double dpr) {
    return new SvgHostContext() {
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
        return fontSize;
      }

      @Override
      public double getRootFontSize() {
        return rootFontSize;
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
  void measureHandlesUnitsPercentNegativeAndAspectRatio() throws Exception {
    final Element emSvg = parseSvg("""
        <svg width="2em" height="1rem" viewBox="0 0 100 50"/>
        """);
    final IntrinsicMetrics emMetrics = SvgSizing.measure(emSvg, hostWith(20.0, 16.0, 1.0));
    assertEquals(40.0, emMetrics.widthCssPx(), 1e-9);
    assertEquals(16.0, emMetrics.heightCssPx(), 1e-9);
    assertEquals(2.0, emMetrics.aspectRatio(), 1e-9);

    final Element explicitRatio = parseSvg("""
        <svg width="80" height="40px"/>
        """);
    final IntrinsicMetrics ratioMetrics = SvgSizing.measure(explicitRatio, SvgHostContext.STANDALONE);
    assertEquals(80.0, ratioMetrics.widthCssPx(), 1e-9);
    assertEquals(40.0, ratioMetrics.heightCssPx(), 1e-9);
    assertEquals(2.0, ratioMetrics.aspectRatio(), 1e-9);

    final Element percentAndNeg = parseSvg("""
        <svg width="50%" height="-10"/>
        """);
    final IntrinsicMetrics pnMetrics = SvgSizing.measure(percentAndNeg, SvgHostContext.STANDALONE);
    assertNotNull(pnMetrics.widthAttr());
    assertNull(pnMetrics.widthCssPx());
    assertNull(pnMetrics.heightAttr());
    assertNull(pnMetrics.aspectRatio());
  }

  @Test
  void resolveBoxCssPxHandlesCssOverrideAspectRatioPercentAndDefault() throws Exception {
    final Element viewBoxOnly = parseSvg("<svg viewBox=\"0 0 100 100\"/>");
    final IntrinsicMetrics square = SvgSizing.measure(viewBoxOnly, SvgHostContext.STANDALONE);
    assertEquals(new ResolvedSize(150.0, 150.0), SvgSizing.resolveBoxCssPx(square, null, null, 800, 600));
    assertEquals(new ResolvedSize(64.0, 64.0), SvgSizing.resolveBoxCssPx(square, 64.0, null, 800, 600));
    assertEquals(new ResolvedSize(48.0, 48.0), SvgSizing.resolveBoxCssPx(square, null, 48.0, 800, 600));

    final Element wide = parseSvg("<svg viewBox=\"0 0 400 100\"/>");
    final IntrinsicMetrics wideMetrics = SvgSizing.measure(wide, SvgHostContext.STANDALONE);
    assertEquals(new ResolvedSize(300.0, 75.0), SvgSizing.resolveBoxCssPx(wideMetrics, null, null, 800, 600));

    final Element attrAndCss = parseSvg("<svg width=\"20\" height=\"40\"/>");
    final IntrinsicMetrics attrMetrics = SvgSizing.measure(attrAndCss, SvgHostContext.STANDALONE);
    // CSS width overrides width attribute while null CSS height falls back to height attribute.
    assertEquals(new ResolvedSize(100.0, 40.0), SvgSizing.resolveBoxCssPx(attrMetrics, 100.0, null, 800, 600));
    assertEquals(new ResolvedSize(50.0, 30.0), SvgSizing.resolveBoxCssPx(attrMetrics, 50.0, 30.0, 800, 600));

    final Element percentSvg = parseSvg("<svg width=\"50%\" viewBox=\"0 0 2 1\"/>");
    final IntrinsicMetrics pctMetrics = SvgSizing.measure(percentSvg, SvgHostContext.STANDALONE);
    assertEquals(new ResolvedSize(200.0, 100.0), SvgSizing.resolveBoxCssPx(pctMetrics, null, null, 400, 300));

    final Element bare = parseSvg("<svg/>");
    final IntrinsicMetrics bareMetrics = SvgSizing.measure(bare, SvgHostContext.STANDALONE);
    assertEquals(new ResolvedSize(300.0, 150.0), SvgSizing.resolveBoxCssPx(bareMetrics, null, null, 800, 600));
  }

  @Test
  void computeViewportTransformHandlesViewBoxEmptyAndDprScale() throws Exception {
    final Element emptyVb = parseSvg("<svg viewBox=\"0 0 0 100\"/>");
    assertNull(SvgSizing.computeViewportTransform(emptyVb, 100, 100, 1.0));

    final Element noVb = parseSvg("<svg width=\"40\" height=\"40\"/>");
    final AffineTransform tx72 = SvgSizing.computeViewportTransform(noVb, 30, 30, 0.75);
    assertNotNull(tx72);
    assertEquals(0.75, tx72.getScaleX(), 1e-9);
    assertEquals(0.75, tx72.getScaleY(), 1e-9);

    final Element withVb = parseSvg("<svg viewBox=\"0 0 50 50\"/>");
    final AffineTransform txVb = SvgSizing.computeViewportTransform(withVb, 100, 100, 0.75);
    assertNotNull(txVb);
    assertEquals(2.0, txVb.getScaleX(), 1e-9);
    assertEquals(2.0, txVb.getScaleY(), 1e-9);
  }
}
