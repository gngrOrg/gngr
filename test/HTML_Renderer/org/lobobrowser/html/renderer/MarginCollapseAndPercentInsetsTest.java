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

  private static int borderTop(final RBlock block) {
    return block.getY() + block.getMarginTop();
  }

  private static int borderBottom(final RBlock block) {
    return block.getY() + block.getHeight() - block.getMarginBottom();
  }

  @Test
  void siblingNegativeMarginCollapsing() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='posNeg'>"
        + "  <div id='a1' style='height:20px; margin-bottom:20px;'></div>"
        + "  <div id='b1' style='height:20px; margin-top:-12px;'></div>"
        + "</div>"
        + "<div id='negPos'>"
        + "  <div id='a2' style='height:20px; margin-bottom:-12px;'></div>"
        + "  <div id='b2' style='height:20px; margin-top:20px;'></div>"
        + "</div>"
        + "<div id='negNeg'>"
        + "  <div id='a3' style='height:20px; margin-bottom:-12px;'></div>"
        + "  <div id='b3' style='height:20px; margin-top:-32px;'></div>"
        + "</div>"
        + "<div id='posPos'>"
        + "  <div id='a4' style='height:20px; margin-bottom:20px;'></div>"
        + "  <div id='b4' style='height:20px; margin-top:32px;'></div>"
        + "</div>"
        + "</body></html>",
        800, 600);

    final int m12 = px(12);
    final int m20 = px(20);
    final int m32 = px(32);

    assertEquals(m20 - m12, borderTop(rblock(doc, "b1")) - borderBottom(rblock(doc, "a1")));
    assertEquals(m20 - m12, borderTop(rblock(doc, "b2")) - borderBottom(rblock(doc, "a2")));
    assertEquals(-m32, borderTop(rblock(doc, "b3")) - borderBottom(rblock(doc, "a3")));
    assertEquals(m32, borderTop(rblock(doc, "b4")) - borderBottom(rblock(doc, "a4")));
  }

  @Test
  void parentChildAndThreeLevelNegativeMarginCollapsing() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='overflow:hidden'><div id='c1Parent' style='margin-top:20px;'>"
        + "  <div id='c1Child' style='margin-top:-12px; height:20px;'></div>"
        + "</div></div>"
        + "<div style='overflow:hidden'><div id='c2Parent' style='margin-top:-12px;'>"
        + "  <div id='c2Child' style='margin-top:-32px; height:20px;'></div>"
        + "</div></div>"
        + "<div style='overflow:hidden'><div id='c3Grand' style='margin-top:40px;'>"
        + "  <div id='c3Parent' style='margin-top:-12px;'>"
        + "    <div id='c3Child' style='margin-top:32px; height:20px;'></div>"
        + "  </div>"
        + "</div></div>"
        + "<div id='c4Wrap' style='overflow:hidden'>"
        + "  <div id='c4Sib' style='height:20px; margin-bottom:40px;'></div>"
        + "  <div id='c4Parent' style='margin-top:-12px;'>"
        + "    <div id='c4Child' style='margin-top:32px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        + "<div id='c5Wrap' style='overflow:hidden'>"
        + "  <div id='c5A' style='height:20px; margin-bottom:20px;'></div>"
        + "  <div id='c5Empty' style='margin-top:-12px; margin-bottom:32px;'></div>"
        + "  <div id='c5C' style='height:20px; margin-top:-16px;'></div>"
        + "</div>"
        + "</body></html>",
        800, 600);

    final int m12 = px(12);
    final int m16 = px(16);
    final int m32 = px(32);
    final int m40 = px(40);

    final RBlock c1Parent = rblock(doc, "c1Parent");
    final RBlock c1Child = rblock(doc, "c1Child");
    assertEquals(px(20) - m12, c1Parent.getMarginTop());
    assertEquals(0, c1Child.getMarginTop());
    assertEquals(0, c1Child.getY());
    assertEquals(px(20) - m12, c1Parent.bodyLayout.getY());

    final RBlock c2Parent = rblock(doc, "c2Parent");
    assertEquals(-m32, c2Parent.getMarginTop());

    final RBlock c3Grand = rblock(doc, "c3Grand");
    assertEquals(m40 - m12, c3Grand.getMarginTop());

    final RBlock c4Sib = rblock(doc, "c4Sib");
    final RBlock c4Parent = rblock(doc, "c4Parent");
    assertEquals(m40 - m12, borderTop(c4Parent) - borderBottom(c4Sib));

    final RBlock c5A = rblock(doc, "c5A");
    final RBlock c5C = rblock(doc, "c5C");
    assertEquals(m32 - m16, borderTop(c5C) - borderBottom(c5A));
  }

  @Test
  void overflowAxesAndFloatActAsMarginBoundaries() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0; font-size:20px;'>"
        + "<div id='oyHidden' style='overflow-y:hidden;'>"
        + "  <div id='oyHiddenChild' style='height:20px; margin-top:24px; margin-bottom:24px;'></div>"
        + "</div>"
        + "<div id='oxHidden' style='overflow-x:hidden;'>"
        + "  <div id='oxHiddenChild' style='height:20px; margin-top:24px; margin-bottom:24px;'></div>"
        + "</div>"
        + "<div id='ovHidden' style='overflow:hidden;'>"
        + "  <div id='ovHiddenChild' style='height:20px; margin-top:24px; margin-bottom:24px;'></div>"
        + "</div>"
        + "<div id='oyAuto' style='overflow-y:auto;'>"
        + "  <div id='oyAutoChild' style='height:20px; margin-top:24px; margin-bottom:24px;'></div>"
        + "</div>"
        + "<div id='oyHiddenNeg' style='overflow-y:hidden;'>"
        + "  <div id='oyHiddenNegChild' style='height:40px; margin-top:16px; margin-bottom:-12px;'></div>"
        + "</div>"
        + "<div id='fltParent' style='float:left; width:100px;'>"
        + "  <div id='fltChild' style='height:20px; margin-top:24px; margin-bottom:24px;'></div>"
        + "</div>"
        + "</body></html>",
        800, 800);

    final int h20 = px(20);
    final int m24 = px(24);
    final int expectedPosHeight = m24 + h20 + m24;

    final String[] pairs = {
        "oyHidden", "oyHiddenChild",
        "oxHidden", "oxHiddenChild",
        "ovHidden", "ovHiddenChild",
        "oyAuto", "oyAutoChild",
        "fltParent", "fltChild"
    };
    for (int i = 0; i < pairs.length; i += 2) {
      final RBlock parent = rblock(doc, pairs[i]);
      final RBlock child = rblock(doc, pairs[i + 1]);
      assertTrue(parent.isMarginBoundary(), pairs[i] + " should be a margin boundary");
      assertEquals(m24, child.getMarginTop(), pairs[i + 1] + " top margin should not collapse");
      assertEquals(m24, child.getMarginBottom(), pairs[i + 1] + " bottom margin should not collapse");
      assertEquals(expectedPosHeight, parent.getHeight(), pairs[i] + " height should include full child margins");
    }

    final RBlock oyHiddenNeg = rblock(doc, "oyHiddenNeg");
    final RBlock oyHiddenNegChild = rblock(doc, "oyHiddenNegChild");
    assertTrue(oyHiddenNeg.isMarginBoundary());
    assertEquals(px(16), oyHiddenNegChild.getMarginTop());
    assertEquals(-px(12), oyHiddenNegChild.getMarginBottom());
    assertEquals(px(16) + px(40) - px(12), oyHiddenNeg.getHeight());
  }

  @Test
  void outOfFlowAndNonRenderedSiblingsDoNotBlockMarginCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='overflow:hidden'><div id='leadParent'>"
        + "  <div style='position:absolute; top:0; left:0;'>abs</div>"
        + "  <div style='position:fixed; top:0; left:0;'>fix</div>"
        + "  <div style='float:left;'>flt</div>"
        + "  <div style='display:none;'>none</div>"
        + "  <style>.unused { color: red; }</style>"
        + "  <div id='first' style='margin-top:24px; height:20px;'></div>"
        + "</div></div>"
        + "<div style='overflow:hidden'><div id='trailParent'>"
        + "  <div id='last' style='margin-bottom:24px; height:20px;'></div>"
        + "  <div style='position:absolute; top:0; left:0;'>abs</div>"
        + "  <div style='position:fixed; top:0; left:0;'>fix</div>"
        + "  <div style='float:left;'>flt</div>"
        + "  <div style='display:none;'>none</div>"
        + "  <style>.unused2 { color: blue; }</style>"
        + "</div></div>"
        + "<div style='overflow:hidden'><div id='textParent'>"
        + "  <div id='textBlocked' style='margin-bottom:24px; height:20px;'></div>"
        + "  trailing text"
        + "</div></div>"
        + "<div style='overflow:hidden'><div id='wsParent'>"
        + "  <div id='wsChild' style='margin-bottom:24px; height:20px;'></div>   \n\t  "
        + "</div></div>"
        + "<div style='overflow:hidden'><div id='spanParent'>"
        + "  <span><div id='inner' style='margin-bottom:24px; height:20px;'></div></span>"
        + "  <div id='after' style='height:20px;'></div>"
        + "</div></div>"
        + "</body></html>",
        800, 800);

    final int h20 = px(20);
    final int m24 = px(24);

    final RBlock leadParent = rblock(doc, "leadParent");
    final RBlock first = rblock(doc, "first");
    assertEquals(m24, leadParent.getMarginTop());
    assertEquals(0, first.getMarginTop());

    final RBlock trailParent = rblock(doc, "trailParent");
    final RBlock last = rblock(doc, "last");
    assertEquals(m24, trailParent.getMarginBottom());
    assertEquals(0, last.getMarginBottom());
    assertEquals(h20, trailParent.getHeight() - trailParent.getMarginTop() - trailParent.getMarginBottom());

    final RBlock textParent = rblock(doc, "textParent");
    final RBlock textBlocked = rblock(doc, "textBlocked");
    assertEquals(m24, textBlocked.getMarginBottom());
    assertEquals(0, textParent.getMarginBottom());

    final RBlock wsParent = rblock(doc, "wsParent");
    final RBlock wsChild = rblock(doc, "wsChild");
    assertEquals(m24, wsParent.getMarginBottom());
    assertEquals(0, wsChild.getMarginBottom());

    final RBlock spanParent = rblock(doc, "spanParent");
    final RBlock inner = rblock(doc, "inner");
    assertEquals(m24, inner.getMarginBottom());
    assertEquals(0, spanParent.getMarginBottom());
  }

  @Test
  void trailingFloatAndStaticAbsoluteFollowBottomCollapsedMargin() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='fltWrap' style='overflow:hidden'><div id='fltParent'>"
        + "  <p id='p' style='margin:16px 0; height:20px;'></p>"
        + "  <div id='flt' style='float:left; width:20px; height:20px;'></div>"
        + "</div></div>"
        + "<div id='absWrap' style='overflow:hidden'><div id='absParent' style='position:relative;'>"
        + "  <p id='pAbs' style='margin:16px 0; height:20px;'></p>"
        + "  <div id='abs' style='position:absolute; width:20px; height:20px;'></div>"
        + "</div></div>"
        + "</body></html>",
        800, 600);

    final int m16 = px(16);
    final int h20 = px(20);

    final RBlock fltParent = rblock(doc, "fltParent");
    final RBlock p = rblock(doc, "p");
    final RBlock flt = rblock(doc, "flt");
    assertEquals(0, p.getMarginBottom());
    assertEquals(m16, fltParent.getMarginBottom());
    assertEquals(m16 + h20 + m16, flt.getY());

    final RBlock absParent = rblock(doc, "absParent");
    final RBlock pAbs = rblock(doc, "pAbs");
    final RBlock abs = rblock(doc, "abs");
    assertEquals(0, pAbs.getMarginBottom());
    assertEquals(m16, absParent.getMarginBottom());
    assertEquals(h20 + m16, abs.getY());
  }

  @Test
  void explicitHeightBlocksBottomMarginCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='overflow:hidden'><div id='fixedH' style='height:80px; margin-bottom:0;'>"
        + "  <div id='c' style='height:20px; margin-bottom:20px;'></div>"
        + "  <div id='flt2' style='float:left; height:20px; width:20px; margin-top:20px;'></div>"
        + "</div></div>"
        + "</body></html>",
        800, 600);

    final int h20 = px(20);
    final RBlock fixedH = rblock(doc, "fixedH");
    final RBlock c = rblock(doc, "c");
    final RBlock flt2 = rblock(doc, "flt2");

    assertEquals(h20, c.getMarginBottom());
    assertEquals(0, fixedH.getMarginBottom());
    assertEquals(h20 + h20, flt2.getY());
  }

  @Test
  void nonEmptyZeroHeightChildPreventsParentSelfCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='overflow:hidden'>"
        + "  <ul id='u1' style='margin:48px 0 16px 0; padding:0;'><li style='height:0px; margin:0; padding:0;'>PASS</li></ul>"
        + "  <ul id='u2' style='margin:48px 0 0 0; padding:0;'><li style='height:0px; margin:0; padding:0;'>PASS</li></ul>"
        + "</div>"
        + "</body></html>",
        800, 600);

    final RBlock u1 = rblock(doc, "u1");
    final RBlock u2 = rblock(doc, "u2");

    assertFalse(u1.isSelfCollapsed(), "ul with non-empty zero-height li should not self-collapse");
    assertEquals(px(16), u1.getMarginBottom());
    assertEquals(px(48), borderTop(u2) - borderTop(u1));
  }

  @Test
  void minHeightDoesNotBlockParentChildBottomMarginCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='overflow:hidden'>"
        + "  <div id='parent' style='min-height:40px;'>"
        + "    <div id='child' style='height:80px; margin-bottom:40px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>",
        800, 600);

    final RBlock parent = rblock(doc, "parent");
    final RBlock child = rblock(doc, "child");

    assertEquals(0, child.getMarginBottom());
    assertEquals(px(40), parent.getMarginBottom());
    assertEquals(px(80), parent.getHeight() - parent.getMarginTop() - parent.getMarginBottom());
  }

  @Test
  void zeroFontSizeTextPreventsSelfCollapse() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='overflow:hidden'>"
        + "  <p id='pBefore' style='margin:16px 0; height:20px;'></p>"
        + "  <p id='pZero' style='font-size:0; margin:0;'>zero</p>"
        + "  <p id='pAfter' style='margin:16px 0; height:20px;'></p>"
        + "</div>"
        + "</body></html>",
        800, 600);

    final RBlock pBefore = rblock(doc, "pBefore");
    final RBlock pZero = rblock(doc, "pZero");
    final RBlock pAfter = rblock(doc, "pAfter");

    assertFalse(pZero.isSelfCollapsed(), "p with font-size:0 text should not self-collapse");
    assertEquals(px(16) + px(16), borderTop(pAfter) - borderBottom(pBefore));
  }
}
