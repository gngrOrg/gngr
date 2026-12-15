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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;

class RBlockCacheAndIntrinsicSizingTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private int width;
    private int height;
    private Collection<DelayedPair> delayedPairs;

    StubRenderableContainer(final int width, final int height) {
      this.width = width;
      this.height = height;
    }

    void setSize(final int width, final int height) {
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

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    return (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/cache-intrinsic.html"));
  }

  private static RBlock createRootBlock(final HTMLDocumentImpl doc, final StubRenderableContainer container) {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    return new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
  }

  private static RBlock layoutRoot(final String html, final int w, final int h) throws Exception {
    final HTMLDocumentImpl doc = parseHtml(html);
    final StubRenderableContainer container = new StubRenderableContainer(w, h);
    final RBlock root = createRootBlock(doc, container);
    root.layout(w, h, true, true, null, false);
    return root;
  }

  private static BaseElementRenderable renderable(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    final UINode ui = el.getUINode();
    return assertInstanceOf(BaseElementRenderable.class, ui);
  }

  private static RBlock block(final HTMLDocumentImpl doc, final String id) {
    return assertInstanceOf(RBlock.class, renderable(doc, id));
  }

  private static int countOccurrencesInRenderables(final RBlockViewport vp, final BoundableRenderable target) {
    int count = 0;
    for (final Iterator<? extends Renderable> it = vp.getRenderables(false); it.hasNext();) {
      final Renderable r = it.next();
      if (r == target) {
        count++;
      } else if (r instanceof PositionedRenderable) {
        final BoundableRenderable inner = ((PositionedRenderable) r).renderable;
        if (inner == target) {
          count++;
        } else if ((inner instanceof TranslatedRenderable)
            && (((TranslatedRenderable) inner).getChild() == target)) {
          count++;
        }
      }
    }
    return count;
  }

  @Test
  void identicalRelayoutHitsCacheOnRootAndChildren() throws Exception {
    final RBlock root = layoutRoot(
        "<html><body style='margin:0'>"
            + "<div id='a' style='width:200px; height:40px;'>alpha</div>"
            + "<div id='b'><div id='inner' style='width:80px; height:20px;'>beta</div></div>"
            + "</body></html>",
        500, 400);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock a = block(doc, "a");
    final RBlock b = block(doc, "b");
    final RBlock inner = block(doc, "inner");

    assertEquals(1, root.forceLayoutCount);
    assertEquals(1, a.forceLayoutCount);
    assertEquals(1, b.forceLayoutCount);
    assertEquals(1, inner.forceLayoutCount);

    root.layout(500, 400, true, true, null, false);
    assertEquals(1, root.forceLayoutCount, "Root RBlock should hit layout cache on identical relayout");
    assertEquals(1, a.forceLayoutCount);
    assertEquals(1, b.forceLayoutCount);
    assertEquals(1, inner.forceLayoutCount);
  }

  @Test
  void siblingMutationInvalidatesOnlyMutatedSubtreeAndAncestors() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body style='margin:0'>"
            + "<div id='s1' style='width:200px;'><div id='s1Child' style='height:20px;'>one</div></div>"
            + "<div id='s2' style='width:200px;'><div id='s2Child' style='height:20px;'>two</div></div>"
            + "</body></html>");
    final StubRenderableContainer container = new StubRenderableContainer(500, 400);
    final RBlock root = createRootBlock(doc, container);
    root.layout(500, 400, true, true, null, false);

    final RBlock s1 = block(doc, "s1");
    final RBlock s1Child = block(doc, "s1Child");
    final RBlock s2 = block(doc, "s2");
    final RBlock s2Child = block(doc, "s2Child");
    assertEquals(1, s1.forceLayoutCount);
    assertEquals(1, s2.forceLayoutCount);

    final HTMLElementImpl s1ChildEl = (HTMLElementImpl) doc.getElementById("s1Child");
    s1ChildEl.getStyle().setHeight("50px");
    s1ChildEl.informLocalInvalid();
    s1Child.invalidateLayoutUpTree();

    root.layout(500, 400, true, true, null, false);
    assertEquals(2, root.forceLayoutCount);
    assertEquals(2, s1.forceLayoutCount);
    assertEquals(2, s1Child.forceLayoutCount);
    assertEquals(px(50), s1Child.getHeight());
    assertEquals(1, s2.forceLayoutCount, "Unchanged sibling should hit RBlock layout cache");
    assertEquals(1, s2Child.forceLayoutCount, "Unchanged sibling child should hit RBlock layout cache");
  }

  @Test
  void viewportResizeHitsCacheInsideFixedSizeContainer() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body style='margin:0'>"
            + "<div id='fixedBox' style='width:200px; height:100px;'>"
            + "  <div id='inside'>hello world inside fixed box</div>"
            + "</div>"
            + "</body></html>");
    final StubRenderableContainer container = new StubRenderableContainer(600, 400);
    final RBlock root = createRootBlock(doc, container);
    root.layout(600, 400, true, true, null, false);

    final RBlock fixedBox = block(doc, "fixedBox");
    final RBlock inside = block(doc, "inside");
    assertEquals(1, fixedBox.forceLayoutCount);
    assertEquals(1, inside.forceLayoutCount);

    container.setSize(800, 400);
    root.layout(800, 400, true, true, null, false);
    assertEquals(2, root.forceLayoutCount);
    assertEquals(2, fixedBox.forceLayoutCount, "Fixed-width/height box itself receives new parent availWidth=800");
    assertEquals(1, inside.forceLayoutCount, "Child inside fixed-size box should hit layout cache");
  }

  @Test
  void marginCollapseFlagChangeInvalidatesChildCache() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body style='margin:0'>"
            + "<div id='parent' style='width:200px;'>"
            + "  <div id='child' style='margin-top:20px; height:10px;'>child</div>"
            + "</div>"
            + "</body></html>");
    final StubRenderableContainer container = new StubRenderableContainer(400, 400);
    final RBlock root = createRootBlock(doc, container);
    root.layout(400, 400, true, true, null, false);

    final RBlock child = block(doc, "child");
    assertEquals(0, child.getMarginTop(), "Initially collapsed top margin should be 0");
    assertEquals(1, child.forceLayoutCount);

    final HTMLElementImpl parentEl = (HTMLElementImpl) doc.getElementById("parent");
    final HTMLElementImpl childEl = (HTMLElementImpl) doc.getElementById("child");
    final HTMLElementImpl newFirst = (HTMLElementImpl) doc.createElement("div");
    newFirst.getStyle().setHeight("10px");
    parentEl.insertBefore(newFirst, childEl);

    root.layout(400, 400, true, true, null, false);
    assertEquals(2, child.forceLayoutCount, "collapseTopMargin flip must miss cache");
    assertEquals(px(20), child.getMarginTop(), "Child top margin must no longer be collapsed");
  }

  @Test
  void delayedPairsAndExportableFloatsPreservedAcrossCacheHits() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body style='margin:0'>"
            + "<div id='anc' style='position:relative; width:300px;'>"
            + "  <div id='cachedChild' style='width:200px;'>"
            + "    <div id='absChild' style='position:absolute; left:10px; top:12px; width:20px; height:15px;'></div>"
            + "    <div id='expFloat' style='float:left; width:40px; height:50px;'></div>"
            + "  </div>"
            + "  <div id='sibling' style='height:10px;'>sib</div>"
            + "</div>"
            + "</body></html>");
    final StubRenderableContainer container = new StubRenderableContainer(400, 400);
    final RBlock root = createRootBlock(doc, container);
    root.layout(400, 400, true, true, null, false);

    final RBlock anc = block(doc, "anc");
    final RBlock cachedChild = block(doc, "cachedChild");
    final RBlock absChild = block(doc, "absChild");
    final RBlock expFloat = block(doc, "expFloat");
    assertEquals(1, countOccurrencesInRenderables(anc.getRBlockViewport(), absChild));
    assertEquals(1, countOccurrencesInRenderables(anc.getRBlockViewport(), expFloat));

    // Mutate sibling and re-layout anc so cachedChild hits its cache while anc rebuilds.
    final HTMLElementImpl sibEl = (HTMLElementImpl) doc.getElementById("sibling");
    sibEl.getStyle().setHeight("30px");
    sibEl.informLocalInvalid();
    block(doc, "sibling").invalidateLayoutUpTree();

    root.layout(400, 400, true, true, null, false);
    assertEquals(1, cachedChild.forceLayoutCount, "cachedChild should hit layout cache");
    assertEquals(1, countOccurrencesInRenderables(anc.getRBlockViewport(), absChild),
        "Escaping DelayedPair must still appear exactly once in ancestor");
    assertEquals(1, countOccurrencesInRenderables(anc.getRBlockViewport(), expFloat),
        "ExportableFloat must still appear exactly once in ancestor without duplicate or drop");
    assertEquals(px(10), absChild.getX());
    assertEquals(px(12), absChild.getY());
  }

  @Test
  void allInvalidatedInvalidatesAllCachedBlocks() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><body style='margin:0'>"
            + "<div id='box' style='width:200px; height:40px;'>text</div>"
            + "</body></html>");
    final StubRenderableContainer container = new StubRenderableContainer(400, 400);
    final RBlock root = createRootBlock(doc, container);
    root.layout(400, 400, true, true, null, false);

    final RBlock box = block(doc, "box");
    assertEquals(1, root.forceLayoutCount);
    assertEquals(1, box.forceLayoutCount);

    doc.allInvalidated(true);
    root.layout(400, 400, true, true, null, false);
    assertEquals(2, root.forceLayoutCount);
    assertEquals(2, box.forceLayoutCount);
  }

  @Test
  void rootApplyStyleUsesDocumentElementForBackgroundAndMinimalDocs() throws Exception {
    final RBlock htmlBgRoot = layoutRoot(
        "<html style='background-color:#ff0000;'><body style='background-color:#00ff00;'>hi</body></html>",
        300, 200);
    assertEquals(Color.RED, htmlBgRoot.getPaintedBackgroundColor());

    final RBlock bodyBgRoot = layoutRoot(
        "<html><body style='background-color:#0000ff;'>hi</body></html>",
        300, 200);
    assertEquals(Color.BLUE, bodyBgRoot.getPaintedBackgroundColor());

    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final HTMLDocumentImpl emptyDoc = new HTMLDocumentImpl(uac);
    final RBlock emptyRoot = createRootBlock(emptyDoc, new StubRenderableContainer(200, 100));
    emptyRoot.layout(200, 100, true, true, null, false);
    assertNull(emptyRoot.getPaintedBackgroundColor());
  }

  @Test
  void intrinsicShrinkToFitAccuracyAcrossInlineFloatFlexTableAndWidgets() throws Exception {
    // 1. Float shrink-to-fit with two words: avail > maxContent, minContent < avail < maxContent, avail < minContent
    final HTMLDocumentImpl refDoc = parseHtml(
        "<html><body style='margin:0'>"
            + "<div id='w1' style='float:left;'>SuperLongWord</div>"
            + "<div id='w2' style='float:left;'>SuperLongWord AnotherWord</div>"
            + "</body></html>");
    final RBlock refRoot = createRootBlock(refDoc, new StubRenderableContainer(1000, 400));
    refRoot.layout(1000, 400, true, true, null, false);
    final BaseElementRenderable refPhrase = renderable(refDoc, "w2");
    final int minWordW = renderable(refDoc, "w1").getWidth();
    final int maxPhraseW = refPhrase.getWidth();
    final int singleLineH = refPhrase.getHeight();
    assertTrue(maxPhraseW > minWordW);

    // minContent < avail < maxContent -> wraps onto multiple lines within avail
    final int midAvail = (minWordW + maxPhraseW) / 2;
    final RBlock midRoot = layoutRoot(
        "<html><body style='margin:0'><div id='f' style='float:left;'>SuperLongWord AnotherWord</div></body></html>",
        midAvail, 400);
    final BaseElementRenderable midFloat = renderable((HTMLDocumentImpl) midRoot.getModelNode(), "f");
    assertTrue(midFloat.getWidth() <= midAvail && midFloat.getWidth() < maxPhraseW,
        "Expected wrapped float width <= midAvail (" + midAvail + ") and < maxPhraseW (" + maxPhraseW
            + "), got " + midFloat.getWidth());
    assertTrue(midFloat.getHeight() > singleLineH,
        "Expected wrapped float height > 1 line (" + singleLineH + "), got " + midFloat.getHeight());

    // avail < minContent -> floors at minContent
    final int narrowAvail = Math.max(10, minWordW / 2);
    final RBlock narrowRoot = layoutRoot(
        "<html><body style='margin:0'><div id='f' style='float:left;'>SuperLongWord AnotherWord</div></body></html>",
        narrowAvail, 400);
    assertEquals(minWordW, renderable((HTMLDocumentImpl) narrowRoot.getModelNode(), "f").getWidth());

    // 2. nowrap, pre (\n and \t), adjacent spans without space, inline spacing
    final RBlock inlineRoot = layoutRoot(
        "<html><body style='margin:0'>"
            + "<div id='nw' style='float:left; white-space:nowrap;'>SuperLongWord AnotherWord</div>"
            + "<div id='pre' style='float:left; white-space:pre;'>a\tb\nc</div>"
            + "<div id='refPre' style='float:left; white-space:pre;'>a\tb</div>"
            + "<div id='adj' style='float:left;'><span>SuperLong</span><span>Word</span></div>"
            + "<div id='adjBiRef' style='float:left; white-space:nowrap;'><b>SuperLong</b><i>Word</i></div>"
            + "<div id='adjBi' style='float:left;'><b>SuperLong</b><i>Word</i></div>"
            + "<div style='clear:both;'></div>"
            + "<div id='sp' style='float:left;'><span style='padding-left:10px;'>SuperLongWord</span></div>"
            + "</body></html>",
        narrowAvail, 400);
    final HTMLDocumentImpl inlineDoc = (HTMLDocumentImpl) inlineRoot.getModelNode();
    assertEquals(maxPhraseW, renderable(inlineDoc, "nw").getWidth());
    assertEquals(renderable(inlineDoc, "refPre").getWidth(), renderable(inlineDoc, "pre").getWidth());
    assertEquals(minWordW, renderable(inlineDoc, "adj").getWidth(),
        "Adjacent inline spans without whitespace must join into one unbreakable run");
    assertEquals(renderable(inlineDoc, "adjBiRef").getWidth(), renderable(inlineDoc, "adjBi").getWidth(),
        "Adjacent styled inline tags without whitespace must join into one unbreakable run");
    assertEquals(minWordW + px(10), renderable(inlineDoc, "sp").getWidth());

    // 3. Side-by-side floats vs cleared floats, nested flex/table/inline-block/input, box-sizing & min/max/percent
    final RBlock complexRoot = layoutRoot(
        "<html><body style='margin:0'>"
            + "<div id='sideFloats' style='float:left;'>"
            + "  <div style='float:left; width:40px; height:10px;'></div>"
            + "  <div style='float:left; width:50px; height:10px;'></div>"
            + "</div>"
            + "<div id='clearedFloats' style='float:left;'>"
            + "  <div style='float:left; width:40px; height:10px;'></div>"
            + "  <div style='float:left; clear:left; width:50px; height:10px;'></div>"
            + "</div>"
            + "<div id='nestedFlex' style='display:inline-block;'>"
            + "  <div style='display:flex;'>"
            + "    <div style='width:30px; height:10px;'></div>"
            + "    <div style='width:45px; height:10px;'></div>"
            + "  </div>"
            + "</div>"
            + "<div id='nestedTable' style='display:inline-block;'>"
            + "  <table cellpadding='0' cellspacing='0' border='0'><tr>"
            + "    <td><div style='width:35px; height:10px;'></div></td>"
            + "    <td><div style='width:25px; height:10px;'></div></td>"
            + "  </tr></table>"
            + "</div>"
            + "<div id='withInput' style='position:absolute;'>"
            + "  <input id='inp' type='text' style='width:60px; padding:0 5px; box-sizing:border-box;'>"
            + "</div>"
            + "<div id='bb' style='float:left; box-sizing:border-box; width:80px; padding:0 10px;'>x</div>"
            + "<div id='pctChild' style='float:left; padding:0 5%;'>"
            + "  <div style='width:40px; height:10px;'></div>"
            + "</div>"
            + "</body></html>",
        800, 600);
    final HTMLDocumentImpl cDoc = (HTMLDocumentImpl) complexRoot.getModelNode();
    assertEquals(px(40) + px(50), renderable(cDoc, "sideFloats").getWidth());
    assertEquals(px(50), renderable(cDoc, "clearedFloats").getWidth());
    assertEquals(px(30) + px(45), renderable(cDoc, "nestedFlex").getWidth());
    assertEquals(px(35) + px(25), renderable(cDoc, "nestedTable").getWidth());
    assertEquals(px(60), renderable(cDoc, "withInput").getWidth());
    assertEquals(px(80), renderable(cDoc, "bb").getWidth());
    assertEquals(px(40) + 2 * ((800 * 5) / 100), renderable(cDoc, "pctChild").getWidth());
  }

  @Test
  @Timeout(5)
  void deeplyNestedShrinkToFitScalesLinearly() throws Exception {
    final int depth = 25;

    // 25 nested float:left blocks
    final StringBuilder floatHtml = new StringBuilder("<html><body style='margin:0'>");
    for (int i = 0; i < depth; i++) {
      floatHtml.append("<div id='f").append(i).append("' style='float:left;'>");
    }
    floatHtml.append("<div style='width:40px; height:10px;'></div>");
    for (int i = 0; i < depth; i++) {
      floatHtml.append("</div>");
    }
    floatHtml.append("</body></html>");

    IntrinsicWidthCalculator.computeCountForTest = 0;
    final RBlock floatRoot = layoutRoot(floatHtml.toString(), 600, 400);
    final HTMLDocumentImpl floatDoc = (HTMLDocumentImpl) floatRoot.getModelNode();
    assertTrue(IntrinsicWidthCalculator.computeCountForTest <= depth * 3,
        "Expected linear intrinsic computations, got " + IntrinsicWidthCalculator.computeCountForTest);
    for (int i = 0; i < depth; i++) {
      final RBlock blk = block(floatDoc, "f" + i);
      assertEquals(px(40), blk.getWidth());
      assertEquals(1, blk.forceLayoutCount, "Every nested float block should forceLayout once");
    }

    // 25 nested display:inline-block blocks
    final StringBuilder ibHtml = new StringBuilder("<html><body style='margin:0'>");
    for (int i = 0; i < depth; i++) {
      ibHtml.append("<div id='ib").append(i).append("' style='display:inline-block;'>");
    }
    ibHtml.append("<div style='width:30px; height:10px;'></div>");
    for (int i = 0; i < depth; i++) {
      ibHtml.append("</div>");
    }
    ibHtml.append("</body></html>");

    IntrinsicWidthCalculator.computeCountForTest = 0;
    final RBlock ibRoot = layoutRoot(ibHtml.toString(), 600, 400);
    final HTMLDocumentImpl ibDoc = (HTMLDocumentImpl) ibRoot.getModelNode();
    assertTrue(IntrinsicWidthCalculator.computeCountForTest <= depth * 3,
        "Expected linear intrinsic computations for inline-block, got " + IntrinsicWidthCalculator.computeCountForTest);
    for (int i = 0; i < depth; i++) {
      final RInlineBlock ib = assertInstanceOf(RInlineBlock.class, renderable(ibDoc, "ib" + i));
      assertEquals(px(30), ib.getWidth());
      final RBlock inner = assertInstanceOf(RBlock.class, ib.getRenderables(false).next());
      assertEquals(1, inner.forceLayoutCount, "Every nested inline-block RBlock should forceLayout once");
    }

    // 20 alternating flex and float/inline-block containers
    final int altDepth = 20;
    final StringBuilder altHtml = new StringBuilder("<html><body style='margin:0'>");
    final List<String> blockIds = new ArrayList<>();
    for (int i = 0; i < altDepth; i++) {
      if ((i % 2) == 0) {
        altHtml.append("<div style='display:flex;'>");
      } else {
        final String id = "altB" + i;
        blockIds.add(id);
        altHtml.append("<div id='").append(id).append("' style='float:left;'>");
      }
    }
    altHtml.append("<div style='width:25px; height:10px;'></div>");
    for (int i = 0; i < altDepth; i++) {
      altHtml.append("</div>");
    }
    altHtml.append("</body></html>");

    IntrinsicWidthCalculator.computeCountForTest = 0;
    final RBlock altRoot = layoutRoot(altHtml.toString(), 600, 400);
    final HTMLDocumentImpl altDoc = (HTMLDocumentImpl) altRoot.getModelNode();
    assertTrue(IntrinsicWidthCalculator.computeCountForTest <= altDepth * 4,
        "Expected linear intrinsic computations for alternating flex/block, got "
            + IntrinsicWidthCalculator.computeCountForTest);
    for (final String id : blockIds) {
      final RBlock blk = block(altDoc, id);
      assertEquals(px(25), blk.getWidth());
    }
    // Outermost flex item receives 1 cross-measurement (sizeOnly=true) + 1 final placement (sizeOnly=false),
    // with 0 intrinsic probe relayouts thanks to memoized IntrinsicWidthCalculator.
    assertEquals(2, block(altDoc, blockIds.get(0)).forceLayoutCount,
        "Outermost flex item should only forceLayout twice (no intrinsic probe relayouts)");
  }
}
