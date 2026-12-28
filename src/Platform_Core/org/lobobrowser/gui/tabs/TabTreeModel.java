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

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.ua.NavigatorFrame;

/**
 * Tree-backed tab model supporting ordered root tabs, nested child tabs,
 * collapse state, cycle-safe reparenting, and DFS pre-order flattened views.
 * Horizontal tab bars consume {@link #getFlattenedTabs()}; future vertical tree
 * tab bars consume {@link #getRootTabs()} and {@link TabNode#isCollapsed()}.
 */
public class TabTreeModel {
  public enum CloseChildrenPolicy {
    REPARENT_TO_PARENT, CLOSE_SUBTREE
  }

  private static final class RemovedRecord {
    final TabNode tab;
    final @Nullable TabNode oldParent;
    final int oldChildIndex;

    RemovedRecord(final TabNode tab, final @Nullable TabNode oldParent, final int oldChildIndex) {
      this.tab = tab;
      this.oldParent = oldParent;
      this.oldChildIndex = oldChildIndex;
    }
  }

  private final AtomicLong nextId = new AtomicLong(1);
  private final List<TabNode> roots = new ArrayList<>();
  private final Map<Long, TabNode> byId = new HashMap<>();
  private final Map<FramePanel, TabNode> byFrame = new HashMap<>();
  private final CopyOnWriteArrayList<TabModelListener> listeners = new CopyOnWriteArrayList<>();

  private @Nullable TabNode activeTab;

  public void addListener(final TabModelListener listener) {
    if (listener != null) {
      this.listeners.addIfAbsent(listener);
    }
  }

  public void removeListener(final TabModelListener listener) {
    if (listener != null) {
      this.listeners.remove(listener);
    }
  }

  public TabNode createAndAddTab(final FramePanel framePanel, final @Nullable String windowId,
      final @Nullable TabNode parent, final int childIndex, final boolean select) {
    Objects.requireNonNull(framePanel, "framePanel");
    final TabNode newTab;
    final TabNode resolvedParent;
    final int insertedIndex;
    final TabNode oldActive;
    final boolean selectionChanged;

    synchronized (this) {
      if (this.byFrame.containsKey(framePanel)) {
        throw new IllegalArgumentException("FramePanel is already registered in this TabTreeModel");
      }
      resolvedParent = (parent != null && this.byId.containsKey(parent.getId())) ? parent : null;
      newTab = new TabNode(this.nextId.getAndIncrement(), framePanel, windowId);
      final List<TabNode> siblings = resolvedParent == null ? this.roots : resolvedParent.children;
      if ((childIndex < 0) || (childIndex > siblings.size())) {
        insertedIndex = siblings.size();
      } else {
        insertedIndex = childIndex;
      }
      newTab.parent = resolvedParent;
      siblings.add(insertedIndex, newTab);
      this.byId.put(newTab.getId(), newTab);
      this.byFrame.put(framePanel, newTab);

      oldActive = this.activeTab;
      if (select || (oldActive == null)) {
        expandAncestorsLocked(newTab);
        this.activeTab = newTab;
        selectionChanged = (oldActive != newTab);
      } else {
        selectionChanged = false;
      }
    }

    for (final TabModelListener listener : this.listeners) {
      listener.tabAdded(newTab, resolvedParent, insertedIndex);
    }
    if (selectionChanged) {
      for (final TabModelListener listener : this.listeners) {
        listener.tabSelected(oldActive, newTab);
      }
    }
    return newTab;
  }

  public TabNode addChildTab(final FramePanel framePanel, final @Nullable String windowId,
      final @Nullable TabNode parent, final boolean select) {
    return createAndAddTab(framePanel, windowId, parent, -1, select);
  }

  /**
   * Removes {@code tab} (and its descendants when {@code policy == CLOSE_SUBTREE}).
   * Returns all removed nodes so the caller can cancel requests and dispose their
   * {@link FramePanel}s and {@code NetworkContext}s.
   */
  public List<TabNode> closeTab(final TabNode tab, final CloseChildrenPolicy policy) {
    if (tab == null) {
      return Collections.emptyList();
    }
    final CloseChildrenPolicy effectivePolicy = policy == null ? CloseChildrenPolicy.REPARENT_TO_PARENT : policy;
    final List<RemovedRecord> removedRecords = new ArrayList<>();
    final List<TabNode> removedNodes = new ArrayList<>();
    final TabNode oldActive;
    final TabNode newActive;
    final boolean selectionChanged;

    synchronized (this) {
      if (!this.byId.containsKey(tab.getId())) {
        return Collections.emptyList();
      }
      oldActive = this.activeTab;

      final TabNode parent = tab.parent;
      final List<TabNode> siblings = parent == null ? this.roots : parent.children;
      final int tabIndex = siblings.indexOf(tab);
      if (tabIndex < 0) {
        return Collections.emptyList();
      }

      // Compute pre-order snapshot before mutation for fallback selection.
      final List<TabNode> preOrderBefore = getFlattenedTabsLocked();
      final int preOrderIndex = preOrderBefore.indexOf(tab);

      if (effectivePolicy == CloseChildrenPolicy.CLOSE_SUBTREE) {
        collectSubtreePostOrder(tab, removedRecords);
        siblings.remove(tabIndex);
        tab.parent = null;
        for (final RemovedRecord rec : removedRecords) {
          this.byId.remove(rec.tab.getId());
          this.byFrame.remove(rec.tab.getFramePanel());
          removedNodes.add(rec.tab);
        }
      } else {
        // REPARENT_TO_PARENT: splice tab's children into tab's former position.
        final List<TabNode> promotedChildren = new ArrayList<>(tab.children);
        tab.children.clear();
        siblings.remove(tabIndex);
        int insertAt = tabIndex;
        for (final TabNode child : promotedChildren) {
          child.parent = parent;
          siblings.add(insertAt++, child);
        }
        tab.parent = null;
        this.byId.remove(tab.getId());
        this.byFrame.remove(tab.getFramePanel());
        removedRecords.add(new RemovedRecord(tab, parent, tabIndex));
        removedNodes.add(tab);
      }

      final Set<TabNode> removedSet = new HashSet<>(removedNodes);
      if ((oldActive != null) && removedSet.contains(oldActive)) {
        newActive = pickFallbackActiveLocked(parent, siblings, tabIndex, preOrderBefore, preOrderIndex, removedSet);
        if (newActive != null) {
          expandAncestorsLocked(newActive);
        }
        this.activeTab = newActive;
        selectionChanged = true;
      } else {
        newActive = oldActive;
        selectionChanged = false;
      }
    }

    for (final RemovedRecord rec : removedRecords) {
      for (final TabModelListener listener : this.listeners) {
        listener.tabRemoved(rec.tab, rec.oldParent, rec.oldChildIndex);
      }
    }
    if (selectionChanged) {
      for (final TabModelListener listener : this.listeners) {
        listener.tabSelected(oldActive, newActive);
      }
    }
    return Collections.unmodifiableList(removedNodes);
  }

  private void collectSubtreePostOrder(final TabNode node, final List<RemovedRecord> out) {
    final List<TabNode> childrenCopy = new ArrayList<>(node.children);
    for (int i = childrenCopy.size() - 1; i >= 0; i--) {
      final TabNode child = childrenCopy.get(i);
      collectSubtreePostOrder(child, out);
    }
    final int idx = node.parent == null ? this.roots.indexOf(node) : node.parent.children.indexOf(node);
    out.add(new RemovedRecord(node, node.parent, idx));
    node.children.clear();
  }

  private @Nullable TabNode pickFallbackActiveLocked(final @Nullable TabNode oldParent,
      final List<TabNode> siblingsAfterRemoval, final int removedIndex,
      final List<TabNode> preOrderBefore, final int preOrderIndex,
      final Set<TabNode> removedSet) {
    // 1. Next sibling (now sitting at removedIndex, if it wasn't removed)
    if (removedIndex < siblingsAfterRemoval.size()) {
      final TabNode candidate = siblingsAfterRemoval.get(removedIndex);
      if (!removedSet.contains(candidate)) {
        return candidate;
      }
    }
    // 2. Previous sibling
    if ((removedIndex - 1) >= 0 && (removedIndex - 1) < siblingsAfterRemoval.size()) {
      final TabNode candidate = siblingsAfterRemoval.get(removedIndex - 1);
      if (!removedSet.contains(candidate)) {
        return candidate;
      }
    }
    // 3. Parent
    if ((oldParent != null) && !removedSet.contains(oldParent) && this.byId.containsKey(oldParent.getId())) {
      return oldParent;
    }
    // 4. Next in pre-order
    if (preOrderIndex >= 0) {
      for (int i = preOrderIndex + 1; i < preOrderBefore.size(); i++) {
        final TabNode candidate = preOrderBefore.get(i);
        if (!removedSet.contains(candidate) && this.byId.containsKey(candidate.getId())) {
          return candidate;
        }
      }
      // 5. Previous in pre-order
      for (int i = preOrderIndex - 1; i >= 0; i--) {
        final TabNode candidate = preOrderBefore.get(i);
        if (!removedSet.contains(candidate) && this.byId.containsKey(candidate.getId())) {
          return candidate;
        }
      }
    }
    // 6. Any remaining root
    return this.roots.isEmpty() ? null : this.roots.get(0);
  }

  public void moveTab(final TabNode tab, final @Nullable TabNode newParent, final int newChildIndex) {
    Objects.requireNonNull(tab, "tab");
    final TabNode oldParent;
    final int oldIndex;
    final int actualNewIndex;

    synchronized (this) {
      if (!this.byId.containsKey(tab.getId())) {
        throw new IllegalArgumentException("Tab does not belong to this TabTreeModel");
      }
      if ((newParent != null) && !this.byId.containsKey(newParent.getId())) {
        throw new IllegalArgumentException("Target parent tab does not belong to this TabTreeModel");
      }
      if ((newParent != null) && ((newParent == tab) || tab.isAncestorOf(newParent))) {
        throw new IllegalArgumentException("Cannot move tab under itself or its descendant");
      }

      oldParent = tab.parent;
      final List<TabNode> oldSiblings = oldParent == null ? this.roots : oldParent.children;
      oldIndex = oldSiblings.indexOf(tab);
      if (oldIndex < 0) {
        return;
      }

      final List<TabNode> newSiblings = newParent == null ? this.roots : newParent.children;
      int targetIndex = newChildIndex < 0 ? newSiblings.size() : newChildIndex;
      if ((oldParent == newParent) && (targetIndex > oldIndex)) {
        targetIndex--;
      }
      oldSiblings.remove(oldIndex);
      if (targetIndex > newSiblings.size()) {
        targetIndex = newSiblings.size();
      }
      if (targetIndex < 0) {
        targetIndex = 0;
      }
      tab.parent = newParent;
      newSiblings.add(targetIndex, tab);
      actualNewIndex = targetIndex;

      if ((oldParent == newParent) && (oldIndex == actualNewIndex)) {
        return;
      }
    }

    for (final TabModelListener listener : this.listeners) {
      listener.tabMoved(tab, oldParent, oldIndex, newParent, actualNewIndex);
    }
  }

  public void setCollapsed(final TabNode tab, final boolean collapsed) {
    if (tab == null) {
      return;
    }
    final boolean changed;
    final TabNode oldActive;
    final boolean selectionChanged;

    synchronized (this) {
      if (!this.byId.containsKey(tab.getId())) {
        return;
      }
      changed = (tab.collapsed != collapsed);
      if (!changed) {
        return;
      }
      tab.collapsed = collapsed;
      oldActive = this.activeTab;
      if (collapsed && (oldActive != null) && tab.isAncestorOf(oldActive)) {
        this.activeTab = tab;
        selectionChanged = true;
      } else {
        selectionChanged = false;
      }
    }

    final EnumSet<TabChangeKind> kinds = EnumSet.of(TabChangeKind.COLLAPSED);
    for (final TabModelListener listener : this.listeners) {
      listener.tabUpdated(tab, kinds);
    }
    if (selectionChanged) {
      for (final TabModelListener listener : this.listeners) {
        listener.tabSelected(oldActive, tab);
      }
    }
  }

  public boolean selectTab(final @Nullable TabNode tab) {
    final TabNode oldActive;
    final List<TabNode> expandedAncestors = new ArrayList<>();

    synchronized (this) {
      if ((tab == null) || !this.byId.containsKey(tab.getId())) {
        return false;
      }
      if (this.activeTab == tab) {
        return true;
      }
      expandAncestorsLocked(tab, expandedAncestors);
      oldActive = this.activeTab;
      this.activeTab = tab;
    }

    final EnumSet<TabChangeKind> collapseChange = EnumSet.of(TabChangeKind.COLLAPSED);
    for (final TabNode expanded : expandedAncestors) {
      for (final TabModelListener listener : this.listeners) {
        listener.tabUpdated(expanded, collapseChange);
      }
    }
    for (final TabModelListener listener : this.listeners) {
      listener.tabSelected(oldActive, tab);
    }
    return true;
  }

  private void expandAncestorsLocked(final TabNode tab) {
    TabNode cursor = tab.parent;
    while (cursor != null) {
      cursor.collapsed = false;
      cursor = cursor.parent;
    }
  }

  private void expandAncestorsLocked(final TabNode tab, final List<TabNode> expandedOut) {
    TabNode cursor = tab.parent;
    while (cursor != null) {
      if (cursor.collapsed) {
        cursor.collapsed = false;
        expandedOut.add(cursor);
      }
      cursor = cursor.parent;
    }
  }

  public boolean selectNextVisible() {
    final TabNode next;
    synchronized (this) {
      final List<TabNode> visible = getVisibleFlattenedTabsLocked();
      if (visible.size() <= 1) {
        return false;
      }
      final int idx = visible.indexOf(this.activeTab);
      next = visible.get((idx + 1) % visible.size());
    }
    return selectTab(next);
  }

  public boolean selectPreviousVisible() {
    final TabNode prev;
    synchronized (this) {
      final List<TabNode> visible = getVisibleFlattenedTabsLocked();
      if (visible.size() <= 1) {
        return false;
      }
      final int idx = visible.indexOf(this.activeTab);
      final int target = idx <= 0 ? visible.size() - 1 : idx - 1;
      prev = visible.get(target);
    }
    return selectTab(prev);
  }

  public boolean selectFlatIndex(final int index) {
    final TabNode target;
    synchronized (this) {
      final List<TabNode> visible = getVisibleFlattenedTabsLocked();
      if ((index < 0) || (index >= visible.size())) {
        return false;
      }
      target = visible.get(index);
    }
    return selectTab(target);
  }

  public boolean selectLastVisible() {
    final TabNode target;
    synchronized (this) {
      final List<TabNode> visible = getVisibleFlattenedTabsLocked();
      if (visible.isEmpty()) {
        return false;
      }
      target = visible.get(visible.size() - 1);
    }
    return selectTab(target);
  }

  public void notifyTabUpdated(final TabNode tab, final EnumSet<TabChangeKind> changes) {
    if ((tab == null) || (changes == null) || changes.isEmpty()) {
      return;
    }
    synchronized (this) {
      if (!this.byId.containsKey(tab.getId())) {
        return;
      }
    }
    final EnumSet<TabChangeKind> copy = EnumSet.copyOf(changes);
    for (final TabModelListener listener : this.listeners) {
      listener.tabUpdated(tab, copy);
    }
  }

  public synchronized @Nullable TabNode getActiveTab() {
    return this.activeTab;
  }

  public synchronized @Nullable TabNode getTabById(final long id) {
    return this.byId.get(id);
  }

  public synchronized @Nullable TabNode getTabByFrame(final @Nullable NavigatorFrame frame) {
    if (frame == null) {
      return null;
    }
    final NavigatorFrame top = frame.getTopFrame();
    if (top instanceof FramePanel) {
      return this.byFrame.get(top);
    }
    return null;
  }

  public synchronized @Nullable TabNode getTabByWindowId(final @Nullable String windowId) {
    if ((windowId == null) || windowId.isEmpty()) {
      return null;
    }
    for (final TabNode node : this.byId.values()) {
      if (windowId.equals(node.getWindowId())) {
        return node;
      }
    }
    return null;
  }

  public synchronized List<TabNode> getRootTabs() {
    return Collections.unmodifiableList(new ArrayList<>(this.roots));
  }

  public synchronized List<TabNode> getFlattenedTabs() {
    return Collections.unmodifiableList(getFlattenedTabsLocked());
  }

  private List<TabNode> getFlattenedTabsLocked() {
    final List<TabNode> out = new ArrayList<>(this.byId.size());
    for (final TabNode root : this.roots) {
      appendPreOrder(root, out, false);
    }
    return out;
  }

  public synchronized List<TabNode> getVisibleFlattenedTabs() {
    return Collections.unmodifiableList(getVisibleFlattenedTabsLocked());
  }

  private List<TabNode> getVisibleFlattenedTabsLocked() {
    final List<TabNode> out = new ArrayList<>(this.byId.size());
    for (final TabNode root : this.roots) {
      appendPreOrder(root, out, true);
    }
    return out;
  }

  private static void appendPreOrder(final TabNode node, final List<TabNode> out, final boolean skipCollapsed) {
    out.add(node);
    if (skipCollapsed && node.collapsed) {
      return;
    }
    for (final TabNode child : node.children) {
      appendPreOrder(child, out, skipCollapsed);
    }
  }

  public synchronized int getTabCount() {
    return this.byId.size();
  }

  public synchronized boolean isEmpty() {
    return this.byId.isEmpty();
  }
}
