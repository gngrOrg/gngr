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

import java.awt.geom.Path2D;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Parses SVG path data ({@code d} attribute) supporting all SVG 1.1/2 commands
 * ({@code M/m}, {@code L/l}, {@code H/h}, {@code V/v}, {@code C/c},
 * {@code S/s}, {@code Q/q}, {@code T/t}, {@code A/a}, {@code Z/z}).
 */
public final class SvgPathParser {

  private SvgPathParser() {
  }

  /**
   * Parses {@code d} into a {@link Path2D.Double}. If a syntax error or
   * premature end of input is encountered, parsing stops and the valid segments
   * parsed up to that point are returned.
   */
  public static Path2D.Double parse(final @Nullable String d) {
    final Path2D.Double path = new Path2D.Double();
    if (d == null) {
      return path;
    }

    final SvgNumberScanner scanner = new SvgNumberScanner(d);
    double cx = 0.0;
    double cy = 0.0;
    double sx = 0.0;
    double sy = 0.0;
    double lastCtrlX = 0.0;
    double lastCtrlY = 0.0;
    char cmd = 0;
    char prevCmd = 0;
    boolean hasStarted = false;

    while (scanner.hasMore()) {
      scanner.skipCommaWhitespace();
      if (!scanner.hasMore()) {
        break;
      }

      final char next = scanner.peek();
      if (isCommand(next)) {
        cmd = scanner.advance();
        if (!hasStarted && cmd != 'M' && cmd != 'm') {
          break;
        }
      } else if (cmd == 0 || cmd == 'Z' || cmd == 'z') {
        break;
      }

      switch (cmd) {
        case 'M', 'm' -> {
          final boolean rel = cmd == 'm';
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return path;
          }
          cx = rel && hasStarted ? cx + x : x;
          cy = rel && hasStarted ? cy + y : y;
          sx = cx;
          sy = cy;
          path.moveTo(cx, cy);
          hasStarted = true;
          prevCmd = cmd;
          // Implicit repeat command after moveto is lineto.
          cmd = rel ? 'l' : 'L';
        }
        case 'L', 'l' -> {
          final boolean rel = cmd == 'l';
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return path;
          }
          cx = rel ? cx + x : x;
          cy = rel ? cy + y : y;
          path.lineTo(cx, cy);
          prevCmd = cmd;
        }
        case 'H', 'h' -> {
          final boolean rel = cmd == 'h';
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          if (!Double.isFinite(x)) {
            return path;
          }
          cx = rel ? cx + x : x;
          path.lineTo(cx, cy);
          prevCmd = cmd;
        }
        case 'V', 'v' -> {
          final boolean rel = cmd == 'v';
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!Double.isFinite(y)) {
            return path;
          }
          cy = rel ? cy + y : y;
          path.lineTo(cx, cy);
          prevCmd = cmd;
        }
        case 'C', 'c' -> {
          final boolean rel = cmd == 'c';
          scanner.skipCommaWhitespace();
          final double x1 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y1 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double x2 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y2 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!allFinite(x1, y1, x2, y2, x, y)) {
            return path;
          }
          final double ax1 = rel ? cx + x1 : x1;
          final double ay1 = rel ? cy + y1 : y1;
          final double ax2 = rel ? cx + x2 : x2;
          final double ay2 = rel ? cy + y2 : y2;
          final double ax = rel ? cx + x : x;
          final double ay = rel ? cy + y : y;
          path.curveTo(ax1, ay1, ax2, ay2, ax, ay);
          lastCtrlX = ax2;
          lastCtrlY = ay2;
          cx = ax;
          cy = ay;
          prevCmd = cmd;
        }
        case 'S', 's' -> {
          final boolean rel = cmd == 's';
          scanner.skipCommaWhitespace();
          final double x2 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y2 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!allFinite(x2, y2, x, y)) {
            return path;
          }
          final double ax1;
          final double ay1;
          if (prevCmd == 'C' || prevCmd == 'c' || prevCmd == 'S' || prevCmd == 's') {
            ax1 = 2.0 * cx - lastCtrlX;
            ay1 = 2.0 * cy - lastCtrlY;
          } else {
            ax1 = cx;
            ay1 = cy;
          }
          final double ax2 = rel ? cx + x2 : x2;
          final double ay2 = rel ? cy + y2 : y2;
          final double ax = rel ? cx + x : x;
          final double ay = rel ? cy + y : y;
          path.curveTo(ax1, ay1, ax2, ay2, ax, ay);
          lastCtrlX = ax2;
          lastCtrlY = ay2;
          cx = ax;
          cy = ay;
          prevCmd = cmd;
        }
        case 'Q', 'q' -> {
          final boolean rel = cmd == 'q';
          scanner.skipCommaWhitespace();
          final double x1 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y1 = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!allFinite(x1, y1, x, y)) {
            return path;
          }
          final double ax1 = rel ? cx + x1 : x1;
          final double ay1 = rel ? cy + y1 : y1;
          final double ax = rel ? cx + x : x;
          final double ay = rel ? cy + y : y;
          path.quadTo(ax1, ay1, ax, ay);
          lastCtrlX = ax1;
          lastCtrlY = ay1;
          cx = ax;
          cy = ay;
          prevCmd = cmd;
        }
        case 'T', 't' -> {
          final boolean rel = cmd == 't';
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return path;
          }
          final double ax1;
          final double ay1;
          if (prevCmd == 'Q' || prevCmd == 'q' || prevCmd == 'T' || prevCmd == 't') {
            ax1 = 2.0 * cx - lastCtrlX;
            ay1 = 2.0 * cy - lastCtrlY;
          } else {
            ax1 = cx;
            ay1 = cy;
          }
          final double ax = rel ? cx + x : x;
          final double ay = rel ? cy + y : y;
          path.quadTo(ax1, ay1, ax, ay);
          lastCtrlX = ax1;
          lastCtrlY = ay1;
          cx = ax;
          cy = ay;
          prevCmd = cmd;
        }
        case 'A', 'a' -> {
          final boolean rel = cmd == 'a';
          scanner.skipCommaWhitespace();
          final double rx = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double ry = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double xAxisRotation = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final int largeArcFlag = scanner.readFlag();
          scanner.skipCommaWhitespace();
          final int sweepFlag = scanner.readFlag();
          scanner.skipCommaWhitespace();
          final double x = scanner.readNumber();
          scanner.skipCommaWhitespace();
          final double y = scanner.readNumber();
          if (!allFinite(rx, ry, xAxisRotation, x, y) || largeArcFlag < 0 || sweepFlag < 0) {
            return path;
          }
          final double ax = rel ? cx + x : x;
          final double ay = rel ? cy + y : y;
          appendArc(path, cx, cy, rx, ry, xAxisRotation, largeArcFlag == 1, sweepFlag == 1, ax, ay);
          cx = ax;
          cy = ay;
          prevCmd = cmd;
        }
        case 'Z', 'z' -> {
          path.closePath();
          cx = sx;
          cy = sy;
          prevCmd = cmd;
        }
        default -> {
          return path;
        }
      }
    }

    return path;
  }

  /**
   * Appends an SVG elliptical arc from {@code (x1, y1)} to {@code (x2, y2)}
   * using W3C SVG 1.1 Appendix F.6.5/F.6.6 endpoint-to-center conversion and
   * approximating each &le;90&deg; segment with a cubic B&eacute;zier curve.
   */
  private static void appendArc(
      final Path2D.Double path,
      final double x1,
      final double y1,
      final double rx,
      final double ry,
      final double xAxisRotationDeg,
      final boolean largeArcFlag,
      final boolean sweepFlag,
      final double x2,
      final double y2) {
    if (x1 == x2 && y1 == y2) {
      return;
    }
    double rxAbs = Math.abs(rx);
    double ryAbs = Math.abs(ry);
    if (rxAbs == 0.0 || ryAbs == 0.0) {
      path.lineTo(x2, y2);
      return;
    }

    final double phi = Math.toRadians(xAxisRotationDeg % 360.0);
    final double cosPhi = Math.cos(phi);
    final double sinPhi = Math.sin(phi);

    // Step 1: Compute (x1', y1') in rotated ellipse frame.
    final double dx2 = (x1 - x2) / 2.0;
    final double dy2 = (y1 - y2) / 2.0;
    final double x1p = cosPhi * dx2 + sinPhi * dy2;
    final double y1p = -sinPhi * dx2 + cosPhi * dy2;

    // Ensure radii are large enough to reach both endpoints.
    double rxSq = rxAbs * rxAbs;
    double rySq = ryAbs * ryAbs;
    final double x1pSq = x1p * x1p;
    final double y1pSq = y1p * y1p;
    final double lambda = (x1pSq / rxSq) + (y1pSq / rySq);
    if (lambda > 1.0) {
      final double scale = Math.sqrt(lambda);
      rxAbs *= scale;
      ryAbs *= scale;
      rxSq = rxAbs * rxAbs;
      rySq = ryAbs * ryAbs;
    }

    // Step 2: Compute (cx', cy').
    final double sign = (largeArcFlag == sweepFlag) ? -1.0 : 1.0;
    final double num = Math.max(0.0, rxSq * rySq - rxSq * y1pSq - rySq * x1pSq);
    final double den = rxSq * y1pSq + rySq * x1pSq;
    final double coef = den == 0.0 ? 0.0 : sign * Math.sqrt(num / den);
    final double cxp = coef * (rxAbs * y1p / ryAbs);
    final double cyp = coef * -(ryAbs * x1p / rxAbs);

    // Step 3: Compute center (cx, cy) in user space.
    final double arcCx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2.0;
    final double arcCy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2.0;

    // Step 4: Compute start angle and sweep angle.
    final double ux = (x1p - cxp) / rxAbs;
    final double uy = (y1p - cyp) / ryAbs;
    final double vx = (-x1p - cxp) / rxAbs;
    final double vy = (-y1p - cyp) / ryAbs;
    final double theta1 = vectorAngle(1.0, 0.0, ux, uy);
    double dTheta = vectorAngle(ux, uy, vx, vy);
    if (!sweepFlag && dTheta > 0.0) {
      dTheta -= 2.0 * Math.PI;
    } else if (sweepFlag && dTheta < 0.0) {
      dTheta += 2.0 * Math.PI;
    }

    final int segments = Math.max(1, (int) Math.ceil(Math.abs(dTheta) / (Math.PI / 2.0)));
    final double delta = dTheta / segments;
    final double alpha = (4.0 / 3.0) * Math.tan(delta / 4.0);

    for (int i = 0; i < segments; i++) {
      final double t1 = theta1 + i * delta;
      final double t2 = t1 + delta;
      final double cos1 = Math.cos(t1);
      final double sin1 = Math.sin(t1);
      final double cos2 = Math.cos(t2);
      final double sin2 = Math.sin(t2);

      final double p1x = cos1 - alpha * sin1;
      final double p1y = sin1 + alpha * cos1;
      final double p2x = cos2 + alpha * sin2;
      final double p2y = sin2 - alpha * cos2;

      final double c1x = arcCx + cosPhi * rxAbs * p1x - sinPhi * ryAbs * p1y;
      final double c1y = arcCy + sinPhi * rxAbs * p1x + cosPhi * ryAbs * p1y;
      final double c2x = arcCx + cosPhi * rxAbs * p2x - sinPhi * ryAbs * p2y;
      final double c2y = arcCy + sinPhi * rxAbs * p2x + cosPhi * ryAbs * p2y;
      final double ex;
      final double ey;
      if (i == segments - 1) {
        ex = x2;
        ey = y2;
      } else {
        ex = arcCx + cosPhi * rxAbs * cos2 - sinPhi * ryAbs * sin2;
        ey = arcCy + sinPhi * rxAbs * cos2 + cosPhi * ryAbs * sin2;
      }
      path.curveTo(c1x, c1y, c2x, c2y, ex, ey);
    }
  }

  private static double vectorAngle(final double ux, final double uy, final double vx, final double vy) {
    final double len = Math.sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy));
    if (len == 0.0) {
      return 0.0;
    }
    final double dot = ux * vx + uy * vy;
    final double cos = Math.max(-1.0, Math.min(1.0, dot / len));
    final double angle = Math.acos(cos);
    return (ux * vy - uy * vx < 0.0) ? -angle : angle;
  }

  private static boolean isCommand(final char ch) {
    return switch (ch) {
      case 'M', 'm', 'L', 'l', 'H', 'h', 'V', 'v',
           'C', 'c', 'S', 's', 'Q', 'q', 'T', 't',
           'A', 'a', 'Z', 'z' -> true;
      default -> false;
    };
  }

  private static boolean allFinite(final double a, final double b, final double c, final double d) {
    return Double.isFinite(a) && Double.isFinite(b) && Double.isFinite(c) && Double.isFinite(d);
  }

  private static boolean allFinite(
      final double a, final double b, final double c, final double d, final double e) {
    return allFinite(a, b, c, d) && Double.isFinite(e);
  }

  private static boolean allFinite(
      final double a, final double b, final double c, final double d, final double e, final double f) {
    return allFinite(a, b, c, d, e) && Double.isFinite(f);
  }
}
