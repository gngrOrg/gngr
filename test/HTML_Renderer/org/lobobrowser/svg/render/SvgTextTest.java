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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.SvgRenderer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgTextTest {

  private static Element parseSvg(final String xml) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    return doc.getDocumentElement();
  }

  private static BufferedImage render(final Element svg, final int width, final int height) {
    final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = image.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      SvgRenderer.paint(svg, g, width, height, SvgHostContext.STANDALONE);
    } finally {
      g.dispose();
    }
    return image;
  }

  private static int countMatching(
      final BufferedImage img,
      final int x0,
      final int y0,
      final int x1,
      final int y1,
      final Color target,
      final int tolerance) {
    int count = 0;
    final int minX = Math.max(0, x0);
    final int minY = Math.max(0, y0);
    final int maxX = Math.min(img.getWidth(), x1);
    final int maxY = Math.min(img.getHeight(), y1);
    for (int y = minY; y < maxY; y++) {
      for (int x = minX; x < maxX; x++) {
        final int argb = img.getRGB(x, y);
        final int a = (argb >>> 24) & 0xFF;
        if (a < 128) {
          continue;
        }
        final int r = (argb >>> 16) & 0xFF;
        final int g = (argb >>> 8) & 0xFF;
        final int b = argb & 0xFF;
        if (Math.abs(r - target.getRed()) <= tolerance
            && Math.abs(g - target.getGreen()) <= tolerance
            && Math.abs(b - target.getBlue()) <= tolerance) {
          count++;
        }
      }
    }
    return count;
  }

  private static int[] inkBounds(final BufferedImage img) {
    int minX = img.getWidth();
    int minY = img.getHeight();
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if (((img.getRGB(x, y) >>> 24) & 0xFF) > 32) {
          minX = Math.min(minX, x);
          minY = Math.min(minY, y);
          maxX = Math.max(maxX, x);
          maxY = Math.max(maxY, y);
        }
      }
    }
    return new int[] { minX, minY, maxX, maxY };
  }

  @Test
  void rendersBasicTextWithFill() throws Exception {
    final Element svg = parseSvg("""
        <svg xmlns="http://www.w3.org/2000/svg" width="200" height="80" viewBox="0 0 200 80">
          <text x="10" y="50" font-size="36" fill="#ff0000">SVG</text>
        </svg>
        """);
    final BufferedImage img = render(svg, 200, 80);
    assertTrue(countMatching(img, 0, 0, 200, 80, Color.RED, 16) > 100);
  }

  @Test
  void textAnchorShiftsHorizontally() throws Exception {
    final Element startSvg = parseSvg("""
        <svg width="240" height="60" viewBox="0 0 240 60">
          <text x="120" y="40" font-size="24" text-anchor="start" fill="#000000">Hello</text>
        </svg>
        """);
    final Element middleSvg = parseSvg("""
        <svg width="240" height="60" viewBox="0 0 240 60">
          <text x="120" y="40" font-size="24" text-anchor="middle" fill="#000000">Hello</text>
        </svg>
        """);
    final Element endSvg = parseSvg("""
        <svg width="240" height="60" viewBox="0 0 240 60">
          <text x="120" y="40" font-size="24" text-anchor="end" fill="#000000">Hello</text>
        </svg>
        """);

    final int[] startB = inkBounds(render(startSvg, 240, 60));
    final int[] midB = inkBounds(render(middleSvg, 240, 60));
    final int[] endB = inkBounds(render(endSvg, 240, 60));

    assertTrue(startB[0] >= 118, "start should begin at or after x=120");
    assertTrue(endB[2] <= 122, "end should finish at or before x=120");
    assertTrue(midB[0] < 120 && midB[2] > 120, "middle should straddle x=120");
  }

  @Test
  void dominantBaselineShiftsVertically() throws Exception {
    final Element alphaSvg = parseSvg("""
        <svg width="200" height="120" viewBox="0 0 200 120">
          <text x="10" y="60" font-size="28" dominant-baseline="alphabetic">HI</text>
        </svg>
        """);
    final Element centralSvg = parseSvg("""
        <svg width="200" height="120" viewBox="0 0 200 120">
          <text x="10" y="60" font-size="28" dominant-baseline="central">HI</text>
        </svg>
        """);
    final Element hangingSvg = parseSvg("""
        <svg width="200" height="120" viewBox="0 0 200 120">
          <text x="10" y="60" font-size="28" dominant-baseline="hanging">HI</text>
        </svg>
        """);
    final Element topSvg = parseSvg("""
        <svg width="200" height="120" viewBox="0 0 200 120">
          <text x="10" y="60" font-size="28" dominant-baseline="text-before-edge">HI</text>
        </svg>
        """);

    final int[] alphaB = inkBounds(render(alphaSvg, 200, 120));
    final int[] centralB = inkBounds(render(centralSvg, 200, 120));
    final int[] hangingB = inkBounds(render(hangingSvg, 200, 120));
    final int[] topB = inkBounds(render(topSvg, 200, 120));

    assertTrue(alphaB[1] < centralB[1], "central should shift down relative to alphabetic");
    assertTrue(centralB[1] < hangingB[1], "hanging should shift down relative to central");
    assertTrue(hangingB[1] < topB[1], "text-before-edge should shift down relative to hanging");
  }

  @Test
  void tspanSupportsDxDyChunkingStyleOverridesAndVisibilityOverride() throws Exception {
    final Element svg = parseSvg("""
        <svg width="260" height="100" viewBox="0 0 260 100">
          <text x="10" y="40" font-size="28" visibility="hidden" fill="#ff0000">
            Hide
            <tspan x="10" y="40" visibility="visible" fill="#00ff00">R</tspan>
            <tspan dx="10" dy="30" visibility="visible" fill="#0000ff" font-weight="bold">B</tspan>
          </text>
        </svg>
        """);
    final BufferedImage img = render(svg, 260, 100);
    assertEquals(0, countMatching(img, 0, 0, 260, 100, Color.RED, 16));
    assertTrue(countMatching(img, 0, 0, 100, 55, Color.GREEN, 16) > 30);
    assertTrue(countMatching(img, 20, 40, 160, 95, Color.BLUE, 16) > 30);
  }

  @Test
  void multiValueCoordListPlacesCharactersIndependently() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="60" viewBox="0 0 200 60">
          <text x="10 80 150" y="40" font-size="24" fill="#ff0000">III</text>
        </svg>
        """);
    final BufferedImage img = render(svg, 200, 60);
    assertTrue(countMatching(img, 5, 10, 30, 50, Color.RED, 16) > 10);
    assertTrue(countMatching(img, 75, 10, 100, 50, Color.RED, 16) > 10);
    assertTrue(countMatching(img, 145, 10, 170, 50, Color.RED, 16) > 10);
    assertEquals(0, countMatching(img, 40, 10, 65, 50, Color.RED, 16));
  }

  @Test
  void xmlSpaceDefaultCollapsesAndPreserveKeepsSpaces() throws Exception {
    final Element defaultSvg = parseSvg("""
        <svg width="300" height="60" viewBox="0 0 300 60">
          <text x="10" y="40" font-size="20">   A     B   </text>
        </svg>
        """);
    final Element preserveSvg = parseSvg("""
        <svg width="300" height="60" viewBox="0 0 300 60">
          <text x="10" y="40" font-size="20" xml:space="preserve">   A     B   </text>
        </svg>
        """);

    final SvgStyle defStyle = SvgStyle.root(defaultSvg, SvgHostContext.STANDALONE, 300, 60);
    final SvgStyle preStyle = SvgStyle.root(preserveSvg, SvgHostContext.STANDALONE, 300, 60);
    final Element defText = (Element) defaultSvg.getElementsByTagName("text").item(0);
    final Element preText = (Element) preserveSvg.getElementsByTagName("text").item(0);

    final Rectangle2D defBounds = SvgTextLayout.computeBounds(defText, defStyle, SvgHostContext.STANDALONE, 300, 60);
    final Rectangle2D preBounds = SvgTextLayout.computeBounds(preText, preStyle, SvgHostContext.STANDALONE, 300, 60);
    assertNotNull(defBounds);
    assertNotNull(preBounds);
    assertTrue(preBounds.getMinX() > defBounds.getMinX() + 5.0, "preserve should retain leading spaces");
    assertTrue(preBounds.getWidth() > defBounds.getWidth() + 10.0, "preserve should retain internal spaces");
  }

  @Test
  void strokedGradientAndUnderlinedTextRender() throws Exception {
    final Element svg = parseSvg("""
        <svg width="220" height="90" viewBox="0 0 220 90">
          <defs>
            <linearGradient id="tg" x1="0%" y1="0%" x2="100%" y2="0%">
              <stop offset="0%" stop-color="#00ff00"/>
              <stop offset="100%" stop-color="#00ff00"/>
            </linearGradient>
          </defs>
          <text x="10" y="38" font-size="34" fill="none" stroke="#ff0000" stroke-width="2">OOO</text>
          <text x="10" y="75" font-size="30" fill="url(#tg)" text-decoration="underline">HHH</text>
        </svg>
        """);
    final BufferedImage img = render(svg, 220, 90);
    assertTrue(countMatching(img, 0, 0, 220, 48, Color.RED, 16) > 50);
    assertTrue(countMatching(img, 0, 45, 220, 90, Color.GREEN, 16) > 80);
  }

  @Test
  void textInsideClipPathClipsRect() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="80" viewBox="0 0 200 80">
          <defs>
            <clipPath id="tc">
              <text x="10" y="60" font-size="50" font-weight="bold">MMM</text>
            </clipPath>
          </defs>
          <rect x="0" y="0" width="200" height="80" fill="#0000ff" clip-path="url(#tc)"/>
        </svg>
        """);
    final BufferedImage img = render(svg, 200, 80);
    final int bluePixels = countMatching(img, 0, 0, 200, 80, Color.BLUE, 16);
    assertTrue(bluePixels > 200, "clipped rect should paint blue glyphs");
    assertTrue(bluePixels < 200 * 80 / 2, "clipped rect should leave background unclipped regions transparent");
  }

  @Test
  void tinyFractionalFontSizeInScaledViewBoxRendersCrisply() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="200" viewBox="0 0 10 10">
          <text x="0.5" y="7" font-size="0.8" fill="#ff0000">SVG</text>
        </svg>
        """);
    final BufferedImage img = render(svg, 200, 200);
    assertTrue(countMatching(img, 0, 0, 200, 200, Color.RED, 16) > 40);
  }

  @Test
  void anchorWrapsShapesAndInlineText() throws Exception {
    final Element svg = parseSvg("""
        <svg width="200" height="80" viewBox="0 0 200 80">
          <a href="https://example.invalid">
            <rect x="0" y="0" width="40" height="40" fill="#00ff00"/>
          </a>
          <text x="50" y="40" font-size="28" fill="#ff0000">
            <a href="https://example.invalid">Link</a>
          </text>
        </svg>
        """);
    final BufferedImage img = render(svg, 200, 80);
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), new Color(img.getRGB(20, 20), true));
    assertTrue(countMatching(img, 45, 5, 195, 55, Color.RED, 16) > 50);
  }
}
