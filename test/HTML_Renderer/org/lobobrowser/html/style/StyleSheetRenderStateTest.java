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
package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StyleSheetRenderStateTest {

  @ParameterizedTest
  @CsvSource({
      "top, 50, false, 0, false",
      "bottom, 50, false, 100, false",
      "left, 0, false, 50, false",
      "right, 100, false, 50, false",
      "center, 50, false, 50, false",
      "25%, 25, false, 50, false",
      "top center, 50, false, 0, false",
      "bottom center, 50, false, 100, false",
      "TOP CENTER, 50, false, 0, false",
      "BOTTOM CENTER, 50, false, 100, false",
      "top left, 0, false, 0, false",
      "top right, 100, false, 0, false",
      "bottom left, 0, false, 100, false",
      "bottom right, 100, false, 100, false",
      "center left, 0, false, 50, false",
      "center right, 100, false, 50, false",
      "center top, 50, false, 0, false",
      "center bottom, 50, false, 100, false",
      "center center, 50, false, 50, false",
      "left top, 0, false, 0, false",
      "left center, 0, false, 50, false",
      "left bottom, 0, false, 100, false",
      "right top, 100, false, 0, false",
      "right center, 100, false, 50, false",
      "right bottom, 100, false, 100, false",
      "20% 80%, 20, false, 80, false",
      "20% bottom, 20, false, 100, false",
      "right 75%, 100, false, 75, false"
  })
  void applyBackgroundPositionHandlesKeywordsAndPercentages(final String position,
      final int expectedX, final boolean expectedXAbs, final int expectedY, final boolean expectedYAbs) {
    final StyleSheetRenderState rs = new StyleSheetRenderState(null);
    final BackgroundInfo binfo = new BackgroundInfo();

    rs.applyBackgroundPosition(binfo, position);

    assertEquals(expectedX, binfo.backgroundXPosition);
    assertEquals(expectedXAbs, binfo.backgroundXPositionAbsolute);
    assertEquals(expectedY, binfo.backgroundYPosition);
    assertEquals(expectedYAbs, binfo.backgroundYPositionAbsolute);
  }

  @Test
  void applyBackgroundPositionHandlesPixelLengths() {
    final StyleSheetRenderState rs = new StyleSheetRenderState(null);
    final int px12 = HtmlValues.getPixelSize("12px", rs, 0);
    final int px24 = HtmlValues.getPixelSize("24px", rs, 0);

    final BackgroundInfo both = new BackgroundInfo();
    rs.applyBackgroundPosition(both, "12px 24px");
    assertEquals(px12, both.backgroundXPosition);
    assertEquals(true, both.backgroundXPositionAbsolute);
    assertEquals(px24, both.backgroundYPosition);
    assertEquals(true, both.backgroundYPositionAbsolute);

    final BackgroundInfo single = new BackgroundInfo();
    rs.applyBackgroundPosition(single, "12px");
    assertEquals(px12, single.backgroundXPosition);
    assertEquals(true, single.backgroundXPositionAbsolute);
    assertEquals(50, single.backgroundYPosition);
    assertEquals(false, single.backgroundYPositionAbsolute);

    final BackgroundInfo leftPx = new BackgroundInfo();
    rs.applyBackgroundPosition(leftPx, "left 24px");
    assertEquals(0, leftPx.backgroundXPosition);
    assertEquals(false, leftPx.backgroundXPositionAbsolute);
    assertEquals(px24, leftPx.backgroundYPosition);
    assertEquals(true, leftPx.backgroundYPositionAbsolute);

    final BackgroundInfo pxBottom = new BackgroundInfo();
    rs.applyBackgroundPosition(pxBottom, "12px bottom");
    assertEquals(px12, pxBottom.backgroundXPosition);
    assertEquals(true, pxBottom.backgroundXPositionAbsolute);
    assertEquals(100, pxBottom.backgroundYPosition);
    assertEquals(false, pxBottom.backgroundYPositionAbsolute);
  }
}
