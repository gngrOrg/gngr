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

final class IntrinsicWidths {
  static final IntrinsicWidths ZERO = new IntrinsicWidths(0, 0);

  final int minContentWidth;
  final int maxContentWidth;

  IntrinsicWidths(final int minContentWidth, final int maxContentWidth) {
    final int minW = Math.max(0, minContentWidth);
    this.minContentWidth = minW;
    this.maxContentWidth = Math.max(minW, maxContentWidth);
  }
}
