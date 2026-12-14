/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

    This program is free software; you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation; either version 2 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License along
    with this program; if not, write to the Free Software Foundation, Inc.,
    51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.lobobrowser.html.style;

/**
 * Immutable computed value representation for CSS {@code line-height}.
 * Unitless numbers store the multiplier so descendants inherit the factor,
 * whereas lengths and percentages store computed pixel sizes.
 */
public final class LineHeightInfo {
  public static final int TYPE_NORMAL = 0;
  public static final int TYPE_NUMBER = 1;
  public static final int TYPE_LENGTH = 2;

  public static final LineHeightInfo NORMAL = new LineHeightInfo(TYPE_NORMAL, 0.0);

  private final int type;
  private final double value;

  private LineHeightInfo(final int type, final double value) {
    this.type = type;
    this.value = value;
  }

  public static LineHeightInfo ofNumber(final double factor) {
    return new LineHeightInfo(TYPE_NUMBER, factor);
  }

  public static LineHeightInfo ofLength(final double pixels) {
    return new LineHeightInfo(TYPE_LENGTH, pixels);
  }

  public boolean isNormal() {
    return this.type == TYPE_NORMAL;
  }

  public int getType() {
    return this.type;
  }

  public double getValue() {
    return this.value;
  }

  public int resolve(final RenderState renderState) {
    switch (this.type) {
    case TYPE_NUMBER:
      return (int) Math.max(0L, Math.round(renderState.getComputedFontSize() * this.value));
    case TYPE_LENGTH:
      return (int) Math.max(0L, Math.round(this.value));
    case TYPE_NORMAL:
    default:
      return renderState.getFontMetrics().getHeight();
    }
  }
}
