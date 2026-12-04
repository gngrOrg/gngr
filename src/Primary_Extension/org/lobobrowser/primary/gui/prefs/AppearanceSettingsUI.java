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
package org.lobobrowser.primary.gui.prefs;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.text.ParseException;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.border.EtchedBorder;
import javax.swing.border.TitledBorder;
import javax.swing.text.DefaultFormatter;

import org.lobobrowser.primary.gui.SwingTasks;
import org.lobobrowser.primary.gui.ValidationException;
import org.lobobrowser.settings.AppearanceSettings;

/**
 * Preferences panel for configuring web content and browser UI font scaling factors.
 */
public class AppearanceSettingsUI extends AbstractSettingsUI {
  private static final long serialVersionUID = 1L;

  private final AppearanceSettings settings = AppearanceSettings.getInstance();
  private final JSpinner contentFontScaleSpinner;
  private final JSpinner uiFontScaleSpinner;

  public AppearanceSettingsUI() {
    this.contentFontScaleSpinner = createPercentSpinner(
        "Scales text and form controls inside web pages (50% to 300%).");
    this.uiFontScaleSpinner = createPercentSpinner(
        "Scales menus, address bar, dialogs, and other browser interface text (50% to 300%).");

    this.setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    this.add(this.createFontScalingGroupBox());
    this.add(Box.createRigidArea(new Dimension(8, 8)));
    this.add(this.createInfoLabel());
    this.add(SwingTasks.createVerticalFill());
    this.loadSettings();
  }

  private static JSpinner createPercentSpinner(final String tooltip) {
    final SpinnerNumberModel model = new SpinnerNumberModel(
        AppearanceSettings.DEFAULT_FONT_SCALE_PERCENT,
        AppearanceSettings.MIN_FONT_SCALE_PERCENT,
        AppearanceSettings.MAX_FONT_SCALE_PERCENT,
        AppearanceSettings.SPINNER_STEP_PERCENT);
    final JSpinner spinner = new JSpinner(model);
    final JSpinner.NumberEditor editor = new JSpinner.NumberEditor(spinner, "0");
    spinner.setEditor(editor);
    final JFormattedTextField textField = editor.getTextField();
    textField.setColumns(4);
    textField.setHorizontalAlignment(SwingConstants.RIGHT);
    if (textField.getFormatter() instanceof DefaultFormatter) {
      ((DefaultFormatter) textField.getFormatter()).setAllowsInvalid(true);
    }
    spinner.setToolTipText(tooltip);
    textField.setToolTipText(tooltip);
    return spinner;
  }

  private JPanel createFontScalingGroupBox() {
    final JPanel groupBox = new JPanel(new GridBagLayout());
    groupBox.setBorder(new TitledBorder(new EtchedBorder(), "Font Scaling"));
    groupBox.setAlignmentX(LEFT_ALIGNMENT);

    final GridBagConstraints gbc = new GridBagConstraints();
    gbc.insets = new Insets(4, 6, 4, 6);
    gbc.anchor = GridBagConstraints.WEST;

    final JLabel contentLabel = new JLabel("Web content font scale:");
    contentLabel.setToolTipText(this.contentFontScaleSpinner.getToolTipText());
    gbc.gridx = 0;
    gbc.gridy = 0;
    gbc.weightx = 0.0;
    gbc.anchor = GridBagConstraints.EAST;
    groupBox.add(contentLabel, gbc);

    gbc.gridx = 1;
    gbc.anchor = GridBagConstraints.WEST;
    groupBox.add(wrapWithPercentSuffix(this.contentFontScaleSpinner), gbc);

    final JLabel uiLabel = new JLabel("Browser UI font scale:");
    uiLabel.setToolTipText(this.uiFontScaleSpinner.getToolTipText());
    gbc.gridx = 0;
    gbc.gridy = 1;
    gbc.anchor = GridBagConstraints.EAST;
    groupBox.add(uiLabel, gbc);

    gbc.gridx = 1;
    gbc.anchor = GridBagConstraints.WEST;
    groupBox.add(wrapWithPercentSuffix(this.uiFontScaleSpinner), gbc);

    gbc.gridx = 2;
    gbc.weightx = 1.0;
    groupBox.add(Box.createHorizontalGlue(), gbc);

    return groupBox;
  }

  private static JPanel wrapWithPercentSuffix(final JSpinner spinner) {
    final JPanel row = new JPanel();
    row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
    row.add(spinner);
    row.add(Box.createRigidArea(new Dimension(4, 1)));
    row.add(new JLabel("%"));
    return row;
  }

  private JPanel createInfoLabel() {
    final JPanel panel = new JPanel(new BorderLayout());
    panel.setAlignmentX(LEFT_ALIGNMENT);
    final JLabel info = new JLabel(
        "<html><p>Changes apply immediately when you click <b>Apply</b> or <b>OK</b>.</p>"
            + "<p>You can also adjust web content text size from the <b>View</b> menu "
            + "(<code>Ctrl/Cmd+=</code>, <code>Ctrl/Cmd+-</code>, <code>Ctrl/Cmd+0</code>).</p>"
            + "<p>Web content keeps a minimum rendered font size of 14px.</p></html>");
    panel.add(info, BorderLayout.CENTER);
    return panel;
  }

  private static int readPercent(final JSpinner spinner, final String label) throws ValidationException {
    final JSpinner.DefaultEditor editor = (JSpinner.DefaultEditor) spinner.getEditor();
    final String rawText = editor.getTextField().getText();
    final int parsed;
    try {
      parsed = Integer.parseInt(rawText == null ? "" : rawText.trim());
    } catch (final NumberFormatException nfe) {
      throw new ValidationException(label + " must be a whole number between "
          + AppearanceSettings.MIN_FONT_SCALE_PERCENT + "% and "
          + AppearanceSettings.MAX_FONT_SCALE_PERCENT + "%.");
    }
    if ((parsed < AppearanceSettings.MIN_FONT_SCALE_PERCENT)
        || (parsed > AppearanceSettings.MAX_FONT_SCALE_PERCENT)) {
      throw new ValidationException(label + " must be between "
          + AppearanceSettings.MIN_FONT_SCALE_PERCENT + "% and "
          + AppearanceSettings.MAX_FONT_SCALE_PERCENT + "%.");
    }
    try {
      spinner.commitEdit();
    } catch (final ParseException pe) {
      spinner.setValue(Integer.valueOf(parsed));
    }
    return parsed;
  }

  @Override
  public void save() throws ValidationException {
    final int contentPercent = readPercent(this.contentFontScaleSpinner, "Web content font scale");
    final int uiPercent = readPercent(this.uiFontScaleSpinner, "Browser UI font scale");
    this.settings.setContentFontScale(AppearanceSettings.percentToScale(contentPercent));
    this.settings.setUiFontScale(AppearanceSettings.percentToScale(uiPercent));
    this.settings.save();
  }

  @Override
  public void restoreDefaults() {
    this.settings.restoreDefaults();
    this.settings.save();
    this.loadSettings();
  }

  private void loadSettings() {
    this.contentFontScaleSpinner.setValue(
        Integer.valueOf(AppearanceSettings.scaleToPercent(this.settings.getContentFontScale())));
    this.uiFontScaleSpinner.setValue(
        Integer.valueOf(AppearanceSettings.scaleToPercent(this.settings.getUiFontScale())));
  }

  int getDisplayedContentFontScalePercent() {
    return ((Number) this.contentFontScaleSpinner.getValue()).intValue();
  }

  int getDisplayedUiFontScalePercent() {
    return ((Number) this.uiFontScaleSpinner.getValue()).intValue();
  }

  void setContentFontScaleTextForTest(final String text) {
    ((JSpinner.DefaultEditor) this.contentFontScaleSpinner.getEditor()).getTextField().setText(text);
  }

  void setUiFontScaleTextForTest(final String text) {
    ((JSpinner.DefaultEditor) this.uiFontScaleSpinner.getEditor()).getTextField().setText(text);
  }
}
