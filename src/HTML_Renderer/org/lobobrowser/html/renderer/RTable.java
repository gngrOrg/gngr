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
 * Created on Nov 19, 2005
 */
package org.lobobrowser.html.renderer;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.renderer.TableMatrix.RTableRowGroup;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.html.style.RenderThreadState;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.CollectionUtilities;

class RTable extends BaseBlockyRenderable {
  private static final int MAX_CACHE_SIZE = 10;
  private final Map<LayoutKey, LayoutValue> cachedLayout = new HashMap<>(5);
  private final TableMatrix tableMatrix;
  private SortedSet<@NonNull PositionedRenderable> positionedRenderables;
  private int otherOrdinal;
  private LayoutKey lastLayoutKey = null;
  private LayoutValue lastLayoutValue = null;

  public RTable(final HTMLElementImpl modelNode, final UserAgentContext pcontext, final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final RenderableContainer container) {
    super(container, modelNode, pcontext);
    this.tableMatrix = new TableMatrix(modelNode, pcontext, rcontext, frameContext, this, this);
  }

  private boolean isOverflowVisibleX() {
    return (this.overflowX == RenderState.OVERFLOW_NONE) || (this.overflowX == RenderState.OVERFLOW_VISIBLE);
  }

  private boolean isOverflowVisibleY() {
    return (this.overflowY == RenderState.OVERFLOW_NONE) || (this.overflowY == RenderState.OVERFLOW_VISIBLE);
  }

  @Override
  public void paintShifted(final Graphics g) {
    final RenderState rs = this.modelNode.getRenderState();
    if ((rs != null) && (rs.getVisibility() != RenderState.VISIBILITY_VISIBLE)) {
      // Just don't paint it.
      return;
    }

    this.prePaint(g);
    final Dimension size = this.getSize();
    final boolean clipOverflow = !this.isOverflowVisibleX() || !this.isOverflowVisibleY();
    final Graphics paintG;
    if (clipOverflow) {
      final Insets insets = this.getInsetsMarginBorder(false, false);
      final int clipW = Math.max(0, this.width - insets.left - insets.right);
      final int clipH = Math.max(0, this.height - insets.top - insets.bottom);
      paintG = g.create(insets.left, insets.top, clipW, clipH);
      paintG.translate(-insets.left, -insets.top);
    } else {
      paintG = g;
    }
    try {
      final Collection<PositionedRenderable> prs = this.positionedRenderables;
      if (prs != null) {
        for (final PositionedRenderable pr : prs) {
          if (!pr.isDelegated() && (pr.renderable.getZIndex() < 0)) {
            pr.paint(paintG);
          }
        }
      }
      // TODO: No scrollbars
      final TableMatrix tm = this.tableMatrix;
      tm.paint(paintG, size);
      if (prs != null) {
        for (final PositionedRenderable pr : prs) {
          if (!pr.isDelegated() && (pr.renderable.getZIndex() >= 0)) {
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
  public void doLayout(final int availWidth, final int availHeight, final boolean sizeOnly) {
    final Integer forcedW = this.getForcedContentWidth();
    final Integer forcedH = this.getForcedContentHeight();
    final boolean hasOverrides = this.hasLayoutOverrides();

    final Map<LayoutKey, LayoutValue> cachedLayout = this.cachedLayout;
    final RenderState rs = this.modelNode.getRenderState();
    final int whitespace = rs == null ? RenderState.WS_NORMAL : rs.getWhiteSpace();
    final Font font = rs == null ? null : rs.getFont();
    // Having whiteSpace == NOWRAP and having a NOWRAP override
    // are not exactly the same thing.
    final boolean overrideNoWrap = RenderThreadState.getState().overrideNoWrap;
    final LayoutKey layoutKey = new LayoutKey(availWidth, availHeight, whitespace, font, overrideNoWrap);
    LayoutValue layoutValue;
    if (hasOverrides) {
      layoutValue = null;
    } else if (sizeOnly) {
      layoutValue = cachedLayout.get(layoutKey);
    } else {
      if (java.util.Objects.equals(layoutKey, this.lastLayoutKey)) {
        layoutValue = this.lastLayoutValue;
      } else {
        layoutValue = null;
      }
    }
    if (layoutValue == null) {
      final Collection<PositionedRenderable> prs = this.positionedRenderables;
      if (prs != null) {
        prs.clear();
      }
      this.otherOrdinal = 0;
      this.clearGUIComponents();
      this.clearDelayedPairs();
      this.applyStyle(availWidth, availHeight);
      final TableMatrix tm = this.tableMatrix;
      final Insets insets = this.getInsets(false, false);
      final int tableAvailWidth = forcedW != null ? (forcedW.intValue() + insets.left + insets.right) : availWidth;
      final int tableAvailHeight = forcedH != null ? (forcedH.intValue() + insets.top + insets.bottom) : availHeight;
      tm.reset(insets, tableAvailWidth, tableAvailHeight, this.isIgnoreDeclaredWidth());
      // TODO: No scrollbars
      tm.build(tableAvailWidth, tableAvailHeight, sizeOnly);
      tm.doLayout(insets);

      final int resultWidth = forcedW != null ? (forcedW.intValue() + insets.left + insets.right) : tm.getTableWidth();
      final int resultHeight = forcedH != null ? (forcedH.intValue() + insets.top + insets.bottom) : tm.getTableHeight();
      this.width = resultWidth;
      this.height = resultHeight;

      // Import applicable delayed pairs after table dimensions are finalized.
      this.drainDelayedPairsForSelf(pair -> this.importDelayedPair(pair, sizeOnly));

      layoutValue = new LayoutValue(resultWidth, resultHeight);
      if (!hasOverrides) {
        if (sizeOnly) {
          if (cachedLayout.size() > MAX_CACHE_SIZE) {
            // Unlikely, but we should ensure it's bounded.
            cachedLayout.clear();
          }
          cachedLayout.put(layoutKey, layoutValue);
          this.lastLayoutKey = null;
          this.lastLayoutValue = null;
        } else {
          this.lastLayoutKey = layoutKey;
          this.lastLayoutValue = layoutValue;
        }
      }
    }
    this.width = layoutValue.width;
    this.height = layoutValue.height;
    this.sendGUIComponentsToParent();
    if (!sizeOnly) {
      this.sendDelayedPairsToParent();
    }
  }

  @Override
  Integer getFlexFirstBaselineOffset() {
    return this.tableMatrix.getFlexFirstBaselineOffset();
  }

  @Override
  public void invalidateLayoutLocal() {
    super.invalidateLayoutLocal();
    this.cachedLayout.clear();
    this.lastLayoutKey = null;
    this.lastLayoutValue = null;
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.BoundableRenderable#getRenderablePoint(int,
   * int)
   */
  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    final Collection<PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      final Iterator<PositionedRenderable> i = prs.iterator();
      while (i.hasNext()) {
        final PositionedRenderable pr = i.next();
        final BoundableRenderable r = pr.renderable;
        final int childX = x - r.getVisualX();
        final int childY = y - r.getVisualY();
        final RenderableSpot rs = r.getLowestRenderableSpot(childX, childY);
        if (rs != null) {
          return rs;
        }
      }
    }
    final RenderableSpot rs = this.tableMatrix.getLowestRenderableSpot(x, y);
    if (rs != null) {
      return rs;
    }
    return new RenderableSpot(this, x, y);
  }

  private static RenderableSpot hitTestPositioned(final PositionedRenderable pr, final int x, final int y) {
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
      final java.awt.Point offset = pr.getOffset();
      return pr.renderable.hitTest(x - offset.x - pr.renderable.getVisualX(),
          y - offset.y - pr.renderable.getVisualY());
    }
    final Rectangle vb = pr.getVisualBounds();
    if (vb.contains(x, y)) {
      return pr.renderable.hitTest(x - vb.x, y - vb.y);
    }
    return null;
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    if (!this.isOverflowVisibleX() || !this.isOverflowVisibleY()) {
      final Insets insets = this.getInsetsMarginBorder(false, false);
      if ((x < insets.left) || (x >= (this.width - insets.right))
          || (y < insets.top) || (y >= (this.height - insets.bottom))) {
        return new RenderableSpot(this, x, y);
      }
    }

    final SortedSet<PositionedRenderable> prs = this.positionedRenderables;
    final int size = prs == null ? 0 : prs.size();
    final PositionedRenderable[] prArray = size == 0 ? null : prs.toArray(PositionedRenderable.EMPTY_ARRAY);
    int index = size - 1;

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (pr.renderable.getZIndex() < 0) {
          break;
        }
        final RenderableSpot spot = hitTestPositioned(pr, x, y);
        if (spot != null) {
          return spot;
        }
      }
    }

    final RenderableSpot matrixSpot = this.tableMatrix.hitTest(x, y);
    if (matrixSpot != null) {
      return matrixSpot;
    }

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        final RenderableSpot spot = hitTestPositioned(pr, x, y);
        if (spot != null) {
          return spot;
        }
      }
    }

    return new RenderableSpot(this, x, y);
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.RCollection#getRenderables()
   */
  public Iterator<@NonNull ? extends Renderable> getRenderables(final boolean topFirst) {
    final Collection<@NonNull PositionedRenderable> prs = this.positionedRenderables;
    if (prs != null) {
      final List<@NonNull Renderable> c = new java.util.LinkedList<>();
      final Iterator<@NonNull PositionedRenderable> i = prs.iterator();
      while (i.hasNext()) {
        final PositionedRenderable pr = i.next();
        final BoundableRenderable r = pr.renderable;
        c.add(r);
      }
      final Iterator<@NonNull RAbstractCell> i2 = this.tableMatrix.getCells();
      while (i2.hasNext()) {
        c.add(i2.next());
      }

      final Iterator<@NonNull RTableRowGroup> i3 = this.tableMatrix.getRowGroups();
      while (i3.hasNext()) {
        c.add(i3.next());
      }

      if (topFirst) {
        Collections.reverse(c);
      }

      return c.iterator();
    } else {
      final Iterator<@NonNull Renderable>[] rs = new Iterator[] {this.tableMatrix.getCells(), this.tableMatrix.getRowGroups()};
      return CollectionUtilities.iteratorUnion(rs);
    }
  }

  public void repaint(final ModelNode modelNode) {
    // NOP
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.RenderableContainer#getBackground()
   */
  public Color getPaintedBackgroundColor() {
    return this.container.getPaintedBackgroundColor();
  }

  private final void addPositionedRenderable(final @NonNull BoundableRenderable renderable,
      final boolean verticalAlignable, final boolean isFloat, final boolean isFixed, final boolean isDelegated) {
    // Expected to be called only in GUI thread.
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
  public String toString() {
    return "RTable[this=" + System.identityHashCode(this) + ",node=" + this.modelNode + "]";
  }

  private static class LayoutKey {
    public final int availWidth;
    public final int availHeight;
    public final int whitespace;
    public final Font font;
    public final boolean overrideNoWrap;

    public LayoutKey(final int availWidth, final int availHeight, final int whitespace, final Font font, final boolean overrideNoWrap) {
      super();
      this.availWidth = availWidth;
      this.availHeight = availHeight;
      this.whitespace = whitespace;
      this.font = font;
      this.overrideNoWrap = overrideNoWrap;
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
      return (other.availWidth == this.availWidth) && (other.availHeight == this.availHeight) && (other.whitespace == this.whitespace)
          && (other.overrideNoWrap == this.overrideNoWrap) && java.util.Objects.equals(other.font, this.font);
    }

    @Override
    public int hashCode() {
      final Font font = this.font;
      return ((this.availWidth * 1000) + this.availHeight) ^ (font == null ? 0 : font.hashCode()) ^ this.whitespace;
    }
  }

  private static class LayoutValue {
    public final int width;
    public final int height;

    public LayoutValue(final int width, final int height) {
      this.width = width;
      this.height = height;
    }
  }

  @Override
  public void layout(int availWidth, int availHeight, boolean b, boolean c, FloatingBoundsSource source, boolean sizeOnly) {
    this.doLayout(availWidth, availHeight, sizeOnly);
  }

}
