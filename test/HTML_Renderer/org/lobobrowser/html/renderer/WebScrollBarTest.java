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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Adjustable;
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

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

class WebScrollBarTest {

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

  private static BufferedImage createMagentaImage(final int width, final int height) {
    final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setColor(Color.MAGENTA);
      g.fillRect(0, 0, width, height);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static void assertNoMagentaPixels(final BufferedImage img, final String label) {
    final int magenta = Color.MAGENTA.getRGB();
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if (img.getRGB(x, y) == magenta) {
          throw new AssertionError(label + ": unexpected unpainted magenta pixel at (" + x + ", " + y + ")");
        }
      }
    }
  }

  @Test
  void thicknessMatchesLayoutConstantForBothOrientations() {
    final int defaultThickness = BaseElementRenderable.SCROLL_BAR_THICKNESS;

    final WebScrollBar vDefault = new WebScrollBar(Adjustable.VERTICAL);
    assertInstanceOf(WebScrollBarUI.class, vDefault.getUI());
    assertEquals(defaultThickness, vDefault.getThickness());
    assertEquals(defaultThickness, vDefault.getPreferredSize().width);
    assertEquals(defaultThickness, vDefault.getMinimumSize().width);
    assertEquals(defaultThickness, vDefault.getMaximumSize().width);

    final WebScrollBar hDefault = new WebScrollBar(Adjustable.HORIZONTAL);
    assertInstanceOf(WebScrollBarUI.class, hDefault.getUI());
    assertEquals(defaultThickness, hDefault.getThickness());
    assertEquals(defaultThickness, hDefault.getPreferredSize().height);
    assertEquals(defaultThickness, hDefault.getMinimumSize().height);
    assertEquals(defaultThickness, hDefault.getMaximumSize().height);

    final WebScrollBar vCustom = new WebScrollBar(Adjustable.VERTICAL, 12);
    final WebScrollBarUI vCustomUi = assertInstanceOf(WebScrollBarUI.class, vCustom.getUI());
    assertEquals(12, vCustomUi.getThickness());
    assertEquals(12, vCustom.getPreferredSize().width);
    assertEquals(12, vCustom.getMinimumSize().width);
    assertEquals(12, vCustom.getMaximumSize().width);

    assertThrows(IllegalArgumentException.class, () -> new WebScrollBar(Adjustable.VERTICAL, 0));
    assertThrows(IllegalArgumentException.class, () -> new WebScrollBar(Adjustable.HORIZONTAL, -4));
    assertThrows(IllegalArgumentException.class, () -> new WebScrollBarUI(0));
    assertThrows(IllegalArgumentException.class, () -> new WebScrollBarUI(-1));
  }

  @Test
  void updateUIPreservesWebScrollBarUIAndLeavesPlainJScrollBarUntouched() {
    final JPanel panel = new JPanel();
    final WebScrollBar webBar = new WebScrollBar(Adjustable.VERTICAL);
    final JScrollBar plainBar = new JScrollBar(Adjustable.VERTICAL);
    panel.add(webBar);
    panel.add(plainBar);

    webBar.updateUI();
    plainBar.updateUI();
    assertInstanceOf(WebScrollBarUI.class, webBar.getUI());
    assertFalse(plainBar.getUI() instanceof WebScrollBarUI);

    SwingUtilities.updateComponentTreeUI(panel);
    assertInstanceOf(WebScrollBarUI.class, webBar.getUI());
    assertFalse(plainBar.getUI() instanceof WebScrollBarUI);
  }

  @Test
  void trackOnlyOpaquePaintingCoversFullThicknessAndThumb() {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;

    // Vertical scrollbar
    final WebScrollBar vBar = new WebScrollBar(Adjustable.VERTICAL);
    vBar.setValues(0, 40, 0, 200);
    vBar.setBounds(0, 0, sb, 120);
    for (final Component child : vBar.getComponents()) {
      if (child instanceof JButton) {
        assertEquals(new Dimension(0, 0), child.getPreferredSize());
        assertFalse(child.isVisible());
      }
    }
    final BufferedImage vImg = createMagentaImage(sb, 120);
    final Graphics2D vg = vImg.createGraphics();
    try {
      vBar.paint(vg);
    } finally {
      vg.dispose();
    }
    assertNoMagentaPixels(vImg, "vertical scrollbar");
    assertEquals(WebScrollBarUI.TRACK_BORDER_COLOR.getRGB(), vImg.getRGB(0, 60));
    assertEquals(WebScrollBarUI.TRACK_COLOR.getRGB(), vImg.getRGB(sb / 2, 100));
    assertEquals(WebScrollBarUI.THUMB_COLOR.getRGB(), vImg.getRGB(sb / 2, 12));

    // Horizontal scrollbar
    final WebScrollBar hBar = new WebScrollBar(Adjustable.HORIZONTAL);
    hBar.setValues(0, 40, 0, 200);
    hBar.setBounds(0, 0, 120, sb);
    for (final Component child : hBar.getComponents()) {
      if (child instanceof JButton) {
        assertEquals(new Dimension(0, 0), child.getPreferredSize());
        assertFalse(child.isVisible());
      }
    }
    final BufferedImage hImg = createMagentaImage(120, sb);
    final Graphics2D hg = hImg.createGraphics();
    try {
      hBar.paint(hg);
    } finally {
      hg.dispose();
    }
    assertNoMagentaPixels(hImg, "horizontal scrollbar");
    assertEquals(WebScrollBarUI.TRACK_BORDER_COLOR.getRGB(), hImg.getRGB(60, 0));
    assertEquals(WebScrollBarUI.TRACK_COLOR.getRGB(), hImg.getRGB(100, sb / 2));
    assertEquals(WebScrollBarUI.THUMB_COLOR.getRGB(), hImg.getRGB(12, sb / 2));
  }

  @Test
  void nonScrollableOverflowScrollHidesThumb() {
    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;
    final WebScrollBar vBar = new WebScrollBar(Adjustable.VERTICAL);
    vBar.setValues(0, 100, 0, 100);
    vBar.setBounds(0, 0, sb, 100);

    final BufferedImage img = createMagentaImage(sb, 100);
    final Graphics2D g = img.createGraphics();
    try {
      vBar.paint(g);
    } finally {
      g.dispose();
    }

    assertNoMagentaPixels(img, "non-scrollable scrollbar");
    final int thumbRgb = WebScrollBarUI.THUMB_COLOR.getRGB();
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        assertFalse(img.getRGB(x, y) == thumbRgb,
            "Non-scrollable scrollbar should not paint a thumb pixel at (" + x + ", " + y + ")");
      }
    }
  }

  @Test
  void rBlockAndRFlexUseWebScrollBarAndPaintCorner() throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='blk' style='width:120px; height:120px; overflow:scroll'>"
        + "  <div style='width:300px; height:300px'></div>"
        + "</div>"
        + "<div id='flx' style='display:flex; width:120px; height:120px; overflow:scroll'>"
        + "  <div style='min-width:300px; min-height:300px'></div>"
        + "</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/scrollbars.html"));
    final StubRenderableContainer container = new StubRenderableContainer(600, 600);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
    root.layout(container.getWidth(), container.getHeight(), true, true, null, false);
    root.updateWidgetBounds(0, 0);

    final int sb = BaseElementRenderable.SCROLL_BAR_THICKNESS;

    final RBlock blk = assertInstanceOf(RBlock.class, ((HTMLElementImpl) doc.getElementById("blk")).getUINode());
    assertTrue(blk.hasHScrollBar());
    assertTrue(blk.hasVScrollBar());
    assertNotNull(blk.vScrollBar);
    assertNotNull(blk.hScrollBar);
    assertInstanceOf(WebScrollBar.class, blk.vScrollBar);
    assertInstanceOf(WebScrollBar.class, blk.hScrollBar);
    assertInstanceOf(WebScrollBarUI.class, blk.vScrollBar.getUI());
    assertInstanceOf(WebScrollBarUI.class, blk.hScrollBar.getUI());
    assertEquals(sb, blk.vScrollBar.getWidth());
    assertEquals(sb, blk.hScrollBar.getHeight());

    final BufferedImage blkImg = createMagentaImage(blk.getWidth(), blk.getHeight());
    final Graphics2D bg = blkImg.createGraphics();
    try {
      blk.paintShifted(bg);
    } finally {
      bg.dispose();
    }
    final int blkCornerX = blk.getWidth() - sb;
    final int blkCornerY = blk.getHeight() - sb;
    assertEquals(WebScrollBarUI.TRACK_BORDER_COLOR.getRGB(), blkImg.getRGB(blkCornerX, blkCornerY));
    assertEquals(WebScrollBarUI.TRACK_COLOR.getRGB(), blkImg.getRGB(blkCornerX + sb / 2, blkCornerY + sb / 2));

    final RFlex flx = assertInstanceOf(RFlex.class, ((HTMLElementImpl) doc.getElementById("flx")).getUINode());
    assertTrue(flx.hasHScrollBar());
    assertTrue(flx.hasVScrollBar());
    assertNotNull(flx.vScrollBar);
    assertNotNull(flx.hScrollBar);
    assertInstanceOf(WebScrollBar.class, flx.vScrollBar);
    assertInstanceOf(WebScrollBar.class, flx.hScrollBar);
    assertInstanceOf(WebScrollBarUI.class, flx.vScrollBar.getUI());
    assertInstanceOf(WebScrollBarUI.class, flx.hScrollBar.getUI());
    assertEquals(sb, flx.vScrollBar.getWidth());
    assertEquals(sb, flx.hScrollBar.getHeight());

    final BufferedImage flxImg = createMagentaImage(flx.getWidth(), flx.getHeight());
    final Graphics2D fg = flxImg.createGraphics();
    try {
      flx.paintShifted(fg);
    } finally {
      fg.dispose();
    }
    final int flxCornerX = flx.getWidth() - sb;
    final int flxCornerY = flx.getHeight() - sb;
    assertEquals(WebScrollBarUI.TRACK_BORDER_COLOR.getRGB(), flxImg.getRGB(flxCornerX, flxCornerY));
    assertEquals(WebScrollBarUI.TRACK_COLOR.getRGB(), flxImg.getRGB(flxCornerX + sb / 2, flxCornerY + sb / 2));
  }
}
