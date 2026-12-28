/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2014 Uproot Labs India Pvt Ltd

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
import java.awt.Graphics;
import java.awt.Rectangle;
import java.util.Iterator;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.CollectionUtilities;

import cz.vutbr.web.css.CSSProperty.VerticalAlign;

public class RInlineBlock extends BaseElementRenderable {
  private final @NonNull BaseBlockyRenderable child;

  public RInlineBlock(final RenderableContainer container, final HTMLElementImpl modelNode, final UserAgentContext uacontext,
      final HtmlRendererContext rendererContext, final FrameContext frameContext) {
    super(container, modelNode, uacontext);
    final int display = modelNode.getRenderState().getDisplay();
    final BaseBlockyRenderable child;
    if (display == RenderState.DISPLAY_INLINE_TABLE) {
      child = new RTable(modelNode, userAgentContext, rendererContext, frameContext, this);
    } else if (display == RenderState.DISPLAY_INLINE_FLEX) {
      child = new RFlex(modelNode, 0, userAgentContext, rendererContext, frameContext, this);
    } else {
      child = new RBlock(modelNode, 0, userAgentContext, rendererContext, frameContext, this);
    }
    child.setOriginalParent(this);
    child.setParent(this);
    this.child = child;
  }

  private void assignDimension() {
    this.width = child.getWidth();
    this.height = child.getHeight();
  }

  public Iterator<@NonNull ? extends Renderable> getRenderables(final boolean topFirst) {
    return CollectionUtilities.singletonIterator((@NonNull Renderable) this.child);
  }

  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    return this.child.getLowestRenderableSpot(x, y);
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    final RenderableSpot spot = this.child.hitTest(x - this.child.getVisualX(), y - this.child.getVisualY());
    return spot != null ? spot : new RenderableSpot(this, x, y);
  }

  @Override
  public void paintShifted(final Graphics g) {
    this.child.paint(g);
  }

  @Override
  public void repaint(final ModelNode modelNode) {
    // TODO: Who calls this?
    this.child.repaint(modelNode);
  }

  @Override
  public Color getPaintedBackgroundColor() {
    return this.backgroundColor;
  }

  @Override
  protected void doLayout(final int availWidth, final int availHeight, final boolean sizeOnly) {
    this.clearDelayedPairs();
    this.relativeOffsetX = 0;
    this.relativeOffsetY = 0;
    this.child.layout(availWidth, availHeight, false, false, null, sizeOnly);
    // this.child.doLayout(availWidth, availHeight, sizeOnly);
    if (!sizeOnly) {
      sendDelayedPairsToParent();
    }
    assignDimension();
    markLayoutValid();
  }

  @Override
  public Component addComponent(final Component component) {
    this.getEffectiveParentContainer().addComponent(component);
    return super.addComponent(component);
  }

  @Override
  public String toString() {
    return "RInlineBlock [" + this.child + "]";
  }

  @Override
  protected void applyLook() {
    this.child.applyLook();
  }

  @Override
  protected void invalidateLayoutLocal() {
    super.invalidateLayoutLocal();
    this.child.invalidateLayoutLocal();
  }

  @Override
  public void markLayoutValid() {
    super.markLayoutValid();
    this.child.markLayoutValid();
  }

  @Override
  public int getZIndex() {
    return this.child.getZIndex();
  }

  @Override
  public boolean hasExplicitZIndex() {
    return this.child.hasExplicitZIndex();
  }

  @Override
  public boolean createsStackingContext() {
    return false;
  }

  @Override
  Integer getFlexFirstBaselineOffset() {
    return this.child.getFlexFirstBaselineOffset();
  }

  @Override
  public VerticalAlign getVAlign() {
    final RenderState rs = this.modelNode.getRenderState();
    final VerticalAlign va = rs == null ? null : rs.getVerticalAlign();
    return va == null ? VerticalAlign.BASELINE : va;
  }

  @Override
  public @Nullable Integer getBaselineOffset() {
    if (this.child instanceof RBlock) {
      return ((RBlock) this.child).getInlineBlockBaseline();
    }
    return null;
  }

  @Override
  public boolean hasHScrollBar() {
    return this.child.hasHScrollBar();
  }

  @Override
  public boolean hasVScrollBar() {
    return this.child.hasVScrollBar();
  }

  @Override
  boolean hasDefiniteContentWidth() {
    return this.child.hasDefiniteContentWidth();
  }

  @Override
  boolean hasDefiniteContentHeight() {
    return this.child.hasDefiniteContentHeight();
  }

  @Override
  boolean isActiveDefiniteHeightTracked() {
    return this.child.isActiveDefiniteHeightTracked();
  }

  @Override
  public Rectangle getPaintBounds() {
    final Rectangle vb = this.getVisualBounds();
    final Rectangle cpb = this.child.getPaintBounds();
    final int vx = this.getVisualX();
    final int vy = this.getVisualY();
    final int minX = Math.min(vb.x, vx + cpb.x);
    final int minY = Math.min(vb.y, vy + cpb.y);
    final int maxX = Math.max(vb.x + vb.width, vx + cpb.x + cpb.width);
    final int maxY = Math.max(vb.y + vb.height, vy + cpb.y + cpb.height);
    return new Rectangle(minX, minY, Math.max(0, maxX - minX), Math.max(0, maxY - minY));
  }

  @Override
  public boolean isReadyToPaint() {
    return child.isReadyToPaint();
  }
}
