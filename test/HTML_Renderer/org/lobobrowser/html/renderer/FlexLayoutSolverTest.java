package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.renderer.FlexLayoutSolver.AlignItems;
import org.lobobrowser.html.renderer.FlexLayoutSolver.AlignSelf;
import org.lobobrowser.html.renderer.FlexLayoutSolver.ContainerSpec;
import org.lobobrowser.html.renderer.FlexLayoutSolver.ItemPlacement;
import org.lobobrowser.html.renderer.FlexLayoutSolver.ItemSpec;
import org.lobobrowser.html.renderer.FlexLayoutSolver.JustifyContent;
import org.lobobrowser.html.renderer.FlexLayoutSolver.LayoutResult;
import org.lobobrowser.html.renderer.FlexLayoutSolver.MainAxisResult;

class FlexLayoutSolverTest {

  private static ContainerSpec rowContainer(final Integer mainSize, final Integer crossSize,
      final JustifyContent justify, final AlignItems align) {
    return new ContainerSpec(true, mainSize, crossSize, null, null, null, null, justify, align);
  }

  private static ContainerSpec columnContainer(final Integer mainSize, final Integer crossSize,
      final JustifyContent justify, final AlignItems align) {
    return new ContainerSpec(false, mainSize, crossSize, null, null, null, null, justify, align);
  }

  private static ItemSpec item(final double grow, final double shrink, final int baseSize,
      final Integer definiteCross, final int measuredCross) {
    return new ItemSpec(grow, shrink, baseSize, null, null, definiteCross, measuredCross,
        null, null, 0, 0, 0, 0, 0, 0, AlignSelf.AUTO);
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
}
