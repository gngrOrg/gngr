package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class RemUnitsTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/rem.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static HTMLElementImpl byId(final HTMLDocumentImpl doc, final String id) {
    return (HTMLElementImpl) doc.getElementById(id);
  }

  @Test
  void remUnitsWithDefaultRootFontSizeAndEdgeCases() {
    assertEquals(16, HtmlValues.getPixelSize("1rem", null, -1));
    assertEquals(250, HtmlValues.getPixelSize("15.6rem", null, -1));
    assertEquals(-24, HtmlValues.getPixelSize("-1.5rem", null, 0));
    assertEquals(0, HtmlValues.getPixelSize("0rem", null, -1));
    assertEquals(32, HtmlValues.getPixelSize("2REM", null, -1));
    assertEquals(-1, HtmlValues.getPixelSize("badrem", null, -1));
    assertEquals(250, HtmlValues.getPixelSize("15.6rem", null, -1, 500));

    assertTrue(HtmlValues.isLength("15.6rem"));
    assertTrue(HtmlValues.isLength("2REM"));
    assertTrue(HtmlValues.isLength("1.5in"));
    assertFalse(HtmlValues.isLength("auto"));
  }

  @Test
  void rootFontSize62Point5PercentResolvesRemWithoutClamping() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 62.5%; }"
        + "body { font-size: 1.4rem; margin: .4rem 0 1.6rem; }"
        + ".container { width: 54.6rem; height: 32.5rem; margin: 4rem auto .5rem; }"
        + ".item { width: 15.6rem; }"
        + "strong { font-size: 1.6rem; }"
        + "small { font-size: 1.3rem; }"
        + "#emChild { font-size: 2em; }"
        + "#pctChild { font-size: 150%; }"
        + "</style></head><body>"
        + "<div id='cf' class='container'>"
        + "  <div id='item' class='item'><strong id='st'>Heading</strong><small id='sm'>Subtext</small></div>"
        + "</div>"
        + "<div id='emChild'>em</div>"
        + "<div id='pctChild'>pct</div>"
        + "</body></html>");

    final HTMLElementImpl htmlEl = (HTMLElementImpl) doc.getDocumentElement();
    final RenderState htmlRs = htmlEl.getRenderState();
    assertEquals(10.0f, htmlRs.getComputedFontSize(), 0.01f);
    assertEquals(10.0f, htmlRs.getRootFontSize(), 0.01f);
    assertEquals(HtmlValues.MINIMUM_FONT_SIZE_PIXELS, htmlRs.getFont().getSize2D(), 0.01f);

    final HTMLElementImpl bodyEl = (HTMLElementImpl) doc.getBody();
    final RenderState bodyRs = bodyEl.getRenderState();
    assertEquals(14.0f, bodyRs.getComputedFontSize(), 0.01f);
    assertEquals(14.0f, bodyRs.getFont().getSize2D(), 0.01f);
    assertEquals(4, bodyRs.getMarginInsets().top);
    assertEquals(16, bodyRs.getMarginInsets().bottom);

    final HTMLElementImpl cf = byId(doc, "cf");
    final RenderState cfRs = cf.getRenderState();
    assertEquals(546, HtmlValues.getPixelSize(cf.getCurrentStyle().getWidth(), cfRs, -1, 1000));
    assertEquals(325, HtmlValues.getPixelSize(cf.getCurrentStyle().getHeight(), cfRs, -1, 1000));
    assertEquals(40, cfRs.getMarginInsets().top);
    assertEquals(5, cfRs.getMarginInsets().bottom);

    final HTMLElementImpl item = byId(doc, "item");
    assertEquals(156, HtmlValues.getPixelSize(item.getCurrentStyle().getWidth(), item.getRenderState(), -1, 546));

    final RenderState stRs = byId(doc, "st").getRenderState();
    assertEquals(16.0f, stRs.getComputedFontSize(), 0.01f);
    assertEquals(16.0f, stRs.getFont().getSize2D(), 0.01f);

    final RenderState smRs = byId(doc, "sm").getRenderState();
    assertEquals(13.0f, smRs.getComputedFontSize(), 0.01f);
    assertEquals(HtmlValues.MINIMUM_FONT_SIZE_PIXELS, smRs.getFont().getSize2D(), 0.01f);

    // em and % resolve against parent's unclamped computed font size (body is 14px, test direct child of html too)
    assertEquals(28.0f, byId(doc, "emChild").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(21.0f, byId(doc, "pctChild").getRenderState().getComputedFontSize(), 0.01f);
  }

  @Test
  void emAndPercentageResolveAgainstUnclampedSmallParentFontSize() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 62.5%; }"
        + "</style></head>"
        + "<div id='emBox' style='font-size: 2em; width: 3em;'></div>"
        + "<div id='pctBox' style='font-size: 150%;'></div>"
        + "</html>");

    final HTMLElementImpl emBox = byId(doc, "emBox");
    assertEquals(20.0f, emBox.getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(60, HtmlValues.getPixelSize("3em", emBox.getRenderState(), -1));

    final HTMLElementImpl pctBox = byId(doc, "pctBox");
    assertEquals(15.0f, pctBox.getRenderState().getComputedFontSize(), 0.01f);
  }

  @Test
  void remOnRootElementDoesNotRecurseInfinitely() throws Exception {
    final HTMLDocumentImpl doc1 = parseHtml(
        "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 2rem; }"
        + "#c { width: 1rem; }"
        + "</style></head><body><div id='c'></div></body></html>");

    final HTMLElementImpl html1 = (HTMLElementImpl) doc1.getDocumentElement();
    assertEquals(32.0f, html1.getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(32.0f, html1.getRenderState().getRootFontSize(), 0.01f);
    final HTMLElementImpl c1 = byId(doc1, "c");
    assertEquals(32, HtmlValues.getPixelSize(c1.getCurrentStyle().getWidth(), c1.getRenderState(), -1));

    final HTMLDocumentImpl doc2 = parseHtml(
        "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 62.5%; margin-top: 2rem; }"
        + "</style></head><body></body></html>");
    final HTMLElementImpl html2 = (HTMLElementImpl) doc2.getDocumentElement();
    assertEquals(10.0f, html2.getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(20, html2.getRenderState().getMarginInsets().top);
  }

  @Test
  void pixelRootFontSizeScalesRemWithDpi() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 20px; }"
        + "#box { width: 2rem; }"
        + "</style></head><body><div id='box'></div></body></html>");

    final int expectedRoot = HtmlValues.scaleToDevicePixels(20.0);
    final HTMLElementImpl htmlEl = (HTMLElementImpl) doc.getDocumentElement();
    assertEquals((float) expectedRoot, htmlEl.getRenderState().getComputedFontSize(), 0.01f);

    final HTMLElementImpl box = byId(doc, "box");
    assertEquals(2 * expectedRoot, HtmlValues.getPixelSize(box.getCurrentStyle().getWidth(), box.getRenderState(), -1));
  }

  @Test
  void invalidateResetsComputedFontSizeAndDelegatorForwardsAccessors() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 62.5%; }"
        + "#child { font-size: 1.8rem; }"
        + "</style></head><body><div id='child'></div></body></html>");

    final HTMLElementImpl child = byId(doc, "child");
    final RenderState rs = child.getRenderState();
    assertEquals(18.0f, rs.getComputedFontSize(), 0.01f);
    assertEquals(10.0f, rs.getRootFontSize(), 0.01f);

    final RenderState delegator = new RenderStateDelegator(rs) {
    };
    assertEquals(18.0f, delegator.getComputedFontSize(), 0.01f);
    assertEquals(10.0f, delegator.getRootFontSize(), 0.01f);

    child.setAttribute("style", "font-size: 2.2rem;");
    rs.invalidate();
    assertEquals(22.0f, rs.getComputedFontSize(), 0.01f);
    assertEquals(22.0f, delegator.getComputedFontSize(), 0.01f);
  }
}
