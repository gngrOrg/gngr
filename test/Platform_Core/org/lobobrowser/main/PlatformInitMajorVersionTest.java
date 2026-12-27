/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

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
package org.lobobrowser.main;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

class PlatformInitMajorVersionTest {

  @ParameterizedTest
  @CsvSource({
      "0.4.0-next, 0",
      "1.2.3, 1",
      "12.0.1-beta, 12",
      "2, 2",
      "' 3.5 ', 3",
      "abc, 0"
  })
  void extractsLeadingNumericSegment(final String input, final String expected) {
    assertEquals(expected, PlatformInit.extractMajorVersion(input));
  }

  @ParameterizedTest
  @NullAndEmptySource
  void nullOrEmptyVersionDefaultsToZero(final String input) {
    assertEquals("0", PlatformInit.extractMajorVersion(input));
  }

  @Test
  void releaseMajorVersionMatchesReleaseProperties() {
    assertEquals("0", PlatformInit.getInstance().getReleaseMajorVersion());
  }
}
