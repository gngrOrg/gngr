/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The XAMJ Project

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
package org.lobobrowser.html.renderer;

import java.awt.Dimension;
import java.awt.Insets;

import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.ua.UserAgentContext;

public class RImgControl extends RUIControl {
  public RImgControl(final ModelNode me, final ImgControl widget, final RenderableContainer container, final FrameContext frameContext,
      final UserAgentContext ucontext) {
    super(me, widget, container, frameContext, ucontext);
  }

  @Override
  protected Insets getWidgetInsets() {
    return getInsets(false, false);
  }

  @Override
  protected Dimension resolveContentSize(final int declaredWidth, final int declaredHeight,
      final Integer minWidth, final Integer maxWidth,
      final Integer minHeight, final Integer maxHeight) {
    final Dimension prefSize = this.widget.getPreferredSize();
    if ((prefSize.width <= 0) || (prefSize.height <= 0)) {
      return super.resolveContentSize(declaredWidth, declaredHeight, minWidth, maxWidth, minHeight, maxHeight);
    }

    if ((declaredWidth != -1) && (declaredHeight != -1)) {
      this.setWidthConstrained(true);
      this.setHeightConstrained(true);
      return new Dimension(
          clampContentDimension(declaredWidth, minWidth, maxWidth),
          clampContentDimension(declaredHeight, minHeight, maxHeight));
    }

    if (declaredWidth != -1) {
      final int contentW = clampContentDimension(declaredWidth, minWidth, maxWidth);
      final int scaledH = (int) Math.round(((double) contentW * prefSize.height) / prefSize.width);
      final int contentH = clampContentDimension(scaledH, minHeight, maxHeight);
      this.setWidthConstrained(true);
      this.setHeightConstrained(contentH != scaledH);
      return new Dimension(contentW, contentH);
    }

    if (declaredHeight != -1) {
      final int contentH = clampContentDimension(declaredHeight, minHeight, maxHeight);
      final int scaledW = (int) Math.round(((double) contentH * prefSize.width) / prefSize.height);
      final int contentW = clampContentDimension(scaledW, minWidth, maxWidth);
      this.setWidthConstrained(contentW != scaledW);
      this.setHeightConstrained(true);
      return new Dimension(contentW, contentH);
    }

    final Dimension resolved = resolveIntrinsicAspectRatioSize(
        prefSize.width, prefSize.height, minWidth, maxWidth, minHeight, maxHeight);
    this.setWidthConstrained(resolved.width != prefSize.width);
    this.setHeightConstrained(resolved.height != prefSize.height);
    return resolved;
  }

  /**
   * Resolves content-box dimensions for a replaced element with intrinsic width/height and
   * aspect ratio when both {@code width} and {@code height} are {@code auto}, per CSS 2.1 §10.4.
   */
  static Dimension resolveIntrinsicAspectRatioSize(final int w, final int h,
      final Integer minW, final Integer rawMaxW,
      final Integer minH, final Integer rawMaxH) {
    final Integer maxW = (minW != null && rawMaxW != null && minW.intValue() > rawMaxW.intValue()) ? minW : rawMaxW;
    final Integer maxH = (minH != null && rawMaxH != null && minH.intValue() > rawMaxH.intValue()) ? minH : rawMaxH;

    final boolean tooWide = (maxW != null) && (w > maxW.intValue());
    final boolean tooNarrow = (minW != null) && (w < minW.intValue());
    final boolean tooTall = (maxH != null) && (h > maxH.intValue());
    final boolean tooShort = (minH != null) && (h < minH.intValue());

    if (tooWide && tooTall) {
      if ((long) maxW.intValue() * h <= (long) maxH.intValue() * w) {
        final int scaledH = (int) Math.round(((double) maxW.intValue() * h) / w);
        return new Dimension(maxW.intValue(), clampContentDimension(scaledH, minH, maxH));
      } else {
        final int scaledW = (int) Math.round(((double) maxH.intValue() * w) / h);
        return new Dimension(clampContentDimension(scaledW, minW, maxW), maxH.intValue());
      }
    }
    if (tooNarrow && tooShort) {
      if ((long) minW.intValue() * h <= (long) minH.intValue() * w) {
        final int scaledW = (int) Math.round(((double) minH.intValue() * w) / h);
        return new Dimension(clampContentDimension(scaledW, minW, maxW), minH.intValue());
      } else {
        final int scaledH = (int) Math.round(((double) minW.intValue() * h) / w);
        return new Dimension(minW.intValue(), clampContentDimension(scaledH, minH, maxH));
      }
    }
    if (tooNarrow && tooTall) {
      return new Dimension(minW.intValue(), maxH.intValue());
    }
    if (tooWide && tooShort) {
      return new Dimension(maxW.intValue(), minH.intValue());
    }
    if (tooWide) {
      final int scaledH = (int) Math.round(((double) maxW.intValue() * h) / w);
      return new Dimension(maxW.intValue(), clampContentDimension(scaledH, minH, maxH));
    }
    if (tooNarrow) {
      final int scaledH = (int) Math.round(((double) minW.intValue() * h) / w);
      return new Dimension(minW.intValue(), clampContentDimension(scaledH, minH, maxH));
    }
    if (tooTall) {
      final int scaledW = (int) Math.round(((double) maxH.intValue() * w) / h);
      return new Dimension(clampContentDimension(scaledW, minW, maxW), maxH.intValue());
    }
    if (tooShort) {
      final int scaledW = (int) Math.round(((double) minH.intValue() * w) / h);
      return new Dimension(clampContentDimension(scaledW, minW, maxW), minH.intValue());
    }
    return new Dimension(Math.max(0, w), Math.max(0, h));
  }

  private void updateWidthHeight() {
    final boolean widthConstrained = isWidthConstrained();
    final boolean heightConstrained = isHeightConstrained();
    if (!widthConstrained && heightConstrained) {
      final Dimension prefSize = widget.getPreferredSize();
      if (prefSize.height != 0) {
        final Insets insets = this.getInsets(false, false);
        this.width = ((prefSize.width * getInnerMostHeight()) / prefSize.height) + insets.left + insets.right;
      }
    } else if (!heightConstrained && widthConstrained) {
      final Dimension prefSize = widget.getPreferredSize();
      if (prefSize.width != 0) {
        final Insets insets = this.getInsets(false, false);
        this.height = ((prefSize.height * getInnerMostWidth()) / prefSize.width) + insets.top + insets.bottom;
      }
    }
  }

  @Override
  public void setInnerWidth(final Integer newWidth) {
    super.setInnerWidth(newWidth);
    updateWidthHeight();
  }

  @Override
  public void setInnerHeight(final Integer newHeight) {
    super.setInnerHeight(newHeight);
    updateWidthHeight();
  }

  @Override
  public boolean isReadyToPaint() {
    return super.isReadyToPaint() && widget.isReadyToPaint();
  }

  @Override
  public String toString() {
    return "RImgControl : " + modelNode;
  }
}
