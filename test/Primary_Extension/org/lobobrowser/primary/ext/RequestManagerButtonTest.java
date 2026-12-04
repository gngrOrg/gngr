package org.lobobrowser.primary.ext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.event.ActionEvent;

import javax.swing.AbstractAction;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicButtonUI;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.UiFontScaler;

@Tag("gui")
class RequestManagerButtonTest {

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
        UiFontScaler.applyUiFontScale(1.0f);
      } catch (final Exception ignored) {
      }
    });
  }

  @Test
  void updateUiPreservesBasicButtonUiAndScalesMetrics() throws Exception {
    final RequestManagerButton[] holder = new RequestManagerButton[1];
    final float[] baseFontSize = new float[1];
    final Dimension[] baseSize = new Dimension[1];

    SwingUtilities.invokeAndWait(() -> {
      try {
        UiFontScaler.initializeLookAndFeel(1.0f);
      } catch (final Exception e) {
        throw new RuntimeException(e);
      }
      final RequestManagerButton button = new RequestManagerButton(new AbstractAction("Req Mgr") {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(final ActionEvent e) {
        }
      });
      holder[0] = button;
      baseFontSize[0] = button.getFont().getSize2D();
      baseSize[0] = button.getPreferredSize();
      assertTrue(button.getUI() instanceof BasicButtonUI);
    });

    SwingUtilities.invokeAndWait(() -> {
      UiFontScaler.applyUiFontScale(1.8f);
      holder[0].updateUI();
    });

    SwingUtilities.invokeAndWait(() -> {
      assertTrue(holder[0].getUI() instanceof BasicButtonUI);
      assertTrue(holder[0].getFont().getSize2D() > baseFontSize[0]);
      final Dimension scaledSize = holder[0].getPreferredSize();
      assertTrue(scaledSize.width > baseSize[0].width);
      assertTrue(scaledSize.height > baseSize[0].height);
    });

    SwingUtilities.invokeAndWait(() -> {
      UiFontScaler.applyUiFontScale(1.0f);
      holder[0].updateUI();
    });

    SwingUtilities.invokeAndWait(() -> {
      assertEquals(baseFontSize[0], holder[0].getFont().getSize2D(), 0.5f);
      assertEquals(baseSize[0], holder[0].getPreferredSize());
    });
  }
}
