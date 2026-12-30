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

import javax.swing.JScrollBar;

/**
 * Scrollbar for web content renderables that always installs
 * {@link WebScrollBarUI} with a fixed thickness regardless of the active
 * Swing Look &amp; Feel.
 */
final class WebScrollBar extends JScrollBar {
  private static final long serialVersionUID = 1L;

  private final int thickness;

  WebScrollBar(final int orientation) {
    this(orientation, BaseElementRenderable.SCROLL_BAR_THICKNESS);
  }

  WebScrollBar(final int orientation, final int thickness) {
    super(orientation);
    if (thickness <= 0) {
      throw new IllegalArgumentException("Scrollbar thickness must be positive: " + thickness);
    }
    this.thickness = thickness;
    this.setFocusable(false);
    if (!(this.ui instanceof WebScrollBarUI) || (((WebScrollBarUI) this.ui).getThickness() != thickness)) {
      this.setUI(new WebScrollBarUI(thickness));
    }
  }

  int getThickness() {
    return this.thickness;
  }

  @Override
  public void updateUI() {
    // super(orientation) calls updateUI() before subclass fields are initialized.
    final int effectiveThickness = this.thickness > 0 ? this.thickness : BaseElementRenderable.SCROLL_BAR_THICKNESS;
    this.setUI(new WebScrollBarUI(effectiveThickness));
  }

  @Override
  public void setBounds(final int x, final int y, final int width, final int height) {
    final boolean sizeChanged = (width != this.getWidth()) || (height != this.getHeight());
    super.setBounds(x, y, width, height);
    if (sizeChanged) {
      this.doLayout();
    }
  }
}
