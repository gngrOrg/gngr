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
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Pure-Java2D processor for core SVG {@code <filter>} primitives:
 * {@code feGaussianBlur}, {@code feOffset}, {@code feFlood},
 * {@code feColorMatrix}, {@code feComposite}, {@code feMerge}, and
 * {@code feDropShadow}.
 */
final class SvgFilterProcessor {

  private static final double MAX_SIGMA_PX = 100.0;
  private static final int MAX_KERNEL_RADIUS = 150;

  private SvgFilterProcessor() {
  }

  static @Nullable BufferedImage applyFilter(
      final Element filterEl,
      final BufferedImage sourceGraphic,
      final AffineTransform localTx,
      final Element targetElement,
      final @Nullable Shape prebuiltShape,
      final SvgStyle targetStyle,
      final SvgHostContext host,
      final SvgIdResolver resolver,
      final double vpW,
      final double vpH,
      final Set<Element> activeUseTargets) {
    final int bufW = sourceGraphic.getWidth();
    final int bufH = sourceGraphic.getHeight();
    if (bufW <= 0 || bufH <= 0) {
      return new BufferedImage(Math.max(1, bufW), Math.max(1, bufH), BufferedImage.TYPE_INT_ARGB);
    }

    final SvgStyle filterStyle = targetStyle.deriveFor(filterEl, host, vpW, vpH);
    if (filterStyle.displayNone()) {
      return emptyBuffer(bufW, bufH);
    }

    final String filterUnitsAttr = SvgDom.getNonBlankAttribute(filterEl, "filterUnits");
    final boolean filterUnitsObb = filterUnitsAttr == null || !"userSpaceOnUse".equalsIgnoreCase(filterUnitsAttr);
    final String primUnitsAttr = SvgDom.getNonBlankAttribute(filterEl, "primitiveUnits");
    final boolean primitiveUnitsObb = primUnitsAttr != null && "objectBoundingBox".equalsIgnoreCase(primUnitsAttr);

    Rectangle2D targetBbox = null;
    if (filterUnitsObb || primitiveUnitsObb) {
      targetBbox = prebuiltShape != null
          ? prebuiltShape.getBounds2D()
          : SvgClipMask.computeElementBounds(
              targetElement, targetStyle, resolver, host, vpW, vpH, activeUseTargets);
      if (targetBbox == null || targetBbox.getWidth() <= 0.0 || targetBbox.getHeight() <= 0.0) {
        return emptyBuffer(bufW, bufH);
      }
    }

    final double filterRefW = filterUnitsObb ? 1.0 : vpW;
    final double filterRefH = filterUnitsObb ? 1.0 : vpH;
    final double fFontSize = filterStyle.fontSize();
    final double fRootFontSize = filterStyle.rootFontSize();
    final double fx = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(filterEl, "x"), filterRefW, fFontSize, fRootFontSize, -0.1 * filterRefW);
    final double fy = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(filterEl, "y"), filterRefH, fFontSize, fRootFontSize, -0.1 * filterRefH);
    final double fw = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(filterEl, "width"), filterRefW, fFontSize, fRootFontSize, 1.2 * filterRefW);
    final double fh = SvgLengthParser.parseAndResolve(
        SvgDom.getAttribute(filterEl, "height"), filterRefH, fFontSize, fRootFontSize, 1.2 * filterRefH);
    if (!Double.isFinite(fw) || !Double.isFinite(fh) || fw <= 0.0 || fh <= 0.0) {
      return emptyBuffer(bufW, bufH);
    }

    final double regX = filterUnitsObb ? targetBbox.getX() + fx * targetBbox.getWidth() : fx;
    final double regY = filterUnitsObb ? targetBbox.getY() + fy * targetBbox.getHeight() : fy;
    final double regW = filterUnitsObb ? fw * targetBbox.getWidth() : fw;
    final double regH = filterUnitsObb ? fh * targetBbox.getHeight() : fh;
    final Rectangle2D.Double filterRegionUser = new Rectangle2D.Double(regX, regY, regW, regH);
    final Rectangle bufBounds = new Rectangle(0, 0, bufW, bufH);
    final Rectangle filterClipPx = transformAndIntersect(filterRegionUser, localTx, bufBounds);
    if (filterClipPx.isEmpty()) {
      return emptyBuffer(bufW, bufH);
    }

    final double txScaleX = Math.hypot(localTx.getScaleX(), localTx.getShearY());
    final double txScaleY = Math.hypot(localTx.getShearX(), localTx.getScaleY());
    final double safeTxX = (txScaleX > 0.0 && Double.isFinite(txScaleX)) ? txScaleX : 1.0;
    final double safeTxY = (txScaleY > 0.0 && Double.isFinite(txScaleY)) ? txScaleY : 1.0;
    final double primScaleX = (primitiveUnitsObb ? targetBbox.getWidth() : 1.0) * safeTxX;
    final double primScaleY = (primitiveUnitsObb ? targetBbox.getHeight() : 1.0) * safeTxY;

    BufferedImage sourceAlpha = null;
    final Map<String, BufferedImage> namedResults = new HashMap<>();
    BufferedImage lastResult = sourceGraphic;
    boolean ranAny = false;

    for (Node child = filterEl.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (!(child instanceof Element prim)) {
        continue;
      }
      final String tag = SvgDom.localTagName(prim);
      final SvgStyle primStyle = filterStyle.deriveFor(prim, host, vpW, vpH);
      final Rectangle subClipPx = resolveSubregionClip(
          prim, primStyle, primitiveUnitsObb, targetBbox, filterRegionUser, localTx, filterClipPx);

      final BufferedImage out;
      switch (tag) {
        case "fegaussianblur" -> {
          final String inAttr = SvgDom.getNonBlankAttribute(prim, "in");
          if ("SourceAlpha".equals(inAttr) && sourceAlpha == null) {
            sourceAlpha = buildSourceAlpha(sourceGraphic);
          }
          final BufferedImage src = resolveInput(inAttr, sourceGraphic, sourceAlpha, namedResults, lastResult);
          out = applyGaussianBlur(prim, src, primScaleX, primScaleY, subClipPx);
        }
        case "feoffset" -> {
          final String inAttr = SvgDom.getNonBlankAttribute(prim, "in");
          if ("SourceAlpha".equals(inAttr) && sourceAlpha == null) {
            sourceAlpha = buildSourceAlpha(sourceGraphic);
          }
          final BufferedImage src = resolveInput(inAttr, sourceGraphic, sourceAlpha, namedResults, lastResult);
          out = applyOffset(prim, src, primitiveUnitsObb, targetBbox, localTx, subClipPx);
        }
        case "feflood" -> out = applyFlood(prim, primStyle, host, bufW, bufH, subClipPx);
        case "fecolormatrix" -> {
          final String inAttr = SvgDom.getNonBlankAttribute(prim, "in");
          if ("SourceAlpha".equals(inAttr) && sourceAlpha == null) {
            sourceAlpha = buildSourceAlpha(sourceGraphic);
          }
          final BufferedImage src = resolveInput(inAttr, sourceGraphic, sourceAlpha, namedResults, lastResult);
          out = applyColorMatrix(prim, src, subClipPx);
        }
        case "fecomposite" -> {
          final String inAttr = SvgDom.getNonBlankAttribute(prim, "in");
          final String in2Attr = SvgDom.getNonBlankAttribute(prim, "in2");
          if (("SourceAlpha".equals(inAttr) || "SourceAlpha".equals(in2Attr)) && sourceAlpha == null) {
            sourceAlpha = buildSourceAlpha(sourceGraphic);
          }
          final BufferedImage src1 = resolveInput(inAttr, sourceGraphic, sourceAlpha, namedResults, lastResult);
          final BufferedImage src2 = resolveInput(in2Attr, sourceGraphic, sourceAlpha, namedResults, lastResult);
          out = applyComposite(prim, src1, src2, subClipPx);
        }
        case "femerge" -> {
          if (needsSourceAlphaInMerge(prim) && sourceAlpha == null) {
            sourceAlpha = buildSourceAlpha(sourceGraphic);
          }
          out = applyMerge(prim, sourceGraphic, sourceAlpha, namedResults, lastResult, subClipPx);
        }
        case "fedropshadow" -> {
          final String inAttr = SvgDom.getNonBlankAttribute(prim, "in");
          if ("SourceAlpha".equals(inAttr) && sourceAlpha == null) {
            sourceAlpha = buildSourceAlpha(sourceGraphic);
          }
          final BufferedImage src = resolveInput(inAttr, sourceGraphic, sourceAlpha, namedResults, lastResult);
          out = applyDropShadow(
              prim, primStyle, host, src, primitiveUnitsObb, targetBbox, localTx, primScaleX, primScaleY, subClipPx);
        }
        default -> {
          continue;
        }
      }

      final BufferedImage clipped = clipToRect(out, subClipPx);
      lastResult = clipped;
      ranAny = true;
      final String resultName = SvgDom.getNonBlankAttribute(prim, "result");
      if (resultName != null) {
        namedResults.put(resultName, clipped);
      }
    }

    return ranAny ? lastResult : emptyBuffer(bufW, bufH);
  }

  private static boolean needsSourceAlphaInMerge(final Element mergeEl) {
    for (Node child = mergeEl.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child instanceof Element nodeEl && "femergenode".equals(SvgDom.localTagName(nodeEl))) {
        if ("SourceAlpha".equals(SvgDom.getNonBlankAttribute(nodeEl, "in"))) {
          return true;
        }
      }
    }
    return false;
  }

  private static BufferedImage resolveInput(
      final @Nullable String ref,
      final BufferedImage sourceGraphic,
      final @Nullable BufferedImage sourceAlpha,
      final Map<String, BufferedImage> namedResults,
      final BufferedImage lastResult) {
    if (ref == null) {
      return lastResult;
    }
    if ("SourceGraphic".equals(ref)) {
      return sourceGraphic;
    }
    if ("SourceAlpha".equals(ref)) {
      return sourceAlpha != null ? sourceAlpha : buildSourceAlpha(sourceGraphic);
    }
    final BufferedImage named = namedResults.get(ref);
    return named != null ? named : lastResult;
  }

  private static BufferedImage buildSourceAlpha(final BufferedImage sourceGraphic) {
    final int w = sourceGraphic.getWidth();
    final int h = sourceGraphic.getHeight();
    final int[] pixels = sourceGraphic.getRGB(0, 0, w, h, null, 0, w);
    for (int i = 0; i < pixels.length; i++) {
      pixels[i] = pixels[i] & 0xFF000000;
    }
    final BufferedImage alpha = emptyBuffer(w, h);
    alpha.setRGB(0, 0, w, h, pixels, 0, w);
    return alpha;
  }

  private static BufferedImage applyGaussianBlur(
      final Element prim,
      final BufferedImage src,
      final double primScaleX,
      final double primScaleY,
      final Rectangle subClipPx) {
    final int w = src.getWidth();
    final int h = src.getHeight();
    if (subClipPx.isEmpty()) {
      return emptyBuffer(w, h);
    }
    final double[] stdDev = parsePair(SvgDom.getAttribute(prim, "stdDeviation"), 0.0, 0.0);
    final double sigmaX = clamp(Math.max(0.0, stdDev[0]) * primScaleX, 0.0, MAX_SIGMA_PX);
    final double sigmaY = clamp(Math.max(0.0, stdDev[1]) * primScaleY, 0.0, MAX_SIGMA_PX);
    final boolean duplicateEdges = "duplicate".equalsIgnoreCase(SvgDom.getNonBlankAttribute(prim, "edgeMode"));
    return gaussianBlur(src, sigmaX, sigmaY, duplicateEdges);
  }

  private static BufferedImage gaussianBlur(
      final BufferedImage src,
      final double sigmaX,
      final double sigmaY,
      final boolean duplicateEdges) {
    final int w = src.getWidth();
    final int h = src.getHeight();
    if (sigmaX < 1e-4 && sigmaY < 1e-4) {
      return copyBuffer(src);
    }

    final int[] srcPx = src.getRGB(0, 0, w, h, null, 0, w);
    final float[] a = new float[srcPx.length];
    final float[] r = new float[srcPx.length];
    final float[] g = new float[srcPx.length];
    final float[] b = new float[srcPx.length];
    for (int i = 0; i < srcPx.length; i++) {
      final int argb = srcPx[i];
      final float alpha = ((argb >>> 24) & 0xFF) / 255.0f;
      a[i] = alpha;
      // Premultiply so transparent neighbors never bleed dark RGB fringes.
      r[i] = (((argb >>> 16) & 0xFF) / 255.0f) * alpha;
      g[i] = (((argb >>> 8) & 0xFF) / 255.0f) * alpha;
      b[i] = ((argb & 0xFF) / 255.0f) * alpha;
    }

    float[] tmpA = a;
    float[] tmpR = r;
    float[] tmpG = g;
    float[] tmpB = b;

    if (sigmaX >= 1e-4) {
      final float[] kx = buildGaussianKernel(sigmaX);
      final int rad = kx.length / 2;
      final float[] outA = new float[srcPx.length];
      final float[] outR = new float[srcPx.length];
      final float[] outG = new float[srcPx.length];
      final float[] outB = new float[srcPx.length];
      for (int y = 0; y < h; y++) {
        final int rowOffset = y * w;
        for (int x = 0; x < w; x++) {
          float sa = 0.0f;
          float sr = 0.0f;
          float sg = 0.0f;
          float sb = 0.0f;
          for (int k = -rad; k <= rad; k++) {
            int sx = x + k;
            if (sx < 0 || sx >= w) {
              if (!duplicateEdges) {
                continue;
              }
              sx = sx < 0 ? 0 : w - 1;
            }
            final int idx = rowOffset + sx;
            final float weight = kx[k + rad];
            sa += tmpA[idx] * weight;
            sr += tmpR[idx] * weight;
            sg += tmpG[idx] * weight;
            sb += tmpB[idx] * weight;
          }
          final int dst = rowOffset + x;
          outA[dst] = sa;
          outR[dst] = sr;
          outG[dst] = sg;
          outB[dst] = sb;
        }
      }
      tmpA = outA;
      tmpR = outR;
      tmpG = outG;
      tmpB = outB;
    }

    if (sigmaY >= 1e-4) {
      final float[] ky = buildGaussianKernel(sigmaY);
      final int rad = ky.length / 2;
      final float[] outA = new float[srcPx.length];
      final float[] outR = new float[srcPx.length];
      final float[] outG = new float[srcPx.length];
      final float[] outB = new float[srcPx.length];
      for (int y = 0; y < h; y++) {
        final int rowOffset = y * w;
        for (int x = 0; x < w; x++) {
          float sa = 0.0f;
          float sr = 0.0f;
          float sg = 0.0f;
          float sb = 0.0f;
          for (int k = -rad; k <= rad; k++) {
            int sy = y + k;
            if (sy < 0 || sy >= h) {
              if (!duplicateEdges) {
                continue;
              }
              sy = sy < 0 ? 0 : h - 1;
            }
            final int idx = sy * w + x;
            final float weight = ky[k + rad];
            sa += tmpA[idx] * weight;
            sr += tmpR[idx] * weight;
            sg += tmpG[idx] * weight;
            sb += tmpB[idx] * weight;
          }
          final int dst = rowOffset + x;
          outA[dst] = sa;
          outR[dst] = sr;
          outG[dst] = sg;
          outB[dst] = sb;
        }
      }
      tmpA = outA;
      tmpR = outR;
      tmpG = outG;
      tmpB = outB;
    }

    final int[] dstPx = new int[srcPx.length];
    for (int i = 0; i < dstPx.length; i++) {
      final float alpha = clampF(tmpA[i]);
      if (alpha <= 0.0f) {
        dstPx[i] = 0;
        continue;
      }
      final float invA = 1.0f / alpha;
      final int ia = Math.round(alpha * 255.0f);
      final int ir = Math.round(clampF(tmpR[i] * invA) * 255.0f);
      final int ig = Math.round(clampF(tmpG[i] * invA) * 255.0f);
      final int ib = Math.round(clampF(tmpB[i] * invA) * 255.0f);
      dstPx[i] = (ia << 24) | (ir << 16) | (ig << 8) | ib;
    }
    final BufferedImage result = emptyBuffer(w, h);
    result.setRGB(0, 0, w, h, dstPx, 0, w);
    return result;
  }

  private static float[] buildGaussianKernel(final double sigma) {
    final int radius = Math.min(MAX_KERNEL_RADIUS, Math.max(1, (int) Math.ceil(sigma * 3.0)));
    final int size = radius * 2 + 1;
    final float[] kernel = new float[size];
    final double denom = 2.0 * sigma * sigma;
    double sum = 0.0;
    for (int i = -radius; i <= radius; i++) {
      final double v = Math.exp(-(i * i) / denom);
      kernel[i + radius] = (float) v;
      sum += v;
    }
    if (sum > 0.0) {
      final float inv = (float) (1.0 / sum);
      for (int i = 0; i < size; i++) {
        kernel[i] *= inv;
      }
    }
    return kernel;
  }

  private static BufferedImage applyOffset(
      final Element prim,
      final BufferedImage src,
      final boolean primitiveUnitsObb,
      final @Nullable Rectangle2D targetBbox,
      final AffineTransform localTx,
      final Rectangle subClipPx) {
    final int w = src.getWidth();
    final int h = src.getHeight();
    final BufferedImage out = emptyBuffer(w, h);
    if (subClipPx.isEmpty()) {
      return out;
    }
    double dx = parseSingleDouble(SvgDom.getAttribute(prim, "dx"), 0.0);
    double dy = parseSingleDouble(SvgDom.getAttribute(prim, "dy"), 0.0);
    if (primitiveUnitsObb && targetBbox != null) {
      dx *= targetBbox.getWidth();
      dy *= targetBbox.getHeight();
    }
    final double offX = localTx.getScaleX() * dx + localTx.getShearX() * dy;
    final double offY = localTx.getShearY() * dx + localTx.getScaleY() * dy;
    final Graphics2D g = out.createGraphics();
    try {
      g.setClip(subClipPx);
      g.drawImage(src, (int) Math.round(offX), (int) Math.round(offY), null);
    } finally {
      g.dispose();
    }
    return out;
  }

  private static BufferedImage applyFlood(
      final Element prim,
      final SvgStyle primStyle,
      final SvgHostContext host,
      final int bufW,
      final int bufH,
      final Rectangle subClipPx) {
    final BufferedImage out = emptyBuffer(bufW, bufH);
    if (subClipPx.isEmpty()) {
      return out;
    }
    final Color floodColor = resolveFloodColor(prim, primStyle, host);
    final double floodOpacity = resolveFloodOpacity(prim, host);
    final int alpha = Math.min(255, Math.max(0, (int) Math.round(floodColor.getAlpha() * floodOpacity)));
    if (alpha <= 0) {
      return out;
    }
    final Graphics2D g = out.createGraphics();
    try {
      g.setColor(new Color(floodColor.getRed(), floodColor.getGreen(), floodColor.getBlue(), alpha));
      g.fillRect(subClipPx.x, subClipPx.y, subClipPx.width, subClipPx.height);
    } finally {
      g.dispose();
    }
    return out;
  }

  private static BufferedImage applyColorMatrix(
      final Element prim,
      final BufferedImage src,
      final Rectangle subClipPx) {
    final int w = src.getWidth();
    final int h = src.getHeight();
    final BufferedImage out = emptyBuffer(w, h);
    if (subClipPx.isEmpty()) {
      return out;
    }

    final String typeRaw = SvgDom.getNonBlankAttribute(prim, "type");
    final String type = typeRaw == null ? "matrix" : typeRaw.toLowerCase(Locale.ROOT);
    final double[] values = parseNumbers(SvgDom.getAttribute(prim, "values"));
    final float[] m = buildColorMatrix(type, values);

    final int cw = subClipPx.width;
    final int ch = subClipPx.height;
    final int[] pixels = src.getRGB(subClipPx.x, subClipPx.y, cw, ch, null, 0, cw);
    for (int i = 0; i < pixels.length; i++) {
      final int argb = pixels[i];
      // SVG feColorMatrix operates on unpremultiplied RGBA values in [0, 1].
      final float r = ((argb >>> 16) & 0xFF) / 255.0f;
      final float g = ((argb >>> 8) & 0xFF) / 255.0f;
      final float b = (argb & 0xFF) / 255.0f;
      final float a = ((argb >>> 24) & 0xFF) / 255.0f;

      final float nr = clampF(m[0] * r + m[1] * g + m[2] * b + m[3] * a + m[4]);
      final float ng = clampF(m[5] * r + m[6] * g + m[7] * b + m[8] * a + m[9]);
      final float nb = clampF(m[10] * r + m[11] * g + m[12] * b + m[13] * a + m[14]);
      final float na = clampF(m[15] * r + m[16] * g + m[17] * b + m[18] * a + m[19]);

      final int ia = Math.round(na * 255.0f);
      if (ia <= 0) {
        pixels[i] = 0;
      } else {
        pixels[i] = (ia << 24)
            | (Math.round(nr * 255.0f) << 16)
            | (Math.round(ng * 255.0f) << 8)
            | Math.round(nb * 255.0f);
      }
    }
    out.setRGB(subClipPx.x, subClipPx.y, cw, ch, pixels, 0, cw);
    return out;
  }

  private static float[] buildColorMatrix(final String type, final double[] values) {
    return switch (type) {
      case "saturate" -> {
        final double s = values.length > 0 ? clamp(values[0], 0.0, 1.0) : 1.0;
        yield new float[] {
            (float) (0.213 + 0.787 * s), (float) (0.715 - 0.715 * s), (float) (0.072 - 0.072 * s), 0f, 0f,
            (float) (0.213 - 0.213 * s), (float) (0.715 + 0.285 * s), (float) (0.072 - 0.072 * s), 0f, 0f,
            (float) (0.213 - 0.213 * s), (float) (0.715 - 0.715 * s), (float) (0.072 + 0.928 * s), 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        };
      }
      case "huerotate" -> {
        final double deg = values.length > 0 ? values[0] : 0.0;
        final double rad = Math.toRadians(deg);
        final double c = Math.cos(rad);
        final double s = Math.sin(rad);
        yield new float[] {
            (float) (0.213 + c * 0.787 - s * 0.213),
            (float) (0.715 - c * 0.715 - s * 0.715),
            (float) (0.072 - c * 0.072 + s * 0.928), 0f, 0f,
            (float) (0.213 - c * 0.213 + s * 0.143),
            (float) (0.715 + c * 0.285 + s * 0.140),
            (float) (0.072 - c * 0.072 - s * 0.283), 0f, 0f,
            (float) (0.213 - c * 0.213 - s * 0.787),
            (float) (0.715 - c * 0.715 + s * 0.715),
            (float) (0.072 + c * 0.928 + s * 0.072), 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        };
      }
      case "luminancetoalpha" -> new float[] {
          0f, 0f, 0f, 0f, 0f,
          0f, 0f, 0f, 0f, 0f,
          0f, 0f, 0f, 0f, 0f,
          0.2125f, 0.7154f, 0.0721f, 0f, 0f
      };
      default -> {
        if (values.length < 20) {
          yield new float[] {
              1f, 0f, 0f, 0f, 0f,
              0f, 1f, 0f, 0f, 0f,
              0f, 0f, 1f, 0f, 0f,
              0f, 0f, 0f, 1f, 0f
          };
        }
        final float[] m = new float[20];
        for (int i = 0; i < 20; i++) {
          m[i] = (float) values[i];
        }
        yield m;
      }
    };
  }

  private static BufferedImage applyComposite(
      final Element prim,
      final BufferedImage src1,
      final BufferedImage src2,
      final Rectangle subClipPx) {
    final int w = src1.getWidth();
    final int h = src1.getHeight();
    final BufferedImage out = emptyBuffer(w, h);
    if (subClipPx.isEmpty()) {
      return out;
    }

    final String opRaw = SvgDom.getNonBlankAttribute(prim, "operator");
    final String op = opRaw == null ? "over" : opRaw.toLowerCase(Locale.ROOT);
    if ("arithmetic".equals(op)) {
      final float k1 = (float) parseSingleDouble(SvgDom.getAttribute(prim, "k1"), 0.0);
      final float k2 = (float) parseSingleDouble(SvgDom.getAttribute(prim, "k2"), 0.0);
      final float k3 = (float) parseSingleDouble(SvgDom.getAttribute(prim, "k3"), 0.0);
      final float k4 = (float) parseSingleDouble(SvgDom.getAttribute(prim, "k4"), 0.0);
      return applyArithmeticOrLighter(src1, src2, subClipPx, true, k1, k2, k3, k4);
    }
    if ("lighter".equals(op)) {
      return applyArithmeticOrLighter(src1, src2, subClipPx, false, 0f, 1f, 1f, 0f);
    }

    final AlphaComposite composite = switch (op) {
      case "in" -> AlphaComposite.SrcIn;
      case "out" -> AlphaComposite.SrcOut;
      case "atop" -> AlphaComposite.SrcAtop;
      case "xor" -> AlphaComposite.Xor;
      default -> AlphaComposite.SrcOver;
    };

    final Graphics2D g = out.createGraphics();
    try {
      g.setClip(subClipPx);
      g.setComposite(AlphaComposite.Src);
      g.drawImage(src2, 0, 0, null);
      g.setComposite(composite);
      g.drawImage(src1, 0, 0, null);
    } finally {
      g.dispose();
    }
    return out;
  }

  private static BufferedImage applyArithmeticOrLighter(
      final BufferedImage src1,
      final BufferedImage src2,
      final Rectangle subClipPx,
      final boolean arithmetic,
      final float k1,
      final float k2,
      final float k3,
      final float k4) {
    final int w = src1.getWidth();
    final int h = src1.getHeight();
    final BufferedImage out = emptyBuffer(w, h);
    final int cw = subClipPx.width;
    final int ch = subClipPx.height;
    final int[] p1 = src1.getRGB(subClipPx.x, subClipPx.y, cw, ch, null, 0, cw);
    final int[] p2 = src2.getRGB(subClipPx.x, subClipPx.y, cw, ch, null, 0, cw);
    final int[] dst = new int[p1.length];

    for (int i = 0; i < p1.length; i++) {
      final int c1 = p1[i];
      final int c2 = p2[i];
      final float a1 = ((c1 >>> 24) & 0xFF) / 255.0f;
      final float r1 = (((c1 >>> 16) & 0xFF) / 255.0f) * a1;
      final float g1 = (((c1 >>> 8) & 0xFF) / 255.0f) * a1;
      final float b1 = ((c1 & 0xFF) / 255.0f) * a1;

      final float a2 = ((c2 >>> 24) & 0xFF) / 255.0f;
      final float r2 = (((c2 >>> 16) & 0xFF) / 255.0f) * a2;
      final float g2 = (((c2 >>> 8) & 0xFF) / 255.0f) * a2;
      final float b2 = ((c2 & 0xFF) / 255.0f) * a2;

      final float ra;
      final float rr;
      final float rg;
      final float rb;
      if (arithmetic) {
        ra = clampF(k1 * a1 * a2 + k2 * a1 + k3 * a2 + k4);
        rr = clampF(k1 * r1 * r2 + k2 * r1 + k3 * r2 + k4);
        rg = clampF(k1 * g1 * g2 + k2 * g1 + k3 * g2 + k4);
        rb = clampF(k1 * b1 * b2 + k2 * b1 + k3 * b2 + k4);
      } else {
        ra = clampF(a1 + a2);
        rr = clampF(r1 + r2);
        rg = clampF(g1 + g2);
        rb = clampF(b1 + b2);
      }

      if (ra <= 0.0f) {
        dst[i] = 0;
      } else {
        final float invA = 1.0f / ra;
        dst[i] = (Math.round(ra * 255.0f) << 24)
            | (Math.round(clampF(rr * invA) * 255.0f) << 16)
            | (Math.round(clampF(rg * invA) * 255.0f) << 8)
            | Math.round(clampF(rb * invA) * 255.0f);
      }
    }
    out.setRGB(subClipPx.x, subClipPx.y, cw, ch, dst, 0, cw);
    return out;
  }

  private static BufferedImage applyMerge(
      final Element mergeEl,
      final BufferedImage sourceGraphic,
      final @Nullable BufferedImage sourceAlpha,
      final Map<String, BufferedImage> namedResults,
      final BufferedImage lastResult,
      final Rectangle subClipPx) {
    final BufferedImage out = emptyBuffer(sourceGraphic.getWidth(), sourceGraphic.getHeight());
    if (subClipPx.isEmpty()) {
      return out;
    }
    final Graphics2D g = out.createGraphics();
    try {
      g.setClip(subClipPx);
      g.setComposite(AlphaComposite.SrcOver);
      for (Node child = mergeEl.getFirstChild(); child != null; child = child.getNextSibling()) {
        if (child instanceof Element nodeEl && "femergenode".equals(SvgDom.localTagName(nodeEl))) {
          final BufferedImage layer = resolveInput(
              SvgDom.getNonBlankAttribute(nodeEl, "in"), sourceGraphic, sourceAlpha, namedResults, lastResult);
          g.drawImage(layer, 0, 0, null);
        }
      }
    } finally {
      g.dispose();
    }
    return out;
  }

  private static BufferedImage applyDropShadow(
      final Element prim,
      final SvgStyle primStyle,
      final SvgHostContext host,
      final BufferedImage src,
      final boolean primitiveUnitsObb,
      final @Nullable Rectangle2D targetBbox,
      final AffineTransform localTx,
      final double primScaleX,
      final double primScaleY,
      final Rectangle subClipPx) {
    final int w = src.getWidth();
    final int h = src.getHeight();
    final BufferedImage out = emptyBuffer(w, h);
    if (subClipPx.isEmpty()) {
      return out;
    }

    double dx = parseSingleDouble(SvgDom.getAttribute(prim, "dx"), 2.0);
    double dy = parseSingleDouble(SvgDom.getAttribute(prim, "dy"), 2.0);
    if (primitiveUnitsObb && targetBbox != null) {
      dx *= targetBbox.getWidth();
      dy *= targetBbox.getHeight();
    }
    final double offX = localTx.getScaleX() * dx + localTx.getShearX() * dy;
    final double offY = localTx.getShearY() * dx + localTx.getScaleY() * dy;

    final double[] stdDev = parsePair(SvgDom.getAttribute(prim, "stdDeviation"), 2.0, 2.0);
    final double sigmaX = clamp(Math.max(0.0, stdDev[0]) * primScaleX, 0.0, MAX_SIGMA_PX);
    final double sigmaY = clamp(Math.max(0.0, stdDev[1]) * primScaleY, 0.0, MAX_SIGMA_PX);

    final Color floodColor = resolveFloodColor(prim, primStyle, host);
    final double floodOpacity = resolveFloodOpacity(prim, host);
    final int floodRgb = (floodColor.getRed() << 16) | (floodColor.getGreen() << 8) | floodColor.getBlue();
    final double alphaScale = (floodColor.getAlpha() / 255.0) * floodOpacity;

    final int[] pixels = src.getRGB(0, 0, w, h, null, 0, w);
    for (int i = 0; i < pixels.length; i++) {
      final int a = (pixels[i] >>> 24) & 0xFF;
      final int outA = Math.min(255, Math.max(0, (int) Math.round(a * alphaScale)));
      pixels[i] = outA == 0 ? 0 : (outA << 24) | floodRgb;
    }
    final BufferedImage tinted = emptyBuffer(w, h);
    tinted.setRGB(0, 0, w, h, pixels, 0, w);
    final BufferedImage blurredShadow = gaussianBlur(tinted, sigmaX, sigmaY, false);

    final Graphics2D g = out.createGraphics();
    try {
      g.setClip(subClipPx);
      g.setComposite(AlphaComposite.SrcOver);
      g.drawImage(blurredShadow, (int) Math.round(offX), (int) Math.round(offY), null);
      g.drawImage(src, 0, 0, null);
    } finally {
      g.dispose();
    }
    return out;
  }

  private static Rectangle resolveSubregionClip(
      final Element prim,
      final SvgStyle primStyle,
      final boolean primitiveUnitsObb,
      final @Nullable Rectangle2D targetBbox,
      final Rectangle2D filterRegionUser,
      final AffineTransform localTx,
      final Rectangle filterClipPx) {
    final String xAttr = SvgDom.getNonBlankAttribute(prim, "x");
    final String yAttr = SvgDom.getNonBlankAttribute(prim, "y");
    final String wAttr = SvgDom.getNonBlankAttribute(prim, "width");
    final String hAttr = SvgDom.getNonBlankAttribute(prim, "height");
    if (xAttr == null && yAttr == null && wAttr == null && hAttr == null) {
      return filterClipPx;
    }

    final double refW = primitiveUnitsObb ? 1.0 : filterRegionUser.getWidth();
    final double refH = primitiveUnitsObb ? 1.0 : filterRegionUser.getHeight();
    final double fs = primStyle.fontSize();
    final double rfs = primStyle.rootFontSize();

    final double x = xAttr != null
        ? (primitiveUnitsObb && targetBbox != null
            ? targetBbox.getX() + SvgLengthParser.parseAndResolve(xAttr, refW, fs, rfs, 0.0) * targetBbox.getWidth()
            : SvgLengthParser.parseAndResolve(xAttr, refW, fs, rfs, filterRegionUser.getX()))
        : filterRegionUser.getX();
    final double y = yAttr != null
        ? (primitiveUnitsObb && targetBbox != null
            ? targetBbox.getY() + SvgLengthParser.parseAndResolve(yAttr, refH, fs, rfs, 0.0) * targetBbox.getHeight()
            : SvgLengthParser.parseAndResolve(yAttr, refH, fs, rfs, filterRegionUser.getY()))
        : filterRegionUser.getY();
    final double w = wAttr != null
        ? (primitiveUnitsObb && targetBbox != null
            ? SvgLengthParser.parseAndResolve(wAttr, refW, fs, rfs, 0.0) * targetBbox.getWidth()
            : SvgLengthParser.parseAndResolve(wAttr, refW, fs, rfs, filterRegionUser.getWidth()))
        : filterRegionUser.getWidth();
    final double h = hAttr != null
        ? (primitiveUnitsObb && targetBbox != null
            ? SvgLengthParser.parseAndResolve(hAttr, refH, fs, rfs, 0.0) * targetBbox.getHeight()
            : SvgLengthParser.parseAndResolve(hAttr, refH, fs, rfs, filterRegionUser.getHeight()))
        : filterRegionUser.getHeight();
    if (!Double.isFinite(w) || !Double.isFinite(h) || w <= 0.0 || h <= 0.0) {
      return new Rectangle();
    }
    return transformAndIntersect(new Rectangle2D.Double(x, y, w, h), localTx, filterClipPx);
  }

  private static Color resolveFloodColor(
      final Element prim,
      final SvgStyle primStyle,
      final SvgHostContext host) {
    final String raw = getProperty(prim, host, "flood-color");
    if (raw == null) {
      return Color.BLACK;
    }
    final String lower = raw.toLowerCase(Locale.ROOT);
    if ("currentcolor".equals(lower) || "inherit".equals(lower)) {
      return primStyle.color();
    }
    final Color parsed = SvgColorParser.parseColor(raw);
    return parsed != null ? parsed : Color.BLACK;
  }

  private static double resolveFloodOpacity(final Element prim, final SvgHostContext host) {
    final String raw = getProperty(prim, host, "flood-opacity");
    if (raw == null) {
      return 1.0;
    }
    return SvgLengthParser.parseOpacity(raw, 1.0);
  }

  private static @Nullable String getProperty(
      final Element element,
      final SvgHostContext host,
      final String propName) {
    final String cssVal = host.getDeclaredCssProperty(element, propName);
    if (cssVal != null && !cssVal.isBlank()) {
      return cssVal.trim();
    }
    final Map<String, String> inline = SvgInlineStyleParser.parse(SvgDom.getAttribute(element, "style"));
    final String inlineVal = inline.get(propName);
    if (inlineVal != null && !inlineVal.isBlank()) {
      return inlineVal.trim();
    }
    return SvgDom.getNonBlankAttribute(element, propName);
  }

  private static Rectangle transformAndIntersect(
      final Rectangle2D userRect,
      final AffineTransform localTx,
      final Rectangle bounds) {
    final Rectangle2D dev = localTx.createTransformedShape(userRect).getBounds2D();
    final int x1 = Math.max(bounds.x, (int) Math.floor(dev.getMinX()));
    final int y1 = Math.max(bounds.y, (int) Math.floor(dev.getMinY()));
    final int x2 = Math.min(bounds.x + bounds.width, (int) Math.ceil(dev.getMaxX()));
    final int y2 = Math.min(bounds.y + bounds.height, (int) Math.ceil(dev.getMaxY()));
    if (x2 <= x1 || y2 <= y1) {
      return new Rectangle();
    }
    return new Rectangle(x1, y1, x2 - x1, y2 - y1);
  }

  private static BufferedImage clipToRect(final BufferedImage src, final Rectangle clip) {
    final int w = src.getWidth();
    final int h = src.getHeight();
    if (clip.x <= 0 && clip.y <= 0 && clip.x + clip.width >= w && clip.y + clip.height >= h) {
      return src;
    }
    final BufferedImage out = emptyBuffer(w, h);
    if (!clip.isEmpty()) {
      final Graphics2D g = out.createGraphics();
      try {
        g.setClip(clip);
        g.drawImage(src, 0, 0, null);
      } finally {
        g.dispose();
      }
    }
    return out;
  }

  private static BufferedImage copyBuffer(final BufferedImage src) {
    final BufferedImage copy = emptyBuffer(src.getWidth(), src.getHeight());
    final Graphics2D g = copy.createGraphics();
    try {
      g.drawImage(src, 0, 0, null);
    } finally {
      g.dispose();
    }
    return copy;
  }

  private static BufferedImage emptyBuffer(final int w, final int h) {
    return new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
  }

  private static double[] parsePair(final @Nullable String raw, final double defaultX, final double defaultY) {
    final double[] nums = parseNumbers(raw);
    if (nums.length == 0) {
      return new double[] { defaultX, defaultY };
    }
    if (nums.length == 1) {
      return new double[] { nums[0], nums[0] };
    }
    return new double[] { nums[0], nums[1] };
  }

  private static double parseSingleDouble(final @Nullable String raw, final double defaultValue) {
    final double[] nums = parseNumbers(raw);
    return nums.length > 0 ? nums[0] : defaultValue;
  }

  private static double[] parseNumbers(final @Nullable String raw) {
    if (raw == null || raw.isBlank()) {
      return new double[0];
    }
    final String[] tokens = raw.trim().split("[\\s,]+");
    final List<Double> values = new ArrayList<>(tokens.length);
    for (final String token : tokens) {
      if (token.isEmpty()) {
        continue;
      }
      try {
        final double v = Double.parseDouble(token);
        if (Double.isFinite(v)) {
          values.add(v);
        }
      } catch (final NumberFormatException ignored) {
      }
    }
    final double[] result = new double[values.size()];
    for (int i = 0; i < values.size(); i++) {
      result[i] = values.get(i);
    }
    return result;
  }

  private static double clamp(final double v, final double min, final double max) {
    return v < min ? min : (v > max ? max : v);
  }

  private static float clampF(final float v) {
    return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
  }
}
