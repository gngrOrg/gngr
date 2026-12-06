package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.gui.HtmlBlockPanel;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.renderer.FrameContext;
import org.lobobrowser.html.renderer.RenderableSpot;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.html.HTMLElement;

class MediaQueryViewportTest {

  private static final class StubRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;

    StubRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return uac;
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final FormInput[] formInputs) {
    }

    @Override
    public void setCursor(final Optional<Cursor> cursorOpt) {
    }

    @Override
    public void jobsFinished() {
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  private static final FrameContext STUB_FRAME_CONTEXT = new FrameContext() {
    @Override
    public void resetSelection(final RenderableSpot rpoint) {
    }

    @Override
    public void expandSelection(final RenderableSpot rpoint) {
    }

    @Override
    public void delayedRelayout(final NodeImpl node) {
    }
  };

  private static HTMLDocumentImpl parseDoc(final String html) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "https://example.com/mq.html"));
    doc.layoutBlocked.set(false);
    return doc;
  }

  private static String visibilityOf(final HTMLDocumentImpl doc, final String id) {
    return ((HTMLElementImpl) doc.getElementById(id)).getCurrentStyle().getVisibility();
  }

  private static String displayOf(final HTMLDocumentImpl doc, final String id) {
    return ((HTMLElementImpl) doc.getElementById(id)).getCurrentStyle().getDisplay();
  }

  @Test
  void updateViewportSizeRejectsNonPositiveAndNoOpDimensions() throws Exception {
    final HTMLDocumentImpl doc = parseDoc("<html><body><div id='a'></div></body></html>");

    assertFalse(doc.updateViewportSize(0, 500));
    assertFalse(doc.updateViewportSize(500, 0));
    assertFalse(doc.updateViewportSize(-100, 500));

    assertTrue(doc.updateViewportSize(800, 600));
    assertFalse(doc.updateViewportSize(800, 600));
    assertTrue(doc.updateViewportSize(799, 600));
  }

  @Test
  void widthAndHeightAndOrientationMediaQueriesTrackViewportDimensions() throws Exception {
    final String html = "<html><head><style>"
        + ".slot { visibility: hidden; }"
        + "@media (max-width: 499px) { #w1 { visibility: visible; } }"
        + "@media (min-width: 500px) and (max-width: 799px) { #w2 { visibility: visible; } }"
        + "@media (min-width: 800px) and (max-width: 1099px) { #w3 { visibility: visible; } }"
        + "@media (min-width: 1100px) { #w4 { visibility: visible; } }"
        + "@media (max-height: 499px) { #h1 { visibility: visible; } }"
        + "@media (min-height: 500px) { #h2 { visibility: visible; } }"
        + "@media (orientation: landscape) { #land { visibility: visible; } }"
        + "@media (orientation: portrait) { #port { visibility: visible; } }"
        + "@media (min-aspect-ratio: 4/3) { #ar43 { visibility: visible; } }"
        + "</style></head><body>"
        + "<span id='w1' class='slot'>w1</span>"
        + "<span id='w2' class='slot'>w2</span>"
        + "<span id='w3' class='slot'>w3</span>"
        + "<span id='w4' class='slot'>w4</span>"
        + "<span id='h1' class='slot'>h1</span>"
        + "<span id='h2' class='slot'>h2</span>"
        + "<span id='land' class='slot'>land</span>"
        + "<span id='port' class='slot'>port</span>"
        + "<span id='ar43' class='slot'>ar43</span>"
        + "</body></html>";

    final HTMLDocumentImpl doc = parseDoc(html);

    // 400 x 700 -> w1, h2, portrait, not >= 4/3
    assertTrue(doc.updateViewportSize(400, 700));
    assertEquals("visible", visibilityOf(doc, "w1"));
    assertEquals("hidden", visibilityOf(doc, "w2"));
    assertEquals("hidden", visibilityOf(doc, "w3"));
    assertEquals("hidden", visibilityOf(doc, "w4"));
    assertEquals("hidden", visibilityOf(doc, "h1"));
    assertEquals("visible", visibilityOf(doc, "h2"));
    assertEquals("hidden", visibilityOf(doc, "land"));
    assertEquals("visible", visibilityOf(doc, "port"));
    assertEquals("hidden", visibilityOf(doc, "ar43"));

    // 650 x 400 -> w2, h1, landscape, 650/400 = 1.625 >= 4/3
    assertTrue(doc.updateViewportSize(650, 400));
    assertEquals("hidden", visibilityOf(doc, "w1"));
    assertEquals("visible", visibilityOf(doc, "w2"));
    assertEquals("hidden", visibilityOf(doc, "w3"));
    assertEquals("hidden", visibilityOf(doc, "w4"));
    assertEquals("visible", visibilityOf(doc, "h1"));
    assertEquals("hidden", visibilityOf(doc, "h2"));
    assertEquals("visible", visibilityOf(doc, "land"));
    assertEquals("hidden", visibilityOf(doc, "port"));
    assertEquals("visible", visibilityOf(doc, "ar43"));

    // 950 x 800 -> w3, h2, landscape, 950/800 = 1.1875 < 4/3
    assertTrue(doc.updateViewportSize(950, 800));
    assertEquals("hidden", visibilityOf(doc, "w1"));
    assertEquals("hidden", visibilityOf(doc, "w2"));
    assertEquals("visible", visibilityOf(doc, "w3"));
    assertEquals("hidden", visibilityOf(doc, "w4"));
    assertEquals("hidden", visibilityOf(doc, "h1"));
    assertEquals("visible", visibilityOf(doc, "h2"));
    assertEquals("visible", visibilityOf(doc, "land"));
    assertEquals("hidden", visibilityOf(doc, "ar43"));

    // 1200 x 800 -> w4, h2, landscape, 1200/800 = 1.5 >= 4/3
    assertTrue(doc.updateViewportSize(1200, 800));
    assertEquals("hidden", visibilityOf(doc, "w3"));
    assertEquals("visible", visibilityOf(doc, "w4"));
    assertEquals("visible", visibilityOf(doc, "ar43"));
  }

  @Test
  void styleMediaAttributeFiltersAndReevaluatesAcrossResizes() throws Exception {
    final String html = "<html><head>"
        + "<style>.b { visibility: hidden; }</style>"
        + "<style media='screen'>#sScreen { visibility: visible; }</style>"
        + "<style media='print'>#sPrint { visibility: visible; }</style>"
        + "<style media='screen and (min-width: 600px)'>#sMin600 { visibility: visible; }</style>"
        + "</head><body>"
        + "<span id='sScreen' class='b'>screen</span>"
        + "<span id='sPrint' class='b'>print</span>"
        + "<span id='sMin600' class='b'>min600</span>"
        + "</body></html>";

    final HTMLDocumentImpl doc = parseDoc(html);

    doc.updateViewportSize(500, 600);
    assertEquals("visible", visibilityOf(doc, "sScreen"));
    assertEquals("hidden", visibilityOf(doc, "sPrint"));
    assertEquals("hidden", visibilityOf(doc, "sMin600"));

    doc.updateViewportSize(650, 600);
    assertEquals("visible", visibilityOf(doc, "sScreen"));
    assertEquals("hidden", visibilityOf(doc, "sPrint"));
    assertEquals("visible", visibilityOf(doc, "sMin600"));

    doc.updateViewportSize(550, 600);
    assertEquals("hidden", visibilityOf(doc, "sMin600"));
  }

  @Test
  void htmlBlockPanelDoLayoutUpdatesMediaQueriesOnResize() throws Exception {
    final String html = "<html><head><style>"
        + ".slot { visibility: hidden; }"
        + ".col { display: block; }"
        + "@media (max-width: 499px) { #narrow { visibility: visible; } }"
        + "@media (min-width: 500px) and (max-width: 799px) { #mid { visibility: visible; } }"
        + "@media (min-width: 800px) { #wide { visibility: visible; } }"
        + "@media (min-width: 600px) { .col { display: inline-block; } }"
        + "</style></head><body>"
        + "<span id='narrow' class='slot'>n</span>"
        + "<span id='mid' class='slot'>m</span>"
        + "<span id='wide' class='slot'>w</span>"
        + "<div id='colA' class='col'>A</div>"
        + "</body></html>";

    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "https://example.com/panel-mq.html"));
    doc.layoutBlocked.set(false);

    final AtomicReference<HtmlBlockPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final HtmlBlockPanel panel = new HtmlBlockPanel(uac, rcontext, STUB_FRAME_CONTEXT);
      panel.setSize(HtmlValues.scaleToDevicePixels(1200), HtmlValues.scaleToDevicePixels(700));
      panel.setRootNode(doc);
      panel.doLayout();
      panelRef.set(panel);
    });

    assertEquals("hidden", visibilityOf(doc, "narrow"));
    assertEquals("hidden", visibilityOf(doc, "mid"));
    assertEquals("visible", visibilityOf(doc, "wide"));
    assertEquals("inline-block", displayOf(doc, "colA"));

    final HtmlBlockPanel panel = panelRef.get();
    SwingUtilities.invokeAndWait(() -> {
      panel.setSize(HtmlValues.scaleToDevicePixels(450), HtmlValues.scaleToDevicePixels(700));
      panel.doLayout();
    });

    assertEquals("visible", visibilityOf(doc, "narrow"));
    assertEquals("hidden", visibilityOf(doc, "mid"));
    assertEquals("hidden", visibilityOf(doc, "wide"));
    assertEquals("block", displayOf(doc, "colA"));

    SwingUtilities.invokeAndWait(() -> {
      panel.setSize(HtmlValues.scaleToDevicePixels(650), HtmlValues.scaleToDevicePixels(700));
      panel.doLayout();
    });

    assertEquals("hidden", visibilityOf(doc, "narrow"));
    assertEquals("visible", visibilityOf(doc, "mid"));
    assertEquals("hidden", visibilityOf(doc, "wide"));
    assertEquals("inline-block", displayOf(doc, "colA"));
  }
}
