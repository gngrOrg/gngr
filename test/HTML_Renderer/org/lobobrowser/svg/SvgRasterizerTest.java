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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class SvgRasterizerTest {

  private static byte[] utf8(final String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  @Test
  void isSvgDocumentAcceptsValidSvgAndRejectsNonSvgOrWrongMime() {
    assertTrue(SvgRasterizer.isSvgDocument(utf8("<svg/>"), "image/svg+xml", null));
    assertTrue(SvgRasterizer.isSvgDocument(utf8("<svg></svg>"), "image/svg+xml; charset=utf-8", null));
    assertTrue(SvgRasterizer.isSvgDocument(
        utf8("""
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- leading comment -->
            <!DOCTYPE svg PUBLIC "-//W3C//DTD SVG 1.1//EN" "http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd">
            <svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"/>
            """),
        null,
        null));
    assertTrue(SvgRasterizer.isSvgDocument(
        utf8("\uFEFF  <svg:svg xmlns:svg=\"http://www.w3.org/2000/svg\"/>"),
        "content/unknown",
        "https://example.invalid/icon.svg"));

    // PNG signature bytes must be rejected quickly.
    final byte[] pngMagic = new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
    assertFalse(SvgRasterizer.isSvgDocument(pngMagic, null, null));
    assertFalse(SvgRasterizer.isSvgDocument(pngMagic, "image/svg+xml", null));

    assertFalse(SvgRasterizer.isSvgDocument(null, "image/svg+xml", null));
    assertFalse(SvgRasterizer.isSvgDocument(new byte[0], "image/svg+xml", null));
    assertFalse(SvgRasterizer.isSvgDocument(utf8("<html><body>hi</body></html>"), null, null));
    assertFalse(SvgRasterizer.isSvgDocument(utf8("<svg/>"), "image/png", null));
    assertFalse(SvgRasterizer.isSvgDocument(utf8("<svg/>"), "text/html; charset=utf-8", null));
  }

  @Test
  void decodeRasterizesExplicitSizeAtCssPixelDimensions() {
    final BufferedImage img = SvgRasterizer.decode(utf8("""
        <svg xmlns="http://www.w3.org/2000/svg" width="40" height="20" viewBox="0 0 40 20">
          <rect x="0" y="0" width="40" height="20" fill="#00ff00"/>
          <rect x="0" y="0" width="20" height="20" fill="#ff0000"/>
        </svg>
        """));
    assertNotNull(img);
    assertEquals(40, img.getWidth());
    assertEquals(20, img.getHeight());
    assertEquals(Color.RED.getRGB(), img.getRGB(10, 10));
    assertEquals(Color.GREEN.getRGB(), img.getRGB(30, 10));
  }

  @Test
  void decodeHandlesViewBoxOnlyDefaultFallbackAndMaxDimensionClamping() {
    final BufferedImage vbOnly = SvgRasterizer.decode(utf8("""
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <rect width="100" height="100" fill="#0000ff"/>
        </svg>
        """));
    assertNotNull(vbOnly);
    // Contain-fit 1:1 ratio inside 300x150 default object size -> 150x150.
    assertEquals(150, vbOnly.getWidth());
    assertEquals(150, vbOnly.getHeight());

    final BufferedImage noSize = SvgRasterizer.decode(utf8("""
        <svg xmlns="http://www.w3.org/2000/svg">
          <rect width="10" height="10" fill="#ff0000"/>
        </svg>
        """));
    assertNotNull(noSize);
    assertEquals(300, noSize.getWidth());
    assertEquals(150, noSize.getHeight());

    final BufferedImage clamped = SvgRasterizer.decode(utf8("""
        <svg xmlns="http://www.w3.org/2000/svg" width="400" height="200">
          <rect width="400" height="200" fill="#00ff00"/>
        </svg>
        """), 100);
    assertNotNull(clamped);
    assertEquals(100, clamped.getWidth());
    assertEquals(50, clamped.getHeight());
  }

  @Test
  void decodeReturnsNullForZeroSizeMalformedAndNonSvgInputs() {
    assertNull(SvgRasterizer.decode(null));
    assertNull(SvgRasterizer.decode(new byte[0]));
    assertNull(SvgRasterizer.decode(utf8("<svg width=\"0\" height=\"20\"/>")));
    assertNull(SvgRasterizer.decode(utf8("<svg><unclosed></svg>")));
    assertNull(SvgRasterizer.decode(utf8("<html/>")));
  }

  @Test
  void decodeAllowsSafeDoctypeAndBlocksExternalEntityExpansion() {
    final BufferedImage withDoctype = SvgRasterizer.decode(utf8("""
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE svg PUBLIC "-//W3C//DTD SVG 1.1//EN"
          "http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd">
        <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20">
          <rect width="20" height="20" fill="#00ff00"/>
        </svg>
        """));
    assertNotNull(withDoctype);
    assertEquals(Color.GREEN.getRGB(), withDoctype.getRGB(10, 10));

    final String buildXmlUri = new File("build.xml").toURI().toString();
    final BufferedImage xxe = SvgRasterizer.decode(utf8("""
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE svg [
          <!ENTITY xxe SYSTEM "%s">
        ]>
        <svg xmlns="http://www.w3.org/2000/svg" width="200" height="30">
          <text x="0" y="20" fill="#ff0000" font-size="16">&xxe;</text>
        </svg>
        """.formatted(buildXmlUri)));
    if (xxe != null) {
      int redPixels = 0;
      for (int y = 0; y < xxe.getHeight(); y++) {
        for (int x = 0; x < xxe.getWidth(); x++) {
          final int argb = xxe.getRGB(x, y);
          final int alpha = (argb >>> 24) & 0xFF;
          final int red = (argb >>> 16) & 0xFF;
          final int green = (argb >>> 8) & 0xFF;
          if (alpha > 0 && red > 128 && green < 64) {
            redPixels++;
          }
        }
      }
      assertEquals(0, redPixels, "external entity content must not be expanded or rendered");
    }
  }
}
