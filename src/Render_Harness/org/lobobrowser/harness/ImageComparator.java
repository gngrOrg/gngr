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

    final int threshold = config.channelThreshold;
    int diffPixels = 0;
    int minX = Integer.MAX_VALUE;
    int minY = Integer.MAX_VALUE;
    int maxX = -1;
    int maxY = -1;

    for (int y = 0; y < h1; y++) {
      for (int x = 0; x < w1; x++) {
        final int p1 = actual.getRGB(x, y);
        final int p2 = ref.getRGB(x, y);
        if (p1 != p2 && pixelsDiffer(p1, p2, threshold)) {
          diffPixels++;
          if (x < minX) {
            minX = x;
          }
          if (x > maxX) {
            maxX = x;
          }
          if (y < minY) {
            minY = y;
          }
          if (y > maxY) {
            maxY = y;
          }
        }
      }
    }

    final int total = w1 * h1;
    final double ratio = total == 0 ? 0.0 : ((double) diffPixels) / total;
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

    final BufferedImage diff = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < outH; y++) {
      for (int x = 0; x < outW; x++) {
        final boolean inActual = x < w1 && y < h1;
        final boolean inRef = x < w2 && y < h2;
        if (!inActual || !inRef) {
          diff.setRGB(x, y, 0xFFFF0000);
          continue;
        }
        final int p1 = actual.getRGB(x, y);
        final int p2 = ref.getRGB(x, y);
        if (p1 != p2 && pixelsDiffer(p1, p2, threshold)) {
          diff.setRGB(x, y, 0xFFFF0000);
        } else {
          final int r = (((p1 >>> 16) & 0xFF) * 35 + 255 * 65) / 100;
          final int g = (((p1 >>> 8) & 0xFF) * 35 + 255 * 65) / 100;
          final int b = ((p1 & 0xFF) * 35 + 255 * 65) / 100;
          diff.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
        }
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
}
