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

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.AnonymousNodeImpl;
import org.lobobrowser.html.domimpl.DocumentFragmentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.TextImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.style.BackgroundInfo;
import org.lobobrowser.html.style.BorderInfo;
import org.lobobrowser.html.style.HtmlInsets;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.html.style.RenderStateDelegator;
import org.lobobrowser.html.style.RenderThreadState;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Node;

import cz.vutbr.web.css.CSSProperty;

/**
 * Renderable for CSS {@code display: flex} and {@code display: inline-flex} containers.
 */
class RFlex extends BaseBlockyRenderable {
  private static final ThreadLocal<Boolean> MIN_CONTENT_WIDTH_PASS = ThreadLocal.withInitial(() -> Boolean.FALSE);
  private static final ThreadLocal<Boolean> MIN_CONTENT_HEIGHT_PASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

  private final int listNesting;
  private final HtmlRendererContext rendererContext;
  private final FrameContext frameContext;

  private final List<@NonNull BaseElementRenderable> flexItems = new ArrayList<>();
  private SortedSet<@NonNull PositionedRenderable> positionedRenderables;
  private int otherOrdinal;
  private Integer firstBaselineOffset = null;

  private static final class FlexEntry {
    final @NonNull BaseElementRenderable renderable;
    final int domIndex;

    FlexEntry(final @NonNull BaseElementRenderable renderable, final int domIndex) {
      this.renderable = renderable;
      this.domIndex = domIndex;
    }
  }

  private static final class AbsChild {
    final HTMLElementImpl element;
    final @NonNull BaseElementRenderable renderable;
    final RenderState renderState;
    final int position;
    final int domIndex;

    AbsChild(final HTMLElementImpl element, final @NonNull BaseElementRenderable renderable,
        final RenderState renderState, final int position, final int domIndex) {
      this.element = element;
      this.renderable = renderable;
      this.renderState = renderState;
      this.position = position;
      this.domIndex = domIndex;
    }
  }

  public RFlex(final HTMLElementImpl modelNode, final int listNesting, final UserAgentContext pcontext,
      final HtmlRendererContext rcontext, final FrameContext frameContext, final RenderableContainer container) {
    super(container, modelNode, pcontext);
    this.listNesting = listNesting;
    this.rendererContext = rcontext;
    this.frameContext = frameContext;
  }

  private static final class AnonymousFlexItemNode extends AnonymousNodeImpl {
    AnonymousFlexItemNode(final Node parentNode) {
      super(parentNode);
    }

    @Override
    protected @NonNull RenderState createRenderState(final RenderState prevRenderState) {
      return new RenderStateDelegator(prevRenderState) {
        @Override
        public int getDisplay() {
          return DISPLAY_BLOCK;
        }

        @Override
        public HtmlInsets getMarginInsets() {
          return null;
        }

        @Override
        public HtmlInsets getPaddingInsets() {
          return null;
        }

        @Override
        public BorderInfo getBorderInfo() {
          return null;
        }

        @Override
        public BackgroundInfo getBackgroundInfo() {
          return null;
        }

        @Override
        public Color getBackgroundColor() {
          return null;
        }

        @Override
        public Color getTextBackgroundColor() {
          return null;
        }

        @Override
        public int getPosition() {
          return POSITION_STATIC;
        }

        @Override
        public int getFloat() {
          return FLOAT_NONE;
        }

        @Override
        public int getClear() {
          return LineBreak.NONE;
        }

        @Override
        public int getOverflowX() {
          return OVERFLOW_VISIBLE;
        }

        @Override
        public int getOverflowY() {
          return OVERFLOW_VISIBLE;
        }

        @Override
        public double getFlexGrow() {
          return 0.0;
        }

        @Override
        public double getFlexShrink() {
          return 1.0;
        }

        @Override
        public CSSProperty.FlexBasis getFlexBasisType() {
          return CSSProperty.FlexBasis.AUTO;
        }

        @Override
        public String getFlexBasisValue() {
          return null;
        }

        @Override
        public CSSProperty.AlignSelf getAlignSelf() {
          return CSSProperty.AlignSelf.AUTO;
        }

        @Override
        public int getOrder() {
          return 0;
        }

        @Override
        public CSSProperty.BoxSizing getBoxSizing() {
          return CSSProperty.BoxSizing.CONTENT_BOX;
        }
      };
    }
  }

  @Override
  public void paintShifted(final Graphics g) {
    final RenderState rs = this.modelNode.getRenderState();
    if ((rs != null) && (rs.getVisibility() != RenderState.VISIBILITY_VISIBLE)) {
      return;
    }

    this.prePaint(g);

    final Insets insets = this.getInsetsMarginBorder(false, false);
    final boolean xVisible = (this.overflowX == RenderState.OVERFLOW_NONE) || (this.overflowX == RenderState.OVERFLOW_VISIBLE);
    final boolean yVisible = (this.overflowY == RenderState.OVERFLOW_NONE) || (this.overflowY == RenderState.OVERFLOW_VISIBLE);
    final Graphics paintG;
    if (xVisible && yVisible) {
      paintG = g;
    } else {
      final int clipW = Math.max(0, this.width - insets.left - insets.right);
      final int clipH = Math.max(0, this.height - insets.top - insets.bottom);
      paintG = g.create(insets.left, insets.top, clipW, clipH);
      paintG.translate(-insets.left, -insets.top);
    }

    try {
      final Collection<PositionedRenderable> prs = this.positionedRenderables;
      if (prs != null) {
        for (final PositionedRenderable pr : prs) {
          if (pr.renderable.getZIndex() < 0) {
            pr.paint(paintG);
          }
        }
      }
      for (final BaseElementRenderable item : this.flexItems) {
        if (!item.isDelegated()) {
          item.paintTranslated(paintG);
        }
      }
      if (prs != null) {
        for (final PositionedRenderable pr : prs) {
          if (pr.renderable.getZIndex() >= 0) {
            pr.paint(paintG);
          }
        }
      }
    } finally {
      if (paintG != g) {
        paintG.dispose();
      }
    }
  }

  @Override
  public void layout(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
      final FloatingBoundsSource source, final boolean sizeOnly) {
    try {
      this.doLayout(availWidth, availHeight, expandWidth, expandHeight, sizeOnly);
    } finally {
      this.layoutUpTreeCanBeInvalidated = true;
      this.layoutDeepCanBeInvalidated = true;
    }
  }

  @Override
  protected void doLayout(final int availWidth, final int availHeight, final boolean sizeOnly) {
    this.doLayout(availWidth, availHeight, true, false, sizeOnly);
  }

  private void doLayout(final int availWidth, final int availHeight, final boolean expandWidth,
      final boolean expandHeight, final boolean sizeOnly) {
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      prs.clear();
    }
    this.otherOrdinal = 0;
    this.firstBaselineOffset = null;
    this.setDelegator(null);
    this.clearGUIComponents();
    this.clearDelayedPairs();
    this.flexItems.clear();

    this.applyStyle(availWidth, availHeight);

    final RenderState rs = this.modelNode.getRenderState();
    Insets insets = this.getInsets(false, false);
    int insetsW = insets.left + insets.right;
    int insetsH = insets.top + insets.bottom;

    final Integer forcedW = this.getForcedContentWidth();
    final Integer forcedH = this.getForcedContentHeight();
    final boolean ignoreW = this.isIgnoreDeclaredWidth();
    final boolean ignoreH = this.isIgnoreDeclaredHeight();
    final boolean suppressAutoMargins = this.isSuppressAutoMargins();

    final int tentativeAvailW = Math.max(0, availWidth - insetsW);
    final int tentativeAvailH = Math.max(0, availHeight - insetsH);
    final boolean overrideNoWrap = RenderThreadState.getState().overrideNoWrap;
    final boolean minContentWidthPass = MIN_CONTENT_WIDTH_PASS.get().booleanValue();
    final boolean minContentHeightPass = MIN_CONTENT_HEIGHT_PASS.get().booleanValue();

    final Integer containerMinW;
    final Integer containerMaxW;
    final Integer definiteInnerW;
    final Integer dw;
    if (forcedW != null) {
      dw = null;
      definiteInnerW = forcedW;
      containerMinW = null;
      containerMaxW = null;
    } else if (ignoreW) {
      dw = null;
      definiteInnerW = null;
      containerMinW = null;
      containerMaxW = null;
    } else {
      final Integer rawMaxW = getDeclaredMaxWidth(rs, tentativeAvailW);
      containerMaxW = rawMaxW == null ? null : Integer.valueOf(adjustWidthForBoxSizing(rs, rawMaxW.intValue()));
      final Integer rawMinW = getDeclaredMinWidth(rs, tentativeAvailW);
      containerMinW = rawMinW == null ? null : Integer.valueOf(adjustWidthForBoxSizing(rs, rawMinW.intValue()));
      final Integer rawDw = getDeclaredWidth(rs, Math.max(0, tentativeAvailW));
      dw = rawDw == null ? null : Integer.valueOf(adjustWidthForBoxSizing(rs, rawDw.intValue()));
      if (dw != null) {
        definiteInnerW = dw;
      } else if (expandWidth && !overrideNoWrap && !minContentWidthPass) {
        definiteInnerW = Integer.valueOf(FlexLayoutSolver.clampContainerSize(tentativeAvailW, containerMinW, containerMaxW));
      } else {
        definiteInnerW = null;
      }
    }

    final boolean autoWidth = (forcedW == null) && !ignoreW && (dw == null);
    final boolean shrinkToFitWidth = autoWidth && !expandWidth && !overrideNoWrap && !minContentWidthPass;
    final boolean tableCellAutoWidth = autoWidth && expandWidth && !overrideNoWrap && !minContentWidthPass
        && isInsideUnconstrainedTableCell();

    final Integer containerMinH;
    final Integer containerMaxH;
    final Integer definiteInnerH;
    if (forcedH != null) {
      definiteInnerH = forcedH;
      containerMinH = null;
      containerMaxH = null;
    } else if (ignoreH) {
      definiteInnerH = null;
      containerMinH = null;
      containerMaxH = null;
    } else {
      final Integer rawMaxH = getDeclaredMaxHeight(rs, tentativeAvailH);
      containerMaxH = rawMaxH == null ? null : Integer.valueOf(adjustHeightForBoxSizing(rs, rawMaxH.intValue()));
      final Integer rawMinH = getDeclaredMinHeight(rs, tentativeAvailH);
      containerMinH = rawMinH == null ? null : Integer.valueOf(adjustHeightForBoxSizing(rs, rawMinH.intValue()));
      final int actualAvailH = containerMaxH != null ? Math.min(tentativeAvailH, containerMaxH.intValue()) : tentativeAvailH;
      final Integer rawDh = getDeclaredHeight(rs, Math.max(0, tentativeAvailH));
      final Integer dh = rawDh == null ? null : Integer.valueOf(adjustHeightForBoxSizing(rs, rawDh.intValue()));
      if (dh != null) {
        definiteInnerH = dh;
      } else if (expandHeight && !minContentHeightPass) {
        definiteInnerH = Integer.valueOf(Math.max(0, actualAvailH));
      } else {
        definiteInnerH = null;
      }
    }

    final int availItemW;
    if (definiteInnerW != null) {
      availItemW = Math.max(0, FlexLayoutSolver.clampContainerSize(definiteInnerW.intValue(), containerMinW, containerMaxW));
    } else if (overrideNoWrap || minContentWidthPass) {
      availItemW = 0;
    } else {
      availItemW = FlexLayoutSolver.clampContainerSize(tentativeAvailW, containerMinW, containerMaxW);
    }
    final int availItemH = definiteInnerH != null
        ? Math.max(0, FlexLayoutSolver.clampContainerSize(definiteInnerH.intValue(), containerMinH, containerMaxH))
        : tentativeAvailH;

    final CSSProperty.FlexDirection flexDir = rs.getFlexDirection();
    final boolean isRow = (flexDir == CSSProperty.FlexDirection.ROW)
        || (flexDir == CSSProperty.FlexDirection.ROW_REVERSE);
    final boolean mainReverse = (flexDir == CSSProperty.FlexDirection.ROW_REVERSE)
        || (flexDir == CSSProperty.FlexDirection.COLUMN_REVERSE);
    final CSSProperty.FlexWrap flexWrap = rs.getFlexWrap();
    final boolean wrap = (flexWrap == CSSProperty.FlexWrap.WRAP)
        || (flexWrap == CSSProperty.FlexWrap.WRAP_REVERSE);
    final boolean crossReverse = (flexWrap == CSSProperty.FlexWrap.WRAP_REVERSE);
    final FlexLayoutSolver.JustifyContent justify = mapJustifyContent(rs.getJustifyContent());
    final FlexLayoutSolver.AlignItems alignItems = mapAlignItems(rs.getAlignItems());
    final FlexLayoutSolver.AlignContent alignContent = mapAlignContent(rs.getAlignContent());

    final FlexLayoutSolver.LayoutResult layoutResult;
    final int count;
    this.setActiveDefiniteContentSize(definiteInnerW != null, definiteInnerH != null);
    try {
      final NodeImpl rootNode = (NodeImpl) this.modelNode;
      final List<FlexEntry> flexEntries = new ArrayList<>();
      final List<AbsChild> absChildren = new ArrayList<>();
      if (rootNode != null) {
        collectChildren(rootNode, flexEntries, absChildren, new int[] { 0 });
      }
      // CSS Flexbox §5.4: Visual/layout order follows `order`, stable on DOM order.
      flexEntries.sort((a, b) -> Integer.compare(
          a.renderable.getModelNode().getRenderState().getOrder(),
          b.renderable.getModelNode().getRenderState().getOrder()));
      for (final FlexEntry entry : flexEntries) {
        this.flexItems.add(entry.renderable);
      }

      count = this.flexItems.size();
      Integer effectiveInnerW = definiteInnerW;
      int effectiveAvailItemW = availItemW;
      if (!isRow && !wrap && (shrinkToFitWidth || tableCellAutoWidth)) {
        final int resolvedColW = resolveColumnIntrinsicCrossWidth(count, availItemW, availItemH,
            tentativeAvailW, definiteInnerH, containerMinW, containerMaxW, definiteInnerW, shrinkToFitWidth);
        effectiveInnerW = Integer.valueOf(resolvedColW);
        effectiveAvailItemW = Math.max(0, resolvedColW);
        this.setActiveDefiniteContentSize(true, definiteInnerH != null);
      }

      final Integer definiteMain = isRow ? effectiveInnerW : definiteInnerH;
      final Integer definiteCross = isRow ? definiteInnerH : effectiveInnerW;
      final Integer minMain = isRow ? containerMinW : containerMinH;
      final Integer maxMain = isRow ? containerMaxW : containerMaxH;
      final Integer minCross = isRow ? containerMinH : containerMinW;
      final Integer maxCross = isRow ? containerMaxH : containerMaxW;

      final FlexLayoutSolver.ContainerSpec containerSpec = new FlexLayoutSolver.ContainerSpec(
          isRow, mainReverse, wrap, crossReverse,
          definiteMain, definiteCross, minMain, maxMain, minCross, maxCross,
          justify, alignItems, alignContent);

      final List<FlexLayoutSolver.ItemSpec> itemSpecs = new ArrayList<>(count);
      final int[] itemInsetsW = new int[count];
      final int[] itemInsetsH = new int[count];
      final int[] initialMeasuredCross = new int[count];
      final boolean[] measuredDuringBasis = new boolean[count];
      final boolean[] measuredAtStretchedCross = new boolean[count];
      int[] itemMaxContentMainSizes = null;

      for (int i = 0; i < count; i++) {
        final BaseElementRenderable item = this.flexItems.get(i);
        item.applyStyle(effectiveAvailItemW, availItemH);

        final Insets mi = item.marginInsets != null ? item.marginInsets : RBlockViewport.ZERO_INSETS;
        final Insets bi = item.borderInsets != null ? item.borderInsets : RBlockViewport.ZERO_INSETS;
        final Insets pi = item.paddingInsets != null ? item.paddingInsets : RBlockViewport.ZERO_INSETS;

        final int bpW = bi.left + bi.right + pi.left + pi.right;
        final int bpH = bi.top + bi.bottom + pi.top + pi.bottom;

        final ModelNode itemNode = item.getModelNode();
        final RenderState itemRs = itemNode.getRenderState();
        final HtmlInsets rawMargins = itemRs.getMarginInsets();
        final boolean mLeftAuto = (rawMargins != null) && (rawMargins.leftType == HtmlInsets.TYPE_AUTO);
        final boolean mRightAuto = (rawMargins != null) && (rawMargins.rightType == HtmlInsets.TYPE_AUTO);
        final boolean mTopAuto = (rawMargins != null) && (rawMargins.topType == HtmlInsets.TYPE_AUTO);
        final boolean mBottomAuto = (rawMargins != null) && (rawMargins.bottomType == HtmlInsets.TYPE_AUTO);

        final int mLeft = mLeftAuto ? 0 : mi.left;
        final int mRight = mRightAuto ? 0 : mi.right;
        final int mTop = mTopAuto ? 0 : mi.top;
        final int mBottom = mBottomAuto ? 0 : mi.bottom;

        itemInsetsW[i] = bpW + mLeft + mRight;
        itemInsetsH[i] = bpH + mTop + mBottom;

        final boolean isBorderBox = itemRs.getBoxSizing() == CSSProperty.BoxSizing.BORDER_BOX;

        Integer declW = null;
        Integer declH = null;
        Integer itemMinW = null;
        Integer itemMaxW = null;
        Integer itemMinH = null;
        Integer itemMaxH = null;

        if (itemNode instanceof HTMLElementImpl) {
          final JStyleProperties props = ((HTMLElementImpl) itemNode).getCurrentStyle();
          declW = resolveCssSize(props.getWidth(), itemRs, effectiveInnerW, bpW, isBorderBox);
          declH = resolveCssSize(props.getHeight(), itemRs, definiteInnerH, bpH, isBorderBox);
          itemMinW = resolveCssSize(props.getMinWidth(), itemRs, effectiveInnerW, bpW, isBorderBox);
          itemMaxW = resolveCssSize(props.getMaxWidth(), itemRs, effectiveInnerW, bpW, isBorderBox);
          itemMinH = resolveCssSize(props.getMinHeight(), itemRs, definiteInnerH, bpH, isBorderBox);
          itemMaxH = resolveCssSize(props.getMaxHeight(), itemRs, definiteInnerH, bpH, isBorderBox);
        }

        final int mainBp = isRow ? bpW : bpH;
        final int crossBp = isRow ? bpH : bpW;
        final Integer declMain = isRow ? declW : declH;
        final Integer declCross = isRow ? declH : declW;
        final Integer itemMinMain = isRow ? itemMinW : itemMinH;
        final Integer itemMaxMain = isRow ? itemMaxW : itemMaxH;
        final Integer itemMinCross = isRow ? itemMinH : itemMinW;
        final Integer itemMaxCross = isRow ? itemMaxH : itemMaxW;

        final FlexLayoutSolver.AlignSelf alignSelf = mapAlignSelf(itemRs.getAlignSelf());
        final CSSProperty.FlexBasis basisType = itemRs.getFlexBasisType();
        final String basisVal = itemRs.getFlexBasisValue();

        Integer explicitBasis = null;
        boolean forceIgnoreDeclaredMain = false;
        if (basisType == CSSProperty.FlexBasis.length && basisVal != null) {
          final int px = HtmlValues.getPixelSize(basisVal, itemRs, -1, 0);
          if (px >= 0) {
            explicitBasis = Integer.valueOf(adjustBoxSizing(px, mainBp, isBorderBox));
          }
        } else if (basisType == CSSProperty.FlexBasis.percentage && basisVal != null) {
          if (definiteMain != null) {
            final int px = HtmlValues.getPixelSize(basisVal, itemRs, -1, definiteMain.intValue());
            if (px >= 0) {
              explicitBasis = Integer.valueOf(adjustBoxSizing(px, mainBp, isBorderBox));
            }
          }
        } else if (basisType == CSSProperty.FlexBasis.CONTENT) {
          forceIgnoreDeclaredMain = true;
        } else if (basisType == CSSProperty.FlexBasis.AUTO && declMain != null) {
          explicitBasis = declMain;
        }

        Integer tentativeCrossW = null;
        if (!isRow) {
          final boolean hasCrossAuto = mLeftAuto || mRightAuto;
          final boolean stretchCross = !hasCrossAuto && (alignSelf == FlexLayoutSolver.AlignSelf.STRETCH
              || (alignSelf == FlexLayoutSolver.AlignSelf.AUTO && alignItems == FlexLayoutSolver.AlignItems.STRETCH));
          if (declW != null) {
            tentativeCrossW = declW;
          } else if (stretchCross && !wrap && effectiveInnerW != null) {
            int stretchedW = Math.max(0, effectiveInnerW.intValue() - itemInsetsW[i]);
            if (itemMinCross != null) {
              stretchedW = Math.max(stretchedW, Math.max(0, itemMinCross.intValue()));
            }
            if (itemMaxCross != null) {
              final int minC = itemMinCross != null ? Math.max(0, itemMinCross.intValue()) : 0;
              stretchedW = Math.min(stretchedW, Math.max(minC, itemMaxCross.intValue()));
            }
            tentativeCrossW = Integer.valueOf(stretchedW);
          }
        }

        final int flexBaseSize;
        if (explicitBasis != null) {
          flexBaseSize = Math.max(0, explicitBasis.intValue());
          initialMeasuredCross[i] = declCross != null ? Math.max(0, declCross.intValue()) : 0;
          if (isRow && (shrinkToFitWidth || (overrideNoWrap && definiteInnerW == null))
              && declMain == null && itemRs.getFlexGrow() > 0.0) {
            if (itemMaxContentMainSizes == null) {
              itemMaxContentMainSizes = new int[count];
            }
            itemMaxContentMainSizes[i] = measureMaxContentMainWidth(item, declH, true, availItemH);
          }
        } else {
          if (isRow) {
            if (minContentWidthPass && definiteInnerW == null) {
              if (itemRs.getFlexShrink() > 0.0) {
                flexBaseSize = 0;
                initialMeasuredCross[i] = 0;
              } else {
                flexBaseSize = measureMinContentMainWidth(item, declH, availItemH);
                initialMeasuredCross[i] = 0;
                measuredDuringBasis[i] = true;
              }
            } else {
              flexBaseSize = measureMaxContentMainWidth(item, declH, forceIgnoreDeclaredMain, availItemH);
              initialMeasuredCross[i] = 0;
              measuredDuringBasis[i] = true;
            }
          } else {
            measureItem(item, tentativeCrossW, null, false, forceIgnoreDeclaredMain, effectiveAvailItemW, availItemH);
            flexBaseSize = Math.max(0, item.getHeight() - itemInsetsH[i]);
            initialMeasuredCross[i] = Math.max(0, item.getWidth() - itemInsetsW[i]);
            measuredDuringBasis[i] = true;
            measuredAtStretchedCross[i] = (declW == null) && (tentativeCrossW != null);
          }
        }

        // CSS Flexbox §4.5: Automatic minimum size for non-scroll-container flex items.
        final Integer effectiveMinMain;
        if (itemMinMain != null) {
          effectiveMinMain = itemMinMain;
        } else if (isRow && overrideNoWrap && definiteInnerW == null
            && (explicitBasis == null || (declMain != null && explicitBasis.intValue() >= declMain.intValue()))) {
          effectiveMinMain = null;
        } else if (isRow && minContentWidthPass && definiteInnerW == null && measuredDuringBasis[i]
            && isOverflowVisible(itemRs.getOverflowX()) && isOverflowVisible(itemRs.getOverflowY())) {
          effectiveMinMain = Integer.valueOf(
              FlexLayoutSolver.resolveAutomaticMinMainSize(flexBaseSize, declMain, itemMaxMain));
        } else if (isOverflowVisible(itemRs.getOverflowX()) && isOverflowVisible(itemRs.getOverflowY())) {
          if ((declMain != null && declMain.intValue() == 0)
              || (itemMaxMain != null && itemMaxMain.intValue() == 0)) {
            effectiveMinMain = Integer.valueOf(0);
          } else {
            final int minContentMain;
            if (isRow) {
              minContentMain = measureMinContentMainWidth(item, declH, availItemH);
            } else if (measuredDuringBasis[i] && (declH == null || forceIgnoreDeclaredMain) && !(item instanceof RFlex)) {
              minContentMain = flexBaseSize;
            } else {
              minContentMain = measureMinContentMainHeight(item, tentativeCrossW, effectiveAvailItemW);
            }
            effectiveMinMain = Integer.valueOf(
                FlexLayoutSolver.resolveAutomaticMinMainSize(minContentMain, declMain, itemMaxMain));
          }
        } else {
          effectiveMinMain = null;
        }

        final int mMainStart;
        final int mMainEnd;
        final int mCrossStart;
        final int mCrossEnd;
        final boolean autoMainStart;
        final boolean autoMainEnd;
        final boolean autoCrossStart;
        final boolean autoCrossEnd;
        if (isRow) {
          mMainStart = mainReverse ? mRight : mLeft;
          mMainEnd = mainReverse ? mLeft : mRight;
          autoMainStart = mainReverse ? mRightAuto : mLeftAuto;
          autoMainEnd = mainReverse ? mLeftAuto : mRightAuto;
          mCrossStart = crossReverse ? mBottom : mTop;
          mCrossEnd = crossReverse ? mTop : mBottom;
          autoCrossStart = crossReverse ? mBottomAuto : mTopAuto;
          autoCrossEnd = crossReverse ? mTopAuto : mBottomAuto;
        } else {
          mMainStart = mainReverse ? mBottom : mTop;
          mMainEnd = mainReverse ? mTop : mBottom;
          autoMainStart = mainReverse ? mBottomAuto : mTopAuto;
          autoMainEnd = mainReverse ? mTopAuto : mBottomAuto;
          mCrossStart = crossReverse ? mRight : mLeft;
          mCrossEnd = crossReverse ? mLeft : mRight;
          autoCrossStart = crossReverse ? mRightAuto : mLeftAuto;
          autoCrossEnd = crossReverse ? mLeftAuto : mRightAuto;
        }

        itemSpecs.add(new FlexLayoutSolver.ItemSpec(
            itemRs.getFlexGrow(),
            itemRs.getFlexShrink(),
            flexBaseSize,
            effectiveMinMain,
            itemMaxMain,
            declCross,
            initialMeasuredCross[i],
            itemMinCross,
            itemMaxCross,
            mainBp,
            crossBp,
            mMainStart,
            mMainEnd,
            mCrossStart,
            mCrossEnd,
            alignSelf,
            autoMainStart,
            autoMainEnd,
            autoCrossStart,
            autoCrossEnd));
      }

      if ((isRow && minContentWidthPass && definiteInnerW == null)
          || (!isRow && minContentHeightPass && definiteInnerH == null)) {
        final int minContentMain = FlexLayoutSolver.resolveMinContentMainSize(containerSpec, itemSpecs);
        if (isRow) {
          this.width = minContentMain + insetsW;
          this.height = insetsH;
        } else {
          this.width = insetsW;
          this.height = minContentMain + insetsH;
        }
        return;
      }

      FlexLayoutSolver.ContainerSpec effectiveContainerSpec = containerSpec;
      if (isRow) {
        if (shrinkToFitWidth) {
          final int fitMain = FlexLayoutSolver.resolveShrinkToFitMainSize(
              containerSpec, itemSpecs, itemMaxContentMainSizes, tentativeAvailW);
          effectiveContainerSpec = new FlexLayoutSolver.ContainerSpec(
              isRow, mainReverse, wrap, crossReverse,
              Integer.valueOf(fitMain), definiteCross, minMain, maxMain, minCross, maxCross,
              justify, alignItems, alignContent);
        } else if (overrideNoWrap && definiteInnerW == null) {
          final int maxContentMain = FlexLayoutSolver.resolveMaxContentMainSize(
              containerSpec, itemSpecs, itemMaxContentMainSizes);
          effectiveContainerSpec = new FlexLayoutSolver.ContainerSpec(
              isRow, mainReverse, wrap, crossReverse,
              Integer.valueOf(maxContentMain), definiteCross, minMain, maxMain, minCross, maxCross,
              justify, alignItems, alignContent);
        } else if (tableCellAutoWidth) {
          final int minContentMain = FlexLayoutSolver.resolveMinContentMainSize(containerSpec, itemSpecs);
          if (minContentMain > definiteInnerW.intValue()) {
            final int bumpedMain = FlexLayoutSolver.clampContainerSize(minContentMain, minMain, maxMain);
            effectiveContainerSpec = new FlexLayoutSolver.ContainerSpec(
                isRow, mainReverse, wrap, crossReverse,
                Integer.valueOf(bumpedMain), definiteCross, minMain, maxMain, minCross, maxCross,
                justify, alignItems, alignContent);
          }
        }
      }

      if (effectiveContainerSpec.definiteInnerMainSize != definiteMain) {
        this.setActiveDefiniteContentSize(
            (isRow ? effectiveContainerSpec.definiteInnerMainSize : effectiveInnerW) != null,
            (isRow ? definiteInnerH : effectiveContainerSpec.definiteInnerMainSize) != null);
      }

      final FlexLayoutSolver.MainAxisResult mainResult = FlexLayoutSolver.resolveMainSizes(
          effectiveContainerSpec, itemSpecs);

      final int[] finalMeasuredCross = new int[count];
      Integer[] finalBaselines = null;
      final boolean[] isBaselineParticipant = isRow ? new boolean[count] : null;
      final int rowFinalAvailW = Math.max(0, mainResult.containerInnerMainSize);
      for (int i = 0; i < count; i++) {
        final FlexLayoutSolver.ItemSpec spec = itemSpecs.get(i);
        final boolean participatesBaseline = isRow
            && !(spec.marginCrossStartAuto || spec.marginCrossEndAuto)
            && (FlexLayoutSolver.resolveEffectiveAlign(spec.alignSelf, alignItems) == FlexLayoutSolver.AlignSelf.BASELINE);
        if (isBaselineParticipant != null) {
          isBaselineParticipant[i] = participatesBaseline;
        }
        if (spec.definiteCrossSize != null) {
          finalMeasuredCross[i] = spec.definiteCrossSize.intValue();
          if (participatesBaseline) {
            final BaseElementRenderable item = this.flexItems.get(i);
            final int clampedCross = clampCrossSize(spec.definiteCrossSize.intValue(), spec.minCrossSize, spec.maxCrossSize);
            measureItem(item, Integer.valueOf(mainResult.contentMainSizes[i]), Integer.valueOf(clampedCross),
                false, false, rowFinalAvailW, availItemH);
            if (finalBaselines == null) {
              finalBaselines = new Integer[count];
            }
            finalBaselines[i] = item.getFlexFirstBaselineOffset();
          }
        } else if (isRow) {
          final BaseElementRenderable item = this.flexItems.get(i);
          measureItem(item, Integer.valueOf(mainResult.contentMainSizes[i]), null, false, false,
              rowFinalAvailW, availItemH);
          finalMeasuredCross[i] = Math.max(0, item.getHeight() - itemInsetsH[i]);
          if (participatesBaseline) {
            final int clampedCross = clampCrossSize(finalMeasuredCross[i], spec.minCrossSize, spec.maxCrossSize);
            if (clampedCross != finalMeasuredCross[i]) {
              measureItem(item, Integer.valueOf(mainResult.contentMainSizes[i]), Integer.valueOf(clampedCross),
                  false, false, rowFinalAvailW, availItemH);
            }
            if (finalBaselines == null) {
              finalBaselines = new Integer[count];
            }
            finalBaselines[i] = item.getFlexFirstBaselineOffset();
          }
        } else if (!measuredDuringBasis[i]
            || (!measuredAtStretchedCross[i] && mainResult.contentMainSizes[i] != spec.flexBaseSize)) {
          final BaseElementRenderable item = this.flexItems.get(i);
          measureItem(item, null, Integer.valueOf(mainResult.contentMainSizes[i]), false, false,
              effectiveAvailItemW, availItemH);
          finalMeasuredCross[i] = Math.max(0, item.getWidth() - itemInsetsW[i]);
        } else {
          finalMeasuredCross[i] = initialMeasuredCross[i];
        }
      }

      layoutResult = FlexLayoutSolver.resolveCrossAndPositions(
          effectiveContainerSpec, itemSpecs, mainResult, finalMeasuredCross, finalBaselines);

      this.width = layoutResult.containerInnerWidth + insetsW;
      this.height = layoutResult.containerInnerHeight + insetsH;

      if (expandWidth && !suppressAutoMargins && !overrideNoWrap && !minContentWidthPass
          && (rs.getPosition() == RenderState.POSITION_STATIC || rs.getPosition() == RenderState.POSITION_RELATIVE)) {
        final Dimension changes = this.applyAutoStyles(availWidth - this.width, availHeight - this.height);
        if (changes != null) {
          this.width += changes.width;
          this.height += changes.height;
        }
        insets = this.getInsets(false, false);
      }

      final int contentOriginX = insets.left;
      final int contentOriginY = insets.top;
      final int finalAvailW = Math.max(0, layoutResult.containerInnerWidth);
      final int finalAvailH = Math.max(0, layoutResult.containerInnerHeight);

      this.clearDelayedPairs();
      this.clearGUIComponents();

      int absIdx = 0;
      final int absCount = absChildren.size();
      for (int i = 0; i < count; i++) {
        final FlexEntry entry = flexEntries.get(i);
        while (absIdx < absCount && absChildren.get(absIdx).domIndex < entry.domIndex) {
          layoutAndScheduleAbsChild(absChildren.get(absIdx++), effectiveContainerSpec,
              layoutResult.containerInnerWidth, layoutResult.containerInnerHeight,
              availItemW, availItemH, sizeOnly);
        }

        final BaseElementRenderable item = entry.renderable;
        final FlexLayoutSolver.ItemPlacement placement = layoutResult.items.get(i);

        item.setDelegator(null);
        bubbleUpIfRelativeOrZIndexed(item);

        try {
          item.setFlexLayoutOverrides(Integer.valueOf(placement.contentWidth),
              Integer.valueOf(placement.contentHeight), true);
          if (item instanceof BaseBlockyRenderable) {
            ((BaseBlockyRenderable) item).layout(finalAvailW, finalAvailH, false, false, null, sizeOnly);
          } else {
            item.layout(finalAvailW, finalAvailH, sizeOnly);
          }
        } finally {
          item.clearFlexLayoutOverrides();
        }

        item.setOrigin(contentOriginX + placement.x, contentOriginY + placement.y);
        if (item instanceof RUIControl) {
          this.addComponent(((RUIControl) item).widget.getComponent());
        }
      }
      while (absIdx < absCount) {
        layoutAndScheduleAbsChild(absChildren.get(absIdx++), effectiveContainerSpec,
            layoutResult.containerInnerWidth, layoutResult.containerInnerHeight,
            availItemW, availItemH, sizeOnly);
      }

      // CSS Flexbox §8.5: Export container first baseline from first-line baseline participant (or first item).
      if (count > 0) {
        BaseElementRenderable chosen = null;
        if (isRow && !mainResult.lines.isEmpty()) {
          final FlexLayoutSolver.FlexLine firstLine = mainResult.lines.get(crossReverse ? (mainResult.lines.size() - 1) : 0);
          if (isBaselineParticipant != null) {
            for (int i = firstLine.startIndex; i < firstLine.endIndex; i++) {
              if (isBaselineParticipant[i]) {
                chosen = this.flexItems.get(i);
                break;
              }
            }
          }
          if (chosen == null) {
            chosen = this.flexItems.get(firstLine.startIndex);
          }
        } else {
          chosen = this.flexItems.get(0);
        }
        final Integer childBl = chosen.getFlexFirstBaselineOffset();
        int baseline = chosen.getY() + (childBl != null ? childBl.intValue() : chosen.getHeight());
        if (!isOverflowVisible(this.overflowY)) {
          final Insets mb = this.getInsetsMarginBorder(false, false);
          baseline = Math.max(mb.top, Math.min(baseline, Math.max(mb.top, this.height - mb.bottom)));
        }
        this.firstBaselineOffset = Integer.valueOf(baseline);
      }
    } finally {
      this.setActiveDefiniteContentSize(false, false);
    }

    final Collection<DelayedPair> pairs = this.delayedPairs;
    if (pairs != null) {
      for (final DelayedPair pair : pairs) {
        if (pair.containingBlock == this) {
          this.importDelayedPair(pair);
        }
      }
    }

    this.sendGUIComponentsToParent();
    this.sendDelayedPairsToParent();
  }

  private void collectChildren(final NodeImpl node, final List<FlexEntry> flexEntries,
      final List<AbsChild> absChildren, final int[] domCounter) {
    final NodeImpl[] children = RBlockViewport.getAllNodeChildren(node);
    if (children == null) {
      return;
    }
    final List<NodeImpl> pendingText = new ArrayList<>();
    for (final NodeImpl child : children) {
      final short nodeType = child.getNodeType();
      if (nodeType == Node.TEXT_NODE) {
        pendingText.add(child);
      } else if (nodeType == Node.DOCUMENT_FRAGMENT_NODE) {
        flushPendingText(node, pendingText, flexEntries, domCounter);
        collectChildren(child, flexEntries, absChildren, domCounter);
      } else if (nodeType == Node.ELEMENT_NODE && child instanceof HTMLElementImpl) {
        flushPendingText(node, pendingText, flexEntries, domCounter);
        processElementChild((HTMLElementImpl) child, flexEntries, absChildren, domCounter);
      }
    }
    flushPendingText(node, pendingText, flexEntries, domCounter);
  }

  private void flushPendingText(final NodeImpl parentNode, final List<NodeImpl> pendingText,
      final List<FlexEntry> flexEntries, final int[] domCounter) {
    if (pendingText.isEmpty()) {
      return;
    }
    boolean hasNonWhitespace = false;
    for (final NodeImpl textNode : pendingText) {
      if (textNode instanceof TextImpl) {
        if (!((TextImpl) textNode).isElementContentWhitespace()) {
          hasNonWhitespace = true;
          break;
        }
      } else {
        final String val = textNode.getNodeValue();
        if (val != null && !val.trim().isEmpty()) {
          hasNonWhitespace = true;
          break;
        }
      }
    }
    if (hasNonWhitespace) {
      final AnonymousFlexItemNode anonNode = new AnonymousFlexItemNode(parentNode);
      for (final NodeImpl textNode : pendingText) {
        anonNode.appendChildSilently(textNode);
      }
      final RBlock anonBlock = new RBlock(anonNode, this.listNesting, this.userAgentContext,
          this.rendererContext, this.frameContext, this);
      anonBlock.setParent(this);
      anonBlock.setOriginalParent(this);
      anonBlock.setCollapseTop(false);
      anonBlock.setCollapseBottom(false);
      flexEntries.add(new FlexEntry(anonBlock, domCounter[0]++));
    }
    pendingText.clear();
  }

  private void processElementChild(final HTMLElementImpl element, final List<FlexEntry> flexEntries,
      final List<AbsChild> absChildren, final int[] domCounter) {
    final String upperTag = element.getNodeName().toUpperCase();
    if (RBlockViewport.isNonRenderedTag(upperTag, this.userAgentContext)) {
      return;
    }

    final RenderState childRs = element.getRenderState();
    final int display = childRs.getDisplay();
    if (display == RenderState.DISPLAY_NONE) {
      final UINode existing = element.getUINode();
      if (existing instanceof BaseBoundableRenderable) {
        ((BaseBoundableRenderable) existing).markLayoutValid();
      }
      return;
    }

    final BaseElementRenderable renderable = getOrCreateChildRenderable(element, upperTag, display);
    if (renderable == null) {
      return;
    }
    renderable.setDelegator(null);
    renderable.setOriginalParent(this);
    renderable.setParent(this);

    final int position = childRs.getPosition();
    if (position == RenderState.POSITION_ABSOLUTE || position == RenderState.POSITION_FIXED) {
      absChildren.add(new AbsChild(element, renderable, childRs, position, domCounter[0]++));
      return;
    }

    if (renderable instanceof RBlock) {
      final RBlock rb = (RBlock) renderable;
      rb.setCollapseTop(false);
      rb.setCollapseBottom(false);
    }
    flexEntries.add(new FlexEntry(renderable, domCounter[0]++));
  }

  private void bubbleUpIfRelativeOrZIndexed(final @NonNull BaseElementRenderable item) {
    final ModelNode node = item.getModelNode();
    if (!(node instanceof HTMLElementImpl)) {
      return;
    }
    final RenderState itemRs = node.getRenderState();
    if (itemRs == null) {
      return;
    }
    final int position = itemRs.getPosition();
    final boolean isRelative = position == RenderState.POSITION_RELATIVE;
    final boolean isZIndexedStatic = (position == RenderState.POSITION_STATIC) && (item.getZIndex() != 0);
    if (isRelative || isZIndexedStatic) {
      final RenderableContainer containingBlock = RBlockViewport.getPositionedAncestor(this);
      this.addDelayedPair(new DelayedPair(this, containingBlock, item,
          null, null, null, null, null, null, null, 0, 0, RenderState.POSITION_RELATIVE));
      if (item instanceof RUIControl) {
        this.addComponent(((RUIControl) item).widget.getComponent());
      }
    }
  }

  private void layoutAndScheduleAbsChild(final AbsChild absChild, final FlexLayoutSolver.ContainerSpec containerSpec,
      final int containerInnerWidth, final int containerInnerHeight,
      final int availItemW, final int availItemH, final boolean sizeOnly) {
    final boolean absolute = absChild.position == RenderState.POSITION_ABSOLUTE;
    final RenderableContainer containingBlock = absolute
        ? RBlockViewport.getPositionedAncestor(this)
        : RBlockViewport.getRootContainer(this);
    final int absAvailW = (containingBlock == this) ? Math.max(0, this.getInnerWidth()) : availItemW;
    final int absAvailH = (containingBlock == this) ? Math.max(0, this.getInnerHeight()) : availItemH;
    final int pairsBefore = this.delayedPairs == null ? 0 : this.delayedPairs.size();
    final boolean prevDefW = this.hasDefiniteContentWidth();
    final boolean prevDefH = this.hasDefiniteContentHeight();
    if (containingBlock == this) {
      this.setActiveDefiniteContentSize(true, true);
    }
    try {
      if (absChild.renderable instanceof BaseBlockyRenderable) {
        ((BaseBlockyRenderable) absChild.renderable).layout(absAvailW, absAvailH, false, false, null, sizeOnly);
      } else {
        absChild.renderable.layout(absAvailW, absAvailH, sizeOnly);
      }
    } finally {
      if (containingBlock == this) {
        this.setActiveDefiniteContentSize(prevDefW, prevDefH);
      }
    }
    if (absChild.renderable instanceof RUIControl) {
      this.addComponent(((RUIControl) absChild.renderable).widget.getComponent());
    }
    final FlexLayoutSolver.StaticPosition staticPos = FlexLayoutSolver.computeAbsoluteStaticPosition(
        containerSpec, containerInnerWidth, containerInnerHeight,
        absChild.renderable.getWidth(), absChild.renderable.getHeight(),
        mapAlignSelf(absChild.renderState.getAlignSelf()));
    final int padLeft = this.paddingInsets != null ? this.paddingInsets.left : 0;
    final int padTop = this.paddingInsets != null ? this.paddingInsets.top : 0;
    final int initX = padLeft + staticPos.x;
    final int initY = padTop + staticPos.y;
    final JStyleProperties style = absChild.element.getCurrentStyle();
    final DelayedPair pair = new DelayedPair(this, containingBlock, absChild.renderable,
        style.getLeft(), style.getRight(), style.getTop(), style.getBottom(),
        style.getWidth(), style.getHeight(), absChild.renderState, initX, initY, absChild.position);
    insertDelayedPairAt(pairsBefore, pair);
  }

  @SuppressWarnings("unchecked")
  private void insertDelayedPairAt(final int index, final DelayedPair pair) {
    if (this.delayedPairs instanceof List && index >= 0 && index < this.delayedPairs.size()) {
      ((List<DelayedPair>) this.delayedPairs).add(index, pair);
    } else {
      this.addDelayedPair(pair);
    }
  }

  private BaseElementRenderable getOrCreateChildRenderable(final HTMLElementImpl element,
      final String upperTag, final int display) {
    final UINode existing = element.getUINode();

    if (RBlockViewport.isReplacedWidgetTag(upperTag)) {
      if ((existing instanceof RUIControl) && (((RUIControl) existing).getParentContainer() == this)) {
        return (RUIControl) existing;
      }
      final RElement created = RBlockViewport.createWidgetRenderable(element, this,
          this.userAgentContext, this.rendererContext, this.frameContext);
      if (created instanceof BaseElementRenderable) {
        element.setUINode(created);
        return (BaseElementRenderable) created;
      }
      if (!"OBJECT".equals(upperTag)) {
        return null;
      }
      // Fall through to blockified container for <object> fallback content.
    }

    final BaseElementRenderable renderable;
    switch (display) {
    case RenderState.DISPLAY_TABLE:
    case RenderState.DISPLAY_INLINE_TABLE:
      if ((existing instanceof RTable) && (((RTable) existing).getParentContainer() == this)) {
        return (RTable) existing;
      }
      renderable = new RTable(element, this.userAgentContext, this.rendererContext, this.frameContext, this);
      break;
    case RenderState.DISPLAY_FLEX:
    case RenderState.DISPLAY_INLINE_FLEX:
      if ((existing instanceof RFlex) && (((RFlex) existing).getParentContainer() == this)) {
        return (RFlex) existing;
      }
      renderable = new RFlex(element, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext, this);
      break;
    case RenderState.DISPLAY_LIST_ITEM:
      if ((existing instanceof RListItem) && (((RListItem) existing).getParentContainer() == this)) {
        return (RListItem) existing;
      }
      renderable = new RListItem(element, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext, this, null);
      break;
    case RenderState.DISPLAY_BLOCK:
      if ("UL".equals(upperTag) || "OL".equals(upperTag)) {
        if ((existing instanceof RList) && (((RList) existing).getParentContainer() == this)) {
          return (RList) existing;
        }
        renderable = new RList(element, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext, this, null);
      } else {
        renderable = getOrCreateRBlock(element, existing);
      }
      break;
    default:
      renderable = getOrCreateRBlock(element, existing);
      break;
    }

    element.setUINode(renderable);
    return renderable;
  }

  private RBlock getOrCreateRBlock(final HTMLElementImpl element, final UINode existing) {
    if ((existing instanceof RBlock) && !(existing instanceof BaseRListElement)
        && (((RBlock) existing).getParentContainer() == this)) {
      return (RBlock) existing;
    }
    return new RBlock(element, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext, this);
  }

  private boolean isInsideUnconstrainedTableCell() {
    RenderableContainer c = this.container;
    while (c != null) {
      if (c instanceof RAbstractCell) {
        return true;
      }
      if (c instanceof RBlock) {
        final RBlock block = (RBlock) c;
        if (block.hasDeclaredWidth() || !block.isOverflowVisibleX()) {
          return false;
        }
        c = block.getParentContainer();
      } else {
        return false;
      }
    }
    return false;
  }

  private int resolveColumnIntrinsicCrossWidth(final int count, final int availItemW, final int availItemH,
      final int tentativeAvailW, final Integer definiteInnerH, final Integer containerMinW,
      final Integer containerMaxW, final Integer currentDefiniteInnerW, final boolean shrinkToFitWidth) {
    if (count == 0) {
      if (shrinkToFitWidth) {
        return FlexLayoutSolver.resolveShrinkToFitSize(0, 0, tentativeAvailW, containerMinW, containerMaxW);
      }
      return FlexLayoutSolver.clampContainerSize(
          currentDefiniteInnerW != null ? currentDefiniteInnerW.intValue() : 0, containerMinW, containerMaxW);
    }

    final int[] insetsW = new int[count];
    final Integer[] declWArr = new Integer[count];
    final Integer[] declHArr = new Integer[count];
    final int[] minWArr = new int[count];
    final int[] maxWArr = new int[count];

    int maxContentW = 0;
    for (int i = 0; i < count; i++) {
      final BaseElementRenderable item = this.flexItems.get(i);
      item.applyStyle(availItemW, availItemH);

      final Insets mi = item.marginInsets != null ? item.marginInsets : RBlockViewport.ZERO_INSETS;
      final Insets bi = item.borderInsets != null ? item.borderInsets : RBlockViewport.ZERO_INSETS;
      final Insets pi = item.paddingInsets != null ? item.paddingInsets : RBlockViewport.ZERO_INSETS;
      final int bpW = bi.left + bi.right + pi.left + pi.right;
      final int bpH = bi.top + bi.bottom + pi.top + pi.bottom;

      final ModelNode itemNode = item.getModelNode();
      final RenderState itemRs = itemNode.getRenderState();
      final HtmlInsets rawMargins = itemRs.getMarginInsets();
      final int mLeft = (rawMargins != null && rawMargins.leftType == HtmlInsets.TYPE_AUTO) ? 0 : mi.left;
      final int mRight = (rawMargins != null && rawMargins.rightType == HtmlInsets.TYPE_AUTO) ? 0 : mi.right;
      insetsW[i] = bpW + mLeft + mRight;

      final boolean isBorderBox = itemRs.getBoxSizing() == CSSProperty.BoxSizing.BORDER_BOX;
      Integer itemMinW = null;
      Integer itemMaxW = null;
      if (itemNode instanceof HTMLElementImpl) {
        final JStyleProperties props = ((HTMLElementImpl) itemNode).getCurrentStyle();
        // Percentage widths on items are treated as auto when computing intrinsic cross size.
        declWArr[i] = resolveCssSize(props.getWidth(), itemRs, null, bpW, isBorderBox);
        declHArr[i] = resolveCssSize(props.getHeight(), itemRs, definiteInnerH, bpH, isBorderBox);
        itemMinW = resolveCssSize(props.getMinWidth(), itemRs, null, bpW, isBorderBox);
        itemMaxW = resolveCssSize(props.getMaxWidth(), itemRs, null, bpW, isBorderBox);
      }
      minWArr[i] = itemMinW == null ? 0 : Math.max(0, itemMinW.intValue());
      maxWArr[i] = itemMaxW == null ? Integer.MAX_VALUE : Math.max(minWArr[i], itemMaxW.intValue());

      if (shrinkToFitWidth) {
        final int innerMaxW = declWArr[i] != null
            ? clampInt(declWArr[i].intValue(), minWArr[i], maxWArr[i])
            : clampInt(measureMaxContentMainWidth(item, declHArr[i], false, availItemH), minWArr[i], maxWArr[i]);
        maxContentW = Math.max(maxContentW, innerMaxW + insetsW[i]);
      }
    }

    int minContentW = 0;
    if (!shrinkToFitWidth || maxContentW > tentativeAvailW) {
      for (int i = 0; i < count; i++) {
        final BaseElementRenderable item = this.flexItems.get(i);
        final int innerMinW = declWArr[i] != null
            ? clampInt(declWArr[i].intValue(), minWArr[i], maxWArr[i])
            : clampInt(measureMinContentMainWidth(item, declHArr[i], availItemH), minWArr[i], maxWArr[i]);
        minContentW = Math.max(minContentW, innerMinW + insetsW[i]);
      }
    }

    if (shrinkToFitWidth) {
      return FlexLayoutSolver.resolveShrinkToFitSize(minContentW, maxContentW, tentativeAvailW,
          containerMinW, containerMaxW);
    }
    final int currentW = currentDefiniteInnerW != null ? currentDefiniteInnerW.intValue() : 0;
    return FlexLayoutSolver.clampContainerSize(Math.max(currentW, minContentW), containerMinW, containerMaxW);
  }

  private static int clampCrossSize(final int val, final Integer minVal, final Integer maxVal) {
    final int min = minVal == null ? 0 : Math.max(0, minVal.intValue());
    final int max = maxVal == null ? Integer.MAX_VALUE : Math.max(min, maxVal.intValue());
    return clampInt(Math.max(0, val), min, max);
  }

  private static int clampInt(final int val, final int min, final int max) {
    return Math.min(max, Math.max(min, val));
  }

  private static boolean isOverflowVisible(final int overflow) {
    return (overflow == RenderState.OVERFLOW_NONE) || (overflow == RenderState.OVERFLOW_VISIBLE);
  }

  private static int measureMaxContentMainWidth(final BaseElementRenderable item, final Integer declH,
      final boolean ignoreDeclaredW, final int availItemH) {
    final RenderThreadState state = RenderThreadState.getState();
    final boolean prevOverrideNoWrap = state.overrideNoWrap;
    final Boolean prevMinW = MIN_CONTENT_WIDTH_PASS.get();
    final Boolean prevMinH = MIN_CONTENT_HEIGHT_PASS.get();
    state.overrideNoWrap = true;
    MIN_CONTENT_WIDTH_PASS.set(Boolean.FALSE);
    MIN_CONTENT_HEIGHT_PASS.set(Boolean.FALSE);
    try {
      measureItem(item, null, declH, ignoreDeclaredW, false, 0, availItemH);
      final Insets measuredInsets = item.getInsets(false, false);
      return Math.max(0, item.getWidth() - (measuredInsets.left + measuredInsets.right));
    } finally {
      state.overrideNoWrap = prevOverrideNoWrap;
      MIN_CONTENT_WIDTH_PASS.set(prevMinW);
      MIN_CONTENT_HEIGHT_PASS.set(prevMinH);
    }
  }

  private static int measureMinContentMainWidth(final BaseElementRenderable item, final Integer declH,
      final int availItemH) {
    final RenderThreadState state = RenderThreadState.getState();
    final boolean prevOverrideNoWrap = state.overrideNoWrap;
    final Boolean prevMinW = MIN_CONTENT_WIDTH_PASS.get();
    final Boolean prevMinH = MIN_CONTENT_HEIGHT_PASS.get();
    state.overrideNoWrap = false;
    MIN_CONTENT_WIDTH_PASS.set(Boolean.TRUE);
    MIN_CONTENT_HEIGHT_PASS.set(Boolean.FALSE);
    try {
      measureItem(item, null, declH, true, false, 0, availItemH);
      final Insets measuredInsets = item.getInsets(false, false);
      return Math.max(0, item.getWidth() - (measuredInsets.left + measuredInsets.right));
    } finally {
      state.overrideNoWrap = prevOverrideNoWrap;
      MIN_CONTENT_WIDTH_PASS.set(prevMinW);
      MIN_CONTENT_HEIGHT_PASS.set(prevMinH);
    }
  }

  private static int measureMinContentMainHeight(final BaseElementRenderable item, final Integer tentativeCrossW,
      final int availItemW) {
    final Boolean prevMinW = MIN_CONTENT_WIDTH_PASS.get();
    final Boolean prevMinH = MIN_CONTENT_HEIGHT_PASS.get();
    MIN_CONTENT_WIDTH_PASS.set(Boolean.FALSE);
    MIN_CONTENT_HEIGHT_PASS.set(Boolean.TRUE);
    try {
      measureItem(item, tentativeCrossW, null, false, true, availItemW, 0);
      final Insets measuredInsets = item.getInsets(false, false);
      return Math.max(0, item.getHeight() - (measuredInsets.top + measuredInsets.bottom));
    } finally {
      MIN_CONTENT_WIDTH_PASS.set(prevMinW);
      MIN_CONTENT_HEIGHT_PASS.set(prevMinH);
    }
  }

  private static void measureItem(final BaseElementRenderable item, final Integer forcedW, final Integer forcedH,
      final boolean ignoreDeclaredW, final boolean ignoreDeclaredH, final int availW, final int availH) {
    try {
      item.setFlexLayoutOverrides(forcedW, forcedH, ignoreDeclaredW, ignoreDeclaredH, true);
      if (item instanceof BaseBlockyRenderable) {
        ((BaseBlockyRenderable) item).layout(availW, availH, false, false, null, true);
      } else {
        item.layout(availW, availH, true);
      }
    } finally {
      item.clearFlexLayoutOverrides();
    }
  }

  private static Integer resolveCssSize(final String rawVal, final RenderState itemRs,
      final Integer definiteParentSize, final int borderPadding, final boolean isBorderBox) {
    if (rawVal == null) {
      return null;
    }
    final String trimmed = rawVal.trim();
    if (trimmed.isEmpty() || "auto".equalsIgnoreCase(trimmed) || "none".equalsIgnoreCase(trimmed)) {
      return null;
    }
    if (trimmed.endsWith("%") && definiteParentSize == null) {
      return null;
    }
    final int availBase = definiteParentSize != null ? definiteParentSize.intValue() : 0;
    final int px = HtmlValues.getPixelSize(trimmed, itemRs, -1, availBase);
    if (px < 0) {
      return null;
    }
    return Integer.valueOf(adjustBoxSizing(px, borderPadding, isBorderBox));
  }

  private static int adjustBoxSizing(final int px, final int borderPadding, final boolean isBorderBox) {
    return isBorderBox ? Math.max(0, px - borderPadding) : px;
  }

  private static FlexLayoutSolver.JustifyContent mapJustifyContent(final CSSProperty.JustifyContent jc) {
    if (jc == null) {
      return FlexLayoutSolver.JustifyContent.FLEX_START;
    }
    switch (jc) {
    case FLEX_END:
      return FlexLayoutSolver.JustifyContent.FLEX_END;
    case CENTER:
      return FlexLayoutSolver.JustifyContent.CENTER;
    case SPACE_BETWEEN:
      return FlexLayoutSolver.JustifyContent.SPACE_BETWEEN;
    case SPACE_AROUND:
      return FlexLayoutSolver.JustifyContent.SPACE_AROUND;
    case FLEX_START:
    default:
      return FlexLayoutSolver.JustifyContent.FLEX_START;
    }
  }

  private static FlexLayoutSolver.AlignItems mapAlignItems(final CSSProperty.AlignItems ai) {
    if (ai == null) {
      return FlexLayoutSolver.AlignItems.STRETCH;
    }
    switch (ai) {
    case FLEX_START:
      return FlexLayoutSolver.AlignItems.FLEX_START;
    case FLEX_END:
      return FlexLayoutSolver.AlignItems.FLEX_END;
    case CENTER:
      return FlexLayoutSolver.AlignItems.CENTER;
    case BASELINE:
      return FlexLayoutSolver.AlignItems.BASELINE;
    case STRETCH:
    default:
      return FlexLayoutSolver.AlignItems.STRETCH;
    }
  }

  private static FlexLayoutSolver.AlignContent mapAlignContent(final CSSProperty.AlignContent ac) {
    if (ac == null) {
      return FlexLayoutSolver.AlignContent.STRETCH;
    }
    switch (ac) {
    case FLEX_START:
      return FlexLayoutSolver.AlignContent.FLEX_START;
    case FLEX_END:
      return FlexLayoutSolver.AlignContent.FLEX_END;
    case CENTER:
      return FlexLayoutSolver.AlignContent.CENTER;
    case SPACE_BETWEEN:
      return FlexLayoutSolver.AlignContent.SPACE_BETWEEN;
    case SPACE_AROUND:
      return FlexLayoutSolver.AlignContent.SPACE_AROUND;
    case STRETCH:
    default:
      return FlexLayoutSolver.AlignContent.STRETCH;
    }
  }

  private static FlexLayoutSolver.AlignSelf mapAlignSelf(final CSSProperty.AlignSelf as) {
    if (as == null) {
      return FlexLayoutSolver.AlignSelf.AUTO;
    }
    switch (as) {
    case FLEX_START:
      return FlexLayoutSolver.AlignSelf.FLEX_START;
    case FLEX_END:
      return FlexLayoutSolver.AlignSelf.FLEX_END;
    case CENTER:
      return FlexLayoutSolver.AlignSelf.CENTER;
    case BASELINE:
      return FlexLayoutSolver.AlignSelf.BASELINE;
    case STRETCH:
      return FlexLayoutSolver.AlignSelf.STRETCH;
    case AUTO:
    default:
      return FlexLayoutSolver.AlignSelf.AUTO;
    }
  }

  private void addPositionedRenderable(final @NonNull BoundableRenderable renderable,
      final boolean verticalAlignable, final boolean isFloat, final boolean isFixed) {
    SortedSet<@NonNull PositionedRenderable> others = this.positionedRenderables;
    if (others == null) {
      others = new TreeSet<>(new ZIndexComparator());
      this.positionedRenderables = others;
    }
    others.add(new PositionedRenderable(renderable, verticalAlignable, this.otherOrdinal++, isFloat, isFixed, false));
    renderable.setParent(this);
    if (renderable instanceof RUIControl) {
      this.addComponent(((RUIControl) renderable).widget.getComponent());
    }
  }

  private void importDelayedPair(final DelayedPair pair) {
    final BoundableRenderable r = pair.positionPairChild();
    if (!pair.isRelative) {
      final Insets mb = this.getInsetsMarginBorder(false, false);
      r.setX(r.getX() + mb.left);
      r.setY(r.getY() + mb.top);
    }
    this.addPositionedRenderable(r, false, false, pair.isFixed);
  }

  @Override
  Integer getFlexFirstBaselineOffset() {
    return this.firstBaselineOffset;
  }

  @Override
  public void invalidateLayoutLocal() {
    super.invalidateLayoutLocal();
  }

  @Override
  public Rectangle getClipBounds() {
    final boolean xVisible = isOverflowVisible(this.overflowX);
    final boolean yVisible = isOverflowVisible(this.overflowY);
    if (xVisible && yVisible) {
      return null;
    }
    final Insets insets = this.getInsetsMarginBorder(false, false);
    return new Rectangle(insets.left, insets.top,
        Math.max(0, this.width - insets.left - insets.right),
        Math.max(0, this.height - insets.top - insets.bottom));
  }

  @Override
  public Rectangle getClipBoundsWithoutInsets() {
    return this.getClipBounds();
  }

  @Override
  public int getVisualWidth() {
    int maxW = super.getVisualWidth();
    if (!isOverflowVisible(this.overflowX)) {
      return maxW;
    }
    for (final BaseElementRenderable item : this.flexItems) {
      if (!item.isDelegated()) {
        maxW = Math.max(maxW, item.getVisualX() + item.getVisualWidth());
      }
    }
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      for (final PositionedRenderable pr : prs) {
        if (!pr.isDelegated()) {
          final Rectangle vb = pr.getVisualBounds();
          maxW = Math.max(maxW, vb.x + vb.width);
        }
      }
    }
    return maxW;
  }

  @Override
  public int getVisualHeight() {
    int maxH = super.getVisualHeight();
    if (!isOverflowVisible(this.overflowY)) {
      return maxH;
    }
    for (final BaseElementRenderable item : this.flexItems) {
      if (!item.isDelegated()) {
        maxH = Math.max(maxH, item.getVisualY() + item.getVisualHeight());
      }
    }
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      for (final PositionedRenderable pr : prs) {
        if (!pr.isDelegated()) {
          final Rectangle vb = pr.getVisualBounds();
          maxH = Math.max(maxH, vb.y + vb.height);
        }
      }
    }
    return maxH;
  }

  @Override
  public void setInnerWidth(final Integer newWidth) {
    if (newWidth == null) {
      return;
    }
    final Insets insets = this.getInsets(false, false);
    final RenderState rs = this.modelNode == null ? null : this.modelNode.getRenderState();
    this.width = adjustWidthForBoxSizing(rs, newWidth.intValue()) + insets.left + insets.right;
  }

  @Override
  public void setInnerHeight(final Integer newHeight) {
    if (newHeight == null) {
      return;
    }
    final Insets insets = this.getInsets(false, false);
    final RenderState rs = this.modelNode == null ? null : this.modelNode.getRenderState();
    this.height = adjustHeightForBoxSizing(rs, newHeight.intValue()) + insets.top + insets.bottom;
  }

  @Override
  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    final SortedSet<PositionedRenderable> prs = this.positionedRenderables;
    final PositionedRenderable[] prArray = prs == null || prs.isEmpty() ? null : prs.toArray(PositionedRenderable.EMPTY_ARRAY);
    int index = prArray == null ? -1 : prArray.length - 1;

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (pr.renderable.getZIndex() < 0) {
          break;
        }
        if (!pr.isDelegated()) {
          final Rectangle vb = pr.getVisualBounds();
          if (vb.contains(x, y)) {
            final RenderableSpot spot = pr.renderable.getLowestRenderableSpot(x - vb.x, y - vb.y);
            if (spot != null) {
              return spot;
            }
          }
        }
      }
    }

    for (int i = this.flexItems.size() - 1; i >= 0; i--) {
      final BaseElementRenderable item = this.flexItems.get(i);
      if (!item.isDelegated() && item.contains(x, y)) {
        final RenderableSpot spot = item.getLowestRenderableSpot(x - item.getVisualX(), y - item.getVisualY());
        if (spot != null) {
          return spot;
        }
      }
    }

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (!pr.isDelegated()) {
          final Rectangle vb = pr.getVisualBounds();
          if (vb.contains(x, y)) {
            final RenderableSpot spot = pr.renderable.getLowestRenderableSpot(x - vb.x, y - vb.y);
            if (spot != null) {
              return spot;
            }
          }
        }
      }
    }

    return new RenderableSpot(this, x, y);
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    final boolean xVisible = isOverflowVisible(this.overflowX);
    final boolean yVisible = isOverflowVisible(this.overflowY);
    if (!(xVisible && yVisible)) {
      final Insets insets = this.getInsetsMarginBorder(false, false);
      if (x < insets.left || x >= (this.width - insets.right)
          || y < insets.top || y >= (this.height - insets.bottom)) {
        return new RenderableSpot(this, x, y);
      }
    }

    final SortedSet<PositionedRenderable> prs = this.positionedRenderables;
    final PositionedRenderable[] prArray = prs == null || prs.isEmpty() ? null : prs.toArray(PositionedRenderable.EMPTY_ARRAY);
    int index = prArray == null ? -1 : prArray.length - 1;

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (pr.renderable.getZIndex() < 0) {
          break;
        }
        if (!pr.isDelegated()) {
          final Rectangle vb = pr.getVisualBounds();
          if (vb.contains(x, y)) {
            final RenderableSpot spot = pr.renderable.hitTest(x - vb.x, y - vb.y);
            if (spot != null) {
              return spot;
            }
          }
        }
      }
    }

    for (int i = this.flexItems.size() - 1; i >= 0; i--) {
      final BaseElementRenderable item = this.flexItems.get(i);
      if (!item.isDelegated() && item.contains(x, y)) {
        final RenderableSpot spot = item.hitTest(x - item.getVisualX(), y - item.getVisualY());
        if (spot != null) {
          return spot;
        }
      }
    }

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (!pr.isDelegated()) {
          final Rectangle vb = pr.getVisualBounds();
          if (vb.contains(x, y)) {
            final RenderableSpot spot = pr.renderable.hitTest(x - vb.x, y - vb.y);
            if (spot != null) {
              return spot;
            }
          }
        }
      }
    }

    return new RenderableSpot(this, x, y);
  }

  @Override
  public Iterator<@NonNull ? extends Renderable> getRenderables(final boolean topFirst) {
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs == null || prs.isEmpty()) {
      if (!topFirst) {
        return this.flexItems.iterator();
      }
      final List<@NonNull Renderable> list = new ArrayList<>(this.flexItems);
      Collections.reverse(list);
      return list.iterator();
    }
    final List<@NonNull Renderable> all = new ArrayList<>(this.flexItems.size() + prs.size());
    final List<@NonNull Renderable> nonNeg = new ArrayList<>();
    for (final PositionedRenderable pr : prs) {
      if (pr.renderable.getZIndex() < 0) {
        all.add(pr.renderable);
      } else {
        nonNeg.add(pr.renderable);
      }
    }
    all.addAll(this.flexItems);
    all.addAll(nonNeg);
    if (topFirst) {
      Collections.reverse(all);
    }
    return all.iterator();
  }

  @Override
  public void repaint(final ModelNode modelNode) {
    // NOP
  }

  @Override
  public Color getPaintedBackgroundColor() {
    return this.backgroundColor;
  }

  @Override
  public String toString() {
    return "RFlex[this=" + System.identityHashCode(this) + ",node=" + this.modelNode + "]";
  }
}
