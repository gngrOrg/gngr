/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;

import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.svg.SvgRenderer;
import org.lobobrowser.svg.SvgSizing;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Element;

/**
 * Replaced-element renderable for inline {@code <svg>} elements with CSS
 * override, intrinsic attribute, aspect-ratio, and {@code 300x150} fallback
 * sizing.
 */
final class RSvgControl extends RUIControl {

  RSvgControl(
      final ModelNode me,
      final SvgControl widget,
      final RenderableContainer container,
      final FrameContext frameContext,
      final UserAgentContext ucontext) {
    super(me, widget, container, frameContext, ucontext);
  }

  @Override
  protected Insets getWidgetInsets() {
    return this.getInsets(false, false);
  }

  @Override
  protected Dimension resolveContentSize(
      final int declaredWidth,
      final int declaredHeight,
      final Integer minWidth,
      final Integer maxWidth,
      final Integer minHeight,
      final Integer maxHeight) {
    final SvgControl svgWidget = (SvgControl) this.widget;
    final SvgSizing.IntrinsicMetrics metrics = svgWidget.getMetrics();
    final double dpr = HtmlValues.getDevicePixelsPerCssPixel();
    final double safeDpr = dpr > 0.0 ? dpr : 1.0;

    final int lastAvailW = svgWidget.getLastAvailWidthDevicePx();
    final int lastAvailH = svgWidget.getLastAvailHeightDevicePx();
    final double availWCss = lastAvailW > 0 ? lastAvailW / safeDpr : 0.0;
    final double availHCss = lastAvailH > 0 ? lastAvailH / safeDpr : 0.0;

    final boolean standaloneRoot = svgWidget.isStandaloneRoot();
    final boolean fillAvailW = standaloneRoot && declaredWidth == -1 && metrics.widthAttr() == null && lastAvailW > 0;
    final boolean fillAvailH = standaloneRoot && declaredHeight == -1 && metrics.heightAttr() == null && lastAvailH > 0;

    final Double effCssW = declaredWidth != -1
        ? Double.valueOf(declaredWidth / safeDpr)
        : (fillAvailW ? Double.valueOf(availWCss) : null);
    final Double effCssH = declaredHeight != -1
        ? Double.valueOf(declaredHeight / safeDpr)
        : (fillAvailH ? Double.valueOf(availHCss) : null);

    final SvgSizing.ResolvedSize resolved = SvgSizing.resolveBoxCssPx(metrics, effCssW, effCssH, availWCss, availHCss);
    final int rawW = declaredWidth != -1 ? declaredWidth
        : (fillAvailW ? lastAvailW : HtmlValues.scaleToDevicePixels(resolved.widthCssPx()));
    final int rawH = declaredHeight != -1 ? declaredHeight
        : (fillAvailH ? lastAvailH : HtmlValues.scaleToDevicePixels(resolved.heightCssPx()));

    final Double ratio = metrics.aspectRatio();
    final boolean hasRatio = ratio != null && ratio > 0.0 && Double.isFinite(ratio);

    final int contentW;
    final int contentH;
    if (fillAvailW || fillAvailH) {
      contentW = clampContentDimension(rawW, minWidth, maxWidth);
      contentH = clampContentDimension(rawH, minHeight, maxHeight);
    } else if (declaredWidth == -1 && declaredHeight == -1 && hasRatio && rawW > 0 && rawH > 0) {
      final Dimension clamped = RImgControl.resolveIntrinsicAspectRatioSize(
          rawW, rawH, minWidth, maxWidth, minHeight, maxHeight);
      contentW = clamped.width;
      contentH = clamped.height;
    } else if (declaredWidth != -1 && declaredHeight == -1 && hasRatio
        && metrics.heightCssPx() == null && metrics.heightAttr() == null) {
      contentW = clampContentDimension(declaredWidth, minWidth, maxWidth);
      final int scaledH = (int) Math.round(contentW / ratio);
      contentH = clampContentDimension(scaledH, minHeight, maxHeight);
    } else if (declaredHeight != -1 && declaredWidth == -1 && hasRatio
        && metrics.widthCssPx() == null && metrics.widthAttr() == null) {
      contentH = clampContentDimension(declaredHeight, minHeight, maxHeight);
      final int scaledW = (int) Math.round(contentH * ratio);
      contentW = clampContentDimension(scaledW, minWidth, maxWidth);
    } else {
      contentW = clampContentDimension(rawW, minWidth, maxWidth);
      contentH = clampContentDimension(rawH, minHeight, maxHeight);
    }

    this.setWidthConstrained(declaredWidth != -1 || contentW != rawW);
    this.setHeightConstrained(declaredHeight != -1 || contentH != rawH);
    return new Dimension(contentW, contentH);
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    final Insets insets = this.getWidgetInsets();
    final int contentW = this.width - insets.left - insets.right;
    final int contentH = this.height - insets.top - insets.bottom;
    if (contentW > 0 && contentH > 0 && this.modelNode instanceof Element svgEl) {
      final Element hit = SvgRenderer.hitTest(
          svgEl, contentW, contentH, x - insets.left, y - insets.top,
          ((SvgControl) this.widget).getHostContext());
      if (hit != null && hit != svgEl && hit instanceof ModelNode hitModel) {
        return new RenderableSpot(new SvgHitRenderable(this, hitModel), x, y);
      }
    }
    return super.hitTest(x, y);
  }

  @Override
  public String toString() {
    return "RSvgControl : " + this.modelNode;
  }

  /**
   * Lightweight {@link BoundableRenderable} adapter exposing the hit SVG DOM
   * element to {@code HtmlBlockPanel}'s existing mouse/event pipeline.
   */
  private static final class SvgHitRenderable implements BoundableRenderable {
    private final RSvgControl owner;
    private final ModelNode hitModelNode;

    SvgHitRenderable(final RSvgControl owner, final ModelNode hitModelNode) {
      this.owner = owner;
      this.hitModelNode = hitModelNode;
    }

    @Override
    public ModelNode getModelNode() {
      return this.hitModelNode;
    }

    @Override
    public Rectangle getBounds() {
      return this.owner.getBounds();
    }

    @Override
    public Rectangle getVisualBounds() {
      return this.owner.getVisualBounds();
    }

    @Override
    public Rectangle getPaintBounds() {
      return this.owner.getPaintBounds();
    }

    @Override
    public boolean contains(final int x, final int y) {
      return this.owner.contains(x, y);
    }

    @Override
    public Dimension getSize() {
      return this.owner.getSize();
    }

    @Override
    public Point getOrigin() {
      return this.owner.getOrigin();
    }

    @Override
    public Point getOriginRelativeTo(final RCollection ancestor) {
      return this.owner.getOriginRelativeTo(ancestor);
    }

    @Override
    public Point getOriginRelativeToAbs(final RCollection ancestor) {
      return this.owner.getOriginRelativeToAbs(ancestor);
    }

    @Override
    public Point getOriginRelativeToNoScroll(final RCollection ancestor) {
      return this.owner.getOriginRelativeToNoScroll(ancestor);
    }

    @Override
    public RCollection getParent() {
      return this.owner.getParent();
    }

    @Override
    public void setOriginalParent(final RCollection origParent) {
      this.owner.setOriginalParent(origParent);
    }

    @Override
    public RCollection getOriginalParent() {
      return this.owner.getOriginalParent();
    }

    @Override
    public RCollection getOriginalOrCurrentParent() {
      return this.owner.getOriginalOrCurrentParent();
    }

    @Override
    public void setBounds(final int x, final int y, final int width, final int height) {
      this.owner.setBounds(x, y, width, height);
    }

    @Override
    public void setOrigin(final int x, final int y) {
      this.owner.setOrigin(x, y);
    }

    @Override
    public void setX(final int x) {
      this.owner.setX(x);
    }

    @Override
    public void setY(final int y) {
      this.owner.setY(y);
    }

    @Override
    public int getX() {
      return this.owner.getX();
    }

    @Override
    public int getY() {
      return this.owner.getY();
    }

    @Override
    public int getVisualX() {
      return this.owner.getVisualX();
    }

    @Override
    public int getVisualY() {
      return this.owner.getVisualY();
    }

    @Override
    public int getHeight() {
      return this.owner.getHeight();
    }

    @Override
    public int getWidth() {
      return this.owner.getWidth();
    }

    @Override
    public int getVisualHeight() {
      return this.owner.getVisualHeight();
    }

    @Override
    public int getVisualWidth() {
      return this.owner.getVisualWidth();
    }

    @Override
    public void setHeight(final int height) {
      this.owner.setHeight(height);
    }

    @Override
    public void setWidth(final int width) {
      this.owner.setWidth(width);
    }

    @Override
    public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
      return new RenderableSpot(this, x, y);
    }

    @Override
    public void repaint() {
      this.owner.repaint();
    }

    @Override
    public RenderableSpot hitTest(final int x, final int y) {
      return new RenderableSpot(this, x, y);
    }

    @Override
    public boolean isContainedByNode() {
      return this.owner.isContainedByNode();
    }

    @Override
    public boolean paintSelection(final Graphics g, final boolean inSelection,
        final RenderableSpot startPoint, final RenderableSpot endPoint) {
      return this.owner.paintSelection(g, inSelection, startPoint, endPoint);
    }

    @Override
    public void paintTranslated(final Graphics g) {
      this.owner.paintTranslated(g);
    }

    @Override
    public boolean extractSelectionText(final StringBuffer buffer, final boolean inSelection,
        final RenderableSpot startPoint, final RenderableSpot endPoint) {
      return this.owner.extractSelectionText(buffer, inSelection, startPoint, endPoint);
    }

    @Override
    public void repaint(final int x, final int y, final int width, final int height) {
      this.owner.repaint(x, y, width, height);
    }

    @Override
    public void relayout() {
      this.owner.relayout();
    }

    @Override
    public void setParent(final RCollection parent) {
      this.owner.setParent(parent);
    }

    @Override
    public Point getGUIPoint(final int clientX, final int clientY) {
      return this.owner.getGUIPoint(clientX, clientY);
    }

    @Override
    public int getOrdinal() {
      return this.owner.getOrdinal();
    }

    @Override
    public void setOrdinal(final int ordinal) {
      this.owner.setOrdinal(ordinal);
    }

    @Override
    public int getZIndex() {
      return this.owner.getZIndex();
    }

    @Override
    public void invalidateLayoutUpTree() {
      this.owner.invalidateLayoutUpTree();
    }

    @Override
    public void setDelegator(final BoundableRenderable pDelegator) {
      this.owner.setDelegator(pDelegator);
    }

    @Override
    public boolean isDelegated() {
      return this.owner.isDelegated();
    }

    @Override
    public void paint(final Graphics g) {
      this.owner.paint(g);
    }
  }
}
