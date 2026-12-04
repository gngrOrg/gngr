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
package org.lobobrowser.html;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Alignment options for CSSOM View {@code Element.scrollIntoView()} positioning.
 */
public enum ScrollLogicalPosition {
  START,
  CENTER,
  END,
  NEAREST;

  public static ScrollLogicalPosition parse(final @Nullable String value, final ScrollLogicalPosition defaultValue) {
    if ("start".equals(value)) {
      return START;
    } else if ("center".equals(value)) {
      return CENTER;
    } else if ("end".equals(value)) {
      return END;
    } else if ("nearest".equals(value)) {
      return NEAREST;
    }
    return defaultValue;
  }
}
