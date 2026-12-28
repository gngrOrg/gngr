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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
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

class OutlineRenderTest {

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
    public int getWidth() {
      return this.width;
    }

    @Override
    public int getHeight() {
      return this.height;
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

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/outline-render.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutRoot(final HTMLDocumentImpl doc, final int w, final int h) {
    final RBlock root = new RBlock(doc, 0, doc.getUserAgentContext(), null, STUB_FRAME_CONTEXT, new StubRenderableContainer(w, h));
    root.setDefaultOverflowX(RenderState.OVERFLOW_AUTO);
    root.setDefaultOverflowY(RenderState.OVERFLOW_AUTO);
    root.layout(w, h, true, true, null, false);
    return root;
  }

  private static BufferedImage render(final RBlock root, final int w, final int h) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, w, h);
      g.setClip(0, 0, w, h);
      root.paint(g);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static RBlock findRBlock(final Renderable root, final String id) {
    if (root instanceof RBlock) {
      final RBlock b = (RBlock) root;
      if (b.getModelNode() instanceof HTMLElementImpl && id.equals(((HTMLElementImpl) b.getModelNode()).getAttribute("id"))) {
        return b;
      }
    }
    if (root instanceof PositionedRenderable) {
      return findRBlock(((PositionedRenderable) root).renderable, id);
    }
    if (root instanceof TranslatedRenderable) {
      return findRBlock(((TranslatedRenderable) root).getChild(), id);
    }
    if (root instanceof RCollection) {
      final var it = ((RCollection) root).getRenderables(false);
      if (it != null) {
        while (it.hasNext()) {
          final RBlock found = findRBlock(it.next(), id);
          if (found != null) {
            return found;
          }
        }
      }
    }
    return null;
  }

  private static Rectangle boundingBoxOfColor(final BufferedImage img, final Color target) {
    final int rgb = target.getRGB();
    int minX = img.getWidth();
    int minY = img.getHeight();
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if (img.getRGB(x, y) == rgb) {
          if (x < minX) minX = x;
          if (y < minY) minY = y;
          if (x > maxX) maxX = x;
          if (y > maxY) maxY = y;
        }
      }
    }
    if (maxX < minX) {
      return null;
    }
    return new Rectangle(minX, minY, (maxX - minX) + 1, (maxY - minY) + 1);
  }

  private static int countPixels(final BufferedImage img, final Color target) {
    final int rgb = target.getRGB();
    int count = 0;
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if (img.getRGB(x, y) == rgb) {
          count++;
        }
      }
    }
    return count;
  }

  @Test
  void zeroSizedBlockWithSolidOutlinePaintsExactSquare() throws Exception {
    final int ow = px(50);
    final int m = px(100);
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#d { margin: 100px 0 0 100px; width: 0; height: 0; outline: 50px solid #000000; }"
            + "</style></head><body><div id='d'></div></body></html>");

    final RBlock root = layoutRoot(doc, 300, 300);
    final BufferedImage img = render(root, 300, 300);
    final Rectangle bbox = boundingBoxOfColor(img, Color.BLACK);
    assertEquals(new Rectangle(m - ow, m - ow, ow * 2, ow * 2), bbox);
    assertEquals(ow * 2 * ow * 2, countPixels(img, Color.BLACK));
  }

  @Test
  void outlineDrawsStrictlyOutsideBorder() throws Exception {
    final int m = px(40);
    final int b = px(8);
    final int o = px(12);
    final int sz = px(40);
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#d { margin: 40px; width: 40px; height: 40px; border: 8px solid #0000ff; outline: 12px solid #00ff00; }"
            + "</style></head><body><div id='d'></div></body></html>");

    final RBlock root = layoutRoot(doc, 250, 250);
    final BufferedImage img = render(root, 250, 250);

    final Rectangle blueBox = boundingBoxOfColor(img, Color.BLUE);
    final Rectangle greenBox = boundingBoxOfColor(img, Color.GREEN);
    assertEquals(new Rectangle(m, m, sz + 2 * b, sz + 2 * b), blueBox);
    assertEquals(new Rectangle(m - o, m - o, sz + 2 * b + 2 * o, sz + 2 * b + 2 * o), greenBox);
  }

  @Test
  void overflowHiddenDoesNotClipOwnOutlineButClipsChildOutline() throws Exception {
    final int o = px(12);
    final int m = px(30);
    final int sz = px(60);
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#p { margin: 30px; width: 60px; height: 60px; overflow: hidden; outline: 12px solid #008000; }"
            + "#c { width: 60px; height: 60px; outline: 12px solid #ff0000; }"
            + "</style></head><body><div id='p'><div id='c'></div></div></body></html>");

    final RBlock root = layoutRoot(doc, 250, 250);
    final BufferedImage img = render(root, 250, 250);

    final Rectangle greenBox = boundingBoxOfColor(img, new Color(0, 128, 0));
    assertEquals(new Rectangle(m - o, m - o, sz + 2 * o, sz + 2 * o), greenBox);
    assertEquals(0, countPixels(img, Color.RED));
  }

  @Test
  void outlineDoesNotExpandVisualBoundsOrTriggerScrollbars() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#scroll { width: 120px; height: 120px; overflow: auto; }"
            + "#inner { width: 100px; height: 100px; outline: 40px solid #008000; }"
            + "</style></head><body><div id='scroll'><div id='inner'></div></div></body></html>");

    final RBlock root = layoutRoot(doc, 300, 300);
    final RBlock scroll = findRBlock(root, "scroll");
    final RBlock inner = findRBlock(root, "inner");
    assertNotNull(scroll);
    assertNotNull(inner);
    assertFalse(scroll.hasHScrollBar());
    assertFalse(scroll.hasVScrollBar());
    assertEquals(px(100), inner.getVisualBounds().width);
    assertEquals(px(100), inner.getVisualBounds().height);
    assertTrue(inner.getPaintBounds().width > inner.getVisualBounds().width);
    assertTrue(inner.getPaintBounds().height > inner.getVisualBounds().height);
  }

  @Test
  void zeroSizedAbsoluteElementWithOutlineIsNotCulled() throws Exception {
    final int ow = px(20);
    final int pos = px(50);
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#abs { position: absolute; left: 50px; top: 50px; width: 0; height: 0; outline: 20px solid #ff00ff; }"
            + "</style></head><body><div id='abs'></div></body></html>");

    final RBlock root = layoutRoot(doc, 200, 200);
    final BufferedImage img = render(root, 200, 200);
    final Rectangle magBox = boundingBoxOfColor(img, Color.MAGENTA);
    assertEquals(new Rectangle(pos - ow, pos - ow, 2 * ow, 2 * ow), magBox);
  }

  @Test
  void visibilityHiddenSuppressesOutline() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#h { margin: 30px; width: 40px; height: 40px; visibility: hidden; outline: 12px solid #ff0000; }"
            + "</style></head><body><div id='h'></div></body></html>");

    final RBlock root = layoutRoot(doc, 200, 200);
    final BufferedImage img = render(root, 200, 200);
    assertEquals(0, countPixels(img, Color.RED));
  }

  @Test
  void tableCellOutlineIsUnclippedAndTableColumnsPaintNothing() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#t { display: table; margin: 40px; border-collapse: separate; border-spacing: 0; }"
            + "#cg { display: table-column-group; outline: 12px solid #ff0000; }"
            + "#col { display: table-column; outline: 12px solid #ff0000; }"
            + "#r { display: table-row; }"
            + "#cell { display: table-cell; width: 40px; height: 40px; outline: 12px solid #008000; }"
            + "</style></head><body>"
            + "<div id='t'><div id='cg'><div id='col'></div></div><div id='r'><div id='cell'></div></div></div>"
            + "</body></html>");

    final RBlock root = layoutRoot(doc, 250, 250);
    final BufferedImage img = render(root, 250, 250);
    assertEquals(0, countPixels(img, Color.RED));
    final Rectangle greenBox = boundingBoxOfColor(img, new Color(0, 128, 0));
    final int o = px(12);
    final int m = px(40);
    final int sz = px(40);
    assertEquals(new Rectangle(m - o, m - o, sz + 2 * o, sz + 2 * o), greenBox);
  }

  @Test
  void inlineAndRelativeInlinePaintOutlines() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 20px; }"
            + "#s1 { outline: 4px solid #008000; }"
            + "#s2 { position: relative; left: 10px; outline: 4px solid #0000ff; }"
            + "</style></head><body>"
            + "<p><span id='s1'>hello</span></p>"
            + "<p><span id='s2'>world</span></p>"
            + "</body></html>");

    final RBlock root = layoutRoot(doc, 300, 200);
    final BufferedImage img = render(root, 300, 200);
    assertTrue(countPixels(img, new Color(0, 128, 0)) > 0);
    assertTrue(countPixels(img, Color.BLUE) > 0);
  }

  @Test
  void dynamicStyleOutlineUpdateAppliesViaApplyLook() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
            + "body { margin: 0; }"
            + "#d { margin: 30px; width: 40px; height: 40px; }"
            + "</style></head><body><div id='d'></div></body></html>");

    final RBlock root = layoutRoot(doc, 200, 200);
    assertEquals(0, countPixels(render(root, 200, 200), Color.RED));

    final HTMLElementImpl div = (HTMLElementImpl) doc.getElementById("d");
    div.setAttribute("style", "outline: 8px solid #ff0000;");
    div.informLocalInvalid();
    final UINode ui = div.findUINode();
    assertNotNull(ui);
    ((RElement) ui).invalidateRenderStyle();

    assertTrue(countPixels(render(root, 200, 200), Color.RED) > 0);
  }
}
