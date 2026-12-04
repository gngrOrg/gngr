package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.ScrollLogicalPosition;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class RBlockScrollTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private Collection<DelayedPair> delayedPairs;
    int repaintCount;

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
      repaintCount++;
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
      if (this.delayedPairs == null) {
        this.delayedPairs = new ArrayList<>();
      }
      this.delayedPairs.add(pair);
    }

    @Override
    public Collection<DelayedPair> getDelayedPairs() {
      return this.delayedPairs;
    }

    @Override
    public RenderableContainer getParentContainer() {
      return null;
    }

    @Override
    public void clearDelayedPairs() {
      if (this.delayedPairs != null) {
        this.delayedPairs.clear();
      }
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

  private static RBlock layoutTallDocument(final StubRenderableContainer container) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='width:100px; height:1200px'></div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/scroll.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
    root.layout(container.getWidth(), container.getHeight(), true, true, null, false);
    final UINode htmlUi = ((HTMLElementImpl) doc.getDocumentElement()).getUINode();
    final RBlock htmlBlock = assertInstanceOf(RBlock.class, htmlUi);
    assertTrue(htmlBlock.hasVScrollBar());
    assertFalse(htmlBlock.hasHScrollBar());
    return htmlBlock;
  }

  @Test
  void scrollToUpdatesScrollOffsetsScrollBarRepaintsAndIgnoresUnscrollableAxis() throws Exception {
    final StubRenderableContainer container = new StubRenderableContainer(400, 200);
    final RBlock htmlBlock = layoutTallDocument(container);
    final RBlockViewport vp = htmlBlock.getRBlockViewport();
    final int repaintsBefore = container.repaintCount;

    htmlBlock.scrollTo(new Rectangle(50, 300, 100, 20), false, false);

    assertEquals(-300, vp.getY());
    assertEquals(-300, vp.scrollY);
    assertEquals(0, vp.getX());
    assertEquals(0, vp.scrollX);
    assertNotNull(htmlBlock.vScrollBar);
    assertEquals(300, htmlBlock.vScrollBar.getValue());
    assertTrue(container.repaintCount > repaintsBefore);
  }

  @Test
  void scrollToClampsAtBottomAndResetsAtTop() throws Exception {
    final StubRenderableContainer container = new StubRenderableContainer(400, 200);
    final RBlock htmlBlock = layoutTallDocument(container);
    final RBlockViewport vp = htmlBlock.getRBlockViewport();
    final Insets insets = htmlBlock.getInsetsMarginBorder(htmlBlock.hasHScrollBar(), htmlBlock.hasVScrollBar());
    final int expectedMinY = Math.min(insets.top, htmlBlock.height - insets.bottom - vp.getVisualHeight());

    htmlBlock.scrollTo(new Rectangle(0, 5000, 100, 20), false, false);
    assertEquals(expectedMinY, vp.getY());
    assertEquals(expectedMinY, vp.scrollY);

    htmlBlock.scrollTo(new Rectangle(0, 0, 100, 20), false, false);
    assertEquals(insets.top, vp.getY());
    assertEquals(0, vp.scrollY);
  }

  @Test
  void scrollToHonorsYIfNeededOnlyWhenTargetIsOutsideViewport() throws Exception {
    final StubRenderableContainer container = new StubRenderableContainer(400, 200);
    final RBlock htmlBlock = layoutTallDocument(container);
    final RBlockViewport vp = htmlBlock.getRBlockViewport();

    // Target at y=50, height=20 is already inside [0, 200]
    htmlBlock.scrollTo(new Rectangle(0, 50, 100, 20), true, true);
    assertEquals(0, vp.getY());

    // Target at y=500, height=20 is outside [0, 200]
    htmlBlock.scrollTo(new Rectangle(0, 500, 100, 20), true, true);
    assertEquals(-500, vp.getY());
  }

  @Test
  void scrollToHonorsLogicalAlignmentPositions() throws Exception {
    final StubRenderableContainer container = new StubRenderableContainer(400, 200);
    final RBlock htmlBlock = layoutTallDocument(container);
    final RBlockViewport vp = htmlBlock.getRBlockViewport();
    final Insets insets = htmlBlock.getInsetsMarginBorder(htmlBlock.hasHScrollBar(), htmlBlock.hasVScrollBar());
    final int vpHeight = htmlBlock.height - insets.top - insets.bottom;

    // START places target top at viewport top
    final Rectangle target = new Rectangle(0, 500, 100, 40);
    htmlBlock.scrollTo(target, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertEquals(insets.top - 500, vp.getY());

    // END places target bottom at viewport bottom
    htmlBlock.scrollTo(target, ScrollLogicalPosition.END, ScrollLogicalPosition.NEAREST);
    assertEquals(insets.top - (500 + 40 - vpHeight), vp.getY());

    // CENTER centers target inside viewport
    htmlBlock.scrollTo(target, ScrollLogicalPosition.CENTER, ScrollLogicalPosition.NEAREST);
    assertEquals(insets.top - (500 + (40 - vpHeight) / 2), vp.getY());

    // NEAREST when already fully visible does not change scroll
    final int currentY = vp.getY();
    htmlBlock.scrollTo(target, ScrollLogicalPosition.NEAREST, ScrollLogicalPosition.NEAREST);
    assertEquals(currentY, vp.getY());

    // NEAREST when target is below viewport aligns target bottom with viewport bottom
    final Rectangle below = new Rectangle(0, 700, 100, 40);
    htmlBlock.scrollTo(below, ScrollLogicalPosition.NEAREST, ScrollLogicalPosition.NEAREST);
    assertEquals(insets.top - (700 + 40 - vpHeight), vp.getY());

    // NEAREST when target is above viewport aligns target top with viewport top
    final Rectangle above = new Rectangle(0, 100, 100, 40);
    htmlBlock.scrollTo(above, ScrollLogicalPosition.NEAREST, ScrollLogicalPosition.NEAREST);
    assertEquals(insets.top - 100, vp.getY());

    // NEAREST when target is taller than viewport aligns the entering edge cleanly
    htmlBlock.scrollTo(new Rectangle(0, 0, 100, 20), ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    final Rectangle tallBelow = new Rectangle(0, 400, 100, vpHeight + 100);
    htmlBlock.scrollTo(tallBelow, ScrollLogicalPosition.NEAREST, ScrollLogicalPosition.NEAREST);
    assertEquals(insets.top - 400, vp.getY());
  }
}
