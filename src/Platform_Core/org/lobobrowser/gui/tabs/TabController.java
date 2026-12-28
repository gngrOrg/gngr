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

import org.eclipse.jdt.annotation.Nullable;

/**
 * Operations invoked by any {@link TabBarView} (horizontal strip or vertical
 * hierarchical tree) against the owning window's tab model.
 */
public interface TabController {
  void selectTab(long tabId);

  void closeTab(long tabId);

  void closeSubtree(long tabId);

  void closeOtherTabs(long tabId);

  void closeTabsAfter(long tabId);

  void openNewRootTab();

  void openChildTab(long parentTabId);

  void duplicateTab(long tabId);

  void reloadTab(long tabId);

  void toggleCollapsed(long tabId);

  void moveTab(long tabId, @Nullable Long newParentId, int newChildIndex);
}
