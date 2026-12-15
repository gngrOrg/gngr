package org.lobobrowser.html.renderer;

import java.util.Comparator;

class ZIndexComparator implements Comparator<PositionedRenderable> {
  // Note: It is assumed that objects don't change their
  // z-indexes or ordinals after entering the sorted set.
  // They may do so after the sorted set is no longer valid.
  private static int effectiveZIndex(final PositionedRenderable element) {
    return element.isNonPositionedFloat() ? 0 : element.renderable.getZIndex();
  }

  public int compare(final PositionedRenderable element1, final PositionedRenderable element2) {
    final int zIndex1 = effectiveZIndex(element1);
    final int zIndex2 = effectiveZIndex(element2);
    final int cmp = Integer.compare(zIndex1, zIndex2);
    if (cmp != 0) {
      return cmp;
    }
    return Integer.compare(element1.ordinal, element2.ordinal);
  }
}
