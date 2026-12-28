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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.settings.TabBarPlacement;

/**
 * Horizontal top tab bar displaying {@link TabTreeModel#getFlattenedTabs()}
 * with automatic tab shrinking, overflow scroll buttons, mouse-wheel scrolling,
 * and a pinned New Tab ({@code +}) button.
 */
public class HorizontalTabBar extends JPanel implements TabBarView {
  private static final long serialVersionUID = 1L;

  private static final int BASE_HEIGHT = 28;
  private static final int BASE_MIN_TAB_WIDTH = 84;
  private static final int BASE_MAX_TAB_WIDTH = 200;
  private static final int SCROLL_STEP_PX = 140;
  private static final Color BAR_BG = new Color(204, 209, 217);
  private static final Color BOTTOM_BORDER = new Color(165, 170, 178);

  private final JButton scrollLeftButton;
  private final JButton scrollRightButton;
  private final JButton newTabButton;
  private final JViewport viewport;
  private final JPanel tabStripPanel;

  private final Map<Long, HorizontalTabItem> itemsById = new HashMap<>();
  private final List<HorizontalTabItem> orderedItems = new ArrayList<>();

  private @Nullable TabTreeModel model;
  private @Nullable TabController controller;
  private final TabModelListener modelListener = new ModelListenerImpl();

  public HorizontalTabBar() {
    super(new BorderLayout(0, 0));
    setOpaque(true);
    setBackground(BAR_BG);
    setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BOTTOM_BORDER));

    this.scrollLeftButton = createChromeButton("\u2039", "Scroll tabs left");
    this.scrollLeftButton.setVisible(false);
    this.scrollLeftButton.addActionListener(e -> scrollStripBy(-SCROLL_STEP_PX));

    this.scrollRightButton = createChromeButton("\u203A", "Scroll tabs right");
    this.scrollRightButton.setVisible(false);
    this.scrollRightButton.addActionListener(e -> scrollStripBy(SCROLL_STEP_PX));

    this.newTabButton = createChromeButton("+", "New Tab");
    this.newTabButton.getAccessibleContext().setAccessibleName("New Tab");
    this.newTabButton.addActionListener(e -> {
      if (this.controller != null) {
        this.controller.openNewRootTab();
      }
    });

    this.tabStripPanel = new JPanel(new TabStripLayout());
    this.tabStripPanel.setOpaque(false);

    this.viewport = new JViewport();
    this.viewport.setOpaque(false);
    this.viewport.setView(this.tabStripPanel);
    this.viewport.addComponentListener(new ComponentAdapter() {
      @Override
      public void componentResized(final ComponentEvent e) {
        updateOverflowControls();
      }
    });

    this.viewport.addMouseWheelListener(e -> {
      if (isOverflowing()) {
        final int delta = e.getWheelRotation() * 60;
        scrollStripBy(delta);
        e.consume();
      }
    });

    final JPanel rightControls = new JPanel();
    rightControls.setOpaque(false);
    rightControls.setLayout(new BoxLayout(rightControls, BoxLayout.X_AXIS));
    rightControls.add(this.scrollRightButton);
    rightControls.add(Box.createRigidArea(new Dimension(2, 0)));
    rightControls.add(this.newTabButton);
    rightControls.add(Box.createRigidArea(new Dimension(2, 0)));

    add(this.scrollLeftButton, BorderLayout.WEST);
    add(this.viewport, BorderLayout.CENTER);
    add(rightControls, BorderLayout.EAST);
  }

  private static JButton createChromeButton(final String label, final String tooltip) {
    final JButton btn = new JButton(label);
    btn.setToolTipText(tooltip);
    btn.setFocusable(false);
    btn.setMargin(new Insets(0, 6, 0, 6));
    return btn;
  }

  @Override
  public JComponent getComponent() {
    return this;
  }

  @Override
  public TabBarPlacement getPlacement() {
    return TabBarPlacement.TOP;
  }

  @Override
  public void bind(final TabTreeModel model, final TabController controller) {
    unbind();
    this.model = model;
    this.controller = controller;
    if (this.model != null) {
      this.model.addListener(this.modelListener);
    }
    rebuildTabs();
  }

  @Override
  public void unbind() {
    if (this.model != null) {
      this.model.removeListener(this.modelListener);
    }
    this.model = null;
    this.controller = null;
    this.itemsById.clear();
    this.orderedItems.clear();
    this.tabStripPanel.removeAll();
    this.tabStripPanel.revalidate();
    this.tabStripPanel.repaint();
  }

  @Override
  public void updateUI() {
    super.updateUI();
    if (this.orderedItems != null) {
      for (final HorizontalTabItem item : this.orderedItems) {
        item.updateUI();
      }
    }
    if (this.tabStripPanel != null) {
      this.tabStripPanel.revalidate();
    }
    revalidate();
    repaint();
    if (this.viewport != null) {
      updateOverflowControls();
    }
  }

  private float getFontScaleRatio() {
    Font base = UIManager.getFont("Label.font");
    if (base == null) {
      base = UIManager.getFont("defaultFont");
    }
    if (base == null) {
      return 1.0f;
    }
    return Math.max(0.5f, base.getSize2D() / 12.0f);
  }

  private int computeBarHeight() {
    Font base = UIManager.getFont("Label.font");
    if (base == null) {
      base = UIManager.getFont("defaultFont");
    }
    final FontMetrics fm = base != null ? getFontMetrics(base) : null;
    final int fontH = fm != null ? fm.getHeight() : 16;
    final int scaledBase = Math.round(BASE_HEIGHT * Math.max(1.0f, getFontScaleRatio()));
    return Math.max(scaledBase, fontH + 12);
  }

  private int getMinTabWidth() {
    return Math.max(64, Math.round(BASE_MIN_TAB_WIDTH * getFontScaleRatio()));
  }

  private int getMaxTabWidth() {
    return Math.max(getMinTabWidth() + 40, Math.round(BASE_MAX_TAB_WIDTH * getFontScaleRatio()));
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(1, computeBarHeight());
  }

  @Override
  public Dimension getMinimumSize() {
    return new Dimension(1, computeBarHeight());
  }

  @Override
  public Dimension getMaximumSize() {
    return new Dimension(Short.MAX_VALUE, computeBarHeight());
  }

  int getDisplayedTabCount() {
    return this.orderedItems.size();
  }

  boolean hasTabsAfter(final long tabId) {
    final int count = this.orderedItems.size();
    for (int i = 0; i < count; i++) {
      if (this.orderedItems.get(i).getTabId() == tabId) {
        return i < (count - 1);
      }
    }
    return false;
  }

  JButton getNewTabButton() {
    return this.newTabButton;
  }

  JButton getScrollLeftButton() {
    return this.scrollLeftButton;
  }

  JButton getScrollRightButton() {
    return this.scrollRightButton;
  }

  HorizontalTabItem getTabItem(final long tabId) {
    return this.itemsById.get(tabId);
  }

  List<HorizontalTabItem> getOrderedItems() {
    return List.copyOf(this.orderedItems);
  }

  private boolean isOverflowing() {
    final int viewW = this.viewport.getExtentSize().width;
    return (viewW > 0) && (this.tabStripPanel.getWidth() > viewW);
  }

  private void scrollStripBy(final int deltaX) {
    final int viewW = this.viewport.getExtentSize().width;
    final int stripW = this.tabStripPanel.getWidth();
    final int maxX = Math.max(0, stripW - viewW);
    final Point pos = this.viewport.getViewPosition();
    final int nextX = Math.max(0, Math.min(maxX, pos.x + deltaX));
    this.viewport.setViewPosition(new Point(nextX, 0));
    updateOverflowControls();
  }

  private void scrollActiveTabIntoView() {
    final TabTreeModel m = this.model;
    if (m == null) {
      return;
    }
    final TabNode active = m.getActiveTab();
    if (active == null) {
      return;
    }
    final HorizontalTabItem item = this.itemsById.get(active.getId());
    if (item == null) {
      return;
    }
    final Rectangle bounds = item.getBounds();
    final int viewW = this.viewport.getExtentSize().width;
    if ((viewW <= 0) || (bounds.width <= 0)) {
      return;
    }
    final Point pos = this.viewport.getViewPosition();
    int targetX = pos.x;
    if (bounds.x < pos.x) {
      targetX = bounds.x;
    } else if ((bounds.x + bounds.width) > (pos.x + viewW)) {
      targetX = (bounds.x + bounds.width) - viewW;
    }
    final int maxX = Math.max(0, this.tabStripPanel.getWidth() - viewW);
    targetX = Math.max(0, Math.min(maxX, targetX));
    if (targetX != pos.x) {
      this.viewport.setViewPosition(new Point(targetX, 0));
    }
    updateOverflowControls();
  }

  private void updateOverflowControls() {
    final int viewW = this.viewport.getExtentSize().width;
    final int requiredW = this.orderedItems.size() * getMinTabWidth();
    final boolean overflow = (viewW > 0) && (requiredW > viewW);
    final boolean wasLeftVisible = this.scrollLeftButton.isVisible();
    final boolean wasRightVisible = this.scrollRightButton.isVisible();
    this.scrollLeftButton.setVisible(overflow);
    this.scrollRightButton.setVisible(overflow);
    if (overflow) {
      final int posX = this.viewport.getViewPosition().x;
      final int stripW = Math.max(requiredW, this.tabStripPanel.getWidth());
      this.scrollLeftButton.setEnabled(posX > 0);
      this.scrollRightButton.setEnabled((posX + viewW) < stripW);
    } else if (this.viewport.getViewPosition().x != 0) {
      this.viewport.setViewPosition(new Point(0, 0));
    }
    if ((wasLeftVisible != overflow) || (wasRightVisible != overflow)) {
      revalidate();
    }
  }

  private void rebuildTabs() {
    final TabTreeModel m = this.model;
    final TabController c = this.controller;
    this.tabStripPanel.removeAll();
    this.orderedItems.clear();
    if ((m == null) || (c == null)) {
      this.itemsById.clear();
      this.tabStripPanel.revalidate();
      this.tabStripPanel.repaint();
      updateOverflowControls();
      return;
    }
    final List<TabNode> flattened = m.getFlattenedTabs();
    final TabNode active = m.getActiveTab();
    final Map<Long, HorizontalTabItem> retained = new HashMap<>(flattened.size());
    for (final TabNode node : flattened) {
      HorizontalTabItem item = this.itemsById.get(node.getId());
      if (item == null) {
        item = new HorizontalTabItem(node, c, this);
      } else {
        item.updateFromNode(node);
      }
      item.setActive(active != null && active.getId() == node.getId());
      retained.put(node.getId(), item);
      this.orderedItems.add(item);
      this.tabStripPanel.add(item);
    }
    this.itemsById.clear();
    this.itemsById.putAll(retained);
    this.tabStripPanel.revalidate();
    this.tabStripPanel.repaint();
    updateOverflowControls();
    SwingUtilities.invokeLater(this::scrollActiveTabIntoView);
  }

  private void runOnEdt(final Runnable task) {
    if (SwingUtilities.isEventDispatchThread()) {
      task.run();
    } else {
      SwingUtilities.invokeLater(task);
    }
  }

  private final class ModelListenerImpl implements TabModelListener {
    @Override
    public void tabAdded(final TabNode tab, final @Nullable TabNode parent, final int childIndex) {
      runOnEdt(HorizontalTabBar.this::rebuildTabs);
    }

    @Override
    public void tabRemoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldChildIndex) {
      runOnEdt(HorizontalTabBar.this::rebuildTabs);
    }

    @Override
    public void tabMoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldIndex,
        final @Nullable TabNode newParent, final int newIndex) {
      runOnEdt(HorizontalTabBar.this::rebuildTabs);
    }

    @Override
    public void tabSelected(final @Nullable TabNode oldActive, final @Nullable TabNode newActive) {
      runOnEdt(() -> {
        if (oldActive != null) {
          final HorizontalTabItem oldItem = itemsById.get(oldActive.getId());
          if (oldItem != null) {
            oldItem.setActive(false);
          }
        }
        if (newActive != null) {
          final HorizontalTabItem newItem = itemsById.get(newActive.getId());
          if (newItem != null) {
            newItem.setActive(true);
          }
        }
        scrollActiveTabIntoView();
      });
    }

    @Override
    public void tabUpdated(final TabNode tab, final EnumSet<TabChangeKind> changes) {
      runOnEdt(() -> {
        final HorizontalTabItem item = itemsById.get(tab.getId());
        if (item != null) {
          item.updateFromNode(tab);
        }
      });
    }
  }

  private final class TabStripLayout implements LayoutManager {
    @Override
    public void addLayoutComponent(final String name, final Component comp) {
    }

    @Override
    public void removeLayoutComponent(final Component comp) {
    }

    @Override
    public Dimension preferredLayoutSize(final Container parent) {
      final int count = orderedItems.size();
      final int barH = computeBarHeight();
      final int availW = viewport.getExtentSize().width;
      if (count == 0) {
        return new Dimension(Math.max(1, availW), barH);
      }
      final int minW = getMinTabWidth();
      final int totalMinW = count * minW;
      return new Dimension(Math.max(availW, totalMinW), barH);
    }

    @Override
    public Dimension minimumLayoutSize(final Container parent) {
      return new Dimension(0, computeBarHeight());
    }

    @Override
    public void layoutContainer(final Container parent) {
      final int count = orderedItems.size();
      if (count == 0) {
        return;
      }
      final int h = parent.getHeight();
      final int viewW = viewport.getExtentSize().width;
      final int availW = viewW > 0 ? viewW : parent.getWidth();
      final int minW = getMinTabWidth();
      final int maxW = getMaxTabWidth();

      int tabW;
      if (availW <= 0) {
        tabW = maxW;
      } else {
        tabW = Math.min(maxW, Math.max(minW, availW / count));
      }

      int x = 0;
      for (int i = 0; i < count; i++) {
        final HorizontalTabItem item = orderedItems.get(i);
        // Absorb rounding remainder into the last tab when filling viewport without overflow.
        int w = tabW;
        if ((i == (count - 1)) && (availW > 0) && ((count * tabW) < availW) && (tabW < maxW)) {
          w = Math.min(maxW, availW - x);
        }
        item.setBounds(x, 0, w, h);
        x += w;
      }
    }
  }
}
