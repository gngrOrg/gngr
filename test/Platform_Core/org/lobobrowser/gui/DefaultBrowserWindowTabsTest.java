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
package org.lobobrowser.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.tabs.TabBarView;
import org.lobobrowser.gui.tabs.TabController;
import org.lobobrowser.gui.tabs.TabNode;
import org.lobobrowser.gui.tabs.TabTreeModel;
import org.lobobrowser.settings.TabBarPlacement;

@Tag("gui")
class DefaultBrowserWindowTabsTest {

  private NavigatorWindowImpl navWindow;

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      if (navWindow != null) {
        navWindow.dispose();
        navWindow = null;
      }
    });
  }

  @Test
  void cardLayoutKeepsBackgroundCallbackAliveSupportsLeftSwapAndClosesWindowOnLastTab() throws Exception {
    final AtomicBoolean unbound = new AtomicBoolean(false);
    SwingUtilities.invokeAndWait(() -> {
      navWindow = new NavigatorWindowImpl(null, null, new Properties());
      final DefaultBrowserWindow dbw = (DefaultBrowserWindow) navWindow.getAwtWindow();
      dbw.pack();
      assertTrue(dbw.isDisplayable());
      assertTrue(dbw.hasTabBar());
      assertTrue(navWindow.supportsTabs());
      assertNotNull(dbw.getTabBarView());
      assertEquals(TabBarPlacement.TOP, dbw.getTabBarView().getPlacement());
      assertNull(dbw.getVerticalSplitPane());

      final TabTreeModel model = navWindow.getTabTreeModel();
      final TabNode tab1 = model.getActiveTab();
      assertNotNull(tab1);
      final FramePanel fp1 = tab1.getFramePanel();

      final FramePanel fp2 = new FramePanel();
      final TabNode tab2 = model.addChildTab(fp2, null, tab1, true);

      assertEquals(2, model.getTabCount());
      assertEquals(2, dbw.getTabContentDeck().getComponentCount());
      assertSame(fp2, dbw.getTopFramePanel());

      // Background tab 1 keeps ancestor chain to DefaultBrowserWindow so getWindowCallback() still works.
      assertSame(navWindow, fp1.getWindowCallback());
      assertSame(navWindow, fp2.getWindowCallback());

      // Hot-swap a stub LEFT vertical TabBarView without losing tabs or FramePanels.
      final AtomicBoolean bound = new AtomicBoolean(false);
      final JPanel stubPanel = new JPanel();
      final TabBarView leftView = new TabBarView() {
        @Override
        public JComponent getComponent() {
          return stubPanel;
        }

        @Override
        public TabBarPlacement getPlacement() {
          return TabBarPlacement.LEFT;
        }

        @Override
        public void bind(final TabTreeModel m, final TabController c) {
          bound.set(true);
        }

        @Override
        public void unbind() {
          unbound.set(true);
        }
      };

      dbw.setTabBarView(leftView);
      assertTrue(bound.get());
      assertFalse(unbound.get());
      assertNotNull(dbw.getVerticalSplitPane());
      assertSame(stubPanel, dbw.getVerticalSplitPane().getLeftComponent());
      assertSame(dbw.getTabContentDeck(), dbw.getVerticalSplitPane().getRightComponent());
      assertEquals(2, model.getTabCount());
      assertSame(fp2, dbw.getTopFramePanel());

      // Closing tab 2 removes its card, marks it closed, and switches back to tab 1.
      fp2.closeWindow();
      assertTrue(fp2.isWindowClosed());
      assertFalse(fp1.isWindowClosed());
      assertEquals(1, model.getTabCount());
      assertEquals(1, dbw.getTabContentDeck().getComponentCount());
      assertSame(fp1, dbw.getTopFramePanel());

      // Closing the last tab disposes the window.
      fp1.closeWindow();
      assertTrue(fp1.isWindowClosed());
      assertTrue(navWindow.isClosed());
    });

    // WINDOW_CLOSED is dispatched asynchronously on the EDT after dispose().
    SwingUtilities.invokeAndWait(() -> assertTrue(unbound.get()));
  }

  private static boolean containsComponentOfType(final Container root, final Class<?> type) {
    for (final Component c : root.getComponents()) {
      if (type.isInstance(c)) {
        return true;
      }
      if ((c instanceof Container) && containsComponentOfType((Container) c, type)) {
        return true;
      }
    }
    return false;
  }

  @Test
  void emptySharedToolBarIsOmittedAndCollapsesToZeroHeight() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      final SharedToolBarPanel emptyBar = new SharedToolBarPanel();
      assertEquals(0, emptyBar.getPreferredSize().height);
      emptyBar.add(new JButton("Tool"));
      assertTrue(emptyBar.getPreferredSize().height >= 32);

      navWindow = new NavigatorWindowImpl(null, null, new Properties());
      final DefaultBrowserWindow dbw = (DefaultBrowserWindow) navWindow.getAwtWindow();
      final Container contentPane = dbw.getContentPane();
      final Component north = ((BorderLayout) contentPane.getLayout()).getLayoutComponent(BorderLayout.NORTH);
      assertNotNull(north);
      assertFalse(containsComponentOfType((Container) north, SharedToolBarPanel.class));
    });
  }
}
