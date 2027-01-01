/*  GNU LESSER GENERAL PUBLIC LICENSE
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

package org.lobobrowser.html.renderer;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.ImageObserver;
import java.net.URL;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.ListIterator;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.logging.Level;

import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ImageEvent;
import org.lobobrowser.html.domimpl.ImageListener;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.style.BackgroundInfo;
import org.lobobrowser.html.style.BorderInfo;
import org.lobobrowser.html.style.HtmlInsets;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.OutlineInfo;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.ImageResponse.State;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.lobobrowser.util.SecurityUtil;
import org.lobobrowser.util.Strings;
import org.lobobrowser.util.gui.GUITasks;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.css.CSS2Properties;
import org.w3c.dom.html.HTMLBodyElement;
import org.w3c.dom.html.HTMLHtmlElement;

import cz.vutbr.web.css.CSSProperty;

abstract class BaseElementRenderable extends BaseRCollection implements RElement, RenderableContainer, java.awt.image.ImageObserver {
  protected static final Integer INVALID_SIZE = Integer.valueOf(Integer.MIN_VALUE);

  /**
   * A collection of all GUI components added by descendents.
   */
  private Collection<Component> guiComponents = null;

  /**
   * A list of absolute positioned or float parent-child pairs.
   */
  protected Collection<DelayedPair> delayedPairs = null;

  // protected boolean renderStyleCanBeInvalidated = true;

  /**
   * Background color which may be different to that from RenderState in the
   * case of a Document node.
   */
  protected Color backgroundColor;
  protected volatile Image backgroundImage;
  protected volatile boolean backgroundImageError = false;
  protected int zIndex;
  protected boolean hasExplicitZIndex = false;
  protected Color borderTopColor;
  protected Color borderLeftColor;
  protected Color borderBottomColor;
  protected Color borderRightColor;
  protected Insets borderInsets;
  protected Insets marginInsets;
  protected Insets paddingInsets;
  protected BorderInfo borderInfo;
  protected OutlineInfo outlineInfo;
  protected volatile java.net.URL lastBackgroundImageUri;
  protected int overflowX;
  protected int overflowY;

  protected final UserAgentContext userAgentContext;

  final BorderOverrider borderOverrider = new BorderOverrider();

  private Integer forcedContentWidth = null;
  private Integer forcedContentHeight = null;
  private boolean ignoreDeclaredWidth = false;
  private boolean ignoreDeclaredHeight = false;
  private boolean suppressAutoMargins = false;
  private boolean activeDefiniteContentWidth = false;
  private boolean activeDefiniteContentHeight = false;
  private boolean activeDefiniteHeightTracked = false;
  private Integer containingBlockPercentWidth = null;
  private Integer containingBlockPercentHeight = null;
  private RenderableContainer deferredParentContainer = null;

  void setActiveDefiniteContentSize(final boolean definiteWidth, final boolean definiteHeight) {
    this.activeDefiniteContentWidth = definiteWidth;
    this.activeDefiniteContentHeight = definiteHeight;
    this.activeDefiniteHeightTracked = true;
  }

  void clearActiveDefiniteContentSize() {
    this.activeDefiniteContentWidth = false;
    this.activeDefiniteContentHeight = false;
    this.activeDefiniteHeightTracked = false;
  }

  void setActiveDefiniteContentHeight(final boolean definiteHeight) {
    this.activeDefiniteContentHeight = definiteHeight;
    this.activeDefiniteHeightTracked = true;
  }

  void clearActiveDefiniteContentHeight() {
    this.activeDefiniteContentHeight = false;
    this.activeDefiniteHeightTracked = false;
  }

  boolean isActiveDefiniteHeightTracked() {
    return this.activeDefiniteHeightTracked;
  }

  boolean hasDefiniteContentWidth() {
    return (this.forcedContentWidth != null) || this.activeDefiniteContentWidth;
  }

  boolean hasDefiniteContentHeight() {
    return (this.forcedContentHeight != null) || this.activeDefiniteContentHeight;
  }

  void setFlexLayoutOverrides(final Integer forcedContentWidth, final Integer forcedContentHeight,
      final boolean suppressAutoMargins) {
    setFlexLayoutOverrides(forcedContentWidth, forcedContentHeight, false, false, suppressAutoMargins);
  }

  void setFlexLayoutOverrides(final Integer forcedContentWidth, final Integer forcedContentHeight,
      final boolean ignoreDeclaredWidth, final boolean ignoreDeclaredHeight, final boolean suppressAutoMargins) {
    this.forcedContentWidth = forcedContentWidth;
    this.forcedContentHeight = forcedContentHeight;
    this.ignoreDeclaredWidth = ignoreDeclaredWidth;
    this.ignoreDeclaredHeight = ignoreDeclaredHeight;
    this.suppressAutoMargins = suppressAutoMargins;
  }

  void clearFlexLayoutOverrides() {
    this.forcedContentWidth = null;
    this.forcedContentHeight = null;
    this.ignoreDeclaredWidth = false;
    this.ignoreDeclaredHeight = false;
    this.suppressAutoMargins = false;
    this.containingBlockPercentWidth = null;
    this.containingBlockPercentHeight = null;
    this.deferredParentContainer = null;
  }

  void setAbsLayoutOverrides(final Integer forcedContentWidth, final Integer forcedContentHeight,
      final Integer cbPercentWidth, final Integer cbPercentHeight,
      final RenderableContainer deferredParentContainer) {
    this.forcedContentWidth = forcedContentWidth;
    this.forcedContentHeight = forcedContentHeight;
    this.ignoreDeclaredWidth = false;
    this.ignoreDeclaredHeight = false;
    this.suppressAutoMargins = true;
    this.containingBlockPercentWidth = cbPercentWidth;
    this.containingBlockPercentHeight = cbPercentHeight;
    this.deferredParentContainer = deferredParentContainer;
  }

  void clearAbsLayoutOverrides() {
    this.forcedContentWidth = null;
    this.forcedContentHeight = null;
    this.ignoreDeclaredWidth = false;
    this.ignoreDeclaredHeight = false;
    this.suppressAutoMargins = false;
    this.containingBlockPercentWidth = null;
    this.containingBlockPercentHeight = null;
    this.deferredParentContainer = null;
  }

  void setContainingBlockPercentWidth(final Integer cbPercentWidth) {
    this.containingBlockPercentWidth = cbPercentWidth;
  }

  Integer getContainingBlockPercentWidth() {
    return this.containingBlockPercentWidth;
  }

  boolean hasLayoutOverrides() {
    return (this.forcedContentWidth != null) || (this.forcedContentHeight != null)
        || this.ignoreDeclaredWidth || this.ignoreDeclaredHeight
        || this.suppressAutoMargins
        || (this.containingBlockPercentWidth != null) || (this.containingBlockPercentHeight != null)
        || (this.deferredParentContainer != null);
  }

  Integer getForcedContentWidth() {
    return this.forcedContentWidth;
  }

  Integer getForcedContentHeight() {
    return this.forcedContentHeight;
  }

  boolean isIgnoreDeclaredWidth() {
    return this.ignoreDeclaredWidth;
  }

  boolean isIgnoreDeclaredHeight() {
    return this.ignoreDeclaredHeight;
  }

  boolean isSuppressAutoMargins() {
    return this.suppressAutoMargins;
  }

  protected int adjustWidthForBoxSizing(final RenderState rs, final int declaredPx) {
    if (declaredPx < 0 || rs == null || rs.getBoxSizing() != CSSProperty.BoxSizing.BORDER_BOX) {
      return declaredPx;
    }
    final Insets bi = this.borderInsets == null ? RBlockViewport.ZERO_INSETS : this.borderInsets;
    final Insets pi = this.paddingInsets == null ? RBlockViewport.ZERO_INSETS : this.paddingInsets;
    return Math.max(0, declaredPx - (bi.left + bi.right + pi.left + pi.right));
  }

  protected int adjustHeightForBoxSizing(final RenderState rs, final int declaredPx) {
    if (declaredPx < 0 || rs == null || rs.getBoxSizing() != CSSProperty.BoxSizing.BORDER_BOX) {
      return declaredPx;
    }
    final Insets bi = this.borderInsets == null ? RBlockViewport.ZERO_INSETS : this.borderInsets;
    final Insets pi = this.paddingInsets == null ? RBlockViewport.ZERO_INSETS : this.paddingInsets;
    return Math.max(0, declaredPx - (bi.top + bi.bottom + pi.top + pi.bottom));
  }

  public BaseElementRenderable(final RenderableContainer container, final ModelNode modelNode, final UserAgentContext ucontext) {
    super(container, modelNode);
    this.userAgentContext = ucontext;
  }

  protected boolean layoutDeepCanBeInvalidated = false;

  /**
   * Invalidates this Renderable and all descendents. This is only used in
   * special cases, such as when a new style sheet is added.
   */
  @Override
  public final void invalidateLayoutDeep() {
    if (this.layoutDeepCanBeInvalidated) {
      this.layoutDeepCanBeInvalidated = false;
      this.invalidateLayoutLocal();
      final Iterator<? extends Renderable> i = this.getRenderables(false);
      if (i != null) {
        while (i.hasNext()) {
          final Renderable rn = i.next();
          final Renderable r = (rn instanceof PositionedRenderable) ? ((PositionedRenderable) rn).renderable : rn;
          if (r instanceof RCollection) {
            ((RCollection) r).invalidateLayoutDeep();
          }
        }
      }
    }
  }

  @Override
  protected void invalidateLayoutLocal() {
    if (this.modelNode instanceof NodeImpl) {
      ((NodeImpl) this.modelNode).clearIntrinsicSizeCache();
    }
    final RenderState rs = this.modelNode.getRenderState();
    if (rs != null) {
      rs.invalidate();
    }
    this.delayedPairs = null;
    this.overflowX = RenderState.OVERFLOW_NONE;
    this.overflowY = RenderState.OVERFLOW_NONE;
    this.declaredWidth = INVALID_SIZE;
    this.declaredHeight = INVALID_SIZE;
    this.lastAvailHeightForDeclared = -1;
    this.lastAvailWidthForDeclared = -1;
    this.lastParentHeightDeclaredForDeclared = false;
  }

  private Integer declaredWidth = INVALID_SIZE;
  private Integer declaredHeight = INVALID_SIZE;
  private int lastAvailWidthForDeclared = -1;
  private int lastAvailHeightForDeclared = -1;
  private boolean lastParentHeightDeclaredForDeclared = false;

  protected Integer getDeclaredWidth(final RenderState renderState, final int actualAvailWidth) {
    final int effectiveAvailWidth = this.containingBlockPercentWidth != null
        ? this.containingBlockPercentWidth.intValue()
        : actualAvailWidth;
    Integer dw = this.declaredWidth;
    if ((dw == INVALID_SIZE) || (effectiveAvailWidth != this.lastAvailWidthForDeclared)) {
      this.lastAvailWidthForDeclared = effectiveAvailWidth;
      final int dwInt = this.getDeclaredWidthImpl(renderState, effectiveAvailWidth);
      dw = dwInt == -1 ? null : Integer.valueOf(dwInt);
      this.declaredWidth = dw;
    }
    return dw;
  }

  protected Integer getDeclaredHelper(final RenderState renderState, final int baseValue,
      final Function<CSS2Properties, String> propertyGetter, final boolean ignorePercentage) {
    final Object rootNode = this.modelNode;
    if (rootNode instanceof HTMLElementImpl) {
      final HTMLElementImpl element = (HTMLElementImpl) rootNode;
      final CSS2Properties props = element.getCurrentStyle();
      final String valueText = propertyGetter.apply(props);
      if (valueText == null) {
        return null;
      }
      final String trimmed = valueText.trim();
      if (trimmed.isEmpty() || "none".equalsIgnoreCase(trimmed)
          || "auto".equalsIgnoreCase(trimmed) || (ignorePercentage && trimmed.endsWith("%"))) {
        return null;
      }
      final int px = HtmlValues.getPixelSize(trimmed, renderState, -1, baseValue);
      return px < 0 ? null : Integer.valueOf(px);
    } else {
      return null;
    }
  }

  boolean isParentHeightDeclared() {
    if (this.containingBlockPercentHeight != null) {
      return true;
    }
    final ModelNode mn = this.getModelNode();
    if (mn instanceof HTMLHtmlElement) {
      return true;
    }
    final ModelNode parentNode = mn == null ? null : mn.getParentModelNode();
    if (parentNode instanceof HTMLDocumentImpl) {
      return true;
    }
    RenderableContainer cb = this.getEffectiveParentContainer();
    while ((cb instanceof RInlineBlock) && (((RInlineBlock) cb).getModelNode() == mn)) {
      cb = ((RInlineBlock) cb).getEffectiveParentContainer();
    }
    if (cb instanceof BaseElementRenderable) {
      final BaseElementRenderable cbElem = (BaseElementRenderable) cb;
      if (cbElem.hasDefiniteContentHeight()) {
        return true;
      }
      if (cbElem.isActiveDefiniteHeightTracked() || cbElem.isIgnoreDeclaredHeight()) {
        return false;
      }
      final ModelNode cbNode = cbElem.getModelNode();
      if (cbNode instanceof HTMLDocumentImpl) {
        return true;
      }
      if (cbNode instanceof HTMLElementImpl) {
        final CSS2Properties props = ((HTMLElementImpl) cbNode).getCurrentStyle();
        final String decHeight = props.getHeight();
        return !(Strings.isBlank(decHeight) || "auto".equalsIgnoreCase(decHeight.trim()));
      }
      return false;
    }
    if (parentNode instanceof HTMLElementImpl) {
      final HTMLElementImpl element = (HTMLElementImpl) parentNode;
      final UINode uiNode = element.getUINode();
      if (uiNode instanceof BaseElementRenderable) {
        final BaseElementRenderable parentRenderable = (BaseElementRenderable) uiNode;
        if (parentRenderable.hasDefiniteContentHeight()) {
          return true;
        }
        if (parentRenderable.isActiveDefiniteHeightTracked() || parentRenderable.isIgnoreDeclaredHeight()) {
          return false;
        }
      }
      final CSS2Properties props = element.getCurrentStyle();
      final String decHeight = props.getHeight();
      return !(Strings.isBlank(decHeight) || "auto".equalsIgnoreCase(decHeight.trim()));
    }
    return false;
  }

  boolean isParentWidthDeclared() {
    if ((this.deferredParentContainer != null) && (this.containingBlockPercentWidth != null)) {
      return true;
    }
    final ModelNode parentNode = getModelNode().getParentModelNode();
    if (parentNode instanceof HTMLElementImpl) {
      final HTMLElementImpl element = (HTMLElementImpl) parentNode;
      final UINode uiNode = element.getUINode();
      if (uiNode instanceof BaseElementRenderable) {
        final BaseElementRenderable parentRenderable = (BaseElementRenderable) uiNode;
        if (parentRenderable.hasDefiniteContentWidth()) {
          return true;
        }
        if (parentRenderable.isIgnoreDeclaredWidth()) {
          return false;
        }
      }
      final CSS2Properties props = element.getCurrentStyle();
      final String decWidth = props.getWidth();
      return !(Strings.isBlank(decWidth) || "auto".equals(decWidth));
    }
    return false;
  }

  protected Integer getDeclaredMaxWidth(final RenderState renderState, final int actualAvailWidth) {
    final int effectiveAvailWidth = this.containingBlockPercentWidth != null
        ? this.containingBlockPercentWidth.intValue()
        : actualAvailWidth;
    return getDeclaredHelper(renderState, effectiveAvailWidth, props -> props.getMaxWidth(), !isParentWidthDeclared());
  }

  protected Integer getDeclaredMinWidth(final RenderState renderState, final int actualAvailWidth) {
    final int effectiveAvailWidth = this.containingBlockPercentWidth != null
        ? this.containingBlockPercentWidth.intValue()
        : actualAvailWidth;
    return getDeclaredHelper(renderState, effectiveAvailWidth, props -> props.getMinWidth(), !isParentWidthDeclared());
  }

  protected Integer getDeclaredMaxHeight(final RenderState renderState, final int actualAvailHeight) {
    final int effectiveAvailHeight = this.containingBlockPercentHeight != null
        ? this.containingBlockPercentHeight.intValue()
        : actualAvailHeight;
    return getDeclaredHelper(renderState, effectiveAvailHeight, props -> props.getMaxHeight(), !isParentHeightDeclared());
  }

  protected Integer getDeclaredMinHeight(final RenderState renderState, final int actualAvailHeight) {
    final int effectiveAvailHeight = this.containingBlockPercentHeight != null
        ? this.containingBlockPercentHeight.intValue()
        : actualAvailHeight;
    return getDeclaredHelper(renderState, effectiveAvailHeight, props -> props.getMinHeight(), !isParentHeightDeclared());
  }

  public final boolean hasDeclaredWidth() {
    final Integer dw = this.declaredWidth;
    if (dw == INVALID_SIZE) {
      final Object rootNode = this.modelNode;
      if (rootNode instanceof HTMLElementImpl) {
        final HTMLElementImpl element = (HTMLElementImpl) rootNode;
        final CSS2Properties props = element.getCurrentStyle();
        return !Strings.isBlank(props.getWidth()) || !Strings.isBlank(props.getMaxWidth());
      }
      return false;
    }
    return dw != null;
  }

  private final int getDeclaredWidthImpl(final RenderState renderState, final int availWidth) {
    final Object rootNode = this.modelNode;
    if (rootNode instanceof HTMLElementImpl) {
      final HTMLElementImpl element = (HTMLElementImpl) rootNode;
      final CSS2Properties props = element.getCurrentStyle();
      final String widthText = props.getWidth();
      if ((widthText == null) || "".equals(widthText) || "auto".equalsIgnoreCase(widthText)) {
        return -1;
      }
      final int px = HtmlValues.getPixelSize(widthText, renderState, -1, availWidth);
      return px < 0 ? -1 : px;
    } else {
      return -1;
    }
  }

  protected Integer getDeclaredHeight(final RenderState renderState, final int actualAvailHeight) {
    final int effectiveAvailHeight = this.containingBlockPercentHeight != null
        ? this.containingBlockPercentHeight.intValue()
        : actualAvailHeight;
    final boolean parentHeightDeclared = this.isParentHeightDeclared();
    Integer dh = this.declaredHeight;
    if ((dh == INVALID_SIZE)
        || (effectiveAvailHeight != this.lastAvailHeightForDeclared)
        || (parentHeightDeclared != this.lastParentHeightDeclaredForDeclared)) {
      this.lastAvailHeightForDeclared = effectiveAvailHeight;
      this.lastParentHeightDeclaredForDeclared = parentHeightDeclared;
      final int dhInt = this.getDeclaredHeightImpl(renderState, effectiveAvailHeight, !parentHeightDeclared);
      dh = dhInt == -1 ? null : Integer.valueOf(dhInt);
      this.declaredHeight = dh;
    }
    return dh;
  }

  protected int getDeclaredHeightImpl(final RenderState renderState, final int availHeight) {
    return this.getDeclaredHeightImpl(renderState, availHeight, !this.isParentHeightDeclared());
  }

  protected int getDeclaredHeightImpl(final RenderState renderState, final int availHeight, final boolean ignorePercentage) {
    final Object rootNode = this.modelNode;
    if (rootNode instanceof HTMLElementImpl) {
      final HTMLElementImpl element = (HTMLElementImpl) rootNode;
      final CSS2Properties props = element.getCurrentStyle();
      final String heightText = props.getHeight();
      if (heightText == null) {
        return -1;
      }
      final String trimmed = heightText.trim();
      if (trimmed.isEmpty() || "auto".equalsIgnoreCase(trimmed) || (ignorePercentage && trimmed.endsWith("%"))) {
        return -1;
      }
      final int px = HtmlValues.getPixelSize(trimmed, renderState, -1, availHeight);
      return px < 0 ? -1 : px;
    } else {
      return -1;
    }
  }

  /**
   * All overriders should call super implementation.
   */
  final public void paint(final Graphics gIn) {
    final boolean isRelative = (relativeOffsetX | relativeOffsetY) != 0;
    final Graphics g = isRelative ? gIn.create() : gIn;
    if (isRelative) {
      g.translate(relativeOffsetX, relativeOffsetY);
    }

    try {
      paintShifted(g);
      if (!this.deferOutlinePaint()) {
        this.paintOutline(g);
      }

    } finally {
      if (isRelative) {
        g.dispose();
      }
    }

  }

  protected abstract void paintShifted(final Graphics g);

  /**
   * Lays out children, and deals with "valid" state. Override doLayout method
   * instead of this one.
   */
  public final void layout(final int availWidth, final int availHeight, final boolean sizeOnly) {
    // Must call doLayout regardless of validity state.
    try {
      this.doLayout(availWidth, availHeight, sizeOnly);
    } finally {
      this.layoutUpTreeCanBeInvalidated = true;
      this.layoutDeepCanBeInvalidated = true;
    }
  }

  protected abstract void doLayout(int availWidth, int availHeight, boolean sizeOnly);

  protected final void sendGUIComponentsToParent() {
    // Ensures that parent has all the components
    // below this renderer node. (Parent expected to have removed them).
    final Collection<Component> gc = this.guiComponents;
    if (gc != null) {
      final RenderableContainer rc = this.getEffectiveParentContainer();
      for (final Component c : gc) {
        rc.addComponent(c);
      }
    }
  }

  protected final void clearGUIComponents() {
    final Collection<Component> gc = this.guiComponents;
    if (gc != null) {
      gc.clear();
    }
  }

  Collection<Component> getGUIComponents() {
    return this.guiComponents;
  }

  void removeGUIComponents(final Collection<Component> toRemove) {
    final Collection<Component> gc = this.guiComponents;
    if ((gc != null) && (toRemove != null) && !toRemove.isEmpty()) {
      gc.removeAll(toRemove);
    }
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.RenderableContainer#add(java.awt.Component)
   */
  public Component addComponent(final Component component) {
    // TODO: This gets called too many times!

    // Expected to be called in GUI thread.
    // Adds only in local collection.
    // Does not remove from parent.
    // Sending components to parent is done by sendGUIComponentsToParent().
    Collection<Component> gc = this.guiComponents;
    if (gc == null) {
      gc = new HashSet<>(1);
      this.guiComponents = gc;
    }
    gc.add(component);
    return component;
  }

  public void updateAllWidgetBounds() {
    this.container.updateAllWidgetBounds();
  }

  /**
   * Updates widget bounds below this node only. Should not be called during
   * general rendering.
   */
  public void updateWidgetBounds() {
    final java.awt.Point guiPoint = this.getGUIPoint(0, 0);
    this.updateWidgetBounds(guiPoint.x, guiPoint.y);
  }

  public Rectangle getBoundsRelativeToBlock() {
    RCollection parent = this;
    int x = 0, y = 0;
    while (parent != null) {
      x += parent.getX();
      y += parent.getY();
      parent = parent.getParent();
      if (parent instanceof RElement) {
        break;
      }
    }
    return new Rectangle(x, y, this.getWidth(), this.getHeight());
  }

  protected void clearStyle(final boolean isRootBlock) {
    this.borderInfo = null;
    this.outlineInfo = null;
    this.borderInsets = null;
    this.borderTopColor = null;
    this.borderLeftColor = null;
    this.borderBottomColor = null;
    this.borderRightColor = null;
    this.zIndex = 0;
    this.hasExplicitZIndex = false;
    this.backgroundColor = null;
    this.backgroundImage = null;
    this.backgroundImageError = false;
    this.lastBackgroundImageUri = null;
    this.overflowX = RenderState.OVERFLOW_VISIBLE;
    this.overflowY = RenderState.OVERFLOW_VISIBLE;

    this.marginInsets = null;
    this.paddingInsets = null;

    this.relativeOffsetX = 0;
    this.relativeOffsetY = 0;
  }

  protected void applyLook() {
    applyStyle(0, 0, false);
  }

  protected void applyStyle(final int availWidth, final int availHeight) {
    applyStyle(availWidth, availHeight, true);
  }

  protected void applyStyle(final int availWidth, final int availHeight, final boolean updateLayout) {
    // TODO: Can be optimized if there's no style?
    // TODO: There's part of this that doesn't depend on availWidth
    // and availHeight, so it doesn't need to be redone on
    // every resize.
    // Note: Overridden by tables and lists.
    final ModelNode rootNode = this.modelNode;
    HTMLElementImpl rootElement;
    boolean isRootBlock;
    if (rootNode instanceof HTMLDocumentImpl) {
      isRootBlock = true;
      final HTMLDocumentImpl doc = (HTMLDocumentImpl) rootNode;
      // Need to get HTML tag, for bgcolor, etc.
      final Element docElement = doc.getDocumentElement();
      rootElement = (docElement instanceof HTMLElementImpl) ? (HTMLElementImpl) docElement : null;
    } else {
      isRootBlock = false;
      if (rootNode instanceof HTMLElementImpl) {
        rootElement = (HTMLElementImpl) rootNode;
      } else {
        rootElement = null;
      }
    }
    if (rootElement == null) {
      this.clearStyle(isRootBlock);
      return;
    }
    final RenderState rs = rootElement.getRenderState();

    BackgroundInfo binfo = this.isCanvasPropagatedBackground(rootNode) ? null : resolveBackgroundInfo(rootNode, rs);

    this.backgroundColor = binfo == null ? null : binfo.backgroundColor;
    final java.net.URL backgroundImageUri = binfo == null ? null : binfo.backgroundImage;
    if (backgroundImageUri == null) {
      this.backgroundImage = null;
      this.backgroundImageError = false;
      this.lastBackgroundImageUri = null;
    } else if (!backgroundImageUri.equals(this.lastBackgroundImageUri)) {
      this.backgroundImage = null;
      this.backgroundImageError = false;
      this.lastBackgroundImageUri = backgroundImageUri;
      this.loadBackgroundImage(backgroundImageUri);
    }
    if (!isRootBlock) {
      final JStyleProperties props = rootElement.getCurrentStyle();
      final BorderInfo borderInfo = rs.getBorderInfo();
      if (borderInfo != null) {
        this.borderTopColor = borderInfo.topColor;
        this.borderLeftColor = borderInfo.leftColor;
        this.borderBottomColor = borderInfo.bottomColor;
        this.borderRightColor = borderInfo.rightColor;
      } else {
        this.borderTopColor = null;
        this.borderLeftColor = null;
        this.borderBottomColor = null;
        this.borderRightColor = null;
      }
      this.outlineInfo = rs.getOutlineInfo();
      if (updateLayout) {
        this.borderInfo = borderInfo;
        final HtmlInsets binsets = borderInfo == null ? null : borderOverrider.get(borderInfo.insets);
        final HtmlInsets minsets = rs.getMarginInsets();
        final HtmlInsets pinsets = rs.getPaddingInsets();
        final int insetAvailWidth = this.containingBlockPercentWidth != null
            ? this.containingBlockPercentWidth.intValue()
            : availWidth;
        // TODO: These zero values are not modified anywhere; can be inlined
        final int dmleft = 0, dmright = 0, dmtop = 0, dmbottom = 0;
        final int dpleft = 0, dpright = 0, dptop = 0, dpbottom = 0;
        Insets borderInsets = binsets == null ? null : binsets.getBoxAWTInsets(0, 0, 0, 0, insetAvailWidth, 0, 0);
        if (borderInsets == null) {
          borderInsets = RBlockViewport.ZERO_INSETS;
        }
        Insets paddingInsets = pinsets == null ? null : pinsets.getBoxAWTInsets(dptop, dpleft, dpbottom, dpright, insetAvailWidth, 0, 0);
        if (paddingInsets == null) {
          paddingInsets = RBlockViewport.ZERO_INSETS;
        }
        Insets tentativeMarginInsets = minsets == null ? null : minsets.getBoxAWTInsets(dmtop, dmleft, dmbottom, dmright,
            insetAvailWidth, 0, 0);
        if (tentativeMarginInsets == null) {
          tentativeMarginInsets = RBlockViewport.ZERO_INSETS;
        }
        this.borderInsets = borderInsets;
        if (isRootBlock) {
          // In the root block, the margin behaves like an extra padding.
          Insets regularMarginInsets = tentativeMarginInsets;
          if (regularMarginInsets == null) {
            regularMarginInsets = RBlockViewport.ZERO_INSETS;
          }
          this.marginInsets = null;
          this.paddingInsets = new Insets(paddingInsets.top + regularMarginInsets.top, paddingInsets.left + regularMarginInsets.left,
              paddingInsets.bottom + regularMarginInsets.bottom, paddingInsets.right + regularMarginInsets.right);
        } else {
          this.paddingInsets = paddingInsets;
          this.marginInsets = tentativeMarginInsets;
        }
        final Integer zVal = props.getZIndexValue();
        if (zVal != null) {
          this.zIndex = zVal.intValue();
          this.hasExplicitZIndex = true;
        } else {
          this.zIndex = 0;
          this.hasExplicitZIndex = false;
        }
        this.overflowX = rs.getOverflowX();
        this.overflowY = rs.getOverflowY();
        this.relativeOffsetX = 0;
        this.relativeOffsetY = 0;
      }
    }

    // Check if background image needs to be loaded
  }

  // TODO: Move to RBlock and make private
  protected Dimension applyAutoStyles(final int availWidth, final int availHeight) {
    final Object rootNode = this.modelNode;
    HTMLElementImpl rootElement;
    if (rootNode instanceof HTMLDocumentImpl) {
      final HTMLDocumentImpl doc = (HTMLDocumentImpl) rootNode;
      // Need to get BODY tag, for bgcolor, etc.
      rootElement = (HTMLElementImpl) doc.getBody();
    } else {
      if (rootNode instanceof HTMLElementImpl) {
        rootElement = (HTMLElementImpl) rootNode;
      } else {
        rootElement = null;
      }
    }
    if (rootElement == null) {
      return null;
    }
    final RenderState rs = rootElement.getRenderState();
    final Dimension changes = new Dimension();
    final HtmlInsets minsets = rs.getMarginInsets();
    if (minsets != null) {
      if (availWidth > 0) {
        final boolean leftAuto = minsets.leftType == HtmlInsets.TYPE_AUTO;
        final boolean rightAuto = minsets.rightType == HtmlInsets.TYPE_AUTO;
        final int autoMarginX = leftAuto && rightAuto ? availWidth / 2 : availWidth;
        if (leftAuto) {
          this.marginInsets.left = autoMarginX;
          changes.width += autoMarginX;
        }
        if (rightAuto) {
          this.marginInsets.right = autoMarginX;
          changes.width += autoMarginX;
        }
      }
      /* auto for margin-top and margin-bottom is supposed to compute to zero, except when parent is a flex box */
      /*
      if (availHeight > 1) {
        // TODO: Consider the case when only one is auto
        final int autoMarginY = availHeight / 2;
        if (minsets.topType == HtmlInsets.TYPE_AUTO) {
          this.marginInsets.top = autoMarginY;
          changes.height += autoMarginY;
        }
        if (minsets.bottomType == HtmlInsets.TYPE_AUTO) {
          this.marginInsets.bottom = autoMarginY;
          changes.height += autoMarginY;
        }
      }*/
    }
    return changes;
  }

  private HTMLDocumentImpl getOwnerDocument() {
    final ModelNode node = this.modelNode;
    if (node instanceof HTMLDocumentImpl) {
      return (HTMLDocumentImpl) node;
    }
    if (node instanceof NodeImpl) {
      final Document ownerDoc = ((NodeImpl) node).getOwnerDocument();
      if (ownerDoc instanceof HTMLDocumentImpl) {
        return (HTMLDocumentImpl) ownerDoc;
      }
    }
    return null;
  }

  protected void loadBackgroundImage(final @NonNull URL imageURL) {
    final HTMLDocumentImpl doc = getOwnerDocument();
    if (doc != null) {
      final Thread callerThread = Thread.currentThread();
      final AtomicBoolean inSyncCall = new AtomicBoolean(true);
      try {
        doc.loadImage(imageURL, this.userAgentContext, new ImageListener() {
          @Override
          public void imageLoaded(final ImageEvent event) {
            if (!imageURL.equals(BaseElementRenderable.this.lastBackgroundImageUri)) {
              return;
            }
            final ImageResponse imgResp = event.imageResponse;
            if ((imgResp.state == State.loaded) && (imgResp.img != null)) {
              final @NonNull Image img = imgResp.img;
              BaseElementRenderable.this.backgroundImage = img;
              backgroundImageError = false;
              // Cause observer to be called
              final int w = img.getWidth(BaseElementRenderable.this);
              final int h = img.getHeight(BaseElementRenderable.this);
              // Maybe image already done...
              if (!(inSyncCall.get() && (Thread.currentThread() == callerThread)) && (w != -1) && (h != -1)) {
                SwingUtilities.invokeLater(() -> {
                  BaseElementRenderable.this.repaint();
                });
              }
            } else {
              backgroundImageError = true;
            }
          }

          @Override
          public void imageAborted() {
            if (!imageURL.equals(BaseElementRenderable.this.lastBackgroundImageUri)) {
              return;
            }
            backgroundImageError = true;
          }
        });
      } finally {
        inSyncCall.set(false);
      }
      return;
    }

    final UserAgentContext ctx = this.userAgentContext;
    if (ctx != null) {
      final NetworkRequest request = ctx.createHttpRequest();
      request.addNetworkRequestListener(event -> {
        final int readyState = request.getReadyState();
        if (readyState == NetworkRequest.STATE_COMPLETE) {
          final int status = request.getStatus();
          if ((status == 200) || (status == 0)) {
            final ImageResponse imgResp = HTMLDocumentImpl.resolveImageResponse(request, imageURL.toExternalForm());
            if ((imgResp.state == State.loaded) && (imgResp.img != null)) {
              final @NonNull Image img = imgResp.img;
              BaseElementRenderable.this.backgroundImage = img;
              backgroundImageError = false;
              // Cause observer to be called
              final int w = img.getWidth(BaseElementRenderable.this);
              final int h = img.getHeight(BaseElementRenderable.this);
              // Maybe image already done...
              if ((w != -1) && (h != -1)) {
                SwingUtilities.invokeLater(() -> {
                  BaseElementRenderable.this.repaint();
                });
              }
            } else {
              backgroundImageError = true;
            }
          } else {
            backgroundImageError = true;
          }
        } else if (readyState == NetworkRequest.STATE_ABORTED) {
          backgroundImageError = true;
        }
      })  ;

      SecurityUtil.doPrivileged(() -> {
        // Code might have restrictions on accessing items from elsewhere.
        try {
          request.open("GET", imageURL);
          request.send(null, new Request(imageURL, RequestKind.Image));
        } catch (final java.io.IOException thrown) {
          System.out.println("Caught exception");
          // logger.log(Level.WARNING, "loadBackgroundImage()", thrown);
          backgroundImageError = true;
        }
        return null;
      });
    } else {
      this.backgroundImageError = true;
    }
  }

  @Override
  public int getZIndex() {
    return this.zIndex;
  }

  @Override
  public boolean hasExplicitZIndex() {
    return this.hasExplicitZIndex;
  }

  @Override
  public boolean createsStackingContext() {
    if (!(this.modelNode instanceof HTMLElementImpl)) {
      return true;
    }
    if ((this.container == null) || !(this.container instanceof Renderable)) {
      return true;
    }
    final HTMLElementImpl el = (HTMLElementImpl) this.modelNode;
    final RenderState rs = el.getRenderState();
    final int pos = rs == null ? RenderState.POSITION_STATIC : rs.getPosition();
    if ((pos == RenderState.POSITION_FIXED) || (pos == RenderState.POSITION_STICKY)) {
      return true;
    }
    final boolean isFlexItem = (this.container instanceof RFlex);
    if ((pos != RenderState.POSITION_STATIC) || isFlexItem) {
      return el.getCurrentStyle().getZIndexValue() != null;
    }
    return false;
  }

  private Color getBorderTopColor() {
    final Color c = this.borderTopColor;
    return c == null ? Color.black : c;
  }

  private Color getBorderLeftColor() {
    final Color c = this.borderLeftColor;
    return c == null ? Color.black : c;
  }

  private Color getBorderBottomColor() {
    final Color c = this.borderBottomColor;
    return c == null ? Color.black : c;
  }

  private Color getBorderRightColor() {
    final Color c = this.borderRightColor;
    return c == null ? Color.black : c;
  }

  protected void prePaint(final java.awt.Graphics g) {
    final int startWidth = this.width;
    final int startHeight = this.height;
    int totalWidth = startWidth;
    int totalHeight = startHeight;
    int startX = 0;
    int startY = 0;
    final ModelNode node = this.modelNode;
    final RenderState rs = node.getRenderState();
    final Insets marginInsets = this.marginInsets;
    if (marginInsets != null) {
      totalWidth -= (marginInsets.left + marginInsets.right);
      totalHeight -= (marginInsets.top + marginInsets.bottom);
      startX += marginInsets.left;
      startY += marginInsets.top;
    }

    final Insets borderInsets = this.borderInsets;

    prePaintBackground(g, totalWidth, totalHeight, startX, startY, node, rs, borderInsets);

    prePaintBorder(g, totalWidth, totalHeight, startX, startY, borderInsets);
  }

  protected void prePaintBackground(final java.awt.Graphics g, final int totalWidth, final int totalHeight, final int startX, final int startY, final ModelNode node,
      final RenderState rs, final Insets borderInsets) {
    // TODO: Check if we can use TexturePaint to draw repeated background images
    // See example: http://www.informit.com/articles/article.aspx?p=26349&seqNum=4

    // Using clientG (clipped below) beyond this point.
    final Graphics clientG = g.create(startX, startY, totalWidth, totalHeight);
    try {
      Rectangle bkgBounds = null;
      if (node != null) {
        final int btop = borderInsets == null ? 0 : borderInsets.top;
        final int bleft = borderInsets == null ? 0 : borderInsets.left;
        final int bbottom = borderInsets == null ? 0 : borderInsets.bottom;
        final int bright = borderInsets == null ? 0 : borderInsets.right;
        final int bgAreaWidth = Math.max(0, totalWidth - bleft - bright);
        final int bgAreaHeight = Math.max(0, totalHeight - btop - bbottom);

        final Color bkg = this.backgroundColor;
        if ((bkg != null) && (bkg.getAlpha() > 0)) {
          clientG.setColor(bkg);
          clientG.fillRect(0, 0, totalWidth, totalHeight);
        }
        final BackgroundInfo binfo = this.isCanvasPropagatedBackground(node) ? null : resolveBackgroundInfo(node, rs);
        final Image image = this.backgroundImage;
        if (image != null) {
          bkgBounds = clientG.getClipBounds();
          if (bkgBounds == null) {
            bkgBounds = new Rectangle(0, 0, totalWidth, totalHeight);
          }

          final int w = image.getWidth(this);
          final int h = image.getHeight(this);
          if ((w != -1) && (h != -1)) {
            final Dimension drawSize = computeBackgroundImageSize(binfo, w, h, bgAreaWidth, bgAreaHeight);
            final int drawW = drawSize.width;
            final int drawH = drawSize.height;
            if ((drawW > 0) && (drawH > 0)) {
              final int imageY = getImageY(bgAreaHeight, binfo, drawH);
              final int imageX = getImageX(bgAreaWidth, binfo, drawW);
              final int originX = bleft + imageX;
              final int originY = btop + imageY;

              final int baseX = bkgBounds.x - Math.floorMod(bkgBounds.x - originX, drawW);
              final int baseY = bkgBounds.y - Math.floorMod(bkgBounds.y - originY, drawH);

              if (((drawW != w) || (drawH != h)) && (clientG instanceof Graphics2D)) {
                ((Graphics2D) clientG).setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
              }

              switch (binfo == null ? BackgroundInfo.BR_REPEAT : binfo.backgroundRepeat) {
              case BackgroundInfo.BR_NO_REPEAT: {
                clientG.drawImage(image, originX, originY, drawW, drawH, this);
                break;
              }
              case BackgroundInfo.BR_REPEAT_X: {
                // Modulate starting x.
                final int topX = bkgBounds.x + bkgBounds.width;
                for (int x = baseX; x < topX; x += drawW) {
                  clientG.drawImage(image, x, originY, drawW, drawH, this);
                }
                break;
              }
              case BackgroundInfo.BR_REPEAT_Y: {
                // Modulate starting y.
                final int topY = bkgBounds.y + bkgBounds.height;
                for (int y = baseY; y < topY; y += drawH) {
                  clientG.drawImage(image, originX, y, drawW, drawH, this);
                }
                break;
              }
              default: {
                // Modulate starting x and y.
                final int topX = bkgBounds.x + bkgBounds.width;
                final int topY = bkgBounds.y + bkgBounds.height;
                for (int x = baseX; x < topX; x += drawW) {
                  for (int y = baseY; y < topY; y += drawH) {
                    clientG.drawImage(image, x, y, drawW, drawH, this);
                  }
                }
                break;
              }
              }
            }
          }
        }
      }
    } finally {
      clientG.dispose();
    }
  }

  protected void prePaintBorder(final java.awt.Graphics g, final int totalWidth, final int totalHeight, final int startX, final int startY, final Insets borderInsets) {
    if (borderInsets != null) {
      final int btop = borderInsets.top;
      final int bleft = borderInsets.left;
      final int bright = borderInsets.right;
      final int bbottom = borderInsets.bottom;
      if ((btop | bleft | bright | bbottom) != 0) {
        final int newTotalWidth = totalWidth - (bleft + bright);
        final int newTotalHeight = totalHeight - (btop + bbottom);
        final int newStartX = startX + bleft;
        final int newStartY = startY + btop;
        final Rectangle clientRegion = new Rectangle(newStartX, newStartY, newTotalWidth, newTotalHeight);

        // Paint borders if the clip bounds are not contained
        // by the content area.
        final Rectangle clipBounds = g.getClipBounds();
        if (!clientRegion.contains(clipBounds)) {
          final BorderInfo borderInfo = this.borderInfo;
          final BorderPainter bPainter = new BorderPainter(g, totalWidth, totalHeight, startX, startY, btop, bbottom, bleft, bright);

          if (btop > 0) {
            final int borderStyle = borderInfo == null ? HtmlValues.BORDER_STYLE_SOLID : borderInfo.topStyle;
            final Color normalColor = this.getBorderTopColor();
            final int width = btop;
            final int widthBy2 = width / 2;
            final int vertMid = startY + widthBy2;
            final Function<Integer, Integer> yComputer = i -> startY + i;
            bPainter.drawHorizBorder(borderStyle, normalColor, width, widthBy2, vertMid, yComputer, true);
          }
          if (bright > 0) {
            final int borderStyle = borderInfo == null ? HtmlValues.BORDER_STYLE_SOLID : borderInfo.rightStyle;
            final Color normalColor = this.getBorderRightColor();
            final int lastX = (startX + totalWidth) - 1;
            final int width = bright;
            final int widthBy2 = width / 2;
            final int horizMid = lastX - widthBy2;
            final Function<Integer, Integer> xComputer = i -> lastX - i;
            bPainter.drawVertBorder(borderStyle, normalColor, width, widthBy2, horizMid, xComputer, false);
          }
          if (bbottom > 0) {
            final int borderStyle = borderInfo == null ? HtmlValues.BORDER_STYLE_SOLID : borderInfo.bottomStyle;
            final Color normalColor = this.getBorderBottomColor();
            final int width = bbottom;
            final int lastY = (startY + totalHeight) - 1;
            final int widthBy2 = width / 2;
            final int vertMid = lastY - widthBy2;
            final Function<Integer, Integer> yComputer = i -> lastY - i;
            bPainter.drawHorizBorder(borderStyle, normalColor, width, widthBy2, vertMid, yComputer, false);
          }
          if (bleft > 0) {
            final int borderStyle = borderInfo == null ? HtmlValues.BORDER_STYLE_SOLID : borderInfo.leftStyle;
            final Color normalColor = this.getBorderLeftColor();
            final int width = bleft;
            final int widthBy2 = width / 2;
            final int horizMid = startX + widthBy2;
            final Function<Integer, Integer> xComputer = i -> startX + i;
            bPainter.drawVertBorder(borderStyle, normalColor, width, widthBy2, horizMid, xComputer, true);
          }
        }
      }
    }
  }

  protected boolean deferOutlinePaint() {
    return false;
  }

  protected void paintOutline(final Graphics g) {
    final OutlineInfo oinfo = this.outlineInfo;
    if (oinfo == null || !oinfo.isVisible()) {
      return;
    }
    final ModelNode node = this.modelNode;
    final RenderState rs = node == null ? null : node.getRenderState();
    if (rs != null && rs.getVisibility() != RenderState.VISIBILITY_VISIBLE) {
      return;
    }
    int totalWidth = this.width;
    int totalHeight = this.height;
    int startX = 0;
    int startY = 0;
    final Insets marginInsets = this.marginInsets;
    if (marginInsets != null) {
      totalWidth -= (marginInsets.left + marginInsets.right);
      totalHeight -= (marginInsets.top + marginInsets.bottom);
      startX += marginInsets.left;
      startY += marginInsets.top;
    }
    paintOutlineRect(g, oinfo, startX, startY, totalWidth, totalHeight);
  }

  static void paintOutlineRect(final Graphics g, final OutlineInfo outlineInfo, final int borderBoxX, final int borderBoxY,
      final int borderBoxWidth, final int borderBoxHeight) {
    if (outlineInfo == null || !outlineInfo.isVisible()) {
      return;
    }
    final int w = outlineInfo.width;
    final int bw = Math.max(0, borderBoxWidth);
    final int bh = Math.max(0, borderBoxHeight);
    final Rectangle clientRegion = new Rectangle(borderBoxX, borderBoxY, bw, bh);
    final Rectangle clipBounds = g.getClipBounds();
    if (clipBounds != null && clientRegion.contains(clipBounds)) {
      return;
    }
    final int oStartX = borderBoxX - w;
    final int oStartY = borderBoxY - w;
    final int oTotalW = bw + (2 * w);
    final int oTotalH = bh + (2 * w);
    final Color normalColor = outlineInfo.color;
    final int style = outlineInfo.style;
    final int widthBy2 = w / 2;
    final Color oldColor = g.getColor();
    try {
      final BorderPainter bPainter = new BorderPainter(g, oTotalW, oTotalH, oStartX, oStartY, w, w, w, w);
      final int vertMid = oStartY + widthBy2;
      bPainter.drawHorizBorder(style, normalColor, w, widthBy2, vertMid, i -> oStartY + i, true);
      final int lastX = (oStartX + oTotalW) - 1;
      final int horizMidRight = lastX - widthBy2;
      bPainter.drawVertBorder(style, normalColor, w, widthBy2, horizMidRight, i -> lastX - i, false);
      final int lastY = (oStartY + oTotalH) - 1;
      final int vertMidBottom = lastY - widthBy2;
      bPainter.drawHorizBorder(style, normalColor, w, widthBy2, vertMidBottom, i -> lastY - i, false);
      final int horizMidLeft = oStartX + widthBy2;
      bPainter.drawVertBorder(style, normalColor, w, widthBy2, horizMidLeft, i -> oStartX + i, true);
    } finally {
      g.setColor(oldColor);
    }
  }

  @Override
  public void repaint() {
    final OutlineInfo oinfo = this.outlineInfo;
    if (oinfo != null && oinfo.isVisible()) {
      final int w = oinfo.width;
      int totalWidth = this.width;
      int totalHeight = this.height;
      int startX = 0;
      int startY = 0;
      final Insets marginInsets = this.marginInsets;
      if (marginInsets != null) {
        totalWidth -= (marginInsets.left + marginInsets.right);
        totalHeight -= (marginInsets.top + marginInsets.bottom);
        startX += marginInsets.left;
        startY += marginInsets.top;
      }
      final int ox = startX - w;
      final int oy = startY - w;
      final int ow = Math.max(0, totalWidth) + (2 * w);
      final int oh = Math.max(0, totalHeight) + (2 * w);
      final int rx = Math.min(0, ox);
      final int ry = Math.min(0, oy);
      final int rx2 = Math.max(this.width, ox + ow);
      final int ry2 = Math.max(this.height, oy + oh);
      this.repaint(rx, ry, rx2 - rx, ry2 - ry);
      return;
    }
    super.repaint();
  }

  @Override
  public Rectangle getPaintBounds() {
    final Rectangle vb = this.getVisualBounds();
    final OutlineInfo oinfo = this.outlineInfo;
    if (oinfo == null || !oinfo.isVisible()) {
      return vb;
    }
    final int w = oinfo.width;
    int totalWidth = this.width;
    int totalHeight = this.height;
    int startX = 0;
    int startY = 0;
    final Insets marginInsets = this.marginInsets;
    if (marginInsets != null) {
      totalWidth -= (marginInsets.left + marginInsets.right);
      totalHeight -= (marginInsets.top + marginInsets.bottom);
      startX += marginInsets.left;
      startY += marginInsets.top;
    }
    final int vx = this.getVisualX();
    final int vy = this.getVisualY();
    final int ox = vx + startX - w;
    final int oy = vy + startY - w;
    final int ox2 = ox + Math.max(0, totalWidth) + (2 * w);
    final int oy2 = oy + Math.max(0, totalHeight) + (2 * w);
    final int minX = Math.min(vb.x, ox);
    final int minY = Math.min(vb.y, oy);
    final int maxX = Math.max(vb.x + vb.width, ox2);
    final int maxY = Math.max(vb.y + vb.height, oy2);
    return new Rectangle(minX, minY, Math.max(0, maxX - minX), Math.max(0, maxY - minY));
  }

  final static class BorderPainter {
    final java.awt.Graphics g;
    final int totalWidth, totalHeight;
    final int startX, startY;
    final int bleft, bright, btop, bbottom;

    BorderPainter(final java.awt.Graphics g, final int totalWidth, final int totalHeight, final int startX, final int startY,
        final int btop, final int bbottom,
        final int bleft, final int bright) {
      this.g = g;
      this.totalWidth = totalWidth;
      this.totalHeight = totalHeight;
      this.startX = startX;
      this.startY = startY;
      this.bleft = bleft;
      this.bright = bright;
      this.btop = btop;
      this.bbottom = bbottom;
    }

    void drawVertBorder(final int borderStyle, final Color normalColor, final int width, final int widthBy2, final int horizMid,
        final Function<Integer, Integer> xComputer, final boolean mirror) {
      final Color darkColor = mirror ? normalColor.brighter() : normalColor.darker().darker();
      final Color lightColor = mirror ? normalColor.darker().darker() : normalColor.brighter();

      if (borderStyle == HtmlValues.BORDER_STYLE_DOTTED) {
        g.setColor(normalColor);
        GUITasks.drawDotted(g, horizMid, startY, horizMid, startY + totalHeight, width);
      } else {
        final int widthBy3 = width / 3;
        g.setColor(getInitialBorderColor(borderStyle, normalColor, lightColor, darkColor));
        for (int i = 0; i < width; i++) {
          final int x = xComputer.apply(i);
          final int topOffset = (i * btop) / width;
          final int bottomOffset = (i * bbottom) / width;
          final int y1 = startY + topOffset;
          final int y2 = (startY + totalHeight) - bottomOffset - 1;
          i += drawBorderSlice(borderStyle, darkColor, lightColor, width, widthBy2, widthBy3, i, x, y1, x, y2);
        }
      }
    }

    private void drawHorizBorder(final int borderStyle, final Color normalColor, final int width, final int widthBy2, final int vertMid,
        final Function<Integer, Integer> yComputer, final boolean mirror) {
      final Color darkColor = mirror ? normalColor.brighter() : normalColor.darker().darker();
      final Color lightColor = mirror ? normalColor.darker().darker() : normalColor.brighter();

      if (borderStyle == HtmlValues.BORDER_STYLE_DOTTED) {
        g.setColor(normalColor);
        GUITasks.drawDotted(g, startX, vertMid, startX + totalWidth, vertMid, width);
      } else {
        final int widthBy3 = width / 3;
        g.setColor(getInitialBorderColor(borderStyle, normalColor, lightColor, darkColor));
        for (int i = 0; i < width; i++) {
          final int y = yComputer.apply(i);
          final int leftOffset = (i * bleft) / width;
          final int rightOffset = (i * bright) / width;
          final int x1 = startX + leftOffset;
          final int x2 = (startX + totalWidth) - rightOffset - 1;
          i += drawBorderSlice(borderStyle, darkColor, lightColor, width, widthBy2, widthBy3, i, x1, y, x2, y);
        }
      }
    }

    private int drawBorderSlice(final int borderStyle, final Color darkColor, final Color lightColor, final int width, final int widthBy2,
        final int widthBy3, final int i, final int x, final int y, final int x2, final int y2) {

      int skipAmount = 0;

      if (borderStyle == HtmlValues.BORDER_STYLE_DASHED) {
        GUITasks.drawDashed(g, x, y, x2, y2, 10 + width, 6);
      } else {
        if (i == widthBy2) {
          if (borderStyle == HtmlValues.BORDER_STYLE_GROOVE) {
            g.setColor(darkColor);
          } else if (borderStyle == HtmlValues.BORDER_STYLE_RIDGE) {
            g.setColor(lightColor);
          }
        } else if (i == (widthBy3 - 1)) {
          if (borderStyle == HtmlValues.BORDER_STYLE_DOUBLE) {
            skipAmount = widthBy3;
          }
        }
        g.drawLine(x, y, x2, y2);
      }
      return skipAmount;
    }

    private static Color getInitialBorderColor(final int borderStyle, final Color normalColor, final Color lightColor, final Color darkColor) {
      if (borderStyle == HtmlValues.BORDER_STYLE_INSET) {
        return lightColor;
      } else if (borderStyle == HtmlValues.BORDER_STYLE_OUTSET) {
        return darkColor;
      } else if (borderStyle == HtmlValues.BORDER_STYLE_GROOVE) {
        return lightColor;
      } else if (borderStyle == HtmlValues.BORDER_STYLE_RIDGE) {
        return darkColor;
      } else {
        return normalColor;
      }
    }

  }

  private boolean isCanvasPropagatedBackground(final ModelNode node) {
    if (!(this.container instanceof BaseElementRenderable)) {
      return false;
    }
    if (node instanceof HTMLHtmlElement) {
      return true;
    }
    if ((node instanceof HTMLBodyElement) && (node.getParentModelNode() instanceof HTMLHtmlElement)) {
      final RenderState htmlRs = node.getParentModelNode().getRenderState();
      final BackgroundInfo htmlBg = htmlRs == null ? null : htmlRs.getBackgroundInfo();
      return (htmlBg == null) || ((htmlBg.backgroundColor == null) && (htmlBg.backgroundImage == null));
    }
    return false;
  }

  private static BackgroundInfo resolveBackgroundInfo(final ModelNode node, final RenderState rs) {
    if (node instanceof HTMLDocumentImpl) {
      final HTMLDocumentImpl doc = (HTMLDocumentImpl) node;
      final Element docElement = doc.getDocumentElement();
      final HTMLElementImpl htmlElement = (docElement instanceof HTMLElementImpl) ? (HTMLElementImpl) docElement : null;
      BackgroundInfo binfo = htmlElement == null ? null : htmlElement.getRenderState().getBackgroundInfo();
      if (binfo == null || (binfo.backgroundColor == null && binfo.backgroundImage == null)) {
        Node bodyNode = null;
        if (htmlElement != null) {
          final NodeImpl[] children = htmlElement.getChildrenArray();
          if (children != null) {
            for (final NodeImpl child : children) {
              if (child instanceof HTMLBodyElement) {
                bodyNode = child;
                break;
              }
            }
          }
        }
        if (bodyNode == null) {
          bodyNode = doc.getBody();
        }
        if (bodyNode instanceof HTMLElementImpl) {
          binfo = ((HTMLElementImpl) bodyNode).getRenderState().getBackgroundInfo();
        }
      }
      return binfo;
    }
    return rs == null ? null : rs.getBackgroundInfo();
  }

  static Dimension computeBackgroundImageSize(final BackgroundInfo binfo, final int intrinsicW, final int intrinsicH,
      final int areaW, final int areaH) {
    if ((intrinsicW <= 0) || (intrinsicH <= 0)) {
      return new Dimension(0, 0);
    }
    if ((binfo == null) || ((binfo.backgroundSizeMode == BackgroundInfo.BS_EXPLICIT)
        && (binfo.backgroundSizeWidthType == BackgroundInfo.BS_DIM_AUTO)
        && (binfo.backgroundSizeHeightType == BackgroundInfo.BS_DIM_AUTO))) {
      return new Dimension(intrinsicW, intrinsicH);
    }
    if (binfo.backgroundSizeMode == BackgroundInfo.BS_COVER) {
      if ((areaW <= 0) || (areaH <= 0)) {
        return new Dimension(0, 0);
      }
      final double scale = Math.max((double) areaW / intrinsicW, (double) areaH / intrinsicH);
      final int drawW = (int) Math.round(intrinsicW * scale);
      final int drawH = (int) Math.round(intrinsicH * scale);
      return (drawW <= 0 || drawH <= 0) ? new Dimension(0, 0) : new Dimension(drawW, drawH);
    }
    if (binfo.backgroundSizeMode == BackgroundInfo.BS_CONTAIN) {
      if ((areaW <= 0) || (areaH <= 0)) {
        return new Dimension(0, 0);
      }
      final double scale = Math.min((double) areaW / intrinsicW, (double) areaH / intrinsicH);
      final int drawW = (int) Math.round(intrinsicW * scale);
      final int drawH = (int) Math.round(intrinsicH * scale);
      return (drawW <= 0 || drawH <= 0) ? new Dimension(0, 0) : new Dimension(drawW, drawH);
    }
    final Double targetW = resolveBackgroundSizeAxis(binfo.backgroundSizeWidthType, binfo.backgroundSizeWidth, areaW);
    final Double targetH = resolveBackgroundSizeAxis(binfo.backgroundSizeHeightType, binfo.backgroundSizeHeight, areaH);
    final double resolvedW;
    final double resolvedH;
    if (targetW == null) {
      resolvedH = targetH.doubleValue();
      resolvedW = resolvedH * ((double) intrinsicW / intrinsicH);
    } else if (targetH == null) {
      resolvedW = targetW.doubleValue();
      resolvedH = resolvedW * ((double) intrinsicH / intrinsicW);
    } else {
      resolvedW = targetW.doubleValue();
      resolvedH = targetH.doubleValue();
    }
    final int drawW = (int) Math.round(resolvedW);
    final int drawH = (int) Math.round(resolvedH);
    if ((drawW <= 0) || (drawH <= 0)) {
      return new Dimension(0, 0);
    }
    return new Dimension(drawW, drawH);
  }

  private static Double resolveBackgroundSizeAxis(final int type, final double value, final int areaSize) {
    if (type == BackgroundInfo.BS_DIM_LENGTH) {
      return Double.valueOf(value);
    }
    if (type == BackgroundInfo.BS_DIM_PERCENT) {
      return Double.valueOf((Math.max(0, areaSize) * value) / 100.0);
    }
    return null;
  }

  private static int getImageY(final int totalHeight, final BackgroundInfo binfo, final int h) {
    if (binfo == null) {
      return 0;
    } else {
      if (binfo.backgroundYPositionAbsolute) {
        return binfo.backgroundYPosition;
      } else {
        return (binfo.backgroundYPosition * (totalHeight - h)) / 100;
      }
    }
  }

  private static int getImageX(final int totalWidth, final BackgroundInfo binfo, final int w) {
    if (binfo == null) {
      return 0;
    } else {
      if (binfo.backgroundXPositionAbsolute) {
        return binfo.backgroundXPosition;
      } else {
        return (binfo.backgroundXPosition * (totalWidth - w)) / 100;
      }
    }
  }

  public boolean imageUpdate(final Image img, final int infoflags, final int x, final int y, final int w, final int h) {
    // This is so that a loading image doesn't cause
    // too many repaint events.
    if (((infoflags & ImageObserver.ALLBITS) != 0) || ((infoflags & ImageObserver.FRAMEBITS) != 0)) {
      SwingUtilities.invokeLater(() -> {
        this.repaint();
      });
    }
    return true;
  }

  protected static final int SCROLL_BAR_THICKNESS = 16;

  public @NonNull Insets getBorderInsets() {
    Insets bi = this.borderInsets;
    return bi == null ? RBlockViewport.ZERO_INSETS : borderOverrider.get(bi);
  }

  /**
   * Gets insets of content area. It includes margin, borders, padding and
   * scrollbars.
   */
  public @NonNull Insets getInsets(final boolean hscroll, final boolean vscroll) {
    return getInsets(hscroll, vscroll, true, true, true);
  }

  /**
   * Gets insets of content area. It includes margin, borders, and scrollbars
   * but excludes padding.
   */
  public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
    return getInsets(hscroll, vscroll, true, true, false);
  }

  public Insets getInsetsMarginPadding() {
    return getInsets(false, false, true, false, true);
  }

  public Insets getInsetsPadding(final boolean hscroll, final boolean vscroll) {
    return getInsets(hscroll, vscroll, false, false, true);
  }

  // TODO: This method could be inlined manually for performance
  private @NonNull Insets getInsets(final boolean hscroll, final boolean vscroll,
      final boolean includeMI, final boolean includeBI, final boolean includePI) {
    final Insets mi = this.marginInsets;
    final Insets bi = this.borderInsets;
    final Insets pi = this.paddingInsets;
    int top = 0;
    int bottom = 0;
    int left = 0;
    int right = 0;
    if (includeMI && (mi != null)) {
      top += mi.top;
      left += mi.left;
      bottom += mi.bottom;
      right += mi.right;
    }
    if (includeBI && (bi != null)) {
      top += bi.top;
      left += bi.left;
      bottom += bi.bottom;
      right += bi.right;
    }
    if (includePI && (pi != null)) {
      top += pi.top;
      left += pi.left;
      bottom += pi.bottom;
      right += pi.right;
    }
    if (hscroll) {
      bottom += SCROLL_BAR_THICKNESS;
    }
    if (vscroll) {
      right += SCROLL_BAR_THICKNESS;
    }
    return new Insets(top, left, bottom, right);
  }

  protected final void sendDelayedPairsToParent() {
    // Ensures that parent has all the components
    // below this renderer node. (Parent expected to have removed them).
    final Collection<DelayedPair> gc = this.delayedPairs;
    if (gc != null) {
      final RenderableContainer rc = this.getEffectiveParentContainer();
      final Iterator<DelayedPair> i = gc.iterator();
      while (i.hasNext()) {
        final DelayedPair pair = i.next();
        if (pair.containingBlock != this) {
          rc.addDelayedPair(pair);
        }
      }
    }
  }

  final void drainDelayedPairsForSelf(final java.util.function.Consumer<DelayedPair> importer) {
    final Collection<DelayedPair> gc = this.delayedPairs;
    if ((gc == null) || gc.isEmpty()) {
      return;
    }
    final java.util.List<DelayedPair> initial = new java.util.ArrayList<>(gc);
    gc.clear();
    final java.util.List<DelayedPair> remaining = new java.util.ArrayList<>();
    drainDelayedPairsList(initial, remaining, importer);
    for (final DelayedPair p : remaining) {
      this.addDelayedPair(p);
    }
  }

  private void drainDelayedPairsList(final java.util.List<DelayedPair> batch,
      final java.util.List<DelayedPair> remaining,
      final java.util.function.Consumer<DelayedPair> importer) {
    for (final DelayedPair pair : batch) {
      if (pair.containingBlock == this) {
        importer.accept(pair);
        final Collection<DelayedPair> gc = this.delayedPairs;
        if ((gc != null) && !gc.isEmpty()) {
          final java.util.List<DelayedPair> emitted = new java.util.ArrayList<>(gc);
          gc.clear();
          drainDelayedPairsList(emitted, remaining, importer);
        }
      } else {
        remaining.add(pair);
      }
    }
  }

  public final void clearDelayedPairs() {
    final Collection<DelayedPair> gc = this.delayedPairs;
    if (gc != null) {
      gc.clear();
    }
  }

  public final Collection<DelayedPair> getDelayedPairs() {
    return this.delayedPairs;
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.renderer.RenderableContainer#add(java.awt.Component)
   */
  public void addDelayedPair(final DelayedPair pair) {
    // Expected to be called in GUI thread.
    // Adds only in local collection.
    // Does not remove from parent.
    // Sending components to parent is done
    // by sendDelayedPairsToParent().
    LinkedList<DelayedPair> gc = (LinkedList<DelayedPair>) this.delayedPairs;
    if (gc == null) {
      gc = new LinkedList<>();
      this.delayedPairs = gc;
    } else {
      final ListIterator<DelayedPair> it = gc.listIterator();
      while (it.hasNext()) {
        final DelayedPair existing = it.next();
        if ((existing.child == pair.child) && (existing.isStackingDelegation == pair.isStackingDelegation)) {
          it.set(pair);
          return;
        }
      }
    }
    gc.add(pair);
  }

  void addDelayedPairFirst(final DelayedPair pair) {
    LinkedList<DelayedPair> gc = (LinkedList<DelayedPair>) this.delayedPairs;
    if (gc == null) {
      gc = new LinkedList<>();
      this.delayedPairs = gc;
    } else {
      final ListIterator<DelayedPair> it = gc.listIterator();
      while (it.hasNext()) {
        final DelayedPair existing = it.next();
        if ((existing.child == pair.child) && (existing.isStackingDelegation == pair.isStackingDelegation)) {
          it.remove();
        }
      }
    }
    gc.addFirst(pair);
  }

  public RenderableContainer getParentContainer() {
    return this.container;
  }

  @Override
  public RenderableContainer getEffectiveParentContainer() {
    return this.deferredParentContainer != null ? this.deferredParentContainer : this.container;
  }

  public boolean isContainedByNode() {
    return true;
  }

  public int getCollapsibleMarginBottom() {
    if (this.isMarginBoundary()) {
      return 0;
    }
    final Insets paddingInsets = this.paddingInsets;
    if ((paddingInsets != null) && (paddingInsets.bottom > 0)) {
      return 0;
    }
    final Insets borderInsets = this.borderInsets;
    if ((borderInsets != null) && (borderInsets.bottom > 0)) {
      return 0;
    }
    return this.getMarginBottom();
  }

  protected boolean isMarginBoundary() {
    final boolean nonVisibleX = (this.overflowX != RenderState.OVERFLOW_VISIBLE)
        && (this.overflowX != RenderState.OVERFLOW_NONE);
    final boolean nonVisibleY = (this.overflowY != RenderState.OVERFLOW_VISIBLE)
        && (this.overflowY != RenderState.OVERFLOW_NONE);
    if (nonVisibleX || nonVisibleY || (this.modelNode instanceof HTMLDocumentImpl)
        || (this.modelNode instanceof HTMLHtmlElement)) {
      return true;
    }
    final RenderState rs = this.modelNode == null ? null : this.modelNode.getRenderState();
    if (rs != null) {
      if (rs.getFloat() != RenderState.FLOAT_NONE) {
        return true;
      }
      final int pos = rs.getPosition();
      if ((pos == RenderState.POSITION_ABSOLUTE) || (pos == RenderState.POSITION_FIXED)) {
        return true;
      }
      final int display = rs.getDisplay();
      if ((display == RenderState.DISPLAY_FLOW_ROOT)
          || (display == RenderState.DISPLAY_INLINE_BLOCK)
          || (display == RenderState.DISPLAY_INLINE_TABLE)
          || (display == RenderState.DISPLAY_TABLE_CELL)
          || (display == RenderState.DISPLAY_TABLE_CAPTION)
          || (display == RenderState.DISPLAY_FLEX)
          || (display == RenderState.DISPLAY_INLINE_FLEX)) {
        return true;
      }
    }
    return false;
  }

  public int getCollapsibleMarginTop() {
    if (this.isMarginBoundary()) {
      return 0;
    }
    final Insets paddingInsets = this.paddingInsets;
    if ((paddingInsets != null) && (paddingInsets.top > 0)) {
      return 0;
    }
    final Insets borderInsets = this.borderInsets;
    if ((borderInsets != null) && (borderInsets.top > 0)) {
      return 0;
    }
    return this.getMarginTop();
  }

  public int getMarginBottom() {
    final Insets marginInsets = this.marginInsets;
    return marginInsets == null ? 0 : marginInsets.bottom;
  }

  public int getMarginLeft() {
    final Insets marginInsets = this.marginInsets;
    return marginInsets == null ? 0 : marginInsets.left;
  }

  public int getMarginRight() {
    final Insets marginInsets = this.marginInsets;
    return marginInsets == null ? 0 : marginInsets.right;
  }

  public int getMarginTop() {
    final Insets marginInsets = this.marginInsets;
    return marginInsets == null ? 0 : marginInsets.top;
  }


  @Override
  public void invalidateRenderStyle() {
    applyLook();
  }

  Integer getFlexFirstBaselineOffset() {
    return null;
  }

  public Point translateDescendentPoint(BoundableRenderable descendent, int px, int py) {
    final Point p = descendent.getOriginRelativeTo(this);
    p.translate(px, py);
    return p;

    /* The following is the original implementation. It should be equivalent to the above */
    /*
    while (descendent != this) {
      if (descendent == null) {
        // throw new IllegalStateException("Not descendent");
        System.err.println("Descendant not found!");
        return new java.awt.Point(x, y);
      }
      x += descendent.getVisualX();
      y += descendent.getVisualY();
      // Coordinates are always relative to actual parent?
      descendent = descendent.getParent();
    }
    return new java.awt.Point(x, y);
    */
  }

  public final boolean isOverflowVisibleX() {
    return isOverflowVisible(this.overflowX);
  }

  public final boolean isOverflowVisibleY() {
    return isOverflowVisible(this.overflowY);
  }

  static boolean isOverflowVisible(final int overflow) {
    return (overflow == RenderState.OVERFLOW_NONE) || (overflow == RenderState.OVERFLOW_VISIBLE);
  }

  /**
   * @return {@code true} if descendants must be clipped to the padding box,
   *         i.e. overflow is not visible on some axis or a scrollbar is shown.
   */
  final boolean clipsOverflow(final boolean hscroll, final boolean vscroll) {
    return !this.isOverflowVisibleX() || !this.isOverflowVisibleY() || hscroll || vscroll;
  }

  /**
   * @return the padding-box rectangle (inside margin, border and any
   *         scrollbars) used for overflow clipping, in this element's
   *         coordinate space.
   */
  final Rectangle getOverflowClipRect(final boolean hscroll, final boolean vscroll) {
    final Insets insets = this.getInsetsMarginBorder(hscroll, vscroll);
    return new Rectangle(insets.left, insets.top,
        Math.max(0, this.width - insets.left - insets.right),
        Math.max(0, this.height - insets.top - insets.bottom));
  }

  /**
   * @return a graphics context clipped to {@code clip} that keeps the
   *         coordinate space of {@code g}. Callers must dispose it.
   */
  static Graphics createClippedGraphics(final Graphics g, final Rectangle clip) {
    final Graphics clipped = g.create(clip.x, clip.y, clip.width, clip.height);
    clipped.translate(-clip.x, -clip.y);
    return clipped;
  }

  @Override
  public Rectangle getClipBounds() {
    final boolean hscroll = this.hasHScrollBar();
    final boolean vscroll = this.hasVScrollBar();
    return this.clipsOverflow(hscroll, vscroll) ? this.getOverflowClipRect(hscroll, vscroll) : null;
  }

  @Override
  public Rectangle getClipBoundsWithoutInsets() {
    return this.getClipBounds();
  }

  // Used for relative positioning
  protected int relativeOffsetX = 0;
  protected int relativeOffsetY = 0;

  static Point computeRelativeOffset(final RenderState rs, final int containerWidth, final int containerHeight) {
    final String leftText = rs.getLeft();
    final String topText = rs.getTop();

    int left = 0;

    if (leftText != null && (!"auto".equals(leftText))) {
      left = HtmlValues.getPixelSize(leftText, rs, 0, containerWidth);
    } else {
      final String rightText = rs.getRight();
      if (rightText != null) {
        final int right = HtmlValues.getPixelSize(rightText, rs, 0, containerWidth);
        left = -right;
        // If right==0 and renderable.width is larger than the parent's width,
        // the expected behavior is for newLeft to be negative.
      }
    }

    int top = 0;

    if (topText != null && (!"auto".equals(topText))) {
      top = HtmlValues.getPixelSize(topText, rs, top, containerHeight);
    } else {
      final String bottomText = rs.getBottom();
      if (bottomText != null) {
        final int bottom = HtmlValues.getPixelSize(bottomText, rs, 0, containerHeight);
        top = -bottom;
      }
    }
    return new Point(left, top);
  }

  private void setupRelativePosition(final RenderState rs, final int containerWidth, final int containerHeight) {
    final int pos = rs != null ? rs.getPosition() : RenderState.POSITION_STATIC;
    if (pos == RenderState.POSITION_RELATIVE) {
      final Point rel = computeRelativeOffset(rs, containerWidth, containerHeight);
      this.relativeOffsetX = rel.x;
      this.relativeOffsetY = rel.y;
    } else if (pos == RenderState.POSITION_STICKY) {
      this.relativeOffsetX = 0;
      this.relativeOffsetY = 0;
      final Insets selfMargin = this.marginInsets != null ? this.marginInsets : RBlockViewport.ZERO_INSETS;
      final Point offset = computeStickyOffset(this, selfMargin, rs, this.container);
      this.relativeOffsetX = offset.x;
      this.relativeOffsetY = offset.y;
    } else {
      this.relativeOffsetX = 0;
      this.relativeOffsetY = 0;
    }
  }

  private static Integer parseStickyInset(final String spec, final RenderState rs, final int refSize) {
    if ((spec == null) || spec.isEmpty() || "auto".equalsIgnoreCase(spec)) {
      return null;
    }
    final int val = HtmlValues.getPixelSize(spec, rs, Integer.MIN_VALUE, refSize);
    return val == Integer.MIN_VALUE ? null : Integer.valueOf(val);
  }

  private static RenderableContainer findStickyScrollContainer(final RenderableContainer startContainer) {
    RenderableContainer c = startContainer;
    while (c != null) {
      if (c instanceof RBlock) {
        final RBlock rb = (RBlock) c;
        if (!rb.isOverflowVisibleX() || !rb.isOverflowVisibleY() || !(rb.getParentContainer() instanceof Renderable)) {
          return rb;
        }
      } else if (c instanceof RFlex) {
        final RFlex rf = (RFlex) c;
        if (!rf.isOverflowVisibleX() || !rf.isOverflowVisibleY()) {
          return rf;
        }
      }
      c = c.getParentContainer();
    }
    return null;
  }

  private static boolean isRenderDescendantOf(final BoundableRenderable node, final RCollection ancestor) {
    RCollection cur = node.getParent();
    while (cur != null) {
      if (cur == ancestor) {
        return true;
      }
      cur = cur.getParent();
    }
    return false;
  }

  static Point computeStickyOffset(final BoundableRenderable self, final Insets selfMargin,
      final RenderState rs, final RenderableContainer containingBlock) {
    if (rs == null || containingBlock == null) {
      return new Point(0, 0);
    }
    final RenderableContainer scrollAncestor = findStickyScrollContainer(containingBlock);
    if (!(scrollAncestor instanceof RCollection)) {
      return new Point(0, 0);
    }
    final RCollection scrollCol = (RCollection) scrollAncestor;
    if (!isRenderDescendantOf(self, scrollCol)) {
      return new Point(0, 0);
    }
    if ((containingBlock != scrollAncestor) && (containingBlock instanceof BoundableRenderable)
        && !isRenderDescendantOf((BoundableRenderable) containingBlock, scrollCol)) {
      return new Point(0, 0);
    }

    final int spW = Math.max(0, scrollAncestor.getInnerWidth());
    final int spH = Math.max(0, scrollAncestor.getInnerHeight());
    final Insets sMB = scrollAncestor.getInsetsMarginBorder(false, false);

    final Point flowInS = self.getOriginRelativeTo(scrollCol);
    flowInS.translate(-sMB.left, -sMB.top);

    final int cbMinX;
    final int cbMinY;
    final int cbMaxX;
    final int cbMaxY;
    if (containingBlock == scrollAncestor) {
      if (scrollAncestor instanceof RBlock) {
        final RBlock sBlock = (RBlock) scrollAncestor;
        final Insets pad = sBlock.paddingInsets != null ? sBlock.paddingInsets : RBlockViewport.ZERO_INSETS;
        final int vpX = sBlock.bodyLayout.getX() - sMB.left;
        final int vpY = sBlock.bodyLayout.getY() - sMB.top;
        cbMinX = vpX + pad.left;
        cbMinY = vpY + pad.top;
        cbMaxX = vpX + Math.max(spW, sBlock.bodyLayout.getWidth()) - pad.right;
        cbMaxY = vpY + Math.max(spH, sBlock.bodyLayout.getHeight()) - pad.bottom;
      } else if (scrollAncestor instanceof RFlex) {
        final RFlex sFlex = (RFlex) scrollAncestor;
        final Insets pad = sFlex.paddingInsets != null ? sFlex.paddingInsets : RBlockViewport.ZERO_INSETS;
        final Point co = sFlex.getScrollContentOrigin();
        final int vpX = co.x - sMB.left;
        final int vpY = co.y - sMB.top;
        cbMinX = vpX + pad.left;
        cbMinY = vpY + pad.top;
        cbMaxX = vpX + Math.max(spW, sFlex.getContentWidth()) - pad.right;
        cbMaxY = vpY + Math.max(spH, sFlex.getContentHeight()) - pad.bottom;
      } else {
        cbMinX = 0;
        cbMinY = 0;
        cbMaxX = spW;
        cbMaxY = spH;
      }
    } else if (containingBlock instanceof RCollection) {
      final Point cbPos = containingBlock.getOriginRelativeTo(scrollCol);
      cbPos.translate(-sMB.left, -sMB.top);
      final Insets cbIns = containingBlock.getInsets(containingBlock.hasHScrollBar(), containingBlock.hasVScrollBar());
      cbMinX = cbPos.x + cbIns.left;
      cbMinY = cbPos.y + cbIns.top;
      cbMaxX = cbPos.x + containingBlock.getWidth() - cbIns.right;
      cbMaxY = cbPos.y + containingBlock.getHeight() - cbIns.bottom;
    } else {
      return new Point(0, 0);
    }

    final int miTop = selfMargin != null ? selfMargin.top : 0;
    final int miLeft = selfMargin != null ? selfMargin.left : 0;
    final int miBottom = selfMargin != null ? selfMargin.bottom : 0;
    final int miRight = selfMargin != null ? selfMargin.right : 0;

    final int marginTop = flowInS.y;
    final int marginBottom = flowInS.y + self.getHeight();
    final int marginLeft = flowInS.x;
    final int marginRight = flowInS.x + self.getWidth();

    final int borderTop = marginTop + miTop;
    final int borderBottom = marginBottom - miBottom;
    final int borderLeft = marginLeft + miLeft;
    final int borderRight = marginRight - miRight;

    final Integer topVal = parseStickyInset(rs.getTop(), rs, spH);
    final Integer bottomVal = parseStickyInset(rs.getBottom(), rs, spH);
    final Integer leftVal = parseStickyInset(rs.getLeft(), rs, spW);
    final Integer rightVal = parseStickyInset(rs.getRight(), rs, spW);

    int dy = 0;
    if ((topVal != null) && (borderTop < topVal.intValue())) {
      dy = Math.min(topVal.intValue() - borderTop, Math.max(0, cbMaxY - marginBottom));
    } else if ((bottomVal != null) && (borderBottom > (spH - bottomVal.intValue()))) {
      dy = Math.max((spH - bottomVal.intValue()) - borderBottom, Math.min(0, cbMinY - marginTop));
    }

    int dx = 0;
    if ((leftVal != null) && (borderLeft < leftVal.intValue())) {
      dx = Math.min(leftVal.intValue() - borderLeft, Math.max(0, cbMaxX - marginRight));
    } else if ((rightVal != null) && (borderRight > (spW - rightVal.intValue()))) {
      dx = Math.max((spW - rightVal.intValue()) - borderRight, Math.min(0, cbMinX - marginLeft));
    }

    return new Point(dx, dy);
  }

  static void updateStickyDescendants(final RCollection root) {
    if (root == null) {
      return;
    }
    final Iterator<? extends Renderable> it = root.getRenderables(false);
    if (it == null) {
      return;
    }
    while (it.hasNext()) {
      final Renderable r = it.next();
      final Renderable unwrapped = (r instanceof PositionedRenderable) ? ((PositionedRenderable) r).renderable : r;
      if (unwrapped instanceof TranslatedRenderable) {
        continue;
      }
      if (unwrapped instanceof RPositionedInline) {
        final RPositionedInline pi = (RPositionedInline) unwrapped;
        final ModelNode mn = pi.getModelNode();
        final RenderState rs = mn != null ? mn.getRenderState() : null;
        if ((rs != null) && (rs.getPosition() == RenderState.POSITION_STICKY)) {
          pi.updateStickyOffset();
        }
        updateStickyDescendants(pi);
      } else if (unwrapped instanceof BaseElementRenderable) {
        final BaseElementRenderable ber = (BaseElementRenderable) unwrapped;
        final ModelNode mn = ber.getModelNode();
        final RenderState rs = mn != null ? mn.getRenderState() : null;
        if ((rs != null) && (rs.getPosition() == RenderState.POSITION_STICKY)) {
          ber.setupRelativePosition(ber.getParentContainer());
        }
        updateStickyDescendants(ber);
      } else if (unwrapped instanceof RCollection) {
        updateStickyDescendants((RCollection) unwrapped);
      }
    }
  }

  @Override
  public int getVisualX() {
    return super.getVisualX() + relativeOffsetX;
  }

  @Override
  public int getVisualY() {
    return super.getVisualY() + relativeOffsetY;
  }

  public void setupRelativePosition(final RenderableContainer container) {
    final RenderableContainer eff = container != null ? container : this.container;
    setupRelativePosition(getModelNode().getRenderState(), eff.getInnerMostWidth(), eff.getInnerMostHeight());
  }


  @Override
  public boolean isReadyToPaint() {
    final boolean superReady = super.isReadyToPaint();
    if (!superReady) {
      return false;
    }

    if (this.lastBackgroundImageUri != null) {
      return this.backgroundImage != null || backgroundImageError;
    }
    final ModelNode node = this.modelNode;
    final RenderState rs = node.getRenderState();
    final BackgroundInfo binfo = this.isCanvasPropagatedBackground(node) ? null : resolveBackgroundInfo(node, rs);
    if (binfo != null && binfo.backgroundImage != null) {
      return this.backgroundImage != null || backgroundImageError;
    } else {
      return true;
    }
  }
}