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

import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.PaintContext;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.parse.SvgTransformParser;
import org.lobobrowser.svg.parse.SvgViewBox;
import org.lobobrowser.svg.parse.SvgViewBox.PreserveAspectRatio;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Builds Java2D {@link Paint} instances for SVG {@code <pattern>} elements,
 * supporting {@code patternUnits}, {@code patternContentUnits},
 * {@code viewBox}, {@code preserveAspectRatio}, {@code patternTransform}, and
 * {@code href}/{@code xlink:href} template inheritance.
 */
final class SvgPatternBuilder {

  private static final int MAX_HREF_DEPTH = 32;
  private static final int MAX_TILE_DIM = 1024;
  private static final double MIN_DETERMINANT = 1e-12;

  @FunctionalInterface
  interface ChildPainter {
    void paintChildren(
        Element contentOwner,
        Graphics2D g,
        SvgStyle patternStyle,
        int texW,
        int texH,
        double innerVpW,
        double innerVpH,
        Set<Element> patternChain);
  }

  private SvgPatternBuilder() {
  }

  static @Nullable Paint buildPaint(
      final Element patternEl,
      final SvgIdResolver resolver,
      final SvgHostContext host,
      final SvgStyle targetStyle,
      final double paintOpacity,
      final @Nullable Rectangle2D shapeBounds,
      final double vpW,
      final double vpH,
      final AffineTransform currentTx,
      final Set<Element> activePatternTargets,
      final ChildPainter childPainter) {
    if (!"pattern".equals(SvgDom.localTagName(patternEl)) || paintOpacity <= 0.0) {
      return null;
    }

    final List<Element> chain = collectChain(patternEl, resolver);
    if (chain.isEmpty()) {
      return null;
    }
    for (final Element el : chain) {
      if (activePatternTargets.contains(el)) {
        return null;
      }
    }

    final Element contentOwner = findContentOwner(chain);
    if (contentOwner == null) {
      return null;
    }

    final String unitsAttr = findAttribute(chain, "patternUnits");
    final boolean unitsObb = unitsAttr == null || !"userSpaceOnUse".equalsIgnoreCase(unitsAttr);

    final double fontSize = targetStyle.fontSize();
    final double rootFontSize = targetStyle.rootFontSize();
    final double tileX;
    final double tileY;
    final double tileW;
    final double tileH;
    if (unitsObb) {
      if (shapeBounds == null || shapeBounds.getWidth() <= 0.0 || shapeBounds.getHeight() <= 0.0) {
        return null;
      }
      final double x = parseCoord(findAttribute(chain, "x"), 1.0, fontSize, rootFontSize, 0.0);
      final double y = parseCoord(findAttribute(chain, "y"), 1.0, fontSize, rootFontSize, 0.0);
      final double w = parseCoord(findAttribute(chain, "width"), 1.0, fontSize, rootFontSize, 0.0);
      final double h = parseCoord(findAttribute(chain, "height"), 1.0, fontSize, rootFontSize, 0.0);
      tileX = shapeBounds.getX() + x * shapeBounds.getWidth();
      tileY = shapeBounds.getY() + y * shapeBounds.getHeight();
      tileW = w * shapeBounds.getWidth();
      tileH = h * shapeBounds.getHeight();
    } else {
      tileX = parseCoord(findAttribute(chain, "x"), vpW, fontSize, rootFontSize, 0.0);
      tileY = parseCoord(findAttribute(chain, "y"), vpH, fontSize, rootFontSize, 0.0);
      tileW = parseCoord(findAttribute(chain, "width"), vpW, fontSize, rootFontSize, 0.0);
      tileH = parseCoord(findAttribute(chain, "height"), vpH, fontSize, rootFontSize, 0.0);
    }

    if (!Double.isFinite(tileW) || !Double.isFinite(tileH) || tileW <= 0.0 || tileH <= 0.0) {
      return null;
    }

    final AffineTransform patternTx = SvgTransformParser.parse(findAttribute(chain, "patternTransform"));
    if (patternTx != null && Math.abs(patternTx.getDeterminant()) < MIN_DETERMINANT) {
      return null;
    }

    final AffineTransform contentTx;
    final double innerVpW;
    final double innerVpH;
    final SvgViewBox viewBox = SvgViewBox.parseViewBox(findAttribute(chain, "viewBox"));
    if (viewBox != null) {
      if (viewBox.isEmpty()) {
        return null;
      }
      final PreserveAspectRatio par = SvgViewBox.parsePreserveAspectRatio(
          findAttribute(chain, "preserveAspectRatio"));
      contentTx = viewBox.computeTransform(tileW, tileH, par);
      innerVpW = viewBox.width();
      innerVpH = viewBox.height();
    } else {
      final String contentUnitsAttr = findAttribute(chain, "patternContentUnits");
      if (contentUnitsAttr != null && "objectBoundingBox".equalsIgnoreCase(contentUnitsAttr)) {
        if (shapeBounds == null || shapeBounds.getWidth() <= 0.0 || shapeBounds.getHeight() <= 0.0) {
          return null;
        }
        contentTx = AffineTransform.getScaleInstance(shapeBounds.getWidth(), shapeBounds.getHeight());
        innerVpW = 1.0;
        innerVpH = 1.0;
      } else {
        contentTx = null;
        innerVpW = vpW;
        innerVpH = vpH;
      }
    }

    final AffineTransform scaleTx = new AffineTransform(currentTx);
    if (patternTx != null) {
      scaleTx.concatenate(patternTx);
    }
    final double sx = Math.hypot(scaleTx.getScaleX(), scaleTx.getShearY());
    final double sy = Math.hypot(scaleTx.getShearX(), scaleTx.getScaleY());
    double rawW = tileW * (sx > 0.0 && Double.isFinite(sx) ? sx : 1.0);
    double rawH = tileH * (sy > 0.0 && Double.isFinite(sy) ? sy : 1.0);
    if (rawW > MAX_TILE_DIM || rawH > MAX_TILE_DIM) {
      final double clampScale = Math.min(MAX_TILE_DIM / rawW, MAX_TILE_DIM / rawH);
      rawW *= clampScale;
      rawH *= clampScale;
    }
    final int texW = Math.max(1, (int) Math.ceil(rawW));
    final int texH = Math.max(1, (int) Math.ceil(rawH));

    // Seed from root style so pattern children do not inherit fill="url(#self)" from the target shape.
    final SvgStyle patternStyle = SvgStyle.root(patternEl, host, innerVpW, innerVpH);
    if (patternStyle.displayNone()) {
      return null;
    }

    final Set<Element> nextActive = Collections.newSetFromMap(
        new IdentityHashMap<>(activePatternTargets.size() + chain.size()));
    nextActive.addAll(activePatternTargets);
    nextActive.addAll(chain);

    final BufferedImage tile = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D tileG = tile.createGraphics();
    try {
      tileG.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      tileG.scale(texW / tileW, texH / tileH);
      if (contentTx != null) {
        tileG.transform(contentTx);
      }
      childPainter.paintChildren(contentOwner, tileG, patternStyle, texW, texH, innerVpW, innerVpH, nextActive);
    } finally {
      tileG.dispose();
    }

    if (paintOpacity < 1.0) {
      applyOpacity(tile, Math.max(0.0, Math.min(1.0, paintOpacity)));
    }

    final TexturePaint basePaint = new TexturePaint(tile, new Rectangle2D.Double(tileX, tileY, tileW, tileH));
    if (patternTx == null || patternTx.isIdentity()) {
      return basePaint;
    }
    return new TransformedTexturePaint(basePaint, patternTx);
  }

  private static List<Element> collectChain(final Element start, final SvgIdResolver resolver) {
    final List<Element> chain = new ArrayList<>(4);
    final Set<Element> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    Element current = start;
    while (current != null && chain.size() < MAX_HREF_DEPTH && visited.add(current)) {
      if (!"pattern".equals(SvgDom.localTagName(current))) {
        break;
      }
      chain.add(current);
      current = resolver.resolveByHref(current);
    }
    return chain;
  }

  private static @Nullable Element findContentOwner(final List<Element> chain) {
    for (final Element el : chain) {
      for (Node child = el.getFirstChild(); child != null; child = child.getNextSibling()) {
        if (child instanceof Element) {
          return el;
        }
      }
    }
    return null;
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

  private static void applyOpacity(final BufferedImage image, final double opacity) {
    final int w = image.getWidth();
    final int h = image.getHeight();
    final int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
    for (int i = 0; i < pixels.length; i++) {
      final int argb = pixels[i];
      final int a = (argb >>> 24) & 0xFF;
      if (a == 0) {
        continue;
      }
      final int outA = Math.min(255, Math.max(0, (int) Math.round(a * opacity)));
      pixels[i] = (outA << 24) | (argb & 0x00FFFFFF);
    }
    image.setRGB(0, 0, w, h, pixels, 0, w);
  }

  private static final class TransformedTexturePaint implements Paint {
    private final TexturePaint delegate;
    private final AffineTransform patternTx;

    TransformedTexturePaint(final TexturePaint delegate, final AffineTransform patternTx) {
      this.delegate = delegate;
      this.patternTx = new AffineTransform(patternTx);
    }

    @Override
    public PaintContext createContext(
        final ColorModel cm,
        final Rectangle deviceBounds,
        final Rectangle2D userBounds,
        final AffineTransform xform,
        final RenderingHints hints) {
      final AffineTransform combined = new AffineTransform(xform);
      combined.concatenate(this.patternTx);
      Rectangle2D transformedUserBounds = userBounds;
      if (userBounds != null) {
        try {
          transformedUserBounds = this.patternTx.createInverse().createTransformedShape(userBounds).getBounds2D();
        } catch (final NoninvertibleTransformException ignored) {
        }
      }
      return this.delegate.createContext(cm, deviceBounds, transformedUserBounds, combined, hints);
    }

    @Override
    public int getTransparency() {
      return this.delegate.getTransparency();
    }
  }
}
