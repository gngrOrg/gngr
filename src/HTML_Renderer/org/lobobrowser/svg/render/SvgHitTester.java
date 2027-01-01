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

import java.awt.BasicStroke;
import java.awt.Image;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.SvgSizing;
import org.lobobrowser.svg.parse.SvgColorParser.Kind;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgTransformParser;
import org.lobobrowser.svg.parse.SvgViewBox;
import org.lobobrowser.svg.parse.SvgViewBox.PreserveAspectRatio;
import org.lobobrowser.svg.render.SvgClipMask.ClipResult;
import org.lobobrowser.svg.render.SvgClipMask.Status;
import org.lobobrowser.svg.render.SvgStyle.PointerEvents;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Pure Java2D reverse-paint-order hit-tester for inline SVG trees.
 */
public final class SvgHitTester {

  private static final int MAX_DEPTH = 128;

  private static final Set<String> NON_RENDERED_TAGS = Set.of(
      "defs", "title", "desc", "metadata", "style", "script",
      "clippath", "mask", "pattern", "lineargradient", "radialgradient",
      "filter", "symbol", "marker");

  private record HitFrame(
      double vpUserW,
      double vpUserH,
      SvgHostContext host,
      SvgIdResolver resolver,
      Set<Element> activeUseTargets,
      int depth) {

    HitFrame withNextDepth() {
      return new HitFrame(this.vpUserW, this.vpUserH, this.host, this.resolver, this.activeUseTargets, this.depth + 1);
    }

    HitFrame withViewport(final double userW, final double userH) {
      return new HitFrame(userW, userH, this.host, this.resolver, this.activeUseTargets, this.depth + 1);
    }

    HitFrame withUseTarget(final Element target) {
      return new HitFrame(
          this.vpUserW, this.vpUserH, this.host, this.resolver,
          SvgClipMask.copyWith(this.activeUseTargets, target), this.depth + 1);
    }
  }

  private SvgHitTester() {
  }

  /**
   * Finds the topmost hit SVG element at device-pixel coordinate
   * {@code (pointXDevicePx, pointYDevicePx)}, or {@code null} when nothing
   * matches.
   */
  public static @Nullable Element hitTestRoot(
      final @Nullable Element svgRoot,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx,
      final double pointXDevicePx,
      final double pointYDevicePx,
      final @Nullable SvgHostContext host) {
    if (svgRoot == null || viewportWidthDevicePx <= 0.0 || viewportHeightDevicePx <= 0.0
        || !Double.isFinite(pointXDevicePx) || !Double.isFinite(pointYDevicePx)) {
      return null;
    }

    final SvgHostContext effectiveHost = host == null ? SvgHostContext.STANDALONE : host;
    if (!SvgStyle.isOverflowVisible(svgRoot, effectiveHost)) {
      if (pointXDevicePx < 0.0 || pointYDevicePx < 0.0
          || pointXDevicePx >= viewportWidthDevicePx || pointYDevicePx >= viewportHeightDevicePx) {
        return null;
      }
    }

    final double rawDpr = effectiveHost.getDevicePixelsPerCssPixel();
    final double dpr = rawDpr > 0.0 && Double.isFinite(rawDpr) ? rawDpr : 1.0;
    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(svgRoot, "viewBox"));
    if (viewBox != null && viewBox.isEmpty()) {
      return null;
    }

    final double vpUserW = viewBox != null ? viewBox.width() : viewportWidthDevicePx / dpr;
    final double vpUserH = viewBox != null ? viewBox.height() : viewportHeightDevicePx / dpr;
    final SvgStyle rootStyle = SvgStyle.root(svgRoot, effectiveHost, vpUserW, vpUserH);
    if (rootStyle.displayNone()) {
      return null;
    }

    final AffineTransform vpTx = SvgSizing.computeViewportTransform(
        svgRoot, viewportWidthDevicePx, viewportHeightDevicePx, dpr);
    if (vpTx == null) {
      return null;
    }

    final Point2D localPt = inverseTransformPoint(vpTx, new Point2D.Double(pointXDevicePx, pointYDevicePx));
    if (localPt == null) {
      return null;
    }

    final HitFrame frame = new HitFrame(
        vpUserW, vpUserH, effectiveHost, new SvgIdResolver(svgRoot), SvgClipMask.emptyIdentitySet(), 0);
    if (!passesClipPath(localPt, svgRoot, null, rootStyle, frame)) {
      return null;
    }

    return hitTestChildrenReverse(svgRoot, localPt, rootStyle, frame);
  }

  private static @Nullable Element hitTestChildrenReverse(
      final Element parent,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    if (frame.depth() >= MAX_DEPTH) {
      return null;
    }
    for (Node child = parent.getLastChild(); child != null; child = child.getPreviousSibling()) {
      if (child instanceof Element childEl) {
        final Element hit = hitTestElement(childEl, pt, parentStyle, frame.withNextDepth());
        if (hit != null) {
          return hit;
        }
      }
    }
    return null;
  }

  private static @Nullable Element hitTestElement(
      final Element element,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    if (frame.depth() > MAX_DEPTH) {
      return null;
    }
    final String tag = SvgDom.localTagName(element);
    if (tag.isEmpty() || NON_RENDERED_TAGS.contains(tag)) {
      return null;
    }

    return switch (tag) {
      case "g", "a" -> hitTestGroup(element, pt, parentStyle, frame);
      case "svg" -> hitTestNestedSvg(element, pt, parentStyle, frame, null, null, false);
      case "use" -> hitTestUse(element, pt, parentStyle, frame);
      case "text" -> hitTestText(element, pt, parentStyle, frame);
      case "image" -> hitTestImage(element, pt, parentStyle, frame);
      case "rect", "circle", "ellipse", "line", "polyline", "polygon", "path" ->
          hitTestShape(tag, element, pt, parentStyle, frame);
      default -> null;
    };
  }

  private static @Nullable Element hitTestGroup(
      final Element group,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(group, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone()) {
      return null;
    }
    final Point2D localPt = applyInverseElementTransform(group, pt);
    if (localPt == null || !passesClipPath(localPt, group, null, style, frame)) {
      return null;
    }
    return hitTestChildrenReverse(group, localPt, style, frame);
  }

  private static @Nullable Element hitTestNestedSvg(
      final Element svg,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame,
      final @Nullable Double widthOverride,
      final @Nullable Double heightOverride,
      final boolean ignorePosition) {
    final SvgStyle style = parentStyle.deriveFor(svg, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone()) {
      return null;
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
      return null;
    }

    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(svg, "viewBox"));
    if (viewBox != null && viewBox.isEmpty()) {
      return null;
    }

    final Point2D afterTx = applyInverseElementTransform(svg, pt);
    if (afterTx == null) {
      return null;
    }
    final Point2D boxPt = new Point2D.Double(afterTx.getX() - x, afterTx.getY() - y);
    if (!SvgStyle.isOverflowVisible(svg, frame.host())) {
      if (boxPt.getX() < 0.0 || boxPt.getY() < 0.0 || boxPt.getX() >= width || boxPt.getY() >= height) {
        return null;
      }
    }

    final Point2D innerPt;
    final double innerUserW;
    final double innerUserH;
    if (viewBox != null) {
      final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
          SvgDom.getAttribute(svg, "preserveAspectRatio"));
      final AffineTransform vbTx = viewBox.computeTransform(width, height, par);
      innerPt = inverseTransformPoint(vbTx, boxPt);
      if (innerPt == null) {
        return null;
      }
      innerUserW = viewBox.width();
      innerUserH = viewBox.height();
    } else {
      innerPt = boxPt;
      innerUserW = width;
      innerUserH = height;
    }

    final HitFrame childFrame = frame.withViewport(innerUserW, innerUserH);
    if (!passesClipPath(innerPt, svg, null, style, childFrame)) {
      return null;
    }
    return hitTestChildrenReverse(svg, innerPt, style, childFrame);
  }

  private static @Nullable Element hitTestUse(
      final Element useEl,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    final SvgStyle useStyle = parentStyle.deriveFor(useEl, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (useStyle.displayNone()) {
      return null;
    }

    final Element target = frame.resolver().resolveByHref(useEl);
    if (target == null || frame.activeUseTargets().contains(target)) {
      return null;
    }

    final Point2D localPt = applyInverseElementTransform(useEl, pt);
    if (localPt == null || !passesClipPath(localPt, useEl, null, useStyle, frame)) {
      return null;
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

    final Point2D targetPt = new Point2D.Double(localPt.getX() - x, localPt.getY() - y);
    final HitFrame useFrame = frame.withUseTarget(target);
    final String targetTag = SvgDom.localTagName(target);
    final Element hit;
    if ("symbol".equals(targetTag)) {
      hit = hitTestSymbol(target, targetPt, useStyle, useFrame, safeW, safeH);
    } else if ("svg".equals(targetTag)) {
      hit = hitTestNestedSvg(target, targetPt, useStyle, useFrame, safeW, safeH, true);
    } else {
      hit = hitTestElement(target, targetPt, useStyle, useFrame);
    }
    return hit != null ? useEl : null;
  }

  private static @Nullable Element hitTestSymbol(
      final Element symbol,
      final Point2D pt,
      final SvgStyle useStyle,
      final HitFrame frame,
      final @Nullable Double widthOverride,
      final @Nullable Double heightOverride) {
    final double width = widthOverride != null ? widthOverride : frame.vpUserW();
    final double height = heightOverride != null ? heightOverride : frame.vpUserH();
    if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
      return null;
    }

    final SvgStyle symStyle = useStyle.deriveFor(symbol, frame.host(), width, height);
    if (symStyle.displayNone()) {
      return null;
    }

    if (!SvgStyle.isOverflowVisible(symbol, frame.host())) {
      if (pt.getX() < 0.0 || pt.getY() < 0.0 || pt.getX() >= width || pt.getY() >= height) {
        return null;
      }
    }

    final SvgViewBox viewBox = SvgViewBox.parseViewBox(SvgDom.getAttribute(symbol, "viewBox"));
    if (viewBox != null && viewBox.isEmpty()) {
      return null;
    }

    final Point2D innerPt;
    final double innerUserW;
    final double innerUserH;
    if (viewBox != null) {
      final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
          SvgDom.getAttribute(symbol, "preserveAspectRatio"));
      final AffineTransform vbTx = viewBox.computeTransform(width, height, par);
      innerPt = inverseTransformPoint(vbTx, pt);
      if (innerPt == null) {
        return null;
      }
      innerUserW = viewBox.width();
      innerUserH = viewBox.height();
    } else {
      innerPt = pt;
      innerUserW = width;
      innerUserH = height;
    }

    final HitFrame childFrame = frame.withViewport(innerUserW, innerUserH);
    if (!passesClipPath(innerPt, symbol, null, symStyle, childFrame)) {
      return null;
    }
    return hitTestChildrenReverse(symbol, innerPt, symStyle, childFrame);
  }

  private static @Nullable Element hitTestShape(
      final String tag,
      final Element element,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(element, frame.host(), frame.vpUserW(), frame.vpUserH());
    final PointerEvents pe = style.pointerEvents();
    if (style.displayNone() || pe == PointerEvents.NONE) {
      return null;
    }

    final Shape shape = SvgShapeBuilder.buildShape(tag, element, style, frame.vpUserW(), frame.vpUserH());
    if (shape == null) {
      return null;
    }

    final Point2D localPt = applyInverseElementTransform(element, pt);
    if (localPt == null || !passesClipPath(localPt, element, shape, style, frame)) {
      return null;
    }

    if (pe == PointerEvents.BOUNDING_BOX) {
      return shape.getBounds2D().contains(localPt) ? element : null;
    }

    final boolean isLine = "line".equals(tag);
    final boolean visible = style.visible();
    final boolean hasFill = !isLine && style.fill().kind() != Kind.NONE;
    final boolean hasStroke = style.stroke().kind() != Kind.NONE && style.strokeWidth() > 0.0;

    final boolean testFill = switch (pe) {
      case VISIBLE_PAINTED -> visible && hasFill;
      case VISIBLE_FILL, VISIBLE -> visible;
      case PAINTED -> hasFill;
      case FILL, ALL -> true;
      default -> false;
    };
    final boolean testStroke = switch (pe) {
      case VISIBLE_PAINTED -> visible && hasStroke;
      case VISIBLE_STROKE, VISIBLE -> visible;
      case PAINTED -> hasStroke;
      case STROKE, ALL -> true;
      default -> false;
    };

    if (testFill && !isLine && shape.contains(localPt)) {
      return element;
    }
    if (testStroke) {
      final BasicStroke stroke = style.createStroke();
      if (stroke != null && stroke.createStrokedShape(shape).contains(localPt)) {
        return element;
      }
    }
    return null;
  }

  private static @Nullable Element hitTestText(
      final Element element,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(element, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone()) {
      return null;
    }

    final Point2D localPt = applyInverseElementTransform(element, pt);
    if (localPt == null) {
      return null;
    }

    final SvgTextLayout.LayoutResult layout = SvgTextLayout.layout(
        element, style, frame.host(), frame.vpUserW(), frame.vpUserH());
    final Rectangle2D combinedBounds = layout.combinedBounds();
    final List<SvgTextLayout.PositionedRun> runs = layout.runs();
    if (runs.isEmpty() || combinedBounds == null) {
      return null;
    }

    if (!passesClipPath(localPt, element, combinedBounds, style, frame)) {
      return null;
    }

    for (int i = runs.size() - 1; i >= 0; i--) {
      final SvgTextLayout.PositionedRun run = runs.get(i);
      final SvgStyle runStyle = run.style();
      final PointerEvents pe = runStyle.pointerEvents();
      if (pe == PointerEvents.NONE) {
        continue;
      }
      if (requiresVisible(pe) && !runStyle.visible()) {
        continue;
      }
      if (requiresPainted(pe)) {
        final boolean hasFill = runStyle.fill().kind() != Kind.NONE;
        final boolean hasStroke = runStyle.stroke().kind() != Kind.NONE && runStyle.strokeWidth() > 0.0;
        if (!hasFill && !hasStroke) {
          continue;
        }
      }
      if (run.cellBounds().contains(localPt)) {
        return run.ownerElement();
      }
    }
    return null;
  }

  private static @Nullable Element hitTestImage(
      final Element element,
      final Point2D pt,
      final SvgStyle parentStyle,
      final HitFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(element, frame.host(), frame.vpUserW(), frame.vpUserH());
    final PointerEvents pe = style.pointerEvents();
    if (style.displayNone() || pe == PointerEvents.NONE) {
      return null;
    }
    if (requiresVisible(pe) && !style.visible()) {
      return null;
    }

    final double fontSize = style.fontSize();
    final double rootFontSize = style.rootFontSize();
    final String widthAttr = SvgDom.getNonBlankAttribute(element, "width");
    final String heightAttr = SvgDom.getNonBlankAttribute(element, "height");
    double width = widthAttr == null ? Double.NaN
        : SvgLengthParser.parseAndResolve(widthAttr, frame.vpUserW(), fontSize, rootFontSize, Double.NaN);
    double height = heightAttr == null ? Double.NaN
        : SvgLengthParser.parseAndResolve(heightAttr, frame.vpUserH(), fontSize, rootFontSize, Double.NaN);
    if ((widthAttr != null && (!Double.isFinite(width) || width <= 0.0))
        || (heightAttr != null && (!Double.isFinite(height) || height <= 0.0))) {
      return null;
    }
    if (widthAttr == null || heightAttr == null) {
      final String href = SvgIdResolver.getHref(element);
      final Image img = href == null ? null : frame.host().resolveImage(element, href);
      if (img == null) {
        return null;
      }
      if (widthAttr == null) {
        width = img.getWidth(null);
      }
      if (heightAttr == null) {
        height = img.getHeight(null);
      }
    }
    if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
      return null;
    }

    final double x = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(element, "x"), frame.vpUserW(), fontSize, rootFontSize, 0.0);
    final double y = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(element, "y"), frame.vpUserH(), fontSize, rootFontSize, 0.0);
    final Rectangle2D.Double box = new Rectangle2D.Double(x, y, width, height);

    final Point2D localPt = applyInverseElementTransform(element, pt);
    if (localPt == null || !passesClipPath(localPt, element, box, style, frame)) {
      return null;
    }
    return box.contains(localPt) ? element : null;
  }

  private static boolean passesClipPath(
      final Point2D localPt,
      final Element element,
      final @Nullable Shape prebuiltShape,
      final SvgStyle style,
      final HitFrame frame) {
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
      return clip.area().contains(localPt);
    }
    return true;
  }

  private static @Nullable Point2D applyInverseElementTransform(final Element element, final Point2D pt) {
    final AffineTransform tx = SvgTransformParser.parse(SvgDom.getAttribute(element, "transform"));
    return tx == null ? pt : inverseTransformPoint(tx, pt);
  }

  private static @Nullable Point2D inverseTransformPoint(final AffineTransform tx, final Point2D pt) {
    try {
      return tx.inverseTransform(pt, new Point2D.Double());
    } catch (final NoninvertibleTransformException e) {
      return null;
    }
  }

  private static boolean requiresVisible(final PointerEvents pe) {
    return pe == PointerEvents.VISIBLE_PAINTED
        || pe == PointerEvents.VISIBLE_FILL
        || pe == PointerEvents.VISIBLE_STROKE
        || pe == PointerEvents.VISIBLE;
  }

  private static boolean requiresPainted(final PointerEvents pe) {
    return pe == PointerEvents.VISIBLE_PAINTED || pe == PointerEvents.PAINTED;
  }
}
