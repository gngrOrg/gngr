package org.lobobrowser.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Font;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("gui")
class UiFontScalerTest {

  private JFrame frame;

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      if (frame != null) {
        frame.dispose();
        frame = null;
      }
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
        UiFontScaler.applyUiFontScale(1.0f);
      } catch (final Exception ignored) {
      }
    });
  }

  @Test
  void applyUiFontScaleUpdatesChromeWithoutCompoundingAndSkipsFramePanelContent() throws Exception {
    final float[] baseSizes = new float[5];
    final JLabel[] labels = new JLabel[2];
    final JButton[] buttons = new JButton[1];
    final JMenu[] menus = new JMenu[1];
    final JMenuItem[] items = new JMenuItem[1];
    final JTextField[] fields = new JTextField[1];

    SwingUtilities.invokeAndWait(() -> {
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
      } catch (final Exception e) {
        throw new RuntimeException(e);
      }
      frame = new JFrame("UiFontScalerTest");
      final JMenuBar menuBar = new JMenuBar();
      final JMenu menu = new JMenu("View");
      final JMenuItem item = new JMenuItem("Increase");
      menu.add(item);
      menuBar.add(menu);
      frame.setJMenuBar(menuBar);

      final AddressBarPanel addrBar = new AddressBarPanel();
      final JTextField field = new JTextField("https://example.test");
      final JButton button = new JButton("Go");
      final JLabel chromeLabel = new JLabel("Status");
      addrBar.add(field);
      addrBar.add(button);
      addrBar.add(chromeLabel);

      final FramePanel framePanel = new FramePanel();
      final JLabel webContentLabel = new JLabel("Web");
      webContentLabel.setFont(new Font(Font.SERIF, Font.PLAIN, 16));
      framePanel.add(webContentLabel);

      frame.getContentPane().add(addrBar);
      frame.getContentPane().add(framePanel);
      frame.pack();

      labels[0] = chromeLabel;
      labels[1] = webContentLabel;
      buttons[0] = button;
      menus[0] = menu;
      items[0] = item;
      fields[0] = field;

      baseSizes[0] = chromeLabel.getFont().getSize2D();
      baseSizes[1] = button.getFont().getSize2D();
      baseSizes[2] = menu.getFont().getSize2D();
      baseSizes[3] = item.getFont().getSize2D();
      baseSizes[4] = field.getFont().getSize2D();
    });

    SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(1.5f));
    SwingUtilities.invokeAndWait(() -> {
      assertEquals(Math.round(baseSizes[0] * 1.5f), labels[0].getFont().getSize2D(), 1.0f);
      assertEquals(Math.round(baseSizes[1] * 1.5f), buttons[0].getFont().getSize2D(), 1.0f);
      assertEquals(Math.round(baseSizes[2] * 1.5f), menus[0].getFont().getSize2D(), 1.0f);
      assertEquals(Math.round(baseSizes[3] * 1.5f), items[0].getFont().getSize2D(), 1.0f);
      assertEquals(Math.round(baseSizes[4] * 1.5f), fields[0].getFont().getSize2D(), 1.0f);
      // FramePanel content must remain completely untouched
      assertEquals(16.0f, labels[1].getFont().getSize2D(), 0.01f);
    });

    // Applying 2.0f after 1.5f must NOT compound to 3.0f
    SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(2.0f));
    SwingUtilities.invokeAndWait(() -> {
      assertEquals(Math.round(baseSizes[0] * 2.0f), labels[0].getFont().getSize2D(), 1.0f);
      assertEquals(Math.round(baseSizes[1] * 2.0f), buttons[0].getFont().getSize2D(), 1.0f);
      assertEquals(Math.round(baseSizes[3] * 2.0f), items[0].getFont().getSize2D(), 1.0f);
      assertEquals(16.0f, labels[1].getFont().getSize2D(), 0.01f);
    });

    // Restoring 1.0f returns exact baseline
    SwingUtilities.invokeAndWait(() -> UiFontScaler.applyUiFontScale(1.0f));
    SwingUtilities.invokeAndWait(() -> {
      assertEquals(baseSizes[0], labels[0].getFont().getSize2D(), 0.5f);
      assertEquals(baseSizes[1], buttons[0].getFont().getSize2D(), 0.5f);
      assertEquals(baseSizes[3], items[0].getFont().getSize2D(), 0.5f);
    });
  }
}
