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

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;

class MarginCollapseAndPercentInsetsTest {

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
        new InputSourceImpl(new StringReader(html), "http://example.test/margin-collapse.html"));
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
  void verticalPercentageMarginsAndPaddingResolveAgainstContainingBlockWidth() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='parent' style='width:200px; height:600px;'>"
        + "  <div id='child' style='margin:10% 5%; padding:20% 10%; height:10px;'></div>"
        + "</div></body></html>",
        800, 800);

    final int parentW = px(200);
    final int expectedVMar = (parentW * 10) / 100;
    final int expectedHMar = (parentW * 5) / 100;
    final int expectedVPad = (parentW * 20) / 100;
    final int expectedHPad = (parentW * 10) / 100;

    final RBlock child = rblock(doc, "child");
    assertEquals(expectedVMar, child.getMarginTop());
    assertEquals(expectedVMar, child.getMarginBottom());
    assertEquals(expectedHMar, child.getMarginLeft());
    assertEquals(expectedHMar, child.getMarginRight());
    assertEquals(new Insets(expectedVPad, expectedHPad, expectedVPad, expectedHPad), child.paddingInsets);
  }

  @Test
  void singleAutoHorizontalMarginConsumesAllAvailableWidth() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='parent' style='width:300px;'>"
        + "  <div id='leftAuto' style='width:200px; height:10px; margin-left:auto;'></div>"
        + "  <div id='rightAuto' style='width:200px; height:10px; margin-right:auto;'></div>"
        + "  <div id='bothAuto' style='width:200px; height:10px; margin-left:auto; margin-right:auto;'></div>"
        + "</div></body></html>",
        800, 600);

    final int freeWidth = rblock(doc, "parent").getWidth() - px(200);
    final RBlock leftAuto = rblock(doc, "leftAuto");
    assertEquals(freeWidth, leftAuto.getMarginLeft());
    assertEquals(0, leftAuto.getMarginRight());

    final RBlock rightAuto = rblock(doc, "rightAuto");
    assertEquals(0, rightAuto.getMarginLeft());
    assertEquals(freeWidth, rightAuto.getMarginRight());

    final RBlock bothAuto = rblock(doc, "bothAuto");
    assertEquals(freeWidth / 2, bothAuto.getMarginLeft());
    assertEquals(freeWidth / 2, bothAuto.getMarginRight());
  }

  @Test
  void percentagePaddingEvaluatingToZeroAllowsParentChildMarginCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
        + "body { margin: 0; }"
        + "div { font-size: 20px; width: 5em; }"
        + "#div3, #div5 { height: 1em; }"
        + "#div2 { border: 0 solid red; width: 0; }"
        + "#div3 { margin-bottom: 2em; }"
        + "#div4 { border: inherit; margin: 50%; padding: 50%; }"
        + "#div5 { margin-top: 2em; }"
        + "</style></head><body>"
        + "<div id='div1'>"
        + "  <div id='div2'>"
        + "    <div id='div3'></div>"
        + "    <div id='div4'><div id='div5'></div></div>"
        + "  </div>"
        + "</div></body></html>",
        800, 600);

    final int oneEm = px(20);
    final int twoEm = 2 * oneEm;

    final RBlock div1 = rblock(doc, "div1");
    final RBlock div3 = rblock(doc, "div3");
    final RBlock div4 = rblock(doc, "div4");
    final RBlock div5 = rblock(doc, "div5");

    assertEquals(new Insets(0, 0, 0, 0), div4.paddingInsets);
    assertEquals(twoEm, div4.getMarginTop());
    assertEquals(0, div5.getMarginTop());

    // #div3 (1em) + collapsed 2em gap + #div5 (1em) = 4em total height
    assertEquals(0, div3.getY());
    assertEquals(oneEm, div4.getY());
    assertEquals(twoEm, div4.bodyLayout.getY());
    assertEquals(0, div5.getY());
    assertEquals(4 * oneEm, div1.getHeight());
  }

  @Test
  void nonZeroPercentagePaddingBlocksParentChildMarginCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
        + "body { margin: 0; }"
        + "div { font-size: 20px; }"
        + "#div2 { width: 100px; }"
        + "#div3, #div5 { height: 1em; }"
        + "#div3 { margin-bottom: 2em; }"
        + "#div4 { margin: 10%; padding: 10%; }"
        + "#div5 { margin-top: 2em; }"
        + "</style></head><body>"
        + "<div id='div2'>"
        + "  <div id='div3'></div>"
        + "  <div id='div4'><div id='div5'></div></div>"
        + "</div></body></html>",
        800, 600);

    final int oneEm = px(20);
    final int twoEm = 2 * oneEm;
    final int tenPct = (px(100) * 10) / 100;

    final RBlock div4 = rblock(doc, "div4");
    final RBlock div5 = rblock(doc, "div5");

    assertEquals(tenPct, div4.paddingInsets.top);
    assertEquals(tenPct, div4.getMarginTop());
    assertEquals(twoEm, div5.getMarginTop());
    assertEquals(3 * oneEm - tenPct, div4.getY());
  }
}
