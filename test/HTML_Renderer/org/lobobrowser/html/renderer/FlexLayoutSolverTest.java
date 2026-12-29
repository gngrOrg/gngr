package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.renderer.FlexLayoutSolver.AlignContent;
import org.lobobrowser.html.renderer.FlexLayoutSolver.AlignItems;
import org.lobobrowser.html.renderer.FlexLayoutSolver.AlignSelf;
import org.lobobrowser.html.renderer.FlexLayoutSolver.ContainerSpec;
import org.lobobrowser.html.renderer.FlexLayoutSolver.ItemPlacement;
import org.lobobrowser.html.renderer.FlexLayoutSolver.ItemSpec;
import org.lobobrowser.html.renderer.FlexLayoutSolver.JustifyContent;
import org.lobobrowser.html.renderer.FlexLayoutSolver.LayoutResult;
import org.lobobrowser.html.renderer.FlexLayoutSolver.MainAxisResult;
import org.lobobrowser.html.renderer.FlexLayoutSolver.StaticPosition;

class FlexLayoutSolverTest {

  private static ContainerSpec rowContainer(final Integer mainSize, final Integer crossSize,
      final JustifyContent justify, final AlignItems align) {
    return new ContainerSpec(true, mainSize, crossSize, null, null, null, null, justify, align);
  }

  private static ContainerSpec columnContainer(final Integer mainSize, final Integer crossSize,
      final JustifyContent justify, final AlignItems align) {
    return new ContainerSpec(false, mainSize, crossSize, null, null, null, null, justify, align);
  }

  private static ContainerSpec wrappedContainer(final boolean isRow, final boolean mainReverse,
      final boolean crossReverse, final Integer mainSize, final Integer crossSize,
      final JustifyContent justify, final AlignItems align, final AlignContent alignContent) {
    return new ContainerSpec(isRow, mainReverse, true, crossReverse, mainSize, crossSize,
        null, null, null, null, justify, align, alignContent);
  }

  private static ItemSpec item(final double grow, final double shrink, final int baseSize,
      final Integer definiteCross, final int measuredCross) {
    return new ItemSpec(grow, shrink, baseSize, null, null, definiteCross, measuredCross,
        null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
  }

  private static ItemSpec autoMarginItem(final int baseSize, final Integer definiteCross, final int measuredCross,
      final boolean mainStartAuto, final boolean mainEndAuto,
      final boolean crossStartAuto, final boolean crossEndAuto, final AlignSelf alignSelf) {
    return new ItemSpec(0, 1, baseSize, null, null, definiteCross, measuredCross,
        null, null, 0, 0, 0, 0, 0, 0, alignSelf,
        mainStartAuto, mainEndAuto, crossStartAuto, crossEndAuto);
  }

  @Test
  void emptyContainerUsesDefiniteOrZeroDimensions() {
    final LayoutResult definite = FlexLayoutSolver.solve(
        rowContainer(300, 120, JustifyContent.CENTER, AlignItems.CENTER),
        Collections.emptyList());
    assertEquals(300, definite.containerInnerWidth);
    assertEquals(120, definite.containerInnerHeight);
    assertTrue(definite.items.isEmpty());

    final LayoutResult indefinite = FlexLayoutSolver.solve(
        rowContainer(null, null, JustifyContent.FLEX_START, AlignItems.STRETCH),
        Collections.emptyList());
    assertEquals(0, indefinite.containerInnerWidth);
    assertEquals(0, indefinite.containerInnerHeight);
  }

  @Test
  void basicRowAndColumnPlacementAccountsForMarginsBordersAndPadding() {
    final ItemSpec first = new ItemSpec(0, 1, 80, null, null, 40, 40, null, null,
        10, 6, 5, 15, 2, 4, AlignSelf.FLEX_START);
    final ItemSpec second = new ItemSpec(0, 1, 60, null, null, 30, 30, null, null,
        4, 2, 10, 0, 0, 0, AlignSelf.FLEX_START);

    final LayoutResult row = FlexLayoutSolver.solve(
        rowContainer(300, null, JustifyContent.FLEX_START, AlignItems.FLEX_START),
        List.of(first, second));
    assertEquals(300, row.containerInnerWidth);
    assertEquals(52, row.containerInnerHeight); // first outerH = 40 + 6 + 2 + 4 = 52
    assertEquals(0, row.items.get(0).x);
    assertEquals(110, row.items.get(0).outerWidth); // 80 + 10 + 5 + 15
    assertEquals(110, row.items.get(1).x);
    assertEquals(74, row.items.get(1).outerWidth); // 60 + 4 + 10

    final LayoutResult col = FlexLayoutSolver.solve(
        columnContainer(250, 150, JustifyContent.FLEX_START, AlignItems.FLEX_START),
        List.of(first, second));
    assertEquals(150, col.containerInnerWidth);
    assertEquals(250, col.containerInnerHeight);
    assertEquals(0, col.items.get(0).y);
    assertEquals(110, col.items.get(0).outerHeight);
    assertEquals(110, col.items.get(1).y);
  }

  @Test
  void flexGrowDistributesEqualWeightedAndRemainderPixelsWithoutSeams() {
    final MainAxisResult threeIn100 = FlexLayoutSolver.resolveMainSizes(
        rowContainer(100, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(item(1, 1, 0, null, 20), item(1, 1, 0, null, 20), item(1, 1, 0, null, 20)));
    assertArrayEquals(new int[] { 34, 33, 33 }, threeIn100.contentMainSizes);

    final MainAxisResult threeIn101 = FlexLayoutSolver.resolveMainSizes(
        rowContainer(101, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(item(1, 1, 0, null, 20), item(1, 1, 0, null, 20), item(1, 1, 0, null, 20)));
    assertArrayEquals(new int[] { 34, 34, 33 }, threeIn101.contentMainSizes);

    final MainAxisResult weighted = FlexLayoutSolver.resolveMainSizes(
        rowContainer(400, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(item(1, 1, 0, null, 20), item(2, 1, 0, null, 20), item(1, 1, 0, null, 20)));
    assertArrayEquals(new int[] { 100, 200, 100 }, weighted.contentMainSizes);
  }

  @Test
  void flexGrowSumLessThanOneLeavesPartialFreeSpace() {
    final MainAxisResult result = FlexLayoutSolver.resolveMainSizes(
        rowContainer(300, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(item(0.25, 1, 100, null, 20), item(0.25, 1, 100, null, 20)));
    // Initial free space is 100; total flex-grow is 0.5, so only 50px is distributed.
    assertArrayEquals(new int[] { 125, 125 }, result.contentMainSizes);
  }

  @Test
  void flexGrowRespectsMaxMainClampAndRedistributesExcess() {
    final ItemSpec capped = new ItemSpec(1, 1, 0, null, 60, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec open1 = item(1, 1, 0, null, 20);
    final ItemSpec open2 = item(2, 1, 0, null, 20);

    final MainAxisResult res = FlexLayoutSolver.resolveMainSizes(
        rowContainer(300, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(capped, open1, open2));
    // capped clamps at 60, remaining 240 split 1:2 -> 80 and 160
    assertArrayEquals(new int[] { 60, 80, 160 }, res.contentMainSizes);
  }

  @Test
  void flexShrinkWeightsByShrinkTimesBaseAndHonorsMinClamp() {
    // 2 items of base 200 each in 300px container (overflow 100): shrink 1 vs 3 -> weighted 200 vs 600 -> shrink 25 vs 75
    final MainAxisResult weighted = FlexLayoutSolver.resolveMainSizes(
        rowContainer(300, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(item(0, 1, 200, null, 20), item(0, 3, 200, null, 20)));
    assertArrayEquals(new int[] { 175, 125 }, weighted.contentMainSizes);

    // Non-shrinking + min-width clamped + open shrinking
    final ItemSpec nonShrink = item(0, 0, 150, null, 20);
    final ItemSpec minClamped = new ItemSpec(0, 1, 200, 180, null, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec freeShrink = item(0, 1, 200, null, 20);
    final MainAxisResult clampedRes = FlexLayoutSolver.resolveMainSizes(
        rowContainer(400, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(nonShrink, minClamped, freeShrink));
    assertArrayEquals(new int[] { 150, 180, 70 }, clampedRes.contentMainSizes);
  }

  @Test
  void justifyContentPositionsItemsAcrossAllModes() {
    final List<ItemSpec> items = List.of(item(0, 0, 50, 20, 20), item(0, 0, 50, 20, 20));

    final LayoutResult start = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.FLEX_START, AlignItems.FLEX_START), items);
    assertEquals(0, start.items.get(0).x);
    assertEquals(50, start.items.get(1).x);

    final LayoutResult end = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.FLEX_END, AlignItems.FLEX_START), items);
    assertEquals(100, end.items.get(0).x);
    assertEquals(150, end.items.get(1).x);

    final LayoutResult center = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.CENTER, AlignItems.FLEX_START), items);
    assertEquals(50, center.items.get(0).x);
    assertEquals(100, center.items.get(1).x);

    final LayoutResult between = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_BETWEEN, AlignItems.FLEX_START), items);
    assertEquals(0, between.items.get(0).x);
    assertEquals(150, between.items.get(1).x);

    final LayoutResult singleBetween = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_BETWEEN, AlignItems.FLEX_START),
        List.of(item(0, 0, 50, 20, 20)));
    assertEquals(0, singleBetween.items.get(0).x);

    final LayoutResult around = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_AROUND, AlignItems.FLEX_START), items);
    // 100px free space -> 25px before first, 50px between, 25px after second
    assertEquals(25, around.items.get(0).x);
    assertEquals(125, around.items.get(1).x);

    // Negative overflow fallback: space-between -> flex-start; space-around -> center
    final List<ItemSpec> overflowItems = List.of(item(0, 0, 120, 20, 20), item(0, 0, 120, 20, 20));
    final LayoutResult overflowBetween = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_BETWEEN, AlignItems.FLEX_START), overflowItems);
    assertEquals(0, overflowBetween.items.get(0).x);
    final LayoutResult overflowAround = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_AROUND, AlignItems.FLEX_START), overflowItems);
    assertEquals(-20, overflowAround.items.get(0).x);
  }

  @Test
  void alignItemsAndAlignSelfStretchAndPositionCrossAxis() {
    final ItemSpec stretchedAuto = item(0, 0, 50, null, 20);
    final ItemSpec fixedCrossStretched = item(0, 0, 50, 30, 30);
    final ItemSpec clampedStretch = new ItemSpec(0, 0, 50, null, null, null, 20, null, 60,
        0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec selfCenter = new ItemSpec(0, 0, 50, null, null, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.CENTER);
    final ItemSpec selfEnd = new ItemSpec(0, 0, 50, null, null, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.FLEX_END);

    final LayoutResult res = FlexLayoutSolver.solve(
        rowContainer(300, 100, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(stretchedAuto, fixedCrossStretched, clampedStretch, selfCenter, selfEnd));

    final ItemPlacement p0 = res.items.get(0);
    assertEquals(0, p0.y);
    assertEquals(100, p0.contentHeight);

    final ItemPlacement p1 = res.items.get(1);
    assertEquals(0, p1.y);
    assertEquals(30, p1.contentHeight); // definite cross size is NOT stretched

    final ItemPlacement p2 = res.items.get(2);
    assertEquals(0, p2.y);
    assertEquals(60, p2.contentHeight); // clamped by maxCross=60

    final ItemPlacement p3 = res.items.get(3);
    assertEquals(40, p3.y);
    assertEquals(20, p3.contentHeight);

    final ItemPlacement p4 = res.items.get(4);
    assertEquals(80, p4.y);
    assertEquals(20, p4.contentHeight);
  }

  @Test
  void indefiniteContainerShrinkWrapsContent() {
    final LayoutResult res = FlexLayoutSolver.solve(
        rowContainer(null, null, JustifyContent.CENTER, AlignItems.CENTER),
        List.of(item(0, 1, 45, null, 18), item(0, 1, 75, null, 32)));
    assertEquals(120, res.containerInnerWidth);
    assertEquals(32, res.containerInnerHeight);
    assertEquals(7, res.items.get(0).y); // (32 - 18) / 2
    assertEquals(0, res.items.get(1).y);
  }

  @Test
  void multiLineWrapBreaksLinesAndFlexesPerLineInRowAndColumn() {
    // Container width = 200. Items: 80, 90, 80 -> line 1: [80, 90] (grows to 95, 105), line 2: [80] (grows to 200)
    final LayoutResult rowRes = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 200, null, JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.FLEX_START),
        List.of(item(1, 0, 80, 30, 30), item(1, 0, 90, 40, 40), item(1, 0, 80, 25, 25)));
    assertEquals(200, rowRes.containerInnerWidth);
    assertEquals(65, rowRes.containerInnerHeight); // 40 + 25
    assertEquals(0, rowRes.items.get(0).x);
    assertEquals(0, rowRes.items.get(0).y);
    assertEquals(95, rowRes.items.get(0).contentWidth);
    assertEquals(95, rowRes.items.get(1).x);
    assertEquals(0, rowRes.items.get(1).y);
    assertEquals(105, rowRes.items.get(1).contentWidth);
    assertEquals(0, rowRes.items.get(2).x);
    assertEquals(40, rowRes.items.get(2).y);
    assertEquals(200, rowRes.items.get(2).contentWidth);

    // Oversized item gets its own line and shrinks when flex-shrink > 0
    final LayoutResult shrinkLine = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 150, null, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(item(0, 1, 60, 20, 20), item(0, 1, 200, 30, 30), item(0, 1, 60, 20, 20)));
    assertEquals(60, shrinkLine.items.get(0).contentWidth);
    assertEquals(0, shrinkLine.items.get(0).y);
    assertEquals(150, shrinkLine.items.get(1).contentWidth); // shrunk from 200 to 150 on line 2
    assertEquals(20, shrinkLine.items.get(1).y);
    assertEquals(60, shrinkLine.items.get(2).contentWidth);
    assertEquals(50, shrinkLine.items.get(2).y);

    // Column wrapping at height=120: col 1 = [70] (w=50), col 2 = [60, 50] (w=max(40,35)=40)
    final LayoutResult colWrap = FlexLayoutSolver.solve(
        wrappedContainer(false, false, false, 120, null, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(item(0, 0, 70, 50, 50), item(0, 0, 60, 40, 40), item(0, 0, 50, 35, 35)));
    assertEquals(90, colWrap.containerInnerWidth); // col 1 width 50 + col 2 width 40
    assertEquals(120, colWrap.containerInnerHeight);
    assertEquals(0, colWrap.items.get(0).x);
    assertEquals(0, colWrap.items.get(0).y);
    assertEquals(50, colWrap.items.get(1).x);
    assertEquals(0, colWrap.items.get(1).y);
    assertEquals(50, colWrap.items.get(2).x);
    assertEquals(60, colWrap.items.get(2).y);

    // Wrapping against maxInnerMainSize when definiteInnerMainSize is null
    final LayoutResult maxWrap = FlexLayoutSolver.solve(
        new ContainerSpec(true, false, true, false, null, null, null, 150, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(item(0, 0, 80, 20, 20), item(0, 0, 80, 20, 20)));
    assertEquals(80, maxWrap.containerInnerWidth);
    assertEquals(40, maxWrap.containerInnerHeight);
    assertEquals(20, maxWrap.items.get(1).y);
  }

  @Test
  void alignContentDistributesMultiLineCrossSpaceAndRespectsSingleLineRule() {
    // 3 lines of height 20 each in 100px tall wrapped container (free cross = 40 -> 30? Let's make height=100, items 20px)
    final List<ItemSpec> threeLines = List.of(
        item(0, 0, 80, null, 20),
        item(0, 0, 80, null, 20),
        item(0, 0, 80, null, 20));

    // STRETCH distributes freeCross=40 across 3 lines (+14, +13, +13 -> heights 34, 33, 33) and stretches auto-cross items
    final LayoutResult stretch = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH),
        threeLines);
    assertEquals(0, stretch.items.get(0).y);
    assertEquals(34, stretch.items.get(0).contentHeight);
    assertEquals(34, stretch.items.get(1).y);
    assertEquals(33, stretch.items.get(1).contentHeight);
    assertEquals(67, stretch.items.get(2).y);
    assertEquals(33, stretch.items.get(2).contentHeight);

    final LayoutResult start = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        threeLines);
    assertEquals(0, start.items.get(0).y);
    assertEquals(20, start.items.get(1).y);
    assertEquals(40, start.items.get(2).y);

    final LayoutResult end = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_END),
        threeLines);
    assertEquals(40, end.items.get(0).y);
    assertEquals(60, end.items.get(1).y);
    assertEquals(80, end.items.get(2).y);

    final LayoutResult center = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.CENTER),
        threeLines);
    assertEquals(20, center.items.get(0).y);
    assertEquals(40, center.items.get(1).y);
    assertEquals(60, center.items.get(2).y);

    final LayoutResult between = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_BETWEEN),
        threeLines);
    assertEquals(0, between.items.get(0).y);
    assertEquals(40, between.items.get(1).y);
    assertEquals(80, between.items.get(2).y);

    // 40px free across 3 lines -> gap 20/3=6.67 before first -> 7, gap 20 between, 7 after last -> y: 7, 40, 73
    final LayoutResult around = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_AROUND),
        threeLines);
    assertEquals(7, around.items.get(0).y);
    assertEquals(40, around.items.get(1).y);
    assertEquals(73, around.items.get(2).y);

    // Single-line (wrap=false) ignores align-content: center
    final LayoutResult singleLine = FlexLayoutSolver.solve(
        new ContainerSpec(true, false, false, false, 100, 100, null, null, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.CENTER),
        List.of(item(0, 0, 50, null, 20)));
    assertEquals(0, singleLine.items.get(0).y);

    // Multi-line (wrap=true) with 1 line obeys align-content: center
    final LayoutResult wrapSingleLine = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.CENTER),
        List.of(item(0, 0, 50, null, 20)));
    assertEquals(40, wrapSingleLine.items.get(0).y);

    // Overflow cross space (3 lines * 40px = 120px in 100px -> remainingCross = -20)
    final List<ItemSpec> overflowLines = List.of(
        item(0, 0, 80, null, 40),
        item(0, 0, 80, null, 40),
        item(0, 0, 80, null, 40));
    final LayoutResult overflowBetween = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_BETWEEN),
        overflowLines);
    assertEquals(0, overflowBetween.items.get(0).y);
    final LayoutResult overflowAround = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_AROUND),
        overflowLines);
    assertEquals(-10, overflowAround.items.get(0).y);
    final LayoutResult overflowStretch = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.STRETCH),
        overflowLines);
    assertEquals(0, overflowStretch.items.get(0).y);
  }

  @Test
  void reverseDirectionsMirrorRowColumnAndWrapAxes() {
    final List<ItemSpec> twoItems = List.of(item(0, 0, 60, 30, 30), item(0, 0, 80, 40, 40));

    // row-reverse: item 0 starts at 200-60=140, item 1 starts at 200-(60+80)=60
    final LayoutResult rowRev = FlexLayoutSolver.solve(
        new ContainerSpec(true, true, false, false, 200, 100, null, null, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.STRETCH),
        twoItems);
    assertEquals(140, rowRev.items.get(0).x);
    assertEquals(60, rowRev.items.get(1).x);

    // column-reverse: item 0 at y=140, item 1 at y=60
    final LayoutResult colRev = FlexLayoutSolver.solve(
        new ContainerSpec(false, true, false, false, 200, 100, null, null, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.STRETCH),
        twoItems);
    assertEquals(140, colRev.items.get(0).y);
    assertEquals(60, colRev.items.get(1).y);

    // wrap-reverse in row (2 lines: [80, 30] on line 1, [80, 40] on line 2, container 100x100, align-content: flex-start)
    final LayoutResult wrapRev = FlexLayoutSolver.solve(
        wrappedContainer(true, false, true, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(item(0, 0, 80, 30, 30), item(0, 0, 80, 40, 40)));
    // Line 1 at cross-start -> bottom (100 - 30 = 70), line 2 above it (100 - (30 + 40) = 30)
    assertEquals(0, wrapRev.items.get(0).x);
    assertEquals(70, wrapRev.items.get(0).y);
    assertEquals(0, wrapRev.items.get(1).x);
    assertEquals(30, wrapRev.items.get(1).y);

    // row-reverse + wrap-reverse
    final LayoutResult bothRowRev = FlexLayoutSolver.solve(
        wrappedContainer(true, true, true, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(item(0, 0, 60, 30, 30), item(0, 0, 80, 40, 40)));
    assertEquals(40, bothRowRev.items.get(0).x);
    assertEquals(70, bothRowRev.items.get(0).y);
    assertEquals(20, bothRowRev.items.get(1).x);
    assertEquals(30, bothRowRev.items.get(1).y);

    // column-reverse + wrap-reverse
    final LayoutResult bothColRev = FlexLayoutSolver.solve(
        wrappedContainer(false, true, true, 100, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(item(0, 0, 60, 30, 30), item(0, 0, 80, 40, 40)));
    assertEquals(70, bothColRev.items.get(0).x); // cross start = right (100 - 30)
    assertEquals(40, bothColRev.items.get(0).y); // main start = bottom (100 - 60)
    assertEquals(30, bothColRev.items.get(1).x);
    assertEquals(20, bothColRev.items.get(1).y);
  }

  @Test
  void mainAxisAutoMarginsDivideSpaceDisableJustifyPerLineAndHandleReverseAndOverflow() {
    // Push-to-end: [50] [50 (mainStartAuto)] [40] in 200 -> free = 60 -> item0@0, item1@110, item2@160
    final LayoutResult pushEnd = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_BETWEEN, AlignItems.FLEX_START),
        List.of(
            item(0, 0, 50, 20, 20),
            autoMarginItem(50, 20, 20, true, false, false, false, AlignSelf.AUTO),
            item(0, 0, 40, 20, 20)));
    assertEquals(0, pushEnd.items.get(0).x);
    assertEquals(110, pushEnd.items.get(1).x);
    assertEquals(160, pushEnd.items.get(2).x);

    // Multiple auto margins split with remainder: free=10 across 3 auto margins -> 4, 3, 3
    final LayoutResult splitAuto = FlexLayoutSolver.solve(
        rowContainer(100, 40, JustifyContent.CENTER, AlignItems.FLEX_START),
        List.of(
            autoMarginItem(45, 20, 20, true, true, false, false, AlignSelf.AUTO),
            autoMarginItem(45, 20, 20, true, false, false, false, AlignSelf.AUTO)));
    // add0Start = 4, add0End = 3, add1Start = 3 -> item0 at 4, item1 at 4+45+3+3 = 55 (ends at 100)
    assertEquals(4, splitAuto.items.get(0).x);
    assertEquals(55, splitAuto.items.get(1).x);

    // Line 1 has auto margin (ignores justify: CENTER); Line 2 has no auto margins (still uses justify: CENTER)
    final LayoutResult perLine = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 200, 80, JustifyContent.CENTER, AlignItems.FLEX_START, AlignContent.FLEX_START),
        List.of(
            autoMarginItem(120, 20, 20, false, true, false, false, AlignSelf.AUTO),
            item(0, 0, 120, 20, 20)));
    assertEquals(0, perLine.items.get(0).x); // endAuto pushes free space to right, box stays at 0
    assertEquals(40, perLine.items.get(1).x); // centered in 200px

    // Negative free space (flex-shrink: 0): auto margins compute to 0 and justify-content applies
    final LayoutResult overflow = FlexLayoutSolver.solve(
        rowContainer(100, 40, JustifyContent.CENTER, AlignItems.FLEX_START),
        List.of(new ItemSpec(0, 0, 120, null, null, 20, 20, null, null,
            0, 0, 0, 0, 0, 0, AlignSelf.AUTO, true, false, false, false)));
    assertEquals(-10, overflow.items.get(0).x);

    // row-reverse with mainStartAuto pushes toward physical left
    final LayoutResult revAuto = FlexLayoutSolver.solve(
        new ContainerSpec(true, true, false, false, 200, 40, null, null, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.STRETCH),
        List.of(autoMarginItem(60, 20, 20, true, false, false, false, AlignSelf.AUTO)));
    assertEquals(0, revAuto.items.get(0).x);
  }

  @Test
  void crossAxisAutoMarginsCenterDisableStretchAndOverrideAlignSelf() {
    // Both cross auto margins center item and disable STRETCH
    final LayoutResult bothAuto = FlexLayoutSolver.solve(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(autoMarginItem(50, null, 20, false, false, true, true, AlignSelf.STRETCH)));
    assertEquals(20, bothAuto.items.get(0).contentHeight);
    assertEquals(40, bothAuto.items.get(0).y);

    // Start auto overrides AlignSelf.FLEX_START and pushes to bottom
    final LayoutResult startAuto = FlexLayoutSolver.solve(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START),
        List.of(autoMarginItem(50, null, 20, false, false, true, false, AlignSelf.FLEX_START)));
    assertEquals(80, startAuto.items.get(0).y);

    // End auto overrides AlignSelf.FLEX_END and pins to top
    final LayoutResult endAuto = FlexLayoutSolver.solve(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.FLEX_END),
        List.of(autoMarginItem(50, null, 20, false, false, false, true, AlignSelf.FLEX_END)));
    assertEquals(0, endAuto.items.get(0).y);

    // wrap-reverse with crossStartAuto (flow bottom -> pushes away from bottom toward top=0)
    final LayoutResult wrapRevAuto = FlexLayoutSolver.solve(
        wrappedContainer(true, false, true, 200, 100, JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH),
        List.of(autoMarginItem(50, null, 20, false, false, true, false, AlignSelf.AUTO)));
    assertEquals(20, wrapRevAuto.items.get(0).contentHeight);
    assertEquals(0, wrapRevAuto.items.get(0).y);

    // Overflow in cross axis under wrap-reverse pins block-start at y=0
    final LayoutResult wrapRevOverflow = FlexLayoutSolver.solve(
        new ContainerSpec(true, false, false, true, 200, 50, null, null, null, null,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH),
        List.of(autoMarginItem(50, null, 80, false, false, true, true, AlignSelf.AUTO)));
    assertEquals(0, wrapRevOverflow.items.get(0).y);
  }

  @Test
  void automaticMinMainSizeFollowsSpecClampingRules() {
    // Content suggestion only (specifiedMainSize == null)
    assertEquals(80, FlexLayoutSolver.resolveAutomaticMinMainSize(80, null, null));
    assertEquals(0, FlexLayoutSolver.resolveAutomaticMinMainSize(-10, null, null));

    // Clamped by maxMainSize when specifiedMainSize == null
    assertEquals(50, FlexLayoutSolver.resolveAutomaticMinMainSize(80, null, 50));

    // SpecifiedMainSize smaller than min-content clamps down
    assertEquals(40, FlexLayoutSolver.resolveAutomaticMinMainSize(80, 40, null));
    // SpecifiedMainSize larger than min-content keeps min-content
    assertEquals(80, FlexLayoutSolver.resolveAutomaticMinMainSize(80, 200, null));

    // Combined specifiedMainSize and maxMainSize: min(content, specified, max)
    assertEquals(30, FlexLayoutSolver.resolveAutomaticMinMainSize(80, 50, 30));
    assertEquals(50, FlexLayoutSolver.resolveAutomaticMinMainSize(80, 50, 70));
    assertEquals(40, FlexLayoutSolver.resolveAutomaticMinMainSize(40, 80, 60));

    // End-to-end resolveMainSizes with automatic min size (flex: 1 -> flexBaseSize = 0):
    // 1. Growing: item 0 has auto min 80, item 1 has auto min 20 in 120px -> 80 and 40?
    // Wait: during grow, base=0, target starts at 60 each; item 0 violates min=80 so freezes at 80, item 1 gets remaining 40.
    final ItemSpec flexGrowFloored = new ItemSpec(1, 1, 0,
        FlexLayoutSolver.resolveAutomaticMinMainSize(80, null, null), null,
        null, 20, null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec flexGrowSmall = new ItemSpec(1, 1, 0,
        FlexLayoutSolver.resolveAutomaticMinMainSize(20, null, null), null,
        null, 20, null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final MainAxisResult growRes = FlexLayoutSolver.resolveMainSizes(
        rowContainer(120, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(flexGrowFloored, flexGrowSmall));
    assertArrayEquals(new int[] { 80, 40 }, growRes.contentMainSizes);

    // 2. Shrinking: two 100px base items in 120px container, first floored at 90 -> [90, 30]
    final ItemSpec shrinkFloored = new ItemSpec(0, 1, 100,
        FlexLayoutSolver.resolveAutomaticMinMainSize(90, null, null), null,
        null, 20, null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec shrinkFree = new ItemSpec(0, 1, 100, 0, null,
        null, 20, null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final MainAxisResult shrinkRes = FlexLayoutSolver.resolveMainSizes(
        rowContainer(120, 40, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(shrinkFloored, shrinkFree));
    assertArrayEquals(new int[] { 90, 30 }, shrinkRes.contentMainSizes);

    // 3. Wrapping: hypotheticalMain = clamp(0, minMain=80, max) = 80 -> two 80px items wrap in 120px container
    final MainAxisResult wrapRes = FlexLayoutSolver.resolveMainSizes(
        wrappedContainer(true, false, false, 120, null, JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.FLEX_START),
        List.of(flexGrowFloored, flexGrowFloored));
    assertEquals(2, wrapRes.lines.size());
    assertArrayEquals(new int[] { 120, 120 }, wrapRes.contentMainSizes);
  }

  @Test
  void minContentMainSizeOfFlexContainerRespectsWrapAndFlexShrink() {
    assertEquals(0, FlexLayoutSolver.resolveMinContentMainSize(
        rowContainer(null, null, JustifyContent.FLEX_START, AlignItems.STRETCH),
        Collections.emptyList()));
    assertEquals(50, FlexLayoutSolver.resolveMinContentMainSize(
        new ContainerSpec(true, null, null, 50, 100, null, null, JustifyContent.FLEX_START, AlignItems.STRETCH),
        Collections.emptyList()));

    // nowrap: shrinkable item uses minMain (40), non-shrinkable item uses hypotheticalMain (100) + outer extras
    final ItemSpec shrinkable = new ItemSpec(1, 1, 120, 40, null, null, 20, null, null,
        6, 0, 4, 0, 0, 0, AlignSelf.AUTO); // outerExtra = 10 -> 40 + 10 = 50
    final ItemSpec nonShrinkable = new ItemSpec(0, 0, 100, 20, null, null, 20, null, null,
        0, 0, 5, 5, 0, 0, AlignSelf.AUTO); // outerExtra = 10 -> 100 + 10 = 110
    assertEquals(160, FlexLayoutSolver.resolveMinContentMainSize(
        rowContainer(null, null, JustifyContent.FLEX_START, AlignItems.STRETCH),
        List.of(shrinkable, nonShrinkable)));

    // wrap: takes max contribution across items
    assertEquals(110, FlexLayoutSolver.resolveMinContentMainSize(
        wrappedContainer(true, false, false, null, null, JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.FLEX_START),
        List.of(shrinkable, nonShrinkable)));

    // container min/max clamping
    assertEquals(120, FlexLayoutSolver.resolveMinContentMainSize(
        new ContainerSpec(true, false, false, false, null, null, 80, 120, null, null,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH),
        List.of(shrinkable, nonShrinkable)));
  }

  private static ItemSpec baselineItem(final int baseSize, final Integer definiteCross, final int measuredCross,
      final Integer baselineOffset) {
    return new ItemSpec(0, 1, baseSize, null, null, definiteCross, measuredCross,
        null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO,
        false, false, false, false, baselineOffset);
  }

  private static ItemSpec baselineItemWithSelf(final int baseSize, final Integer definiteCross, final int measuredCross,
      final AlignSelf alignSelf, final Integer baselineOffset) {
    return new ItemSpec(0, 1, baseSize, null, null, definiteCross, measuredCross,
        null, null, 0, 0, 0, 0, 0, 0, alignSelf,
        false, false, false, false, baselineOffset);
  }

  @Test
  void baselineAlignmentSharesAscentDescentAndExpandsLineCrossSize() {
    // Item 0: height 30, baseline at 25 (ascent 25, descent 5)
    // Item 1: height 40, baseline at 10 (ascent 10, descent 30)
    // Combined line cross size = maxAscent(25) + maxDescent(30) = 55 (> max single height 40)
    final ItemSpec highBaseline = baselineItem(50, 30, 30, 25);
    final ItemSpec deepDescent = baselineItem(50, 40, 40, 10);
    final ItemSpec nullFallback = baselineItem(50, 18, 18, null); // synthesized at bottom = 18

    final LayoutResult res = FlexLayoutSolver.solve(
        rowContainer(300, null, JustifyContent.FLEX_START, AlignItems.BASELINE),
        List.of(highBaseline, deepDescent, nullFallback));

    assertEquals(55, res.containerInnerHeight);
    assertEquals(0, res.items.get(0).y);   // 25 - 25 = 0
    assertEquals(15, res.items.get(1).y);  // 25 - 10 = 15
    assertEquals(7, res.items.get(2).y);   // 25 - 18 = 7 (bottom = 7 + 18 = 25)
  }

  @Test
  void baselineAlignmentHandlesMixedAlignSelfDefiniteCrossAndColumnFallback() {
    // Line has baseline items (ascent 20, descent 10 -> span 30) plus stretch and flex-end items
    final ItemSpec bl1 = baselineItem(40, null, 25, 12);
    final ItemSpec bl2 = baselineItem(40, null, 30, 20);
    final ItemSpec stretched = new ItemSpec(0, 1, 40, null, null, null, 15, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.STRETCH);
    final ItemSpec endItem = new ItemSpec(0, 1, 40, null, null, null, 14, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.FLEX_END);
    final ItemSpec tallerCenter = new ItemSpec(0, 1, 40, null, null, null, 50, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.CENTER);

    // Case A: baseline group defines line height (30)
    final LayoutResult baselineTallest = FlexLayoutSolver.solve(
        rowContainer(300, null, JustifyContent.FLEX_START, AlignItems.BASELINE),
        List.of(bl1, bl2, stretched, endItem));
    assertEquals(33, baselineTallest.containerInnerHeight); // maxAscent=20, maxDescent=max(25-12=13, 30-20=10)=13 -> 33
    assertEquals(8, baselineTallest.items.get(0).y);        // 20 - 12 = 8 -> 8 + 12 = 20
    assertEquals(0, baselineTallest.items.get(1).y);        // 20 - 20 = 0 -> 0 + 20 = 20
    assertEquals(0, baselineTallest.items.get(2).y);
    assertEquals(33, baselineTallest.items.get(2).outerHeight);
    assertEquals(19, baselineTallest.items.get(3).y);       // 33 - 14 = 19

    // Case B: non-baseline item taller (50) + definite container cross (60)
    final LayoutResult tallerCenterRes = FlexLayoutSolver.solve(
        rowContainer(300, 60, JustifyContent.FLEX_START, AlignItems.BASELINE),
        List.of(bl1, bl2, tallerCenter, stretched));
    assertEquals(60, tallerCenterRes.containerInnerHeight);
    assertEquals(8, tallerCenterRes.items.get(0).y);
    assertEquals(0, tallerCenterRes.items.get(1).y);
    assertEquals(5, tallerCenterRes.items.get(2).y);        // (60 - 50) / 2 = 5
    assertEquals(60, tallerCenterRes.items.get(3).outerHeight);

    // Column container: baseline falls back to flex-start; auto cross margin overrides baseline
    final ItemSpec colItem1 = baselineItem(30, 40, 40, 10);
    final ItemSpec colItem2 = baselineItem(30, 40, 40, 30);
    final LayoutResult colRes = FlexLayoutSolver.solve(
        columnContainer(200, 100, JustifyContent.FLEX_START, AlignItems.BASELINE),
        List.of(colItem1, colItem2));
    assertEquals(0, colRes.items.get(0).x);
    assertEquals(0, colRes.items.get(1).x);

    final ItemSpec autoCrossItem = new ItemSpec(0, 1, 50, null, null, 20, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.BASELINE, false, false, true, false, 15);
    final LayoutResult autoRes = FlexLayoutSolver.solve(
        rowContainer(200, 60, JustifyContent.FLEX_START, AlignItems.BASELINE),
        List.of(bl2, autoCrossItem));
    assertEquals(0, autoRes.items.get(0).y);
    assertEquals(40, autoRes.items.get(1).y); // margin-top: auto pushes to bottom (60 - 20)
  }

  @Test
  void baselineAlignmentSupportsWrapWrapReverseAndNegativeBaselineOffset() {
    // Line 1: items of width 60 each in 130px container -> [item0, item1] on line 1, [item2, item3] on line 2
    final ItemSpec l1a = baselineItem(60, 20, 20, 15);
    final ItemSpec l1b = baselineItem(60, 24, 24, 8);  // line1 maxAscent=15, maxDescent=16 -> lineCross=31
    final ItemSpec l2a = baselineItem(60, 30, 30, 25);
    final ItemSpec l2b = baselineItem(60, 20, 20, 10); // line2 maxAscent=25, maxDescent=10 -> lineCross=35

    final LayoutResult wrapRes = FlexLayoutSolver.solve(
        wrappedContainer(true, false, false, 130, null, JustifyContent.FLEX_START, AlignItems.BASELINE,
            AlignContent.FLEX_START),
        List.of(l1a, l1b, l2a, l2b));
    assertEquals(66, wrapRes.containerInnerHeight);
    assertEquals(0, wrapRes.items.get(0).y);
    assertEquals(7, wrapRes.items.get(1).y);
    assertEquals(31, wrapRes.items.get(2).y);
    assertEquals(46, wrapRes.items.get(3).y); // 31 + (25 - 10) = 46

    // wrap-reverse: physical cross-start is bottom, so items align to the physical bottom-most baseline on each line
    final LayoutResult wrapRevRes = FlexLayoutSolver.solve(
        wrappedContainer(true, false, true, 130, null, JustifyContent.FLEX_START, AlignItems.BASELINE,
            AlignContent.FLEX_START),
        List.of(l1a, l1b, l2a, l2b));
    assertEquals(66, wrapRevRes.containerInnerHeight);
    // Line 1 occupies physical y in [35, 66); l1a has descent 20-15=5, l1b has descent 24-8=16 -> maxFromBottom=16
    // l1a bottom = 66 - (16 - 5) = 55 -> y = 35 -> baseline = 35 + 15 = 50
    // l1b bottom = 66 - (16 - 16) = 66 -> y = 42 -> baseline = 42 + 8 = 50
    assertEquals(wrapRevRes.items.get(0).y + 15, wrapRevRes.items.get(1).y + 8);
    assertEquals(wrapRevRes.items.get(2).y + 25, wrapRevRes.items.get(3).y + 10);

    // Negative baselineOffset (e.g. negative top margin): -5 and +15 -> maxAscent=15, shift for -5 is 20
    final ItemSpec negBl = baselineItemWithSelf(50, 20, 20, AlignSelf.BASELINE, -5);
    final ItemSpec posBl = baselineItemWithSelf(50, 30, 30, AlignSelf.BASELINE, 15);
    final LayoutResult negRes = FlexLayoutSolver.solve(
        rowContainer(200, null, JustifyContent.FLEX_START, AlignItems.FLEX_START),
        List.of(negBl, posBl));
    assertEquals(20, negRes.items.get(0).y);
    assertEquals(0, negRes.items.get(1).y);
    assertEquals(40, negRes.containerInnerHeight); // max(15 + 25, 15 + 15) = 40
  }

  @Test
  void maxContentAndShrinkToFitMainSizeFollowIntrinsicSizingRules() {
    // Empty container with and without min/max constraints
    final ContainerSpec emptyNoBounds = rowContainer(null, null, JustifyContent.FLEX_START, AlignItems.STRETCH);
    assertEquals(0, FlexLayoutSolver.resolveMaxContentMainSize(emptyNoBounds, Collections.emptyList()));
    assertEquals(0, FlexLayoutSolver.resolveShrinkToFitMainSize(emptyNoBounds, Collections.emptyList(), 200));

    final ContainerSpec emptyWithMinMax = new ContainerSpec(true, false, false, false, null, null,
        60, 120, null, null, JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH);
    assertEquals(60, FlexLayoutSolver.resolveMaxContentMainSize(emptyWithMinMax, Collections.emptyList()));
    assertEquals(60, FlexLayoutSolver.resolveShrinkToFitMainSize(emptyWithMinMax, Collections.emptyList(), 200));

    // resolveMaxContentMainSize sums all items even when wrap=true (does not break lines)
    final ItemSpec a = new ItemSpec(0, 1, 80, 30, null, null, 20, null, null,
        4, 0, 6, 0, 0, 0, AlignSelf.AUTO); // outerExtra=10, hypo=80 -> 90, min=40
    final ItemSpec b = new ItemSpec(0, 1, 60, 40, null, null, 20, null, null,
        0, 0, 5, 5, 0, 0, AlignSelf.AUTO); // outerExtra=10, hypo=60 -> 70, min=50
    final ContainerSpec nowrapSpec = rowContainer(null, null, JustifyContent.FLEX_START, AlignItems.STRETCH);
    final ContainerSpec wrapSpec = wrappedContainer(true, false, false, null, null,
        JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.FLEX_START);
    assertEquals(160, FlexLayoutSolver.resolveMaxContentMainSize(nowrapSpec, List.of(a, b)));
    assertEquals(160, FlexLayoutSolver.resolveMaxContentMainSize(wrapSpec, List.of(a, b)));

    // itemMaxContentMainSizes with equal flex-grow=1 (base=0, content=[90, 40]): max fraction = 90 -> 90 + 90 = 180
    final ItemSpec g1 = item(1, 1, 0, null, 20);
    final ItemSpec g2 = item(1, 1, 0, null, 20);
    assertEquals(180, FlexLayoutSolver.resolveMaxContentMainSize(nowrapSpec, List.of(g1, g2), new int[] { 90, 40 }));

    // Weighted flex-grow 2:1 (base=0, content=[80, 50]): fractions 40 vs 50 -> maxFraction = 50 -> 100 + 50 = 150
    final ItemSpec w1 = item(2, 1, 0, null, 20);
    final ItemSpec w2 = item(1, 1, 0, null, 20);
    assertEquals(150, FlexLayoutSolver.resolveMaxContentMainSize(nowrapSpec, List.of(w1, w2), new int[] { 80, 50 }));

    // Clamped by maxMainSize (fraction=60/1=60 -> 60 + 60) and non-growing flexGrow=0 (base=30) -> 150
    final ItemSpec cappedGrow = new ItemSpec(1, 1, 0, null, 60, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec nonGrow = item(0, 1, 30, null, 20);
    assertEquals(150, FlexLayoutSolver.resolveMaxContentMainSize(
        nowrapSpec, List.of(cappedGrow, g2, nonGrow), new int[] { 100, 40, 80 }));

    // resolveShrinkToFitSize across all three regimes and min/max clamping (including min > max)
    assertEquals(160, FlexLayoutSolver.resolveShrinkToFitSize(90, 160, 300, null, null)); // max <= avail
    assertEquals(120, FlexLayoutSolver.resolveShrinkToFitSize(90, 160, 120, null, null)); // min <= avail < max
    assertEquals(90, FlexLayoutSolver.resolveShrinkToFitSize(90, 160, 50, null, null));   // avail < min
    assertEquals(140, FlexLayoutSolver.resolveShrinkToFitSize(90, 160, 300, 100, 140));
    assertEquals(130, FlexLayoutSolver.resolveShrinkToFitSize(90, 160, 50, 130, 110));    // min > max -> min wins

    // resolveShrinkToFitMainSize for nowrap vs wrap (minContent differs: 90 vs max(40,50)=50? Wait: 30+10=40, 40+10=50 -> nowrap min=90, wrap min=50)
    assertEquals(160, FlexLayoutSolver.resolveShrinkToFitMainSize(nowrapSpec, List.of(a, b), 300));
    assertEquals(110, FlexLayoutSolver.resolveShrinkToFitMainSize(nowrapSpec, List.of(a, b), 110));
    assertEquals(90, FlexLayoutSolver.resolveShrinkToFitMainSize(nowrapSpec, List.of(a, b), 60));
    assertEquals(60, FlexLayoutSolver.resolveShrinkToFitMainSize(wrapSpec, List.of(a, b), 60));
    assertEquals(50, FlexLayoutSolver.resolveShrinkToFitMainSize(wrapSpec, List.of(a, b), 30));
  }

  @Test
  void computeAbsoluteStaticPositionCoversAxesJustifyAlignAndReverse() {
    // Row direction: all JustifyContent values and AlignSelf/AlignItems
    assertEquals(0, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.FLEX_START),
        200, 100, 40, 20, AlignSelf.AUTO).x());
    assertEquals(160, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.FLEX_END, AlignItems.FLEX_START),
        200, 100, 40, 20, AlignSelf.AUTO).x());
    assertEquals(80, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.CENTER, AlignItems.FLEX_START),
        200, 100, 40, 20, AlignSelf.AUTO).x());
    assertEquals(0, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.SPACE_BETWEEN, AlignItems.FLEX_START),
        200, 100, 40, 20, AlignSelf.AUTO).x());
    assertEquals(80, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.SPACE_AROUND, AlignItems.FLEX_START),
        200, 100, 40, 20, AlignSelf.AUTO).x());

    assertEquals(0, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.STRETCH),
        200, 100, 40, 20, AlignSelf.AUTO).y());
    assertEquals(0, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.BASELINE),
        200, 100, 40, 20, AlignSelf.AUTO).y());
    assertEquals(40, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.CENTER),
        200, 100, 40, 20, AlignSelf.AUTO).y());
    assertEquals(80, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.FLEX_START, AlignItems.FLEX_END),
        200, 100, 40, 20, AlignSelf.AUTO).y());

    // AlignSelf overrides AlignItems
    final StaticPosition selfOverride = FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.CENTER, AlignItems.FLEX_START),
        200, 100, 40, 20, AlignSelf.FLEX_END);
    assertEquals(80, selfOverride.x());
    assertEquals(80, selfOverride.y());

    // Column direction
    final StaticPosition colCenterEnd = FlexLayoutSolver.computeAbsoluteStaticPosition(
        columnContainer(100, 200, JustifyContent.FLEX_END, AlignItems.CENTER),
        200, 100, 40, 20, AlignSelf.AUTO);
    assertEquals(80, colCenterEnd.x());
    assertEquals(80, colCenterEnd.y());

    // row-reverse + wrap-reverse mirrors both axes
    final ContainerSpec rowRevWrapRev = wrappedContainer(true, true, true, 200, 100,
        JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START);
    final StaticPosition revPos = FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowRevWrapRev, 200, 100, 40, 20, AlignSelf.AUTO);
    assertEquals(160, revPos.x());
    assertEquals(80, revPos.y());

    // column-reverse + wrap-reverse
    final ContainerSpec colRevWrapRev = wrappedContainer(false, true, true, 100, 200,
        JustifyContent.FLEX_END, AlignItems.FLEX_START, AlignContent.FLEX_START);
    final StaticPosition colRevPos = FlexLayoutSolver.computeAbsoluteStaticPosition(
        colRevWrapRev, 200, 100, 40, 20, AlignSelf.AUTO);
    assertEquals(160, colRevPos.x());
    assertEquals(0, colRevPos.y());

    // Overflowing child (childSize > containerSize)
    final StaticPosition overflowEnd = FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(100, 50, JustifyContent.FLEX_END, AlignItems.FLEX_END),
        100, 50, 140, 80, AlignSelf.AUTO);
    assertEquals(-40, overflowEnd.x());
    assertEquals(-30, overflowEnd.y());
  }

  private static ContainerSpec gapContainer(final boolean isRow, final boolean mainReverse,
      final boolean wrap, final boolean crossReverse,
      final Integer mainSize, final Integer crossSize,
      final JustifyContent justify, final AlignItems align, final AlignContent alignContent,
      final int mainGap, final int crossGap) {
    return new ContainerSpec(isRow, mainReverse, wrap, crossReverse, mainSize, crossSize,
        null, null, null, null, justify, align, alignContent, mainGap, crossGap);
  }

  @Test
  void mainGapAndCrossGapAffectSizingWrappingAutoMarginsAndReverseAxes() {
    // Indefinite row & column containers include gaps
    final LayoutResult indefRow = FlexLayoutSolver.solve(
        gapContainer(true, false, false, false, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.STRETCH, 10, 0),
        List.of(item(0, 0, 40, 20, 20), item(0, 0, 50, 20, 20), item(0, 0, 60, 20, 20)));
    assertEquals(170, indefRow.containerInnerWidth); // 40+50+60 + 2*10
    assertEquals(0, indefRow.items.get(0).x);
    assertEquals(50, indefRow.items.get(1).x);
    assertEquals(110, indefRow.items.get(2).x);

    final LayoutResult indefCol = FlexLayoutSolver.solve(
        gapContainer(false, false, false, false, null, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.STRETCH, 12, 0),
        List.of(item(0, 0, 30, 50, 50), item(0, 0, 40, 50, 50)));
    assertEquals(82, indefCol.containerInnerHeight); // 30+40+12
    assertEquals(0, indefCol.items.get(0).y);
    assertEquals(42, indefCol.items.get(1).y);

    // flex-grow subtracts line gaps first: 200 - 2*10 = 180 / 3 = 60 each
    final LayoutResult grow = FlexLayoutSolver.solve(
        gapContainer(true, false, false, false, 200, 40,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 10, 0),
        List.of(item(1, 1, 0, null, 20), item(1, 1, 0, null, 20), item(1, 1, 0, null, 20)));
    assertEquals(60, grow.items.get(0).contentWidth);
    assertEquals(70, grow.items.get(1).x);
    assertEquals(60, grow.items.get(1).contentWidth);
    assertEquals(140, grow.items.get(2).x);
    assertEquals(60, grow.items.get(2).contentWidth);

    // sumFlexFactors < 1 with mainGap: available = 200 - 20 = 180, base sum = 100 -> initialFree = 80 * 0.5 = 40
    final MainAxisResult partialGrow = FlexLayoutSolver.resolveMainSizes(
        gapContainer(true, false, false, false, 200, 40,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 20, 0),
        List.of(item(0.25, 1, 50, null, 20), item(0.25, 1, 50, null, 20)));
    assertArrayEquals(new int[] { 70, 70 }, partialGrow.contentMainSizes);

    // flex-shrink with mainGap: 2x80 in 140px with 20px gap -> available = 120, overflow = 40 -> 60 each
    final MainAxisResult shrink = FlexLayoutSolver.resolveMainSizes(
        gapContainer(true, false, false, false, 140, 40,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 20, 0),
        List.of(item(0, 1, 80, null, 20), item(0, 1, 80, null, 20)));
    assertArrayEquals(new int[] { 60, 60 }, shrink.contentMainSizes);

    // lineGaps > containerMain: availableMain is negative (50 - 60 = -10) and drives shrinking to 0
    final MainAxisResult gapsExceedContainer = FlexLayoutSolver.resolveMainSizes(
        gapContainer(true, false, false, false, 50, 40,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 60, 0),
        List.of(item(0, 1, 30, null, 20), item(0, 1, 30, null, 20)));
    assertArrayEquals(new int[] { 0, 0 }, gapsExceedContainer.contentMainSizes);

    // Wrapping boundary triggered specifically by mainGap: 80 + 80 = 160 fits, 80 + 10 + 80 = 170 wraps
    final LayoutResult wrapGap = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 160, null,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START, 10, 15),
        List.of(item(0, 0, 80, 20, 20), item(0, 0, 80, 25, 25), item(0, 0, 50, 30, 30)));
    assertEquals(160, wrapGap.containerInnerWidth);
    assertEquals(65, wrapGap.containerInnerHeight); // line1=20 + crossGap=15 + line2=30
    assertEquals(0, wrapGap.items.get(0).y);
    assertEquals(35, wrapGap.items.get(1).y);
    assertEquals(0, wrapGap.items.get(1).x);
    assertEquals(90, wrapGap.items.get(2).x); // item1=80 + mainGap=10
    assertEquals(35, wrapGap.items.get(2).y);

    // margin: auto divides remaining space after subtracting mainGap
    final LayoutResult autoGap = FlexLayoutSolver.solve(
        gapContainer(true, false, false, false, 200, 40,
            JustifyContent.SPACE_BETWEEN, AlignItems.FLEX_START, AlignContent.STRETCH, 10, 0),
        List.of(item(0, 0, 50, 20, 20),
            autoMarginItem(50, 20, 20, true, false, false, false, AlignSelf.AUTO)));
    // remaining = 200 - 100 - 10 = 90 -> item0@0, item1@0+50+10+90=150
    assertEquals(0, autoGap.items.get(0).x);
    assertEquals(150, autoGap.items.get(1).x);

    // Reverse directions with gaps
    final LayoutResult rowRevGap = FlexLayoutSolver.solve(
        gapContainer(true, true, true, true, 160, 100,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_START, 10, 12),
        List.of(item(0, 0, 60, 20, 20), item(0, 0, 60, 20, 20), item(0, 0, 80, 30, 30)));
    // line1: [60, 60] at bottom (y=80), item0 x=100, item1 x=30 (gap=10)
    // line2: [80] above line1 minus crossGap=12 (y=80-12-30=38), x=80
    assertEquals(100, rowRevGap.items.get(0).x);
    assertEquals(80, rowRevGap.items.get(0).y);
    assertEquals(30, rowRevGap.items.get(1).x);
    assertEquals(80, rowRevGap.items.get(1).y);
    assertEquals(80, rowRevGap.items.get(2).x);
    assertEquals(38, rowRevGap.items.get(2).y);
  }

  @Test
  void alignContentDistributesFreeSpaceAfterCrossGap() {
    final List<ItemSpec> threeLines = List.of(
        item(0, 0, 80, null, 20),
        item(0, 0, 80, null, 20),
        item(0, 0, 80, null, 20));
    // 3 lines * 20px + 2 * 10px crossGap = 80px used in 140px -> remainingCross = 60

    final LayoutResult stretch = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 100, 140,
            JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 0, 10),
        threeLines);
    // +20 per line -> heights 40, 40, 40; y: 0, 50, 100
    assertEquals(40, stretch.items.get(0).contentHeight);
    assertEquals(0, stretch.items.get(0).y);
    assertEquals(50, stretch.items.get(1).y);
    assertEquals(100, stretch.items.get(2).y);

    final LayoutResult end = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 100, 140,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.FLEX_END, 0, 10),
        threeLines);
    assertEquals(60, end.items.get(0).y);
    assertEquals(90, end.items.get(1).y);
    assertEquals(120, end.items.get(2).y);

    final LayoutResult center = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 100, 140,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.CENTER, 0, 10),
        threeLines);
    assertEquals(30, center.items.get(0).y);
    assertEquals(60, center.items.get(1).y);
    assertEquals(90, center.items.get(2).y);

    final LayoutResult between = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 100, 140,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_BETWEEN, 0, 10),
        threeLines);
    assertEquals(0, between.items.get(0).y);
    assertEquals(60, between.items.get(1).y);
    assertEquals(120, between.items.get(2).y);

    final LayoutResult around = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 100, 140,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_AROUND, 0, 10),
        threeLines);
    // 60 free across 3 lines -> 10 before, 20+10=30 gap between, 10 after -> y: 10, 60, 110
    assertEquals(10, around.items.get(0).y);
    assertEquals(60, around.items.get(1).y);
    assertEquals(110, around.items.get(2).y);

    final LayoutResult evenly = FlexLayoutSolver.solve(
        gapContainer(true, false, true, false, 100, 140,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.SPACE_EVENLY, 0, 10),
        threeLines);
    // 60 free across 4 slots -> 15 each -> offsets 15, 30, 45 -> y: 15, 60, 105
    assertEquals(15, evenly.items.get(0).y);
    assertEquals(60, evenly.items.get(1).y);
    assertEquals(105, evenly.items.get(2).y);
  }

  @Test
  void intrinsicMainSizeIncludesMainGapRespectingWrap() {
    final ItemSpec a = new ItemSpec(0, 1, 80, 30, null, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ItemSpec b = new ItemSpec(0, 1, 60, 40, null, null, 20, null, null,
        0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
    final ContainerSpec nowrap = gapContainer(true, false, false, false, null, null,
        JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 15, 0);
    final ContainerSpec wrap = gapContainer(true, false, true, false, null, null,
        JustifyContent.FLEX_START, AlignItems.STRETCH, AlignContent.STRETCH, 15, 0);

    // nowrap min = 30 + 40 + 15 = 85; wrap min = max(30, 40) = 40 (no gap)
    assertEquals(85, FlexLayoutSolver.resolveMinContentMainSize(nowrap, List.of(a, b)));
    assertEquals(40, FlexLayoutSolver.resolveMinContentMainSize(wrap, List.of(a, b)));

    // maxContent always sums items + gaps even when wrap=true: 80 + 60 + 15 = 155
    assertEquals(155, FlexLayoutSolver.resolveMaxContentMainSize(nowrap, List.of(a, b)));
    assertEquals(155, FlexLayoutSolver.resolveMaxContentMainSize(wrap, List.of(a, b)));

    assertEquals(155, FlexLayoutSolver.resolveShrinkToFitMainSize(nowrap, List.of(a, b), 300));
    assertEquals(85, FlexLayoutSolver.resolveShrinkToFitMainSize(nowrap, List.of(a, b), 50));
    assertEquals(40, FlexLayoutSolver.resolveShrinkToFitMainSize(wrap, List.of(a, b), 20));
  }

  @Test
  void spaceEvenlyStartAndEndWorkAcrossJustifyAlignAndStaticPosition() {
    final List<ItemSpec> two50 = List.of(item(0, 0, 50, 20, 20), item(0, 0, 50, 20, 20));

    // justify-content: space-evenly (free=100, 3 slots -> 33.33, 66.67 -> x: 33, 117)
    final LayoutResult evenly = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_EVENLY, AlignItems.FLEX_START), two50);
    assertEquals(33, evenly.items.get(0).x);
    assertEquals(117, evenly.items.get(1).x);

    // Single item with space-evenly -> centered
    final LayoutResult singleEvenly = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_EVENLY, AlignItems.FLEX_START),
        List.of(item(0, 0, 50, 20, 20)));
    assertEquals(75, singleEvenly.items.get(0).x);

    // Overflow with space-evenly -> centered (-20)
    final LayoutResult overflowEvenly = FlexLayoutSolver.solve(
        rowContainer(200, 40, JustifyContent.SPACE_EVENLY, AlignItems.FLEX_START),
        List.of(item(0, 0, 120, 20, 20), item(0, 0, 120, 20, 20)));
    assertEquals(-20, overflowEvenly.items.get(0).x);

    // justify-content: start / end stay physical under row-reverse
    final LayoutResult revStart = FlexLayoutSolver.solve(
        new ContainerSpec(true, true, false, false, 200, 40, null, null, null, null,
            JustifyContent.START, AlignItems.FLEX_START, AlignContent.STRETCH),
        List.of(item(0, 0, 50, 20, 20)));
    assertEquals(0, revStart.items.get(0).x);

    final LayoutResult revEnd = FlexLayoutSolver.solve(
        new ContainerSpec(true, true, false, false, 200, 40, null, null, null, null,
            JustifyContent.END, AlignItems.FLEX_START, AlignContent.STRETCH),
        List.of(item(0, 0, 50, 20, 20)));
    assertEquals(150, revEnd.items.get(0).x);

    // align-content: start / end stay physical under wrap-reverse
    final LayoutResult acRevStart = FlexLayoutSolver.solve(
        wrappedContainer(true, false, true, 100, 100,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.START),
        List.of(item(0, 0, 80, 20, 20)));
    assertEquals(0, acRevStart.items.get(0).y);

    final LayoutResult acRevEnd = FlexLayoutSolver.solve(
        wrappedContainer(true, false, true, 100, 100,
            JustifyContent.FLEX_START, AlignItems.FLEX_START, AlignContent.END),
        List.of(item(0, 0, 80, 20, 20)));
    assertEquals(80, acRevEnd.items.get(0).y);

    // align-items / align-self: start / end stay physical under wrap-reverse
    final LayoutResult aiRev = FlexLayoutSolver.solve(
        wrappedContainer(true, false, true, 200, 100,
            JustifyContent.FLEX_START, AlignItems.START, AlignContent.STRETCH),
        List.of(
            item(0, 0, 50, 20, 20),
            new ItemSpec(0, 0, 50, null, null, 20, 20, null, null,
                0, 0, 0, 0, 0, 0, AlignSelf.END)));
    assertEquals(0, aiRev.items.get(0).y);
    assertEquals(80, aiRev.items.get(1).y);

    // computeAbsoluteStaticPosition with SPACE_EVENLY, START, END
    assertEquals(80, FlexLayoutSolver.computeAbsoluteStaticPosition(
        rowContainer(200, 100, JustifyContent.SPACE_EVENLY, AlignItems.CENTER),
        200, 100, 40, 20, AlignSelf.AUTO).x());
    final StaticPosition revStaticStart = FlexLayoutSolver.computeAbsoluteStaticPosition(
        wrappedContainer(true, true, true, 200, 100,
            JustifyContent.START, AlignItems.START, AlignContent.START),
        200, 100, 40, 20, AlignSelf.AUTO);
    assertEquals(0, revStaticStart.x());
    assertEquals(0, revStaticStart.y());
    final StaticPosition revStaticEnd = FlexLayoutSolver.computeAbsoluteStaticPosition(
        wrappedContainer(true, true, true, 200, 100,
            JustifyContent.END, AlignItems.END, AlignContent.START),
        200, 100, 40, 20, AlignSelf.AUTO);
    assertEquals(160, revStaticEnd.x());
    assertEquals(80, revStaticEnd.y());
  }
}
