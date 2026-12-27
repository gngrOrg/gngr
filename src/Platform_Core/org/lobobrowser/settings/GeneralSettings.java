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
package org.lobobrowser.settings;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.security.GenericLocalPermission;
import org.lobobrowser.store.StorageManager;

/**
 * General browser settings. This is a singleton class with an instance obtained
 * by calling {@link #getInstance()}.
 */
public class GeneralSettings implements java.io.Serializable {
  private static final Logger logger = Logger.getLogger(GeneralSettings.class.getName());
  private static final String DEFAULT_STARTUP = "https://gngr.info";
  public static final UserAgentMode DEFAULT_USER_AGENT_MODE = UserAgentMode.EMPTY;
  public static final String DEFAULT_CUSTOM_USER_AGENT = "";
  private static final long serialVersionUID = 22574500070000402L;
  private static final GeneralSettings instance;

  private volatile Collection<String> startupURLs;
  private volatile java.awt.Rectangle initialWindowBounds;
  private volatile UserAgentMode userAgentMode = DEFAULT_USER_AGENT_MODE;
  private volatile String customUserAgent = DEFAULT_CUSTOM_USER_AGENT;

  static {
    GeneralSettings ins = null;
    try {
      ins = StorageManager.getInstance().retrieveSettings(GeneralSettings.class);
    } catch (final Exception err) {
      logger.log(Level.WARNING, "getInstance(): Unable to retrieve settings.", err);
    }
    if (ins == null) {
      ins = new GeneralSettings();
    }
    instance = ins;
  }

  /**
   * Gets the class singleton.
   */
  public static GeneralSettings getInstance() {
    final SecurityManager sm = System.getSecurityManager();
    if (sm != null) {
      sm.checkPermission(GenericLocalPermission.EXT_GENERIC);
    }
    return instance;
  }

  GeneralSettings() {
    // Only called if not persisted or from package-private unit tests
    this.restoreDefaults();
  }

  @SuppressWarnings("unchecked")
  private void readObject(final ObjectInputStream in) throws IOException, ClassNotFoundException {
    final ObjectInputStream.GetField fields = in.readFields();
    final Object rawStartupURLs = fields.get("startupURLs", null);
    if (rawStartupURLs instanceof Collection) {
      this.startupURLs = (Collection<String>) rawStartupURLs;
    } else {
      this.startupURLs = Collections.singletonList(DEFAULT_STARTUP);
    }
    final Object rawBounds = fields.get("initialWindowBounds", null);
    this.initialWindowBounds = (rawBounds instanceof java.awt.Rectangle)
        ? (java.awt.Rectangle) rawBounds
        : null;
    final Object rawMode = fields.get("userAgentMode", null);
    this.userAgentMode = (rawMode instanceof UserAgentMode)
        ? (UserAgentMode) rawMode
        : DEFAULT_USER_AGENT_MODE;
    final Object rawCustom = fields.get("customUserAgent", null);
    if ((rawCustom instanceof String) && isValidUserAgentHeaderValue((String) rawCustom)) {
      this.customUserAgent = (String) rawCustom;
    } else {
      this.customUserAgent = DEFAULT_CUSTOM_USER_AGENT;
    }
  }

  public void save() {
    try {
      this.saveChecked();
    } catch (final java.io.IOException ioe) {
      logger.log(Level.WARNING, "save(): Unable to save settings", ioe);
    }
  }

  public void restoreDefaults() {
    this.startupURLs = Collections.singletonList(DEFAULT_STARTUP);
    this.userAgentMode = DEFAULT_USER_AGENT_MODE;
    this.customUserAgent = DEFAULT_CUSTOM_USER_AGENT;
  }

  public static boolean isValidUserAgentHeaderValue(final String value) {
    if (value == null) {
      return false;
    }
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      if ((c != '\t') && ((c < 0x20) || (c > 0x7E))) {
        return false;
      }
    }
    return true;
  }

  public UserAgentMode getUserAgentMode() {
    final UserAgentMode mode = this.userAgentMode;
    return mode != null ? mode : DEFAULT_USER_AGENT_MODE;
  }

  public void setUserAgentMode(final UserAgentMode mode) {
    this.userAgentMode = mode != null ? mode : DEFAULT_USER_AGENT_MODE;
  }

  public String getCustomUserAgent() {
    final String custom = this.customUserAgent;
    return custom != null ? custom : DEFAULT_CUSTOM_USER_AGENT;
  }

  public void setCustomUserAgent(final String customUserAgent) {
    final String normalized = customUserAgent != null ? customUserAgent : DEFAULT_CUSTOM_USER_AGENT;
    if (!isValidUserAgentHeaderValue(normalized)) {
      throw new IllegalArgumentException("User-Agent value contains invalid HTTP header characters.");
    }
    this.customUserAgent = normalized;
  }

  public void saveChecked() throws java.io.IOException {
    StorageManager.getInstance().saveSettings(this.getClass().getSimpleName(), this);
  }

  /**
   * Gets URLs that the browser should open when it starts up.
   *
   * @see #setStartupURLs(String[])
   */
  public String[] getStartupURLs() {
    // Cannot return empty or null
    final Collection<String> urls = this.startupURLs;
    if ((urls == null) || (urls.size() == 0)) {
      return new String[] { DEFAULT_STARTUP };
    }
    return urls.toArray(new String[0]);
  }

  public void setStartupURLs(final String[] urls) {
    this.startupURLs = Arrays.asList(urls);
  }

  public java.awt.Rectangle getInitialWindowBounds() {
    final java.awt.Rectangle bounds = initialWindowBounds;
    if (bounds == null) {
      return java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    }
    if (bounds.width < 100) {
      bounds.width = 100;
    }
    if (bounds.height < 100) {
      bounds.height = 100;
    }
    return bounds;
  }

  public void setInitialWindowBounds(final java.awt.Rectangle initialWindowBounds) {
    this.initialWindowBounds = initialWindowBounds;
  }
}
