package org.lobobrowser.primary.clientlets.html;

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
import org.lobobrowser.html.gui.HtmlPanel;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.renderer.RBlock;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.html.HTMLElement;

class HtmlContentFragmentTest {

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

  @Test
  void navigateToFragmentUpdatesDocumentUrlAndScrollsPanelInPlace() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:900px'>spacer</div>"
        + "<div id='target' style='height:50px'>Target</div>"
        + "<div style='height:400px'>tail</div>"
        + "</body></html>";
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "https://example.com/page.html"));
    doc.layoutBlocked.set(false);

    final AtomicReference<HtmlPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final HtmlPanel panel = new HtmlPanel();
      panel.setSize(400, 200);
      panel.setDocument(doc, rcontext);
      panel.doLayout();
      // Layout child HtmlBlockPanel explicitly since WrapperLayout sizes it during doLayout()
      if (panel.getComponentCount() > 0) {
        panel.getComponent(0).doLayout();
      }
      panelRef.set(panel);
    });
    final HtmlPanel panel = panelRef.get();
    final HtmlContent content = new HtmlContent(doc, panel, html);

    assertFalse(content.navigateToFragment(null));

    final URL fragmentUrl = new URL("https://example.com/page.html#target");
    assertTrue(content.navigateToFragment(fragmentUrl));
    SwingUtilities.invokeAndWait(() -> {
    });

    assertEquals(fragmentUrl, doc.getDocumentURL());
    assertEquals("https://example.com/page.html#target", doc.getDocumentURI());

    final RBlock rootBlock = assertInstanceOf(RBlock.class, panel.getBlockRenderable());
    final RBlock htmlBlock = assertInstanceOf(RBlock.class,
        ((HTMLElementImpl) doc.getDocumentElement()).getUINode());
    final int expectedScroll = HtmlValues.getPixelSize("900px", null, 0);
    assertTrue(Math.abs(-rootBlock.getRBlockViewport().getY() - expectedScroll) <= 2);
    assertFalse(htmlBlock.hasVScrollBar());
  }
}
