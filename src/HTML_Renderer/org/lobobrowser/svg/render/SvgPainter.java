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

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Paint;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.SvgSizing;
import org.lobobrowser.svg.parse.SvgColorParser.Kind;
import org.lobobrowser.svg.parse.SvgColorParser.PaintValue;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgTransformParser;
import org.lobobrowser.svg.parse.SvgViewBox;
import org.lobobrowser.svg.parse.SvgViewBox.PreserveAspectRatio;
import org.lobobrowser.svg.render.SvgClipMask.ClipResult;
import org.lobobrowser.svg.render.SvgClipMask.Status;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Recursive Java2D painter for inline SVG trees.
 */
public final class SvgPainter {

  private static final int MAX_DEPTH = 128;
  private static final int MAX_OFFSCREEN_DIM = 4096;

  private static final Set<String> NON_RENDERED_TAGS = Set.of(
      "defs", "title", "desc", "metadata", "style", "script",
      "clippath", "mask", "pattern", "lineargradient", "radialgradient",
      "filter", "symbol", "marker");

  private record PaintFrame(
      AffineTransform rootBaseTx,
      int bufW,
      int bufH,
      double vpUserW,
      double vpUserH,
      SvgHostContext host,
      SvgIdResolver resolver,
      Set<Element> activeUseTargets,
      Set<Element> activeMaskTargets,
      Set<Element> activePatternTargets,
      Set<Element> activeFilterTargets,
      int depth) {

    PaintFrame withNextDepth() {
      return new PaintFrame(
          this.rootBaseTx, this.bufW, this.bufH, this.vpUserW, this.vpUserH,
          this.host, this.resolver, this.activeUseTargets, this.activeMaskTargets,
          this.activePatternTargets, this.activeFilterTargets, this.depth + 1);
    }

    PaintFrame withViewport(final double userW, final double userH) {
      return new PaintFrame(
          this.rootBaseTx, this.bufW, this.bufH, userW, userH,
          this.host, this.resolver, this.activeUseTargets, this.activeMaskTargets,
          this.activePatternTargets, this.activeFilterTargets, this.depth + 1);
    }

    PaintFrame withUseTarget(final Element target) {
      return new PaintFrame(
          this.rootBaseTx, this.bufW, this.bufH, this.vpUserW, this.vpUserH,
          this.host, this.resolver, SvgClipMask.copyWith(this.activeUseTargets, target),
          this.activeMaskTargets, this.activePatternTargets, this.activeFilterTargets, this.depth + 1);
    }

    PaintFrame withMaskTarget(final Element target) {
      return new PaintFrame(
          this.rootBaseTx, this.bufW, this.bufH, this.vpUserW, this.vpUserH,
          this.host, this.resolver, this.activeUseTargets,
          SvgClipMask.copyWith(this.activeMaskTargets, target),
          this.activePatternTargets, this.activeFilterTargets, this.depth);
    }

    PaintFrame withFilterTarget(final Element target) {
      return new PaintFrame(
          this.rootBaseTx, this.bufW, this.bufH, this.vpUserW, this.vpUserH,
          this.host, this.resolver, this.activeUseTargets, this.activeMaskTargets,
          this.activePatternTargets, SvgClipMask.copyWith(this.activeFilterTargets, target), this.depth);
    }

    PaintFrame forPatternTile(
        final int texW,
        final int texH,
        final double innerVpW,
        final double innerVpH,
        final Set<Element> nextActivePatterns) {
      return new PaintFrame(
          new AffineTransform(), texW, texH, innerVpW, innerVpH,
          this.host, this.resolver, this.activeUseTargets, this.activeMaskTargets,
          nextActivePatterns, this.activeFilterTargets, this.depth + 1);
    }

    PaintFrame forOffscreenBuffer() {
      return new PaintFrame(
          new AffineTransform(), this.bufW, this.bufH, this.vpUserW, this.vpUserH,
          this.host, this.resolver, this.activeUseTargets, this.activeMaskTargets,
          this.activePatternTargets, this.activeFilterTargets, this.depth);
    }
  }

  private SvgPainter() {
  }

  /**
   * Paints an {@code <svg>} root element into {@code (0, 0,
   * viewportWidthDevicePx, viewportHeightDevicePx)} in the caller's
   * coordinate space without modifying caller state or rendering hints.
   */
  public static void paintRoot(
      final @Nullable Element svgRoot,
      final @Nullable Graphics2D g,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx,
      final @Nullable SvgHostContext host) {
    if (svgRoot == null || g == null || viewportWidthDevicePx <= 0.0 || viewportHeightDevicePx <= 0.0) {
      return;
    }
    final SvgHostContext effectiveHost = host == null ? SvgHostContext.STANDALONE : host;
    final double rawDpr = effectiveHost.getDevicePixelsPerCssPixel();
    final double dpr = rawDpr > 0.0 && Double.isFinite(rawDpr) ? rawDpr : 1.0;

    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(svgRoot, "viewBox"));
    if (viewBox != null && viewBox.isEmpty()) {
      return;
    }

    final double vpUserW = viewBox != null ? viewBox.width() : viewportWidthDevicePx / dpr;
    final double vpUserH = viewBox != null ? viewBox.height() : viewportHeightDevicePx / dpr;

    final SvgStyle rootStyle = SvgStyle.root(svgRoot, effectiveHost, vpUserW, vpUserH);
    if (rootStyle.displayNone() || rootStyle.opacity() <= 0.0) {
      return;
    }

    final AffineTransform vpTx = SvgSizing.computeViewportTransform(
        svgRoot, viewportWidthDevicePx, viewportHeightDevicePx, dpr);
    if (vpTx == null) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      if (!SvgStyle.isOverflowVisible(svgRoot, effectiveHost)) {
        g2.clip(new Rectangle2D.Double(0.0, 0.0, viewportWidthDevicePx, viewportHeightDevicePx));
      }

      final AffineTransform rootBaseTx = g2.getTransform();
      final int bufW = Math.min(MAX_OFFSCREEN_DIM, Math.max(1, (int) Math.ceil(viewportWidthDevicePx)));
      final int bufH = Math.min(MAX_OFFSCREEN_DIM, Math.max(1, (int) Math.ceil(viewportHeightDevicePx)));
      final SvgIdResolver resolver = new SvgIdResolver(svgRoot);
      final PaintFrame frame = new PaintFrame(
          rootBaseTx, bufW, bufH, vpUserW, vpUserH, effectiveHost, resolver,
          SvgClipMask.emptyIdentitySet(), SvgClipMask.emptyIdentitySet(),
          SvgClipMask.emptyIdentitySet(), SvgClipMask.emptyIdentitySet(), 0);

      g2.transform(vpTx);
      if (!applyClipPath(g2, svgRoot, null, rootStyle, frame)) {
        return;
      }

      paintWithEffects(g2, svgRoot, null, rootStyle, frame, true,
          (targetG, targetFrame) -> paintChildren(svgRoot, targetG, rootStyle, targetFrame));
    } finally {
      g2.dispose();
    }
  }

  private static void paintChildren(
      final Element parent,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    if (frame.depth() >= MAX_DEPTH) {
      return;
    }
    for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child instanceof Element childElement) {
        paintElement(childElement, g, parentStyle, frame.withNextDepth());
      }
    }
  }

  private static void paintElement(
      final Element element,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    if (frame.depth() > MAX_DEPTH) {
      return;
    }
    final String tag = SvgDom.localTagName(element);
    if (tag.isEmpty() || NON_RENDERED_TAGS.contains(tag)) {
      return;
    }

    switch (tag) {
      case "g", "a" -> paintGroup(element, g, parentStyle, frame);
      case "svg" -> paintNestedSvg(element, g, parentStyle, frame, null, null, false);
      case "use" -> paintUse(element, g, parentStyle, frame);
      case "text" -> paintText(element, g, parentStyle, frame);
      case "image" -> paintImage(element, g, parentStyle, frame);
      case "rect", "circle", "ellipse", "line", "polyline", "polygon", "path" ->
          paintShape(tag, element, g, parentStyle, frame);
      default -> {
        // Unsupported elements are ignored in Slice 3B.
      }
    }
  }

  private static void paintGroup(
      final Element group,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(group, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone() || style.opacity() <= 0.0) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, group);
      if (!applyClipPath(g2, group, null, style, frame)) {
        return;
      }
      paintWithEffects(g2, group, null, style, frame, true,
          (targetG, targetFrame) -> paintChildren(group, targetG, style, targetFrame));
    } finally {
      g2.dispose();
    }
  }

  private static void paintNestedSvg(
      final Element svg,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame,
      final @Nullable Double widthOverride,
      final @Nullable Double heightOverride,
      final boolean ignorePosition) {
    final SvgStyle style = parentStyle.deriveFor(svg, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone() || style.opacity() <= 0.0) {
      return;
    }

    final double fontSize = style.fontSize();
    final double rootFontSize = style.rootFontSize();
    final double x = ignorePosition ? 0.0 : SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(svg, "x"), frame.vpUserW(), fontSize, rootFontSize, 0.0);
    final double y = ignorePosition ? 0.0 : SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(svg, "y"), frame.vpUserH(), fontSize, rootFontSize, 0.0);
    final double width = widthOverride != null ? widthOverride : SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(svg, "width"), frame.vpUserW(), fontSize, rootFontSize, frame.vpUserW());
    final double height = heightOverride != null ? heightOverride : SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(svg, "height"), frame.vpUserH(), fontSize, rootFontSize, frame.vpUserH());
    if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
      return;
    }

    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(svg, "viewBox"));
    if (viewBox != null && viewBox.isEmpty()) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, svg);
      g2.translate(x, y);
      if (!SvgStyle.isOverflowVisible(svg, frame.host())) {
        g2.clip(new Rectangle2D.Double(0.0, 0.0, width, height));
      }

      final double innerUserW;
      final double innerUserH;
      final AffineTransform vbTx;
      if (viewBox != null) {
        final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
            SvgDom.getAttribute(svg, "preserveAspectRatio"));
        vbTx = viewBox.computeTransform(width, height, par);
        innerUserW = viewBox.width();
        innerUserH = viewBox.height();
      } else {
        vbTx = null;
        innerUserW = width;
        innerUserH = height;
      }

      if (vbTx != null) {
        g2.transform(vbTx);
      }
      final PaintFrame childFrame = frame.withViewport(innerUserW, innerUserH);
      if (!applyClipPath(g2, svg, null, style, childFrame)) {
        return;
      }
      paintWithEffects(g2, svg, null, style, childFrame, true,
          (targetG, targetFrame) -> paintChildren(svg, targetG, style, targetFrame));
    } finally {
      g2.dispose();
    }
  }

  private static void paintUse(
      final Element useEl,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    final SvgStyle useStyle = parentStyle.deriveFor(useEl, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (useStyle.displayNone() || useStyle.opacity() <= 0.0) {
      return;
    }

    final Element target = frame.resolver().resolveByHref(useEl);
    if (target == null || frame.activeUseTargets().contains(target)) {
      return;
    }

    final double fontSize = useStyle.fontSize();
    final double rootFontSize = useStyle.rootFontSize();
    final double x = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(useEl, "x"), frame.vpUserW(), fontSize, rootFontSize, 0.0);
    final double y = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(useEl, "y"), frame.vpUserH(), fontSize, rootFontSize, 0.0);
    final String widthAttr = SvgDom.getNonBlankAttribute(useEl, "width");
    final String heightAttr = SvgDom.getNonBlankAttribute(useEl, "height");
    final Double widthOverride = widthAttr != null
        ? SvgLengthParser.parseAndResolve(widthAttr, frame.vpUserW(), fontSize, rootFontSize, Double.NaN)
        : null;
    final Double heightOverride = heightAttr != null
        ? SvgLengthParser.parseAndResolve(heightAttr, frame.vpUserH(), fontSize, rootFontSize, Double.NaN)
        : null;
    final Double safeW = (widthOverride != null && Double.isFinite(widthOverride)) ? widthOverride : null;
    final Double safeH = (heightOverride != null && Double.isFinite(heightOverride)) ? heightOverride : null;

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, useEl);
      if (!applyClipPath(g2, useEl, null, useStyle, frame)) {
        return;
      }

      final PaintFrame useFrame = frame.withUseTarget(target);
      final String targetTag = SvgDom.localTagName(target);
      paintWithEffects(g2, useEl, null, useStyle, useFrame, true, (targetG, targetFrame) -> {
        final Graphics2D instG = (x != 0.0 || y != 0.0) ? (Graphics2D) targetG.create() : targetG;
        try {
          if (instG != targetG) {
            instG.translate(x, y);
          }
          if ("symbol".equals(targetTag)) {
            paintSymbol(target, instG, useStyle, targetFrame, safeW, safeH);
          } else if ("svg".equals(targetTag)) {
            paintNestedSvg(target, instG, useStyle, targetFrame, safeW, safeH, true);
          } else {
            paintElement(target, instG, useStyle, targetFrame);
          }
        } finally {
          if (instG != targetG) {
            instG.dispose();
          }
        }
      });
    } finally {
      g2.dispose();
    }
  }

  private static void paintSymbol(
      final Element symbol,
      final Graphics2D g,
      final SvgStyle useStyle,
      final PaintFrame frame,
      final @Nullable Double widthOverride,
      final @Nullable Double heightOverride) {
    final double width = widthOverride != null ? widthOverride : frame.vpUserW();
    final double height = heightOverride != null ? heightOverride : frame.vpUserH();
    if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
      return;
    }

    final SvgStyle symStyle = useStyle.deriveFor(symbol, frame.host(), width, height);
    if (symStyle.displayNone() || symStyle.opacity() <= 0.0) {
      return;
    }

    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(symbol, "viewBox"));
    if (viewBox != null && viewBox.isEmpty()) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      if (!SvgStyle.isOverflowVisible(symbol, frame.host())) {
        g2.clip(new Rectangle2D.Double(0.0, 0.0, width, height));
      }

      final double innerUserW;
      final double innerUserH;
      if (viewBox != null) {
        final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
            SvgDom.getAttribute(symbol, "preserveAspectRatio"));
        g2.transform(viewBox.computeTransform(width, height, par));
        innerUserW = viewBox.width();
        innerUserH = viewBox.height();
      } else {
        innerUserW = width;
        innerUserH = height;
      }

      final PaintFrame childFrame = frame.withViewport(innerUserW, innerUserH);
      if (!applyClipPath(g2, symbol, null, symStyle, childFrame)) {
        return;
      }
      paintWithEffects(g2, symbol, null, symStyle, childFrame, true,
          (targetG, targetFrame) -> paintChildren(symbol, targetG, symStyle, targetFrame));
    } finally {
      g2.dispose();
    }
  }

  private static void paintText(
      final Element element,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(element, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone() || style.opacity() <= 0.0) {
      return;
    }

    final SvgTextLayout.LayoutResult layout = SvgTextLayout.layout(
        element, style, frame.host(), frame.vpUserW(), frame.vpUserH());
    final Rectangle2D combinedBounds = layout.combinedBounds();
    if (layout.runs().isEmpty() || combinedBounds == null) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, element);
      if (!applyClipPath(g2, element, combinedBounds, style, frame)) {
        return;
      }
      paintWithEffects(g2, element, combinedBounds, style, frame, true, (targetG, targetFrame) -> {
        for (final SvgTextLayout.PositionedRun run : layout.runs()) {
          final SvgStyle runStyle = run.style();
          if (!runStyle.visible()) {
            continue;
          }
          final Paint fillPaint = resolvePaint(targetG, runStyle.fill(), runStyle.fillOpacity(), combinedBounds, runStyle, targetFrame);
          final Paint strokePaint = resolvePaint(targetG, runStyle.stroke(), runStyle.strokeOpacity(), combinedBounds, runStyle, targetFrame);
          final BasicStroke stroke = strokePaint == null ? null : runStyle.createStroke();
          drawFillAndStroke(targetG, run.outline(), fillPaint, strokePaint, stroke);
          if (fillPaint != null && run.effectiveDecoration() != SvgStyle.TEXT_DECORATION_NONE) {
            targetG.setPaint(fillPaint);
            for (final Shape bar : SvgTextLayout.buildDecorationShapes(run)) {
              targetG.fill(bar);
            }
          }
        }
      });
    } finally {
      g2.dispose();
    }
  }

  private static void paintImage(
      final Element element,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(element, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone() || !style.visible() || style.opacity() <= 0.0) {
      return;
    }

    final String href = SvgIdResolver.getHref(element);
    if (href == null) {
      return;
    }

    final double fontSize = style.fontSize();
    final double rootFontSize = style.rootFontSize();
    final String widthAttr = SvgDom.getNonBlankAttribute(element, "width");
    final double parsedW = widthAttr == null ? Double.NaN
        : SvgLengthParser.parseAndResolve(widthAttr, frame.vpUserW(), fontSize, rootFontSize, Double.NaN);
    if (widthAttr != null && (!Double.isFinite(parsedW) || parsedW <= 0.0)) {
      return;
    }
    final String heightAttr = SvgDom.getNonBlankAttribute(element, "height");
    final double parsedH = heightAttr == null ? Double.NaN
        : SvgLengthParser.parseAndResolve(heightAttr, frame.vpUserH(), fontSize, rootFontSize, Double.NaN);
    if (heightAttr != null && (!Double.isFinite(parsedH) || parsedH <= 0.0)) {
      return;
    }

    final Image img = frame.host().resolveImage(element, href);
    if (img == null) {
      return;
    }
    final int imgW = img.getWidth(null);
    final int imgH = img.getHeight(null);
    if (imgW <= 0 || imgH <= 0) {
      return;
    }

    final double width = widthAttr != null ? parsedW : imgW;
    final double height = heightAttr != null ? parsedH : imgH;
    final double x = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(element, "x"), frame.vpUserW(), fontSize, rootFontSize, 0.0);
    final double y = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(element, "y"), frame.vpUserH(), fontSize, rootFontSize, 0.0);

    final Rectangle2D.Double box = new Rectangle2D.Double(x, y, width, height);
    final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
        SvgDom.getAttribute(element, "preserveAspectRatio"));
    final AffineTransform fitTx = new SvgViewBox(0.0, 0.0, imgW, imgH).computeTransform(width, height, par);

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, element);
      if (!applyClipPath(g2, element, box, style, frame)) {
        return;
      }
      paintWithEffects(g2, element, box, style, frame, false, (targetG, targetFrame) -> {
        final Graphics2D imgG = (Graphics2D) targetG.create();
        try {
          imgG.translate(x, y);
          if (!SvgStyle.isOverflowVisible(element, targetFrame.host())) {
            imgG.clip(new Rectangle2D.Double(0.0, 0.0, width, height));
          }
          imgG.transform(fitTx);
          imgG.drawImage(img, 0, 0, null);
        } finally {
          imgG.dispose();
        }
      });
    } finally {
      g2.dispose();
    }
  }

  private static void paintShape(
      final String tag,
      final Element element,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(element, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone() || !style.visible() || style.opacity() <= 0.0) {
      return;
    }

    final Shape shape = SvgShapeBuilder.buildShape(tag, element, style, frame.vpUserW(), frame.vpUserH());
    if (shape == null) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, element);
      final Paint fillPaint = "line".equals(tag) ? null : resolvePaint(g2, style.fill(), style.fillOpacity(), shape, style, frame);
      final Paint strokePaint = resolvePaint(g2, style.stroke(), style.strokeOpacity(), shape, style, frame);
      final BasicStroke stroke = strokePaint == null ? null : style.createStroke();
      if (fillPaint == null && (strokePaint == null || stroke == null)) {
        return;
      }
      if (!applyClipPath(g2, element, shape, style, frame)) {
        return;
      }
      final boolean groupLeafOpacity = fillPaint != null && strokePaint != null && stroke != null;
      paintWithEffects(g2, element, shape, style, frame, groupLeafOpacity,
          (targetG, targetFrame) -> drawFillAndStroke(targetG, shape, fillPaint, strokePaint, stroke));
    } finally {
      g2.dispose();
    }
  }

  private static boolean applyClipPath(
      final Graphics2D g2,
      final Element element,
      final @Nullable Shape prebuiltShape,
      final SvgStyle style,
      final PaintFrame frame) {
    final String clipPathId = style.clipPathId();
    if (clipPathId == null) {
      return true;
    }
    final ClipResult clip = SvgClipMask.resolveClipPath(
        clipPathId, element, prebuiltShape, style, frame.resolver(), frame.host(),
        frame.vpUserW(), frame.vpUserH(), SvgClipMask.emptyIdentitySet(), frame.activeUseTargets());
    if (clip.status() == Status.EMPTY) {
      return false;
    }
    if (clip.status() == Status.CLIP && clip.area() != null) {
      g2.clip(clip.area());
    }
    return true;
  }

  private static void paintWithEffects(
      final Graphics2D g2,
      final Element element,
      final @Nullable Shape prebuiltShape,
      final SvgStyle style,
      final PaintFrame frame,
      final boolean useGroupOpacity,
      final OffscreenDrawAction action) {
    final String filterId = style.filterId();
    Element filterEl = null;
    if (filterId != null) {
      final Element candidate = frame.resolver().resolveById(filterId);
      if (candidate != null && "filter".equals(SvgDom.localTagName(candidate))
          && !frame.activeFilterTargets().contains(candidate)) {
        filterEl = candidate;
      }
    }

    final String maskId = style.maskId();
    Element maskEl = null;
    if (maskId != null) {
      final Element candidate = frame.resolver().resolveById(maskId);
      if (candidate != null && "mask".equals(SvgDom.localTagName(candidate))
          && !frame.activeMaskTargets().contains(candidate)) {
        maskEl = candidate;
      }
    }

    if (filterEl != null || maskEl != null) {
      final AffineTransform localTx = computeLocalTransform(frame.rootBaseTx(), g2.getTransform());
      if (localTx == null) {
        return;
      }
      paintWithFilterAndMask(g2, filterEl, maskEl, element, prebuiltShape, style, frame, localTx, action);
      return;
    }

    if (style.opacity() < 1.0) {
      if (useGroupOpacity) {
        final AffineTransform localTx = computeLocalTransform(frame.rootBaseTx(), g2.getTransform());
        if (localTx == null) {
          return;
        }
        paintWithGroupOpacity(g2, frame, localTx, style.opacity(), action);
      } else {
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) style.opacity()));
        action.draw(g2, frame);
      }
    } else {
      action.draw(g2, frame);
    }
  }

  private static void paintWithFilterAndMask(
      final Graphics2D g2,
      final @Nullable Element filterEl,
      final @Nullable Element maskEl,
      final Element targetElement,
      final @Nullable Shape prebuiltShape,
      final SvgStyle targetStyle,
      final PaintFrame frame,
      final AffineTransform localTx,
      final OffscreenDrawAction action) {
    final SvgStyle maskStyle;
    Rectangle2D maskBbox = null;
    double maskClipX = 0.0;
    double maskClipY = 0.0;
    double maskClipW = 0.0;
    double maskClipH = 0.0;
    boolean maskContentUnitsObb = false;
    if (maskEl != null) {
      maskStyle = targetStyle.deriveFor(maskEl, frame.host(), frame.vpUserW(), frame.vpUserH());
      if (maskStyle.displayNone()) {
        return;
      }
      final String maskUnits = SvgDom.getNonBlankAttribute(maskEl, "maskUnits");
      final boolean maskUnitsObb = maskUnits == null || !"userSpaceOnUse".equalsIgnoreCase(maskUnits);
      final String maskContentUnits = SvgDom.getNonBlankAttribute(maskEl, "maskContentUnits");
      maskContentUnitsObb = maskContentUnits != null && "objectBoundingBox".equalsIgnoreCase(maskContentUnits);

      if (maskUnitsObb || maskContentUnitsObb) {
        maskBbox = prebuiltShape != null
            ? prebuiltShape.getBounds2D()
            : SvgClipMask.computeElementBounds(
                targetElement, targetStyle, frame.resolver(), frame.host(),
                frame.vpUserW(), frame.vpUserH(), frame.activeUseTargets());
        if (maskBbox == null || maskBbox.getWidth() <= 0.0 || maskBbox.getHeight() <= 0.0) {
          return;
        }
      }

      final double maskRefW = maskUnitsObb ? 1.0 : frame.vpUserW();
      final double maskRefH = maskUnitsObb ? 1.0 : frame.vpUserH();
      final double fontSize = maskStyle.fontSize();
      final double rootFontSize = maskStyle.rootFontSize();
      final double rx = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(maskEl, "x"), maskRefW, fontSize, rootFontSize, -0.1 * maskRefW);
      final double ry = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(maskEl, "y"), maskRefH, fontSize, rootFontSize, -0.1 * maskRefH);
      final double rw = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(maskEl, "width"), maskRefW, fontSize, rootFontSize, 1.2 * maskRefW);
      final double rh = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(maskEl, "height"), maskRefH, fontSize, rootFontSize, 1.2 * maskRefH);
      if (!Double.isFinite(rw) || !Double.isFinite(rh) || rw <= 0.0 || rh <= 0.0) {
        return;
      }

      maskClipX = maskUnitsObb ? maskBbox.getX() + rx * maskBbox.getWidth() : rx;
      maskClipY = maskUnitsObb ? maskBbox.getY() + ry * maskBbox.getHeight() : ry;
      maskClipW = maskUnitsObb ? rw * maskBbox.getWidth() : rw;
      maskClipH = maskUnitsObb ? rh * maskBbox.getHeight() : rh;
    } else {
      maskStyle = null;
    }

    BufferedImage contentBuf = new BufferedImage(frame.bufW(), frame.bufH(), BufferedImage.TYPE_INT_ARGB);
    final Graphics2D contentG = contentBuf.createGraphics();
    try {
      contentG.setRenderingHints(g2.getRenderingHints());
      contentG.setTransform(localTx);
      final PaintFrame sourceFrame = filterEl != null
          ? frame.forOffscreenBuffer().withFilterTarget(filterEl)
          : frame.forOffscreenBuffer();
      action.draw(contentG, sourceFrame);
    } finally {
      contentG.dispose();
    }

    if (filterEl != null) {
      contentBuf = SvgFilterProcessor.applyFilter(
          filterEl, contentBuf, localTx, targetElement, prebuiltShape, targetStyle,
          frame.host(), frame.resolver(), frame.vpUserW(), frame.vpUserH(), frame.activeUseTargets());
      if (contentBuf == null) {
        return;
      }
    }

    if (maskEl != null && maskStyle != null) {
      final BufferedImage maskBuf = new BufferedImage(frame.bufW(), frame.bufH(), BufferedImage.TYPE_INT_ARGB);
      final Graphics2D maskG = maskBuf.createGraphics();
      try {
        maskG.setRenderingHints(g2.getRenderingHints());
        maskG.setTransform(localTx);
        maskG.clip(new Rectangle2D.Double(maskClipX, maskClipY, maskClipW, maskClipH));
        final PaintFrame maskBaseFrame = frame.forOffscreenBuffer().withMaskTarget(maskEl);
        final PaintFrame maskChildFrame;
        if (maskContentUnitsObb && maskBbox != null) {
          maskG.transform(new AffineTransform(
              maskBbox.getWidth(), 0.0,
              0.0, maskBbox.getHeight(),
              maskBbox.getX(), maskBbox.getY()));
          maskChildFrame = maskBaseFrame.withViewport(1.0, 1.0);
        } else {
          maskChildFrame = maskBaseFrame;
        }
        paintChildren(maskEl, maskG, maskStyle, maskChildFrame);
      } finally {
        maskG.dispose();
      }
      SvgClipMask.applyMaskToBuffer(contentBuf, maskBuf, maskStyle.maskTypeAlpha());
    }

    final AffineTransform savedTx = g2.getTransform();
    try {
      g2.setTransform(frame.rootBaseTx());
      g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) targetStyle.opacity()));
      g2.drawImage(contentBuf, 0, 0, null);
    } finally {
      g2.setTransform(savedTx);
    }
  }

  private static @Nullable Paint resolvePaint(
      final Graphics2D g,
      final PaintValue paintValue,
      final double paintOpacity,
      final Shape shape,
      final SvgStyle style,
      final PaintFrame frame) {
    if (paintValue.kind() == Kind.URL) {
      final Element target = frame.resolver().resolveById(paintValue.urlId());
      if (target != null) {
        final String targetTag = SvgDom.localTagName(target);
        if ("lineargradient".equals(targetTag) || "radialgradient".equals(targetTag)) {
          return SvgGradientBuilder.buildPaint(
              target, frame.resolver(), frame.host(), style, paintOpacity,
              shape.getBounds2D(), frame.vpUserW(), frame.vpUserH());
        }
        if ("pattern".equals(targetTag)) {
          return SvgPatternBuilder.buildPaint(
              target, frame.resolver(), frame.host(), style, paintOpacity,
              shape.getBounds2D(), frame.vpUserW(), frame.vpUserH(),
              g.getTransform(), frame.activePatternTargets(),
              (contentOwner, tileG, patternStyle, texW, texH, innerVpW, innerVpH, nextActive) ->
                  paintChildren(contentOwner, tileG, patternStyle,
                      frame.forPatternTile(texW, texH, innerVpW, innerVpH, nextActive)));
        }
      }
      final PaintValue fallback = paintValue.fallback();
      return fallback == null ? null : style.resolvePaintColor(fallback, paintOpacity);
    }
    return style.resolvePaintColor(paintValue, paintOpacity);
  }

  private static void drawFillAndStroke(
      final Graphics2D g,
      final Shape shape,
      final @Nullable Paint fillPaint,
      final @Nullable Paint strokePaint,
      final @Nullable BasicStroke stroke) {
    if (fillPaint != null) {
      g.setPaint(fillPaint);
      g.fill(shape);
    }
    if (strokePaint != null && stroke != null) {
      g.setPaint(strokePaint);
      g.setStroke(stroke);
      g.draw(shape);
    }
  }

  private static void applyTransform(final Graphics2D g, final Element element) {
    final AffineTransform tx = SvgTransformParser.parse(SvgDom.getAttribute(element, "transform"));
    if (tx != null) {
      g.transform(tx);
    }
  }

  private static @Nullable AffineTransform computeLocalTransform(
      final AffineTransform rootBaseTx,
      final AffineTransform currentTx) {
    try {
      final AffineTransform relative = rootBaseTx.createInverse();
      relative.concatenate(currentTx);
      return relative;
    } catch (final NoninvertibleTransformException e) {
      return null;
    }
  }

  @FunctionalInterface
  private interface OffscreenDrawAction {
    void draw(Graphics2D offG, PaintFrame offFrame);
  }

  private static void paintWithGroupOpacity(
      final Graphics2D g2,
      final PaintFrame frame,
      final AffineTransform localTx,
      final double opacity,
      final OffscreenDrawAction action) {
    final BufferedImage offscreen = new BufferedImage(frame.bufW(), frame.bufH(), BufferedImage.TYPE_INT_ARGB);
    final Graphics2D offG = offscreen.createGraphics();
    try {
      offG.setRenderingHints(g2.getRenderingHints());
      offG.setTransform(localTx);
      action.draw(offG, frame.forOffscreenBuffer());
    } finally {
      offG.dispose();
    }

    final AffineTransform savedTx = g2.getTransform();
    try {
      g2.setTransform(frame.rootBaseTx());
      g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) opacity));
      g2.drawImage(offscreen, 0, 0, null);
    } finally {
      g2.setTransform(savedTx);
    }
  }
}
