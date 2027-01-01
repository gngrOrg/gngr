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

import java.awt.Image;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgTransformParser;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Helpers for SVG {@code <clipPath>} geometry resolution, element bounding-box
 * computation, and {@code <mask>} alpha/luminance buffer compositing.
 */
final class SvgClipMask {

  private static final int MAX_BOUNDS_DEPTH = 64;

  enum Status {
    NONE,
    EMPTY,
    CLIP
  }

  record ClipResult(Status status, @Nullable Area area) {
    static final ClipResult NONE = new ClipResult(Status.NONE, null);
    static final ClipResult EMPTY = new ClipResult(Status.EMPTY, null);

    static ClipResult of(final Area area) {
      return new ClipResult(Status.CLIP, area);
    }
  }

  private SvgClipMask() {
  }

  static ClipResult resolveClipPath(
      final String clipPathId,
      final Element targetElement,
      final @Nullable Shape prebuiltTargetShape,
      final SvgStyle targetStyle,
      final SvgIdResolver resolver,
      final SvgHostContext host,
      final double vpW,
      final double vpH,
      final Set<Element> activeClips,
      final Set<Element> activeUses) {
    final Element clipEl = resolver.resolveById(clipPathId);
    if (clipEl == null || !"clippath".equals(SvgDom.localTagName(clipEl)) || activeClips.contains(clipEl)) {
      return ClipResult.NONE;
    }

    final SvgStyle clipStyle = targetStyle.deriveFor(clipEl, host, vpW, vpH);
    if (clipStyle.displayNone()) {
      return ClipResult.EMPTY;
    }

    final Set<Element> nextActiveClips = copyWith(activeClips, clipEl);
    final Area union = new Area();

    for (Node child = clipEl.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (!(child instanceof Element childEl)) {
        continue;
      }
      final String childTag = SvgDom.localTagName(childEl);
      final SvgStyle childStyle = clipStyle.deriveFor(childEl, host, vpW, vpH);
      if (childStyle.displayNone()) {
        continue;
      }

      if ("use".equals(childTag)) {
        final Element ref = resolver.resolveByHref(childEl);
        if (ref == null || activeUses.contains(ref)) {
          continue;
        }
        final String refTag = SvgDom.localTagName(ref);
        if (!isClipShapeTag(refTag)) {
          continue;
        }
        final SvgStyle refStyle = childStyle.deriveFor(ref, host, vpW, vpH);
        if (refStyle.displayNone()) {
          continue;
        }
        final Shape shape = buildClipShape(refTag, ref, refStyle, host, vpW, vpH);
        if (shape == null) {
          continue;
        }
        final AffineTransform tx = new AffineTransform();
        final AffineTransform useTx = SvgTransformParser.parse(SvgDom.getAttribute(childEl, "transform"));
        if (useTx != null) {
          tx.concatenate(useTx);
        }
        final double ux = SvgLengthParser.parseAndResolve(
            SvgDom.getAttribute(childEl, "x"), vpW, childStyle.fontSize(), childStyle.rootFontSize(), 0.0);
        final double uy = SvgLengthParser.parseAndResolve(
            SvgDom.getAttribute(childEl, "y"), vpH, childStyle.fontSize(), childStyle.rootFontSize(), 0.0);
        if (ux != 0.0 || uy != 0.0) {
          tx.translate(ux, uy);
        }
        final AffineTransform refTx = SvgTransformParser.parse(SvgDom.getAttribute(ref, "transform"));
        if (refTx != null) {
          tx.concatenate(refTx);
        }
        union.add(new Area(tx.createTransformedShape(shape)));
      } else if (isClipShapeTag(childTag)) {
        final Shape shape = buildClipShape(childTag, childEl, childStyle, host, vpW, vpH);
        if (shape == null) {
          continue;
        }
        final AffineTransform childTx = SvgTransformParser.parse(SvgDom.getAttribute(childEl, "transform"));
        final Shape transformed = childTx != null ? childTx.createTransformedShape(shape) : shape;
        union.add(new Area(transformed));
      }
    }

    if (union.isEmpty()) {
      return ClipResult.EMPTY;
    }

    final AffineTransform clipTx = SvgTransformParser.parse(SvgDom.getAttribute(clipEl, "transform"));
    if (clipTx != null) {
      union.transform(clipTx);
    }

    final String units = SvgDom.getNonBlankAttribute(clipEl, "clipPathUnits");
    if (units != null && "objectBoundingBox".equalsIgnoreCase(units)) {
      final Rectangle2D bbox = prebuiltTargetShape != null
          ? prebuiltTargetShape.getBounds2D()
          : computeElementBounds(targetElement, targetStyle, resolver, host, vpW, vpH, activeUses);
      if (bbox == null || bbox.getWidth() <= 0.0 || bbox.getHeight() <= 0.0) {
        return ClipResult.EMPTY;
      }
      union.transform(new AffineTransform(
          bbox.getWidth(), 0.0,
          0.0, bbox.getHeight(),
          bbox.getX(), bbox.getY()));
    }

    final String nestedClipId = clipStyle.clipPathId();
    if (nestedClipId != null) {
      final ClipResult nested = resolveClipPath(
          nestedClipId, targetElement, prebuiltTargetShape, targetStyle, resolver, host, vpW, vpH,
          nextActiveClips, activeUses);
      if (nested.status() == Status.EMPTY) {
        return ClipResult.EMPTY;
      }
      if (nested.status() == Status.CLIP && nested.area() != null) {
        union.intersect(nested.area());
      }
    }

    return union.isEmpty() ? ClipResult.EMPTY : ClipResult.of(union);
  }

  static @Nullable Rectangle2D computeElementBounds(
      final Element element,
      final SvgStyle style,
      final SvgIdResolver resolver,
      final SvgHostContext host,
      final double vpW,
      final double vpH,
      final Set<Element> activeUses) {
    return computeBoundsInternal(element, style, resolver, host, vpW, vpH, activeUses, 0);
  }

  private static @Nullable Rectangle2D computeBoundsInternal(
      final Element element,
      final SvgStyle style,
      final SvgIdResolver resolver,
      final SvgHostContext host,
      final double vpW,
      final double vpH,
      final Set<Element> activeUses,
      final int depth) {
    if (depth > MAX_BOUNDS_DEPTH) {
      return null;
    }
    final String tag = SvgDom.localTagName(element);
    if (isShapeTag(tag)) {
      final Shape shape = SvgShapeBuilder.buildShape(tag, element, style, vpW, vpH);
      return shape == null ? null : shape.getBounds2D();
    }
    if ("text".equals(tag)) {
      return SvgTextLayout.computeBounds(element, style, host, vpW, vpH);
    }
    if ("image".equals(tag)) {
      final double fontSize = style.fontSize();
      final double rootFontSize = style.rootFontSize();
      final double x = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(element, "x"), vpW, fontSize, rootFontSize, 0.0);
      final double y = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(element, "y"), vpH, fontSize, rootFontSize, 0.0);
      final String widthAttr = SvgDom.getNonBlankAttribute(element, "width");
      final String heightAttr = SvgDom.getNonBlankAttribute(element, "height");
      double w = widthAttr == null ? Double.NaN
          : SvgLengthParser.parseAndResolve(widthAttr, vpW, fontSize, rootFontSize, Double.NaN);
      double h = heightAttr == null ? Double.NaN
          : SvgLengthParser.parseAndResolve(heightAttr, vpH, fontSize, rootFontSize, Double.NaN);
      if ((widthAttr != null && (!Double.isFinite(w) || w <= 0.0))
          || (heightAttr != null && (!Double.isFinite(h) || h <= 0.0))) {
        return null;
      }
      if (widthAttr == null || heightAttr == null) {
        final String href = SvgIdResolver.getHref(element);
        final Image img = href == null ? null : host.resolveImage(element, href);
        if (img == null) {
          return null;
        }
        if (widthAttr == null) {
          w = img.getWidth(null);
        }
        if (heightAttr == null) {
          h = img.getHeight(null);
        }
      }
      return (Double.isFinite(w) && Double.isFinite(h) && w > 0.0 && h > 0.0)
          ? new Rectangle2D.Double(x, y, w, h)
          : null;
    }
    if ("g".equals(tag) || "svg".equals(tag) || "a".equals(tag)) {
      Rectangle2D combined = null;
      for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
        if (!(child instanceof Element childEl)) {
          continue;
        }
        final SvgStyle childStyle = style.deriveFor(childEl, host, vpW, vpH);
        if (childStyle.displayNone()) {
          continue;
        }
        final Rectangle2D childBounds = computeBoundsInternal(
            childEl, childStyle, resolver, host, vpW, vpH, activeUses, depth + 1);
        if (childBounds == null) {
          continue;
        }
        final AffineTransform childTx = SvgTransformParser.parse(SvgDom.getAttribute(childEl, "transform"));
        final Rectangle2D transformed = childTx != null
            ? childTx.createTransformedShape(childBounds).getBounds2D()
            : childBounds;
        combined = combined == null ? new Rectangle2D.Double(
            transformed.getX(), transformed.getY(), transformed.getWidth(), transformed.getHeight())
            : combined.createUnion(transformed);
      }
      return combined;
    }
    if ("use".equals(tag)) {
      final Element ref = resolver.resolveByHref(element);
      if (ref == null || activeUses.contains(ref)) {
        return null;
      }
      final double ux = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(element, "x"), vpW, style.fontSize(), style.rootFontSize(), 0.0);
      final double uy = SvgLengthParser.parseAndResolve(
          SvgDom.getAttribute(element, "y"), vpH, style.fontSize(), style.rootFontSize(), 0.0);
      if ("symbol".equals(SvgDom.localTagName(ref))) {
        final double uw = SvgLengthParser.parseAndResolve(
            SvgDom.getAttribute(element, "width"), vpW, style.fontSize(), style.rootFontSize(), vpW);
        final double uh = SvgLengthParser.parseAndResolve(
            SvgDom.getAttribute(element, "height"), vpH, style.fontSize(), style.rootFontSize(), vpH);
        return (uw > 0.0 && uh > 0.0) ? new Rectangle2D.Double(ux, uy, uw, uh) : null;
      }
      final SvgStyle refStyle = style.deriveFor(ref, host, vpW, vpH);
      final Rectangle2D refBounds = computeBoundsInternal(
          ref, refStyle, resolver, host, vpW, vpH, copyWith(activeUses, ref), depth + 1);
      if (refBounds == null) {
        return null;
      }
      final AffineTransform tx = AffineTransform.getTranslateInstance(ux, uy);
      final AffineTransform refTx = SvgTransformParser.parse(SvgDom.getAttribute(ref, "transform"));
      if (refTx != null) {
        tx.concatenate(refTx);
      }
      return tx.createTransformedShape(refBounds).getBounds2D();
    }
    return null;
  }

  /**
   * Modulates {@code contentBuf}'s alpha channel in place using {@code maskBuf}
   * according to either alpha masking or sRGB luminance masking.
   */
  static void applyMaskToBuffer(
      final BufferedImage contentBuf,
      final BufferedImage maskBuf,
      final boolean maskTypeAlpha) {
    final int w = Math.min(contentBuf.getWidth(), maskBuf.getWidth());
    final int h = Math.min(contentBuf.getHeight(), maskBuf.getHeight());
    if (w <= 0 || h <= 0) {
      return;
    }
    final int[] contentPixels = contentBuf.getRGB(0, 0, w, h, null, 0, w);
    final int[] maskPixels = maskBuf.getRGB(0, 0, w, h, null, 0, w);

    for (int i = 0; i < contentPixels.length; i++) {
      final int c = contentPixels[i];
      final int cA = (c >>> 24) & 0xFF;
      if (cA == 0) {
        continue;
      }
      final int m = maskPixels[i];
      final int mA = (m >>> 24) & 0xFF;
      if (mA == 0) {
        contentPixels[i] = 0;
        continue;
      }

      final double factor;
      if (maskTypeAlpha) {
        factor = mA / 255.0;
      } else {
        final int mR = (m >>> 16) & 0xFF;
        final int mG = (m >>> 8) & 0xFF;
        final int mB = m & 0xFF;
        final double luma = (0.2126 * mR + 0.7152 * mG + 0.0722 * mB) / 255.0;
        factor = luma * (mA / 255.0);
      }

      final int outA = (int) Math.round(cA * factor);
      if (outA <= 0) {
        contentPixels[i] = 0;
      } else {
        contentPixels[i] = (Math.min(255, outA) << 24) | (c & 0x00FFFFFF);
      }
    }

    contentBuf.setRGB(0, 0, w, h, contentPixels, 0, w);
  }

  static Set<Element> emptyIdentitySet() {
    return Collections.emptySet();
  }

  static Set<Element> copyWith(final Set<Element> existing, final Element added) {
    final Set<Element> next = Collections.newSetFromMap(new IdentityHashMap<>(existing.size() + 1));
    next.addAll(existing);
    next.add(added);
    return next;
  }

  private static @Nullable Shape buildClipShape(
      final String tag,
      final Element element,
      final SvgStyle style,
      final SvgHostContext host,
      final double vpW,
      final double vpH) {
    if ("text".equals(tag)) {
      return SvgTextLayout.buildCombinedOutline(element, style, host, vpW, vpH);
    }
    final Shape shape = SvgShapeBuilder.buildShape(tag, element, style, vpW, vpH);
    if (shape instanceof Path2D path) {
      // Clip paths obey clip-rule rather than fill-rule.
      path.setWindingRule(style.clipRule());
    }
    return shape;
  }

  private static boolean isClipShapeTag(final String tag) {
    return switch (tag) {
      case "rect", "circle", "ellipse", "polyline", "polygon", "path", "text" -> true;
      default -> false;
    };
  }

  private static boolean isShapeTag(final String tag) {
    return "line".equals(tag) || isClipShapeTag(tag);
  }
}
