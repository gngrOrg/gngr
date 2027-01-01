/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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
 */
package org.lobobrowser.svg.parse;

import java.util.Locale;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Parses and resolves SVG length and opacity values to CSS pixels or unit
 * scalars.
 */
public final class SvgLengthParser {

  private static final double CSS_PX_PER_INCH = 96.0;
  private static final double MM_PER_INCH = 25.4;
  private static final double CM_PER_INCH = 2.54;
  private static final double PT_PER_INCH = 72.0;
  private static final double PX_PER_PC = 16.0;

  public enum Unit {
    NUMBER,
    PX,
    PT,
    PC,
    IN,
    CM,
    MM,
    EM,
    REM,
    PERCENT
  }

  public record Length(double value, Unit unit) {
  }

  private SvgLengthParser() {
  }

  /**
   * Parses an SVG length string into a {@link Length}, or returns {@code null}
   * if the string is missing, non-finite, has an unknown unit, or contains
   * trailing characters.
   */
  public static @Nullable Length parse(final @Nullable String raw) {
    if (raw == null) {
      return null;
    }
    final String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    final SvgNumberScanner scanner = new SvgNumberScanner(trimmed);
    final double value = scanner.readNumber();
    if (!Double.isFinite(value)) {
      return null;
    }
    final String suffix = trimmed.substring(scanner.position()).toLowerCase(Locale.ROOT);
    final Unit unit = parseUnit(suffix);
    return unit == null ? null : new Length(value, unit);
  }

  /**
   * Resolves a parsed {@link Length} into CSS pixels relative to the given
   * reference dimension and font sizes.
   */
  public static double resolve(final Length length, final double referenceSize, final double fontSize, final double rootFontSize) {
    return switch (length.unit()) {
      case NUMBER, PX -> length.value();
      case PT -> length.value() * (CSS_PX_PER_INCH / PT_PER_INCH);
      case PC -> length.value() * PX_PER_PC;
      case IN -> length.value() * CSS_PX_PER_INCH;
      case CM -> length.value() * (CSS_PX_PER_INCH / CM_PER_INCH);
      case MM -> length.value() * (CSS_PX_PER_INCH / MM_PER_INCH);
      case EM -> length.value() * fontSize;
      case REM -> length.value() * rootFontSize;
      case PERCENT -> length.value() * (referenceSize / 100.0);
    };
  }

  /**
   * Parses and resolves {@code raw} to CSS pixels, returning
   * {@code defaultValue} if {@code raw} is {@code null} or invalid.
   */
  public static double parseAndResolve(
      final @Nullable String raw,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize,
      final double defaultValue) {
    final Length parsed = parse(raw);
    if (parsed == null) {
      return defaultValue;
    }
    final double resolved = resolve(parsed, referenceSize, fontSize, rootFontSize);
    return Double.isFinite(resolved) ? resolved : defaultValue;
  }

  /**
   * Parses an SVG opacity value (unitless number or percentage) clamped to
   * {@code [0.0, 1.0]}, returning {@code defaultValue} if invalid.
   */
  public static double parseOpacity(final @Nullable String raw, final double defaultValue) {
    final Length parsed = parse(raw);
    if (parsed == null) {
      return defaultValue;
    }
    final double value;
    if (parsed.unit() == Unit.NUMBER) {
      value = parsed.value();
    } else if (parsed.unit() == Unit.PERCENT) {
      value = parsed.value() / 100.0;
    } else {
      return defaultValue;
    }
    if (!Double.isFinite(value)) {
      return defaultValue;
    }
    return Math.max(0.0, Math.min(1.0, value));
  }

  private static @Nullable Unit parseUnit(final String suffix) {
    return switch (suffix) {
      case "" -> Unit.NUMBER;
      case "px" -> Unit.PX;
      case "pt" -> Unit.PT;
      case "pc" -> Unit.PC;
      case "in" -> Unit.IN;
      case "cm" -> Unit.CM;
      case "mm" -> Unit.MM;
      case "em" -> Unit.EM;
      case "rem" -> Unit.REM;
      case "%" -> Unit.PERCENT;
      default -> null;
    };
  }
}
