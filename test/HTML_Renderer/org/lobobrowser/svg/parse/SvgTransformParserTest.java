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

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SvgTransformParserTest {

  private static Point2D transform(final String spec, final double x, final double y) {
    final AffineTransform tx = SvgTransformParser.parse(spec);
    assertNotNull(tx, "Expected valid transform for: " + spec);
    return tx.transform(new Point2D.Double(x, y), null);
  }

  @Test
  void supportsAllSixTransformFunctionsAndOptionalArguments() {
    final Point2D m = transform("matrix(1 0 0 1 5 -3)", 2.0, 4.0);
    assertEquals(7.0, m.getX(), 1e-9);
    assertEquals(1.0, m.getY(), 1e-9);

    final Point2D t1 = transform("translate(10)", 2.0, 3.0);
    assertEquals(12.0, t1.getX(), 1e-9);
    assertEquals(3.0, t1.getY(), 1e-9);

    final Point2D t2 = transform("translate(10, -5)", 2.0, 3.0);
    assertEquals(12.0, t2.getX(), 1e-9);
    assertEquals(-2.0, t2.getY(), 1e-9);

    final Point2D s1 = transform("scale(3)", 2.0, 4.0);
    assertEquals(6.0, s1.getX(), 1e-9);
    assertEquals(12.0, s1.getY(), 1e-9);

    final Point2D s2 = transform("scale(2, 5)", 3.0, 4.0);
    assertEquals(6.0, s2.getX(), 1e-9);
    assertEquals(20.0, s2.getY(), 1e-9);

    final Point2D r1 = transform("rotate(90)", 1.0, 0.0);
    assertEquals(0.0, r1.getX(), 1e-9);
    assertEquals(1.0, r1.getY(), 1e-9);

    final Point2D r3 = transform("rotate(90 10 10)", 11.0, 10.0);
    assertEquals(10.0, r3.getX(), 1e-9);
    assertEquals(11.0, r3.getY(), 1e-9);

    final Point2D sx = transform("skewX(45)", 0.0, 10.0);
    assertEquals(10.0, sx.getX(), 1e-9);
    assertEquals(10.0, sx.getY(), 1e-9);

    final Point2D sy = transform("skewY(45)", 10.0, 0.0);
    assertEquals(10.0, sy.getX(), 1e-9);
    assertEquals(10.0, sy.getY(), 1e-9);
  }

  @Test
  void composesTransformsLeftToRight() {
    final Point2D ts = transform("translate(10, 0) scale(2)", 3.0, 4.0);
    assertEquals(16.0, ts.getX(), 1e-9);
    assertEquals(8.0, ts.getY(), 1e-9);

    final Point2D st = transform("scale(2), translate(10, 0)", 3.0, 4.0);
    assertEquals(26.0, st.getX(), 1e-9);
    assertEquals(8.0, st.getY(), 1e-9);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {
      "   ",
      "unknown(10)",
      "translate",
      "translate()",
      "translate(1 2 3)",
      "scale(1 2 3)",
      "rotate(45 1)",
      "matrix(1 2 3 4 5)",
      "skewX(1 2)",
      "skewY()",
      "translate(10) garbage"
  })
  void rejectsMalformedTransforms(final String raw) {
    assertNull(SvgTransformParser.parse(raw));
  }
}
