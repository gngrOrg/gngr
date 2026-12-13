/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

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

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.html.style;

import java.awt.Color;

public class BackgroundInfo {
  public Color backgroundColor;
  public java.net.URL backgroundImage;
  public boolean backgroundXPositionAbsolute;
  public int backgroundXPosition;
  public boolean backgroundYPositionAbsolute;
  public int backgroundYPosition;
  public int backgroundRepeat = BR_REPEAT;
  public int backgroundSizeMode = BS_EXPLICIT;
  public int backgroundSizeWidthType = BS_DIM_AUTO;
  public double backgroundSizeWidth;
  public int backgroundSizeHeightType = BS_DIM_AUTO;
  public double backgroundSizeHeight;

  public static final int BR_REPEAT = 0;
  public static final int BR_NO_REPEAT = 1;
  public static final int BR_REPEAT_X = 2;
  public static final int BR_REPEAT_Y = 3;

  public static final int BS_EXPLICIT = 0;
  public static final int BS_CONTAIN = 1;
  public static final int BS_COVER = 2;

  public static final int BS_DIM_AUTO = 0;
  public static final int BS_DIM_LENGTH = 1;
  public static final int BS_DIM_PERCENT = 2;

  @Override
  public String toString() {
    return "BackgroundInfo [color=" + backgroundColor + ", img=" + backgroundImage + ", xposAbs="
        + backgroundXPositionAbsolute + ", xpos=" + backgroundXPosition + ", yposAbs="
        + backgroundYPositionAbsolute + ", ypos=" + backgroundYPosition + ", repeat=" + backgroundRepeat
        + ", sizeMode=" + backgroundSizeMode + ", sizeWType=" + backgroundSizeWidthType + ", sizeW="
        + backgroundSizeWidth + ", sizeHType=" + backgroundSizeHeightType + ", sizeH=" + backgroundSizeHeight + "]";
  }
}
