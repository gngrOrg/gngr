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
import java.net.MalformedURLException;

import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLTableRowElementImpl;
import org.lobobrowser.util.gui.ColorFactory;

public class TableRowRenderState extends StyleSheetRenderState {
  private BackgroundInfo backgroundInfo = INVALID_BACKGROUND_INFO;

  public TableRowRenderState(final RenderState prevRenderState, final HTMLElementImpl element) {
    super(prevRenderState, element);
  }

  @Override
  protected int getDefaultDisplay() {
    return DISPLAY_TABLE_ROW;
  }

  @Override
  public void invalidate() {
    super.invalidate();
    this.backgroundInfo = INVALID_BACKGROUND_INFO;
  }

  @Override
  public BackgroundInfo getBackgroundInfo() {
    BackgroundInfo binfo = this.backgroundInfo;
    if (binfo != INVALID_BACKGROUND_INFO) {
      return binfo;
    }
    binfo = super.getBackgroundInfo();
    final HTMLTableRowElementImpl element = (HTMLTableRowElementImpl) this.element;
    if ((binfo == null) || (binfo.backgroundColor == null)) {
      final String bgColor = element.getBgColor();
      if ((bgColor != null) && !"".equals(bgColor)) {
        final Color bgc = ColorFactory.getInstance().getColor(bgColor);
        if (binfo == null) {
          binfo = new BackgroundInfo();
        }
        binfo.backgroundColor = bgc;
      }
    }
    if ((binfo == null) || (binfo.backgroundImage == null)) {
      final String background = element.getAttribute("background");
      if ((background != null) && !"".equals(background)) {
        if (binfo == null) {
          binfo = new BackgroundInfo();
        }
        try {
          binfo.backgroundImage = this.document.getFullURL(background);
        } catch (final MalformedURLException mfe) {
          throw new IllegalArgumentException(mfe);
        }
      }
    }
    this.backgroundInfo = binfo;
    return binfo;
  }
}
