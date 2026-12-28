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

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.style.OutlineInfo;
import org.lobobrowser.html.style.RenderState;

import cz.vutbr.web.css.CSSProperty.VerticalAlign;

/**
 * @author J. H. S.
 */
class RLine extends BaseRCollection {
  private final ArrayList<@NonNull Renderable> renderables = new ArrayList<>(8);
  // private final RenderState startRenderState;
  private int baseLineOffset;
  private int desiredMaxWidth;

  /**
   * Offset where next renderable should be placed. This can be different to
   * width.
   */
  private int xoffset;

  private boolean allowOverflow = false;
  private boolean firstAllowOverflowWord = false;
  private boolean hasVerticalMetrics = false;
  private boolean strutApplied = false;
  private int minBoxTop = 0;
  private int maxBoxBottom = 0;
  private int maxTopAlignHeight = 0;
  private int maxBottomAlignHeight = 0;
  private int maxMiddleAlignHeight = 0;
  private boolean hasWords = false;
  private boolean hasPendingInlineBaseline = false;
  private int pendingInlineMinTop = 0;
  private int pendingInlineMaxBottom = 0;
  private boolean hasExplicitPendingInline = false;
  private @Nullable Map<ModelNode, AlignedSubtree> alignedSubtrees = null;
  private @Nullable Map<ModelNode, AlignedSubtree> pendingAlignedSubtrees = null;

  private static final class AlignedSubtree {
    final VerticalAlign align;
    boolean hasMetrics = false;
    int minTop = 0;
    int maxBottom = 0;

    AlignedSubtree(final VerticalAlign align) {
      this.align = align;
    }

    boolean include(final int top, final int bottom) {
      if (!this.hasMetrics) {
        this.minTop = top;
        this.maxBottom = bottom;
        this.hasMetrics = true;
        return true;
      }
      boolean changed = false;
      if (top < this.minTop) {
        this.minTop = top;
        changed = true;
      }
      if (bottom > this.maxBottom) {
        this.maxBottom = bottom;
        changed = true;
      }
      return changed;
    }

    int getHeight() {
      return this.hasMetrics ? Math.max(0, this.maxBottom - this.minTop) : 0;
    }

    int getBaselineY(final int lineHeight) {
      if (!this.hasMetrics) {
        return 0;
      }
      return this.align == VerticalAlign.TOP ? -this.minTop : (lineHeight - this.maxBottom);
    }
  }

  public RLine(final ModelNode modelNode, final RenderableContainer container, final int x, final int y, final int desiredMaxWidth,
      final int height,
      final boolean initialAllowOverflow) {
    // Note that in the case of RLine, modelNode is the context node
    // at the beginning of the line, not a node that encloses the whole line.
    super(container, modelNode);
    this.x = x;
    this.y = y;
    this.height = height;
    this.desiredMaxWidth = desiredMaxWidth;
    // Layout here can always be "invalidated"
    this.layoutUpTreeCanBeInvalidated = true;
    this.allowOverflow = initialAllowOverflow;
  }

  public void setAllowOverflow(final boolean flag) {
    if (flag != this.allowOverflow) {
      this.allowOverflow = flag;
      if (flag) {
        // Set to true only if allowOverflow was
        // previously false.
        this.firstAllowOverflowWord = true;
      }
    }
  }

  public boolean isAllowOverflow() {
    return this.allowOverflow;
  }

  /**
   * This method should only be invoked when the line has no items yet.
   */
  public void changeLimits(final int x, final int desiredMaxWidth) {
    this.x = x;
    this.desiredMaxWidth = desiredMaxWidth;
  }

  public int getBaselineOffset() {
    return this.baseLineOffset;
  }

  @Override
  protected void invalidateLayoutLocal() {
    // Workaround for fact that RBlockViewport does not
    // get validated or invalidated.
    this.layoutUpTreeCanBeInvalidated = true;
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * net.sourceforge.xamj.domimpl.markup.Renderable#paint(java.awt.Graphics)
   */

  public void paint(final Graphics g) {
    // Paint according to render state of the start of line first.
    final RenderState rs = this.modelNode.getRenderState();

    if ((rs != null) && (rs.getVisibility() != RenderState.VISIBILITY_VISIBLE)) {
      // Just don't paint it.
      return;
    }

    if (rs != null) {
      final Color textColor = rs.getColor();
      g.setColor(textColor);
      final Font font = rs.getFont();
      g.setFont(font);
    }
    // Note that partial paints of the line can only be done
    // if all RStyleChanger's are applied first.
    final Iterator<Renderable> i = this.renderables.iterator();
    while (i.hasNext()) {
      final Renderable r = i.next();
      if (r instanceof RElement) {
        // RElements should be translated.
        final RElement relement = (RElement) r;
        if (!relement.isDelegated()) {
        final Graphics newG = g.create();
        newG.translate(relement.getVisualX(), relement.getVisualY());
        try {
          relement.paint(newG);
        } finally {
          newG.dispose();
        }
        }
      } else if (r instanceof BoundableRenderable) {
        final BoundableRenderable br = (BoundableRenderable) r;
        if (!br.isDelegated()) {
          br.paintTranslated(g);
        }
      } else {
        r.paint(g);
      }
    }
    this.paintInlineOutlines(g);
  }

  private void paintInlineOutlines(final Graphics g) {
    Map<HTMLElementImpl, int[]> outlineBounds = null;
    final ArrayList<@NonNull Renderable> items = this.renderables;
    final int size = items.size();
    ArrayList<HTMLElementImpl> chain = null;
    for (int i = 0; i < size; i++) {
      final Renderable r = items.get(i);
      if (!(r instanceof BoundableRenderable)) {
        continue;
      }
      final BoundableRenderable br = (BoundableRenderable) r;
      if (br.isDelegated()) {
        continue;
      }
      ModelNode cur = br instanceof RElement ? br.getModelNode().getParentModelNode() : br.getModelNode();
      if (cur == null || cur == this.modelNode) {
        continue;
      }
      if (chain != null) {
        chain.clear();
      }
      while (cur != null && cur != this.modelNode) {
        if (cur instanceof HTMLElementImpl) {
          final HTMLElementImpl elem = (HTMLElementImpl) cur;
          final RenderState elemRs = elem.getRenderState();
          if (elemRs != null && elemRs.getDisplay() == RenderState.DISPLAY_INLINE) {
            final OutlineInfo oinfo = elemRs.getOutlineInfo();
            if (oinfo != null && oinfo.isVisible() && elemRs.getVisibility() == RenderState.VISIBILITY_VISIBLE) {
              if (chain == null) {
                chain = new ArrayList<>(2);
              }
              chain.add(elem);
            }
          }
        }
        cur = cur.getParentModelNode();
      }
      if (chain != null && !chain.isEmpty()) {
        if (outlineBounds == null) {
          outlineBounds = new LinkedHashMap<>(2);
        }
        final int fx = br.getVisualX();
        final int fy = br.getVisualY();
        final int fx2 = fx + br.getVisualWidth();
        final int fy2 = fy + br.getVisualHeight();
        // Iterate from outermost ancestor to innermost element for deterministic paint order.
        for (int j = chain.size() - 1; j >= 0; j--) {
          final HTMLElementImpl elem = chain.get(j);
          final int[] box = outlineBounds.get(elem);
          if (box == null) {
            outlineBounds.put(elem, new int[] { fx, fy, fx2, fy2 });
          } else {
            if (fx < box[0]) box[0] = fx;
            if (fy < box[1]) box[1] = fy;
            if (fx2 > box[2]) box[2] = fx2;
            if (fy2 > box[3]) box[3] = fy2;
          }
        }
      }
    }
    if (outlineBounds != null) {
      for (final Map.Entry<HTMLElementImpl, int[]> entry : outlineBounds.entrySet()) {
        final RenderState elemRs = entry.getKey().getRenderState();
        final OutlineInfo oinfo = elemRs == null ? null : elemRs.getOutlineInfo();
        if (oinfo != null && oinfo.isVisible()) {
          final int[] box = entry.getValue();
          BaseElementRenderable.paintOutlineRect(g, oinfo, box[0], box[1], box[2] - box[0], box[3] - box[1]);
        }
      }
    }
  }

  @Override
  public boolean extractSelectionText(final StringBuffer buffer, final boolean inSelection, final RenderableSpot startPoint,
      final RenderableSpot endPoint) {
    final boolean result = super.extractSelectionText(buffer, inSelection, startPoint, endPoint);
    if (result) {
      final LineBreak br = this.lineBreak;
      if (br != null) {
        buffer.append(System.getProperty("line.separator"));
      } else {
        final ArrayList<Renderable> renderables = this.renderables;
        final int size = renderables.size();
        if ((size > 0) && !(renderables.get(size - 1) instanceof RBlank)) {
          buffer.append(" ");
        }
      }
    }
    return result;
  }

  public final void addStyleChanger(final @NonNull RStyleChanger sc) {
    this.renderables.add(sc);
  }

  public final void simplyAdd(final @NonNull Renderable r) {
    this.renderables.add(r);
  }

  /**
   * This method adds and positions a renderable in the line, if possible. Note
   * that RLine does not set sizes, but only origins.
   *
   * @throws OverflowException
   *           Thrown if the renderable overflows the line. All overflowing
   *           renderables are added to the exception.
   */
  public final void add(final Renderable renderable) throws OverflowException {
    if (renderable instanceof RWord) {
      this.addWord((RWord) renderable);
    } else if (renderable instanceof RBlank) {
      this.addBlank((RBlank) renderable);
    } else if (renderable instanceof RElement) {
      this.addElement((RElement) renderable);
    } else if (renderable instanceof RSpacing) {
      this.addSpacing((RSpacing) renderable);
    } else if (renderable instanceof RStyleChanger) {
      this.addStyleChanger((RStyleChanger) renderable);
    } else if (renderable instanceof RFloatInfo) {
      this.simplyAdd(renderable);
    } else {
      throw new IllegalArgumentException("Can't add " + renderable);
    }
  }

  public final void addWord(final RWord rword) throws OverflowException {
    // Check if it fits horzizontally
    int offset = this.xoffset;
    final int wiwidth = rword.width;
    final boolean allowOverflow = this.allowOverflow;
    final boolean firstAllowOverflowWord = this.firstAllowOverflowWord;
    if (allowOverflow && firstAllowOverflowWord) {
      this.firstAllowOverflowWord = false;
    }
    if ((!allowOverflow || firstAllowOverflowWord) && (offset != 0) && ((offset + wiwidth) > this.desiredMaxWidth)) {
      final ArrayList<Renderable> renderables = this.renderables;
      ArrayList<Renderable> overflow = null;
      boolean cancel = false;
      // Check if other words need to be overflown (for example,
      // a word just before a markup tag adjacent to the word
      // we're trying to add). An RBlank between words prevents
      // a word from being overflown to the next line (and this
      // is the usefulness of RBlank.)
      int newOffset = offset;
      int newWidth = offset;
      for (int i = renderables.size(); --i >= 0;) {
        final Renderable renderable = renderables.get(i);
        if ((renderable instanceof RWord) || !(renderable instanceof BoundableRenderable)) {
          if (overflow == null) {
            overflow = new ArrayList<>();
          }
          if ((renderable != rword) && (renderable instanceof RWord) && (((RWord) renderable).getX() == 0)) {
            // Can't overflow words starting at offset zero.
            // Note that all or none should be overflown.
            cancel = true;
            // No need to set offset - set later.
            break;
          }
          overflow.add(0, renderable);
          renderables.remove(i);
        } else {
          if (renderable instanceof RBlank) {
            final RBlank rblank = (RBlank) renderable;
            newWidth = rblank.getX();
            newOffset = newWidth + rblank.getWidth();
          } else {
            final BoundableRenderable br = (BoundableRenderable) renderable;
            newWidth = newOffset = br.getX() + br.getWidth();
          }
          break;
        }
      }
      if (cancel) {
        // Oops. Need to undo overflow.
        if (overflow != null) {
          final Iterator<Renderable> i = overflow.iterator();
          while (i.hasNext()) {
            renderables.add(i.next());
          }
        }
      } else {
        if (overflow != null) {
          this.recomputeVerticalLayout();
        }
        this.xoffset = newOffset;
        this.width = newWidth;
        if (overflow == null) {
          throw new OverflowException(Set.of((Renderable) rword));
        } else {
          overflow.add(rword);
          throw new OverflowException(overflow);
        }
      }
    }

    // Add it
    this.hasWords = true;
    this.applyStrutMetrics();
    boolean subtreeChanged = this.applyPendingInlineMetrics();
    subtreeChanged |= this.recordWordMetrics(rword);
    this.applyVerticalBounds(subtreeChanged);

    this.renderables.add(rword);
    rword.setParent(this);
    final int x = offset;
    offset += wiwidth;
    this.width = this.xoffset = offset;
    rword.setX(x);
    this.setWordY(rword);
  }

  public final void addBlank(final RBlank rblank) {
    // NOTE: Blanks may be added without concern for wrapping (?)
    final int x = this.xoffset;
    final int width = rblank.width;
    rblank.setX(x);
    this.setBlankY(rblank);
    this.renderables.add(rblank);
    rblank.setParent(this);
    // Only move xoffset, but not width
    this.xoffset = x + width;
  }

  public final void addSpacing(final RSpacing rblank) {
    // NOTE: Spacing may be added without concern for wrapping (?)
    final int x = this.xoffset;
    final int width = rblank.width;
    rblank.setOrigin(x, (this.height - rblank.height) / 2);
    this.renderables.add(rblank);
    rblank.setParent(this);
    this.width = this.xoffset = x + width;
  }

  /**
   *
   * @param relement
   * @param x
   * @param elementHeight
   *          The required new line height.
   * @param valign
   */
  private final void setElementY(final RElement relement, final int elementHeight, final @Nullable VerticalAlign valign) {
    // At this point height should be more than what's needed.
    int yoffset;
    if (valign != null) {
      switch (valign) {
      case BOTTOM:
        yoffset = this.height - elementHeight;
        break;
      case MIDDLE:
        yoffset = (this.height - elementHeight) / 2;
        break;
      case TOP:
        yoffset = 0;
        break;
      case BASELINE:
      default:
        yoffset = this.getBaselineYForElement(relement) - (elemBaselineOrHeight(relement, elementHeight));
        break;
      }
    } else {
      yoffset = this.getBaselineYForElement(relement) - (elemBaselineOrHeight(relement, elementHeight));
    }
    // RLine only sets origins, not sizes.
    // relement.setBounds(x, yoffset, width, height);
    relement.setY(yoffset);
  }

  // Check if it fits horizontally
  final boolean checkFit(final RElement relement) {
    final int origXOffset = this.xoffset;
    final int desiredMaxWidth = this.desiredMaxWidth;
    final int pw = relement.getWidth();
    final boolean allowOverflow = this.allowOverflow;
    final boolean firstAllowOverflowWord = this.firstAllowOverflowWord;
    if (allowOverflow && firstAllowOverflowWord) {
      this.firstAllowOverflowWord = false;
    }
    final boolean overflows = (!allowOverflow || firstAllowOverflowWord) && (origXOffset != 0) && ((origXOffset + pw) > desiredMaxWidth);
    return !overflows;
  }

  private final void addElement(final RElement relement) throws OverflowException {
    if (!checkFit(relement)) {
      throw new OverflowException(Set.of((Renderable) relement));
    }

    // Note: Renderable for widget doesn't paint the widget, but
    // it's needed for height readjustment.
    final int origXOffset = this.xoffset;
    final int pw = relement.getWidth();
    final int ph = relement.getHeight();
    final @Nullable VerticalAlign valign = relement.getVAlign();
    boolean subtreeChanged = false;
    if (this.hasExplicitBlockLineHeight() || this.hasExplicitPendingInline) {
      this.applyStrutMetrics();
    }
    if (this.hasWords || this.hasExplicitPendingInline) {
      subtreeChanged |= this.applyPendingInlineMetrics();
    }
    subtreeChanged |= this.recordElementMetrics(relement);
    this.applyVerticalBounds(subtreeChanged);
    this.renderables.add(relement);
    relement.setParent(this);
    relement.setX(origXOffset);
    this.setElementY(relement, ph, valign);
    final int newX = origXOffset + pw;
    this.width = this.xoffset = newX;
  }

   /**
   * Positions line elements vertically.
   */
  /*
  final void positionVertically() {
    final ArrayList<Renderable> renderables = this.renderables;

    // System.out.println("pos vertically: " + this + " : " + renderables.size());
    // Find word maximum metrics.
    int maxDescent = 0;
    int maxAscentPlusLeading = 0;
    int maxWordHeight = 0;
    for (final Iterator<Renderable> i = renderables.iterator(); i.hasNext();) {
      final Renderable r = i.next();
      if (r instanceof RWord) {
        final RWord rword = (RWord) r;
        final int descent = rword.descent;
        if (descent > maxDescent) {
          maxDescent = descent;
        }
        final int ascentPlusLeading = rword.ascentPlusLeading;
        if (ascentPlusLeading > maxAscentPlusLeading) {
          maxAscentPlusLeading = ascentPlusLeading;
        }
        if (rword.height > maxWordHeight) {
          maxWordHeight = rword.height;
        }
      }
    }

    // Determine proper baseline
    final int lineHeight = this.height;
    int baseLine = lineHeight - maxDescent;
    for (final Iterator<Renderable> i = renderables.iterator(); i.hasNext();) {
      final Renderable r = i.next();
      if (r instanceof RElement) {
        final RElement relement = (RElement) r;
        // System.out.println("Placing: " + r + "\n  with: " + relement.getVAlign());
        @Nullable VerticalAlign vAlign = relement.getVAlign();
        if (vAlign != null) {
          switch (vAlign) {
          case BOTTOM:
            // This case was implemented by HRJ, but not tested
            relement.setY(lineHeight - relement.getHeight());
            break;
          case MIDDLE:
            int midWord = baseLine + maxDescent - maxWordHeight / 2;
            final int halfElementHeight = relement.getHeight() / 2;
            if (midWord + halfElementHeight > lineHeight) {
              // Change baseLine
              midWord = lineHeight - halfElementHeight;
              baseLine = midWord + maxWordHeight / 2 - maxDescent;
            } else if (midWord - halfElementHeight < 0) {
              midWord = halfElementHeight;
              baseLine = midWord + maxWordHeight / 2 - maxDescent;
            } else {
              relement.setY(midWord - halfElementHeight);
            }
            break;
          default:
            // TODO
            System.out.println("Not implemented yet");
          }
        } else {
          // NOP
        }
      }
    }
  }
  */

  private @Nullable ModelNode getBlockModelNode() {
    final RCollection parent = this.getParent();
    if (parent instanceof RBlockViewport) {
      final ModelNode vpNode = ((RBlockViewport) parent).getModelNode();
      if (vpNode != null) {
        return vpNode;
      }
    }
    return this.modelNode;
  }

  private RenderState getBlockRenderState() {
    final ModelNode blockNode = getBlockModelNode();
    return blockNode == null ? null : blockNode.getRenderState();
  }

  private boolean hasExplicitBlockLineHeight() {
    final RenderState rs = getBlockRenderState();
    return (rs != null) && !rs.getLineHeightInfo().isNormal();
  }

  boolean hasLineBoxContent() {
    return this.hasVerticalMetrics || (this.maxTopAlignHeight > 0) || (this.maxBottomAlignHeight > 0)
        || (this.maxMiddleAlignHeight > 0) || (this.lineBreak != null)
        || ((this.alignedSubtrees != null) && !this.alignedSubtrees.isEmpty());
  }

  private @Nullable ModelNode getInlineSubtreeRoot(final @Nullable ModelNode startElement) {
    final ModelNode blockNode = getBlockModelNode();
    ModelNode cur = startElement;
    while ((cur != null) && (cur != blockNode)) {
      final RenderState rs = cur.getRenderState();
      if ((rs == null) || (rs.getDisplay() != RenderState.DISPLAY_INLINE)) {
        break;
      }
      final @Nullable VerticalAlign va = rs.getVerticalAlign();
      if ((va == VerticalAlign.TOP) || (va == VerticalAlign.BOTTOM)) {
        return cur;
      }
      cur = cur.getParentModelNode();
    }
    return null;
  }

  private @Nullable ModelNode getInlineSubtreeRootForContent(final @Nullable ModelNode node) {
    final ModelNode start = ((node != null) && !(node instanceof HTMLElementImpl)) ? node.getParentModelNode() : node;
    return getInlineSubtreeRoot(start);
  }

  private @Nullable ModelNode getInlineSubtreeRootForElement(final @Nullable ModelNode elementNode) {
    return getInlineSubtreeRoot(elementNode == null ? null : elementNode.getParentModelNode());
  }

  private AlignedSubtree getOrCreateSubtree(final boolean pending, final ModelNode root) {
    Map<ModelNode, AlignedSubtree> map = pending ? this.pendingAlignedSubtrees : this.alignedSubtrees;
    if (map == null) {
      map = new IdentityHashMap<>(4);
      if (pending) {
        this.pendingAlignedSubtrees = map;
      } else {
        this.alignedSubtrees = map;
      }
    }
    AlignedSubtree st = map.get(root);
    if (st == null) {
      final RenderState rs = root.getRenderState();
      final VerticalAlign align = rs == null ? VerticalAlign.TOP : rs.getVerticalAlign();
      st = new AlignedSubtree(align);
      map.put(root, st);
    }
    return st;
  }

  private static int elemBaselineOrHeight(final RElement relement, final int elementHeight) {
    final Integer elemBaseline = relement.getBaselineOffset();
    return elemBaseline != null ? elemBaseline.intValue() : elementHeight;
  }

  private int getBaselineYForElement(final RElement relement) {
    final ModelNode root = this.getInlineSubtreeRootForElement(relement.getModelNode());
    if ((root != null) && (this.alignedSubtrees != null)) {
      final AlignedSubtree st = this.alignedSubtrees.get(root);
      if ((st != null) && st.hasMetrics) {
        return st.getBaselineY(this.height);
      }
    }
    return this.baseLineOffset;
  }

  private boolean recordWordMetrics(final RWord w) {
    final ModelNode root = this.getInlineSubtreeRootForContent(w.getModelNode());
    if (root != null) {
      return this.getOrCreateSubtree(false, root).include(-w.lineBoxAscent, w.lineBoxDescent);
    }
    this.includeBaselineBox(-w.lineBoxAscent, w.lineBoxDescent);
    return false;
  }

  private boolean recordElementMetrics(final RElement el) {
    final int ph = el.getHeight();
    final @Nullable VerticalAlign valign = el.getVAlign();
    if (valign == VerticalAlign.TOP) {
      if (ph > this.maxTopAlignHeight) {
        this.maxTopAlignHeight = ph;
      }
      return false;
    } else if (valign == VerticalAlign.BOTTOM) {
      if (ph > this.maxBottomAlignHeight) {
        this.maxBottomAlignHeight = ph;
      }
      return false;
    } else if (valign == VerticalAlign.MIDDLE) {
      if (ph > this.maxMiddleAlignHeight) {
        this.maxMiddleAlignHeight = ph;
      }
      return false;
    } else {
      final int baseline = elemBaselineOrHeight(el, ph);
      final ModelNode root = this.getInlineSubtreeRootForElement(el.getModelNode());
      if (root != null) {
        return this.getOrCreateSubtree(false, root).include(-baseline, ph - baseline);
      }
      this.includeBaselineBox(-baseline, ph - baseline);
      return false;
    }
  }

  private void setInlineTextY(final BoundableRenderable r, final int ascentPlusLeading, final int lineBoxAscent,
      final int lineBoxDescent) {
    final ModelNode root = this.getInlineSubtreeRootForContent(r.getModelNode());
    final int y;
    if (root != null) {
      final AlignedSubtree st = this.alignedSubtrees == null ? null : this.alignedSubtrees.get(root);
      if ((st != null) && st.hasMetrics) {
        y = st.getBaselineY(this.height) - ascentPlusLeading;
      } else {
        final RenderState rootRs = root.getRenderState();
        final @Nullable VerticalAlign align = rootRs == null ? null : rootRs.getVerticalAlign();
        y = (align == VerticalAlign.TOP)
            ? (lineBoxAscent - ascentPlusLeading)
            : (this.height - lineBoxDescent - ascentPlusLeading);
      }
    } else {
      y = this.baseLineOffset - ascentPlusLeading;
    }
    r.setY(y);
  }

  private void setWordY(final RWord rword) {
    setInlineTextY(rword, rword.ascentPlusLeading, rword.lineBoxAscent, rword.lineBoxDescent);
  }

  private void setBlankY(final RBlank rblank) {
    setInlineTextY(rblank, rblank.ascentPlusLeading, rblank.lineBoxAscent, rblank.lineBoxDescent);
  }

  private boolean applyPendingInlineMetrics() {
    if (this.hasPendingInlineBaseline) {
      this.includeBaselineBox(this.pendingInlineMinTop, this.pendingInlineMaxBottom);
    }
    boolean changed = false;
    if (this.pendingAlignedSubtrees != null) {
      for (final Map.Entry<ModelNode, AlignedSubtree> entry : this.pendingAlignedSubtrees.entrySet()) {
        final AlignedSubtree pst = entry.getValue();
        if (pst.hasMetrics) {
          changed |= this.getOrCreateSubtree(false, entry.getKey()).include(pst.minTop, pst.maxBottom);
        }
      }
    }
    return changed;
  }

  void recordInlineBoxMetrics(final ModelNode node, final RenderState rs) {
    final FontMetrics fm = rs.getFontMetrics();
    final int ascent = fm.getAscent() + fm.getLeading();
    final int descent = fm.getDescent();
    final int lh = rs.getLineHeight();
    final int lead = lh - (ascent + descent);
    final int topLead = lead / 2;
    final int botLead = lead - topLead;
    final int boxTop = -(ascent + topLead);
    final int boxBottom = descent + botLead;
    final boolean explicitLh = !rs.getLineHeightInfo().isNormal();
    if (explicitLh) {
      this.hasExplicitPendingInline = true;
    }
    final ModelNode root = this.getInlineSubtreeRootForContent(node);
    if (root != null) {
      this.getOrCreateSubtree(true, root).include(boxTop, boxBottom);
    } else if (!this.hasPendingInlineBaseline) {
      this.pendingInlineMinTop = boxTop;
      this.pendingInlineMaxBottom = boxBottom;
      this.hasPendingInlineBaseline = true;
    } else {
      if (boxTop < this.pendingInlineMinTop) {
        this.pendingInlineMinTop = boxTop;
      }
      if (boxBottom > this.pendingInlineMaxBottom) {
        this.pendingInlineMaxBottom = boxBottom;
      }
    }
    if (this.hasWords || (this.hasLineBoxContent() && explicitLh)) {
      this.applyStrutMetrics();
      final boolean changed = this.applyPendingInlineMetrics();
      this.applyVerticalBounds(changed);
    }
  }

  private void includeBaselineBox(final int top, final int bottom) {
    if (!this.hasVerticalMetrics) {
      this.minBoxTop = top;
      this.maxBoxBottom = bottom;
      this.hasVerticalMetrics = true;
    } else {
      if (top < this.minBoxTop) {
        this.minBoxTop = top;
      }
      if (bottom > this.maxBoxBottom) {
        this.maxBoxBottom = bottom;
      }
    }
  }

  private void applyStrutMetrics() {
    if (this.strutApplied) {
      return;
    }
    this.strutApplied = true;
    final RenderState rs = getBlockRenderState();
    if (rs != null) {
      final FontMetrics fm = rs.getFontMetrics();
      final int ascent = fm.getAscent() + fm.getLeading();
      final int descent = fm.getDescent();
      final int lh = rs.getLineHeight();
      final int lead = lh - (ascent + descent);
      final int topLead = lead / 2;
      final int botLead = lead - topLead;
      includeBaselineBox(-(ascent + topLead), descent + botLead);
    }
  }

  private void repositionRenderables() {
    for (final Renderable renderable : this.renderables) {
      if (renderable instanceof RWord) {
        this.setWordY((RWord) renderable);
      } else if (renderable instanceof RBlank) {
        this.setBlankY((RBlank) renderable);
      } else if (renderable instanceof RElement) {
        final RElement relement = (RElement) renderable;
        this.setElementY(relement, relement.getHeight(), relement.getVAlign());
      } else if (renderable instanceof RSpacing) {
        final RSpacing rspacing = (RSpacing) renderable;
        rspacing.setY((this.height - rspacing.height) / 2);
      }
    }
  }

  private void applyVerticalBounds(final boolean forceReposition) {
    boolean hasAny = this.hasVerticalMetrics;
    int effMinTop = hasAny ? this.minBoxTop : 0;
    int effMaxBottom = hasAny ? this.maxBoxBottom : 0;
    int effMaxTopAlign = this.maxTopAlignHeight;
    int effMaxBottomAlign = this.maxBottomAlignHeight;
    if (this.alignedSubtrees != null) {
      for (final AlignedSubtree st : this.alignedSubtrees.values()) {
        final int h = st.getHeight();
        if (st.align == VerticalAlign.TOP) {
          if (h > effMaxTopAlign) {
            effMaxTopAlign = h;
          }
        } else if (st.align == VerticalAlign.BOTTOM) {
          if (h > effMaxBottomAlign) {
            effMaxBottomAlign = h;
          }
        }
      }
    }

    if (effMaxTopAlign > 0) {
      if (!hasAny) {
        effMinTop = 0;
        effMaxBottom = effMaxTopAlign;
        hasAny = true;
      } else if ((effMinTop + effMaxTopAlign) > effMaxBottom) {
        effMaxBottom = effMinTop + effMaxTopAlign;
      }
    }
    if (effMaxBottomAlign > 0) {
      if (!hasAny) {
        effMinTop = 0;
        effMaxBottom = effMaxBottomAlign;
        hasAny = true;
      } else if ((effMaxBottom - effMaxBottomAlign) < effMinTop) {
        effMinTop = effMaxBottom - effMaxBottomAlign;
      }
    }
    if (this.maxMiddleAlignHeight > 0) {
      if (!hasAny) {
        effMinTop = 0;
        effMaxBottom = this.maxMiddleAlignHeight;
        hasAny = true;
      } else {
        final int currentHeight = effMaxBottom - effMinTop;
        if (this.maxMiddleAlignHeight > currentHeight) {
          final int extra = this.maxMiddleAlignHeight - currentHeight;
          final int extraTop = extra / 2;
          effMinTop -= extraTop;
          effMaxBottom += (extra - extraTop);
        }
      }
    }

    final int newHeight = hasAny ? Math.max(0, effMaxBottom - effMinTop) : 0;
    final int newBaseline = hasAny ? -effMinTop : 0;
    if (forceReposition || (newHeight != this.height) || (newBaseline != this.baseLineOffset)) {
      this.height = newHeight;
      this.baseLineOffset = newBaseline;
      repositionRenderables();
    }
  }

  private void recomputeVerticalLayout() {
    this.hasVerticalMetrics = false;
    this.strutApplied = false;
    this.hasWords = false;
    this.minBoxTop = 0;
    this.maxBoxBottom = 0;
    this.maxTopAlignHeight = 0;
    this.maxBottomAlignHeight = 0;
    this.maxMiddleAlignHeight = 0;
    if (this.alignedSubtrees != null) {
      this.alignedSubtrees.clear();
    }

    boolean hasWord = false;
    boolean hasElement = false;
    for (final Renderable r : this.renderables) {
      if (r instanceof RWord) {
        hasWord = true;
        this.recordWordMetrics((RWord) r);
      } else if (r instanceof RElement) {
        hasElement = true;
        this.recordElementMetrics((RElement) r);
      }
    }
    this.hasWords = hasWord;
    if (hasWord || (hasElement && (this.hasExplicitBlockLineHeight() || this.hasExplicitPendingInline))) {
      this.applyStrutMetrics();
      this.applyPendingInlineMetrics();
    }
    this.applyVerticalBounds(true);
  }

  void applyEmptyLineBreakHeight(final RenderState rs) {
    if (rs == null) {
      return;
    }
    final FontMetrics fm = rs.getFontMetrics();
    final int ascent = fm.getAscent() + fm.getLeading();
    final int descent = fm.getDescent();
    final int lh = rs.getLineHeight();
    final int lead = lh - (ascent + descent);
    final int topLead = lead / 2;
    this.height = lh;
    this.baseLineOffset = ascent + topLead;
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    final ArrayList<Renderable> rs = this.renderables;
    for (int i = rs.size() - 1; i >= 0; i--) {
      final Renderable r = rs.get(i);
      if (r instanceof BoundableRenderable) {
        final BoundableRenderable br = (BoundableRenderable) r;
        if ((!br.isDelegated()) && br.contains(x, y)) {
          final RenderableSpot spot = br.hitTest(x - br.getVisualX(), y - br.getVisualY());
          if (spot != null) {
            return spot;
          }
        }
      }
    }
    return null;
  }

  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    final Renderable[] rarray = this.renderables.toArray(Renderable.EMPTY_ARRAY);
    final BoundableRenderable br = MarkupUtilities.findRenderable(rarray, x, y, false);
    if (br != null) {
      final Rectangle rbounds = br.getVisualBounds();
      return br.getLowestRenderableSpot(x - rbounds.x, y - rbounds.y);
    } else {
      return new RenderableSpot(this, x, y);
    }
  }

  @Override
  public Color getBlockBackgroundColor() {
    return this.container.getPaintedBackgroundColor();
  }

  // public final void adjustHorizontalBounds(int newX, int newMaxWidth) throws
  // OverflowException {
  // this.x = newX;
  // this.desiredMaxWidth = newMaxWidth;
  // int topX = newX + newMaxWidth;
  // ArrayList renderables = this.renderables;
  // int size = renderables.size();
  // ArrayList overflown = null;
  // Rectangle lastInLine = null;
  // for(int i = 0; i < size; i++) {
  // Object r = renderables.get(i);
  // if(overflown == null) {
  // if(r instanceof BoundableRenderable) {
  // BoundableRenderable br = (BoundableRenderable) r;
  // Rectangle brb = br.getBounds();
  // int x2 = brb.x + brb.width;
  // if(x2 > topX) {
  // overflown = new ArrayList(1);
  // }
  // else {
  // lastInLine = brb;
  // }
  // }
  // }
  // /* must not be else here */
  // if(overflown != null) {
  // //TODO: This could break a word across markup boundary.
  // overflown.add(r);
  // renderables.remove(i--);
  // size--;
  // }
  // }
  // if(overflown != null) {
  // if(lastInLine != null) {
  // this.width = this.xoffset = lastInLine.x + lastInLine.width;
  // }
  // throw new OverflowException(overflown);
  // }
  // }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.RCollection#getRenderables()
   */
  public Iterator<@NonNull Renderable> getRenderables(final boolean topFirst) {
    // TODO: Returning Renderables in order always, assuming that they don't overlap.
    //       Need to check the assumption
    return this.renderables.iterator();
    /*
    if (topFirst) {
      return CollectionUtilities.reverseIterator(this.renderables);
    } else {
      return this.renderables.iterator();
    }*/
  }

  public boolean isContainedByNode() {
    return false;
  }

  private LineBreak lineBreak;

  public LineBreak getLineBreak() {
    return lineBreak;
  }

  public void setLineBreak(final LineBreak lineBreak) {
    this.lineBreak = lineBreak;
  }

  int getXOffset() {
    return this.xoffset;
  }

  public boolean isEmpty() {
    return this.xoffset == 0;
  }

  @Override
  public Rectangle getClipBounds() {
    // throw new NotImplementedYetException("This method is not expected to be called for RLine");
    return null;
  }

  @Override
  public String toString() {
    return "RLine belonging to: " + getParent();
  }

}
