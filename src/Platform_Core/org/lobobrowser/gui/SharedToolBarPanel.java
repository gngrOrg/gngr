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
package org.lobobrowser.gui;

import java.awt.Dimension;

import javax.swing.BoxLayout;
import javax.swing.JPanel;

/**
 * The shared toolbar component.
 */
public class SharedToolBarPanel extends JPanel {
  private static final long serialVersionUID = 1003794828868016488L;

  public SharedToolBarPanel() {
    this.setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
  }

  @Override
  public Dimension getPreferredSize() {
    if (getComponentCount() == 0) {
      return new Dimension(0, 0);
    }
    return UiFontScaler.computeChromeBarPreferredSize(this, 32);
  }
}
