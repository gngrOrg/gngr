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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SvgLengthParserTest {

  @ParameterizedTest
  @CsvSource({
      "12, 12.0",
      "12px, 12.0",
      "12PX, 12.0",
      "72pt, 96.0",
      "1pc, 16.0",
      "1in, 96.0",
      "2.54cm, 96.0",
      "25.4mm, 96.0",
      "2em, 40.0",
      "2rem, 32.0",
      "50%, 100.0",
      "  -10.5px  , -10.5"
  })
  void parseAndResolveSupportsAllUnits(final String raw, final double expected) {
    final SvgLengthParser.Length parsed = SvgLengthParser.parse(raw);
    assertNotNull(parsed);
    assertEquals(expected, SvgLengthParser.resolve(parsed, 200.0, 20.0, 16.0), 1e-6);
    assertEquals(expected, SvgLengthParser.parseAndResolve(raw, 200.0, 20.0, 16.0, -1.0), 1e-6);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { "   ", "auto", "10vw", "10px extra", "px", "1e9999px" })
  void parseRejectsInvalidLengths(final String raw) {
    assertNull(SvgLengthParser.parse(raw));
    assertEquals(42.0, SvgLengthParser.parseAndResolve(raw, 200.0, 20.0, 16.0, 42.0), 1e-9);
  }

  @Test
  void parseOpacityClampsAndSupportsPercent() {
    assertEquals(0.0, SvgLengthParser.parseOpacity("-0.5", 1.0), 1e-9);
    assertEquals(0.25, SvgLengthParser.parseOpacity("0.25", 1.0), 1e-9);
    assertEquals(0.5, SvgLengthParser.parseOpacity("50%", 1.0), 1e-9);
    assertEquals(1.0, SvgLengthParser.parseOpacity("1.8", 0.5), 1e-9);
    assertEquals(0.7, SvgLengthParser.parseOpacity("10px", 0.7), 1e-9);
    assertEquals(0.7, SvgLengthParser.parseOpacity("bad", 0.7), 1e-9);
    assertEquals(0.7, SvgLengthParser.parseOpacity(null, 0.7), 1e-9);
  }
}
