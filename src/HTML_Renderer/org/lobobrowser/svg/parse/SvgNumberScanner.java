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

/**
 * Cursor-based scanner for SVG numeric tokens, {@code comma-wsp} separators,
 * and single-character elliptical-arc flags.
 */
final class SvgNumberScanner {

  private final String input;
  private final int length;
  private int pos;

  SvgNumberScanner(final String input) {
    this.input = input == null ? "" : input;
    this.length = this.input.length();
    this.pos = 0;
  }

  boolean hasMore() {
    return this.pos < this.length;
  }

  int position() {
    return this.pos;
  }

  char peek() {
    return this.input.charAt(this.pos);
  }

  char advance() {
    return this.input.charAt(this.pos++);
  }

  boolean consumeIf(final char expected) {
    if (this.pos < this.length && this.input.charAt(this.pos) == expected) {
      this.pos++;
      return true;
    }
    return false;
  }

  void skipWhitespace() {
    while (this.pos < this.length && isSvgWhitespace(this.input.charAt(this.pos))) {
      this.pos++;
    }
  }

  /**
   * Skips SVG {@code comma-wsp}: optional whitespace, at most one comma, and
   * optional whitespace.
   */
  void skipCommaWhitespace() {
    skipWhitespace();
    if (this.pos < this.length && this.input.charAt(this.pos) == ',') {
      this.pos++;
      skipWhitespace();
    }
  }

  boolean isNumberStart() {
    int idx = this.pos;
    if (idx >= this.length) {
      return false;
    }
    final char ch = this.input.charAt(idx);
    if (ch == '+' || ch == '-') {
      idx++;
      if (idx >= this.length) {
        return false;
      }
      final char next = this.input.charAt(idx);
      if (isDigit(next)) {
        return true;
      }
      return next == '.' && idx + 1 < this.length && isDigit(this.input.charAt(idx + 1));
    }
    if (ch == '.') {
      return idx + 1 < this.length && isDigit(this.input.charAt(idx + 1));
    }
    return isDigit(ch);
  }

  /**
   * Parses a finite SVG number matching
   * {@code [+-]? (digits ('.' digits?)? | '.' digits) ([eE] [+-]? digits)?}.
   * Returns {@link Double#NaN} without advancing if no valid finite number
   * starts at the current position.
   */
  double readNumber() {
    final int start = this.pos;
    int idx = start;
    if (idx >= this.length) {
      return Double.NaN;
    }

    char ch = this.input.charAt(idx);
    if (ch == '+' || ch == '-') {
      idx++;
    }

    boolean hasIntDigits = false;
    while (idx < this.length && isDigit(this.input.charAt(idx))) {
      hasIntDigits = true;
      idx++;
    }

    boolean hasFracDigits = false;
    if (idx < this.length && this.input.charAt(idx) == '.') {
      idx++;
      while (idx < this.length && isDigit(this.input.charAt(idx))) {
        hasFracDigits = true;
        idx++;
      }
    }

    if (!hasIntDigits && !hasFracDigits) {
      return Double.NaN;
    }

    final int afterMantissa = idx;
    if (idx < this.length) {
      ch = this.input.charAt(idx);
      if (ch == 'e' || ch == 'E') {
        idx++;
        if (idx < this.length) {
          final char sign = this.input.charAt(idx);
          if (sign == '+' || sign == '-') {
            idx++;
          }
        }
        boolean hasExpDigits = false;
        while (idx < this.length && isDigit(this.input.charAt(idx))) {
          hasExpDigits = true;
          idx++;
        }
        if (!hasExpDigits) {
          // Backtrack incomplete exponent so the valid mantissa is retained.
          idx = afterMantissa;
        }
      }
    }

    final double value;
    try {
      value = Double.parseDouble(this.input.substring(start, idx));
    } catch (final NumberFormatException e) {
      return Double.NaN;
    }
    if (!Double.isFinite(value)) {
      return Double.NaN;
    }
    this.pos = idx;
    return value;
  }

  /**
   * Parses a single SVG arc flag digit ({@code '0'} or {@code '1'}). Returns
   * {@code -1} without advancing if the current character is neither.
   */
  int readFlag() {
    if (this.pos >= this.length) {
      return -1;
    }
    final char ch = this.input.charAt(this.pos);
    if (ch == '0') {
      this.pos++;
      return 0;
    }
    if (ch == '1') {
      this.pos++;
      return 1;
    }
    return -1;
  }

  static boolean isSvgWhitespace(final char ch) {
    return ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' || ch == '\f';
  }

  private static boolean isDigit(final char ch) {
    return ch >= '0' && ch <= '9';
  }
}
