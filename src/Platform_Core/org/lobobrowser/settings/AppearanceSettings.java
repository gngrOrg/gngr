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
package org.lobobrowser.settings;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.security.GenericLocalPermission;
import org.lobobrowser.store.StorageManager;
import org.lobobrowser.ua.UserAgentContext;

/**
 * Appearance settings including web content and browser UI font scaling factors
 * and the web content minimum rendered font size.
 */
public class AppearanceSettings implements Serializable {
  private static final Logger logger = Logger.getLogger(AppearanceSettings.class.getName());
  private static final long serialVersionUID = 1L;

  public static final float DEFAULT_FONT_SCALE = 1.0f;
  public static final float MIN_FONT_SCALE = 0.50f;
  public static final float MAX_FONT_SCALE = 3.00f;
  public static final int DEFAULT_FONT_SCALE_PERCENT = 100;
  public static final int MIN_FONT_SCALE_PERCENT = 50;
  public static final int MAX_FONT_SCALE_PERCENT = 300;
  public static final float CONTENT_SCALE_STEP = 0.10f;
  public static final int SPINNER_STEP_PERCENT = 5;
  public static final int DEFAULT_MIN_CONTENT_FONT_SIZE = UserAgentContext.DEFAULT_MINIMUM_FONT_SIZE;
  public static final int MIN_CONTENT_FONT_SIZE = 0;
  public static final int MAX_CONTENT_FONT_SIZE = 72;
  public static final int MIN_FONT_SIZE_SPINNER_STEP = 1;
  public static final TabBarPlacement DEFAULT_TAB_BAR_PLACEMENT = TabBarPlacement.TOP;

  private static final AppearanceSettings instance;

  static {
    AppearanceSettings ins = null;
    try {
      ins = StorageManager.getInstance().retrieveSettings(AppearanceSettings.class);
    } catch (final Exception err) {
      logger.log(Level.WARNING, "getInstance(): Unable to retrieve settings.", err);
    }
    if (ins == null) {
      ins = new AppearanceSettings();
    }
    instance = ins;
  }

  private volatile float contentFontScale = DEFAULT_FONT_SCALE;
  private volatile float uiFontScale = DEFAULT_FONT_SCALE;
  private volatile int minContentFontSize = DEFAULT_MIN_CONTENT_FONT_SIZE;
  private volatile TabBarPlacement tabBarPlacement = DEFAULT_TAB_BAR_PLACEMENT;

  private transient CopyOnWriteArrayList<Runnable> contentFontScaleListeners = new CopyOnWriteArrayList<>();
  private transient CopyOnWriteArrayList<Runnable> uiFontScaleListeners = new CopyOnWriteArrayList<>();
  private transient CopyOnWriteArrayList<Runnable> minContentFontSizeListeners = new CopyOnWriteArrayList<>();
  private transient CopyOnWriteArrayList<Runnable> tabBarPlacementListeners = new CopyOnWriteArrayList<>();

  /**
   * Package-private constructor for isolated unit tests and default initialization.
   */
  AppearanceSettings() {
    this.contentFontScale = DEFAULT_FONT_SCALE;
    this.uiFontScale = DEFAULT_FONT_SCALE;
    this.minContentFontSize = DEFAULT_MIN_CONTENT_FONT_SIZE;
    this.tabBarPlacement = DEFAULT_TAB_BAR_PLACEMENT;
  }

  /**
   * Gets the singleton {@link AppearanceSettings} instance.
   */
  public static AppearanceSettings getInstance() {
    final SecurityManager sm = System.getSecurityManager();
    if (sm != null) {
      sm.checkPermission(GenericLocalPermission.EXT_GENERIC);
    }
    return instance;
  }

  private void readObject(final ObjectInputStream in) throws IOException, ClassNotFoundException {
    final ObjectInputStream.GetField fields = in.readFields();
    this.contentFontScale = clampFontScale(fields.get("contentFontScale", DEFAULT_FONT_SCALE));
    this.uiFontScale = clampFontScale(fields.get("uiFontScale", DEFAULT_FONT_SCALE));
    this.minContentFontSize = clampMinContentFontSize(
        fields.get("minContentFontSize", DEFAULT_MIN_CONTENT_FONT_SIZE));
    final Object placement = fields.get("tabBarPlacement", DEFAULT_TAB_BAR_PLACEMENT);
    this.tabBarPlacement = placement instanceof TabBarPlacement ? (TabBarPlacement) placement : DEFAULT_TAB_BAR_PLACEMENT;
    this.contentFontScaleListeners = new CopyOnWriteArrayList<>();
    this.uiFontScaleListeners = new CopyOnWriteArrayList<>();
    this.minContentFontSizeListeners = new CopyOnWriteArrayList<>();
    this.tabBarPlacementListeners = new CopyOnWriteArrayList<>();
  }

  /**
   * Normalizes a font scale factor into {@code [0.50, 3.00]} rounded to whole percent precision.
   * Non-finite or non-positive values revert to {@link #DEFAULT_FONT_SCALE}.
   */
  public static float clampFontScale(final float scale) {
    if (!Float.isFinite(scale) || (scale <= 0.0f)) {
      return DEFAULT_FONT_SCALE;
    }
    final float clamped = Math.max(MIN_FONT_SCALE, Math.min(MAX_FONT_SCALE, scale));
    return Math.round(clamped * 100.0f) / 100.0f;
  }

  public static float percentToScale(final int percent) {
    return clampFontScale(percent / 100.0f);
  }

  public static int scaleToPercent(final float scale) {
    return Math.round(clampFontScale(scale) * 100.0f);
  }

  public float getContentFontScale() {
    return this.contentFontScale;
  }

  public void setContentFontScale(final float scale) {
    final float next = clampFontScale(scale);
    final float prev;
    synchronized (this) {
      prev = this.contentFontScale;
      if (Float.compare(prev, next) == 0) {
        return;
      }
      this.contentFontScale = next;
    }
    notifyListeners(this.contentFontScaleListeners);
  }

  public float getUiFontScale() {
    return this.uiFontScale;
  }

  public void setUiFontScale(final float scale) {
    final float next = clampFontScale(scale);
    final float prev;
    synchronized (this) {
      prev = this.uiFontScale;
      if (Float.compare(prev, next) == 0) {
        return;
      }
      this.uiFontScale = next;
    }
    notifyListeners(this.uiFontScaleListeners);
  }

  public float stepContentFontScale(final float delta) {
    final float next;
    final boolean changed;
    synchronized (this) {
      final float prev = this.contentFontScale;
      next = clampFontScale(prev + delta);
      changed = Float.compare(prev, next) != 0;
      if (changed) {
        this.contentFontScale = next;
      }
    }
    if (changed) {
      notifyListeners(this.contentFontScaleListeners);
    }
    return next;
  }

  /**
   * Clamps a minimum content font size in pixels into {@code [0, 72]}.
   * A value of {@code 0} disables the minimum font size floor.
   */
  public static int clampMinContentFontSize(final int sizePx) {
    return Math.max(MIN_CONTENT_FONT_SIZE, Math.min(MAX_CONTENT_FONT_SIZE, sizePx));
  }

  public int getMinContentFontSize() {
    return this.minContentFontSize;
  }

  public void setMinContentFontSize(final int sizePx) {
    final int next = clampMinContentFontSize(sizePx);
    synchronized (this) {
      if (this.minContentFontSize == next) {
        return;
      }
      this.minContentFontSize = next;
    }
    notifyListeners(this.minContentFontSizeListeners);
  }

  public float resetContentFontScale() {
    setContentFontScale(DEFAULT_FONT_SCALE);
    return DEFAULT_FONT_SCALE;
  }

  public void restoreDefaults() {
    setContentFontScale(DEFAULT_FONT_SCALE);
    setUiFontScale(DEFAULT_FONT_SCALE);
    setMinContentFontSize(DEFAULT_MIN_CONTENT_FONT_SIZE);
    setTabBarPlacement(DEFAULT_TAB_BAR_PLACEMENT);
  }

  public TabBarPlacement getTabBarPlacement() {
    final TabBarPlacement p = this.tabBarPlacement;
    return p != null ? p : DEFAULT_TAB_BAR_PLACEMENT;
  }

  public void setTabBarPlacement(final TabBarPlacement placement) {
    final TabBarPlacement next = placement != null ? placement : DEFAULT_TAB_BAR_PLACEMENT;
    synchronized (this) {
      if (this.tabBarPlacement == next) {
        return;
      }
      this.tabBarPlacement = next;
    }
    notifyListeners(this.tabBarPlacementListeners);
  }

  public void addTabBarPlacementListener(final Runnable listener) {
    if (listener != null) {
      this.tabBarPlacementListeners.addIfAbsent(listener);
    }
  }

  public void removeTabBarPlacementListener(final Runnable listener) {
    if (listener != null) {
      this.tabBarPlacementListeners.remove(listener);
    }
  }

  public void save() {
    try {
      this.saveChecked();
    } catch (final IOException ioe) {
      logger.log(Level.WARNING, "save(): Unable to save settings", ioe);
    }
  }

  public void saveChecked() throws IOException {
    StorageManager.getInstance().saveSettings(this.getClass().getSimpleName(), this);
  }

  public void addContentFontScaleListener(final Runnable listener) {
    if (listener != null) {
      this.contentFontScaleListeners.addIfAbsent(listener);
    }
  }

  public void removeContentFontScaleListener(final Runnable listener) {
    if (listener != null) {
      this.contentFontScaleListeners.remove(listener);
    }
  }

  public void addUiFontScaleListener(final Runnable listener) {
    if (listener != null) {
      this.uiFontScaleListeners.addIfAbsent(listener);
    }
  }

  public void removeUiFontScaleListener(final Runnable listener) {
    if (listener != null) {
      this.uiFontScaleListeners.remove(listener);
    }
  }

  public void addMinContentFontSizeListener(final Runnable listener) {
    if (listener != null) {
      this.minContentFontSizeListeners.addIfAbsent(listener);
    }
  }

  public void removeMinContentFontSizeListener(final Runnable listener) {
    if (listener != null) {
      this.minContentFontSizeListeners.remove(listener);
    }
  }

  private static void notifyListeners(final CopyOnWriteArrayList<Runnable> listeners) {
    if (listeners == null) {
      return;
    }
    for (final Runnable listener : listeners) {
      try {
        listener.run();
      } catch (final Exception err) {
        logger.log(Level.WARNING, "Appearance settings listener threw an exception", err);
      }
    }
  }
}
