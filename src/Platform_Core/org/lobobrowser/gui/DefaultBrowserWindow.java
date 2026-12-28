/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    verion 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.gui;

import java.awt.AWTKeyStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.HeadlessException;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.HashSet;
import java.util.Set;

import javax.swing.AbstractAction;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.gui.tabs.HorizontalTabBar;
import org.lobobrowser.gui.tabs.TabBarView;
import org.lobobrowser.gui.tabs.TabModelListener;
import org.lobobrowser.gui.tabs.TabNode;
import org.lobobrowser.gui.tabs.TabTreeModel;
import org.lobobrowser.main.ExtensionManager;
import org.lobobrowser.main.OS;
import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.settings.TabBarPlacement;
import org.lobobrowser.ua.NavigatorFrame;

/**
 * The default window class used by the browser. Hosts one or more tab
 * {@link FramePanel}s inside a {@link CardLayout} deck and a pluggable
 * {@link TabBarView} slot (supporting {@link TabBarPlacement#TOP} now and
 * {@link TabBarPlacement#LEFT}/{@link TabBarPlacement#RIGHT} vertical trees).
 *
 * @see WindowFactory
 */
public class DefaultBrowserWindow extends AbstractBrowserWindow {
  private static final long serialVersionUID = -2359502974718245509L;
  private static final int DEFAULT_VERTICAL_TAB_WIDTH = 220;

  private final NavigatorWindowImpl windowContext;
  private final boolean hasTabBar;
  private final JPanel topChromePanel;
  private final JPanel workspacePanel;
  private final CardLayout cardLayout;
  private final JPanel tabContentDeck;
  private final TabModelListener tabModelListener;
  private final KeyEventDispatcher tabCycleDispatcher;

  private @Nullable TabBarView activeTabBarView;
  private @Nullable JSplitPane verticalSplitPane;

  public DefaultBrowserWindow(final boolean hasMenuBar, final boolean hasAddressBar, final boolean hasToolBar,
      final boolean hasStatusBar, final NavigatorWindowImpl windowContext) throws HeadlessException {
    this(hasMenuBar, hasAddressBar, hasToolBar, hasStatusBar, hasAddressBar || hasMenuBar, windowContext);
  }

  public DefaultBrowserWindow(final boolean hasMenuBar, final boolean hasAddressBar, final boolean hasToolBar,
      final boolean hasStatusBar, final boolean hasTabBar, final NavigatorWindowImpl windowContext) throws HeadlessException {

    // Maximise window
    setExtendedState(getExtendedState() | Frame.MAXIMIZED_BOTH);

    // TODO: SECURITY: Security needed in this class to prevent removal of all
    // window components??
    this.windowContext = windowContext;
    this.hasTabBar = hasTabBar;

    this.topChromePanel = new JPanel();
    this.topChromePanel.setLayout(new BoxLayout(this.topChromePanel, BoxLayout.Y_AXIS));

    this.workspacePanel = new JPanel(new BorderLayout());
    this.cardLayout = new CardLayout();
    this.tabContentDeck = new JPanel(this.cardLayout);

    final TabTreeModel tabModel = windowContext.getTabTreeModel();
    for (final TabNode node : tabModel.getFlattenedTabs()) {
      this.tabContentDeck.add(node.getFramePanel(), cardKey(node));
    }
    final TabNode activeTab = tabModel.getActiveTab();
    if (activeTab != null) {
      this.cardLayout.show(this.tabContentDeck, cardKey(activeTab));
    }
    this.workspacePanel.add(this.tabContentDeck, BorderLayout.CENTER);

    ExtensionManager.getInstance().initExtensionsWindow(windowContext);
    final Object componentLock = windowContext.getComponentLock();
    if (hasMenuBar) {
      final JMenuBar menuBar = new JMenuBar();
      this.setJMenuBar(menuBar);
      synchronized (componentLock) {
        for (final JMenu menu : windowContext.getMenus()) {
          menuBar.add(menu);
        }
      }
    }
    final Container contentPane = this.getContentPane();
    contentPane.setLayout(new BorderLayout());
    if (hasAddressBar) {
      final AddressBarPanel abp = new AddressBarPanel();
      this.topChromePanel.add(abp);
      synchronized (componentLock) {
        for (final Component c : windowContext.getAddressBarComponents()) {
          abp.add(c);
        }
      }
    }
    if (hasToolBar) {
      synchronized (componentLock) {
        for (final Component c : windowContext.getToolBars()) {
          this.topChromePanel.add(c);
        }
        if (!windowContext.getSharedToolbarComponents().isEmpty()) {
          final SharedToolBarPanel stbp = new SharedToolBarPanel();
          this.topChromePanel.add(stbp);
          for (final Component c : windowContext.getSharedToolbarComponents()) {
            stbp.add(c);
          }
        }
      }
    }

    contentPane.add(this.topChromePanel, BorderLayout.NORTH);
    contentPane.add(this.workspacePanel, BorderLayout.CENTER);

    if (hasStatusBar) {
      final StatusBarPanel statusBar = new StatusBarPanel();
      contentPane.add(statusBar, BorderLayout.SOUTH);
      synchronized (componentLock) {
        for (final Component c : windowContext.getStatusBarComponents()) {
          statusBar.add(c);
        }
      }
    }

    this.tabModelListener = new TabModelListener() {
      @Override
      public void tabAdded(final TabNode tab, final @Nullable TabNode parent, final int childIndex) {
        runOnEdt(() -> {
          tabContentDeck.add(tab.getFramePanel(), cardKey(tab));
          tabContentDeck.revalidate();
        });
      }

      @Override
      public void tabRemoved(final TabNode tab, final @Nullable TabNode oldParent, final int oldChildIndex) {
        runOnEdt(() -> {
          final TabNode currentActive = tabModel.getActiveTab();
          if ((currentActive != null) && (currentActive != tab)) {
            cardLayout.show(tabContentDeck, cardKey(currentActive));
          }
          tab.getFramePanel().setVisible(false);
          tabContentDeck.remove(tab.getFramePanel());
          tabContentDeck.revalidate();
          tabContentDeck.repaint();
        });
      }

      @Override
      public void tabSelected(final @Nullable TabNode oldActive, final @Nullable TabNode newActive) {
        if (newActive != null) {
          runOnEdt(() -> {
            cardLayout.show(tabContentDeck, cardKey(newActive));
            tabContentDeck.revalidate();
            tabContentDeck.repaint();
          });
        }
      }
    };
    tabModel.addListener(this.tabModelListener);

    if (this.hasTabBar) {
      setTabBarView(new HorizontalTabBar());
      this.tabCycleDispatcher = installTabShortcuts();
    } else {
      this.tabCycleDispatcher = null;
    }

    addWindowListener(new WindowAdapter() {
      @Override
      public void windowClosed(final WindowEvent e) {
        tabModel.removeListener(tabModelListener);
        if (activeTabBarView != null) {
          activeTabBarView.unbind();
        }
        if (tabCycleDispatcher != null) {
          KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(tabCycleDispatcher);
        }
      }
    });
  }

  private static String cardKey(final TabNode node) {
    return Long.toString(node.getId());
  }

  private static void runOnEdt(final Runnable task) {
    if (SwingUtilities.isEventDispatchThread()) {
      task.run();
    } else {
      SwingUtilities.invokeLater(task);
    }
  }

  private KeyEventDispatcher installTabShortcuts() {
    stripCtrlTabTraversal(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS,
        AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK));
    stripCtrlTabTraversal(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS,
        AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));

    final JRootPane rootPane = getRootPane();
    final int cmdCtrlMask = PlatformInit.OS_NAME == OS.MAC
        ? Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()
        : InputEvent.CTRL_DOWN_MASK;

    rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, InputEvent.CTRL_DOWN_MASK), "nextTab");
    rootPane.getActionMap().put("nextTab", new AbstractAction() {
      private static final long serialVersionUID = 1L;

      @Override
      public void actionPerformed(final ActionEvent e) {
        windowContext.selectNextTab();
      }
    });

    rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, InputEvent.CTRL_DOWN_MASK), "previousTab");
    rootPane.getActionMap().put("previousTab", new AbstractAction() {
      private static final long serialVersionUID = 1L;

      @Override
      public void actionPerformed(final ActionEvent e) {
        windowContext.selectPreviousTab();
      }
    });

    for (int digit = 1; digit <= 9; digit++) {
      final int keyIndex = digit;
      final String actionKey = "selectTab" + digit;
      rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
          .put(KeyStroke.getKeyStroke(KeyEvent.VK_0 + digit, cmdCtrlMask), actionKey);
      rootPane.getActionMap().put(actionKey, new AbstractAction() {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(final ActionEvent e) {
          if (keyIndex == 9) {
            windowContext.getTabTreeModel().selectLastVisible();
          } else {
            windowContext.selectTabAt(keyIndex - 1);
          }
        }
      });
    }

    final KeyEventDispatcher dispatcher = event -> {
      if ((event.getID() != KeyEvent.KEY_PRESSED) || (event.getKeyCode() != KeyEvent.VK_TAB)) {
        return false;
      }
      if (!event.isControlDown() || event.isAltDown() || event.isMetaDown()) {
        return false;
      }
      final Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
      final Window focusedWindow = focusOwner == null ? null : SwingUtilities.getWindowAncestor(focusOwner);
      if (focusedWindow != DefaultBrowserWindow.this) {
        return false;
      }
      if (event.isShiftDown()) {
        windowContext.selectPreviousTab();
      } else {
        windowContext.selectNextTab();
      }
      return true;
    };
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher);
    return dispatcher;
  }

  private void stripCtrlTabTraversal(final int traversalId, final AWTKeyStroke stroke) {
    final Set<AWTKeyStroke> current = getFocusTraversalKeys(traversalId);
    if ((current != null) && current.contains(stroke)) {
      final Set<AWTKeyStroke> updated = new HashSet<>(current);
      updated.remove(stroke);
      setFocusTraversalKeys(traversalId, updated);
    }
  }

  /**
   * Replaces the active {@link TabBarView}, mounting it in the top chrome slot
   * for {@link TabBarPlacement#TOP} or a resizable {@link JSplitPane} beside the
   * content deck for {@link TabBarPlacement#LEFT} / {@link TabBarPlacement#RIGHT}.
   */
  public void setTabBarView(final @Nullable TabBarView newView) {
    if (this.activeTabBarView != null) {
      this.activeTabBarView.unbind();
      final JComponent oldComp = this.activeTabBarView.getComponent();
      this.topChromePanel.remove(oldComp);
      this.activeTabBarView = null;
    }
    this.workspacePanel.removeAll();
    this.verticalSplitPane = null;

    if (newView != null) {
      final TabBarPlacement placement = newView.getPlacement();
      final JComponent viewComp = newView.getComponent();
      newView.bind(this.windowContext.getTabTreeModel(), this.windowContext);
      this.activeTabBarView = newView;

      if (placement == TabBarPlacement.LEFT) {
        final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, viewComp, this.tabContentDeck);
        split.setContinuousLayout(true);
        split.setDividerSize(5);
        split.setResizeWeight(0.0);
        split.setDividerLocation(DEFAULT_VERTICAL_TAB_WIDTH);
        this.verticalSplitPane = split;
        this.workspacePanel.add(split, BorderLayout.CENTER);
      } else if (placement == TabBarPlacement.RIGHT) {
        final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, this.tabContentDeck, viewComp);
        split.setContinuousLayout(true);
        split.setDividerSize(5);
        split.setResizeWeight(1.0);
        this.verticalSplitPane = split;
        this.workspacePanel.add(split, BorderLayout.CENTER);
      } else {
        this.topChromePanel.add(viewComp, 0);
        this.workspacePanel.add(this.tabContentDeck, BorderLayout.CENTER);
      }
    } else {
      this.workspacePanel.add(this.tabContentDeck, BorderLayout.CENTER);
    }

    this.topChromePanel.revalidate();
    this.topChromePanel.repaint();
    this.workspacePanel.revalidate();
    this.workspacePanel.repaint();
  }

  public @Nullable TabBarView getTabBarView() {
    return this.activeTabBarView;
  }

  public boolean hasTabBar() {
    return this.hasTabBar;
  }

  @Nullable JSplitPane getVerticalSplitPane() {
    return this.verticalSplitPane;
  }

  JPanel getTabContentDeck() {
    return this.tabContentDeck;
  }

  public NavigatorFrame getTopFrame() {
    return this.windowContext.getFramePanel();
  }

  @Override
  public FramePanel getTopFramePanel() {
    return this.windowContext.getFramePanel();
  }

  @Override
  public WindowCallback getWindowCallback() {
    return this.windowContext;
  }

  @Override
  public void update(final Graphics g) {
    if (g instanceof Graphics2D) {
      final Graphics2D g2 = (Graphics2D) g;
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    }
    super.update(g);
  }

  @Override
  public void setSize(final Dimension d) {
    unmaximise();
    super.setSize(d);
  }

  @Override
  public void setSize(final int width, final int height) {
    unmaximise();
    super.setSize(width, height);
  }

  private void unmaximise() {
    setExtendedState(getExtendedState() & (~Frame.MAXIMIZED_BOTH));
  }
}
