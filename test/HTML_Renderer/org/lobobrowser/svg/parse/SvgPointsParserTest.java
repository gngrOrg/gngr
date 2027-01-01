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

import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SvgPointsParserTest {

  private static List<Integer> segmentTypes(final Path2D path) {
    final List<Integer> types = new ArrayList<>();
    final PathIterator it = path.getPathIterator(null);
    final double[] coords = new double[6];
    while (!it.isDone()) {
      types.add(it.currentSegment(coords));
      it.next();
    }
    return types;
  }

  @Test
  void parsesPolylineAndPolygonPointsWithCompactSeparators() {
    final Path2D.Double open = SvgPointsParser.parse("0,0 10-5 20,10", false);
    assertNotNull(open);
    assertEquals(List.of(PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO, PathIterator.SEG_LINETO), segmentTypes(open));
    assertEquals(20.0, open.getCurrentPoint().getX(), 1e-9);
    assertEquals(10.0, open.getCurrentPoint().getY(), 1e-9);

    final Path2D.Double closed = SvgPointsParser.parse("0 0, 10 0 5 10", true);
    assertNotNull(closed);
    assertEquals(
        List.of(PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO, PathIterator.SEG_LINETO, PathIterator.SEG_CLOSE),
        segmentTypes(closed));
    assertEquals(0.0, closed.getCurrentPoint().getX(), 1e-9);
    assertEquals(0.0, closed.getCurrentPoint().getY(), 1e-9);
  }

  @Test
  void truncatesOddTrailingCoordinateAndRejectsEmpty() {
    final Path2D.Double truncated = SvgPointsParser.parse("1 2 3 4 5", false);
    assertNotNull(truncated);
    assertEquals(List.of(PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO), segmentTypes(truncated));
    assertEquals(3.0, truncated.getCurrentPoint().getX(), 1e-9);
    assertEquals(4.0, truncated.getCurrentPoint().getY(), 1e-9);

    assertNull(SvgPointsParser.parse(null, false));
    assertNull(SvgPointsParser.parse("   ", true));
    assertNull(SvgPointsParser.parse("10", false));
    assertNull(SvgPointsParser.parse("abc", false));
  }
}
