/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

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

import java.awt.FontMetrics;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;

import org.lobobrowser.html.HtmlObject;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.DocumentFragmentImpl;
import org.lobobrowser.html.domimpl.HTMLBaseInputElement;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLImageElementImpl;
import org.lobobrowser.html.domimpl.HTMLTableElementImpl;
import org.lobobrowser.html.domimpl.ImageListener;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.TextImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.style.BorderInfo;
import org.lobobrowser.html.style.HtmlInsets;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.html.style.RenderThreadState;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Node;

import cz.vutbr.web.css.CSSProperty;

/**
 * Memoized bottom-up calculator for CSS {@code min-content} and {@code max-content} widths.
 */
final class IntrinsicWidthCalculator {
  static int computeCountForTest = 0;

  private IntrinsicWidthCalculator() {
  }

  private static final class CachedIntrinsicWidths {
    final int nodeVersion;
    final int docGlobalVersion;
    final RenderState renderState;
    final boolean scriptingEnabled;
    final IntrinsicWidths widths;

    CachedIntrinsicWidths(final int nodeVersion, final int docGlobalVersion,
        final RenderState renderState, final boolean scriptingEnabled, final IntrinsicWidths widths) {
      this.nodeVersion = nodeVersion;
      this.docGlobalVersion = docGlobalVersion;
      this.renderState = renderState;
      this.scriptingEnabled = scriptingEnabled;
      this.widths = widths;
    }

    boolean matches(final int nodeVersion, final int docGlobalVersion,
        final RenderState renderState, final boolean scriptingEnabled) {
      return (this.nodeVersion == nodeVersion)
          && (this.docGlobalVersion == docGlobalVersion)
          && (this.renderState == renderState)
          && (this.scriptingEnabled == scriptingEnabled);
    }
  }

  static IntrinsicWidths computeContentIntrinsicWidths(final NodeImpl node,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext) {
    if (node == null) {
      return IntrinsicWidths.ZERO;
    }
    final RenderThreadState state = RenderThreadState.getState();
    final boolean prevOverrideNoWrap = state.overrideNoWrap;
    state.overrideNoWrap = false;
    try {
      return computeContentIntrinsicWidthsInternal(node, ownerContainer, ucontext, rcontext, frameContext);
    } finally {
      state.overrideNoWrap = prevOverrideNoWrap;
    }
  }

  private static IntrinsicWidths computeContentIntrinsicWidthsInternal(final NodeImpl node,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext) {
    final HTMLDocumentImpl doc = resolveDocument(node);
    final int docGlobalVersion = doc != null ? doc.getGlobalLayoutVersion() : 0;
    final int nodeVersion = node.getLayoutVersion();
    final RenderState rs = node.getRenderState();
    final boolean scriptingEnabled = ucontext != null && ucontext.isScriptingEnabled();

    final Object existingCache = node.getIntrinsicSizeCache();
    if (existingCache instanceof CachedIntrinsicWidths) {
      final CachedIntrinsicWidths cached = (CachedIntrinsicWidths) existingCache;
      if (cached.matches(nodeVersion, docGlobalVersion, rs, scriptingEnabled)) {
        return cached.widths;
      }
    }

    computeCountForTest++;
    final IntrinsicWidths result = computeContentIntrinsicWidthsUncached(
        node, ownerContainer, ucontext, rcontext, frameContext, rs, scriptingEnabled);
    node.setIntrinsicSizeCache(
        new CachedIntrinsicWidths(nodeVersion, docGlobalVersion, rs, scriptingEnabled, result));
    return result;
  }

  private static HTMLDocumentImpl resolveDocument(NodeImpl node) {
    while (node != null) {
      if (node instanceof HTMLDocumentImpl) {
        return (HTMLDocumentImpl) node;
      }
      final Object owner = node.getOwnerDocument();
      if (owner instanceof HTMLDocumentImpl) {
        return (HTMLDocumentImpl) owner;
      }
      final ModelNode parent = node.getParentModelNode();
      node = (parent instanceof NodeImpl) ? (NodeImpl) parent : null;
    }
    return null;
  }

  private static IntrinsicWidths computeContentIntrinsicWidthsUncached(final NodeImpl node,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final RenderState rs,
      final boolean scriptingEnabled) {
    final int display = rs != null ? rs.getDisplay() : RenderState.DISPLAY_BLOCK;
    if ((display == RenderState.DISPLAY_FLEX) || (display == RenderState.DISPLAY_INLINE_FLEX)) {
      return computeFlexContentWidths(node, ownerContainer, ucontext, rcontext, frameContext, rs);
    }
    if ((display == RenderState.DISPLAY_TABLE) || (display == RenderState.DISPLAY_INLINE_TABLE)) {
      return computeTableContentWidths(node, ownerContainer, ucontext, rcontext, frameContext);
    }
    final int containerWs = rs != null ? rs.getWhiteSpace() : RenderState.WS_NORMAL;
    final LineAccumulator acc = new LineAccumulator(rs);
    walkBlockChildren(node, ownerContainer, false, containerWs, acc, ucontext, rcontext, frameContext, scriptingEnabled);
    return acc.finish();
  }

  private static void walkBlockChildren(final NodeImpl node,
      final RenderableContainer ownerContainer,
      final boolean insidePositionedInline,
      final int enclosingWhiteSpace,
      final LineAccumulator acc,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final boolean scriptingEnabled) {
    final NodeImpl[] children = RBlockViewport.getAllNodeChildren(node);
    if (children == null) {
      return;
    }
    for (final NodeImpl child : children) {
      final short nodeType = child.getNodeType();
      if (nodeType == Node.TEXT_NODE) {
        acc.addText(child);
      } else if (nodeType == Node.DOCUMENT_FRAGMENT_NODE) {
        walkBlockChildren(child, ownerContainer, insidePositionedInline, enclosingWhiteSpace, acc,
            ucontext, rcontext, frameContext, scriptingEnabled);
      } else if ((nodeType == Node.ELEMENT_NODE) && (child instanceof HTMLElementImpl)) {
        processBlockElementChild((HTMLElementImpl) child, ownerContainer, insidePositionedInline,
            enclosingWhiteSpace, acc, ucontext, rcontext, frameContext, scriptingEnabled);
      }
    }
  }

  private static void processBlockElementChild(final HTMLElementImpl el,
      final RenderableContainer ownerContainer,
      final boolean insidePositionedInline,
      final int enclosingWhiteSpace,
      final LineAccumulator acc,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final boolean scriptingEnabled) {
    final String upperTag = el.getNodeName().toUpperCase();
    if ("BR".equals(upperTag)) {
      acc.flushLine(LineBreak.getBreakType(el.getAttribute("clear")));
      return;
    }
    if ("NOSCRIPT".equals(upperTag)) {
      if (!scriptingEnabled) {
        walkInlineMarkup(el, ownerContainer, insidePositionedInline, acc,
            ucontext, rcontext, frameContext, scriptingEnabled);
      }
      return;
    }
    if (RBlockViewport.isNonRenderedTag(upperTag, ucontext)) {
      return;
    }

    if (RBlockViewport.isReplacedWidgetTag(upperTag)) {
      processReplacedWidgetInBlock(el, upperTag, ownerContainer, insidePositionedInline,
          enclosingWhiteSpace, acc, ucontext, rcontext, frameContext, scriptingEnabled);
      return;
    }

    final RenderState rs = el.getRenderState();
    int display = rs.getDisplay();
    if ((display == RenderState.DISPLAY_NONE)
        || (display == RenderState.DISPLAY_TABLE_COLUMN)
        || (display == RenderState.DISPLAY_TABLE_COLUMN_GROUP)) {
      return;
    }
    final int position = rs.getPosition();
    if ((position == RenderState.POSITION_ABSOLUTE) || (position == RenderState.POSITION_FIXED)) {
      return;
    }

    final int floatVal = resolveFloat(el, rs, el instanceof HTMLTableElementImpl);
    if (floatVal != RenderState.FLOAT_NONE) {
      final int effDisplay = blockifyDisplay(display);
      final IntrinsicWidths contentIW = computeContentWidthsForDisplay(
          el, effDisplay, ownerContainer, ucontext, rcontext, frameContext);
      final IntrinsicWidths outerIW = applyElementBoxSizing(
          el, contentIW, isTableDisplay(effDisplay), false);
      acc.addFloat(outerIW, floatVal == RenderState.FLOAT_LEFT, rs.getClear());
      return;
    }

    switch (display) {
    case RenderState.DISPLAY_BLOCK:
    case RenderState.DISPLAY_FLOW_ROOT:
    case RenderState.DISPLAY_LIST_ITEM:
    case RenderState.DISPLAY_TABLE_CAPTION:
    case RenderState.DISPLAY_TABLE:
    case RenderState.DISPLAY_FLEX: {
      final IntrinsicWidths contentIW = computeContentWidthsForDisplay(
          el, display, ownerContainer, ucontext, rcontext, frameContext);
      final IntrinsicWidths outerIW = applyElementBoxSizing(
          el, contentIW, isTableDisplay(display), false);
      acc.addBlockChild(outerIW, rs.getClear());
      break;
    }
    case RenderState.DISPLAY_INLINE_BLOCK:
    case RenderState.DISPLAY_INLINE_TABLE:
    case RenderState.DISPLAY_INLINE_FLEX: {
      final IntrinsicWidths contentIW = computeContentWidthsForDisplay(
          el, display, ownerContainer, ucontext, rcontext, frameContext);
      final IntrinsicWidths outerIW = applyElementBoxSizing(
          el, contentIW, isTableDisplay(display), false);
      acc.addInlineAtomic(outerIW, enclosingWhiteSpace);
      break;
    }
    default:
      walkInlineMarkup(el, ownerContainer, insidePositionedInline, acc,
          ucontext, rcontext, frameContext, scriptingEnabled);
      break;
    }
  }

  private static void processReplacedWidgetInBlock(final HTMLElementImpl el,
      final String upperTag,
      final RenderableContainer ownerContainer,
      final boolean insidePositionedInline,
      final int enclosingWhiteSpace,
      final LineAccumulator acc,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final boolean scriptingEnabled) {
    final JStyleProperties style = el.getCurrentStyle();
    final String displayStr = style.getDisplay();
    boolean isBlockDisplay = "HR".equals(upperTag);
    if (displayStr != null) {
      if ("none".equalsIgnoreCase(displayStr)) {
        if (!"IFRAME".equals(upperTag)) {
          return;
        }
      } else if ("block".equalsIgnoreCase(displayStr) || "flow-root".equalsIgnoreCase(displayStr)) {
        isBlockDisplay = true;
      } else if ("inline".equalsIgnoreCase(displayStr) || "inline-block".equalsIgnoreCase(displayStr)) {
        isBlockDisplay = false;
      }
    }

    final RenderState rs = el.getRenderState();
    final int position = rs.getPosition();
    if ((position == RenderState.POSITION_ABSOLUTE) || (position == RenderState.POSITION_FIXED)) {
      return;
    }

    if ("OBJECT".equals(upperTag)) {
      final HtmlObject ho = rcontext != null ? rcontext.getHtmlObject(el) : null;
      if (ho == null) {
        walkInlineMarkup(el, ownerContainer, insidePositionedInline, acc,
            ucontext, rcontext, frameContext, scriptingEnabled);
        return;
      }
    } else if ("APPLET".equals(upperTag) || "EMBED".equals(upperTag)) {
      if ((rcontext == null) || (rcontext.getHtmlObject(el) == null)) {
        return;
      }
    }

    final int outerW = measureReplacedWidgetOuterWidth(
        el, upperTag, ownerContainer, insidePositionedInline, ucontext, rcontext, frameContext, false);
    final IntrinsicWidths outerIW = new IntrinsicWidths(outerW, outerW);

    final boolean usesAlignAttr = !"HR".equals(upperTag) && !"CANVAS".equals(upperTag) && !"SVG".equals(upperTag);
    final int floatVal = resolveFloat(el, rs, usesAlignAttr);
    if (floatVal != RenderState.FLOAT_NONE) {
      acc.addFloat(outerIW, floatVal == RenderState.FLOAT_LEFT, rs.getClear());
    } else if (isBlockDisplay) {
      acc.addBlockChild(outerIW, rs.getClear());
    } else {
      acc.addInlineAtomic(outerIW, enclosingWhiteSpace);
    }
  }

  private static void walkInlineMarkup(final HTMLElementImpl el,
      final RenderableContainer ownerContainer,
      final boolean insidePositionedInline,
      final LineAccumulator acc,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final boolean scriptingEnabled) {
    final RenderState rs = el.getRenderState();
    final HtmlInsets mi = rs.getMarginInsets();
    final Insets marginInsets = mi == null ? null : mi.getSimpleBoxAWTInsets(0);
    final HtmlInsets pi = rs.getPaddingInsets();
    final Insets paddingInsets = pi == null ? null : pi.getSimpleBoxAWTInsets(0);

    final int position = rs.getPosition();
    final boolean isPositioned = insidePositionedInline
        || (position == RenderState.POSITION_RELATIVE)
        || (position == RenderState.POSITION_STICKY);

    final int leftSpacing = (marginInsets != null ? marginInsets.left : 0)
        + (paddingInsets != null ? paddingInsets.left : 0);
    final int rightSpacing = (marginInsets != null ? marginInsets.right : 0)
        + (paddingInsets != null ? paddingInsets.right : 0);

    if (leftSpacing > 0) {
      acc.addInlineSpacing(leftSpacing);
    }
    walkBlockChildren(el, ownerContainer, isPositioned, rs.getWhiteSpace(), acc,
        ucontext, rcontext, frameContext, scriptingEnabled);
    if (rightSpacing > 0) {
      acc.addInlineSpacing(rightSpacing);
    }
  }

  private static IntrinsicWidths computeContentWidthsForDisplay(final HTMLElementImpl el,
      final int effDisplay,
      final RenderableContainer parentOwnerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext) {
    final UINode existingUi = el.getUINode();
    final RenderableContainer childOwner = (existingUi instanceof RenderableContainer)
        ? (RenderableContainer) existingUi
        : null;
    // Check if the element's own cached intrinsic widths match its effective display.
    final RenderState rs = el.getRenderState();
    if (rs.getDisplay() == effDisplay) {
      return computeContentIntrinsicWidthsInternal(el, childOwner, ucontext, rcontext, frameContext);
    }
    if ((effDisplay == RenderState.DISPLAY_FLEX) || (effDisplay == RenderState.DISPLAY_INLINE_FLEX)) {
      return computeFlexContentWidths(el, childOwner, ucontext, rcontext, frameContext, rs);
    }
    if ((effDisplay == RenderState.DISPLAY_TABLE) || (effDisplay == RenderState.DISPLAY_INLINE_TABLE)) {
      return computeTableContentWidths(el, childOwner, ucontext, rcontext, frameContext);
    }
    final LineAccumulator acc = new LineAccumulator(rs);
    final boolean scriptingEnabled = ucontext != null && ucontext.isScriptingEnabled();
    final int containerWs = rs != null ? rs.getWhiteSpace() : RenderState.WS_NORMAL;
    walkBlockChildren(el, childOwner, false, containerWs, acc, ucontext, rcontext, frameContext, scriptingEnabled);
    return acc.finish();
  }

  private static int measureReplacedWidgetOuterWidth(final HTMLElementImpl el,
      final String upperTag,
      final RenderableContainer ownerContainer,
      final boolean insidePositionedInline,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final boolean ignoreDeclaredWidth) {
    final RenderState rs = el.getRenderState();
    final Insets mar = getNonPercentBoxInsets(rs.getMarginInsets());
    final Insets bor = getNonPercentBorderInsets(rs);
    final Insets pad = getNonPercentBoxInsets(rs.getPaddingInsets());
    final int bpW = bor.left + bor.right + pad.left + pad.right;
    final int marW = mar.left + mar.right;
    final boolean isBorderBox = rs.getBoxSizing() == CSSProperty.BoxSizing.BORDER_BOX;

    final JStyleProperties style = el.getCurrentStyle();
    final String rawWidth = style.getWidth();
    final String rawHeight = style.getHeight();
    final boolean isPercentW = isPercentSpec(rawWidth);
    final boolean isPercentH = isPercentSpec(rawHeight);
    final Integer declW = ignoreDeclaredWidth ? null : resolveNonPercentCssSize(rawWidth, rs, bpW, isBorderBox);
    final Integer minW = ignoreDeclaredWidth ? null : resolveNonPercentCssSize(style.getMinWidth(), rs, bpW, isBorderBox);
    final Integer maxW = ignoreDeclaredWidth ? null : resolveNonPercentCssSize(style.getMaxWidth(), rs, bpW, isBorderBox);

    if ("HR".equals(upperTag)) {
      int cw = declW != null ? declW.intValue() : 0;
      if (maxW != null) {
        cw = Math.min(cw, maxW.intValue());
      }
      if (minW != null) {
        cw = Math.max(cw, minW.intValue());
      }
      return Math.max(0, cw + bpW + marW);
    }

    if (declW != null) {
      int cw = declW.intValue();
      if (maxW != null) {
        cw = Math.min(cw, maxW.intValue());
      }
      if (minW != null) {
        cw = Math.max(cw, minW.intValue());
      }
      return Math.max(0, cw + bpW + marW);
    }

    final UINode existingUi = el.getUINode();
    if (existingUi instanceof RUIControl) {
      final RUIControl control = (RUIControl) existingUi;
      final int measured = layoutWidgetForIntrinsicWidth(control, ignoreDeclaredWidth || isPercentW, isPercentH);
      return clampOuterWithMinMax(measured, bpW, marW, minW, maxW, isPercentW);
    }

    if ("IFRAME".equals(upperTag)) {
      final int defaultW = HtmlValues.getPixelSize("300px", null, 300);
      final int cw = HtmlValues.getOldSyntaxPixelSize(el.getAttribute("width"), 0, defaultW);
      return clampOuterWithMinMax(Math.max(0, cw) + bpW + marW, bpW, marW, minW, maxW, true);
    }

    final RElement created = RBlockViewport.createWidgetRenderable(el, ownerContainer, ucontext, rcontext, frameContext);
    if (!(created instanceof RUIControl)) {
      return Math.max(0, bpW + marW);
    }
    final RUIControl control = (RUIControl) created;
    final boolean attachToDom = (ownerContainer != null) && !insidePositionedInline;
    if (attachToDom) {
      el.setUINode(control);
    }
    try {
      final int measured = layoutWidgetForIntrinsicWidth(control, ignoreDeclaredWidth || isPercentW, isPercentH);
      return clampOuterWithMinMax(measured, bpW, marW, minW, maxW, isPercentW);
    } finally {
      if (!attachToDom) {
        if ((el instanceof HTMLImageElementImpl) && (control.widget instanceof ImageListener)) {
          ((HTMLImageElementImpl) el).removeImageListener((ImageListener) control.widget);
        } else if ((el instanceof HTMLBaseInputElement) && (control.widget instanceof ImageListener)) {
          ((HTMLBaseInputElement) el).removeImageListener((ImageListener) control.widget);
        }
      }
    }
  }

  private static int layoutWidgetForIntrinsicWidth(final RUIControl control,
      final boolean ignoreW, final boolean ignoreH) {
    control.setFlexLayoutOverrides(null, null, ignoreW, ignoreH, true);
    try {
      control.layout(0, 0, true);
      return Math.max(0, control.getWidth());
    } finally {
      control.clearFlexLayoutOverrides();
    }
  }

  private static int clampOuterWithMinMax(final int outerW, final int bpW, final int marW,
      final Integer minW, final Integer maxW, final boolean applyMinMax) {
    if (!applyMinMax || ((minW == null) && (maxW == null))) {
      return Math.max(0, outerW);
    }
    int cw = Math.max(0, outerW - bpW - marW);
    if (maxW != null) {
      cw = Math.min(cw, maxW.intValue());
    }
    if (minW != null) {
      cw = Math.max(cw, minW.intValue());
    }
    return Math.max(0, cw + bpW + marW);
  }

  // ---- Flex container intrinsic sizing ----

  private static IntrinsicWidths computeFlexContentWidths(final NodeImpl node,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final RenderState rs) {
    final CSSProperty.FlexDirection dir = rs != null ? rs.getFlexDirection() : CSSProperty.FlexDirection.ROW;
    final boolean isRow = (dir == null) || (dir == CSSProperty.FlexDirection.ROW)
        || (dir == CSSProperty.FlexDirection.ROW_REVERSE);
    final CSSProperty.FlexWrap wrapProp = rs != null ? rs.getFlexWrap() : CSSProperty.FlexWrap.NOWRAP;
    final boolean wrap = (wrapProp == CSSProperty.FlexWrap.WRAP)
        || (wrapProp == CSSProperty.FlexWrap.WRAP_REVERSE);

    final List<NodeImpl> pendingText = new ArrayList<>();
    final int[] result = new int[3]; // [0] = minContent, [1] = maxContent, [2] = itemCount
    collectAndMeasureFlexItems(node, ownerContainer, ucontext, rcontext, frameContext,
        rs, isRow, wrap, pendingText, result);
    flushFlexPendingText(pendingText, rs, isRow, wrap, result);
    if (isRow && (result[2] > 1) && (rs != null)) {
      final int colGap = resolveNonPercentGap(rs.getColumnGap(), rs);
      if (colGap > 0) {
        final int totalGap = (result[2] - 1) * colGap;
        if (!wrap) {
          result[0] += totalGap;
        }
        result[1] += totalGap;
      }
    }
    return new IntrinsicWidths(result[0], result[1]);
  }

  private static int resolveNonPercentGap(final String rawVal, final RenderState rs) {
    if (rawVal == null) {
      return 0;
    }
    final String trimmed = rawVal.trim();
    if (trimmed.isEmpty() || "normal".equalsIgnoreCase(trimmed) || trimmed.endsWith("%")) {
      return 0;
    }
    final int px = HtmlValues.getPixelSize(trimmed, rs, -1, 0);
    return Math.max(0, px);
  }

  private static void collectAndMeasureFlexItems(final NodeImpl node,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final RenderState containerRs,
      final boolean isRow,
      final boolean wrap,
      final List<NodeImpl> pendingText,
      final int[] result) {
    final NodeImpl[] children = RBlockViewport.getAllNodeChildren(node);
    if (children == null) {
      return;
    }
    for (final NodeImpl child : children) {
      final short nodeType = child.getNodeType();
      if (nodeType == Node.TEXT_NODE) {
        pendingText.add(child);
      } else if (nodeType == Node.DOCUMENT_FRAGMENT_NODE) {
        flushFlexPendingText(pendingText, containerRs, isRow, wrap, result);
        collectAndMeasureFlexItems(child, ownerContainer, ucontext, rcontext, frameContext,
            containerRs, isRow, wrap, pendingText, result);
      } else if ((nodeType == Node.ELEMENT_NODE) && (child instanceof HTMLElementImpl)) {
        flushFlexPendingText(pendingText, containerRs, isRow, wrap, result);
        accumulateFlexElementItem((HTMLElementImpl) child, ownerContainer, ucontext, rcontext, frameContext,
            isRow, wrap, result);
      }
    }
  }

  private static void flushFlexPendingText(final List<NodeImpl> pendingText,
      final RenderState containerRs,
      final boolean isRow,
      final boolean wrap,
      final int[] result) {
    if (pendingText.isEmpty()) {
      return;
    }
    boolean hasNonWhitespace = false;
    for (final NodeImpl textNode : pendingText) {
      if (textNode instanceof TextImpl) {
        if (!((TextImpl) textNode).isElementContentWhitespace()) {
          hasNonWhitespace = true;
          break;
        }
      } else {
        final String val = textNode.getNodeValue();
        if ((val != null) && !val.trim().isEmpty()) {
          hasNonWhitespace = true;
          break;
        }
      }
    }
    if (hasNonWhitespace) {
      final LineAccumulator acc = new LineAccumulator(containerRs);
      for (final NodeImpl textNode : pendingText) {
        acc.addText(textNode);
      }
      final IntrinsicWidths textIW = acc.finish();
      result[2]++;
      if (!isRow) {
        result[0] = Math.max(result[0], textIW.minContentWidth);
        result[1] = Math.max(result[1], textIW.maxContentWidth);
      } else {
        // Default anonymous flex item: flex-grow: 0, flex-shrink: 1, flex-basis: auto, overflow: visible.
        result[0] = wrap ? Math.max(result[0], textIW.minContentWidth) : (result[0] + textIW.minContentWidth);
        result[1] += textIW.maxContentWidth;
      }
    }
    pendingText.clear();
  }

  private static void accumulateFlexElementItem(final HTMLElementImpl el,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final boolean isRow,
      final boolean wrap,
      final int[] result) {
    final String upperTag = el.getNodeName().toUpperCase();
    if (RBlockViewport.isNonRenderedTag(upperTag, ucontext)) {
      return;
    }
    final RenderState itemRs = el.getRenderState();
    final int display = itemRs.getDisplay();
    if (display == RenderState.DISPLAY_NONE) {
      return;
    }
    final int pos = itemRs.getPosition();
    if ((pos == RenderState.POSITION_ABSOLUTE) || (pos == RenderState.POSITION_FIXED)) {
      return;
    }

    result[2]++;
    final boolean isReplaced = isReplacedFlexItem(el, upperTag, rcontext);
    final boolean isTable = !isReplaced && isTableDisplay(display);
    final IntrinsicWidths contentIW;
    if (isReplaced) {
      final int w = measureReplacedWidgetOuterWidth(
          el, upperTag, ownerContainer, false, ucontext, rcontext, frameContext, true);
      final Insets mar = getNonPercentBoxInsets(itemRs.getMarginInsets());
      final Insets bor = getNonPercentBorderInsets(itemRs);
      final Insets pad = getNonPercentBoxInsets(itemRs.getPaddingInsets());
      final int contentW = Math.max(0, w - (mar.left + mar.right + bor.left + bor.right + pad.left + pad.right));
      contentIW = new IntrinsicWidths(contentW, contentW);
    } else {
      contentIW = computeContentWidthsForDisplay(el, display, ownerContainer, ucontext, rcontext, frameContext);
    }

    if (!isRow) {
      final IntrinsicWidths outerIW = applyElementBoxSizing(el, contentIW, isTable, false);
      result[0] = Math.max(result[0], outerIW.minContentWidth);
      result[1] = Math.max(result[1], outerIW.maxContentWidth);
      return;
    }

    final Insets bor = getNonPercentBorderInsets(itemRs);
    final Insets pad = getNonPercentBoxInsets(itemRs.getPaddingInsets());
    final int bpW = bor.left + bor.right + pad.left + pad.right;
    final HtmlInsets rawMar = itemRs.getMarginInsets();
    final Insets mar = getNonPercentBoxInsets(rawMar);
    final int mLeft = (rawMar != null && rawMar.leftType == HtmlInsets.TYPE_AUTO) ? 0 : mar.left;
    final int mRight = (rawMar != null && rawMar.rightType == HtmlInsets.TYPE_AUTO) ? 0 : mar.right;
    final int itemInsetsW = bpW + mLeft + mRight;

    final boolean isBorderBox = itemRs.getBoxSizing() == CSSProperty.BoxSizing.BORDER_BOX;
    final JStyleProperties props = el.getCurrentStyle();
    final Integer declW = isTable
        ? resolveTableWidth(el, itemRs, bpW, isBorderBox)
        : resolveNonPercentCssSize(props.getWidth(), itemRs, bpW, isBorderBox);
    final Integer minW = resolveNonPercentCssSize(props.getMinWidth(), itemRs, bpW, isBorderBox);
    final Integer maxW = resolveNonPercentCssSize(props.getMaxWidth(), itemRs, bpW, isBorderBox);

    final CSSProperty.FlexBasis basisType = itemRs.getFlexBasisType();
    final String basisVal = itemRs.getFlexBasisValue();
    Integer explicitBasis = null;
    if ((basisType == CSSProperty.FlexBasis.length) && (basisVal != null)) {
      final int px = HtmlValues.getPixelSize(basisVal, itemRs, -1, 0);
      if (px >= 0) {
        explicitBasis = Integer.valueOf(isBorderBox ? Math.max(0, px - bpW) : px);
      }
    } else if ((basisType == CSSProperty.FlexBasis.AUTO) && (declW != null)) {
      explicitBasis = declW;
    }

    final int effMin;
    if (minW != null) {
      effMin = Math.max(0, minW.intValue());
    } else if (isOverflowVisible(itemRs.getOverflowX()) && isOverflowVisible(itemRs.getOverflowY())) {
      if ((declW != null && declW.intValue() == 0) || (maxW != null && maxW.intValue() == 0)) {
        effMin = 0;
      } else {
        effMin = Math.max(0, FlexLayoutSolver.resolveAutomaticMinMainSize(contentIW.minContentWidth, declW, maxW));
      }
    } else {
      effMin = 0;
    }
    final int effMax = maxW == null ? Integer.MAX_VALUE : Math.max(effMin, maxW.intValue());

    final double flexShrink = itemRs.getFlexShrink();
    final double flexGrow = itemRs.getFlexGrow();
    final int baseMin = (flexShrink == 0.0)
        ? (explicitBasis != null ? explicitBasis.intValue() : contentIW.minContentWidth)
        : 0;
    final int itemMinOuter = Math.min(effMax, Math.max(effMin, baseMin)) + itemInsetsW;

    int baseMax = explicitBasis != null ? explicitBasis.intValue() : contentIW.maxContentWidth;
    if ((explicitBasis != null) && (declW == null) && (flexGrow > 0.0)) {
      baseMax = Math.max(baseMax, contentIW.maxContentWidth);
    }
    final int itemMaxOuter = Math.min(effMax, Math.max(effMin, baseMax)) + itemInsetsW;

    result[0] = wrap ? Math.max(result[0], itemMinOuter) : (result[0] + itemMinOuter);
    result[1] += itemMaxOuter;
  }

  private static boolean isReplacedFlexItem(final HTMLElementImpl el, final String upperTag,
      final HtmlRendererContext rcontext) {
    if (!RBlockViewport.isReplacedWidgetTag(upperTag)) {
      return false;
    }
    if ("OBJECT".equals(upperTag) || "APPLET".equals(upperTag) || "EMBED".equals(upperTag)) {
      return (rcontext != null) && (rcontext.getHtmlObject(el) != null);
    }
    return true;
  }

  // ---- Table intrinsic sizing ----

  private static final class TableCellEntry {
    final int row;
    final int col;
    final int colspan;
    final int minWidth;
    final int maxWidth;

    TableCellEntry(final int row, final int col, final int colspan, final int minWidth, final int maxWidth) {
      this.row = row;
      this.col = col;
      this.colspan = colspan;
      this.minWidth = minWidth;
      this.maxWidth = maxWidth;
    }
  }

  private static IntrinsicWidths computeTableContentWidths(final NodeImpl tableNode,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext) {
    if (!(tableNode instanceof HTMLElementImpl)) {
      return IntrinsicWidths.ZERO;
    }
    final HTMLElementImpl tableEl = (HTMLElementImpl) tableNode;
    final List<TableCellEntry> cells = new ArrayList<>();
    final List<boolean[]> occupied = new ArrayList<>();
    final int[] rowCursor = { 0 };
    final int[] numCols = { 0 };
    final int[] captionMin = { 0 };
    final int[] captionMax = { 0 };

    final NodeImpl[] children = tableEl.getChildrenArray();
    if (children != null) {
      int anonRowIdx = -1;
      for (final NodeImpl cn : children) {
        if (cn instanceof HTMLElementImpl) {
          final HTMLElementImpl ce = (HTMLElementImpl) cn;
          final int disp = ce.getRenderState().getDisplay();
          if (disp == RenderState.DISPLAY_NONE) {
            continue;
          }
          if ((disp == RenderState.DISPLAY_TABLE_ROW_GROUP)
              || (disp == RenderState.DISPLAY_TABLE_HEADER_GROUP)
              || (disp == RenderState.DISPLAY_TABLE_FOOTER_GROUP)) {
            anonRowIdx = -1;
            collectTableRowGroupCells(ce, ownerContainer, ucontext, rcontext, frameContext,
                cells, occupied, rowCursor, numCols);
          } else if (disp == RenderState.DISPLAY_TABLE_ROW) {
            anonRowIdx = -1;
            collectTableRowCells(ce, ownerContainer, ucontext, rcontext, frameContext,
                cells, occupied, rowCursor, numCols);
          } else if (disp == RenderState.DISPLAY_TABLE_CAPTION) {
            final IntrinsicWidths capContent = computeContentIntrinsicWidthsInternal(
                ce, ownerContainer, ucontext, rcontext, frameContext);
            final IntrinsicWidths capOuter = applyElementBoxSizing(ce, capContent, false, false);
            captionMin[0] = Math.max(captionMin[0], capOuter.minContentWidth);
            captionMax[0] = Math.max(captionMax[0], capOuter.maxContentWidth);
          } else if (disp == RenderState.DISPLAY_TABLE_CELL) {
            if (anonRowIdx == -1) {
              anonRowIdx = rowCursor[0]++;
            }
            addTableCellEntry(ce, anonRowIdx, ownerContainer, ucontext, rcontext, frameContext,
                cells, occupied, numCols);
          } else if ((disp != RenderState.DISPLAY_TABLE_COLUMN) && (disp != RenderState.DISPLAY_TABLE_COLUMN_GROUP)) {
            if (anonRowIdx == -1) {
              anonRowIdx = rowCursor[0]++;
            }
            addAnonTableNodeEntry(ce, anonRowIdx, ownerContainer, ucontext, rcontext, frameContext,
                cells, occupied, numCols);
          }
        } else if ((cn instanceof TextImpl) && !((TextImpl) cn).isElementContentWhitespace()) {
          if (anonRowIdx == -1) {
            anonRowIdx = rowCursor[0]++;
          }
          addAnonTableNodeEntry(cn, anonRowIdx, ownerContainer, ucontext, rcontext, frameContext,
              cells, occupied, numCols);
        }
      }
    }

    final int cols = numCols[0];
    final int cellSpacingX = parseCellSpacingAttr(tableEl);
    final int hasOldStyleBorder = parseBorderAttr(tableEl) > 0 ? 1 : 0;
    final int perColBorder = hasOldStyleBorder > 0 ? 2 : 0;

    if (cols == 0) {
      return new IntrinsicWidths(captionMin[0], captionMax[0]);
    }

    final int[] colMin = new int[cols];
    final int[] colMax = new int[cols];
    for (final TableCellEntry entry : cells) {
      if (entry.colspan == 1) {
        if (entry.minWidth > colMin[entry.col]) {
          colMin[entry.col] = entry.minWidth;
        }
        if (entry.maxWidth > colMax[entry.col]) {
          colMax[entry.col] = entry.maxWidth;
        }
      }
    }
    for (final TableCellEntry entry : cells) {
      if (entry.colspan > 1) {
        final int internalExtra = (entry.colspan - 1) * (cellSpacingX + perColBorder);
        distributeColSpanWidth(colMin, entry.col, entry.colspan, Math.max(0, entry.minWidth - internalExtra));
        distributeColSpanWidth(colMax, entry.col, entry.colspan, Math.max(0, entry.maxWidth - internalExtra));
      }
    }

    int sumMin = 0;
    int sumMax = 0;
    for (int i = 0; i < cols; i++) {
      sumMin += colMin[i];
      sumMax += colMax[i];
    }
    final int extraW = ((cols + 1) * cellSpacingX) + (cols * perColBorder);
    final int tableMin = Math.max(captionMin[0], sumMin + extraW);
    final int tableMax = Math.max(captionMax[0], sumMax + extraW);
    return new IntrinsicWidths(tableMin, tableMax);
  }

  private static void collectTableRowGroupCells(final HTMLElementImpl rowGroup,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final List<TableCellEntry> cells,
      final List<boolean[]> occupied,
      final int[] rowCursor,
      final int[] numCols) {
    final NodeImpl[] children = rowGroup.getChildrenArray();
    if (children == null) {
      return;
    }
    int anonRowIdx = -1;
    for (final NodeImpl cn : children) {
      if (cn instanceof HTMLElementImpl) {
        final HTMLElementImpl ce = (HTMLElementImpl) cn;
        final int disp = ce.getRenderState().getDisplay();
        if (disp == RenderState.DISPLAY_NONE) {
          continue;
        }
        if (disp == RenderState.DISPLAY_TABLE_ROW) {
          anonRowIdx = -1;
          collectTableRowCells(ce, ownerContainer, ucontext, rcontext, frameContext,
              cells, occupied, rowCursor, numCols);
        } else if (disp == RenderState.DISPLAY_TABLE_CELL) {
          if (anonRowIdx == -1) {
            anonRowIdx = rowCursor[0]++;
          }
          addTableCellEntry(ce, anonRowIdx, ownerContainer, ucontext, rcontext, frameContext,
              cells, occupied, numCols);
        } else {
          if (anonRowIdx == -1) {
            anonRowIdx = rowCursor[0]++;
          }
          addAnonTableNodeEntry(ce, anonRowIdx, ownerContainer, ucontext, rcontext, frameContext,
              cells, occupied, numCols);
        }
      } else if ((cn instanceof TextImpl) && !((TextImpl) cn).isElementContentWhitespace()) {
        if (anonRowIdx == -1) {
          anonRowIdx = rowCursor[0]++;
        }
        addAnonTableNodeEntry(cn, anonRowIdx, ownerContainer, ucontext, rcontext, frameContext,
            cells, occupied, numCols);
      }
    }
  }

  private static void collectTableRowCells(final HTMLElementImpl rowEl,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final List<TableCellEntry> cells,
      final List<boolean[]> occupied,
      final int[] rowCursor,
      final int[] numCols) {
    final int rowIdx = rowCursor[0]++;
    final NodeImpl[] children = rowEl.getChildrenArray();
    if (children == null) {
      return;
    }
    for (final NodeImpl cn : children) {
      if (cn instanceof HTMLElementImpl) {
        final HTMLElementImpl ce = (HTMLElementImpl) cn;
        final int disp = ce.getRenderState().getDisplay();
        if (disp == RenderState.DISPLAY_NONE) {
          continue;
        }
        if (disp == RenderState.DISPLAY_TABLE_CELL) {
          addTableCellEntry(ce, rowIdx, ownerContainer, ucontext, rcontext, frameContext,
              cells, occupied, numCols);
        } else {
          addAnonTableNodeEntry(ce, rowIdx, ownerContainer, ucontext, rcontext, frameContext,
              cells, occupied, numCols);
        }
      } else if ((cn instanceof TextImpl) && !((TextImpl) cn).isElementContentWhitespace()) {
        addAnonTableNodeEntry(cn, rowIdx, ownerContainer, ucontext, rcontext, frameContext,
            cells, occupied, numCols);
      }
    }
  }

  private static void addTableCellEntry(final HTMLElementImpl cellEl,
      final int rowIdx,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final List<TableCellEntry> cells,
      final List<boolean[]> occupied,
      final int[] numCols) {
    final int colspan = parsePositiveIntAttr(cellEl, "colspan", 1);
    final int rowspan = parsePositiveIntAttr(cellEl, "rowspan", 1);
    final int colIdx = allocateGridSlot(occupied, rowIdx, rowspan, colspan, numCols);

    final RenderState cellRs = cellEl.getRenderState();
    final Insets bor = getNonPercentBorderInsets(cellRs);
    final Insets pad = getNonPercentBoxInsets(cellRs.getPaddingInsets());
    final int bpW = bor.left + bor.right + pad.left + pad.right;

    final UINode cellUi = cellEl.getUINode();
    final RenderableContainer cellOwner = (cellUi instanceof RenderableContainer)
        ? (RenderableContainer) cellUi
        : null;
    final IntrinsicWidths contentIW = computeContentIntrinsicWidthsInternal(
        cellEl, cellOwner, ucontext, rcontext, frameContext);
    final JStyleProperties props = cellEl.getCurrentStyle();
    final boolean isBorderBox = cellRs.getBoxSizing() == CSSProperty.BoxSizing.BORDER_BOX;
    Integer declW = resolveNonPercentCssSize(props.getWidth(), cellRs, bpW, isBorderBox);
    if (declW == null) {
      declW = resolveNonPercentCssSize(cellEl.getAttribute("width"), cellRs, 0, false);
    }

    final int cellMin = contentIW.minContentWidth + bpW;
    final int cellMax = (declW != null ? Math.max(contentIW.minContentWidth, declW.intValue()) : contentIW.maxContentWidth) + bpW;
    cells.add(new TableCellEntry(rowIdx, colIdx, colspan, cellMin, cellMax));
  }

  private static void addAnonTableNodeEntry(final NodeImpl node,
      final int rowIdx,
      final RenderableContainer ownerContainer,
      final UserAgentContext ucontext,
      final HtmlRendererContext rcontext,
      final FrameContext frameContext,
      final List<TableCellEntry> cells,
      final List<boolean[]> occupied,
      final int[] numCols) {
    final int colIdx = allocateGridSlot(occupied, rowIdx, 1, 1, numCols);
    final LineAccumulator acc = new LineAccumulator(node.getParentNode() != null
        ? ((NodeImpl) node.getParentNode()).getRenderState()
        : null);
    final boolean scriptingEnabled = ucontext != null && ucontext.isScriptingEnabled();
    if (node.getNodeType() == Node.TEXT_NODE) {
      acc.addText(node);
    } else if (node instanceof HTMLElementImpl) {
      processBlockElementChild((HTMLElementImpl) node, ownerContainer, false, RenderState.WS_NORMAL, acc,
          ucontext, rcontext, frameContext, scriptingEnabled);
    }
    final IntrinsicWidths iw = acc.finish();
    cells.add(new TableCellEntry(rowIdx, colIdx, 1, iw.minContentWidth, iw.maxContentWidth));
  }

  private static int allocateGridSlot(final List<boolean[]> occupied,
      final int rowIdx, final int rowspan, final int colspan, final int[] numCols) {
    while (occupied.size() <= rowIdx) {
      occupied.add(new boolean[Math.max(4, numCols[0])]);
    }
    final boolean[] rowOcc = occupied.get(rowIdx);
    int col = 0;
    while (true) {
      boolean free = true;
      for (int c = col; c < col + colspan; c++) {
        if ((c < rowOcc.length) && rowOcc[c]) {
          free = false;
          break;
        }
      }
      if (free) {
        break;
      }
      col++;
    }
    final int neededCols = col + colspan;
    if (neededCols > numCols[0]) {
      numCols[0] = neededCols;
    }
    for (int r = rowIdx; r < rowIdx + rowspan; r++) {
      while (occupied.size() <= r) {
        occupied.add(new boolean[Math.max(4, neededCols)]);
      }
      boolean[] target = occupied.get(r);
      if (target.length < neededCols) {
        final boolean[] grown = new boolean[Math.max(neededCols, target.length * 2)];
        System.arraycopy(target, 0, grown, 0, target.length);
        occupied.set(r, grown);
        target = grown;
      }
      for (int c = col; c < neededCols; c++) {
        target[c] = true;
      }
    }
    return col;
  }

  private static void distributeColSpanWidth(final int[] colWidths, final int startCol,
      final int colspan, final int targetWidth) {
    int currentSum = 0;
    for (int i = 0; i < colspan; i++) {
      currentSum += colWidths[startCol + i];
    }
    if (targetWidth <= currentSum) {
      return;
    }
    final int diff = targetWidth - currentSum;
    final int baseAdd = diff / colspan;
    final int rem = diff % colspan;
    for (int i = 0; i < colspan; i++) {
      colWidths[startCol + i] += baseAdd + (i < rem ? 1 : 0);
    }
  }

  // ---- Shared CSS helpers ----

  private static IntrinsicWidths applyElementBoxSizing(final HTMLElementImpl el,
      final IntrinsicWidths contentIW,
      final boolean isTable,
      final boolean ignoreDeclaredWidth) {
    final RenderState rs = el.getRenderState();
    final Insets bor = getNonPercentBorderInsets(rs);
    final Insets pad = getNonPercentBoxInsets(rs.getPaddingInsets());
    final Insets mar = getNonPercentBoxInsets(rs.getMarginInsets());
    final int bpW = bor.left + bor.right + pad.left + pad.right;
    final int marW = mar.left + mar.right;

    final JStyleProperties props = el.getCurrentStyle();
    final boolean isBorderBox = rs.getBoxSizing() == CSSProperty.BoxSizing.BORDER_BOX;
    final Integer declW = ignoreDeclaredWidth
        ? null
        : (isTable
            ? resolveTableWidth(el, rs, bpW, isBorderBox)
            : resolveNonPercentCssSize(props.getWidth(), rs, bpW, isBorderBox));
    final Integer minW = ignoreDeclaredWidth
        ? null
        : resolveNonPercentCssSize(props.getMinWidth(), rs, bpW, isBorderBox);
    final Integer maxW = ignoreDeclaredWidth
        ? null
        : resolveNonPercentCssSize(props.getMaxWidth(), rs, bpW, isBorderBox);

    int minC = contentIW.minContentWidth;
    int maxC = contentIW.maxContentWidth;
    if (declW != null) {
      if (isTable) {
        minC = Math.max(contentIW.minContentWidth, declW.intValue());
        maxC = Math.max(contentIW.minContentWidth, declW.intValue());
      } else {
        minC = declW.intValue();
        maxC = declW.intValue();
      }
    }
    if (maxW != null) {
      final int cap = isTable ? Math.max(contentIW.minContentWidth, maxW.intValue()) : maxW.intValue();
      minC = Math.min(minC, cap);
      maxC = Math.min(maxC, cap);
    }
    if (minW != null) {
      minC = Math.max(minC, minW.intValue());
      maxC = Math.max(maxC, minW.intValue());
    }
    return new IntrinsicWidths(Math.max(0, minC + bpW + marW), Math.max(0, maxC + bpW + marW));
  }

  private static Integer resolveTableWidth(final HTMLElementImpl tableEl, final RenderState rs,
      final int bpW, final boolean isBorderBox) {
    final JStyleProperties props = tableEl.getCurrentStyle();
    final Integer cssW = resolveNonPercentCssSize(props.getWidth(), rs, bpW, isBorderBox);
    if (cssW != null) {
      return cssW;
    }
    return resolveNonPercentCssSize(tableEl.getAttribute("width"), rs, 0, false);
  }

  private static Integer resolveNonPercentCssSize(final String rawVal, final RenderState rs,
      final int bpW, final boolean isBorderBox) {
    if (rawVal == null) {
      return null;
    }
    final String trimmed = rawVal.trim();
    if (trimmed.isEmpty() || "auto".equalsIgnoreCase(trimmed)
        || "none".equalsIgnoreCase(trimmed) || trimmed.endsWith("%")) {
      return null;
    }
    final int px = HtmlValues.getPixelSize(trimmed, rs, -1, 0);
    if (px < 0) {
      return null;
    }
    return Integer.valueOf(isBorderBox ? Math.max(0, px - bpW) : px);
  }

  private static boolean isPercentSpec(final String rawVal) {
    return (rawVal != null) && rawVal.trim().endsWith("%");
  }

  private static Insets getNonPercentBoxInsets(final HtmlInsets insets) {
    return insets == null ? RBlockViewport.ZERO_INSETS : insets.getSimpleBoxAWTInsets(0);
  }

  private static Insets getNonPercentBorderInsets(final RenderState rs) {
    final BorderInfo bi = rs.getBorderInfo();
    return (bi == null || bi.insets == null) ? RBlockViewport.ZERO_INSETS : bi.insets.getSimpleBoxAWTInsets(0);
  }

  private static int resolveFloat(final HTMLElementImpl el, final RenderState rs, final boolean usesAlignAttr) {
    final int cssFloat = rs.getFloat();
    if (cssFloat != RenderState.FLOAT_NONE) {
      return cssFloat;
    }
    if (usesAlignAttr) {
      final String align = el.getAttribute("align");
      if ("left".equalsIgnoreCase(align)) {
        return RenderState.FLOAT_LEFT;
      }
      if ("right".equalsIgnoreCase(align)) {
        return RenderState.FLOAT_RIGHT;
      }
    }
    return RenderState.FLOAT_NONE;
  }

  private static int blockifyDisplay(final int display) {
    switch (display) {
    case RenderState.DISPLAY_INLINE_TABLE:
      return RenderState.DISPLAY_TABLE;
    case RenderState.DISPLAY_INLINE_FLEX:
      return RenderState.DISPLAY_FLEX;
    case RenderState.DISPLAY_INLINE:
    case RenderState.DISPLAY_INLINE_BLOCK:
    case RenderState.DISPLAY_TABLE_ROW_GROUP:
    case RenderState.DISPLAY_TABLE_COLUMN:
    case RenderState.DISPLAY_TABLE_COLUMN_GROUP:
    case RenderState.DISPLAY_TABLE_HEADER_GROUP:
    case RenderState.DISPLAY_TABLE_FOOTER_GROUP:
    case RenderState.DISPLAY_TABLE_ROW:
    case RenderState.DISPLAY_TABLE_CELL:
    case RenderState.DISPLAY_TABLE_CAPTION:
      return RenderState.DISPLAY_BLOCK;
    default:
      return display;
    }
  }

  private static boolean isTableDisplay(final int display) {
    return (display == RenderState.DISPLAY_TABLE) || (display == RenderState.DISPLAY_INLINE_TABLE);
  }

  private static boolean isOverflowVisible(final int overflow) {
    return (overflow == RenderState.OVERFLOW_NONE) || (overflow == RenderState.OVERFLOW_VISIBLE);
  }

  private static int parsePositiveIntAttr(final HTMLElementImpl el, final String name, final int defaultVal) {
    final String text = el.getAttribute(name);
    if ((text == null) || text.isEmpty()) {
      return defaultVal;
    }
    try {
      final int val = Integer.parseInt(text.trim());
      return val >= 1 ? val : defaultVal;
    } catch (final NumberFormatException nfe) {
      return defaultVal;
    }
  }

  private static int parseCellSpacingAttr(final HTMLElementImpl tableEl) {
    final String text = tableEl.getAttribute("cellspacing");
    if ((text == null) || text.isEmpty()) {
      return 0;
    }
    try {
      final int val = Integer.parseInt(text.trim());
      return Math.max(0, val);
    } catch (final NumberFormatException nfe) {
      return 0;
    }
  }

  private static int parseBorderAttr(final HTMLElementImpl tableEl) {
    final String text = tableEl.getAttribute("border");
    if (text == null) {
      return 0;
    }
    if (text.isEmpty()) {
      return 1;
    }
    try {
      final int val = Integer.parseInt(text.trim());
      return Math.max(0, val);
    } catch (final NumberFormatException nfe) {
      return 0;
    }
  }

  // ---- Line / Block accumulator ----

  private static final class LineAccumulator {
    private final int firstLineIndent;
    private int blockMinW = 0;
    private int blockMaxW = 0;
    private int curLineMaxW = 0;
    private int curNoWrapRunW = 0;
    private int curLinePendingSpaceW = 0;
    private boolean lineHasContent = false;
    private boolean firstLine = true;
    private int activeLeftFloatW = 0;
    private int activeRightFloatW = 0;

    LineAccumulator(final RenderState containerRs) {
      int indent = 0;
      if (containerRs != null) {
        final String tiText = containerRs.getTextIndentText();
        if ((tiText != null) && !tiText.isEmpty() && !tiText.trim().endsWith("%")) {
          indent = containerRs.getTextIndent(0);
        }
      }
      this.firstLineIndent = indent;
    }

    void addText(final NodeImpl textNode) {
      final String text = textNode.getNodeValue();
      if ((text == null) || text.isEmpty()) {
        return;
      }
      final RenderState rs = textNode.getRenderState();
      final FontMetrics fm = rs.getFontMetrics();
      final int blankWidth = fm.charWidth(' ');
      final int whiteSpace = rs.getWhiteSpace();
      final int textTransform = rs.getTextTransform();
      final int length = text.length();

      if (whiteSpace != RenderState.WS_PRE) {
        final boolean preserveLineBreaks = (whiteSpace == RenderState.WS_NOWRAP);
        int wordStart = -1;
        for (int i = 0; i < length; i++) {
          final char ch = text.charAt(i);
          if (Character.isWhitespace(ch)) {
            if (wordStart != -1) {
              final String rawWord = text.substring(wordStart, i);
              final String rendered = (textTransform == RenderState.TEXTTRANSFORM_NONE)
                  ? rawWord
                  : RWord.transformText(rawWord, textTransform);
              this.addWord(fm.stringWidth(rendered));
              wordStart = -1;
            }
            if (this.lineHasContent) {
              this.curLinePendingSpaceW = blankWidth;
            }
            if (!preserveLineBreaks) {
              this.commitNoWrapRun();
            }
            while (((i + 1) < length) && Character.isWhitespace(text.charAt(i + 1))) {
              i++;
            }
          } else if (wordStart == -1) {
            wordStart = i;
          }
        }
        if (wordStart != -1) {
          final String rawWord = text.substring(wordStart);
          final String rendered = (textTransform == RenderState.TEXTTRANSFORM_NONE)
              ? rawWord
              : RWord.transformText(rawWord, textTransform);
          this.addWord(fm.stringWidth(rendered));
        }
      } else {
        boolean lastCharSlashR = false;
        final StringBuilder seg = new StringBuilder();
        for (int i = 0; i < length; i++) {
          final char ch = text.charAt(i);
          switch (ch) {
          case '\r':
            lastCharSlashR = true;
            break;
          case '\n':
            if (seg.length() > 0) {
              final String raw = seg.toString();
              final String rendered = (textTransform == RenderState.TEXTTRANSFORM_NONE)
                  ? raw
                  : RWord.transformText(raw, textTransform);
              this.addPreSegment(fm.stringWidth(rendered));
              seg.setLength(0);
            }
            this.flushLine(LineBreak.NONE);
            lastCharSlashR = false;
            break;
          default:
            if (lastCharSlashR) {
              seg.append('\r');
              lastCharSlashR = false;
            }
            if (ch == '\t') {
              if (seg.length() > 0) {
                final String raw = seg.toString();
                final String rendered = (textTransform == RenderState.TEXTTRANSFORM_NONE)
                    ? raw
                    : RWord.transformText(raw, textTransform);
                this.addPreSegment(fm.stringWidth(rendered));
                seg.setLength(0);
              }
              this.addPreSegment(blankWidth * 8);
            } else {
              seg.append(ch);
            }
            break;
          }
        }
        if (seg.length() > 0) {
          final String raw = seg.toString();
          final String rendered = (textTransform == RenderState.TEXTTRANSFORM_NONE)
              ? raw
              : RWord.transformText(raw, textTransform);
          this.addPreSegment(fm.stringWidth(rendered));
        }
      }
    }

    private void addWord(final int wordW) {
      if (!this.lineHasContent) {
        if (this.firstLine) {
          this.curLineMaxW += this.firstLineIndent;
          if (this.firstLineIndent > 0) {
            this.curNoWrapRunW += this.firstLineIndent;
          }
        }
        this.lineHasContent = true;
      }
      if (this.curLinePendingSpaceW > 0) {
        this.curLineMaxW += this.curLinePendingSpaceW;
        if (this.curNoWrapRunW > 0) {
          this.curNoWrapRunW += this.curLinePendingSpaceW;
        }
        this.curLinePendingSpaceW = 0;
      }
      this.curLineMaxW += wordW;
      this.curNoWrapRunW += wordW;
    }

    private void addPreSegment(final int segW) {
      this.addWord(segW);
    }

    void addInlineSpacing(final int spacing) {
      if (spacing <= 0) {
        return;
      }
      if (!this.lineHasContent) {
        if (this.firstLine) {
          this.curLineMaxW += this.firstLineIndent;
          if (this.firstLineIndent > 0) {
            this.curNoWrapRunW += this.firstLineIndent;
          }
        }
        this.lineHasContent = true;
      }
      if (this.curLinePendingSpaceW > 0) {
        this.curLineMaxW += this.curLinePendingSpaceW;
        if (this.curNoWrapRunW > 0) {
          this.curNoWrapRunW += this.curLinePendingSpaceW;
        }
        this.curLinePendingSpaceW = 0;
      }
      this.curLineMaxW += spacing;
      this.curNoWrapRunW += spacing;
    }

    void addInlineAtomic(final IntrinsicWidths outerIW, final int whiteSpace) {
      final boolean preserveLineBreaks = (whiteSpace == RenderState.WS_NOWRAP) || (whiteSpace == RenderState.WS_PRE);
      if (!preserveLineBreaks) {
        this.commitNoWrapRun();
        int minAtomic = outerIW.minContentWidth;
        if (!this.lineHasContent && this.firstLine && (this.firstLineIndent > 0)) {
          minAtomic += this.firstLineIndent;
        }
        if (minAtomic > this.blockMinW) {
          this.blockMinW = minAtomic;
        }
        if (!this.lineHasContent) {
          if (this.firstLine) {
            this.curLineMaxW += this.firstLineIndent;
          }
          this.lineHasContent = true;
        }
        this.curLineMaxW += this.curLinePendingSpaceW + outerIW.maxContentWidth;
        this.curLinePendingSpaceW = 0;
      } else {
        if (!this.lineHasContent) {
          if (this.firstLine) {
            this.curLineMaxW += this.firstLineIndent;
            if (this.firstLineIndent > 0) {
              this.curNoWrapRunW += this.firstLineIndent;
            }
          }
          this.lineHasContent = true;
        }
        if (this.curLinePendingSpaceW > 0) {
          this.curLineMaxW += this.curLinePendingSpaceW;
          if (this.curNoWrapRunW > 0) {
            this.curNoWrapRunW += this.curLinePendingSpaceW;
          }
          this.curLinePendingSpaceW = 0;
        }
        this.curLineMaxW += outerIW.maxContentWidth;
        this.curNoWrapRunW += outerIW.minContentWidth;
      }
    }

    void addBlockChild(final IntrinsicWidths childOuterIW, final int clearType) {
      this.flushLine(clearType);
      if (childOuterIW.minContentWidth > this.blockMinW) {
        this.blockMinW = childOuterIW.minContentWidth;
      }
      if (childOuterIW.maxContentWidth > this.blockMaxW) {
        this.blockMaxW = childOuterIW.maxContentWidth;
      }
    }

    void addFloat(final IntrinsicWidths floatOuterIW, final boolean leftFloat, final int clearType) {
      if (floatOuterIW.minContentWidth > this.blockMinW) {
        this.blockMinW = floatOuterIW.minContentWidth;
      }
      if (clearType != LineBreak.NONE) {
        this.commitMaxLine();
        this.clearFloats(clearType);
      }
      if (leftFloat) {
        this.activeLeftFloatW += floatOuterIW.maxContentWidth;
      } else {
        this.activeRightFloatW += floatOuterIW.maxContentWidth;
      }
      this.commitMaxLine();
    }

    void flushLine(final int clearType) {
      this.commitMaxLine();
      this.commitNoWrapRun();
      this.curLineMaxW = 0;
      this.curLinePendingSpaceW = 0;
      this.lineHasContent = false;
      this.firstLine = false;
      this.clearFloats(clearType);
    }

    private void commitMaxLine() {
      if (this.lineHasContent || (this.activeLeftFloatW > 0) || (this.activeRightFloatW > 0)) {
        final int lineW = Math.max(0, this.activeLeftFloatW + this.curLineMaxW + this.activeRightFloatW);
        if (lineW > this.blockMaxW) {
          this.blockMaxW = lineW;
        }
      }
    }

    private void commitNoWrapRun() {
      if (this.curNoWrapRunW > this.blockMinW) {
        this.blockMinW = this.curNoWrapRunW;
      }
      this.curNoWrapRunW = 0;
    }

    private void clearFloats(final int clearType) {
      if (clearType == LineBreak.ALL) {
        this.activeLeftFloatW = 0;
        this.activeRightFloatW = 0;
      } else if (clearType == LineBreak.LEFT) {
        this.activeLeftFloatW = 0;
      } else if (clearType == LineBreak.RIGHT) {
        this.activeRightFloatW = 0;
      }
    }

    IntrinsicWidths finish() {
      this.flushLine(LineBreak.NONE);
      return new IntrinsicWidths(this.blockMinW, this.blockMaxW);
    }
  }
}
