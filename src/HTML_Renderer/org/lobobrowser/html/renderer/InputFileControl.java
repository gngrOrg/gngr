/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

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

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.html.renderer;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.io.File;

import javax.swing.AbstractAction;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JTextField;

import org.lobobrowser.html.domimpl.HTMLBaseInputElement;
import org.lobobrowser.html.style.HtmlValues;

public class InputFileControl extends BaseInputControl {
  private static final long serialVersionUID = 4255784506085448850L;
  private final JTextField textField = new JTextField();
  private final JButton browseButton = new JButton();
  private final Font defaultTextFieldFont;
  private final Font defaultBrowseButtonFont;

  public InputFileControl(final HTMLBaseInputElement modelNode) {
    super(modelNode);
    this.setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
    this.defaultTextFieldFont = this.textField.getFont();
    this.defaultBrowseButtonFont = this.browseButton.getFont();
    final JButton browseButton = this.browseButton;
    browseButton.setAction(new BrowseAction());
    browseButton.setText("Browse");
    this.updateTextFieldSize();
    this.textField.setEditable(false);
    this.add(this.textField);
    this.add(Box.createHorizontalStrut(4));
    this.add(browseButton);
  }

  private void updateTextFieldSize() {
    final float scale = this.getWebContentFontScale();
    final FontMetrics fm = this.textField.getFontMetrics(this.textField.getFont());
    final Insets insets = this.textField.getInsets();
    final int width = Math.max(128, Math.round(128 * scale));
    final int height = fm.getHeight() + insets.top + insets.bottom;
    this.textField.setPreferredSize(new Dimension(width, height));
  }

  @Override
  public void reset(final int availWidth, final int availHeight) {
    super.reset(availWidth, availHeight);
    this.textField.setFont(this.getWebContentFont(this.defaultTextFieldFont, HtmlValues.DEFAULT_FONT_SIZE));
    this.browseButton.setFont(this.getWebContentFont(this.defaultBrowseButtonFont, HtmlValues.DEFAULT_FONT_SIZE));
    this.updateTextFieldSize();
  }

  @Override
  public String getValue() {
    // This is the way browsers behave, even
    // though this value is not submitted.
    return this.textField.getText();
  }

  @Override
  public void setDisabled(final boolean disabled) {
    this.browseButton.setEnabled(!disabled);
  }

  @Override
  public void setValue(final String value) {
    // nop - security
  }

  private File fileValue;

  private void setFileValue(final File file) {
    this.fileValue = file;
    if (file == null) {
      this.textField.setText("");
    } else {
      this.textField.setText(file.getAbsolutePath());
    }
  }

  @Override
  public File getFileValue() {
    return this.fileValue;
  }

  public void resetInput() {
    this.setFileValue(null);
  }

  private class BrowseAction extends AbstractAction {
    private static final long serialVersionUID = -967133652737594806L;

    public void actionPerformed(final ActionEvent e) {
      final JFileChooser chooser = new JFileChooser();
      if (chooser.showOpenDialog(InputFileControl.this) == JFileChooser.APPROVE_OPTION) {
        setFileValue(chooser.getSelectedFile());
      } else {
        setFileValue(null);
      }
    }
  }
}
