/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 The Lobo Project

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

import java.awt.Point;
import java.awt.Rectangle;

import org.lobobrowser.html.ScrollLogicalPosition;

/**
 * Renderable collection that manages horizontal and/or vertical scrollbars and
 * exposes scrolling operations to host panels.
 */
public interface ScrollableRenderable extends RCollection {
  boolean hasHScrollBar();

  boolean hasVScrollBar();

  boolean isScrollable();

  boolean scrollByUnits(int orientation, int units);

  boolean scrollBy(int orientation, int offset);

  void scrollTo(Rectangle bounds, boolean xIfNeeded, boolean yIfNeeded);

  void scrollTo(Rectangle bounds, ScrollLogicalPosition block, ScrollLogicalPosition inline);

  RCollection getScrollViewport();

  Point getScrollContentOrigin();
}
