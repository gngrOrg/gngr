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
 * Pure, Swing-free CSS Flexbox layout solver implementing
 * CSS Flexbox Level 1 §9 multi-line sizing, alignment, reversal, and auto margins.
 */
final class FlexLayoutSolver {

  private static final double EPSILON = 1e-9;

  enum JustifyContent {
    FLEX_START, FLEX_END, CENTER, SPACE_BETWEEN, SPACE_AROUND, SPACE_EVENLY, START, END
  }

  enum AlignItems {
    STRETCH, FLEX_START, FLEX_END, CENTER, BASELINE, START, END
  }

  enum AlignContent {
    STRETCH, FLEX_START, FLEX_END, CENTER, SPACE_BETWEEN, SPACE_AROUND, SPACE_EVENLY, START, END
  }

  enum AlignSelf {
    AUTO, STRETCH, FLEX_START, FLEX_END, CENTER, BASELINE, START, END
  }

  static final class ContainerSpec {
    final boolean isRow;
    final boolean mainReverse;
    final boolean wrap;
    final boolean crossReverse;
    final Integer definiteInnerMainSize;
    final Integer definiteInnerCrossSize;
    final Integer minInnerMainSize;
    final Integer maxInnerMainSize;
    final Integer minInnerCrossSize;
    final Integer maxInnerCrossSize;
    final JustifyContent justifyContent;
    final AlignItems alignItems;
    final AlignContent alignContent;
    final int mainGap;
    final int crossGap;

    ContainerSpec(final boolean isRow,
        final Integer definiteInnerMainSize,
        final Integer definiteInnerCrossSize,
        final Integer minInnerMainSize,
        final Integer maxInnerMainSize,
        final Integer minInnerCrossSize,
        final Integer maxInnerCrossSize,
        final JustifyContent justifyContent,
        final AlignItems alignItems) {
      this(isRow, false, false, false, definiteInnerMainSize, definiteInnerCrossSize,
          minInnerMainSize, maxInnerMainSize, minInnerCrossSize, maxInnerCrossSize,
          justifyContent, alignItems, AlignContent.STRETCH, 0, 0);
    }

    ContainerSpec(final boolean isRow,
        final boolean mainReverse,
        final boolean wrap,
        final boolean crossReverse,
        final Integer definiteInnerMainSize,
        final Integer definiteInnerCrossSize,
        final Integer minInnerMainSize,
        final Integer maxInnerMainSize,
        final Integer minInnerCrossSize,
        final Integer maxInnerCrossSize,
        final JustifyContent justifyContent,
        final AlignItems alignItems,
        final AlignContent alignContent) {
      this(isRow, mainReverse, wrap, crossReverse, definiteInnerMainSize, definiteInnerCrossSize,
          minInnerMainSize, maxInnerMainSize, minInnerCrossSize, maxInnerCrossSize,
          justifyContent, alignItems, alignContent, 0, 0);
    }

    ContainerSpec(final boolean isRow,
        final boolean mainReverse,
        final boolean wrap,
        final boolean crossReverse,
        final Integer definiteInnerMainSize,
        final Integer definiteInnerCrossSize,
        final Integer minInnerMainSize,
        final Integer maxInnerMainSize,
        final Integer minInnerCrossSize,
        final Integer maxInnerCrossSize,
        final JustifyContent justifyContent,
        final AlignItems alignItems,
        final AlignContent alignContent,
        final int mainGap,
        final int crossGap) {
      this.isRow = isRow;
      this.mainReverse = mainReverse;
      this.wrap = wrap;
      this.crossReverse = crossReverse;
      this.definiteInnerMainSize = definiteInnerMainSize;
      this.definiteInnerCrossSize = definiteInnerCrossSize;
      this.minInnerMainSize = minInnerMainSize;
      this.maxInnerMainSize = maxInnerMainSize;
      this.minInnerCrossSize = minInnerCrossSize;
      this.maxInnerCrossSize = maxInnerCrossSize;
      this.justifyContent = justifyContent == null ? JustifyContent.FLEX_START : justifyContent;
      this.alignItems = alignItems == null ? AlignItems.STRETCH : alignItems;
      this.alignContent = alignContent == null ? AlignContent.STRETCH : alignContent;
      this.mainGap = Math.max(0, mainGap);
      this.crossGap = Math.max(0, crossGap);
    }

    ContainerSpec withDefiniteInnerMainSize(final Integer newDefiniteInnerMainSize) {
      return new ContainerSpec(
          this.isRow, this.mainReverse, this.wrap, this.crossReverse,
          newDefiniteInnerMainSize, this.definiteInnerCrossSize,
          this.minInnerMainSize, this.maxInnerMainSize,
          this.minInnerCrossSize, this.maxInnerCrossSize,
          this.justifyContent, this.alignItems, this.alignContent,
          this.mainGap, this.crossGap);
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
    final boolean marginMainStartAuto;
    final boolean marginMainEndAuto;
    final boolean marginCrossStartAuto;
    final boolean marginCrossEndAuto;
    final Integer baselineOffset;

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
      this(flexGrow, flexShrink, flexBaseSize, minMainSize, maxMainSize, definiteCrossSize, measuredCrossSize,
          minCrossSize, maxCrossSize, mainBorderPadding, crossBorderPadding,
          marginMainStart, marginMainEnd, marginCrossStart, marginCrossEnd, alignSelf,
          false, false, false, false, null);
    }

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
        final AlignSelf alignSelf,
        final boolean marginMainStartAuto,
        final boolean marginMainEndAuto,
        final boolean marginCrossStartAuto,
        final boolean marginCrossEndAuto) {
      this(flexGrow, flexShrink, flexBaseSize, minMainSize, maxMainSize, definiteCrossSize, measuredCrossSize,
          minCrossSize, maxCrossSize, mainBorderPadding, crossBorderPadding,
          marginMainStart, marginMainEnd, marginCrossStart, marginCrossEnd, alignSelf,
          marginMainStartAuto, marginMainEndAuto, marginCrossStartAuto, marginCrossEndAuto, null);
    }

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
        final AlignSelf alignSelf,
        final boolean marginMainStartAuto,
        final boolean marginMainEndAuto,
        final boolean marginCrossStartAuto,
        final boolean marginCrossEndAuto,
        final Integer baselineOffset) {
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
      this.marginMainStartAuto = marginMainStartAuto;
      this.marginMainEndAuto = marginMainEndAuto;
      this.marginCrossStartAuto = marginCrossStartAuto;
      this.marginCrossEndAuto = marginCrossEndAuto;
      this.baselineOffset = baselineOffset;
    }

    int outerExtraMain() {
      return this.mainBorderPadding + this.marginMainStart + this.marginMainEnd;
    }

    int outerExtraCross() {
      return this.crossBorderPadding + this.marginCrossStart + this.marginCrossEnd;
    }
  }

  static final class FlexLine {
    final int startIndex;
    final int endIndex;

    FlexLine(final int startIndex, final int endIndex) {
      this.startIndex = startIndex;
      this.endIndex = endIndex;
    }

    int size() {
      return this.endIndex - this.startIndex;
    }
  }

  static final class MainAxisResult {
    final int containerInnerMainSize;
    final int[] contentMainSizes;
    final List<FlexLine> lines;

    MainAxisResult(final int containerInnerMainSize, final int[] contentMainSizes, final List<FlexLine> lines) {
      this.containerInnerMainSize = containerInnerMainSize;
      this.contentMainSizes = contentMainSizes;
      this.lines = Collections.unmodifiableList(lines);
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

  static final class StaticPosition {
    final int x;
    final int y;

    StaticPosition(final int x, final int y) {
      this.x = x;
      this.y = y;
    }
  }

  private FlexLayoutSolver() {
  }

  static LayoutResult solve(final ContainerSpec container, final List<ItemSpec> items) {
    final MainAxisResult mainResult = resolveMainSizes(container, items);
    final int[] measuredCross = new int[items.size()];
    final Integer[] baselines = new Integer[items.size()];
    for (int i = 0; i < items.size(); i++) {
      final ItemSpec item = items.get(i);
      measuredCross[i] = item.measuredCrossSize;
      baselines[i] = item.baselineOffset;
    }
    return resolveCrossAndPositions(container, items, mainResult, measuredCross, baselines);
  }

  static MainAxisResult resolveMainSizes(final ContainerSpec container, final List<ItemSpec> items) {
    final int n = items.size();
    if (n == 0) {
      final int emptyMain = clampContainerSize(
          container.definiteInnerMainSize != null ? container.definiteInnerMainSize.intValue() : 0,
          container.minInnerMainSize, container.maxInnerMainSize);
      return new MainAxisResult(emptyMain, new int[0], Collections.emptyList());
    }

    final int[] minMain = new int[n];
    final int[] maxMain = new int[n];
    final int[] hypotheticalMain = new int[n];
    final int[] outerExtraMain = new int[n];
    final int[] outerHypotheticalMain = new int[n];

    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      minMain[i] = item.minMainSize == null ? 0 : Math.max(0, item.minMainSize.intValue());
      maxMain[i] = item.maxMainSize == null ? Integer.MAX_VALUE : Math.max(minMain[i], item.maxMainSize.intValue());
      hypotheticalMain[i] = clampInt(item.flexBaseSize, minMain[i], maxMain[i]);
      outerExtraMain[i] = item.outerExtraMain();
      outerHypotheticalMain[i] = hypotheticalMain[i] + outerExtraMain[i];
    }

    // CSS Flexbox §9.3: Collect flex items into flex lines.
    final List<FlexLine> lines = new ArrayList<>();
    if (!container.wrap) {
      lines.add(new FlexLine(0, n));
    } else if (container.definiteInnerMainSize != null || container.maxInnerMainSize != null) {
      final int wrapBase = container.definiteInnerMainSize != null
          ? container.definiteInnerMainSize.intValue()
          : container.maxInnerMainSize.intValue();
      final int wrapLimit = clampContainerSize(wrapBase, container.minInnerMainSize, container.maxInnerMainSize);
      int lineStart = 0;
      int lineUsed = outerHypotheticalMain[0];
      for (int i = 1; i < n; i++) {
        if (lineUsed + container.mainGap + outerHypotheticalMain[i] > wrapLimit) {
          lines.add(new FlexLine(lineStart, i));
          lineStart = i;
          lineUsed = outerHypotheticalMain[i];
        } else {
          lineUsed += container.mainGap + outerHypotheticalMain[i];
        }
      }
      lines.add(new FlexLine(lineStart, n));
    } else {
      lines.add(new FlexLine(0, n));
    }

    final int rawContainerMain;
    if (container.definiteInnerMainSize != null) {
      rawContainerMain = container.definiteInnerMainSize.intValue();
    } else {
      int maxLineOuter = 0;
      for (final FlexLine line : lines) {
        int lineSum = 0;
        for (int i = line.startIndex; i < line.endIndex; i++) {
          lineSum += outerHypotheticalMain[i];
        }
        if (line.size() > 1) {
          lineSum += (line.size() - 1) * container.mainGap;
        }
        maxLineOuter = Math.max(maxLineOuter, lineSum);
      }
      rawContainerMain = maxLineOuter;
    }
    final int containerMain = clampContainerSize(rawContainerMain, container.minInnerMainSize, container.maxInnerMainSize);

    final int[] resolved = new int[n];
    for (final FlexLine line : lines) {
      resolveLineMainSizes(items, line.startIndex, line.endIndex, containerMain, container.mainGap,
          minMain, maxMain, hypotheticalMain, outerExtraMain, resolved);
    }

    return new MainAxisResult(containerMain, resolved, lines);
  }

  /**
   * Resolves the CSS Flexbox §4.5 automatic minimum main size for a non-scroll-container flex item.
   */
  static int resolveAutomaticMinMainSize(final int minContentMainSize,
      final Integer specifiedMainSize,
      final Integer maxMainSize) {
    int contentSuggestion = Math.max(0, minContentMainSize);
    if (maxMainSize != null) {
      contentSuggestion = Math.min(contentSuggestion, Math.max(0, maxMainSize.intValue()));
    }
    if (specifiedMainSize != null) {
      int specifiedSuggestion = Math.max(0, specifiedMainSize.intValue());
      if (maxMainSize != null) {
        specifiedSuggestion = Math.min(specifiedSuggestion, Math.max(0, maxMainSize.intValue()));
      }
      return Math.min(contentSuggestion, specifiedSuggestion);
    }
    return contentSuggestion;
  }

  /**
   * Computes the CSS Flexbox §9.9.1 min-content main size of a flex container.
   */
  static int resolveMinContentMainSize(final ContainerSpec container, final List<ItemSpec> items) {
    final int n = items.size();
    if (n == 0) {
      return clampContainerSize(0, container.minInnerMainSize, container.maxInnerMainSize);
    }
    int rawMain = 0;
    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      final int minMain = item.minMainSize == null ? 0 : Math.max(0, item.minMainSize.intValue());
      final int maxMain = item.maxMainSize == null ? Integer.MAX_VALUE : Math.max(minMain, item.maxMainSize.intValue());
      final int hypoMain = clampInt(item.flexBaseSize, minMain, maxMain);
      final int contentContribution = item.flexShrink > 0.0 ? minMain : hypoMain;
      final int outerContribution = Math.max(0, contentContribution + item.outerExtraMain());
      if (container.wrap) {
        rawMain = Math.max(rawMain, outerContribution);
      } else {
        rawMain += outerContribution;
      }
    }
    if (!container.wrap && n > 1) {
      rawMain += (n - 1) * container.mainGap;
    }
    return clampContainerSize(rawMain, container.minInnerMainSize, container.maxInnerMainSize);
  }

  /**
   * Computes the CSS Flexbox §9.9.1 max-content main size of a flex container.
   */
  static int resolveMaxContentMainSize(final ContainerSpec container, final List<ItemSpec> items) {
    return resolveMaxContentMainSize(container, items, null);
  }

  /**
   * Computes the CSS Flexbox §9.9.1 max-content main size of a flex container,
   * expanding items proportionally to their {@code flex-grow} factor when an
   * item's max-content contribution exceeds its {@code flex-basis}.
   */
  static int resolveMaxContentMainSize(final ContainerSpec container, final List<ItemSpec> items,
      final int[] itemMaxContentMainSizes) {
    final int n = items.size();
    if (n == 0) {
      return clampContainerSize(0, container.minInnerMainSize, container.maxInnerMainSize);
    }

    final int[] minMain = new int[n];
    final int[] maxMain = new int[n];
    final int[] hypoMain = new int[n];
    double maxFlexFraction = 0.0;

    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      minMain[i] = item.minMainSize == null ? 0 : Math.max(0, item.minMainSize.intValue());
      maxMain[i] = item.maxMainSize == null ? Integer.MAX_VALUE : Math.max(minMain[i], item.maxMainSize.intValue());
      hypoMain[i] = clampInt(item.flexBaseSize, minMain[i], maxMain[i]);

      if (itemMaxContentMainSizes != null && item.flexGrow > 0.0) {
        final int contrib = clampInt(Math.max(item.flexBaseSize, itemMaxContentMainSizes[i]), minMain[i], maxMain[i]);
        if (contrib > item.flexBaseSize) {
          maxFlexFraction = Math.max(maxFlexFraction, (contrib - item.flexBaseSize) / item.flexGrow);
        }
      }
    }

    int rawMain = 0;
    for (int i = 0; i < n; i++) {
      final ItemSpec item = items.get(i);
      final int mainContribution;
      if (maxFlexFraction > 0.0 && item.flexGrow > 0.0) {
        mainContribution = (int) Math.round(clampDouble(item.flexBaseSize + maxFlexFraction * item.flexGrow,
            minMain[i], maxMain[i]));
      } else {
        mainContribution = hypoMain[i];
      }
      rawMain += Math.max(0, mainContribution + item.outerExtraMain());
    }
    if (n > 1) {
      rawMain += (n - 1) * container.mainGap;
    }
    return clampContainerSize(rawMain, container.minInnerMainSize, container.maxInnerMainSize);
  }

  /**
   * Resolves a CSS 2.1 §10.3.5 / CSS Sizing shrink-to-fit size:
   * {@code min(maxContent, max(minContent, available))}, clamped by container min/max bounds.
   */
  static int resolveShrinkToFitSize(final int minContentSize, final int maxContentSize, final int availableSize,
      final Integer minSize, final Integer maxSize) {
    final int minC = Math.max(0, minContentSize);
    final int maxC = Math.max(minC, maxContentSize);
    final int avail = Math.max(0, availableSize);
    final int fit = Math.min(maxC, Math.max(minC, avail));
    return clampContainerSize(fit, minSize, maxSize);
  }

  /**
   * Resolves the shrink-to-fit main size of a flex container using its min-content and max-content main sizes.
   */
  static int resolveShrinkToFitMainSize(final ContainerSpec container, final List<ItemSpec> items,
      final int availableMainSize) {
    return resolveShrinkToFitMainSize(container, items, null, availableMainSize);
  }

  /**
   * Resolves the shrink-to-fit main size of a flex container with explicit item max-content contributions.
   */
  static int resolveShrinkToFitMainSize(final ContainerSpec container, final List<ItemSpec> items,
      final int[] itemMaxContentMainSizes, final int availableMainSize) {
    final int minContent = resolveMinContentMainSize(container, items);
    final int maxContent = resolveMaxContentMainSize(container, items, itemMaxContentMainSizes);
    return resolveShrinkToFitSize(minContent, maxContent, availableMainSize,
        container.minInnerMainSize, container.maxInnerMainSize);
  }

  private static void resolveLineMainSizes(final List<ItemSpec> items, final int start, final int end,
      final int containerMain, final int mainGap, final int[] minMain, final int[] maxMain, final int[] hypotheticalMain,
      final int[] outerExtraMain, final int[] resolvedOut) {
    final int count = end - start;
    if (count <= 0) {
      return;
    }

    final int lineGaps = count > 1 ? (count - 1) * mainGap : 0;
    final int availableMain = containerMain - lineGaps;

    int sumHypotheticalOuter = 0;
    for (int i = start; i < end; i++) {
      sumHypotheticalOuter += hypotheticalMain[i] + outerExtraMain[i];
    }

    final boolean growing = sumHypotheticalOuter < availableMain;
    final boolean[] frozen = new boolean[count];
    final double[] target = new double[count];
    int unfrozenCount = 0;

    for (int k = 0; k < count; k++) {
      final int i = start + k;
      final ItemSpec item = items.get(i);
      final double factor = growing ? item.flexGrow : item.flexShrink;
      final boolean baseViolation = growing
          ? item.flexBaseSize > hypotheticalMain[i]
          : item.flexBaseSize < hypotheticalMain[i];
      if (factor <= 0.0 || baseViolation) {
        frozen[k] = true;
        target[k] = hypotheticalMain[i];
      } else {
        target[k] = item.flexBaseSize;
        unfrozenCount++;
      }
    }

    double initialUsed = 0.0;
    for (int k = 0; k < count; k++) {
      final int i = start + k;
      final double mainVal = frozen[k] ? target[k] : items.get(i).flexBaseSize;
      initialUsed += mainVal + outerExtraMain[i];
    }
    final double initialFreeSpace = availableMain - initialUsed;

    final double[] clamped = new double[count];
    while (unfrozenCount > 0) {
      double usedSpace = 0.0;
      double sumFlexFactors = 0.0;
      for (int k = 0; k < count; k++) {
        final int i = start + k;
        if (frozen[k]) {
          usedSpace += target[k] + outerExtraMain[i];
        } else {
          final ItemSpec item = items.get(i);
          usedSpace += item.flexBaseSize + outerExtraMain[i];
          sumFlexFactors += growing ? item.flexGrow : item.flexShrink;
        }
      }

      double remainingFreeSpace = availableMain - usedSpace;
      if (sumFlexFactors < 1.0) {
        final double scaled = initialFreeSpace * sumFlexFactors;
        if (Math.abs(scaled) < Math.abs(remainingFreeSpace)) {
          remainingFreeSpace = scaled;
        }
      }

      if (Math.abs(remainingFreeSpace) > EPSILON && sumFlexFactors > 0.0) {
        if (growing) {
          for (int k = 0; k < count; k++) {
            if (!frozen[k]) {
              final ItemSpec item = items.get(start + k);
              target[k] = item.flexBaseSize + remainingFreeSpace * (item.flexGrow / sumFlexFactors);
            }
          }
        } else {
          double sumScaledShrink = 0.0;
          for (int k = 0; k < count; k++) {
            if (!frozen[k]) {
              final ItemSpec item = items.get(start + k);
              sumScaledShrink += item.flexShrink * item.flexBaseSize;
            }
          }
          if (sumScaledShrink > 0.0) {
            for (int k = 0; k < count; k++) {
              if (!frozen[k]) {
                final ItemSpec item = items.get(start + k);
                final double scaledShrink = item.flexShrink * item.flexBaseSize;
                target[k] = item.flexBaseSize + remainingFreeSpace * (scaledShrink / sumScaledShrink);
              }
            }
          } else {
            for (int k = 0; k < count; k++) {
              if (!frozen[k]) {
                target[k] = items.get(start + k).flexBaseSize;
              }
            }
          }
        }
      } else {
        for (int k = 0; k < count; k++) {
          if (!frozen[k]) {
            target[k] = items.get(start + k).flexBaseSize;
          }
        }
      }

      double totalViolation = 0.0;
      for (int k = 0; k < count; k++) {
        if (!frozen[k]) {
          final int i = start + k;
          clamped[k] = clampDouble(target[k], minMain[i], maxMain[i]);
          totalViolation += clamped[k] - target[k];
        }
      }

      int newlyFrozen = 0;
      if (Math.abs(totalViolation) < EPSILON) {
        for (int k = 0; k < count; k++) {
          if (!frozen[k]) {
            target[k] = clamped[k];
            frozen[k] = true;
            newlyFrozen++;
          }
        }
        break;
      } else if (totalViolation > 0.0) {
        for (int k = 0; k < count; k++) {
          if (!frozen[k] && (clamped[k] - target[k]) > EPSILON) {
            target[k] = clamped[k];
            frozen[k] = true;
            newlyFrozen++;
          }
        }
      } else {
        for (int k = 0; k < count; k++) {
          if (!frozen[k] && (clamped[k] - target[k]) < -EPSILON) {
            target[k] = clamped[k];
            frozen[k] = true;
            newlyFrozen++;
          }
        }
      }

      if (newlyFrozen == 0) {
        for (int k = 0; k < count; k++) {
          if (!frozen[k]) {
            target[k] = clamped[k];
            frozen[k] = true;
          }
        }
        break;
      }
      unfrozenCount -= newlyFrozen;
    }

    roundWithLargestRemainder(target, minMain, maxMain, start, resolvedOut);
  }

  static LayoutResult resolveCrossAndPositions(final ContainerSpec container,
      final List<ItemSpec> items,
      final MainAxisResult mainResult,
      final int[] measuredContentCrossSizes) {
    return resolveCrossAndPositions(container, items, mainResult, measuredContentCrossSizes, null);
  }

  static LayoutResult resolveCrossAndPositions(final ContainerSpec container,
      final List<ItemSpec> items,
      final MainAxisResult mainResult,
      final int[] measuredContentCrossSizes,
      final Integer[] itemBaselines) {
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
    final int[] outerHypoCross = new int[n];
    final AlignSelf[] effectiveAligns = new AlignSelf[n];
    final boolean[] hasCrossAutos = new boolean[n];
    final boolean[] isBaseline = new boolean[n];
    final int[] baselineFromCrossStart = new int[n];
    final int[] baselineToCrossEnd = new int[n];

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
      outerHypoCross[i] = hypotheticalCross[i] + outerExtraCross[i];

      effectiveAligns[i] = resolveEffectiveAlign(item.alignSelf, container.alignItems);
      hasCrossAutos[i] = item.marginCrossStartAuto || item.marginCrossEndAuto;
      isBaseline[i] = container.isRow && !hasCrossAutos[i] && (effectiveAligns[i] == AlignSelf.BASELINE);
      if (isBaseline[i]) {
        final Integer rawBl = (itemBaselines != null && i < itemBaselines.length) ? itemBaselines[i] : null;
        final int topBaseline = rawBl != null ? rawBl.intValue() : outerHypoCross[i];
        baselineFromCrossStart[i] = container.crossReverse ? (outerHypoCross[i] - topBaseline) : topBaseline;
        baselineToCrossEnd[i] = container.crossReverse ? topBaseline : (outerHypoCross[i] - topBaseline);
      }
    }

    final List<FlexLine> lines = mainResult.lines;
    final int lineCount = lines.size();
    final int[] lineCross = new int[lineCount];
    final boolean[] lineHasBaseline = new boolean[lineCount];
    final int[] lineMaxBaselineAscent = new int[lineCount];
    final int[] lineMaxBaselineDescent = new int[lineCount];

    for (int l = 0; l < lineCount; l++) {
      final FlexLine line = lines.get(l);
      boolean hasBl = false;
      int maxAscent = Integer.MIN_VALUE;
      int maxDescent = Integer.MIN_VALUE;
      for (int i = line.startIndex; i < line.endIndex; i++) {
        if (isBaseline[i]) {
          hasBl = true;
          maxAscent = Math.max(maxAscent, baselineFromCrossStart[i]);
          maxDescent = Math.max(maxDescent, baselineToCrossEnd[i]);
        }
      }
      lineHasBaseline[l] = hasBl;
      lineMaxBaselineAscent[l] = hasBl ? maxAscent : 0;
      lineMaxBaselineDescent[l] = hasBl ? maxDescent : 0;
    }

    if (!container.wrap && container.definiteInnerCrossSize != null) {
      lineCross[0] = clampContainerSize(container.definiteInnerCrossSize.intValue(),
          container.minInnerCrossSize, container.maxInnerCrossSize);
    } else {
      for (int l = 0; l < lineCount; l++) {
        final FlexLine line = lines.get(l);
        int maxNonBaselineOuter = 0;
        for (int i = line.startIndex; i < line.endIndex; i++) {
          if (!isBaseline[i]) {
            maxNonBaselineOuter = Math.max(maxNonBaselineOuter, outerHypoCross[i]);
          }
        }
        final int baselineSpan = lineHasBaseline[l]
            ? Math.max(0, lineMaxBaselineAscent[l] + lineMaxBaselineDescent[l])
            : 0;
        lineCross[l] = Math.max(maxNonBaselineOuter, baselineSpan);
      }
      if (!container.wrap && lineCount > 0) {
        lineCross[0] = clampContainerSize(lineCross[0], container.minInnerCrossSize, container.maxInnerCrossSize);
      }
    }

    int sumLineCross = 0;
    for (int l = 0; l < lineCount; l++) {
      sumLineCross += lineCross[l];
    }
    final int totalCrossGap = lineCount > 1 ? (lineCount - 1) * container.crossGap : 0;

    final int rawContainerCross = container.definiteInnerCrossSize != null
        ? container.definiteInnerCrossSize.intValue()
        : (sumLineCross + totalCrossGap);
    final int containerCross = clampContainerSize(rawContainerCross,
        container.minInnerCrossSize, container.maxInnerCrossSize);

    // CSS Flexbox §9.4 step 9: align-content: stretch on multi-line containers.
    if (container.wrap && container.alignContent == AlignContent.STRETCH && lineCount > 0) {
      final int freeCross = containerCross - sumLineCross - totalCrossGap;
      if (freeCross > 0) {
        final int baseAdd = freeCross / lineCount;
        final int rem = freeCross % lineCount;
        for (int l = 0; l < lineCount; l++) {
          lineCross[l] += baseAdd + (l < rem ? 1 : 0);
        }
        sumLineCross = containerCross - totalCrossGap;
      }
    }

    final int[] lineCrossPos = new int[lineCount];
    if (!container.wrap) {
      if (lineCount > 0) {
        lineCrossPos[0] = 0;
      }
    } else {
      final int remainingCross = containerCross - sumLineCross - totalCrossGap;
      int runningCross = 0;
      for (int l = 0; l < lineCount; l++) {
        final int offset = computeAlignContentOffset(container.alignContent, l, lineCount,
            remainingCross, container.crossReverse);
        lineCrossPos[l] = runningCross + offset;
        runningCross += lineCross[l] + container.crossGap;
      }
    }

    final List<ItemPlacement> placements = new ArrayList<>(n);
    for (int l = 0; l < lineCount; l++) {
      final FlexLine line = lines.get(l);
      int lineTotalOuterMain = 0;
      int mainAutoCount = 0;
      for (int i = line.startIndex; i < line.endIndex; i++) {
        final ItemSpec item = items.get(i);
        lineTotalOuterMain += resolvedMain[i] + outerExtraMain[i];
        if (item.marginMainStartAuto) {
          mainAutoCount++;
        }
        if (item.marginMainEndAuto) {
          mainAutoCount++;
        }
      }

      final int lineMainGaps = line.size() > 1 ? (line.size() - 1) * container.mainGap : 0;
      final int remainingMain = containerMain - lineTotalOuterMain - lineMainGaps;
      final boolean useMainAuto = remainingMain > 0 && mainAutoCount > 0;
      final int baseAuto = useMainAuto ? (remainingMain / mainAutoCount) : 0;
      final int remAuto = useMainAuto ? (remainingMain % mainAutoCount) : 0;
      int autoIdx = 0;
      int runningMain = 0;

      for (int i = line.startIndex; i < line.endIndex; i++) {
        final ItemSpec item = items.get(i);
        final AlignSelf effectiveAlign = effectiveAligns[i];
        final boolean hasCrossAuto = hasCrossAutos[i];

        final int finalCross;
        if (effectiveAlign == AlignSelf.STRETCH && item.definiteCrossSize == null && !hasCrossAuto) {
          finalCross = clampInt(Math.max(0, lineCross[l] - outerExtraCross[i]), minCross[i], maxCross[i]);
        } else {
          finalCross = hypotheticalCross[i];
        }

        final int outerMain = resolvedMain[i] + outerExtraMain[i];
        final int outerCross = finalCross + outerExtraCross[i];

        final int flowMainPos;
        if (useMainAuto) {
          final int addStart = item.marginMainStartAuto ? (baseAuto + (autoIdx++ < remAuto ? 1 : 0)) : 0;
          final int addEnd = item.marginMainEndAuto ? (baseAuto + (autoIdx++ < remAuto ? 1 : 0)) : 0;
          flowMainPos = runningMain + addStart;
          runningMain += addStart + outerMain + addEnd + container.mainGap;
        } else {
          final int mainOffset = computeJustifyOffset(container.justifyContent, i - line.startIndex, line.size(),
              remainingMain, container.mainReverse);
          flowMainPos = runningMain + mainOffset;
          runningMain += outerMain + container.mainGap;
        }

        final int crossFree = lineCross[l] - outerCross;
        final int itemCrossOffset;
        if (hasCrossAuto) {
          if (crossFree > 0) {
            if (item.marginCrossStartAuto && item.marginCrossEndAuto) {
              itemCrossOffset = crossFree / 2;
            } else if (item.marginCrossStartAuto) {
              itemCrossOffset = crossFree;
            } else {
              itemCrossOffset = 0;
            }
          } else {
            itemCrossOffset = container.crossReverse ? crossFree : 0;
          }
        } else {
          switch (effectiveAlign) {
          case FLEX_END:
            itemCrossOffset = crossFree;
            break;
          case START:
            itemCrossOffset = container.crossReverse ? crossFree : 0;
            break;
          case END:
            itemCrossOffset = container.crossReverse ? 0 : crossFree;
            break;
          case CENTER:
            itemCrossOffset = crossFree / 2;
            break;
          case BASELINE:
            itemCrossOffset = isBaseline[i] ? (lineMaxBaselineAscent[l] - baselineFromCrossStart[i]) : 0;
            break;
          case FLEX_START:
          case STRETCH:
          default:
            itemCrossOffset = 0;
            break;
          }
        }
        final int flowCrossPos = lineCrossPos[l] + itemCrossOffset;

        final int physMainPos = container.mainReverse ? (containerMain - (flowMainPos + outerMain)) : flowMainPos;
        final int physCrossPos = container.crossReverse ? (containerCross - (flowCrossPos + outerCross)) : flowCrossPos;

        if (container.isRow) {
          placements.add(new ItemPlacement(physMainPos, physCrossPos, resolvedMain[i], finalCross, outerMain, outerCross));
        } else {
          placements.add(new ItemPlacement(physCrossPos, physMainPos, finalCross, resolvedMain[i], outerCross, outerMain));
        }
      }
    }

    return container.isRow
        ? new LayoutResult(containerMain, containerCross, placements)
        : new LayoutResult(containerCross, containerMain, placements);
  }

  private static int computeAlignContentOffset(final AlignContent alignContent, final int index, final int count,
      final int remainingCross, final boolean crossReverse) {
    final JustifyContent mapped;
    switch (alignContent) {
    case FLEX_END:
      mapped = JustifyContent.FLEX_END;
      break;
    case START:
      mapped = JustifyContent.START;
      break;
    case END:
      mapped = JustifyContent.END;
      break;
    case CENTER:
      mapped = JustifyContent.CENTER;
      break;
    case SPACE_BETWEEN:
      mapped = JustifyContent.SPACE_BETWEEN;
      break;
    case SPACE_AROUND:
      mapped = JustifyContent.SPACE_AROUND;
      break;
    case SPACE_EVENLY:
      mapped = JustifyContent.SPACE_EVENLY;
      break;
    case STRETCH:
    case FLEX_START:
    default:
      mapped = JustifyContent.FLEX_START;
      break;
    }
    return computeJustifyOffset(mapped, index, count, remainingCross, crossReverse);
  }

  private static int computeJustifyOffset(final JustifyContent justify, final int index, final int count,
      final int remainingMain, final boolean reverse) {
    switch (justify) {
    case FLEX_END:
      return remainingMain;
    case START:
      return reverse ? remainingMain : 0;
    case END:
      return reverse ? 0 : remainingMain;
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
    case SPACE_EVENLY:
      if (remainingMain <= 0) {
        return remainingMain / 2;
      }
      return (int) Math.round(remainingMain * ((double) (index + 1) / (count + 1)));
    case FLEX_START:
    default:
      return 0;
    }
  }

  static AlignSelf resolveEffectiveAlign(final AlignSelf itemAlign, final AlignItems containerAlign) {
    if (itemAlign != AlignSelf.AUTO) {
      return itemAlign;
    }
    switch (containerAlign) {
    case FLEX_START:
      return AlignSelf.FLEX_START;
    case FLEX_END:
      return AlignSelf.FLEX_END;
    case START:
      return AlignSelf.START;
    case END:
      return AlignSelf.END;
    case CENTER:
      return AlignSelf.CENTER;
    case BASELINE:
      return AlignSelf.BASELINE;
    case STRETCH:
    default:
      return AlignSelf.STRETCH;
    }
  }

  /**
   * Computes the CSS Flexbox §4.1 static position of an out-of-flow
   * absolutely positioned child relative to the flex container's content-box origin.
   */
  static StaticPosition computeAbsoluteStaticPosition(final ContainerSpec container,
      final int containerInnerWidth, final int containerInnerHeight,
      final int childOuterWidth, final int childOuterHeight,
      final AlignSelf childAlignSelf) {
    final int containerMain = container.isRow ? containerInnerWidth : containerInnerHeight;
    final int containerCross = container.isRow ? containerInnerHeight : containerInnerWidth;
    final int childMain = container.isRow ? childOuterWidth : childOuterHeight;
    final int childCross = container.isRow ? childOuterHeight : childOuterWidth;

    final int freeMain = containerMain - childMain;
    final int flowMainPos;
    switch (container.justifyContent) {
    case FLEX_END:
      flowMainPos = freeMain;
      break;
    case START:
      flowMainPos = container.mainReverse ? freeMain : 0;
      break;
    case END:
      flowMainPos = container.mainReverse ? 0 : freeMain;
      break;
    case CENTER:
    case SPACE_AROUND:
    case SPACE_EVENLY:
      flowMainPos = freeMain / 2;
      break;
    case SPACE_BETWEEN:
    case FLEX_START:
    default:
      flowMainPos = 0;
      break;
    }

    final int freeCross = containerCross - childCross;
    final AlignSelf effectiveAlign = resolveEffectiveAlign(childAlignSelf, container.alignItems);
    final int flowCrossPos;
    switch (effectiveAlign) {
    case FLEX_END:
      flowCrossPos = freeCross;
      break;
    case START:
      flowCrossPos = container.crossReverse ? freeCross : 0;
      break;
    case END:
      flowCrossPos = container.crossReverse ? 0 : freeCross;
      break;
    case CENTER:
      flowCrossPos = freeCross / 2;
      break;
    case STRETCH:
    case BASELINE:
    case FLEX_START:
    default:
      flowCrossPos = 0;
      break;
    }

    final int physMainPos = container.mainReverse ? (containerMain - (flowMainPos + childMain)) : flowMainPos;
    final int physCrossPos = container.crossReverse ? (containerCross - (flowCrossPos + childCross)) : flowCrossPos;
    return container.isRow ? new StaticPosition(physMainPos, physCrossPos) : new StaticPosition(physCrossPos, physMainPos);
  }

  private static void roundWithLargestRemainder(final double[] target, final int[] minMain, final int[] maxMain,
      final int start, final int[] resolvedOut) {
    final int count = target.length;
    double exactSum = 0.0;
    int floorSum = 0;
    for (int k = 0; k < count; k++) {
      final int i = start + k;
      exactSum += target[k];
      resolvedOut[i] = clampInt((int) Math.floor(target[k] + EPSILON), minMain[i], maxMain[i]);
      floorSum += resolvedOut[i];
    }

    int remainder = (int) Math.round(exactSum) - floorSum;
    while (remainder > 0) {
      int bestK = -1;
      double bestFrac = -1.0;
      for (int k = 0; k < count; k++) {
        final int i = start + k;
        if (resolvedOut[i] < maxMain[i]) {
          final double frac = target[k] - resolvedOut[i];
          if (frac > bestFrac + EPSILON) {
            bestFrac = frac;
            bestK = k;
          }
        }
      }
      if (bestK < 0) {
        break;
      }
      resolvedOut[start + bestK]++;
      remainder--;
    }
  }

  static int clampContainerSize(final int size, final Integer minVal, final Integer maxVal) {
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
