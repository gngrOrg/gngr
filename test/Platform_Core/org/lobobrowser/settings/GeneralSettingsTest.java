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
package org.lobobrowser.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GeneralSettingsTest {

  @Test
  void defaultsToEmptyUserAgent() {
    final GeneralSettings settings = new GeneralSettings();
    assertEquals(UserAgentMode.EMPTY, settings.getUserAgentMode());
    assertEquals("", settings.getCustomUserAgent());
  }

  @Test
  void settersGettersAndRestoreDefaultsWork() {
    final GeneralSettings settings = new GeneralSettings();
    settings.setUserAgentMode(UserAgentMode.CUSTOM);
    settings.setCustomUserAgent("CustomUA/1.0 (Test)");
    assertEquals(UserAgentMode.CUSTOM, settings.getUserAgentMode());
    assertEquals("CustomUA/1.0 (Test)", settings.getCustomUserAgent());

    settings.setUserAgentMode(null);
    assertEquals(UserAgentMode.EMPTY, settings.getUserAgentMode());

    settings.setCustomUserAgent(null);
    assertEquals("", settings.getCustomUserAgent());

    settings.setUserAgentMode(UserAgentMode.GNGR_VERSION);
    settings.setCustomUserAgent("Another/2.0");
    settings.restoreDefaults();
    assertEquals(UserAgentMode.EMPTY, settings.getUserAgentMode());
    assertEquals("", settings.getCustomUserAgent());
  }

  @ParameterizedTest
  @ValueSource(strings = { "", "gngr.info/0", "Mozilla/5.0 (X11; Linux)", "a\tb", " ~" })
  void acceptsValidUserAgentHeaderValues(final String value) {
    assertTrue(GeneralSettings.isValidUserAgentHeaderValue(value));
  }

  @ParameterizedTest
  @ValueSource(strings = { "bad\rvalue", "bad\nvalue", "bad\u0000value", "bad\u007Fvalue", "caf\u00E9" })
  void rejectsInvalidUserAgentHeaderValues(final String value) {
    assertFalse(GeneralSettings.isValidUserAgentHeaderValue(value));
  }

  @Test
  void rejectsNullHeaderValue() {
    assertFalse(GeneralSettings.isValidUserAgentHeaderValue(null));
  }

  @Test
  void setCustomUserAgentThrowsOnInvalidCharacters() {
    final GeneralSettings settings = new GeneralSettings();
    settings.setCustomUserAgent("Valid/1.0");
    assertThrows(IllegalArgumentException.class, () -> settings.setCustomUserAgent("Bad\r\nHeader"));
    assertThrows(IllegalArgumentException.class, () -> settings.setCustomUserAgent("NonAscii\u00E9"));
    assertEquals("Valid/1.0", settings.getCustomUserAgent());
  }
}
