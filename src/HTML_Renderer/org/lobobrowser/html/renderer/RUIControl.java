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
 * Created on Apr 17, 2005
 */
package org.lobobrowser.html.renderer;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.ua.UserAgentContext;

import cz.vutbr.web.css.CSSProperty.VerticalAlign;

/**
 * @author J. H. S.
 */
class RUIControl extends BaseElementRenderable {
  private static final int MAX_CACHE_SIZE = 10;
  public final UIControl widget;
  private final FrameContext frameContext;

  public RUIControl(final ModelNode me, final UIControl widget, final RenderableContainer container, final FrameContext frameContext,
      final UserAgentContext ucontext) {
    super(container, me, ucontext);
    this.widget = widget;
    this.frameContext = frameContext;
    widget.setRUIControl(this);
  }

  @Override
  public void focus() {
    super.focus();
    final java.awt.Component c = this.widget.getComponent();
    c.requestFocus();
  }

  @Override
  public final void invalidateLayoutLocal() {
    // Invalidate widget (some redundancy)
    super.invalidateLayoutLocal();
    this.widget.invalidate();
    // Invalidate cached values
    this.cachedLayout.clear();
    this.lastLayoutKey = null;
    this.lastLayoutValue = null;
  }

  public VerticalAlign getVAlign() {
    return this.widget.getVAlign();
  }

  public boolean hasBackground() {
    return (this.backgroundColor != null) || (this.backgroundImage != null) || (this.lastBackgroundImageUri != null);
  }

  public boolean hasCssBorder() {
    if (this.modelNode instanceof HTMLElementImpl) {
      final JStyleProperties props = ((HTMLElementImpl) this.modelNode).getCurrentStyle();
      return (props.getBorderTopStyle() != null)
          || (props.getBorderRightStyle() != null)
          || (props.getBorderBottomStyle() != null)
          || (props.getBorderLeftStyle() != null)
          || (props.getBorderTopWidth() != null)
          || (props.getBorderRightWidth() != null)
          || (props.getBorderBottomWidth() != null)
          || (props.getBorderLeftWidth() != null);
    }
    return false;
  }

  protected Insets getWidgetInsets() {
    return this.getInsetsMarginBorder(false, false);
  }

  @Override
  public final void paintShifted(final Graphics g) {
    final RenderState rs = this.modelNode.getRenderState();
    if ((rs != null) && (rs.getVisibility() != RenderState.VISIBILITY_VISIBLE)) {
      // Just don't paint it.
      return;
    }
    // Prepaint borders, background images, etc.
    this.prePaint(g);
    // We need to paint the GUI component.
    // For various reasons, we need to do that
    // instead of letting AWT do it.
    final Insets insets = this.getWidgetInsets();
    g.translate(insets.left, insets.top);
    try {
      this.widget.paint(g);
    } finally {
      g.translate(-insets.left, -insets.top);
    }
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    return new RenderableSpot(this, x, y);
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * org.xamjwg.html.renderer.BoundableRenderable#invalidateState(org.xamjwg
   * .html.renderer.RenderableContext)
   */
  public void invalidateRenderStyle() {
    // NOP - No RenderStyle below this node.
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * org.xamjwg.html.domimpl.ContainingBlockContext#repaint(org.xamjwg.html.
   * renderer.RenderableContext)
   */
  public void repaint(final ModelNode modelNode) {
    final Object widget = this.widget;
    if (widget instanceof UINode) {
      ((UINode) widget).repaint(modelNode);
    } else {
      this.repaint();
    }
  }

  @Override
  public void updateWidgetBounds(final int guiX, final int guiY) {
    // Overrides
    super.updateWidgetBounds(guiX, guiY);
    final Insets insets = this.getWidgetInsets();
    this.widget.setBounds(guiX + insets.left, guiY + insets.top, this.width - insets.left - insets.right, this.height - insets.top
        - insets.bottom);
  }

  @Override
  public Color getBlockBackgroundColor() {
    return this.widget.getBackgroundColor();
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * org.xamjwg.html.renderer.BoundableRenderable#paintSelection(java.awt.Graphics
   * , boolean, org.xamjwg.html.renderer.RenderablePoint,
   * org.xamjwg.html.renderer.RenderablePoint)
   */
  @Override
  public boolean paintSelection(final Graphics g, boolean inSelection, final RenderableSpot startPoint, final RenderableSpot endPoint) {
    inSelection = super.paintSelection(g, inSelection, startPoint, endPoint);
    if (inSelection) {
      final Color over = new Color(0, 0, 255, 50);
      final Color oldColor = g.getColor();
      try {
        g.setColor(over);
        g.fillRect(0, 0, this.width, this.height);
      } finally {
        g.setColor(oldColor);
      }
    }
    return inSelection;
  }

  @Override
  public boolean extractSelectionText(final StringBuffer buffer, final boolean inSelection, final RenderableSpot startPoint,
      final RenderableSpot endPoint) {
    // No text here
    return inSelection;
  }

  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    // Nothing draggable - return self
    return new RenderableSpot(this, x, y);
  }

  private int declaredWidth = -1;
  private int declaredHeight = -1;
  private LayoutKey lastLayoutKey = null;
  private LayoutValue lastLayoutValue = null;
  private final Map<LayoutKey, LayoutValue> cachedLayout = new HashMap<>(5);

  @Override
  public void doLayout(final int availWidth, final int availHeight, final boolean sizeOnly) {
    final Integer forcedW = this.getForcedContentWidth();
    final Integer forcedH = this.getForcedContentHeight();
    final boolean ignoreW = this.isIgnoreDeclaredWidth();
    final boolean ignoreH = this.isIgnoreDeclaredHeight();
    final boolean hasOverrides = this.hasLayoutOverrides();

    final Map<LayoutKey, LayoutValue> cachedLayout = this.cachedLayout;
    final RenderState rs = this.modelNode.getRenderState();
    final int whitespace = rs == null ? RenderState.WS_NORMAL : rs.getWhiteSpace();
    final Font font = rs == null ? null : rs.getFont();
    final boolean parentWidthDeclared = this.isParentWidthDeclared();
    final boolean parentHeightDeclared = this.isParentHeightDeclared();
    final LayoutKey layoutKey = new LayoutKey(availWidth, availHeight, whitespace, font,
        parentWidthDeclared, parentHeightDeclared);
    LayoutValue layoutValue;
    if (hasOverrides) {
      layoutValue = null;
    } else if (sizeOnly) {
      layoutValue = cachedLayout.get(layoutKey);
    } else {
      if (java.util.Objects.equals(this.lastLayoutKey, layoutKey)) {
        layoutValue = this.lastLayoutValue;
      } else {
        layoutValue = null;
      }
    }
    if (layoutValue == null) {
      this.applyStyle(availWidth, availHeight);

      final UIControl widget = this.widget;
      widget.reset(availWidth, availHeight);

      final RenderState renderState = this.modelNode.getRenderState();
      final int percentBaseWidth = Math.max(0, availWidth);
      final int percentBaseHeight = Math.max(0, availHeight);

      final int declaredWidth;
      final Integer minWidth;
      final Integer maxWidth;
      if (forcedW != null) {
        declaredWidth = Math.max(0, forcedW.intValue());
        minWidth = null;
        maxWidth = null;
      } else if (ignoreW) {
        declaredWidth = -1;
        minWidth = null;
        maxWidth = null;
      } else {
        final Integer dw = this.getDeclaredWidth(renderState, percentBaseWidth);
        declaredWidth = dw == null ? -1 : adjustWidthForBoxSizing(renderState, dw.intValue());
        final Integer rawMaxW = getDeclaredMaxWidth(renderState, percentBaseWidth);
        maxWidth = rawMaxW == null ? null : Integer.valueOf(adjustWidthForBoxSizing(renderState, rawMaxW.intValue()));
        final Integer rawMinW = getDeclaredMinWidth(renderState, percentBaseWidth);
        minWidth = rawMinW == null ? null : Integer.valueOf(adjustWidthForBoxSizing(renderState, rawMinW.intValue()));
      }

      final int declaredHeight;
      final Integer minHeight;
      final Integer maxHeight;
      if (forcedH != null) {
        declaredHeight = Math.max(0, forcedH.intValue());
        minHeight = null;
        maxHeight = null;
      } else if (ignoreH) {
        declaredHeight = -1;
        minHeight = null;
        maxHeight = null;
      } else {
        final Integer dh = this.getDeclaredHeight(renderState, percentBaseHeight);
        declaredHeight = dh == null ? -1 : adjustHeightForBoxSizing(renderState, dh.intValue());
        final Integer rawMaxH = getDeclaredMaxHeight(renderState, percentBaseHeight);
        maxHeight = rawMaxH == null ? null : Integer.valueOf(adjustHeightForBoxSizing(renderState, rawMaxH.intValue()));
        final Integer rawMinH = getDeclaredMinHeight(renderState, percentBaseHeight);
        minHeight = rawMinH == null ? null : Integer.valueOf(adjustHeightForBoxSizing(renderState, rawMinH.intValue()));
      }

      this.declaredWidth = declaredWidth;
      this.declaredHeight = declaredHeight;

      final Dimension contentSize = this.resolveContentSize(declaredWidth, declaredHeight, minWidth, maxWidth, minHeight, maxHeight);
      final Insets insets = this.getInsets(false, false);
      final int finalWidth = Math.max(0, contentSize.width) + insets.left + insets.right;
      final int finalHeight = Math.max(0, contentSize.height) + insets.top + insets.bottom;

      layoutValue = new LayoutValue(finalWidth, finalHeight, this.widthConstrained, this.heightConstrained);
      if (!hasOverrides) {
        if (sizeOnly) {
          if (cachedLayout.size() > MAX_CACHE_SIZE) {
            // Unlikely, but we should ensure it's bounded.
            cachedLayout.clear();
          }
          cachedLayout.put(layoutKey, layoutValue);
          this.lastLayoutKey = null;
          this.lastLayoutValue = null;
        } else {
          this.lastLayoutKey = layoutKey;
          this.lastLayoutValue = layoutValue;
        }
      }
    }
    this.width = layoutValue.width;
    this.height = layoutValue.height;
    this.widthConstrained = layoutValue.widthConstrained;
    this.heightConstrained = layoutValue.heightConstrained;
  }

  protected static int clampContentDimension(int value, final Integer min, final Integer max) {
    if (max != null) {
      value = Math.min(value, max.intValue());
    }
    if (min != null) {
      value = Math.max(value, min.intValue());
    }
    return Math.max(0, value);
  }

  protected Dimension resolveContentSize(final int declaredWidth, final int declaredHeight,
      final Integer minWidth, final Integer maxWidth,
      final Integer minHeight, final Integer maxHeight) {
    Dimension prefSize = null;
    final int rawW;
    if (declaredWidth != -1) {
      rawW = declaredWidth;
    } else {
      prefSize = this.widget.getPreferredSize();
      rawW = prefSize.width;
    }
    final int rawH;
    if (declaredHeight != -1) {
      rawH = declaredHeight;
    } else {
      if (prefSize == null) {
        prefSize = this.widget.getPreferredSize();
      }
      rawH = prefSize.height;
    }
    final int contentW = clampContentDimension(rawW, minWidth, maxWidth);
    final int contentH = clampContentDimension(rawH, minHeight, maxHeight);
    this.widthConstrained = (declaredWidth != -1) || (contentW != rawW);
    this.heightConstrained = (declaredHeight != -1) || (contentH != rawH);
    return new Dimension(contentW, contentH);
  }

  /**
   * May be called by controls when they wish to modifiy their preferred size
   * (e.g. an image after it's loaded). This method must be called in the GUI
   * thread.
   */
  public final void preferredSizeInvalidated() {
    final int dw = RUIControl.this.declaredWidth;
    final int dh = RUIControl.this.declaredHeight;
    if ((dw == -1) || (dh == -1)) {
      if (this.modelNode instanceof NodeImpl) {
        ((NodeImpl) this.modelNode).bumpLayoutVersionUpTree();
      }
      this.frameContext.delayedRelayout((NodeImpl) this.modelNode);
    } else {
      RUIControl.this.repaint();
    }
  }

  public Iterator<@NonNull Renderable> getRenderables(final boolean topFirst) {
    // No children for GUI controls
    return null;
  }

  public Color getPaintedBackgroundColor() {
    return this.container.getPaintedBackgroundColor();
  }

  public Color getForegroundColor() {
    final RenderState rs = this.modelNode.getRenderState();
    return rs == null ? null : rs.getColor();
  }

  private static class LayoutKey {
    public final int availWidth;
    public final int availHeight;
    public final int whitespace;
    public final Font font;
    public final boolean parentWidthDeclared;
    public final boolean parentHeightDeclared;

    public LayoutKey(final int availWidth, final int availHeight, final int whitespace, final Font font,
        final boolean parentWidthDeclared, final boolean parentHeightDeclared) {
      this.availWidth = availWidth;
      this.availHeight = availHeight;
      this.whitespace = whitespace;
      this.font = font;
      this.parentWidthDeclared = parentWidthDeclared;
      this.parentHeightDeclared = parentHeightDeclared;
    }

    @Override
    public boolean equals(final Object obj) {
      if (obj == this) {
        return true;
      }
      if (!(obj instanceof LayoutKey)) {
        return false;
      }
      final LayoutKey other = (LayoutKey) obj;
      return (other.availWidth == this.availWidth) && (other.availHeight == this.availHeight) && (other.whitespace == this.whitespace)
          && (other.parentWidthDeclared == this.parentWidthDeclared) && (other.parentHeightDeclared == this.parentHeightDeclared)
          && java.util.Objects.equals(other.font, this.font);
    }

    @Override
    public int hashCode() {
      final Font font = this.font;
      int h = ((this.availWidth * 1000) + this.availHeight) ^ (font == null ? 0 : font.hashCode());
      h ^= (this.parentWidthDeclared ? 1 : 0) ^ (this.parentHeightDeclared ? 2 : 0);
      return h;
    }
  }

  private static class LayoutValue {
    public final int width;
    public final int height;
    public final boolean widthConstrained;
    public final boolean heightConstrained;

    public LayoutValue(final int width, final int height,
        final boolean widthConstrained, final boolean heightConstrained) {
      this.width = width;
      this.height = height;
      this.widthConstrained = widthConstrained;
      this.heightConstrained = heightConstrained;
    }
  }

  private boolean widthConstrained = false;
  private boolean heightConstrained = false;

  protected boolean isWidthConstrained() {
    return widthConstrained;
  }

  protected boolean isHeightConstrained() {
    return heightConstrained;
  }

  protected void setWidthConstrained(final boolean constrained) {
    this.widthConstrained = constrained;
  }

  protected void setHeightConstrained(final boolean constrained) {
    this.heightConstrained = constrained;
  }

  @Override
  public boolean isReadyToPaint() {
    return super.isReadyToPaint() && widget.isReadyToPaint();
  }

  @Override
  Integer getFlexFirstBaselineOffset() {
    final Insets border = this.getWidgetInsets();
    final int widgetW = this.width - border.left - border.right;
    final int widgetH = this.height - border.top - border.bottom;
    if (widgetW <= 0 || widgetH <= 0) {
      return null;
    }
    final int bl = this.widget.getBaselineOffset(widgetW, widgetH);
    return bl >= 0 ? Integer.valueOf(border.top + bl) : null;
  }
}
