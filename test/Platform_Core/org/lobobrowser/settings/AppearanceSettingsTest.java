package org.lobobrowser.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AppearanceSettingsTest {

  @Test
  void defaultsAre100Percent() {
    final AppearanceSettings settings = new AppearanceSettings();
    assertEquals(1.0f, settings.getContentFontScale(), 0.0001f);
    assertEquals(1.0f, settings.getUiFontScale(), 0.0001f);
    assertEquals(100, AppearanceSettings.scaleToPercent(settings.getContentFontScale()));
    assertEquals(100, AppearanceSettings.scaleToPercent(settings.getUiFontScale()));
  }

  @ParameterizedTest
  @CsvSource({
    "0.10, 0.50",
    "0.49, 0.50",
    "0.50, 0.50",
    "1.254, 1.25",
    "1.256, 1.26",
    "3.00, 3.00",
    "4.50, 3.00",
    "0.00, 1.00",
    "-1.00, 1.00"
  })
  void clampFontScaleNormalizesAndRounds(final float input, final float expected) {
    assertEquals(expected, AppearanceSettings.clampFontScale(input), 0.0001f);
  }

  @Test
  void clampFontScaleHandlesNonFiniteValues() {
    assertEquals(1.0f, AppearanceSettings.clampFontScale(Float.NaN), 0.0001f);
    assertEquals(1.0f, AppearanceSettings.clampFontScale(Float.POSITIVE_INFINITY), 0.0001f);
    assertEquals(1.0f, AppearanceSettings.clampFontScale(Float.NEGATIVE_INFINITY), 0.0001f);
  }

  @Test
  void percentConversionsRoundCorrectly() {
    assertEquals(0.50f, AppearanceSettings.percentToScale(20), 0.0001f);
    assertEquals(1.35f, AppearanceSettings.percentToScale(135), 0.0001f);
    assertEquals(3.00f, AppearanceSettings.percentToScale(500), 0.0001f);
    assertEquals(135, AppearanceSettings.scaleToPercent(1.35f));
  }

  @Test
  void stepAndResetContentFontScaleRespectBoundsAndFireListeners() {
    final AppearanceSettings settings = new AppearanceSettings();
    final AtomicInteger contentCalls = new AtomicInteger();
    final AtomicInteger uiCalls = new AtomicInteger();
    settings.addContentFontScaleListener(contentCalls::incrementAndGet);
    settings.addUiFontScaleListener(uiCalls::incrementAndGet);

    assertEquals(1.10f, settings.stepContentFontScale(0.10f), 0.0001f);
    assertEquals(1, contentCalls.get());
    assertEquals(0, uiCalls.get());

    // Setting same value does not re-fire
    settings.setContentFontScale(1.10f);
    assertEquals(1, contentCalls.get());

    // Step beyond max clamps and fires once; subsequent step at max does not fire
    settings.setContentFontScale(3.00f);
    assertEquals(2, contentCalls.get());
    assertEquals(3.00f, settings.stepContentFontScale(0.10f), 0.0001f);
    assertEquals(2, contentCalls.get());

    assertEquals(1.00f, settings.resetContentFontScale(), 0.0001f);
    assertEquals(3, contentCalls.get());
    assertEquals(0, uiCalls.get());
  }

  @Test
  void restoreDefaultsResetsBothAndFiresOnlyChangedListeners() {
    final AppearanceSettings settings = new AppearanceSettings();
    final AtomicInteger contentCalls = new AtomicInteger();
    final AtomicInteger uiCalls = new AtomicInteger();
    settings.addContentFontScaleListener(contentCalls::incrementAndGet);
    settings.addUiFontScaleListener(uiCalls::incrementAndGet);

    settings.setUiFontScale(1.50f);
    assertEquals(0, contentCalls.get());
    assertEquals(1, uiCalls.get());

    settings.restoreDefaults();
    assertEquals(1.00f, settings.getContentFontScale(), 0.0001f);
    assertEquals(1.00f, settings.getUiFontScale(), 0.0001f);
    assertEquals(0, contentCalls.get());
    assertEquals(2, uiCalls.get());
  }

  @Test
  void serializationRoundTripPreservesAndNormalizesScales() throws Exception {
    final AppearanceSettings original = new AppearanceSettings();
    original.setContentFontScale(1.75f);
    original.setUiFontScale(1.25f);

    // Simulate corrupt/out-of-range serialized field via reflection
    final Field contentField = AppearanceSettings.class.getDeclaredField("contentFontScale");
    contentField.setAccessible(true);
    contentField.setFloat(original, 9.5f);

    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
      oos.writeObject(original);
    }

    final AppearanceSettings restored;
    try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
      restored = (AppearanceSettings) ois.readObject();
    }

    assertEquals(3.00f, restored.getContentFontScale(), 0.0001f);
    assertEquals(1.25f, restored.getUiFontScale(), 0.0001f);

    // Transient listener lists must be usable after deserialization
    final AtomicInteger calls = new AtomicInteger();
    restored.addUiFontScaleListener(calls::incrementAndGet);
    restored.setUiFontScale(1.50f);
    assertEquals(1, calls.get());
  }
}
