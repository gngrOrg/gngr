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
package org.lobobrowser.html.style;

import java.awt.Color;

public class OutlineInfo {
  public final int style;
  public final Color color;
  public final int width;

  public OutlineInfo(final int style, final Color color, final int width) {
    this.style = style;
    this.color = color;
    this.width = width;
  }

  public boolean isVisible() {
    return (this.style != HtmlValues.BORDER_STYLE_NONE)
        && (this.style != HtmlValues.BORDER_STYLE_HIDDEN)
        && (this.width > 0)
        && (this.color != null)
        && (this.color.getAlpha() > 0);
  }

  @Override
  public String toString() {
    return "OutlineInfo [style=" + this.style + ", color=" + this.color + ", width=" + this.width + "]";
  }
}
