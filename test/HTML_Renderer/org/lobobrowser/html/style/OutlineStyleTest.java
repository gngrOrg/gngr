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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class OutlineStyleTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/outline.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static HTMLElementImpl byId(final HTMLDocumentImpl doc, final String id) {
    return (HTMLElementImpl) doc.getElementById(id);
  }

  @ParameterizedTest
  @CsvSource({
      "thin, 1px",
      "medium, 3px",
      "thick, 5px",
      "10px, 10px",
      "0px, 0px",
      "-0px, 0px",
      "+0px, 0px",
      "0, 0px",
      "-0, 0px",
      "+0, 0px"
  })
  void outlineWidthGetterResolvesKeywordsAndLengths(final String inputWidth, final String expectedWidth) throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>#d { outline-style: solid; outline-width: " + inputWidth + "; outline-color: green; }</style></head>"
            + "<body><div id='d'></div></body></html>");

    final JStyleProperties style = byId(doc, "d").getCurrentStyle();
    assertEquals("solid", style.getOutlineStyle());
    assertEquals(expectedWidth, style.getOutlineWidth());
    assertNotNull(style.getOutline());
    assertTrue(style.getOutline().contains("solid"));
    assertTrue(style.getOutline().contains(expectedWidth));
  }

  @ParameterizedTest
  @ValueSource(strings = { "0px", "-0px", "+0px", "0", "-0", "+0", "0em", "0pt" })
  void zeroWidthReturnsNullOutlineInfo(final String widthSpec) throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>#d { outline: solid red " + widthSpec + "; }</style></head>"
            + "<body><div id='d'></div></body></html>");

    assertNull(byId(doc, "d").getRenderState().getOutlineInfo());
  }

  @Test
  void shorthandAndLonghandPopulateOutlineInfo() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "#sh { outline: 4px dashed #008000; }"
            + "#inv { color: rgb(10, 20, 30); outline: 6px solid invert; }"
            + "#cur { color: rgb(40, 50, 60); outline: 6px solid currentColor; }"
            + "#bad { color: rgb(70, 80, 90); outline-color: #fgfgfg; outline-style: solid; outline-width: 6px; }"
            + "#none { outline: solid red 10px; outline-style: none; }"
            + "#hidden { outline-style: hidden; outline-width: 10px; outline-color: red; }"
            + "#unset { width: 10px; }"
            + "</style></head><body>"
            + "<div id='sh'></div><div id='inv'></div><div id='cur'></div>"
            + "<div id='bad'></div><div id='none'></div><div id='hidden'></div><div id='unset'></div>"
            + "</body></html>");

    final OutlineInfo sh = byId(doc, "sh").getRenderState().getOutlineInfo();
    assertNotNull(sh);
    assertTrue(sh.isVisible());
    assertEquals(HtmlValues.BORDER_STYLE_DASHED, sh.style);
    assertEquals(new Color(0, 128, 0), sh.color);
    assertEquals(HtmlValues.getPixelSize("4px", null, 0), sh.width);

    final OutlineInfo inv = byId(doc, "inv").getRenderState().getOutlineInfo();
    assertNotNull(inv);
    assertEquals(new Color(10, 20, 30), inv.color);

    final OutlineInfo cur = byId(doc, "cur").getRenderState().getOutlineInfo();
    assertNotNull(cur);
    assertEquals(new Color(40, 50, 60), cur.color);

    final OutlineInfo bad = byId(doc, "bad").getRenderState().getOutlineInfo();
    assertNotNull(bad);
    assertEquals(new Color(70, 80, 90), bad.color);

    assertNull(byId(doc, "none").getRenderState().getOutlineInfo());
    assertNull(byId(doc, "hidden").getRenderState().getOutlineInfo());
    assertNull(byId(doc, "unset").getRenderState().getOutlineInfo());

    assertEquals("0px", byId(doc, "none").getCurrentStyle().getOutlineWidth());
    assertEquals("0px", byId(doc, "hidden").getCurrentStyle().getOutlineWidth());
    assertEquals("0px", byId(doc, "unset").getCurrentStyle().getOutlineWidth());
  }

  @Test
  void outlineWidthComputesToZeroWhenStyleIsNoneAndInheritsAsZero() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "html { outline: black none 12px; }"
            + "#parent { outline: black none 20px; }"
            + "#child { outline-color: red; outline-style: solid; outline-width: inherit; }"
            + "#impParent { outline: black none 20px !important; }"
            + "#impChild { outline-color: red; outline-style: solid; outline-width: inherit; }"
            + "</style></head><body>"
            + "<div id='parent'><div id='child'></div></div>"
            + "<div id='impParent'><div id='impChild'></div></div>"
            + "</body></html>");

    final HTMLElementImpl html = (HTMLElementImpl) doc.getDocumentElement();
    assertEquals("0px", html.getCurrentStyle().getOutlineWidth());

    assertEquals("0px", byId(doc, "parent").getCurrentStyle().getOutlineWidth());
    assertEquals("0px", byId(doc, "child").getCurrentStyle().getOutlineWidth());
    assertNull(byId(doc, "child").getRenderState().getOutlineInfo());

    assertEquals("0px", byId(doc, "impParent").getCurrentStyle().getOutlineWidth());
    assertEquals("0px", byId(doc, "impChild").getCurrentStyle().getOutlineWidth());
    assertNull(byId(doc, "impChild").getRenderState().getOutlineInfo());
  }

  @Test
  void outlineDoesNotApplyToTableColumnOrColumnGroup() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "#col { display: table-column; outline: solid red 10px; }"
            + "#cg { display: table-column-group; outline: solid red 10px; }"
            + "</style></head><body>"
            + "<div id='col'></div><div id='cg'></div>"
            + "</body></html>");

    assertNull(byId(doc, "col").getRenderState().getOutlineInfo());
    assertNull(byId(doc, "cg").getRenderState().getOutlineInfo());
    assertFalse(new OutlineInfo(HtmlValues.BORDER_STYLE_SOLID, new Color(255, 0, 0, 0), 4).isVisible());
    assertFalse(new OutlineInfo(HtmlValues.BORDER_STYLE_SOLID, Color.RED, 0).isVisible());
  }
}
