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
package org.lobobrowser.primary.gui.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.primary.gui.ValidationException;
import org.lobobrowser.request.UserAgentImpl;
import org.lobobrowser.settings.GeneralSettings;
import org.lobobrowser.settings.UserAgentMode;

@Tag("gui")
class GeneralSettingsUITest {

  @AfterEach
  void resetSettings() {
    GeneralSettings.getInstance().restoreDefaults();
    GeneralSettings.getInstance().save();
  }

  @Test
  void loadToggleValidateSaveAndRestoreDefaultsWork() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      final GeneralSettings settings = GeneralSettings.getInstance();
      settings.restoreDefaults();

      final GeneralSettingsUI ui = new GeneralSettingsUI();
      assertEquals(UserAgentMode.EMPTY, ui.getSelectedUserAgentModeForTest());
      assertFalse(ui.isCustomUserAgentFieldEnabledForTest());
      assertEquals(UserAgentImpl.getInstance().getGngrVersionUserAgent(), ui.getGngrVersionRadioTextForTest());

      // Toggle to Custom -> field enabled, enter value, toggle away -> text preserved & field disabled
      ui.selectUserAgentModeForTest(UserAgentMode.CUSTOM);
      assertTrue(ui.isCustomUserAgentFieldEnabledForTest());
      ui.setCustomUserAgentTextForTest("MyBrowser/3.0");

      ui.selectUserAgentModeForTest(UserAgentMode.NONE);
      assertFalse(ui.isCustomUserAgentFieldEnabledForTest());
      assertEquals("MyBrowser/3.0", ui.getCustomUserAgentTextForTest());

      try {
        ui.save();
      } catch (final ValidationException e) {
        throw new AssertionError(e);
      }
      assertEquals(UserAgentMode.NONE, settings.getUserAgentMode());
      assertEquals("MyBrowser/3.0", settings.getCustomUserAgent());

      // Save GNGR_VERSION mode
      ui.selectUserAgentModeForTest(UserAgentMode.GNGR_VERSION);
      assertFalse(ui.isCustomUserAgentFieldEnabledForTest());
      try {
        ui.save();
      } catch (final ValidationException e) {
        throw new AssertionError(e);
      }
      assertEquals(UserAgentMode.GNGR_VERSION, settings.getUserAgentMode());

      // Validation errors for Custom must not mutate settings
      ui.selectUserAgentModeForTest(UserAgentMode.CUSTOM);
      ui.setCustomUserAgentTextForTest("   ");
      assertThrows(ValidationException.class, ui::save);
      assertEquals(UserAgentMode.GNGR_VERSION, settings.getUserAgentMode());
      assertEquals("MyBrowser/3.0", settings.getCustomUserAgent());

      ui.setCustomUserAgentTextForTest("Bad\u00E9Agent");
      assertThrows(ValidationException.class, ui::save);
      assertEquals(UserAgentMode.GNGR_VERSION, settings.getUserAgentMode());
      assertEquals("MyBrowser/3.0", settings.getCustomUserAgent());

      // Valid Custom saves
      ui.setCustomUserAgentTextForTest("CustomBrowser/4.2 (Test)");
      try {
        ui.save();
      } catch (final ValidationException e) {
        throw new AssertionError(e);
      }
      assertEquals(UserAgentMode.CUSTOM, settings.getUserAgentMode());
      assertEquals("CustomBrowser/4.2 (Test)", settings.getCustomUserAgent());

      // Restore defaults resets UI and settings
      ui.restoreDefaults();
      assertEquals(UserAgentMode.EMPTY, ui.getSelectedUserAgentModeForTest());
      assertFalse(ui.isCustomUserAgentFieldEnabledForTest());
      assertEquals("", ui.getCustomUserAgentTextForTest());
      assertEquals(UserAgentMode.EMPTY, settings.getUserAgentMode());
      assertEquals("", settings.getCustomUserAgent());
    });
  }
}
