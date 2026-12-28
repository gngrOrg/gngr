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

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URL;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicButtonUI;

import org.lobobrowser.util.Urls;

/**
 * Single tab pill rendered inside {@link HorizontalTabBar}.
 */
class HorizontalTabItem extends JPanel {
  private static final long serialVersionUID = 1L;

  private static final Color ACTIVE_BG = new Color(248, 249, 251);
  private static final Color INACTIVE_BG = new Color(218, 222, 228);
  private static final Color HOVER_BG = new Color(233, 236, 241);
  private static final Color ACTIVE_ACCENT = new Color(65, 115, 200);
  private static final Color BORDER_COLOR = new Color(175, 180, 188);
  private static final Color ACTIVE_TEXT = new Color(24, 26, 30);
  private static final Color INACTIVE_TEXT = new Color(72, 76, 84);
  private static final Color LOADING_DOT_COLOR = new Color(65, 115, 200);
  private static final Color CLOSE_ICON_COLOR = new Color(100, 105, 114);
  private static final Color CLOSE_HOVER_BG = new Color(0, 0, 0, 26);

  private final long tabId;
  private final TabController controller;
  private final HorizontalTabBar ownerBar;

  private final JLabel loadingLabel;
  private final JLabel titleLabel;
  private final CloseButton closeButton;

  private boolean active;
  private boolean loading;
  private boolean hovered;
  private String fullTitle = TabNode.DEFAULT_TITLE;
  private String urlText;

  HorizontalTabItem(final TabNode node, final TabController controller, final HorizontalTabBar ownerBar) {
    super(new BorderLayout(4, 0));
    this.tabId = node.getId();
    this.controller = controller;
    this.ownerBar = ownerBar;

    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 4));
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

    this.loadingLabel = new LoadingIndicator();
    this.loadingLabel.setVisible(false);

    this.titleLabel = new JLabel(TabNode.DEFAULT_TITLE);
    this.titleLabel.setOpaque(false);

    this.closeButton = new CloseButton();
    this.closeButton.setToolTipText("Close Tab");
    this.closeButton.getAccessibleContext().setAccessibleName("Close Tab");
    this.closeButton.addActionListener(e -> this.controller.closeTab(this.tabId));

    final JPanel left = new JPanel(new BorderLayout(4, 0));
    left.setOpaque(false);
    left.add(this.loadingLabel, BorderLayout.WEST);
    left.add(this.titleLabel, BorderLayout.CENTER);

    add(left, BorderLayout.CENTER);
    add(this.closeButton, BorderLayout.EAST);

    final MouseAdapter mouseHandler = new MouseAdapter() {
      @Override
      public void mousePressed(final MouseEvent e) {
        if (e.isPopupTrigger()) {
          showContextMenu(e);
        } else if (SwingUtilities.isLeftMouseButton(e)) {
          HorizontalTabItem.this.controller.selectTab(HorizontalTabItem.this.tabId);
        } else if (SwingUtilities.isMiddleMouseButton(e)) {
          HorizontalTabItem.this.controller.closeTab(HorizontalTabItem.this.tabId);
        }
      }

      @Override
      public void mouseReleased(final MouseEvent e) {
        if (e.isPopupTrigger()) {
          showContextMenu(e);
        }
      }

      @Override
      public void mouseEntered(final MouseEvent e) {
        hovered = true;
        repaint();
      }

      @Override
      public void mouseExited(final MouseEvent e) {
        hovered = false;
        repaint();
      }
    };
    addMouseListener(mouseHandler);
    this.titleLabel.addMouseListener(mouseHandler);
    this.loadingLabel.addMouseListener(mouseHandler);
    left.addMouseListener(mouseHandler);

    applyScaledFonts();
    updateFromNode(node);
  }

  long getTabId() {
    return this.tabId;
  }

  boolean isActive() {
    return this.active;
  }

  void setActive(final boolean active) {
    if (this.active != active) {
      this.active = active;
      applyScaledFonts();
      repaint();
    }
  }

  void updateFromNode(final TabNode node) {
    this.fullTitle = node.getDisplayTitle();
    final URL url = node.getCurrentUrl();
    this.urlText = url == null ? null : Urls.getNoRefForm(url);
    this.loading = node.isLoading();

    this.titleLabel.setText(this.fullTitle);
    this.loadingLabel.setVisible(this.loading);

    final String tip;
    if ((this.urlText != null) && !this.urlText.isBlank() && !this.urlText.equals(this.fullTitle)) {
      tip = this.fullTitle + " \u2014 " + this.urlText;
    } else {
      tip = this.fullTitle;
    }
    setToolTipText(tip);
    this.titleLabel.setToolTipText(tip);
    repaint();
  }

  @Override
  public void updateUI() {
    super.updateUI();
    if (this.titleLabel != null) {
      applyScaledFonts();
    }
    if (this.closeButton != null) {
      this.closeButton.updateMetrics();
    }
    if (this.loadingLabel != null) {
      this.loadingLabel.revalidate();
    }
    revalidate();
    repaint();
  }

  private void applyScaledFonts() {
    Font base = UIManager.getFont("Label.font");
    if (base == null) {
      base = UIManager.getFont("defaultFont");
    }
    if (base == null) {
      base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    }
    final Font font = this.active ? base.deriveFont(Font.BOLD) : base.deriveFont(Font.PLAIN);
    this.titleLabel.setFont(font);
    this.titleLabel.setForeground(this.active ? ACTIVE_TEXT : INACTIVE_TEXT);
  }

  private void showContextMenu(final MouseEvent e) {
    final JPopupMenu menu = new JPopupMenu();

    final JMenuItem newTab = new JMenuItem("New Tab");
    newTab.addActionListener(ev -> this.controller.openNewRootTab());
    menu.add(newTab);

    final JMenuItem newChildTab = new JMenuItem("New Child Tab");
    newChildTab.addActionListener(ev -> this.controller.openChildTab(this.tabId));
    menu.add(newChildTab);

    final JMenuItem duplicate = new JMenuItem("Duplicate Tab");
    duplicate.addActionListener(ev -> this.controller.duplicateTab(this.tabId));
    menu.add(duplicate);

    final JMenuItem reload = new JMenuItem("Reload Tab");
    reload.addActionListener(ev -> this.controller.reloadTab(this.tabId));
    menu.add(reload);

    menu.addSeparator();

    final JMenuItem close = new JMenuItem("Close Tab");
    close.addActionListener(ev -> this.controller.closeTab(this.tabId));
    menu.add(close);

    final JMenuItem closeOthers = new JMenuItem("Close Other Tabs");
    closeOthers.setEnabled(this.ownerBar.getDisplayedTabCount() > 1);
    closeOthers.addActionListener(ev -> this.controller.closeOtherTabs(this.tabId));
    menu.add(closeOthers);

    final JMenuItem closeAfter = new JMenuItem("Close Tabs to the Right");
    closeAfter.setEnabled(this.ownerBar.hasTabsAfter(this.tabId));
    closeAfter.addActionListener(ev -> this.controller.closeTabsAfter(this.tabId));
    menu.add(closeAfter);

    menu.show(e.getComponent(), e.getX(), e.getY());
  }

  @Override
  protected void paintComponent(final Graphics g) {
    final int w = getWidth();
    final int h = getHeight();
    if ((w <= 0) || (h <= 0)) {
      return;
    }
    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      if (this.active) {
        g2.setColor(ACTIVE_BG);
        g2.fillRect(0, 0, w, h);
        g2.setColor(ACTIVE_ACCENT);
        g2.fillRect(0, 0, w, 2);
      } else {
        g2.setColor(this.hovered ? HOVER_BG : INACTIVE_BG);
        g2.fillRect(0, 0, w, h);
        g2.setColor(BORDER_COLOR);
        g2.fillRect(0, h - 1, w, 1);
      }
      // Subtle right divider between tabs
      g2.setColor(BORDER_COLOR);
      g2.fillRect(w - 1, 3, 1, Math.max(0, h - 6));
    } finally {
      g2.dispose();
    }
    super.paintComponent(g);
  }

  JButton getCloseButton() {
    return this.closeButton;
  }

  private static final class LoadingIndicator extends JLabel {
    private static final long serialVersionUID = 1L;

    LoadingIndicator() {
      setOpaque(false);
    }

    private int indicatorSize() {
      final Font font = UIManager.getFont("Label.font");
      final int h = font != null ? getFontMetrics(font).getHeight() : 14;
      return Math.max(8, Math.min(16, Math.round(h * 0.55f)));
    }

    @Override
    public Dimension getPreferredSize() {
      final int s = indicatorSize();
      return new Dimension(s, s);
    }

    @Override
    public Dimension getMinimumSize() {
      return getPreferredSize();
    }

    @Override
    protected void paintComponent(final Graphics g) {
      final Graphics2D g2 = (Graphics2D) g.create();
      try {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        final int s = Math.min(getWidth(), getHeight());
        final int d = Math.max(4, s - 2);
        final int x = (getWidth() - d) / 2;
        final int y = (getHeight() - d) / 2;
        g2.setColor(LOADING_DOT_COLOR);
        g2.setStroke(new BasicStroke(1.75f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawArc(x, y, d, d, 30, 270);
      } finally {
        g2.dispose();
      }
    }
  }

  private static final class CloseButton extends JButton {
    private static final long serialVersionUID = 1L;
    private Dimension size;

    CloseButton() {
      setOpaque(false);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setFocusPainted(false);
      setRolloverEnabled(true);
      setMargin(new Insets(0, 0, 0, 0));
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      updateMetrics();
    }

    @Override
    public void updateUI() {
      setUI(new BasicButtonUI());
      updateMetrics();
    }

    void updateMetrics() {
      final Font font = UIManager.getFont("Label.font");
      final FontMetrics fm = font != null ? getFontMetrics(font) : null;
      final int h = fm != null ? fm.getHeight() : 14;
      final int s = Math.max(16, Math.round(h * 1.15f));
      this.size = new Dimension(s, s);
      revalidate();
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(this.size);
    }

    @Override
    public Dimension getMinimumSize() {
      return new Dimension(this.size);
    }

    @Override
    public Dimension getMaximumSize() {
      return new Dimension(this.size);
    }

    @Override
    protected void paintComponent(final Graphics g) {
      final int w = getWidth();
      final int h = getHeight();
      final Graphics2D g2 = (Graphics2D) g.create();
      try {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (getModel().isRollover() || getModel().isPressed()) {
          g2.setColor(CLOSE_HOVER_BG);
          g2.fillOval(1, 1, Math.max(2, w - 2), Math.max(2, h - 2));
        }
        final int pad = Math.max(4, Math.min(w, h) / 3);
        g2.setColor(CLOSE_ICON_COLOR);
        g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(pad, pad, w - pad, h - pad);
        g2.drawLine(w - pad, pad, pad, h - pad);
      } finally {
        g2.dispose();
      }
    }
  }
}
