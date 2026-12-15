/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The XAMJ Project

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

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.html.renderer;

import java.awt.Insets;
import java.awt.Point;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.style.HtmlInsets;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.RenderState;

public class DelayedPair {
  static final class FlexStaticPosition {
    final FlexLayoutSolver.ContainerSpec containerSpec;
    final int containerInnerWidth;
    final int containerInnerHeight;
    final int padLeft;
    final int padTop;
    final FlexLayoutSolver.AlignSelf alignSelf;

    FlexStaticPosition(final FlexLayoutSolver.ContainerSpec containerSpec,
        final int containerInnerWidth, final int containerInnerHeight,
        final int padLeft, final int padTop, final FlexLayoutSolver.AlignSelf alignSelf) {
      this.containerSpec = containerSpec;
      this.containerInnerWidth = containerInnerWidth;
      this.containerInnerHeight = containerInnerHeight;
      this.padLeft = padLeft;
      this.padTop = padTop;
      this.alignSelf = alignSelf;
    }
  }

  public final RenderableContainer containingBlock;
  private final RenderableContainer immediateContainingBlock;
  public final @NonNull BoundableRenderable child;
  private final String left;
  private final String top;
  private final String bottom;
  private final String right;
  private final String width;
  private final String height;
  private final RenderState rs;
  private final int initX;
  private final int initY;
  private final FlexStaticPosition flexStaticPos;
  final boolean isFixed;
  final boolean isRelative;
  final boolean isStackingDelegation;

  private boolean isAdded = false;

  public DelayedPair(final RenderableContainer immediateContainingBlock, final RenderableContainer containingBlock,
      final @NonNull BoundableRenderable child, final String left, final String right, final String top, final String bottom,
      final String width, final String height,
      final RenderState rs,
      final int initX, final int initY, final int position) {
    this(immediateContainingBlock, containingBlock, child, left, right, top, bottom, width, height, rs,
        initX, initY, position, null);
  }

  DelayedPair(final RenderableContainer immediateContainingBlock, final RenderableContainer containingBlock,
      final @NonNull BoundableRenderable child, final String left, final String right, final String top, final String bottom,
      final String width, final String height,
      final RenderState rs,
      final int initX, final int initY, final int position,
      final FlexStaticPosition flexStaticPos) {
    this(immediateContainingBlock, containingBlock, child, left, right, top, bottom, width, height, rs,
        initX, initY, position, flexStaticPos, false);
  }

  private DelayedPair(final RenderableContainer immediateContainingBlock, final RenderableContainer containingBlock,
      final @NonNull BoundableRenderable child, final String left, final String right, final String top, final String bottom,
      final String width, final String height,
      final RenderState rs,
      final int initX, final int initY, final int position,
      final FlexStaticPosition flexStaticPos, final boolean isStackingDelegation) {
    this.immediateContainingBlock = immediateContainingBlock;
    this.containingBlock = containingBlock;
    this.child = child;
    this.left = left;
    this.right = right;
    this.top = top;
    this.bottom = bottom;
    this.width = width;
    this.height = height;
    this.rs = rs;
    this.initX = initX;
    this.initY = initY;
    this.flexStaticPos = flexStaticPos;
    this.isStackingDelegation = isStackingDelegation;
    this.isFixed = !isStackingDelegation && (position == RenderState.POSITION_FIXED);
    this.isRelative = !isStackingDelegation && ((position == RenderState.POSITION_RELATIVE) || (position == RenderState.POSITION_STICKY));
  }

  static DelayedPair forStackingDelegation(final RenderableContainer immediateContainingBlock,
      final RenderableContainer stackingContext, final @NonNull BoundableRenderable child) {
    return new DelayedPair(immediateContainingBlock, stackingContext, child,
        null, null, null, null, null, null, null, 0, 0, RenderState.POSITION_STATIC, null, true);
  }

  private static Integer helperGetPixelSize(final String spec, final RenderState rs, final int avail) {
    if ((spec == null) || spec.isEmpty() || "auto".equalsIgnoreCase(spec)) {
      return null;
    }
    final int val = HtmlValues.getPixelSize(spec, rs, Integer.MIN_VALUE, avail);
    return val == Integer.MIN_VALUE ? null : Integer.valueOf(val);
  }

  private static Integer helperGetDimensionPixelSize(final String spec, final RenderState rs, final int avail) {
    final Integer val = helperGetPixelSize(spec, rs, avail);
    return (val == null || val.intValue() < 0) ? null : val;
  }

  private static Integer helperGetConstraintPixelSize(final String spec, final RenderState rs, final int avail) {
    if ((spec == null) || spec.isEmpty() || "auto".equalsIgnoreCase(spec) || "none".equalsIgnoreCase(spec)) {
      return null;
    }
    final int val = HtmlValues.getPixelSize(spec, rs, -1, avail);
    return val < 0 ? null : Integer.valueOf(val);
  }

  private static int clampContentSize(int size, final Integer minSize, final Integer maxSize) {
    if (maxSize != null) {
      size = Math.min(size, maxSize.intValue());
    }
    if (minSize != null) {
      size = Math.max(size, minSize.intValue());
    }
    return Math.max(0, size);
  }

  private static boolean isContainingBlockRtl(final RenderableContainer parent) {
    if (parent instanceof Renderable) {
      final ModelNode node = ((Renderable) parent).getModelNode();
      if (node instanceof HTMLElementImpl) {
        final JStyleProperties style = ((HTMLElementImpl) node).getCurrentStyle();
        return (style != null) && "rtl".equalsIgnoreCase(style.getDirection());
      }
    }
    return false;
  }

  private Point computeStaticPositionPoint(final RenderableContainer parent, final int effInitX, final int effInitY) {
    if (parent instanceof RPositionedInline) {
      final RPositionedInline rel = (RPositionedInline) parent;
      if (this.immediateContainingBlock == parent) {
        return new Point(effInitX - rel.getX(), effInitY - rel.getY());
      }
      final Point tp = this.immediateContainingBlock.getOriginRelativeTo(rel.getHostViewport());
      tp.translate(effInitX, effInitY);
      if (this.immediateContainingBlock instanceof RBlock) {
        final RBlock immediateBlock = (RBlock) this.immediateContainingBlock;
        tp.translate(immediateBlock.bodyLayout.getX(), immediateBlock.bodyLayout.getY());
      } else if (this.immediateContainingBlock instanceof RFlex) {
        final Point co = ((RFlex) this.immediateContainingBlock).getScrollContentOrigin();
        tp.translate(co.x, co.y);
      } else {
        final Insets immediateInsets = this.immediateContainingBlock.getInsetsMarginBorder(false, false);
        tp.translate(immediateInsets.left, immediateInsets.top);
      }
      tp.translate(-rel.getVisualX(), -rel.getVisualY());
      return tp;
    }
    if (this.immediateContainingBlock instanceof RPositionedInline) {
      final RPositionedInline rel = (RPositionedInline) this.immediateContainingBlock;
      final Point tp;
      if (this.isFixed && (parent instanceof RBlock)) {
        tp = rel.getOriginRelativeTo((RCollection) parent);
        final Insets mb = parent.getInsetsMarginBorder(false, false);
        tp.translate(-mb.left, -mb.top);
      } else {
        tp = (parent instanceof RCollection)
            ? rel.getOriginRelativeToAbs((RCollection) parent)
            : new Point(0, 0);
      }
      tp.translate(effInitX - rel.getX(), effInitY - rel.getY());
      return tp;
    }
    final Point tp;
    if (this.isFixed && (parent instanceof RBlock)) {
      final RBlock rb = (RBlock) parent;
      final Insets mb = rb.getInsetsMarginBorder(false, false);
      if (this.immediateContainingBlock == parent) {
        tp = new Point(rb.bodyLayout.getX() - mb.left, rb.bodyLayout.getY() - mb.top);
      } else {
        tp = this.immediateContainingBlock.getOriginRelativeTo((RCollection) parent);
        tp.translate(-mb.left, -mb.top);
      }
    } else {
      tp = (parent instanceof RCollection)
          ? this.immediateContainingBlock.getOriginRelativeToAbs((RCollection) parent)
          : new Point(0, 0);
    }
    tp.translate(effInitX, effInitY);

    if (this.immediateContainingBlock != parent) {
      if (this.immediateContainingBlock instanceof RBlock) {
        final RBlock immediateBlock = (RBlock) this.immediateContainingBlock;
        tp.translate(immediateBlock.bodyLayout.getX(), immediateBlock.bodyLayout.getY());
      } else if (this.immediateContainingBlock instanceof RFlex) {
        final Point co = ((RFlex) this.immediateContainingBlock).getScrollContentOrigin();
        tp.translate(co.x, co.y);
      } else {
        final Insets immediateInsets = this.immediateContainingBlock.getInsetsMarginBorder(false, false);
        tp.translate(immediateInsets.left, immediateInsets.top);
      }
    }
    return tp;
  }

  private Integer getLeft(final RenderState effRs, final int cbW) {
    return helperGetPixelSize(left, effRs, cbW);
  }

  private Integer getWidth(final RenderState effRs, final int cbW) {
    return helperGetDimensionPixelSize(width, effRs, cbW);
  }

  private Integer getHeight(final RenderState effRs, final int cbH) {
    return helperGetDimensionPixelSize(height, effRs, cbH);
  }

  private Integer getRight(final RenderState effRs, final int cbW) {
    return helperGetPixelSize(right, effRs, cbW);
  }

  private Integer getTop(final RenderState effRs, final int cbH) {
    return helperGetPixelSize(top, effRs, cbH);
  }

  private Integer getBottom(final RenderState effRs, final int cbH) {
    return helperGetPixelSize(bottom, effRs, cbH);
  }

  public @NonNull BoundableRenderable positionPairChild() {
    return positionPairChild(false);
  }

  public @NonNull BoundableRenderable positionPairChild(final boolean sizeOnly) {
    if (this.isStackingDelegation) {
      final TranslatedRenderable tr = new TranslatedRenderable(this.child);
      this.child.setDelegator(tr);
      return tr;
    }
    final RenderableContainer parent = this.containingBlock;
    if (isRelative) {
      final RElement rChild = (RElement) this.child;
      rChild.setupRelativePosition(this.immediateContainingBlock);
      TranslatedRenderable tr = new TranslatedRenderable(rChild);
      rChild.setDelegator(tr);
      return tr;
    }

    final BoundableRenderable child = this.child;
    final int cbW = Math.max(0, parent.getInnerWidth());
    final int cbH = Math.max(0, parent.getInnerHeight());
    final RenderState effRs = this.rs != null ? this.rs
        : (child.getModelNode() != null ? child.getModelNode().getRenderState() : null);

    final Integer leftVal = this.getLeft(effRs, cbW);
    final Integer rightVal = this.getRight(effRs, cbW);
    final Integer topVal = this.getTop(effRs, cbH);
    final Integer bottomVal = this.getBottom(effRs, cbH);
    final Integer declaredW = this.getWidth(effRs, cbW);
    final Integer declaredH = this.getHeight(effRs, cbH);

    final HtmlInsets marginInsets = effRs != null ? effRs.getMarginInsets() : null;
    final boolean mLeftAuto = (marginInsets != null) && (marginInsets.leftType == HtmlInsets.TYPE_AUTO);
    final boolean mRightAuto = (marginInsets != null) && (marginInsets.rightType == HtmlInsets.TYPE_AUTO);
    final boolean mTopAuto = (marginInsets != null) && (marginInsets.topType == HtmlInsets.TYPE_AUTO);
    final boolean mBottomAuto = (marginInsets != null) && (marginInsets.bottomType == HtmlInsets.TYPE_AUTO);

    boolean widthIsDefiniteForAutoMargins = false;
    boolean heightIsDefiniteForAutoMargins = false;
    Point precomputedStaticTp = null;

    if (child instanceof BaseElementRenderable) {
      final BaseElementRenderable childElem = (BaseElementRenderable) child;
      if (childElem instanceof RBlock) {
        final RBlock rb = (RBlock) childElem;
        rb.setCollapseTop(false);
        rb.setCollapseBottom(false);
      }
      childElem.setDelegator(null);
      childElem.applyStyle(cbW, cbH);
      final Insets childInsets = childElem.getInsets(false, false);
      final int insetsW = childInsets.left + childInsets.right;
      final int insetsH = childInsets.top + childInsets.bottom;

      Integer minW = null;
      Integer maxW = null;
      Integer minH = null;
      Integer maxH = null;
      final ModelNode modelNode = childElem.getModelNode();
      if (modelNode instanceof HTMLElementImpl) {
        final JStyleProperties style = ((HTMLElementImpl) modelNode).getCurrentStyle();
        if (style != null) {
          final Integer rawMinW = helperGetConstraintPixelSize(style.getMinWidth(), effRs, cbW);
          final Integer rawMaxW = helperGetConstraintPixelSize(style.getMaxWidth(), effRs, cbW);
          final Integer rawMinH = helperGetConstraintPixelSize(style.getMinHeight(), effRs, cbH);
          final Integer rawMaxH = helperGetConstraintPixelSize(style.getMaxHeight(), effRs, cbH);
          minW = rawMinW == null ? null : Integer.valueOf(childElem.adjustWidthForBoxSizing(effRs, rawMinW.intValue()));
          maxW = rawMaxW == null ? null : Integer.valueOf(childElem.adjustWidthForBoxSizing(effRs, rawMaxW.intValue()));
          minH = rawMinH == null ? null : Integer.valueOf(childElem.adjustHeightForBoxSizing(effRs, rawMinH.intValue()));
          maxH = rawMaxH == null ? null : Integer.valueOf(childElem.adjustHeightForBoxSizing(effRs, rawMaxH.intValue()));
        }
      }

      final boolean isReplaced = (childElem instanceof RUIControl);
      int layoutAvailW = cbW;
      Integer forcedContentW = null;
      if (declaredW != null) {
        final int cw = childElem.adjustWidthForBoxSizing(effRs, declaredW.intValue());
        forcedContentW = Integer.valueOf(clampContentSize(cw, minW, maxW));
        widthIsDefiniteForAutoMargins = true;
      } else if (!isReplaced && (leftVal != null) && (rightVal != null)) {
        final int tentativeW = Math.max(0, cbW - leftVal.intValue() - rightVal.intValue() - insetsW);
        int clampedW = tentativeW;
        boolean constrained = false;
        if ((maxW != null) && (clampedW > maxW.intValue())) {
          clampedW = maxW.intValue();
          constrained = true;
        }
        if ((minW != null) && (clampedW < minW.intValue())) {
          clampedW = minW.intValue();
          constrained = true;
        }
        forcedContentW = Integer.valueOf(Math.max(0, clampedW));
        widthIsDefiniteForAutoMargins = constrained;
      } else {
        forcedContentW = null;
        widthIsDefiniteForAutoMargins = isReplaced;
        if (!isReplaced) {
          if ((leftVal != null) && (rightVal == null)) {
            layoutAvailW = Math.max(0, cbW - leftVal.intValue());
          } else if ((leftVal == null) && (rightVal != null)) {
            layoutAvailW = Math.max(0, cbW - rightVal.intValue());
          } else if ((leftVal == null) && (rightVal == null) && (this.flexStaticPos == null)) {
            precomputedStaticTp = computeStaticPositionPoint(parent, this.initX, this.initY);
            layoutAvailW = Math.max(0, cbW - precomputedStaticTp.x);
          } else {
            layoutAvailW = cbW;
          }
        }
      }

      Integer forcedContentH = null;
      if (declaredH != null) {
        final int ch = childElem.adjustHeightForBoxSizing(effRs, declaredH.intValue());
        forcedContentH = Integer.valueOf(clampContentSize(ch, minH, maxH));
        heightIsDefiniteForAutoMargins = true;
      } else if (!isReplaced && (topVal != null) && (bottomVal != null)) {
        final int tentativeH = Math.max(0, cbH - topVal.intValue() - bottomVal.intValue() - insetsH);
        int clampedH = tentativeH;
        boolean constrained = false;
        if ((maxH != null) && (clampedH > maxH.intValue())) {
          clampedH = maxH.intValue();
          constrained = true;
        }
        if ((minH != null) && (clampedH < minH.intValue())) {
          clampedH = minH.intValue();
          constrained = true;
        }
        forcedContentH = Integer.valueOf(Math.max(0, clampedH));
        heightIsDefiniteForAutoMargins = constrained;
      } else {
        forcedContentH = null;
        heightIsDefiniteForAutoMargins = isReplaced;
      }

      childElem.setAbsLayoutOverrides(forcedContentW, forcedContentH, Integer.valueOf(cbW), Integer.valueOf(cbH));
      try {
        if (childElem instanceof BaseBlockyRenderable) {
          ((BaseBlockyRenderable) childElem).layout(layoutAvailW, cbH, false, false, null, sizeOnly);
        } else {
          childElem.layout(layoutAvailW, cbH, sizeOnly);
        }
      } finally {
        childElem.clearAbsLayoutOverrides();
      }

      if (childElem.getParentContainer() != parent) {
        childElem.forwardGUIComponentsTo(parent);
        childElem.forwardEscapingDelayedPairsTo(parent);
      }
    } else if (child instanceof RElement) {
      ((RElement) child).layout(cbW, cbH, sizeOnly);
    }

    final Point tp;
    if (this.flexStaticPos != null) {
      final FlexLayoutSolver.StaticPosition staticPos = FlexLayoutSolver.computeAbsoluteStaticPosition(
          this.flexStaticPos.containerSpec,
          this.flexStaticPos.containerInnerWidth,
          this.flexStaticPos.containerInnerHeight,
          child.getWidth(),
          child.getHeight(),
          this.flexStaticPos.alignSelf);
      tp = computeStaticPositionPoint(parent,
          this.flexStaticPos.padLeft + staticPos.x,
          this.flexStaticPos.padTop + staticPos.y);
    } else if (precomputedStaticTp != null) {
      tp = precomputedStaticTp;
    } else {
      tp = computeStaticPositionPoint(parent, this.initX, this.initY);
    }

    final boolean rtl = isContainingBlockRtl(parent);
    final int finalX;
    if ((leftVal != null) && (rightVal != null)) {
      if (widthIsDefiniteForAutoMargins) {
        final int rem = cbW - leftVal.intValue() - rightVal.intValue() - child.getWidth();
        if (mLeftAuto && mRightAuto) {
          if (rem >= 0) {
            finalX = leftVal.intValue() + (rem / 2);
          } else if (rtl) {
            finalX = leftVal.intValue() + rem;
          } else {
            finalX = leftVal.intValue();
          }
        } else if (mLeftAuto) {
          finalX = leftVal.intValue() + rem;
        } else if (mRightAuto) {
          finalX = leftVal.intValue();
        } else {
          finalX = rtl ? (cbW - (child.getWidth() + rightVal.intValue())) : leftVal.intValue();
        }
      } else {
        finalX = leftVal.intValue();
      }
    } else if (leftVal != null) {
      finalX = leftVal.intValue();
    } else if (rightVal != null) {
      finalX = cbW - (child.getWidth() + rightVal.intValue());
    } else {
      finalX = tp.x;
    }

    final int finalY;
    if ((topVal != null) && (bottomVal != null)) {
      if (heightIsDefiniteForAutoMargins) {
        final int rem = cbH - topVal.intValue() - bottomVal.intValue() - child.getHeight();
        if (mTopAuto && mBottomAuto) {
          finalY = topVal.intValue() + (rem / 2);
        } else if (mTopAuto) {
          finalY = topVal.intValue() + rem;
        } else {
          finalY = topVal.intValue();
        }
      } else {
        finalY = topVal.intValue();
      }
    } else if (topVal != null) {
      finalY = topVal.intValue();
    } else if (bottomVal != null) {
      finalY = cbH - (child.getHeight() + bottomVal.intValue());
    } else {
      finalY = tp.y;
    }

    child.setX(finalX);
    child.setY(finalY);

    return child;
  }

  @Override
  public String toString() {
    return "DP " + child + " containing block: " + containingBlock;
  }

  public synchronized boolean isAdded() {
    return isAdded;
  }

  public synchronized void markAdded() {
    isAdded = true;
  }

}
