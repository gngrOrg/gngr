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

import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.MultipleGradientPaint.CycleMethod;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.parse.SvgColorParser;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgInlineStyleParser;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgTransformParser;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Builds Java2D {@link Paint} instances for SVG {@code <linearGradient>} and
 * {@code <radialGradient>} elements, including {@code href}/{@code xlink:href}
 * template inheritance and stop/focal-point sanitization.
 */
public final class SvgGradientBuilder {

  private static final int MAX_HREF_DEPTH = 32;

  private record GradientStop(double offset, Color color) {
  }

  private SvgGradientBuilder() {
  }

  /**
   * Builds a Java2D {@link Paint} for {@code gradientEl}, or returns
   * {@code null} if degenerate or unsupported.
   */
  public static @Nullable Paint buildPaint(
      final Element gradientEl,
      final SvgIdResolver resolver,
      final SvgHostContext host,
      final SvgStyle targetStyle,
      final double paintOpacity,
      final @Nullable Rectangle2D shapeBounds,
      final double vpWidth,
      final double vpHeight) {
    final String rootTag = SvgDom.localTagName(gradientEl);
    final boolean isLinear = "lineargradient".equals(rootTag);
    final boolean isRadial = "radialgradient".equals(rootTag);
    if (!isLinear && !isRadial) {
      return null;
    }

    final List<Element> chain = collectChain(gradientEl, resolver);
    final List<GradientStop> stops = collectStops(chain, host, targetStyle, paintOpacity);
    if (stops.isEmpty()) {
      return null;
    }
    if (stops.size() == 1) {
      return stops.get(0).color();
    }

    final double minOffset = stops.get(0).offset();
    final double maxOffset = stops.get(stops.size() - 1).offset();
    if (maxOffset <= minOffset) {
      return stops.get(stops.size() - 1).color();
    }

    final String unitsAttr = findAttribute(chain, "gradientUnits");
    final boolean objectBoundingBox = unitsAttr == null || !"userSpaceOnUse".equalsIgnoreCase(unitsAttr);

    final double refX;
    final double refY;
    final double refR;
    final AffineTransform paintTx;
    if (objectBoundingBox) {
      if (shapeBounds == null || shapeBounds.getWidth() <= 0.0 || shapeBounds.getHeight() <= 0.0) {
        return null;
      }
      refX = 1.0;
      refY = 1.0;
      refR = 1.0;
      paintTx = new AffineTransform(
          shapeBounds.getWidth(), 0.0,
          0.0, shapeBounds.getHeight(),
          shapeBounds.getX(), shapeBounds.getY());
    } else {
      refX = vpWidth;
      refY = vpHeight;
      refR = SvgStyle.normalizedDiagonal(vpWidth, vpHeight);
      paintTx = new AffineTransform();
    }

    final String transformAttr = findAttribute(chain, "gradientTransform");
    final AffineTransform gradTx = SvgTransformParser.parse(transformAttr);
    if (gradTx != null) {
      paintTx.concatenate(gradTx);
    }

    final CycleMethod cycleMethod = parseSpreadMethod(findAttribute(chain, "spreadMethod"));
    final float[] fractions = buildStrictFractions(stops);
    final Color[] colors = new Color[stops.size()];
    for (int i = 0; i < stops.size(); i++) {
      colors[i] = stops.get(i).color();
    }

    final double fontSize = targetStyle.fontSize();
    final double rootFontSize = targetStyle.rootFontSize();

    if (isLinear) {
      final double x1 = parseCoord(findAttribute(chain, "x1"), refX, fontSize, rootFontSize, 0.0);
      final double y1 = parseCoord(findAttribute(chain, "y1"), refY, fontSize, rootFontSize, 0.0);
      final double x2 = parseCoord(findAttribute(chain, "x2"), refX, fontSize, rootFontSize, refX);
      final double y2 = parseCoord(findAttribute(chain, "y2"), refY, fontSize, rootFontSize, 0.0);
      if (x1 == x2 && y1 == y2) {
        return colors[colors.length - 1];
      }
      return new LinearGradientPaint(
          new Point2D.Double(x1, y1),
          new Point2D.Double(x2, y2),
          fractions,
          colors,
          cycleMethod,
          MultipleGradientPaint.ColorSpaceType.SRGB,
          paintTx);
    }

    final double cx = parseCoord(findAttribute(chain, "cx"), refX, fontSize, rootFontSize, 0.5 * refX);
    final double cy = parseCoord(findAttribute(chain, "cy"), refY, fontSize, rootFontSize, 0.5 * refY);
    final double r = parseCoord(findAttribute(chain, "r"), refR, fontSize, rootFontSize, 0.5 * refR);
    if (!Double.isFinite(r) || r <= 0.0) {
      return colors[colors.length - 1];
    }
    double fx = parseCoord(findAttribute(chain, "fx"), refX, fontSize, rootFontSize, cx);
    double fy = parseCoord(findAttribute(chain, "fy"), refY, fontSize, rootFontSize, cy);
    final double dx = fx - cx;
    final double dy = fy - cy;
    final double dist = Math.hypot(dx, dy);
    if (dist >= r) {
      // Java2D requires the focal point to lie strictly inside the radius.
      final double scale = (0.9999 * r) / dist;
      fx = cx + dx * scale;
      fy = cy + dy * scale;
    }

    return new RadialGradientPaint(
        new Point2D.Double(cx, cy),
        (float) r,
        new Point2D.Double(fx, fy),
        fractions,
        colors,
        cycleMethod,
        MultipleGradientPaint.ColorSpaceType.SRGB,
        paintTx);
  }

  private static List<Element> collectChain(final Element start, final SvgIdResolver resolver) {
    final List<Element> chain = new ArrayList<>(4);
    final Set<Element> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    Element current = start;
    while (current != null && chain.size() < MAX_HREF_DEPTH && visited.add(current)) {
      final String tag = SvgDom.localTagName(current);
      if (!"lineargradient".equals(tag) && !"radialgradient".equals(tag)) {
        break;
      }
      chain.add(current);
      current = resolver.resolveByHref(current);
    }
    return chain;
  }

  private static @Nullable String findAttribute(final List<Element> chain, final String name) {
    for (final Element el : chain) {
      final String val = SvgDom.getNonBlankAttribute(el, name);
      if (val != null) {
        return val;
      }
    }
    return null;
  }

  private static List<GradientStop> collectStops(
      final List<Element> chain,
      final SvgHostContext host,
      final SvgStyle targetStyle,
      final double paintOpacity) {
    Element stopsOwner = null;
    for (final Element el : chain) {
      for (Node child = el.getFirstChild(); child != null; child = child.getNextSibling()) {
        if (child instanceof Element childEl && "stop".equals(SvgDom.localTagName(childEl))) {
          stopsOwner = el;
          break;
        }
      }
      if (stopsOwner != null) {
        break;
      }
    }
    if (stopsOwner == null) {
      return List.of();
    }

    final Color gradientColor = resolveEffectiveColor(stopsOwner, host, targetStyle.color());
    final List<GradientStop> stops = new ArrayList<>();
    double prevOffset = 0.0;

    for (Node child = stopsOwner.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (!(child instanceof Element stopEl) || !"stop".equals(SvgDom.localTagName(stopEl))) {
        continue;
      }
      final double rawOffset = SvgLengthParser.parseOpacity(SvgDom.getAttribute(stopEl, "offset"), 0.0);
      final double offset = Math.max(prevOffset, rawOffset);
      prevOffset = offset;

      final Map<String, String> inline = SvgInlineStyleParser.parse(SvgDom.getAttribute(stopEl, "style"));
      final Color stopCurrentColor = resolveEffectiveColor(stopEl, inline, host, gradientColor);

      final String colorSpec = getProperty(stopEl, inline, host, "stop-color");
      final Color baseColor = resolveStopColor(colorSpec, stopCurrentColor);

      final String opacitySpec = getProperty(stopEl, inline, host, "stop-opacity");
      final double stopOpacity = SvgLengthParser.parseOpacity(opacitySpec, 1.0);
      final int alpha = (int) Math.round(baseColor.getAlpha() * stopOpacity * Math.max(0.0, Math.min(1.0, paintOpacity)));
      final int clampedAlpha = Math.max(0, Math.min(255, alpha));
      final Color finalColor = clampedAlpha == baseColor.getAlpha()
          ? baseColor
          : new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), clampedAlpha);

      stops.add(new GradientStop(offset, finalColor));
    }

    return stops;
  }

  private static Color resolveStopColor(final @Nullable String spec, final Color currentColor) {
    if (spec == null) {
      return Color.BLACK;
    }
    final String lower = spec.trim().toLowerCase(Locale.ROOT);
    if ("currentcolor".equals(lower) || "inherit".equals(lower)) {
      return currentColor;
    }
    final Color parsed = SvgColorParser.parseColor(spec);
    return parsed != null ? parsed : Color.BLACK;
  }

  private static Color resolveEffectiveColor(final Element element, final SvgHostContext host, final Color fallback) {
    final Map<String, String> inline = SvgInlineStyleParser.parse(SvgDom.getAttribute(element, "style"));
    return resolveEffectiveColor(element, inline, host, fallback);
  }

  private static Color resolveEffectiveColor(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final Color fallback) {
    final Color cssColor = host.getDeclaredCssColor(element);
    if (cssColor != null) {
      return cssColor;
    }
    final String inlineColor = inline.get("color");
    if (inlineColor != null) {
      final String lower = inlineColor.trim().toLowerCase(Locale.ROOT);
      if ("inherit".equals(lower) || "currentcolor".equals(lower)) {
        return fallback;
      }
      final Color parsed = SvgColorParser.parseColor(inlineColor);
      if (parsed != null) {
        return parsed;
      }
    }
    final String attrColor = SvgDom.getNonBlankAttribute(element, "color");
    if (attrColor != null) {
      final String lower = attrColor.toLowerCase(Locale.ROOT);
      if ("inherit".equals(lower) || "currentcolor".equals(lower)) {
        return fallback;
      }
      final Color parsed = SvgColorParser.parseColor(attrColor);
      if (parsed != null) {
        return parsed;
      }
    }
    return fallback;
  }

  private static @Nullable String getProperty(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName) {
    final String cssVal = host.getDeclaredCssProperty(element, propName);
    if (cssVal != null && !cssVal.isBlank()) {
      return cssVal.trim();
    }
    final String inlineVal = inline.get(propName);
    if (inlineVal != null && !inlineVal.isBlank()) {
      return inlineVal.trim();
    }
    return SvgDom.getNonBlankAttribute(element, propName);
  }

  private static CycleMethod parseSpreadMethod(final @Nullable String raw) {
    if (raw == null) {
      return CycleMethod.NO_CYCLE;
    }
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "reflect" -> CycleMethod.REFLECT;
      case "repeat" -> CycleMethod.REPEAT;
      default -> CycleMethod.NO_CYCLE;
    };
  }

  private static double parseCoord(
      final @Nullable String raw,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize,
      final double defaultValue) {
    if (raw == null) {
      return defaultValue;
    }
    final double resolved = SvgLengthParser.parseAndResolve(raw, referenceSize, fontSize, rootFontSize, defaultValue);
    return Double.isFinite(resolved) ? resolved : defaultValue;
  }

  private static float[] buildStrictFractions(final List<GradientStop> stops) {
    final int count = stops.size();
    final float[] fractions = new float[count];
    fractions[0] = (float) stops.get(0).offset();
    for (int i = 1; i < count; i++) {
      float f = (float) stops.get(i).offset();
      if (f <= fractions[i - 1]) {
        f = Math.nextUp(fractions[i - 1]);
      }
      fractions[i] = f;
    }
    if (fractions[count - 1] > 1.0f) {
      fractions[count - 1] = 1.0f;
      for (int i = count - 2; i >= 0; i--) {
        if (fractions[i] >= fractions[i + 1]) {
          fractions[i] = Math.nextDown(fractions[i + 1]);
        }
      }
    }
    return fractions;
  }
}
