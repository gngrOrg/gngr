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
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class RemPositionedLayoutTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private Collection<DelayedPair> delayedPairs;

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

  private static HTMLDocumentImpl layoutHtml(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/rem-layout.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    return doc;
  }

  private static RBlock rblock(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    final UINode ui = el.getUINode();
    return assertInstanceOf(RBlock.class, ui, "UINode for #" + id);
  }

  @Test
  void absolutelyPositionedRemChildrenArrangeInTwoColumnsWithoutOverlap() throws Exception {
    final String html = "<!DOCTYPE html><html><head><style>"
        + "html { font-size: 62.5%; }"
        + "body { margin: 0; font-size: 1.4rem; }"
        + ".ring { position: relative; height: 32.5rem; width: 54.6rem; max-width: 100%; margin: 0 auto; text-align: center; }"
        + ".item { position: absolute; width: 15.6rem; }"
        + ".item .box { display: block; padding: 0; white-space: normal; }"
        + ".item strong { display: block; font-size: 1.6rem; }"
        + ".item small { display: inline-block; font-size: 1.3rem; }"
        + ".item1 { top: 0; right: 60%; }"
        + ".item2 { top: 0; left: 60%; }"
        + ".item3 { top: 20%; right: 70%; }"
        + ".item4 { top: 20%; left: 70%; }"
        + ".item5 { top: 40%; right: 72%; }"
        + ".item6 { top: 40%; left: 72%; }"
        + ".item7 { top: 60%; right: 70%; }"
        + ".item8 { top: 60%; left: 70%; }"
        + ".item9 { top: 80%; right: 60%; }"
        + ".item10 { top: 80%; left: 60%; }"
        + ".below { width: 540px; margin: 0 auto; }"
        + "</style></head><body>"
        + "<nav id='ring' class='ring'>"
        + "  <div id='i1' class='item item1'><a class='box'><strong>Item 1</strong><small>Detail 1</small></a></div>"
        + "  <div id='i2' class='item item2'><a class='box'><strong>Item 2</strong><small>Detail 2</small></a></div>"
        + "  <div id='i3' class='item item3'><a class='box'><strong>Item 3</strong><small>Detail 3</small></a></div>"
        + "  <div id='i4' class='item item4'><a class='box'><strong>Item 4</strong><small>Detail 4</small></a></div>"
        + "  <div id='i5' class='item item5'><a class='box'><strong>Item 5</strong><small>Detail 5</small></a></div>"
        + "  <div id='i6' class='item item6'><a class='box'><strong>Item 6</strong><small>Detail 6</small></a></div>"
        + "  <div id='i7' class='item item7'><a class='box'><strong>Item 7</strong><small>Detail 7</small></a></div>"
        + "  <div id='i8' class='item item8'><a class='box'><strong>Item 8</strong><small>Detail 8</small></a></div>"
        + "  <div id='i9' class='item item9'><a class='box'><strong>Item 9</strong><small>Detail 9</small></a></div>"
        + "  <div id='i10' class='item item10'><a class='box'><strong>Item 10</strong><small>Detail 10</small></a></div>"
        + "</nav>"
        + "<div id='below' class='below'>Footer</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 1200, 800);

    final RBlock ring = rblock(doc, "ring");
    assertEquals(546, ring.getInnerWidth());
    assertEquals(325, ring.getInnerHeight());
    assertEquals(327, ring.getMarginLeft());

    final int[] expectedX = { 62, 328, 8, 382, -3, 393, 8, 382, 62, 328 };
    final int[] expectedY = { 0, 0, 65, 65, 130, 130, 195, 195, 260, 260 };
    final Rectangle[] rects = new Rectangle[10];

    for (int i = 0; i < 10; i++) {
      final String id = "i" + (i + 1);
      final RBlock item = rblock(doc, id);
      assertEquals(156, item.getWidth(), id + " width");
      assertEquals(expectedX[i], item.getX(), id + " x");
      assertEquals(expectedY[i], item.getY(), id + " y");
      assertTrue(item.getHeight() > 0, id + " height > 0");
      rects[i] = new Rectangle(item.getX(), item.getY(), item.getWidth(), item.getHeight());
    }

    for (int i = 0; i < rects.length; i++) {
      for (int j = i + 1; j < rects.length; j++) {
        assertFalse(rects[i].intersects(rects[j]),
            "i" + (i + 1) + " " + rects[i] + " should not intersect i" + (j + 1) + " " + rects[j]);
      }
    }

    final RBlock below = rblock(doc, "below");
    assertTrue(below.getY() >= 325, "below should sit below ring, got y=" + below.getY());
  }
}
