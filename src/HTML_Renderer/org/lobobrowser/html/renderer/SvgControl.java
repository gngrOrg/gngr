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
import java.awt.Image;
import java.awt.Insets;
import java.awt.image.ImageObserver;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLSvgElementImpl;
import org.lobobrowser.html.domimpl.ImageEvent;
import org.lobobrowser.html.domimpl.ImageListener;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.svg.SvgRenderer;
import org.lobobrowser.svg.SvgSizing;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.render.SvgIdResolver;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import cz.vutbr.web.css.CSSProperty.VerticalAlign;

/**
 * Swing {@link UIControl} adapter that measures and paints an inline
 * {@code <svg>} element through {@link SvgRenderer}.
 */
final class SvgControl extends BaseControl {
  private static final long serialVersionUID = 1L;
  private static final int MAX_PRELOAD_DEPTH = 128;

  private final HtmlSvgHostContext hostContext;
  private final ConcurrentHashMap<String, ImageResponse> imageResponses = new ConcurrentHashMap<>();
  private final AtomicInteger pendingImageLoads = new AtomicInteger(0);
  private SvgSizing.@Nullable IntrinsicMetrics metrics;
  private int lastAvailWidthDevicePx;
  private int lastAvailHeightDevicePx;
  private Dimension preferredSize = ZERO_DIMENSION;

  SvgControl(final HTMLSvgElementImpl modelNode) {
    super(modelNode);
    this.setOpaque(false);
    this.hostContext = new HtmlSvgHostContext(modelNode, this::resolveImage);
  }

  @Override
  public void reset(final int availWidth, final int availHeight) {
    this.lastAvailWidthDevicePx = availWidth;
    this.lastAvailHeightDevicePx = availHeight;
    final SvgSizing.IntrinsicMetrics measured = SvgRenderer.measure(this.controlElement, this.hostContext);
    this.metrics = measured;
    final double dpr = HtmlValues.getDevicePixelsPerCssPixel();
    final double safeDpr = dpr > 0.0 ? dpr : 1.0;
    final double availWCss = availWidth > 0 ? availWidth / safeDpr : 0.0;
    final double availHCss = availHeight > 0 ? availHeight / safeDpr : 0.0;
    final boolean standaloneRoot = isStandaloneRoot();
    final boolean fillAvailW = standaloneRoot && measured.widthAttr() == null && availWidth > 0;
    final boolean fillAvailH = standaloneRoot && measured.heightAttr() == null && availHeight > 0;
    final Double effCssW = fillAvailW ? availWCss : null;
    final Double effCssH = fillAvailH ? availHCss : null;
    final SvgSizing.ResolvedSize resolved = SvgSizing.resolveBoxCssPx(measured, effCssW, effCssH, availWCss, availHCss);
    this.preferredSize = new Dimension(
        fillAvailW ? availWidth : HtmlValues.scaleToDevicePixels(resolved.widthCssPx()),
        fillAvailH ? availHeight : HtmlValues.scaleToDevicePixels(resolved.heightCssPx()));
    preloadSvgImages(this.controlElement, 0);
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

  boolean isStandaloneRoot() {
    return this.controlElement.getParentNode() instanceof Document;
  }

  int getLastAvailWidthDevicePx() {
    return this.lastAvailWidthDevicePx;
  }

  int getLastAvailHeightDevicePx() {
    return this.lastAvailHeightDevicePx;
  }

  HtmlSvgHostContext getHostContext() {
    return this.hostContext;
  }

  @Override
  public boolean isReadyToPaint() {
    return this.pendingImageLoads.get() == 0;
  }

  @Override
  public boolean imageUpdate(final Image img, final int infoflags, final int x, final int y, final int w, final int h) {
    if ((infoflags & (ImageObserver.ALLBITS | ImageObserver.FRAMEBITS)) != 0) {
      this.pendingImageLoads.incrementAndGet();
      SwingUtilities.invokeLater(() -> {
        try {
          triggerRepaint();
        } finally {
          this.pendingImageLoads.decrementAndGet();
        }
      });
    }
    return true;
  }

  private void preloadSvgImages(final Element element, final int depth) {
    if (depth > MAX_PRELOAD_DEPTH) {
      return;
    }
    if ("image".equals(SvgDom.localTagName(element))) {
      final String href = SvgIdResolver.getHref(element);
      if (href != null) {
        resolveImage(element, href);
      }
      return;
    }
    for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child instanceof Element childEl) {
        preloadSvgImages(childEl, depth + 1);
      }
    }
  }

  private @Nullable Image resolveImage(final Element imageElement, final String href) {
    if (href == null || href.isBlank()) {
      return null;
    }
    final Document ownerDoc = this.controlElement.getOwnerDocument();
    if (!(ownerDoc instanceof HTMLDocumentImpl doc)) {
      return null;
    }
    final HtmlRendererContext rcontext = doc.getHtmlRendererContext();
    if (rcontext != null && !rcontext.isImageLoadingEnabled()) {
      return null;
    }
    UserAgentContext uac = rcontext != null ? rcontext.getUserAgentContext() : null;
    if (uac == null) {
      uac = doc.getUserAgentContext();
    }
    if (uac == null) {
      return null;
    }

    final URL url;
    try {
      url = doc.getFullURL(href);
    } catch (final MalformedURLException e) {
      return null;
    }

    final String urlKey = url.toExternalForm();
    final ImageResponse existing = this.imageResponses.get(urlKey);
    if (existing != null) {
      return existing.isDecoded() ? existing.img : null;
    }

    if (!uac.isRequestPermitted(new UserAgentContext.Request(url, UserAgentContext.RequestKind.Image))) {
      this.imageResponses.putIfAbsent(urlKey, new ImageResponse(ImageResponse.State.error, null));
      return null;
    }

    final ImageResponse loading = new ImageResponse();
    final ImageResponse raced = this.imageResponses.putIfAbsent(urlKey, loading);
    if (raced != null) {
      return raced.isDecoded() ? raced.img : null;
    }

    this.pendingImageLoads.incrementAndGet();
    final AtomicBoolean completed = new AtomicBoolean(false);
    doc.loadImage(url, uac, new ImageListener() {
      private void finish(final ImageResponse response) {
        if (!completed.compareAndSet(false, true)) {
          return;
        }
        SvgControl.this.imageResponses.put(urlKey, response);
        if (SwingUtilities.isEventDispatchThread()) {
          try {
            applyImageLoadedOnEdt(response);
          } finally {
            SvgControl.this.pendingImageLoads.decrementAndGet();
          }
        } else {
          SwingUtilities.invokeLater(() -> {
            try {
              applyImageLoadedOnEdt(response);
            } finally {
              SvgControl.this.pendingImageLoads.decrementAndGet();
            }
          });
        }
      }

      @Override
      public void imageLoaded(final ImageEvent event) {
        finish(event.imageResponse);
      }

      @Override
      public void imageAborted() {
        finish(new ImageResponse(ImageResponse.State.error, null));
      }
    });

    final ImageResponse after = this.imageResponses.get(urlKey);
    return (after != null && after.isDecoded()) ? after.img : null;
  }

  private void applyImageLoadedOnEdt(final ImageResponse response) {
    if (response.isDecoded() && response.img != null) {
      response.img.getWidth(this);
      response.img.getHeight(this);
    }
    triggerRepaint();
  }

  private void triggerRepaint() {
    if (this.ruicontrol != null) {
      this.ruicontrol.repaint();
    } else {
      this.repaint();
    }
  }
}
