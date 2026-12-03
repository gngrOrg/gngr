package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Insets;

import org.junit.jupiter.api.Test;

class HtmlInsetsTest {

  @Test
  void boxAwtInsetsResolveAllFourPercentageSidesAgainstContainingBlockWidth() {
    final HtmlInsets insets = new HtmlInsets();
    insets.top = 50;
    insets.topType = HtmlInsets.TYPE_PERCENT;
    insets.right = 25;
    insets.rightType = HtmlInsets.TYPE_PERCENT;
    insets.bottom = 10;
    insets.bottomType = HtmlInsets.TYPE_PERCENT;
    insets.left = 5;
    insets.leftType = HtmlInsets.TYPE_PERCENT;

    final Insets box = insets.getBoxAWTInsets(0, 0, 0, 0, 200, 0, 0);
    assertEquals(new Insets(100, 10, 20, 50), box);

    final Insets simpleBox = insets.getSimpleBoxAWTInsets(200);
    assertEquals(new Insets(100, 10, 20, 50), simpleBox);

    assertEquals(new Insets(0, 0, 0, 0), insets.getBoxAWTInsets(0, 0, 0, 0, 0, 0, 0));
    assertEquals(new Insets(0, 0, 0, 0), insets.getBoxAWTInsets(0, 0, 0, 0, -40, 0, 0));
    assertEquals(new Insets(0, 0, 0, 0), insets.getSimpleBoxAWTInsets(-40));
  }

  @Test
  void frameAwtInsetsStillUseAvailHeightForTopAndBottom() {
    final HtmlInsets insets = new HtmlInsets(50, 10, 20, 10, HtmlInsets.TYPE_PERCENT);
    assertEquals(new Insets(300, 20, 120, 20), insets.getSimpleAWTInsets(200, 600));
  }

  @Test
  void topAndBottomPixelAccessorsHandleAllInsetTypes() {
    final HtmlInsets insets = new HtmlInsets();
    insets.topType = HtmlInsets.TYPE_UNDEFINED;
    insets.bottomType = HtmlInsets.TYPE_AUTO;
    assertEquals(7, insets.getTopPixels(7, 200, 99));
    assertEquals(99, insets.getBottomPixels(7, 200, 99));

    insets.top = 12;
    insets.topType = HtmlInsets.TYPE_PIXELS;
    insets.bottom = -25;
    insets.bottomType = HtmlInsets.TYPE_PERCENT;
    assertEquals(12, insets.getTopPixels(0, 200, 0));
    assertEquals(-50, insets.getBottomPixels(0, 200, 0));
  }
}
