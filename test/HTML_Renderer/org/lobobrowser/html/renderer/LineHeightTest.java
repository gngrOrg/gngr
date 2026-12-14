/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

    This program is free software; you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation; either version 2 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License along
    with this program; if not, write to the Free Software Foundation, Inc.,
    51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.LineHeightInfo;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;

class LineHeightTest {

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

  private static RBlock layoutWithRoot(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, null);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/line-height.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    return root;
  }

  private static HTMLElementImpl element(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    return el;
  }

  private static RBlock block(final HTMLDocumentImpl doc, final String id) {
    final UINode ui = element(doc, id).getUINode();
    return assertInstanceOf(RBlock.class, ui, "RBlock for #" + id);
  }

  private static List<RLine> collectLines(final RBlock b) {
    final List<RLine> lines = new ArrayList<>();
    for (final var it = b.bodyLayout.getRenderables(); it != null && it.hasNext();) {
      final Renderable r = it.next();
      if (r instanceof RLine) {
        lines.add((RLine) r);
      }
    }
    return lines;
  }

  private static RWord firstWord(final RLine line) {
    for (final var it = line.getRenderables(false); it != null && it.hasNext();) {
      final Renderable r = it.next();
      if (r instanceof RWord) {
        return (RWord) r;
      }
    }
    return null;
  }

  @Test
  void normalLineHeightUsesFontMetricsHeightWithZeroLeading() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<p id='p' style='margin:0; line-height:normal'>Hello</p>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();
    final HTMLElementImpl pEl = element(doc, "p");
    final RenderState rs = pEl.getRenderState();
    final FontMetrics fm = rs.getFontMetrics();
    assertTrue(rs.getLineHeightInfo().isNormal());
    assertEquals(fm.getHeight(), rs.getLineHeight());

    final RBlock pBlock = block(doc, "p");
    final List<RLine> lines = collectLines(pBlock);
    assertEquals(1, lines.size());
    assertEquals(fm.getHeight(), lines.get(0).getHeight());
    final RWord word = firstWord(lines.get(0));
    assertNotNull(word);
    assertEquals(0, word.getY());
    assertEquals(fm.getHeight(), word.getHeight());
  }

  @Test
  void unitlessNumberAndFontShorthandInheritAsFactor() throws Exception {
    final String html = "<html><body style='margin:0; font-size:16px'>"
        + "<div id='parentNum' style='line-height:1.25'>"
        + "  <p id='childNum' style='margin:0; font-size:32px'>Child</p>"
        + "</div>"
        + "<p id='shorthand' style='margin:0; font: 1em/1.25 serif'>Line1<br/>Line2</p>"
        + "<div id='fontParent' style='font: 1em/1.25 serif'>"
        + "  <span id='fontChild' style='font-size:2em'>Big</span>"
        + "</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();

    final RenderState parentRs = element(doc, "parentNum").getRenderState();
    final RenderState childRs = element(doc, "childNum").getRenderState();
    assertEquals(LineHeightInfo.TYPE_NUMBER, childRs.getLineHeightInfo().getType());
    assertEquals(1.25, childRs.getLineHeightInfo().getValue(), 1e-6);
    assertEquals(Math.round(parentRs.getComputedFontSize() * 1.25), parentRs.getLineHeight());
    assertEquals(Math.round(childRs.getComputedFontSize() * 1.25), childRs.getLineHeight());
    assertEquals(childRs.getLineHeight(), block(doc, "childNum").getHeight());

    final HTMLElementImpl shortEl = element(doc, "shorthand");
    final int shortLineH = (int) Math.round(shortEl.getRenderState().getComputedFontSize() * 1.25);
    assertEquals(shortLineH, shortEl.getRenderState().getLineHeight());
    assertEquals(2 * shortLineH, block(doc, "shorthand").getHeight());

    final RenderState fontChildRs = element(doc, "fontChild").getRenderState();
    assertEquals(Math.round(fontChildRs.getComputedFontSize() * 1.25), fontChildRs.getLineHeight());
  }

  @Test
  void percentageAndEmInheritAsComputedLengthWhileLengthsRespectUnits() throws Exception {
    final String html = "<html><body style='margin:0; font-size:16px'>"
        + "<div id='pctParent' style='line-height:150%'>"
        + "  <p id='pctChild' style='margin:0; font-size:32px'>Pct</p>"
        + "</div>"
        + "<div id='emParent' style='line-height:1.5em'>"
        + "  <p id='emChild' style='margin:0; font-size:32px'>Em</p>"
        + "</div>"
        + "<div id='pxParent' style='line-height:40px'>"
        + "  <p id='pxChild' style='margin:0; font-size:12px'>Px</p>"
        + "</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();

    final RenderState pctParentRs = element(doc, "pctParent").getRenderState();
    final RenderState pctChildRs = element(doc, "pctChild").getRenderState();
    final int expectedPct = (int) Math.round(pctParentRs.getComputedFontSize() * 1.5);
    assertEquals(expectedPct, pctParentRs.getLineHeight());
    assertEquals(LineHeightInfo.TYPE_LENGTH, pctChildRs.getLineHeightInfo().getType());
    assertEquals(expectedPct, pctChildRs.getLineHeight());
    assertEquals(expectedPct, block(doc, "pctChild").getHeight());

    final RenderState emParentRs = element(doc, "emParent").getRenderState();
    final RenderState emChildRs = element(doc, "emChild").getRenderState();
    assertEquals(emParentRs.getLineHeight(), emChildRs.getLineHeight());
    assertEquals(emParentRs.getLineHeight(), block(doc, "emChild").getHeight());

    final RenderState pxParentRs = element(doc, "pxParent").getRenderState();
    final RenderState pxChildRs = element(doc, "pxChild").getRenderState();
    assertEquals(px(40), pxParentRs.getLineHeight());
    assertEquals(px(40), pxChildRs.getLineHeight());
  }

  @Test
  void inheritUnsetInitialFontResetAndInvalidNegativeValues() throws Exception {
    final String html = "<html><body style='margin:0; font-size:16px'>"
        + "<div id='inhPctParent' style='line-height:200%'>"
        + "  <span id='inhPctChild' style='line-height:inherit; font-size:32px'>A</span>"
        + "</div>"
        + "<div id='inhNumParent' style='line-height:1.5'>"
        + "  <span id='inhNumChild' style='line-height:inherit; font-size:32px'>B</span>"
        + "  <span id='unsetChild' style='line-height:unset; font-size:32px'>C</span>"
        + "</div>"
        + "<div style='line-height:2'>"
        + "  <span id='initChild' style='line-height:initial'>D</span>"
        + "  <span id='fontReset' style='font:20px serif'>E</span>"
        + "  <span id='negChild' style='line-height:-10px'>F</span>"
        + "</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();

    final RenderState inhPctParentRs = element(doc, "inhPctParent").getRenderState();
    final RenderState inhPctChildRs = element(doc, "inhPctChild").getRenderState();
    assertEquals(inhPctParentRs.getLineHeight(), inhPctChildRs.getLineHeight());

    final RenderState inhNumChildRs = element(doc, "inhNumChild").getRenderState();
    assertEquals(Math.round(inhNumChildRs.getComputedFontSize() * 1.5), inhNumChildRs.getLineHeight());

    final RenderState unsetChildRs = element(doc, "unsetChild").getRenderState();
    assertEquals(Math.round(unsetChildRs.getComputedFontSize() * 1.5), unsetChildRs.getLineHeight());

    final RenderState initChildRs = element(doc, "initChild").getRenderState();
    assertTrue(initChildRs.getLineHeightInfo().isNormal());
    assertEquals(initChildRs.getFontMetrics().getHeight(), initChildRs.getLineHeight());

    final RenderState fontResetRs = element(doc, "fontReset").getRenderState();
    assertTrue(fontResetRs.getLineHeightInfo().isNormal());
    assertEquals(fontResetRs.getFontMetrics().getHeight(), fontResetRs.getLineHeight());

    final RenderState negChildRs = element(doc, "negChild").getRenderState();
    assertEquals(Math.round(negChildRs.getComputedFontSize() * 2.0), negChildRs.getLineHeight());
  }

  @Test
  void halfLeadingCentersWordVerticallyAndShiftsBaseline() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<p id='p' style='margin:0; line-height:60px'>Hello</p>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();
    final FontMetrics fm = element(doc, "p").getRenderState().getFontMetrics();
    final int lh = px(60);
    final int lead = lh - fm.getHeight();
    final int topLead = lead / 2;

    final RBlock pBlock = block(doc, "p");
    assertEquals(lh, pBlock.getHeight());
    final List<RLine> lines = collectLines(pBlock);
    assertEquals(1, lines.size());
    final RLine line = lines.get(0);
    assertEquals(lh, line.getHeight());
    assertEquals(fm.getAscent() + fm.getLeading() + topLead, line.getBaselineOffset());

    final RWord word = firstWord(line);
    assertNotNull(word);
    assertEquals(topLead, word.getY());
    assertEquals(fm.getHeight(), word.getHeight());
  }

  @Test
  void blockStrutMaintainsLineHeightAcrossSmallerInlineText() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<p id='p' style='margin:0; line-height:60px'>"
        + "  <span style='font-size:12px; line-height:12px'>First line<br/>Second line</span>"
        + "</p>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();
    final int expectedLh = px(60);
    final RBlock pBlock = block(doc, "p");
    final List<RLine> lines = collectLines(pBlock);
    assertEquals(2, lines.size());
    assertEquals(expectedLh, lines.get(0).getHeight());
    assertEquals(expectedLh, lines.get(1).getHeight());
    assertEquals(2 * expectedLh, pBlock.getHeight());
  }

  @Test
  void zeroLineHeightYieldsZeroHeightPreservesWidthAndPreventsMarginCollapse() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='zBlock' style='line-height:0'>ZeroHeight</div>"
        + "<div id='zShrink' style='display:inline-block; line-height:0'>ShrinkWidth</div>"
        + "<div id='wrapper' style='line-height:0'>"
        + "  <div style='height:10px; margin-bottom:20px'></div>"
        + "  textBetween"
        + "  <div id='below' style='height:10px; margin-top:20px'></div>"
        + "</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();

    final RBlock zBlock = block(doc, "zBlock");
    assertEquals(0, zBlock.getHeight());
    final List<RLine> zLines = collectLines(zBlock);
    assertEquals(1, zLines.size());
    assertEquals(0, zLines.get(0).getHeight());
    assertFalse(zLines.get(0).isEmpty());

    final BaseElementRenderable zShrink = assertInstanceOf(
        BaseElementRenderable.class, element(doc, "zShrink").getUINode());
    assertEquals(0, zShrink.getHeight());
    assertTrue(zShrink.getWidth() > 0, "Zero line-height inline-block should keep text width");

    final RBlock below = block(doc, "below");
    final int m = px(20);
    final int hAbove = px(10);
    // Above box (h=px(10), mb=px(20)) + zero-height text line + below box (mt=px(20)):
    // margins must not collapse across the non-empty zero-height line.
    assertEquals(hAbove + m, below.getY());
    assertEquals(m, below.getMarginTop());
  }

  @Test
  void emptyBrLineBreakUsesElementLineHeight() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='brBox' style='line-height:40px'><br/>after</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) layoutWithRoot(html, 800, 600).getModelNode();
    final int lh = px(40);
    final RBlock brBox = block(doc, "brBox");
    final List<RLine> lines = collectLines(brBox);
    assertEquals(2, lines.size());
    assertEquals(lh, lines.get(0).getHeight());
    assertEquals(lh, lines.get(1).getHeight());
    assertEquals(2 * lh, brBox.getHeight());
  }

  @Test
  void twoLineFontShorthandParagraphMatchesAbsolutePercentInheritOffset() throws Exception {
    final String html = "<html><body style='margin:8px'>"
        + "<p id='p' style='font: 1em/1.25 serif; margin: 1em 0em;'>First line<br/>Second line</p>"
        + "<div id='rel' style='position:relative; width:400px; height:300px;'>"
        + "  <div id='absParent' style='position:absolute; top:30%; bottom:10%; left:15%; right:20%;'>"
        + "    <div id='absChild' style='position:inherit; top:inherit; bottom:inherit; left:inherit; right:inherit;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final HTMLElementImpl pEl = element(doc, "p");
    final int expectedLineH = (int) Math.round(pEl.getRenderState().getComputedFontSize() * 1.25);
    assertEquals(20, expectedLineH, "Default 1em (16px) / 1.25 resolves to 20");
    final RBlock pBlock = block(doc, "p");
    assertEquals(2 * expectedLineH, pBlock.bodyLayout.getHeight());
    assertEquals(2 * expectedLineH + pBlock.getMarginTop() + pBlock.getMarginBottom(), pBlock.getHeight());

    final RBlock absChild = block(doc, "absChild");
    final java.awt.Point origin = absChild.getOriginRelativeTo(root);
    final RBlock relBlock = block(doc, "rel");
    final int margin8 = px(8);
    // pBlock.getHeight() already includes its 1em (16) bottom margin
    final int expectedRelY = pBlock.getY() + pBlock.getHeight();
    assertEquals(expectedRelY, relBlock.getY());
    final RBlock bodyBlock = (RBlock) ((HTMLElementImpl) doc.getElementsByTagName("body").item(0)).getUINode();
    assertEquals(72, bodyBlock.getMarginTop() + pBlock.getY() + pBlock.getHeight(),
        "max(8px, 16px) + 20 + 20 + 16 = 72 above relative container");
    // 30% of 300 (=90px -> 68 in 72dpi? Wait: height:300px is scaled)
    final int cbH = px(300);
    final int cbW = px(400);
    final int parentTop = HtmlValues.getPixelSize("30%", null, 0, cbH);
    final int parentBot = HtmlValues.getPixelSize("10%", null, 0, cbH);
    final int parentH = cbH - parentTop - parentBot;
    final int childTop = HtmlValues.getPixelSize("30%", null, 0, parentH);
    final int parentLeft = HtmlValues.getPixelSize("15%", null, 0, cbW);
    final int parentRight = HtmlValues.getPixelSize("20%", null, 0, cbW);
    final int parentW = cbW - parentLeft - parentRight;
    final int childLeft = HtmlValues.getPixelSize("15%", null, 0, parentW);
    assertEquals(margin8 + parentLeft + childLeft, origin.x);
    assertEquals(72 + parentTop + childTop, origin.y);
  }

  @Test
  void dynamicStyleLineHeightChangeTriggersRelayout() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<p id='p' style='margin:0; line-height:20px'>Dynamic</p>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final HTMLElementImpl pEl = element(doc, "p");
    assertEquals(px(20), block(doc, "p").getHeight());

    pEl.getStyle().setLineHeight("60px");
    pEl.informLocalInvalid();
    assertEquals("60px", pEl.getCurrentStyle().getLineHeight());

    root.layout(800, 600, true, true, null, false);
    assertEquals(px(60), block(doc, "p").getHeight());
  }

  @Test
  void negativeOddLeadingKeepsZeroTopShift() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<p id='p' style='margin:0; font-size:20px'>x</p>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final HTMLElementImpl pEl = element(doc, "p");
    final RBlock pBlock = block(doc, "p");
    final RenderState rs = pEl.getRenderState();
    final FontMetrics fm = rs.getFontMetrics();
    final int h = fm.getHeight();
    final int asc = fm.getAscent() + fm.getLeading();
    final int desc = fm.getDescent();

    final RWord word = new RWord(pEl, "x", pBlock, fm, desc, asc, h, h - 1, 0);
    assertEquals(asc, word.lineBoxAscent, "lead=-1 with truncating div keeps topHalfLeading=0");
    assertEquals(desc - 1, word.lineBoxDescent);

    final RLine line = new RLine(pEl, pBlock, 0, 0, 200, 0, false);
    line.addWord(word);
    assertEquals(0, word.getY(), "Word top offset stays 0 for lead=-1 matching line-height:normal");
  }

  @Test
  void inlineBlockVerticalAlignBottomHonorsBottomWithoutExtraStrutDescent() throws Exception {
    final String html = "<html><body style='margin:0; font-size:20px'>"
        + "<div id='wrapper' style='line-height:1'>"
        + "  <div id='ib' style='display:inline-block; vertical-align:bottom; margin-bottom:20px; height:10px'>IB</div>"
        + "  <div id='sib' style='height:10px'>SIB</div>"
        + "</div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock wrapper = block(doc, "wrapper");
    final RInlineBlock ib = assertInstanceOf(RInlineBlock.class, element(doc, "ib").getUINode());
    final RBlock sib = block(doc, "sib");

    final List<RLine> lines = collectLines(wrapper);
    assertFalse(lines.isEmpty());
    assertEquals(ib.getHeight(), lines.get(0).getHeight(),
        "vertical-align:bottom inline-block must not add strut descender below its margin-bottom edge");
    assertEquals(ib.getHeight(), sib.getY());
  }

  @Test
  void inlineBlockBaselineAlignsLastLineBoxAndFallsBackOnOverflowOrEmpty() throws Exception {
    final String html = "<html><body style='margin:0; font-size:20px'>"
        + "<div id='line1'>"
        + "  <div id='b1' style='display:inline-block; line-height:200px'>aa</div>"
        + "  <div id='b2' style='display:inline-block; line-height:30px'>aa</div>"
        + "  <div id='b3' style='display:inline-block; line-height:normal'>aa</div>"
        + "</div>"
        + "<div id='line2'>"
        + "  <div id='empty' style='display:inline-block; width:20px; height:40px'></div>"
        + "  <div id='ovf' style='display:inline-block; overflow:hidden; height:40px; line-height:80px'>cc</div>"
        + "</div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RInlineBlock b1 = assertInstanceOf(RInlineBlock.class, element(doc, "b1").getUINode());
    final RInlineBlock b2 = assertInstanceOf(RInlineBlock.class, element(doc, "b2").getUINode());
    final RInlineBlock b3 = assertInstanceOf(RInlineBlock.class, element(doc, "b3").getUINode());

    final RBlock r1 = (RBlock) b1.getRenderables(false).next();
    final RBlock r2 = (RBlock) b2.getRenderables(false).next();
    final RBlock r3 = (RBlock) b3.getRenderables(false).next();
    final int y1 = b1.getY() + collectLines(r1).get(0).getY() + firstWord(collectLines(r1).get(0)).getY();
    final int y2 = b2.getY() + collectLines(r2).get(0).getY() + firstWord(collectLines(r2).get(0)).getY();
    final int y3 = b3.getY() + collectLines(r3).get(0).getY() + firstWord(collectLines(r3).get(0)).getY();
    assertEquals(y1, y2, "inline-blocks with different line-heights must share last line box baseline");
    assertEquals(y1, y3, "inline-blocks with different line-heights must share last line box baseline");

    final RInlineBlock empty = assertInstanceOf(RInlineBlock.class, element(doc, "empty").getUINode());
    final RInlineBlock ovf = assertInstanceOf(RInlineBlock.class, element(doc, "ovf").getUINode());
    assertEquals(empty.getY() + empty.getHeight(), ovf.getY() + ovf.getHeight(),
        "empty and overflow!=visible inline-blocks align by bottom margin edge");
  }

  @Test
  void inlineVerticalAlignTopAndBottomAlignWordsAndBlanks() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='box' style='line-height:60px'>"
        + "  <span id='top' style='vertical-align:top; line-height:1'>top word</span>"
        + "  <span id='bot' style='vertical-align:bottom; line-height:1'>bot</span>"
        + "  base"
        + "</div>"
        + "<div id='blk' style='vertical-align:top; line-height:60px'>BlockText</div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RBlock box = block(doc, "box");
    final RLine line = collectLines(box).get(0);
    final HTMLElementImpl topEl = element(doc, "top");
    final HTMLElementImpl botEl = element(doc, "bot");

    RWord topWord = null;
    RBlank topBlank = null;
    RWord botWord = null;
    for (final var it = line.getRenderables(false); it != null && it.hasNext();) {
      final Renderable r = it.next();
      if (r instanceof RWord) {
        final RWord w = (RWord) r;
        if (w.getModelNode().getParentModelNode() == topEl && topWord == null) {
          topWord = w;
        } else if (w.getModelNode().getParentModelNode() == botEl) {
          botWord = w;
        }
      } else if (r instanceof RBlank) {
        final RBlank b = (RBlank) r;
        if (b.getModelNode().getParentModelNode() == topEl) {
          topBlank = b;
        }
      }
    }
    assertNotNull(topWord);
    assertNotNull(topBlank);
    assertNotNull(botWord);
    assertEquals(topWord.lineBoxAscent - topWord.ascentPlusLeading, topWord.getY());
    assertEquals(topBlank.lineBoxAscent - topBlank.ascentPlusLeading, topBlank.getY());
    assertEquals(line.getHeight() - botWord.lineBoxDescent - botWord.ascentPlusLeading, botWord.getY());

    final RBlock blk = block(doc, "blk");
    final RWord blkWord = firstWord(collectLines(blk).get(0));
    assertNotNull(blkWord);
    assertTrue(blkWord.getY() > 0, "vertical-align on a block must not affect its text line alignment");
  }

  @Test
  void tableCaptionUsesOwnBlockStrut() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='tbl' style='display:table; font-size:20px; line-height:60px'>"
        + "  <div id='cap' style='display:table-caption; font-size:12px; line-height:normal'>Caption</div>"
        + "  <div style='display:table-row'><div style='display:table-cell'>Cell</div></div>"
        + "</div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock cap = block(doc, "cap");
    final FontMetrics capFm = element(doc, "cap").getRenderState().getFontMetrics();
    final List<RLine> lines = collectLines(cap);
    assertEquals(1, lines.size());
    assertEquals(capFm.getHeight(), lines.get(0).getHeight());
    final RWord capWord = firstWord(lines.get(0));
    assertNotNull(capWord);
    assertEquals(0, capWord.getY());
  }

  @Test
  void emptyInlineLineHeightExpandsNonEmptyLineOnly() throws Exception {
    final String html = "<html><body style='margin:0; font-size:16px'>"
        + "<div id='nonEmpty' style='line-height:1'><span style='line-height:5'></span>X</div>"
        + "<div id='onlyEmpty' style='line-height:1'><span style='line-height:5'></span></div>"
        + "<div id='elemOnly' style='line-height:normal'><a id='a'>"
        + "  <span style='display:inline-block; width:10px; height:10px'></span>"
        + "</a></div>"
        + "<div id='wrap' style='width:30px; line-height:1'>aaaa <span style='line-height:5'>bbbb</span></div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final int lh1 = element(doc, "nonEmpty").getRenderState().getLineHeight();
    final int lh5 = (int) Math.round(element(doc, "nonEmpty").getRenderState().getComputedFontSize() * 5.0);
    final RBlock nonEmpty = block(doc, "nonEmpty");
    assertEquals(lh5, nonEmpty.getHeight());
    final RLine neLine = collectLines(nonEmpty).get(0);
    final RWord xWord = firstWord(neLine);
    assertNotNull(xWord);
    assertEquals(neLine.getBaselineOffset() - xWord.ascentPlusLeading, xWord.getY());

    assertEquals(0, block(doc, "onlyEmpty").getHeight());

    final RBlock elemOnly = block(doc, "elemOnly");
    final RLine elemLine = collectLines(elemOnly).get(0);
    assertEquals(px(10), elemLine.getHeight());

    final RBlock wrap = block(doc, "wrap");
    final List<RLine> wrapLines = collectLines(wrap);
    assertEquals(2, wrapLines.size());
    assertEquals(lh1, wrapLines.get(0).getHeight(), "Wrapped inline must not inflate the preceding line");
    assertEquals(lh5, wrapLines.get(1).getHeight());
  }

  @Test
  void inlineVerticalAlignTopSubtreeSharesBaselineAcrossMixedFontSizes() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='test'><span style='vertical-align:top'>"
        + "  <span style='font-size:500%'>A</span> x"
        + "</span></div>"
        + "<div id='ref'><span>"
        + "  <span style='font-size:500%'>A</span> x"
        + "</span></div>"
        + "<div id='tall' style='line-height:200px'><span style='vertical-align:top'>"
        + "  x <span style='font-size:500%'>A</span>"
        + "</span></div>"
        + "</body></html>";
    final RBlock root = layoutWithRoot(html, 800, 600);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RLine testLine = collectLines(block(doc, "test")).get(0);
    final RLine refLine = collectLines(block(doc, "ref")).get(0);
    assertEquals(refLine.getHeight(), testLine.getHeight());

    final RWord testA = firstWord(testLine);
    RWord testX = null;
    for (final var it = testLine.getRenderables(false); it != null && it.hasNext();) {
      final Renderable r = it.next();
      if ((r instanceof RWord) && (r != testA)) {
        testX = (RWord) r;
      }
    }
    final RWord refA = firstWord(refLine);
    RWord refX = null;
    for (final var it = refLine.getRenderables(false); it != null && it.hasNext();) {
      final Renderable r = it.next();
      if ((r instanceof RWord) && (r != refA)) {
        refX = (RWord) r;
      }
    }
    assertNotNull(testA);
    assertNotNull(testX);
    assertNotNull(refA);
    assertNotNull(refX);
    assertEquals(testA.getY() + testA.ascentPlusLeading, testX.getY() + testX.ascentPlusLeading,
        "A and x inside vertical-align:top subtree must share the subtree baseline");
    assertEquals(refX.getY(), testX.getY(),
        "x inside vertical-align:top subtree must match reference position");

    final RLine tallLine = collectLines(block(doc, "tall")).get(0);
    final RWord tallX = firstWord(tallLine);
    RWord tallA = null;
    for (final var it = tallLine.getRenderables(false); it != null && it.hasNext();) {
      final Renderable r = it.next();
      if ((r instanceof RWord) && (r != tallX)) {
        tallA = (RWord) r;
      }
    }
    assertNotNull(tallX);
    assertNotNull(tallA);
    assertEquals(tallA.getY() + tallA.ascentPlusLeading, tallX.getY() + tallX.ascentPlusLeading,
        "Preceding small x must reposition to share baseline when taller A arrives within taller line");
  }
}
