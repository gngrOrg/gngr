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

import java.awt.Adjustable;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.AdjustmentEvent;
import java.awt.event.AdjustmentListener;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

import javax.swing.JScrollBar;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.ScrollLogicalPosition;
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
class RFlex extends BaseBlockyRenderable implements ScrollableRenderable {
  private static final ThreadLocal<Boolean> MIN_CONTENT_WIDTH_PASS = ThreadLocal.withInitial(() -> Boolean.FALSE);
  private static final ThreadLocal<Boolean> MIN_CONTENT_HEIGHT_PASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

  private final int listNesting;
  private final HtmlRendererContext rendererContext;
  private final FrameContext frameContext;

  private final List<@NonNull BaseElementRenderable> flexItems = new ArrayList<>();
  private SortedSet<@NonNull PositionedRenderable> positionedRenderables;
  private int otherOrdinal;
  private Integer firstBaselineOffset = null;

  protected JScrollBar vScrollBar;
  protected JScrollBar hScrollBar;
  protected boolean hasHScrollBar = false;
  protected boolean hasVScrollBar = false;
  private boolean activeHScrollBar = false;
  private boolean activeVScrollBar = false;
  private int scrollX = 0;
  private int scrollY = 0;
  private int contentWidth = 0;
  private int contentHeight = 0;
  private boolean resettingScrollBars = false;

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

    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    final boolean xVisible = isOverflowVisibleX();
    final boolean yVisible = isOverflowVisibleY();
    final boolean noScrolls = !(this.hasHScrollBar || this.hasVScrollBar);
    final Graphics paintG;
    if (xVisible && yVisible && noScrolls) {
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

    if (this.hasHScrollBar && this.hScrollBar != null) {
      final int hsbW = Math.max(0, this.width - insets.left - insets.right);
      if (hsbW > 0) {
        final Graphics sbg = g.create(insets.left, this.height - insets.bottom, hsbW, SCROLL_BAR_THICKNESS);
        try {
          this.hScrollBar.paint(sbg);
        } finally {
          sbg.dispose();
        }
      }
    }
    if (this.hasVScrollBar && this.vScrollBar != null) {
      final int vsbH = Math.max(0, this.height - insets.top - insets.bottom);
      if (vsbH > 0) {
        final Graphics sbg = g.create(this.width - insets.right, insets.top, SCROLL_BAR_THICKNESS, vsbH);
        try {
          this.vScrollBar.paint(sbg);
        } finally {
          sbg.dispose();
        }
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
    this.applyStyle(availWidth, availHeight);

    final RenderState initialRs = this.modelNode.getRenderState();
    final boolean hauto = this.overflowX == RenderState.OVERFLOW_AUTO;
    final boolean vauto = this.overflowY == RenderState.OVERFLOW_AUTO;
    boolean hscroll = this.overflowX == RenderState.OVERFLOW_SCROLL;
    boolean vscroll = this.overflowY == RenderState.OVERFLOW_SCROLL;

    final boolean overrideNoWrap = RenderThreadState.getState().overrideNoWrap;
    final boolean minContentWidthPass = MIN_CONTENT_WIDTH_PASS.get().booleanValue();
    final boolean minContentHeightPass = MIN_CONTENT_HEIGHT_PASS.get().booleanValue();
    final boolean isIntrinsicProbe = overrideNoWrap || minContentWidthPass || minContentHeightPass;

    RenderState finalRs = initialRs;
    Insets finalInsetsMB = RBlockViewport.ZERO_INSETS;
    int finalVpW = 0;
    int finalVpH = 0;
    int finalContentW = 0;
    int finalContentH = 0;
    Integer rawBaseline = null;

    for (int pass = 0; pass < 3; pass++) {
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
      finalRs = rs;
      final Insets insetsNoScroll = this.getInsets(false, false);
      Insets insets = this.getInsets(hscroll, vscroll);
      final int insetsW = insets.left + insets.right;
      final int insetsH = insets.top + insets.bottom;
      final int scrollW = vscroll ? SCROLL_BAR_THICKNESS : 0;
      final int scrollH = hscroll ? SCROLL_BAR_THICKNESS : 0;

      final Integer forcedW = this.getForcedContentWidth();
      final Integer forcedH = this.getForcedContentHeight();
      final boolean ignoreW = this.isIgnoreDeclaredWidth();
      final boolean ignoreH = this.isIgnoreDeclaredHeight();
      final boolean suppressAutoMargins = this.isSuppressAutoMargins();

      final int baseAvailW = Math.max(0, availWidth - (insetsNoScroll.left + insetsNoScroll.right));
      final int baseAvailH = Math.max(0, availHeight - (insetsNoScroll.top + insetsNoScroll.bottom));
      final int tentativeAvailW = Math.max(0, availWidth - insetsW);
      final int tentativeAvailH = Math.max(0, availHeight - insetsH);

      final Integer containerMinW;
      final Integer containerMaxW;
      final Integer definiteInnerW;
      final Integer dw;
      if (forcedW != null) {
        dw = null;
        definiteInnerW = Integer.valueOf(Math.max(0, forcedW.intValue() - scrollW));
        containerMinW = null;
        containerMaxW = null;
      } else if (ignoreW) {
        dw = null;
        definiteInnerW = null;
        containerMinW = null;
        containerMaxW = null;
      } else {
        final Integer rawMaxW = getDeclaredMaxWidth(rs, baseAvailW);
        containerMaxW = rawMaxW == null ? null
            : Integer.valueOf(Math.max(0, adjustWidthForBoxSizing(rs, rawMaxW.intValue()) - scrollW));
        final Integer rawMinW = getDeclaredMinWidth(rs, baseAvailW);
        containerMinW = rawMinW == null ? null
            : Integer.valueOf(Math.max(0, adjustWidthForBoxSizing(rs, rawMinW.intValue()) - scrollW));
        final Integer rawDw = getDeclaredWidth(rs, Math.max(0, baseAvailW));
        dw = rawDw == null ? null
            : Integer.valueOf(Math.max(0, adjustWidthForBoxSizing(rs, rawDw.intValue()) - scrollW));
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
        definiteInnerH = Integer.valueOf(Math.max(0, forcedH.intValue() - scrollH));
        containerMinH = null;
        containerMaxH = null;
      } else if (ignoreH) {
        definiteInnerH = null;
        containerMinH = null;
        containerMaxH = null;
      } else {
        final Integer rawMaxH = getDeclaredMaxHeight(rs, baseAvailH);
        containerMaxH = rawMaxH == null ? null
            : Integer.valueOf(Math.max(0, adjustHeightForBoxSizing(rs, rawMaxH.intValue()) - scrollH));
        final Integer rawMinH = getDeclaredMinHeight(rs, baseAvailH);
        containerMinH = rawMinH == null ? null
            : Integer.valueOf(Math.max(0, adjustHeightForBoxSizing(rs, rawMinH.intValue()) - scrollH));
        final int actualAvailH = containerMaxH != null ? Math.min(tentativeAvailH, containerMaxH.intValue()) : tentativeAvailH;
        final Integer rawDh = getDeclaredHeight(rs, Math.max(0, baseAvailH));
        final Integer dh = rawDh == null ? null
            : Integer.valueOf(Math.max(0, adjustHeightForBoxSizing(rs, rawDh.intValue()) - scrollH));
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
      Integer passRawBaseline = null;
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
            && (rs.getPosition() == RenderState.POSITION_STATIC
                || rs.getPosition() == RenderState.POSITION_RELATIVE
                || rs.getPosition() == RenderState.POSITION_STICKY)) {
          final Dimension changes = this.applyAutoStyles(availWidth - this.width, availHeight - this.height);
          if (changes != null) {
            this.width += changes.width;
            this.height += changes.height;
          }
          insets = this.getInsets(hscroll, vscroll);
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
            scheduleAbsChild(absChildren.get(absIdx++), effectiveContainerSpec,
                layoutResult.containerInnerWidth, layoutResult.containerInnerHeight);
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
          scheduleAbsChild(absChildren.get(absIdx++), effectiveContainerSpec,
              layoutResult.containerInnerWidth, layoutResult.containerInnerHeight);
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
          final int rawBl = chosen.getY() + (childBl != null ? childBl.intValue() : chosen.getHeight());
          passRawBaseline = Integer.valueOf(rawBl);
          int baseline = rawBl;
          if (!isOverflowVisible(this.overflowY) || hscroll) {
            final Insets mb = this.getInsetsMarginBorder(hscroll, vscroll);
            baseline = Math.max(mb.top, Math.min(baseline, Math.max(mb.top, this.height - mb.bottom)));
          }
          this.firstBaselineOffset = Integer.valueOf(baseline);
        }
      } finally {
        this.setActiveDefiniteContentSize(false, false);
      }

      this.activeHScrollBar = hscroll;
      this.activeVScrollBar = vscroll;
      try {
        this.drainDelayedPairsForSelf(pair -> this.importDelayedPair(pair, sizeOnly));
      } finally {
        this.activeHScrollBar = this.hasHScrollBar;
        this.activeVScrollBar = this.hasVScrollBar;
      }

      final Insets insetsMB = this.getInsetsMarginBorder(hscroll, vscroll);
      final int vpW = Math.max(0, this.width - insetsMB.left - insetsMB.right);
      final int vpH = Math.max(0, this.height - insetsMB.top - insetsMB.bottom);
      final int padRight = this.paddingInsets != null ? this.paddingInsets.right : 0;
      final int padBottom = this.paddingInsets != null ? this.paddingInsets.bottom : 0;
      int maxRight = vpW;
      int maxBottom = vpH;
      for (final BaseElementRenderable item : this.flexItems) {
        final int layoutRight = (item.getX() + item.getWidth() - insetsMB.left) + padRight;
        final int visualRight = item.getVisualX() + item.getVisualWidth() - insetsMB.left;
        maxRight = Math.max(maxRight, Math.max(layoutRight, visualRight));
        final int layoutBottom = (item.getY() + item.getHeight() - insetsMB.top) + padBottom;
        final int visualBottom = item.getVisualY() + item.getVisualHeight() - insetsMB.top;
        maxBottom = Math.max(maxBottom, Math.max(layoutBottom, visualBottom));
      }
      final Collection<PositionedRenderable> posRends = this.positionedRenderables;
      if (posRends != null) {
        for (final PositionedRenderable pr : posRends) {
          if (!pr.isFixed() && !(pr.renderable instanceof TranslatedRenderable)) {
            final Rectangle vb = pr.getVisualBounds();
            maxRight = Math.max(maxRight, vb.x + vb.width - insetsMB.left);
            maxBottom = Math.max(maxBottom, vb.y + vb.height - insetsMB.top);
          }
        }
      }

      final boolean needH = !isIntrinsicProbe && hauto && !hscroll && (maxRight > vpW);
      final boolean needV = !isIntrinsicProbe && vauto && !vscroll && (maxBottom > vpH);
      if ((needH || needV) && (pass < 2)) {
        hscroll |= needH;
        vscroll |= needV;
        continue;
      }

      finalInsetsMB = insetsMB;
      finalVpW = vpW;
      finalVpH = vpH;
      finalContentW = maxRight;
      finalContentH = maxBottom;
      rawBaseline = passRawBaseline;
      break;
    }

    if (!sizeOnly) {
      this.hasHScrollBar = hscroll;
      this.hasVScrollBar = vscroll;
      this.activeHScrollBar = hscroll;
      this.activeVScrollBar = vscroll;
      this.contentWidth = finalContentW;
      this.contentHeight = finalContentH;
      if (vscroll) {
        this.addComponent(this.getVScrollBar());
      } else {
        this.vScrollBar = null;
      }
      if (hscroll) {
        this.addComponent(this.getHScrollBar());
      } else {
        this.hScrollBar = null;
      }

      final int minScrollX = hscroll ? Math.min(0, finalVpW - this.contentWidth) : 0;
      final int minScrollY = vscroll ? Math.min(0, finalVpH - this.contentHeight) : 0;
      this.scrollX = hscroll ? Math.max(minScrollX, Math.min(0, this.scrollX)) : 0;
      this.scrollY = vscroll ? Math.max(minScrollY, Math.min(0, this.scrollY)) : 0;

      if ((this.scrollX != 0) || (this.scrollY != 0)) {
        this.shiftChildrenBy(this.scrollX, this.scrollY);
        if (rawBaseline != null) {
          int baseline = rawBaseline.intValue() + this.scrollY;
          if (!isOverflowVisible(this.overflowY) || hscroll) {
            baseline = Math.max(finalInsetsMB.top,
                Math.min(baseline, Math.max(finalInsetsMB.top, this.height - finalInsetsMB.bottom)));
          }
          this.firstBaselineOffset = Integer.valueOf(baseline);
        }
      }
      if (!isOverflowVisible(this.overflowX) || !isOverflowVisible(this.overflowY) || this.isScrollable()) {
        BaseElementRenderable.updateStickyDescendants(this);
      }

      if (hscroll || vscroll) {
        this.resetScrollBars(finalRs);
      }
    }

    this.sendGUIComponentsToParent();
    if (!sizeOnly) {
      this.sendDelayedPairsToParent();
    }
  }

  private void shiftChildrenBy(final int dx, final int dy) {
    if ((dx == 0) && (dy == 0)) {
      return;
    }
    for (final BaseElementRenderable item : this.flexItems) {
      item.setOrigin(item.getX() + dx, item.getY() + dy);
    }
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      for (final PositionedRenderable pr : prs) {
        if (!pr.isFixed() && !(pr.renderable instanceof TranslatedRenderable)) {
          pr.renderable.setOrigin(pr.renderable.getX() + dx, pr.renderable.getY() + dy);
        }
      }
    }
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
    final boolean isRelative = (position == RenderState.POSITION_RELATIVE) || (position == RenderState.POSITION_STICKY);
    final boolean isZIndexedStatic = (position == RenderState.POSITION_STATIC) && item.hasExplicitZIndex();
    if (isRelative || isZIndexedStatic) {
      final RenderableContainer containingBlock = RBlockViewport.getStackingContextAncestor(this);
      final int pairPos = (position == RenderState.POSITION_STICKY) ? RenderState.POSITION_STICKY : RenderState.POSITION_RELATIVE;
      this.addDelayedPair(new DelayedPair(this, containingBlock, item,
          null, null, null, null, null, null, null, 0, 0, pairPos));
      if (item instanceof RUIControl) {
        this.addComponent(((RUIControl) item).widget.getComponent());
      }
    }
  }

  private void scheduleAbsChild(final AbsChild absChild, final FlexLayoutSolver.ContainerSpec containerSpec,
      final int containerInnerWidth, final int containerInnerHeight) {
    final boolean absolute = absChild.position == RenderState.POSITION_ABSOLUTE;
    final RenderableContainer containingBlock = absolute
        ? RBlockViewport.getPositionedAncestor(this)
        : RBlockViewport.getRootContainer(this);
    absChild.renderable.setDelegator(null);
    if (absChild.renderable instanceof RBlock) {
      final RBlock rb = (RBlock) absChild.renderable;
      rb.setCollapseTop(false);
      rb.setCollapseBottom(false);
    }
    final int padLeft = this.paddingInsets != null ? this.paddingInsets.left : 0;
    final int padTop = this.paddingInsets != null ? this.paddingInsets.top : 0;
    final DelayedPair.FlexStaticPosition flexStaticPos = new DelayedPair.FlexStaticPosition(
        containerSpec, containerInnerWidth, containerInnerHeight,
        padLeft, padTop, mapAlignSelf(absChild.renderState.getAlignSelf()));
    final JStyleProperties style = absChild.element.getCurrentStyle();
    final DelayedPair pair = new DelayedPair(this, containingBlock, absChild.renderable,
        style.getLeft(), style.getRight(), style.getTop(), style.getBottom(),
        style.getWidth(), style.getHeight(), absChild.renderState, 0, 0, absChild.position, flexStaticPos);
    this.addDelayedPair(pair);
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
      } else if (c instanceof RFlex) {
        final RFlex flex = (RFlex) c;
        if (flex.hasDeclaredWidth() || !flex.isOverflowVisibleX()) {
          return false;
        }
        c = flex.getParentContainer();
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
    if ((item instanceof RBlock) && (declH == null)) {
      return ((RBlock) item).getContentIntrinsicWidths().maxContentWidth;
    }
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
    if ((item instanceof RBlock) && (declH == null)) {
      return ((RBlock) item).getContentIntrinsicWidths().minContentWidth;
    }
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
      final boolean verticalAlignable, final boolean isFloat, final boolean isFixed, final boolean isDelegated) {
    SortedSet<@NonNull PositionedRenderable> others = this.positionedRenderables;
    if (others == null) {
      others = new TreeSet<>(new ZIndexComparator());
      this.positionedRenderables = others;
    }
    others.add(new PositionedRenderable(renderable, verticalAlignable, this.otherOrdinal++, isFloat, isFixed, isDelegated));
    renderable.setParent(this);
    if (renderable instanceof RUIControl) {
      this.addComponent(((RUIControl) renderable).widget.getComponent());
    }
  }

  private void importDelayedPair(final DelayedPair pair, final boolean sizeOnly) {
    final BoundableRenderable r = pair.positionPairChild(sizeOnly);
    if (pair.isStackingDelegation || pair.isRelative) {
      this.addPositionedRenderable(r, false, false, false, false);
    } else {
      final Insets mb = this.getInsetsMarginBorder(false, false);
      r.setX(r.getX() + mb.left);
      r.setY(r.getY() + mb.top);
      r.setOriginalParent(this);
      if (!pair.isFixed && !this.createsStackingContext()) {
        this.addPositionedRenderable(r, false, false, false, true);
        final RenderableContainer sc = RBlockViewport.getStackingContextAncestor(this.container);
        if ((sc != null) && (sc != this)) {
          this.addDelayedPairFirst(DelayedPair.forStackingDelegation(this, sc, r));
        }
      } else {
        this.addPositionedRenderable(r, false, false, pair.isFixed, false);
      }
    }
  }

  @Override
  Integer getFlexFirstBaselineOffset() {
    return this.firstBaselineOffset;
  }

  @Override
  public void invalidateLayoutLocal() {
    super.invalidateLayoutLocal();
    if (this.hScrollBar != null) {
      this.hScrollBar.invalidate();
    }
    if (this.vScrollBar != null) {
      this.vScrollBar.invalidate();
    }
  }

  private JScrollBar getHScrollBar() {
    JScrollBar sb = this.hScrollBar;
    if (sb == null) {
      sb = new JScrollBar(Adjustable.HORIZONTAL);
      sb.addAdjustmentListener(new LocalAdjustmentListener(Adjustable.HORIZONTAL));
      this.hScrollBar = sb;
    }
    return sb;
  }

  private JScrollBar getVScrollBar() {
    JScrollBar sb = this.vScrollBar;
    if (sb == null) {
      sb = new JScrollBar(Adjustable.VERTICAL);
      sb.addAdjustmentListener(new LocalAdjustmentListener(Adjustable.VERTICAL));
      this.vScrollBar = sb;
    }
    return sb;
  }

  private void resetScrollBars(final RenderState renderState) {
    this.resettingScrollBars = true;
    try {
      final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
      final JScrollBar vsb = this.vScrollBar;
      if (vsb != null) {
        final int newValue = -this.scrollY;
        final int newExtent = Math.max(0, this.height - insets.top - insets.bottom);
        final int newMin = 0;
        final int newMax = Math.max(newExtent, this.contentHeight);
        vsb.setValues(newValue, newExtent, newMin, newMax);
        vsb.setUnitIncrement(RBlock.getVUnitIncrement(renderState));
        vsb.setBlockIncrement(newExtent);
      }
      final JScrollBar hsb = this.hScrollBar;
      if (hsb != null) {
        final int newValue = -this.scrollX;
        final int newExtent = Math.max(0, this.width - insets.left - insets.right);
        final int newMin = 0;
        final int newMax = Math.max(newExtent, this.contentWidth);
        hsb.setValues(newValue, newExtent, newMin, newMax);
      }
    } finally {
      this.resettingScrollBars = false;
    }
  }

  private void scrollToSBValue(final int orientation, final int value) {
    switch (orientation) {
    case Adjustable.HORIZONTAL:
      this.scrollHorizontalTo(-value);
      break;
    case Adjustable.VERTICAL:
      this.scrollVerticalTo(-value);
      break;
    default:
      break;
    }
  }

  private class LocalAdjustmentListener implements AdjustmentListener {
    private final int orientation;

    LocalAdjustmentListener(final int orientation) {
      this.orientation = orientation;
    }

    @Override
    public void adjustmentValueChanged(final AdjustmentEvent e) {
      if (RFlex.this.resettingScrollBars) {
        return;
      }
      switch (e.getAdjustmentType()) {
      case AdjustmentEvent.UNIT_INCREMENT:
      case AdjustmentEvent.UNIT_DECREMENT:
      case AdjustmentEvent.BLOCK_INCREMENT:
      case AdjustmentEvent.BLOCK_DECREMENT:
      case AdjustmentEvent.TRACK:
        RFlex.this.scrollToSBValue(this.orientation, e.getValue());
        break;
      default:
        break;
      }
    }
  }

  public final boolean isOverflowVisibleX() {
    return isOverflowVisible(this.overflowX);
  }

  public final boolean isOverflowVisibleY() {
    return isOverflowVisible(this.overflowY);
  }

  public int getScrollX() {
    return this.scrollX;
  }

  public int getScrollY() {
    return this.scrollY;
  }

  int getContentWidth() {
    return this.contentWidth;
  }

  int getContentHeight() {
    return this.contentHeight;
  }

  @Override
  public boolean hasHScrollBar() {
    return this.activeHScrollBar;
  }

  @Override
  public boolean hasVScrollBar() {
    return this.activeVScrollBar;
  }

  @Override
  public boolean isScrollable() {
    return this.hasHScrollBar || this.hasVScrollBar;
  }

  @Override
  public int getHorizontalScrollBarHeight() {
    return this.hasHScrollBar ? SCROLL_BAR_THICKNESS : 0;
  }

  @Override
  public int getVerticalScrollBarHeight() {
    return this.hasVScrollBar ? SCROLL_BAR_THICKNESS : 0;
  }

  @Override
  public RCollection getScrollViewport() {
    return this;
  }

  @Override
  public Point getScrollContentOrigin() {
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    return new Point(insets.left + this.scrollX, insets.top + this.scrollY);
  }

  public boolean scrollHorizontalTo(final int newScrollX) {
    if (!this.hasHScrollBar) {
      return false;
    }
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    final int vpWidth = Math.max(0, this.width - insets.left - insets.right);
    final int minScrollX = Math.min(0, vpWidth - this.contentWidth);
    final int clamped = Math.max(minScrollX, Math.min(0, newScrollX));
    final int diff = clamped - this.scrollX;
    if (diff == 0) {
      return false;
    }
    this.scrollX = clamped;
    this.shiftChildrenBy(diff, 0);
    BaseElementRenderable.updateStickyDescendants(this);
    this.resetScrollBars(null);
    this.updateWidgetBounds();
    this.repaint();
    return true;
  }

  public boolean scrollVerticalTo(final int newScrollY) {
    if (!this.hasVScrollBar) {
      return false;
    }
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    final int vpHeight = Math.max(0, this.height - insets.top - insets.bottom);
    final int minScrollY = Math.min(0, vpHeight - this.contentHeight);
    final int clamped = Math.max(minScrollY, Math.min(0, newScrollY));
    final int diff = clamped - this.scrollY;
    if (diff == 0) {
      return false;
    }
    this.scrollY = clamped;
    this.shiftChildrenBy(0, diff);
    BaseElementRenderable.updateStickyDescendants(this);
    if (this.firstBaselineOffset != null) {
      final int shifted = this.firstBaselineOffset.intValue() + diff;
      this.firstBaselineOffset = Integer.valueOf(
          Math.max(insets.top, Math.min(shifted, Math.max(insets.top, this.height - insets.bottom))));
    }
    this.resetScrollBars(null);
    this.updateWidgetBounds();
    this.repaint();
    return true;
  }

  @Override
  public boolean scrollByUnits(final int orientation, final int units) {
    final int offset = orientation == Adjustable.VERTICAL ? RBlock.getVUnitIncrement(null) * units : units;
    return this.scrollBy(orientation, offset);
  }

  @Override
  public boolean scrollBy(final int orientation, final int offset) {
    switch (orientation) {
    case Adjustable.HORIZONTAL:
      return this.scrollHorizontalTo(this.scrollX - offset);
    case Adjustable.VERTICAL:
      return this.scrollVerticalTo(this.scrollY - offset);
    default:
      return false;
    }
  }

  @Override
  public void scrollTo(final Rectangle bounds, final boolean xIfNeeded, final boolean yIfNeeded) {
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    if (hscroll || vscroll) {
      final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
      final int vpHeight = Math.max(0, this.height - insets.top - insets.bottom);
      final int vpWidth = Math.max(0, this.width - insets.left - insets.right);
      if (hscroll) {
        final int tentativeX = -bounds.x;
        if (!(xIfNeeded && (tentativeX <= this.scrollX) && ((-tentativeX + this.scrollX + bounds.width) <= vpWidth))) {
          this.scrollHorizontalTo(tentativeX);
        }
      }
      if (vscroll) {
        final int tentativeY = -bounds.y;
        if (!(yIfNeeded && (tentativeY <= this.scrollY) && ((-tentativeY + this.scrollY + bounds.height) <= vpHeight))) {
          this.scrollVerticalTo(tentativeY);
        }
      }
    }
  }

  @Override
  public void scrollTo(final Rectangle bounds, final ScrollLogicalPosition block, final ScrollLogicalPosition inline) {
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    if (hscroll || vscroll) {
      final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
      final int vpHeight = Math.max(0, this.height - insets.top - insets.bottom);
      final int vpWidth = Math.max(0, this.width - insets.left - insets.right);
      if (hscroll) {
        final Integer targetX = RBlock.computeAlignedOrigin(bounds.x, bounds.width, vpWidth, 0, this.scrollX, inline);
        if (targetX != null) {
          this.scrollHorizontalTo(targetX.intValue());
        }
      }
      if (vscroll) {
        final Integer targetY = RBlock.computeAlignedOrigin(bounds.y, bounds.height, vpHeight, 0, this.scrollY, block);
        if (targetY != null) {
          this.scrollVerticalTo(targetY.intValue());
        }
      }
    }
  }

  public void ensureVisible(final Point point) {
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    if (!(hscroll || vscroll)) {
      return;
    }
    final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
    int targetX = this.scrollX;
    int targetY = this.scrollY;
    if (hscroll) {
      if (point.x < insets.left) {
        targetX += (insets.left - point.x);
      } else if (point.x > (this.width - insets.right)) {
        targetX -= ((point.x - this.width) + insets.right);
      }
    }
    if (vscroll) {
      if (point.y < insets.top) {
        targetY += (insets.top - point.y);
      } else if (point.y > (this.height - insets.bottom)) {
        targetY -= ((point.y - this.height) + insets.bottom);
      }
    }
    if (targetX != this.scrollX) {
      this.scrollHorizontalTo(targetX);
    }
    if (targetY != this.scrollY) {
      this.scrollVerticalTo(targetY);
    }
  }

  @Override
  public void updateWidgetBounds(final int guiX, final int guiY) {
    super.updateWidgetBounds(guiX, guiY);
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    if (hscroll || vscroll) {
      final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
      if (hscroll) {
        final JScrollBar hsb = this.hScrollBar;
        if (hsb != null) {
          hsb.setBounds(guiX + insets.left, (guiY + this.height) - insets.bottom,
              Math.max(0, this.width - insets.left - insets.right), SCROLL_BAR_THICKNESS);
        }
      }
      if (vscroll) {
        final JScrollBar vsb = this.vScrollBar;
        if (vsb != null) {
          vsb.setBounds((guiX + this.width) - insets.right, guiY + insets.top,
              SCROLL_BAR_THICKNESS, Math.max(0, this.height - insets.top - insets.bottom));
        }
      }
    }
  }

  @Override
  public Rectangle getClipBounds() {
    final boolean xVisible = isOverflowVisibleX();
    final boolean yVisible = isOverflowVisibleY();
    if (xVisible && yVisible && !this.hasHScrollBar && !this.hasVScrollBar) {
      return null;
    }
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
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
    final int maxW = super.getVisualWidth();
    if (!isOverflowVisibleX() || this.hasHScrollBar) {
      return maxW;
    }
    int res = maxW;
    for (final BaseElementRenderable item : this.flexItems) {
      if (!item.isDelegated()) {
        res = Math.max(res, item.getVisualX() + item.getVisualWidth());
      }
    }
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      for (final PositionedRenderable pr : prs) {
        if (pr.isFixed()) {
          continue;
        }
        if (pr.renderable instanceof TranslatedRenderable) {
          Rectangle vb = pr.getVisualBounds();
          final Rectangle clip = pr.getClipBoundsInParent();
          if (clip != null) {
            vb = vb.intersection(clip);
            if (vb.isEmpty()) {
              continue;
            }
          }
          res = Math.max(res, vb.x + vb.width);
        } else {
          res = Math.max(res, pr.renderable.getVisualX() + pr.renderable.getVisualWidth());
        }
      }
    }
    return res;
  }

  @Override
  public int getVisualHeight() {
    final int maxH = super.getVisualHeight();
    if (!isOverflowVisibleY() || this.hasVScrollBar) {
      return maxH;
    }
    int res = maxH;
    for (final BaseElementRenderable item : this.flexItems) {
      if (!item.isDelegated()) {
        res = Math.max(res, item.getVisualY() + item.getVisualHeight());
      }
    }
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      for (final PositionedRenderable pr : prs) {
        if (pr.isFixed()) {
          continue;
        }
        if (pr.renderable instanceof TranslatedRenderable) {
          Rectangle vb = pr.getVisualBounds();
          final Rectangle clip = pr.getClipBoundsInParent();
          if (clip != null) {
            vb = vb.intersection(clip);
            if (vb.isEmpty()) {
              continue;
            }
          }
          res = Math.max(res, vb.y + vb.height);
        } else {
          res = Math.max(res, pr.renderable.getVisualY() + pr.renderable.getVisualHeight());
        }
      }
    }
    return res;
  }

  @Override
  public void setInnerWidth(final Integer newWidth) {
    if (newWidth == null) {
      return;
    }
    final Insets insets = this.getInsets(this.hasHScrollBar, this.hasVScrollBar);
    final RenderState rs = this.modelNode == null ? null : this.modelNode.getRenderState();
    this.width = adjustWidthForBoxSizing(rs, newWidth.intValue()) + insets.left + insets.right;
  }

  @Override
  public void setInnerHeight(final Integer newHeight) {
    if (newHeight == null) {
      return;
    }
    final Insets insets = this.getInsets(this.hasHScrollBar, this.hasVScrollBar);
    final RenderState rs = this.modelNode == null ? null : this.modelNode.getRenderState();
    this.height = adjustHeightForBoxSizing(rs, newHeight.intValue()) + insets.top + insets.bottom;
  }

  private static RenderableSpot hitTestPositionedChild(final PositionedRenderable pr, final int x, final int y,
      final boolean isHitTest) {
    if (pr.isDelegated()) {
      return null;
    }
    final Rectangle clip = pr.getClipBoundsInParent();
    if ((clip != null) && !clip.contains(x, y)) {
      return null;
    }
    final Renderable target = (pr.renderable instanceof TranslatedRenderable)
        ? ((TranslatedRenderable) pr.renderable).getChild()
        : pr.renderable;
    if (target instanceof RPositionedInline) {
      final Point offset = pr.getOffset();
      final int cx = x - offset.x - pr.renderable.getVisualX();
      final int cy = y - offset.y - pr.renderable.getVisualY();
      return isHitTest ? pr.renderable.hitTest(cx, cy) : pr.renderable.getLowestRenderableSpot(cx, cy);
    }
    final Rectangle vb = pr.getVisualBounds();
    if (vb.contains(x, y)) {
      final int cx = x - vb.x;
      final int cy = y - vb.y;
      return isHitTest ? pr.renderable.hitTest(cx, cy) : pr.renderable.getLowestRenderableSpot(cx, cy);
    }
    return null;
  }

  private RenderableSpot findChildSpot(final int x, final int y, final boolean isHitTest) {
    final boolean xVisible = isOverflowVisibleX();
    final boolean yVisible = isOverflowVisibleY();
    final boolean noScrolls = !(this.hasHScrollBar || this.hasVScrollBar);
    if (!(xVisible && yVisible && noScrolls)) {
      final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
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
        final RenderableSpot spot = hitTestPositionedChild(pr, x, y, isHitTest);
        if (spot != null) {
          return spot;
        }
      }
    }

    for (int i = this.flexItems.size() - 1; i >= 0; i--) {
      final BaseElementRenderable item = this.flexItems.get(i);
      if (!item.isDelegated() && item.contains(x, y)) {
        final int cx = x - item.getVisualX();
        final int cy = y - item.getVisualY();
        final RenderableSpot spot = isHitTest
            ? item.hitTest(cx, cy)
            : item.getLowestRenderableSpot(cx, cy);
        if (spot != null) {
          return spot;
        }
      }
    }

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        final RenderableSpot spot = hitTestPositionedChild(pr, x, y, isHitTest);
        if (spot != null) {
          return spot;
        }
      }
    }

    return new RenderableSpot(this, x, y);
  }

  @Override
  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    return this.findChildSpot(x, y, false);
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    return this.findChildSpot(x, y, true);
  }

  @Override
  protected Iterator<@NonNull ? extends Renderable> getSelectionRenderables() {
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs == null || prs.isEmpty()) {
      return this.flexItems.iterator();
    }
    final List<@NonNull Renderable> selectionList = new ArrayList<>(this.flexItems.size() + prs.size());
    selectionList.addAll(this.flexItems);
    for (final PositionedRenderable pr : prs) {
      if (!(pr.renderable instanceof TranslatedRenderable)) {
        selectionList.add(pr.renderable);
      }
    }
    return selectionList.iterator();
  }

  @Override
  public boolean paintSelection(final Graphics g, final boolean inSelection, final RenderableSpot startPoint,
      final RenderableSpot endPoint) {
    if (!isOverflowVisibleX() || !isOverflowVisibleY() || this.hasHScrollBar || this.hasVScrollBar) {
      final Graphics newG = g.create();
      try {
        final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
        newG.clipRect(insets.left, insets.top,
            Math.max(0, this.width - insets.left - insets.right),
            Math.max(0, this.height - insets.top - insets.bottom));
        return super.paintSelection(newG, inSelection, startPoint, endPoint);
      } finally {
        newG.dispose();
      }
    }
    return super.paintSelection(g, inSelection, startPoint, endPoint);
  }

  @Override
  public boolean extractSelectionText(final StringBuffer buffer, final boolean inSelection, final RenderableSpot startPoint,
      final RenderableSpot endPoint) {
    final String br = System.getProperty("line.separator");
    if (inSelection && (buffer.length() > 0) && !endsWith(buffer, br)) {
      buffer.append(br);
    }
    final boolean result = super.extractSelectionText(buffer, inSelection, startPoint, endPoint);
    if (result && (buffer.length() > 0) && !endsWith(buffer, br)) {
      buffer.append(br);
    }
    return result;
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
    this.repaint();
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
