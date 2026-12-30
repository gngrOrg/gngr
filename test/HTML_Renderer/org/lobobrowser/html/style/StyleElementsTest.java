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

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class StyleElementsTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(
        new StringReader(html), "http://example.test/style-elements.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  @ParameterizedTest
  @CsvSource({
      "hsides, true, false, true, false",
      "HSIDES, true, false, true, false",
      "vsides, false, true, false, true",
      "VSIDES, false, true, false, true",
      "above, true, false, false, false",
      "below, false, false, true, false",
      "lhs, false, false, false, true",
      "rhs, false, true, false, false",
      "box, true, true, true, true",
      "border, true, true, true, true"
  })
  void tableFrameAttributeAppliesBordersToExpectedSides(final String frame, final boolean top,
      final boolean right, final boolean bottom, final boolean left) throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body><table id=\"t\" border=\"4\" frame=\"" + frame
            + "\"><tr><td>A</td></tr></table></body></html>");
    final HTMLElementImpl table = (HTMLElementImpl) doc.getElementById("t");
    assertNotNull(table);

    final BorderInfo binfo = table.getRenderState().getBorderInfo();
    assertNotNull(binfo);
    assertNotNull(binfo.insets);

    assertEquals(top ? HtmlValues.BORDER_STYLE_SOLID : HtmlValues.BORDER_STYLE_NONE, binfo.topStyle);
    assertEquals(top ? px(4) : 0, binfo.insets.top);
    assertEquals(right ? HtmlValues.BORDER_STYLE_SOLID : HtmlValues.BORDER_STYLE_NONE, binfo.rightStyle);
    assertEquals(right ? px(4) : 0, binfo.insets.right);
    assertEquals(bottom ? HtmlValues.BORDER_STYLE_SOLID : HtmlValues.BORDER_STYLE_NONE, binfo.bottomStyle);
    assertEquals(bottom ? px(4) : 0, binfo.insets.bottom);
    assertEquals(left ? HtmlValues.BORDER_STYLE_SOLID : HtmlValues.BORDER_STYLE_NONE, binfo.leftStyle);
    assertEquals(left ? px(4) : 0, binfo.insets.left);
  }

  @Test
  void tableFrameVoidAppliesNoBorders() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body><table id=\"t\" border=\"4\" frame=\"void\"><tr><td>A</td></tr></table></body></html>");
    final HTMLElementImpl table = (HTMLElementImpl) doc.getElementById("t");
    assertNotNull(table);

    final BorderInfo binfo = table.getRenderState().getBorderInfo();
    if (binfo != null) {
      assertEquals(HtmlValues.BORDER_STYLE_NONE, binfo.topStyle);
      assertEquals(HtmlValues.BORDER_STYLE_NONE, binfo.rightStyle);
      assertEquals(HtmlValues.BORDER_STYLE_NONE, binfo.bottomStyle);
      assertEquals(HtmlValues.BORDER_STYLE_NONE, binfo.leftStyle);
    }
  }
}
