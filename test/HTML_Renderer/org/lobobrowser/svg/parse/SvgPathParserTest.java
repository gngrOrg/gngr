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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SvgPathParserTest {

  private static List<double[]> readSegments(final Path2D path) {
    final List<double[]> segs = new ArrayList<>();
    final PathIterator it = path.getPathIterator(null);
    final double[] coords = new double[6];
    while (!it.isDone()) {
      final int type = it.currentSegment(coords);
      segs.add(new double[] { type, coords[0], coords[1], coords[2], coords[3], coords[4], coords[5] });
      it.next();
    }
    return segs;
  }

  @Test
  void supportsMoveLineHVAndCloseWithImplicitRepeat() {
    final Path2D.Double path = SvgPathParser.parse("m 10 20 5 5 L 30 25 H 40 h -10 V 50 v -10 Z");
    final List<double[]> segs = readSegments(path);
    assertEquals(8, segs.size());
    assertEquals(PathIterator.SEG_MOVETO, (int) segs.get(0)[0]);
    assertEquals(10.0, segs.get(0)[1], 1e-9);
    assertEquals(20.0, segs.get(0)[2], 1e-9);
    // Implicit 'l' after 'm'.
    assertEquals(15.0, segs.get(1)[1], 1e-9);
    assertEquals(25.0, segs.get(1)[2], 1e-9);
    assertEquals(30.0, segs.get(2)[1], 1e-9);
    assertEquals(25.0, segs.get(2)[2], 1e-9);
    assertEquals(40.0, segs.get(3)[1], 1e-9);
    assertEquals(30.0, segs.get(4)[1], 1e-9);
    assertEquals(50.0, segs.get(5)[2], 1e-9);
    assertEquals(40.0, segs.get(6)[2], 1e-9);
    assertEquals(PathIterator.SEG_CLOSE, (int) segs.get(7)[0]);

    final Path2D.Double closed = SvgPathParser.parse("M 5 5 L 20 5 L 20 20 Z");
    assertEquals(5.0, closed.getCurrentPoint().getX(), 1e-9);
    assertEquals(5.0, closed.getCurrentPoint().getY(), 1e-9);
  }

  @Test
  void supportsCubicAndSmoothCubicReflectionRules() {
    final Path2D.Double reflected = SvgPathParser.parse("M 0 0 C 10 20 30 20 40 0 S 70 -20 80 0");
    final List<double[]> segs = readSegments(reflected);
    assertEquals(3, segs.size());
    // Reflected control point of (30, 20) across (40, 0) is (50, -20).
    assertEquals(PathIterator.SEG_CUBICTO, (int) segs.get(2)[0]);
    assertEquals(50.0, segs.get(2)[1], 1e-9);
    assertEquals(-20.0, segs.get(2)[2], 1e-9);

    final Path2D.Double notReflected = SvgPathParser.parse("M 0 0 L 40 0 S 70 -20 80 0");
    final List<double[]> segs2 = readSegments(notReflected);
    // After L, first control point equals current point (40, 0).
    assertEquals(40.0, segs2.get(2)[1], 1e-9);
    assertEquals(0.0, segs2.get(2)[2], 1e-9);
  }

  @Test
  void supportsQuadAndSmoothQuadReflectionRules() {
    final Path2D.Double reflected = SvgPathParser.parse("M 0 0 Q 20 40 40 0 T 80 0");
    final List<double[]> segs = readSegments(reflected);
    assertEquals(3, segs.size());
    assertEquals(PathIterator.SEG_QUADTO, (int) segs.get(2)[0]);
    // Reflected control point of (20, 40) across (40, 0) is (60, -40).
    assertEquals(60.0, segs.get(2)[1], 1e-9);
    assertEquals(-40.0, segs.get(2)[2], 1e-9);

    final Path2D.Double notReflected = SvgPathParser.parse("M 0 0 L 40 0 T 80 0");
    final List<double[]> segs2 = readSegments(notReflected);
    assertEquals(40.0, segs2.get(2)[1], 1e-9);
    assertEquals(0.0, segs2.get(2)[2], 1e-9);
  }

  @Test
  void supportsCompactArcFlagsGeometryAndZeroRadiusFallback() {
    // Upper semicircle from (0, 0) to (10, 0) with radius 5, sweep=1.
    final Path2D.Double semi = SvgPathParser.parse("M 0 0 a5 5 0 0110 0");
    assertEquals(10.0, semi.getCurrentPoint().getX(), 1e-9);
    assertEquals(0.0, semi.getCurrentPoint().getY(), 1e-9);
    final Rectangle2D bounds = semi.getBounds2D();
    assertEquals(0.0, bounds.getMinX(), 1e-2);
    assertEquals(10.0, bounds.getMaxX(), 1e-2);
    assertEquals(-5.0, bounds.getMinY(), 1e-2);
    assertEquals(0.0, bounds.getMaxY(), 1e-2);

    // Radii too small: scaled up from r=2 to r=5 for distance 10.
    final Path2D.Double scaled = SvgPathParser.parse("M 0 0 A 2 2 0 0 0 10 0");
    assertEquals(10.0, scaled.getCurrentPoint().getX(), 1e-9);
    assertEquals(5.0, scaled.getBounds2D().getMaxY(), 1e-2);

    // Zero radius falls back to lineTo.
    final Path2D.Double lineFallback = SvgPathParser.parse("M 0 0 A 0 10 0 0 1 20 10");
    final List<double[]> lineSegs = readSegments(lineFallback);
    assertEquals(2, lineSegs.size());
    assertEquals(PathIterator.SEG_LINETO, (int) lineSegs.get(1)[0]);
    assertEquals(20.0, lineSegs.get(1)[1], 1e-9);
    assertEquals(10.0, lineSegs.get(1)[2], 1e-9);

    // Rotated ellipse arc ends at target and produces cubic curves.
    final Path2D.Double rotated = SvgPathParser.parse("M 0 0 A 10 5 45 1 1 10 10");
    assertEquals(10.0, rotated.getCurrentPoint().getX(), 1e-9);
    assertEquals(10.0, rotated.getCurrentPoint().getY(), 1e-9);
    assertTrue(readSegments(rotated).size() >= 3);
  }

  @Test
  void rejectsInvalidInitialCommandAndTruncatesOnError() {
    assertTrue(readSegments(SvgPathParser.parse(null)).isEmpty());
    assertTrue(readSegments(SvgPathParser.parse("")).isEmpty());
    assertTrue(readSegments(SvgPathParser.parse("L 10 10")).isEmpty());

    final Path2D.Double partial = SvgPathParser.parse("M 0 0 L 10 10 L 20");
    final List<double[]> segs = readSegments(partial);
    assertEquals(2, segs.size());
    assertEquals(10.0, partial.getCurrentPoint().getX(), 1e-9);
    assertEquals(10.0, partial.getCurrentPoint().getY(), 1e-9);
  }
}
