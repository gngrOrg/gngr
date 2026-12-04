/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngr authors

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    version 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.ComboBoxEditor;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JPopupMenu;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.UIManager.LookAndFeelInfo;
import javax.swing.plaf.FontUIResource;

import org.lobobrowser.settings.AppearanceSettings;

/**
 * Installs the browser Swing Look & Feel and applies runtime UI font scaling
 * across chrome components without altering web content inside {@link FramePanel}.
 */
public final class UiFontScaler {
  private static final Logger logger = Logger.getLogger(UiFontScaler.class.getName());

  private static volatile float currentUiFontScale = AppearanceSettings.DEFAULT_FONT_SCALE;
  private static String activeLafClassName;
  private static boolean isNimbus;
  private static Font baseDefaultFont;
  private static boolean listenerRegistered = false;

  private UiFontScaler() {
  }

  /**
   * Initializes Nimbus (falling back to the System L&F), captures the 1.0x
   * baseline fonts, applies {@code initialUiScale}, and listens for future UI
   * scale changes in {@link AppearanceSettings}.
   */
  public static synchronized void initializeLookAndFeel(final float initialUiScale) throws Exception {
    boolean nimbusApplied = false;
    try {
      for (final LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
        if ("Nimbus".equals(info.getName())) {
          UIManager.setLookAndFeel(info.getClassName());
          nimbusApplied = true;
          break;
        }
      }
    } catch (final Exception e) {
      e.printStackTrace();
    }

    if (!nimbusApplied) {
      UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
    }

    captureActiveLafBaseline();

    final float clamped = AppearanceSettings.clampFontScale(initialUiScale);
    if (Float.compare(clamped, AppearanceSettings.DEFAULT_FONT_SCALE) != 0) {
      applyLookAndFeelFontScale(clamped);
    }
    currentUiFontScale = clamped;

    if (!listenerRegistered) {
      listenerRegistered = true;
      final AppearanceSettings settings = AppearanceSettings.getInstance();
      settings.addUiFontScaleListener(() -> applyUiFontScale(settings.getUiFontScale()));
    }
  }

  private static void captureActiveLafBaseline() {
    final LookAndFeel laf = UIManager.getLookAndFeel();
    if (laf != null) {
      activeLafClassName = laf.getClass().getName();
      isNimbus = "Nimbus".equals(laf.getName());
    } else {
      activeLafClassName = UIManager.getSystemLookAndFeelClassName();
      isNimbus = false;
    }
    final UIDefaults defaults = UIManager.getLookAndFeelDefaults();
    Font baseline = defaults.getFont("defaultFont");
    if (baseline == null) {
      baseline = defaults.getFont("Label.font");
    }
    if (baseline == null) {
      baseline = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    }
    baseDefaultFont = baseline;
  }

  public static float getCurrentUiFontScale() {
    return currentUiFontScale;
  }

  /**
   * Applies the given UI font scale to Look & Feel defaults and refreshes all
   * open browser chrome windows on the Swing EDT.
   */
  public static void applyUiFontScale(final float scale) {
    if (SwingUtilities.isEventDispatchThread()) {
      applyUiFontScaleOnEdt(scale);
    } else {
      SwingUtilities.invokeLater(() -> applyUiFontScaleOnEdt(scale));
    }
  }

  private static synchronized void applyUiFontScaleOnEdt(final float rawScale) {
    final float clamped = AppearanceSettings.clampFontScale(rawScale);
    if (activeLafClassName == null) {
      captureActiveLafBaseline();
    }

    try {
      // Re-installing the L&F clears Nimbus's internal SynthStyle cache and
      // restores clean 1.0x baseline defaults for any L&F before scaling.
      UIManager.setLookAndFeel(activeLafClassName);
    } catch (final Exception err) {
      logger.log(Level.WARNING, "Unable to reset LookAndFeel for UI font scaling", err);
    }

    if (Float.compare(clamped, AppearanceSettings.DEFAULT_FONT_SCALE) != 0) {
      applyLookAndFeelFontScale(clamped);
    }
    currentUiFontScale = clamped;

    for (final Window window : Window.getWindows()) {
      if (window.isDisplayable()) {
        updateChromeTreeUI(window);
        window.revalidate();
        window.repaint();
      }
    }
  }

  private static void applyLookAndFeelFontScale(final float scale) {
    final UIDefaults defaults = UIManager.getLookAndFeelDefaults();
    if (isNimbus && (baseDefaultFont != null)) {
      final FontUIResource scaledDefault = new FontUIResource(
          baseDefaultFont.deriveFont(baseDefaultFont.getSize2D() * scale));
      defaults.put("defaultFont", scaledDefault);
    }

    // Iterate entry values directly without calling defaults.get(key) so
    // Nimbus DerivedFont ActiveValues are not evaluated prematurely.
    final List<Map.Entry<Object, Object>> fontEntries = new ArrayList<>();
    for (final Map.Entry<Object, Object> entry : defaults.entrySet()) {
      final Object key = entry.getKey();
      final Object value = entry.getValue();
      if ((value instanceof Font) && !(isNimbus && "defaultFont".equals(key))) {
        fontEntries.add(entry);
      }
    }
    for (final Map.Entry<Object, Object> entry : fontEntries) {
      final Font f = (Font) entry.getValue();
      defaults.put(entry.getKey(), new FontUIResource(f.deriveFont(f.getSize2D() * scale)));
    }
  }

  /**
   * Updates Swing component UI delegates recursively across browser chrome
   * while stopping at {@link FramePanel} so web content and embedded HTML form
   * widgets remain untouched.
   */
  static void updateChromeTreeUI(final Component root) {
    if ((root == null) || (root instanceof FramePanel)) {
      return;
    }
    if (root instanceof JComponent) {
      ((JComponent) root).updateUI();
    }
    if (root instanceof JMenu) {
      final JMenu menu = (JMenu) root;
      final JPopupMenu popup = menu.getPopupMenu();
      if (popup != null) {
        updateChromeTreeUI(popup);
      }
      final Component[] menuComponents = menu.getMenuComponents();
      if (menuComponents != null) {
        for (final Component child : menuComponents) {
          updateChromeTreeUI(child);
        }
      }
    } else {
      if (root instanceof JComboBox) {
        final JComboBox<?> combo = (JComboBox<?>) root;
        final ComboBoxEditor editor = combo.getEditor();
        if (combo.isEditable() && (editor != null)) {
          updateChromeTreeUI(editor.getEditorComponent());
        }
      }
      if (root instanceof Container) {
        final Component[] children = ((Container) root).getComponents();
        if (children != null) {
          for (final Component child : children) {
            updateChromeTreeUI(child);
          }
        }
      }
    }
    root.invalidate();
  }

  /**
   * Computes a preferred size for single-row chrome bars (address/status/toolbar)
   * that preserves {@code baseHeight} at 100% UI scale and expands cleanly for
   * larger UI fonts without clipping.
   */
  static Dimension computeChromeBarPreferredSize(final Container bar, final int baseHeight) {
    final float scale = Math.max(1.0f, currentUiFontScale);
    final int scaledBaseHeight = Math.round(baseHeight * scale);
    int maxChildHeight = 0;
    final int count = bar.getComponentCount();
    for (int i = 0; i < count; i++) {
      Component child = bar.getComponent(i);
      if ((child instanceof FillerComponent) && (((Container) child).getComponentCount() > 0)) {
        // FillerComponent overrides preferred size to (0,0), so measure its wrapped component.
        child = ((Container) child).getComponent(0);
      }
      final Dimension pref = child.getPreferredSize();
      if ((pref != null) && (pref.height > maxChildHeight)) {
        maxChildHeight = pref.height;
      }
    }
    final Insets insets = bar.getInsets();
    final int insetsHeight = insets != null ? (insets.top + insets.bottom) : 0;
    final int contentHeight = maxChildHeight > 0 ? (maxChildHeight + insetsHeight + 4) : scaledBaseHeight;
    return new Dimension(1, Math.max(scaledBaseHeight, contentHeight));
  }
}
