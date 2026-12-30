package org.lobobrowser.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicButtonUI;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.UiFontScaler;
import org.lobobrowser.ua.UserAgentContext.RequestKind;

class PermissionCellButtonTest {

  @Test
  void growHandlesNullInsets() {
    assertEquals(new Insets(2, 2, 2, 2), PermissionCellButton.grow(null, 2));
  }

  @Test
  void growAddsAmountToAllSides() {
    assertEquals(new Insets(3, 4, 5, 6), PermissionCellButton.grow(new Insets(1, 2, 3, 4), 2));
  }

  private record PaintResult(BufferedImage canvas, int backgroundRgb) {
  }

  private static PaintResult paintHoveredButton(final int buttonWidth, final int buttonHeight,
      final int canvasWidth, final int mouseX) throws Exception {
    final AtomicReference<PaintResult> resultRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final PermissionSystem system = new PermissionSystem("example.test", new InMemoryRequestRuleStore());
      final PermissionCellButton button = new PermissionCellButton(
          system.getLastBoard().getHeaderRow().getHostCell(), "", true, () -> {});
      button.setSize(buttonWidth, buttonHeight);
      button.processMouseEvent(
          new MouseEvent(button, MouseEvent.MOUSE_ENTERED, 0, 0, mouseX, buttonHeight / 2, 0, false));
      button.mouseMoved(
          new MouseEvent(button, MouseEvent.MOUSE_MOVED, 0, 0, mouseX, buttonHeight / 2, 0, false));

      final BufferedImage canvas = new BufferedImage(canvasWidth, buttonHeight, BufferedImage.TYPE_INT_ARGB);
      final Graphics2D g = canvas.createGraphics();
      try {
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, canvasWidth, buttonHeight);
        button.paintComponent(g);
      } finally {
        g.dispose();
      }
      resultRef.set(new PaintResult(canvas, button.getBackground().getRGB()));
    });
    return resultRef.get();
  }

  @Test
  void paintComponentRightHalfHoverDoesNotOverdrawPastRightEdge() throws Exception {
    final PaintResult result = paintHoveredButton(40, 20, 100, 30);
    final BufferedImage canvas = result.canvas();
    final int bgRgb = result.backgroundRgb();
    final int sentinelRgb = Color.BLUE.getRGB();

    assertEquals(bgRgb, canvas.getRGB(10, 10));
    assertTrue(canvas.getRGB(30, 10) != bgRgb);
    assertTrue(canvas.getRGB(39, 10) != bgRgb);
    assertEquals(sentinelRgb, canvas.getRGB(40, 10));
    assertEquals(sentinelRgb, canvas.getRGB(55, 10));
  }

  @Test
  void paintComponentRightHalfHoverHandlesOddWidthWithoutGapOrOverdraw() throws Exception {
    final PaintResult result = paintHoveredButton(41, 20, 100, 30);
    final BufferedImage canvas = result.canvas();
    final int bgRgb = result.backgroundRgb();
    final int sentinelRgb = Color.BLUE.getRGB();

    assertEquals(bgRgb, canvas.getRGB(19, 10));
    assertTrue(canvas.getRGB(20, 10) != bgRgb);
    assertTrue(canvas.getRGB(40, 10) != bgRgb);
    assertEquals(sentinelRgb, canvas.getRGB(41, 10));
    assertEquals(sentinelRgb, canvas.getRGB(55, 10));
  }

  @Test
  void paintComponentLeftHalfHoverPaintsOnlyLeftHalf() throws Exception {
    final PaintResult result = paintHoveredButton(40, 20, 100, 10);
    final BufferedImage canvas = result.canvas();
    final int bgRgb = result.backgroundRgb();
    final int sentinelRgb = Color.BLUE.getRGB();

    assertTrue(canvas.getRGB(0, 10) != bgRgb);
    assertTrue(canvas.getRGB(19, 10) != bgRgb);
    assertEquals(bgRgb, canvas.getRGB(20, 10));
    assertEquals(bgRgb, canvas.getRGB(39, 10));
    assertEquals(sentinelRgb, canvas.getRGB(40, 10));
  }

  @Test
  @Tag("gui")
  void constructsPermissionTableAndScalesFontUnderNimbus() throws Exception {
    try {
      final float[] baseFontSize = new float[1];
      final PermissionCellButton[] buttonHolder = new PermissionCellButton[1];

      SwingUtilities.invokeAndWait(() -> {
        try {
          UiFontScaler.initializeLookAndFeel(1.0f);
        } catch (final Exception e) {
          throw new RuntimeException(e);
        }

        final PermissionSystem system = new PermissionSystem("example.test", new InMemoryRequestRuleStore());
        system.getLastBoard().getRow("example.test");

        final int numCols = RequestKind.numKinds() + 1;
        final String[] columnNames = new String[numCols];
        columnNames[0] = "All";
        for (int i = 1; i < numCols; i++) {
          columnNames[i] = RequestKind.forOrdinal(i - 1).name();
        }
        final String[] rowData = new String[numCols];
        rowData[0] = "example.test";
        Arrays.fill(rowData, 1, numCols, "0");
        final String[][] requestData = new String[][] { rowData };

        final JComponent table = PermissionTable.makeTable(system, columnNames, requestData);
        assertNotNull(table);

        final PermissionCellButton button = new PermissionCellButton(
            system.getLastBoard().getHeaderRow().getHostCell(), "All", true, () -> {});
        assertTrue(button.getUI() instanceof BasicButtonUI);
        assertNotNull(button.getMargin());
        assertNotNull(button.getBorder());
        buttonHolder[0] = button;
        baseFontSize[0] = button.getFont().getSize2D();
      });

      SwingUtilities.invokeAndWait(() -> {
        UiFontScaler.applyUiFontScale(1.8f);
        buttonHolder[0].updateUI();
      });

      SwingUtilities.invokeAndWait(() -> {
        assertTrue(buttonHolder[0].getUI() instanceof BasicButtonUI);
        assertNotNull(buttonHolder[0].getMargin());
        assertNotNull(buttonHolder[0].getBorder());
        assertTrue(buttonHolder[0].getFont().getSize2D() > baseFontSize[0]);
      });

      SwingUtilities.invokeAndWait(() -> {
        UiFontScaler.applyUiFontScale(1.0f);
        buttonHolder[0].updateUI();
      });

      SwingUtilities.invokeAndWait(() -> {
        assertEquals(baseFontSize[0], buttonHolder[0].getFont().getSize2D(), 0.5f);
      });
    } finally {
      SwingUtilities.invokeAndWait(() -> {
        try {
          UiFontScaler.initializeLookAndFeel(1.0f);
          UiFontScaler.applyUiFontScale(1.0f);
        } catch (final Exception ignored) {
        }
      });
    }
  }
}
