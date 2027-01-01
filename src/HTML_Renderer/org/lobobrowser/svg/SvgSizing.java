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
package org.lobobrowser.svg;

import java.awt.geom.AffineTransform;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgLengthParser.Length;
import org.lobobrowser.svg.parse.SvgLengthParser.Unit;
import org.lobobrowser.svg.parse.SvgViewBox;
import org.lobobrowser.svg.parse.SvgViewBox.PreserveAspectRatio;
import org.w3c.dom.Element;

/**
 * Intrinsic sizing and viewport transform calculations for {@code <svg>}
 * elements per CSS Images and SVG 2 rules.
 */
public final class SvgSizing {

  public static final double DEFAULT_WIDTH_CSS_PX = 300.0;
  public static final double DEFAULT_HEIGHT_CSS_PX = 150.0;

  private static final double DEFAULT_FONT_SIZE = 16.0;

  public record IntrinsicMetrics(
      SvgLengthParser.@Nullable Length widthAttr,
      SvgLengthParser.@Nullable Length heightAttr,
      @Nullable Double widthCssPx,
      @Nullable Double heightCssPx,
      @Nullable Double aspectRatio,
      @Nullable SvgViewBox viewBox) {
  }

  public record ResolvedSize(double widthCssPx, double heightCssPx) {
  }

  private SvgSizing() {
  }

  /**
   * Measures intrinsic {@code width}, {@code height}, {@code viewBox}, and
   * natural aspect ratio from {@code svgRoot}.
   */
  public static IntrinsicMetrics measure(final Element svgRoot, final SvgHostContext host) {
    final SvgHostContext effectiveHost = host == null ? SvgHostContext.STANDALONE : host;
    final double rawFontSize = effectiveHost.getFontSize(svgRoot);
    final double fontSize = rawFontSize > 0.0 ? rawFontSize : DEFAULT_FONT_SIZE;
    final double rawRootFontSize = effectiveHost.getRootFontSize();
    final double rootFontSize = rawRootFontSize > 0.0 ? rawRootFontSize : DEFAULT_FONT_SIZE;

    final Length widthAttr = parseNonNegativeLength(SvgDom.getAttribute(svgRoot, "width"));
    final Length heightAttr = parseNonNegativeLength(SvgDom.getAttribute(svgRoot, "height"));

    final Double widthCssPx = resolveNonPercent(widthAttr, fontSize, rootFontSize);
    final Double heightCssPx = resolveNonPercent(heightAttr, fontSize, rootFontSize);

    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(svgRoot, "viewBox"));

    final Double aspectRatio;
    if (viewBox != null && !viewBox.isEmpty()) {
      aspectRatio = viewBox.width() / viewBox.height();
    } else if (widthCssPx != null && widthCssPx > 0.0 && heightCssPx != null && heightCssPx > 0.0) {
      aspectRatio = widthCssPx / heightCssPx;
    } else {
      aspectRatio = null;
    }

    return new IntrinsicMetrics(widthAttr, heightAttr, widthCssPx, heightCssPx, aspectRatio, viewBox);
  }

  /**
   * Resolves concrete SVG box dimensions in CSS pixels, honoring CSS overrides
   * before SVG attributes, percentage attributes against available container
   * size, intrinsic aspect ratio, and the default {@code 300x150} fallback.
   */
  public static ResolvedSize resolveBoxCssPx(
      final IntrinsicMetrics metrics,
      final @Nullable Double cssWidthCssPx,
      final @Nullable Double cssHeightCssPx,
      final double availWidthCssPx,
      final double availHeightCssPx) {
    final Double w = resolveAxis(cssWidthCssPx, metrics.widthCssPx(), metrics.widthAttr(), availWidthCssPx);
    final Double h = resolveAxis(cssHeightCssPx, metrics.heightCssPx(), metrics.heightAttr(), availHeightCssPx);
    final Double ratio = metrics.aspectRatio();
    final boolean hasRatio = ratio != null && ratio > 0.0 && Double.isFinite(ratio);

    if (w != null && h != null) {
      return new ResolvedSize(Math.max(0.0, w), Math.max(0.0, h));
    }
    if (w != null) {
      final double width = Math.max(0.0, w);
      final double height = hasRatio ? Math.max(0.0, width / ratio) : DEFAULT_HEIGHT_CSS_PX;
      return new ResolvedSize(width, height);
    }
    if (h != null) {
      final double height = Math.max(0.0, h);
      final double width = hasRatio ? Math.max(0.0, height * ratio) : DEFAULT_WIDTH_CSS_PX;
      return new ResolvedSize(width, height);
    }
    if (hasRatio) {
      // Contain-fit within 300x150 CSS px default replaced-element object size.
      final double defaultRatio = DEFAULT_WIDTH_CSS_PX / DEFAULT_HEIGHT_CSS_PX;
      if (ratio >= defaultRatio) {
        return new ResolvedSize(DEFAULT_WIDTH_CSS_PX, DEFAULT_WIDTH_CSS_PX / ratio);
      }
      return new ResolvedSize(DEFAULT_HEIGHT_CSS_PX * ratio, DEFAULT_HEIGHT_CSS_PX);
    }
    return new ResolvedSize(DEFAULT_WIDTH_CSS_PX, DEFAULT_HEIGHT_CSS_PX);
  }

  /**
   * Computes the transform from SVG user space into device pixels for an
   * {@code <svg>} element. Returns {@code null} if a {@code viewBox} is present
   * and empty (width or height is {@code 0}), signaling that rendering should
   * be suppressed.
   */
  public static @Nullable AffineTransform computeViewportTransform(
      final Element svgElement,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx,
      final double devicePixelsPerCssPx) {
    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(svgElement, "viewBox"));
    if (viewBox != null) {
      if (viewBox.isEmpty()) {
        return null;
      }
      final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
          SvgDom.getAttribute(svgElement, "preserveAspectRatio"));
      return viewBox.computeTransform(viewportWidthDevicePx, viewportHeightDevicePx, par);
    }
    final double scale = devicePixelsPerCssPx > 0.0 && Double.isFinite(devicePixelsPerCssPx)
        ? devicePixelsPerCssPx
        : 1.0;
    return AffineTransform.getScaleInstance(scale, scale);
  }

  private static SvgLengthParser.@Nullable Length parseNonNegativeLength(final @Nullable String raw) {
    final Length parsed = SvgLengthParser.parse(raw);
    if (parsed == null || parsed.value() < 0.0 || !Double.isFinite(parsed.value())) {
      return null;
    }
    return parsed;
  }

  private static @Nullable Double resolveNonPercent(
      final SvgLengthParser.@Nullable Length length,
      final double fontSize,
      final double rootFontSize) {
    if (length == null || length.unit() == Unit.PERCENT) {
      return null;
    }
    final double resolved = SvgLengthParser.resolve(length, 0.0, fontSize, rootFontSize);
    return Double.isFinite(resolved) && resolved >= 0.0 ? resolved : null;
  }

  private static @Nullable Double resolveAxis(
      final @Nullable Double cssCssPx,
      final @Nullable Double attrCssPx,
      final SvgLengthParser.@Nullable Length attrLength,
      final double availCssPx) {
    if (cssCssPx != null && Double.isFinite(cssCssPx)) {
      return Math.max(0.0, cssCssPx);
    }
    if (attrCssPx != null && Double.isFinite(attrCssPx)) {
      return Math.max(0.0, attrCssPx);
    }
    if (attrLength != null && attrLength.unit() == Unit.PERCENT && availCssPx > 0.0 && Double.isFinite(availCssPx)) {
      return Math.max(0.0, attrLength.value() * (availCssPx / 100.0));
    }
    return null;
  }
}
