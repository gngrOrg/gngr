package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.Color;
import java.awt.Component;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;

class RFlexLayoutTest {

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

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static HTMLDocumentImpl layoutHtml(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/flex-layout.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    return doc;
  }

  private static BaseElementRenderable renderable(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    final UINode ui = el.getUINode();
    return assertInstanceOf(BaseElementRenderable.class, ui, "UINode for #" + id);
  }

  @Test
  void orderSortingIsStableAndMatchesGetRenderablesOrder() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div id='c' style='display:flex; width:400px;'>"
        + "  <div id='a' style='width:40px; height:20px; order:2;'></div>"
        + "  <div id='b' style='width:60px; height:20px; order:1;'></div>"
        + "  <div id='d' style='width:80px; height:20px; order:1;'></div>"
        + "  <div id='e' style='width:100px; height:20px; order:0;'></div>"
        + "</div></body></html>", 500, 300);

    final BaseElementRenderable a = renderable(doc, "a");
    final BaseElementRenderable b = renderable(doc, "b");
    final BaseElementRenderable d = renderable(doc, "d");
    final BaseElementRenderable e = renderable(doc, "e");

    // Visual order: e (0) @0, b (1) @100, d (1) @160, a (2) @240
    assertEquals(0, e.getX());
    assertEquals(px(100), b.getX());
    assertEquals(px(160), d.getX());
    assertEquals(px(240), a.getX());

    final RFlex flex = assertInstanceOf(RFlex.class, renderable(doc, "c"));
    final Iterator<? extends Renderable> it = flex.getRenderables(false);
    final List<Renderable> collected = new ArrayList<>();
    it.forEachRemaining(collected::add);
    assertEquals(List.of(e, b, d, a), collected);
  }

  @Test
  void multiLineWrapWithAlignContentSpaceBetweenAndStretch() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div id='sb' style='display:flex; flex-wrap:wrap; align-content:space-between; width:200px; height:120px;'>"
        + "  <div id='s1' style='width:120px; height:20px;'></div>"
        + "  <div id='s2' style='width:120px; height:20px;'></div>"
        + "  <div id='s3' style='width:120px; height:20px;'></div>"
        + "</div>"
        + "<div id='st' style='display:flex; flex-wrap:wrap; align-content:stretch; width:200px; height:120px;'>"
        + "  <div id='t1' style='width:120px; height:40px;'></div>"
        + "  <div id='t2' style='width:120px;'></div>"
        + "</div>"
        + "</body></html>", 400, 400);

    // Three 20px lines in 120px: remaining = 60 -> y: 0, 50, 100
    assertEquals(0, renderable(doc, "s1").getY());
    assertEquals(px(50), renderable(doc, "s2").getY());
    assertEquals(px(100), renderable(doc, "s3").getY());

    // t1 has explicit 40px; line1=40, line2=0 -> free=80 -> +40 per line -> line1=80, line2=40
    // t2 has auto height and stretches to line2 cross size (40)
    assertEquals(0, renderable(doc, "t1").getY());
    assertEquals(px(40), renderable(doc, "t1").getHeight());
    assertEquals(px(80), renderable(doc, "t2").getY());
    assertEquals(px(40), renderable(doc, "t2").getHeight());
  }

  @Test
  void reverseDirectionsHandleAsymmetricMarginsAndWrapping() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div id='rr' style='display:flex; flex-flow:row-reverse wrap-reverse; align-content:flex-start; width:200px; height:120px;'>"
        + "  <div id='r1' style='width:120px; height:40px; margin-left:8px; margin-right:20px;'></div>"
        + "  <div id='r2' style='width:120px; height:40px;'></div>"
        + "</div>"
        + "<div id='cr' style='display:flex; flex-direction:column-reverse; width:100px; height:160px;'>"
        + "  <div id='c1' style='height:40px;'></div>"
        + "  <div id='c2' style='height:40px;'></div>"
        + "</div>"
        + "</body></html>", 400, 400);

    // r1 outerWidth = 120 + 8 + 20 = 148 -> x = 200 - 148 = 52, y = 120 - 40 = 80
    final BaseElementRenderable r1 = renderable(doc, "r1");
    assertEquals(px(52), r1.getX());
    assertEquals(px(148), r1.getWidth());
    assertEquals(px(80), r1.getY());
    // r2 on line 2: x = 200 - 120 = 80, y = 120 - (40 + 40) = 40
    final BaseElementRenderable r2 = renderable(doc, "r2");
    assertEquals(px(80), r2.getX());
    assertEquals(px(40), r2.getY());

    // column-reverse: c1 at bottom (160 - 40 = 120), c2 above it (120 - 40 = 80)
    assertEquals(px(120), renderable(doc, "c1").getY());
    assertEquals(px(80), renderable(doc, "c2").getY());
  }

  @Test
  void marginAutoPushesToEndAndCentersWithoutStretching() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div style='display:flex; width:300px; height:40px;'>"
        + "  <div id='left' style='width:60px; height:20px;'></div>"
        + "  <div id='pushed' style='width:60px; height:20px; margin-left:auto;'></div>"
        + "  <div id='tail' style='width:40px; height:20px;'></div>"
        + "</div>"
        + "<div style='display:flex; width:200px; height:120px; align-items:stretch;'>"
        + "  <div id='centered' style='width:80px; height:40px; margin:auto;'></div>"
        + "</div>"
        + "</body></html>", 400, 400);

    assertEquals(0, renderable(doc, "left").getX());
    assertEquals(px(200), renderable(doc, "pushed").getX());
    assertEquals(px(260), renderable(doc, "tail").getX());

    final BaseElementRenderable centered = renderable(doc, "centered");
    assertEquals(px(60), centered.getX());
    assertEquals(px(40), centered.getY());
    assertEquals(px(80), centered.getWidth());
    assertEquals(px(40), centered.getHeight());
  }

  @Test
  void columnFlexGrowItemWithAutoWidthKeepsNaturalCrossWidthWhenNotStretched() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div style='display:flex; flex-direction:column; align-items:center; width:200px; height:160px;'>"
        + "  <div id='item' style='flex:1;'><div style='width:80px; height:20px;'></div></div>"
        + "</div></body></html>", 300, 300);

    final BaseElementRenderable item = renderable(doc, "item");
    assertEquals(px(80), item.getWidth());
    assertEquals(px(160), item.getHeight());
    assertEquals(px(60), item.getX()); // (200 - 80) / 2
    assertEquals(0, item.getY());
  }

  @Test
  void nestedFlexAndPercentageDescendantsResolveAgainstFlexDefiniteSizes() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div id='outer' style='display:flex; width:300px; height:200px;'>"
        + "  <div id='col' style='display:flex; flex-direction:column; flex:1;'>"
        + "    <div id='top' style='height:40px;'></div>"
        + "    <div id='bottom' style='flex:1;'>"
        + "      <div id='pct' style='width:50%; max-width:50%; height:80%; max-height:50%;'></div>"
        + "    </div>"
        + "  </div>"
        + "  <div id='side' style='width:100px;'></div>"
        + "</div></body></html>", 400, 400);

    final BaseElementRenderable col = renderable(doc, "col");
    assertEquals(px(200), col.getWidth());
    assertEquals(px(200), col.getHeight());

    final BaseElementRenderable bottom = renderable(doc, "bottom");
    assertEquals(px(200), bottom.getWidth());
    assertEquals(px(160), bottom.getHeight());
    assertEquals(px(40), bottom.getY());

    // pct inside bottom (200x160): 50% of 200 = 100w, 80% of 160 = 128 capped by max-height:50% (80) -> 80h
    final BaseElementRenderable pct = renderable(doc, "pct");
    assertEquals(px(100), pct.getWidth());
    assertEquals(px(80), pct.getHeight());
  }

  @Test
  void flexInsideTableCellHasNonZeroWidthAndProperLayout() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<table cellpadding='0' cellspacing='0' border='0'><tr><td>"
        + "  <div id='inTable' style='display:flex;'>"
        + "    <div id='ta' style='width:80px; height:40px;'></div>"
        + "    <div id='tb' style='width:40px; height:20px;'></div>"
        + "  </div>"
        + "</td></tr></table>"
        + "</body></html>", 400, 200);

    final BaseElementRenderable inTable = renderable(doc, "inTable");
    assertEquals(px(120), inTable.getWidth());
    assertEquals(px(40), inTable.getHeight());
    assertEquals(0, renderable(doc, "ta").getX());
    assertEquals(px(80), renderable(doc, "tb").getX());
  }
}
