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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BorderLayout;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.gui.UiFontScaler;
import org.lobobrowser.gui.tabs.TabTreeModel.CloseChildrenPolicy;

@Tag("gui")
class HorizontalTabBarTest {

  private JFrame frame;

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      if (frame != null) {
        frame.dispose();
        frame = null;
      }
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
        UiFontScaler.applyUiFontScale(1.0f);
      } catch (final Exception ignored) {
      }
    });
  }

  private static final class TestController implements TabController {
    final TabTreeModel model;
    final List<String> calls = new ArrayList<>();

    TestController(final TabTreeModel model) {
      this.model = model;
    }

    @Override
    public void selectTab(final long tabId) {
      calls.add("select:" + tabId);
      final TabNode node = model.getTabById(tabId);
      if (node != null) {
        model.selectTab(node);
      }
    }

    @Override
    public void closeTab(final long tabId) {
      calls.add("close:" + tabId);
      final TabNode node = model.getTabById(tabId);
      if (node != null) {
        model.closeTab(node, CloseChildrenPolicy.REPARENT_TO_PARENT);
      }
    }

    @Override
    public void closeSubtree(final long tabId) {
      calls.add("closeSubtree:" + tabId);
    }

    @Override
    public void closeOtherTabs(final long tabId) {
      calls.add("closeOthers:" + tabId);
    }

    @Override
    public void closeTabsAfter(final long tabId) {
      calls.add("closeAfter:" + tabId);
    }

    @Override
    public void openNewRootTab() {
      calls.add("newTab");
      model.createAndAddTab(new FramePanel(), null, null, -1, true);
    }

    @Override
    public void openChildTab(final long parentTabId) {
      calls.add("newChild:" + parentTabId);
    }

    @Override
    public void duplicateTab(final long tabId) {
      calls.add("duplicate:" + tabId);
    }

    @Override
    public void reloadTab(final long tabId) {
      calls.add("reload:" + tabId);
    }

    @Override
    public void toggleCollapsed(final long tabId) {
      calls.add("collapse:" + tabId);
    }

    @Override
    public void moveTab(final long tabId, final @Nullable Long newParentId, final int newChildIndex) {
      calls.add("move:" + tabId);
    }
  }

  @Test
  void horizontalTabBarSupportsNewSelectCloseMiddleClickAndOverflow() throws Exception {
    final TabTreeModel model = new TabTreeModel();
    final TestController controller = new TestController(model);
    final HorizontalTabBar[] barHolder = new HorizontalTabBar[1];
    final TabNode[] initialNodes = new TabNode[2];

    SwingUtilities.invokeAndWait(() -> {
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
      } catch (final Exception e) {
        throw new RuntimeException(e);
      }
      final HorizontalTabBar bar = new HorizontalTabBar();
      barHolder[0] = bar;
      bar.bind(model, controller);

      initialNodes[0] = model.createAndAddTab(new FramePanel(), null, null, -1, true);
      initialNodes[1] = model.createAndAddTab(new FramePanel(), null, null, -1, false);

      frame = new JFrame("HorizontalTabBarTest");
      frame.setLayout(new BorderLayout());
      frame.add(bar, BorderLayout.NORTH);
      frame.setSize(400, 120);
      frame.addNotify();
      frame.validate();

      assertEquals(2, bar.getDisplayedTabCount());
      assertTrue(bar.getTabItem(initialNodes[0].getId()).isActive());
      assertFalse(bar.getTabItem(initialNodes[1].getId()).isActive());

      // Click '+' button opens and selects a new tab.
      bar.getNewTabButton().doClick();
      assertEquals(3, model.getTabCount());
      assertEquals(3, bar.getDisplayedTabCount());
      assertTrue(controller.calls.contains("newTab"));

      // Close button on tab 2 removes it.
      bar.getTabItem(initialNodes[1].getId()).getCloseButton().doClick();
      assertEquals(2, model.getTabCount());
      assertEquals(2, bar.getDisplayedTabCount());

      // Middle-click on tab 1 closes it.
      final HorizontalTabItem item0 = bar.getTabItem(initialNodes[0].getId());
      item0.dispatchEvent(new MouseEvent(item0, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
          MouseEvent.BUTTON2_DOWN_MASK, 10, 10, 1, false, MouseEvent.BUTTON2));
      assertEquals(1, model.getTabCount());
      assertSame(model.getFlattenedTabs().get(0), model.getActiveTab());

      // Adding many tabs enables overflow scroll controls.
      for (int i = 0; i < 8; i++) {
        model.createAndAddTab(new FramePanel(), null, null, -1, false);
      }
      frame.validate();
      bar.validate();
      assertTrue(bar.getScrollLeftButton().isVisible());
      assertTrue(bar.getScrollRightButton().isVisible());
    });
  }

  @Test
  void horizontalTabBarScalesWithUiFontScalerWithoutCompounding() throws Exception {
    final TabTreeModel model = new TabTreeModel();
    final TestController controller = new TestController(model);
    final HorizontalTabBar[] barHolder = new HorizontalTabBar[1];
    final int[] heights = new int[4];

    SwingUtilities.invokeAndWait(() -> {
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
      } catch (final Exception e) {
        throw new RuntimeException(e);
      }
      final HorizontalTabBar bar = new HorizontalTabBar();
      barHolder[0] = bar;
      bar.bind(model, controller);
      model.createAndAddTab(new FramePanel(), null, null, -1, true);

      frame = new JFrame("HorizontalTabBarScaleTest");
      frame.setLayout(new BorderLayout());
      frame.add(bar, BorderLayout.NORTH);
      frame.setSize(600, 120);
      frame.validate();
      heights[0] = bar.getPreferredSize().height;
    });

    SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(1.5f));
    SwingUtilities.invokeAndWait(() -> heights[1] = barHolder[0].getPreferredSize().height);

    SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(2.0f));
    SwingUtilities.invokeAndWait(() -> heights[2] = barHolder[0].getPreferredSize().height);

    SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(1.0f));
    SwingUtilities.invokeAndWait(() -> heights[3] = barHolder[0].getPreferredSize().height);

    assertTrue(heights[1] > heights[0], "1.5x height should exceed 1.0x height");
    assertTrue(heights[2] > heights[1], "2.0x height should exceed 1.5x height");
    assertEquals(heights[0], heights[3], "1.0x restored height should match baseline");
  }
}
