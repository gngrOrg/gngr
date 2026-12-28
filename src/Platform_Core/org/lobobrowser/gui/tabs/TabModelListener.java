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
package org.lobobrowser.gui.tabs;

import java.util.EnumSet;
import java.util.EventListener;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Listener for structural and metadata updates on a {@link TabTreeModel}.
 */
public interface TabModelListener extends EventListener {
  default void tabAdded(final TabNode tab, final @Nullable TabNode parent, final int childIndex) {
  }

  default void tabRemoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldChildIndex) {
  }

  default void tabMoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldIndex,
      final @Nullable TabNode newParent, final int newIndex) {
  }

  default void tabSelected(final @Nullable TabNode oldActive, final @Nullable TabNode newActive) {
  }

  default void tabUpdated(final TabNode tab, final EnumSet<TabChangeKind> changes) {
  }
}
