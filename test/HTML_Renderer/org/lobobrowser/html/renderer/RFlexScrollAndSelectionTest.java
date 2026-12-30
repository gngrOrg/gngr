package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Adjustable;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.ScrollLogicalPosition;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.w3c.dom.Node;

class RFlexScrollAndSelectionTest {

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

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutWithRoot(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/flex-scroll.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    root.setOrigin(0, 0);
    root.updateWidgetBounds(0, 0);
    return root;
  }

  private static BaseElementRenderable renderable(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Missing element #" + id);
    return assertInstanceOf(BaseElementRenderable.class, el.getUINode());
  }

  private static RFlex flex(final HTMLDocumentImpl doc, final String id) {
    final BaseElementRenderable r = renderable(doc, id);
    if (r instanceof RInlineBlock) {
      return assertInstanceOf(RFlex.class, ((RInlineBlock) r).getRenderables(false).next());
    }
    return assertInstanceOf(RFlex.class, r);
  }

  private static BufferedImage paintRoot(final RBlock root, final int w, final int h) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setClip(0, 0, w, h);
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, w, h);
      root.paint(g);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static Point relativeOrigin(final BoundableRenderable target, final RCollection ancestor) {
    return target.getOriginRelativeTo(ancestor);
  }

  private static RenderableSpot spotInElement(final RBlock root, final HTMLDocumentImpl doc,
      final String id, final int dx, final int dy) {
    final BaseElementRenderable el = renderable(doc, id);
    final Point o = relativeOrigin(el, root);
    return root.getLowestRenderableSpot(o.x + dx, o.y + dy);
  }

  @Test
  void overflowScrollAlwaysShowsScrollbarsAndReservesThickness() throws Exception {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final RBlock root = layoutWithRoot(
        "<html><body style='margin:0'>"
        + "<div id='cb' style='display:flex; overflow:scroll; width:200px; height:120px; border:2px solid black; padding:4px;'>"
        + "  <div id='cbItem' style='flex:1; height:40px;'>A</div>"
        + "</div>"
        + "<div id='bb' style='display:flex; box-sizing:border-box; overflow:scroll; width:200px; height:120px; border:2px solid black; padding:4px;'>"
        + "  <div id='bbItem' style='flex:1; height:40px;'>B</div>"
        + "</div>"
        + "<div id='autoBox' style='display:inline-flex; overflow:scroll;'>"
        + "  <div style='width:80px; height:50px;'>C</div>"
        + "</div>"
        + "</body></html>", 400, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RFlex cb = flex(doc, "cb");
    assertTrue(cb.hasHScrollBar());
    assertTrue(cb.hasVScrollBar());
    assertTrue(cb.isScrollable());
    assertEquals(px(200) + 2 * px(2) + 2 * px(4), cb.getWidth());
    assertEquals(px(120) + 2 * px(2) + 2 * px(4), cb.getHeight());
    assertEquals(px(200) - sb, renderable(doc, "cbItem").getWidth());
    assertNotNull(cb.vScrollBar);
    assertNotNull(cb.hScrollBar);
    assertEquals(new Rectangle(px(2) + px(200) + 2 * px(4) - sb, px(2), sb, px(120) + 2 * px(4) - sb),
        cb.vScrollBar.getBounds());
    assertEquals(new Rectangle(px(2), px(2) + px(120) + 2 * px(4) - sb, px(200) + 2 * px(4) - sb, sb),
        cb.hScrollBar.getBounds());

    final RFlex bb = flex(doc, "bb");
    assertTrue(bb.hasHScrollBar());
    assertTrue(bb.hasVScrollBar());
    assertEquals(px(200), bb.getWidth());
    assertEquals(px(120), bb.getHeight());
    assertEquals(px(200) - 2 * px(2) - 2 * px(4) - sb, renderable(doc, "bbItem").getWidth());

    final RFlex autoBox = flex(doc, "autoBox");
    assertTrue(autoBox.hasHScrollBar());
    assertTrue(autoBox.hasVScrollBar());
    assertEquals(px(80) + sb, autoBox.getWidth());
    assertEquals(px(50) + sb, autoBox.getHeight());
  }

  @Test
  void overflowAutoAddsVerticalAndHorizontalScrollbarsOnlyWhenOverflowing() throws Exception {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final RBlock root = layoutWithRoot(
        "<html><body style='margin:0'>"
        // 1. Fits without overflow -> no scrollbars
        + "<div id='fit' style='display:flex; overflow:auto; width:200px; height:100px;'>"
        + "  <div style='width:80px; height:40px;'></div>"
        + "</div>"
        // 2. Column vertical overflow -> vScrollBar only, stretched item shrinks by sb
        + "<div id='vOnly' style='display:flex; flex-direction:column; overflow:auto; width:200px; height:100px;'>"
        + "  <div id='vItem1' style='height:70px; flex-shrink:0;'></div>"
        + "  <div id='vItem2' style='height:70px; flex-shrink:0;'></div>"
        + "</div>"
        // 3. Wrapped flex vertical overflow -> vScrollBar only
        + "<div id='wrapV' style='display:flex; flex-wrap:wrap; overflow:auto; width:200px; height:100px;'>"
        + "  <div id='w1' style='width:80px; height:60px; flex-shrink:0;'></div>"
        + "  <div id='w2' style='width:80px; height:60px; flex-shrink:0;'></div>"
        + "  <div id='w3' style='width:80px; height:60px; flex-shrink:0;'></div>"
        + "</div>"
        // 4. Nowrap horizontal overflow -> hScrollBar only
        + "<div id='hOnly' style='display:flex; overflow:auto; width:200px; height:100px;'>"
        + "  <div style='width:140px; height:40px; flex-shrink:0;'></div>"
        + "  <div style='width:140px; height:40px; flex-shrink:0;'></div>"
        + "</div>"
        // 5. Cross-axis cascade: horizontal overflow triggers hScrollBar, reducing available height and causing vScrollBar
        + "<div id='cascade' style='display:flex; overflow:auto; width:200px; height:100px;'>"
        + "  <div style='width:260px; height:92px; flex-shrink:0;'></div>"
        + "</div>"
        // 6. max-height triggers vertical auto scroll
        + "<div id='maxH' style='display:flex; flex-direction:column; overflow-y:auto; width:150px; max-height:80px;'>"
        + "  <div style='height:60px; flex-shrink:0;'></div>"
        + "  <div style='height:60px; flex-shrink:0;'></div>"
        + "</div>"
        + "</body></html>", 400, 900);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RFlex fit = flex(doc, "fit");
    assertFalse(fit.hasHScrollBar());
    assertFalse(fit.hasVScrollBar());
    assertFalse(fit.isScrollable());

    final RFlex vOnly = flex(doc, "vOnly");
    assertFalse(vOnly.hasHScrollBar());
    assertTrue(vOnly.hasVScrollBar());
    assertEquals(px(200) - sb, renderable(doc, "vItem1").getWidth());

    final RFlex wrapV = flex(doc, "wrapV");
    assertFalse(wrapV.hasHScrollBar());
    assertTrue(wrapV.hasVScrollBar());
    // 90 + 90 = 180 <= 200 - 16 = 184, so 2 items fit on line 1 and 1 wraps to line 2
    assertEquals(px(60), renderable(doc, "w3").getY());

    final RFlex hOnly = flex(doc, "hOnly");
    assertTrue(hOnly.hasHScrollBar());
    assertFalse(hOnly.hasVScrollBar());

    final RFlex cascade = flex(doc, "cascade");
    assertTrue(cascade.hasHScrollBar());
    assertTrue(cascade.hasVScrollBar());

    final RFlex maxH = flex(doc, "maxH");
    assertFalse(maxH.hasHScrollBar());
    assertTrue(maxH.hasVScrollBar());
    assertEquals(px(80), maxH.getHeight());
  }

  @Test
  void scrollingShiftsItemsAndAbsChildrenClampsAndPreservesAcrossRelayout() throws Exception {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final RBlock root = layoutWithRoot(
        "<html><body style='margin:0'>"
        + "<div id='scroller' style='position:relative; display:flex; flex-direction:column; overflow:auto; width:200px; height:150px;'>"
        + "  <div id='row1' style='width:280px; height:100px; flex-shrink:0;'>Row1</div>"
        + "  <div id='relItem' style='position:relative; left:10px; top:5px; width:120px; height:100px; flex-shrink:0;'>"
        + "    <div id='nestedRel' style='position:relative; left:6px; top:4px; width:40px; height:20px;'>NR</div>"
        + "  </div>"
        + "  <div id='row3' style='width:120px; height:200px; flex-shrink:0;'>Row3</div>"
        + "  <div id='absBadge' style='position:absolute; left:12px; top:20px; width:30px; height:20px;'>Abs</div>"
        + "</div>"
        + "</body></html>", 400, 400);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RFlex scroller = flex(doc, "scroller");
    final BaseElementRenderable row1 = renderable(doc, "row1");
    final BaseElementRenderable relItem = renderable(doc, "relItem");
    final BaseElementRenderable nestedRel = renderable(doc, "nestedRel");
    final BaseElementRenderable absBadge = renderable(doc, "absBadge");

    assertTrue(scroller.hasHScrollBar());
    assertTrue(scroller.hasVScrollBar());
    assertEquals(0, scroller.getScrollX());
    assertEquals(0, scroller.getScrollY());
    assertEquals(0, row1.getY());
    assertEquals(px(100), relItem.getY());
    assertEquals(px(100) + px(5), relItem.getVisualY());
    assertEquals(px(20), absBadge.getY());

    // Scroll vertically via API
    assertTrue(scroller.scrollVerticalTo(-80));
    assertEquals(-80, scroller.getScrollY());
    assertEquals(-80, row1.getY());
    assertEquals(px(100) - 80, relItem.getY());
    // relative item must NOT be double-shifted
    assertEquals(px(100) + px(5) - 80, relItem.getVisualY());
    assertEquals(px(4), nestedRel.getVisualY());
    assertEquals(px(20) - 80, absBadge.getY());
    assertEquals(80, scroller.vScrollBar.getValue());

    // Scroll horizontally via JScrollBar adjustment event
    scroller.hScrollBar.setValue(40);
    assertEquals(-40, scroller.getScrollX());
    assertEquals(-40, row1.getX());
    assertEquals(px(12) - 40, absBadge.getX());

    // Clamp at bottom & right
    final int vpH = px(150) - sb;
    final int vpW = px(200) - sb;
    final int expectedMinY = vpH - px(400);
    final int expectedMinX = vpW - px(280);
    scroller.scrollVerticalTo(-9999);
    scroller.scrollHorizontalTo(-9999);
    assertEquals(expectedMinY, scroller.getScrollY());
    assertEquals(expectedMinX, scroller.getScrollX());

    // Scroll back via scrollBy / scrollByUnits / scrollTo
    scroller.scrollTo(new Rectangle(0, 0, 10, 10), false, false);
    assertEquals(0, scroller.getScrollX());
    assertEquals(0, scroller.getScrollY());

    // yIfNeeded skips when already visible, scrolls when outside
    scroller.scrollTo(new Rectangle(0, 20, 40, 20), true, true);
    assertEquals(0, scroller.getScrollY());
    scroller.scrollTo(new Rectangle(0, 250, 40, 30), true, true);
    assertEquals(Math.max(expectedMinY, -250), scroller.getScrollY());

    // Logical alignment positions
    scroller.scrollTo(new Rectangle(0, 150, 40, 40), ScrollLogicalPosition.START, ScrollLogicalPosition.START);
    assertEquals(-150, scroller.getScrollY());
    scroller.scrollTo(new Rectangle(0, 150, 40, 40), ScrollLogicalPosition.END, ScrollLogicalPosition.NEAREST);
    assertEquals(-(150 + 40 - vpH), scroller.getScrollY());
    scroller.scrollTo(new Rectangle(0, 150, 40, 40), ScrollLogicalPosition.CENTER, ScrollLogicalPosition.NEAREST);
    assertEquals(-(150 + (40 - vpH) / 2), scroller.getScrollY());

    // scrollByUnits moves vertically
    final int beforeUnits = scroller.getScrollY();
    assertTrue(scroller.scrollByUnits(Adjustable.VERTICAL, 1));
    assertTrue(scroller.getScrollY() < beforeUnits);

    // Relayout preserves & clamps existing scroll offset
    final int savedScrollY = scroller.getScrollY();
    root.layout(400, 400, true, true, null, false);
    assertEquals(savedScrollY, scroller.getScrollY());
    assertEquals(savedScrollY, row1.getY());
    assertEquals(px(100) + px(5) + savedScrollY, relItem.getVisualY());
  }

  @Test
  void scrolledOverflowClipsPaintHitTestAndLowestSpot() throws Exception {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final RBlock root = layoutWithRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
        + "<div id='scroller' style='display:flex; flex-direction:column; overflow:auto; width:120px; height:80px; background:#eeeeee;'>"
        + "  <div id='topItem' style='height:60px; flex-shrink:0; background:#ff0000;'>Top</div>"
        + "  <div id='botItem' style='height:60px; flex-shrink:0; background:#0000ff;'>Bot</div>"
        + "</div>"
        + "</body></html>", 300, 300);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RFlex scroller = flex(doc, "scroller");

    // Before scrolling: top half is red, bottom inside viewport is blue, outside [0, px(80)) is white
    final BufferedImage before = paintRoot(root, 300, 300);
    assertEquals(Color.RED.getRGB(), before.getRGB(20, 20));
    assertEquals(Color.BLUE.getRGB(), before.getRGB(20, px(60) + 5));
    assertEquals(Color.WHITE.getRGB(), before.getRGB(20, px(80) + 10));

    // Hit-test & lowestSpot on scrollbar area and outside clip return scroller itself, not botItem
    assertSame(scroller, scroller.hitTest(px(120) - sb / 2, px(40)).renderable);
    assertSame(scroller, scroller.getLowestRenderableSpot(px(120) - sb / 2, px(40)).renderable);
    assertSame(scroller, scroller.hitTest(20, px(80) + 10).renderable);
    assertSame(scroller, scroller.getLowestRenderableSpot(20, px(80) + 10).renderable);

    // Scroll down to bottom (max scroll = px(120) - px(80))
    final int maxScroll = px(120) - px(80);
    assertTrue(scroller.scrollVerticalTo(-maxScroll));
    final BufferedImage after = paintRoot(root, 300, 300);
    assertEquals(Color.RED.getRGB(), after.getRGB(20, 5));
    assertEquals(Color.BLUE.getRGB(), after.getRGB(20, px(60) - maxScroll + 5));
    assertEquals(Color.WHITE.getRGB(), after.getRGB(20, px(80) + 10));

    // Hit-test & lowestSpot at botItem's scrolled position now land inside botItem
    final int botHitY = px(60) - maxScroll + 5;
    final Node botEl = doc.getElementById("botItem");
    final ModelNode hitNode = scroller.hitTest(20, botHitY).renderable.getModelNode();
    assertTrue(hitNode == botEl || (hitNode instanceof Node && ((Node) hitNode).getParentNode() == botEl),
        "Expected hit inside #botItem, got: " + hitNode);
    final RenderableSpot botSpot = scroller.getLowestRenderableSpot(20, botHitY);
    assertNotNull(botSpot);
    assertTrue(botSpot.renderable instanceof RWord || botSpot.renderable.getModelNode() == botEl);
    // Verify scrollbar thickness reserved
    assertEquals(px(120) - sb, renderable(doc, "topItem").getWidth());
  }

  @Test
  void textSelectionAcrossFlexItemsOrderAnonymousAndPositioned() throws Exception {
    final RBlock root = layoutWithRoot(
        "<html><body style='margin:0; font-size:14px;'>"
        + "<div id='before'>Before</div>"
        + "<div id='row' style='display:flex; justify-content:space-between; width:360px;'>"
        + "  <div id='o2' style='order:2; width:90px;'>Second</div>"
        + "  <div id='o1' style='order:1; width:90px;'>First</div>"
        + "  <div id='o3' style='order:3; width:90px; position:relative; top:2px;'>Third</div>"
        + "</div>"
        + "<div id='col' style='display:flex; flex-direction:column; width:200px;'>"
        + "  <div id='c1'>Alpha</div>"
        + "  AnonMiddle"
        + "  <div id='c2'>Beta</div>"
        + "</div>"
        + "<div id='after'>After</div>"
        + "</body></html>", 400, 500);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final String br = System.getProperty("line.separator");

    // 1. Order-reordered row flex items: drag from First -> Third must produce First then Second then Third
    final RenderableSpot sFirst = spotInElement(root, doc, "o1", 2, 5);
    final RenderableSpot eThird = spotInElement(root, doc, "o3", px(60), 5);
    final StringBuffer rowBuf = new StringBuffer();
    root.extractSelectionText(rowBuf, false, sFirst, eThird);
    final String rowText = rowBuf.toString();
    assertFalse(rowText.startsWith(br), "Unexpected leading newline in: " + rowText);
    final int idxFirst = rowText.indexOf("First");
    final int idxSecond = rowText.indexOf("Second");
    final int idxThird = rowText.indexOf("Third");
    assertTrue(idxFirst >= 0 && idxSecond > idxFirst && idxThird > idxSecond,
        "Expected First < Second < Third in visual order, got: " + rowText);
    // Relative item Third must appear only once (not duplicated via PositionedRenderable)
    assertEquals(idxThird, rowText.lastIndexOf("Third"), "Duplicate Third in: " + rowText);

    // 2. Reverse drag (end before start) works identically
    final StringBuffer revBuf = new StringBuffer();
    root.extractSelectionText(revBuf, false, eThird, sFirst);
    assertEquals(rowText, revBuf.toString());

    // 3. Gap spot inside justify-content:space-between selects middle item cleanly
    final RFlex rowFlex = flex(doc, "row");
    final Point rowOrigin = relativeOrigin(rowFlex, root);
    final RenderableSpot gapStart = root.getLowestRenderableSpot(rowOrigin.x + px(100), rowOrigin.y + 5);
    final RenderableSpot gapEnd = root.getLowestRenderableSpot(rowOrigin.x + px(250), rowOrigin.y + 5);
    assertSame(rowFlex, gapStart.renderable);
    assertSame(rowFlex, gapEnd.renderable);
    final StringBuffer gapBuf = new StringBuffer();
    root.extractSelectionText(gapBuf, false, gapStart, gapEnd);
    assertTrue(gapBuf.toString().contains("Second"), "Expected Second between gap spots, got: " + gapBuf);
    assertFalse(gapBuf.toString().contains("First"));
    assertFalse(gapBuf.toString().contains("Third"));

    // 4. Column flex with anonymous text flex item and surrounding blocks
    final RenderableSpot sBefore = spotInElement(root, doc, "before", 2, 5);
    final RenderableSpot eAfter = spotInElement(root, doc, "after", px(60), 5);
    final StringBuffer allBuf = new StringBuffer();
    root.extractSelectionText(allBuf, false, sBefore, eAfter);
    final String allText = allBuf.toString();
    assertFalse(allText.startsWith(br), "Unexpected leading newline in: " + allText);
    assertFalse(allText.contains(br + br + br), "Unexpected triple newline in: " + allText);
    assertTrue(allText.indexOf("Before") < allText.indexOf("First"));
    assertTrue(allText.indexOf("Third") < allText.indexOf("Alpha"));
    assertTrue(allText.indexOf("Alpha") < allText.indexOf("AnonMiddle"));
    assertTrue(allText.indexOf("AnonMiddle") < allText.indexOf("Beta"));
    assertTrue(allText.indexOf("Beta") < allText.indexOf("After"));

    // 5. paintSelection paints highlight for relative item without XOR double-paint cancellation
    final BufferedImage selImg = paintRoot(root, 400, 500);
    final Graphics2D g = selImg.createGraphics();
    try {
      root.paintSelection(g, false, sFirst, eThird);
    } finally {
      g.dispose();
    }
    final Point o3Origin = relativeOrigin(renderable(doc, "o3"), root);
    final int o3Bg = selImg.getRGB(o3Origin.x + 3, o3Origin.y + 5);
    assertFalse(o3Bg == Color.WHITE.getRGB(), "Expected XOR selection highlight on relative item #o3");
  }

  @Test
  void textSelectionInsideScrolledFlexContainerClipsPaintAndUsesScrolledSpots() throws Exception {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final RBlock root = layoutWithRoot(
        "<html><body style='margin:0; overflow:hidden; background:#ffffff; font-size:14px;'>"
        + "<div id='scroller' style='display:flex; flex-direction:column; overflow:auto; width:160px; height:60px; margin:50px; background:#ffffff;'>"
        + "  <div id='item1' style='height:40px; flex-shrink:0;'>FirstLine</div>"
        + "  <div id='item2' style='height:40px; flex-shrink:0;'>SecondLine</div>"
        + "  <div id='item3' style='height:40px; flex-shrink:0;'>ThirdLine</div>"
        + "</div>"
        + "</body></html>", 300, 300);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RFlex scroller = flex(doc, "scroller");
    assertTrue(scroller.hasVScrollBar());

    // Scroll down by full item1 height so item1 is above the scrollport and item2 starts at scrollport top
    final int scrollAmount = px(40);
    assertTrue(scroller.scrollVerticalTo(-scrollAmount));

    final Point scOrigin = relativeOrigin(scroller, root);
    final int vpLeft = scOrigin.x + px(50);
    final int vpTop = scOrigin.y + px(50);
    final RenderableSpot start = root.getLowestRenderableSpot(vpLeft + 2, vpTop + 5);
    final RenderableSpot end = root.getLowestRenderableSpot(vpLeft + px(160) - sb - 4, vpTop + px(25));
    final StringBuffer buf = new StringBuffer();
    root.extractSelectionText(buf, false, start, end);
    final String text = buf.toString();
    assertTrue(text.contains("SecondLine"), "Expected SecondLine in scrolled selection, got: " + text);
    assertFalse(text.contains("FirstLine"), "Did not expect scrolled-above FirstLine in: " + text);

    // Selecting from item1 (scrolled above viewport) to item3 (below viewport) must clip selection paint to scroller viewport
    final RenderableSpot sAll = renderable(doc, "item1").getLowestRenderableSpot(2, 5);
    final RenderableSpot eAll = renderable(doc, "item3").getLowestRenderableSpot(px(80), 10);
    final BufferedImage beforeSel = paintRoot(root, 300, 300);
    final BufferedImage img = paintRoot(root, 300, 300);
    final Graphics2D g = img.createGraphics();
    try {
      root.paintSelection(g, false, sAll, eAll);
    } finally {
      g.dispose();
    }
    // Outside scrollport vertically (over scrolled-above item1 text line & below scroller) must remain white
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(50) + 4, px(50) - px(40) + 6));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(50) + 4, px(50) + px(60) + 5));
    // Over scrollbar column must not be highlighted by paintSelection
    final int sbX = px(50) + px(160) - sb + 4;
    final int sbY = px(50) + 6;
    assertEquals(beforeSel.getRGB(sbX, sbY), img.getRGB(sbX, sbY));
    // Inside scrollport over SecondLine glyphs must have XOR selection paint
    assertFalse(img.getRGB(px(50) + 4, px(50) + 6) == Color.WHITE.getRGB());
  }
}
