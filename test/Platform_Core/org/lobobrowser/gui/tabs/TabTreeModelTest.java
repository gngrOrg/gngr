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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.gui.tabs.TabTreeModel.CloseChildrenPolicy;

class TabTreeModelTest {

  private static FramePanel newFrame() {
    return new FramePanel();
  }

  private static List<Long> ids(final List<TabNode> nodes) {
    final List<Long> out = new ArrayList<>(nodes.size());
    for (final TabNode n : nodes) {
      out.add(n.getId());
    }
    return out;
  }

  @Test
  void rootAndChildInsertionProducesPreOrderFlatteningAndDepths() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, true);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);
    final TabNode a1 = model.addChildTab(newFrame(), "child-a1", a, false);
    final TabNode a2 = model.addChildTab(newFrame(), "child-a2", a, false);
    final TabNode a1i = model.addChildTab(newFrame(), null, a1, false);

    assertEquals(0, a.getDepth());
    assertEquals(1, a1.getDepth());
    assertEquals(2, a1i.getDepth());
    assertEquals(4, a.getSubtreeSize());
    assertTrue(a.isAncestorOf(a1i));
    assertTrue(a1.isAncestorOf(a1i));
    assertFalse(a1.isAncestorOf(a2));
    assertFalse(a.isAncestorOf(b));
    assertSame(a1, model.getTabByWindowId("child-a1"));

    assertEquals(List.of(a.getId(), b.getId()), ids(model.getRootTabs()));
    assertEquals(List.of(a.getId(), a1.getId(), a1i.getId(), a2.getId(), b.getId()), ids(model.getFlattenedTabs()));
    assertSame(a, model.getActiveTab());
  }

  @Test
  void collapsingHidesDescendantsAndAutoSelectsAncestorIfActiveHidden() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, true);
    final TabNode a1 = model.addChildTab(newFrame(), null, a, false);
    final TabNode a1i = model.addChildTab(newFrame(), null, a1, true);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);

    assertSame(a1i, model.getActiveTab());

    final List<String> events = new ArrayList<>();
    model.addListener(new TabModelListener() {
      @Override
      public void tabSelected(final @Nullable TabNode oldActive, final @Nullable TabNode newActive) {
        events.add("select:" + (oldActive == null ? "null" : oldActive.getId())
            + "->" + (newActive == null ? "null" : newActive.getId()));
      }

      @Override
      public void tabUpdated(final TabNode tab, final EnumSet<TabChangeKind> changes) {
        events.add("update:" + tab.getId() + ":" + changes);
      }
    });

    model.setCollapsed(a, true);

    assertSame(a, model.getActiveTab());
    assertEquals(List.of(a.getId(), b.getId()), ids(model.getVisibleFlattenedTabs()));
    assertEquals(List.of(a.getId(), a1.getId(), a1i.getId(), b.getId()), ids(model.getFlattenedTabs()));
    assertTrue(events.contains("update:" + a.getId() + ":[COLLAPSED]"));
    assertTrue(events.contains("select:" + a1i.getId() + "->" + a.getId()));

    // Selecting a hidden descendant auto-expands ancestors.
    assertTrue(model.selectTab(a1i));
    assertFalse(a.isCollapsed());
    assertFalse(a1.isCollapsed());
    assertSame(a1i, model.getActiveTab());
    assertEquals(List.of(a.getId(), a1.getId(), a1i.getId(), b.getId()), ids(model.getVisibleFlattenedTabs()));
  }

  @Test
  void closeTabReparentsChildrenAtClosedPosition() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, true);
    final TabNode a1 = model.addChildTab(newFrame(), null, a, false);
    final TabNode a2 = model.addChildTab(newFrame(), null, a, false);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);

    final List<TabNode> removed = model.closeTab(a, CloseChildrenPolicy.REPARENT_TO_PARENT);

    assertEquals(List.of(a.getId()), ids(removed));
    assertNull(a1.getParent());
    assertNull(a2.getParent());
    assertEquals(List.of(a1.getId(), a2.getId(), b.getId()), ids(model.getRootTabs()));
    assertEquals(List.of(a1.getId(), a2.getId(), b.getId()), ids(model.getFlattenedTabs()));
    // Active tab 'a' was replaced at index 0 by promoted child 'a1'.
    assertSame(a1, model.getActiveTab());
  }

  @Test
  void closeTabSubtreeRemovesEntireBranch() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, false);
    final TabNode a1 = model.addChildTab(newFrame(), null, a, false);
    final TabNode a1i = model.addChildTab(newFrame(), null, a1, true);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);

    final List<TabNode> removed = model.closeTab(a, CloseChildrenPolicy.CLOSE_SUBTREE);

    assertEquals(3, removed.size());
    assertTrue(ids(removed).containsAll(List.of(a.getId(), a1.getId(), a1i.getId())));
    assertEquals(1, model.getTabCount());
    assertSame(b, model.getActiveTab());
  }

  @Test
  void activeTabFallbackPrefersNextSiblingThenPrevSiblingThenParent() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode p = model.createAndAddTab(newFrame(), null, null, -1, false);
    final TabNode c1 = model.addChildTab(newFrame(), null, p, false);
    final TabNode c2 = model.addChildTab(newFrame(), null, p, true);
    final TabNode c3 = model.addChildTab(newFrame(), null, p, false);

    // Close c2 -> selects next sibling c3
    model.closeTab(c2, CloseChildrenPolicy.REPARENT_TO_PARENT);
    assertSame(c3, model.getActiveTab());

    // Close c3 -> selects prev sibling c1
    model.closeTab(c3, CloseChildrenPolicy.REPARENT_TO_PARENT);
    assertSame(c1, model.getActiveTab());

    // Close c1 -> selects parent p
    model.closeTab(c1, CloseChildrenPolicy.REPARENT_TO_PARENT);
    assertSame(p, model.getActiveTab());

    // Close p -> model is empty, active is null
    model.closeTab(p, CloseChildrenPolicy.REPARENT_TO_PARENT);
    assertNull(model.getActiveTab());
    assertTrue(model.isEmpty());
  }

  @Test
  void moveTabSupportsReorderReparentAndRejectsCycles() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, true);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);
    final TabNode c = model.createAndAddTab(newFrame(), null, null, -1, false);
    final TabNode a1 = model.addChildTab(newFrame(), null, a, false);

    // Reorder root: move a after c
    model.moveTab(a, null, 3);
    assertEquals(List.of(b.getId(), c.getId(), a.getId()), ids(model.getRootTabs()));

    // Reparent b under a1
    model.moveTab(b, a1, 0);
    assertSame(a1, b.getParent());
    assertEquals(List.of(c.getId(), a.getId(), a1.getId(), b.getId()), ids(model.getFlattenedTabs()));

    // Reject self-parenting and descendant cycle
    assertThrows(IllegalArgumentException.class, () -> model.moveTab(a, a, 0));
    assertThrows(IllegalArgumentException.class, () -> model.moveTab(a, b, 0));
    assertEquals(List.of(c.getId(), a.getId(), a1.getId(), b.getId()), ids(model.getFlattenedTabs()));
  }

  @Test
  void navigationHelpersWrapAcrossVisibleTabs() {
    final TabTreeModel model = new TabTreeModel();
    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, true);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);
    final TabNode c = model.createAndAddTab(newFrame(), null, null, -1, false);

    assertTrue(model.selectPreviousVisible());
    assertSame(c, model.getActiveTab());
    assertTrue(model.selectNextVisible());
    assertSame(a, model.getActiveTab());
    assertTrue(model.selectFlatIndex(1));
    assertSame(b, model.getActiveTab());
    assertFalse(model.selectFlatIndex(5));
    assertTrue(model.selectLastVisible());
    assertSame(c, model.getActiveTab());
  }

  @Test
  void listenerReceivesAddRemoveMoveSelectAndUpdateEvents() {
    final TabTreeModel model = new TabTreeModel();
    final List<String> log = new ArrayList<>();
    model.addListener(new TabModelListener() {
      @Override
      public void tabAdded(final TabNode tab, final @Nullable TabNode parent, final int childIndex) {
        log.add("add:" + tab.getId());
      }

      @Override
      public void tabRemoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldChildIndex) {
        log.add("remove:" + tab.getId());
      }

      @Override
      public void tabMoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldIndex,
          final @Nullable TabNode newParent, final int newIndex) {
        log.add("move:" + tab.getId());
      }

      @Override
      public void tabSelected(final @Nullable TabNode oldActive, final @Nullable TabNode newActive) {
        log.add("select:" + (newActive == null ? "null" : newActive.getId()));
      }

      @Override
      public void tabUpdated(final TabNode tab, final EnumSet<TabChangeKind> changes) {
        log.add("update:" + tab.getId());
      }
    });

    final TabNode a = model.createAndAddTab(newFrame(), null, null, -1, true);
    final TabNode b = model.createAndAddTab(newFrame(), null, null, -1, false);
    model.moveTab(b, a, 0);
    model.notifyTabUpdated(a, EnumSet.of(TabChangeKind.TITLE));
    model.closeTab(b, CloseChildrenPolicy.REPARENT_TO_PARENT);

    assertEquals(List.of(
        "add:" + a.getId(),
        "select:" + a.getId(),
        "add:" + b.getId(),
        "move:" + b.getId(),
        "update:" + a.getId(),
        "remove:" + b.getId()), log);
  }
}
