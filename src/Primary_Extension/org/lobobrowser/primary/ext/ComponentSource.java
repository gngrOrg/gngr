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
package org.lobobrowser.primary.ext;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.MenuEvent;
import javax.swing.text.DefaultEditorKit;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.gui.ConsoleModel;
import org.lobobrowser.main.OS;
import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.primary.settings.SearchEngine;
import org.lobobrowser.primary.settings.ToolsSettings;
import org.lobobrowser.request.ClientletRequestHandler;
import org.lobobrowser.ua.NavigationEntry;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.ua.NavigatorWindow;
import org.lobobrowser.ua.NavigatorWindowEvent;
import org.lobobrowser.ua.NavigatorWindowListener;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestStats;
import org.lobobrowser.ua.RequestStatsListener;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.util.Timing;

public class ComponentSource implements NavigatorWindowListener {
  private static final Logger logger = Logger.getLogger(ComponentSource.class.getName());
  private static final int PREFERRED_MAX_MENU_SIZE = 20;

  private final NavigatorWindow window;
  private final AddressField addressField;
  private final JLabel statusMessageComponent;
  private final ProgressBar progressBar;
  private final JMenu recentBookmarksMenu;
  private final JMenu taggedBookmarksMenu;
  private final JMenu backMoreMenu;
  private final JMenu forwardMoreMenu;
  private final JMenu recentHostsMenu;
  private final JMenu searchersMenu;
  private final JButton searchButton;
  private final RequestManagerButton reqManagerButton;
  private final ActionPool actionPool;
  private final DirectorySource directorySource;
  private final RequestStatsListener requestStatsListener;
  private NavigatorFrame trackedTopFrame;
  
  // Mask for Key Stroke 
  public static final int CMD_CTRL_KEY_MASK = PlatformInit.OS_NAME == OS.MAC ? Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()
      : InputEvent.CTRL_DOWN_MASK;

  public ComponentSource(final NavigatorWindow window) {
    super();
    this.actionPool = new ActionPool(this, window);
    this.directorySource = new DirectorySource(this.actionPool);
    this.window = window;
    this.addressField = new AddressField(this);
    this.progressBar = new ProgressBar();
    this.statusMessageComponent = new JLabel();
    this.searchButton = this.getSearchButton();
    this.reqManagerButton = createRequestManagerButton();
    this.requestStatsListener = this.reqManagerButton::setRequestStats;
    bindTopFrame(this.window.getTopFrame());
    this.updateSearchButtonTooltip();
    final JMenu bookmarksMenu = new JMenu("Recent Bookmarks");
    this.recentBookmarksMenu = bookmarksMenu;
    bookmarksMenu.setMnemonic('R');
    bookmarksMenu.addMenuListener(new MenuAdapter() {
      @Override
      public void menuSelected(final MenuEvent e) {
        populateRecentBookmarks();
      }
    });
    final JMenu taggedBookmarksMenu = new JMenu("Tagged Bookmarks");
    this.taggedBookmarksMenu = taggedBookmarksMenu;
    taggedBookmarksMenu.setMnemonic('T');
    taggedBookmarksMenu.setToolTipText("Shows up to " + PREFERRED_MAX_MENU_SIZE + " tags with up to " + PREFERRED_MAX_MENU_SIZE
        + " recent bookmarks each.");
    taggedBookmarksMenu.addMenuListener(new MenuAdapter() {
      @Override
      public void menuSelected(final MenuEvent e) {
        populateTaggedBookmarks();
      }
    });
    final JMenu backMoreMenu = new JMenu();
    // BackMoreAction only used for enabling
    backMoreMenu.setAction(actionPool.backMoreAction);
    backMoreMenu.addMenuListener(new MenuAdapter() {
      @Override
      public void menuSelected(final MenuEvent e) {
        populateBackMore();
      }
    });
    this.backMoreMenu = backMoreMenu;
    backMoreMenu.setText("Back To");
    final JMenu forwardMoreMenu = new JMenu();
    // ForwardMoreAction only used for enabling
    forwardMoreMenu.setAction(actionPool.forwardMoreAction);
    forwardMoreMenu.addMenuListener(new MenuAdapter() {
      @Override
      public void menuSelected(final MenuEvent e) {
        populateForwardMore();
      }
    });
    this.forwardMoreMenu = forwardMoreMenu;
    forwardMoreMenu.setText("Forward To");
    final JMenu recentHostsMenu = new JMenu();
    recentHostsMenu.addMenuListener(new MenuAdapter() {
      @Override
      public void menuSelected(final MenuEvent e) {
        populateRecentHosts();
      }
    });
    this.recentHostsMenu = recentHostsMenu;
    recentHostsMenu.setAction(this.actionPool.recentHostsAction);
    recentHostsMenu.setText("Recent Hosts");
    final JMenu searchersMenu = new JMenu();
    searchersMenu.addMenuListener(new MenuAdapter() {
      @Override
      public void menuSelected(final MenuEvent e) {
        populateSearchers();
      }
    });
    this.searchersMenu = searchersMenu;
    searchersMenu.setText("Searching With");
    searchersMenu.setToolTipText("Select the search engine that is used by the Search button in the address bar.");
  }

  public Component[] getAddressBarComponents() {
    return new Component[] { this.getBackButton(), this.window.createGap(), this.getForwardButton(), this.window.createGap(),
        this.getStopButton(), this.window.createGap(), this.getRefreshButton(), this.window.createGap(),
        this.window.createGlueComponent(this.addressField, true), this.window.createGap(), this.getGoButton(), this.window.createGap(),
        this.searchButton, this.window.createGap(), reqManagerButton };
  }

  public Component[] getStatusBarComponents() {
    return new Component[] { this.window.createGap(), this.getStatusMessageComponent(), this.window.createGap(), this.getProgressBar(),
        this.window.createGap() };
  }

  public JMenu getFileMenu() {
    final JMenu openMenu = new JMenu("Open");
    openMenu.setMnemonic('O');
    openMenu.add(menuItem("New Window", 'N', KeyStroke.getKeyStroke(KeyEvent.VK_N, CMD_CTRL_KEY_MASK),
        this.actionPool.blankWindowAction));
    openMenu.add(menuItem("Cloned Window", 'C', this.actionPool.clonedWindowAction));
    final JMenuItem fileMenuItem = menuItem("File...", 'F', KeyStroke.getKeyStroke(KeyEvent.VK_O, CMD_CTRL_KEY_MASK), this.actionPool.openFileAction);
    // TODO enable the menu item once access control UI is implemented
    fileMenuItem.setEnabled(false);
    openMenu.add(fileMenuItem);

    final JMenu menu = new JMenu("File");
    menu.setMnemonic('F');

    menu.add(menuItem("New Tab", 'T', KeyStroke.getKeyStroke(KeyEvent.VK_T, CMD_CTRL_KEY_MASK),
        this.actionPool.newTabAction));
    menu.add(menuItem("Duplicate Tab", 'D', this.actionPool.duplicateTabAction));
    menu.add(openMenu);
    menu.addSeparator();
    menu.add(menuItem("Close Tab", 'C', KeyStroke.getKeyStroke(KeyEvent.VK_W, CMD_CTRL_KEY_MASK),
        this.actionPool.closeTabAction));
    menu.add(menuItem("Close Window", 'W',
        KeyStroke.getKeyStroke(KeyEvent.VK_W, CMD_CTRL_KEY_MASK | InputEvent.SHIFT_DOWN_MASK),
        this.actionPool.exitAction));

    return menu;
  }

  public JMenu getEditMenu() {
    final JMenu menu = new JMenu("Edit");
    menu.setMnemonic('E');

    menu.add(menuItem("Cut", 'X', KeyStroke.getKeyStroke(KeyEvent.VK_X, CMD_CTRL_KEY_MASK), new DefaultEditorKit.CutAction()));
    menu.add(menuItem("Copy", 'C', KeyStroke.getKeyStroke(KeyEvent.VK_C, CMD_CTRL_KEY_MASK), new DefaultEditorKit.CopyAction()));
    menu.add(menuItem("Paste", 'V', KeyStroke.getKeyStroke(KeyEvent.VK_V, CMD_CTRL_KEY_MASK), new DefaultEditorKit.PasteAction()));

    return menu;
  }

  public JMenu getViewMenu() {
    final JMenu menu = new JMenu("View");
    menu.setMnemonic('V');

    menu.add(menuItem("Page Source", 'S', KeyStroke.getKeyStroke(KeyEvent.VK_U, CMD_CTRL_KEY_MASK), this.actionPool.sourceAction));
    menu.add(menuItem("Console", 'C', this.actionPool.consoleAction));

    menu.addSeparator();

    final JMenuItem increaseItem = menuItem("Increase Text Size", 'I',
        KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, CMD_CTRL_KEY_MASK), this.actionPool.increaseTextSizeAction);
    increaseItem.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
        KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, CMD_CTRL_KEY_MASK | InputEvent.SHIFT_DOWN_MASK), "increase text size");
    increaseItem.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
        KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, CMD_CTRL_KEY_MASK), "increase text size");
    increaseItem.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
        KeyStroke.getKeyStroke(KeyEvent.VK_ADD, CMD_CTRL_KEY_MASK), "increase text size");
    increaseItem.getActionMap().put("increase text size", this.actionPool.increaseTextSizeAction);
    menu.add(increaseItem);

    final JMenuItem decreaseItem = menuItem("Decrease Text Size", 'D',
        KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, CMD_CTRL_KEY_MASK), this.actionPool.decreaseTextSizeAction);
    decreaseItem.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
        KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, CMD_CTRL_KEY_MASK), "decrease text size");
    decreaseItem.getActionMap().put("decrease text size", this.actionPool.decreaseTextSizeAction);
    menu.add(decreaseItem);

    final JMenuItem resetItem = menuItem("Reset Text Size", 'R',
        KeyStroke.getKeyStroke(KeyEvent.VK_0, CMD_CTRL_KEY_MASK), this.actionPool.resetTextSizeAction);
    resetItem.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
        KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, CMD_CTRL_KEY_MASK), "reset text size");
    resetItem.getActionMap().put("reset text size", this.actionPool.resetTextSizeAction);
    menu.add(resetItem);

    return menu;
  }

  public JMenu getBookmarksMenu() {
    final JMenu menu = new JMenu("Bookmarks");
    menu.setMnemonic('B');
    menu.add(menuItem("Add Bookmark", 'A', "ctrl shift a", this.actionPool.addBookmarkAction));
    menu.add(this.recentBookmarksMenu);
    menu.add(this.taggedBookmarksMenu);
    menu.add(menuItem("Search Bookmarks", 'S', this.actionPool.searchBookmarksAction));
    menu.add(menuItem("Show All Bookmarks", 'S', this.actionPool.showBookmarksAction));
    return menu;
  }

  public JMenu getNavigationMenu() {
    final JMenu menu = new JMenu("Navigation");
    menu.setMnemonic('N');

    if (PlatformInit.OS_NAME == OS.MAC) {
      menu.add(menuItem("Back", 'B', KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, CMD_CTRL_KEY_MASK), this.actionPool.backAction));
      menu.add(
          menuItem("Forward", 'F', KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, CMD_CTRL_KEY_MASK), this.actionPool.forwardAction));
      menu.add(menuItem("Stop", 'S', KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), this.actionPool.stopAction));
    } else {
      menu.add(menuItem("Back", 'B', "ctrl B", this.actionPool.backAction));
      menu.add(menuItem("Forward", 'F', this.actionPool.forwardAction));
      menu.add(menuItem("Stop", 'S', KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), this.actionPool.stopAction));
    }

    final JMenuItem reloadMenuItem = menuItem("Reload", 'R', KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), this.actionPool.reloadAction);
    reloadMenuItem.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ctrl R"), "reload action");
    reloadMenuItem.getActionMap().put("reload action", this.actionPool.reloadAction);
    menu.add(reloadMenuItem);

    menu.addSeparator();
    menu.add(this.backMoreMenu);
    menu.add(this.forwardMoreMenu);
    menu.add(this.recentHostsMenu);

    return menu;
  }

  public JMenu getToolsMenu() {
    final JMenu menu = new JMenu("Tools");
    menu.setMnemonic('T');
    menu.add(this.searchersMenu);

    menu.add((PlatformInit.OS_NAME == OS.MAC)
        ? menuItem("Preferences...", 'P', KeyStroke.getKeyStroke(KeyEvent.VK_COMMA, CMD_CTRL_KEY_MASK),
            this.actionPool.preferencesAction)
        : menu.add(menuItem("Preferences...", 'P', this.actionPool.preferencesAction)));

    return menu;

  }

  public JMenu getDirectoryMenu() {
    return this.directorySource.getDirectoryMenu();
  }

  public JMenu getExtensionsMenu() {
    final JMenu menu = new JMenu("Extensions");
    menu.setMnemonic('x');
    menu.add(menuItem("List Extensions", 'L', this.actionPool.listExtensionsAction));
    return menu;
  }

  public JMenu getPageServicesMenu() {
    final JMenu menu = new JMenu("Page Services");
    menu.setMnemonic('P');
    menu.add(this.navMenuItem("Links In (Google)", "Performs a Google 'link' search.", "https://www.google.com/search?q=link:", true));
    menu.add(this.navMenuItem("Similar Pages (Google)", "Performs a Google 'related' search.", "https://www.google.com/search?q=related:",
        true));
    menu.add(this.navMenuItem("Wayback Machine", "Takes you to historical snapshots of the site via archive.org.",
        "https://web.archive.org/web/*/", false));
    return menu;
  }

  public JMenu getHelpMenu() {
    final JMenu menu = new JMenu("Help");
    menu.setMnemonic('H');

    menu.add(menuItem("About gngr", 'A', this.actionPool.aboutAction));
    menu.addSeparator();
    menu.add(menuItem("Project Home Page", this.actionPool.createNavigateAction("https://gngr.info")));

    return menu;
  }

  private Component getBackButton() {
    final JButton button = new JButton();
    button.setAction(this.actionPool.backAction);
    button.setIcon(IconFactory.getInstance().getIcon("/images/back.gif"));
    button.setToolTipText("Back");
    return button;
  }

  private Component getForwardButton() {
    final JButton button = new JButton();
    button.setAction(this.actionPool.forwardAction);
    button.setIcon(IconFactory.getInstance().getIcon("/images/forward.gif"));
    button.setToolTipText("Forward");
    return button;
  }

  private Component getStopButton() {
    final JButton button = new JButton();
    button.setAction(this.actionPool.stopAction);
    button.setIcon(IconFactory.getInstance().getIcon("/images/stop.gif"));
    button.setToolTipText("Stop");
    return button;
  }

  private Component getRefreshButton() {
    final JButton button = new JButton();
    button.setAction(this.actionPool.reloadAction);
    button.setIcon(IconFactory.getInstance().getIcon("/images/refresh.gif"));
    button.setToolTipText("Refresh");
    return button;
  }

  private RequestManagerButton createRequestManagerButton() {
    final Action requestManagerAction = this.actionPool.requestManagerAction;
    requestManagerAction.setEnabled(false);
    return new RequestManagerButton(requestManagerAction);
  }

  private void bindTopFrame(final NavigatorFrame topFrame) {
    if (this.trackedTopFrame == topFrame) {
      return;
    }
    if (this.trackedTopFrame != null) {
      this.trackedTopFrame.removeRequestStatsListener(this.requestStatsListener);
    }
    this.trackedTopFrame = topFrame;
    if (topFrame != null) {
      topFrame.addRequestStatsListener(this.requestStatsListener);
      this.reqManagerButton.setRequestStats(topFrame.getRequestStats());
    } else {
      this.reqManagerButton.setRequestStats(RequestStats.EMPTY);
    }
  }

  void dispose() {
    bindTopFrame(null);
  }

  private boolean isFrameInActiveTab(final NavigatorFrame frame) {
    return (frame != null) && (frame.getTopFrame() == this.window.getTopFrame());
  }

  AddressField getAddressField() {
    return this.addressField;
  }

  ProgressBar getProgressBarComponent() {
    return this.progressBar;
  }

  JLabel getStatusLabelComponent() {
    return this.statusMessageComponent;
  }

  RequestManagerButton getRequestManagerButtonComponent() {
    return this.reqManagerButton;
  }

  private Component getGoButton() {
    final JButton button = new JButton();
    button.setAction(this.actionPool.goAction);
    button.setIcon(IconFactory.getInstance().getIcon("/images/go.gif"));
    button.setToolTipText("Navigate to URL");
    return button;
  }

  private JButton getSearchButton() {
    final JButton button = new JButton();
    button.setAction(this.actionPool.searchAction);
    button.setIcon(IconFactory.getInstance().getIcon("/images/internet_search.png"));
    return button;
  }

  private void updateSearchButtonTooltip() {
    final JButton button = this.searchButton;
    final ToolsSettings settings = ToolsSettings.getInstance();
    final SearchEngine currentEngine = settings.getSelectedSearchEngine();
    final String name = currentEngine == null ? "[none]" : currentEngine.getName();
    button.setToolTipText("<html><body>Current search engine: " + name + ".</body></html>");
  }

  private Component getStatusMessageComponent() {
    return this.window.createGlueComponent(this.statusMessageComponent, true);
  }

  private Component getProgressBar() {
    return this.progressBar;
  }

  private String defaultStatusMessage;

  public void defaultStatusUpdated(final NavigatorWindowEvent event) {
    if (!isFrameInActiveTab(event.getNavigatorFrame())) {
      return;
    }
    final String defaultStatus = event.getMessage();
    this.defaultStatusMessage = defaultStatus;
    if (this.statusMessage == null) {
      this.statusMessageComponent.setText(defaultStatus == null ? "" : defaultStatus);
    }
  }

  /**
   * Whether the request should be saved as a recent history entry.
   */
  private static boolean isHistoryRequest(final RequestType requestType) {
    return ((requestType == RequestType.ADDRESS_BAR) || (requestType == RequestType.CLICK));
  }

  private static boolean isManageableUrl(final URL url) {
    if (url == null) {
      return false;
    }
    final String protocol = url.getProtocol();
    return "http".equals(protocol) || "https".equals(protocol);
  }

  public void documentAccessed(final NavigatorWindowEvent event) {
    final java.net.URL url = event.getUrl();

    // TODO: Have a better condition for isManageable, or change requestManager to deal with other protocols as well
    if (this.window.getTopFrame() == event.getNavigatorFrame()) {
      reqManagerButton.getAction().setEnabled(isManageableUrl(url));
    }

    if ("GET".equals(event.getMethod()) && isHistoryRequest(event.getRequestType())) {
      NavigationHistory.getInstance().addAsRecent(url, null);
    }
  }

  public void documentRendering(final NavigatorWindowEvent event) {
    if (logger.isLoggable(Level.INFO)) {
      logger.info("documentRendering(): event=" + event);
    }
    if (this.window.getTopFrame() == event.getNavigatorFrame()) {
      final URL eventUrl = event.getUrl();
      if (eventUrl != null) {
        this.addressField.setUrl(eventUrl);
      } else {
        final NavigationEntry entry = this.window.getCurrentNavigationEntry();
        if (entry != null) {
          this.addressField.setUrl(entry.getUrl());
        }
      }
      this.clearState();
      this.actionPool.updateEnabling();
    }
  }

  public void setNavigationEntry(final NavigationEntry entry) {
    if (entry != null) {
      if (this.window.getTopFrame() == entry.getNavigatorFrame()) {
        final java.net.URL url = entry.getUrl();
        this.addressField.setUrl(url);
        this.reqManagerButton.getAction().setEnabled(isManageableUrl(url));
        this.clearState();
        this.actionPool.updateEnabling();
      }
    } else {
      this.clearState();
      this.addressField.setUrl(null);
      this.reqManagerButton.getAction().setEnabled(false);
      this.actionPool.updateEnabling();
    }
  }

  private void clearState() {
    this.statusMessage = null;
    this.defaultStatusMessage = null;
    this.statusMessageComponent.setText("");
  }

  public void progressUpdated(final NavigatorProgressEvent event) {
    if (!isFrameInActiveTab(event.getNavigatorFrame())) {
      return;
    }
    if (this.window.getTopFrame() == event.getNavigatorFrame()) {
      this.progressBar.updateProgress(event.getProgressType(), event.getCurrentValue(), event.getMaxValue());

      if (event.getProgressType() == ProgressType.CONNECTING) {
        final java.net.URL url = event.getUrl();
        this.addressField.setUrl(url);
      }
    }
    this.statusMessageComponent.setText(ClientletRequestHandler.getProgressMessage(event.getProgressType(), event.getUrl()));
  }

  private String statusMessage;

  public void statusUpdated(final NavigatorWindowEvent event) {
    if (!isFrameInActiveTab(event.getNavigatorFrame())) {
      return;
    }
    final String status = event.getMessage();
    this.statusMessage = status;
    final String effective = status == null ? this.defaultStatusMessage : status;
    this.statusMessageComponent.setText(effective == null ? "" : effective);
  }

  @Override
  public void activeFrameChanged(final NavigatorWindowEvent event) {
    final NavigatorFrame activeFrame = this.window.getTopFrame();
    bindTopFrame(activeFrame);

    if ("newTab".equals(event.getMessage())) {
      this.addressField.setText("");
      this.reqManagerButton.getAction().setEnabled(false);
      this.progressBar.updateProgress(ProgressType.NONE, 0, 0);
      this.clearState();
      this.actionPool.updateEnabling();
      SwingUtilities.invokeLater(() -> {
        this.addressField.requestFocusInWindow();
        this.addressField.getEditor().selectAll();
      });
      return;
    }

    final NavigationEntry entry = this.window.getCurrentNavigationEntry();
    final NavigatorProgressEvent prog = activeFrame != null ? activeFrame.getProgressEvent() : null;
    final URL displayUrl;
    if ((prog != null) && (prog.getProgressType() != ProgressType.DONE) && (prog.getProgressType() != ProgressType.NONE)
        && (prog.getUrl() != null)) {
      displayUrl = prog.getUrl();
    } else if (entry != null) {
      displayUrl = entry.getUrl();
    } else {
      displayUrl = null;
    }

    this.addressField.setUrl(displayUrl);
    this.reqManagerButton.getAction().setEnabled(isManageableUrl(displayUrl));

    if (prog != null) {
      this.progressBar.updateProgress(prog.getProgressType(), prog.getCurrentValue(), prog.getMaxValue());
    } else {
      this.progressBar.updateProgress(ProgressType.NONE, 0, 0);
    }

    final String frameStatus = activeFrame != null ? activeFrame.getStatus() : null;
    final String frameDefaultStatus = activeFrame != null ? activeFrame.getDefaultStatus() : null;
    this.statusMessage = frameStatus;
    this.defaultStatusMessage = frameDefaultStatus;
    final String effectiveStatus = frameStatus != null ? frameStatus : frameDefaultStatus;
    this.statusMessageComponent.setText(effectiveStatus == null ? "" : effectiveStatus);

    this.actionPool.updateEnabling();
  }

  public static Collection<String> getPotentialMatches(final String urlPrefix, final int max) {
    return getPotentialMatches(NavigationHistory.getInstance(), urlPrefix, max);
  }

  static Collection<String> getPotentialMatches(final BaseHistory<?> history, final String urlPrefix, final int max) {
    if (max <= 0) {
      return Collections.emptyList();
    }
    final int colonIdx = urlPrefix.indexOf(':');
    if (colonIdx == 1) {
      // Must be a Windows file
      return history.getHeadMatchItems("file://" + urlPrefix, max);
    }
    if (colonIdx != -1) {
      return history.getHeadMatchItems(urlPrefix, max);
    }
    final boolean tryWww = !urlPrefix.startsWith("www");
    final var matches = new LinkedHashSet<String>();
    appendHeadMatches(history, "https://" + urlPrefix, max, matches);
    if (tryWww) {
      appendHeadMatches(history, "https://www." + urlPrefix, max, matches);
    }
    appendHeadMatches(history, "http://" + urlPrefix, max, matches);
    if (tryWww) {
      appendHeadMatches(history, "http://www." + urlPrefix, max, matches);
    }
    return matches;
  }

  private static void appendHeadMatches(final BaseHistory<?> history, final String prefix, final int max,
      final Collection<String> matches) {
    if (matches.size() >= max) {
      return;
    }
    for (final String match : history.getHeadMatchItems(prefix, max)) {
      matches.add(match);
      if (matches.size() >= max) {
        return;
      }
    }
  }

  public static Collection<String> getRecentLocations(final int max) {
    return NavigationHistory.getInstance().getRecentItems(max);
  }

  public void navigate(final String roughLocation, final RequestType requestType) {
    try {
      this.window.stop();
      this.clearState();
      this.window.getTopFrame().navigate(roughLocation, requestType);
    } catch (final java.net.MalformedURLException mfu) {
      ExtensionImpl.showError(this.window.getTopFrame(), null, mfu);
    }
  }

  public void navigate(final @NonNull URL url) {
    this.window.stop();
    this.clearState();
    this.window.getTopFrame().navigate(url, RequestType.CHROME);
  }

  static JMenuItem menuItem(final String title, final Action action) {
    return menuItem(title, (char) 0, (KeyStroke) null, action);
  }

  static JMenuItem menuItem(final String title, final char mnemonic, final Action action) {
    return menuItem(title, mnemonic, (KeyStroke) null, action);
  }

  static JMenuItem menuItem(final String title, final char mnemonic, final KeyStroke accelerator, final Action action) {
    final JMenuItem item = new JMenuItem();
    item.setAction(action);
    item.setText(title);
    if (mnemonic != 0) {
      item.setMnemonic(mnemonic);
    }
    if (accelerator != null) {
      item.setAccelerator(accelerator);
    }
    return item;
  }

  static JMenuItem menuItem(final String title, final char mnemonic, final String accelerator, final Action action) {
    final KeyStroke keyStroke = accelerator == null ? null : KeyStroke.getKeyStroke(accelerator);
    return menuItem(title, mnemonic, keyStroke, action);
  }

  private JMenuItem navMenuItem(final String title, final String toolTip, final String urlPrefix, final boolean urlEncode) {
    final JMenuItem item = new JMenuItem();
    item.setAction(this.actionPool.addUrlPrefixNavigateAction(urlPrefix, urlEncode));
    item.setText(title);
    item.setToolTipText(toolTip);
    return item;
  }

  public void populateRecentBookmarks() {
    final JMenu bookmarksMenu = this.recentBookmarksMenu;
    bookmarksMenu.removeAll();
    final var historyEntries = BookmarksHistory.getInstance().getRecentEntries(PREFERRED_MAX_MENU_SIZE);
    for (final var hentry : historyEntries) {
      final BookmarkInfo binfo = hentry.getItemInfo();
      String text = binfo.getTitle();
      final java.net.URL url = binfo.getUrl();
      final String urlText = url.toExternalForm();
      if ((text == null) || (text.length() == 0)) {
        text = urlText;
      }
      final long elapsed = System.currentTimeMillis() - hentry.getTimetstamp();
      text = text + " (" + Timing.getElapsedText(elapsed) + " ago)";
      final Action action = this.actionPool.createBookmarkNavigateAction(url);
      final JMenuItem menuItem = ComponentSource.menuItem(text, action);
      final StringBuffer toolTipText = new StringBuffer();
      toolTipText.append("<html>");
      toolTipText.append(urlText);
      final String description = binfo.getDescription();
      if ((description != null) && (description.length() != 0)) {
        toolTipText.append("<br>");
        toolTipText.append(description);
      }
      menuItem.setToolTipText(toolTipText.toString());
      bookmarksMenu.add(menuItem);
    }
  }

  public void populateTaggedBookmarks() {
    final JMenu bookmarksMenu = this.taggedBookmarksMenu;
    bookmarksMenu.removeAll();
    final Collection<BookmarkInfo> bookmarkInfoList = BookmarksHistory.getInstance().getRecentItemInfo(
        PREFERRED_MAX_MENU_SIZE * PREFERRED_MAX_MENU_SIZE);
    final var tagMenus = new HashMap<String, JMenu>();
    for (final BookmarkInfo binfo : bookmarkInfoList) {
      final java.net.URL url = binfo.getUrl();
      final String urlText = url.toExternalForm();
      final String[] tags = binfo.getTags();
      if (tags != null) {
        for (final String tag : tags) {
          JMenu tagMenu = tagMenus.get(tag);
          if (tagMenu == null) {
            if (tagMenus.size() < PREFERRED_MAX_MENU_SIZE) {
              tagMenu = new JMenu(tag);
              tagMenus.put(tag, tagMenu);
              bookmarksMenu.add(tagMenu);
            }
          }
          if ((tagMenu != null) && (tagMenu.getItemCount() < PREFERRED_MAX_MENU_SIZE)) {
            String text = binfo.getTitle();
            if ((text == null) || (text.length() == 0)) {
              text = urlText;
            }
            final Action action = this.actionPool.createBookmarkNavigateAction(url);
            final JMenuItem menuItem = ComponentSource.menuItem(text, action);
            final StringBuffer toolTipText = new StringBuffer();
            toolTipText.append("<html>");
            toolTipText.append(urlText);
            final String description = binfo.getDescription();
            if ((description != null) && (description.length() != 0)) {
              toolTipText.append("<br>");
              toolTipText.append(description);
            }
            menuItem.setToolTipText(toolTipText.toString());
            tagMenu.add(menuItem);
          }
        }
      }
    }
  }

  public void populateBackMore() {
    final List<NavigationEntry> entries = this.window.getBackNavigationEntries();
    final JMenu backMoreMenu = this.backMoreMenu;
    backMoreMenu.removeAll();
    for (final NavigationEntry entry : entries) {
      final String method = entry.getMethod();
      if ("GET".equals(method)) {
        final String title = entry.getTitle();
        final java.net.URL url = entry.getUrl();
        final String text = (title == null) || (title.length() == 0) ? url.toExternalForm() : title;
        final Action action = this.actionPool.createGoToAction(entry);
        final JMenuItem menuItem = menuItem(text, action);
        menuItem.setToolTipText(url.toExternalForm());
        backMoreMenu.add(menuItem);
      }
    }
    // backMoreMenu.revalidate();
  }

  public void populateForwardMore() {
    final List<NavigationEntry> entries = this.window.getForwardNavigationEntries();
    final JMenu forwardMoreMenu = this.forwardMoreMenu;
    forwardMoreMenu.removeAll();
    for (final NavigationEntry entry : entries) {
      final String method = entry.getMethod();
      if ("GET".equals(method)) {
        final String title = entry.getTitle();
        final java.net.URL url = entry.getUrl();
        final String text = (title == null) || (title.length() == 0) ? url.toExternalForm() : title;
        final Action action = this.actionPool.createGoToAction(entry);
        final JMenuItem menuItem = menuItem(text, action);
        menuItem.setToolTipText(url.toExternalForm());
        forwardMoreMenu.add(menuItem);
      }
    }
  }

  public static boolean hasRecentEntries() {
    return NavigationHistory.getInstance().hasRecentEntries();
  }

  static String recentHostUrl(final String host) {
    return "https://" + host;
  }

  public void populateRecentHosts() {
    final JMenu recentHostsMenu = this.recentHostsMenu;
    recentHostsMenu.removeAll();
    final Collection<HostEntry> hostEntries = NavigationHistory.getInstance().getRecentHostEntries(PREFERRED_MAX_MENU_SIZE);
    for (final HostEntry entry : hostEntries) {
      final String urlText = recentHostUrl(entry.host);
      try {
        final java.net.URL url = new java.net.URI(urlText).toURL();
        final long elapsed = System.currentTimeMillis() - entry.timestamp;
        final String menuText = entry.host + " (" + Timing.getElapsedText(elapsed) + " ago)";
        final Action action = this.actionPool.createNavigateAction(url);
        final JMenuItem menuItem = menuItem(menuText, action);
        menuItem.setToolTipText(url.toExternalForm());
        recentHostsMenu.add(menuItem);
      } catch (final java.net.MalformedURLException | java.net.URISyntaxException | IllegalArgumentException mfu) {
        logger.log(Level.WARNING, "populateRecentHosts(): Bad URL=" + urlText, mfu);
      }
    }
  }

  public void showSource() {
    String sourceCode = window.getTopFrame().getSourceCode();
    if (sourceCode == null) {
      sourceCode = "";
    }
    final TextViewerWindow window = new TextViewerWindow();
    window.setText(sourceCode);
    window.setSize(new Dimension(600, 400));
    window.setLocationByPlatform(true);
    window.setVisible(true);
  }

  public static void showConsole() {
    final TextViewerWindow window = new TextViewerWindow();
    window.setScrollsOnAppends(true);
    window.setSwingDocument(ConsoleModel.getStandard());
    window.setSize(new Dimension(600, 400));
    window.setLocationByPlatform(true);
    window.setVisible(true);
  }

  public void go() {
    this.navigateOrSearch();
  }

  public void navigateOrSearch() {
    final String rawAddressText = this.addressField.getText();
    final String addressText = rawAddressText == null ? "" : rawAddressText.trim();
    if (addressText.isEmpty()) {
      return;
    }
    if (addressText.startsWith("?")) {
      this.search();
    } else {
      final boolean hasPeriod = addressText.indexOf('.') != -1;
      final boolean hasSpace = addressText.indexOf(' ') != -1;
      final boolean hasProtocol = addressText.matches("^[a-z]+:.*");
      if ((!hasProtocol) && ((!hasPeriod) || hasSpace)) {
        try {
          final URL url = new URL("about:confirmSearch?" + URLEncoder.encode(addressText, StandardCharsets.UTF_8));
          this.navigate(url);
        } catch (final MalformedURLException e) {
          window.getTopFrame().alert("Malformed search URL.");
        }
      } else {
        this.navigate(addressText, RequestType.ADDRESS_BAR);
      }
    }
  }

  public void search() {
    final ToolsSettings settings = ToolsSettings.getInstance();
    final SearchEngine searchEngine = settings.getSelectedSearchEngine();
    if (searchEngine != null) {
      final String rawAddressText = this.addressField.getText();
      final String addressText = rawAddressText == null ? "" : rawAddressText.trim();
      final String query = addressText.startsWith("?") ? addressText.substring(1).trim() : addressText;
      if (query.isEmpty()) {
        return;
      }
      try {
        this.navigate(searchEngine.getURL(query));
      } catch (final java.net.MalformedURLException mfu) {
        window.getTopFrame().alert("Malformed search URL.");
      }
    }
  }

  private void populateSearchers() {
    final JMenu searchersMenu = this.searchersMenu;
    searchersMenu.removeAll();
    final ToolsSettings settings = ToolsSettings.getInstance();
    final Collection<SearchEngine> searchEngines = settings.getSearchEngines();
    final SearchEngine selectedEngine = settings.getSelectedSearchEngine();
    if (searchEngines != null) {
      for (final SearchEngine se : searchEngines) {
        final SearchEngine finalSe = se;
        final JRadioButtonMenuItem item = new JRadioButtonMenuItem();
        item.setAction(new AbstractAction() {
          private static final long serialVersionUID = -3263394523150719487L;

          public void actionPerformed(final ActionEvent e) {
            settings.setSelectedSearchEngine(finalSe);
            settings.save();
            ComponentSource.this.updateSearchButtonTooltip();
          }
        });
        item.setSelected(se == selectedEngine);
        item.setText(se.getName());
        item.setToolTipText(se.getDescription());
        searchersMenu.add(item);
      }
    }
  }

  public String getAddressBarText() {
    return this.addressField.getText();
  }
}
