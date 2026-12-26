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
package org.lobobrowser.primary.gui.prefs;

import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;

import javax.swing.JLabel;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

/**
 * A {@link JLabel} that wraps HTML content to the enclosing {@link JViewport}
 * (or its own laid-out width) and computes its preferred/minimum height for
 * that wrapped width.
 */
class WrappingHtmlLabel extends JLabel {
  private static final long serialVersionUID = 1L;

  WrappingHtmlLabel(final String text) {
    super(text);
    this.setVerticalAlignment(SwingConstants.TOP);
  }

  private View getHtmlView() {
    final Object value = this.getClientProperty(BasicHTML.propertyKey);
    return (value instanceof View) ? (View) value : null;
  }

  private int resolveAvailableWidth() {
    final Insets selfInsets = this.getInsets();
    final int selfHorizontalInsets = selfInsets.left + selfInsets.right;
    final Container viewportAncestor = SwingUtilities.getAncestorOfClass(JViewport.class, this);
    if (viewportAncestor instanceof JViewport) {
      final int extentWidth = ((JViewport) viewportAncestor).getExtentSize().width;
      if (extentWidth > 0) {
        int available = extentWidth - selfHorizontalInsets;
        Container current = this.getParent();
        while ((current != null) && (current != viewportAncestor)) {
          final Insets insets = current.getInsets();
          available -= (insets.left + insets.right);
          current = current.getParent();
        }
        if (available > 0) {
          return available;
        }
      }
    }
    final int ownWidth = this.getWidth() - selfHorizontalInsets;
    return ownWidth > 0 ? ownWidth : -1;
  }

  @Override
  public Dimension getPreferredSize() {
    final View view = this.getHtmlView();
    final int availableWidth = this.resolveAvailableWidth();
    if ((view == null) || (availableWidth <= 0)) {
      return super.getPreferredSize();
    }
    final Insets insets = this.getInsets();
    final int minSpan = (int) Math.ceil(view.getMinimumSpan(View.X_AXIS));
    final int targetWidth = Math.max(minSpan, availableWidth);
    view.setSize((float) targetWidth, 0f);
    final int prefHeight = (int) Math.ceil(view.getPreferredSpan(View.Y_AXIS));
    return new Dimension(
        targetWidth + insets.left + insets.right,
        prefHeight + insets.top + insets.bottom);
  }

  @Override
  public Dimension getMinimumSize() {
    final View view = this.getHtmlView();
    if (view == null) {
      return super.getMinimumSize();
    }
    final Insets insets = this.getInsets();
    final int minWidth = (int) Math.ceil(view.getMinimumSpan(View.X_AXIS)) + insets.left + insets.right;
    return new Dimension(minWidth, this.getPreferredSize().height);
  }

  @Override
  public Dimension getMaximumSize() {
    return new Dimension(Integer.MAX_VALUE, this.getPreferredSize().height);
  }

  @Override
  public void setBounds(final int x, final int y, final int width, final int height) {
    super.setBounds(x, y, width, height);
    final View view = this.getHtmlView();
    if (view != null) {
      final Insets insets = this.getInsets();
      final int innerWidth = width - insets.left - insets.right;
      if (innerWidth > 0) {
        final float innerHeight = Math.max(0f, (float) (height - insets.top - insets.bottom));
        view.setSize((float) innerWidth, innerHeight);
      }
    }
  }
}
