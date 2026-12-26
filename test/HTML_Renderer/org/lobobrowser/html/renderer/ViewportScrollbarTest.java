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
package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Adjustable;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.net.URL;
import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JScrollBar;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.gui.HtmlBlockPanel;
import org.lobobrowser.html.gui.HtmlPanel;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Element;
import org.w3c.dom.html.HTMLElement;

class ViewportScrollbarTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;

    StubRenderableContainer(final int width, final int height) {
      this.width = width;
      this.height = height;
    }

    @Override
    public Component addComponent(final Component component) {
      return component;
    }

    @Override
    public void invalidateLayoutUpTree() {
    }

    @Override
    public void repaint(final int x, final int y, final int width, final int height) {
    }

    @Override
    public void relayout() {
    }

    @Override
    public void updateAllWidgetBounds() {
    }

    @Override
    public Color getPaintedBackgroundColor() {
      return null;
    }

    @Override
    public Point getGUIPoint(final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public void focus() {
    }

    @Override
    public void addDelayedPair(final DelayedPair pair) {
      throw new UnsupportedOperationException("Delayed pairs are not being handled at this level.");
    }

    @Override
    public Collection<DelayedPair> getDelayedPairs() {
      return null;
    }

    @Override
    public RenderableContainer getParentContainer() {
      return null;
    }

    @Override
    public void clearDelayedPairs() {
    }

    @Override
    public int getHeight() {
      return this.height;
    }

    @Override
    public int getWidth() {
      return this.width;
    }

    @Override
    public int getX() {
      return 0;
    }

    @Override
    public int getY() {
      return 0;
    }

    @Override
    public Insets getInsets(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Rectangle getVisualBounds() {
      return new Rectangle(0, 0, this.width, this.height);
    }

    @Override
    public int getVisualWidth() {
      return this.width;
    }

    @Override
    public int getVisualHeight() {
      return this.height;
    }

    @Override
    public Point translateDescendentPoint(final BoundableRenderable descendent, final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public Point getOriginRelativeTo(final RCollection bodyLayout) {
      return new Point(0, 0);
    }

    @Override
    public Point getOriginRelativeToAbs(final RCollection bodyLayout) {
      return new Point(0, 0);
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

  private static final class StubRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;

    StubRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return this.uac;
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
    public void setCursor(final Optional<java.awt.Cursor> cursorOpt) {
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

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutRoot(final String html, final int viewportW, final int viewportH,
      final int defaultOverflowX, final int defaultOverflowY) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/viewport-scroll.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    if (defaultOverflowX != RenderState.OVERFLOW_NONE) {
      root.setDefaultOverflowX(defaultOverflowX);
    }
    if (defaultOverflowY != RenderState.OVERFLOW_NONE) {
      root.setDefaultOverflowY(defaultOverflowY);
    }
    root.layout(viewportW, viewportH, true, true, null, false);
    root.setOrigin(0, 0);
    root.updateWidgetBounds(0, 0);
    return root;
  }

  private static HtmlBlockPanel layoutPanel(final String html, final int panelW, final int panelH,
      final int defaultOverflowX, final int defaultOverflowY) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/viewport-panel.html"));
    doc.layoutBlocked.set(false);
    final AtomicReference<HtmlBlockPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final HtmlPanel hp = new HtmlPanel();
      hp.setDefaultOverflowX(defaultOverflowX);
      hp.setDefaultOverflowY(defaultOverflowY);
      hp.setSize(panelW, panelH);
      hp.setDocument(doc, rcontext);
      hp.doLayout();
      final HtmlBlockPanel hbp = (HtmlBlockPanel) hp.getComponent(0);
      hbp.setSize(panelW, panelH);
      hbp.doLayout();
      panelRef.set(hbp);
    });
    return panelRef.get();
  }

  private static RBlock rblockFor(final Element el) {
    return assertInstanceOf(RBlock.class, ((HTMLElementImpl) el).getUINode());
  }

  private static int countScrollBars(final HtmlBlockPanel panel, final int orientation) {
    int count = 0;
    for (int i = 0; i < panel.getComponentCount(); i++) {
      final Component c = panel.getComponent(i);
      if ((c instanceof JScrollBar) && (((JScrollBar) c).getOrientation() == orientation)) {
        count++;
      }
    }
    return count;
  }

  private static BufferedImage paintPanel(final HtmlBlockPanel panel, final int w, final int h) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setClip(0, 0, w, h);
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, w, h);
      panel.paint(g);
    } finally {
      g.dispose();
    }
    return img;
  }

  @Test
  void overflowingPositionRelativeContentProducesSingleViewportScrollbarsAndClipsAtScrollport() throws Exception {
    final int w = 400;
    final int h = 400;
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;

    // Tall-only document with position:relative wrapper
    final String tallHtml = "<html><head><style>"
        + "body { margin: 0; }"
        + ".indexContainer { margin: 10px; position: relative; background: #ff0000; }"
        + "</style></head><body>"
        + "<div class='indexContainer'><div style='height: 900px; background: #ff0000;'>links</div></div>"
        + "</body></html>";
    final HtmlBlockPanel tallPanel = layoutPanel(tallHtml, w, h, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final RBlock tallRoot = assertInstanceOf(RBlock.class, tallPanel.getRootRenderable());
    final HTMLDocumentImpl tallDoc = (HTMLDocumentImpl) tallRoot.getModelNode();
    final RBlock tallHtmlBlock = rblockFor(tallDoc.getDocumentElement());
    final RBlock tallBodyBlock = rblockFor(tallDoc.getBody());

    assertTrue(tallRoot.hasVScrollBar(), "Root should own vertical scrollbar");
    assertFalse(tallRoot.hasHScrollBar(), "Tall-only document should not show horizontal scrollbar");
    assertFalse(tallHtmlBlock.hasVScrollBar(), "HTML element must not duplicate vertical scrollbar");
    assertFalse(tallHtmlBlock.hasHScrollBar(), "HTML element must not show horizontal scrollbar");
    assertFalse(tallBodyBlock.hasVScrollBar());
    assertFalse(tallBodyBlock.hasHScrollBar());
    assertEquals(1, countScrollBars(tallPanel, Adjustable.VERTICAL));
    assertEquals(0, countScrollBars(tallPanel, Adjustable.HORIZONTAL));

    // Tall+wide document with position:relative wrapper
    final String tallWideHtml = "<html><head><style>"
        + "body { margin: 0; }"
        + ".contentContainer { margin: 0; position: relative; background: #00ff00; }"
        + "</style></head><body>"
        + "<div class='contentContainer'><div style='width: 900px; height: 900px; background: #00ff00;'>summary</div></div>"
        + "</body></html>";
    final HtmlBlockPanel widePanel = layoutPanel(tallWideHtml, w, h, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final RBlock wideRoot = assertInstanceOf(RBlock.class, widePanel.getRootRenderable());
    final HTMLDocumentImpl wideDoc = (HTMLDocumentImpl) wideRoot.getModelNode();
    final RBlock wideHtmlBlock = rblockFor(wideDoc.getDocumentElement());
    final RBlock wideBodyBlock = rblockFor(wideDoc.getBody());

    assertTrue(wideRoot.hasVScrollBar(), "Root should own vertical scrollbar");
    assertTrue(wideRoot.hasHScrollBar(), "Root should own horizontal scrollbar");
    assertFalse(wideHtmlBlock.hasVScrollBar(), "HTML element must not duplicate vertical scrollbar");
    assertFalse(wideHtmlBlock.hasHScrollBar(), "HTML element must not duplicate horizontal scrollbar");
    assertFalse(wideBodyBlock.hasVScrollBar());
    assertFalse(wideBodyBlock.hasHScrollBar());
    assertEquals(1, countScrollBars(widePanel, Adjustable.VERTICAL));
    assertEquals(1, countScrollBars(widePanel, Adjustable.HORIZONTAL));

    // Verify bright green position:relative wrapper does NOT paint over the vertical or horizontal scrollbars
    final BufferedImage img = paintPanel(widePanel, w, h);
    assertEquals(Color.GREEN.getRGB(), img.getRGB(50, 50));
    assertNotEquals(Color.GREEN.getRGB(), img.getRGB(w - sb / 2, h / 2),
        "position:relative content must be clipped before vertical scrollbar");
    assertNotEquals(Color.GREEN.getRGB(), img.getRGB(w / 2, h - sb / 2),
        "position:relative content must be clipped before horizontal scrollbar");
  }

  @Test
  void tallInFlowContentWithRootAbsoluteChildUsesSingleRootScrollbarCoveringFullExtent() throws Exception {
    final String html = "<html><body style='margin:0;'>"
        + "<div style='height: 700px;'>in-flow</div>"
        + "<div id='absBelow' style='position:absolute; top: 1000px; left: 0; width: 40px; height: 80px;'>abs</div>"
        + "</body></html>";
    final RBlock root = layoutRoot(html, 400, 300, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock htmlBlock = rblockFor(doc.getDocumentElement());

    assertTrue(root.hasVScrollBar(), "Root should own vertical scrollbar");
    assertFalse(root.hasHScrollBar());
    assertFalse(htmlBlock.hasVScrollBar(), "HTML element must not duplicate vertical scrollbar");
    assertFalse(htmlBlock.hasHScrollBar());
    assertNotNull(root.vScrollBar);
    assertTrue(root.vScrollBar.getMaximum() >= px(1080),
        "Root vertical scrollbar maximum must cover absolute child bottom, got " + root.vScrollBar.getMaximum());
  }

  @Test
  void defaultOverflowScrollAndHiddenAvoidDuplicateScrollbarsAndSuppressOverflow() throws Exception {
    final String html = "<html><body style='margin:0;'>"
        + "<div style='position:relative; width: 900px; height: 900px;'>content</div>"
        + "</body></html>";

    // Like <iframe scrolling="yes"> or HtmlBlockPanel default OVERFLOW_SCROLL
    final HtmlBlockPanel scrollPanel = layoutPanel(html, 400, 300, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_SCROLL);
    final RBlock scrollRoot = assertInstanceOf(RBlock.class, scrollPanel.getRootRenderable());
    final HTMLDocumentImpl scrollDoc = (HTMLDocumentImpl) scrollRoot.getModelNode();
    final RBlock scrollHtml = rblockFor(scrollDoc.getDocumentElement());

    assertTrue(scrollRoot.hasVScrollBar());
    assertTrue(scrollRoot.hasHScrollBar());
    assertFalse(scrollHtml.hasVScrollBar(), "HTML element must not add second vertical scrollbar under OVERFLOW_SCROLL");
    assertFalse(scrollHtml.hasHScrollBar(), "HTML element must not add second horizontal scrollbar under OVERFLOW_SCROLL");
    assertEquals(1, countScrollBars(scrollPanel, Adjustable.VERTICAL));
    assertEquals(1, countScrollBars(scrollPanel, Adjustable.HORIZONTAL));

    // Like <iframe scrolling="no">
    final HtmlBlockPanel hiddenPanel = layoutPanel(html, 400, 300, RenderState.OVERFLOW_HIDDEN, RenderState.OVERFLOW_HIDDEN);
    final RBlock hiddenRoot = assertInstanceOf(RBlock.class, hiddenPanel.getRootRenderable());
    final HTMLDocumentImpl hiddenDoc = (HTMLDocumentImpl) hiddenRoot.getModelNode();
    final RBlock hiddenHtml = rblockFor(hiddenDoc.getDocumentElement());

    assertFalse(hiddenRoot.hasVScrollBar(), "OVERFLOW_HIDDEN must suppress vertical scrollbar");
    assertFalse(hiddenRoot.hasHScrollBar(), "OVERFLOW_HIDDEN must suppress horizontal scrollbar");
    assertFalse(hiddenHtml.hasVScrollBar(), "HTML element must not add vertical scrollbar under OVERFLOW_HIDDEN");
    assertFalse(hiddenHtml.hasHScrollBar(), "HTML element must not add horizontal scrollbar under OVERFLOW_HIDDEN");
    assertEquals(0, countScrollBars(hiddenPanel, Adjustable.VERTICAL));
    assertEquals(0, countScrollBars(hiddenPanel, Adjustable.HORIZONTAL));
  }

  @Test
  void htmlAndBodyOverflowPropagateToSingleViewportWithoutDuplicates() throws Exception {
    final int w = 400;
    final int h = 300;

    // 1. html { overflow: hidden } suppresses scrollbars and keeps position:fixed; bottom:0 inside viewport
    final String htmlHidden = "<html><head><style>"
        + "html { overflow: hidden; }"
        + "body { margin: 0; }"
        + "</style></head><body>"
        + "<div style='width: 900px; height: 900px;'>big</div>"
        + "<div id='fixedBottom' style='position:fixed; bottom:0; left:0; width:40px; height:20px;'>fb</div>"
        + "</body></html>";
    final RBlock hiddenRoot = layoutRoot(htmlHidden, w, h, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final HTMLDocumentImpl hiddenDoc = (HTMLDocumentImpl) hiddenRoot.getModelNode();
    final RBlock hiddenHtml = rblockFor(hiddenDoc.getDocumentElement());
    final BaseElementRenderable fixedBottom = rblockFor(hiddenDoc.getElementById("fixedBottom"));

    assertFalse(hiddenRoot.hasVScrollBar());
    assertFalse(hiddenRoot.hasHScrollBar());
    assertFalse(hiddenHtml.hasVScrollBar());
    assertFalse(hiddenHtml.hasHScrollBar());
    assertEquals(h, hiddenRoot.getHeight(), "Root viewport height should remain clamped under html { overflow: hidden }");
    assertEquals(h - px(20), fixedBottom.getY(), "position:fixed; bottom:0 should stay inside viewport height");

    // 2. html { overflow: scroll } puts single scrollbars on root even for small content
    final String htmlScroll = "<html><head><style>"
        + "html { overflow: scroll; }"
        + "body { margin: 0; }"
        + "</style></head><body>"
        + "<div style='width: 50px; height: 50px;'>small</div>"
        + "</body></html>";
    final RBlock scrollRoot = layoutRoot(htmlScroll, w, h, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final HTMLDocumentImpl scrollDoc = (HTMLDocumentImpl) scrollRoot.getModelNode();
    final RBlock scrollHtml = rblockFor(scrollDoc.getDocumentElement());

    assertTrue(scrollRoot.hasVScrollBar());
    assertTrue(scrollRoot.hasHScrollBar());
    assertFalse(scrollHtml.hasVScrollBar());
    assertFalse(scrollHtml.hasHScrollBar());

    // 3. html { overflow: visible } body { overflow: scroll } propagates to root without duplicating on body
    final String bodyScroll = "<html><head><style>"
        + "html { overflow: visible; }"
        + "body { margin: 0; overflow: scroll; }"
        + "</style></head><body>"
        + "<div style='width: 900px; height: 900px;'>big</div>"
        + "</body></html>";
    final RBlock bodyScrollRoot = layoutRoot(bodyScroll, w, h, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final HTMLDocumentImpl bodyScrollDoc = (HTMLDocumentImpl) bodyScrollRoot.getModelNode();
    assertTrue(bodyScrollRoot.hasVScrollBar());
    assertTrue(bodyScrollRoot.hasHScrollBar());
    assertFalse(rblockFor(bodyScrollDoc.getDocumentElement()).hasVScrollBar());
    assertFalse(rblockFor(bodyScrollDoc.getDocumentElement()).hasHScrollBar());
    assertFalse(rblockFor(bodyScrollDoc.getBody()).hasVScrollBar());
    assertFalse(rblockFor(bodyScrollDoc.getBody()).hasHScrollBar());

    // 4. html { overflow: visible } body { overflow: hidden } propagates to root without scrollbars
    final String bodyHidden = "<html><head><style>"
        + "html { overflow: visible; }"
        + "body { margin: 0; overflow: hidden; }"
        + "</style></head><body>"
        + "<div style='width: 900px; height: 900px;'>big</div>"
        + "</body></html>";
    final RBlock bodyHiddenRoot = layoutRoot(bodyHidden, w, h, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final HTMLDocumentImpl bodyHiddenDoc = (HTMLDocumentImpl) bodyHiddenRoot.getModelNode();
    assertFalse(bodyHiddenRoot.hasVScrollBar());
    assertFalse(bodyHiddenRoot.hasHScrollBar());
    assertFalse(rblockFor(bodyHiddenDoc.getDocumentElement()).hasVScrollBar());
    assertFalse(rblockFor(bodyHiddenDoc.getBody()).hasVScrollBar());
  }

  @Test
  void tallFloatedContentTriggersSingleVerticalScrollbarWithoutSpuriousHorizontalScrollbar() throws Exception {
    final String html = "<html><body style='margin:0;'>"
        + "<div style='float:right; width:100px; height:900px;'>float</div>"
        + "</body></html>";
    final RBlock root = layoutRoot(html, 400, 300, RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock htmlBlock = rblockFor(doc.getDocumentElement());

    assertTrue(root.hasVScrollBar(), "Root should show vertical scrollbar for tall float");
    assertFalse(root.hasHScrollBar(), "Tall float fitting viewport width must not trigger spurious horizontal scrollbar");
    assertFalse(htmlBlock.hasVScrollBar(), "HTML element must not duplicate vertical scrollbar");
    assertFalse(htmlBlock.hasHScrollBar(), "HTML element must not show horizontal scrollbar");
  }

  @Test
  void standaloneRootWithOverflowNoneKeepsScrollingOnHtmlElement() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='width:100px; height:1200px'></div>"
        + "</body></html>";
    final RBlock root = layoutRoot(html, 400, 200, RenderState.OVERFLOW_NONE, RenderState.OVERFLOW_NONE);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock htmlBlock = rblockFor(doc.getDocumentElement());

    assertFalse(root.hasVScrollBar(), "OVERFLOW_NONE root should leave scrolling to html element");
    assertTrue(htmlBlock.hasVScrollBar(), "HTML element should keep scrollbar when root uses OVERFLOW_NONE");
  }
}
