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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.gui.HtmlBlockPanel;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLElement;

class ContainingBlockAndStaticPositionTest {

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

  private static final class StubRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;

    StubRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return this.uac;
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final FormInput[] formInputs) {
    }

    @Override
    public void setCursor(final Optional<java.awt.Cursor> cursorOpt) {
    }

    @Override
    public void jobsFinished() {
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutRoot(final String html, final int w, final int h, final boolean autoScroll)
      throws Exception {
    return layoutRoot(html, w, h,
        autoScroll ? RenderState.OVERFLOW_AUTO : RenderState.OVERFLOW_NONE,
        autoScroll ? RenderState.OVERFLOW_AUTO : RenderState.OVERFLOW_NONE);
  }

  private static RBlock layoutRoot(final String html, final int w, final int h,
      final int overflowX, final int overflowY) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, null);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/cb-static.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, new StubRenderableContainer(w, h));
    if (overflowX != RenderState.OVERFLOW_NONE) {
      root.setDefaultOverflowX(overflowX);
    }
    if (overflowY != RenderState.OVERFLOW_NONE) {
      root.setDefaultOverflowY(overflowY);
    }
    root.layout(w, h, true, true, null, false);
    return root;
  }

  private static HTMLElementImpl elem(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    return el;
  }

  private static BaseElementRenderable renderable(final HTMLDocumentImpl doc, final String id) {
    final UINode ui = elem(doc, id).getUINode();
    return assertInstanceOf(BaseElementRenderable.class, ui, "UINode for #" + id);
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

  private static boolean hasNonWhitePixel(final BufferedImage img, final int x1, final int y1, final int x2, final int y2) {
    final int minX = Math.max(0, x1);
    final int minY = Math.max(0, y1);
    final int maxX = Math.min(img.getWidth(), x2);
    final int maxY = Math.min(img.getHeight(), y2);
    for (int y = minY; y < maxY; y++) {
      for (int x = minX; x < maxX; x++) {
        if ((img.getRGB(x, y) & 0x00FFFFFF) != 0x00FFFFFF) {
          return true;
        }
      }
    }
    return false;
  }

  private static boolean isAncestorOrSelf(final Node ancestor, Node target) {
    while (target != null) {
      if (target == ancestor) {
        return true;
      }
      target = target.getParentNode();
    }
    return false;
  }

  @Test
  void inlineAbsoluteStaticPositionFollowsTextOnSameLineWhileBlockDropsBelowLine() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb1' style='position:relative; width:400px;'>"
        + "  <span id='prefix1' style='display:inline-block; width:80px; height:24px;'></span>"
        + "  <span id='absInline' style='position:absolute; width:30px; height:20px;'></span>"
        + "</div>"
        + "<div id='cb2' style='position:relative; width:400px;'>"
        + "  <span style='display:inline-block; width:80px; height:24px;'></span>"
        + "  <div id='absBlock' style='position:absolute; width:30px; height:20px;'></div>"
        + "</div>"
        + "<div id='cb3' style='position:relative; width:400px;'>"
        + "  <span style='display:inline-block; width:60px; height:20px;'></span>"
        + "  <span id='absInlineBlock' style='display:inline-block; position:absolute; width:25px; height:15px;'></span>"
        + "  <span id='absInlineTable' style='display:inline-table; position:absolute;'><tr><td style='width:20px; height:15px;'></td></tr></span>"
        + "  <span id='absInlineFlex' style='display:inline-flex; position:absolute; width:20px; height:15px;'></span>"
        + "</div>"
        + "<div id='cb4' style='position:relative; width:400px;'>"
        + "  hello<span id='absAfterTextNoSpace' style='position:absolute; width:15px; height:15px;'></span>"
        + "</div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 600, 600, false);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final BaseElementRenderable prefix1 = renderable(doc, "prefix1");
    final BaseElementRenderable absInline = renderable(doc, "absInline");
    assertTrue(absInline.getX() >= prefix1.getX() + prefix1.getWidth(),
        "Inline abs static X should be after inline prefix, got " + absInline.getX());
    assertEquals(0, absInline.getY(), "Inline abs static Y should stay on the same line");

    final BaseElementRenderable absBlock = renderable(doc, "absBlock");
    assertEquals(0, absBlock.getX(), "Block abs static X should start at line left");
    assertEquals(px(24), absBlock.getY(), "Block abs static Y should drop below the 24px line");

    assertEquals(0, renderable(doc, "absInlineBlock").getY(), "inline-block static Y stays on same line");
    assertTrue(renderable(doc, "absInlineBlock").getX() >= px(60));
    assertEquals(0, renderable(doc, "absInlineTable").getY(), "inline-table static Y stays on same line");
    assertEquals(0, renderable(doc, "absInlineFlex").getY(), "inline-flex static Y stays on same line");

    final BaseElementRenderable absAfterText = renderable(doc, "absAfterTextNoSpace");
    assertTrue(absAfterText.getX() > 0, "Inline abs after text should have positive X, got " + absAfterText.getX());
    assertEquals(0, absAfterText.getY(), "Inline abs after text should stay on line Y=0");
  }

  @Test
  void explicitContainingBlockCoordinatesAcrossRTableRInlineBlockScrolledAncestorAndFixed() throws Exception {
    final String html = "<html><body style='margin:0'>"
        // 1. Positioned RTable with margin, border, padding
        + "<table id='tbl' style='position:relative; margin:10px; border:4px solid black; padding:6px; border-collapse:separate; border-spacing:0;'>"
        + "  <tr>"
        + "    <td id='cell' style='padding:8px;'>"
        + "      <div id='tblAbsZero' style='position:absolute; left:0; top:0; width:12px; height:12px;'></div>"
        + "      <div style='width:30px; height:20px;'></div>"
        + "      <div id='tblAbsStatic' style='position:absolute; width:10px; height:10px;'></div>"
        + "    </td>"
        + "  </tr>"
        + "</table>"
        // 2. Static RInlineBlock inside positioned RBlock
        + "<div id='ibCb' style='position:relative; width:300px; padding:10px;'>"
        + "  <span style='display:inline-block; width:40px; height:10px;'></span>"
        + "  <span id='ib' style='display:inline-block; width:100px; height:60px; padding:5px;'>"
        + "    <div style='height:18px;'></div>"
        + "    <div id='ibAbsStatic' style='position:absolute; width:14px; height:14px;'></div>"
        + "  </span>"
        + "</div>"
        // 3. Scrolled intermediate overflow:auto container inside outer positioned RBlock
        + "<div id='outerCb' style='position:relative; width:300px; height:200px; padding:8px;'>"
        + "  <div id='scroller' style='overflow:auto; width:180px; height:80px; border:2px solid black; padding:4px;'>"
        + "    <div style='height:60px;'></div>"
        + "    <div id='scrolledStaticAbs' style='position:absolute; width:20px; height:12px;'></div>"
        + "    <div style='height:140px;'></div>"
        + "  </div>"
        + "</div>"
        // 4. Fixed element with auto insets inside scrolled root viewport
        + "<div style='height:800px;'>"
        + "  <div style='height:200px;'></div>"
        + "  <div id='fixedStatic' style='position:fixed; width:20px; height:20px;'></div>"
        + "</div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 500, 400, true);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RTable tbl = assertInstanceOf(RTable.class, renderable(doc, "tbl"));
    final Insets tblMB = tbl.getInsetsMarginBorder(false, false);
    final BaseElementRenderable tblAbsZero = renderable(doc, "tblAbsZero");
    assertEquals(tblMB.left, tblAbsZero.getX(), "left:0 inside RTable should align with border inner left");
    assertEquals(tblMB.top, tblAbsZero.getY(), "top:0 inside RTable should align with border inner top");

    final BaseElementRenderable cell = renderable(doc, "cell");
    final BaseElementRenderable tblAbsStatic = renderable(doc, "tblAbsStatic");
    final Point cellInTbl = cell.getOriginRelativeTo(tbl);
    final Insets cellIns = cell.getInsets(false, false);
    assertEquals(cellInTbl.x + cellIns.left, tblAbsStatic.getX());
    assertEquals(cellInTbl.y + cellIns.top + px(20), tblAbsStatic.getY());

    final RInlineBlock ib = assertInstanceOf(RInlineBlock.class, renderable(doc, "ib"));
    final BaseElementRenderable ibAbsStatic = renderable(doc, "ibAbsStatic");
    assertEquals(px(10) + ib.getX() + px(5), ibAbsStatic.getX());
    assertEquals(px(10) + ib.getY() + px(5) + px(18), ibAbsStatic.getY());

    final RBlock outerCb = assertInstanceOf(RBlock.class, renderable(doc, "outerCb"));
    final RBlock scroller = assertInstanceOf(RBlock.class, renderable(doc, "scroller"));
    final int unscrollStaticY = renderable(doc, "scrolledStaticAbs").getY();
    assertEquals(px(8) + px(2) + px(4) + px(60), unscrollStaticY);

    assertTrue(scroller.scrollVerticalTo(scroller.bodyLayout.getY() - 30));
    scroller.invalidateLayoutUpTree();
    root.layout(500, 400, true, true, null, false);
    final int scrolledStaticY = renderable(doc, "scrolledStaticAbs").getY();
    assertEquals(unscrollStaticY - 30, scrolledStaticY,
        "Static position inside scrolled intermediate container should shift by scroll offset");

    final RBlock htmlBlock = assertInstanceOf(RBlock.class, ((HTMLElementImpl) doc.getDocumentElement()).getUINode());
    assertTrue(root.hasVScrollBar(), "Root viewport should have vertical scrollbar");
    assertFalse(htmlBlock.hasVScrollBar(), "HTML element should not duplicate root vertical scrollbar");
    final int fixedUnscrolledY = renderable(doc, "fixedStatic").getY();
    assertTrue(root.scrollVerticalTo(root.bodyLayout.getY() - 100));
    root.invalidateLayoutUpTree();
    root.layout(500, 400, true, true, null, false);
    final int fixedScrolledY = renderable(doc, "fixedStatic").getY();
    assertEquals(fixedUnscrolledY - 100, fixedScrolledY,
        "Fixed static position should reflect root scroll offset");
  }

  @Test
  void htmlBlockPanelContainingBlockMethodsReturnValidInsetsAndOrigins() throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader("<html><body style='margin:0'><div style='height:50px;'>hi</div></body></html>"),
            "http://example.test/panel.html"));
    doc.layoutBlocked.set(false);
    final AtomicReference<HtmlBlockPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final HtmlBlockPanel panel = new HtmlBlockPanel(uac, rcontext, STUB_FRAME_CONTEXT);
      panel.setSize(300, 200);
      panel.setRootNode(doc);
      panel.doLayout();
      panelRef.set(panel);
    });
    final HtmlBlockPanel panel = panelRef.get();
    assertNotNull(panel.getInsets(false, false));
    assertNotNull(panel.getInsetsMarginBorder(false, false));
    assertEquals(new Point(0, 0), panel.getOriginRelativeTo(null));
    assertEquals(new Point(0, 0), panel.getOriginRelativeToAbs(null));
  }

  @Test
  void containingBlockInnerSizeExcludesActiveScrollbarsForRBlockRootFixedAndRFlex() throws Exception {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final String html = "<html><body style='margin:0'>"
        + "<div id='cbBlock' style='position:relative; overflow:auto; width:200px; height:120px; border:3px solid black; padding:5px;'>"
        + "  <div style='width:350px; height:300px;'></div>"
        + "  <div id='absInBlock' style='position:absolute; right:0; bottom:0; width:20px; height:14px;'></div>"
        + "</div>"
        + "<div id='cbFlex' style='position:relative; display:flex; overflow:auto; width:200px; height:120px; border:3px solid black; padding:5px;'>"
        + "  <div style='width:350px; height:300px; flex-shrink:0;'></div>"
        + "  <div id='absInFlex' style='position:absolute; right:0; bottom:0; width:20px; height:14px;'></div>"
        + "</div>"
        + "<div id='fixedCorner' style='position:fixed; right:0; bottom:0; width:24px; height:16px;'></div>"
        + "<div style='display:inline-block; width:900px; height:900px;'></div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 500, 400, true);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RBlock cbBlock = assertInstanceOf(RBlock.class, renderable(doc, "cbBlock"));
    assertTrue(cbBlock.hasHScrollBar());
    assertTrue(cbBlock.hasVScrollBar());
    final BaseElementRenderable absInBlock = renderable(doc, "absInBlock");
    final Insets blockMB = cbBlock.getInsetsMarginBorder(true, true);
    assertEquals(cbBlock.getWidth() - blockMB.left - blockMB.right - px(20), absInBlock.getX());
    assertEquals(cbBlock.getHeight() - blockMB.top - blockMB.bottom - px(14), absInBlock.getY());
    assertEquals(px(200) + 2 * px(5) - sb, cbBlock.getInnerWidth());
    assertEquals(px(120) + 2 * px(5) - sb, cbBlock.getInnerHeight());

    final RFlex cbFlex = assertInstanceOf(RFlex.class, renderable(doc, "cbFlex"));
    assertTrue(cbFlex.hasHScrollBar());
    assertTrue(cbFlex.hasVScrollBar());
    final BaseElementRenderable absInFlex = renderable(doc, "absInFlex");
    final Insets flexMB = cbFlex.getInsetsMarginBorder(true, true);
    assertEquals(cbFlex.getWidth() - flexMB.right - px(20), absInFlex.getX());
    assertEquals(cbFlex.getHeight() - flexMB.bottom - px(14), absInFlex.getY());

    final RBlock htmlBlock = assertInstanceOf(RBlock.class, ((HTMLElementImpl) doc.getDocumentElement()).getUINode());
    assertTrue(root.hasHScrollBar(), "Root viewport should have horizontal scrollbar");
    assertTrue(root.hasVScrollBar(), "Root viewport should have vertical scrollbar");
    assertFalse(htmlBlock.hasHScrollBar(), "HTML element should not duplicate root horizontal scrollbar");
    assertFalse(htmlBlock.hasVScrollBar(), "HTML element should not duplicate root vertical scrollbar");
    final BaseElementRenderable fixedCorner = renderable(doc, "fixedCorner");
    assertEquals(500 - sb - px(24), fixedCorner.getX());
    assertEquals(400 - sb - px(16), fixedCorner.getY());
  }

  @Test
  void positionedInlineShiftsPaintHitTestAndOriginAcrossSingleAndMultiLine() throws Exception {
    final String html = "<html><body style='margin:0; background:#ffffff;'>"
        + "<div style='width:400px; height:60px;'>"
        + "<span id='sibBefore' style='display:inline-block; width:30px; height:16px;'></span>"
        + "<span id='relInline' style='position:relative; left:24px; top:30px; color:#ff0000;'>"
        + "<span id='relBlockChild' style='display:inline-block; width:32px; height:16px; background:#0000ff;'></span>"
        + "</span>"
        + "<span id='sibAfter' style='display:inline-block; width:30px; height:16px;'></span>"
        + "</div>"
        + "<div style='width:80px; margin-top:10px;'>"
        + "  <span id='multiRel' style='position:relative; left:20px; top:12px;'>"
        + "    <span id='m1' style='display:inline-block; width:50px; height:14px; background:#00aa00;'></span>"
        + "    <span id='m2' style='display:inline-block; width:50px; height:14px; background:#aa00aa;'></span>"
        + "  </span>"
        + "</div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 450, 400, false);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final BaseElementRenderable sibBefore = renderable(doc, "sibBefore");
    final BaseElementRenderable sibAfter = renderable(doc, "sibAfter");
    final BaseElementRenderable relChild = renderable(doc, "relBlockChild");
    // Sibling after stays in normal flow right after relChild's unshifted slot
    assertTrue(sibAfter.getX() < sibBefore.getX() + sibBefore.getWidth() + px(32) + px(24),
        "Following sibling should not be pushed by relative offset");
    assertEquals(0, sibAfter.getY());

    // Origin of child inside positioned inline reflects relative offset
    final Point relOrigin = relChild.getOriginRelativeTo(root);
    assertEquals(px(30) + px(24), relOrigin.x);
    assertEquals(px(30), relOrigin.y);

    // Paint check: shifted position has blue pixel, original unshifted position is white
    final BufferedImage img = paintRoot(root, 450, 400);
    assertTrue(hasNonWhitePixel(img, relOrigin.x + 2, relOrigin.y + 2, relOrigin.x + 10, relOrigin.y + 10),
        "Shifted inline child should paint at offset coordinates");
    assertFalse(hasNonWhitePixel(img, px(30) + 2, 2, px(30) + 12, 10),
        "Original unshifted slot should not contain painted inline child");

    // HitTest at shifted coordinates hits relBlockChild
    final RenderableSpot shiftedSpot = root.hitTest(relOrigin.x + 4, relOrigin.y + 4);
    assertNotNull(shiftedSpot);
    assertTrue(isAncestorOrSelf(elem(doc, "relBlockChild"), (Node) shiftedSpot.renderable.getModelNode()),
        "Hit test at shifted coords should hit relBlockChild, got " + shiftedSpot.renderable.getModelNode());

    // Multi-line fragments on both lines receive the offset
    final BaseElementRenderable m1 = renderable(doc, "m1");
    final BaseElementRenderable m2 = renderable(doc, "m2");
    final Point m1Origin = m1.getOriginRelativeTo(root);
    final Point m2Origin = m2.getOriginRelativeTo(root);
    assertTrue(m2Origin.y > m1Origin.y, "m2 should wrap to second line");
    assertEquals(px(20), m1Origin.x);
    assertEquals(px(20), m2Origin.x);
    assertTrue(hasNonWhitePixel(img, m2Origin.x + 2, m2Origin.y + 2, m2Origin.x + 12, m2Origin.y + 10),
        "Second-line fragment of relative inline should paint at shifted coordinates");
  }

  @Test
  void positionedInlineEstablishesContainingBlockIncludingNestedPaddingEmptyAndInnerBlocks() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div style='width:400px;'>"
        // 1. Relative inline with padding + offset containing abs children
        + "  <span id='relSpan' style='position:relative; left:16px; top:12px; padding:4px;'>"
        + "    <span style='display:inline-block; width:80px; height:20px;'></span>"
        + "    <div id='absZero' style='position:absolute; left:0; top:0; width:10px; height:10px;'></div>"
        + "    <div id='absCorner' style='position:absolute; right:0; bottom:0; width:10px; height:10px;'></div>"
        + "    <div id='absPct' style='position:absolute; left:0; top:0; width:50%; height:50%;'></div>"
        + "    <span id='absStatic' style='position:absolute; width:10px; height:10px;'></span>"
        + "    <span style='display:inline-block; width:30px; height:16px;'>"
        + "      <div id='absInIb' style='position:absolute; left:2px; top:3px; width:8px; height:8px;'></div>"
        + "    </span>"
        + "  </span>"
        + "</div>"
        // 2. Empty positioned inline
        + "<div style='width:400px; margin-top:20px;'>"
        + "  <span style='display:inline-block; width:50px; height:16px;'></span>"
        + "  <span id='emptyRel' style='position:relative; left:10px; top:6px;'>"
        + "    <div id='absInEmpty' style='position:absolute; left:0; top:0; width:12px; height:12px;'></div>"
        + "  </span>"
        + "</div>"
        // 3. Nested positioned inlines
        + "<div style='width:400px; margin-top:20px;'>"
        + "  <span id='outerRel' style='position:relative; left:10px; top:8px;'>"
        + "    <span id='innerRel' style='position:relative; left:14px; top:6px;'>"
        + "      <span style='display:inline-block; width:60px; height:18px;'></span>"
        + "      <div id='absNested' style='position:absolute; left:4px; top:2px; width:10px; height:10px;'></div>"
        + "    </span>"
        + "  </span>"
        + "</div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 500, 500, false);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RPositionedInline relSpan = assertInstanceOf(RPositionedInline.class, elem(doc, "relSpan").getUINode());
    final BaseElementRenderable absZero = renderable(doc, "absZero");
    assertEquals(0, absZero.getX());
    assertEquals(0, absZero.getY());
    final Point absZeroInRoot = absZero.getOriginRelativeTo(root);
    assertEquals(relSpan.getVisualX(), absZeroInRoot.x);
    assertEquals(relSpan.getVisualY(), absZeroInRoot.y);

    final BaseElementRenderable absCorner = renderable(doc, "absCorner");
    assertEquals(relSpan.getWidth() - px(10), absCorner.getX());
    assertEquals(relSpan.getHeight() - px(10), absCorner.getY());

    final BaseElementRenderable absPct = renderable(doc, "absPct");
    assertEquals(HtmlValues.getPixelSize("50%", null, 0, relSpan.getWidth()), absPct.getWidth());
    assertEquals(HtmlValues.getPixelSize("50%", null, 0, relSpan.getHeight()), absPct.getHeight());

    final BaseElementRenderable absStatic = renderable(doc, "absStatic");
    assertTrue(absStatic.getX() >= px(4) + px(80), "Static abs inside relSpan should sit after 80px inline-block");

    final BaseElementRenderable absInIb = renderable(doc, "absInIb");
    assertEquals(px(2), absInIb.getX());
    assertEquals(px(3), absInIb.getY());

    final RPositionedInline emptyRel = assertInstanceOf(RPositionedInline.class, elem(doc, "emptyRel").getUINode());
    final BaseElementRenderable absInEmpty = renderable(doc, "absInEmpty");
    assertEquals(emptyRel.getOriginRelativeTo(root).x, absInEmpty.getOriginRelativeTo(root).x);
    assertEquals(emptyRel.getOriginRelativeTo(root).y, absInEmpty.getOriginRelativeTo(root).y);

    final RPositionedInline outerRel = assertInstanceOf(RPositionedInline.class, elem(doc, "outerRel").getUINode());
    final RPositionedInline innerRel = assertInstanceOf(RPositionedInline.class, elem(doc, "innerRel").getUINode());
    assertEquals(px(10) + px(14), innerRel.getRelativeOffsetX());
    assertEquals(px(8) + px(6), innerRel.getRelativeOffsetY());
    final BaseElementRenderable absNested = renderable(doc, "absNested");
    final Point nestedInRoot = absNested.getOriginRelativeTo(root);
    final Point innerRelInRoot = innerRel.getOriginRelativeTo(root);
    assertEquals(innerRelInRoot.x + px(4), nestedInRoot.x);
    assertEquals(innerRelInRoot.y + px(2), nestedInRoot.y);
    assertEquals(outerRel.getRelativeOffsetX(), px(10));
  }

  @Test
  void displayBlockificationTurnsInlineTableIntoRTableAndCommonWidgetLayoutHandlesInlineBlock() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div style='position:relative; width:300px; height:200px;'>"
        + "  <div id='absTbl' style='display:inline-table; position:absolute; left:10px; top:10px;'>"
        + "    <div style='display:table-row;'>"
        + "      <div id='c1' style='display:table-cell; width:40px; height:20px;'></div>"
        + "      <div id='c2' style='display:table-cell; width:50px; height:20px;'></div>"
        + "    </div>"
        + "  </div>"
        + "  <div id='fltTbl' style='display:inline-table; float:left;'>"
        + "    <div style='display:table-row;'>"
        + "      <div style='display:table-cell; width:40px; height:20px;'></div>"
        + "      <div style='display:table-cell; width:40px; height:20px;'></div>"
        + "    </div>"
        + "  </div>"
        + "  <input id='ibInput' type='text' value='ok' style='display:inline-block; width:70px; height:22px;'>"
        + "</div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 400, 300, false);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RTable absTbl = assertInstanceOf(RTable.class, elem(doc, "absTbl").getUINode(),
        "display:inline-table with position:absolute should blockify to RTable");
    assertEquals(px(40) + px(50), absTbl.getWidth());
    assertTrue(renderable(doc, "c2").getX() >= renderable(doc, "c1").getX() + renderable(doc, "c1").getWidth(),
        "Table cells inside blockified RTable should lay out horizontally");

    final RTable fltTbl = assertInstanceOf(RTable.class, elem(doc, "fltTbl").getUINode(),
        "display:inline-table with float:left should blockify to RTable");
    assertEquals(px(80), fltTbl.getWidth());

    final RUIControl ibInput = assertInstanceOf(RUIControl.class, elem(doc, "ibInput").getUINode());
    assertEquals(px(70), ibInput.getWidth());
  }

  @Test
  void positionStickyRecognizedAcrossCascadeAndInFlowContainingBlock() throws Exception {
    final String html = "<html><head><style>"
        + ".s { position: sticky; }"
        + ".overridden { position: sticky; }"
        + "#ov { position: relative; }"
        + ".imp { position: sticky !important; }"
        + "#impTarget { position: relative; }"
        + ".inh { position: inherit; }"
        + "</style></head><body style='margin:0'>"
        + "<div id='inlineSticky' style='position:sticky; width:100px; height:20px; margin:0 auto;'>"
        + "  <div id='absInSticky' style='position:absolute; left:5px; top:4px; width:10px; height:10px;'></div>"
        + "</div>"
        + "<div id='sheetSticky' class='s'>"
        + "  <div id='inhSticky' class='inh'></div>"
        + "</div>"
        + "<div id='ov' class='overridden'></div>"
        + "<div id='impTarget' class='imp'></div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 400, 300, false);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final HTMLElementImpl inlineSticky = elem(doc, "inlineSticky");
    assertEquals(RenderState.POSITION_STICKY, inlineSticky.getRenderState().getPosition());
    assertEquals("sticky", inlineSticky.getCurrentStyle().getPosition());
    assertEquals("sticky", inlineSticky.getCurrentStyle().getPropertyValue("position"));
    assertEquals("sticky", inlineSticky.getStyle().getPosition());
    assertEquals("sticky", inlineSticky.getStyle().getPropertyValue("position"));

    final RBlock inlineStickyBox = assertInstanceOf(RBlock.class, inlineSticky.getUINode());
    assertEquals((400 - px(100)) / 2, inlineStickyBox.getMarginLeft(), "Sticky stays in flow and respects margin:0 auto");
    final BaseElementRenderable absInSticky = renderable(doc, "absInSticky");
    assertEquals(px(5), absInSticky.getX(), "Sticky acts as containing block for abs child");
    assertEquals(px(4), absInSticky.getY());

    final HTMLElementImpl sheetSticky = elem(doc, "sheetSticky");
    assertEquals(RenderState.POSITION_STICKY, sheetSticky.getRenderState().getPosition());
    assertEquals("sticky", sheetSticky.getCurrentStyle().getPosition());

    final HTMLElementImpl inhSticky = elem(doc, "inhSticky");
    assertEquals(RenderState.POSITION_STICKY, inhSticky.getRenderState().getPosition());
    assertEquals("sticky", inhSticky.getCurrentStyle().getPosition());

    final HTMLElementImpl ov = elem(doc, "ov");
    assertEquals(RenderState.POSITION_RELATIVE, ov.getRenderState().getPosition());

    final HTMLElementImpl impTarget = elem(doc, "impTarget");
    assertEquals(RenderState.POSITION_STICKY, impTarget.getRenderState().getPosition());
  }

  @Test
  void positionStickySticksToViewportAndClampsToContainingBlockOnScroll() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='scroller' style='overflow:auto; width:240px; height:120px;'>"
        + "  <div style='height:40px;'></div>"
        + "  <div id='cb' style='height:140px;'>"
        + "    <div style='height:20px;'></div>"
        + "    <div id='stickyBox' style='position:sticky; top:10px; height:30px;'></div>"
        + "    <div style='height:90px;'></div>"
        + "  </div>"
        + "  <div style='height:200px;'></div>"
        + "</div>"
        + "</body></html>";

    final RBlock root = layoutRoot(html, 400, 400, false);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RBlock scroller = assertInstanceOf(RBlock.class, renderable(doc, "scroller"));
    final RBlock stickyBox = assertInstanceOf(RBlock.class, renderable(doc, "stickyBox"));
    assertTrue(scroller.hasVScrollBar());

    // Initial flow Y relative to scroller = 40 + 20 = px(60) (> top: px(10)) -> offset 0
    assertEquals(px(60), stickyBox.getOriginRelativeTo(scroller).y);

    // Scroll down by 80 device px: flow Y becomes px(60) - 80, sticky top = px(10),
    // cb bottom = px(40) + px(140) - 80 = px(180) - 80 (plenty of room) -> sticks at px(10).
    assertTrue(scroller.scrollVerticalTo(scroller.bodyLayout.getY() - 80));
    assertEquals(px(10), stickyBox.getOriginRelativeTo(scroller).y,
        "Sticky element should stick at top:10px from scrollport top");

    // Scroll far past containing block bottom: sticky clamps so margin-box bottom <= cb bottom.
    assertTrue(scroller.scrollVerticalTo(scroller.bodyLayout.getY() - 250));
    final RBlock cb = assertInstanceOf(RBlock.class, renderable(doc, "cb"));
    final int cbBottomInScroller = cb.getOriginRelativeTo(scroller).y + cb.getHeight();
    final int stickyBottomInScroller = stickyBox.getOriginRelativeTo(scroller).y + stickyBox.getHeight();
    assertEquals(cbBottomInScroller, stickyBottomInScroller,
        "Sticky element should clamp to its containing block bottom when scrolled past");
  }

  @Test
  void fixedStaticPositionOnFirstLayoutWithActiveRootScrollbars() throws Exception {
    final String tallHtml = "<html><head><style>"
        + "body { margin: 0; padding: 50px; background: #ffffff; }"
        + ".wrapper { width: 860px; margin: 0 auto; }"
        + "header { width: 270px; float: left; position: fixed; background: #0000ff; height: 120px; }"
        + "section { width: 500px; float: right; height: 1400px; }"
        + "</style></head><body>"
        + "<div id='wrapper' class='wrapper'>"
        + "<header id='hdr'></header>"
        + "<section id='sec'></section>"
        + "</div></body></html>";

    // 1a. First layout with OVERFLOW_SCROLL (matching HtmlBlockPanel defaults)
    final RBlock scrollRoot = layoutRoot(tallHtml, 1200, 600,
        RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_SCROLL);
    assertFixedHeaderOnFirstLayout(scrollRoot, "OVERFLOW_SCROLL");

    // 1b. First layout with OVERFLOW_AUTO overflowing vertically via a floated sibling
    final RBlock autoRoot = layoutRoot(tallHtml, 1200, 600,
        RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_AUTO);
    assertFixedHeaderOnFirstLayout(autoRoot, "OVERFLOW_AUTO");

    // 2. First layout with horizontal scrollbar active
    final String wideHtml = "<html><head><style>"
        + "body { margin: 0; padding: 20px; background: #ffffff; }"
        + "#hdrH { position: fixed; width: 100px; height: 40px; background: #0000ff; }"
        + "</style></head><body>"
        + "<div id='hdrH'></div>"
        + "</body></html>";
    final RBlock hScrollRoot = layoutRoot(wideHtml, 600, 400,
        RenderState.OVERFLOW_SCROLL, RenderState.OVERFLOW_AUTO);
    assertTrue(hScrollRoot.hasHScrollBar(), "Root should have horizontal scrollbar under OVERFLOW_SCROLL");
    final HTMLDocumentImpl hDoc = (HTMLDocumentImpl) hScrollRoot.getModelNode();
    final BaseElementRenderable hdrH = renderable(hDoc, "hdrH");
    assertEquals(px(20), hdrH.getX(), "Fixed header X on first layout with hscroll must not include sentinel offset");
    assertEquals(px(20), hdrH.getY(), "Fixed header Y on first layout with hscroll must not include sentinel offset");

    // 3a. Scroll preservation across relayout
    final HTMLDocumentImpl autoDoc = (HTMLDocumentImpl) autoRoot.getModelNode();
    assertTrue(autoRoot.scrollVerticalTo(autoRoot.bodyLayout.getY() - 80));
    autoRoot.invalidateLayoutUpTree();
    autoRoot.layout(1200, 600, true, true, null, false);
    assertEquals(-80, autoRoot.bodyLayout.getY(), "Vertical scroll offset should be preserved on relayout");
    final BaseElementRenderable autoHdrScrolled = renderable(autoDoc, "hdr");
    assertEquals(px(50) - 80, autoHdrScrolled.getY(),
        "Fixed header static Y should reflect preserved vertical scroll offset");

    // 3b. Single-axis scrollbar removal resets the cleared axis before positionDelayed()
    final String wideTallHtml = "<html><head><style>"
        + "html { overflow: visible; }"
        + "body { margin: 0; padding: 50px; background: #ffffff; }"
        + ".wrapper { width: 1500px; margin: 0 auto; }"
        + "header { width: 270px; float: left; position: fixed; background: #0000ff; height: 120px; }"
        + "section { width: 1000px; float: right; height: 1400px; }"
        + "</style></head><body>"
        + "<div id='wrapper' class='wrapper'>"
        + "<header id='hdr'></header>"
        + "<section id='sec'></section>"
        + "</div></body></html>";
    final RBlock bothRoot = layoutRoot(wideTallHtml, 1000, 600,
        RenderState.OVERFLOW_AUTO, RenderState.OVERFLOW_SCROLL);
    final HTMLDocumentImpl bothDoc = (HTMLDocumentImpl) bothRoot.getModelNode();
    assertTrue(bothRoot.hasHScrollBar(), "Root should have horizontal scrollbar at narrow width");
    assertTrue(bothRoot.hasVScrollBar(), "Root should have vertical scrollbar at short height");
    assertTrue(bothRoot.scrollHorizontalTo(bothRoot.bodyLayout.getX() - 60));
    assertTrue(bothRoot.scrollVerticalTo(bothRoot.bodyLayout.getY() - 80));
    bothRoot.invalidateLayoutDeep();
    bothRoot.layout(1800, 600, true, true, null, false);
    assertFalse(bothRoot.hasHScrollBar(), "Horizontal scrollbar should disappear at wider width");
    assertTrue(bothRoot.hasVScrollBar(), "Vertical scrollbar should remain at short height");
    assertEquals(0, bothRoot.bodyLayout.getX(), "Cleared horizontal axis should reset bodyLayout.x to 0");
    assertEquals(-80, bothRoot.bodyLayout.getY(), "Active vertical axis should preserve bodyLayout.y");
    final RBlock bothWrapper = assertInstanceOf(RBlock.class, renderable(bothDoc, "wrapper"));
    final BaseElementRenderable bothHdr = renderable(bothDoc, "hdr");
    final int expectedBothX = bothWrapper.getOriginRelativeTo(bothRoot).x + bothWrapper.bodyLayout.getX();
    assertEquals(expectedBothX, bothHdr.getX(),
        "Fixed header X should use reset horizontal offset 0 rather than stale scroll");
    assertEquals(px(50) - 80, bothHdr.getY(),
        "Fixed header Y should reflect preserved vertical scroll offset");
  }

  private static void assertFixedHeaderOnFirstLayout(final RBlock root, final String label) {
    assertTrue(root.hasVScrollBar(), label + ": root should have vertical scrollbar");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock wrapper = assertInstanceOf(RBlock.class, renderable(doc, "wrapper"));
    final BaseElementRenderable hdr = renderable(doc, "hdr");
    final int expectedX = wrapper.getOriginRelativeTo(root).x + wrapper.bodyLayout.getX();
    final int expectedY = px(50);
    assertEquals(expectedX, hdr.getX(), label + ": fixed header X on first layout");
    assertEquals(expectedY, hdr.getY(), label + ": fixed header Y on first layout");

    final BufferedImage img = paintRoot(root, 1200, 600);
    assertTrue(hasNonWhitePixel(img, hdr.getX() + 2, hdr.getY() + 2, hdr.getX() + 20, hdr.getY() + 20),
        label + ": fixed header should paint inside its expected on-screen rectangle");

    final RenderableSpot spot = root.hitTest(hdr.getX() + 10, hdr.getY() + 10);
    assertNotNull(spot, label + ": hitTest on fixed header should succeed");
    assertTrue(isAncestorOrSelf(elem(doc, "hdr"), (Node) spot.renderable.getModelNode()),
        label + ": hitTest should hit #hdr, got " + spot.renderable.getModelNode());
  }
}
