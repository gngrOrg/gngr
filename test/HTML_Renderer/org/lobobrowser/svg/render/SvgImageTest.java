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
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.SvgRenderer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgImageTest {

  private static Element parseSvg(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static BufferedImage solidImage(final int w, final int h, final Color color) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setColor(color);
      g.fillRect(0, 0, w, h);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static SvgHostContext imageHost(final Map<String, Image> images, final AtomicInteger calls) {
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
        calls.incrementAndGet();
        return images.get(href);
      }
    };
  }

  private static BufferedImage render(final Element svg, final int w, final int h, final SvgHostContext host) {
    final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = out.createGraphics();
    try {
      SvgRenderer.paint(svg, g, w, h, host);
    } finally {
      g.dispose();
    }
    return out;
  }

  @Test
  void rendersHrefAndLegacyXlinkHrefAtSpecifiedBounds() throws Exception {
    final Element svg = parseSvg("""
        <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"
             width="100" height="60" viewBox="0 0 100 60">
          <image href="a.png" x="10" y="10" width="30" height="20"/>
          <image xlink:href="b.png" x="50" y="20" width="30" height="20"/>
        </svg>
        """);
    final AtomicInteger calls = new AtomicInteger();
    final SvgHostContext host = imageHost(Map.of(
        "a.png", solidImage(10, 10, Color.RED),
        "b.png", solidImage(10, 10, Color.BLUE)), calls);
    final BufferedImage out = render(svg, 100, 60, host);

    assertEquals(Color.RED.getRGB(), out.getRGB(25, 20));
    assertEquals(0, (out.getRGB(5, 20) >>> 24) & 0xFF);
    assertEquals(Color.BLUE.getRGB(), out.getRGB(65, 30));
    assertEquals(0, (out.getRGB(45, 30) >>> 24) & 0xFF);
  }

  @Test
  void preserveAspectRatioMeetSliceNoneAndMaxAlignment() throws Exception {
    final BufferedImage wide = solidImage(20, 10, Color.GREEN);
    final AtomicInteger calls = new AtomicInteger();
    final SvgHostContext host = imageHost(Map.of("w.png", wide), calls);

    // Default xMidYMid meet: 20x10 inside 40x40 -> scaled to 40x20 centered at y=[10,30)
    final Element meetSvg = parseSvg("""
        <svg width="40" height="40" viewBox="0 0 40 40">
          <image href="w.png" x="0" y="0" width="40" height="40"/>
        </svg>
        """);
    final BufferedImage meetOut = render(meetSvg, 40, 40, host);
    assertEquals(0, (meetOut.getRGB(20, 4) >>> 24) & 0xFF);
    assertEquals(Color.GREEN.getRGB(), meetOut.getRGB(20, 20));
    assertEquals(0, (meetOut.getRGB(20, 35) >>> 24) & 0xFF);

    // none: stretches to full 40x40
    final Element noneSvg = parseSvg("""
        <svg width="40" height="40" viewBox="0 0 40 40">
          <image href="w.png" x="0" y="0" width="40" height="40" preserveAspectRatio="none"/>
        </svg>
        """);
    final BufferedImage noneOut = render(noneSvg, 40, 40, host);
    assertEquals(Color.GREEN.getRGB(), noneOut.getRGB(20, 4));
    assertEquals(Color.GREEN.getRGB(), noneOut.getRGB(20, 35));

    // xMinYMin slice: covers 40x40 and clips overflow outside box
    final Element sliceSvg = parseSvg("""
        <svg width="80" height="60" viewBox="0 0 80 60">
          <image href="w.png" x="10" y="10" width="40" height="40" preserveAspectRatio="xMinYMin slice"/>
        </svg>
        """);
    final BufferedImage sliceOut = render(sliceSvg, 80, 60, host);
    assertEquals(Color.GREEN.getRGB(), sliceOut.getRGB(15, 15));
    assertEquals(Color.GREEN.getRGB(), sliceOut.getRGB(45, 45));
    assertEquals(0, (sliceOut.getRGB(55, 25) >>> 24) & 0xFF);

    // xMaxYMax meet: aligns to bottom y=[20,40)
    final Element maxSvg = parseSvg("""
        <svg width="40" height="40" viewBox="0 0 40 40">
          <image href="w.png" x="0" y="0" width="40" height="40" preserveAspectRatio="xMaxYMax meet"/>
        </svg>
        """);
    final BufferedImage maxOut = render(maxSvg, 40, 40, host);
    assertEquals(0, (maxOut.getRGB(20, 10) >>> 24) & 0xFF);
    assertEquals(Color.GREEN.getRGB(), maxOut.getRGB(20, 30));
  }

  @Test
  void appliesTransformOpacityClipPathAndMaskToImage() throws Exception {
    final AtomicInteger calls = new AtomicInteger();
    final SvgHostContext host = imageHost(Map.of("p.png", solidImage(20, 20, new Color(255, 0, 0, 255))), calls);

    final Element svg = parseSvg("""
        <svg width="100" height="60" viewBox="0 0 100 60">
          <defs>
            <clipPath id="c" clipPathUnits="objectBoundingBox">
              <rect x="0" y="0" width="0.5" height="1"/>
            </clipPath>
            <mask id="m" maskUnits="objectBoundingBox" maskContentUnits="objectBoundingBox">
              <rect x="0" y="0" width="1" height="0.5" fill="#ffffff"/>
            </mask>
          </defs>
          <image href="p.png" x="0" y="0" width="40" height="40"
                 transform="translate(10, 10)" opacity="0.5"
                 clip-path="url(#c)" mask="url(#m)"/>
        </svg>
        """);
    final BufferedImage out = render(svg, 100, 60, host);
    // Inside clip (left half) and mask (top half): translated to x=[10,30), y=[10,30)
    final int inside = out.getRGB(18, 18);
    final int alpha = (inside >>> 24) & 0xFF;
    assertTrue(alpha > 100 && alpha < 160, "expected ~50% alpha inside mask+clip, got " + alpha);
    assertEquals(0, (out.getRGB(38, 18) >>> 24) & 0xFF, "right half should be clipped");
    assertEquals(0, (out.getRGB(18, 38) >>> 24) & 0xFF, "bottom half should be masked out");
    assertEquals(0, (out.getRGB(5, 18) >>> 24) & 0xFF, "translate(10,10) should shift image right");
  }

  @Test
  void zeroNegativeDimensionsSkipResolveAndOmittedSizesUseIntrinsicDimensions() throws Exception {
    final AtomicInteger calls = new AtomicInteger();
    final SvgHostContext host = imageHost(Map.of("img.png", solidImage(24, 16, Color.MAGENTA)), calls);

    final Element badSvg = parseSvg("""
        <svg width="60" height="60" viewBox="0 0 60 60">
          <image href="img.png" x="0" y="0" width="0" height="20"/>
          <image href="img.png" x="0" y="0" width="20" height="-5"/>
          <image x="0" y="0" width="20" height="20"/>
        </svg>
        """);
    render(badSvg, 60, 60, host);
    assertEquals(0, calls.get(), "invalid dimensions or missing href must not call resolveImage");

    final Element omittedSvg = parseSvg("""
        <svg width="60" height="60" viewBox="0 0 60 60">
          <image href="img.png" x="5" y="5"/>
        </svg>
        """);
    final BufferedImage out = render(omittedSvg, 60, 60, host);
    assertEquals(Color.MAGENTA.getRGB(), out.getRGB(15, 12));
    assertEquals(Color.MAGENTA.getRGB(), out.getRGB(28, 20));
    assertEquals(0, (out.getRGB(30, 12) >>> 24) & 0xFF);
    assertEquals(0, (out.getRGB(15, 22) >>> 24) & 0xFF);
  }
}
