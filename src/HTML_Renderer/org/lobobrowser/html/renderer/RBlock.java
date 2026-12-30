/*
 GNU LESSER GENERAL PUBLIC LICENSE
 Copyright (C) 2006 The Lobo Project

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
/*
 * Created on Apr 16, 2005
 */
package org.lobobrowser.html.renderer;

import java.awt.Adjustable;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.AdjustmentEvent;
import java.awt.event.AdjustmentListener;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.swing.JScrollBar;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.ScrollLogicalPosition;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.style.BlockRenderState;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.html.style.RenderThreadState;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.CollectionUtilities;
import org.w3c.dom.Element;
import org.w3c.dom.html.HTMLBodyElement;
import org.w3c.dom.html.HTMLDocument;
import org.w3c.dom.html.HTMLHtmlElement;

/**
 * Represents a HTML block in a rendered document, typically a DIV. The root
 * renderer node is of this type as well.
 * <p>
 * Immediately below an <code>RBlock</code> you will find a node of type
 * {@link RBlockViewport}.
 */
public class RBlock extends BaseBlockyRenderable implements ScrollableRenderable {
  private static final int MAX_CACHE_SIZE = 10;

  protected final FrameContext frameContext;
  protected final int listNesting;
  // protected final HtmlRendererContext rendererContext;
  protected final @NonNull RBlockViewport bodyLayout;

  // Used for relative positioning
  // private int relativeOffsetX = 0;
  // private int relativeOffsetY = 0;

  protected final Map<LayoutKey, LayoutValue> cachedLayout = new HashMap<>(5);

  protected RenderableSpot startSelection;
  protected RenderableSpot endSelection;
  protected JScrollBar vScrollBar;
  protected JScrollBar hScrollBar;
  protected boolean hasHScrollBar = false;
  protected boolean hasVScrollBar = false;

  // Validation-dependent variables...
  // private Dimension layoutSize = null;

  protected int defaultOverflowX = RenderState.OVERFLOW_NONE;
  protected int defaultOverflowY = RenderState.OVERFLOW_NONE;

  private LayoutKey lastLayoutKey = null;
  private LayoutValue lastLayoutValue = null;
  int forceLayoutCount = 0;

  public RBlock(final NodeImpl modelNode, final int listNesting, final UserAgentContext pcontext, final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final RenderableContainer parentContainer) {
    super(parentContainer, modelNode, pcontext);
    this.listNesting = listNesting;
    this.frameContext = frameContext;
    // this.rendererContext = rcontext;
    final RBlockViewport bl = new RBlockViewport(modelNode, this, this.getViewportListNesting(listNesting), pcontext, rcontext,
        frameContext,
        this);
    this.bodyLayout = bl;
    bl.setOriginalParent(this);
    // Initialize origin of RBlockViewport to be as far top-left as possible.
    // This will be corrected on first layout.
    bl.setX(Short.MAX_VALUE);
    bl.setY(Short.MAX_VALUE);
  }

  /**
   * Gets the width the vertical scrollbar has when shown.
   */
  public int getVScrollBarWidth() {
    return SCROLL_BAR_THICKNESS;
  }

  public void ensureVisible(final Point point) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    final int origX = bodyLayout.x;
    final int origY = bodyLayout.y;
    final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
    if (hscroll) {
      if (point.x < insets.left) {
        bodyLayout.x += (insets.left - point.x);
      } else if (point.x > (this.width - insets.right)) {
        bodyLayout.x -= ((point.x - this.width) + insets.right);
      }
    }
    if (vscroll) {
      if (point.y < insets.top) {
        bodyLayout.y += (insets.top - point.y);
      } else if (point.y > (this.height - insets.bottom)) {
        bodyLayout.y -= ((point.y - this.height) + insets.bottom);
      }
    }
    if (hscroll || vscroll) {
      this.correctViewportOrigin(insets, this.width, this.height);
      if ((origX != bodyLayout.x) || (origY != bodyLayout.y)) {
        this.resetScrollBars(null);
        // TODO: This could be paintImmediately.
        this.repaint();
      }
    }
  }

  private JScrollBar getHScrollBar() {
    JScrollBar sb = this.hScrollBar;
    if (sb == null) {
      // Should never go back to null
      sb = new WebScrollBar(Adjustable.HORIZONTAL);
      sb.addAdjustmentListener(new LocalAdjustmentListener(Adjustable.HORIZONTAL));
      this.hScrollBar = sb;
    }
    return sb;
  }

  private JScrollBar getVScrollBar() {
    JScrollBar sb = this.vScrollBar;
    if (sb == null) {
      // Should never go back to null
      sb = new WebScrollBar(Adjustable.VERTICAL);
      sb.addAdjustmentListener(new LocalAdjustmentListener(Adjustable.VERTICAL));
      this.vScrollBar = sb;
    }
    return sb;
  }

  // public final boolean couldBeScrollable() {
  // int overflow = this.getOverflow();
  // return overflow != OVERFLOW_NONE
  // && (overflow == OVERFLOW_SCROLL
  // || overflow == OVERFLOW_VERTICAL || overflow == OVERFLOW_AUTO);
  // }
  //
  public int getFirstLineHeight() {
    return this.bodyLayout.getFirstLineHeight();
  }

  public int getFirstBaselineOffset() {
    return this.bodyLayout.getFirstBaselineOffset();
  }

  @Override
  Integer getFlexFirstBaselineOffset() {
    final Integer vpBaseline = this.bodyLayout.getFlexFirstBaselineOffset();
    if (vpBaseline == null) {
      return null;
    }
    int baseline = this.bodyLayout.getY() + vpBaseline.intValue();
    if (!this.isOverflowVisibleY()) {
      final Insets mb = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
      baseline = Math.max(mb.top, Math.min(baseline, Math.max(mb.top, this.height - mb.bottom)));
    }
    return Integer.valueOf(baseline);
  }

  public void setSelectionEnd(final RenderableSpot rpoint) {
    this.endSelection = rpoint;
  }

  public void setSelectionStart(final RenderableSpot rpoint) {
    this.startSelection = rpoint;
  }

  public int getViewportListNesting(final int blockNesting) {
    return blockNesting;
  }

  @Override
  public Rectangle getClipBounds() {
    if (this.getModelNode() instanceof HTMLHtmlElement) {
      return null;
    }
    return super.getClipBounds();
  }

  @Override
  public Rectangle getClipBoundsWithoutInsets() {
    return this.getClipBounds();
  }

  @Override
  public void paintShifted(final Graphics g) {
    // TODO: Move this to common logic in BaseElementEenderable.pain();
    final RenderState rs = this.modelNode.getRenderState();
    if ((rs != null) && (rs.getVisibility() != RenderState.VISIBILITY_VISIBLE)) {
      // Just don't paint it.
      return;
    }

    this.prePaint(g);

    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    final RBlockViewport bodyLayout = this.bodyLayout;
    final int overflowX = this.overflowX;
    final int overflowY = this.overflowY;
    final boolean isHtmlElem = (this.getModelNode() instanceof HTMLHtmlElement);
    final boolean xVisible = (overflowX == RenderState.OVERFLOW_NONE) || (overflowX == RenderState.OVERFLOW_VISIBLE);
    final boolean yVisible = (overflowY == RenderState.OVERFLOW_NONE) || (overflowY == RenderState.OVERFLOW_VISIBLE);
    final boolean noScrolls = !(this.hasHScrollBar || this.hasVScrollBar);
    if (isHtmlElem || (xVisible && yVisible && noScrolls)) {
      bodyLayout.paint(g);
    } else {
      // Clip when potential scrolling or hidden overflow was requested.
      final int clipW = Math.max(0, this.width - insets.left - insets.right);
      final int clipH = Math.max(0, this.height - insets.top - insets.bottom);
      final Graphics newG = g.create(insets.left, insets.top, clipW, clipH);
      try {
        // Second, translate
        newG.translate(-insets.left, -insets.top);
        // Third, paint in clipped + translated region.
        bodyLayout.paint(newG);
      } finally {
        newG.dispose();
      }
    }

    // Paint FrameContext selection.
    // This is only done by root RBlock.

    final RenderableSpot start = this.startSelection;
    final RenderableSpot end = this.endSelection;
    final boolean inSelection = false;
    if ((start != null) && (end != null) && !start.equals(end)) {
      this.paintSelection(g, inSelection, start, end);
    }
    // Must paint scrollbars too.
    final JScrollBar hsb = this.hScrollBar;
    if (this.hasHScrollBar && (hsb != null)) {
      final int hsbW = Math.max(0, this.width - insets.left - insets.right);
      if (hsbW > 0) {
        final Graphics sbg = g.create(insets.left, this.height - insets.bottom, hsbW, SCROLL_BAR_THICKNESS);
        try {
          hsb.paint(sbg);
        } finally {
          sbg.dispose();
        }
      }
    }
    final JScrollBar vsb = this.vScrollBar;
    if (this.hasVScrollBar && (vsb != null)) {
      final int vsbH = Math.max(0, this.height - insets.top - insets.bottom);
      if (vsbH > 0) {
        final Graphics sbg = g.create(this.width - insets.right, insets.top, SCROLL_BAR_THICKNESS, vsbH);
        try {
          vsb.paint(sbg);
        } finally {
          sbg.dispose();
        }
      }
    }
    if (this.hasHScrollBar && this.hasVScrollBar) {
      final int cornerX = this.width - insets.right;
      final int cornerY = this.height - insets.bottom;
      final int cornerW = Math.max(0, Math.min(SCROLL_BAR_THICKNESS, this.width - cornerX));
      final int cornerH = Math.max(0, Math.min(SCROLL_BAR_THICKNESS, this.height - cornerY));
      WebScrollBarUI.paintCorner(g, cornerX, cornerY, cornerW, cornerH);
    }
  }

  public final void layout(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
      final int defaultOverflowX,
      final int defaultOverflowY, final boolean sizeOnly) {
    this.layout(availWidth, availHeight, expandWidth, expandHeight, null, defaultOverflowX, defaultOverflowY, sizeOnly);
  }

  public final void layout(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
      final FloatingBoundsSource floatBoundsSource, final boolean sizeOnly) {
    this.layout(availWidth, availHeight, expandWidth, expandHeight, floatBoundsSource, this.defaultOverflowX, this.defaultOverflowY,
        sizeOnly);
  }

  public final void layout(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
      final FloatingBoundsSource floatBoundsSource, final int defaultOverflowX, final int defaultOverflowY, final boolean sizeOnly) {
    try {
      this.doLayout(availWidth, availHeight, expandWidth, expandHeight, floatBoundsSource, defaultOverflowX, defaultOverflowY, sizeOnly);
    } finally {
      this.layoutUpTreeCanBeInvalidated = true;
      this.layoutDeepCanBeInvalidated = true;
      // this.renderStyleCanBeInvalidated = true;
    }
  }

  @Override
  public final void doLayout(final int availWidth, final int availHeight, final boolean sizeOnly) {
    // This is an override of an abstract method.
    this.doLayout(availWidth, availHeight, true, false, null, this.defaultOverflowX, this.defaultOverflowY, sizeOnly);
  }

  public void doLayout(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
      final FloatingBoundsSource floatBoundsSource,
      final int defaultOverflowX, final int defaultOverflowY, final boolean sizeOnly) {
    this.doLayout(availWidth, availHeight, expandWidth, expandHeight, floatBoundsSource, defaultOverflowX, defaultOverflowY, sizeOnly, true);
  }

  /**
   * Lays out and sets dimensions only if RBlock is invalid (or never before
   * layed out), if the parameters passed differ from the last layout, or if the
   * current font differs from the font for the last layout.
   *
   * @param availWidth
   * @param availHeight
   * @param useCache
   *          For testing. Should always be true.
   */
  private @Nullable List<HTMLElementImpl> inheritedFirstLetterOrigins = null;

  void setInheritedFirstLetterOrigins(final @Nullable List<HTMLElementImpl> origins) {
    this.inheritedFirstLetterOrigins = origins;
  }

  public void doLayout(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
      final FloatingBoundsSource floatBoundsSource,
      final int defaultOverflowX, final int defaultOverflowY, final boolean sizeOnly, final boolean useCache) {
    // Expected to be invoked in the GUI thread.
    final RenderState renderState = this.modelNode == null ? null : this.modelNode.getRenderState();
    final Font font = renderState == null ? null : renderState.getFont();
    final int whiteSpace = renderState == null ? RenderState.WS_NORMAL : renderState.getWhiteSpace();
    // Having whiteSpace == NOWRAP and having a NOWRAP override
    // are not exactly the same thing.
    final boolean overrideNoWrap = RenderThreadState.getState().overrideNoWrap;
    final boolean hasOverrides = this.hasLayoutOverrides()
        || (this.inheritedFirstLetterOrigins != null && !this.inheritedFirstLetterOrigins.isEmpty());
    final int nodeLayoutVersion = (this.modelNode instanceof NodeImpl) ? ((NodeImpl) this.modelNode).getLayoutVersion() : 0;
    final int docGlobalLayoutVersion = getDocGlobalLayoutVersion(this.modelNode);
    final LayoutKey key = new LayoutKey(availWidth, availHeight, expandWidth, expandHeight, floatBoundsSource, defaultOverflowX,
        defaultOverflowY, whiteSpace, font, renderState, overrideNoWrap,
        this.collapseTopMargin, this.collapseBottomMargin,
        this.isParentWidthDeclared(), this.isParentHeightDeclared(),
        nodeLayoutVersion, docGlobalLayoutVersion);
    final Map<LayoutKey, LayoutValue> cachedLayout = this.cachedLayout;
    LayoutValue value = null;
    if (useCache && !hasOverrides) {
      if (sizeOnly) {
        value = cachedLayout.get(key);
      } else if (Objects.equals(key, this.lastLayoutKey)) {
        value = this.lastLayoutValue;
      }
    }
    if (value == null) {
      value = this.forceLayout(renderState, availWidth, availHeight, expandWidth, expandHeight, floatBoundsSource, defaultOverflowX,
          defaultOverflowY, sizeOnly);
      if (hasOverrides) {
        this.lastLayoutKey = null;
        this.lastLayoutValue = null;
      } else if (sizeOnly) {
        this.lastLayoutKey = null;
        this.lastLayoutValue = null;
        if (!this.bodyLayout.hasExportableFloats()) {
          if (cachedLayout.size() >= MAX_CACHE_SIZE) {
            // Unlikely, but we should keep it bounded.
            cachedLayout.clear();
          }
          cachedLayout.put(key, value);
        }
      } else {
        this.lastLayoutKey = key;
        this.lastLayoutValue = value;
      }
    } else {
      this.marginInsets = copyInsets(value.marginInsets);
      this.borderInsets = value.borderInsets;
      this.paddingInsets = value.paddingInsets;
      this.collapsedMarginTopPos = value.collapsedMarginTopPos;
      this.collapsedMarginTopNeg = value.collapsedMarginTopNeg;
      this.ownCollapsedMarginTopPos = value.ownCollapsedMarginTopPos;
      this.ownCollapsedMarginTopNeg = value.ownCollapsedMarginTopNeg;
      this.collapsedMarginBottomPos = value.collapsedMarginBottomPos;
      this.collapsedMarginBottomNeg = value.collapsedMarginBottomNeg;
      this.selfCollapsed = value.selfCollapsed;
      this.canCollapseBottomWithChild = value.canCollapseBottomWithChild;
      this.collapsibleThrough = value.collapsibleThrough;
    }
    this.width = value.width;
    this.height = value.height;
    this.hasHScrollBar = value.hasHScrollBar;
    this.hasVScrollBar = value.hasVScrollBar;

    if (!sizeOnly && (!this.isOverflowVisibleX() || !this.isOverflowVisibleY()
        || this.isScrollable() || !(this.container instanceof Renderable))) {
      BaseElementRenderable.updateStickyDescendants(this);
    }

    // Even if we didn't do layout, the parent is
    // expected to have removed its GUI components.
    this.sendGUIComponentsToParent();

    // Even if we didn't do layout, the parent is
    // expected to have removed its delayed pairs.
    if (!sizeOnly) {
      this.sendDelayedPairsToParent();
    }
  }

  private final boolean correctViewportOrigin(final Insets insets, final int blockWidth, final int blockHeight) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    final int viewPortX = bodyLayout.x;
    final int viewPortY = bodyLayout.y;
    boolean corrected = false;
    final int visualWidth = bodyLayout.getVisualWidth();
    if (viewPortX > insets.left) {
      bodyLayout.x = insets.left;
      corrected = true;
    } else if (viewPortX < (blockWidth - insets.right - visualWidth)) {
      bodyLayout.x = Math.min(insets.left, blockWidth - insets.right - visualWidth);
      corrected = true;
    }
    if (viewPortY > insets.top) {
      bodyLayout.y = insets.top;
      corrected = true;
    } else if (viewPortY < (blockHeight - insets.bottom - bodyLayout.getVisualHeight())) {
      bodyLayout.y = Math.min(insets.top, blockHeight - insets.bottom - bodyLayout.getVisualHeight());
      corrected = true;
    }
    return corrected;
  }

  /**
   * Lays out the block without checking for prior dimensions.
   *
   * @param declaredWidth
   *          The declared width of the block.
   * @param declaredHeight
   *          The declared height of the block.
   * @param tentativeWidth
   *          Presumed width of the whole block (with margins).
   * @param tentativeHeight
   * @return
   */
  private final LayoutValue forceLayout(final RenderState renderState, final int availWidth, final int availHeight,
      final boolean expandWidth,
      final boolean expandHeight, final FloatingBoundsSource blockFloatBoundsSource, final int defaultOverflowX,
      final int defaultOverflowY, final boolean sizeOnly) {
    // Expected to be invoked in the GUI thread.
    // TODO: Not necessary to do full layout if only expandWidth or
    // expandHeight change (specifically in tables).
    this.forceLayoutCount++;
    RenderState rs = renderState;
    if (rs == null) {
      rs = new BlockRenderState(null);
    }

    // // Clear adjust() cache.
    // this.cachedAdjust.clear();

    // We reprocess the rendering state.
    // Probably doesn't need to be done in its entirety every time.
    this.applyStyle(availWidth, availHeight);

    final RBlockViewport bodyLayout = this.bodyLayout;
    final NodeImpl node = (NodeImpl) this.modelNode;
    if (node == null) {
      final Insets insets = this.getInsetsMarginBorder(false, false);
      return new LayoutValue(insets.left + insets.right, insets.bottom + insets.top, false, false,
          copyInsets(this.marginInsets), this.borderInsets, this.paddingInsets,
          this.collapsedMarginTopPos, this.collapsedMarginTopNeg,
          this.ownCollapsedMarginTopPos, this.ownCollapsedMarginTopNeg,
          this.collapsedMarginBottomPos, this.collapsedMarginBottomNeg,
          this.selfCollapsed, this.canCollapseBottomWithChild, this.collapsibleThrough);
    }

    Insets paddingInsets = this.paddingInsets;
    if (paddingInsets == null) {
      paddingInsets = RBlockViewport.ZERO_INSETS;
    }
    Insets borderInsets = this.borderInsets;
    if (borderInsets == null) {
      borderInsets = RBlockViewport.ZERO_INSETS;
    }
    Insets marginInsets = this.marginInsets;
    if (marginInsets == null) {
      marginInsets = RBlockViewport.ZERO_INSETS;

      // This causes a single trivial regression. Keeping it disabled for now, but worth checking out later.
      // this.marginInsets = marginInsets;
    }
    final int paddingTotalWidth = paddingInsets.left + paddingInsets.right;
    final int paddingTotalHeight = paddingInsets.top + paddingInsets.bottom;

    final boolean isHtmlElem = getModelNode() instanceof HTMLHtmlElement;
    final boolean rootHandlesH = this.rootHandlesViewportOverflow(true);
    final boolean rootHandlesV = this.rootHandlesViewportOverflow(false);

    int overflowX = this.overflowX;
    int overflowY = this.overflowY;
    if (this.modelNode instanceof HTMLDocument) {
      if (overflowX == RenderState.OVERFLOW_NONE) {
        overflowX = this.resolveDocumentViewportOverflow(defaultOverflowX, true);
      }
      if (overflowY == RenderState.OVERFLOW_NONE) {
        overflowY = this.resolveDocumentViewportOverflow(defaultOverflowY, false);
      }
      this.overflowX = overflowX;
      this.overflowY = overflowY;
    } else if (isHtmlElem) {
      if (rootHandlesH) {
        overflowX = RenderState.OVERFLOW_VISIBLE;
        this.overflowX = overflowX;
      } else if (overflowX == RenderState.OVERFLOW_NONE) {
        overflowX = defaultOverflowX;
      }
      if (rootHandlesV) {
        overflowY = RenderState.OVERFLOW_VISIBLE;
        this.overflowY = overflowY;
      } else if (overflowY == RenderState.OVERFLOW_NONE) {
        overflowY = defaultOverflowY;
      }
    } else if (this.modelNode instanceof HTMLBodyElement) {
      if (this.bodyOverflowPropagatedToViewport(true)) {
        overflowX = RenderState.OVERFLOW_VISIBLE;
        this.overflowX = overflowX;
      } else if (overflowX == RenderState.OVERFLOW_NONE) {
        overflowX = defaultOverflowX;
      }
      if (this.bodyOverflowPropagatedToViewport(false)) {
        overflowY = RenderState.OVERFLOW_VISIBLE;
        this.overflowY = overflowY;
      } else if (overflowY == RenderState.OVERFLOW_NONE) {
        overflowY = defaultOverflowY;
      }
    } else {
      if (overflowX == RenderState.OVERFLOW_NONE) {
        overflowX = defaultOverflowX;
      }
      if (overflowY == RenderState.OVERFLOW_NONE) {
        overflowY = defaultOverflowY;
      }
    }
    final boolean vauto = overflowY == RenderState.OVERFLOW_AUTO;
    boolean hscroll = overflowX == RenderState.OVERFLOW_SCROLL;
    final boolean hauto = overflowX == RenderState.OVERFLOW_AUTO;
    final boolean hhidden = overflowX == RenderState.OVERFLOW_HIDDEN;
    final boolean vhidden = overflowY == RenderState.OVERFLOW_HIDDEN;
    boolean vscroll = overflowY == RenderState.OVERFLOW_SCROLL;

    Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
    int insetsTotalWidth = insets.left + insets.right;
    int insetsTotalHeight = insets.top + insets.bottom;
    final int percentBaseWidth = Math.max(0, availWidth);
    final int percentBaseHeight = Math.max(0, availHeight);

    final Integer forcedW = this.getForcedContentWidth();
    final Integer forcedH = this.getForcedContentHeight();
    final boolean ignoreW = this.isIgnoreDeclaredWidth();
    final boolean ignoreH = this.isIgnoreDeclaredHeight();
    final boolean suppressAutoMargins = this.isSuppressAutoMargins();

    final Integer rawMaxWidth = (forcedW != null || ignoreW) ? null : getDeclaredMaxWidth(renderState, percentBaseWidth);
    final Integer declaredMaxWidth = rawMaxWidth == null ? null : Integer.valueOf(adjustWidthForBoxSizing(rs, rawMaxWidth));
    final Integer rawMaxHeight = (forcedH != null || ignoreH) ? null : getDeclaredMaxHeight(renderState, percentBaseHeight);
    final Integer declaredMaxHeight = rawMaxHeight == null ? null : Integer.valueOf(adjustHeightForBoxSizing(rs, rawMaxHeight));

    final Integer dw;
    final Integer dh;
    int declaredWidth;
    int declaredHeight;
    final Integer declaredMinWidth;
    final Integer declaredMinHeight;

    if (forcedW != null) {
      dw = forcedW;
      declaredWidth = forcedW.intValue();
      declaredMinWidth = null;
    } else if (ignoreW) {
      dw = null;
      declaredWidth = -1;
      declaredMinWidth = null;
    } else {
      final Integer rawDw = this.getDeclaredWidth(renderState, percentBaseWidth);
      dw = rawDw == null ? null : Integer.valueOf(adjustWidthForBoxSizing(rs, rawDw.intValue()));
      declaredWidth = dw == null ? -1 : dw.intValue();
      final Integer rawMinW = getDeclaredMinWidth(renderState, percentBaseWidth);
      declaredMinWidth = rawMinW == null ? null : Integer.valueOf(adjustWidthForBoxSizing(rs, rawMinW.intValue()));
      if (dw != null) {
        if (declaredMaxWidth != null) {
          declaredWidth = Math.min(declaredWidth, declaredMaxWidth.intValue());
        }
        if ((declaredMinWidth != null) && (declaredMinWidth.intValue() >= 0)) {
          declaredWidth = Math.max(declaredWidth, declaredMinWidth.intValue());
        }
      }
    }

    if (forcedH != null) {
      dh = forcedH;
      declaredHeight = forcedH.intValue();
      declaredMinHeight = null;
    } else if (ignoreH) {
      dh = null;
      declaredHeight = -1;
      declaredMinHeight = null;
    } else {
      final Integer rawDh = this.getDeclaredHeight(renderState, percentBaseHeight);
      dh = rawDh == null ? null : Integer.valueOf(adjustHeightForBoxSizing(rs, rawDh.intValue()));
      declaredHeight = dh == null ? -1 : dh.intValue();
      final Integer rawMinH = getDeclaredMinHeight(renderState, percentBaseHeight);
      declaredMinHeight = rawMinH == null ? null : Integer.valueOf(adjustHeightForBoxSizing(rs, rawMinH.intValue()));
      if (dh != null) {
        if (declaredMaxHeight != null) {
          declaredHeight = Math.min(declaredHeight, declaredMaxHeight.intValue());
        }
        if ((declaredMinHeight != null) && (declaredMinHeight.intValue() >= 0)) {
          declaredHeight = Math.max(declaredHeight, declaredMinHeight.intValue());
        }
      }
    }


    this.canCollapseBottomWithChild = (declaredHeight == -1);
    final boolean trackDefiniteHeight = !(this instanceof RAbstractCell);
    if (trackDefiniteHeight) {
      final boolean hasDefiniteHeight = (declaredHeight != -1) || (this.modelNode instanceof HTMLDocumentImpl);
      this.setActiveDefiniteContentHeight(hasDefiniteHeight);
    }
    bodyLayout.setInheritedFirstLetterOrigins(this.inheritedFirstLetterOrigins);
    try {

    // Remove all GUI components previously added by descendents
    // The RBlockViewport.layout() method is expected to add all of them
    // back.
    this.clearGUIComponents();

    int tentativeWidth;
    int tentativeHeight;

    // Step # 1: If there's no declared width and no width
    // expansion has been requested, compute shrink-to-fit width
    // from memoized min-content / max-content widths.
    tentativeWidth = declaredWidth == -1 ? availWidth : declaredWidth + insetsTotalWidth + paddingTotalWidth;
    tentativeHeight = declaredHeight == -1 ? availHeight : declaredHeight + insetsTotalHeight + paddingTotalHeight;

    if ((declaredWidth == -1) && !expandWidth) {
      final IntrinsicWidths contentIW = this.getContentIntrinsicWidths();
      final int shrinkContentW;
      if (RenderThreadState.getState().overrideNoWrap) {
        shrinkContentW = contentIW.maxContentWidth;
      } else {
        final int availContentW = Math.max(0, availWidth - insetsTotalWidth - paddingTotalWidth);
        shrinkContentW = Math.min(Math.max(contentIW.minContentWidth, availContentW), contentIW.maxContentWidth);
      }
      tentativeWidth = shrinkContentW + insetsTotalWidth + paddingTotalWidth;
    }

    // Step # 2: Do a layout with the tentativeWidth (adjusted if Step # 1 was done),
    // but in case overflow-y is "auto", then we check for possible overflow.

    if (declaredMaxWidth != null) {
      tentativeWidth = Math.min(tentativeWidth, declaredMaxWidth + insetsTotalWidth + paddingTotalWidth);
    }
    if (declaredMinWidth != null) {
      tentativeWidth = Math.max(tentativeWidth, declaredMinWidth + insetsTotalWidth + paddingTotalWidth);
    }
    if (declaredMaxHeight != null) {
      tentativeHeight = Math.min(tentativeHeight, declaredMaxHeight + insetsTotalHeight + paddingTotalHeight);
    }
    if (declaredMinHeight != null) {
      tentativeHeight = Math.max(tentativeHeight, declaredMinHeight + insetsTotalHeight + paddingTotalHeight);
    }

    FloatingBounds viewportFloatBounds = null;
    FloatingBounds blockFloatBounds = null;
    if (blockFloatBoundsSource != null) {
      blockFloatBounds = blockFloatBoundsSource.getChildBlockFloatingBounds(tentativeWidth);
      viewportFloatBounds = new ShiftedFloatingBounds(blockFloatBounds, -insets.left, -insets.right, -insets.top);
    }
    int desiredViewportWidth = tentativeWidth - insetsTotalWidth;
    final int desiredViewportHeight = tentativeHeight - insets.top - insets.bottom;
    final int maxY = vauto ? (declaredHeight == -1 ? availHeight : declaredHeight + paddingInsets.top) : -1;
    try {
      bodyLayout.layout(desiredViewportWidth, desiredViewportHeight, paddingInsets, maxY, viewportFloatBounds, sizeOnly);
    } catch (final SizeExceededException see) {
      // Getting this exception means that we need to add a vertical scrollbar.
      // We need to relayout and adjust insets and widths for scrollbar.
      vscroll = true;
      insets = this.getInsetsMarginBorder(hscroll, vscroll);
      insetsTotalWidth = insets.left + insets.right;
      desiredViewportWidth = tentativeWidth - insetsTotalWidth;
      if (blockFloatBounds != null) {
        viewportFloatBounds = new ShiftedFloatingBounds(blockFloatBounds, -insets.left, -insets.right, -insets.top);
      }
      bodyLayout.layout(desiredViewportWidth, desiredViewportHeight, paddingInsets, -1, viewportFloatBounds, sizeOnly);
    }

    if (marginInsets != this.marginInsets) {
      // Can happen because of margin top being absorbed from child
      final int prevInsetsTop = insets.top;
      insets = this.getInsetsMarginBorder(hscroll, vscroll);
      insetsTotalHeight = insets.top + insets.bottom;
      if ((blockFloatBounds != null) && (insets.top != prevInsetsTop)) {
        viewportFloatBounds = new ShiftedFloatingBounds(blockFloatBounds, -insets.left, -insets.right, -insets.top);
        this.clearGUIComponents();
        this.clearDelayedPairs();
        try {
          bodyLayout.layout(desiredViewportWidth, desiredViewportHeight, paddingInsets, maxY, viewportFloatBounds, sizeOnly);
        } catch (final SizeExceededException see) {
          vscroll = true;
          insets = this.getInsetsMarginBorder(hscroll, vscroll);
          insetsTotalWidth = insets.left + insets.right;
          desiredViewportWidth = tentativeWidth - insetsTotalWidth;
          viewportFloatBounds = new ShiftedFloatingBounds(blockFloatBounds, -insets.left, -insets.right, -insets.top);
          bodyLayout.layout(desiredViewportWidth, desiredViewportHeight, paddingInsets, -1, viewportFloatBounds, sizeOnly);
        }
      }
    }

    int bodyWidth = bodyLayout.width;
    int bodyHeight = bodyLayout.height;

    final boolean zeroVerticalChrome = (paddingInsets.top == 0) && (paddingInsets.bottom == 0)
        && (borderInsets.top == 0) && (borderInsets.bottom == 0);
    final boolean noHeightConstraint = ((declaredHeight == -1) || (declaredHeight == 0))
        && ((declaredMinHeight == null) || (declaredMinHeight.intValue() <= 0));
    this.collapsibleThrough = !suppressAutoMargins && !this.isMarginBoundary()
        && noHeightConstraint && zeroVerticalChrome
        && (bodyHeight == 0) && bodyLayout.canCollapseThrough();

    if (this.collapsibleThrough) {
      final int mergedPos = Math.max(this.collapsedMarginTopPos, this.collapsedMarginBottomPos);
      final int mergedNeg = Math.min(this.collapsedMarginTopNeg, this.collapsedMarginBottomNeg);
      this.collapsedMarginTopPos = mergedPos;
      this.collapsedMarginTopNeg = mergedNeg;
      this.collapsedMarginBottomPos = mergedPos;
      this.collapsedMarginBottomNeg = mergedNeg;
      this.selfCollapsed = true;
      final Insets mi = this.marginInsets;
      if (collapseTopMargin || collapseBottomMargin) {
        if (mi != null) {
          this.marginInsets = new Insets(0, mi.left, 0, mi.right);
          insets = this.getInsetsMarginBorder(hscroll, vscroll);
          insetsTotalHeight = insets.top + insets.bottom;
        }
      } else {
        final int mergedNet = mergedPos + mergedNeg;
        if (mi != null) {
          this.marginInsets = new Insets(mergedNet, mi.left, 0, mi.right);
          insets = this.getInsetsMarginBorder(hscroll, vscroll);
          insetsTotalHeight = insets.top + insets.bottom;
        } else if (mergedNet != 0) {
          this.marginInsets = new Insets(mergedNet, 0, 0, 0);
          insets = this.getInsetsMarginBorder(hscroll, vscroll);
          insetsTotalHeight = insets.top + insets.bottom;
        }
      }
    }

    int prelimBlockWidth = bodyWidth + insetsTotalWidth;
    int prelimBlockHeight = bodyHeight + insetsTotalHeight;
    final int adjDeclaredWidth = declaredWidth == -1 ? -1 : declaredWidth + insets.left + insets.right + paddingInsets.left
        + paddingInsets.right;
    final int adjDeclaredHeight = declaredHeight == -1 ? -1 : declaredHeight + insets.top + insets.bottom + paddingInsets.top
        + paddingInsets.bottom;

    // Adjust insets and other dimensions base on overflow-y=auto.
    if (hauto && (((adjDeclaredWidth != -1) && (prelimBlockWidth > adjDeclaredWidth)) || (prelimBlockWidth > tentativeWidth))) {
      hscroll = true;
      insets = this.getInsetsMarginBorder(hscroll, vscroll);
      insetsTotalHeight = insets.top + insets.bottom;
      prelimBlockHeight = bodyHeight + insetsTotalHeight;
    }

    int availableVisualHeight;
    if (adjDeclaredHeight != -1) {
      availableVisualHeight = adjDeclaredHeight - insetsTotalHeight;
    } else if (expandHeight) {
      availableVisualHeight = tentativeHeight - insetsTotalHeight;
    } else {
      availableVisualHeight = prelimBlockHeight - insetsTotalHeight;
      final int hScrollAdjust = hscroll ? SCROLL_BAR_THICKNESS : 0;
      if (declaredMaxHeight != null) {
        availableVisualHeight = Math.min(availableVisualHeight, declaredMaxHeight + paddingTotalHeight - hScrollAdjust);
      }
      if (declaredMinHeight != null) {
        availableVisualHeight = Math.max(availableVisualHeight, declaredMinHeight + paddingTotalHeight - hScrollAdjust);
      }
    }
    if ((vauto || vscroll) && (availableVisualHeight < bodyLayout.getVisualHeight())) {
      if (isHtmlElem) {
        prelimBlockHeight = bodyLayout.getVisualHeight() + insetsTotalHeight;
      } else {
        final boolean wasVScroll = vscroll;
        vscroll = true;
        insets = this.getInsetsMarginBorder(hscroll, vscroll);
        insetsTotalWidth = insets.left + insets.right;
        if (!wasVScroll) {
          desiredViewportWidth = tentativeWidth - insetsTotalWidth;
          if (blockFloatBounds != null) {
            viewportFloatBounds = new ShiftedFloatingBounds(blockFloatBounds, -insets.left, -insets.right, -insets.top);
          }
          this.clearGUIComponents();
          bodyLayout.layout(desiredViewportWidth, desiredViewportHeight, paddingInsets, -1, viewportFloatBounds, sizeOnly);
          bodyWidth = bodyLayout.width;
          bodyHeight = bodyLayout.height;
          prelimBlockWidth = bodyWidth + insetsTotalWidth;
          prelimBlockHeight = bodyHeight + insetsTotalHeight;
        }
      }
    }

    // final boolean visibleX = (overflowX == RenderState.OVERFLOW_VISIBLE) || (overflowX == RenderState.OVERFLOW_NONE);
    // final boolean visibleY = (overflowY == RenderState.OVERFLOW_VISIBLE) || (overflowY == RenderState.OVERFLOW_NONE);
    int resultingWidth;
    int resultingHeight;
    if (adjDeclaredWidth == -1) {
      resultingWidth = expandWidth ? Math.max(prelimBlockWidth, tentativeWidth) : prelimBlockWidth;
      if ((tentativeWidth > 0) && (hscroll || (hhidden && expandWidth)) && (resultingWidth > tentativeWidth)) {
        resultingWidth = hscroll ? Math.max(tentativeWidth, SCROLL_BAR_THICKNESS) : tentativeWidth;
      }
    } else {
      // resultingWidth = visibleX ? Math.max(prelimBlockWidth, adjDeclaredWidth) : adjDeclaredWidth;
      resultingWidth = adjDeclaredWidth;
    }
    if (!sizeOnly) {
      // Align horizontally now. This may change canvas height.
      final int alignmentXPercent = rs.getAlignXPercent();
      if (alignmentXPercent > 0) {
        // TODO: OPTIMIZATION: alignment should not be done in table cell
        // sizing determination.
        final int canvasWidth = Math.max(bodyLayout.width, resultingWidth - insets.left - insets.right);
        // Alignment is done afterwards because canvas dimensions might have
        // changed.
        bodyLayout.alignX(alignmentXPercent, canvasWidth, paddingInsets);
      }
    }

    if (adjDeclaredHeight == -1) {
      resultingHeight = expandHeight ? Math.max(prelimBlockHeight, tentativeHeight) : prelimBlockHeight;
      if ((tentativeHeight > 0) && (vscroll || (vhidden && expandHeight)) && (resultingHeight > tentativeHeight)) {
        resultingHeight = vscroll ? Math.max(tentativeHeight, SCROLL_BAR_THICKNESS) : tentativeHeight;
      }
    } else {
      // resultingHeight = visibleY ? Math.max(prelimBlockHeight, adjDeclaredHeight) : adjDeclaredHeight;
      resultingHeight = adjDeclaredHeight;
    }
    if (!sizeOnly) {
      // Align vertically now
      final int alignmentYPercent = rs.getAlignYPercent();
      if (alignmentYPercent > 0) {
        // TODO: OPTIMIZATION: alignment should not be done in table cell
        // sizing determination.
        final int canvasHeight = Math.max(bodyLayout.height, resultingHeight - insets.top - insets.bottom);
        // Alignment is done afterwards because canvas dimensions might have
        // changed.
        bodyLayout.alignY(alignmentYPercent, canvasHeight, paddingInsets);
      }
    }

    final int scrollWidth = vscroll ? SCROLL_BAR_THICKNESS : 0;
    if (declaredWidth >= 0) {
      resultingWidth = Math.min(resultingWidth, declaredWidth + paddingTotalWidth + insetsTotalWidth - scrollWidth);
    }

    if (declaredMaxWidth != null) {
      resultingWidth = Math.min(resultingWidth, declaredMaxWidth + paddingTotalWidth + insetsTotalWidth - scrollWidth);
    }
    if (declaredMinWidth != null) {
      resultingWidth = Math.max(resultingWidth, declaredMinWidth + paddingTotalWidth + insetsTotalWidth - scrollWidth);
    }

    final int scrollHeight = hscroll ? SCROLL_BAR_THICKNESS : 0;
    if (declaredHeight >= 0) {
      resultingHeight = Math.min(resultingHeight, declaredHeight + paddingTotalHeight + insetsTotalHeight - scrollHeight);
    }

    if (declaredMaxHeight != null) {
      resultingHeight = Math.min(resultingHeight, declaredMaxHeight + paddingTotalHeight + insetsTotalHeight - scrollHeight);
    }
    if (declaredMinHeight != null) {
      resultingHeight = Math.max(resultingHeight, declaredMinHeight + paddingTotalHeight + insetsTotalHeight - scrollHeight);
    }

    if (!suppressAutoMargins && (renderState.getPosition() == RenderState.POSITION_STATIC
        || renderState.getPosition() == RenderState.POSITION_RELATIVE
        || renderState.getPosition() == RenderState.POSITION_STICKY)) {
      final Dimension changes = this.applyAutoStyles(availWidth - resultingWidth, availHeight - resultingHeight);
      if (changes != null) {
        resultingWidth += changes.width;
        resultingHeight += changes.height;
      }
    }

    insets = getInsetsMarginBorder(hscroll, vscroll);
    this.width = resultingWidth;
    this.height = resultingHeight;
    this.hasHScrollBar = hscroll;
    this.hasVScrollBar = vscroll;
    if (!hscroll || (bodyLayout.x > insets.left)) {
      bodyLayout.x = insets.left;
    }
    if (!vscroll || (bodyLayout.y > insets.top)) {
      bodyLayout.y = insets.top;
    }

    if (!sizeOnly) {
      for (int delayedPass = 0; delayedPass < 3; delayedPass++) {
        bodyLayout.positionDelayed();
        final int curInnerW = Math.max(0, resultingWidth - insets.left - insets.right);
        final int curInnerH = Math.max(0, resultingHeight - insets.top - insets.bottom);
        final int checkW = isHtmlElem
            ? Math.max(curInnerW, Math.max(0, availWidth - insets.left - insets.right))
            : curInnerW;
        final int checkH = isHtmlElem
            ? Math.max(curInnerH, Math.max(0, availHeight - insets.top - insets.bottom))
            : curInnerH;
        final boolean needH = hauto && !hscroll && !rootHandlesH && (bodyLayout.getVisualWidth() > checkW);
        final boolean needV = vauto && !vscroll && !rootHandlesV && (bodyLayout.getVisualHeight() > checkH);
        if ((!needH && !needV) || (delayedPass >= 2)) {
          break;
        }
        hscroll |= needH;
        vscroll |= needV;
        insets = this.getInsetsMarginBorder(hscroll, vscroll);
        this.hasHScrollBar = hscroll;
        this.hasVScrollBar = vscroll;
        this.clearGUIComponents();
        final int retryVpW = Math.max(0, resultingWidth - insets.left - insets.right);
        final int retryVpH = Math.max(0, resultingHeight - insets.top - insets.bottom);
        final FloatingBounds retryFloatBounds = blockFloatBounds != null
            ? new ShiftedFloatingBounds(blockFloatBounds, -insets.left, -insets.right, -insets.top)
            : null;
        bodyLayout.layout(retryVpW, retryVpH, paddingInsets, -1, retryFloatBounds, false);
        final int alignmentXPercent = rs.getAlignXPercent();
        if (alignmentXPercent > 0) {
          final int canvasWidth = Math.max(bodyLayout.width, resultingWidth - insets.left - insets.right);
          bodyLayout.alignX(alignmentXPercent, canvasWidth, paddingInsets);
        }
        final int alignmentYPercent = rs.getAlignYPercent();
        if (alignmentYPercent > 0) {
          final int canvasHeight = Math.max(bodyLayout.height, resultingHeight - insets.top - insets.bottom);
          bodyLayout.alignY(alignmentYPercent, canvasHeight, paddingInsets);
        }
      }
    }

    if (vscroll) {
      final JScrollBar sb = this.getVScrollBar();
      this.addComponent(sb);
      // Bounds set by updateWidgetBounds
    } else {
      this.vScrollBar = null;
    }
    if (hscroll) {
      final JScrollBar sb = this.getHScrollBar();
      this.addComponent(sb);
      // Bounds set by updateWidgetBounds
    } else {
      this.hScrollBar = null;
    }

    if (hscroll || vscroll) {
      // In this case, viewport origin should not be reset.
      // We don't want to cause the document to scroll back
      // up while rendering.
      this.correctViewportOrigin(insets, resultingWidth, resultingHeight);
      // Now reset the scrollbar state. Depends
      // on block width and height.
      this.resetScrollBars(rs);
    } else {
      bodyLayout.x = insets.left;
      bodyLayout.y = insets.top;
    }

    // setupRelativePosition(rs, availWidth);
    return new LayoutValue(resultingWidth, resultingHeight, hscroll, vscroll,
        copyInsets(this.marginInsets), this.borderInsets, this.paddingInsets,
        this.collapsedMarginTopPos, this.collapsedMarginTopNeg,
        this.ownCollapsedMarginTopPos, this.ownCollapsedMarginTopNeg,
        this.collapsedMarginBottomPos, this.collapsedMarginBottomNeg,
        this.selfCollapsed, this.canCollapseBottomWithChild, this.collapsibleThrough);
    } finally {
      bodyLayout.setInheritedFirstLetterOrigins(null);
      if (trackDefiniteHeight) {
        this.clearActiveDefiniteContentHeight();
      }
    }
  }

  /*
  private void setupRelativePosition(final RenderState rs, final int availWidth) {
    if (rs.getPosition() == RenderState.POSITION_RELATIVE) {
      final String leftText = rs.getLeft();
      final String topText = rs.getTop();

      int left = 0;

      if (leftText != null) {
        left = HtmlValues.getPixelSize(leftText, rs, 0, availWidth);
      } else {
        final String rightText = rs.getRight();
        if (rightText != null) {
          final int right = HtmlValues.getPixelSize(rightText, rs, 0, availWidth);
          left = -right;
          // If right==0 and renderable.width is larger than the parent's width,
          // the expected behavior is for newLeft to be negative.
        }
      }

      int top = 0;

      if (topText != null) {
        top = HtmlValues.getPixelSize(topText, rs, top, this.height);
      } else {
        final String bottomText = rs.getBottom();
        if (bottomText != null) {
          final int bottom = HtmlValues.getPixelSize(bottomText, rs, 0, this.height);
          top = -bottom;
        }
      }

      this.relativeOffsetX = left;
      this.relativeOffsetY = top;
    } else {
      this.relativeOffsetX = 0;
      this.relativeOffsetY = 0;
    }
  }*/

  /*
  @Override
  public int getVisualX() {
    return super.getX() + relativeOffsetX;
  }

  @Override
  public int getVisualY() {
    return super.getY() + relativeOffsetY;
  }
  */

  @Override
  public int getVisualWidth() {
    final int effOverflowX = (this.overflowX == RenderState.OVERFLOW_NONE) ? this.defaultOverflowX : this.overflowX;
    if (hasHScrollBar || (effOverflowX == RenderState.OVERFLOW_HIDDEN)) {
      return super.getVisualWidth();
    } else {
      final Insets mb = this.getInsetsMarginBorder(false, this.hasVScrollBar);
      return Math.max(super.getVisualWidth(), mb.left + bodyLayout.getVisualWidth());
    }
  }

  @Override
  public int getVisualHeight() {
    final int effOverflowY = (this.overflowY == RenderState.OVERFLOW_NONE) ? this.defaultOverflowY : this.overflowY;
    if (hasVScrollBar || (effOverflowY == RenderState.OVERFLOW_HIDDEN)) {
      return super.getVisualHeight();
    } else {
      final Insets mb = this.getInsetsMarginBorder(this.hasHScrollBar, false);
      return Math.max(super.getVisualHeight(), mb.top + bodyLayout.getVisualHeight());
    }
  }

  // /**
  // * Adjustment step which must be done after layout. This will expand blocks
  // * that need to be expanded and relayout blocks with relative sizes
  // * accordingly.
  // *
  // * @param availWidth
  // * @param availHeight
  // * @param expandWidth
  // * @param expandHeight
  // */
  // public void adjust(int availWidth, int availHeight, boolean expandWidth,
  // boolean expandHeight, FloatingBoundsSource floatBoundsSource, boolean
  // useDeclaredSize) {
  // RenderState renderState = this.modelNode.getRenderState();
  // Font font = renderState == null ? null : renderState.getFont();
  // int whiteSpace = renderState == null ? RenderState.WS_NORMAL :
  // renderState.getWhiteSpace();
  // int tentativeWidth;
  // if(useDeclaredSize && floatBoundsSource != null) {
  // Integer declaredWidth = this.getDeclaredWidth(renderState, availWidth);
  // Insets insets = this.getInsets(this.hasHScrollBar, this.hasVScrollBar);
  // Insets paddingInsets = this.paddingInsets;
  // int hinsets = insets.left + insets.right + (paddingInsets == null ? 0 :
  // paddingInsets.left + paddingInsets.right);
  // tentativeWidth = declaredWidth == null ? availWidth :
  // declaredWidth.intValue() + hinsets;
  // }
  // else {
  // // Assuming that we don't care about this if
  // // floatBoundsSource == null.
  // tentativeWidth = availWidth;
  // }
  // FloatingBounds blockFloatBounds = floatBoundsSource == null ? null :
  // floatBoundsSource.getChildBlockFloatingBounds(tentativeWidth);
  // LayoutKey layoutKey = new LayoutKey(availWidth, availHeight,
  // blockFloatBounds, this.defaultOverflowX, this.defaultOverflowY, whiteSpace,
  // font, expandWidth, expandHeight, useDeclaredSize);
  // LayoutValue layoutValue = (LayoutValue) this.cachedAdjust.get(layoutKey);
  // // Expected to be invoked in the GUI thread.
  // if (layoutValue == null) {
  // layoutValue = this.forceAdjust(renderState, availWidth, availHeight,
  // expandWidth, expandHeight, blockFloatBounds, this.defaultOverflowX,
  // this.defaultOverflowY, useDeclaredSize);
  // this.cachedAdjust.put(layoutKey, layoutValue);
  // }
  //
  // // We send GUI components up in adjust() in case new ones were added.
  // this.sendGUIComponentsToParent();
  // // No sending delayed pairs here.
  // this.width = layoutValue.width;
  // this.height = layoutValue.height;
  // this.hasHScrollBar = layoutValue.hasHScrollBar;
  // this.hasVScrollBar = layoutValue.hasVScrollBar;
  // }
  //
  // /**
  // * This adjustment step needs to be performed after layout. In this case,
  // * the dimensions previously obtained in the layout are assumed to be the
  // * desired dimensions of the block.
  // * <p>
  // * When we first layout a block, we don't know its final width and height.
  // * It could be wider or narrower than originally assumed.
  // * Consider elements embedded in the block that have widths and heights
  // * specified by a percentage.
  // */
  // public void adjust() {
  // // Expected to be invoked in the GUI thread.
  // this.adjust(this.width, this.height, true, true, null, false);
  // }
  //
  // /**
  // *
  // * @param renderState
  // * @param tentativeWidth
  // * The tentative or max width that will be tried.
  // * @param tentativeHeight
  // * The tentative or max height that will be tried.
  // * @param adjDeclaredWidth
  // * The declared width plus margins.
  // * @param adjDeclaredHeight
  // * The declared height plus margins.
  // * @param floatBounds
  // * Float bounds that need to be passed to the viewport.
  // * @param defaultOverflow
  // */
  // private final LayoutValue forceAdjust(RenderState renderState, int
  // availWidth, int availHeight,
  // boolean expandWidth, boolean expandHeight,
  // FloatingBounds blockFloatBounds, int defaultOverflowX, int
  // defaultOverflowY, boolean useDeclaredSize) {
  // // Expected to be invoked in the GUI thread.
  // RenderState rs = renderState;
  // if (rs == null) {
  // rs = new BlockRenderState(null);
  // }
  // RBlockViewport bodyLayout = this.bodyLayout;
  // NodeImpl node = (NodeImpl) this.modelNode;
  // if (node == null || bodyLayout == null) {
  // Insets insets = this.getInsets(false, false);
  // return new LayoutValue(insets.left + insets.right, insets.bottom +
  // insets.top, false, false);
  // }
  //
  // // No clearing of GUI components here
  //
  // int overflowX = this.overflowX;
  // if (overflowX == RenderState.OVERFLOW_NONE) {
  // overflowX = defaultOverflowX;
  // }
  // int overflowY = this.overflowY;
  // if (overflowY == RenderState.OVERFLOW_NONE) {
  // overflowY = defaultOverflowY;
  // }
  // boolean autoY = overflowY == RenderState.OVERFLOW_AUTO;
  // boolean hscroll = overflowX == RenderState.OVERFLOW_SCROLL;
  // boolean hauto = overflowX == RenderState.OVERFLOW_AUTO;
  // boolean vscroll = overflowY == RenderState.OVERFLOW_SCROLL;
  // Insets paddingInsets = this.paddingInsets;
  // if (paddingInsets == null) {
  // paddingInsets = RBlockViewport.ZERO_INSETS;
  // }
  // Insets borderInsets = this.borderInsets;
  // if(borderInsets == null) {
  // borderInsets = RBlockViewport.ZERO_INSETS;
  // }
  // Insets marginInsets = this.marginInsets;
  // if(marginInsets == null) {
  // marginInsets = RBlockViewport.ZERO_INSETS;
  // }
  //
  // // Calculate presumed size of block.
  // int tentativeWidth;
  // int tentativeHeight;
  // int declaredWidth = -1;
  // int declaredHeight = -1;
  // if(useDeclaredSize) {
  // Integer dw = this.getDeclaredWidth(renderState, availWidth);
  // Integer dh = this.getDeclaredHeight(renderState, availHeight);
  // if (dw != null) {
  // declaredWidth = dw.intValue();
  // }
  // if (dh != null) {
  // declaredHeight = dh.intValue();
  // }
  // }
  // if(declaredWidth == -1) {
  // tentativeWidth = availWidth;
  // }
  // else {
  // tentativeWidth = declaredWidth + paddingInsets.left + paddingInsets.right +
  // borderInsets.left + borderInsets.right + marginInsets.left +
  // marginInsets.right;
  // }
  // if(declaredHeight == -1) {
  // tentativeHeight = availHeight;
  // }
  // else {
  // tentativeHeight = declaredHeight + paddingInsets.top + paddingInsets.bottom
  // + borderInsets.top + borderInsets.bottom + marginInsets.top +
  // marginInsets.bottom;
  // }
  // Insets insets = null;
  // for (int tries = (autoY ? 0 : 1); tries < 2; tries++) {
  // try {
  // insets = this.getInsets(hscroll, vscroll);
  // int desiredViewportWidth = tentativeWidth - insets.left
  // - insets.right;
  // int desiredViewportHeight = tentativeHeight - insets.top
  // - insets.bottom;
  // FloatingBounds viewportFloatBounds = null;
  // if (blockFloatBounds != null) {
  // viewportFloatBounds = new ShiftedFloatingBounds(
  // blockFloatBounds, -insets.left, -insets.right,
  // -insets.top);
  // }
  // bodyLayout.adjust(desiredViewportWidth, desiredViewportHeight,
  // paddingInsets, viewportFloatBounds);
  // break;
  // } catch (SizeExceededException hee) {
  // if (tries != 0) {
  // throw new IllegalStateException("tries=" + tries + ",autoY="
  // + autoY);
  // }
  // vscroll = true;
  // }
  // }
  // // Dimension size = bodyLayout.getSize();
  // // Dimension rblockSize = new Dimension(size.width + insets.left +
  // // insets.right, size.height + insets.top + insets.bottom);
  // int rblockWidth = bodyLayout.width + insets.left + insets.right;
  // int adjDeclaredWidth = declaredWidth == -1 ? -1 : declaredWidth +
  // insets.left + insets.right + paddingInsets.left + paddingInsets.right;
  // int adjDeclaredHeight = declaredHeight == -1 ? -1 : declaredHeight +
  // insets.top + insets.bottom + paddingInsets.top + paddingInsets.bottom;
  // if (hauto
  // && !hscroll
  // && ((adjDeclaredWidth != -1 && rblockWidth > adjDeclaredWidth) ||
  // (rblockWidth > tentativeWidth))) {
  // hscroll = true;
  // insets = this.getInsets(hscroll, vscroll);
  // rblockWidth = bodyLayout.width + insets.left + insets.right;
  // }
  // // Calculate resulting width.
  // boolean visibleX = overflowX == RenderState.OVERFLOW_VISIBLE || overflowX
  // == RenderState.OVERFLOW_NONE;
  // boolean visibleY = overflowY == RenderState.OVERFLOW_VISIBLE || overflowY
  // == RenderState.OVERFLOW_NONE;
  // int resultingWidth;
  // if (adjDeclaredWidth == -1) {
  // resultingWidth = rblockWidth;
  // if (hscroll && resultingWidth > tentativeWidth) {
  // resultingWidth = Math.max(tentativeWidth, SCROLL_BAR_THICKNESS);
  // } else if (expandWidth && resultingWidth < tentativeWidth) {
  // resultingWidth = tentativeWidth;
  // }
  // } else {
  // resultingWidth = visibleX ? Math.max(rblockWidth, adjDeclaredWidth)
  // : adjDeclaredWidth;
  // }
  // // Align horizontally now. This may change canvas height.
  // int alignmentXPercent = rs.getAlignXPercent();
  // if (alignmentXPercent > 0) {
  // // TODO: OPTIMIZATION: alignment should not be done in table cell
  // // sizing determination.
  // int canvasWidth = Math.max(bodyLayout.width, resultingWidth
  // - insets.left - insets.right);
  // // Alignment is done afterwards because canvas dimensions might have
  // // changed.
  // bodyLayout.alignX(alignmentXPercent, canvasWidth, paddingInsets);
  // }
  //
  // int resultingHeight;
  // int rblockHeight = bodyLayout.height + insets.top + insets.bottom;
  // if (autoY
  // && !vscroll
  // && ((adjDeclaredHeight != -1 && rblockHeight > adjDeclaredHeight) ||
  // (rblockHeight > tentativeHeight))) {
  // vscroll = true;
  // insets = this.getInsets(hscroll, vscroll);
  // rblockHeight = bodyLayout.height + insets.top + insets.bottom;
  // }
  // if (adjDeclaredHeight == -1) {
  // resultingHeight = rblockHeight;
  // if (vscroll && resultingHeight > tentativeHeight) {
  // resultingHeight = Math.max(tentativeHeight,
  // SCROLL_BAR_THICKNESS);
  // } else if (expandHeight && resultingHeight < tentativeHeight) {
  // resultingHeight = tentativeHeight;
  // }
  // } else {
  // resultingHeight = visibleY ? Math.max(rblockHeight,
  // adjDeclaredHeight) : adjDeclaredHeight;
  // }
  //
  // // Align vertically now
  // int alignmentYPercent = rs.getAlignYPercent();
  // if (alignmentYPercent > 0) {
  // // TODO: OPTIMIZATION: alignment should not be done in table cell
  // // sizing determination.
  // int canvasHeight = Math.max(bodyLayout.height, resultingHeight
  // - insets.top - insets.bottom);
  // // Alignment is done afterwards because canvas dimensions might have
  // // changed.
  // bodyLayout.alignY(alignmentYPercent, canvasHeight, paddingInsets);
  // }
  //
  // if (vscroll) {
  // JScrollBar sb = this.getVScrollBar();
  // this.addComponent(sb);
  // // Bounds set by updateWidgetBounds
  // }
  // if (hscroll) {
  // JScrollBar sb = this.getHScrollBar();
  // this.addComponent(sb);
  // // Bounds set by updateWidgetBounds
  // }
  //
  // if (hscroll || vscroll) {
  // // In this case, viewport origin should not be changed.
  // // We don't want to cause the document to scroll back
  // // up while rendering.
  // this.correctViewportOrigin(insets, resultingWidth, resultingHeight);
  // // Depends on width, height and origin
  // this.resetScrollBars(rs);
  // } else {
  // bodyLayout.x = insets.left;
  // bodyLayout.y = insets.top;
  // }
  // return new LayoutValue(resultingWidth, resultingHeight, hscroll, vscroll);
  // }

  static int getVUnitIncrement(final RenderState renderState) {
    if (renderState != null) {
      return renderState.getFontMetrics().getHeight();
    } else {
      return new BlockRenderState(null).getFontMetrics().getHeight();
    }
  }

  private boolean resettingScrollBars = false;

  /**
   * Changes scroll bar state to match viewport origin.
   */
  private void resetScrollBars(final RenderState renderState) {
    // Expected to be called only in the GUI thread.
    this.resettingScrollBars = true;
    try {
      final RBlockViewport bodyLayout = this.bodyLayout;
      final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
      final JScrollBar vsb = this.vScrollBar;
      if (vsb != null) {
        final int newValue = insets.top - bodyLayout.y;
        final int newExtent = this.height - insets.top - insets.bottom;
        final int newMin = 0;
        final int newMax = bodyLayout.getVisualHeight();
        vsb.setValues(newValue, newExtent, newMin, newMax);
        vsb.setUnitIncrement(getVUnitIncrement(renderState));
        vsb.setBlockIncrement(newExtent);
      }
      final JScrollBar hsb = this.hScrollBar;
      if (hsb != null) {
        final int newValue = insets.left - bodyLayout.x;
        final int newExtent = this.width - insets.left - insets.right;
        final int newMin = 0;
        final int newMax = bodyLayout.getVisualWidth();
        hsb.setValues(newValue, newExtent, newMin, newMax);
      }
    } finally {
      this.resettingScrollBars = false;
    }
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.UIControl#paintSelection(java.awt.Graphics,
   * boolean, org.xamjwg.html.renderer.RenderablePoint,
   * org.xamjwg.html.renderer.RenderablePoint)
   */
  @Override
  public boolean paintSelection(final Graphics g, final boolean inSelection, final RenderableSpot startPoint, final RenderableSpot endPoint) {
    final boolean isHtmlElem = this.getModelNode() instanceof HTMLHtmlElement;
    if (isHtmlElem || !this.clipsOverflow(this.hasHScrollBar, this.hasVScrollBar)) {
      return super.paintSelection(g, inSelection, startPoint, endPoint);
    }
    final Graphics newG = g.create();
    try {
      // Just clip, don't translate.
      final Rectangle clip = this.getOverflowClipRect(this.hasHScrollBar, this.hasVScrollBar);
      newG.clipRect(clip.x, clip.y, clip.width, clip.height);
      return super.paintSelection(newG, inSelection, startPoint, endPoint);
    } finally {
      newG.dispose();
    }
    // boolean endSelectionLater = false;
    // if(inSelection) {
    // if(startPoint.renderable == this || endPoint.renderable == this) {
    // return false;
    // }
    // }
    // else {
    // if(startPoint.renderable == this || endPoint.renderable == this) {
    // // This can only occur if the selection point
    // // is on the margin or border or the block.
    // inSelection = true;
    // if(startPoint.renderable == this && endPoint.renderable == this) {
    // // Start and end selection points on margin or border.
    // endSelectionLater = true;
    // }
    // }
    // }
    // RBlockViewport bodyLayout = this.bodyLayout;
    // if(bodyLayout != null) {
    // Insets insets = this.getInsets(this.hasHScrollBar,
    // this.hasVScrollBar);
    // Graphics newG = g.create(insets.left, insets.top, this.width -
    // insets.left - insets.right, this.height - insets.top -
    // insets.bottom);
    // try {
    // newG.translate(bodyLayout.x - insets.left, bodyLayout.y -
    // insets.top);
    // boolean newInSelection = bodyLayout.paintSelection(newG, inSelection,
    // startPoint, endPoint);
    // if(endSelectionLater) {
    // return false;
    // }
    // return newInSelection;
    // } finally {
    // newG.dispose();
    // }
    // }
    // else {
    // return inSelection;
    // }
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.BoundableRenderable#getRenderablePoint(int,
   * int)
   */
  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    if ((x - relativeOffsetX > insets.left) && (x - relativeOffsetX < (this.width - insets.right)) && (y - relativeOffsetY > insets.top)
        && (y - relativeOffsetY < (this.height - insets.bottom))) {
      return bodyLayout.getLowestRenderableSpot(x - relativeOffsetX - bodyLayout.x, y - relativeOffsetY - bodyLayout.y);
    } else {
      return new RenderableSpot(this, x - relativeOffsetX, y - relativeOffsetY);
    }
  }

  /**
   * RBlocks should only be invalidated if one of their properties change, or if
   * a descendent changes, or if a style property of an ancestor is such that it
   * could produce layout changes in this RBlock.
   */
  @Override
  public void invalidateLayoutLocal() {
    // Threads.dumpStack(4);
    this.delayedPairs = null;
    super.invalidateLayoutLocal();
    this.clearLayoutCache();
    final JScrollBar hScrollBar = this.hScrollBar;
    if (hScrollBar != null) {
      // Necessary
      hScrollBar.invalidate();
    }
    final JScrollBar vScrollBar = this.vScrollBar;
    if (vScrollBar != null) {
      // Necessary
      vScrollBar.invalidate();
    }
  }

  @Override
  protected void clearStyle(final boolean isRootBlock) {
    super.clearStyle(isRootBlock);

    this.overflowX = this.defaultOverflowX;
    this.overflowY = this.defaultOverflowY;
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    if (bodyLayout != null) {
      final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
      final boolean isHtmlElem = (this.getModelNode() instanceof HTMLHtmlElement);
      final boolean xVisible = (this.overflowX == RenderState.OVERFLOW_NONE) || (this.overflowX == RenderState.OVERFLOW_VISIBLE);
      final boolean yVisible = (this.overflowY == RenderState.OVERFLOW_NONE) || (this.overflowY == RenderState.OVERFLOW_VISIBLE);
      final boolean noScrolls = !(this.hasHScrollBar || this.hasVScrollBar);
      final boolean allowClippedContent = isHtmlElem || (xVisible && yVisible && noScrolls)
          || ((x >= insets.left) && (x < (this.width - insets.right)) && (y >= insets.top) && (y < (this.height - insets.bottom)));
      final RenderableSpot spot = bodyLayout.hitTestInViewport(x - bodyLayout.getVisualX(), y - bodyLayout.getVisualY(),
          allowClippedContent, x, y);
      if (spot != null) {
        return spot;
      }
    }
    return new RenderableSpot(this, x, y);
  }

  public Color getPaintedBackgroundColor() {
    return this.backgroundColor;
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.RCollection#getRenderables()
   */
  public Iterator<@NonNull Renderable> getRenderables(final boolean topFirst) {
    return CollectionUtilities.singletonIterator(this.bodyLayout);
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * org.xamjwg.html.domimpl.ContainingBlockContext#repaint(org.xamjwg.html.
   * domimpl.RenderableContext)
   */
  public void repaint(final ModelNode modelNode) {
    // this.invalidateRenderStyle();
    this.repaint();
  }

  // public boolean extractSelectionText(StringBuffer buffer, boolean
  // inSelection, RenderableSpot startPoint, RenderableSpot endPoint) {
  // RBlockViewport bodyLayout = this.bodyLayout;
  // if(bodyLayout != null) {
  // inSelection = inSelection ? endPoint.renderable != this :
  // startPoint.renderable == this;
  // return bodyLayout.extractSelectionText(buffer, inSelection, startPoint,
  // endPoint);
  // }
  // else {
  // return inSelection;
  // }
  // }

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
          vsb.setBounds((guiX + this.width) - insets.right, guiY + insets.top, SCROLL_BAR_THICKNESS,
              Math.max(0, this.height - insets.top - insets.bottom));
        }
      }
    }
  }

  public boolean scrollHorizontalTo(final int newX) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    // if (this.overflowX == RenderState.OVERFLOW_SCROLL || this.overflowX == RenderState.OVERFLOW_AUTO) {
    if (hasHScrollBar) {
      final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
      final int viewPortX = newX;
      final int prevX = bodyLayout.x;
      if (viewPortX > insets.left) {
        bodyLayout.x = insets.left;
      } else if (viewPortX < (this.width - insets.right - bodyLayout.getVisualWidth())) {
        bodyLayout.x = Math.min(insets.left, this.width - insets.right - bodyLayout.getVisualWidth());
      } else {
        bodyLayout.x = viewPortX;
      }
      final int diff = bodyLayout.x - prevX;
      bodyLayout.scrollX += diff;
      if (diff != 0) {
        BaseElementRenderable.updateStickyDescendants(this);
      }
      this.resetScrollBars(null);
      this.updateScrollWidgetBounds();
      this.repaint();

      return diff != 0;
    }

    return false;
  }

  public boolean scrollVerticalTo(final int newY) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    // if (this.overflowY == RenderState.OVERFLOW_SCROLL || this.overflowY == RenderState.OVERFLOW_AUTO) {
    if (hasVScrollBar) {
      final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
      final int viewPortY = newY;
      final int prevY = bodyLayout.y;
      if (viewPortY > insets.top) {
        bodyLayout.y = insets.top;
      } else if (viewPortY < (this.height - insets.bottom - bodyLayout.getVisualHeight())) {
        bodyLayout.y = Math.min(insets.top, this.height - insets.bottom - bodyLayout.getVisualHeight());
      } else {
        bodyLayout.y = viewPortY;
      }
      final int diff = bodyLayout.y - prevY;
      bodyLayout.scrollY += diff;
      if (diff != 0) {
        BaseElementRenderable.updateStickyDescendants(this);
      }
      this.resetScrollBars(null);
      this.updateScrollWidgetBounds();
      this.repaint();
      return diff != 0;
    }

    return false;
  }

  private void updateScrollWidgetBounds() {
    if (this.getModelNode() instanceof HTMLHtmlElement) {
      if (this.container instanceof RBlock) {
        ((RBlock) this.container).updateWidgetBounds();
      } else {
        this.updateAllWidgetBounds();
      }
    } else {
      this.updateWidgetBounds();
    }
  }

  public boolean scrollByUnits(final int orientation, final int units) {
    final int offset = orientation == Adjustable.VERTICAL ? getVUnitIncrement(null) * units : units;
    return this.scrollBy(orientation, offset);
  }

  public boolean scrollBy(final int orientation, final int offset) {
    final RBlockViewport bodyLayout = this.bodyLayout;
    switch (orientation) {
    case Adjustable.HORIZONTAL:
      return this.scrollHorizontalTo(bodyLayout.x - offset);
    case Adjustable.VERTICAL:
      return this.scrollVerticalTo(bodyLayout.y - offset);
    }

    return false;
  }

  /**
   * Scrolls the viewport's origin to the given location, or as close to it as
   * possible.
   * <p>
   * This method should be invoked in the GUI thread.
   *
   * @param bounds
   *          The bounds of the scrollable area that should become visible.
   * @param xIfNeeded
   *          If this parameter is <code>true</code> the x coordinate is changed
   *          only if the horizontal bounds are not currently visible.
   * @param yIfNeeded
   *          If this parameter is <code>true</code> the y coordinate is changed
   *          only if the vertical bounds are not currently visible.
   */
  @Override
  public boolean hasHScrollBar() {
    return this.hasHScrollBar;
  }

  @Override
  public boolean hasVScrollBar() {
    return this.hasVScrollBar;
  }

  private RBlock findRootHtmlBlock() {
    if (!(this.modelNode instanceof HTMLDocument)) {
      return null;
    }
    Renderable htmlRenderable = RenderUtils.findHtmlRenderable(this.bodyLayout);
    if (htmlRenderable instanceof PositionedRenderable) {
      htmlRenderable = ((PositionedRenderable) htmlRenderable).renderable;
    }
    return htmlRenderable instanceof RBlock ? (RBlock) htmlRenderable : null;
  }

  @Override
  public int getInnerWidth() {
    final RBlock htmlBlock = findRootHtmlBlock();
    final boolean effH = this.hasHScrollBar || (htmlBlock != null && htmlBlock.hasHScrollBar());
    final boolean effV = this.hasVScrollBar || (htmlBlock != null && htmlBlock.hasVScrollBar());
    final Insets insets = getInsetsMarginBorder(effH, effV);
    return getWidth() - (insets.left + insets.right);
  }

  @Override
  public int getInnerHeight() {
    final RBlock htmlBlock = findRootHtmlBlock();
    final boolean effH = this.hasHScrollBar || (htmlBlock != null && htmlBlock.hasHScrollBar());
    final boolean effV = this.hasVScrollBar || (htmlBlock != null && htmlBlock.hasVScrollBar());
    final Insets insets = getInsetsMarginBorder(effH, effV);
    return getHeight() - (insets.top + insets.bottom);
  }

  public boolean isScrollable() {
    return this.hasHScrollBar || this.hasVScrollBar;
  }

  public void scrollTo(final Rectangle bounds, final boolean xIfNeeded, final boolean yIfNeeded) {
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    if (hscroll || vscroll) {
      final RBlockViewport bv = this.bodyLayout;
      final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
      final int vpheight = this.height - insets.top - insets.bottom;
      final int vpwidth = this.width - insets.left - insets.right;
      if (hscroll) {
        final int tentativeX = insets.left - bounds.x;
        if (!(xIfNeeded && (tentativeX <= bv.x) && ((-tentativeX + bv.x + bounds.width) <= vpwidth))) {
          this.scrollHorizontalTo(tentativeX);
        }
      }
      if (vscroll) {
        final int tentativeY = insets.top - bounds.y;
        if (!(yIfNeeded && (tentativeY <= bv.y) && ((-tentativeY + bv.y + bounds.height) <= vpheight))) {
          this.scrollVerticalTo(tentativeY);
        }
      }
    }
  }

  public void scrollTo(final Rectangle bounds, final ScrollLogicalPosition block, final ScrollLogicalPosition inline) {
    final boolean hscroll = this.hasHScrollBar;
    final boolean vscroll = this.hasVScrollBar;
    if (hscroll || vscroll) {
      final RBlockViewport bv = this.bodyLayout;
      final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
      final int vpheight = this.height - insets.top - insets.bottom;
      final int vpwidth = this.width - insets.left - insets.right;
      if (hscroll) {
        final Integer targetX = computeAlignedOrigin(bounds.x, bounds.width, vpwidth, insets.left, bv.x, inline);
        if (targetX != null) {
          this.scrollHorizontalTo(targetX.intValue());
        }
      }
      if (vscroll) {
        final Integer targetY = computeAlignedOrigin(bounds.y, bounds.height, vpheight, insets.top, bv.y, block);
        if (targetY != null) {
          this.scrollVerticalTo(targetY.intValue());
        }
      }
    }
  }

  static @Nullable Integer computeAlignedOrigin(final int elemStart, final int elemSize, final int vpSize,
      final int insetStart, final int currentOrigin, final ScrollLogicalPosition alignment) {
    switch (alignment) {
    case START:
      return Integer.valueOf(insetStart - elemStart);
    case END:
      return Integer.valueOf(insetStart - (elemStart + elemSize - vpSize));
    case CENTER:
      return Integer.valueOf(insetStart - (elemStart + (elemSize - vpSize) / 2));
    case NEAREST:
      final int visStart = insetStart - currentOrigin;
      final int visEnd = visStart + vpSize;
      final int elemEnd = elemStart + elemSize;
      if (((elemStart >= visStart) && (elemEnd <= visEnd)) || ((elemStart <= visStart) && (elemEnd >= visEnd))) {
        return null;
      }
      if ((elemStart < visStart) && (elemEnd < visEnd)) {
        return Integer.valueOf(elemSize > vpSize ? insetStart - (elemEnd - vpSize) : insetStart - elemStart);
      }
      if ((elemStart > visStart) && (elemEnd > visEnd)) {
        return Integer.valueOf(elemSize > vpSize ? insetStart - elemStart : insetStart - (elemEnd - vpSize));
      }
      return null;
    default:
      return Integer.valueOf(insetStart - elemStart);
    }
  }

  private void scrollToSBValue(final int orientation, final int value) {
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    switch (orientation) {
    case Adjustable.HORIZONTAL:
      final int xOrigin = insets.left - value;
      this.scrollHorizontalTo(xOrigin);
      break;
    case Adjustable.VERTICAL:
      final int yOrigin = insets.top - value;
      this.scrollVerticalTo(yOrigin);
      break;
    }
  }

  public RBlockViewport getRBlockViewport() {
    return this.bodyLayout;
  }

  @Override
  public RCollection getScrollViewport() {
    return this.bodyLayout;
  }

  @Override
  public Point getScrollContentOrigin() {
    return new Point(0, 0);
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
  public String toString() {
    return "RBlock[node=" + this.modelNode + "]";
  }

  // public FloatingBounds getExportableFloatingBounds() {
  // RBlockViewport viewport = this.bodyLayout;
  // FloatingBounds viewportBounds = viewport.getExportableFloatingBounds();
  // if (viewportBounds == null) {
  // return null;
  // }
  // Insets insets = this.getInsets(this.hasHScrollBar, this.hasVScrollBar);
  // return new ShiftedFloatingBounds(viewportBounds, insets.left,
  // insets.right, viewport.y);
  // }

  public FloatingInfo getExportableFloatingInfo() {
    final FloatingInfo info = this.bodyLayout.getExportableFloatingInfo();
    if (info == null) {
      return null;
    }
    final Insets insets = this.getInsetsMarginBorder(this.hasHScrollBar, this.hasVScrollBar);
    return new FloatingInfo(info.shiftX + insets.left, info.shiftY + insets.top, info.floats);
  }

  private class LocalAdjustmentListener implements AdjustmentListener {
    private final int orientation;

    public LocalAdjustmentListener(final int orientation) {
      this.orientation = orientation;
    }

    public void adjustmentValueChanged(final AdjustmentEvent e) {
      if (RBlock.this.resettingScrollBars) {
        return;
      }
      switch (e.getAdjustmentType()) {
      case AdjustmentEvent.UNIT_INCREMENT:
        // fall through
      case AdjustmentEvent.UNIT_DECREMENT:
        // fall through
      case AdjustmentEvent.BLOCK_INCREMENT:
        // fall through
      case AdjustmentEvent.BLOCK_DECREMENT:
        // fall through
      case AdjustmentEvent.TRACK: {
        final int value = e.getValue();
        RBlock.this.scrollToSBValue(this.orientation, value);
        break;
      }
      }
    }
  }

  /*
  private static class BodyFilter implements NodeFilter {
    public boolean accept(final Node node) {
      return node instanceof HTMLBodyElement;
    }
  }*/

  private static int getElementOverflow(final Element el, final boolean horizontal) {
    if (el instanceof HTMLElementImpl) {
      final RenderState rs = ((HTMLElementImpl) el).getRenderState();
      if (rs != null) {
        return horizontal ? rs.getOverflowX() : rs.getOverflowY();
      }
    }
    return RenderState.OVERFLOW_NONE;
  }

  private int resolveDocumentViewportOverflow(final int defaultOverflow, final boolean horizontal) {
    if (defaultOverflow != RenderState.OVERFLOW_AUTO) {
      return defaultOverflow;
    }
    if (!(this.modelNode instanceof HTMLDocumentImpl)) {
      return defaultOverflow;
    }
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) this.modelNode;
    int propagated = getElementOverflow(doc.getDocumentElement(), horizontal);
    if ((propagated == RenderState.OVERFLOW_NONE) || (propagated == RenderState.OVERFLOW_VISIBLE)) {
      propagated = getElementOverflow(doc.getBody(), horizontal);
    }
    if ((propagated == RenderState.OVERFLOW_HIDDEN) || (propagated == RenderState.OVERFLOW_SCROLL)) {
      return propagated;
    }
    return defaultOverflow;
  }

  private boolean rootHandlesViewportOverflow(final boolean horizontal) {
    if (!(this.modelNode instanceof HTMLHtmlElement) || !(this.container instanceof RBlock)) {
      return false;
    }
    final RBlock parentBlock = (RBlock) this.container;
    if (!(parentBlock.getModelNode() instanceof HTMLDocument)) {
      return false;
    }
    final int parentDefault = horizontal ? parentBlock.defaultOverflowX : parentBlock.defaultOverflowY;
    return parentDefault != RenderState.OVERFLOW_NONE;
  }

  private boolean bodyOverflowPropagatedToViewport(final boolean horizontal) {
    if (!(this.modelNode instanceof HTMLBodyElement) || !(this.container instanceof RBlock)) {
      return false;
    }
    final RBlock htmlBlock = (RBlock) this.container;
    if (!(htmlBlock.getModelNode() instanceof HTMLHtmlElement) || !(htmlBlock.container instanceof RBlock)) {
      return false;
    }
    final RBlock rootBlock = (RBlock) htmlBlock.container;
    if (!(rootBlock.getModelNode() instanceof HTMLDocument)) {
      return false;
    }
    final int rootDefault = horizontal ? rootBlock.defaultOverflowX : rootBlock.defaultOverflowY;
    if (rootDefault != RenderState.OVERFLOW_AUTO) {
      return false;
    }
    final int htmlOverflow = getElementOverflow((Element) htmlBlock.getModelNode(), horizontal);
    if ((htmlOverflow != RenderState.OVERFLOW_NONE) && (htmlOverflow != RenderState.OVERFLOW_VISIBLE)) {
      return false;
    }
    final int bodyOverflow = getElementOverflow((Element) this.modelNode, horizontal);
    return (bodyOverflow == RenderState.OVERFLOW_HIDDEN) || (bodyOverflow == RenderState.OVERFLOW_SCROLL);
  }

  public int getDefaultOverflowX() {
    return defaultOverflowX;
  }

  public int getDefaultOverflowY() {
    return defaultOverflowY;
  }

  public void setDefaultOverflowX(final int defaultOverflowX) {
    if (this.defaultOverflowX != defaultOverflowX) {
      this.defaultOverflowX = defaultOverflowX;
      this.clearLayoutCache();
      final RBlock htmlBlock = this.findRootHtmlBlock();
      if (htmlBlock != null) {
        htmlBlock.clearLayoutCache();
      }
    }
  }

  public void setDefaultOverflowY(final int defaultOverflowY) {
    if (this.defaultOverflowY != defaultOverflowY) {
      this.defaultOverflowY = defaultOverflowY;
      this.clearLayoutCache();
      final RBlock htmlBlock = this.findRootHtmlBlock();
      if (htmlBlock != null) {
        htmlBlock.clearLayoutCache();
      }
    }
  }

  IntrinsicWidths getContentIntrinsicWidths() {
    if (!(this.modelNode instanceof NodeImpl)) {
      return IntrinsicWidths.ZERO;
    }
    return IntrinsicWidthCalculator.computeContentIntrinsicWidths(
        (NodeImpl) this.modelNode, this, this.userAgentContext,
        this.bodyLayout.getRendererContext(), this.frameContext);
  }

  void clearLayoutCache() {
    this.cachedLayout.clear();
    this.lastLayoutKey = null;
    this.lastLayoutValue = null;
  }

  private static @Nullable Insets copyInsets(final @Nullable Insets insets) {
    return insets == null ? null : new Insets(insets.top, insets.left, insets.bottom, insets.right);
  }

  private static int getDocGlobalLayoutVersion(final ModelNode modelNode) {
    if (modelNode instanceof HTMLDocumentImpl) {
      return ((HTMLDocumentImpl) modelNode).getGlobalLayoutVersion();
    }
    if (modelNode instanceof NodeImpl) {
      final Object owner = ((NodeImpl) modelNode).getOwnerDocument();
      if (owner instanceof HTMLDocumentImpl) {
        return ((HTMLDocumentImpl) owner).getGlobalLayoutVersion();
      }
    }
    return 0;
  }

  private static class LayoutKey {
    public final int availWidth;
    public final int availHeight;
    public final FloatingBoundsSource floatBoundsSource;
    public final int defaultOverflowX;
    public final int defaultOverflowY;
    public final int whitespace;
    public final Font font;
    public final RenderState renderState;
    public final boolean expandWidth;
    public final boolean expandHeight;
    public final boolean overrideNoWrap;
    public final boolean collapseTopMargin;
    public final boolean collapseBottomMargin;
    public final boolean parentWidthDeclared;
    public final boolean parentHeightDeclared;
    public final int nodeLayoutVersion;
    public final int docGlobalLayoutVersion;

    public LayoutKey(final int availWidth, final int availHeight, final boolean expandWidth, final boolean expandHeight,
        final FloatingBoundsSource floatBoundsSource,
        final int defaultOverflowX, final int defaultOverflowY, final int whitespace, final Font font,
        final RenderState renderState, final boolean overrideNoWrap,
        final boolean collapseTopMargin, final boolean collapseBottomMargin,
        final boolean parentWidthDeclared, final boolean parentHeightDeclared,
        final int nodeLayoutVersion, final int docGlobalLayoutVersion) {
      super();
      this.availWidth = availWidth;
      this.availHeight = availHeight;
      this.floatBoundsSource = floatBoundsSource;
      this.defaultOverflowX = defaultOverflowX;
      this.defaultOverflowY = defaultOverflowY;
      this.whitespace = whitespace;
      this.font = font;
      this.renderState = renderState;
      this.expandWidth = expandWidth;
      this.expandHeight = expandHeight;
      this.overrideNoWrap = overrideNoWrap;
      this.collapseTopMargin = collapseTopMargin;
      this.collapseBottomMargin = collapseBottomMargin;
      this.parentWidthDeclared = parentWidthDeclared;
      this.parentHeightDeclared = parentHeightDeclared;
      this.nodeLayoutVersion = nodeLayoutVersion;
      this.docGlobalLayoutVersion = docGlobalLayoutVersion;
    }

    @Override
    public boolean equals(final Object obj) {
      if (obj == this) {
        return true;
      }
      if (!(obj instanceof LayoutKey)) {
        return false;
      }
      final LayoutKey other = (LayoutKey) obj;
      return (other.availWidth == this.availWidth) && (other.availHeight == this.availHeight)
          && (other.defaultOverflowX == this.defaultOverflowX) && (other.defaultOverflowY == this.defaultOverflowY)
          && (other.whitespace == this.whitespace) && (other.expandWidth == this.expandWidth) && (other.expandHeight == this.expandHeight)
          && (other.overrideNoWrap == this.overrideNoWrap)
          && (other.collapseTopMargin == this.collapseTopMargin) && (other.collapseBottomMargin == this.collapseBottomMargin)
          && (other.parentWidthDeclared == this.parentWidthDeclared) && (other.parentHeightDeclared == this.parentHeightDeclared)
          && (other.nodeLayoutVersion == this.nodeLayoutVersion) && (other.docGlobalLayoutVersion == this.docGlobalLayoutVersion)
          && (other.renderState == this.renderState)
          && Objects.equals(other.font, this.font) && Objects.equals(other.floatBoundsSource, this.floatBoundsSource);
    }

    @Override
    public int hashCode() {
      final Font font = this.font;
      int h = (this.availWidth * 1000) + this.availHeight;
      h ^= (font == null ? 0 : font.hashCode());
      h ^= System.identityHashCode(this.renderState);
      h ^= (this.expandWidth ? 2 : 0) ^ (this.expandHeight ? 1 : 0) ^ (this.overrideNoWrap ? 4 : 0);
      h ^= (this.collapseTopMargin ? 8 : 0) ^ (this.collapseBottomMargin ? 16 : 0);
      h ^= (this.parentWidthDeclared ? 32 : 0) ^ (this.parentHeightDeclared ? 64 : 0);
      h ^= (this.whitespace << 7) ^ (this.nodeLayoutVersion * 31) ^ (this.docGlobalLayoutVersion * 17);
      return h;
    }
  }

  private static class LayoutValue {
    public final int width;
    public final int height;
    public final boolean hasHScrollBar;
    public final boolean hasVScrollBar;
    public final Insets marginInsets;
    public final Insets borderInsets;
    public final Insets paddingInsets;
    public final int collapsedMarginTopPos;
    public final int collapsedMarginTopNeg;
    public final int ownCollapsedMarginTopPos;
    public final int ownCollapsedMarginTopNeg;
    public final int collapsedMarginBottomPos;
    public final int collapsedMarginBottomNeg;
    public final boolean selfCollapsed;
    public final boolean canCollapseBottomWithChild;
    public final boolean collapsibleThrough;

    public LayoutValue(final int width, final int height, final boolean hasHScrollBar, final boolean hasVScrollBar,
        final Insets marginInsets, final Insets borderInsets, final Insets paddingInsets,
        final int collapsedMarginTopPos, final int collapsedMarginTopNeg,
        final int ownCollapsedMarginTopPos, final int ownCollapsedMarginTopNeg,
        final int collapsedMarginBottomPos, final int collapsedMarginBottomNeg,
        final boolean selfCollapsed, final boolean canCollapseBottomWithChild,
        final boolean collapsibleThrough) {
      this.width = width;
      this.height = height;
      this.hasHScrollBar = hasHScrollBar;
      this.hasVScrollBar = hasVScrollBar;
      this.marginInsets = marginInsets;
      this.borderInsets = borderInsets;
      this.paddingInsets = paddingInsets;
      this.collapsedMarginTopPos = collapsedMarginTopPos;
      this.collapsedMarginTopNeg = collapsedMarginTopNeg;
      this.ownCollapsedMarginTopPos = ownCollapsedMarginTopPos;
      this.ownCollapsedMarginTopNeg = ownCollapsedMarginTopNeg;
      this.collapsedMarginBottomPos = collapsedMarginBottomPos;
      this.collapsedMarginBottomNeg = collapsedMarginBottomNeg;
      this.selfCollapsed = selfCollapsed;
      this.canCollapseBottomWithChild = canCollapseBottomWithChild;
      this.collapsibleThrough = collapsibleThrough;
    }
  }

  private static boolean isSimpleLine(final Renderable r) {
    if (r instanceof RLine) {
      final RLine rLine = (RLine) r;
      for (var rends = rLine.getRenderables(); rends.hasNext();) {
        Renderable rend = rends.next();
        if (!(rend instanceof RWord || rend instanceof RBlank || rend instanceof RStyleChanger)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  public static void dumpRndTree(final String indentStr, final boolean isLast, final Renderable r, final boolean condense) {
    final String nextIndentStr =  indentStr + ((r instanceof RBlockViewport) ? "  " : (isLast ? "  " : "│ "));
    final String selfIndentStr = (isLast ? "└ " : "├ ");
    if (isSimpleLine(r)) {
      System.out.println(indentStr + selfIndentStr + "─────");
    } else {
      if (r instanceof RBlockViewport) {
        // System.out.println(indentStr + "^RBV");
      } else {
        final String selfStr = makeSelfStr(r);
        System.out.println(indentStr + selfIndentStr + selfStr);
      }
      if (r instanceof RBlock) {
        final RBlock rb = (RBlock) r;
        if ((!condense) || !rb.isDelegated()) {
          dumpRndTree(nextIndentStr, true, rb.bodyLayout, rb.isDelegated() || condense);
        }
      } else {
        if (r instanceof RCollection) {
          final RCollection rCollection = (RCollection) r;
          if ((!condense) || !rCollection.isDelegated()) {
            final Iterator<@NonNull ? extends Renderable> rnds = rCollection.getRenderables();
            if (rnds == null) {
              System.out.println(indentStr + selfIndentStr + " [empty]");
            } else {
              final Iterator<? extends Renderable> filteredRnds = CollectionUtilities.filter(rnds, (fr) -> !isSimpleLine(fr));
              while (filteredRnds.hasNext()) {
                final Renderable rnd = filteredRnds.next();
                dumpRndTree(nextIndentStr, !filteredRnds.hasNext(), rnd, condense);
              }
            }
          }
        } else if (r instanceof PositionedRenderable) {
          final PositionedRenderable pr = (PositionedRenderable) r;
          dumpRndTree(nextIndentStr, true, pr.renderable, false);
        }
      }
    }

  }

  private static String makeSelfStr(final Renderable r) {
    if (r instanceof PositionedRenderable) {
      final PositionedRenderable pr = (PositionedRenderable) r;
      return "Pos-Rend: " + (pr.isFloat ? " <float> " : "") + (pr.isFixed() ? " <fixed> " : "");
    } else if (r instanceof TranslatedRenderable) {
      return "Trans-Rend";
    } else {
      final String delgStr = (r instanceof RCollection) ? (((RCollection) r).isDelegated() ? "<deleg> " : "") : "";
      return delgStr + r.toString();
    }
  }

  private boolean collapseTopMargin = false;
  private boolean collapseBottomMargin = false;
  private int collapsedMarginTopPos = 0;
  private int collapsedMarginTopNeg = 0;
  private int ownCollapsedMarginTopPos = 0;
  private int ownCollapsedMarginTopNeg = 0;
  private int collapsedMarginBottomPos = 0;
  private int collapsedMarginBottomNeg = 0;
  private boolean selfCollapsed = false;
  private boolean canCollapseBottomWithChild = true;
  private boolean collapsibleThrough = false;

  void setCollapseTop(final boolean set) {
    collapseTopMargin = set;
  }

  void setCollapseBottom(final boolean set) {
    collapseBottomMargin = set;
  }

  boolean isCollapseTopMargin() {
    return collapseTopMargin;
  }

  boolean isCollapseBottomMargin() {
    return collapseBottomMargin;
  }

  boolean isSelfCollapsed() {
    return selfCollapsed;
  }

  boolean canCollapseBottomWithChild() {
    return canCollapseBottomWithChild;
  }

  boolean canCollapseThrough() {
    return collapsibleThrough;
  }

  @Override
  public int getCollapsibleMarginBottom() {
    if (!this.canCollapseBottomWithChild) {
      return 0;
    }
    return super.getCollapsibleMarginBottom();
  }

  int getCollapsedMarginTopPos() {
    return collapsedMarginTopPos;
  }

  int getCollapsedMarginTopNeg() {
    return collapsedMarginTopNeg;
  }

  int getOwnCollapsedMarginTopPos() {
    return ownCollapsedMarginTopPos;
  }

  int getOwnCollapsedMarginTopNeg() {
    return ownCollapsedMarginTopNeg;
  }

  int getCollapsedMarginBottomPos() {
    return collapsedMarginBottomPos;
  }

  int getCollapsedMarginBottomNeg() {
    return collapsedMarginBottomNeg;
  }

  @Override
  protected void applyStyle(int availWidth, int availHeight, boolean updateLayout) {
    super.applyStyle(availWidth, availHeight, updateLayout);
    if (!updateLayout) {
      return;
    }
    this.selfCollapsed = false;
    this.collapsibleThrough = false;
    this.canCollapseBottomWithChild = true;
    final Insets mi = this.marginInsets;
    final int origTop = mi == null ? 0 : mi.top;
    final int origBottom = mi == null ? 0 : mi.bottom;
    this.collapsedMarginTopPos = Math.max(0, origTop);
    this.collapsedMarginTopNeg = Math.min(0, origTop);
    this.ownCollapsedMarginTopPos = this.collapsedMarginTopPos;
    this.ownCollapsedMarginTopNeg = this.collapsedMarginTopNeg;
    this.collapsedMarginBottomPos = Math.max(0, origBottom);
    this.collapsedMarginBottomNeg = Math.min(0, origBottom);
    if (collapseTopMargin && (mi != null)) {
      this.marginInsets = new Insets(0, mi.left, mi.bottom, mi.right);
    }
    if (collapseBottomMargin) {
      final Insets curMi = this.marginInsets;
      if (curMi != null) {
        this.marginInsets = new Insets(curMi.top, curMi.left, 0, curMi.right);
      }
    }
  }

  void absorbMarginTopChild(final int childPos, final int childNeg) {
    this.collapsedMarginTopPos = Math.max(this.collapsedMarginTopPos, childPos);
    this.collapsedMarginTopNeg = Math.min(this.collapsedMarginTopNeg, childNeg);
    this.ownCollapsedMarginTopPos = Math.max(this.ownCollapsedMarginTopPos, childPos);
    this.ownCollapsedMarginTopNeg = Math.min(this.ownCollapsedMarginTopNeg, childNeg);
    if (!collapseTopMargin) {
      final int combined = this.collapsedMarginTopPos + this.collapsedMarginTopNeg;
      final Insets mi = this.marginInsets;
      if (mi != null) {
        if (combined != mi.top) {
          this.marginInsets = new Insets(combined, mi.left, mi.bottom, mi.right);
        }
      } else if (combined != 0) {
        this.marginInsets = new Insets(combined, 0, 0, 0);
      }
    }
  }

  void absorbMarginBottomChild(final int childPos, final int childNeg) {
    this.collapsedMarginBottomPos = Math.max(this.collapsedMarginBottomPos, childPos);
    this.collapsedMarginBottomNeg = Math.min(this.collapsedMarginBottomNeg, childNeg);
    if (!collapseBottomMargin) {
      final int combined = this.collapsedMarginBottomPos + this.collapsedMarginBottomNeg;
      final Insets mi = this.marginInsets;
      if (mi != null) {
        if (combined != mi.bottom) {
          this.marginInsets = new Insets(mi.top, mi.left, combined, mi.right);
        }
      } else if (combined != 0) {
        this.marginInsets = new Insets(0, 0, combined, 0);
      }
    }
  }

  @Nullable Integer getLastLineBaseline() {
    if (this.bodyLayout == null) {
      return null;
    }
    final Integer vpBl = this.bodyLayout.getLastLineBaseline();
    return vpBl == null ? null : Integer.valueOf(this.bodyLayout.getY() + vpBl.intValue());
  }

  @Nullable Integer getInlineBlockBaseline() {
    final RenderState rs = this.modelNode == null ? null : this.modelNode.getRenderState();
    if (rs != null) {
      final int ox = rs.getOverflowX();
      final int oy = rs.getOverflowY();
      if (((ox != RenderState.OVERFLOW_NONE) && (ox != RenderState.OVERFLOW_VISIBLE))
          || ((oy != RenderState.OVERFLOW_NONE) && (oy != RenderState.OVERFLOW_VISIBLE))) {
        return null;
      }
    }
    return this.getLastLineBaseline();
  }

  public int getHorizontalScrollBarHeight() {
    return hasHScrollBar ? SCROLL_BAR_THICKNESS : 0;
  }

  public int getVerticalScrollBarHeight() {
    return hasVScrollBar ? SCROLL_BAR_THICKNESS : 0;
  }
}