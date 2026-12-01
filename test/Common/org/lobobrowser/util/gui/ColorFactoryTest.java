package org.lobobrowser.util.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ColorFactoryTest {

  private final ColorFactory factory = ColorFactory.getInstance();

  private static void assertRgba(final Color actual, final int r, final int g, final int b, final int a) {
    assertNotNull(actual);
    assertEquals(r, actual.getRed(), "red");
    assertEquals(g, actual.getGreen(), "green");
    assertEquals(b, actual.getBlue(), "blue");
    assertEquals(a, actual.getAlpha(), "alpha");
  }

  @ParameterizedTest
  @CsvSource({
      "red, 255, 0, 0, 255",
      "'  REBECCAPURPLE  ', 102, 51, 153, 255",
      "transparent, 0, 0, 0, 0",
      "gray, 128, 128, 128, 255",
      "grey, 128, 128, 128, 255"
  })
  void namedColorsResolveCaseInsensitivelyAndTrimmed(
      final String spec, final int r, final int g, final int b, final int a) {
    assertTrue(factory.isColor(spec));
    assertRgba(factory.getColor(spec), r, g, b, a);
  }

  @ParameterizedTest
  @CsvSource({
      "#0f8, 0, 255, 136, 255",
      "#0f8c, 0, 255, 136, 204",
      "#1a2b3c, 26, 43, 60, 255",
      "#1a2b3c80, 26, 43, 60, 128"
  })
  void hexColorsResolveShortAndLongForms(
      final String spec, final int r, final int g, final int b, final int a) {
    assertTrue(factory.isColor(spec));
    assertRgba(factory.getColor(spec), r, g, b, a);
  }

  @ParameterizedTest
  @CsvSource({
      "'rgb(10, 20, 30)', 10, 20, 30, 255",
      "'rgb(300, -5, 128)', 255, 0, 128, 255",
      "'rgb(100%, 0%, 50%)', 255, 0, 128, 255",
      "'rgba(10, 20, 30, 0.5)', 10, 20, 30, 128",
      "'rgba(10, 20, 30, 50%)', 10, 20, 30, 128",
      "'rgba(10, 20, 30, 2.0)', 10, 20, 30, 255"
  })
  void rgbAndRgbaColorsParseAndClamp(
      final String spec, final int r, final int g, final int b, final int a) {
    assertTrue(factory.isColor(spec));
    assertRgba(factory.getColor(spec), r, g, b, a);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { "   ", "notacolor", "#12", "#12345", "#gggggg", "rgb(1, 2)", "rgba(1, 2, 3, NaN)" })
  void invalidColorSpecsReturnFalseAndNull(final String spec) {
    assertFalse(factory.isColor(spec));
    assertNull(factory.getColor(spec));
  }

  @Test
  void cacheEnforcesMaxSizeAndSkipsNamedAndInvalidColors() {
    final ColorFactory bounded = new ColorFactory(2);
    bounded.getColor("red");
    assertEquals(0, bounded.getCacheSize());

    bounded.getColor("invalid");
    assertEquals(0, bounded.getCacheSize());

    bounded.getColor("#111111");
    bounded.getColor("#222222");
    assertEquals(2, bounded.getCacheSize());

    bounded.getColor("#333333");
    assertEquals(2, bounded.getCacheSize());

    assertThrows(IllegalArgumentException.class, () -> new ColorFactory(-1));
  }
}
