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
import java.awt.Graphics2D;
import java.awt.Insets;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLSvgElementImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.svg.SvgRenderer;
import org.lobobrowser.svg.SvgSizing;

import cz.vutbr.web.css.CSSProperty.VerticalAlign;

/**
 * Swing {@link UIControl} adapter that measures and paints an inline
 * {@code <svg>} element through {@link SvgRenderer}.
 */
final class SvgControl extends BaseControl {
  private static final long serialVersionUID = 1L;

  private final HtmlSvgHostContext hostContext;
  private SvgSizing.@Nullable IntrinsicMetrics metrics;
  private int lastAvailWidthDevicePx;
  private int lastAvailHeightDevicePx;
  private Dimension preferredSize = ZERO_DIMENSION;

  SvgControl(final HTMLSvgElementImpl modelNode) {
    super(modelNode);
    this.setOpaque(false);
    this.hostContext = new HtmlSvgHostContext(modelNode);
  }

  @Override
  public void reset(final int availWidth, final int availHeight) {
    this.lastAvailWidthDevicePx = availWidth;
    this.lastAvailHeightDevicePx = availHeight;
    final SvgSizing.IntrinsicMetrics measured = SvgRenderer.measure(this.controlElement, this.hostContext);
    this.metrics = measured;
    final double dpr = HtmlValues.getDevicePixelsPerCssPixel();
    final double availWCss = (dpr > 0.0 && availWidth > 0) ? availWidth / dpr : 0.0;
    final double availHCss = (dpr > 0.0 && availHeight > 0) ? availHeight / dpr : 0.0;
    final SvgSizing.ResolvedSize resolved = SvgSizing.resolveBoxCssPx(measured, null, null, availWCss, availHCss);
    this.preferredSize = new Dimension(
        HtmlValues.scaleToDevicePixels(resolved.widthCssPx()),
        HtmlValues.scaleToDevicePixels(resolved.heightCssPx()));
  }

  @Override
  public Dimension getPreferredSize() {
    return this.preferredSize == null ? ZERO_DIMENSION : this.preferredSize;
  }

  @Override
  public VerticalAlign getVAlign() {
    final HTMLElementImpl element = this.controlElement;
    final @Nullable VerticalAlign verticalAlign = element.getRenderState().getVerticalAlign();
    return verticalAlign == null ? VerticalAlign.BASELINE : verticalAlign;
  }

  @Override
  public void paint(final Graphics g) {
    paintSvg(g);
  }

  @Override
  public void paintComponent(final Graphics g) {
    paintSvg(g);
  }

  private void paintSvg(final Graphics g) {
    if (!(g instanceof Graphics2D g2)) {
      return;
    }
    int contentW = this.getWidth();
    int contentH = this.getHeight();
    if ((contentW <= 0 || contentH <= 0) && this.ruicontrol != null) {
      final Insets insets = this.ruicontrol.getWidgetInsets();
      contentW = this.ruicontrol.getWidth() - insets.left - insets.right;
      contentH = this.ruicontrol.getHeight() - insets.top - insets.bottom;
    }
    if (contentW <= 0 || contentH <= 0) {
      return;
    }
    SvgRenderer.paint(this.controlElement, g2, contentW, contentH, this.hostContext);
  }

  SvgSizing.IntrinsicMetrics getMetrics() {
    SvgSizing.IntrinsicMetrics current = this.metrics;
    if (current == null) {
      current = SvgRenderer.measure(this.controlElement, this.hostContext);
      this.metrics = current;
    }
    return current;
  }

  int getLastAvailWidthDevicePx() {
    return this.lastAvailWidthDevicePx;
  }

  int getLastAvailHeightDevicePx() {
    return this.lastAvailHeightDevicePx;
  }
}
