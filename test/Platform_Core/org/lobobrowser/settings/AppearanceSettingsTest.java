package org.lobobrowser.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AppearanceSettingsTest {

  private static final class LegacyAppearanceSettings implements Serializable {
    private static final long serialVersionUID = 1L;
    float contentFontScale;
    float uiFontScale;
  }

  @Test
  void defaultsAre100PercentAnd14pxMinimum() {
    final AppearanceSettings settings = new AppearanceSettings();
    assertEquals(1.0f, settings.getContentFontScale(), 0.0001f);
    assertEquals(1.0f, settings.getUiFontScale(), 0.0001f);
    assertEquals(100, AppearanceSettings.scaleToPercent(settings.getContentFontScale()));
    assertEquals(100, AppearanceSettings.scaleToPercent(settings.getUiFontScale()));
    assertEquals(14, settings.getMinContentFontSize());
  }

  @ParameterizedTest
  @CsvSource({
    "-5, 0",
    "0, 0",
    "14, 14",
    "72, 72",
    "100, 72"
  })
  void clampMinContentFontSizeRespectsBounds(final int input, final int expected) {
    assertEquals(expected, AppearanceSettings.clampMinContentFontSize(input));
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
  void minContentFontSizeListenerIsIsolatedAndSkipsNoOps() {
    final AppearanceSettings settings = new AppearanceSettings();
    final AtomicInteger contentCalls = new AtomicInteger();
    final AtomicInteger uiCalls = new AtomicInteger();
    final AtomicInteger minCalls = new AtomicInteger();
    settings.addContentFontScaleListener(contentCalls::incrementAndGet);
    settings.addUiFontScaleListener(uiCalls::incrementAndGet);
    settings.addMinContentFontSizeListener(minCalls::incrementAndGet);

    settings.setMinContentFontSize(14);
    assertEquals(0, minCalls.get());

    settings.setMinContentFontSize(0);
    assertEquals(0, settings.getMinContentFontSize());
    assertEquals(1, minCalls.get());
    assertEquals(0, contentCalls.get());
    assertEquals(0, uiCalls.get());

    // Clamped no-op does not re-fire
    settings.setMinContentFontSize(-10);
    assertEquals(0, settings.getMinContentFontSize());
    assertEquals(1, minCalls.get());

    settings.setMinContentFontSize(99);
    assertEquals(72, settings.getMinContentFontSize());
    assertEquals(2, minCalls.get());

    settings.setMinContentFontSize(72);
    assertEquals(2, minCalls.get());

    settings.removeMinContentFontSizeListener(minCalls::incrementAndGet);
    assertEquals(0, contentCalls.get());
    assertEquals(0, uiCalls.get());
  }

  @Test
  void restoreDefaultsResetsAllAndFiresOnlyChangedListeners() {
    final AppearanceSettings settings = new AppearanceSettings();
    final AtomicInteger contentCalls = new AtomicInteger();
    final AtomicInteger uiCalls = new AtomicInteger();
    final AtomicInteger minCalls = new AtomicInteger();
    settings.addContentFontScaleListener(contentCalls::incrementAndGet);
    settings.addUiFontScaleListener(uiCalls::incrementAndGet);
    settings.addMinContentFontSizeListener(minCalls::incrementAndGet);

    settings.setUiFontScale(1.50f);
    settings.setMinContentFontSize(18);
    assertEquals(0, contentCalls.get());
    assertEquals(1, uiCalls.get());
    assertEquals(1, minCalls.get());

    settings.restoreDefaults();
    assertEquals(1.00f, settings.getContentFontScale(), 0.0001f);
    assertEquals(1.00f, settings.getUiFontScale(), 0.0001f);
    assertEquals(14, settings.getMinContentFontSize());
    assertEquals(0, contentCalls.get());
    assertEquals(2, uiCalls.get());
    assertEquals(2, minCalls.get());
  }

  @Test
  void serializationRoundTripPreservesAndNormalizesScalesAndMinFontSize() throws Exception {
    final AppearanceSettings original = new AppearanceSettings();
    original.setContentFontScale(1.75f);
    original.setUiFontScale(1.25f);
    original.setMinContentFontSize(0);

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
    assertEquals(0, restored.getMinContentFontSize());

    // Simulate out-of-range serialized minContentFontSize
    final Field minField = AppearanceSettings.class.getDeclaredField("minContentFontSize");
    minField.setAccessible(true);
    minField.setInt(original, 150);

    final ByteArrayOutputStream baosOutOfRange = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(baosOutOfRange)) {
      oos.writeObject(original);
    }

    final AppearanceSettings restoredClamped;
    try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(baosOutOfRange.toByteArray()))) {
      restoredClamped = (AppearanceSettings) ois.readObject();
    }
    assertEquals(72, restoredClamped.getMinContentFontSize());

    // Transient listener lists must be usable after deserialization
    final AtomicInteger uiCalls = new AtomicInteger();
    restored.addUiFontScaleListener(uiCalls::incrementAndGet);
    restored.setUiFontScale(1.50f);
    assertEquals(1, uiCalls.get());

    final AtomicInteger minCalls = new AtomicInteger();
    restored.addMinContentFontSizeListener(minCalls::incrementAndGet);
    restored.setMinContentFontSize(12);
    assertEquals(1, minCalls.get());
  }

  @Test
  void legacySerializationWithoutMinContentFontSizeDefaultsTo14() throws Exception {
    final LegacyAppearanceSettings legacy = new LegacyAppearanceSettings();
    legacy.contentFontScale = 1.40f;
    legacy.uiFontScale = 1.15f;

    final ByteArrayOutputStream raw = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(raw)) {
      oos.writeObject(legacy);
    }

    final byte[] legacyBytes = replaceClassNameInSerializedStream(
        raw.toByteArray(),
        LegacyAppearanceSettings.class.getName(),
        AppearanceSettings.class.getName());

    final AppearanceSettings restored;
    try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(legacyBytes))) {
      restored = (AppearanceSettings) ois.readObject();
    }

    assertEquals(1.40f, restored.getContentFontScale(), 0.0001f);
    assertEquals(1.15f, restored.getUiFontScale(), 0.0001f);
    assertEquals(14, restored.getMinContentFontSize());
  }

  private static byte[] replaceClassNameInSerializedStream(
      final byte[] source,
      final String oldName,
      final String newName) {
    final byte[] oldUtf = oldName.getBytes(StandardCharsets.UTF_8);
    final byte[] newUtf = newName.getBytes(StandardCharsets.UTF_8);
    final byte[] needle = new byte[2 + oldUtf.length];
    needle[0] = (byte) ((oldUtf.length >>> 8) & 0xFF);
    needle[1] = (byte) (oldUtf.length & 0xFF);
    System.arraycopy(oldUtf, 0, needle, 2, oldUtf.length);

    int matchIndex = -1;
    for (int i = 0; i <= source.length - needle.length; i++) {
      boolean match = true;
      for (int j = 0; j < needle.length; j++) {
        if (source[i + j] != needle[j]) {
          match = false;
          break;
        }
      }
      if (match) {
        matchIndex = i;
        break;
      }
    }
    if (matchIndex < 0) {
      throw new IllegalStateException("Class name not found in serialized stream: " + oldName);
    }

    final ByteArrayOutputStream out = new ByteArrayOutputStream(source.length - oldUtf.length + newUtf.length);
    out.write(source, 0, matchIndex);
    out.write((newUtf.length >>> 8) & 0xFF);
    out.write(newUtf.length & 0xFF);
    out.write(newUtf, 0, newUtf.length);
    out.write(source, matchIndex + needle.length, source.length - (matchIndex + needle.length));
    return out.toByteArray();
  }
}
