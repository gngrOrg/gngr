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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SvgNumberScannerTest {

  @ParameterizedTest
  @CsvSource({
      "42, 42.0, 2",
      "-15, -15.0, 3",
      "+7, 7.0, 2",
      "3.14, 3.14, 4",
      ".5, 0.5, 2",
      "-.25, -0.25, 4",
      "5., 5.0, 2",
      "1e-3, 0.001, 4",
      "2.5E+4, 25000.0, 6",
      "1e, 1.0, 1",
      "1e+, 1.0, 1"
  })
  void readNumberParsesValidAndBacktracksIncompleteExponent(final String input, final double expected, final int endPos) {
    final SvgNumberScanner scanner = new SvgNumberScanner(input);
    assertTrue(scanner.isNumberStart());
    assertEquals(expected, scanner.readNumber(), 1e-12);
    assertEquals(endPos, scanner.position());
  }

  @Test
  void readNumberHandlesCompactSignsAndChainedDecimals() {
    final SvgNumberScanner signs = new SvgNumberScanner("10-5+3");
    assertEquals(10.0, signs.readNumber(), 1e-12);
    assertEquals(-5.0, signs.readNumber(), 1e-12);
    assertEquals(3.0, signs.readNumber(), 1e-12);
    assertFalse(signs.hasMore());

    final SvgNumberScanner dots = new SvgNumberScanner(".5.3-.2");
    assertEquals(0.5, dots.readNumber(), 1e-12);
    assertEquals(0.3, dots.readNumber(), 1e-12);
    assertEquals(-0.2, dots.readNumber(), 1e-12);
    assertFalse(dots.hasMore());
  }

  @Test
  void readNumberRejectsInvalidStartAndOverflowWithoutAdvancing() {
    for (final String bad : new String[] { "", ".", "+", "-", "+.", "abc", "1e9999" }) {
      final SvgNumberScanner scanner = new SvgNumberScanner(bad);
      assertTrue(Double.isNaN(scanner.readNumber()), "Expected NaN for: " + bad);
      assertEquals(0, scanner.position(), "Cursor should not advance for: " + bad);
    }
    assertFalse(new SvgNumberScanner(".").isNumberStart());
    assertFalse(new SvgNumberScanner("+.").isNumberStart());
    assertFalse(new SvgNumberScanner("-").isNumberStart());
    assertTrue(new SvgNumberScanner("-.5").isNumberStart());
  }

  @Test
  void commaWhitespaceAndCompactArcFlags() {
    final SvgNumberScanner scanner = new SvgNumberScanner(" \t , \n 0110 2");
    scanner.skipCommaWhitespace();
    assertEquals(0, scanner.readFlag());
    assertEquals(1, scanner.readFlag());
    assertEquals(1, scanner.readFlag());
    assertEquals(0, scanner.readFlag());
    scanner.skipCommaWhitespace();
    assertEquals(-1, scanner.readFlag());
    assertEquals(2.0, scanner.readNumber(), 1e-12);
  }
}
