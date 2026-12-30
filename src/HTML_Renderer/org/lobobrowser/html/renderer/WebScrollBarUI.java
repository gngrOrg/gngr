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

import java.awt.Adjustable;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.BoundedRangeModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * LAF-independent, track-only scrollbar UI for web-content scrollbars with a
 * predictable cross-axis thickness matching layout reservations.
 */
final class WebScrollBarUI extends BasicScrollBarUI {
  static final Color TRACK_COLOR = new Color(0xF1, 0xF1, 0xF1);
  static final Color TRACK_BORDER_COLOR = new Color(0xDC, 0xDC, 0xDC);
  static final Color THUMB_COLOR = new Color(0xC1, 0xC1, 0xC1);
  static final Color THUMB_HOVER_COLOR = new Color(0xA8, 0xA8, 0xA8);
  static final Color THUMB_ACTIVE_COLOR = new Color(0x78, 0x78, 0x78);

  private static final int THUMB_INSET = 3;
  private static final int THUMB_END_MARGIN = 2;
  private static final int MIN_THUMB_LENGTH = 24;
  private static final int PREFERRED_LENGTH = 48;
  private static final int MAX_THUMB_EXTENT = 65536;

  private final int thickness;

  WebScrollBarUI() {
    this(BaseElementRenderable.SCROLL_BAR_THICKNESS);
  }

  WebScrollBarUI(final int thickness) {
    if (thickness <= 0) {
      throw new IllegalArgumentException("Scrollbar thickness must be positive: " + thickness);
    }
    this.thickness = thickness;
  }

  int getThickness() {
    return this.thickness;
  }

  @Override
  protected void installDefaults() {
    super.installDefaults();
    this.scrollBarWidth = this.thickness;
    this.incrGap = 0;
    this.decrGap = 0;
    this.minimumThumbSize = (this.scrollbar.getOrientation() == Adjustable.VERTICAL)
        ? new Dimension(this.thickness, MIN_THUMB_LENGTH)
        : new Dimension(MIN_THUMB_LENGTH, this.thickness);
    this.maximumThumbSize = new Dimension(MAX_THUMB_EXTENT, MAX_THUMB_EXTENT);
    this.scrollbar.setOpaque(true);
    this.scrollbar.setBorder(BorderFactory.createEmptyBorder());
    this.scrollbar.setBackground(TRACK_COLOR);
  }

  @Override
  protected JButton createDecreaseButton(final int orientation) {
    return createZeroButton();
  }

  @Override
  protected JButton createIncreaseButton(final int orientation) {
    return createZeroButton();
  }

  private static JButton createZeroButton() {
    final JButton button = new JButton();
    final Dimension zero = new Dimension(0, 0);
    button.setPreferredSize(zero);
    button.setMinimumSize(zero);
    button.setMaximumSize(zero);
    button.setFocusable(false);
    button.setOpaque(false);
    button.setBorderPainted(false);
    button.setContentAreaFilled(false);
    button.setVisible(false);
    return button;
  }

  @Override
  public Dimension getPreferredSize(final JComponent c) {
    return (this.scrollbar.getOrientation() == Adjustable.VERTICAL)
        ? new Dimension(this.thickness, PREFERRED_LENGTH)
        : new Dimension(PREFERRED_LENGTH, this.thickness);
  }

  @Override
  public Dimension getMinimumSize(final JComponent c) {
    return new Dimension(this.thickness, this.thickness);
  }

  @Override
  public Dimension getMaximumSize(final JComponent c) {
    return (this.scrollbar.getOrientation() == Adjustable.VERTICAL)
        ? new Dimension(this.thickness, Integer.MAX_VALUE)
        : new Dimension(Integer.MAX_VALUE, this.thickness);
  }

  @Override
  public void paint(final Graphics g, final JComponent c) {
    if ((this.scrollbar != null)
        && (this.scrollbar.getWidth() > 0)
        && (this.scrollbar.getHeight() > 0)
        && ((this.trackRect.width != this.scrollbar.getWidth())
            || (this.trackRect.height != this.scrollbar.getHeight()))) {
      layoutContainer(this.scrollbar);
    }
    super.paint(g, c);
  }

  @Override
  protected void paintTrack(final Graphics g, final JComponent c, final Rectangle trackBounds) {
    if ((trackBounds == null) || trackBounds.isEmpty()) {
      return;
    }
    g.setColor(TRACK_COLOR);
    g.fillRect(trackBounds.x, trackBounds.y, trackBounds.width, trackBounds.height);
    g.setColor(TRACK_BORDER_COLOR);
    if (this.scrollbar.getOrientation() == Adjustable.VERTICAL) {
      g.drawLine(trackBounds.x, trackBounds.y, trackBounds.x, trackBounds.y + trackBounds.height - 1);
    } else {
      g.drawLine(trackBounds.x, trackBounds.y, trackBounds.x + trackBounds.width - 1, trackBounds.y);
    }
  }

  @Override
  protected void paintThumb(final Graphics g, final JComponent c, final Rectangle thumbBounds) {
    if ((thumbBounds == null) || thumbBounds.isEmpty() || !this.scrollbar.isEnabled()) {
      return;
    }
    final BoundedRangeModel model = this.scrollbar.getModel();
    if ((model.getMaximum() - model.getMinimum()) <= model.getExtent()) {
      return;
    }

    final Color thumbColor;
    if (this.isDragging) {
      thumbColor = THUMB_ACTIVE_COLOR;
    } else if (this.isThumbRollover()) {
      thumbColor = THUMB_HOVER_COLOR;
    } else {
      thumbColor = THUMB_COLOR;
    }

    final int x;
    final int y;
    final int w;
    final int h;
    if (this.scrollbar.getOrientation() == Adjustable.VERTICAL) {
      final int available = thumbBounds.width - 1;
      final int inset = Math.min(THUMB_INSET, Math.max(0, (available - 2) / 2));
      x = thumbBounds.x + 1 + inset;
      w = Math.max(1, available - (2 * inset));
      final int endMargin = (thumbBounds.height > ((THUMB_END_MARGIN * 2) + 4)) ? THUMB_END_MARGIN : 0;
      y = thumbBounds.y + endMargin;
      h = thumbBounds.height - (2 * endMargin);
    } else {
      final int available = thumbBounds.height - 1;
      final int inset = Math.min(THUMB_INSET, Math.max(0, (available - 2) / 2));
      y = thumbBounds.y + 1 + inset;
      h = Math.max(1, available - (2 * inset));
      final int endMargin = (thumbBounds.width > ((THUMB_END_MARGIN * 2) + 4)) ? THUMB_END_MARGIN : 0;
      x = thumbBounds.x + endMargin;
      w = thumbBounds.width - (2 * endMargin);
    }

    if ((w <= 0) || (h <= 0)) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setColor(thumbColor);
      final int arc = Math.min(w, h);
      g2.fillRoundRect(x, y, w, h, arc, arc);
    } finally {
      g2.dispose();
    }
  }

  @Override
  protected void setThumbRollover(final boolean active) {
    if (this.isThumbRollover() != active) {
      super.setThumbRollover(active);
      if (this.scrollbar != null) {
        this.scrollbar.repaint();
      }
    }
  }

  @Override
  protected TrackListener createTrackListener() {
    return new TrackListener() {
      @Override
      public void mousePressed(final MouseEvent e) {
        final boolean wasDragging = WebScrollBarUI.this.isDragging;
        super.mousePressed(e);
        if ((wasDragging != WebScrollBarUI.this.isDragging) && (WebScrollBarUI.this.scrollbar != null)) {
          WebScrollBarUI.this.scrollbar.repaint();
        }
      }

      @Override
      public void mouseReleased(final MouseEvent e) {
        final boolean wasDragging = WebScrollBarUI.this.isDragging;
        super.mouseReleased(e);
        if ((wasDragging != WebScrollBarUI.this.isDragging) && (WebScrollBarUI.this.scrollbar != null)) {
          WebScrollBarUI.this.scrollbar.repaint();
        }
      }
    };
  }

  /**
   * Paints the corner rectangle where horizontal and vertical scrollbars meet.
   */
  static void paintCorner(final Graphics g, final int x, final int y, final int width, final int height) {
    if ((width <= 0) || (height <= 0)) {
      return;
    }
    final Graphics cg = g.create();
    try {
      cg.setColor(TRACK_COLOR);
      cg.fillRect(x, y, width, height);
      cg.setColor(TRACK_BORDER_COLOR);
      cg.fillRect(x, y, 1, 1);
    } finally {
      cg.dispose();
    }
  }
}
