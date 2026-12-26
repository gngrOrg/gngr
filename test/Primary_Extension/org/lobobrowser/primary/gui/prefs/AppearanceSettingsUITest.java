package org.lobobrowser.primary.gui.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Container;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UIManager.LookAndFeelInfo;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.UiFontScaler;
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

  @Test
  void appearanceTabWrapsDescriptionWithoutSpuriousScrollbarsAndScrollsWhenVeryNarrow() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        for (final LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
          if ("Nimbus".equals(info.getName())) {
            UIManager.setLookAndFeel(info.getClassName());
            break;
          }
        }
      } catch (final Exception e) {
        throw new AssertionError("Failed to install Nimbus LAF", e);
      }

      final PreferencesDialog dialog = new PreferencesDialog(null);
      try {
        dialog.setSize(600, 400);
        dialog.addNotify();

        final Container contentPane = dialog.getContentPane();
        final JPanel rightPanel = (JPanel) contentPane.getComponent(1);
        final JScrollPane scrollPane = (JScrollPane) rightPanel.getComponent(0);
        final JViewport viewport = scrollPane.getViewport();
        final PreferencesPanel prefsPanel = (PreferencesPanel) viewport.getView();

        final AppearanceSettingsUI ui = new AppearanceSettingsUI();
        prefsPanel.setSettingsUI(ui);
        dialog.validate();
        dialog.doLayout();
        dialog.validate();

        assertFalse(scrollPane.getHorizontalScrollBar().isVisible(),
            "Expected no horizontal scrollbar at 600x400");
        assertFalse(scrollPane.getVerticalScrollBar().isVisible(),
            "Expected no vertical scrollbar at 600x400");

        final int extentWidth = viewport.getExtentSize().width;
        final int extentHeight = viewport.getExtentSize().height;
        assertTrue(ui.getWidth() <= extentWidth,
            "UI width " + ui.getWidth() + " should fit inside viewport extent " + extentWidth);

        final JLabel infoLabel = ui.getInfoLabelForTest();
        assertTrue(infoLabel.getWidth() <= extentWidth,
            "Info label width " + infoLabel.getWidth() + " should fit inside viewport extent " + extentWidth);
        assertTrue(infoLabel.getHeight() > 0, "Info label should have positive height");
        assertTrue(infoLabel.getY() + infoLabel.getHeight() <= ui.getHeight(),
            "Info label bottom should fit inside AppearanceSettingsUI");
        assertTrue(infoLabel.getY() + infoLabel.getHeight() <= extentHeight,
            "Info label bottom should fit inside viewport extent height");

        final View view = (View) infoLabel.getClientProperty(BasicHTML.propertyKey);
        if (view != null) {
          final int wrappedHeight = (int) Math.ceil(view.getPreferredSpan(View.Y_AXIS));
          assertTrue(infoLabel.getHeight() >= wrappedHeight,
              "Info label height " + infoLabel.getHeight() + " should fit wrapped HTML height " + wrappedHeight);
        }

        // Shrinking narrower than the group box minimum width should enable horizontal scrolling.
        dialog.setSize(320, 400);
        dialog.validate();
        dialog.doLayout();
        dialog.validate();
        assertTrue(scrollPane.getHorizontalScrollBar().isVisible(),
            "Expected horizontal scrollbar when viewport is narrower than controls minimum width");
      } finally {
        dialog.dispose();
      }
    });
  }

  @Test
  void allPreferencesTabsFitCleanlyAtDefaultAndScaledSizes() throws Exception {
    final float originalScale = UiFontScaler.getCurrentUiFontScale();
    try {
      for (final float scale : new float[] { 1.0f, 1.25f }) {
        UiFontScaler.initializeLookAndFeel(scale);
        UiFontScaler.applyUiFontScale(scale);
        SwingUtilities.invokeAndWait(() -> {
          final PreferencesDialog dialog = new PreferencesDialog(null);
          try {
            final int width = Math.round(600 * Math.max(1.0f, scale));
            final int height = Math.round(400 * Math.max(1.0f, scale));
            dialog.setSize(width, height);
            dialog.addNotify();

            final Container contentPane = dialog.getContentPane();
            final JPanel rightPanel = (JPanel) contentPane.getComponent(1);
            final JScrollPane scrollPane = (JScrollPane) rightPanel.getComponent(0);
            final JViewport viewport = scrollPane.getViewport();
            final PreferencesPanel prefsPanel = (PreferencesPanel) viewport.getView();
            final java.awt.Insets panelInsets = prefsPanel.getInsets();
            final int horizontalInsets = panelInsets.left + panelInsets.right;

            // General tab
            final GeneralSettingsUI generalUI = new GeneralSettingsUI();
            prefsPanel.setSettingsUI(generalUI);
            dialog.validate();
            dialog.doLayout();
            dialog.validate();
            assertFalse(scrollPane.getHorizontalScrollBar().isVisible(),
                "General tab should have no horizontal scrollbar at scale " + scale);
            assertFalse(scrollPane.getVerticalScrollBar().isVisible(),
                "General tab should have no vertical scrollbar at scale " + scale);
            final JLabel noteLabel = generalUI.getNoteLabelForTest();
            assertEquals(0, noteLabel.getX(),
                "General tab note should start flush left at scale " + scale);
            assertEquals(generalUI.getWidth(), noteLabel.getWidth(),
                "General tab note should span full tab width at scale " + scale);
            final View noteView = (View) noteLabel.getClientProperty(BasicHTML.propertyKey);
            if (noteView != null) {
              final int wrappedHeight = (int) Math.ceil(noteView.getPreferredSpan(View.Y_AXIS));
              assertTrue(noteLabel.getHeight() >= wrappedHeight,
                  "General tab note height " + noteLabel.getHeight()
                      + " should fit wrapped HTML height " + wrappedHeight);
            }
            assertTrue(noteLabel.getY() + noteLabel.getHeight() <= viewport.getExtentSize().height,
                "General tab note should fit vertically inside viewport at scale " + scale);

            // Connection tab
            final ConnectionSettingsUI connectionUI = new ConnectionSettingsUI();
            prefsPanel.setSettingsUI(connectionUI);
            dialog.validate();
            dialog.doLayout();
            dialog.validate();
            assertFalse(scrollPane.getHorizontalScrollBar().isVisible(),
                "Connection tab should have no horizontal scrollbar at scale " + scale);
            assertFalse(scrollPane.getVerticalScrollBar().isVisible(),
                "Connection tab should have no vertical scrollbar at scale " + scale);
            assertTrue(connectionUI.getPreferredSize().height < viewport.getExtentSize().height,
                "Connection tab preferred height " + connectionUI.getPreferredSize().height
                    + " should fit inside viewport height " + viewport.getExtentSize().height
                    + " at scale " + scale);

            // Tools tab
            final ToolsSettingsUI toolsUI = new ToolsSettingsUI();
            prefsPanel.setSettingsUI(toolsUI);
            dialog.validate();
            dialog.doLayout();
            dialog.validate();
            assertFalse(scrollPane.getHorizontalScrollBar().isVisible(),
                "Tools tab should have no horizontal scrollbar at scale " + scale);
            assertFalse(scrollPane.getVerticalScrollBar().isVisible(),
                "Tools tab should have no vertical scrollbar at scale " + scale);
            assertEquals(viewport.getExtentSize().width - horizontalInsets, toolsUI.getWidth(),
                "Tools tab should span viewport inner width at scale " + scale);

            // Appearance tab
            final AppearanceSettingsUI appearanceUI = new AppearanceSettingsUI();
            prefsPanel.setSettingsUI(appearanceUI);
            dialog.validate();
            dialog.doLayout();
            dialog.validate();
            assertFalse(scrollPane.getHorizontalScrollBar().isVisible(),
                "Appearance tab should have no horizontal scrollbar at scale " + scale);
            assertFalse(scrollPane.getVerticalScrollBar().isVisible(),
                "Appearance tab should have no vertical scrollbar at scale " + scale);
          } finally {
            dialog.dispose();
          }
        });
      }
    } finally {
      SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(originalScale));
    }
  }
}
