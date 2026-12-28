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

import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.util.Urls;

/**
 * Node in a window's hierarchical tab tree. Owns one top-level
 * {@link FramePanel} and per-tab chrome state so inactive tabs never clobber
 * the active tab's address bar, status bar, or progress bar.
 */
public final class TabNode {
  public static final String DEFAULT_TITLE = "New Tab";

  private final long id;
  private final FramePanel framePanel;
  private final @Nullable String windowId;

  // Tree structure mutated only by TabTreeModel (under its monitor).
  @Nullable TabNode parent;
  final List<TabNode> children = new ArrayList<>();
  boolean collapsed = false;

  // Per-tab chrome state.
  private volatile @Nullable String title;
  private volatile @Nullable URL currentUrl;
  private volatile boolean loading;
  private volatile @Nullable NavigatorProgressEvent latestProgress;
  private volatile @Nullable String status;
  private volatile @Nullable String defaultStatus;
  private volatile @Nullable NavigatorFrame latestAccessedFrame;

  TabNode(final long id, final FramePanel framePanel, final @Nullable String windowId) {
    this.id = id;
    this.framePanel = framePanel;
    this.windowId = windowId;
  }

  public long getId() {
    return this.id;
  }

  public FramePanel getFramePanel() {
    return this.framePanel;
  }

  public @Nullable String getWindowId() {
    return this.windowId;
  }

  public @Nullable TabNode getParent() {
    return this.parent;
  }

  public List<TabNode> getChildren() {
    return Collections.unmodifiableList(new ArrayList<>(this.children));
  }

  public boolean isCollapsed() {
    return this.collapsed;
  }

  public int getDepth() {
    int depth = 0;
    TabNode cursor = this.parent;
    while (cursor != null) {
      depth++;
      cursor = cursor.parent;
    }
    return depth;
  }

  public boolean isAncestorOf(final @Nullable TabNode candidate) {
    if (candidate == null) {
      return false;
    }
    TabNode cursor = candidate.parent;
    while (cursor != null) {
      if (cursor == this) {
        return true;
      }
      cursor = cursor.parent;
    }
    return false;
  }

  public int getSubtreeSize() {
    int count = 1;
    for (final TabNode child : this.children) {
      count += child.getSubtreeSize();
    }
    return count;
  }

  public @Nullable String getTitle() {
    return this.title;
  }

  public void setTitle(final @Nullable String title) {
    this.title = title;
  }

  public String getDisplayTitle() {
    final String t = this.title;
    if ((t != null) && !t.isBlank()) {
      return t;
    }
    final URL url = this.currentUrl;
    if (url != null) {
      final String urlText = Urls.getNoRefForm(url);
      if ("about:blank".equalsIgnoreCase(urlText)) {
        return DEFAULT_TITLE;
      }
      if ((urlText != null) && !urlText.isBlank()) {
        return urlText;
      }
    }
    return DEFAULT_TITLE;
  }

  public @Nullable URL getCurrentUrl() {
    return this.currentUrl;
  }

  public void setCurrentUrl(final @Nullable URL currentUrl) {
    this.currentUrl = currentUrl;
  }

  public boolean isLoading() {
    return this.loading;
  }

  public void setLoading(final boolean loading) {
    this.loading = loading;
  }

  public @Nullable NavigatorProgressEvent getLatestProgress() {
    return this.latestProgress;
  }

  public void setLatestProgress(final @Nullable NavigatorProgressEvent latestProgress) {
    this.latestProgress = latestProgress;
  }

  public @Nullable String getStatus() {
    return this.status;
  }

  public void setStatus(final @Nullable String status) {
    this.status = status;
  }

  public @Nullable String getDefaultStatus() {
    return this.defaultStatus;
  }

  public void setDefaultStatus(final @Nullable String defaultStatus) {
    this.defaultStatus = defaultStatus;
  }

  public @Nullable String getEffectiveStatus() {
    final String s = this.status;
    return s != null ? s : this.defaultStatus;
  }

  public @Nullable NavigatorFrame getLatestAccessedFrame() {
    return this.latestAccessedFrame;
  }

  public void setLatestAccessedFrame(final @Nullable NavigatorFrame latestAccessedFrame) {
    this.latestAccessedFrame = latestAccessedFrame;
  }
}
