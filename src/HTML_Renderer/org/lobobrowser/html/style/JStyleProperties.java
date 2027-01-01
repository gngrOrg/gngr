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

package org.lobobrowser.html.style;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.List;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.js.AbstractScriptableDelegate;
import org.lobobrowser.js.HideFromJS;
import org.lobobrowser.util.Urls;
import org.w3c.dom.DOMException;
import org.w3c.dom.css.CSS2Properties;

import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.css.TermIdent;
import cz.vutbr.web.css.TermInteger;
import cz.vutbr.web.css.TermLength;
import cz.vutbr.web.css.TermList;
import cz.vutbr.web.css.TermNumeric;
import cz.vutbr.web.css.TermPercent;
import cz.vutbr.web.css.TermPropertyValue;
import cz.vutbr.web.css.TermURI;

abstract public class JStyleProperties extends AbstractScriptableDelegate implements CSS2Properties {
  private String overlayColor;
  final private CSS2PropertiesContext context;
  // TODO: this flag can be removed when the layout can handle empty strings
  // currently there is only a check for null and not for empty string
  final protected boolean nullIfAbsent;

  public JStyleProperties(final CSS2PropertiesContext context, final boolean nullIfAbsent) {
    this.context = context;
    this.nullIfAbsent = nullIfAbsent;
  }

  //TODO All the methods that are not implemented need more detailed understanding.
  // most of them are short hand properties and they need to be constructed from the long
  // forms of the respective properties
  public String getAzimuth() {
    return helperTryBoth("azimuth");
  }

  public String getBackground() {
    // TODO need to implement this method. GH #143
    return "";
  }

  public String getBackgroundAttachment() {
    return helperTryBoth("background-attachment");
  }

  public String getBackgroundColor() {
    return helperTryBoth("background-color");
  }

  public String getBackgroundImage() {
    // TODO
    // need to check if upstream can provide the absolute url of
    //  the image so that it can directly be passed.
    String quotedUri = null;

    final Term term = getNodeData().getValue("background-image", 0, false);
    if (term instanceof TermURI) {
      final TermURI tURI = (TermURI) term;
      URL finalUrl = null;
      try {
        finalUrl = Urls.createURL(tURI.getBase(), tURI.getValue());
      } catch (final MalformedURLException e) {
        e.printStackTrace();
      }
      quotedUri = finalUrl == null ? null : finalUrl.toString();
    } else if (term != null) {
      System.out.println("Unhandled background image value: " + term);
    }
    return quotedUri == null ? null : "url(" + quotedUri + ")";
  }

  public String getBackgroundPosition() {
    return helperTryBoth("background-position");
  }

  public String getBackgroundRepeat() {
    return helperTryBoth("background-repeat");
  }

  public String getBackgroundSize() {
    final NodeData nodeData = getNodeData();
    if (nodeData == null) {
      return null;
    }
    final CSSProperty.BackgroundSize prop = nodeData.getProperty("background-size", true);
    if (prop == null) {
      return null;
    }
    if (prop == CSSProperty.BackgroundSize.nested_list) {
      final TermList layers = nodeData.getValue(TermList.class, "background-size", true);
      if (layers == null || layers.isEmpty()) {
        return null;
      }
      final StringBuilder sb = new StringBuilder();
      for (final Term<?> item : layers) {
        if (sb.length() > 0) {
          sb.append(", ");
        }
        if (item instanceof TermPropertyValue) {
          final TermPropertyValue tpv = (TermPropertyValue) item;
          final Object key = tpv.getKey();
          final Object val = tpv.getValue();
          if (key == CSSProperty.BackgroundSize.list_values && val instanceof TermList) {
            sb.append(formatBackgroundSizeDims((TermList) val));
          } else if (key != null) {
            sb.append(key.toString());
          }
        } else if (item != null) {
          sb.append(item.toString());
        }
      }
      return sb.toString();
    }
    if (prop == CSSProperty.BackgroundSize.list_values) {
      final TermList dims = nodeData.getValue(TermList.class, "background-size", true);
      return dims == null ? null : formatBackgroundSizeDims(dims);
    }
    return prop.toString();
  }

  public abstract void setBackgroundSize(String backgroundSize) throws DOMException;

  private static String formatBackgroundSizeDims(final TermList dims) {
    final StringBuilder sb = new StringBuilder();
    for (final Term<?> term : dims) {
      if (sb.length() > 0) {
        sb.append(' ');
      }
      if (term instanceof TermIdent) {
        sb.append(term.getValue());
      } else if (term instanceof TermPercent) {
        sb.append(formatCssNumber(((TermPercent) term).getValue())).append('%');
      } else if (term instanceof TermLength) {
        final TermLength tl = (TermLength) term;
        final TermNumeric.Unit unit = tl.getUnit();
        sb.append(formatCssNumber(tl.getValue()));
        if (unit != null && unit != TermNumeric.Unit.none) {
          sb.append(unit.value());
        }
      } else if (term != null) {
        sb.append(term.toString());
      }
    }
    return sb.toString();
  }

  private static String formatCssNumber(final Number n) {
    if (n == null) {
      return "";
    }
    final double d = n.doubleValue();
    if (Double.isFinite(d) && d == Math.rint(d) && Math.abs(d) <= Long.MAX_VALUE) {
      return Long.toString((long) d);
    }
    return n.toString();
  }

  public String getBorder() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderCollapse() {
    return helperGetProperty("border-collapse");
  }

  public String getBorderColor() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderSpacing() {
    return helperGetValue("border-spacing");
  }

  public String getBorderStyle() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderTop() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderRight() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderBottom() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderLeft() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBorderTopColor() {
    return helperTryBoth("border-top-color");
  }

  public String getBorderRightColor() {
    return helperTryBoth("border-right-color");
  }

  public String getBorderBottomColor() {
    return helperTryBoth("border-bottom-color");
  }

  public String getBorderLeftColor() {
    return helperTryBoth("border-left-color");
  }

  public String getBorderTopStyle() {
    return helperGetProperty("border-top-style");
  }

  public String getBorderRightStyle() {
    return helperGetProperty("border-right-style");
  }

  public String getBorderBottomStyle() {
    return helperGetProperty("border-bottom-style");
  }

  public String getBorderLeftStyle() {
    return helperGetProperty("border-left-style");
  }

  public String getBorderTopWidth() {
    final String width = helperTryBoth("border-top-width");
    // TODO
    // temp hack to support border thin/medium/thick
    // need to implement it at the place where it is actually being processed
    return border2Pixel(width);
  }

  public String getBorderRightWidth() {
    final String width = helperTryBoth("border-right-width");
    // TODO
    // temp hack to support border thin/medium/thick
    // need to implement it at the place where it is actually being processed
    return border2Pixel(width);
  }

  public String getBorderBottomWidth() {
    final String width = helperTryBoth("border-bottom-width");
    // TODO
    // temp hack to support border thin/medium/thick
    // need to implement it at the place where it is actually being processed
    return border2Pixel(width);
  }

  public String getBorderLeftWidth() {
    final String width = helperTryBoth("border-left-width");
    // TODO
    // temp hack to support border thin/medium/thick
    // need to implement it at the place where it is actually being processed
    return border2Pixel(width);
  }

  // TODO
  // temp hack to support border thin/medium/thick
  // this method should be removed once it is implemented where border is actually processed
  private static String border2Pixel(final String width) {
    if (width != null) {
      if ("thin".equalsIgnoreCase(width)) {
        return HtmlValues.BORDER_THIN_SIZE;
      }
      if ("medium".equalsIgnoreCase(width)) {
        return HtmlValues.BORDER_MEDIUM_SIZE;
      }
      if ("thick".equalsIgnoreCase(width)) {
        return HtmlValues.BORDER_THICK_SIZE;
      }
    }
    return width;
  }

  public String getBorderWidth() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getBottom() {
    return helperTryBoth("bottom");
  }

  public String getCaptionSide() {
    return helperGetProperty("caption-side");
  }

  public String getClear() {
    return helperGetProperty("clear");
  }

  public String getClip() {
    return helperTryBoth("clip");
  }

  public String getColor() {
    return helperTryBoth("color");
  }

  public String getContent() {
    return helperTryBoth("content");
  }

  public String getCounterIncrement() {
    return helperTryBoth("couter-increment");
  }

  public String getCounterReset() {
    return helperTryBoth("couter-reset");
  }

  public String getCue() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getCueAfter() {
    return helperTryBoth("cue-after");
  }

  public String getCueBefore() {
    return helperTryBoth("cue-before");
  }

  public String getCursor() {
    return helperGetProperty("cursor");
  }

  public String getDirection() {
    return helperGetProperty("direction");
  }

  public String getDisplay() {
    return helperGetProperty("display");
  }

  public String getElevation() {
    return helperTryBoth("elevation");
  }

  public String getEmptyCells() {
    return helperGetProperty("empty-cells");
  }

  public String getCssFloat() {
    return this.getFloat();
  }

  public String getFont() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getFontFamily() {
    return helperTryBoth("font-family");
  }

  public String getFontSize() {
    return helperTryBoth("font-size");
  }

  public String getFontSizeAdjust() {
    return helperTryBoth("font-adjust");
  }

  public String getFontStretch() {
    return helperGetProperty("font-stretch");
  }

  public String getFontStyle() {
    return helperGetProperty("font-style");
  }

  public String getFontVariant() {
    return helperGetProperty("font-variant");
  }

  public String getFontWeight() {
    return helperGetProperty("font-weight");
  }

  public String getHeight() {
    return helperGetValue("height");
  }

  public String getLeft() {
    return helperTryBoth("left");
  }

  public String getLetterSpacing() {
    return helperTryBoth("letter-spacing");
  }

  public String getLineHeight() {
    return helperTryBoth("line-height");
  }

  public String getListStyle() {
    final String listStyleType = getListStyleType();
    final String listStylePosition = getListStylePosition();
    final StringBuilder listStyle = new StringBuilder();

    if ((listStyleType != null) && !("null".equals(listStyleType))) {
      listStyle.append(listStyleType);
    }

    if ((listStylePosition != null) && !("null".equals(listStylePosition))) {
      listStyle.append(" " + listStylePosition);
    }

    final String listStyleText = listStyle.toString().trim();
    return listStyleText.length() == 0 ? null : listStyleText;
  }

  public String getListStyleImage() {
    return helperTryBoth("list-style-image");
  }

  public String getListStylePosition() {
    return helperGetProperty("list-style-position");
  }

  public String getListStyleType() {
    return helperGetProperty("list-style-type");
  }

  public String getMargin() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getMarginTop() {
    return helperTryBoth("margin-top");
  }

  public String getMarginRight() {
    return helperTryBoth("margin-right");
  }

  public String getMarginBottom() {
    return helperTryBoth("margin-bottom");
  }

  public String getMarginLeft() {
    return helperTryBoth("margin-left");
  }

  public String getMarkerOffset() {
    return helperTryBoth("marker-offset");
  }

  public String getMarks() {
    return helperGetProperty("marks");
  }

  public String getMaxHeight() {
    return helperTryBoth("max-height");
  }

  public String getMaxWidth() {
    return helperTryBoth("max-width");
  }

  public String getMinHeight() {
    return helperTryBoth("min-height");
  }

  public String getMinWidth() {
    return helperTryBoth("min-width");
  }

  public String getOrphans() {
    return helperGetValue("orphans");
  }

  public String getOutline() {
    final String color = getOutlineColor();
    final String style = getOutlineStyle();
    final String width = getOutlineWidth();
    final StringBuilder sb = new StringBuilder();
    if (color != null && !color.isEmpty()) {
      sb.append(color);
    }
    if (style != null && !style.isEmpty()) {
      if (sb.length() > 0) {
        sb.append(' ');
      }
      sb.append(style);
    }
    if (width != null && !width.isEmpty()) {
      if (sb.length() > 0) {
        sb.append(' ');
      }
      sb.append(width);
    }
    if (sb.length() == 0) {
      return nullIfAbsent ? null : "";
    }
    return sb.toString();
  }

  public String getOutlineColor() {
    return helperTryBoth("outline-color");
  }

  public String getOutlineStyle() {
    return helperGetProperty("outline-style");
  }

  public String getOutlineWidth() {
    final String width = helperTryBoth("outline-width");
    return border2Pixel(width);
  }

  public String getOverflow() {
    return helperGetProperty("overflow");
  }

  public String getPadding() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getPaddingTop() {
    return helperGetValue("padding-top");
  }

  public String getPaddingRight() {
    return helperGetValue("padding-right");
  }

  public String getPaddingBottom() {
    return helperGetValue("padding-bottom");
  }

  public String getPaddingLeft() {
    return helperGetValue("padding-left");
  }

  public String getPage() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getPageBreakAfter() {
    return helperGetProperty("page-break-after");
  }

  public String getPageBreakBefore() {
    return helperGetProperty("page-break-before");
  }

  public String getPageBreakInside() {
    return helperGetProperty("page-break-inside");
  }

  public String getPause() {
    return helperGetValue("pause");
  }

  public String getPauseAfter() {
    return helperGetValue("pause-after");
  }

  public String getPauseBefore() {
    return helperGetValue("pause-before");
  }

  public String getPitch() {
    return helperTryBoth("pitch");
  }

  public String getPitchRange() {
    return helperGetValue("pitchRange");
  }

  public String getPlayDuring() {
    return helperTryBoth("play-during");
  }

  public String getPosition() {
    return helperGetProperty("position");
  }

  public String getQuotes() {
    return helperTryBoth("quotes");
  }

  public String getRichness() {
    return helperGetValue("richness");
  }

  public String getRight() {
    return helperTryBoth("right");
  }

  public String getSize() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getSpeak() {
    return helperGetProperty("speak");
  }

  public String getSpeakHeader() {
    return helperGetProperty("speak-header");
  }

  public String getSpeakNumeral() {
    return helperGetProperty("speak-numeral");
  }

  public String getSpeakPunctuation() {
    return helperGetProperty("speak-punctuation");
  }

  public String getSpeechRate() {
    return helperTryBoth("speech-rate");
  }

  public String getStress() {
    return helperGetValue("stress");
  }

  public String getTableLayout() {
    return helperGetProperty("table-layout");
  }

  public String getTextAlign() {
    return helperGetProperty("text-align");
  }

  public String getTextDecoration() {
    return helperTryBoth("text-decoration");
  }

  public String getTextIndent() {
    return helperGetValue("text-indent");
  }

  public String getTextShadow() {
    // TODO need to implement this method
    throw new UnsupportedOperationException();
  }

  public String getTextTransform() {
    return helperGetProperty("text-transform");
  }

  public String getTop() {
    return helperTryBoth("top");
  }

  public String getUnicodeBidi() {
    return helperGetProperty("unicode-bidi");
  }

  public String getVerticalAlign() {
    return helperGetProperty("vertical-align");
  }

  public String getVisibility() {
    return helperGetProperty("visibility");
  }

  public String getVoiceFamily() {
    return helperTryBoth("voice-family");
  }

  public String getVolume() {
    return helperTryBoth("volume");
  }

  public String getWhiteSpace() {
    return helperGetProperty("white-space");
  }

  public String getWidows() {
    return helperGetValue("widows");
  }

  public String getWidth() {
    return helperGetValue("width");
  }

  public String getWordSpacing() {
    return helperTryBoth("word-spacing");
  }

  @HideFromJS
  public @Nullable Integer getZIndexValue() {
    final NodeData nodeData = getNodeData();
    if (nodeData == null) {
      return null;
    }
    final CSSProperty.ZIndex prop = nodeData.getProperty("z-index", true);
    if (prop != CSSProperty.ZIndex.integer) {
      return null;
    }
    final Term<?> val = nodeData.getValue("z-index", true);
    if (val instanceof TermInteger) {
      return Integer.valueOf(((TermInteger) val).getIntValue());
    }
    if (val instanceof TermNumeric) {
      return Integer.valueOf(((TermNumeric<?>) val).getValue().intValue());
    }
    if (val != null) {
      final String s = val.toString().trim();
      try {
        return Integer.valueOf(Integer.parseInt(s));
      } catch (final NumberFormatException err) {
        try {
          return Integer.valueOf((int) Float.parseFloat(s));
        } catch (final NumberFormatException ignored) {
          return null;
        }
      }
    }
    return null;
  }

  public String getZIndex() {
    final NodeData nodeData = getNodeData();
    if (nodeData == null) {
      return nullIfAbsent ? null : "";
    }
    final CSSProperty.ZIndex prop = nodeData.getProperty("z-index", true);
    if (prop == null) {
      return nullIfAbsent ? null : "";
    }
    if (prop == CSSProperty.ZIndex.integer) {
      final Integer zVal = getZIndexValue();
      return zVal != null ? Integer.toString(zVal.intValue()) : "auto";
    }
    return prop.toString();
  }

  public String getOverlayColor() {
    return this.overlayColor;
  }

  public void setOverlayColor(final String value) {
    this.overlayColor = value;
    this.context.informLookInvalid();
  }

  // TODO references to this in internal code can use a more specific method.
  //      (we can implement specific methods like we have for other properties)
  @HideFromJS
  public String getPropertyValueInternal(final String string) {
    return helperGetProperty(string);
  }

  /**
   * Returns a value explicitly declared on this element (without inheriting
   * from ancestors), or {@code null} when absent.
   */
  @HideFromJS
  public @Nullable String getDeclaredPropertyValue(final String propertyName) {
    final NodeData nodeData = getNodeData();
    if (nodeData == null) {
      return null;
    }
    final Term<?> value = nodeData.getValue(propertyName, false);
    if (value != null) {
      final String text = value.toString().trim();
      if (!text.isEmpty()) {
        return text;
      }
    }
    final CSSProperty property = nodeData.getProperty(propertyName, false);
    if (property != null) {
      final String text = property.toString().trim();
      if (!text.isEmpty()) {
        return text;
      }
    }
    return null;
  }

  public String getPropertyValue(final String string) {
    if ("background-size".equalsIgnoreCase(string)) {
      return getBackgroundSize();
    }
    if (string != null && string.startsWith("--")) {
      final NodeData nodeData = getNodeData();
      if (nodeData == null) {
        return null;
      }
      final List<Term<?>> terms = nodeData.getCustomProperties().get(string);
      if (terms == null) {
        return null;
      }
      final StringBuilder sb = new StringBuilder();
      for (int i = 0; i < terms.size(); i++) {
        if (i > 0) {
          sb.append(' ');
        }
        sb.append(terms.get(i));
      }
      return sb.toString().trim();
    }
    return helperTryBoth(string);
  }

  public String getFloat() {
    return helperGetProperty("float");
  }

  abstract protected NodeData getNodeData();

  private String helperGetValue(final String propertyName) {
    final NodeData nodeData = getNodeData();
    if (nodeData != null) {
      final Term<?> value = nodeData.getValue(propertyName, true);
      // The trim() is a temporary work around for #154
      return value == null ? null : value.toString().trim();
    } else {
      return nullIfAbsent ? null : "";
    }
  }

  private String helperGetProperty(final String propertyName) {
    final NodeData nodeData = getNodeData();
    if (nodeData != null) {
      final CSSProperty property = nodeData.getProperty(propertyName, true);
      // final CSSProperty property = nodeData.getProperty(propertyName);
      return property == null ? null : property.toString();
    } else {
      return nullIfAbsent ? null : "";
    }
  }

  @HideFromJS
  public String helperTryBoth(final String propertyName) {
    // These two implementations were deprecated after the changes in https://github.com/radkovo/jStyleParser/issues/50

    /* Original
    final String value = helperGetValue(propertyName);
    return value == null ? helperGetProperty(propertyName) : value;
    */

    /* Corrected (equivalent to below implementation, but less optimal)
    final String property = helperGetProperty(propertyName);
    return property == null || property.isEmpty() ? helperGetValue(propertyName) : property;
    */

    final NodeData nodeData = getNodeData();
    if (nodeData == null) {
      return null;
    }
    return nodeData.getAsString(propertyName, true);
  }
}
