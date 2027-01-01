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
      int depth) {

    PaintFrame withNextDepth() {
      return new PaintFrame(this.rootBaseTx, this.bufW, this.bufH, this.vpUserW, this.vpUserH, this.host, this.resolver, this.depth + 1);
    }

    PaintFrame withViewport(final double userW, final double userH) {
      return new PaintFrame(this.rootBaseTx, this.bufW, this.bufH, userW, userH, this.host, this.resolver, this.depth + 1);
    }

    PaintFrame forOffscreenBuffer() {
      return new PaintFrame(new AffineTransform(), this.bufW, this.bufH, this.vpUserW, this.vpUserH, this.host, this.resolver, this.depth);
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
      final PaintFrame frame = new PaintFrame(rootBaseTx, bufW, bufH, vpUserW, vpUserH, effectiveHost, resolver, 0);

      if (rootStyle.opacity() < 1.0) {
        paintWithGroupOpacity(g2, frame, vpTx, rootStyle.opacity(),
            (offG, offFrame) -> paintChildren(svgRoot, offG, rootStyle, offFrame));
      } else {
        g2.transform(vpTx);
        paintChildren(svgRoot, g2, rootStyle, frame);
      }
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
      case "g" -> paintGroup(element, g, parentStyle, frame);
      case "svg" -> paintNestedSvg(element, g, parentStyle, frame);
      case "rect", "circle", "ellipse", "line", "polyline", "polygon", "path" ->
          paintShape(tag, element, g, parentStyle, frame);
      default -> {
        // Unsupported elements are ignored in Iteration 1.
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
      if (style.opacity() < 1.0) {
        final AffineTransform localTx = computeLocalTransform(frame.rootBaseTx(), g2.getTransform());
        if (localTx == null) {
          return;
        }
        paintWithGroupOpacity(g2, frame, localTx, style.opacity(),
            (offG, offFrame) -> paintChildren(group, offG, style, offFrame));
      } else {
        paintChildren(group, g2, style, frame);
      }
    } finally {
      g2.dispose();
    }
  }

  private static void paintNestedSvg(
      final Element svg,
      final Graphics2D g,
      final SvgStyle parentStyle,
      final PaintFrame frame) {
    final SvgStyle style = parentStyle.deriveFor(svg, frame.host(), frame.vpUserW(), frame.vpUserH());
    if (style.displayNone() || style.opacity() <= 0.0) {
      return;
    }

    final double fontSize = style.fontSize();
    final double rootFontSize = style.rootFontSize();
    final double x = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(svg, "x"), frame.vpUserW(), fontSize, rootFontSize, 0.0);
    final double y = SvgLengthParser.parseAndResolve(SvgDom.getAttribute(svg, "y"), frame.vpUserH(), fontSize, rootFontSize, 0.0);
    final double width = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(svg, "width"), frame.vpUserW(), fontSize, rootFontSize, frame.vpUserW());
    final double height = SvgLengthParser.parseAndResolve(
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

      final PaintFrame childFrame = frame.withViewport(innerUserW, innerUserH);
      if (style.opacity() < 1.0) {
        if (vbTx != null) {
          g2.transform(vbTx);
        }
        final AffineTransform localTx = computeLocalTransform(frame.rootBaseTx(), g2.getTransform());
        if (localTx == null) {
          return;
        }
        paintWithGroupOpacity(g2, childFrame, localTx, style.opacity(),
            (offG, offFrame) -> paintChildren(svg, offG, style, offFrame));
      } else {
        if (vbTx != null) {
          g2.transform(vbTx);
        }
        paintChildren(svg, g2, style, childFrame);
      }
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

    final Paint fillPaint = "line".equals(tag) ? null : resolvePaint(style.fill(), style.fillOpacity(), shape, style, frame);
    final Paint strokePaint = resolvePaint(style.stroke(), style.strokeOpacity(), shape, style, frame);
    final BasicStroke stroke = strokePaint == null ? null : style.createStroke();
    if (fillPaint == null && (strokePaint == null || stroke == null)) {
      return;
    }

    final Graphics2D g2 = (Graphics2D) g.create();
    try {
      applyTransform(g2, element);
      if (style.opacity() < 1.0 && fillPaint != null && strokePaint != null && stroke != null) {
        final AffineTransform localTx = computeLocalTransform(frame.rootBaseTx(), g2.getTransform());
        if (localTx == null) {
          return;
        }
        paintWithGroupOpacity(g2, frame, localTx, style.opacity(),
            (offG, offFrame) -> drawFillAndStroke(offG, shape, fillPaint, strokePaint, stroke));
      } else {
        if (style.opacity() < 1.0) {
          g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) style.opacity()));
        }
        drawFillAndStroke(g2, shape, fillPaint, strokePaint, stroke);
      }
    } finally {
      g2.dispose();
    }
  }

  private static @Nullable Paint resolvePaint(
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
