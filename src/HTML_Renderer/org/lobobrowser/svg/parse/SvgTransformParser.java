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

import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Parses SVG {@code transform} attribute lists into an {@link AffineTransform}.
 */
public final class SvgTransformParser {

  private SvgTransformParser() {
  }

  /**
   * Parses an SVG transform list ({@code matrix}, {@code translate},
   * {@code scale}, {@code rotate}, {@code skewX}, {@code skewY}) composed
   * left-to-right. Returns {@code null} if {@code raw} is missing, blank, or
   * malformed.
   */
  public static @Nullable AffineTransform parse(final @Nullable String raw) {
    if (raw == null) {
      return null;
    }
    final SvgNumberScanner scanner = new SvgNumberScanner(raw);
    scanner.skipWhitespace();
    if (!scanner.hasMore()) {
      return null;
    }

    final AffineTransform result = new AffineTransform();
    boolean parsedAny = false;

    while (scanner.hasMore()) {
      if (parsedAny) {
        scanner.skipCommaWhitespace();
        if (!scanner.hasMore()) {
          break;
        }
      }

      final String name = readFunctionName(scanner);
      if (name.isEmpty()) {
        return null;
      }
      scanner.skipWhitespace();
      if (!scanner.consumeIf('(')) {
        return null;
      }

      final List<Double> args = readArguments(scanner);
      if (args == null) {
        return null;
      }

      final AffineTransform next = buildTransform(name, args);
      if (next == null) {
        return null;
      }
      result.concatenate(next);
      parsedAny = true;
    }

    return parsedAny ? result : null;
  }

  private static String readFunctionName(final SvgNumberScanner scanner) {
    final StringBuilder sb = new StringBuilder();
    while (scanner.hasMore()) {
      final char ch = scanner.peek();
      if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')) {
        sb.append(scanner.advance());
      } else {
        break;
      }
    }
    return sb.toString();
  }

  private static @Nullable List<Double> readArguments(final SvgNumberScanner scanner) {
    final List<Double> args = new ArrayList<>(6);
    scanner.skipWhitespace();
    if (scanner.consumeIf(')')) {
      return args;
    }

    while (scanner.hasMore()) {
      final double value = scanner.readNumber();
      if (!Double.isFinite(value)) {
        return null;
      }
      args.add(value);
      scanner.skipCommaWhitespace();
      if (scanner.consumeIf(')')) {
        return args;
      }
    }
    return null;
  }

  private static @Nullable AffineTransform buildTransform(final String name, final List<Double> args) {
    final int count = args.size();
    return switch (name) {
      case "matrix" -> {
        if (count != 6) {
          yield null;
        }
        yield new AffineTransform(
            args.get(0), args.get(1), args.get(2),
            args.get(3), args.get(4), args.get(5));
      }
      case "translate" -> {
        if (count == 1) {
          yield AffineTransform.getTranslateInstance(args.get(0), 0.0);
        }
        if (count == 2) {
          yield AffineTransform.getTranslateInstance(args.get(0), args.get(1));
        }
        yield null;
      }
      case "scale" -> {
        if (count == 1) {
          final double s = args.get(0);
          yield AffineTransform.getScaleInstance(s, s);
        }
        if (count == 2) {
          yield AffineTransform.getScaleInstance(args.get(0), args.get(1));
        }
        yield null;
      }
      case "rotate" -> {
        if (count == 1) {
          yield AffineTransform.getRotateInstance(Math.toRadians(args.get(0)));
        }
        if (count == 3) {
          yield AffineTransform.getRotateInstance(Math.toRadians(args.get(0)), args.get(1), args.get(2));
        }
        yield null;
      }
      case "skewX" -> {
        if (count != 1) {
          yield null;
        }
        yield AffineTransform.getShearInstance(Math.tan(Math.toRadians(args.get(0))), 0.0);
      }
      case "skewY" -> {
        if (count != 1) {
          yield null;
        }
        yield AffineTransform.getShearInstance(0.0, Math.tan(Math.toRadians(args.get(0))));
      }
      default -> null;
    };
  }
}
