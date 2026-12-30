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

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Window;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.EventListener;
import java.util.EventObject;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.StringTokenizer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.Box;
import javax.swing.JMenu;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.ComponentContent;
import org.lobobrowser.gui.tabs.TabChangeKind;
import org.lobobrowser.gui.tabs.TabController;
import org.lobobrowser.gui.tabs.TabNode;
import org.lobobrowser.gui.tabs.TabTreeModel;
import org.lobobrowser.gui.tabs.TabTreeModel.CloseChildrenPolicy;
import org.lobobrowser.main.ExtensionManager;
import org.lobobrowser.request.DomainValidation;
import org.lobobrowser.request.RequestEngine;
import org.lobobrowser.ua.NavigationEntry;
import org.lobobrowser.ua.NavigatorEvent;
import org.lobobrowser.ua.NavigatorEventType;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.ua.NavigatorWindow;
import org.lobobrowser.ua.NavigatorWindowEvent;
import org.lobobrowser.ua.NavigatorWindowListener;
import org.lobobrowser.ua.ParameterInfo;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.TargetType;
import org.lobobrowser.ua.UserAgent;
import org.lobobrowser.util.EventDispatch2;
import org.lobobrowser.util.SecurityUtil;
import org.lobobrowser.util.Urls;

/**
 * Default implementation of the {@link NavigatorWindow} interface backed by a
 * {@link TabTreeModel}.
 */
public class NavigatorWindowImpl implements NavigatorWindow, WindowCallback, TabController {
  private static final Logger logger = Logger.getLogger(NavigatorWindowImpl.class.getName());
  private static final int HGAP = 4;
  private static final int VGAP = 2;
  static final String NEW_TAB_EVENT_MESSAGE = "newTab";

  private final TabTreeModel tabTreeModel = new TabTreeModel();
  private final FramePanel initialFramePanel;
  private final Properties requestedProperties;
  private final String windowId;
  private final AbstractBrowserWindow browserWindow;
  private final boolean tabsEnabled;
  private final Map<String, JMenu> menusById = new HashMap<>();
  private final Collection<JMenu> menus = new LinkedList<>();
  private final Collection<Component> addressBarComponents = new LinkedList<>();
  private final Collection<Component> sharedToolbarComponents = new LinkedList<>();
  private final Collection<Component> statusBarComponents = new LinkedList<>();
  private final Collection<Component> toolBars = new LinkedList<>();

  private volatile boolean launched = false;
  private volatile boolean disposingAllTabs = false;

  private static volatile WindowFactory windowFactory = DefaultWindowFactory.getInstance();

  /**
   * Changes the {@link WindowFactory} that is used to create browser windows.
   */
  public static void setWindowFactory(final WindowFactory wf) {
    windowFactory = wf;
  }

  /**
   * Constructs a NavigatorWindowImpl with an initial root tab inside a new
   * browser window (or reusing an existing window matching {@code windowId}).
   */
  public NavigatorWindowImpl(final NavigatorFrame openerFrame, final String windowId, final Properties properties) {
    this.requestedProperties = properties;
    this.windowId = windowId;
    this.tabsEnabled = !FramePanel.shouldOpenAsPopupWindow(properties);
    final WindowFactory wf = windowFactory;
    if (wf == null) {
      throw new IllegalStateException("Global WindowFactory is null.");
    }
    final AbstractBrowserWindow window = wf.getExistingWindow(windowId);
    FramePanel framePanel = null;
    if (window != null) {
      framePanel = window.getTopFramePanel();
      if (framePanel == null) {
        throw new IllegalStateException("Window with ID " + windowId + " exists but its top frame is null.");
      }
    } else {
      framePanel = FramePanelFactorySource.getInstance().getActiveFactory().createFramePanel(windowId);
      framePanel.setOpenerFrame(openerFrame);
    }
    this.initialFramePanel = framePanel;
    this.tabTreeModel.createAndAddTab(framePanel, windowId, null, -1, true);
    if (window != null) {
      this.browserWindow = window;
      this.launched = true;
    } else {
      final AbstractBrowserWindow newWindow = wf.createWindow(this.windowId, properties, this);
      this.browserWindow = newWindow;
    }
  }

  public TabTreeModel getTabTreeModel() {
    return this.tabTreeModel;
  }

  public boolean isClosed() {
    return !this.browserWindow.isDisplayable();
  }

  public FramePanel getFramePanel() {
    final TabNode active = this.tabTreeModel.getActiveTab();
    return active != null ? active.getFramePanel() : this.initialFramePanel;
  }

  private void showWindow() {
    final AbstractBrowserWindow window = this.browserWindow;
    if (!window.isVisible()) {
      window.setVisible(true);
    }
    window.toFront();
  }

  void resetAsNavigator(final Properties overridingProperties) {
    // Invoke in GUI thread
    if (this.launched) {
      return;
    }
    this.launched = true;

    final AbstractBrowserWindow window = this.browserWindow;
    if (overridingProperties != null) {
      Properties original = this.requestedProperties;
      if (original == null) {
        original = new Properties();
      }
      original.putAll(overridingProperties);
      final WindowFactory wf = windowFactory;
      if (wf == null) {
        throw new IllegalStateException("Global WindowFactory is null.");
      }
      wf.overrideProperties(window, original);
    }

    // Initialize title
    final NavigationEntry currentEntry = this.getCurrentNavigationEntry();
    if (currentEntry != null) {
      String title = currentEntry.getTitle();
      if (title == null) {
        title = Urls.getNoRefForm(currentEntry.getUrl());
      }
      window.setTitle(title);
      final TabNode active = this.tabTreeModel.getActiveTab();
      if (active != null) {
        active.setTitle(title);
        active.setCurrentUrl(currentEntry.getUrl());
        this.tabTreeModel.notifyTabUpdated(active, EnumSet.of(TabChangeKind.TITLE, TabChangeKind.URL));
      }
    }

    showWindow();
  }

  public void close() {
    final Window window = this.browserWindow;
    if (window != null) {
      window.dispose();
    }
  }

  /**
   * @param windowFeatures
   *          Window features formatted as in the window.open() method of
   *          Javascript.
   */
  public static NavigatorWindowImpl createFromWindowFeatures(final NavigatorFrame openerFrame, final String windowId,
      final String windowFeatures) {
    return new NavigatorWindowImpl(openerFrame, windowId, getPropertiesFromWindowFeatures(windowFeatures));
  }

  public static Properties getPropertiesFromWindowFeatures(final String windowFeatures) {
    final String lineBreak = System.getProperty("line.separator");
    final StringBuffer buffer = new StringBuffer();
    final StringTokenizer tok = new StringTokenizer(windowFeatures, ",");
    while (tok.hasMoreTokens()) {
      final String token = tok.nextToken();
      buffer.append(token);
      buffer.append(lineBreak);
    }
    final Properties props = new Properties();
    final byte[] bytes = buffer.toString().getBytes();
    final ByteArrayInputStream in = new ByteArrayInputStream(bytes);
    try {
      props.load(in);
    } catch (final IOException ioe) {
      // impossible
      logger.log(Level.SEVERE, "unexpected", ioe);
    }
    return props;
  }

  public void navigate(final String urlOrPath) throws java.net.MalformedURLException {
    this.getFramePanel().navigate(urlOrPath, RequestType.CHROME);
  }

  public void navigate(final @NonNull URL url, final String method, final ParameterInfo paramInfo) {
    this.getFramePanel().navigate(url, method, paramInfo, TargetType.SELF, RequestType.CHROME);
  }

  public void handleError(final NavigatorFrame frame, final ClientletResponse response, final Throwable exception,
      final RequestType requestType) {
    ExtensionManager.getInstance().handleError(frame, response, exception, requestType);
    // Also inform as if document rendering.
    this.handleDocumentRendering(frame, response, null);
  }

  public void handleDocumentAccess(final NavigatorFrame frame, final ClientletResponse response) {
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(frame);
    if ((ownerTab != null) && (frame == ownerTab.getFramePanel())) {
      ownerTab.setCurrentUrl(response.getResponseURL());
      ownerTab.setLoading(true);
      this.tabTreeModel.notifyTabUpdated(ownerTab, EnumSet.of(TabChangeKind.URL, TabChangeKind.LOADING));
    }
    final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.DOCUMENT_ACCESSED, frame, response,
        response.getRequestType());
    SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
  }

  public void handleDocumentAccess(final NavigatorFrame frame, final ClientletResponse response, final boolean okToAddToNavigationList) {
    this.handleDocumentAccess(frame, response);
  }

  public boolean canCopy() {
    return this.getFramePanel().canCopy();
  }

  public boolean canReload() {
    return this.getFramePanel().canReload();
  }

  public boolean copy() {
    return this.getFramePanel().copy();
  }

  public UserAgent getUserAgent() {
    return org.lobobrowser.request.UserAgentImpl.getInstance();
  }

  public void dispose() {
    disposeAllTabs();
    this.browserWindow.dispose();
  }

  void disposeAllTabs() {
    if (this.disposingAllTabs) {
      return;
    }
    this.disposingAllTabs = true;
    final List<TabNode> allTabs = this.tabTreeModel.getFlattenedTabs();
    for (final TabNode tab : allTabs) {
      disposeTabResources(tab);
    }
  }

  private void disposeTabResources(final TabNode tab) {
    final FramePanel fp = tab.getFramePanel();
    RequestEngine.getInstance().cancelRequestsForTopFrame(fp);
    fp.markTabClosed();
    final Runnable clearTask = () -> SecurityUtil.doPrivileged(() -> {
      fp.clear();
      return null;
    });
    if (SwingUtilities.isEventDispatchThread()) {
      clearTask.run();
    } else {
      SwingUtilities.invokeLater(clearTask);
    }
    fp.disposeNetworkContext();
  }

  public boolean reload() {
    this.getFramePanel().reload();
    return true;
  }

  public boolean stop() {
    RequestEngine.getInstance().cancelRequestsForTopFrame(this.getFramePanel());
    return true;
  }

  public void handleDocumentRendering(final NavigatorFrame frame, final ClientletResponse response, final ComponentContent content) {
    if (SwingUtilities.isEventDispatchThread()) {
      this.handleDocumentRenderingImpl(frame, response, content);
    } else {
      SwingUtilities.invokeLater(() -> NavigatorWindowImpl.this.handleDocumentRenderingImpl(frame, response, content));
    }
  }

  private static String getWindowTitle(final NavigatorFrame frame, final ClientletResponse response, final ComponentContent content) {
    String title = content == null ? null : content.getTitle();
    if ((title == null) || title.isBlank()) {
      if (response != null) {
        title = Urls.getNoRefForm(response.getResponseURL());
      } else {
        final NavigationEntry entry = frame == null ? null : frame.getCurrentNavigationEntry();
        title = entry == null ? "No response" : Urls.getNoRefForm(entry.getUrl());
      }
    }
    return title;
  }

  private void handleDocumentRenderingImpl(final NavigatorFrame frame, final ClientletResponse response, final ComponentContent content) {
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(frame);
    final boolean isActiveTab = (ownerTab == null) || (ownerTab == this.tabTreeModel.getActiveTab());
    String title = null;
    if (ownerTab != null) {
      ownerTab.setLatestAccessedFrame(frame);
      if (frame == ownerTab.getFramePanel()) {
        title = getWindowTitle(frame, response, content);
        ownerTab.setTitle("about:blank".equalsIgnoreCase(title) ? TabNode.DEFAULT_TITLE : title);
        final URL url = response != null ? response.getResponseURL()
            : (frame.getCurrentNavigationEntry() != null ? frame.getCurrentNavigationEntry().getUrl() : ownerTab.getCurrentUrl());
        ownerTab.setCurrentUrl(url);
        ownerTab.setLoading(false);
        this.tabTreeModel.notifyTabUpdated(ownerTab, EnumSet.of(TabChangeKind.TITLE, TabChangeKind.URL, TabChangeKind.LOADING));
      }
    }
    if (!isActiveTab) {
      return;
    }
    if ((frame == this.getFramePanel())) {
      if (title == null) {
        title = getWindowTitle(frame, response, content);
      }
      final Object window = this.browserWindow;
      if (window instanceof Frame) {
        ((Frame) window).setTitle(title);
      }
    }
    final RequestType requestType = response == null ? null : response.getRequestType();
    final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.DOCUMENT_RENDERING, frame, response, requestType);
    if (!EVENT.fireEvent(event)) {
      logger.warning("handleDocumentRendering(): Did not deliver event to any window: " + event);
    }
  }

  public void updateProgress(final NavigatorProgressEvent event) {
    final NavigatorFrame eventFrame = event.getNavigatorFrame();
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(eventFrame);
    if ((ownerTab != null) && (eventFrame == ownerTab.getFramePanel())) {
      final ProgressType pt = event.getProgressType();
      ownerTab.setLatestProgress(event);
      ownerTab.setLoading((pt != ProgressType.DONE) && (pt != ProgressType.NONE));
      if (pt == ProgressType.CONNECTING) {
        ownerTab.setCurrentUrl(event.getUrl());
        this.tabTreeModel.notifyTabUpdated(ownerTab,
            EnumSet.of(TabChangeKind.PROGRESS, TabChangeKind.LOADING, TabChangeKind.URL));
      } else {
        this.tabTreeModel.notifyTabUpdated(ownerTab, EnumSet.of(TabChangeKind.PROGRESS, TabChangeKind.LOADING));
      }
    }
    if ((ownerTab == null) || (ownerTab == this.tabTreeModel.getActiveTab())) {
      SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
    }
  }

  private @Nullable NavigatorFrame getActiveLatestAccessedFrame() {
    final TabNode active = this.tabTreeModel.getActiveTab();
    return active != null ? active.getLatestAccessedFrame() : null;
  }

  public boolean back() {
    final FramePanel topFrame = this.getFramePanel();
    final NavigatorFrame frame = this.getActiveLatestAccessedFrame();
    if (frame != null) {
      if (frame.back()) {
        return true;
      }
      if (frame == topFrame) {
        return false;
      }
    }
    return topFrame.back();
  }

  public boolean forward() {
    final FramePanel topFrame = this.getFramePanel();
    final NavigatorFrame frame = this.getActiveLatestAccessedFrame();
    if (frame != null) {
      if (frame.forward()) {
        return true;
      }
      if (frame == topFrame) {
        return false;
      }
    }
    return topFrame.forward();
  }

  public boolean canForward() {
    final FramePanel topFrame = this.getFramePanel();
    final NavigatorFrame frame = this.getActiveLatestAccessedFrame();
    if (frame != null) {
      if (frame.canForward()) {
        return true;
      }
      if (frame == topFrame) {
        return false;
      }
    }
    return topFrame.canForward();
  }

  public boolean canBack() {
    final FramePanel topFrame = this.getFramePanel();
    final NavigatorFrame frame = this.getActiveLatestAccessedFrame();
    if (frame != null) {
      if (frame.canBack()) {
        return true;
      }
      if (frame == topFrame) {
        return false;
      }
    }
    return topFrame.canBack();
  }

  public void toFront() {
    this.browserWindow.toFront();
  }

  public void toBack() {
    this.browserWindow.toBack();
  }

  public NavigatorFrame getTopFrame() {
    return this.getFramePanel();
  }

  public void statusUpdated(final NavigatorFrame clientletFrame, final String value) {
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(clientletFrame);
    if ((ownerTab == null) || (ownerTab == this.tabTreeModel.getActiveTab())) {
      final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.STATUS_UPDATED,
          clientletFrame, value, RequestType.NONE);
      SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
    }
  }

  public void defaultStatusUpdated(final NavigatorFrame clientletFrame, final String value) {
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(clientletFrame);
    if ((ownerTab == null) || (ownerTab == this.tabTreeModel.getActiveTab())) {
      final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.DEFAULT_STATUS_UPDATED,
          clientletFrame, value, RequestType.NONE);
      SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
    }
  }

  public void setStatus(final NavigatorFrame frame, final String value) {
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(frame);
    if (ownerTab == null) {
      return;
    }
    final String prev = ownerTab.getStatus();
    if (!Objects.equals(prev, value)) {
      ownerTab.setStatus(value);
      this.tabTreeModel.notifyTabUpdated(ownerTab, EnumSet.of(TabChangeKind.STATUS));
      if (ownerTab == this.tabTreeModel.getActiveTab()) {
        final String actualStatus = ownerTab.getEffectiveStatus();
        final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.STATUS_UPDATED, frame, actualStatus,
            RequestType.NONE);
        SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
      }
    }
  }

  public void setDefaultStatus(final NavigatorFrame frame, final String value) {
    final TabNode ownerTab = this.tabTreeModel.getTabByFrame(frame);
    if (ownerTab == null) {
      return;
    }
    ownerTab.setDefaultStatus(value);
    if (ownerTab.getStatus() == null) {
      this.tabTreeModel.notifyTabUpdated(ownerTab, EnumSet.of(TabChangeKind.STATUS));
      if (ownerTab == this.tabTreeModel.getActiveTab()) {
        final String actualStatus = ownerTab.getEffectiveStatus();
        final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.STATUS_UPDATED, frame, actualStatus,
            RequestType.NONE);
        SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
      }
    }
  }

  public String getStatus() {
    final TabNode active = this.tabTreeModel.getActiveTab();
    return active == null ? null : active.getStatus();
  }

  public String getDefaultStatus() {
    final TabNode active = this.tabTreeModel.getActiveTab();
    return active == null ? null : active.getDefaultStatus();
  }

  // --- Tab API (NavigatorWindow) ---

  @Override
  public boolean supportsTabs() {
    return this.tabsEnabled
        && (this.browserWindow instanceof DefaultBrowserWindow)
        && ((DefaultBrowserWindow) this.browserWindow).hasTabBar();
  }

  @Override
  public NavigatorFrame openTab(final URL url, final @Nullable NavigatorFrame parentFrame, final boolean select) {
    if (url == null) {
      return null;
    }
    return openTabInternal(parentFrame, url, "GET", null, null, select, false, RequestType.CHROME);
  }

  @Override
  public NavigatorFrame openTab(final String urlOrPath, final @Nullable NavigatorFrame parentFrame, final boolean select)
      throws MalformedURLException {
    final URL url = DomainValidation.guessURL(urlOrPath);
    return openTabInternal(parentFrame, url, "GET", null, null, select, false, RequestType.CHROME);
  }

  @Override
  public NavigatorFrame openNewTab() {
    try {
      final URL blankUrl = DomainValidation.guessURL("about:blank");
      return openTabInternal(null, blankUrl, "GET", null, null, true, true, RequestType.CHROME);
    } catch (final MalformedURLException e) {
      throw new IllegalStateException("Unexpected malformed about:blank URL", e);
    }
  }

  private NavigatorFrame openTabInternal(final @Nullable NavigatorFrame opener, final @NonNull URL url,
      final String method, final @Nullable ParameterInfo pinfo, final @Nullable String tabWindowId,
      final boolean select, final boolean userInitiatedBlankTab, final RequestType requestType) {
    if (!supportsTabs()) {
      final org.lobobrowser.security.AddressSpace initiatorSpace = requestType == RequestType.CHROME
          ? org.lobobrowser.security.AddressSpace.BROWSER_INTERNAL
          : (opener instanceof FramePanel fp ? fp.getFrameAddressSpace() : org.lobobrowser.security.AddressSpace.PUBLIC);
      return FramePanel.openWindow(opener instanceof FramePanel ? (FramePanel) opener : null, url, tabWindowId, null,
          method, pinfo, initiatorSpace);
    }
    final FramePanel[] frameHolder = new FramePanel[1];
    final TabNode[] nodeHolder = new TabNode[1];
    final Runnable createOnEdt = () -> {
      final FramePanel newFrame = FramePanelFactorySource.getInstance().getActiveFactory().createFramePanel(tabWindowId);
      newFrame.setOpenerFrame(opener);
      final TabNode parentNode = opener == null ? null : this.tabTreeModel.getTabByFrame(opener);
      final TabNode node = this.tabTreeModel.addChildTab(newFrame, tabWindowId, parentNode, select);
      node.setCurrentUrl(url);
      if (userInitiatedBlankTab) {
        node.setTitle(TabNode.DEFAULT_TITLE);
      } else {
        node.setLoading(true);
      }
      frameHolder[0] = newFrame;
      nodeHolder[0] = node;
      if (select) {
        fireActiveFrameChanged(node, userInitiatedBlankTab ? NEW_TAB_EVENT_MESSAGE : null);
      }
    };
    runOnEdtAndWait(createOnEdt);

    final FramePanel newFrame = frameHolder[0];
    if (newFrame == null) {
      return null;
    }
    final String effectiveMethod = (method == null || method.isBlank()) ? "GET" : method;
    final RequestType effectiveRequestType = userInitiatedBlankTab ? RequestType.CHROME : requestType;
    newFrame.navigate(url, effectiveMethod, pinfo, TargetType.SELF, effectiveRequestType,
        effectiveRequestType == RequestType.CHROME ? null : opener);
    return newFrame;
  }

  private void runOnEdtAndWait(final Runnable task) {
    if (SwingUtilities.isEventDispatchThread()) {
      task.run();
      return;
    }
    try {
      SwingUtilities.invokeAndWait(task);
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted while running tab operation on EDT", ie);
    } catch (final InvocationTargetException ite) {
      logger.log(Level.SEVERE, "Error while running tab operation on EDT", ite);
    }
  }

  private void fireActiveFrameChanged(final @Nullable TabNode newActive, final @Nullable String message) {
    if (newActive == null) {
      return;
    }
    final Object window = this.browserWindow;
    if (window instanceof Frame) {
      ((Frame) window).setTitle(newActive.getDisplayTitle());
    }
    final NavigatorWindowEvent event = new NavigatorWindowEvent(this, NavigatorEventType.ACTIVE_FRAME_CHANGED,
        newActive.getFramePanel(), message, RequestType.NONE);
    if (SwingUtilities.isEventDispatchThread()) {
      EVENT.fireEvent(event);
    } else {
      SwingUtilities.invokeLater(() -> EVENT.fireEvent(event));
    }
  }

  @Override
  public boolean closeTab(final @Nullable NavigatorFrame tabTopFrame) {
    final TabNode tab = this.tabTreeModel.getTabByFrame(tabTopFrame);
    if (tab == null) {
      return false;
    }
    runOnEdtAndWait(() -> closeTabNode(tab, CloseChildrenPolicy.REPARENT_TO_PARENT));
    return true;
  }

  @Override
  public boolean closeActiveTab() {
    final TabNode active = this.tabTreeModel.getActiveTab();
    if (active == null) {
      dispose();
      return true;
    }
    runOnEdtAndWait(() -> closeTabNode(active, CloseChildrenPolicy.REPARENT_TO_PARENT));
    return true;
  }

  private void closeTabNode(final TabNode tab, final CloseChildrenPolicy policy) {
    final TabNode oldActive = this.tabTreeModel.getActiveTab();
    final List<TabNode> removed = this.tabTreeModel.closeTab(tab, policy);
    if (removed.isEmpty()) {
      return;
    }
    for (final TabNode removedTab : removed) {
      disposeTabResources(removedTab);
    }
    if (this.tabTreeModel.isEmpty()) {
      this.browserWindow.dispose();
      return;
    }
    final TabNode newActive = this.tabTreeModel.getActiveTab();
    if ((newActive != null) && (newActive != oldActive)) {
      fireActiveFrameChanged(newActive, null);
    }
  }

  @Override
  public boolean selectTab(final @Nullable NavigatorFrame tabTopFrame) {
    final TabNode tab = this.tabTreeModel.getTabByFrame(tabTopFrame);
    if (tab == null) {
      return false;
    }
    final boolean[] changed = { false };
    runOnEdtAndWait(() -> {
      final TabNode prev = this.tabTreeModel.getActiveTab();
      changed[0] = this.tabTreeModel.selectTab(tab);
      if (changed[0] && (prev != tab)) {
        fireActiveFrameChanged(tab, null);
      }
    });
    return changed[0];
  }

  @Override
  public void selectNextTab() {
    runOnEdtAndWait(() -> {
      final TabNode prev = this.tabTreeModel.getActiveTab();
      if (this.tabTreeModel.selectNextVisible()) {
        final TabNode next = this.tabTreeModel.getActiveTab();
        if (next != prev) {
          fireActiveFrameChanged(next, null);
        }
      }
    });
  }

  @Override
  public void selectPreviousTab() {
    runOnEdtAndWait(() -> {
      final TabNode prev = this.tabTreeModel.getActiveTab();
      if (this.tabTreeModel.selectPreviousVisible()) {
        final TabNode next = this.tabTreeModel.getActiveTab();
        if (next != prev) {
          fireActiveFrameChanged(next, null);
        }
      }
    });
  }

  @Override
  public boolean selectTabAt(final int index) {
    final boolean[] selected = { false };
    runOnEdtAndWait(() -> {
      final TabNode prev = this.tabTreeModel.getActiveTab();
      selected[0] = this.tabTreeModel.selectFlatIndex(index);
      if (selected[0]) {
        final TabNode next = this.tabTreeModel.getActiveTab();
        if (next != prev) {
          fireActiveFrameChanged(next, null);
        }
      }
    });
    return selected[0];
  }

  @Override
  public int getTabCount() {
    return this.tabTreeModel.getTabCount();
  }

  @Override
  public List<NavigatorFrame> getTabs() {
    final List<TabNode> nodes = this.tabTreeModel.getFlattenedTabs();
    final List<NavigatorFrame> frames = new ArrayList<>(nodes.size());
    for (final TabNode node : nodes) {
      frames.add(node.getFramePanel());
    }
    return frames;
  }

  // --- TabController ---

  @Override
  public void selectTab(final long tabId) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab != null) {
      selectTab(tab.getFramePanel());
    }
  }

  @Override
  public void closeTab(final long tabId) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab != null) {
      runOnEdtAndWait(() -> closeTabNode(tab, CloseChildrenPolicy.REPARENT_TO_PARENT));
    }
  }

  @Override
  public void closeSubtree(final long tabId) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab != null) {
      runOnEdtAndWait(() -> closeTabNode(tab, CloseChildrenPolicy.CLOSE_SUBTREE));
    }
  }

  @Override
  public void closeOtherTabs(final long tabId) {
    final TabNode keep = this.tabTreeModel.getTabById(tabId);
    if (keep == null) {
      return;
    }
    runOnEdtAndWait(() -> {
      selectTab(keep.getFramePanel());
      final List<TabNode> all = this.tabTreeModel.getFlattenedTabs();
      for (final TabNode node : all) {
        if (node.getId() != tabId) {
          closeTabNode(node, CloseChildrenPolicy.REPARENT_TO_PARENT);
        }
      }
    });
  }

  @Override
  public void closeTabsAfter(final long tabId) {
    runOnEdtAndWait(() -> {
      final List<TabNode> all = this.tabTreeModel.getFlattenedTabs();
      boolean found = false;
      for (final TabNode node : all) {
        if (found) {
          closeTabNode(node, CloseChildrenPolicy.REPARENT_TO_PARENT);
        } else if (node.getId() == tabId) {
          found = true;
        }
      }
    });
  }

  @Override
  public void openNewRootTab() {
    openNewTab();
  }

  @Override
  public void openChildTab(final long parentTabId) {
    final TabNode parent = this.tabTreeModel.getTabById(parentTabId);
    try {
      final URL blankUrl = DomainValidation.guessURL("about:blank");
      openTabInternal(parent != null ? parent.getFramePanel() : null, blankUrl, "GET", null, null, true, true,
          RequestType.CHROME);
    } catch (final MalformedURLException e) {
      throw new IllegalStateException("Unexpected malformed about:blank URL", e);
    }
  }

  @Override
  public void duplicateTab(final long tabId) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab == null) {
      return;
    }
    final NavigationEntry entry = tab.getFramePanel().getCurrentNavigationEntry();
    final URL targetUrl;
    if ((entry != null) && "GET".equalsIgnoreCase(entry.getMethod())) {
      targetUrl = entry.getUrl();
    } else if (tab.getCurrentUrl() != null) {
      targetUrl = tab.getCurrentUrl();
    } else {
      try {
        targetUrl = DomainValidation.guessURL("about:blank");
      } catch (final MalformedURLException e) {
        return;
      }
    }
    openTab(targetUrl, tab.getFramePanel(), true);
  }

  @Override
  public void reloadTab(final long tabId) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab != null) {
      tab.getFramePanel().reload();
    }
  }

  @Override
  public void toggleCollapsed(final long tabId) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab != null) {
      runOnEdtAndWait(() -> {
        final TabNode prev = this.tabTreeModel.getActiveTab();
        this.tabTreeModel.setCollapsed(tab, !tab.isCollapsed());
        final TabNode next = this.tabTreeModel.getActiveTab();
        if (next != prev) {
          fireActiveFrameChanged(next, null);
        }
      });
    }
  }

  @Override
  public void moveTab(final long tabId, final @Nullable Long newParentId, final int newChildIndex) {
    final TabNode tab = this.tabTreeModel.getTabById(tabId);
    if (tab == null) {
      return;
    }
    final TabNode newParent = newParentId == null ? null : this.tabTreeModel.getTabById(newParentId);
    runOnEdtAndWait(() -> this.tabTreeModel.moveTab(tab, newParent, newChildIndex));
  }

  // --- WindowCallback tab hooks ---

  @Override
  public boolean closeFrame(final NavigatorFrame frame) {
    final TabNode tab = this.tabTreeModel.getTabByFrame(frame);
    if (tab == null) {
      return false;
    }
    runOnEdtAndWait(() -> closeTabNode(tab, CloseChildrenPolicy.REPARENT_TO_PARENT));
    return true;
  }

  @Override
  public boolean focusFrame(final NavigatorFrame frame) {
    final TabNode tab = this.tabTreeModel.getTabByFrame(frame);
    if (tab == null) {
      return false;
    }
    return selectTab(tab.getFramePanel());
  }

  @Override
  public NavigatorFrame openInTab(final NavigatorFrame opener, final URL url, final String method,
      final ParameterInfo pinfo, final String tabWindowId, final Properties windowProperties) {
    return openInTab(opener, url, method, pinfo, tabWindowId, windowProperties, RequestType.OPEN_WINDOW);
  }

  @Override
  public NavigatorFrame openInTab(final NavigatorFrame opener, final URL url, final String method,
      final ParameterInfo pinfo, final String tabWindowId, final Properties windowProperties,
      final RequestType requestType) {
    if (!supportsTabs() || (url == null)) {
      return null;
    }
    final RequestType effectiveRequestType = requestType != null ? requestType : RequestType.OPEN_WINDOW;
    final NavigatorFrame originating = effectiveRequestType == RequestType.CHROME ? null : opener;
    if ((tabWindowId != null) && !tabWindowId.isEmpty()) {
      final TabNode existingLocal = this.tabTreeModel.getTabByWindowId(tabWindowId);
      if (existingLocal != null) {
        selectTab(existingLocal.getFramePanel());
        existingLocal.getFramePanel().navigate(url, method == null ? "GET" : method, pinfo, TargetType.SELF,
            effectiveRequestType, originating);
        return existingLocal.getFramePanel();
      }
      final DefaultBrowserWindow otherWindow = DefaultWindowFactory.getInstance().findWindowForTabId(tabWindowId);
      if ((otherWindow != null) && (otherWindow != this.browserWindow)) {
        final WindowCallback otherWc = otherWindow.getWindowCallback();
        if (otherWc instanceof NavigatorWindowImpl otherImpl) {
          final TabNode existingRemote = otherImpl.getTabTreeModel().getTabByWindowId(tabWindowId);
          if (existingRemote != null) {
            otherImpl.selectTab(existingRemote.getFramePanel());
            otherWindow.toFront();
            existingRemote.getFramePanel().navigate(url, method == null ? "GET" : method, pinfo, TargetType.SELF,
                effectiveRequestType, originating);
            return existingRemote.getFramePanel();
          }
        }
      }
    }
    return openTabInternal(opener, url, method, pinfo, tabWindowId, true, false, effectiveRequestType);
  }

  // --- Chrome registration ---

  public void addAddressBarComponent(final Component addressBar) {
    synchronized (this) {
      this.addressBarComponents.add(addressBar);
    }
  }

  public void addMenu(final String menuId, final JMenu menu) {
    final Map<String, JMenu> map = this.menusById;
    synchronized (this) {
      if (map.containsKey(menuId)) {
        throw new IllegalArgumentException("Menu " + menuId + " already exists.");
      }
      this.menusById.put(menuId, menu);
      this.menus.add(menu);
    }
  }

  public JMenu getMenu(final String menuId) {
    synchronized (this) {
      return this.menusById.get(menuId);
    }
  }

  public void addSharedToolBarComponent(final Component toolBarComponent) {
    synchronized (this) {
      this.sharedToolbarComponents.add(toolBarComponent);
    }
  }

  public void addStatusBarComponent(final Component statusBarComponent) {
    synchronized (this) {
      this.statusBarComponents.add(statusBarComponent);
    }
  }

  public void addToolBar(final Component toolBar) {
    synchronized (this) {
      this.toolBars.add(toolBar);
    }
  }

  private final EventDispatch2 EVENT = new LocalEventDispatch();

  public void addNavigatorWindowListener(final NavigatorWindowListener listener) {
    EVENT.addListener(listener);
  }

  public void removeNavigatorWindowListener(final NavigatorWindowListener listener) {
    EVENT.removeListener(listener);
  }

  public static class LocalEventDispatch extends EventDispatch2 {
    @Override
    protected void dispatchEvent(final EventListener listener, final EventObject event) {
      final NavigatorEvent ne = (NavigatorEvent) event;
      final NavigatorWindowListener nwl = (NavigatorWindowListener) listener;
      switch (ne.getEventType()) {
      case DOCUMENT_ACCESSED:
        nwl.documentAccessed((NavigatorWindowEvent) ne);
        break;
      case DOCUMENT_RENDERING:
        nwl.documentRendering((NavigatorWindowEvent) ne);
        break;
      case PROGRESS_UPDATED:
        nwl.progressUpdated((NavigatorProgressEvent) ne);
        break;
      case STATUS_UPDATED:
        nwl.statusUpdated((NavigatorWindowEvent) ne);
        break;
      case DEFAULT_STATUS_UPDATED:
        nwl.defaultStatusUpdated((NavigatorWindowEvent) ne);
        break;
      case ACTIVE_FRAME_CHANGED:
        nwl.activeFrameChanged((NavigatorWindowEvent) ne);
        break;
      default:
        break;
      }
    }
  }

  public Collection<Component> getAddressBarComponents() {
    return addressBarComponents;
  }

  public Collection<JMenu> getMenus() {
    return this.menus;
  }

  public Collection<Component> getSharedToolbarComponents() {
    return sharedToolbarComponents;
  }

  public Collection<Component> getStatusBarComponents() {
    return statusBarComponents;
  }

  public Collection<Component> getToolBars() {
    return toolBars;
  }

  public Object getComponentLock() {
    return this;
  }

  public Component createGlueComponent(final Component wrappedComponent, final boolean usingMaxSize) {
    return new FillerComponent(wrappedComponent, usingMaxSize);
  }

  public Component createGap() {
    return Box.createRigidArea(new Dimension(HGAP, VGAP));
  }

  public boolean goTo(final NavigationEntry entry) {
    return this.getFramePanel().goTo(entry);
  }

  public List<NavigationEntry> getBackNavigationEntries() {
    return this.getFramePanel().getBackNavigationEntries();
  }

  public List<NavigationEntry> getForwardNavigationEntries() {
    return this.getFramePanel().getForwardNavigationEntries();
  }

  public NavigationEntry getCurrentNavigationEntry() {
    return this.getFramePanel().getCurrentNavigationEntry();
  }

  public boolean hasSource() {
    return this.getFramePanel().hasSource();
  }

  public Window getAwtWindow() {
    return this.browserWindow;
  }
}
