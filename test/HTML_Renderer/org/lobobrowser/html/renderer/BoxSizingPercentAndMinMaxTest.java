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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLImageElementImpl;
import org.lobobrowser.html.domimpl.ImageEvent;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ImageResponse;

class BoxSizingPercentAndMinMaxTest {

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

  private static int pct(final int percent, final int base) {
    return HtmlValues.getPixelSize(percent + "%", null, 0, base);
  }

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    return (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/box-sizing.html"));
  }

  private static RBlock layoutRoot(final HTMLDocumentImpl doc, final int viewportW, final int viewportH) {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    return root;
  }

  private static HTMLDocumentImpl layoutHtml(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final HTMLDocumentImpl doc = parseHtml(html);
    layoutRoot(doc, viewportW, viewportH);
    return doc;
  }

  private static <T extends UINode> T uiNode(final HTMLDocumentImpl doc, final String id, final Class<T> type) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    final UINode ui = el.getUINode();
    return assertInstanceOf(type, ui, "UINode for #" + id);
  }

  @Test
  void blockPercentageSizesAndMinMaxResolveAgainstContainingBlockContentBox() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='cb' style='width:400px; height:200px; overflow:hidden;'>"
        + "  <div id='cbox' style='width:50%; height:50%; padding:16px; border:8px solid black; margin:8px;'></div>"
        + "  <div id='bbox' style='box-sizing:border-box; width:50%; height:50%; padding:16px; border:8px solid black; margin:8px;'></div>"
        + "  <div id='minClamped' style='width:10%; min-width:50%; height:10%; min-height:50%; padding:12px; border:4px solid black; margin:8px;'></div>"
        + "  <div id='maxClamped' style='width:80%; max-width:50%; height:80%; max-height:50%; padding:12px; border:4px solid black; margin:8px;'></div>"
        + "</div></body></html>",
        1000, 1000);

    final int cbW = px(400);
    final int cbH = px(200);
    final int halfW = pct(50, cbW);
    final int halfH = pct(50, cbH);

    // content-box: 50% of CB = 200x100 content + 2*(16+8+8)=64 outer insets -> 264x164
    final RBlock cbox = uiNode(doc, "cbox", RBlock.class);
    final int cbInsets = 2 * (px(16) + px(8) + px(8));
    assertEquals(halfW + cbInsets, cbox.getWidth());
    assertEquals(halfH + cbInsets, cbox.getHeight());

    // border-box: 50% of CB = 200x100 border-box + 2*8=16 margin -> 216x116
    final RBlock bbox = uiNode(doc, "bbox", RBlock.class);
    final int marginTotal = 2 * px(8);
    assertEquals(halfW + marginTotal, bbox.getWidth());
    assertEquals(halfH + marginTotal, bbox.getHeight());

    // min-width/min-height: 50% of CB + insets
    final RBlock minClamped = uiNode(doc, "minClamped", RBlock.class);
    final int minMaxInsets = 2 * (px(12) + px(4) + px(8));
    assertEquals(halfW + minMaxInsets, minClamped.getWidth());
    assertEquals(halfH + minMaxInsets, minClamped.getHeight());

    // max-width/max-height: 50% of CB + insets
    final RBlock maxClamped = uiNode(doc, "maxClamped", RBlock.class);
    assertEquals(halfW + minMaxInsets, maxClamped.getWidth());
    assertEquals(halfH + minMaxInsets, maxClamped.getHeight());
  }

  @Test
  void blockOverflowAutoScrollbarRelayoutPreservesPercentageAndClampedWidth() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='cb' style='width:400px; height:200px;'>"
        + "  <div id='scroller' style='width:50%; max-width:50%; height:40px; padding:16px; border:8px solid black; margin:8px; overflow-y:auto;'>"
        + "    <div style='height:400px;'></div>"
        + "  </div>"
        + "</div></body></html>",
        1000, 1000);

    final RBlock scroller = uiNode(doc, "scroller", RBlock.class);
    assertTrue(scroller.hasVScrollBar, "Overflowing content should activate vertical scrollbar");
    final int expectedOuterW = pct(50, px(400)) + 2 * (px(16) + px(8) + px(8));
    assertEquals(expectedOuterW, scroller.getWidth());
  }

  @Test
  void flexContainerPercentageSizesResolveAgainstContainingBlockContentBox() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='cb' style='width:400px; height:200px; overflow:hidden;'>"
        + "  <div id='flexCbox' style='display:flex; width:50%; height:50%; padding:16px; border:8px solid black; margin:8px;'></div>"
        + "  <div id='flexBbox' style='display:flex; box-sizing:border-box; width:50%; height:50%; padding:16px; border:8px solid black; margin:8px;'></div>"
        + "  <div id='flexClamped' style='display:flex; width:80%; max-width:50%; height:10%; min-height:50%; padding:12px; border:4px solid black; margin:8px;'></div>"
        + "</div></body></html>",
        1000, 1000);

    final int halfW = pct(50, px(400));
    final int halfH = pct(50, px(200));

    final RFlex flexCbox = uiNode(doc, "flexCbox", RFlex.class);
    final int cboxInsets = 2 * (px(16) + px(8) + px(8));
    assertEquals(halfW + cboxInsets, flexCbox.getWidth());
    assertEquals(halfH + cboxInsets, flexCbox.getHeight());

    final RFlex flexBbox = uiNode(doc, "flexBbox", RFlex.class);
    final int marginTotal = 2 * px(8);
    assertEquals(halfW + marginTotal, flexBbox.getWidth());
    assertEquals(halfH + marginTotal, flexBbox.getHeight());

    final RFlex flexClamped = uiNode(doc, "flexClamped", RFlex.class);
    final int clampInsets = 2 * (px(12) + px(4) + px(8));
    assertEquals(halfW + clampInsets, flexClamped.getWidth());
    assertEquals(halfH + clampInsets, flexClamped.getHeight());
  }

  @Test
  void negativeAndAutoDeclaredSizesAndConstraintsAreIgnored() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='cb' style='width:300px; height:200px;'>"
        + "  <div id='neg' style='width:-40px; height:-20px; min-width:-10px; max-width:-5px; min-height:-10px; max-height:-5px; padding:10px;'>"
        + "    <div style='height:40px;'></div>"
        + "  </div>"
        + "  <div id='autoMinMax' style='width:120px; height:80px; min-width:auto; max-width:auto; min-height:auto; max-height:auto;'></div>"
        + "</div></body></html>",
        800, 600);

    final RBlock neg = uiNode(doc, "neg", RBlock.class);
    assertEquals(px(300), neg.getWidth());
    assertEquals(px(40) + 2 * px(10), neg.getHeight());

    final RBlock autoMinMax = uiNode(doc, "autoMinMax", RBlock.class);
    assertEquals(px(120), autoMinMax.getWidth());
    assertEquals(px(80), autoMinMax.getHeight());
  }

  @Test
  void ruiControlAppliesContentBoxMinMaxWithInsetsBoxSizingPercentagesAndMinPrecedence() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='cb' style='width:400px; height:200px;'>"
        + "  <span id='w1' style='padding:12px; border:4px solid black; margin:8px; min-width:160px; max-width:240px; min-height:80px; max-height:120px;'></span>"
        + "  <span id='w2' style='padding:12px; border:4px solid black; margin:8px; min-width:120px; max-width:80px; min-height:100px; max-height:60px;'></span>"
        + "  <span id='w3' style='box-sizing:border-box; padding:12px; border:4px solid black; margin:8px; min-width:160px; max-width:160px; min-height:120px; max-height:120px;'></span>"
        + "  <span id='w4' style='padding:12px; border:4px solid black; margin:8px; width:50%; height:50%;'></span>"
        + "</div></body></html>");
    layoutRoot(doc, 1000, 1000);

    final StubRenderableContainer container = new StubRenderableContainer(px(400), px(200));
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);

    // 1. Content-box min/max clamping with insets (pref 100x200 -> clamped to 160x120 content + insets)
    final HTMLElementImpl el1 = (HTMLElementImpl) doc.getElementById("w1");
    final RUIControl ctrl1 = new RUIControl(el1, new FixedPrefControl(el1, 100, 200), container, STUB_FRAME_CONTEXT, uac);
    ctrl1.layout(px(400), px(200), false);
    final int insetsEach = 2 * (px(12) + px(4) + px(8));
    assertEquals(px(160) + insetsEach, ctrl1.getWidth());
    assertEquals(px(120) + insetsEach, ctrl1.getHeight());

    // 2. min > max precedence (min wins)
    final HTMLElementImpl el2 = (HTMLElementImpl) doc.getElementById("w2");
    final RUIControl ctrl2 = new RUIControl(el2, new FixedPrefControl(el2, 100, 80), container, STUB_FRAME_CONTEXT, uac);
    ctrl2.layout(px(400), px(200), false);
    assertEquals(px(120) + insetsEach, ctrl2.getWidth());
    assertEquals(px(100) + insetsEach, ctrl2.getHeight());

    // 3. border-box min/max includes border+padding, excludes margin
    final HTMLElementImpl el3 = (HTMLElementImpl) doc.getElementById("w3");
    final RUIControl ctrl3 = new RUIControl(el3, new FixedPrefControl(el3, 50, 50), container, STUB_FRAME_CONTEXT, uac);
    ctrl3.layout(px(400), px(200), false);
    final int marginTotal = 2 * px(8);
    assertEquals(px(160) + marginTotal, ctrl3.getWidth());
    assertEquals(px(120) + marginTotal, ctrl3.getHeight());

    // 4. Percentage width/height resolves against containing block width/height, not reduced by insets
    final HTMLElementImpl el4 = (HTMLElementImpl) doc.getElementById("w4");
    final RUIControl ctrl4 = new RUIControl(el4, new FixedPrefControl(el4, 10, 10), container, STUB_FRAME_CONTEXT, uac);
    ctrl4.layout(px(400), px(200), false);
    assertEquals(pct(50, px(400)) + insetsEach, ctrl4.getWidth());
    assertEquals(pct(50, px(200)) + insetsEach, ctrl4.getHeight());
  }

  @Test
  void resolveIntrinsicAspectRatioSizeHandlesAllCss21Section104Cases() {
    // Base intrinsic size: 200x100 (2:1 ratio)
    // 1. None violated
    assertEquals(new Dimension(200, 100),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, 50, 300, 50, 200));

    // 2. w > max-width only -> (max-width, max(min-height, max-width * h / w))
    assertEquals(new Dimension(100, 50),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, null, 100, null, null));

    // 3. w < min-width only -> (min-width, min(max-height, min-width * h / w))
    assertEquals(new Dimension(400, 200),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, 400, null, null, null));

    // 4. h > max-height only -> (max(min-width, max-height * w / h), max-height)
    assertEquals(new Dimension(100, 50),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, null, null, null, 50));

    // 5. h < min-height only -> (min(max-width, min-height * w / h), min-height)
    assertEquals(new Dimension(400, 200),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, null, null, 200, null));

    // 6a. w > max-width AND h > max-height, max-width/w <= max-height/h
    // (100/200 = 0.5 <= 80/100 = 0.8) -> (100, 50)
    assertEquals(new Dimension(100, 50),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, null, 100, null, 80));

    // 6b. w > max-width AND h > max-height, max-width/w > max-height/h
    // (160/200 = 0.8 > 50/100 = 0.5) -> (100, 50)
    assertEquals(new Dimension(100, 50),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, null, 160, null, 50));

    // 7a. w < min-width AND h < min-height, min-width/w <= min-height/h
    // (300/200 = 1.5 <= 200/100 = 2.0) -> (400, 200)
    assertEquals(new Dimension(400, 200),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, 300, null, 200, null));

    // 7b. w < min-width AND h < min-height, min-width/w > min-height/h
    // (400/200 = 2.0 > 150/100 = 1.5) -> (400, 200)
    assertEquals(new Dimension(400, 200),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, 400, null, 150, null));

    // 8. w < min-width AND h > max-height -> (min-width, max-height)
    assertEquals(new Dimension(300, 50),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, 300, null, null, 50));

    // 9. w > max-width AND h < min-height -> (max-width, min-height)
    assertEquals(new Dimension(100, 150),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, null, 100, 150, null));

    // 10. min > max conflict normalized before constraint resolution -> min wins (250, 125)
    assertEquals(new Dimension(250, 125),
        RImgControl.resolveIntrinsicAspectRatioSize(200, 100, 250, 100, null, null));
  }

  @Test
  void imgElementEndToEndAspectRatioMinMaxInsetsAndCacheHit() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='cb' style='width:400px; height:400px;'>"
        + "  <img id='bothMax' style='max-width:160px; max-height:40px;'>"
        + "  <img id='bothMin' style='min-width:240px; min-height:200px;'>"
        + "  <img id='crossClip' style='min-width:240px; max-height:40px;'>"
        + "  <img id='minWins' style='min-width:240px; max-width:120px;'>"
        + "  <img id='widthDeclared' style='width:100px; max-height:40px;'>"
        + "  <img id='heightDeclared' style='height:40px; min-width:120px;'>"
        + "  <img id='insetPct' style='padding:12px; border:4px solid black; margin:8px; max-width:50%; max-height:25%;'>"
        + "  <img id='bboxImg' style='box-sizing:border-box; padding:12px; border:4px solid black; margin:8px; max-width:132px;'>"
        + "</div></body></html>");

    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(1000, 1000));
    root.layout(1000, 1000, true, true, null, false);

    // Intrinsic image: 200x100 CSS pixels (scaled by DPI in ImgControl -> px(200) x px(100))
    final BufferedImage testImg = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
    final String[] ids = {
        "bothMax", "bothMin", "crossClip", "minWins",
        "widthDeclared", "heightDeclared", "insetPct", "bboxImg"
    };
    SwingUtilities.invokeAndWait(() -> {
      for (final String id : ids) {
        final HTMLImageElementImpl imgEl = (HTMLImageElementImpl) doc.getElementById(id);
        final RImgControl rImg = assertInstanceOf(RImgControl.class, imgEl.getUINode());
        ((ImgControl) rImg.widget).imageLoaded(
            new ImageEvent(imgEl, new ImageResponse(ImageResponse.State.loaded, testImg)));
        rImg.invalidateLayoutUpTree();
      }
    });

    root.layout(1000, 1000, true, true, null, false);

    // 1. max-width:160px + max-height:40px on 200x100 -> constrained by max-height:40px -> 80x40
    final RImgControl bothMax = uiNode(doc, "bothMax", RImgControl.class);
    assertEquals(px(80), bothMax.getWidth());
    assertEquals(px(40), bothMax.getHeight());

    // 2. min-width:240px + min-height:200px on 200x100 -> constrained by min-height:200px -> 400x200
    final RImgControl bothMin = uiNode(doc, "bothMin", RImgControl.class);
    assertEquals(px(400), bothMin.getWidth());
    assertEquals(px(200), bothMin.getHeight());

    // 3. min-width:240px + max-height:40px -> 240x40
    final RImgControl crossClip = uiNode(doc, "crossClip", RImgControl.class);
    assertEquals(px(240), crossClip.getWidth());
    assertEquals(px(40), crossClip.getHeight());

    // 4. min-width:240px > max-width:120px -> min wins -> 240x120
    final RImgControl minWins = uiNode(doc, "minWins", RImgControl.class);
    assertEquals(px(240), minWins.getWidth());
    assertEquals(px(120), minWins.getHeight());

    // 5. width:100px (scales height to 50px) clamped by max-height:40px -> 100x40
    final RImgControl widthDeclared = uiNode(doc, "widthDeclared", RImgControl.class);
    assertEquals(px(100), widthDeclared.getWidth());
    assertEquals(px(40), widthDeclared.getHeight());

    // 6. height:40px (scales width to 80px) clamped by min-width:120px -> 120x40
    final RImgControl heightDeclared = uiNode(doc, "heightDeclared", RImgControl.class);
    assertEquals(px(120), heightDeclared.getWidth());
    assertEquals(px(40), heightDeclared.getHeight());

    // 7. content-box max-width:50% (of 400=200), max-height:25% (of 400=100) + insets -> 200x100 + 2*(12+4+8)
    final RImgControl insetPct = uiNode(doc, "insetPct", RImgControl.class);
    final int insetsEach = 2 * (px(12) + px(4) + px(8));
    assertEquals(px(200) + insetsEach, insetPct.getWidth());
    assertEquals(px(100) + insetsEach, insetPct.getHeight());

    // 8. border-box max-width:132px with padding:12px + border:4px (32px total) -> max content 100px -> 100x50 content
    //    outer = 100+48=148 width, 50+48=98 height
    final RImgControl bboxImg = uiNode(doc, "bboxImg", RImgControl.class);
    assertEquals(px(100) + insetsEach, bboxImg.getWidth());
    assertEquals(px(50) + insetsEach, bboxImg.getHeight());

    // 9. Cache hit on repeated layout with identical availWidth/availHeight preserves aspect-ratio size
    bboxImg.layout(px(400), px(400), false);
    assertEquals(px(100) + insetsEach, bboxImg.getWidth());
    assertEquals(px(50) + insetsEach, bboxImg.getHeight());
    assertTrue(bboxImg.isWidthConstrained());
  }

  @Test
  void blockViewportClampsNegativeAvailHeightAndSkipsLeadingZeroHeightRenderable() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='parent' style='width:200px; height:0px; padding:20px;'>"
        + "  <div id='pctChild' style='height:50%; width:100px;'></div>"
        + "</div>"
        + "<div id='lineHost' style='width:200px;'>"
        + "  <div style='height:0px;'></div>"
        + "  <div id='secondBlock' style='height:32px;'></div>"
        + "</div></body></html>",
        600, 600);

    final RBlock pctChild = uiNode(doc, "pctChild", RBlock.class);
    assertEquals(0, pctChild.getHeight());

    final RBlock lineHost = uiNode(doc, "lineHost", RBlock.class);
    assertEquals(px(32), lineHost.getFirstLineHeight());
  }

  @Test
  void flexHeaderPercentHeightItemInsideAutoHeightContainersComputesToAuto() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='headerOuter' style='display:flex; width:100%;'>"
        + "  <header id='headerBar' style='display:flex; width:100%; min-height:48px; align-items:center;'>"
        + "    <div id='headerStart' style='display:flex; align-items:center;'>"
        + "      <a id='logo' style='display:flex; height:100%; align-items:center;'>"
        + "        <div style='width:40px; height:32px;'></div>"
        + "      </a>"
        + "    </div>"
        + "  </header>"
        + "</div>"
        + "<div id='mainContent' style='height:40px;'></div>"
        + "</body></html>",
        800, 700);

    final RFlex logo = uiNode(doc, "logo", RFlex.class);
    final RFlex headerStart = uiNode(doc, "headerStart", RFlex.class);
    final RFlex headerBar = uiNode(doc, "headerBar", RFlex.class);
    final RFlex headerOuter = uiNode(doc, "headerOuter", RFlex.class);
    final RBlock mainContent = uiNode(doc, "mainContent", RBlock.class);

    assertEquals(px(32), logo.getHeight());
    assertEquals(px(32), headerStart.getHeight());
    assertEquals(px(48), headerBar.getHeight());
    assertEquals(px(48), headerOuter.getHeight());
    assertEquals(px(48), mainContent.getY());
  }

  @Test
  void blockPercentHeightInsideAutoHeightParentComputesToAuto() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='autoParent'>"
        + "  <div id='pctInAuto' style='height:100%;'><div style='height:24px;'></div></div>"
        + "</div>"
        + "<div id='minHParent' style='min-height:80px;'>"
        + "  <div id='pctInMinH' style='height:100%;'><div style='height:24px;'></div></div>"
        + "</div>"
        + "<div id='afterBlocks' style='height:20px;'></div>"
        + "</body></html>",
        800, 700);

    assertEquals(px(24), uiNode(doc, "pctInAuto", RBlock.class).getHeight());
    assertEquals(px(24), uiNode(doc, "autoParent", RBlock.class).getHeight());
    assertEquals(px(24), uiNode(doc, "pctInMinH", RBlock.class).getHeight());
    assertEquals(px(80), uiNode(doc, "minHParent", RBlock.class).getHeight());
    assertEquals(px(24) + px(80), uiNode(doc, "afterBlocks", RBlock.class).getY());
  }

  @Test
  void nestedPercentHeightChainsRespectContainingBlockDefiniteness() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='indefOuter'>"
        + "  <div id='indefMid' style='height:50%;'>"
        + "    <div id='indefInner' style='height:50%;'><div style='height:20px;'></div></div>"
        + "  </div>"
        + "</div>"
        + "<div id='defOuter' style='height:200px;'>"
        + "  <div id='defMid' style='height:50%;'>"
        + "    <div id='defInner' style='height:50%;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>",
        800, 700);

    assertEquals(px(20), uiNode(doc, "indefInner", RBlock.class).getHeight());
    assertEquals(px(20), uiNode(doc, "indefMid", RBlock.class).getHeight());

    final int midH = pct(50, px(200));
    final int innerH = pct(50, midH);
    assertEquals(midH, uiNode(doc, "defMid", RBlock.class).getHeight());
    assertEquals(innerH, uiNode(doc, "defInner", RBlock.class).getHeight());
  }

  @Test
  void rootAndBodyPercentHeightResolvePerCss21Section105() throws Exception {
    final HTMLDocumentImpl defRootDoc = layoutHtml(
        "<!DOCTYPE html><html id='h' style='height:100%;'><body id='b' style='height:50%; margin:0;'>"
        + "<div style='height:20px;'></div></body></html>",
        600, 500);

    final RBlock hDef = uiNode(defRootDoc, "h", RBlock.class);
    final RBlock bDef = uiNode(defRootDoc, "b", RBlock.class);
    assertEquals(500, hDef.getHeight());
    assertEquals(250, bDef.getHeight());

    final HTMLDocumentImpl autoRootDoc = layoutHtml(
        "<!DOCTYPE html><html id='h'><body id='b' style='height:100%; margin:0;'>"
        + "<div style='height:20px;'></div></body></html>",
        600, 500);

    final RBlock bAuto = uiNode(autoRootDoc, "b", RBlock.class);
    assertEquals(px(20), bAuto.getHeight());
  }

  @Test
  void inlineBlockPercentHeightRespectsParentAndOwnDefiniteness() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='indefParent'>"
        + "  <div id='ibIndef' style='display:inline-block; height:50%;'>"
        + "    <div id='ibIndefChild' style='height:50%;'><div style='width:20px; height:24px;'></div></div>"
        + "  </div>"
        + "</div>"
        + "<div id='defParent' style='height:200px;'>"
        + "  <div id='ibDef' style='display:inline-block; height:50%;'>"
        + "    <div id='ibDefChild' style='height:50%; width:20px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>",
        800, 600);

    assertEquals(px(24), uiNode(doc, "ibIndefChild", RBlock.class).getHeight());
    assertEquals(px(24), uiNode(doc, "ibIndef", RInlineBlock.class).getHeight());

    final int ibDefH = pct(50, px(200));
    final int ibDefChildH = pct(50, ibDefH);
    assertEquals(ibDefH, uiNode(doc, "ibDef", RInlineBlock.class).getHeight());
    assertEquals(ibDefChildH, uiNode(doc, "ibDefChild", RBlock.class).getHeight());
  }

  @Test
  void columnFlexAutoHeightIgnoresPercentHeightOnItem() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='colAuto' style='display:flex; flex-direction:column;'>"
        + "  <div id='colItem' style='height:100%;'><div style='width:40px; height:28px;'></div></div>"
        + "</div>"
        + "</body></html>",
        800, 700);

    assertEquals(px(28), uiNode(doc, "colItem", RBlock.class).getHeight());
    assertEquals(px(28), uiNode(doc, "colAuto", RFlex.class).getHeight());
  }

  @Test
  void ruiControlPercentHeightInsideAutoHeightParentUsesPreferredHeight() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='autoBox'>"
        + "  <span id='ctrl' style='height:100%; width:40px;'></span>"
        + "</div></body></html>");
    layoutRoot(doc, 800, 700);

    final RBlock autoBox = uiNode(doc, "autoBox", RBlock.class);
    final HTMLElementImpl ctrlEl = (HTMLElementImpl) doc.getElementById("ctrl");
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final RUIControl ctrl = new RUIControl(ctrlEl, new FixedPrefControl(ctrlEl, 40, 24), autoBox, STUB_FRAME_CONTEXT, uac);
    ctrl.layout(800, 700, false);
    assertEquals(px(24), ctrl.getHeight());
  }

  @Test
  void autoHeightAbsoluteContainerIgnoresPercentHeightOnInFlowChild() throws Exception {
    final HTMLDocumentImpl doc = layoutHtml(
        "<!DOCTYPE html><html style='height:100%'><body style='height:100%; margin:0'>"
        + "<div id='absAuto' style='position:absolute; top:0; left:0; width:120px;'>"
        + "  <div id='absChild' style='height:100%;'><div style='height:30px;'></div></div>"
        + "</div>"
        + "</body></html>",
        800, 700);

    assertEquals(px(30), uiNode(doc, "absChild", RBlock.class).getHeight());
    assertEquals(px(30), uiNode(doc, "absAuto", RBlock.class).getHeight());
  }

  private static final class FixedPrefControl extends BaseControl {
    private static final long serialVersionUID = 1L;
    private final Dimension pref;

    FixedPrefControl(final HTMLElementImpl node, final int prefCssW, final int prefCssH) {
      super(node);
      this.pref = new Dimension(px(prefCssW), px(prefCssH));
    }

    @Override
    public void reset(final int availWidth, final int availHeight) {
    }

    @Override
    public Dimension getPreferredSize() {
      return this.pref;
    }

    @Override
    public void paintComponent(final Graphics g) {
    }
  }
}
