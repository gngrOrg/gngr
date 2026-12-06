package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.gui.HtmlBlockPanel;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Element;
import org.w3c.dom.html.HTMLElement;

class RBlockOverflowHiddenTest {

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

  private static final class LaidOutPanel {
    final HTMLDocumentImpl doc;
    final HtmlBlockPanel panel;

    LaidOutPanel(final HTMLDocumentImpl doc, final HtmlBlockPanel panel) {
      this.doc = doc;
      this.panel = panel;
    }
  }

  private static LaidOutPanel createAndLayout(final String html, final int cssWidth, final int cssHeight) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "https://example.com/overflow.html"));
    doc.layoutBlocked.set(false);
    final AtomicReference<HtmlBlockPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final HtmlBlockPanel panel = new HtmlBlockPanel(uac, rcontext, STUB_FRAME_CONTEXT);
      panel.setSize(px(cssWidth), px(cssHeight));
      panel.setRootNode(doc);
      panel.doLayout();
      panelRef.set(panel);
    });
    return new LaidOutPanel(doc, panelRef.get());
  }

  private static RBlock rblockFor(final Element el) {
    final UINode ui = ((HTMLElementImpl) el).getUINode();
    return assertInstanceOf(RBlock.class, ui);
  }

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  @Test
  void overflowHiddenAutoWidthClampsToViewportAndTracksResize() throws Exception {
    final String html = "<html><body style='margin:0; padding:0;'>"
        + "<div id='wrap' style='overflow:hidden;'>"
        + "  <table style='width:1200px; border-collapse:collapse;'><tr><td>Ruler</td></tr></table>"
        + "</div>"
        + "</body></html>";

    final LaidOutPanel laidOut = createAndLayout(html, 800, 600);
    final RBlock wrap = rblockFor(laidOut.doc.getElementById("wrap"));
    final RBlock body = rblockFor(laidOut.doc.getBody());
    final RBlock root = assertInstanceOf(RBlock.class, laidOut.panel.getRootRenderable());

    final int expectedContentWidth = px(800) - RBlock.SCROLL_BAR_THICKNESS;
    assertEquals(expectedContentWidth, wrap.getWidth());
    assertEquals(expectedContentWidth, wrap.getVisualWidth());
    assertEquals(expectedContentWidth, body.getWidth());
    assertTrue(body.getVisualWidth() <= px(800));
    assertEquals(px(800), root.getWidth());
    assertTrue(root.getVisualWidth() <= px(800));
    assertFalse(root.hasHScrollBar);

    SwingUtilities.invokeAndWait(() -> {
      laidOut.panel.setSize(px(500), px(600));
      laidOut.panel.doLayout();
    });

    final RBlock wrapResized = rblockFor(laidOut.doc.getElementById("wrap"));
    final RBlock bodyResized = rblockFor(laidOut.doc.getBody());
    final int expectedResizedWidth = px(500) - RBlock.SCROLL_BAR_THICKNESS;
    assertEquals(expectedResizedWidth, wrapResized.getWidth());
    assertEquals(expectedResizedWidth, wrapResized.getVisualWidth());
    assertEquals(expectedResizedWidth, bodyResized.getWidth());
    assertTrue(bodyResized.getVisualWidth() <= px(500));
    assertEquals(px(500), root.getWidth());
    assertTrue(root.getVisualWidth() <= px(500));
    assertFalse(root.hasHScrollBar);
  }

  @Test
  void overflowHiddenClampsVisualHeightWhenHeightIsExplicit() throws Exception {
    final String html = "<html><body style='margin:0; padding:0;'>"
        + "<div id='tall' style='width:200px; height:50px; overflow:hidden;'>"
        + "  <div style='width:400px; height:300px;'></div>"
        + "</div>"
        + "</body></html>";

    final LaidOutPanel laidOut = createAndLayout(html, 600, 400);
    final RBlock tall = rblockFor(laidOut.doc.getElementById("tall"));

    assertEquals(px(200), tall.getWidth());
    assertEquals(px(50), tall.getHeight());
    assertEquals(px(200), tall.getVisualWidth());
    assertEquals(px(50), tall.getVisualHeight());
  }

  @Test
  void overflowHiddenShrinkToFitFloatRetainsContentWidth() throws Exception {
    final String html = "<html><body style='margin:0; padding:0;'>"
        + "<div id='flt' style='float:left; overflow:hidden;'>"
        + "  <div style='width:200px; height:20px;'></div>"
        + "</div>"
        + "</body></html>";

    final LaidOutPanel laidOut = createAndLayout(html, 600, 400);
    final RBlock flt = rblockFor(laidOut.doc.getElementById("flt"));

    assertEquals(px(200), flt.getWidth());
    assertEquals(px(200), flt.getVisualWidth());
  }
}
