/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 The Lobo Project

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
package org.lobobrowser.html.renderer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure, Swing-free CSS Flexbox single-line layout solver implementing
 * CSS Flexbox Level 1 §9 sizing and alignment math.
 */
final class FlexLayoutSolver {

  private static final double EPSILON = 1e-9;

  enum JustifyContent {
    FLEX_START, FLEX_END, CENTER, SPACE_BETWEEN, SPACE_AROUND
  }

  enum AlignItems {
    STRETCH, FLEX_START, FLEX_END, CENTER, BASELINE
  }

  enum AlignSelf {
    AUTO, STRETCH, FLEX_START, FLEX_END, CENTER, BASELINE
  }

  static final class ContainerSpec {
    final boolean isRow;
    final Integer definiteInnerMainSize;
    final Integer definiteInnerCrossSize;
    final Integer minInnerMainSize;
    final Integer maxInnerMainSize;
    final Integer minInnerCrossSize;
    final Integer maxInnerCrossSize;
    final JustifyContent justifyContent;
    final AlignItems alignItems;

    ContainerSpec(final boolean isRow,
        final Integer definiteInnerMainSize,
        final Integer definiteInnerCrossSize,
        final Integer minInnerMainSize,
        final Integer maxInnerMainSize,
        final Integer minInnerCrossSize,
        final Integer maxInnerCrossSize,
        final JustifyContent justifyContent,
        final AlignItems alignItems) {
      this.isRow = isRow;
      this.definiteInnerMainSize = definiteInnerMainSize;
      this.definiteInnerCrossSize = definiteInnerCrossSize;
      this.minInnerMainSize = minInnerMainSize;
      this.maxInnerMainSize = maxInnerMainSize;
      this.minInnerCrossSize = minInnerCrossSize;
      this.maxInnerCrossSize = maxInnerCrossSize;
      this.justifyContent = justifyContent == null ? JustifyContent.FLEX_START : justifyContent;
      this.alignItems = alignItems == null ? AlignItems.STRETCH : alignItems;
    }
  }

  static final class ItemSpec {
    final double flexGrow;
    final double flexShrink;
    final int flexBaseSize;
    final Integer minMainSize;
    final Integer maxMainSize;
    final Integer definiteCrossSize;
    final int measuredCrossSize;
    final Integer minCrossSize;
    final Integer maxCrossSize;
    final int mainBorderPadding;
    final int crossBorderPadding;
    final int marginMainStart;
    final int marginMainEnd;
    final int marginCrossStart;
    final int marginCrossEnd;
    final AlignSelf alignSelf;

    ItemSpec(final double flexGrow,
        final double flexShrink,
        final int flexBaseSize,
        final Integer minMainSize,
        final Integer maxMainSize,
        final Integer definiteCrossSize,
        final int measuredCrossSize,
        final Integer minCrossSize,
        final Integer maxCrossSize,
        final int mainBorderPadding,
        final int crossBorderPadding,
        final int marginMainStart,
        final int marginMainEnd,
        final int marginCrossStart,
        final int marginCrossEnd,
        final AlignSelf alignSelf) {
      this.flexGrow = Math.max(0.0, flexGrow);
      this.flexShrink = Math.max(0.0, flexShrink);
      this.flexBaseSize = Math.max(0, flexBaseSize);
      this.minMainSize = minMainSize;
      this.maxMainSize = maxMainSize;
      this.definiteCrossSize = definiteCrossSize;
      this.measuredCrossSize = Math.max(0, measuredCrossSize);
      this.minCrossSize = minCrossSize;
      this.maxCrossSize = maxCrossSize;
      this.mainBorderPadding = Math.max(0, mainBorderPadding);
      this.crossBorderPadding = Math.max(0, crossBorderPadding);
      this.marginMainStart = marginMainStart;
      this.marginMainEnd = marginMainEnd;
      this.marginCrossStart = marginCrossStart;
      this.marginCrossEnd = marginCrossEnd;
      this.alignSelf = alignSelf == null ? AlignSelf.AUTO : alignSelf;
    }

    int outerExtraMain() {
      return this.mainBorderPadding + this.marginMainStart + this.marginMainEnd;
    }

    int outerExtraCross() {
      return this.crossBorderPadding + this.marginCrossStart + this.marginCrossEnd;
    }
  }

  static final class MainAxisResult {
    final int containerInnerMainSize;
    final int[] contentMainSizes;

    MainAxisResult(final int containerInnerMainSize, final int[] contentMainSizes) {
      this.containerInnerMainSize = containerInnerMainSize;
      this.contentMainSizes = contentMainSizes;
    }
  }

  static final class ItemPlacement {
    final int x;
    final int y;
    final int contentWidth;
    final int contentHeight;
    final int outerWidth;
    final int outerHeight;

    ItemPlacement(final int x, final int y, final int contentWidth, final int contentHeight,
        final int outerWidth, final int outerHeight) {
      this.x = x;
      this.y = y;
      this.contentWidth = contentWidth;
      this.contentHeight = contentHeight;
      this.outerWidth = outerWidth;
      this.outerHeight = outerHeight;
    }
  }

  static final class LayoutResult {
    final int containerInnerWidth;
    final int containerInnerHeight;
    final List<ItemPlacement> items;

    LayoutResult(final int containerInnerWidth, final int containerInnerHeight, final List<ItemPlacement> items) {
      this.containerInnerWidth = containerInnerWidth;
      this.containerInnerHeight = containerInnerHeight;
      this.items = Collections.unmodifiableList(items);
    }
  }

  private FlexLayoutSolver() {
  }

  static LayoutResult solve(final ContainerSpec container, final List<ItemSpec> items) {
    final MainAxisResult mainResult = resolveMainSizes(container, items);
    final int[] measuredCross = new int[items.size()];
    for (int i = 0; i < items.size(); i++) {
      measuredCross[i] = items.get(i).measuredCrossSize;
    }
    return resolveCrossAndPositions(container, items, mainResult, measuredCross);
  }

  static MainAxisResult resolveMainSizes(final ContainerSpec container, final List<ItemSpec> items) {
    final int n = items.size();
    if (n == 0) {
      final int emptyMain = clampContainerSize(
          container.definiteInnerMainSize != null ? container.definiteInnerMainSize.intValue() : 0,
          container.minInnerMainSize, container.maxInnerMainSize);
      return new MainAxisResult(emptyMain, new int[0]);
    }

    final int[] minMain = new int[n];
    final int[] maxMain = new int[n];
    final int[] hypotheticalMain = new int[n];
    final int[] outerExtraMain = new int[n];
    int sumHypotheticalOuter = 0;

    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      minMain[i] = item.minMainSize == null ? 0 : Math.max(0, item.minMainSize.intValue());
      maxMain[i] = item.maxMainSize == null ? Integer.MAX_VALUE : Math.max(minMain[i], item.maxMainSize.intValue());
      hypotheticalMain[i] = clampInt(item.flexBaseSize, minMain[i], maxMain[i]);
      outerExtraMain[i] = item.outerExtraMain();
      sumHypotheticalOuter += hypotheticalMain[i] + outerExtraMain[i];
    }

    final int rawContainerMain = container.definiteInnerMainSize != null
        ? container.definiteInnerMainSize.intValue()
        : sumHypotheticalOuter;
    final int containerMain = clampContainerSize(rawContainerMain, container.minInnerMainSize, container.maxInnerMainSize);

    final boolean growing = sumHypotheticalOuter < containerMain;
    final boolean[] frozen = new boolean[n];
    final double[] target = new double[n];
    int unfrozenCount = 0;

    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      final double factor = growing ? item.flexGrow : item.flexShrink;
      final boolean baseViolation = growing
          ? item.flexBaseSize > hypotheticalMain[i]
          : item.flexBaseSize < hypotheticalMain[i];
      if (factor <= 0.0 || baseViolation) {
        frozen[i] = true;
        target[i] = hypotheticalMain[i];
      } else {
        target[i] = item.flexBaseSize;
        unfrozenCount++;
      }
    }

    double initialUsed = 0.0;
    for (int i = 0; i < n; i++) {
      final double mainVal = frozen[i] ? target[i] : items.get(i).flexBaseSize;
      initialUsed += mainVal + outerExtraMain[i];
    }
    final double initialFreeSpace = containerMain - initialUsed;

    final double[] clamped = new double[n];
    while (unfrozenCount > 0) {
      double usedSpace = 0.0;
      double sumFlexFactors = 0.0;
      for (int i = 0; i < n; i++) {
        if (frozen[i]) {
          usedSpace += target[i] + outerExtraMain[i];
        } else {
          final ItemSpec item = items.get(i);
          usedSpace += item.flexBaseSize + outerExtraMain[i];
          sumFlexFactors += growing ? item.flexGrow : item.flexShrink;
        }
      }

      double remainingFreeSpace = containerMain - usedSpace;
      if (sumFlexFactors < 1.0) {
        final double scaled = initialFreeSpace * sumFlexFactors;
        if (Math.abs(scaled) < Math.abs(remainingFreeSpace)) {
          remainingFreeSpace = scaled;
        }
      }

      if (Math.abs(remainingFreeSpace) > EPSILON && sumFlexFactors > 0.0) {
        if (growing) {
          for (int i = 0; i < n; i++) {
            if (!frozen[i]) {
              final ItemSpec item = items.get(i);
              target[i] = item.flexBaseSize + remainingFreeSpace * (item.flexGrow / sumFlexFactors);
            }
          }
        } else {
          double sumScaledShrink = 0.0;
          for (int i = 0; i < n; i++) {
            if (!frozen[i]) {
              final ItemSpec item = items.get(i);
              sumScaledShrink += item.flexShrink * item.flexBaseSize;
            }
          }
          if (sumScaledShrink > 0.0) {
            for (int i = 0; i < n; i++) {
              if (!frozen[i]) {
                final ItemSpec item = items.get(i);
                final double scaledShrink = item.flexShrink * item.flexBaseSize;
                target[i] = item.flexBaseSize + remainingFreeSpace * (scaledShrink / sumScaledShrink);
              }
            }
          } else {
            for (int i = 0; i < n; i++) {
              if (!frozen[i]) {
                target[i] = items.get(i).flexBaseSize;
              }
            }
          }
        }
      } else {
        for (int i = 0; i < n; i++) {
          if (!frozen[i]) {
            target[i] = items.get(i).flexBaseSize;
          }
        }
      }

      double totalViolation = 0.0;
      for (int i = 0; i < n; i++) {
        if (!frozen[i]) {
          clamped[i] = clampDouble(target[i], minMain[i], maxMain[i]);
          totalViolation += clamped[i] - target[i];
        }
      }

      int newlyFrozen = 0;
      if (Math.abs(totalViolation) < EPSILON) {
        for (int i = 0; i < n; i++) {
          if (!frozen[i]) {
            target[i] = clamped[i];
            frozen[i] = true;
            newlyFrozen++;
          }
        }
        break;
      } else if (totalViolation > 0.0) {
        for (int i = 0; i < n; i++) {
          if (!frozen[i] && (clamped[i] - target[i]) > EPSILON) {
            target[i] = clamped[i];
            frozen[i] = true;
            newlyFrozen++;
          }
        }
      } else {
        for (int i = 0; i < n; i++) {
          if (!frozen[i] && (clamped[i] - target[i]) < -EPSILON) {
            target[i] = clamped[i];
            frozen[i] = true;
            newlyFrozen++;
          }
        }
      }

      if (newlyFrozen == 0) {
        for (int i = 0; i < n; i++) {
          if (!frozen[i]) {
            target[i] = clamped[i];
            frozen[i] = true;
          }
        }
        break;
      }
      unfrozenCount -= newlyFrozen;
    }

    final int[] resolved = roundWithLargestRemainder(target, minMain, maxMain);
    return new MainAxisResult(containerMain, resolved);
  }

  static LayoutResult resolveCrossAndPositions(final ContainerSpec container,
      final List<ItemSpec> items,
      final MainAxisResult mainResult,
      final int[] measuredContentCrossSizes) {
    final int n = items.size();
    final int containerMain = mainResult.containerInnerMainSize;
    final int[] resolvedMain = mainResult.contentMainSizes;

    if (n == 0) {
      final int emptyCross = clampContainerSize(
          container.definiteInnerCrossSize != null ? container.definiteInnerCrossSize.intValue() : 0,
          container.minInnerCrossSize, container.maxInnerCrossSize);
      return container.isRow
          ? new LayoutResult(containerMain, emptyCross, Collections.emptyList())
          : new LayoutResult(emptyCross, containerMain, Collections.emptyList());
    }

    final int[] minCross = new int[n];
    final int[] maxCross = new int[n];
    final int[] outerExtraMain = new int[n];
    final int[] outerExtraCross = new int[n];
    final int[] hypotheticalCross = new int[n];
    int maxOuterCross = 0;

    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      minCross[i] = item.minCrossSize == null ? 0 : Math.max(0, item.minCrossSize.intValue());
      maxCross[i] = item.maxCrossSize == null ? Integer.MAX_VALUE : Math.max(minCross[i], item.maxCrossSize.intValue());
      outerExtraMain[i] = item.outerExtraMain();
      outerExtraCross[i] = item.outerExtraCross();
      final int baseCross = item.definiteCrossSize != null
          ? Math.max(0, item.definiteCrossSize.intValue())
          : Math.max(0, measuredContentCrossSizes[i]);
      hypotheticalCross[i] = clampInt(baseCross, minCross[i], maxCross[i]);
      maxOuterCross = Math.max(maxOuterCross, hypotheticalCross[i] + outerExtraCross[i]);
    }

    final int rawContainerCross = container.definiteInnerCrossSize != null
        ? container.definiteInnerCrossSize.intValue()
        : maxOuterCross;
    final int lineCross = clampContainerSize(rawContainerCross, container.minInnerCrossSize, container.maxInnerCrossSize);

    final int[] finalCross = new int[n];
    final AlignSelf[] effectiveAlign = new AlignSelf[n];
    int totalOuterMain = 0;
    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      effectiveAlign[i] = resolveEffectiveAlign(item.alignSelf, container.alignItems);
      if (effectiveAlign[i] == AlignSelf.STRETCH && item.definiteCrossSize == null) {
        finalCross[i] = clampInt(Math.max(0, lineCross - outerExtraCross[i]), minCross[i], maxCross[i]);
      } else {
        finalCross[i] = hypotheticalCross[i];
      }
      totalOuterMain += resolvedMain[i] + outerExtraMain[i];
    }

    final int remainingMain = containerMain - totalOuterMain;
    final List<ItemPlacement> placements = new ArrayList<>(n);
    int runningMain = 0;

    for (int i = 0; i < n; i++) {
      final int outerMain = resolvedMain[i] + outerExtraMain[i];
      final int outerCross = finalCross[i] + outerExtraCross[i];

      final int mainOffset = computeJustifyOffset(container.justifyContent, i, n, remainingMain);
      final int mainPos = runningMain + mainOffset;
      runningMain += outerMain;

      final int crossFree = lineCross - outerCross;
      final int crossPos;
      switch (effectiveAlign[i]) {
      case FLEX_END:
        crossPos = crossFree;
        break;
      case CENTER:
        crossPos = crossFree / 2;
        break;
      case FLEX_START:
      case STRETCH:
      case BASELINE:
      default:
        crossPos = 0;
        break;
      }

      if (container.isRow) {
        placements.add(new ItemPlacement(mainPos, crossPos, resolvedMain[i], finalCross[i], outerMain, outerCross));
      } else {
        placements.add(new ItemPlacement(crossPos, mainPos, finalCross[i], resolvedMain[i], outerCross, outerMain));
      }
    }

    return container.isRow
        ? new LayoutResult(containerMain, lineCross, placements)
        : new LayoutResult(lineCross, containerMain, placements);
  }

  private static int computeJustifyOffset(final JustifyContent justify, final int index, final int count,
      final int remainingMain) {
    switch (justify) {
    case FLEX_END:
      return remainingMain;
    case CENTER:
      return remainingMain / 2;
    case SPACE_BETWEEN:
      if (count <= 1 || remainingMain <= 0) {
        return 0;
      }
      return (int) Math.round(remainingMain * ((double) index / (count - 1)));
    case SPACE_AROUND:
      if (remainingMain <= 0) {
        return remainingMain / 2;
      }
      return (int) Math.round(remainingMain * ((2.0 * index + 1.0) / (2.0 * count)));
    case FLEX_START:
    default:
      return 0;
    }
  }

  private static AlignSelf resolveEffectiveAlign(final AlignSelf itemAlign, final AlignItems containerAlign) {
    if (itemAlign != AlignSelf.AUTO) {
      return itemAlign;
    }
    switch (containerAlign) {
    case FLEX_START:
      return AlignSelf.FLEX_START;
    case FLEX_END:
      return AlignSelf.FLEX_END;
    case CENTER:
      return AlignSelf.CENTER;
    case BASELINE:
      return AlignSelf.BASELINE;
    case STRETCH:
    default:
      return AlignSelf.STRETCH;
    }
  }

  private static int[] roundWithLargestRemainder(final double[] target, final int[] minMain, final int[] maxMain) {
    final int n = target.length;
    final int[] resolved = new int[n];
    double exactSum = 0.0;
    int floorSum = 0;
    for (int i = 0; i < n; i++) {
      exactSum += target[i];
      resolved[i] = clampInt((int) Math.floor(target[i] + EPSILON), minMain[i], maxMain[i]);
      floorSum += resolved[i];
    }

    int remainder = (int) Math.round(exactSum) - floorSum;
    while (remainder > 0) {
      int bestIdx = -1;
      double bestFrac = -1.0;
      for (int i = 0; i < n; i++) {
        if (resolved[i] < maxMain[i]) {
          final double frac = target[i] - resolved[i];
          if (frac > bestFrac + EPSILON) {
            bestFrac = frac;
            bestIdx = i;
          }
        }
      }
      if (bestIdx < 0) {
        break;
      }
      resolved[bestIdx]++;
      remainder--;
    }
    return resolved;
  }

  private static int clampContainerSize(final int size, final Integer minVal, final Integer maxVal) {
    final int min = minVal == null ? 0 : Math.max(0, minVal.intValue());
    final int max = maxVal == null ? Integer.MAX_VALUE : Math.max(min, maxVal.intValue());
    return clampInt(Math.max(0, size), min, max);
  }

  private static int clampInt(final int val, final int min, final int max) {
    int res = val;
    if (res > max) {
      res = max;
    }
    if (res < min) {
      res = min;
    }
    return res;
  }

  private static double clampDouble(final double val, final int min, final int max) {
    double res = val;
    if (max != Integer.MAX_VALUE && res > max) {
      res = max;
    }
    if (res < min) {
      res = min;
    }
    return res;
  }
}
