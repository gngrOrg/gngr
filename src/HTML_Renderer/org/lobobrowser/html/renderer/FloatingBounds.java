/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The XAMJ Project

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
package org.lobobrowser.html.renderer;

sealed interface FloatingBounds permits CombinedFloatingBounds, FloatingViewportBounds, ShiftedFloatingBounds {
  /**
   * The offset from the left at the given Y, not counting insets.
   */
  public int getLeft(int y);

  /**
   * The maximum offset from the left across the vertical range [yStart, yEnd), not counting insets.
   */
  public int getLeft(int yStart, int yEnd);

  /**
   * The offset from the right at the given Y, not counting insets.
   */
  public int getRight(int y);

  /**
   * The maximum offset from the right across the vertical range [yStart, yEnd), not counting insets.
   */
  public int getRight(int yStart, int yEnd);

  /**
   * The Y at which the float clears starting at the given Y.
   */
  public int getClearY(int y);

  /**
   * The Y at which the first float clears. It does not recurse to check other
   * floats.
   */
  public int getFirstClearY(int y);

  /**
   * The earliest Y strictly greater than yStart at which any float overlapping [yStart, yEnd) clears.
   * Returns yStart if no float overlaps [yStart, yEnd).
   */
  public int getFirstClearY(int yStart, int yEnd);

  public int getLeftClearY(int y);

  public int getRightClearY(int y);

  public int getMaxY();
}
