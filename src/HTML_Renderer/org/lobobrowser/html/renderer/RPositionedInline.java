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
package org.lobobrowser.html.renderer;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.SortedSet;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.OutlineInfo;
import org.lobobrowser.html.style.RenderState;

/**
 * Container and visual wrapper for inline elements with {@code position: relative}
 * or {@code position: sticky}.
 */
final class RPositionedInline extends BaseRCollection implements RElement, RenderableContainer {
  private static final Logger logger = Logger.getLogger(RPositionedInline.class.getName());

  static final class Fragment {
    final @Nullable RLine line;
    final @NonNull BoundableRenderable item;

    Fragment(final @Nullable RLine line, final @NonNull BoundableRenderable item) {
      this.line = line;
      this.item = item;
    }
  }

  private RBlockViewport hostViewport;
  private RenderableContainer parentContainer;
  private @Nullable RPositionedInline parentInline;
  private Insets paddingInsets = RBlockViewport.ZERO_INSETS;
  private RLine startLine;
  private int startXOffset;
  private int relativeOffsetX;
  private int relativeOffsetY;
  private int zIndex;
  private boolean hasExplicitZIndex;

  private boolean hasBounds;
  private int minFragX;
  private int minFragY;
  private int maxFragX;
  private int maxFragY;

  private final List<Fragment> fragments = new ArrayList<>(4);
  private final PositionedRenderables positioned = new PositionedRenderables(this);
  private Collection<DelayedPair> delayedPairs;

  RPositionedInline(final RenderableContainer hostContainer, final ModelNode modelNode) {
    super(hostContainer, modelNode);
  }

  void resetForLayout(final RBlockViewport hostViewport, final RenderableContainer parentContainer,
      final @Nullable RPositionedInline parentInline, final Insets paddingInsets,
      final RLine startLine, final int startXOffset) {
    this.hostViewport = hostViewport;
    this.parentContainer = parentContainer;
    this.parentInline = parentInline;
    this.paddingInsets = paddingInsets != null ? paddingInsets : RBlockViewport.ZERO_INSETS;
    this.startLine = startLine;
    this.startXOffset = startXOffset;
    this.relativeOffsetX = 0;
    this.relativeOffsetY = 0;
    this.zIndex = 0;
    this.hasExplicitZIndex = false;
    this.hasBounds = false;
    this.minFragX = 0;
    this.minFragY = 0;
    this.maxFragX = 0;
    this.maxFragY = 0;
    this.fragments.clear();
    this.positioned.reset();
    if (this.delayedPairs != null) {
      this.delayedPairs.clear();
    }
  }

  RBlockViewport getHostViewport() {
    return this.hostViewport;
  }

  int getRelativeOffsetX() {
    return this.relativeOffsetX;
  }

  int getRelativeOffsetY() {
    return this.relativeOffsetY;
  }

  void includeFragmentBounds(final int minX, final int minY, final int maxX, final int maxY) {
    if (!this.hasBounds) {
      this.minFragX = minX;
      this.minFragY = minY;
      this.maxFragX = maxX;
      this.maxFragY = maxY;
      this.hasBounds = true;
    } else {
      if (minX < this.minFragX) {
        this.minFragX = minX;
      }
      if (minY < this.minFragY) {
        this.minFragY = minY;
      }
      if (maxX > this.maxFragX) {
        this.maxFragX = maxX;
      }
      if (maxY > this.maxFragY) {
        this.maxFragY = maxY;
      }
    }
  }

  void addFragment(final @Nullable RLine line, final @NonNull BoundableRenderable item) {
    this.fragments.add(new Fragment(line, item));
  }

  void finalizeBounds(final RenderState rs) {
    final int padTop = this.paddingInsets.top;
    final int padBottom = this.paddingInsets.bottom;
    if (this.hasBounds) {
      this.x = this.minFragX;
      this.y = this.minFragY - padTop;
      this.width = Math.max(0, this.maxFragX - this.minFragX);
      this.height = Math.max(0, (this.maxFragY + padBottom) - this.y);
    } else if (this.startLine != null) {
      int lineH = this.startLine.getHeight();
      if (lineH <= 0 && rs != null) {
        final FontMetrics fm = rs.getFontMetrics();
        if (fm != null) {
          lineH = fm.getHeight();
        }
      }
      this.x = this.startLine.getX() + this.startXOffset;
      this.y = this.startLine.getY() - padTop;
      this.width = 0;
      this.height = Math.max(0, lineH + padTop + padBottom);
    } else {
      this.x = 0;
      this.y = 0;
      this.width = 0;
      this.height = 0;
    }

    int parsedZ = 0;
    boolean explicitZ = false;
    if (this.modelNode instanceof HTMLElementImpl) {
      final JStyleProperties props = ((HTMLElementImpl) this.modelNode).getCurrentStyle();
      final Integer zVal = props.getZIndexValue();
      if (zVal != null) {
        parsedZ = zVal.intValue();
        explicitZ = true;
      }
    }
    this.zIndex = parsedZ;
    this.hasExplicitZIndex = explicitZ;
  }

  void computeOffset(final RenderState rs) {
    final int pos = rs != null ? rs.getPosition() : RenderState.POSITION_STATIC;
    int dx = 0;
    int dy = 0;
    if (pos == RenderState.POSITION_RELATIVE) {
      final RenderableContainer hostContainer = this.hostViewport.container;
      final int refW = Math.max(0, hostContainer.getInnerMostWidth());
      final int refH = Math.max(0, hostContainer.getInnerMostHeight());
      final Point rel = BaseElementRenderable.computeRelativeOffset(rs, refW, refH);
      dx = rel.x;
      dy = rel.y;
    } else if (pos == RenderState.POSITION_STICKY) {
      this.relativeOffsetX = 0;
      this.relativeOffsetY = 0;
      final Point sticky = BaseElementRenderable.computeStickyOffset(
          this, RBlockViewport.ZERO_INSETS, rs, this.hostViewport.container);
      dx = sticky.x;
      dy = sticky.y;
    }
    if (this.parentInline != null) {
      dx += this.parentInline.relativeOffsetX;
      dy += this.parentInline.relativeOffsetY;
    }
    this.relativeOffsetX = dx;
    this.relativeOffsetY = dy;
  }

  void updateStickyOffset() {
    final RenderState rs = this.modelNode != null ? this.modelNode.getRenderState() : null;
    if (rs == null) {
      return;
    }
    if (rs.getPosition() == RenderState.POSITION_STICKY) {
      this.computeOffset(rs);
    } else if (this.parentInline != null) {
      this.computeOffset(rs);
    }
  }

  void drainDelayedPairs(final boolean sizeOnly) {
    final Collection<DelayedPair> pairs = this.delayedPairs;
    if ((pairs == null) || pairs.isEmpty()) {
      return;
    }
    final List<DelayedPair> batch = new ArrayList<>(pairs);
    pairs.clear();
    for (final DelayedPair pair : batch) {
      if (pair.containingBlock == this) {
        final BoundableRenderable r = pair.positionPairChild(sizeOnly);
        if (pair.isStackingDelegation || pair.isRelative) {
          this.addPositionedRenderable(r, false, false);
        } else {
          r.setOriginalParent(this);
          if (!pair.isFixed && !this.createsStackingContext()) {
            this.addPositionedRenderable(r, false, true);
            final RenderableContainer sc = RBlockViewport.getStackingContextAncestor(this.parentContainer);
            if ((sc != null) && (sc != this) && (this.parentContainer != null)) {
              this.parentContainer.addDelayedPair(DelayedPair.forStackingDelegation(this, sc, r));
            }
          } else {
            this.addPositionedRenderable(r, pair.isFixed, false);
          }
        }
        if ((this.delayedPairs != null) && !this.delayedPairs.isEmpty()) {
          this.drainDelayedPairs(sizeOnly);
        }
      } else if (this.parentContainer != null) {
        this.parentContainer.addDelayedPair(pair);
      }
    }
  }

  private void addPositionedRenderable(final @NonNull BoundableRenderable renderable,
      final boolean isFixed, final boolean isDelegated) {
    this.positioned.add(renderable, false, false, isFixed, isDelegated, this.hostViewport.container);
  }

  @Override
  public int getVisualX() {
    return this.x + this.relativeOffsetX;
  }

  @Override
  public int getVisualY() {
    return this.y + this.relativeOffsetY;
  }

  @Override
  public int getZIndex() {
    return this.zIndex;
  }

  @Override
  public boolean hasExplicitZIndex() {
    return this.hasExplicitZIndex;
  }

  @Override
  public boolean createsStackingContext() {
    if (this.modelNode instanceof HTMLElementImpl) {
      final HTMLElementImpl el = (HTMLElementImpl) this.modelNode;
      final RenderState rs = el.getRenderState();
      if ((rs != null) && (rs.getPosition() == RenderState.POSITION_STICKY)) {
        return true;
      }
      return el.getCurrentStyle().getZIndexValue() != null;
    }
    return false;
  }

  @Override
  public Rectangle getVisualBounds() {
    final int vx = this.getVisualX();
    final int vy = this.getVisualY();
    int minX = vx;
    int minY = vy;
    int maxX = vx + this.width;
    int maxY = vy + this.height;
    final SortedSet<@NonNull PositionedRenderable> prs = this.positioned.getSet();
    if (prs != null) {
      for (final PositionedRenderable pr : prs) {
        if (pr.isDelegated()) {
          continue;
        }
        final Rectangle childVb;
        if (pr.renderable instanceof TranslatedRenderable) {
          final BoundableRenderable child = (BoundableRenderable) ((TranslatedRenderable) pr.renderable).getChild();
          final Point origInVp = child.getOriginalParent().getOriginRelativeTo(this.hostViewport);
          childVb = child.getVisualBounds();
          childVb.x = origInVp.x + child.getVisualX() + this.relativeOffsetX;
          childVb.y = origInVp.y + child.getVisualY() + this.relativeOffsetY;
        } else {
          childVb = pr.getVisualBounds();
          childVb.translate(vx, vy);
        }
        minX = Math.min(minX, childVb.x);
        minY = Math.min(minY, childVb.y);
        maxX = Math.max(maxX, childVb.x + childVb.width);
        maxY = Math.max(maxY, childVb.y + childVb.height);
      }
    }
    return new Rectangle(minX, minY, Math.max(0, maxX - minX), Math.max(0, maxY - minY));
  }

  @Override
  public Rectangle getPaintBounds() {
    final Rectangle vb = this.getVisualBounds();
    final RenderState rs = this.modelNode != null ? this.modelNode.getRenderState() : null;
    final OutlineInfo oinfo = rs != null ? rs.getOutlineInfo() : null;
    if (oinfo == null || !oinfo.isVisible()) {
      return vb;
    }
    final int w = oinfo.width;
    final int vx = this.getVisualX();
    final int vy = this.getVisualY();
    final int ox = vx - w;
    final int oy = vy - w;
    final int ox2 = vx + Math.max(0, this.width) + w;
    final int oy2 = vy + Math.max(0, this.height) + w;
    final int minX = Math.min(vb.x, ox);
    final int minY = Math.min(vb.y, oy);
    final int maxX = Math.max(vb.x + vb.width, ox2);
    final int maxY = Math.max(vb.y + vb.height, oy2);
    return new Rectangle(minX, minY, Math.max(0, maxX - minX), Math.max(0, maxY - minY));
  }

  @Override
  public void paint(final Graphics g) {
    final RenderState rs = this.modelNode != null ? this.modelNode.getRenderState() : null;
    if ((rs != null) && (rs.getVisibility() != RenderState.VISIBILITY_VISIBLE)) {
      return;
    }

    final Graphics g2 = g.create();
    g2.translate(this.relativeOffsetX, this.relativeOffsetY);
    try {
      final SortedSet<@NonNull PositionedRenderable> prs = this.positioned.getSet();
      if (prs != null) {
        for (final PositionedRenderable pr : prs) {
          if (pr.renderable.getZIndex() >= 0) {
            break;
          }
          if (!pr.isDelegated()) {
            this.paintPositionedChild(g2, pr);
          }
        }
      }

      for (final Fragment frag : this.fragments) {
        final BoundableRenderable item = frag.item;
        if ((item instanceof BaseBoundableRenderable) && (((BaseBoundableRenderable) item).getDelegator() != this)) {
          continue;
        }
        final int fx = (frag.line != null ? frag.line.getX() : 0) + item.getX() - this.x;
        final int fy = (frag.line != null ? frag.line.getY() : 0) + item.getY() - this.y;
        if (item instanceof RElement) {
          final int vx = fx + (item.getVisualX() - item.getX());
          final int vy = fy + (item.getVisualY() - item.getY());
          final Graphics fg = g2.create();
          fg.translate(vx, vy);
          try {
            ((RElement) item).paint(fg);
          } finally {
            fg.dispose();
          }
        } else {
          final Graphics fg = g2.create();
          fg.translate(fx, fy);
          try {
            final ModelNode itemNode = item.getModelNode();
            final RenderState itemRs = itemNode != null ? itemNode.getRenderState() : null;
            if (itemRs != null) {
              final Color textColor = itemRs.getColor();
              if (textColor != null) {
                fg.setColor(textColor);
              }
              final Font font = itemRs.getFont();
              if (font != null) {
                fg.setFont(font);
              }
            }
            item.paint(fg);
          } finally {
            fg.dispose();
          }
        }
      }

      if (prs != null) {
        for (final PositionedRenderable pr : prs) {
          if (pr.renderable.getZIndex() < 0) {
            continue;
          }
          if (!pr.isDelegated()) {
            this.paintPositionedChild(g2, pr);
          }
        }
      }

      if (rs != null) {
        final OutlineInfo oinfo = rs.getOutlineInfo();
        if (oinfo != null && oinfo.isVisible()) {
          BaseElementRenderable.paintOutlineRect(g2, oinfo, 0, 0, this.width, this.height);
        }
      }
    } finally {
      g2.dispose();
    }
  }

  private void paintPositionedChild(final Graphics g2, final PositionedRenderable pr) {
    if (pr.renderable instanceof TranslatedRenderable) {
      final BoundableRenderable child = (BoundableRenderable) ((TranslatedRenderable) pr.renderable).getChild();
      final Point origInVp = child.getOriginalParent().getOriginRelativeTo(this.hostViewport);
      final Graphics cg = g2.create();
      cg.translate(origInVp.x - this.x, origInVp.y - this.y);
      try {
        child.paintTranslated(cg);
      } finally {
        cg.dispose();
      }
    } else {
      pr.renderable.paintTranslated(g2);
    }
  }

  @Override
  public RenderableSpot hitTest(final int localX, final int localY) {
    final SortedSet<@NonNull PositionedRenderable> prs = this.positioned.getSet();
    final int prSize = prs == null ? 0 : prs.size();
    final PositionedRenderable[] prArray = prSize == 0 ? null : prs.toArray(PositionedRenderable.EMPTY_ARRAY);
    int index = prSize - 1;

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (pr.renderable.getZIndex() < 0) {
          break;
        }
        final RenderableSpot spot = this.hitTestPositionedChild(pr, localX, localY);
        if (spot != null) {
          return spot;
        }
      }
    }

    for (int i = this.fragments.size() - 1; i >= 0; i--) {
      final Fragment frag = this.fragments.get(i);
      final BoundableRenderable item = frag.item;
      if ((item instanceof BaseBoundableRenderable) && (((BaseBoundableRenderable) item).getDelegator() != this)) {
        continue;
      }
      final int fx = (frag.line != null ? frag.line.getX() : 0) + item.getVisualX() - this.x;
      final int fy = (frag.line != null ? frag.line.getY() : 0) + item.getVisualY() - this.y;
      final int relX = localX - fx;
      final int relY = localY - fy;
      if ((relX >= 0) && (relX < item.getVisualWidth()) && (relY >= 0) && (relY < item.getVisualHeight())) {
        final RenderableSpot spot = item.hitTest(relX, relY);
        if (spot != null) {
          return spot;
        }
      }
    }

    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        final RenderableSpot spot = this.hitTestPositionedChild(pr, localX, localY);
        if (spot != null) {
          return spot;
        }
      }
    }

    return null;
  }

  private @Nullable RenderableSpot hitTestPositionedChild(final PositionedRenderable pr, final int localX, final int localY) {
    if (pr.isDelegated()) {
      return null;
    }
    final Rectangle clip = pr.getClipBoundsInParent();
    if ((clip != null) && !clip.contains(localX, localY)) {
      return null;
    }
    if (pr.renderable instanceof TranslatedRenderable) {
      final BoundableRenderable child = (BoundableRenderable) ((TranslatedRenderable) pr.renderable).getChild();
      final RCollection origParent = child.getOriginalParent();
      if (origParent == this) {
        final Rectangle vb = pr.getVisualBounds();
        if (vb.contains(localX, localY)) {
          return child.hitTest(localX - vb.x, localY - vb.y);
        }
        return null;
      }
      final Point origInVp = origParent.getOriginRelativeTo(this.hostViewport);
      final int cx = (origInVp.x - this.x) + child.getVisualX();
      final int cy = (origInVp.y - this.y) + child.getVisualY();
      final int relX = localX - cx;
      final int relY = localY - cy;
      if ((relX >= 0) && (relX < child.getVisualWidth()) && (relY >= 0) && (relY < child.getVisualHeight())) {
        return child.hitTest(relX, relY);
      }
      return null;
    }
    final Rectangle vb = pr.getVisualBounds();
    if (vb.contains(localX, localY)) {
      return pr.renderable.hitTest(localX - vb.x, localY - vb.y);
    }
    return null;
  }

  @Override
  public Iterator<@NonNull ? extends Renderable> getRenderables(final boolean topFirst) {
    final SortedSet<@NonNull PositionedRenderable> prs = this.positioned.getSet();
    if ((prs == null) || prs.isEmpty()) {
      return Collections.emptyIterator();
    }
    if (!topFirst) {
      return prs.iterator();
    }
    final List<@NonNull PositionedRenderable> rev = new ArrayList<>(prs);
    Collections.reverse(rev);
    return rev.iterator();
  }

  @Override
  public void updateWidgetBounds(final int guiX, final int guiY) {
    final SortedSet<@NonNull PositionedRenderable> prs = this.positioned.getSet();
    if (prs == null) {
      return;
    }
    for (final PositionedRenderable pr : prs) {
      if (pr.isDelegated() || (pr.renderable instanceof TranslatedRenderable)) {
        continue;
      }
      if (pr.renderable instanceof RCollection) {
        final RCollection rc = (RCollection) pr.renderable;
        rc.updateWidgetBounds(guiX + rc.getVisualX(), guiY + rc.getVisualY());
      }
    }
  }

  @Override
  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    final RenderableSpot spot = this.hitTest(x, y);
    return spot != null ? spot : new RenderableSpot(this, x, y);
  }

  @Override
  public boolean isContainedByNode() {
    return true;
  }

  @Override
  protected void invalidateLayoutLocal() {
  }

  @Override
  public Rectangle getClipBounds() {
    return null;
  }

  @Override
  public void layout(final int availWidth, final int availHeight, final boolean sizeOnly) {
  }

  @Override
  public int getMarginTop() {
    return 0;
  }

  @Override
  public int getMarginLeft() {
    return 0;
  }

  @Override
  public int getMarginBottom() {
    return 0;
  }

  @Override
  public int getMarginRight() {
    return 0;
  }

  @Override
  public int getCollapsibleMarginTop() {
    return 0;
  }

  @Override
  public int getCollapsibleMarginBottom() {
    return 0;
  }

  @Override
  public void invalidateRenderStyle() {
  }

  @Override
  public void setupRelativePosition(final RenderableContainer container) {
    final RenderState rs = this.modelNode != null ? this.modelNode.getRenderState() : null;
    this.computeOffset(rs);
  }

  @Override
  public void repaint(final ModelNode modelNode) {
    this.repaint();
  }

  @Override
  public Rectangle getBoundsRelativeToBlock() {
    return new Rectangle(this.x, this.y, this.width, this.height);
  }

  @Override
  public Component addComponent(final Component component) {
    return this.hostViewport.container.addComponent(component);
  }

  @Override
  public void updateAllWidgetBounds() {
    this.hostViewport.container.updateAllWidgetBounds();
  }

  @Override
  public Color getPaintedBackgroundColor() {
    return this.hostViewport.container.getPaintedBackgroundColor();
  }

  @Override
  public void addDelayedPair(final DelayedPair pair) {
    LinkedList<DelayedPair> pairs = (LinkedList<DelayedPair>) this.delayedPairs;
    if (pairs == null) {
      pairs = new LinkedList<>();
      this.delayedPairs = pairs;
    } else {
      final ListIterator<DelayedPair> it = pairs.listIterator();
      while (it.hasNext()) {
        final DelayedPair existing = it.next();
        if ((existing.child == pair.child) && (existing.isStackingDelegation == pair.isStackingDelegation)) {
          it.set(pair);
          return;
        }
      }
    }
    pairs.add(pair);
  }

  void addDelayedPairFirst(final DelayedPair pair) {
    LinkedList<DelayedPair> pairs = (LinkedList<DelayedPair>) this.delayedPairs;
    if (pairs == null) {
      pairs = new LinkedList<>();
      this.delayedPairs = pairs;
    } else {
      final ListIterator<DelayedPair> it = pairs.listIterator();
      while (it.hasNext()) {
        final DelayedPair existing = it.next();
        if ((existing.child == pair.child) && (existing.isStackingDelegation == pair.isStackingDelegation)) {
          it.remove();
        }
      }
    }
    pairs.addFirst(pair);
  }

  @Override
  public Collection<DelayedPair> getDelayedPairs() {
    return this.delayedPairs;
  }

  @Override
  public RenderableContainer getParentContainer() {
    return this.parentContainer;
  }

  @Override
  public void clearDelayedPairs() {
    if (this.delayedPairs != null) {
      this.delayedPairs.clear();
    }
  }

  @Override
  public Insets getInsets(final boolean hscroll, final boolean vscroll) {
    return this.paddingInsets;
  }

  @Override
  public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
    return RBlockViewport.ZERO_INSETS;
  }

  @Override
  public Point translateDescendentPoint(final BoundableRenderable descendent, final int px, final int py) {
    final Point p = descendent.getOriginRelativeTo(this);
    p.translate(px, py);
    return p;
  }

  @Override
  public String toString() {
    return "RPositionedInline[node=" + this.modelNode + "]";
  }
}
