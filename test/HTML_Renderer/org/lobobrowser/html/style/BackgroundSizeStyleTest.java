package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class BackgroundSizeStyleTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/bgsize.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static HTMLElementImpl byId(final HTMLDocumentImpl doc, final String id) {
    return (HTMLElementImpl) doc.getElementById(id);
  }

  @Test
  void unsetDefaultLeavesBackgroundInfoNullWhenNoOtherBackgroundPropertiesSet() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>#d { width: 100px; }</style></head>"
        + "<body><div id='d'></div><div id='a' style='background-size: auto;'></div>"
        + "<div id='aa' style='background-size: auto auto;'></div></body></html>");

    assertNull(byId(doc, "d").getRenderState().getBackgroundInfo());
    assertNull(byId(doc, "a").getRenderState().getBackgroundInfo());
    assertNull(byId(doc, "aa").getRenderState().getBackgroundInfo());
  }

  @Test
  void keywordsCoverContainAndExplicitOneAndTwoValueLengthsAndPercents() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "html { font-size: 20px; }"
        + "#cov { background-size: cover; }"
        + "#con { background-size: contain; }"
        + "#wPx { font-size: 15px; background-size: 100px; }"
        + "#wPct { background-size: 50%; }"
        + "#wEm { font-size: 15px; background-size: 2em; }"
        + "#wRem { background-size: 3rem; }"
        + "#wZero { background-size: 0; }"
        + "#wZeroPx { background-size: 0px; }"
        + "#twoPx { background-size: 100px 50px; }"
        + "#twoPct { background-size: 50% 25%; }"
        + "#autoH { background-size: auto 80px; }"
        + "#wAuto { background-size: 80px auto; }"
        + "#mixed { background-size: 25% 40px; }"
        + "#frac { background-size: 33.5% 66.25%; }"
        + "</style></head><body>"
        + "<div id='cov'></div><div id='con'></div>"
        + "<div id='wPx'></div><div id='wPct'></div><div id='wEm'></div><div id='wRem'></div>"
        + "<div id='wZero'></div><div id='wZeroPx'></div>"
        + "<div id='twoPx'></div><div id='twoPct'></div><div id='autoH'></div><div id='wAuto'></div>"
        + "<div id='mixed'></div><div id='frac'></div>"
        + "</body></html>");

    final BackgroundInfo cov = byId(doc, "cov").getRenderState().getBackgroundInfo();
    assertNotNull(cov);
    assertEquals(BackgroundInfo.BS_COVER, cov.backgroundSizeMode);

    final BackgroundInfo con = byId(doc, "con").getRenderState().getBackgroundInfo();
    assertNotNull(con);
    assertEquals(BackgroundInfo.BS_CONTAIN, con.backgroundSizeMode);

    final RenderState wPxRs = byId(doc, "wPx").getRenderState();
    final BackgroundInfo wPx = wPxRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_EXPLICIT, wPx.backgroundSizeMode);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, wPx.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("100px", wPxRs, -1), wPx.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, wPx.backgroundSizeHeightType);

    final BackgroundInfo wPct = byId(doc, "wPct").getRenderState().getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, wPct.backgroundSizeWidthType);
    assertEquals(50.0, wPct.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, wPct.backgroundSizeHeightType);

    final RenderState wEmRs = byId(doc, "wEm").getRenderState();
    final BackgroundInfo wEm = wEmRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, wEm.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("2em", wEmRs, -1), wEm.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, wEm.backgroundSizeHeightType);

    final RenderState wRemRs = byId(doc, "wRem").getRenderState();
    final BackgroundInfo wRem = wRemRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, wRem.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("3rem", wRemRs, -1), wRem.backgroundSizeWidth, 1e-6);

    final BackgroundInfo wZero = byId(doc, "wZero").getRenderState().getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, wZero.backgroundSizeWidthType);
    assertEquals(0.0, wZero.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, wZero.backgroundSizeHeightType);

    final BackgroundInfo wZeroPx = byId(doc, "wZeroPx").getRenderState().getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, wZeroPx.backgroundSizeWidthType);
    assertEquals(0.0, wZeroPx.backgroundSizeWidth, 1e-6);

    final RenderState twoPxRs = byId(doc, "twoPx").getRenderState();
    final BackgroundInfo twoPx = twoPxRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, twoPx.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("100px", twoPxRs, -1), twoPx.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, twoPx.backgroundSizeHeightType);
    assertEquals(HtmlValues.getPixelSize("50px", twoPxRs, -1), twoPx.backgroundSizeHeight, 1e-6);

    final BackgroundInfo twoPct = byId(doc, "twoPct").getRenderState().getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, twoPct.backgroundSizeWidthType);
    assertEquals(50.0, twoPct.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, twoPct.backgroundSizeHeightType);
    assertEquals(25.0, twoPct.backgroundSizeHeight, 1e-6);

    final RenderState autoHRs = byId(doc, "autoH").getRenderState();
    final BackgroundInfo autoH = autoHRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_AUTO, autoH.backgroundSizeWidthType);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, autoH.backgroundSizeHeightType);
    assertEquals(HtmlValues.getPixelSize("80px", autoHRs, -1), autoH.backgroundSizeHeight, 1e-6);

    final RenderState wAutoRs = byId(doc, "wAuto").getRenderState();
    final BackgroundInfo wAuto = wAutoRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, wAuto.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("80px", wAutoRs, -1), wAuto.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, wAuto.backgroundSizeHeightType);

    final RenderState mixedRs = byId(doc, "mixed").getRenderState();
    final BackgroundInfo mixed = mixedRs.getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, mixed.backgroundSizeWidthType);
    assertEquals(25.0, mixed.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, mixed.backgroundSizeHeightType);
    assertEquals(HtmlValues.getPixelSize("40px", mixedRs, -1), mixed.backgroundSizeHeight, 1e-6);

    final BackgroundInfo frac = byId(doc, "frac").getRenderState().getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, frac.backgroundSizeWidthType);
    assertEquals(33.5, frac.backgroundSizeWidth, 1e-4);
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, frac.backgroundSizeHeightType);
    assertEquals(66.25, frac.backgroundSizeHeight, 1e-4);
  }

  @Test
  void backgroundShorthandSetsAndResetsBackgroundSize() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#s1 { background: url(http://example.test/a.png) center / cover no-repeat; }"
        + "#s2 { background: url(http://example.test/a.png) 10px 20px / 100px 50px; }"
        + "#s3 { background: url(http://example.test/a.png) left top / 50% auto; }"
        + "#reset { background-size: cover; background: red; }"
        + "</style></head><body>"
        + "<div id='s1'></div><div id='s2'></div><div id='s3'></div><div id='reset'></div>"
        + "</body></html>");

    final BackgroundInfo s1 = byId(doc, "s1").getRenderState().getBackgroundInfo();
    assertNotNull(s1);
    assertEquals(BackgroundInfo.BS_COVER, s1.backgroundSizeMode);
    assertEquals(BackgroundInfo.BR_NO_REPEAT, s1.backgroundRepeat);
    assertEquals(50, s1.backgroundXPosition);
    assertEquals(50, s1.backgroundYPosition);

    final RenderState s2Rs = byId(doc, "s2").getRenderState();
    final BackgroundInfo s2 = s2Rs.getBackgroundInfo();
    assertNotNull(s2);
    assertEquals(BackgroundInfo.BS_EXPLICIT, s2.backgroundSizeMode);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, s2.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("100px", s2Rs, -1), s2.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, s2.backgroundSizeHeightType);
    assertEquals(HtmlValues.getPixelSize("50px", s2Rs, -1), s2.backgroundSizeHeight, 1e-6);

    final BackgroundInfo s3 = byId(doc, "s3").getRenderState().getBackgroundInfo();
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, s3.backgroundSizeWidthType);
    assertEquals(50.0, s3.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, s3.backgroundSizeHeightType);

    final BackgroundInfo reset = byId(doc, "reset").getRenderState().getBackgroundInfo();
    assertNotNull(reset);
    assertEquals(BackgroundInfo.BS_EXPLICIT, reset.backgroundSizeMode);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, reset.backgroundSizeWidthType);
    assertEquals(BackgroundInfo.BS_DIM_AUTO, reset.backgroundSizeHeightType);
  }

  @Test
  void inheritInitialUnsetMultiLayerAndNegativeValues() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#parentCov { background-size: cover; }"
        + "#childInhCov { background-size: inherit; }"
        + "#parentDims { background-size: 120px 60%; }"
        + "#childInhDims { background-size: inherit; }"
        + "#plainParent { width: 50px; }"
        + "#childInhUnset { background-size: inherit; }"
        + "#init { background-size: cover; background-size: initial; }"
        + "#uns { background-size: contain; background-size: unset; }"
        + "#multi { background-size: 50% 25%, cover; }"
        + "#negPx { background-size: -10px; }"
        + "#negPct { background-size: -50%; }"
        + "#negSecond { background-size: 100px -20px; }"
        + "</style></head><body>"
        + "<div id='parentCov'><div id='childInhCov'></div></div>"
        + "<div id='parentDims'><div id='childInhDims'></div></div>"
        + "<div id='plainParent'><div id='childInhUnset'></div></div>"
        + "<div id='init'></div><div id='uns'></div><div id='multi'></div>"
        + "<div id='negPx'></div><div id='negPct'></div><div id='negSecond'></div>"
        + "</body></html>");

    final BackgroundInfo inhCov = byId(doc, "childInhCov").getRenderState().getBackgroundInfo();
    assertNotNull(inhCov);
    assertEquals(BackgroundInfo.BS_COVER, inhCov.backgroundSizeMode);

    final RenderState inhDimsRs = byId(doc, "childInhDims").getRenderState();
    final BackgroundInfo inhDims = inhDimsRs.getBackgroundInfo();
    assertNotNull(inhDims);
    assertEquals(BackgroundInfo.BS_DIM_LENGTH, inhDims.backgroundSizeWidthType);
    assertEquals(HtmlValues.getPixelSize("120px", inhDimsRs, -1), inhDims.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, inhDims.backgroundSizeHeightType);
    assertEquals(60.0, inhDims.backgroundSizeHeight, 1e-6);

    assertNull(byId(doc, "childInhUnset").getRenderState().getBackgroundInfo());
    assertNull(byId(doc, "init").getRenderState().getBackgroundInfo());
    assertNull(byId(doc, "uns").getRenderState().getBackgroundInfo());

    final BackgroundInfo multi = byId(doc, "multi").getRenderState().getBackgroundInfo();
    assertNotNull(multi);
    assertEquals(BackgroundInfo.BS_EXPLICIT, multi.backgroundSizeMode);
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, multi.backgroundSizeWidthType);
    assertEquals(50.0, multi.backgroundSizeWidth, 1e-6);
    assertEquals(BackgroundInfo.BS_DIM_PERCENT, multi.backgroundSizeHeightType);
    assertEquals(25.0, multi.backgroundSizeHeight, 1e-6);

    assertNull(byId(doc, "negPx").getRenderState().getBackgroundInfo());
    assertNull(byId(doc, "negPct").getRenderState().getBackgroundInfo());
    assertNull(byId(doc, "negSecond").getRenderState().getBackgroundInfo());
  }

  @Test
  void cssomAndInlineStyleGettersAndSetters() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#cov { background-size: cover; }"
        + "#one { background-size: 100px; }"
        + "#sh { background: url(http://example.test/a.png) center / 50% 25% no-repeat; }"
        + "#multi { background-size: 50% 25%, cover; }"
        + "</style></head><body>"
        + "<div id='cov'></div><div id='one'></div><div id='sh'></div><div id='multi'></div>"
        + "<div id='dyn'></div>"
        + "</body></html>");

    final JStyleProperties covStyle = byId(doc, "cov").getCurrentStyle();
    assertEquals("cover", covStyle.getBackgroundSize());
    assertEquals("cover", covStyle.getPropertyValue("background-size"));
    assertThrows(UnsupportedOperationException.class, () -> covStyle.setBackgroundSize("contain"));

    assertEquals("100px auto", byId(doc, "one").getCurrentStyle().getBackgroundSize());
    assertEquals("50% 25%", byId(doc, "sh").getCurrentStyle().getBackgroundSize());
    assertEquals("50% 25%", byId(doc, "sh").getCurrentStyle().getPropertyValue("background-size"));
    assertEquals("50% 25%, cover", byId(doc, "multi").getCurrentStyle().getBackgroundSize());

    final HTMLElementImpl dyn = byId(doc, "dyn");
    assertNull(dyn.getRenderState().getBackgroundInfo());
    dyn.getStyle().setBackgroundSize("cover");
    assertEquals("cover", dyn.getStyle().getBackgroundSize());
    assertEquals("cover", dyn.getCurrentStyle().getBackgroundSize());
    final BackgroundInfo dynBinfo = dyn.getRenderState().getBackgroundInfo();
    assertNotNull(dynBinfo);
    assertEquals(BackgroundInfo.BS_COVER, dynBinfo.backgroundSizeMode);
  }
}
