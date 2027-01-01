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
import java.awt.Insets;

import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.svg.SvgSizing;
import org.lobobrowser.ua.UserAgentContext;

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

    final Double cssW = declaredWidth != -1 ? declaredWidth / safeDpr : null;
    final Double cssH = declaredHeight != -1 ? declaredHeight / safeDpr : null;
    final int lastAvailW = svgWidget.getLastAvailWidthDevicePx();
    final int lastAvailH = svgWidget.getLastAvailHeightDevicePx();
    final double availWCss = lastAvailW > 0 ? lastAvailW / safeDpr : 0.0;
    final double availHCss = lastAvailH > 0 ? lastAvailH / safeDpr : 0.0;

    final SvgSizing.ResolvedSize resolved = SvgSizing.resolveBoxCssPx(metrics, cssW, cssH, availWCss, availHCss);
    final int rawW = declaredWidth != -1 ? declaredWidth : HtmlValues.scaleToDevicePixels(resolved.widthCssPx());
    final int rawH = declaredHeight != -1 ? declaredHeight : HtmlValues.scaleToDevicePixels(resolved.heightCssPx());

    final Double ratio = metrics.aspectRatio();
    final boolean hasRatio = ratio != null && ratio > 0.0 && Double.isFinite(ratio);

    final int contentW;
    final int contentH;
    if (declaredWidth == -1 && declaredHeight == -1 && hasRatio && rawW > 0 && rawH > 0) {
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
  public String toString() {
    return "RSvgControl : " + this.modelNode;
  }
}
