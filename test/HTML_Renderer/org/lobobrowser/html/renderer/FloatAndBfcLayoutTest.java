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
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;

class FloatAndBfcLayoutTest {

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

  private static RBlock layoutRoot(final String html, final int viewportW, final int viewportH) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/float-bfc.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    return root;
  }

  private static HTMLDocumentImpl layoutHtml(final String html, final int viewportW, final int viewportH)
      throws Exception {
    return (HTMLDocumentImpl) layoutRoot(html, viewportW, viewportH).getModelNode();
  }

  private static BaseElementRenderable element(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    final UINode ui = el.getUINode();
    return assertInstanceOf(BaseElementRenderable.class, ui, "UINode for #" + id);
  }

  private static RBlock rblock(final HTMLDocumentImpl doc, final String id) {
    return assertInstanceOf(RBlock.class, element(doc, id), "Expected RBlock for #" + id);
  }

  private static RTable rtable(final HTMLDocumentImpl doc, final String id) {
    return assertInstanceOf(RTable.class, element(doc, id), "Expected RTable for #" + id);
  }

  private static RFlex rflex(final HTMLDocumentImpl doc, final String id) {
    return assertInstanceOf(RFlex.class, element(doc, id), "Expected RFlex for #" + id);
  }

  private static Point originIn(final BoundableRenderable child, final RCollection ancestor) {
    return child.getOriginRelativeTo(ancestor);
  }

  @Test
  void flowRootCascadeStylesAndMarginBoundary() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
        + ":root { --fr: flow-root; }"
        + "#sheet { display: flow-root; }"
        + "#overridden { display: flow-root; display: block; }"
        + "#importantFr { display: flow-root !important; }"
        + "#importantFr { display: block; }"
        + "#varFr { display: var(--fr); }"
        + "#inheritParent { display: flow-root; }"
        + "#inheritChild { display: inherit; }"
        + "</style></head><body style='margin:0'>"
        + "<div id='sheet'><div id='sheetFloat' style='float:left; width:40px; height:80px;'></div></div>"
        + "<div id='afterSheet' style='height:20px;'></div>"
        + "<div id='inlineFr' style='display:flow-root;'>"
        + "  <div id='inlineChild' style='margin-top:24px; margin-bottom:24px; height:20px;'></div>"
        + "</div>"
        + "<div id='overridden' style='display:block;'><div style='float:left; width:20px; height:60px;'></div></div>"
        + "<div id='importantFr'><div style='float:left; width:20px; height:50px;'></div></div>"
        + "<div id='varFr'><div style='float:left; width:20px; height:70px;'></div></div>"
        + "<div id='inheritParent'><div id='inheritChild'><div style='float:left; width:20px; height:30px;'></div></div></div>"
        + "</body></html>",
        600, 600);

    final HTMLElementImpl sheetEl = (HTMLElementImpl) doc.getElementById("sheet");
    final HTMLElementImpl inlineEl = (HTMLElementImpl) doc.getElementById("inlineFr");
    final HTMLElementImpl overriddenEl = (HTMLElementImpl) doc.getElementById("overridden");
    final HTMLElementImpl importantEl = (HTMLElementImpl) doc.getElementById("importantFr");
    final HTMLElementImpl varEl = (HTMLElementImpl) doc.getElementById("varFr");
    final HTMLElementImpl inheritEl = (HTMLElementImpl) doc.getElementById("inheritChild");

    assertEquals(RenderState.DISPLAY_FLOW_ROOT, sheetEl.getRenderState().getDisplay());
    assertEquals("flow-root", sheetEl.getCurrentStyle().getDisplay());
    assertEquals("flow-root", sheetEl.getCurrentStyle().getPropertyValue("display"));
    assertEquals("flow-root", inlineEl.getStyle().getDisplay());
    assertEquals("flow-root", inlineEl.getStyle().getPropertyValue("display"));
    assertEquals(RenderState.DISPLAY_BLOCK, overriddenEl.getRenderState().getDisplay());
    assertEquals(RenderState.DISPLAY_FLOW_ROOT, importantEl.getRenderState().getDisplay());
    assertEquals(RenderState.DISPLAY_FLOW_ROOT, varEl.getRenderState().getDisplay());
    assertEquals(RenderState.DISPLAY_FLOW_ROOT, inheritEl.getRenderState().getDisplay());

    final RBlock sheet = rblock(doc, "sheet");
    final RBlock afterSheet = rblock(doc, "afterSheet");
    assertEquals(px(80), sheet.getHeight(), "display:flow-root should contain its floated child");
    assertEquals(px(80), afterSheet.getY(), "Sibling after flow-root should start below contained float");
    assertEquals(0, afterSheet.getX(), "Float inside flow-root must not leak to following sibling");

    final RBlock inlineFr = rblock(doc, "inlineFr");
    final RBlock inlineChild = rblock(doc, "inlineChild");
    assertTrue(inlineFr.isMarginBoundary(), "display:flow-root should be a margin boundary");
    assertEquals(px(24), inlineChild.getMarginTop());
    assertEquals(px(24), inlineChild.getMarginBottom());
    assertEquals(px(24) + px(20) + px(24), inlineFr.getHeight());

    assertEquals(0, rblock(doc, "overridden").getHeight(), "Overridden flow-root should behave as block and not contain float");
    assertEquals(px(50), rblock(doc, "importantFr").getHeight());
    assertEquals(px(70), rblock(doc, "varFr").getHeight());
    assertEquals(px(30), rblock(doc, "inheritChild").getHeight());
  }

  @Test
  void bfcContainersContainDirectNestedAndRelativeExportedFloats() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        // inline-block containing a float
        + "<div id='ibWrap'>"
        + "  <span id='ib' style='display:inline-block; width:100px;'>"
        + "    <div style='float:left; width:40px; height:90px;'></div>"
        + "  </span>"
        + "</div>"
        + "<div id='afterIb' style='height:10px;'></div>"
        // Flex items containing direct, nested non-BFC, and position:relative non-BFC exported floats
        + "<div id='flex' style='display:flex; align-items:flex-start; width:400px;'>"
        + "  <div id='fiDirect' style='width:100px;'><div style='float:left; width:40px; height:60px;'></div></div>"
        + "  <div id='fiNested' style='width:100px;'><div><div style='float:left; width:40px; height:80px;'></div></div></div>"
        + "  <div id='fiRel' style='width:100px;'><div style='position:relative;'><div style='float:left; width:40px; height:110px;'></div></div></div>"
        + "</div>"
        // overflow:hidden containing a float inside a position:relative non-BFC child
        + "<div id='ovRel' style='overflow:hidden; width:200px;'>"
        + "  <div style='position:relative;'><div style='float:left; width:40px; height:75px;'></div></div>"
        + "</div>"
        // table-caption containing a float
        + "<table cellpadding='0' cellspacing='0' border='0'><tr><td>x</td></tr>"
        + "  <caption id='cap'><div style='float:left; width:40px; height:55px;'></div></caption>"
        + "</table>"
        + "</body></html>",
        800, 800);

    final BaseElementRenderable ib = element(doc, "ib");
    assertEquals(px(90), ib.getHeight(), "inline-block should contain its floated child");
    assertEquals(0, rblock(doc, "afterIb").getX(), "Float inside inline-block must not leak");

    assertEquals(px(60), rblock(doc, "fiDirect").getHeight(), "Flex item should contain direct float");
    assertEquals(px(80), rblock(doc, "fiNested").getHeight(), "Flex item should contain nested non-BFC float");
    assertEquals(px(110), rblock(doc, "fiRel").getHeight(), "Flex item should contain float exported from position:relative child");
    assertEquals(px(110), rflex(doc, "flex").getHeight(), "Flex container should reflect tallest flex item containing float");

    assertEquals(px(75), rblock(doc, "ovRel").getHeight(), "overflow:hidden BFC should expand for float inside position:relative child");
    assertEquals(px(55), rblock(doc, "cap").getHeight(), "table-caption should contain its floated child");
  }

  @Test
  void htmlRootElementContainsFloats() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='float:left; width:50px; height:120px;'></div>"
        + "</body></html>",
        600, 400);

    final RBlock htmlBlock = assertInstanceOf(RBlock.class, ((HTMLElementImpl) doc.getDocumentElement()).getUINode());
    assertEquals(px(120), htmlBlock.getHeight(), "<html> root element should be a float limit and contain floats");
  }

  @Test
  void bfcBlocksSizeAndPositionBesideFloatOrDropAtXZero() throws Exception {
    final int containerW = 300;
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='c1' style='width:" + containerW + "px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='autoOv' style='overflow:hidden; height:30px;'></div>"
        + "  <div id='autoFr' style='display:flow-root; height:20px;'></div>"
        + "</div>"
        + "<div id='c2' style='width:" + containerW + "px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='wideOv' style='overflow:hidden; width:250px; height:30px;'></div>"
        + "</div>"
        + "<div id='c3' style='width:" + containerW + "px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='wideFr' style='display:flow-root; width:250px; height:30px;'></div>"
        + "</div>"
        + "<div id='c4' style='width:" + containerW + "px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='wideFlex' style='display:flex; width:250px; height:30px;'></div>"
        + "</div>"
        + "<div id='c5' style='width:" + containerW + "px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <table id='wideTbl' cellpadding='0' cellspacing='0' border='0' style='width:250px;'><tr><td style='height:30px;'></td></tr></table>"
        + "</div>"
        + "</body></html>",
        600, 800);

    final RBlock c1 = rblock(doc, "c1");
    final RBlock autoOv = rblock(doc, "autoOv");
    final RBlock autoFr = rblock(doc, "autoFr");
    assertEquals(px(100), autoOv.getX());
    assertEquals(0, autoOv.getY());
    assertEquals(px(containerW) - px(100), autoOv.getWidth());
    assertEquals(px(100), autoFr.getX());
    assertEquals(px(30), autoFr.getY());
    assertEquals(px(containerW) - px(100), autoFr.getWidth());
    assertFalse(autoOv.getX() < originIn(autoOv, c1).x - px(100));

    final RBlock wideOv = rblock(doc, "wideOv");
    assertEquals(0, wideOv.getX(), "Dropped overflow:hidden BFC must reset X to 0");
    assertEquals(px(60), wideOv.getY());

    final RBlock wideFr = rblock(doc, "wideFr");
    assertEquals(0, wideFr.getX(), "Dropped display:flow-root BFC must reset X to 0");
    assertEquals(px(60), wideFr.getY());

    final RFlex wideFlex = rflex(doc, "wideFlex");
    assertEquals(0, wideFlex.getX(), "Dropped flex BFC must reset X to 0");
    assertEquals(px(60), wideFlex.getY());

    final RTable wideTbl = rtable(doc, "wideTbl");
    assertEquals(0, wideTbl.getX(), "Dropped table BFC must reset X to 0");
    assertEquals(px(60), wideTbl.getY());
  }

  @Test
  void bfcStepsToFirstClearYAndNotPastAllFloats() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        // Two left floats: tall 100x100, short 100x40 in 300px container
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:100px;'></div>"
        + "  <div style='float:left; width:100px; height:40px;'></div>"
        + "  <div id='stepLeft' style='overflow:hidden; width:180px; height:20px;'></div>"
        + "</div>"
        // Tall left float 100x100 + short right float 100x40 in 300px container
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:100px;'></div>"
        + "  <div style='float:right; width:100px; height:40px;'></div>"
        + "  <div id='stepBoth' style='display:flow-root; width:180px; height:20px;'></div>"
        + "</div>"
        + "</body></html>",
        600, 600);

    final RBlock stepLeft = rblock(doc, "stepLeft");
    assertEquals(px(100), stepLeft.getX(), "Should sit beside the taller left float");
    assertEquals(px(40), stepLeft.getY(), "Should stop at y=40 where short float ends, not y=100");

    final RBlock stepBoth = rblock(doc, "stepBoth");
    assertEquals(px(100), stepBoth.getX(), "Should sit beside the taller left float");
    assertEquals(px(40), stepBoth.getY(), "Should stop at y=40 where short right float ends, not y=100");
  }

  @Test
  void droppedFlexAndTableRelayoutAtWiderAvailableWidth() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        // Wrapping flex container: min-width:220px won't fit beside 100px float in 300px container
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:50px;'></div>"
        + "  <div id='flexWrap' style='display:flex; flex-wrap:wrap; min-width:220px;'>"
        + "    <div style='width:140px; height:20px;'></div>"
        + "    <div style='width:140px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        // Table with two 130px cells: min-width 260px > 200px band beside 100px float -> drops and gets full 300px
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:50px;'></div>"
        + "  <table id='tblRelayout' cellpadding='0' cellspacing='0' border='0'>"
        + "    <tr>"
        + "      <td><div style='width:130px; height:20px;'></div></td>"
        + "      <td><div style='width:130px; height:20px;'></div></td>"
        + "    </tr>"
        + "  </table>"
        + "</div>"
        + "</body></html>",
        600, 600);

    final RFlex flexWrap = rflex(doc, "flexWrap");
    assertEquals(0, flexWrap.getX());
    assertEquals(px(50), flexWrap.getY());
    assertEquals(px(300), flexWrap.getWidth(), "Dropped wrapping flex should re-layout at full 300px width");
    assertEquals(px(20), flexWrap.getHeight(), "Two 140px items should fit on a single 20px row at 300px width");

    final RTable tbl = rtable(doc, "tblRelayout");
    assertEquals(0, tbl.getX());
    assertEquals(px(50), tbl.getY());
    assertEquals(px(130) + px(130), tbl.getWidth());
    assertEquals(px(20), tbl.getHeight());
  }

  @Test
  void percentageWidthsResolveAgainstContainingBlockBesideFloats() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        // 50% of 300px = 150px fits beside 100px float
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='fitPct' style='overflow:hidden; width:50%; height:20px;'></div>"
        + "</div>"
        // 80% of 300px = 240px does not fit beside 100px float -> drops below at x=0, width=240px
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='dropPct' style='overflow:hidden; width:80%; height:20px;'></div>"
        + "</div>"
        // Flex 50% / 80%
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='flexFitPct' style='display:flex; width:50%; height:20px;'></div>"
        + "</div>"
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='flexDropPct' style='display:flex; width:80%; height:20px;'></div>"
        + "</div>"
        // Table 50% / 80%
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <table id='tblFitPct' cellpadding='0' cellspacing='0' border='0' style='width:50%;'><tr><td style='height:20px;'></td></tr></table>"
        + "</div>"
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <table id='tblDropPct' cellpadding='0' cellspacing='0' border='0' style='width:80%;'><tr><td style='height:20px;'></td></tr></table>"
        + "</div>"
        + "</body></html>",
        600, 800);

    final RBlock fitPct = rblock(doc, "fitPct");
    assertEquals(px(100), fitPct.getX());
    assertEquals(0, fitPct.getY());
    assertEquals(px(150), fitPct.getWidth());

    final RBlock dropPct = rblock(doc, "dropPct");
    assertEquals(0, dropPct.getX());
    assertEquals(px(60), dropPct.getY());
    assertEquals(px(240), dropPct.getWidth());

    final RFlex flexFitPct = rflex(doc, "flexFitPct");
    assertEquals(px(100), flexFitPct.getX());
    assertEquals(0, flexFitPct.getY());
    assertEquals(px(150), flexFitPct.getWidth());

    final RFlex flexDropPct = rflex(doc, "flexDropPct");
    assertEquals(0, flexDropPct.getX());
    assertEquals(px(60), flexDropPct.getY());
    assertEquals(px(240), flexDropPct.getWidth());

    final RTable tblFitPct = rtable(doc, "tblFitPct");
    assertEquals(px(100), tblFitPct.getX());
    assertEquals(0, tblFitPct.getY());
    assertEquals(px(150), tblFitPct.getWidth());

    final RTable tblDropPct = rtable(doc, "tblDropPct");
    assertEquals(0, tblDropPct.getX());
    assertEquals(px(60), tblDropPct.getY());
    assertEquals(px(240), tblDropPct.getWidth());
  }

  @Test
  void fullWidthFloatAndLowerWiderFloatAvoidance() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        // Full-width float leaves 0px band: empty BFC drops below float and gets full width
        + "<div style='width:200px; overflow:hidden;'>"
        + "  <div style='float:left; width:200px; height:40px;'></div>"
        + "  <div id='emptyBfc' style='overflow:hidden;'></div>"
        + "</div>"
        // Lower wider float overlapping the vertical span of a BFC block
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:80px; height:30px;'></div>"
        + "  <div style='float:left; clear:left; width:160px; height:40px;'></div>"
        + "  <div id='spanBfc' style='overflow:hidden; width:180px; height:60px;'></div>"
        + "</div>"
        + "</body></html>",
        600, 600);

    final RBlock emptyBfc = rblock(doc, "emptyBfc");
    assertEquals(0, emptyBfc.getX());
    assertEquals(px(40), emptyBfc.getY());
    assertEquals(px(200), emptyBfc.getWidth());

    final RBlock spanBfc = rblock(doc, "spanBfc");
    assertEquals(px(70), spanBfc.getY(), "Should avoid overlapping the lower wider float (at y=30..70)");
    assertEquals(0, spanBfc.getX(), "Should not stay offset when it drops below or clears");
  }

  @Test
  void clearRightDoesNotClearLeftFloatAndClearLeftWorksOnTableAndFlex() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:80px; height:100px;'></div>"
        + "  <div style='float:right; width:80px; height:40px;'></div>"
        + "  <div id='clearRightBfc' style='display:flow-root; clear:right; width:120px; height:20px;'></div>"
        + "</div>"
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:80px; height:60px;'></div>"
        + "  <table id='clearLeftTbl' cellpadding='0' cellspacing='0' border='0' style='clear:left; width:100px;'><tr><td style='height:20px;'></td></tr></table>"
        + "</div>"
        + "<div style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:80px; height:60px;'></div>"
        + "  <div id='clearLeftFlex' style='display:flex; clear:left; width:100px; height:20px;'></div>"
        + "</div>"
        + "</body></html>",
        600, 600);

    final RBlock clearRightBfc = rblock(doc, "clearRightBfc");
    assertEquals(px(40), clearRightBfc.getY(), "clear:right should stop at right float bottom (40), not left float (100)");
    assertEquals(px(80), clearRightBfc.getX());

    final RTable clearLeftTbl = rtable(doc, "clearLeftTbl");
    assertEquals(px(60), clearLeftTbl.getY(), "clear:left on table should move below left float");
    assertEquals(0, clearLeftTbl.getX());

    final RFlex clearLeftFlex = rflex(doc, "clearLeftFlex");
    assertEquals(px(60), clearLeftFlex.getY(), "clear:left on flex should move below left float");
    assertEquals(0, clearLeftFlex.getX());
  }

  @Test
  void relativeBfcDroppingBelowFloatAndBfcInsideNonBfcWrapper() throws Exception {
    final RBlock root = layoutRoot(
        "<!DOCTYPE html><html><body style='margin:0'>"
        // position:relative BFC dropping below a float
        + "<div id='relWrap' style='position:relative; z-index:0; width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:50px;'></div>"
        + "  <div id='relBfc' style='position:relative; top:10px; left:5px; overflow:hidden; width:250px; height:20px;'></div>"
        + "</div>"
        // BFC nested inside a non-BFC wrapper that inherits outer float
        + "<div id='outer' style='width:300px; overflow:hidden;'>"
        + "  <div style='float:left; width:100px; height:60px;'></div>"
        + "  <div id='nonBfcWrap'>"
        + "    <div id='innerBfc' style='overflow:hidden; width:250px; height:20px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>",
        600, 600);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();
    final RBlock relWrap = rblock(doc, "relWrap");
    final RBlock relBfc = rblock(doc, "relBfc");
    assertEquals(0, relBfc.getX());
    assertEquals(px(50), relBfc.getY());
    // Ensure no duplicate DelayedPair entries for relBfc and verify translated visual origin
    int relCount = 0;
    BoundableRenderable relTranslated = null;
    final java.util.Iterator<? extends Renderable> it = relWrap.bodyLayout.getRenderables(false);
    while (it != null && it.hasNext()) {
      final Renderable r = it.next();
      if (r instanceof PositionedRenderable) {
        final PositionedRenderable pr = (PositionedRenderable) r;
        if (pr.renderable.getModelNode() == relBfc.getModelNode()) {
          relCount++;
          relTranslated = pr.renderable;
        }
      }
    }
    assertEquals(1, relCount, "Relative BFC that retries placement must produce only one PositionedRenderable");
    assertNotNull(relTranslated);
    assertEquals(px(5), relTranslated.getVisualX());
    assertEquals(px(50) + px(10), relTranslated.getVisualY());

    final RBlock innerBfc = rblock(doc, "innerBfc");
    assertEquals(0, innerBfc.getX(), "Nested BFC inside non-BFC wrapper should drop below outer float at x=0");
    assertEquals(px(60), innerBfc.getY(), "Nested BFC inside non-BFC wrapper should drop below outer float at y=60");
  }

  @Test
  void floatingViewportBoundsGetLeftClearYRecursesIntoLeftFloatsOnly() {
    final FloatingViewportBounds left100 = new FloatingViewportBounds(null, true, 0, 80, 100);
    final FloatingViewportBounds right40 = new FloatingViewportBounds(left100, false, 0, 80, 40);
    assertEquals(100, right40.getLeftClearY(0));
    assertEquals(40, right40.getRightClearY(0));

    final FloatingViewportBounds right100 = new FloatingViewportBounds(null, false, 0, 80, 100);
    final FloatingViewportBounds left40 = new FloatingViewportBounds(right100, true, 0, 80, 40);
    assertEquals(40, left40.getLeftClearY(0));
    assertEquals(100, left40.getRightClearY(0));

    final FloatingViewportBounds leftFirst = new FloatingViewportBounds(null, true, 0, 80, 100);
    final FloatingViewportBounds leftSecond = new FloatingViewportBounds(leftFirst, true, 0, 80, 40);
    assertEquals(100, leftSecond.getLeftClearY(0));
  }

  @Test
  void clearLeftClearsEarlierLeftFloatAndIgnoresEarlierRightFloat() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml("""
        <!DOCTYPE html><html><body style='margin:0'>
        <div style='width:300px; overflow:hidden;'>
          <div style='float:left; width:80px; height:100px;'></div>
          <div style='float:right; width:80px; height:40px;'></div>
          <div id='clearEarlierLeft' style='display:flow-root; clear:left; width:120px; height:20px;'></div>
        </div>
        <div style='width:300px; overflow:hidden;'>
          <div style='float:right; width:80px; height:100px;'></div>
          <div style='float:left; width:80px; height:40px;'></div>
          <div id='ignoreEarlierRight' style='display:flow-root; clear:left; width:120px; height:20px;'></div>
        </div>
        </body></html>""",
        600, 600);

    final RBlock clearEarlierLeft = rblock(doc, "clearEarlierLeft");
    assertEquals(px(100), clearEarlierLeft.getY(),
        "clear:left should clear earlier left float (100) even after a later right float (40)");

    final RBlock ignoreEarlierRight = rblock(doc, "ignoreEarlierRight");
    assertEquals(px(40), ignoreEarlierRight.getY(),
        "clear:left should stop at left float bottom (40), not earlier right float (100)");
    assertEquals(0, ignoreEarlierRight.getX());
  }
}
