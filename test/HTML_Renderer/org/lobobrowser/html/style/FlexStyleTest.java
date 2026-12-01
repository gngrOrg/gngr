package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

import cz.vutbr.web.css.CSSProperty;

class FlexStyleTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/flex.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static HTMLElementImpl byId(final HTMLDocumentImpl doc, final String id) {
    return (HTMLElementImpl) doc.getElementById(id);
  }

  @Test
  void displayFlexAndInlineFlexAreMapped() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#f { display: flex; }"
        + "#if { display: inline-flex; }"
        + "</style></head><body><div id='f'></div><div id='if'></div></body></html>");

    assertEquals(RenderState.DISPLAY_FLEX, byId(doc, "f").getRenderState().getDisplay());
    assertEquals(RenderState.DISPLAY_INLINE_FLEX, byId(doc, "if").getRenderState().getDisplay());
  }

  @Test
  void containerAndItemFlexPropertiesCascadeWithShorthandsAndDefaults() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#def { display: flex; }"
        + "#c { display: flex; flex-flow: column wrap; justify-content: space-between; align-items: center; align-content: space-around; }"
        + "#i1 { flex: 1; align-self: flex-end; order: 2; box-sizing: border-box; }"
        + "#i2 { flex: none; }"
        + "#i3 { flex: auto; }"
        + "#i4 { flex: 2 0.5 100px; }"
        + "#i5 { flex: 0 0 50%; }"
        + "#i6 { flex-basis: content; }"
        + "</style></head><body>"
        + "<div id='def'></div>"
        + "<div id='c'>"
        + "  <div id='i1'></div><div id='i2'></div><div id='i3'></div>"
        + "  <div id='i4'></div><div id='i5'></div><div id='i6'></div>"
        + "</div></body></html>");

    final RenderState defRs = byId(doc, "def").getRenderState();
    assertEquals(CSSProperty.FlexDirection.ROW, defRs.getFlexDirection());
    assertEquals(CSSProperty.FlexWrap.NOWRAP, defRs.getFlexWrap());
    assertEquals(CSSProperty.JustifyContent.FLEX_START, defRs.getJustifyContent());
    assertEquals(CSSProperty.AlignItems.STRETCH, defRs.getAlignItems());
    assertEquals(CSSProperty.AlignContent.STRETCH, defRs.getAlignContent());
    assertEquals(CSSProperty.AlignSelf.AUTO, defRs.getAlignSelf());
    assertEquals(0.0, defRs.getFlexGrow(), 1e-6);
    assertEquals(1.0, defRs.getFlexShrink(), 1e-6);
    assertEquals(CSSProperty.FlexBasis.AUTO, defRs.getFlexBasisType());
    assertNull(defRs.getFlexBasisValue());
    assertEquals(0, defRs.getOrder());
    assertEquals(CSSProperty.BoxSizing.CONTENT_BOX, defRs.getBoxSizing());

    final RenderState cRs = byId(doc, "c").getRenderState();
    assertEquals(CSSProperty.FlexDirection.COLUMN, cRs.getFlexDirection());
    assertEquals(CSSProperty.FlexWrap.WRAP, cRs.getFlexWrap());
    assertEquals(CSSProperty.JustifyContent.SPACE_BETWEEN, cRs.getJustifyContent());
    assertEquals(CSSProperty.AlignItems.CENTER, cRs.getAlignItems());
    assertEquals(CSSProperty.AlignContent.SPACE_AROUND, cRs.getAlignContent());

    final RenderState i1Rs = byId(doc, "i1").getRenderState();
    assertEquals(1.0, i1Rs.getFlexGrow(), 1e-6);
    assertEquals(1.0, i1Rs.getFlexShrink(), 1e-6);
    assertEquals(CSSProperty.FlexBasis.length, i1Rs.getFlexBasisType());
    assertEquals("0", i1Rs.getFlexBasisValue());
    assertEquals(CSSProperty.AlignSelf.FLEX_END, i1Rs.getAlignSelf());
    assertEquals(2, i1Rs.getOrder());
    assertEquals(CSSProperty.BoxSizing.BORDER_BOX, i1Rs.getBoxSizing());

    final RenderState i2Rs = byId(doc, "i2").getRenderState();
    assertEquals(0.0, i2Rs.getFlexGrow(), 1e-6);
    assertEquals(0.0, i2Rs.getFlexShrink(), 1e-6);
    assertEquals(CSSProperty.FlexBasis.AUTO, i2Rs.getFlexBasisType());

    final RenderState i3Rs = byId(doc, "i3").getRenderState();
    assertEquals(1.0, i3Rs.getFlexGrow(), 1e-6);
    assertEquals(1.0, i3Rs.getFlexShrink(), 1e-6);
    assertEquals(CSSProperty.FlexBasis.AUTO, i3Rs.getFlexBasisType());

    final RenderState i4Rs = byId(doc, "i4").getRenderState();
    assertEquals(2.0, i4Rs.getFlexGrow(), 1e-6);
    assertEquals(0.5, i4Rs.getFlexShrink(), 1e-6);
    assertEquals(CSSProperty.FlexBasis.length, i4Rs.getFlexBasisType());
    assertEquals("100px", i4Rs.getFlexBasisValue());

    final RenderState i5Rs = byId(doc, "i5").getRenderState();
    assertEquals(0.0, i5Rs.getFlexGrow(), 1e-6);
    assertEquals(0.0, i5Rs.getFlexShrink(), 1e-6);
    assertEquals(CSSProperty.FlexBasis.percentage, i5Rs.getFlexBasisType());
    assertEquals("50.0%", i5Rs.getFlexBasisValue());

    final RenderState i6Rs = byId(doc, "i6").getRenderState();
    assertEquals(CSSProperty.FlexBasis.CONTENT, i6Rs.getFlexBasisType());
    assertNull(i6Rs.getFlexBasisValue());
  }

  @Test
  void invalidateClearsCachedFlexProperties() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>#box { display: flex; flex-direction: row; justify-content: flex-start; flex-grow: 1; }</style></head>"
        + "<body><div id='box'></div></body></html>");

    final HTMLElementImpl box = byId(doc, "box");
    final RenderState rs = box.getRenderState();
    assertEquals(CSSProperty.FlexDirection.ROW, rs.getFlexDirection());
    assertEquals(CSSProperty.JustifyContent.FLEX_START, rs.getJustifyContent());
    assertEquals(1.0, rs.getFlexGrow(), 1e-6);

    box.setAttribute("style", "flex-direction: column; justify-content: center; flex-grow: 3;");
    rs.invalidate();

    assertEquals(CSSProperty.FlexDirection.COLUMN, rs.getFlexDirection());
    assertEquals(CSSProperty.JustifyContent.CENTER, rs.getJustifyContent());
    assertEquals(3.0, rs.getFlexGrow(), 1e-6);
  }
}
