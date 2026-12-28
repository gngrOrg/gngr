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
package org.lobobrowser.primary.ext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.ua.NavigationEntry;
import org.lobobrowser.ua.NavigatorEventType;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.ua.NavigatorWindow;
import org.lobobrowser.ua.NavigatorWindowEvent;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestStats;
import org.lobobrowser.ua.RequestStatsListener;
import org.lobobrowser.ua.RequestType;

@Tag("gui")
class ComponentSourceTabSyncTest {

  private static final class FakeFrameState {
    final List<RequestStatsListener> listeners = new CopyOnWriteArrayList<>();
    RequestStats stats = RequestStats.EMPTY;
    NavigationEntry currentEntry;
    NavigatorProgressEvent progressEvent;
    String status;
    String defaultStatus;
    boolean canBack;
    boolean canForward;
    boolean hasSource;
    final NavigatorFrame proxy;

    FakeFrameState() {
      this.proxy = (NavigatorFrame) Proxy.newProxyInstance(
          NavigatorFrame.class.getClassLoader(),
          new Class<?>[] { NavigatorFrame.class },
          (p, method, args) -> {
            switch (method.getName()) {
            case "getTopFrame":
              return p;
            case "addRequestStatsListener":
              listeners.add((RequestStatsListener) args[0]);
              return null;
            case "removeRequestStatsListener":
              listeners.remove(args[0]);
              return null;
            case "getRequestStats":
              return stats;
            case "getCurrentNavigationEntry":
              return currentEntry;
            case "getProgressEvent":
              return progressEvent;
            case "getStatus":
              return status;
            case "getDefaultStatus":
              return defaultStatus;
            case "canBack":
              return canBack;
            case "canForward":
              return canForward;
            case "canReload":
              return currentEntry != null;
            case "getComponent":
              return new JLabel();
            default:
              if (method.getReturnType() == boolean.class) {
                return false;
              }
              if (method.getReturnType() == int.class) {
                return 0;
              }
              return null;
            }
          });
    }
  }

  private static final class FakeWindowState {
    FakeFrameState active;
    final NavigatorWindow proxy;

    FakeWindowState(final FakeFrameState initial) {
      this.active = initial;
      this.proxy = (NavigatorWindow) Proxy.newProxyInstance(
          NavigatorWindow.class.getClassLoader(),
          new Class<?>[] { NavigatorWindow.class },
          (p, method, args) -> {
            switch (method.getName()) {
            case "getTopFrame":
              return active.proxy;
            case "getCurrentNavigationEntry":
              return active.currentEntry;
            case "canBack":
              return active.canBack;
            case "canForward":
              return active.canForward;
            case "canReload":
              return active.currentEntry != null;
            case "hasSource":
              return active.hasSource;
            case "createGap":
              return new JLabel();
            case "createGlueComponent":
              return (Component) args[0];
            case "getBackNavigationEntries":
            case "getForwardNavigationEntries":
              return Collections.emptyList();
            case "supportsTabs":
              return true;
            default:
              if (method.getReturnType() == boolean.class) {
                return false;
              }
              if (method.getReturnType() == int.class) {
                return 0;
              }
              return null;
            }
          });
    }
  }

  @Test
  void activeFrameChangedRebindsListenersSyncsChromeAndIgnoresBackgroundEvents() throws Exception {
    final URL urlA = new URL("https://tab-a.test/page");
    final URL urlB = new URL("https://tab-b.test/other");

    final FakeFrameState tabA = new FakeFrameState();
    tabA.currentEntry = new NavigationEntry(tabA.proxy, urlA, "GET", "Tab A", "");
    tabA.stats = new RequestStats(3, 7);
    tabA.status = "Status A";

    final FakeFrameState tabB = new FakeFrameState();
    tabB.currentEntry = new NavigationEntry(tabB.proxy, urlB, "GET", "Tab B", "");
    tabB.stats = new RequestStats(1, 2);
    tabB.status = "Status B";
    tabB.progressEvent = new NavigatorProgressEvent(this, tabB.proxy, ProgressType.CONTENT_LOADING, urlB, "GET", 50, 100);

    final FakeWindowState win = new FakeWindowState(tabA);
    final List<ComponentSource> holder = new ArrayList<>();

    SwingUtilities.invokeAndWait(() -> {
      final ComponentSource cs = new ComponentSource(win.proxy);
      holder.add(cs);

      assertEquals(1, tabA.listeners.size());
      assertEquals(0, tabB.listeners.size());

      // Background tab B emits status & progress -> must NOT overwrite active tab A's chrome.
      cs.statusUpdated(new NavigatorWindowEvent(win.proxy, NavigatorEventType.STATUS_UPDATED, tabB.proxy,
          "Background status", RequestType.NONE));
      cs.progressUpdated(new NavigatorProgressEvent(this, tabB.proxy, ProgressType.CONTENT_LOADING, urlB, "GET", 10, 100));
      assertEquals("", cs.getStatusLabelComponent().getText());
      assertEquals(0, cs.getProgressBarComponent().getValue());

      // Switch to tab B -> listener moves from A to B, chrome syncs to B.
      win.active = tabB;
      cs.activeFrameChanged(new NavigatorWindowEvent(win.proxy, NavigatorEventType.ACTIVE_FRAME_CHANGED,
          tabB.proxy, (String) null, RequestType.NONE));

      assertEquals(0, tabA.listeners.size());
      assertEquals(1, tabB.listeners.size());
      assertEquals(urlB.toExternalForm(), cs.getAddressField().getText());
      assertEquals("Status B", cs.getStatusLabelComponent().getText());
      assertEquals(50, cs.getProgressBarComponent().getValue());
      assertTrue(cs.getRequestManagerButtonComponent().isEnabled());
      assertTrue(cs.getRequestManagerButtonComponent().getToolTipText().contains("1 blocked, 2 allowed"));

      // Simulate user-initiated blank New Tab -> address field cleared and reqMgr disabled.
      final FakeFrameState blank = new FakeFrameState();
      win.active = blank;
      cs.activeFrameChanged(new NavigatorWindowEvent(win.proxy, NavigatorEventType.ACTIVE_FRAME_CHANGED,
          blank.proxy, "newTab", RequestType.NONE));

      assertEquals(0, tabB.listeners.size());
      assertEquals(1, blank.listeners.size());
      assertEquals("", cs.getAddressField().getText());
      assertFalse(cs.getRequestManagerButtonComponent().isEnabled());
      assertEquals("", cs.getStatusLabelComponent().getText());

      cs.dispose();
      assertEquals(0, blank.listeners.size());
    });
  }
}
