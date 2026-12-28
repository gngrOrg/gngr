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

  @Test
  void phase2FlexFlowReverseAlignContentOrderAndAutoMargins() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#rr { display: flex; flex-flow: row-reverse wrap-reverse; align-content: flex-start; }"
        + "#cr { display: flex; flex-direction: column-reverse; align-content: flex-end; }"
        + "#acCenter { display: flex; align-content: center; }"
        + "#acBetween { display: flex; align-content: space-between; }"
        + "#acAround { display: flex; align-content: space-around; }"
        + "#acStretch { display: flex; align-content: stretch; }"
        + "#mAll { margin: auto; order: 4; }"
        + "#mLeft { margin-left: auto; margin-top: 10px; order: 0; }"
        + "#mTop { margin-top: auto; order: 7; }"
        + "</style></head><body>"
        + "<div id='rr'><div id='mAll'></div><div id='mLeft'></div><div id='mTop'></div></div>"
        + "<div id='cr'></div><div id='acCenter'></div><div id='acBetween'></div>"
        + "<div id='acAround'></div><div id='acStretch'></div>"
        + "</body></html>");

    final RenderState rrRs = byId(doc, "rr").getRenderState();
    assertEquals(CSSProperty.FlexDirection.ROW_REVERSE, rrRs.getFlexDirection());
    assertEquals(CSSProperty.FlexWrap.WRAP_REVERSE, rrRs.getFlexWrap());
    assertEquals(CSSProperty.AlignContent.FLEX_START, rrRs.getAlignContent());

    final RenderState crRs = byId(doc, "cr").getRenderState();
    assertEquals(CSSProperty.FlexDirection.COLUMN_REVERSE, crRs.getFlexDirection());
    assertEquals(CSSProperty.AlignContent.FLEX_END, crRs.getAlignContent());

    assertEquals(CSSProperty.AlignContent.CENTER, byId(doc, "acCenter").getRenderState().getAlignContent());
    assertEquals(CSSProperty.AlignContent.SPACE_BETWEEN, byId(doc, "acBetween").getRenderState().getAlignContent());
    assertEquals(CSSProperty.AlignContent.SPACE_AROUND, byId(doc, "acAround").getRenderState().getAlignContent());
    assertEquals(CSSProperty.AlignContent.STRETCH, byId(doc, "acStretch").getRenderState().getAlignContent());

    final RenderState mAllRs = byId(doc, "mAll").getRenderState();
    final HtmlInsets mAll = mAllRs.getMarginInsets();
    assertNotNull(mAll);
    assertEquals(HtmlInsets.TYPE_AUTO, mAll.topType);
    assertEquals(HtmlInsets.TYPE_AUTO, mAll.rightType);
    assertEquals(HtmlInsets.TYPE_AUTO, mAll.bottomType);
    assertEquals(HtmlInsets.TYPE_AUTO, mAll.leftType);
    assertEquals(4, mAllRs.getOrder());

    final RenderState mLeftRs = byId(doc, "mLeft").getRenderState();
    final HtmlInsets mLeft = mLeftRs.getMarginInsets();
    assertNotNull(mLeft);
    assertEquals(HtmlInsets.TYPE_AUTO, mLeft.leftType);
    assertEquals(HtmlInsets.TYPE_PIXELS, mLeft.topType);
    assertEquals(0, mLeftRs.getOrder());

    final RenderState mTopRs = byId(doc, "mTop").getRenderState();
    final HtmlInsets mTop = mTopRs.getMarginInsets();
    assertNotNull(mTop);
    assertEquals(HtmlInsets.TYPE_AUTO, mTop.topType);
    assertEquals(7, mTopRs.getOrder());
  }

  @Test
  void gapLonghandsShorthandInheritInvalidationAndRejection() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#def { display: flex; }"
        + "#g1 { display: flex; gap: 10px; }"
        + "#g2 { display: flex; gap: 12px 24px; }"
        + "#gPct { display: flex; gap: 10% 5%; }"
        + "#gNormal { display: flex; gap: 15px; gap: normal; }"
        + "#gZero { display: flex; gap: 0; }"
        + "#gNeg { display: flex; gap: 14px; gap: -10px; }"
        + "#gLong { display: flex; row-gap: 8px; column-gap: 2em; }"
        + "#gParent { display: flex; row-gap: 16px; column-gap: 32px; }"
        + "#gChild { display: flex; row-gap: inherit; column-gap: inherit; }"
        + "#gDyn { display: flex; gap: 6px 12px; }"
        + "</style></head><body>"
        + "<div id='def'></div><div id='g1'></div><div id='g2'></div>"
        + "<div id='gPct'></div><div id='gNormal'></div><div id='gZero'></div>"
        + "<div id='gNeg'></div><div id='gLong'></div>"
        + "<div id='gParent'><div id='gChild'></div></div>"
        + "<div id='gDyn'></div>"
        + "</body></html>");

    final RenderState defRs = byId(doc, "def").getRenderState();
    assertNull(defRs.getRowGap());
    assertNull(defRs.getColumnGap());

    final RenderState g1Rs = byId(doc, "g1").getRenderState();
    assertEquals("10px", g1Rs.getRowGap());
    assertEquals("10px", g1Rs.getColumnGap());

    // Ensures leading space from jStyleParser's TermLengthImpl.toString() is trimmed.
    final RenderState g2Rs = byId(doc, "g2").getRenderState();
    assertEquals("12px", g2Rs.getRowGap());
    assertEquals("24px", g2Rs.getColumnGap());

    final RenderState gPctRs = byId(doc, "gPct").getRenderState();
    assertEquals("10.0%", gPctRs.getRowGap());
    assertEquals("5.0%", gPctRs.getColumnGap());

    final RenderState gNormalRs = byId(doc, "gNormal").getRenderState();
    assertNull(gNormalRs.getRowGap());
    assertNull(gNormalRs.getColumnGap());

    final RenderState gZeroRs = byId(doc, "gZero").getRenderState();
    assertEquals("0px", gZeroRs.getRowGap());
    assertEquals("0px", gZeroRs.getColumnGap());

    final RenderState gNegRs = byId(doc, "gNeg").getRenderState();
    assertEquals("14px", gNegRs.getRowGap());
    assertEquals("14px", gNegRs.getColumnGap());

    final RenderState gLongRs = byId(doc, "gLong").getRenderState();
    assertEquals("8px", gLongRs.getRowGap());
    assertEquals("2em", gLongRs.getColumnGap());

    final RenderState gChildRs = byId(doc, "gChild").getRenderState();
    assertEquals("16px", gChildRs.getRowGap());
    assertEquals("32px", gChildRs.getColumnGap());

    final HTMLElementImpl gDyn = byId(doc, "gDyn");
    final RenderState gDynRs = gDyn.getRenderState();
    assertEquals("6px", gDynRs.getRowGap());
    assertEquals("12px", gDynRs.getColumnGap());

    gDyn.setAttribute("style", "row-gap: 18px; column-gap: normal;");
    gDynRs.invalidate();
    assertEquals("18px", gDynRs.getRowGap());
    assertNull(gDynRs.getColumnGap());
  }

  @Test
  void modernAlignmentKeywordsAndPlaceShorthandsCascade() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#jEvenly { display: flex; justify-content: space-evenly; align-content: space-evenly; }"
        + "#jStartEnd { display: flex; justify-content: start; align-content: end; align-items: start; }"
        + "#jLeftRight { display: flex; justify-content: left; align-items: self-start; }"
        + "#jRight { display: flex; justify-content: right; align-items: self-end; }"
        + "#jNormal { display: flex; justify-content: normal; align-content: normal; align-items: normal; }"
        + "#jStretch { display: flex; justify-content: stretch; align-content: start; }"
        + "#sEnd { align-self: end; }"
        + "#sStart { align-self: self-start; }"
        + "#sSelfEnd { align-self: self-end; }"
        + "#sNormal { align-self: normal; }"
        + "#pCont { display: flex; place-content: space-evenly center; }"
        + "#pItems { display: flex; place-items: start end; }"
        + "#pSelf { place-self: end start; }"
        + "</style></head><body>"
        + "<div id='jEvenly'></div><div id='jStartEnd'></div><div id='jLeftRight'></div>"
        + "<div id='jRight'></div><div id='jNormal'></div><div id='jStretch'></div>"
        + "<div id='sEnd'></div><div id='sStart'></div><div id='sSelfEnd'></div><div id='sNormal'></div>"
        + "<div id='pCont'></div><div id='pItems'></div><div id='pSelf'></div>"
        + "</body></html>");

    final RenderState jEvenly = byId(doc, "jEvenly").getRenderState();
    assertEquals(CSSProperty.JustifyContent.SPACE_EVENLY, jEvenly.getJustifyContent());
    assertEquals(CSSProperty.AlignContent.SPACE_EVENLY, jEvenly.getAlignContent());

    final RenderState jStartEnd = byId(doc, "jStartEnd").getRenderState();
    assertEquals(CSSProperty.JustifyContent.START, jStartEnd.getJustifyContent());
    assertEquals(CSSProperty.AlignContent.END, jStartEnd.getAlignContent());
    assertEquals(CSSProperty.AlignItems.START, jStartEnd.getAlignItems());

    final RenderState jLeftRight = byId(doc, "jLeftRight").getRenderState();
    assertEquals(CSSProperty.JustifyContent.LEFT, jLeftRight.getJustifyContent());
    assertEquals(CSSProperty.AlignItems.SELF_START, jLeftRight.getAlignItems());

    final RenderState jRight = byId(doc, "jRight").getRenderState();
    assertEquals(CSSProperty.JustifyContent.RIGHT, jRight.getJustifyContent());
    assertEquals(CSSProperty.AlignItems.SELF_END, jRight.getAlignItems());

    final RenderState jNormal = byId(doc, "jNormal").getRenderState();
    assertEquals(CSSProperty.JustifyContent.NORMAL, jNormal.getJustifyContent());
    assertEquals(CSSProperty.AlignContent.NORMAL, jNormal.getAlignContent());
    assertEquals(CSSProperty.AlignItems.NORMAL, jNormal.getAlignItems());

    final RenderState jStretch = byId(doc, "jStretch").getRenderState();
    assertEquals(CSSProperty.JustifyContent.STRETCH, jStretch.getJustifyContent());
    assertEquals(CSSProperty.AlignContent.START, jStretch.getAlignContent());

    assertEquals(CSSProperty.AlignSelf.END, byId(doc, "sEnd").getRenderState().getAlignSelf());
    assertEquals(CSSProperty.AlignSelf.SELF_START, byId(doc, "sStart").getRenderState().getAlignSelf());
    assertEquals(CSSProperty.AlignSelf.SELF_END, byId(doc, "sSelfEnd").getRenderState().getAlignSelf());
    assertEquals(CSSProperty.AlignSelf.NORMAL, byId(doc, "sNormal").getRenderState().getAlignSelf());

    final RenderState pCont = byId(doc, "pCont").getRenderState();
    assertEquals(CSSProperty.AlignContent.SPACE_EVENLY, pCont.getAlignContent());
    assertEquals(CSSProperty.JustifyContent.CENTER, pCont.getJustifyContent());

    assertEquals(CSSProperty.AlignItems.START, byId(doc, "pItems").getRenderState().getAlignItems());
    assertEquals(CSSProperty.AlignSelf.END, byId(doc, "pSelf").getRenderState().getAlignSelf());
  }
}
