/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    verion 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.primary.gui.prefs;

import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;

import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EtchedBorder;

import org.lobobrowser.primary.gui.ValidationException;
import org.lobobrowser.util.gui.WrapperLayout;

public class PreferencesPanel extends JPanel implements Scrollable {
  private static final long serialVersionUID = 5040503015615478080L;
  private AbstractSettingsUI settingsUI;

  public PreferencesPanel() {
    this.setLayout(WrapperLayout.getInstance());
    this.setBorder(new CompoundBorder(new EtchedBorder(), new javax.swing.border.EmptyBorder(8, 8, 8, 8)));
  }

  @Override
  public Dimension getPreferredSize() {
    final Dimension pref = super.getPreferredSize();
    final Dimension min = this.getMinimumSize();
    if (min != null && pref.width < min.width) {
      return new Dimension(min.width, pref.height);
    }
    return pref;
  }

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return this.getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(final Rectangle visibleRect, final int orientation, final int direction) {
    return 16;
  }

  @Override
  public int getScrollableBlockIncrement(final Rectangle visibleRect, final int orientation, final int direction) {
    return orientation == SwingConstants.VERTICAL
        ? Math.max(16, visibleRect.height - 16)
        : Math.max(16, visibleRect.width - 16);
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    final Container parent = this.getParent();
    if (parent instanceof JViewport) {
      return parent.getWidth() >= this.getMinimumSize().width;
    }
    return true;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    final Container parent = this.getParent();
    if (parent instanceof JViewport) {
      return parent.getHeight() >= this.getPreferredSize().height;
    }
    return false;
  }

  public boolean save() {
    final AbstractSettingsUI ui = this.settingsUI;
    if (ui != null) {
      try {
        ui.save();
      } catch (final ValidationException ve) {
        JOptionPane.showMessageDialog(this, ve.getMessage());
        return false;
      }
    }
    return true;
  }

  public void restoreDefaults() {
    final AbstractSettingsUI ui = this.settingsUI;
    if (ui != null) {
      ui.restoreDefaults();
    }
  }

  public void setSettingsUI(final AbstractSettingsUI ui) {
    this.settingsUI = ui;
    this.removeAll();
    if (ui != null) {
      this.add(ui);
    }
    this.revalidate();
    this.repaint();
  }
}
