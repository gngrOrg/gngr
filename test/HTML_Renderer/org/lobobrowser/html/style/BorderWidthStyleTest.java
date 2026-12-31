/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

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
package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class BorderWidthStyleTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(
        new StringReader(html), "http://example.test/border-width.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static HTMLElementImpl byId(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl element = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(element);
    return element;
  }

  @Test
  void unspecifiedWidthWithSolidStyleUsesMedium() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
        #d { border-style: solid; }
        </style></head><body><div id="d"></div></body></html>
        """);

    final BorderInfo binfo = byId(doc, "d").getRenderState().getBorderInfo();
    assertNotNull(binfo);
    assertNotNull(binfo.insets);
    final int expected = HtmlValues.scaleToDevicePixels(3);
    assertEquals(expected, binfo.insets.top);
    assertEquals(expected, binfo.insets.right);
    assertEquals(expected, binfo.insets.bottom);
    assertEquals(expected, binfo.insets.left);
    assertEquals(HtmlInsets.TYPE_PIXELS, binfo.insets.topType);
    assertEquals(HtmlInsets.TYPE_PIXELS, binfo.insets.rightType);
    assertEquals(HtmlInsets.TYPE_PIXELS, binfo.insets.bottomType);
    assertEquals(HtmlInsets.TYPE_PIXELS, binfo.insets.leftType);
  }

  @ParameterizedTest
  @CsvSource({
      "thin, 1px",
      "medium, 3px",
      "thick, 5px",
      "0, 0px",
      "0px, 0px",
      "4px, 4px",
      "10px, 10px",
      "0.5em, 0.5em",
      "1rem, 1rem",
      "6pt, 6pt"
  })
  void borderWidthResolvesKeywordsAndLengths(final String inputWidth, final String expectedSpec) throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
        html { font-size: 20px; }
        #d { font-size: 16px; border-style: solid; border-width: %s; }
        </style></head><body><div id="d"></div></body></html>
        """.formatted(inputWidth));

    final RenderState rs = byId(doc, "d").getRenderState();
    final BorderInfo binfo = rs.getBorderInfo();
    assertNotNull(binfo);
    assertNotNull(binfo.insets);

    final int expected = HtmlValues.getPixelSize(expectedSpec, rs, -1);
    assertEquals(expected, binfo.insets.top);
    assertEquals(expected, binfo.insets.right);
    assertEquals(expected, binfo.insets.bottom);
    assertEquals(expected, binfo.insets.left);
  }

  @Test
  void noneAndHiddenStylesSkipInactiveSides() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
        #allNone { border-style: none; border-width: 10px; }
        #allHidden { border-style: hidden; border-width: 10px; }
        #mixed {
          border-top-style: solid;
          border-right-style: none;
          border-bottom-style: hidden;
          border-left-style: dashed;
          border-width: thin 8px thick 4px;
        }
        </style></head><body>
        <div id="allNone"></div>
        <div id="allHidden"></div>
        <div id="mixed"></div>
        </body></html>
        """);

    final BorderInfo allNone = byId(doc, "allNone").getRenderState().getBorderInfo();
    assertNotNull(allNone);
    assertNull(allNone.insets);

    final BorderInfo allHidden = byId(doc, "allHidden").getRenderState().getBorderInfo();
    assertNotNull(allHidden);
    assertNull(allHidden.insets);

    final BorderInfo mixed = byId(doc, "mixed").getRenderState().getBorderInfo();
    assertNotNull(mixed);
    assertNotNull(mixed.insets);
    assertEquals(HtmlValues.scaleToDevicePixels(1), mixed.insets.top);
    assertEquals(HtmlInsets.TYPE_PIXELS, mixed.insets.topType);
    assertEquals(0, mixed.insets.right);
    assertEquals(HtmlInsets.TYPE_UNDEFINED, mixed.insets.rightType);
    assertEquals(0, mixed.insets.bottom);
    assertEquals(HtmlInsets.TYPE_UNDEFINED, mixed.insets.bottomType);
    assertEquals(HtmlValues.getPixelSize("4px", null, 0), mixed.insets.left);
    assertEquals(HtmlInsets.TYPE_PIXELS, mixed.insets.leftType);
  }

  @Test
  void mixedPerSideWidthsPopulateEachSideIndependently() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
        #d { border-style: solid; border-width: thin 4px thick 0px; }
        </style></head><body><div id="d"></div></body></html>
        """);

    final BorderInfo binfo = byId(doc, "d").getRenderState().getBorderInfo();
    assertNotNull(binfo);
    assertNotNull(binfo.insets);
    assertEquals(HtmlValues.scaleToDevicePixels(1), binfo.insets.top);
    assertEquals(HtmlValues.getPixelSize("4px", null, 0), binfo.insets.right);
    assertEquals(HtmlValues.scaleToDevicePixels(5), binfo.insets.bottom);
    assertEquals(0, binfo.insets.left);
  }

  @Test
  void inheritInitialAndUnsetResolveIncludingOnRootElement() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html style="border-style: solid; border-top-width: inherit; border-right-width: initial; border-bottom-width: unset; border-left-width: thick;">
        <head><style>
        #pThin { border-top-width: thin; }
        #cThin { border-style: solid; border-top-width: inherit; }
        #pLen { border-top-width: 8px; }
        #cLen { border-style: solid; border-top-width: inherit; }
        #cInit { border-style: solid; border-top-width: initial; }
        #cUnset { border-style: solid; border-top-width: unset; }
        </style></head><body>
        <div id="pThin"><div id="cThin"></div></div>
        <div id="pLen"><div id="cLen"><div id="cInit"></div><div id="cUnset"></div></div></div>
        </body></html>
        """);

    final int medium = HtmlValues.scaleToDevicePixels(3);
    final int thin = HtmlValues.scaleToDevicePixels(1);
    final int thick = HtmlValues.scaleToDevicePixels(5);
    final int eightPx = HtmlValues.getPixelSize("8px", null, 0);

    final HTMLElementImpl html = (HTMLElementImpl) doc.getDocumentElement();
    final BorderInfo rootInfo = html.getRenderState().getBorderInfo();
    assertNotNull(rootInfo);
    assertNotNull(rootInfo.insets);
    assertEquals(medium, rootInfo.insets.top);
    assertEquals(medium, rootInfo.insets.right);
    assertEquals(medium, rootInfo.insets.bottom);
    assertEquals(thick, rootInfo.insets.left);

    assertEquals(thin, byId(doc, "cThin").getRenderState().getBorderInfo().insets.top);
    assertEquals(eightPx, byId(doc, "cLen").getRenderState().getBorderInfo().insets.top);
    assertEquals(medium, byId(doc, "cInit").getRenderState().getBorderInfo().insets.top);
    assertEquals(medium, byId(doc, "cUnset").getRenderState().getBorderInfo().insets.top);
  }
}
