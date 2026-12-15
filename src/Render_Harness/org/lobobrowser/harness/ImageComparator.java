/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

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

package org.lobobrowser.harness;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferInt;
import java.awt.image.SampleModel;
import java.awt.image.SinglePixelPackedSampleModel;
import java.awt.image.WritableRaster;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * In-process pixel comparison and diff rendering for {@link BufferedImage} screenshots.
 * Defaults to Grinder's fuzzy thresholds for CI parity while supporting exact ARGB mode.
 */
public final class ImageComparator {

  private ImageComparator() {
  }

  public enum RefRelation {
    MATCH,
    MISMATCH
  }

  public static final class ComparisonConfig {
    public static final ComparisonConfig GRINDER_FUZZY_DEFAULT =
        new ComparisonConfig("grinder-fuzzy", 10, 25, 1.0);
    public static final ComparisonConfig EXACT =
        new ComparisonConfig("exact", 1, 1, 1.0);

    public final String mode;
    public final int channelThreshold;
    public final int failureThreshold;
    public final double failureScale;

    public ComparisonConfig(
        final String mode,
        final int channelThreshold,
        final int failureThreshold,
        final double failureScale) {
      if (channelThreshold < 1 || failureThreshold < 1 || failureScale <= 0.0) {
        throw new IllegalArgumentException(
            "Invalid comparison config: mode=" + mode
                + ", channelThreshold=" + channelThreshold
                + ", failureThreshold=" + failureThreshold
                + ", failureScale=" + failureScale);
      }
      this.mode = Objects.requireNonNull(mode, "mode");
      this.channelThreshold = channelThreshold;
      this.failureThreshold = failureThreshold;
      this.failureScale = failureScale;
    }

    public ComparisonConfig withFailureScale(final double scale) {
      return new ComparisonConfig(mode, channelThreshold, failureThreshold, scale);
    }

    public double effectiveFailureLimit() {
      return failureThreshold * failureScale;
    }

    @Override
    public String toString() {
      return mode + "(channel<" + channelThreshold + ", pixels<" + effectiveFailureLimit() + ")";
    }
  }

  public static final class ComparisonResult {
    public final boolean matched;
    public final boolean dimensionMismatch;
    public final int diffPixels;
    public final int totalPixels;
    public final double diffRatio;
    public final Rectangle diffBBox;

    public ComparisonResult(
        final boolean matched,
        final boolean dimensionMismatch,
        final int diffPixels,
        final int totalPixels,
        final double diffRatio,
        final Rectangle diffBBox) {
      this.matched = matched;
      this.dimensionMismatch = dimensionMismatch;
      this.diffPixels = diffPixels;
      this.totalPixels = totalPixels;
      this.diffRatio = diffRatio;
      this.diffBBox = diffBBox;
    }
  }

  public static final class RefOutcome {
    public final String refPath;
    public final RefRelation relation;
    public final BufferedImage refImage;
    public final ComparisonResult result;

    public RefOutcome(
        final String refPath,
        final RefRelation relation,
        final BufferedImage refImage,
        final ComparisonResult result) {
      this.refPath = Objects.requireNonNull(refPath, "refPath");
      this.relation = Objects.requireNonNull(relation, "relation");
      this.refImage = refImage;
      this.result = Objects.requireNonNull(result, "result");
    }
  }

  public static final class RefEvaluation {
    public final boolean passed;
    public final RefOutcome primaryOutcome;

    public RefEvaluation(final boolean passed, final RefOutcome primaryOutcome) {
      this.passed = passed;
      this.primaryOutcome = primaryOutcome;
    }
  }

  public static ComparisonResult compare(
      final BufferedImage actual,
      final BufferedImage ref,
      final ComparisonConfig config) {
    Objects.requireNonNull(actual, "actual");
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(config, "config");

    final int w1 = actual.getWidth();
    final int h1 = actual.getHeight();
    final int w2 = ref.getWidth();
    final int h2 = ref.getHeight();

    if (w1 != w2 || h1 != h2) {
      final int maxW = Math.max(w1, w2);
      final int maxH = Math.max(h1, h2);
      final int total = Math.max(w1 * h1, w2 * h2);
      return new ComparisonResult(
          false,
          true,
          total,
          total,
          1.0,
          new Rectangle(0, 0, maxW, maxH));
    }

    final int total = w1 * h1;
    if (total == 0 || actual == ref) {
      return new ComparisonResult(true, false, 0, total, 0.0, null);
    }

    final int[] aPixels = getArgbPixels(actual);
    final int[] rPixels = getArgbPixels(ref);
    final int firstMismatch = Arrays.mismatch(aPixels, 0, total, rPixels, 0, total);
    if (firstMismatch < 0) {
      return new ComparisonResult(true, false, 0, total, 0.0, null);
    }

    final int threshold = config.channelThreshold;
    int diffPixels = 0;
    int minX = Integer.MAX_VALUE;
    int minY = Integer.MAX_VALUE;
    int maxX = -1;
    int maxY = -1;

    int y = firstMismatch / w1;
    int xStart = firstMismatch - y * w1;
    for (; y < h1; y++, xStart = 0) {
      final int rowOffset = y * w1;
      boolean rowHasDiff = false;
      for (int x = xStart; x < w1; x++) {
        final int idx = rowOffset + x;
        final int p1 = aPixels[idx];
        final int p2 = rPixels[idx];
        if (p1 != p2 && (threshold == 1 || pixelsDiffer(p1, p2, threshold))) {
          diffPixels++;
          rowHasDiff = true;
          if (x < minX) {
            minX = x;
          }
          if (x > maxX) {
            maxX = x;
          }
        }
      }
      if (rowHasDiff) {
        if (y < minY) {
          minY = y;
        }
        maxY = y;
      }
    }

    final double ratio = ((double) diffPixels) / total;
    final boolean matched = diffPixels < config.effectiveFailureLimit();
    final Rectangle bbox = diffPixels == 0
        ? null
        : new Rectangle(minX, minY, (maxX - minX) + 1, (maxY - minY) + 1);
    return new ComparisonResult(matched, false, diffPixels, total, ratio, bbox);
  }

  public static BufferedImage renderDiffImage(
      final BufferedImage actual,
      final BufferedImage ref,
      final ComparisonConfig config) {
    Objects.requireNonNull(actual, "actual");
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(config, "config");

    final int w1 = actual.getWidth();
    final int h1 = actual.getHeight();
    final int w2 = ref.getWidth();
    final int h2 = ref.getHeight();
    final int outW = Math.max(1, Math.max(w1, w2));
    final int outH = Math.max(1, Math.max(h1, h2));
    final int threshold = config.channelThreshold;

    final int[] aPixels = (w1 > 0 && h1 > 0) ? getArgbPixels(actual) : new int[0];
    final int[] rPixels = (w2 > 0 && h2 > 0) ? getArgbPixels(ref) : new int[0];

    final BufferedImage diff = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
    final int[] outPixels = ((DataBufferInt) diff.getRaster().getDataBuffer()).getData();
    final int commonW = Math.min(w1, w2);
    final int commonH = Math.min(h1, h2);

    for (int y = 0; y < outH; y++) {
      final int outRow = y * outW;
      if (y >= commonH) {
        Arrays.fill(outPixels, outRow, outRow + outW, 0xFFFF0000);
        continue;
      }
      final int aRow = y * w1;
      final int rRow = y * w2;
      for (int x = 0; x < commonW; x++) {
        final int p1 = aPixels[aRow + x];
        final int p2 = rPixels[rRow + x];
        if (p1 != p2 && (threshold == 1 || pixelsDiffer(p1, p2, threshold))) {
          outPixels[outRow + x] = 0xFFFF0000;
        } else {
          final int r = (((p1 >>> 16) & 0xFF) * 35 + 255 * 65) / 100;
          final int g = (((p1 >>> 8) & 0xFF) * 35 + 255 * 65) / 100;
          final int b = ((p1 & 0xFF) * 35 + 255 * 65) / 100;
          outPixels[outRow + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
      }
      if (commonW < outW) {
        Arrays.fill(outPixels, outRow + commonW, outRow + outW, 0xFFFF0000);
      }
    }
    return diff;
  }

  public static RefEvaluation evaluateRefs(final List<RefOutcome> outcomes) {
    if (outcomes == null || outcomes.isEmpty()) {
      throw new IllegalArgumentException("At least one reference outcome is required");
    }

    boolean hasMatchSpec = false;
    RefOutcome firstMatchPass = null;
    RefOutcome bestMatchFail = null;
    RefOutcome firstMismatchFail = null;
    RefOutcome firstMismatchPass = null;

    for (final RefOutcome outcome : outcomes) {
      if (outcome.relation == RefRelation.MATCH) {
        hasMatchSpec = true;
        if (outcome.result.matched) {
          if (firstMatchPass == null) {
            firstMatchPass = outcome;
          }
        } else if (bestMatchFail == null || outcome.result.diffPixels < bestMatchFail.result.diffPixels) {
          bestMatchFail = outcome;
        }
      } else {
        if (outcome.result.matched) {
          if (firstMismatchFail == null) {
            firstMismatchFail = outcome;
          }
        } else if (firstMismatchPass == null) {
          firstMismatchPass = outcome;
        }
      }
    }

    final boolean mismatchOk = firstMismatchFail == null;
    final boolean matchOk = !hasMatchSpec || firstMatchPass != null;
    final boolean passed = mismatchOk && matchOk;

    final RefOutcome primary;
    if (!mismatchOk) {
      primary = firstMismatchFail;
    } else if (passed) {
      primary = firstMatchPass != null ? firstMatchPass : firstMismatchPass;
    } else {
      primary = bestMatchFail != null ? bestMatchFail : outcomes.get(0);
    }
    return new RefEvaluation(passed, primary);
  }

  private static boolean pixelsDiffer(final int p1, final int p2, final int threshold) {
    final int da = Math.abs(((p1 >>> 24) & 0xFF) - ((p2 >>> 24) & 0xFF));
    if (da >= threshold) {
      return true;
    }
    final int dr = Math.abs(((p1 >>> 16) & 0xFF) - ((p2 >>> 16) & 0xFF));
    if (dr >= threshold) {
      return true;
    }
    final int dg = Math.abs(((p1 >>> 8) & 0xFF) - ((p2 >>> 8) & 0xFF));
    if (dg >= threshold) {
      return true;
    }
    final int db = Math.abs((p1 & 0xFF) - (p2 & 0xFF));
    return db >= threshold;
  }

  private static int[] getArgbPixels(final BufferedImage img) {
    final int[] direct = getDirectArgbPixels(img);
    if (direct != null) {
      return direct;
    }
    final int w = img.getWidth();
    final int h = img.getHeight();
    final int[] argb = new int[w * h];
    img.getRGB(0, 0, w, h, argb, 0, w);
    return argb;
  }

  private static int[] getDirectArgbPixels(final BufferedImage img) {
    if (img.getType() != BufferedImage.TYPE_INT_ARGB) {
      return null;
    }
    final WritableRaster raster = img.getRaster();
    if (raster.getParent() != null
        || raster.getMinX() != 0
        || raster.getMinY() != 0
        || raster.getSampleModelTranslateX() != 0
        || raster.getSampleModelTranslateY() != 0) {
      return null;
    }
    final SampleModel sm = raster.getSampleModel();
    if (!(sm instanceof SinglePixelPackedSampleModel)) {
      return null;
    }
    final int w = img.getWidth();
    final int h = img.getHeight();
    if (((SinglePixelPackedSampleModel) sm).getScanlineStride() != w) {
      return null;
    }
    final DataBuffer db = raster.getDataBuffer();
    if (!(db instanceof DataBufferInt) || db.getNumBanks() != 1 || db.getOffset() != 0) {
      return null;
    }
    final int[] data = ((DataBufferInt) db).getData();
    return data.length >= (long) w * h ? data : null;
  }
}
