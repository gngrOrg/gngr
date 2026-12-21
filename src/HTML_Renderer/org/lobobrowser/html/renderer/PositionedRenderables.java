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

import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Supplier;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Z-ordered collection of {@link PositionedRenderable}s owned by a container
 * renderable (floats, positioned descendants and stacking-context
 * delegations).
 *
 * <p>
 * Shared by {@link RFlex}, {@link RTable}, {@link RBlockViewport} and
 * {@link RPositionedInline} so that ordinal assignment, delayed-pair import,
 * layered painting and hit-testing of positioned children are implemented
 * once.
 * </p>
 */
final class PositionedRenderables {
  private final @NonNull RCollection parent;
  private @Nullable SortedSet<@NonNull PositionedRenderable> set;
  private int ordinal;

  /**
   * @param parent
   *          The collection that added renderables are parented to (and that
   *          becomes the original parent of imported absolute/fixed pairs).
   */
  PositionedRenderables(final @NonNull RCollection parent) {
    this.parent = parent;
  }

  /** Drops all entries and restarts ordinal numbering. */
  void reset() {
    this.set = null;
    this.ordinal = 0;
  }

  /** @return the underlying z-ordered set, or {@code null} if nothing was added since the last reset. */
  @Nullable SortedSet<@NonNull PositionedRenderable> getSet() {
    return this.set;
  }

  boolean isEmpty() {
    final SortedSet<@NonNull PositionedRenderable> s = this.set;
    return (s == null) || s.isEmpty();
  }

  /** @return the entries in z-order, or {@code null} if empty. */
  PositionedRenderable @Nullable [] toArray() {
    final SortedSet<@NonNull PositionedRenderable> s = this.set;
    return ((s == null) || s.isEmpty()) ? null : s.toArray(PositionedRenderable.EMPTY_ARRAY);
  }

  /**
   * Adds a renderable, parents it to the owning collection and registers its
   * Swing component (if any) with {@code componentHost}.
   */
  void add(final @NonNull BoundableRenderable renderable, final boolean verticalAlignable, final boolean isFloat,
      final boolean isFixed, final boolean isDelegated, final @Nullable RenderableContainer componentHost) {
    // Expected to be called only in GUI thread.
    SortedSet<@NonNull PositionedRenderable> s = this.set;
    if (s == null) {
      s = new TreeSet<>(new ZIndexComparator());
      this.set = s;
    }
    s.add(new PositionedRenderable(renderable, verticalAlignable, this.ordinal++, isFloat, isFixed, isDelegated));
    renderable.setParent(this.parent);
    if ((componentHost != null) && (renderable instanceof RUIControl)) {
      componentHost.addComponent(((RUIControl) renderable).widget.getComponent());
    }
  }

  /**
   * Positions and imports a {@link DelayedPair} whose containing block is
   * {@code owner}.
   *
   * <p>
   * Relative and stacking-delegation pairs are added directly. Absolute pairs
   * are shifted by {@code offset} (if non-null). When {@code owner} does not
   * create a stacking context, a non-fixed absolute child is kept here only as
   * a delegated (non-painting) entry and a stacking-delegation pair is queued
   * on {@code owner} for the nearest stacking-context ancestor.
   * </p>
   */
  void importDelayedPair(final DelayedPair pair, final boolean sizeOnly, final @NonNull RenderableContainer owner,
      final @Nullable Insets offset) {
    final BoundableRenderable r = pair.positionPairChild(sizeOnly);
    if (pair.isStackingDelegation || pair.isRelative) {
      this.add(r, false, false, false, false, owner);
      return;
    }
    if (offset != null) {
      r.setX(r.getX() + offset.left);
      r.setY(r.getY() + offset.top);
    }
    r.setOriginalParent(this.parent);
    if (!pair.isFixed && !owner.createsStackingContext()) {
      this.add(r, false, false, false, true, owner);
      final RenderableContainer sc = RBlockViewport.getStackingContextAncestor(owner.getEffectiveParentContainer());
      if ((sc != null) && (sc != owner)) {
        final DelayedPair sp = DelayedPair.forStackingDelegation(owner, sc, r);
        if (owner instanceof BaseElementRenderable) {
          ((BaseElementRenderable) owner).addDelayedPairFirst(sp);
        } else {
          owner.addDelayedPair(sp);
        }
      }
    } else {
      this.add(r, false, false, pair.isFixed, false, owner);
    }
  }

  /** Paints entries with a negative z-index, in z-order. */
  void paintNegativeZ(final Graphics g) {
    final SortedSet<@NonNull PositionedRenderable> s = this.set;
    if (s != null) {
      for (final PositionedRenderable pr : s) {
        if (pr.renderable.getZIndex() < 0) {
          pr.paint(g);
        }
      }
    }
  }

  /** Paints entries with a non-negative z-index, in z-order. */
  void paintNonNegativeZ(final Graphics g) {
    final SortedSet<@NonNull PositionedRenderable> s = this.set;
    if (s != null) {
      for (final PositionedRenderable pr : s) {
        if (pr.renderable.getZIndex() >= 0) {
          pr.paint(g);
        }
      }
    }
  }

  /**
   * Hit-tests in reverse paint order: non-negative z-index entries, then
   * {@code inFlow} (the container's in-flow content), then negative z-index
   * entries.
   *
   * @return the first spot found, or {@code null}.
   */
  @Nullable RenderableSpot findSpot(final int x, final int y, final boolean isHitTest,
      final Supplier<@Nullable RenderableSpot> inFlow) {
    final PositionedRenderable[] prArray = this.toArray();
    int index = prArray == null ? -1 : prArray.length - 1;
    if (prArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = prArray[index];
        if (pr.renderable.getZIndex() < 0) {
          break;
        }
        final RenderableSpot spot = findChildSpot(pr, x, y, isHitTest);
        if (spot != null) {
          return spot;
        }
      }
    }
    final RenderableSpot flowSpot = inFlow.get();
    if (flowSpot != null) {
      return flowSpot;
    }
    if (prArray != null) {
      for (; index >= 0; index--) {
        final RenderableSpot spot = findChildSpot(prArray[index], x, y, isHitTest);
        if (spot != null) {
          return spot;
        }
      }
    }
    return null;
  }

  /**
   * Hit-tests (or finds the lowest renderable spot of) a single entry at
   * {@code (x, y)} in the owning collection's coordinate space, honoring the
   * entry's delegation and ancestor clip.
   */
  static @Nullable RenderableSpot findChildSpot(final PositionedRenderable pr, final int x, final int y,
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
    final int cx;
    final int cy;
    if (target instanceof RPositionedInline) {
      final Point offset = pr.getOffset();
      cx = x - offset.x - pr.renderable.getVisualX();
      cy = y - offset.y - pr.renderable.getVisualY();
    } else {
      final Rectangle vb = pr.getVisualBounds();
      if (!vb.contains(x, y)) {
        return null;
      }
      cx = x - vb.x;
      cy = y - vb.y;
    }
    return isHitTest ? pr.renderable.hitTest(cx, cy) : pr.renderable.getLowestRenderableSpot(cx, cy);
  }

  /**
   * @return the maximum of {@code start} and the right visual edge of every
   *         non-fixed entry (translated entries are intersected with their
   *         ancestor clip).
   */
  int maxVisualRight(final int start) {
    int res = start;
    final SortedSet<@NonNull PositionedRenderable> s = this.set;
    if (s != null) {
      for (final PositionedRenderable pr : s) {
        if (pr.isFixed()) {
          continue;
        }
        if (pr.renderable instanceof TranslatedRenderable) {
          final Rectangle vb = clippedVisualBounds(pr);
          if (vb != null) {
            res = Math.max(res, vb.x + vb.width);
          }
        } else {
          res = Math.max(res, pr.renderable.getVisualX() + pr.renderable.getVisualWidth());
        }
      }
    }
    return res;
  }

  /**
   * @return the maximum of {@code start} and the bottom visual edge of every
   *         non-fixed entry (translated entries are intersected with their
   *         ancestor clip).
   */
  int maxVisualBottom(final int start) {
    int res = start;
    final SortedSet<@NonNull PositionedRenderable> s = this.set;
    if (s != null) {
      for (final PositionedRenderable pr : s) {
        if (pr.isFixed()) {
          continue;
        }
        if (pr.renderable instanceof TranslatedRenderable) {
          final Rectangle vb = clippedVisualBounds(pr);
          if (vb != null) {
            res = Math.max(res, vb.y + vb.height);
          }
        } else {
          res = Math.max(res, pr.renderable.getVisualY() + pr.renderable.getVisualHeight());
        }
      }
    }
    return res;
  }

  private static @Nullable Rectangle clippedVisualBounds(final PositionedRenderable pr) {
    Rectangle vb = pr.getVisualBounds();
    final Rectangle clip = pr.getClipBoundsInParent();
    if (clip != null) {
      vb = vb.intersection(clip);
      if (vb.isEmpty()) {
        return null;
      }
    }
    return vb;
  }
}
