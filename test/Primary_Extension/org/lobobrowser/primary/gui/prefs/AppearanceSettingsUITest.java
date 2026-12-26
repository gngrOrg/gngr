package org.lobobrowser.primary.gui.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.primary.gui.ValidationException;
import org.lobobrowser.settings.AppearanceSettings;

@Tag("gui")
class AppearanceSettingsUITest {

  @AfterEach
  void resetSettings() {
    AppearanceSettings.getInstance().restoreDefaults();
    AppearanceSettings.getInstance().save();
  }

  @Test
  void loadSaveValidateAndRestoreDefaultsWorkCorrectly() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      AppearanceSettings.getInstance().setContentFontScale(1.25f);
      AppearanceSettings.getInstance().setMinContentFontSize(18);
      AppearanceSettings.getInstance().setUiFontScale(1.10f);

      final AppearanceSettingsUI ui = new AppearanceSettingsUI();
      assertEquals(125, ui.getDisplayedContentFontScalePercent());
      assertEquals(18, ui.getDisplayedMinContentFontSize());
      assertEquals(110, ui.getDisplayedUiFontScalePercent());

      ui.setContentFontScaleTextForTest("150");
      ui.setMinContentFontSizeTextForTest("0");
      ui.setUiFontScaleTextForTest("130");
      try {
        ui.save();
      } catch (final ValidationException e) {
        throw new AssertionError(e);
      }
      assertEquals(1.50f, AppearanceSettings.getInstance().getContentFontScale(), 0.0001f);
      assertEquals(0, AppearanceSettings.getInstance().getMinContentFontSize());
      assertEquals(1.30f, AppearanceSettings.getInstance().getUiFontScale(), 0.0001f);

      ui.setMinContentFontSizeTextForTest("72");
      try {
        ui.save();
      } catch (final ValidationException e) {
        throw new AssertionError(e);
      }
      assertEquals(72, AppearanceSettings.getInstance().getMinContentFontSize());

      // Validation failures must not partially mutate settings
      ui.setContentFontScaleTextForTest("180");
      ui.setMinContentFontSizeTextForTest("-1");
      ui.setUiFontScaleTextForTest("140");
      assertThrows(ValidationException.class, ui::save);
      assertEquals(1.50f, AppearanceSettings.getInstance().getContentFontScale(), 0.0001f);
      assertEquals(72, AppearanceSettings.getInstance().getMinContentFontSize());
      assertEquals(1.30f, AppearanceSettings.getInstance().getUiFontScale(), 0.0001f);

      ui.setMinContentFontSizeTextForTest("73");
      assertThrows(ValidationException.class, ui::save);

      ui.setMinContentFontSizeTextForTest("abc");
      assertThrows(ValidationException.class, ui::save);

      ui.setMinContentFontSizeTextForTest("16");
      ui.setContentFontScaleTextForTest("40");
      assertThrows(ValidationException.class, ui::save);

      ui.setContentFontScaleTextForTest("abc");
      assertThrows(ValidationException.class, ui::save);

      ui.setContentFontScaleTextForTest("301");
      assertThrows(ValidationException.class, ui::save);

      ui.restoreDefaults();
      assertEquals(100, ui.getDisplayedContentFontScalePercent());
      assertEquals(14, ui.getDisplayedMinContentFontSize());
      assertEquals(100, ui.getDisplayedUiFontScalePercent());
      assertEquals(1.00f, AppearanceSettings.getInstance().getContentFontScale(), 0.0001f);
      assertEquals(14, AppearanceSettings.getInstance().getMinContentFontSize());
      assertEquals(1.00f, AppearanceSettings.getInstance().getUiFontScale(), 0.0001f);
    });
  }
}
