package org.lobobrowser.js;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ServiceLoader;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.config.RhinoConfig;
import org.mozilla.javascript.config.RhinoPropertiesLoader;

@Tag("isolated")
class GngrRhinoPropertiesLoaderTest {

  @Test
  void serviceLoaderDiscoversCustomLoaderAndBypassesSystemDefaults() {
    boolean discovered = false;
    for (final RhinoPropertiesLoader loader : ServiceLoader.load(RhinoPropertiesLoader.class)) {
      if (loader instanceof GngrRhinoPropertiesLoader) {
        discovered = true;
      }
    }
    assertTrue(discovered, "Expected ServiceLoader to discover GngrRhinoPropertiesLoader");

    final String prev = System.getProperty("rhino.serialization.enabled");
    System.setProperty("rhino.serialization.enabled", "true");
    try {
      JavaScript.init();
      final boolean serializationEnabled = RhinoConfig.get("rhino.serialization.enabled", false);
      assertTrue(GngrRhinoPropertiesLoader.isLoaded(), "Expected RhinoConfig initialization to invoke GngrRhinoPropertiesLoader");
      assertFalse(serializationEnabled, "Expected RhinoConfig to ignore System properties when GngrRhinoPropertiesLoader is active");
    } finally {
      if (prev == null) {
        System.clearProperty("rhino.serialization.enabled");
      } else {
        System.setProperty("rhino.serialization.enabled", prev);
      }
    }
  }
}
