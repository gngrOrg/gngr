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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.svg.parse.SvgViewBox.Align;
import org.lobobrowser.svg.parse.SvgViewBox.MeetOrSlice;
import org.lobobrowser.svg.parse.SvgViewBox.PreserveAspectRatio;

class SvgViewBoxTest {

  @Test
  void parseViewBoxHandlesValidZeroAndNegativeValues() {
    final SvgViewBox vb = SvgViewBox.parseViewBox("10, -20  100,50");
    assertNotNull(vb);
    assertEquals(10.0, vb.minX(), 1e-9);
    assertEquals(-20.0, vb.minY(), 1e-9);
    assertEquals(100.0, vb.width(), 1e-9);
    assertEquals(50.0, vb.height(), 1e-9);
    assertFalse(vb.isEmpty());

    final SvgViewBox zeroW = SvgViewBox.parseViewBox("0 0 0 100");
    assertNotNull(zeroW);
    assertTrue(zeroW.isEmpty());

    final SvgViewBox zeroH = SvgViewBox.parseViewBox("0 0 100 0");
    assertNotNull(zeroH);
    assertTrue(zeroH.isEmpty());
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { "   ", "0 0 -10 10", "0 0 10 -10", "0 0 10", "0 0 10 10 5", "0 0 10 abc" })
  void parseViewBoxRejectsInvalidValues(final String raw) {
    assertNull(SvgViewBox.parseViewBox(raw));
  }

  @Test
  void parsePreserveAspectRatioHandlesDefaultsDeferAndInvalid() {
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio(null));
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio("  "));
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio("defer"));
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio("invalid"));
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio("xMinYMin bad"));
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio("xMinYMin meet extra"));
    assertEquals(PreserveAspectRatio.DEFAULT, SvgViewBox.parsePreserveAspectRatio("none extra"));

    assertEquals(new PreserveAspectRatio(Align.NONE, MeetOrSlice.MEET), SvgViewBox.parsePreserveAspectRatio("none"));
    assertEquals(new PreserveAspectRatio(Align.NONE, MeetOrSlice.MEET), SvgViewBox.parsePreserveAspectRatio("none slice"));
    assertEquals(new PreserveAspectRatio(Align.X_MIN_Y_MAX, MeetOrSlice.SLICE), SvgViewBox.parsePreserveAspectRatio("defer xMinYMax slice"));
  }

  @ParameterizedTest
  @CsvSource({
      "none, 0.0, 0.0, 200.0, 100.0",
      "xMinYMin meet, 0.0, 0.0, 100.0, 100.0",
      "xMidYMin meet, 50.0, 0.0, 150.0, 100.0",
      "xMaxYMin meet, 100.0, 0.0, 200.0, 100.0",
      "xMinYMid meet, 0.0, 0.0, 100.0, 100.0",
      "xMidYMid meet, 50.0, 0.0, 150.0, 100.0",
      "xMaxYMid meet, 100.0, 0.0, 200.0, 100.0",
      "xMinYMax meet, 0.0, 0.0, 100.0, 100.0",
      "xMidYMax meet, 50.0, 0.0, 150.0, 100.0",
      "xMaxYMax meet, 100.0, 0.0, 200.0, 100.0",
      "xMinYMin slice, 0.0, 0.0, 200.0, 200.0",
      "xMidYMid slice, 0.0, -50.0, 200.0, 150.0",
      "xMaxYMax slice, 0.0, -100.0, 200.0, 100.0"
  })
  void computeTransformAlignsHorizontalSlackAndSlice(
      final String parSpec,
      final double expX0,
      final double expY0,
      final double expX1,
      final double expY1) {
    final SvgViewBox vb = new SvgViewBox(0, 0, 100, 100);
    final AffineTransform tx = vb.computeTransform(200, 100, SvgViewBox.parsePreserveAspectRatio(parSpec));
    final Point2D p0 = tx.transform(new Point2D.Double(0, 0), null);
    final Point2D p1 = tx.transform(new Point2D.Double(100, 100), null);
    assertEquals(expX0, p0.getX(), 1e-9);
    assertEquals(expY0, p0.getY(), 1e-9);
    assertEquals(expX1, p1.getX(), 1e-9);
    assertEquals(expY1, p1.getY(), 1e-9);
  }

  @ParameterizedTest
  @CsvSource({
      "xMinYMin meet, 0.0, 0.0, 100.0, 50.0",
      "xMinYMid meet, 0.0, 25.0, 100.0, 75.0",
      "xMinYMax meet, 0.0, 50.0, 100.0, 100.0",
      "xMinYMin slice, 0.0, 0.0, 200.0, 100.0",
      "xMidYMid slice, -50.0, 0.0, 150.0, 100.0",
      "xMaxYMax slice, -100.0, 0.0, 100.0, 100.0"
  })
  void computeTransformAlignsVerticalSlackAndSlice(
      final String parSpec,
      final double expX0,
      final double expY0,
      final double expX1,
      final double expY1) {
    final SvgViewBox vb = new SvgViewBox(0, 0, 100, 50);
    final AffineTransform tx = vb.computeTransform(100, 100, SvgViewBox.parsePreserveAspectRatio(parSpec));
    final Point2D p0 = tx.transform(new Point2D.Double(0, 0), null);
    final Point2D p1 = tx.transform(new Point2D.Double(100, 50), null);
    assertEquals(expX0, p0.getX(), 1e-9);
    assertEquals(expY0, p0.getY(), 1e-9);
    assertEquals(expX1, p1.getX(), 1e-9);
    assertEquals(expY1, p1.getY(), 1e-9);
  }

  @Test
  void computeTransformSliceAndNonZeroOrigin() {
    final SvgViewBox vb = new SvgViewBox(10, 20, 100, 100);
    final AffineTransform sliceMid = vb.computeTransform(200, 100, SvgViewBox.parsePreserveAspectRatio("xMidYMid slice"));
    final Point2D topLeft = sliceMid.transform(new Point2D.Double(10, 20), null);
    final Point2D bottomRight = sliceMid.transform(new Point2D.Double(110, 120), null);
    assertEquals(0.0, topLeft.getX(), 1e-9);
    assertEquals(-50.0, topLeft.getY(), 1e-9);
    assertEquals(200.0, bottomRight.getX(), 1e-9);
    assertEquals(150.0, bottomRight.getY(), 1e-9);

    final AffineTransform emptyTx = new SvgViewBox(0, 0, 0, 50).computeTransform(200, 100, PreserveAspectRatio.DEFAULT);
    assertTrue(emptyTx.isIdentity());
  }
}
