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

package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;

class CssCustomPropertiesTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/css-vars.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, "text/html");
    doc.load();
    assertNotNull(doc);
    doc.primeNodeData();
    return doc;
  }

  @Test
  void resolvesInheritedOverriddenAndFallbackVars() throws Exception {
    final String html = "<!DOCTYPE html><html><head><style>"
        + ":root { --fg: #112233; --border-val: 2px solid #445566; }"
        + ".child { color: var(--fg); border: var(--missing, 3px solid #778899); }"
        + ".override { --fg: #aa0000; color: var(--fg); }"
        + "</style></head><body>"
        + "<div id='parent'>"
        + "  <div id='child' class='child'></div>"
        + "  <div id='override' class='override'></div>"
        + "  <div id='inline' class='child' style='--fg: #00aa00;'></div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = parseHtml(html);
    final HTMLElementImpl child = (HTMLElementImpl) doc.getElementById("child");
    final HTMLElementImpl override = (HTMLElementImpl) doc.getElementById("override");
    final HTMLElementImpl inline = (HTMLElementImpl) doc.getElementById("inline");

    assertEquals("#112233", child.getCurrentStyle().getColor());
    assertEquals("#112233", child.getCurrentStyle().getPropertyValue("--fg"));
    assertEquals("3px", child.getCurrentStyle().getBorderTopWidth());
    assertEquals("solid", child.getCurrentStyle().getBorderTopStyle());
    assertEquals("#778899", child.getCurrentStyle().getBorderTopColor());

    assertEquals("#aa0000", override.getCurrentStyle().getColor());
    assertEquals("#aa0000", override.getCurrentStyle().getPropertyValue("--fg"));

    assertEquals("#00aa00", inline.getCurrentStyle().getColor());
    assertEquals("#00aa00", inline.getCurrentStyle().getPropertyValue("--fg"));
  }

  @Test
  void resolvesVarsInPseudoElementsAndStickyPosition() throws Exception {
    final String html = "<!DOCTYPE html><html><head><style>"
        + ":root { --label: 'hi'; --fg: #123456; --pos: sticky; }"
        + ".tag::before { content: var(--label); color: var(--fg); }"
        + ".sticky-box { position: var(--pos); }"
        + ".normal-box { position: relative; }"
        + "</style></head><body>"
        + "<div id='tag' class='tag'></div>"
        + "<div id='sticky' class='sticky-box'></div>"
        + "<div id='normal' class='normal-box'></div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = parseHtml(html);
    final HTMLElementImpl tag = (HTMLElementImpl) doc.getElementById("tag");
    final GeneratedElement before = (GeneratedElement) tag.getBeforeNode();
    assertNotNull(before);
    assertEquals("hi", before.getChildrenArray()[0].getNodeValue());
    assertEquals("#123456", before.getCurrentStyle().getColor());

    final HTMLElementImpl sticky = (HTMLElementImpl) doc.getElementById("sticky");
    final HTMLElementImpl normal = (HTMLElementImpl) doc.getElementById("normal");
    assertEquals("sticky", sticky.getCurrentStyle().getPosition());
    assertEquals(RenderState.POSITION_STICKY, sticky.getRenderState().getPosition());
    assertEquals("relative", normal.getCurrentStyle().getPosition());
    assertEquals(RenderState.POSITION_RELATIVE, normal.getRenderState().getPosition());
  }
}
