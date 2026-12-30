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
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.Collection;
import java.util.Iterator;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;

class PositionedFloatLayoutTest {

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

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutRoot(final String html, final int viewportW, final int viewportH) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/pos-float.html"));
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

  private static Point originInRoot(final BaseElementRenderable el, final RBlock root) {
    return el.getOriginRelativeTo(root);
  }

  private static int countDelegatedEntries(final RBlockViewport vp, final BoundableRenderable target) {
    int count = 0;
    final Iterator<? extends Renderable> it = vp.getRenderables(false);
    if (it != null) {
      while (it.hasNext()) {
        final Renderable r = it.next();
        if (r instanceof PositionedRenderable) {
          final PositionedRenderable pr = (PositionedRenderable) r;
          if (pr.isDelegated() && (pr.renderable == target)) {
            count++;
          }
        }
      }
    }
    return count;
  }

  @Test
  void relativeFloatOffsetsInPxAndPercentWithoutMovingLayoutSlot() throws Exception {
    final RBlock root = layoutRoot("""
        <html><body style='margin:0; background:#ffffff;'>
        <div id='bfc1' style='overflow:hidden; width:200px; height:120px;'>
          <div id='fPx' style='float:left; position:relative; left:20px; top:30px; width:40px; height:40px; background:#ff0000;'></div>
          <div id='afterPx' style='overflow:hidden; width:50px; height:20px; background:#0000ff;'></div>
        </div>
        <div id='bfc2' style='overflow:hidden; width:200px; height:120px;'>
          <div id='fRb' style='float:right; position:relative; right:10%; bottom:-25%; width:40px; height:40px; background:#00ff00;'></div>
        </div>
        <div id='bfcAuto' style='overflow:hidden; width:200px;'>
          <div id='fTall' style='float:left; position:relative; top:50px; width:40px; height:40px; background:#ff00ff;'></div>
        </div>
        </body></html>""", 400, 500);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final BufferedImage img = paintRoot(root, 400, 500);

    // 1. px offset: visual position shifted by (+20, +30), layout box stays at (0, 0).
    final BaseElementRenderable fPx = renderable(doc, "fPx");
    final BaseElementRenderable afterPx = renderable(doc, "afterPx");
    assertTrue(fPx.isDelegated(), "relative float should be delegated");
    assertEquals(0, fPx.getX());
    assertEquals(0, fPx.getY());
    assertEquals(px(20), fPx.getVisualX());
    assertEquals(px(30), fPx.getVisualY());
    assertEquals(px(40), afterPx.getX(), "sibling BFC wraps around un-offset float box");
    assertEquals(0, afterPx.getY());

    // Original layout slot of fPx should remain white; offset slot should be red and hit-test to fPx.
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(10), px(10)));
    assertNotEquals(doc.getElementById("fPx"), root.hitTest(px(10), px(10)).renderable.getModelNode());
    assertEquals(Color.RED.getRGB(), img.getRGB(px(30), px(40)));
    assertEquals(doc.getElementById("fPx"), root.hitTest(px(30), px(40)).renderable.getModelNode());
    assertEquals(Color.BLUE.getRGB(), img.getRGB(px(60), px(10)));
    assertEquals(doc.getElementById("afterPx"), root.hitTest(px(60), px(10)).renderable.getModelNode());

    // getRenderables(point) and getRenderable(x, y) must skip delegated float slot.
    final RBlock bfc1 = assertInstanceOf(RBlock.class, renderable(doc, "bfc1"));
    final RBlockViewport vp1 = bfc1.getRBlockViewport();
    assertNull(vp1.getRenderable(px(10), px(10)), "getRenderable must skip delegated float");
    final Iterator<? extends Renderable> atOldSlot = vp1.getRenderables(px(10), px(10));
    assertTrue((atOldSlot == null) || !atOldSlot.hasNext(), "getRenderables(x,y) must skip delegated float");

    // 2. % offsets via right/bottom resolve against containing block (200x120 -> dx=-20, dy=+30).
    final BaseElementRenderable fRb = renderable(doc, "fRb");
    final int expectedDx = -(px(200) * 10 / 100);
    final int expectedDy = (px(120) * 25 / 100);
    assertEquals(px(200) - px(40), fRb.getX());
    assertEquals(0, fRb.getY());
    assertEquals(px(200) - px(40) + expectedDx, fRb.getVisualX());
    assertEquals(expectedDy, fRb.getVisualY());
    final Point bfc2Origin = originInRoot(renderable(doc, "bfc2"), root);
    assertEquals(Color.WHITE.getRGB(), img.getRGB(bfc2Origin.x + px(190), bfc2Origin.y + px(10)));
    assertEquals(Color.GREEN.getRGB(), img.getRGB(
        bfc2Origin.x + fRb.getVisualX() + px(15),
        bfc2Origin.y + fRb.getVisualY() + px(15)));
    assertEquals(doc.getElementById("fRb"), root.hitTest(
        bfc2Origin.x + fRb.getVisualX() + px(15),
        bfc2Origin.y + fRb.getVisualY() + px(15)).renderable.getModelNode());

    // 3. Auto-height BFC wraps un-offset float height (40px), not offset bottom (90px).
    final RBlock bfcAuto = assertInstanceOf(RBlock.class, renderable(doc, "bfcAuto"));
    assertEquals(px(40), bfcAuto.getHeight());
  }

  @Test
  void exportedRelativeFloatHasNoDoubleTranslationAndResolvesPercentAgainstDeclaringBlock() throws Exception {
    final RBlock root = layoutRoot("""
        <html><body style='margin:0; background:#ffffff;'>
        <div id='outerBfc' style='overflow:hidden; width:300px;'>
          <div style='height:20px;'></div>
          <div id='innerStatic' style='margin-left:30px; width:100px;'>
            <div id='innerRel' style='margin-left:10px; position:relative; width:100px;'>
              <div id='expFloat' style='float:left; position:relative; left:50%; top:15px; width:40px; height:50px; background:#ff0000;'></div>
            </div>
          </div>
          <div id='outerSibling' style='overflow:hidden; width:60px; height:20px; background:#0000ff;'></div>
        </div>
        </body></html>""", 400, 400);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock outerBfc = assertInstanceOf(RBlock.class, renderable(doc, "outerBfc"));
    final RBlock innerStatic = assertInstanceOf(RBlock.class, renderable(doc, "innerStatic"));
    final RBlock innerRel = assertInstanceOf(RBlock.class, renderable(doc, "innerRel"));
    final BaseElementRenderable expFloat = renderable(doc, "expFloat");
    final BaseElementRenderable outerSibling = renderable(doc, "outerSibling");

    // Non-BFC inner blocks must NOT expand vertically for their float child.
    assertEquals(0, innerRel.getHeight(), "non-BFC relative inner block height must stay 0");
    assertEquals(0, innerStatic.getHeight(), "non-BFC static inner block height must stay 0");
    // Enclosing BFC expands for exported float: 20 + 50 = 70.
    assertEquals(px(20) + px(50), outerBfc.getHeight(), "outer BFC must expand for exported relative float");

    // Float stays attached to innerRel's viewport as delegated entry (no double-translation).
    assertEquals(innerRel.getRBlockViewport(), expFloat.getOriginalParent());
    assertEquals(innerRel.getRBlockViewport(), expFloat.getParent());
    assertEquals(1, countDelegatedEntries(innerRel.getRBlockViewport(), expFloat));
    assertEquals(0, expFloat.getX());
    assertEquals(0, expFloat.getY());
    // % left resolves against declaring block innerRel (100px -> 50px), NOT outerBfc (300px -> 150px).
    assertEquals(px(50), expFloat.getVisualX());
    assertEquals(px(15), expFloat.getVisualY());

    // Painted position in root: innerStatic(30,20) + innerRel(10,0) + expFloat(50,15) = (90, 35).
    final BufferedImage img = paintRoot(root, 400, 400);
    final int expectedX = px(30) + px(10) + px(50);
    final int expectedY = px(20) + px(15);
    assertEquals(Color.RED.getRGB(), img.getRGB(expectedX + px(10), expectedY + px(10)));
    assertEquals(doc.getElementById("expFloat"),
        root.hitTest(expectedX + px(10), expectedY + px(10)).renderable.getModelNode());
    // Un-offset slot (40, 20) and double-translated slot (130, 55) must remain white.
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(40) + px(10), px(20) + px(10)));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(expectedX + px(40) + px(10), expectedY + px(20) + px(10)));

    // Outer sibling wraps beside the un-offset exported float (30 + 10 + 40 in constituent 72-DPI px).
    assertEquals(px(30) + px(10) + px(40), outerSibling.getX());
    assertEquals(px(20), outerSibling.getY());
  }

  @Test
  void relativeFloatStackingOrderAndClipping() throws Exception {
    // A. z-index:auto relative float paints BELOW its own relative and absolute children (moved with it)
    // B. z-index:10 relative float inside non-SC overflow:hidden BFC beats sibling z-index:5, stays clipped
    // C. z-index:-1 relative float paints behind non-SC ancestor background; z-index:auto beats inline text
    final RBlock root = layoutRoot("""
        <html><body style='margin:0; background:#ffffff;'>
        <div id='secA' style='overflow:hidden; width:200px; height:80px;'>
          <div id='autoFloat' style='float:left; position:relative; left:20px; top:10px; width:60px; height:50px; background:#ff0000;'>
            <div id='relChild' style='position:relative; width:25px; height:25px; background:#00ff00;'></div>
            <div id='absChild' style='position:absolute; left:30px; top:10px; width:25px; height:25px; background:#0000ff;'></div>
          </div>
        </div>
        <div id='clipBfc' style='overflow:hidden; width:80px; height:50px;'>
          <div id='highFloat' style='float:left; position:relative; z-index:10; left:30px; width:80px; height:40px; background:#00ff00;'></div>
        </div>
        <div id='sibZ5' style='position:relative; z-index:5; top:-50px; left:30px; width:40px; height:40px; background:#ff0000;'></div>
        <div id='secC' style='background:#888888; width:200px; height:50px;'>
          <div id='negFloat' style='float:left; position:relative; z-index:-1; left:10px; width:40px; height:40px; background:#ff00ff;'></div>
        </div>
        <div id='secD' style='width:200px; height:50px;'>
          <div id='overFloat' style='float:left; position:relative; left:10px; width:40px; height:30px; background:#00ffff;'></div>
          <span id='inlineBg' style='margin-left:-35px; background:#ff0000;'>TEXT</span>
        </div>
        </body></html>""", 300, 400);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final BufferedImage img = paintRoot(root, 300, 400);

    // A: relChild (green) and absChild (blue) paint on top of autoFloat (red) at offset (+20, +10)
    assertEquals(Color.GREEN.getRGB(), img.getRGB(px(20) + px(10), px(10) + px(10)));
    assertEquals(doc.getElementById("relChild"), root.hitTest(px(20) + px(10), px(10) + px(10)).renderable.getModelNode());
    assertEquals(Color.BLUE.getRGB(), img.getRGB(px(20) + px(40), px(10) + px(20)));
    assertEquals(doc.getElementById("absChild"), root.hitTest(px(20) + px(40), px(10) + px(20)).renderable.getModelNode());
    assertEquals(Color.RED.getRGB(), img.getRGB(px(20) + px(10), px(10) + px(40)));
    assertEquals(doc.getElementById("autoFloat"), root.hitTest(px(20) + px(10), px(10) + px(40)).renderable.getModelNode());

    // B: highFloat (z=10) beats sibZ5 (z=5) inside [30, 80), clipped past x=80
    final Point clipOrigin = originInRoot(renderable(doc, "clipBfc"), root);
    assertEquals(Color.GREEN.getRGB(), img.getRGB(clipOrigin.x + px(45), clipOrigin.y + px(20)));
    assertEquals(doc.getElementById("highFloat"),
        root.hitTest(clipOrigin.x + px(45), clipOrigin.y + px(20)).renderable.getModelNode());
    assertEquals(Color.WHITE.getRGB(), img.getRGB(clipOrigin.x + px(95), clipOrigin.y + px(20)));
    assertNotEquals(doc.getElementById("highFloat"),
        root.hitTest(clipOrigin.x + px(95), clipOrigin.y + px(20)).renderable.getModelNode());

    // C: negFloat (z=-1) paints behind secC gray background (#888888)
    final Point cOrigin = originInRoot(renderable(doc, "secC"), root);
    assertEquals(new Color(0x88, 0x88, 0x88).getRGB(), img.getRGB(cOrigin.x + px(25), cOrigin.y + px(20)));

    // D: z-index:auto relative float (cyan) paints ABOVE inline text/background (red) per Appendix E
    final Point dOrigin = originInRoot(renderable(doc, "secD"), root);
    assertEquals(Color.CYAN.getRGB(), img.getRGB(dOrigin.x + px(20), dOrigin.y + px(10)));
    assertEquals(doc.getElementById("overFloat"),
        root.hitTest(dOrigin.x + px(20), dOrigin.y + px(10)).renderable.getModelNode());
  }

  @Test
  void pendingFloatDeferredToLineDoneAndFloatInsidePositionedInline() throws Exception {
    // 1. Pending relative float preceded by inline text (deferred to lineDone)
    // 2. Relative float inside a stacking-context RPositionedInline (z-index:1) beaten by sibling z-index:5
    final RBlock root = layoutRoot("""
        <html><body style='margin:0; background:#ffffff;'>
        <div id='lineWrap' style='width:200px; overflow:hidden;'>
          <span>Hello</span>
          <div id='pendingRelFloat' style='float:left; position:relative; left:25px; top:10px; width:40px; height:30px; background:#ff0000;'></div>
        </div>
        <div id='inlineHost' style='position:relative; z-index:0; width:200px; height:80px;'>
          <span id='pi' style='position:relative; z-index:1;'>
            <div id='piFloat' style='float:left; position:relative; z-index:10; left:10px; width:40px; height:40px; background:#00ff00;'></div>
          </span>
          <div id='piSib' style='position:absolute; z-index:5; left:10px; top:0; width:40px; height:40px; background:#0000ff;'></div>
        </div>
        </body></html>""", 300, 300);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final BufferedImage img = paintRoot(root, 300, 300);

    // 1. Pending float offset properly from its lineDone slot
    final BaseElementRenderable pendingFloat = renderable(doc, "pendingRelFloat");
    assertTrue(pendingFloat.isDelegated());
    assertEquals(px(25), pendingFloat.getVisualX());
    assertEquals(pendingFloat.getY() + px(10), pendingFloat.getVisualY());
    final int pxX = pendingFloat.getVisualX() + px(10);
    final int pxY = pendingFloat.getVisualY() + px(10);
    assertEquals(Color.RED.getRGB(), img.getRGB(pxX, pxY));
    assertEquals(doc.getElementById("pendingRelFloat"), root.hitTest(pxX, pxY).renderable.getModelNode());

    // 2. Relative float inside stacking-context RPositionedInline (z=1) is trapped behind sibling z=5 (blue)
    final Point hostOrigin = originInRoot(renderable(doc, "inlineHost"), root);
    assertEquals(Color.BLUE.getRGB(), img.getRGB(hostOrigin.x + px(25), hostOrigin.y + px(20)));
    assertEquals(doc.getElementById("piSib"),
        root.hitTest(hostOrigin.x + px(25), hostOrigin.y + px(20)).renderable.getModelNode());
  }

  @Test
  void scrollbarRetryDynamicRelayoutAndStickyFloat() throws Exception {
    // 1. Relative float overflowing overflow:auto triggers scrollbars
    final RBlock scrollRoot = layoutRoot("""
        <html><body style='margin:0;'>
        <div id='scroller' style='position:relative; z-index:0; overflow:auto; width:100px; height:80px;'>
          <div id='ovFloat' style='float:left; position:relative; left:120px; top:110px; width:40px; height:30px; background:#ff0000;'></div>
        </div>
        </body></html>""", 300, 300);
    final HTMLDocumentImpl scrollDoc = (HTMLDocumentImpl) scrollRoot.getModelNode();
    final RBlock scroller = assertInstanceOf(RBlock.class, renderable(scrollDoc, "scroller"));
    assertTrue(scroller.hasHScrollBar(), "Overflowing relative float should enable horizontal scrollbar");
    assertTrue(scroller.hasVScrollBar(), "Overflowing relative float should enable vertical scrollbar");

    // 2. Dynamic relayout switching position:relative -> position:static clears stale delegator
    final HTMLElementImpl ovFloatEl = (HTMLElementImpl) scrollDoc.getElementById("ovFloat");
    assertTrue(renderable(scrollDoc, "ovFloat").isDelegated());
    ovFloatEl.getStyle().setPosition("static");
    scrollRoot.invalidateLayoutDeep();
    scrollRoot.layout(300, 300, true, true, null, false);
    final BaseElementRenderable staticFloat = renderable(scrollDoc, "ovFloat");
    assertFalse(staticFloat.isDelegated(), "switching relative->static must clear stale delegator");
    assertEquals(0, staticFloat.getVisualX());
    assertEquals(0, staticFloat.getVisualY());

    // 3. position:sticky + float clamps on scroll
    final RBlock stickyRoot = layoutRoot("""
        <html><body style='margin:0;'>
        <div id='stickyScroller' style='overflow:auto; width:200px; height:100px;'>
          <div id='cb' style='width:180px; height:220px;'>
            <div style='height:50px;'></div>
            <div id='stickyFloat' style='float:left; position:sticky; top:10px; width:50px; height:30px; background:#00ff00;'></div>
          </div>
          <div style='height:300px;'></div>
        </div>
        </body></html>""", 300, 300);
    final HTMLDocumentImpl stickyDoc = (HTMLDocumentImpl) stickyRoot.getModelNode();
    final RBlock stickyScroller = assertInstanceOf(RBlock.class, renderable(stickyDoc, "stickyScroller"));
    final BaseElementRenderable stickyFloat = renderable(stickyDoc, "stickyFloat");
    final RBlock cb = assertInstanceOf(RBlock.class, renderable(stickyDoc, "cb"));
    assertTrue(stickyFloat.isDelegated(), "sticky float should be delegated");
    assertEquals(px(50), stickyFloat.getOriginRelativeTo(stickyScroller).y);

    stickyScroller.scrollBy(Adjustable.VERTICAL, px(80));
    assertEquals(px(10), stickyFloat.getOriginRelativeTo(stickyScroller).y,
        "sticky float should stick at top:10px while inside containing block");

    stickyScroller.scrollBy(Adjustable.VERTICAL, px(300));
    final int cbBottomInScroller = cb.getOriginRelativeTo(stickyScroller).y + cb.getHeight();
    final int floatBottomInScroller = stickyFloat.getOriginRelativeTo(stickyScroller).y + stickyFloat.getHeight();
    assertEquals(cbBottomInScroller, floatBottomInScroller,
        "sticky float should clamp to containing block bottom");
  }

  @Test
  void nonRBlockRelativeFloatsTableFlexAndInput() throws Exception {
    final RBlock root = layoutRoot("""
        <html><body style='margin:0; background:#ffffff;'>
        <div id='wrap' style='overflow:hidden; width:300px; height:200px;'>
          <table id='relTbl' cellpadding='0' cellspacing='0' border='0'
                 style='float:left; position:relative; left:10px; top:15px; width:50px; background:#ff0000;'>
            <tr><td id='relTblCell' style='width:50px; height:30px;'></td></tr>
          </table>
          <div id='relFlex' style='float:left; position:relative; left:20px; top:25px; display:flex; width:50px; height:30px; background:#00ff00;'></div>
          <input id='relInput' type='text' value='x'
                 style='float:left; position:relative; left:15px; top:35px; width:60px; height:20px;'>
        </div>
        </body></html>""", 400, 300);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final BufferedImage img = paintRoot(root, 400, 300);

    final RTable relTbl = assertInstanceOf(RTable.class, renderable(doc, "relTbl"));
    assertTrue(relTbl.isDelegated());
    assertEquals(px(10), relTbl.getVisualX());
    assertEquals(px(15), relTbl.getVisualY());
    assertEquals(Color.RED.getRGB(), img.getRGB(px(10) + px(15), px(15) + px(15)));
    assertEquals(doc.getElementById("relTblCell"), root.hitTest(px(10) + px(15), px(15) + px(15)).renderable.getModelNode());

    final RFlex relFlex = assertInstanceOf(RFlex.class, renderable(doc, "relFlex"));
    assertTrue(relFlex.isDelegated());
    assertEquals(px(50) + px(20), relFlex.getVisualX());
    assertEquals(px(25), relFlex.getVisualY());
    assertEquals(Color.GREEN.getRGB(), img.getRGB(px(70) + px(15), px(25) + px(15)));
    assertEquals(doc.getElementById("relFlex"), root.hitTest(px(70) + px(15), px(25) + px(15)).renderable.getModelNode());

    final RUIControl relInput = assertInstanceOf(RUIControl.class, renderable(doc, "relInput"));
    assertTrue(relInput.isDelegated());
    final int expectedInputX = px(50) + px(50) + px(15);
    assertEquals(expectedInputX, relInput.getVisualX());
    assertEquals(px(35), relInput.getVisualY());
    final Point compLoc = relInput.widget.getComponent().getLocation();
    assertEquals(expectedInputX, compLoc.x, "input widget x should include relative offset");
    assertEquals(px(35), compLoc.y, "input widget y should include relative offset");
  }
}
