package org.lobobrowser.js;

import org.mozilla.javascript.config.RhinoProperties;
import org.mozilla.javascript.config.RhinoPropertiesLoader;

/**
 * Minimal {@link RhinoPropertiesLoader} registered for Rhino 1.9.2 so
 * {@code RhinoProperties.init()} skips {@code loadDefaults()}, which would
 * otherwise scan the working directory for config files and read all
 * environment variables and system properties under {@code LocalSecurityManager}.
 */
public class GngrRhinoPropertiesLoader implements RhinoPropertiesLoader {
  private static volatile boolean loaded = false;

  public GngrRhinoPropertiesLoader() {
  }

  static boolean isLoaded() {
    return loaded;
  }

  @Override
  public void load(final RhinoProperties properties) {
    loaded = true;
    // Intentionally leave properties empty so Rhino uses built-in defaults.
  }
}
