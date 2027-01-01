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
package org.lobobrowser.svg.render;

import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgPathParser;
import org.lobobrowser.svg.parse.SvgPointsParser;
import org.w3c.dom.Element;

/**
 * Converts basic SVG geometry elements into Java2D {@link Shape} instances.
 */
public final class SvgShapeBuilder {

  private SvgShapeBuilder() {
  }

  /**
   * Builds a {@link Shape} for the given lowercased SVG shape tag name, or
   * returns {@code null} if the element is unsupported or degenerate (e.g.,
   * zero width/height/radius or empty path).
   */
  public static @Nullable Shape buildShape(
      final String tagName,
      final Element element,
      final SvgStyle style,
      final double vpWidth,
      final double vpHeight) {
    final double fontSize = style.fontSize();
    final double rootFontSize = style.rootFontSize();
    final double diag = SvgStyle.normalizedDiagonal(vpWidth, vpHeight);

    return switch (tagName) {
      case "rect" -> buildRect(element, vpWidth, vpHeight, fontSize, rootFontSize);
      case "circle" -> buildCircle(element, vpWidth, vpHeight, diag, fontSize, rootFontSize);
      case "ellipse" -> buildEllipse(element, vpWidth, vpHeight, fontSize, rootFontSize);
      case "line" -> buildLine(element, vpWidth, vpHeight, fontSize, rootFontSize);
      case "polyline" -> buildPoints(element, false, style.fillRule());
      case "polygon" -> buildPoints(element, true, style.fillRule());
      case "path" -> buildPath(element, style.fillRule());
      default -> null;
    };
  }

  private static @Nullable Shape buildRect(
      final Element element,
      final double vpWidth,
      final double vpHeight,
      final double fontSize,
      final double rootFontSize) {
    final double x = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "x"), vpWidth, fontSize, rootFontSize, 0.0);
    final double y = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "y"), vpHeight, fontSize, rootFontSize, 0.0);
    final double width = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "width"), vpWidth, fontSize, rootFontSize, 0.0);
    final double height = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "height"), vpHeight, fontSize, rootFontSize, 0.0);
    if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
      return null;
    }

    final String rxAttr = SvgDom.getAttribute(element, "rx");
    final String ryAttr = SvgDom.getAttribute(element, "ry");
    double rx = rxAttr == null ? Double.NaN : SvgLengthParser.parseAndResolve(rxAttr, vpWidth, fontSize, rootFontSize, Double.NaN);
    double ry = ryAttr == null ? Double.NaN : SvgLengthParser.parseAndResolve(ryAttr, vpHeight, fontSize, rootFontSize, Double.NaN);

    final boolean hasRx = Double.isFinite(rx) && rx >= 0.0;
    final boolean hasRy = Double.isFinite(ry) && ry >= 0.0;
    if (hasRx && !hasRy) {
      ry = rx;
    } else if (!hasRx && hasRy) {
      rx = ry;
    } else if (!hasRx && !hasRy) {
      rx = 0.0;
      ry = 0.0;
    }

    rx = Math.min(rx, width / 2.0);
    ry = Math.min(ry, height / 2.0);
    if (rx > 0.0 && ry > 0.0) {
      return new RoundRectangle2D.Double(x, y, width, height, 2.0 * rx, 2.0 * ry);
    }
    return new Rectangle2D.Double(x, y, width, height);
  }

  private static @Nullable Shape buildCircle(
      final Element element,
      final double vpWidth,
      final double vpHeight,
      final double diag,
      final double fontSize,
      final double rootFontSize) {
    final double cx = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "cx"), vpWidth, fontSize, rootFontSize, 0.0);
    final double cy = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "cy"), vpHeight, fontSize, rootFontSize, 0.0);
    final double r = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "r"), diag, fontSize, rootFontSize, 0.0);
    if (!Double.isFinite(r) || r <= 0.0) {
      return null;
    }
    return new Ellipse2D.Double(cx - r, cy - r, 2.0 * r, 2.0 * r);
  }

  private static @Nullable Shape buildEllipse(
      final Element element,
      final double vpWidth,
      final double vpHeight,
      final double fontSize,
      final double rootFontSize) {
    final double cx = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "cx"), vpWidth, fontSize, rootFontSize, 0.0);
    final double cy = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "cy"), vpHeight, fontSize, rootFontSize, 0.0);
    final double rx = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "rx"), vpWidth, fontSize, rootFontSize, 0.0);
    final double ry = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "ry"), vpHeight, fontSize, rootFontSize, 0.0);
    if (!Double.isFinite(rx) || !Double.isFinite(ry) || rx <= 0.0 || ry <= 0.0) {
      return null;
    }
    return new Ellipse2D.Double(cx - rx, cy - ry, 2.0 * rx, 2.0 * ry);
  }

  private static Shape buildLine(
      final Element element,
      final double vpWidth,
      final double vpHeight,
      final double fontSize,
      final double rootFontSize) {
    final double x1 = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "x1"), vpWidth, fontSize, rootFontSize, 0.0);
    final double y1 = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "y1"), vpHeight, fontSize, rootFontSize, 0.0);
    final double x2 = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "x2"), vpWidth, fontSize, rootFontSize, 0.0);
    final double y2 = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(element, "y2"), vpHeight, fontSize, rootFontSize, 0.0);
    return new Line2D.Double(x1, y1, x2, y2);
  }

  private static @Nullable Shape buildPoints(final Element element, final boolean close, final int fillRule) {
    final Path2D.Double path = SvgPointsParser.parse(SvgDom.getAttribute(element, "points"), close);
    if (path == null) {
      return null;
    }
    path.setWindingRule(fillRule);
    return path;
  }

  private static @Nullable Shape buildPath(final Element element, final int fillRule) {
    final Path2D.Double path = SvgPathParser.parse(SvgDom.getAttribute(element, "d"));
    if (path.getCurrentPoint() == null) {
      return null;
    }
    path.setWindingRule(fillRule);
    return path;
  }
}
