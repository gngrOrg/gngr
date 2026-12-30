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
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;

class ClippingStackingAndOverflowTest {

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
        new InputSourceImpl(new StringReader(html), "http://example.test/clip-stack.html"));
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

  private static int countOccurrencesInRenderables(final RBlockViewport vp, final BoundableRenderable target) {
    int count = 0;
    final Iterator<? extends Renderable> it = vp.getRenderables(false);
    if (it != null) {
      while (it.hasNext()) {
        final Renderable r = it.next();
        if (r instanceof PositionedRenderable) {
          final BoundableRenderable inner = ((PositionedRenderable) r).renderable;
          final Renderable unwrapped = (inner instanceof TranslatedRenderable)
              ? ((TranslatedRenderable) inner).getChild()
              : inner;
          if (unwrapped == target) {
            count++;
          }
        }
      }
    }
    return count;
  }

  @Test
  void overflowHiddenClipsNonImgAbsoluteAndIntermediateClippedPositionedChildren() throws Exception {
    final RBlock root = layoutRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
        // 1. Direct overflow:hidden; position:relative container clips non-IMG abs div in paint and hitTest
        + "<div id='clipCb' style='position:relative; overflow:hidden; width:80px; height:50px;'>"
        + "  <div id='absDiv' style='position:absolute; left:50px; top:10px; width:70px; height:80px; background:#ff0000;'></div>"
        + "</div>"
        // 2. Intermediate overflow:hidden clips bubbled relative AND stacking-delegated z-index:10 abs div
        + "<div id='midClip' style='overflow:hidden; width:80px; height:50px;'>"
        + "  <div id='autoCb' style='position:relative; z-index:auto; width:150px; height:100px;'>"
        + "    <div id='relBubbled' style='position:relative; left:50px; top:10px; width:60px; height:20px; background:#00ff00;'></div>"
        + "    <div id='absDelegated' style='position:absolute; z-index:10; left:50px; top:30px; width:60px; height:50px; background:#0000ff;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>", 300, 300);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final BufferedImage img = paintRoot(root, 300, 300);

    // Part 1: Direct absDiv clipped to 80x50
    assertEquals(Color.RED.getRGB(), img.getRGB(px(60), px(20)));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(90), px(20)));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(60), px(60)));
    assertEquals(doc.getElementById("absDiv"), root.hitTest(px(60), px(20)).renderable.getModelNode());
    assertNotEquals(doc.getElementById("absDiv"), root.hitTest(px(90), px(20)).renderable.getModelNode());
    assertNotEquals(doc.getElementById("absDiv"), root.hitTest(px(60), px(60)).renderable.getModelNode());

    // Part 2: Intermediate overflow:hidden starting at y=50, height=50 (y in [50, 100), x in [0, 80))
    final int midY = px(50);
    assertEquals(Color.GREEN.getRGB(), img.getRGB(px(60), midY + px(15)));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(90), midY + px(15)));
    assertEquals(doc.getElementById("relBubbled"), root.hitTest(px(60), midY + px(15)).renderable.getModelNode());
    assertNotEquals(doc.getElementById("relBubbled"), root.hitTest(px(90), midY + px(15)).renderable.getModelNode());

    assertEquals(Color.BLUE.getRGB(), img.getRGB(px(60), midY + px(35)));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(90), midY + px(35)));
    assertEquals(Color.WHITE.getRGB(), img.getRGB(px(60), midY + px(60)));
    assertEquals(doc.getElementById("absDelegated"), root.hitTest(px(60), midY + px(35)).renderable.getModelNode());
    assertNotEquals(doc.getElementById("absDelegated"), root.hitTest(px(90), midY + px(35)).renderable.getModelNode());
    assertNotEquals(doc.getElementById("absDelegated"), root.hitTest(px(60), midY + px(60)).renderable.getModelNode());
  }

  @Test
  void rblockScrollbarsAccountForDelayedChildrenWithoutExpandingAutoSizeOrFixedScroll() throws Exception {
    final RBlock root = layoutRoot(
        "<html><body style='margin:0'>"
        // 1. overflow:auto; position:relative block with overflowing abs child triggers scrollbars
        + "<div id='scroller' style='position:relative; overflow:auto; width:100px; height:80px;'>"
        + "  <div style='width:20px; height:20px;'></div>"
        + "  <div id='absOverflow' style='position:absolute; left:150px; top:140px; width:50px; height:40px;'></div>"
        + "</div>"
        // 2. position:fixed inside overflow:auto block does NOT trigger scrollbars
        + "<div id='fixedOnly' style='overflow:auto; width:100px; height:60px;'>"
        + "  <div style='width:20px; height:20px;'></div>"
        + "  <div style='position:fixed; left:500px; top:500px; width:40px; height:40px;'></div>"
        + "</div>"
        // 3. Auto-sized relative CB does NOT expand width/height from overflowing abs child,
        // and parent visualWidth does not double-count margin/border insets.
        + "<div id='wrapOuter' style='width:300px;'>"
        + "  <div id='autoCb' style='position:relative; width:80px; margin:10px; border:5px solid black;'>"
        + "    <div style='width:80px; height:20px;'></div>"
        + "    <div style='position:absolute; left:120px; top:0; width:30px; height:90px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>", 400, 400);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock scroller = assertInstanceOf(RBlock.class, renderable(doc, "scroller"));
    assertTrue(scroller.hasHScrollBar(), "Overflowing abs child should enable horizontal scrollbar");
    assertTrue(scroller.hasVScrollBar(), "Overflowing abs child should enable vertical scrollbar");
    assertEquals(px(150) + px(50), scroller.hScrollBar.getMaximum());
    assertEquals(px(140) + px(40), scroller.vScrollBar.getMaximum());

    final RBlock fixedOnly = assertInstanceOf(RBlock.class, renderable(doc, "fixedOnly"));
    assertFalse(fixedOnly.hasHScrollBar(), "Fixed child must not trigger horizontal scrollbar");
    assertFalse(fixedOnly.hasVScrollBar(), "Fixed child must not trigger vertical scrollbar");

    final RBlock autoCb = assertInstanceOf(RBlock.class, renderable(doc, "autoCb"));
    assertEquals(px(80) + 2 * (px(10) + px(5)), autoCb.getWidth());
    // Vertical margins collapse through borderless/paddingless wrapOuter per CSS 2.1 §8.3.1.
    assertEquals(px(20) + 2 * px(5), autoCb.getHeight());

    final RBlock wrapOuter = assertInstanceOf(RBlock.class, renderable(doc, "wrapOuter"));
    // autoCb visual bounds in wrapOuter: border+margin left(15) + abs right(150+15=165) without double-adding insets
    final int expectedMinVisual = autoCb.getX() + Math.max(autoCb.getWidth(), px(15) + px(150));
    assertTrue(wrapOuter.getRBlockViewport().getVisualWidth() <= expectedMinVisual + 1,
        "getVisualWidth() should not double-count margin/border insets on RenderableContainer, got "
            + wrapOuter.getRBlockViewport().getVisualWidth() + " vs expected <= " + expectedMinVisual);
  }

  @Test
  void stackingContextIsolationComparatorOverflowAndAppendixEFloatOrder() throws Exception {
    final RBlock root = layoutRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
        // A. z-index:auto does NOT trap child z-index:10 above sibling z-index:5
        + "<div id='aAuto' style='position:relative; z-index:auto; width:100px; height:40px;'>"
        + "  <div id='aChildTop' style='position:absolute; z-index:10; left:10px; top:5px; width:40px; height:30px; background:#00ff00;'></div>"
        + "  <div id='aChildNeg' style='position:absolute; z-index:-1; left:60px; top:5px; width:30px; height:30px; background:#00ffff;'></div>"
        + "</div>"
        + "<div id='aSibling' style='position:relative; z-index:5; top:-35px; left:10px; width:40px; height:30px; background:#ff0000;'></div>"
        // B. z-index:0 DOES create stacking context: traps child z-index:10 behind sibling z-index:5,
        // and keeps z-index:-1 above its own background
        + "<div id='bCtx' style='position:relative; z-index:0; left:120px; width:80px; height:40px; background:#aaaaaa;'>"
        + "  <div id='bChildTrapped' style='position:absolute; z-index:10; left:5px; top:5px; width:40px; height:30px; background:#00ff00;'></div>"
        + "  <div id='bChildNeg' style='position:absolute; z-index:-1; left:50px; top:5px; width:25px; height:25px; background:#ffff00;'></div>"
        + "</div>"
        + "<div id='bSibling' style='position:relative; z-index:5; left:125px; top:-35px; width:40px; height:30px; background:#ff0000;'></div>"
        // C. Appendix E order: non-positioned float < inline text/box < z-index:0 positioned box
        + "<div id='appE' style='position:relative; z-index:0; top:20px; width:180px; height:60px;'>"
        + "  <div id='floatBox' style='float:left; width:80px; height:40px; background:#ff0000;'></div>"
        + "  <span id='inlineText' style='margin-left:-70px; background:#00ff00;'>TEXT</span>"
        + "  <div id='z0Pos' style='position:absolute; z-index:0; left:25px; top:0; width:20px; height:40px; background:#0000ff;'></div>"
        + "</div>"
        + "</body></html>", 300, 300);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final BufferedImage img = paintRoot(root, 300, 300);

    // A: aChildTop (z=10 inside auto) beats aSibling (z=5) -> green at (20, 15)
    assertEquals(Color.GREEN.getRGB(), img.getRGB(px(20), px(15)));
    assertEquals(doc.getElementById("aChildTop"), root.hitTest(px(20), px(15)).renderable.getModelNode());
    // aChildNeg (z=-1 inside auto) paints behind body background/whitespace? Body bg is hoisted to canvas, so visible at (70, 15)
    assertEquals(Color.CYAN.getRGB(), img.getRGB(px(70), px(15)));

    // B: bCtx starts after aAuto (40px) + aSibling (30px). Let's read actual bCtx origin!
    final BaseElementRenderable bCtx = renderable(doc, "bCtx");
    final Point bOrigin = bCtx.getOriginRelativeTo(root);
    // bChildTrapped (z=10 inside z=0) loses to bSibling (z=5) -> red at (bOrigin.x + 15, bOrigin.y + 15)
    assertEquals(Color.RED.getRGB(), img.getRGB(bOrigin.x + px(15), bOrigin.y + px(15)));
    assertEquals(doc.getElementById("bSibling"), root.hitTest(bOrigin.x + px(15), bOrigin.y + px(15)).renderable.getModelNode());
    // bChildNeg (z=-1 inside z=0 bCtx) still paints ON TOP of bCtx's own gray background (#aaaaaa) -> yellow
    assertEquals(Color.YELLOW.getRGB(), img.getRGB(bOrigin.x + px(55), bOrigin.y + px(15)));

    // C: Appendix E order inside appE
    final BaseElementRenderable appE = renderable(doc, "appE");
    final Point eOrigin = appE.getOriginRelativeTo(root);
    final BaseElementRenderable floatBox = renderable(doc, "floatBox");
    final BaseElementRenderable z0Pos = renderable(doc, "z0Pos");
    assertFalse(root.hitTest(eOrigin.x + px(5), eOrigin.y + px(10)).renderable.getModelNode() == null);
    // z0Pos (blue) covers both floatBox (red) and inlineText at left=25..45
    assertEquals(Color.BLUE.getRGB(), img.getRGB(eOrigin.x + px(30), eOrigin.y + px(10)));
    assertEquals(doc.getElementById("z0Pos"), root.hitTest(eOrigin.x + px(30), eOrigin.y + px(10)).renderable.getModelNode());
    // floatBox is visible where inlineText doesn't cover it (right side of floatBox: x=60, y=20)
    assertEquals(Color.RED.getRGB(), img.getRGB(eOrigin.x + px(60), eOrigin.y + px(25)));
    assertEquals(doc.getElementById("floatBox"), root.hitTest(eOrigin.x + px(60), eOrigin.y + px(25)).renderable.getModelNode());
    // Verify paint order in getRenderables(false): floatBox comes BEFORE inline RLine, and z0Pos comes AFTER inline RLine
    final RBlock appEBlock = assertInstanceOf(RBlock.class, appE);
    int floatIdx = -1;
    int lineIdx = -1;
    int z0Idx = -1;
    int idx = 0;
    for (final Iterator<? extends Renderable> it = appEBlock.getRBlockViewport().getRenderables(false); it.hasNext(); idx++) {
      final Renderable r = it.next();
      if (r instanceof PositionedRenderable) {
        final BoundableRenderable br = ((PositionedRenderable) r).renderable;
        if (br == floatBox) {
          floatIdx = idx;
        } else if (br == z0Pos) {
          z0Idx = idx;
        }
      } else if (r instanceof RLine) {
        lineIdx = idx;
      }
    }
    assertTrue(floatIdx >= 0 && lineIdx > floatIdx && z0Idx > lineIdx,
        "Expected floatIdx < lineIdx < z0Idx, got " + floatIdx + ", " + lineIdx + ", " + z0Idx);

    // D: ZIndexComparator does not overflow on extreme integer values
    final RBlockViewport vp = appEBlock.getRBlockViewport();
    final RBlock minZ = new RBlock((NodeImpl) doc.getElementById("floatBox"), 0,
        new FakeUserAgentContext(), null, STUB_FRAME_CONTEXT, appEBlock);
    final RBlock maxZ = new RBlock((NodeImpl) doc.getElementById("z0Pos"), 0,
        new FakeUserAgentContext(), null, STUB_FRAME_CONTEXT, appEBlock);
    minZ.zIndex = Integer.MIN_VALUE;
    maxZ.zIndex = Integer.MAX_VALUE;
    final PositionedRenderable prMin = new PositionedRenderable(minZ, false, 0, false, false, false);
    final PositionedRenderable prMax = new PositionedRenderable(maxZ, false, 1, false, false, false);
    final ZIndexComparator cmp = new ZIndexComparator();
    assertTrue(cmp.compare(prMin, prMax) < 0);
    assertTrue(cmp.compare(prMax, prMin) > 0);
    assertNotNull(vp);
  }

  @Test
  void widgetBoundsAndTextSelectionWorkInsideFixedOffsetAndDelegatedPositionedContainers() throws Exception {
    final RBlock root = layoutRoot(
        "<html><body style='margin:0'>"
        + "<div style='height:140px;'>spacer</div>"
        + "<input id='fixedInput' type='text' value='f' style='position:fixed; left:30px; top:20px; width:60px; height:20px;'>"
        + "<input id='rootAbsInput' type='text' value='a' style='position:absolute; left:110px; top:120px; width:60px; height:20px;'>"
        + "<div style='position:relative; z-index:auto; left:15px; top:10px; width:150px; height:40px;'>"
        + "  <input id='relInput' type='text' value='r' style='width:50px; height:20px;'>"
        + "  <input id='delegAbsInput' type='text' value='d' style='position:absolute; left:70px; top:5px; width:50px; height:20px;'>"
        + "</div>"
        + "<div id='absTextWrap' style='position:relative; z-index:auto; width:200px; height:160px;'>"
        + "  <div id='absText' style='position:absolute; left:10px; top:10px; width:100px; height:30px;'>Hello</div>"
        + "</div>"
        + "<div id='fixedText' style='position:fixed; left:10px; top:120px; width:100px; height:30px;'>World</div>"
        + "</body></html>", 300, 200);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock htmlBlock = assertInstanceOf(RBlock.class,
        ((HTMLElementImpl) doc.getDocumentElement()).getUINode());
    assertTrue(htmlBlock.hasVScrollBar());

    final RUIControl fixedInput = assertInstanceOf(RUIControl.class, renderable(doc, "fixedInput"));
    final RUIControl rootAbsInput = assertInstanceOf(RUIControl.class, renderable(doc, "rootAbsInput"));
    final RUIControl relInput = assertInstanceOf(RUIControl.class, renderable(doc, "relInput"));
    final RUIControl delegAbsInput = assertInstanceOf(RUIControl.class, renderable(doc, "delegAbsInput"));

    final Point fixedBefore = fixedInput.widget.getComponent().getLocation();
    final Point rootAbsBefore = rootAbsInput.widget.getComponent().getLocation();
    final Point relBefore = relInput.widget.getComponent().getLocation();
    final Point delegAbsBefore = delegAbsInput.widget.getComponent().getLocation();

    assertEquals(px(30), fixedBefore.x);
    assertEquals(px(20), fixedBefore.y);
    assertEquals(px(110), rootAbsBefore.x);
    assertEquals(px(120), rootAbsBefore.y);
    assertEquals(px(15) + px(70), delegAbsBefore.x);

    // Scroll <html> down by 40px
    htmlBlock.scrollBy(Adjustable.VERTICAL, 40);
    final int dy = htmlBlock.getRBlockViewport().scrollY;
    assertEquals(-40, dy);

    final Point fixedAfter = fixedInput.widget.getComponent().getLocation();
    final Point rootAbsAfter = rootAbsInput.widget.getComponent().getLocation();
    final Point relAfter = relInput.widget.getComponent().getLocation();
    final Point delegAbsAfter = delegAbsInput.widget.getComponent().getLocation();

    assertEquals(fixedBefore.y, fixedAfter.y, "Fixed widget stays pinned when document scrolls");
    assertEquals(rootAbsBefore.y + dy, rootAbsAfter.y, "Root abs widget shifts on scroll");
    assertEquals(relBefore.y + dy, relAfter.y, "Bubbled relative widget shifts on scroll");
    assertEquals(delegAbsBefore.y + dy, delegAbsAfter.y, "Stacking-delegated abs widget shifts on scroll");

    // Verify paintSelection paints highlights inside both stacking-delegated absText and fixedText
    final BufferedImage noSel = paintRoot(root, 300, 200);
    final RenderableSpot startSpot = root.getLowestRenderableSpot(0, 0);
    final RenderableSpot endSpot = root.getLowestRenderableSpot(290, 190);
    root.setSelectionStart(startSpot);
    root.setSelectionEnd(endSpot);
    final BufferedImage withSel = paintRoot(root, 300, 200);

    final BaseElementRenderable absText = renderable(doc, "absText");
    final Point absPt = absText.getOriginRelativeTo(root);
    int absDiffs = 0;
    for (int y = Math.max(0, absPt.y); y < Math.min(200, absPt.y + absText.getHeight()); y++) {
      for (int x = Math.max(0, absPt.x); x < Math.min(300, absPt.x + absText.getWidth()); x++) {
        if (noSel.getRGB(x, y) != withSel.getRGB(x, y)) {
          absDiffs++;
        }
      }
    }
    assertTrue(absDiffs > 0, "Expected selection highlight pixels inside stacking-delegated absText");

    final BaseElementRenderable fixedText = renderable(doc, "fixedText");
    final int fxX = fixedText.getVisualX();
    final int fxY = fixedText.getVisualY();
    int fixedDiffs = 0;
    for (int y = fxY; y < Math.min(200, fxY + fixedText.getHeight()); y++) {
      for (int x = fxX; x < Math.min(300, fxX + fixedText.getWidth()); x++) {
        if (noSel.getRGB(x, y) != withSel.getRGB(x, y)) {
          fixedDiffs++;
        }
      }
    }
    assertTrue(fixedDiffs > 0, "Expected selection highlight pixels inside fixedText");
  }

  @Test
  void multiPassTableFlexAndBlockLayoutsDoNotDuplicateDelayedPairsInAncestor() throws Exception {
    final RBlock root = layoutRoot(
        "<html><body style='margin:0'>"
        + "<div id='anc' style='position:relative; z-index:0; width:300px;'>"
        // 1. Auto-table column probing + final layout
        + "  <table><tr><td>"
        + "    <div id='tblAbs' style='position:absolute; left:1px; top:1px; width:10px; height:10px;'></div>"
        + "    <div id='tblRel' style='position:relative; width:40px; height:10px;'></div>"
        + "  </td></tr></table>"
        // 2. Flex overflow:auto multi-pass + column shrink probing
        + "  <div style='display:flex; overflow:auto; width:120px; height:40px;'>"
        + "    <div id='flexAbs' style='position:absolute; left:2px; top:2px; width:180px; height:10px;'></div>"
        + "    <div id='flexRel' style='position:relative; width:30px; height:10px;'></div>"
        + "  </div>"
        // 3. Float shrink-to-fit (overrideNoWrap pass) + overflow:auto SizeExceededException retry
        + "  <div style='float:left; overflow:auto; height:20px;'>"
        + "    <div style='height:100px;'>tall</div>"
        + "    <div id='blkAbs' style='position:absolute; left:3px; top:3px; width:10px; height:10px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>", 400, 400);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock anc = assertInstanceOf(RBlock.class, renderable(doc, "anc"));
    final RBlockViewport vp = anc.getRBlockViewport();

    final BaseElementRenderable tblAbs = renderable(doc, "tblAbs");
    final BaseElementRenderable tblRel = renderable(doc, "tblRel");
    final BaseElementRenderable flexAbs = renderable(doc, "flexAbs");
    final BaseElementRenderable flexRel = renderable(doc, "flexRel");
    final BaseElementRenderable blkAbs = renderable(doc, "blkAbs");

    assertEquals(1, countOccurrencesInRenderables(vp, tblAbs));
    assertEquals(1, countOccurrencesInRenderables(vp, tblRel));
    assertEquals(1, countOccurrencesInRenderables(vp, flexAbs));
    assertEquals(1, countOccurrencesInRenderables(vp, flexRel));
    assertEquals(1, countOccurrencesInRenderables(vp, blkAbs));

    // Also verify no duplicate UI components exist anywhere across positionedRenderables
    final Map<BoundableRenderable, Integer> counts = new IdentityHashMap<>();
    for (final Iterator<? extends Renderable> it = vp.getRenderables(false); it.hasNext();) {
      final Renderable r = it.next();
      if (r instanceof PositionedRenderable) {
        final BoundableRenderable br = ((PositionedRenderable) r).renderable;
        counts.merge(br, 1, Integer::sum);
      }
    }
    for (final Integer c : counts.values()) {
      assertEquals(1, c.intValue());
    }
  }

  @Test
  public void negativeMarginAndEmptyRelativePositionedDoNotTriggerHorizontalScrollbars() throws Exception {
    final RBlock negMarginRoot = layoutRoot(
        "<html style='overflow:auto;'><body style='margin:0;'>"
            + "<ul id='ul' style='margin:0 0 0 -20px; padding:0;'><li>TEST</li></ul>"
            + "</body></html>",
        200, 200);
    final BaseElementRenderable ul = renderable((HTMLDocumentImpl) negMarginRoot.getModelNode(), "ul");
    assertFalse(negMarginRoot.hasHScrollBar,
        "Negative left margin on child block must not trigger horizontal scrollbar");
    assertTrue(ul.getVisualWidth() <= 200,
        "Child block visual width must account for negative left margin offset, got " + ul.getVisualWidth());
    assertTrue(negMarginRoot.getVisualWidth() <= 200,
        "Root visual width must not exceed viewport width due to negative left margin, got "
            + negMarginRoot.getVisualWidth());

    final RBlock emptyRelRoot = layoutRoot(
        "<html style='overflow:auto;'><body style='margin:0;'>"
            + "<div style='position:relative; left:250px;'></div>"
            + "</body></html>",
        200, 200);
    assertFalse(emptyRelRoot.hasHScrollBar,
        "Zero-height empty relative block offset past viewport must not trigger horizontal scrollbar");
    assertTrue(emptyRelRoot.getVisualWidth() <= 200,
        "Root visual width must ignore empty positioned block, got " + emptyRelRoot.getVisualWidth());
  }

  @Test
  void deferredFixedAndAbsoluteInsideStackingContextDoNotEscapeRootAndRespectStacking() throws Exception {
    // Case 1: position:fixed (z-index:auto) inside position:relative; z-index:1
    // containing relative, absolute, and positioned-inline descendants.
    // Place fixBox below scAnc's hit-test box while keeping it a DOM child of scAnc.
    final RBlock fixedRoot = layoutRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
            + "<div id='scAnc' style='position:relative; z-index:1; width:200px; height:80px;'>"
            + "  <div id='fixBox' style='position:fixed; left:10px; top:100px; width:120px; height:80px; background:#aaaaaa;'>"
            + "    <div id='fixRel' style='position:relative; z-index:10; left:5px; top:5px; width:40px; height:30px; background:#00ff00;'></div>"
            + "    <div id='fixAbs' style='position:absolute; z-index:5; left:60px; top:5px; width:40px; height:30px; background:#0000ff;'></div>"
            + "    <span id='fixInline' style='position:relative; left:5px; top:10px; background:#00ffff;'>hi</span>"
            + "  </div>"
            + "</div>"
            + "<div id='fixSibling' style='position:fixed; z-index:2; left:15px; top:105px; width:40px; height:30px; background:#ff0000;'></div>"
            + "</body></html>", 300, 300);

    final HTMLDocumentImpl fixedDoc = (HTMLDocumentImpl) fixedRoot.getModelNode();
    final BaseElementRenderable fixBox = renderable(fixedDoc, "fixBox");
    final BaseElementRenderable fixAbs = renderable(fixedDoc, "fixAbs");
    assertTrue(fixBox.createsStackingContext(), "position:fixed must create a stacking context even with z-index:auto");
    final BufferedImage fixedImg = paintRoot(fixedRoot, 300, 300);
    // fixRel (z=10 inside fixBox z=auto) is isolated behind fixSibling (z=2) -> red at (25, 115)
    assertEquals(Color.RED.getRGB(), fixedImg.getRGB(px(25), px(115)));
    assertEquals(fixedDoc.getElementById("fixSibling"), fixedRoot.hitTest(px(25), px(115)).renderable.getModelNode());
    // fixAbs (z=5 inside fixBox) paints blue and hit-tests at (10+60+10, 100+5+10) = (80, 115)
    assertEquals(Color.BLUE.getRGB(), fixedImg.getRGB(px(80), px(115)));
    assertEquals(fixedDoc.getElementById("fixAbs"), fixedRoot.hitTest(px(80), px(115)).renderable.getModelNode());
    assertEquals(px(10) + px(60), fixAbs.getOriginRelativeTo(fixedRoot).x);
    assertEquals(px(100) + px(5), fixAbs.getOriginRelativeTo(fixedRoot).y);
    assertNotNull(fixedDoc.getElementById("fixInline"));

    // Case 2: position:sticky (z-index:auto) creates a stacking context for both block and inline boxes.
    final RBlock stickyRoot = layoutRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
            + "<div id='stickyBlock' style='position:sticky; width:100px; height:40px; background:#aaaaaa;'>"
            + "  <div id='stickyBlockChild' style='position:relative; z-index:10; left:10px; top:5px; width:40px; height:30px; background:#00ff00;'></div>"
            + "</div>"
            + "<div id='stickyBlockSibling' style='position:relative; z-index:5; left:10px; top:-35px; width:40px; height:30px; background:#ff0000;'></div>"
            + "<div id='inlineWrap' style='position:relative; width:120px; height:40px;'>"
            + "  <span id='stickyInline' style='position:sticky;'>"
            + "    <span id='stickyInlineChild' style='position:absolute; z-index:10; left:0; top:0; width:40px; height:30px; background:#00ff00;'></span>x"
            + "  </span>"
            + "  <div id='stickyInlineSibling' style='position:absolute; z-index:5; left:0; top:0; width:40px; height:30px; background:#ff0000;'></div>"
            + "</div>"
            + "</body></html>", 300, 300);

    final HTMLDocumentImpl stickyDoc = (HTMLDocumentImpl) stickyRoot.getModelNode();
    final BaseElementRenderable stickyBlock = renderable(stickyDoc, "stickyBlock");
    assertTrue(stickyBlock.createsStackingContext(), "position:sticky block must create a stacking context");
    final BufferedImage stickyImg = paintRoot(stickyRoot, 300, 300);
    // Block sticky isolates z-index:10 child behind z-index:5 sibling -> red
    assertEquals(Color.RED.getRGB(), stickyImg.getRGB(px(20), px(15)));
    assertEquals(stickyDoc.getElementById("stickyBlockSibling"),
        stickyRoot.hitTest(px(20), px(15)).renderable.getModelNode());
    // Inline sticky (RPositionedInline) isolates z-index:10 child behind z-index:5 sibling -> red
    final BaseElementRenderable inlineWrap = renderable(stickyDoc, "inlineWrap");
    final Point wrapOrigin = inlineWrap.getOriginRelativeTo(stickyRoot);
    assertEquals(Color.RED.getRGB(), stickyImg.getRGB(wrapOrigin.x + px(15), wrapOrigin.y + px(10)));
    assertEquals(stickyDoc.getElementById("stickyInlineSibling"),
        stickyRoot.hitTest(wrapOrigin.x + px(15), wrapOrigin.y + px(10)).renderable.getModelNode());

    // Case 3: position:absolute (z-index:auto) inside a position:static; z-index:1 flex item
    // containing relative and absolute descendants.
    final RBlock flexRoot = layoutRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
            + "<div style='display:flex; width:240px; height:60px;'>"
            + "  <div id='flexItem' style='z-index:1; width:120px; height:40px;'>"
            + "    <div id='flexAbs' style='position:absolute; left:20px; top:80px; width:120px; height:80px; background:#aaaaaa;'>"
            + "      <div id='flexAbsRel' style='position:relative; z-index:10; left:5px; top:5px; width:35px; height:30px; background:#00ff00;'></div>"
            + "      <div id='flexAbsChild' style='position:absolute; z-index:5; left:60px; top:5px; width:35px; height:30px; background:#0000ff;'></div>"
            + "    </div>"
            + "  </div>"
            + "</div>"
            + "</body></html>", 300, 300);

    final HTMLDocumentImpl flexDoc = (HTMLDocumentImpl) flexRoot.getModelNode();
    final BaseElementRenderable flexItem = renderable(flexDoc, "flexItem");
    final BaseElementRenderable flexAbsRel = renderable(flexDoc, "flexAbsRel");
    final BaseElementRenderable flexAbsChild = renderable(flexDoc, "flexAbsChild");
    final Collection<DelayedPair> flexItemPairs = flexItem.getDelayedPairs();
    if (flexItemPairs != null) {
      for (final DelayedPair pair : flexItemPairs) {
        assertTrue(pair.child != flexAbsRel && pair.child != flexAbsChild && pair.containingBlock != flexItem,
            "Intermediate static flex item must not retain stale delayed pairs from deferred absolute child: " + pair);
      }
    }
    final BufferedImage flexImg = paintRoot(flexRoot, 300, 300);
    assertEquals(Color.GREEN.getRGB(), flexImg.getRGB(px(35), px(95)));
    assertEquals(flexDoc.getElementById("flexAbsRel"), flexRoot.hitTest(px(35), px(95)).renderable.getModelNode());
    assertEquals(Color.BLUE.getRGB(), flexImg.getRGB(px(90), px(95)));
    assertEquals(flexDoc.getElementById("flexAbsChild"), flexRoot.hitTest(px(90), px(95)).renderable.getModelNode());

    // Case 4: Nested deferred layout across a stacking-context static flex item.
    final RBlock nestedRoot = layoutRoot(
        "<html><body style='margin:0; background:#ffffff;'>"
            + "<div id='outerRel' style='position:relative; width:260px; height:200px;'>"
            + "  <div style='display:flex; width:240px; height:60px;'>"
            + "    <div id='outerFlexItem' style='z-index:1; width:120px; height:40px;'>"
            + "      <div id='outerAbs' style='position:absolute; left:10px; top:80px; width:160px; height:100px; background:#aaaaaa;'>"
            + "        <div id='outerAbsRel' style='position:relative; z-index:10; left:10px; top:10px; width:40px; height:30px; background:#00ff00;'></div>"
            + "        <div id='outerAbsFixed' style='position:fixed; left:180px; top:90px; width:40px; height:30px; background:#ff00ff;'></div>"
            + "      </div>"
            + "    </div>"
            + "  </div>"
            + "</div>"
            + "</body></html>", 300, 300);

    final HTMLDocumentImpl nestedDoc = (HTMLDocumentImpl) nestedRoot.getModelNode();
    final BaseElementRenderable outerFlexItem = renderable(nestedDoc, "outerFlexItem");
    final BaseElementRenderable outerAbsRel = renderable(nestedDoc, "outerAbsRel");
    final BaseElementRenderable outerAbsFixed = renderable(nestedDoc, "outerAbsFixed");
    final Collection<DelayedPair> outerFlexItemPairs = outerFlexItem.getDelayedPairs();
    if (outerFlexItemPairs != null) {
      for (final DelayedPair pair : outerFlexItemPairs) {
        assertTrue(pair.child != outerAbsRel && pair.child != outerAbsFixed && pair.containingBlock != outerFlexItem,
            "Intermediate static flex item in nested deferred layout must not retain stale delayed pairs: " + pair);
      }
    }
    final BufferedImage nestedImg = paintRoot(nestedRoot, 300, 300);
    assertEquals(Color.GREEN.getRGB(), nestedImg.getRGB(px(30), px(100)));
    assertEquals(nestedDoc.getElementById("outerAbsRel"), nestedRoot.hitTest(px(30), px(100)).renderable.getModelNode());
    assertEquals(Color.MAGENTA.getRGB(), nestedImg.getRGB(px(195), px(105)));
    assertEquals(nestedDoc.getElementById("outerAbsFixed"),
        nestedRoot.hitTest(px(195), px(105)).renderable.getModelNode());
  }
}
