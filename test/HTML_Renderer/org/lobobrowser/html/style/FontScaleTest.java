package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class FontScaleTest {

  private static HTMLDocumentImpl parseHtml(final String html, final FakeUserAgentContext uac) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/font-scale.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static HTMLElementImpl byId(final HTMLDocumentImpl doc, final String id) {
    return (HTMLElementImpl) doc.getElementById(id);
  }

  private static final String SAMPLE_HTML =
      "<!DOCTYPE html><html><head><style>"
      + "#px16 { font-size: 16px; }"
      + "#px32 { font-size: 32px; }"
      + "#px0 { font-size: 0px; }"
      + "#pt12 { font-size: 12pt; }"
      + "#kwMedium { font-size: medium; }"
      + "#kwLarge { font-size: large; }"
      + "#parent20 { font-size: 20px; }"
      + "#emChild { font-size: 1.5em; }"
      + "#pctChild { font-size: 150%; }"
      + "#remChild { font-size: 1.5rem; }"
      + "#exChild { font-size: 2ex; }"
      + "#largerChild { font-size: larger; }"
      + "</style></head><body>"
      + "<div id='plain'>plain</div>"
      + "<div id='px16'>16px</div>"
      + "<div id='px32'>32px</div>"
      + "<div id='px0'>0px</div>"
      + "<div id='pt12'>12pt</div>"
      + "<div id='kwMedium'>medium</div>"
      + "<div id='kwLarge'>large</div>"
      + "<div id='parent20'>"
      + "  <div id='emChild'>em</div>"
      + "  <div id='pctChild'>pct</div>"
      + "  <div id='largerChild'>larger</div>"
      + "  <div id='exChild'>ex</div>"
      + "</div>"
      + "<div id='remChild'>rem</div>"
      + "</body></html>";

  @Test
  void fontScale150ScalesAbsoluteAndRelativeUnitsWithoutDoubleScaling() throws Exception {
    final FakeUserAgentContext uac100 = new FakeUserAgentContext().withInternalCSSEnabled(true).withFontScale(1.0f);
    final HTMLDocumentImpl doc100 = parseHtml(SAMPLE_HTML, uac100);

    final FakeUserAgentContext uac150 = new FakeUserAgentContext().withInternalCSSEnabled(true).withFontScale(1.5f);
    final HTMLDocumentImpl doc150 = parseHtml(SAMPLE_HTML, uac150);

    // Default / unstyled text: 16 * 1.5 = 24
    assertEquals(16.0f, byId(doc100, "plain").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(24.0f, byId(doc150, "plain").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(24.0f, byId(doc150, "plain").getRenderState().getFont().getSize2D(), 0.01f);

    // px / pt / keywords scale linearly by 1.5x
    assertEquals(byId(doc100, "px16").getRenderState().getComputedFontSize() * 1.5f,
        byId(doc150, "px16").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(byId(doc100, "pt12").getRenderState().getComputedFontSize() * 1.5f,
        byId(doc150, "pt12").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(14.0f * 1.5f, byId(doc150, "kwMedium").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(20.0f * 1.5f, byId(doc150, "kwLarge").getRenderState().getComputedFontSize(), 0.01f);

    // em, %, rem, larger resolve against scaled parent/root (NOT scaled twice)
    final float parent150 = byId(doc150, "parent20").getRenderState().getComputedFontSize();
    assertEquals(byId(doc100, "parent20").getRenderState().getComputedFontSize() * 1.5f, parent150, 0.01f);
    assertEquals(parent150 * 1.5f, byId(doc150, "emChild").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(parent150 * 1.5f, byId(doc150, "pctChild").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(parent150 * 1.2f, byId(doc150, "largerChild").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(24.0f * 1.5f, byId(doc150, "remChild").getRenderState().getComputedFontSize(), 0.01f);

    // ex uses parent x-height (derived from scaled parent font) and must NOT be multiplied by 1.5 a second time
    final float expectedEx150 = (float) Math.round(byId(doc150, "parent20").getRenderState().getFontXHeight() * 2.0);
    assertEquals(expectedEx150, byId(doc150, "exChild").getRenderState().getComputedFontSize(), 0.01f);
  }

  @Test
  void fontScaleBelowOnePreservesFixed14pxMinimumFloor() throws Exception {
    final FakeUserAgentContext uac50 = new FakeUserAgentContext().withInternalCSSEnabled(true).withFontScale(0.5f);
    final HTMLDocumentImpl doc50 = parseHtml(SAMPLE_HTML, uac50);

    // Large size scales down proportionally above 14px
    final int px32Base = HtmlValues.scaleToDevicePixels(32.0);
    final float expected32 = px32Base * 0.5f;
    assertEquals(expected32, byId(doc50, "px32").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(Math.max(HtmlValues.MINIMUM_FONT_SIZE_PIXELS, expected32),
        byId(doc50, "px32").getRenderState().getFont().getSize2D(), 0.01f);

    // Smaller sizes compute down, while rendered Font stays clamped at fixed 14px floor
    final int px16Base = HtmlValues.scaleToDevicePixels(16.0);
    assertEquals(px16Base * 0.5f, byId(doc50, "px16").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(HtmlValues.MINIMUM_FONT_SIZE_PIXELS, byId(doc50, "px16").getRenderState().getFont().getSize2D(), 0.01f);

    // Explicit 0px remains 0f
    assertEquals(0.0f, byId(doc50, "px0").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(0.0f, byId(doc50, "px0").getRenderState().getFont().getSize2D(), 0.01f);
  }

  @Test
  void allInvalidatedRecomputesFontSizesAfterScaleChange() throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true).withFontScale(1.0f);
    final HTMLDocumentImpl doc = parseHtml(SAMPLE_HTML, uac);

    assertEquals(16.0f, byId(doc, "plain").getRenderState().getComputedFontSize(), 0.01f);

    uac.setFontScale(2.0f);
    doc.allInvalidated(true);

    assertEquals(32.0f, byId(doc, "plain").getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(32.0f, byId(doc, "plain").getRenderState().getFont().getSize2D(), 0.01f);
  }

  @Test
  void lowerAndZeroMinimumFontSizeAllowSmallerRenderedFonts() throws Exception {
    final int px16Base = HtmlValues.scaleToDevicePixels(16.0);
    final float scaledDown = px16Base * 0.5f;

    final FakeUserAgentContext uac8 = new FakeUserAgentContext()
        .withInternalCSSEnabled(true)
        .withFontScale(0.5f)
        .withMinimumFontSize(8);
    final HTMLDocumentImpl doc8 = parseHtml(SAMPLE_HTML, uac8);
    assertEquals(Math.max(8.0f, scaledDown), byId(doc8, "px16").getRenderState().getFont().getSize2D(), 0.01f);

    final FakeUserAgentContext uac0 = new FakeUserAgentContext()
        .withInternalCSSEnabled(true)
        .withFontScale(0.5f)
        .withMinimumFontSize(0);
    final HTMLDocumentImpl doc0 = parseHtml(SAMPLE_HTML, uac0);
    assertEquals(scaledDown, byId(doc0, "px16").getRenderState().getFont().getSize2D(), 0.01f);
    assertEquals(0.0f, byId(doc0, "px0").getRenderState().getFont().getSize2D(), 0.01f);
  }

  @Test
  void higherMinimumFontSizeClampsDefaultAndStyledFontsWithoutChangingComputedSize() throws Exception {
    final FakeUserAgentContext uac20 = new FakeUserAgentContext()
        .withInternalCSSEnabled(true)
        .withFontScale(1.0f)
        .withMinimumFontSize(20);
    final HTMLDocumentImpl doc20 = parseHtml(SAMPLE_HTML, uac20);

    // Unstyled default text (exercises StyleSheetRenderState.getDefaultFont() path)
    final HTMLElementImpl plain = byId(doc20, "plain");
    assertEquals(16.0f, plain.getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(20.0f, plain.getRenderState().getFont().getSize2D(), 0.01f);

    // Explicitly styled 16px clamps to 20px rendered while computed remains unclamped
    final int px16Base = HtmlValues.scaleToDevicePixels(16.0);
    final HTMLElementImpl px16 = byId(doc20, "px16");
    assertEquals(px16Base, px16.getRenderState().getComputedFontSize(), 0.01f);
    assertEquals(20.0f, px16.getRenderState().getFont().getSize2D(), 0.01f);

    // Larger font above minimum stays unchanged
    final int px32Base = HtmlValues.scaleToDevicePixels(32.0);
    assertEquals(Math.max(20.0f, px32Base), byId(doc20, "px32").getRenderState().getFont().getSize2D(), 0.01f);

    // Explicit 0px remains 0f
    assertEquals(0.0f, byId(doc20, "px0").getRenderState().getFont().getSize2D(), 0.01f);

    // Relative rem/em resolve against unclamped computed size (16px root, not 20px)
    assertEquals(24.0f, byId(doc20, "remChild").getRenderState().getComputedFontSize(), 0.01f);
  }

  @Test
  void negativeMinimumFontSizeFallsBackToDefaultAndInvalidationUpdatesLive() throws Exception {
    final FakeUserAgentContext uacNeg = new FakeUserAgentContext()
        .withInternalCSSEnabled(true)
        .withFontScale(0.5f)
        .withMinimumFontSize(-5);
    final HTMLDocumentImpl docNeg = parseHtml(SAMPLE_HTML, uacNeg);
    assertEquals(HtmlValues.MINIMUM_FONT_SIZE_PIXELS,
        byId(docNeg, "px16").getRenderState().getFont().getSize2D(), 0.01f);

    final FakeUserAgentContext uac = new FakeUserAgentContext()
        .withInternalCSSEnabled(true)
        .withFontScale(1.0f)
        .withMinimumFontSize(14);
    final HTMLDocumentImpl doc = parseHtml(SAMPLE_HTML, uac);
    assertEquals(16.0f, byId(doc, "plain").getRenderState().getFont().getSize2D(), 0.01f);

    uac.setMinimumFontSize(22);
    doc.allInvalidated(true);
    assertEquals(22.0f, byId(doc, "plain").getRenderState().getFont().getSize2D(), 0.01f);
    assertEquals(22.0f, byId(doc, "px16").getRenderState().getFont().getSize2D(), 0.01f);
  }
}
