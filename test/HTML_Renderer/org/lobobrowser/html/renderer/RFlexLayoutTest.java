package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

  @Test
  void rowAutomaticMinWidthPreventsTextCollapseUnlessOverridden() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div id='wordOnly' style='display:inline-block; white-space:nowrap;'>SuperLongUnbreakableWord</div>"
        + "<div id='fullPhrase' style='display:inline-block; white-space:nowrap;'>Hi SuperLongUnbreakableWord</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='autoMin' style='flex:1;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='minZero' style='flex:1; min-width:0;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='ovHidden' style='flex:1; overflow:hidden;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='ovAuto' style='flex:1; overflow:auto;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='ovScroll' style='flex:1; overflow:scroll;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='ovXHidden' style='flex:1; overflow-x:hidden;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:200px;'>"
        + "  <div style='width:180px; height:20px;'></div>"
        + "  <div id='ovYAuto' style='flex:1; overflow-y:auto;'>Hi SuperLongUnbreakableWord</div>"
        + "</div>"
        + "</body></html>", 800, 600);

    final int wordW = renderable(doc, "wordOnly").getWidth();
    final int fullW = renderable(doc, "fullPhrase").getWidth();
    assertTrue(wordW > px(20), "Longest word width should exceed remaining 20px");
    assertTrue(fullW > wordW, "Full phrase should be wider than single unbreakable word");

    final int autoMinW = renderable(doc, "autoMin").getWidth();
    assertEquals(wordW, autoMinW, "Auto min-width should floor at longest unbreakable word, not max-content");
    assertTrue(autoMinW < fullW);

    assertEquals(px(20), renderable(doc, "minZero").getWidth());
    assertEquals(px(20), renderable(doc, "ovHidden").getWidth());
    assertEquals(px(20), renderable(doc, "ovAuto").getWidth());
    assertEquals(px(20), renderable(doc, "ovScroll").getWidth());
    assertEquals(px(20), renderable(doc, "ovXHidden").getWidth());
    assertEquals(px(20), renderable(doc, "ovYAuto").getWidth());
  }

  @Test
  void rowAutomaticMinWidthClampedBySpecifiedWidthMaxWidthAndBorderBox() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div style='display:flex; width:100px;'>"
        + "  <div style='width:80px; height:20px;'></div>"
        + "  <div id='specSmaller' style='flex:0 1 auto; width:40px;'>SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:100px;'>"
        + "  <div style='flex:0 0 50px; height:20px;'></div>"
        + "  <div id='specLarger' style='flex:0 1 auto; width:200px;'><div style='width:30px; height:10px;'></div></div>"
        + "</div>"
        + "<div style='display:flex; width:100px;'>"
        + "  <div style='width:80px; height:20px;'></div>"
        + "  <div id='maxClamped' style='flex:1; max-width:50px;'>SuperLongUnbreakableWord</div>"
        + "</div>"
        + "<div style='display:flex; width:100px;'>"
        + "  <div style='width:80px; height:20px;'></div>"
        + "  <div id='borderBox' style='flex:0 1 auto; box-sizing:border-box; width:50px; padding:0 10px;'>SuperLongUnbreakableWord</div>"
        + "</div>"
        + "</body></html>", 400, 400);

    // width: 40px < min-content word width -> specified size suggestion clamps auto min to 40px
    assertEquals(px(40), renderable(doc, "specSmaller").getWidth());
    // width: 200px > min-content (30px) -> auto min is 30px, shrinks to fit remaining (100px - 50px)
    assertEquals(px(100) - px(50), renderable(doc, "specLarger").getWidth());
    // max-width: 50px caps content size suggestion
    assertEquals(px(50), renderable(doc, "maxClamped").getWidth());
    // border-box width: 50px with 20px horizontal padding -> outer width floors at 50px
    assertEquals(px(50), renderable(doc, "borderBox").getWidth());
  }

  @Test
  void rowAutomaticMinWidthProtectsWidgetsAnonymousTextTablesAndNestedFlex() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div id='refWord' style='display:inline-block; white-space:nowrap;'>UnbreakableAnonToken</div>"
        + "<div style='display:flex; width:120px;'>"
        + "  <div style='width:100px; height:20px;'></div>"
        + "  <input id='inpAuto' type='text' style='flex:1;'>"
        + "</div>"
        + "<div style='display:flex; width:120px;'>"
        + "  <div style='width:100px; height:20px;'></div>"
        + "  <input id='inpZero' type='text' style='flex:1; min-width:0;'>"
        + "</div>"
        + "<div id='anonContainer' style='display:flex; width:120px;'>"
        + "  <div style='width:100px; height:20px;'></div>"
        + "  Hi UnbreakableAnonToken"
        + "</div>"
        + "<div style='display:flex; width:100px;'>"
        + "  <div style='flex:0 0 60px; height:20px;'></div>"
        + "  <div id='nestedNowrap' style='display:flex; flex:1;'>"
        + "    <div><div style='width:50px; height:10px;'></div></div>"
        + "    <div><div style='width:35px; height:10px;'></div></div>"
        + "  </div>"
        + "</div>"
        + "<div style='display:flex; width:100px;'>"
        + "  <div style='flex:0 0 60px; height:20px;'></div>"
        + "  <div id='nestedWrap' style='display:flex; flex-wrap:wrap; flex:1;'>"
        + "    <div><div style='width:50px; height:10px;'></div></div>"
        + "    <div><div style='width:35px; height:10px;'></div></div>"
        + "  </div>"
        + "</div>"
        + "<div style='display:flex; width:120px;'>"
        + "  <div style='flex:0 0 80px; height:20px;'></div>"
        + "  <table id='tbl' cellpadding='0' cellspacing='0' border='0' style='flex:0 1 auto; width:200px;'>"
        + "    <tr><td><div style='width:30px; height:10px;'></div></td></tr>"
        + "  </table>"
        + "</div>"
        + "</body></html>", 600, 600);

    // Input preferred width is 100px unless min-width: 0 is set
    assertTrue(renderable(doc, "inpAuto").getWidth() >= px(90));
    assertEquals(px(20), renderable(doc, "inpZero").getWidth());

    // Anonymous text flex item is item index 1 in #anonContainer
    final RFlex anonFlex = assertInstanceOf(RFlex.class, renderable(doc, "anonContainer"));
    final List<Renderable> anonChildren = new ArrayList<>();
    anonFlex.getRenderables(false).forEachRemaining(anonChildren::add);
    assertEquals(2, anonChildren.size());
    final int refWordW = renderable(doc, "refWord").getWidth();
    assertEquals(refWordW, ((BoundableRenderable) anonChildren.get(1)).getWidth());

    // Nested nowrap sums item min-contents: 50 + 35 = 85; nested wrap takes max: 50
    assertEquals(px(85), renderable(doc, "nestedNowrap").getWidth());
    assertEquals(px(50), renderable(doc, "nestedWrap").getWidth());

    // Table with width:200px but 30px content shrinks to 40px remaining space instead of staying at 200px
    assertEquals(px(40), renderable(doc, "tbl").getWidth());
  }

  @Test
  void columnAutomaticMinHeightFloorsAtContentHeightUnlessOverridden() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div style='display:flex; flex-direction:column; width:100px; height:60px;'>"
        + "  <div id='c1' style='flex:1;'><div style='width:20px; height:50px;'></div></div>"
        + "  <div id='c2' style='flex:1;'><div style='width:20px; height:30px;'></div></div>"
        + "</div>"
        + "<div style='display:flex; flex-direction:column; width:100px; height:80px;'>"
        + "  <div id='z1' style='flex:1; min-height:0;'><div style='width:20px; height:60px;'></div></div>"
        + "  <div id='z2' style='flex:1; overflow:hidden;'><div style='width:20px; height:30px;'></div></div>"
        + "</div>"
        + "<div style='display:flex; flex-direction:column; width:100px; height:60px;'>"
        + "  <div id='s1' style='flex:0 1 auto; height:20px;'><div style='width:20px; height:50px;'></div></div>"
        + "  <div id='s2' style='flex:0 1 auto; height:50px;'><div style='width:20px; height:10px;'></div></div>"
        + "</div>"
        + "</body></html>", 300, 300);

    assertEquals(px(50), renderable(doc, "c1").getHeight());
    assertEquals(px(30), renderable(doc, "c2").getHeight());

    assertEquals(px(40), renderable(doc, "z1").getHeight());
    assertEquals(px(40), renderable(doc, "z2").getHeight());

    // s1 has height:20px so auto min-height is 20px (<= 60); s2 has height:50px with 10px content so auto min-height is 10px.
    // Shrink total overflow is (20+50)-60 = 10px; shrink weights are 20 vs 50 -> s1 shrinks ~3, s2 shrinks ~7 -> 17? Wait:
    // Wait: s1 min-height is 20px! So s1 clamps at 20px and s2 takes the full 10px shrink -> 20 and 40!
    assertEquals(px(20), renderable(doc, "s1").getHeight());
    assertEquals(px(40), renderable(doc, "s2").getHeight());
  }

  @Test
  void rowFlexWrapUsesAutomaticMinWidthToBreakLines() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div style='display:flex; flex-wrap:wrap; width:120px;'>"
        + "  <div id='w1' style='flex:1;'><div style='width:80px; height:20px;'></div></div>"
        + "  <div id='w2' style='flex:1;'><div style='width:80px; height:20px;'></div></div>"
        + "</div></body></html>", 300, 300);

    final BaseElementRenderable w1 = renderable(doc, "w1");
    final BaseElementRenderable w2 = renderable(doc, "w2");
    assertEquals(0, w1.getY());
    assertEquals(px(120), w1.getWidth());
    assertEquals(px(20), w2.getY());
    assertEquals(px(120), w2.getWidth());
  }

  @Test
  void inlineFlexRowShrinksToFitWrapsAndHonorsConstraints() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        // Pair 1: 80 + 80 <= 200 -> side-by-side on line 1
        + "<div style='width:200px;'>"
        + "  <div id='if1' style='display:inline-flex;'>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "  </div><div id='if2' style='display:inline-flex;'>"
        + "    <div style='width:80px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Pair 2: 120 + 120 > 200 -> wraps to next line
        + "<div style='width:200px;'>"
        + "  <div id='if3' style='display:inline-flex;'>"
        + "    <div style='width:120px; height:20px;'></div>"
        + "  </div><div id='if4' style='display:inline-flex;'>"
        + "    <div style='width:120px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Wide inline-flex nowrap clamps to 200px avail and shrinks items equally (240 -> 200: 100 each)
        + "<div style='width:200px;'>"
        + "  <div id='ifWide' style='display:inline-flex;'>"
        + "    <div id='wideA' style='flex:0 1 auto; width:120px; height:20px;'></div>"
        + "    <div id='wideB' style='flex:0 1 auto; width:120px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Unbreakable text item sets min-content floor > avail 100px
        + "<div id='wordRef' style='display:inline-block; white-space:nowrap;'>SuperUnbreakableInlineFlexWord</div>"
        + "<div style='width:100px;'>"
        + "  <div id='ifMinWord' style='display:inline-flex;'>"
        + "    <div>SuperUnbreakableInlineFlexWord</div>"
        + "  </div>"
        + "</div>"
        // flex-wrap: wrap inline-flex with wide items wraps at 160px avail
        + "<div style='width:160px;'>"
        + "  <div id='ifWrap' style='display:inline-flex; flex-wrap:wrap;'>"
        + "    <div id='iw1' style='width:100px; height:20px;'></div>"
        + "    <div id='iw2' style='width:100px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // min-width, max-width, box-sizing:border-box + padding/border, and margin:0 auto on inline-flex
        + "<div style='width:300px;'>"
        + "  <div id='ifMin' style='display:inline-flex; min-width:120px;'><div style='width:40px; height:20px;'></div></div>"
        + "  <div id='ifMax' style='display:inline-flex; max-width:100px;'><div id='maxChild' style='flex:1;'><div style='width:40px; height:20px;'></div></div><div style='width:120px; height:20px;'></div></div>"
        + "  <div id='ifBox' style='display:inline-flex; box-sizing:border-box; padding:0 8px; border:2px solid black; min-width:80px; margin:0 auto;'><div style='width:20px; height:20px;'></div></div>"
        + "</div>"
        // flex: 1 1 0px with text expands to unwrapped text width inside wide parent
        + "<div style='width:400px;'>"
        + "  <div id='ifFlex1Ref' style='display:inline-block; white-space:nowrap;'>HelloWorld</div>"
        + "  <div id='ifFlex1' style='display:inline-flex;'>"
        + "    <div style='flex:1;'>HelloWorld</div>"
        + "  </div>"
        + "</div>"
        + "</body></html>", 600, 800);

    final BaseElementRenderable if1 = renderable(doc, "if1");
    final BaseElementRenderable if2 = renderable(doc, "if2");
    assertEquals(px(80), if1.getWidth());
    assertEquals(px(80), if2.getWidth());
    assertEquals(0, if1.getX());
    assertEquals(px(80), if2.getX());
    assertEquals(if1.getY(), if2.getY());

    final BaseElementRenderable if3 = renderable(doc, "if3");
    final BaseElementRenderable if4 = renderable(doc, "if4");
    assertEquals(px(120), if3.getWidth());
    assertEquals(px(120), if4.getWidth());
    final BoundableRenderable if3Line = assertInstanceOf(BoundableRenderable.class, if3.getParent());
    final BoundableRenderable if4Line = assertInstanceOf(BoundableRenderable.class, if4.getParent());
    assertEquals(0, if4.getX());
    assertTrue(if4Line.getY() + if4.getY() >= if3Line.getY() + if3.getY() + if3.getHeight());

    assertEquals(px(200), renderable(doc, "ifWide").getWidth());
    assertEquals(px(100), renderable(doc, "wideA").getWidth());
    assertEquals(px(100), renderable(doc, "wideB").getWidth());

    assertEquals(renderable(doc, "wordRef").getWidth(), renderable(doc, "ifMinWord").getWidth());

    assertEquals(px(160), renderable(doc, "ifWrap").getWidth());
    assertEquals(px(40), renderable(doc, "ifWrap").getHeight());
    assertEquals(px(20), renderable(doc, "iw2").getY());

    assertEquals(px(120), renderable(doc, "ifMin").getWidth());
    assertEquals(px(100), renderable(doc, "ifMax").getWidth());
    assertEquals(px(80), renderable(doc, "ifBox").getWidth());
    assertEquals(renderable(doc, "ifFlex1Ref").getWidth(), renderable(doc, "ifFlex1").getWidth());
  }

  @Test
  void inlineFlexColumnShrinksToFitAndWrapsTextAtAvailableWidth() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        + "<div style='width:300px;'>"
        + "  <div id='colIf' style='display:inline-flex; flex-direction:column; align-items:stretch;'>"
        + "    <div id='colWide' style='width:120px; height:20px;'></div>"
        + "    <div id='colStretch' style='height:20px;'><div style='width:40px; height:10px;'></div></div>"
        + "    <div id='colEnd' style='align-self:flex-end; width:40px; height:20px;'></div>"
        + "    <div id='colPct' style='width:50%; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Wrapping text inside column inline-flex constrained by 120px parent width vs 400px unconstrained
        + "<div style='width:400px;'>"
        + "  <div id='colTextUnconstrained' style='display:inline-flex; flex-direction:column;'>"
        + "    <div>Alpha Beta Gamma Delta</div>"
        + "  </div>"
        + "</div>"
        + "<div style='width:120px;'>"
        + "  <div id='colTextConstrained' style='display:inline-flex; flex-direction:column;'>"
        + "    <div>Alpha Beta Gamma Delta</div>"
        + "  </div>"
        + "</div>"
        // max-width clamping on column inline-flex wraps text
        + "<div style='width:400px;'>"
        + "  <div id='colTextMaxW' style='display:inline-flex; flex-direction:column; max-width:80px;'>"
        + "    <div>Alpha Beta Gamma Delta</div>"
        + "  </div>"
        + "</div>"
        // Wrapped column inline-flex sums column cross widths
        + "<div style='width:400px;'>"
        + "  <div id='colWrap' style='display:inline-flex; flex-direction:column; flex-wrap:wrap; height:60px;'>"
        + "    <div style='width:60px; height:40px;'></div>"
        + "    <div style='width:80px; height:40px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>", 600, 800);

    final BaseElementRenderable colIf = renderable(doc, "colIf");
    assertEquals(px(120), colIf.getWidth());
    assertEquals(px(80), colIf.getHeight());
    assertEquals(px(120), renderable(doc, "colStretch").getWidth());
    assertEquals(px(80), renderable(doc, "colEnd").getX());
    assertEquals(px(60), renderable(doc, "colPct").getWidth());

    final BaseElementRenderable unconstrained = renderable(doc, "colTextUnconstrained");
    final BaseElementRenderable constrained = renderable(doc, "colTextConstrained");
    assertTrue(unconstrained.getWidth() > px(120));
    assertEquals(px(120), constrained.getWidth());
    assertTrue(constrained.getHeight() > unconstrained.getHeight());

    final BaseElementRenderable maxW = renderable(doc, "colTextMaxW");
    assertEquals(px(80), maxW.getWidth());
    assertTrue(maxW.getHeight() > unconstrained.getHeight());

    final BaseElementRenderable colWrap = renderable(doc, "colWrap");
    assertEquals(px(140), colWrap.getWidth());
    assertEquals(px(60), colWrap.getHeight());
  }

  @Test
  void floatedAbsPosTableAndNestedAutoSizedFlexContainers() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        // Floated flex & inline-flex shrink-to-fit (narrow, wide clamped to 160, margin:0 auto ignored)
        + "<div style='width:160px; overflow:hidden;'>"
        + "  <div id='flNarrow' style='float:left; display:flex; margin:0 auto;'>"
        + "    <div style='width:60px; height:20px;'></div>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "  </div>"
        + "  <div id='flWide' style='float:left; display:inline-flex; clear:left;'>"
        + "    <div id='flWideA' style='width:120px; height:20px;'></div>"
        + "    <div id='flWideB' style='width:120px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Abspos flex shrink-to-fit & clamped to positioned CB (200px)
        + "<div style='position:relative; width:200px; height:80px;'>"
        + "  <div id='absNarrow' style='position:absolute; top:0; left:0; display:flex;'>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "  </div>"
        + "  <div id='absWide' style='position:absolute; top:20px; left:0; display:flex;'>"
        + "    <div style='width:160px; height:20px;'></div>"
        + "    <div style='width:160px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Flex inside unconstrained <td>, constrained width 160px <table>, and min-content overflowed <table>
        + "<table cellpadding='0' cellspacing='0' border='0'><tr><td id='tdAuto'>"
        + "  <div id='flexInAutoTd' style='display:flex;'>"
        + "    <div style='width:60px; height:20px;'></div>"
        + "    <div style='width:60px; height:20px;'></div>"
        + "  </div>"
        + "</td></tr></table>"
        + "<table cellpadding='0' cellspacing='0' border='0' style='width:160px;'><tr><td>"
        + "  <div id='flexInTightTd' style='display:flex;'>"
        + "    <div id='tdTightA' style='flex:0 1 auto; width:120px; height:20px;'></div>"
        + "    <div id='tdTightB' style='flex:0 1 auto; width:120px; height:20px;'></div>"
        + "  </div>"
        + "</td></tr></table>"
        + "<table id='tblMinFloor' cellpadding='0' cellspacing='0' border='0' style='width:60px;'><tr><td id='tdMinFloor'>"
        + "  <div id='flexMinFloor' style='display:flex;'>"
        + "    <div><div style='width:80px; height:20px;'></div></div>"
        + "    <div><div style='width:40px; height:20px;'></div></div>"
        + "  </div>"
        + "</td></tr></table>"
        // Auto-sized row RFlex inside non-stretched column RFlex + float:left RBlock wrapping block display:flex
        + "<div style='display:flex; flex-direction:column; align-items:flex-start; width:160px;'>"
        + "  <div id='nestedAutoNarrow' style='display:flex;'>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "    <div style='width:40px; height:20px;'></div>"
        + "  </div>"
        + "  <div id='nestedAutoWide' style='display:flex;'>"
        + "    <div id='nawA' style='width:120px; height:20px;'></div>"
        + "    <div id='nawB' style='width:120px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div id='flWrapper' style='float:left;'>"
        + "    <div id='flexInFlWrapper' style='display:flex;'>"
        + "      <div style='width:60px; height:20px;'></div>"
        + "      <div style='width:60px; height:20px;'></div>"
        + "    </div>"
        + "  </div>"
        + "</div>"
        + "</body></html>", 600, 1000);

    assertEquals(px(100), renderable(doc, "flNarrow").getWidth());
    assertEquals(0, renderable(doc, "flNarrow").getX());
    assertEquals(px(160), renderable(doc, "flWide").getWidth());
    assertEquals(px(80), renderable(doc, "flWideA").getWidth());
    assertEquals(px(80), renderable(doc, "flWideB").getWidth());

    assertEquals(px(80), renderable(doc, "absNarrow").getWidth());
    assertEquals(px(200), renderable(doc, "absWide").getWidth());

    assertEquals(px(120), renderable(doc, "flexInAutoTd").getWidth());
    assertEquals(px(120), renderable(doc, "tdAuto").getWidth());

    assertEquals(px(160), renderable(doc, "flexInTightTd").getWidth());
    assertEquals(px(80), renderable(doc, "tdTightA").getWidth());
    assertEquals(px(80), renderable(doc, "tdTightB").getWidth());

    // 60px table containing two shrinkable items with auto min-width 80 + 40 = 120 must expand to 120
    assertEquals(px(120), renderable(doc, "flexMinFloor").getWidth());
    assertTrue(renderable(doc, "tdMinFloor").getWidth() >= px(120));

    assertEquals(px(80), renderable(doc, "nestedAutoNarrow").getWidth());
    assertEquals(px(160), renderable(doc, "nestedAutoWide").getWidth());
    assertEquals(px(80), renderable(doc, "nawA").getWidth());

    assertEquals(px(120), renderable(doc, "flWrapper").getWidth());
    assertEquals(px(120), renderable(doc, "flexInFlWrapper").getWidth());
  }

  @Test
  void baselineAlignmentAlignsTextBlocksWidgetsTablesNestedFlexAndFallbacks() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<html><body style='margin:0'>"
        // 1. Mixed font sizes, padding/border/margin, definite cross size, empty div fallback, nested block & flex
        + "<div id='row1' style='display:flex; align-items:baseline; width:600px;'>"
        + "  <div id='r1Big' style='font-size:32px;'>Big</div>"
        + "  <div id='r1Small' style='font-size:12px;'>Small</div>"
        + "  <div id='r1Padded' style='font-size:12px; padding-top:10px; border-top:4px solid black; margin-top:6px;'>Pad</div>"
        + "  <div id='r1Definite' style='font-size:12px; width:80px; height:60px; padding-top:8px;'>Def</div>"
        + "  <div id='r1Empty' style='width:20px; height:12px;'></div>"
        + "  <div id='r1NestedBlock'><p style='margin:12px 0 0 0; font-size:14px;'>NestedP</p></div>"
        + "  <div id='r1NestedFlex' style='display:flex; padding-top:8px; font-size:14px;'>"
        + "    <span>InnerFlex</span>"
        + "  </div>"
        + "</div>"
        // 2. Direct widgets (<input type='text'>, <input type='button'>) & <table> baseline alignment
        + "<div id='row2' style='display:flex; align-items:baseline; width:600px;'>"
        + "  <div id='r2Text' style='font-size:20px;'>Label</div>"
        + "  <input id='r2Input' type='text' value='abc' style='font-size:12px;'>"
        + "  <input id='r2Btn' type='button' value='Go' style='font-size:12px;'>"
        + "  <table id='r2Table' cellpadding='0' cellspacing='0' border='0'>"
        + "    <tr><td style='padding-top:10px; font-size:12px;'>Cell</td></tr>"
        + "  </table>"
        + "</div>"
        // 3. align-self: baseline overriding align-items: flex-end, multi-line wrap, and column fallback
        + "<div id='row3' style='display:flex; align-items:flex-end; flex-wrap:wrap; width:220px;'>"
        + "  <div id='r3A' style='align-self:baseline; width:100px; font-size:24px;'>A</div>"
        + "  <div id='r3B' style='align-self:baseline; width:100px; font-size:12px;'>B</div>"
        + "  <div id='r3C' style='align-self:baseline; width:100px; font-size:28px;'>C</div>"
        + "  <div id='r3D' style='align-self:baseline; width:100px; font-size:12px;'>D</div>"
        + "</div>"
        + "<div id='col1' style='display:flex; flex-direction:column; align-items:baseline; width:120px;'>"
        + "  <div id='colA' style='font-size:24px; width:40px;'>A</div>"
        + "  <div id='colB' style='font-size:12px; width:40px;'>B</div>"
        + "</div>"
        + "</body></html>", 700, 800);

    final BaseElementRenderable r1Big = renderable(doc, "r1Big");
    final BaseElementRenderable r1Small = renderable(doc, "r1Small");
    final BaseElementRenderable r1Padded = renderable(doc, "r1Padded");
    final BaseElementRenderable r1Definite = renderable(doc, "r1Definite");
    final BaseElementRenderable r1Empty = renderable(doc, "r1Empty");
    final BaseElementRenderable r1NestedBlock = renderable(doc, "r1NestedBlock");
    final BaseElementRenderable r1NestedFlex = renderable(doc, "r1NestedFlex");

    final Integer bigBl = r1Big.getFlexFirstBaselineOffset();
    final Integer smallBl = r1Small.getFlexFirstBaselineOffset();
    final Integer paddedBl = r1Padded.getFlexFirstBaselineOffset();
    final Integer defBl = r1Definite.getFlexFirstBaselineOffset();
    final Integer nestedBlockBl = r1NestedBlock.getFlexFirstBaselineOffset();
    final Integer nestedFlexBl = r1NestedFlex.getFlexFirstBaselineOffset();
    assertNotNull(bigBl);
    assertNotNull(smallBl);
    assertNotNull(paddedBl);
    assertNotNull(defBl);
    assertNotNull(nestedBlockBl);
    assertNotNull(nestedFlexBl);

    final int expectedRow1Baseline = r1Big.getY() + bigBl.intValue();
    assertEquals(expectedRow1Baseline, r1Small.getY() + smallBl.intValue());
    assertEquals(expectedRow1Baseline, r1Padded.getY() + paddedBl.intValue());
    assertEquals(expectedRow1Baseline, r1Definite.getY() + defBl.intValue());
    assertEquals(expectedRow1Baseline, r1Empty.getY() + r1Empty.getHeight());
    assertEquals(expectedRow1Baseline, r1NestedBlock.getY() + nestedBlockBl.intValue());
    assertEquals(expectedRow1Baseline, r1NestedFlex.getY() + nestedFlexBl.intValue());

    // Row 2: text, widgets, and table align baselines (or fallback bottom if widget L&F returns -1)
    final BaseElementRenderable r2Text = renderable(doc, "r2Text");
    final BaseElementRenderable r2Input = renderable(doc, "r2Input");
    final BaseElementRenderable r2Btn = renderable(doc, "r2Btn");
    final BaseElementRenderable r2Table = renderable(doc, "r2Table");
    assertNotNull(r2Text.getFlexFirstBaselineOffset());
    assertNotNull(r2Table.getFlexFirstBaselineOffset());
    final int expectedRow2Baseline = r2Text.getY() + r2Text.getFlexFirstBaselineOffset().intValue();
    assertEquals(expectedRow2Baseline, r2Table.getY() + r2Table.getFlexFirstBaselineOffset().intValue());
    final Integer inputBl = r2Input.getFlexFirstBaselineOffset();
    assertEquals(expectedRow2Baseline, r2Input.getY() + (inputBl != null ? inputBl.intValue() : r2Input.getHeight()));
    final Integer btnBl = r2Btn.getFlexFirstBaselineOffset();
    assertEquals(expectedRow2Baseline, r2Btn.getY() + (btnBl != null ? btnBl.intValue() : r2Btn.getHeight()));

    // Row 3: multi-line wrap independent baselines
    final BaseElementRenderable r3A = renderable(doc, "r3A");
    final BaseElementRenderable r3B = renderable(doc, "r3B");
    final BaseElementRenderable r3C = renderable(doc, "r3C");
    final BaseElementRenderable r3D = renderable(doc, "r3D");
    assertNotNull(r3A.getFlexFirstBaselineOffset());
    assertNotNull(r3B.getFlexFirstBaselineOffset());
    assertNotNull(r3C.getFlexFirstBaselineOffset());
    assertNotNull(r3D.getFlexFirstBaselineOffset());
    assertEquals(r3A.getY() + r3A.getFlexFirstBaselineOffset().intValue(),
        r3B.getY() + r3B.getFlexFirstBaselineOffset().intValue());
    assertEquals(r3C.getY() + r3C.getFlexFirstBaselineOffset().intValue(),
        r3D.getY() + r3D.getFlexFirstBaselineOffset().intValue());
    assertTrue(r3C.getY() > r3A.getY());

    // Column: baseline falls back to flex-start
    assertEquals(0, renderable(doc, "colA").getX());
    assertEquals(0, renderable(doc, "colB").getX());
  }
}
