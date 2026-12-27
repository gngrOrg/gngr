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
package org.lobobrowser.primary.gui.prefs;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.border.EtchedBorder;
import javax.swing.border.TitledBorder;

import org.lobobrowser.primary.gui.StringListControl;
import org.lobobrowser.primary.gui.ValidationException;
import org.lobobrowser.request.UserAgentImpl;
import org.lobobrowser.settings.GeneralSettings;
import org.lobobrowser.settings.UserAgentMode;

public class GeneralSettingsUI extends AbstractSettingsUI {
  private static final long serialVersionUID = -3806746723795038605L;
  private final GeneralSettings settings = GeneralSettings.getInstance();
  private final StringListControl startupPagesStringListControl;
  private final WrappingHtmlLabel noteLabel;
  private final JRadioButton noneUserAgentRadioButton;
  private final JRadioButton emptyUserAgentRadioButton;
  private final JRadioButton gngrVersionUserAgentRadioButton;
  private final JRadioButton customUserAgentRadioButton;
  private final JTextField customUserAgentField;

  public GeneralSettingsUI() {
    this.startupPagesStringListControl = new StringListControl();
    this.startupPagesStringListControl.setEditListCaption("You may provide up to " + MAX_STARTUP_PAGES + " startup URLs, one per line.");
    this.noteLabel = new WrappingHtmlLabel(
        "<html><p><b>Note</b>: The startup setting is currently ignored and defaults to <b><i>about:welcome</i></b>.</p>" +
            "<br/>" +
            "<p>The welcome page has important warnings about this release and we would like the user to be aware of them.</p>" +
            "<br/>" +
            "<p>We will enable this setting in a future release.</p></html>");

    final String gngrVersionUa = UserAgentImpl.getInstance().getGngrVersionUserAgent();
    this.noneUserAgentRadioButton = new JRadioButton("None (do not send User-Agent header)");
    this.emptyUserAgentRadioButton = new JRadioButton("Empty");
    this.gngrVersionUserAgentRadioButton = new JRadioButton(gngrVersionUa);
    this.customUserAgentRadioButton = new JRadioButton("Custom:");
    this.customUserAgentField = new JTextField(20);
    this.customUserAgentField.setToolTipText("Custom User-Agent header value (printable ASCII characters only).");

    final ButtonGroup userAgentGroup = new ButtonGroup();
    userAgentGroup.add(this.noneUserAgentRadioButton);
    userAgentGroup.add(this.emptyUserAgentRadioButton);
    userAgentGroup.add(this.gngrVersionUserAgentRadioButton);
    userAgentGroup.add(this.customUserAgentRadioButton);

    final ActionListener updateEnablingListener = e -> updateUserAgentEnabling();
    this.noneUserAgentRadioButton.addActionListener(updateEnablingListener);
    this.emptyUserAgentRadioButton.addActionListener(updateEnablingListener);
    this.gngrVersionUserAgentRadioButton.addActionListener(updateEnablingListener);
    this.customUserAgentRadioButton.addActionListener(updateEnablingListener);

    this.setLayout(new GridBagLayout());
    final GridBagConstraints gbc = new GridBagConstraints();
    gbc.gridx = 0;
    gbc.weightx = 1.0;
    gbc.anchor = GridBagConstraints.NORTHWEST;

    gbc.gridy = 0;
    gbc.weighty = 0.0;
    gbc.fill = GridBagConstraints.HORIZONTAL;
    gbc.insets = new Insets(0, 0, 0, 0);
    this.add(this.getStartupGroupBox(), gbc);

    gbc.gridy = 1;
    gbc.weighty = 0.0;
    gbc.fill = GridBagConstraints.HORIZONTAL;
    gbc.insets = new Insets(8, 0, 0, 0);
    this.add(this.noteLabel, gbc);

    gbc.gridy = 2;
    gbc.weighty = 0.0;
    gbc.fill = GridBagConstraints.HORIZONTAL;
    gbc.insets = new Insets(8, 0, 0, 0);
    this.add(this.getUserAgentGroupBox(), gbc);

    gbc.gridy = 3;
    gbc.weighty = 1.0;
    gbc.fill = GridBagConstraints.BOTH;
    gbc.insets = new Insets(0, 0, 0, 0);
    this.add(Box.createGlue(), gbc);

    this.loadSettings();
  }

  private static final int MAX_STARTUP_PAGES = 4;

  private Component getStartupGroupBox() {
    final Box startupGroupBox = new Box(BoxLayout.Y_AXIS);
    startupGroupBox.setBorder(new TitledBorder(new EtchedBorder(), "Startup"));
    final Box startupPagesBox = new Box(BoxLayout.X_AXIS);
    final JLabel pagesLabel = new JLabel("Pages:");
    pagesLabel.setToolTipText("Up to " + MAX_STARTUP_PAGES + " pages launched when you first run the browser.");
    startupPagesBox.add(pagesLabel);
    startupPagesBox.add(this.startupPagesStringListControl);
    startupGroupBox.add(startupPagesBox);
    return startupGroupBox;
  }

  private Component getUserAgentGroupBox() {
    final JPanel groupBox = new JPanel(new GridBagLayout());
    groupBox.setBorder(new TitledBorder(new EtchedBorder(), "User Agent"));
    groupBox.setAlignmentX(LEFT_ALIGNMENT);

    final GridBagConstraints gbc = new GridBagConstraints();
    gbc.gridx = 0;
    gbc.gridwidth = 2;
    gbc.weightx = 1.0;
    gbc.anchor = GridBagConstraints.WEST;
    gbc.fill = GridBagConstraints.NONE;
    gbc.insets = new Insets(2, 6, 2, 6);

    gbc.gridy = 0;
    groupBox.add(this.noneUserAgentRadioButton, gbc);

    gbc.gridy = 1;
    groupBox.add(this.emptyUserAgentRadioButton, gbc);

    gbc.gridy = 2;
    groupBox.add(this.gngrVersionUserAgentRadioButton, gbc);

    gbc.gridy = 3;
    gbc.gridwidth = 1;
    gbc.weightx = 0.0;
    gbc.fill = GridBagConstraints.NONE;
    gbc.insets = new Insets(2, 6, 4, 4);
    groupBox.add(this.customUserAgentRadioButton, gbc);

    gbc.gridx = 1;
    gbc.weightx = 1.0;
    gbc.fill = GridBagConstraints.HORIZONTAL;
    gbc.insets = new Insets(2, 0, 4, 6);
    groupBox.add(this.customUserAgentField, gbc);

    return groupBox;
  }

  private void updateUserAgentEnabling() {
    this.customUserAgentField.setEnabled(this.customUserAgentRadioButton.isSelected());
  }

  private UserAgentMode getSelectedUserAgentMode() {
    if (this.noneUserAgentRadioButton.isSelected()) {
      return UserAgentMode.NONE;
    } else if (this.gngrVersionUserAgentRadioButton.isSelected()) {
      return UserAgentMode.GNGR_VERSION;
    } else if (this.customUserAgentRadioButton.isSelected()) {
      return UserAgentMode.CUSTOM;
    } else {
      return UserAgentMode.EMPTY;
    }
  }

  @Override
  public void restoreDefaults() {
    this.settings.restoreDefaults();
    this.settings.save();
    this.loadSettings();
  }

  @Override
  public void save() throws ValidationException {
    final UserAgentMode selectedMode = this.getSelectedUserAgentMode();
    final String rawCustom = this.customUserAgentField.getText();
    final String customText = rawCustom != null ? rawCustom : "";

    if (selectedMode == UserAgentMode.CUSTOM) {
      if (customText.trim().isEmpty()) {
        throw new ValidationException("Please enter a custom User-Agent value, or select \"Empty\" or \"None\".");
      }
      if (!GeneralSettings.isValidUserAgentHeaderValue(customText)) {
        throw new ValidationException("Custom User-Agent must contain only printable ASCII characters.");
      }
    }

    final GeneralSettings settings = this.settings;
    settings.setStartupURLs(this.startupPagesStringListControl.getStrings());
    settings.setUserAgentMode(selectedMode);
    if ((selectedMode == UserAgentMode.CUSTOM) || GeneralSettings.isValidUserAgentHeaderValue(customText)) {
      settings.setCustomUserAgent(customText);
    }
    settings.save();
  }

  private void loadSettings() {
    final GeneralSettings settings = this.settings;
    this.startupPagesStringListControl.setStrings(settings.getStartupURLs());
    switch (settings.getUserAgentMode()) {
    case NONE:
      this.noneUserAgentRadioButton.setSelected(true);
      break;
    case GNGR_VERSION:
      this.gngrVersionUserAgentRadioButton.setSelected(true);
      break;
    case CUSTOM:
      this.customUserAgentRadioButton.setSelected(true);
      break;
    case EMPTY:
    default:
      this.emptyUserAgentRadioButton.setSelected(true);
      break;
    }
    this.customUserAgentField.setText(settings.getCustomUserAgent());
    this.updateUserAgentEnabling();
  }

  JLabel getNoteLabelForTest() {
    return this.noteLabel;
  }

  UserAgentMode getSelectedUserAgentModeForTest() {
    return this.getSelectedUserAgentMode();
  }

  void selectUserAgentModeForTest(final UserAgentMode mode) {
    final JRadioButton button;
    switch (mode) {
    case NONE:
      button = this.noneUserAgentRadioButton;
      break;
    case GNGR_VERSION:
      button = this.gngrVersionUserAgentRadioButton;
      break;
    case CUSTOM:
      button = this.customUserAgentRadioButton;
      break;
    case EMPTY:
    default:
      button = this.emptyUserAgentRadioButton;
      break;
    }
    button.doClick();
  }

  boolean isCustomUserAgentFieldEnabledForTest() {
    return this.customUserAgentField.isEnabled();
  }

  String getCustomUserAgentTextForTest() {
    return this.customUserAgentField.getText();
  }

  void setCustomUserAgentTextForTest(final String text) {
    this.customUserAgentField.setText(text);
  }

  String getGngrVersionRadioTextForTest() {
    return this.gngrVersionUserAgentRadioButton.getText();
  }
}
