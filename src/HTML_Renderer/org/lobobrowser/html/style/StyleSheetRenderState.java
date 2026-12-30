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
 * Created on Apr 16, 2005
 */
package org.lobobrowser.html.style;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Toolkit;
import java.awt.font.GlyphVector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringTokenizer;

import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.renderer.LineBreak;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.gui.ColorFactory;
import org.lobobrowser.util.gui.FontFactory;
import org.w3c.dom.Element;
import org.w3c.dom.css.CSS2Properties;
import org.w3c.dom.html.HTMLElement;

import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.css.TermIdent;
import cz.vutbr.web.css.TermLength;
import cz.vutbr.web.css.TermList;
import cz.vutbr.web.css.TermNumeric;
import cz.vutbr.web.css.TermPercent;
import cz.vutbr.web.css.TermPropertyValue;

/**
 * @author J. H. S.
 */
public class StyleSheetRenderState implements RenderState {
  private static final FontFactory FONT_FACTORY = FontFactory.getInstance();
  // Default font needs to be something that displays in all languages.
  // Serif, SansSerif, Monospaced.
  private static final String DEFAULT_FONT_FAMILY = "SansSerif";
  private static final Font DEFAULT_FONT = FONT_FACTORY.getFont(DEFAULT_FONT_FAMILY, null, null, null, HtmlValues.DEFAULT_FONT_SIZE, null,
      null);
  protected static final HtmlInsets INVALID_INSETS = new HtmlInsets();
  protected static final BackgroundInfo INVALID_BACKGROUND_INFO = new BackgroundInfo();
  protected static final BorderInfo INVALID_BORDER_INFO = new BorderInfo();
  protected static final OutlineInfo INVALID_OUTLINE_INFO = new OutlineInfo(HtmlValues.BORDER_STYLE_NONE, null, 0);
  protected static final Color INVALID_COLOR = new Color(100, 0, 100);

  protected final HTMLElementImpl element;
  protected final HTMLDocumentImpl document;
  protected final RenderState prevRenderState;

  private Font iFont;
  private float iComputedFontSize = -1f;
  private FontMetrics iFontMetrics;
  private LineHeightInfo iLineHeightInfo = null;
  private int iLineHeight = -1;
  private Color iColor;
  private Color iBackgroundColor = INVALID_COLOR;
  private Color iTextBackgroundColor = INVALID_COLOR;
  private Color iOverlayColor = INVALID_COLOR;
  private int iTextDecoration = -1;
  private int iTextTransform = -1;
  private int iBlankWidth = -1;
  private boolean iHighlight;

  protected BackgroundInfo iBackgroundInfo = INVALID_BACKGROUND_INFO;

  public StyleSheetRenderState(final RenderState prevRenderState, final HTMLElementImpl element) {
    this.prevRenderState = prevRenderState;
    this.element = element;
    this.document = (HTMLDocumentImpl) element.getOwnerDocument();
  }

  public StyleSheetRenderState(final HTMLDocumentImpl document) {
    this.prevRenderState = null;
    this.element = null;
    this.document = document;
  }

  // public TextRenderState(RenderState prevRenderState) {
  // this.css2properties = new CSS2PropertiesImpl(this);
  // this.prevRenderState = prevRenderState;
  // }

  protected int getDefaultDisplay() {
    return DISPLAY_INLINE;
  }

  private Integer iDisplay;

  public int getDisplay() {
    final Integer d = this.iDisplay;
    if (d != null) {
      return d.intValue();
    }
    final CSS2Properties props = this.getCssProperties();
    final String displayText = props == null ? null : props.getDisplay();
    int displayInt;
    if (displayText != null) {
      final String displayTextTL = displayText.toLowerCase();
      if ("block".equals(displayTextTL)) {
        displayInt = DISPLAY_BLOCK;
      } else if ("inline".equals(displayTextTL)) {
        displayInt = DISPLAY_INLINE;
      } else if ("none".equals(displayTextTL)) {
        displayInt = DISPLAY_NONE;
      } else if ("list-item".equals(displayTextTL)) {
        displayInt = DISPLAY_LIST_ITEM;
      } else if ("table-row-group".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_ROW_GROUP;
      } else if ("table-header-group".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_HEADER_GROUP;
      } else if ("table-footer-group".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_FOOTER_GROUP;
      } else if ("table".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE;
      } else if ("inline-table".equals(displayTextTL)) {
        displayInt = DISPLAY_INLINE_TABLE;
      } else if ("table-cell".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_CELL;
      } else if ("table-row".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_ROW;
      } else if ("inline-block".equals(displayTextTL)) {
        displayInt = DISPLAY_INLINE_BLOCK;
      } else if ("table-column".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_COLUMN;
      } else if ("table-column-group".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_COLUMN_GROUP;
      } else if ("table-caption".equals(displayTextTL)) {
        displayInt = DISPLAY_TABLE_CAPTION;
      } else if ("flex".equals(displayTextTL)) {
        displayInt = DISPLAY_FLEX;
      } else if ("inline-flex".equals(displayTextTL)) {
        displayInt = DISPLAY_INLINE_FLEX;
      } else if ("flow-root".equals(displayTextTL)) {
        displayInt = DISPLAY_FLOW_ROOT;
      } else {
        displayInt = this.getDefaultDisplay();
      }
    } else {
      displayInt = this.getDefaultDisplay();
    }
    this.iDisplay = Integer.valueOf(displayInt);
    return displayInt;
  }

  public int getFontBase() {
    return 3;
  }

  public void repaint() {
    // Dummy implementation
  }

  protected final JStyleProperties getCssProperties() {
    final HTMLElementImpl element = this.element;
    return element == null ? null : element.getCurrentStyle();
  }

  public void invalidate() {
    final Map<String, WordInfo> map = this.iWordInfoMap;
    if (map != null) {
      map.clear();
    }
    this.iFont = null;
    this.iComputedFontSize = -1f;
    this.iFontMetrics = null;
    this.iLineHeightInfo = null;
    this.iLineHeight = -1;
    this.iColor = null;
    this.iTextDecoration = -1;
    this.iBlankWidth = -1;
    this.alignXPercent = -1;
    this.iBackgroundColor = INVALID_COLOR;
    this.iTextBackgroundColor = INVALID_COLOR;
    this.iOverlayColor = INVALID_COLOR;
    this.iBackgroundInfo = INVALID_BACKGROUND_INFO;
    this.iDisplay = null;
    this.iTextIndentText = null;
    this.iWhiteSpace = null;
    this.marginInsets = INVALID_INSETS;
    this.paddingInsets = INVALID_INSETS;
    this.overflowX = -1;
    this.overflowY = -1;
    this.borderInfo = INVALID_BORDER_INFO;
    this.outlineInfo = INVALID_OUTLINE_INFO;
    this.cachedFlexDirection = null;
    this.cachedFlexWrap = null;
    this.cachedJustifyContent = null;
    this.cachedAlignItems = null;
    this.cachedAlignContent = null;
    this.cachedAlignSelf = null;
    this.cachedFlexGrow = null;
    this.cachedFlexShrink = null;
    this.cachedFlexBasisType = null;
    this.cachedFlexBasisValue = INVALID_FLEX_BASIS_VALUE;
    this.cachedOrder = null;
    this.cachedBoxSizing = null;
    this.cachedRowGap = INVALID_GAP_VALUE;
    this.cachedColumnGap = INVALID_GAP_VALUE;
    // Should NOT invalidate parent render state.
  }

  protected float getFontScale() {
    final HTMLDocumentImpl doc = this.document;
    if (doc != null) {
      final UserAgentContext uac = doc.getUserAgentContext();
      if (uac != null) {
        final float scale = uac.getFontScale();
        if (Float.isFinite(scale) && (scale > 0f)) {
          return scale;
        }
      }
    }
    return 1.0f;
  }

  protected int getMinimumFontSize() {
    final HTMLDocumentImpl doc = this.document;
    if (doc != null) {
      final UserAgentContext uac = doc.getUserAgentContext();
      if (uac != null) {
        final int minSize = uac.getMinimumFontSize();
        if (minSize >= 0) {
          return minSize;
        }
      }
    }
    return HtmlValues.MINIMUM_FONT_SIZE_PIXELS;
  }

  private Font getDefaultFont() {
    final float scale = this.getFontScale();
    final int minFontSize = this.getMinimumFontSize();
    final float scaledSize = HtmlValues.clampFontSize(HtmlValues.DEFAULT_FONT_SIZE * scale, minFontSize);
    if (Float.compare(scaledSize, HtmlValues.DEFAULT_FONT_SIZE) == 0) {
      return DEFAULT_FONT;
    }
    final HTMLDocumentImpl doc = this.document;
    final Set<Locale> locales = doc == null ? null : doc.getLocales();
    return FONT_FACTORY.getFont(DEFAULT_FONT_FAMILY, null, null, null, scaledSize, locales, null);
  }

  public float getComputedFontSize() {
    if (this.iComputedFontSize >= 0f) {
      return this.iComputedFontSize;
    }
    final float fontScale = this.getFontScale();
    final float defaultSize = HtmlValues.DEFAULT_FONT_SIZE * fontScale;
    final JStyleProperties style = this.getCssProperties();
    final RenderState prs = this.prevRenderState;
    final String newFontSize = style == null ? null : style.getFontSize();
    float fs;
    if (newFontSize != null) {
      if ("inherit".equalsIgnoreCase(newFontSize.trim())) {
        fs = prs != null ? prs.getComputedFontSize() : defaultSize;
      } else {
        try {
          fs = HtmlValues.getUnclampedFontSize(newFontSize, prs, fontScale);
        } catch (final Exception err) {
          fs = defaultSize;
        }
      }
    } else if (prs != null) {
      fs = prs.getComputedFontSize();
    } else {
      fs = defaultSize;
    }
    if (fs < 0f) {
      fs = defaultSize;
    }
    this.iComputedFontSize = fs;
    return fs;
  }

  public float getRootFontSize() {
    if ((this.element == null) || (this.document == null)) {
      return HtmlValues.DEFAULT_FONT_SIZE * this.getFontScale();
    }
    final Element root = this.document.getDocumentElement();
    if (root instanceof HTMLElementImpl) {
      return ((HTMLElementImpl) root).getRenderState().getComputedFontSize();
    }
    return HtmlValues.DEFAULT_FONT_SIZE * this.getFontScale();
  }

  public Font getFont() {
    Font f = this.iFont;
    if (f != null) {
      return f;
    }
    final JStyleProperties style = this.getCssProperties();
    final RenderState prs = this.prevRenderState;
    if (style == null) {
      if (prs != null) {
        final Font font = prs.getFont();
        return font;
      }
      f = this.getDefaultFont();
      this.iFont = f;
      return f;
    }
    Float fontSize = null;
    String fontStyle = null;
    String fontVariant = null;
    String fontWeight = null;
    String fontFamily = null;

    final String newFontSize = style.getFontSize();
    final String newFontFamily = style.getFontFamily();
    final String newFontStyle = style.getFontStyle();
    final String newFontVariant = style.getFontVariant();
    final String newFontWeight = style.getFontWeight();
    final String verticalAlign = style.getVerticalAlign();
    final boolean isSuper = (verticalAlign != null) && verticalAlign.equalsIgnoreCase("super");
    final boolean isSub = (verticalAlign != null) && verticalAlign.equalsIgnoreCase("sub");
    if ((newFontSize == null) && (newFontWeight == null) && (newFontStyle == null) && (newFontFamily == null) && (newFontVariant == null)) {
      if (!isSuper && !isSub) {
        if (prs != null) {
          return prs.getFont();
        } else {
          f = this.getDefaultFont();
          this.iFont = f;
          return f;
        }
      }
    }
    fontSize = Float.valueOf(HtmlValues.clampFontSize(this.getComputedFontSize(), this.getMinimumFontSize()));
    if (newFontFamily != null) {
      fontFamily = newFontFamily;
    }
    if (fontFamily == null) {
      fontFamily = DEFAULT_FONT_FAMILY;
    }
    if (newFontStyle != null) {
      fontStyle = newFontStyle;
    }
    if (newFontVariant != null) {
      fontVariant = newFontVariant;
    }
    if (newFontWeight != null) {
      fontWeight = newFontWeight;
    }
    final HTMLDocumentImpl document = this.document;
    final Set<Locale> locales = document == null ? null : document.getLocales();

    Integer superscript = null;
    if (isSuper) {
      superscript = Integer.valueOf(1);
    } else if (isSub) {
      superscript = Integer.valueOf(-1);
    }
    f = FONT_FACTORY.getFont(fontFamily, fontStyle, fontVariant, fontWeight, fontSize.floatValue(), locales, superscript);
    this.iFont = f;
    return f;
  }

  public Color getColor() {
    Color c = this.iColor;
    if (c != null) {
      return c;
    }
    final JStyleProperties props = this.getCssProperties();
    String colorValue = props == null ? null : props.getColor();
    if ((colorValue == null) || "".equals(colorValue)) {
      colorValue = "black";
    }
    c = ColorFactory.getInstance().getColor(colorValue);
    if (c == null) {
      c = this.prevRenderState != null ? this.prevRenderState.getColor() : Color.BLACK;
    }
    this.iColor = c;
    return c;
  }

  public Color getBackgroundColor() {
    final Color c = this.iBackgroundColor;
    if (c != INVALID_COLOR) {
      return c;
    }
    Color localColor;
    final BackgroundInfo binfo = this.getBackgroundInfo();
    localColor = binfo == null ? null : binfo.backgroundColor;
    this.iBackgroundColor = localColor;
    return localColor;
  }

  public Color getTextBackgroundColor() {
    final Color c = this.iTextBackgroundColor;
    if (c != INVALID_COLOR) {
      return c;
    }
    Color localColor;
    if (this.getDisplay() != DISPLAY_INLINE) {
      // Background painted by block.
      localColor = null;
    } else {
      final BackgroundInfo binfo = this.getBackgroundInfo();
      localColor = binfo == null ? null : binfo.backgroundColor;
    }
    this.iTextBackgroundColor = localColor;
    return localColor;
  }

  public Color getOverlayColor() {
    Color c = this.iOverlayColor;
    if (c != INVALID_COLOR) {
      return c;
    }
    final JStyleProperties props = this.getCssProperties();
    String colorValue = props == null ? null : props.getOverlayColor();
    if ((colorValue == null) || (colorValue.length() == 0)) {
      colorValue = null;
    }
    c = colorValue == null ? null : ColorFactory.getInstance().getColor(colorValue);
    this.iOverlayColor = c;
    return c;
  }

  public int getTextDecorationMask() {
    int td = this.iTextDecoration;
    if (td != -1) {
      return td;
    }
    final JStyleProperties props = this.getCssProperties();
    final String tdText = props == null ? null : props.getTextDecoration();
    td = 0;
    if (tdText != null) {
      final StringTokenizer tok = new StringTokenizer(tdText.toLowerCase(), ", \t\n\r");
      while (tok.hasMoreTokens()) {
        final String token = tok.nextToken();
        if ("none".equals(token)) {
          // continue
        } else if ("underline".equals(token)) {
          td |= RenderState.MASK_TEXTDECORATION_UNDERLINE;
        } else if ("line-through".equals(token)) {
          td |= RenderState.MASK_TEXTDECORATION_LINE_THROUGH;
        } else if ("blink".equals(token)) {
          td |= RenderState.MASK_TEXTDECORATION_BLINK;
        } else if ("overline".equals(token)) {
          td |= RenderState.MASK_TEXTDECORATION_OVERLINE;
        }
      }
    }
    this.iTextDecoration = td;
    return td;
  }

  public int getTextTransform() {
    int tt = this.iTextTransform;
    if (tt != -1) {
      return tt;
    }
    final JStyleProperties props = this.getCssProperties();
    final String tdText = props == null ? null : props.getTextTransform();
    tt = 0;
    if (tdText != null) {
      if ("none".equals(tdText)) {
        // continue
      } else if ("capitalize".equals(tdText)) {
        tt = TEXTTRANSFORM_CAPITALIZE;
      } else if ("uppercase".equals(tdText)) {
        tt = TEXTTRANSFORM_UPPERCASE;
      } else if ("lowercase".equals(tdText)) {
        tt = TEXTTRANSFORM_LOWERCASE;
      }
      // TODO how the explicit "inherit" value is to be handled?
      // Who is responsible for CSS cascading?
      // ... painting code? prevRenderState?
      //
      // else if("inherit".equals(tdText)) {
      // tt = TEXTTRANSFORM_INHERIT;
      // }
    }
    this.iTextTransform = tt;
    return tt;
  }

  public final FontMetrics getFontMetrics() {
    FontMetrics fm = this.iFontMetrics;
    if (fm == null) {
      // TODO getFontMetrics deprecated. How to get text width?
      fm = Toolkit.getDefaultToolkit().getFontMetrics(this.getFont());
      this.iFontMetrics = fm;
    }
    return fm;
  }

  private LineHeightInfo getInheritedLineHeightInfo() {
    return this.prevRenderState != null ? this.prevRenderState.getLineHeightInfo() : LineHeightInfo.NORMAL;
  }

  @Override
  public LineHeightInfo getLineHeightInfo() {
    final LineHeightInfo cached = this.iLineHeightInfo;
    if (cached != null) {
      return cached;
    }
    LineHeightInfo result = null;
    if ((this.element == null) || !this.element.isLineHeightExplicitlyInherited()) {
      final NodeData nodeData = getNodeDataOrNull();
      final CSSProperty.LineHeight prop = nodeData == null ? null : nodeData.getProperty("line-height", false);
      if ((prop == CSSProperty.LineHeight.NORMAL) || (prop == CSSProperty.LineHeight.INITIAL)) {
        result = LineHeightInfo.NORMAL;
      } else if ((prop == CSSProperty.LineHeight.number) && (nodeData != null)) {
        final Term<?> val = nodeData.getValue(Term.class, "line-height", false);
        if ((val != null) && (val.getValue() instanceof Number)) {
          final double factor = ((Number) val.getValue()).doubleValue();
          if (Double.isFinite(factor) && (factor >= 0.0)) {
            result = LineHeightInfo.ofNumber(factor);
          }
        }
      } else if ((prop == CSSProperty.LineHeight.percentage) && (nodeData != null)) {
        final Term<?> val = nodeData.getValue(Term.class, "line-height", false);
        if ((val != null) && (val.getValue() instanceof Number)) {
          final double pct = ((Number) val.getValue()).doubleValue();
          if (Double.isFinite(pct) && (pct >= 0.0)) {
            final double computedPx = (this.getComputedFontSize() * pct) / 100.0;
            result = LineHeightInfo.ofLength(computedPx);
          }
        }
      } else if ((prop == CSSProperty.LineHeight.length) && (nodeData != null)) {
        final Term<?> val = nodeData.getValue(Term.class, "line-height", false);
        if (val != null) {
          final int px = HtmlValues.getPixelSize(val.toString(), this, -1);
          if (px >= 0) {
            result = LineHeightInfo.ofLength(px);
          }
        }
      }
    }
    if (result == null) {
      result = getInheritedLineHeightInfo();
    }
    this.iLineHeightInfo = result;
    return result;
  }

  @Override
  public int getLineHeight() {
    final int cached = this.iLineHeight;
    if (cached != -1) {
      return cached;
    }
    final int lh = this.getLineHeightInfo().resolve(this);
    this.iLineHeight = lh;
    return lh;
  }

  public int getBlankWidth() {
    int bw = this.iBlankWidth;
    if (bw == -1) {
      bw = this.getFontMetrics().charWidth(' ');
      this.iBlankWidth = bw;
    }
    return bw;
  }

  /**
   * @return Returns the iHighlight.
   */
  public boolean isHighlight() {
    return this.iHighlight;
  }

  /**
   * @param highlight
   *          The iHighlight to set.
   */
  public void setHighlight(final boolean highlight) {
    this.iHighlight = highlight;
  }

  Map<String, WordInfo> iWordInfoMap = null;

  public final WordInfo getWordInfo(final String word) {
    // Expected to be called only in the GUI (rendering) thread.
    // No synchronization necessary.
    Map<String, WordInfo> map = this.iWordInfoMap;
    if (map == null) {
      map = new HashMap<>(1);
      this.iWordInfoMap = map;
    }
    WordInfo wi = map.get(word);
    if (wi != null) {
      return wi;
    }
    wi = new WordInfo();
    final FontMetrics fm = this.getFontMetrics();
    wi.fontMetrics = fm;
    wi.ascentPlusLeading = fm.getAscent() + fm.getLeading();
    wi.descent = fm.getDescent();
    wi.height = fm.getHeight();
    wi.width = fm.stringWidth(word);
    map.put(word, wi);
    return wi;
  }

  private int alignXPercent = -1;

  public int getAlignXPercent() {
    int axp = this.alignXPercent;
    if (axp != -1) {
      return axp;
    }
    final CSS2Properties props = this.getCssProperties();
    String textAlign = props == null ? null : props.getTextAlign();
    if ((textAlign == null) || (textAlign.length() == 0)) {
      // Fall back to align attribute.
      final HTMLElement element = this.element;
      if (element != null) {
        textAlign = element.getAttribute("align");
        if ((textAlign == null) || (textAlign.length() == 0)) {
          textAlign = null;
        }
      }
    }
    if (textAlign == null) {
      axp = 0;
    } else if ("center".equalsIgnoreCase(textAlign)) {
      axp = 50;
    } else if ("right".equalsIgnoreCase(textAlign)) {
      axp = 100;
    } else {
      // TODO: justify, <string>
      axp = 0;
    }
    this.alignXPercent = axp;
    return axp;
  }

  public int getAlignYPercent() {
    // This is only settable in table cells.
    // TODO: Does it work with display: table-cell?
    return 0;
  }

  private Map<String, ArrayList<Integer>> counters = null;

  public int getCount(final String counter, final int nesting) {
    // Expected to be called only in GUI thread.
    final RenderState prs = this.prevRenderState;
    if (prs != null) {
      return prs.getCount(counter, nesting);
    }
    final var counters = this.counters;
    if (counters == null) {
      return 0;
    }
    final var counterArray = counters.get(counter);
    if ((nesting < 0) || (nesting >= counterArray.size())) {
      return 0;
    }
    final Integer integer = counterArray.get(nesting);
    return integer == null ? 0 : integer.intValue();
  }

  public void resetCount(final String counter, final int nesting, final int value) {
    // Expected to be called only in the GUI thread.
    final RenderState prs = this.prevRenderState;
    if (prs != null) {
      prs.resetCount(counter, nesting, value);
    } else {
      var counters = this.counters;
      if (counters == null) {
        counters = new HashMap<>(2);
        this.counters = counters;
        counters.put(counter, new ArrayList<Integer>(0));
      }
      final var counterArray = counters.get(counter);
      while (counterArray.size() <= nesting) {
        counterArray.add(null);
      }
      counterArray.set(nesting, Integer.valueOf(value));
    }
  }

  public int incrementCount(final String counter, final int nesting) {
    // Expected to be called only in the GUI thread.
    final RenderState prs = this.prevRenderState;
    if (prs != null) {
      return prs.incrementCount(counter, nesting);
    }
    var counters = this.counters;
    if (counters == null) {
      counters = new HashMap<>(2);
      this.counters = counters;
      counters.put(counter, new ArrayList<Integer>(0));
    }
    final var counterArray = counters.get(counter);
    while (counterArray.size() <= nesting) {
      counterArray.add(null);
    }
    final Integer integer = counterArray.get(nesting);
    final int prevValue = integer == null ? 0 : integer.intValue();
    counterArray.set(nesting, Integer.valueOf(prevValue + 1));
    return prevValue;
  }

  public BackgroundInfo getBackgroundInfo() {
    {
      final BackgroundInfo binfo = this.iBackgroundInfo;
      if (binfo != INVALID_BACKGROUND_INFO) {
        return binfo;
      }
    }

    BackgroundInfo binfo = null;

    final JStyleProperties props = this.getCssProperties();
    if (props != null) {
      final String backgroundColorText = props.getBackgroundColor();
      if (backgroundColorText != null) {
        binfo = new BackgroundInfo();
        binfo.backgroundColor = ColorFactory.getInstance().getColor(backgroundColorText);
      }
      final String backgroundImageText = props.getBackgroundImage();
      if ((backgroundImageText != null) && (backgroundImageText.length() > 0)) {
        final java.net.URL backgroundImage = HtmlValues.getURIFromStyleValue(backgroundImageText);
        if (backgroundImage != null) {
          if (binfo == null) {
            binfo = new BackgroundInfo();
          }
          binfo.backgroundImage = backgroundImage;
        }
      }
      final String backgroundRepeatText = props.getBackgroundRepeat();
      if (backgroundRepeatText != null) {
        if (binfo == null) {
          binfo = new BackgroundInfo();
        }
        applyBackgroundRepeat(binfo, backgroundRepeatText);
      }
      final String backgroundPositionText = props.getBackgroundPosition();
      if (backgroundPositionText != null) {
        if (binfo == null) {
          binfo = new BackgroundInfo();
        }
        this.applyBackgroundPosition(binfo, backgroundPositionText);
      }
      final NodeData nodeData = props.getNodeData();
      if (nodeData != null) {
        binfo = this.applyBackgroundSize(binfo, nodeData);
      }
    }
    this.iBackgroundInfo = binfo;
    return binfo;
  }

  private String iTextIndentText = null;

  public String getTextIndentText() {
    String tiText = this.iTextIndentText;
    if (tiText != null) {
      return tiText;
    }
    final JStyleProperties props = this.getCssProperties();
    tiText = props == null ? null : props.getTextIndent();
    if (tiText == null) {
      tiText = "";
    }
    return tiText;
  }

  public int getTextIndent(final int availSize) {
    // No caching for this one.
    final String tiText = this.getTextIndentText();
    if (tiText.length() == 0) {
      return 0;
    } else {
      return HtmlValues.getPixelSize(tiText, this, 0, availSize);
    }
  }

  protected Integer iWhiteSpace;

  public int getWhiteSpace() {
    if (RenderThreadState.getState().overrideNoWrap) {
      return WS_NOWRAP;
    }
    final Integer ws = this.iWhiteSpace;
    if (ws != null) {
      return ws.intValue();
    }
    final JStyleProperties props = this.getCssProperties();
    final String whiteSpaceText = props == null ? null : props.getWhiteSpace();
    int wsValue;
    if (whiteSpaceText == null) {
      wsValue = WS_NORMAL;
    } else {
      final String whiteSpaceTextTL = whiteSpaceText.toLowerCase();
      if ("nowrap".equals(whiteSpaceTextTL)) {
        wsValue = WS_NOWRAP;
      } else if ("pre".equals(whiteSpaceTextTL)) {
        wsValue = WS_PRE;
      } else {
        wsValue = WS_NORMAL;
      }
    }
    this.iWhiteSpace = Integer.valueOf(wsValue);
    return wsValue;
  }

  protected HtmlInsets marginInsets = INVALID_INSETS;
  protected HtmlInsets paddingInsets = INVALID_INSETS;

  public HtmlInsets getMarginInsets() {
    HtmlInsets mi = this.marginInsets;
    if (mi != INVALID_INSETS) {
      return mi;
    }
    final JStyleProperties props = this.getCssProperties();
    if (props == null) {
      mi = null;
    } else {
      mi = HtmlValues.getMarginInsets(props, this);
    }
    this.marginInsets = mi;
    return mi;
  }

  public HtmlInsets getPaddingInsets() {
    HtmlInsets mi = this.paddingInsets;
    if (mi != INVALID_INSETS) {
      return mi;
    }
    final JStyleProperties props = this.getCssProperties();
    if (props == null) {
      mi = null;
    } else {
      mi = HtmlValues.getPaddingInsets(props, this);
      this.paddingInsets = mi;
    }
    return mi;
  }

  private static boolean isVerticalPositionKeyword(final String token) {
    return "top".equalsIgnoreCase(token) || "bottom".equalsIgnoreCase(token);
  }

  private static boolean isHorizontalPositionKeyword(final String token) {
    return "left".equalsIgnoreCase(token) || "right".equalsIgnoreCase(token);
  }

  private void applyBackgroundHorizontalPosition(final BackgroundInfo binfo, final String xposition) {
    if (xposition.endsWith("%")) {
      binfo.backgroundXPositionAbsolute = false;
      try {
        binfo.backgroundXPosition = (int) Double.parseDouble(xposition.substring(0, xposition.length() - 1).trim());
      } catch (final NumberFormatException nfe) {
        binfo.backgroundXPosition = 0;
      }
    } else if ("center".equalsIgnoreCase(xposition)) {
      binfo.backgroundXPositionAbsolute = false;
      binfo.backgroundXPosition = 50;
    } else if ("right".equalsIgnoreCase(xposition)) {
      binfo.backgroundXPositionAbsolute = false;
      binfo.backgroundXPosition = 100;
    } else if ("left".equalsIgnoreCase(xposition)) {
      binfo.backgroundXPositionAbsolute = false;
      binfo.backgroundXPosition = 0;
    } else {
      binfo.backgroundXPositionAbsolute = true;
      binfo.backgroundXPosition = HtmlValues.getPixelSize(xposition, this, 0);
    }
  }

  private void applyBackgroundVerticalPosition(final BackgroundInfo binfo, final String yposition) {
    if (yposition.endsWith("%")) {
      binfo.backgroundYPositionAbsolute = false;
      try {
        binfo.backgroundYPosition = (int) Double.parseDouble(yposition.substring(0, yposition.length() - 1).trim());
      } catch (final NumberFormatException nfe) {
        binfo.backgroundYPosition = 0;
      }
    } else if ("center".equalsIgnoreCase(yposition)) {
      binfo.backgroundYPositionAbsolute = false;
      binfo.backgroundYPosition = 50;
    } else if ("bottom".equalsIgnoreCase(yposition)) {
      binfo.backgroundYPositionAbsolute = false;
      binfo.backgroundYPosition = 100;
    } else if ("top".equalsIgnoreCase(yposition)) {
      binfo.backgroundYPositionAbsolute = false;
      binfo.backgroundYPosition = 0;
    } else {
      binfo.backgroundYPositionAbsolute = true;
      binfo.backgroundYPosition = HtmlValues.getPixelSize(yposition, this, 0);
    }
  }

  void applyBackgroundPosition(final BackgroundInfo binfo, final String position) {
    binfo.backgroundXPositionAbsolute = false;
    binfo.backgroundYPositionAbsolute = false;
    binfo.backgroundXPosition = 50;
    binfo.backgroundYPosition = 50;
    final StringTokenizer tok = new StringTokenizer(position, " \t\r\n");
    if (tok.hasMoreTokens()) {
      final String first = tok.nextToken();
      if (tok.hasMoreTokens()) {
        final String second = tok.nextToken();
        if (isVerticalPositionKeyword(first) || isHorizontalPositionKeyword(second)) {
          this.applyBackgroundVerticalPosition(binfo, first);
          this.applyBackgroundHorizontalPosition(binfo, second);
        } else {
          this.applyBackgroundHorizontalPosition(binfo, first);
          this.applyBackgroundVerticalPosition(binfo, second);
        }
      } else if (isVerticalPositionKeyword(first)) {
        this.applyBackgroundVerticalPosition(binfo, first);
      } else {
        this.applyBackgroundHorizontalPosition(binfo, first);
      }
    }
  }

  // private void applyBackground(BackgroundInfo binfo, String background,
  // CSSStyleDeclaration declaration) {
  // String[] tokens = HtmlValues.splitCssValue(background);
  // boolean hasXPosition = false;
  // for(int i = 0; i < tokens.length; i++) {
  // String token = tokens[i];
  // if(ColorFactory.getInstance().isColor(token)) {
  // binfo.backgroundColor = ColorFactory.getInstance().getColor(token);
  // }
  // else if(HtmlValues.isUrl(token)) {
  // binfo.backgroundImage = HtmlValues.getURIFromStyleValue(token, declaration,
  // this.document);
  // }
  // else if(isBackgroundRepeat(token)) {
  // this.applyBackgroundRepeat(binfo, token);
  // }
  // else if(isBackgroundPosition(token)) {
  // if(hasXPosition) {
  // this.applyBackgroundVerticalPosition(binfo, token);
  // }
  // else {
  // hasXPosition = true;
  // this.applyBackgroundHorizontalPositon(binfo, token);
  // }
  // }
  // }
  // }

  private static void applyBackgroundRepeat(final BackgroundInfo binfo, final String backgroundRepeatText) {
    final String brtl = backgroundRepeatText.toLowerCase();
    if ("repeat".equals(brtl)) {
      binfo.backgroundRepeat = BackgroundInfo.BR_REPEAT;
    } else if ("repeat-x".equals(brtl)) {
      binfo.backgroundRepeat = BackgroundInfo.BR_REPEAT_X;
    } else if ("repeat-y".equals(brtl)) {
      binfo.backgroundRepeat = BackgroundInfo.BR_REPEAT_Y;
    } else if ("no-repeat".equals(brtl)) {
      binfo.backgroundRepeat = BackgroundInfo.BR_NO_REPEAT;
    }
  }

  private BackgroundInfo applyBackgroundSize(BackgroundInfo binfo, final NodeData nodeData) {
    final CSSProperty.BackgroundSize sizeProp = nodeData.getProperty("background-size");
    if (sizeProp == CSSProperty.BackgroundSize.INHERIT) {
      if (this.prevRenderState != null) {
        final BackgroundInfo parentBinfo = this.prevRenderState.getBackgroundInfo();
        if (parentBinfo != null && hasNonDefaultBackgroundSize(parentBinfo)) {
          if (binfo == null) {
            binfo = new BackgroundInfo();
          }
          binfo.backgroundSizeMode = parentBinfo.backgroundSizeMode;
          binfo.backgroundSizeWidthType = parentBinfo.backgroundSizeWidthType;
          binfo.backgroundSizeWidth = parentBinfo.backgroundSizeWidth;
          binfo.backgroundSizeHeightType = parentBinfo.backgroundSizeHeightType;
          binfo.backgroundSizeHeight = parentBinfo.backgroundSizeHeight;
        }
      }
      return binfo;
    }
    if (sizeProp == null || sizeProp == CSSProperty.BackgroundSize.INITIAL || sizeProp == CSSProperty.BackgroundSize.UNSET) {
      return binfo;
    }

    CSSProperty.BackgroundSize layerProp = null;
    Term<?> layerVal = null;
    if (sizeProp == CSSProperty.BackgroundSize.nested_list) {
      final TermList layers = nodeData.getValue(TermList.class, "background-size");
      if (layers != null && !layers.isEmpty() && layers.get(0) instanceof TermPropertyValue) {
        final TermPropertyValue tpv = (TermPropertyValue) layers.get(0);
        if (tpv.getKey() instanceof CSSProperty.BackgroundSize) {
          layerProp = (CSSProperty.BackgroundSize) tpv.getKey();
        }
        if (tpv.getValue() instanceof Term<?>) {
          layerVal = (Term<?>) tpv.getValue();
        }
      }
    } else if (sizeProp == CSSProperty.BackgroundSize.list_values) {
      layerProp = sizeProp;
      layerVal = nodeData.getValue(TermList.class, "background-size");
    } else {
      layerProp = sizeProp;
    }

    if (layerProp == CSSProperty.BackgroundSize.COVER) {
      if (binfo == null) {
        binfo = new BackgroundInfo();
      }
      binfo.backgroundSizeMode = BackgroundInfo.BS_COVER;
    } else if (layerProp == CSSProperty.BackgroundSize.CONTAIN) {
      if (binfo == null) {
        binfo = new BackgroundInfo();
      }
      binfo.backgroundSizeMode = BackgroundInfo.BS_CONTAIN;
    } else if (layerProp == CSSProperty.BackgroundSize.list_values && layerVal instanceof TermList) {
      final TermList dims = (TermList) layerVal;
      if (!dims.isEmpty() && dims.size() <= 2) {
        final double[] parsedW = new double[2];
        final double[] parsedH = new double[2];
        if (!parseBackgroundSizeAxis(dims.get(0), parsedW)) {
          return binfo;
        }
        if (dims.size() >= 2) {
          if (!parseBackgroundSizeAxis(dims.get(1), parsedH)) {
            return binfo;
          }
        } else {
          parsedH[0] = BackgroundInfo.BS_DIM_AUTO;
          parsedH[1] = 0.0;
        }
        final int wType = (int) parsedW[0];
        final int hType = (int) parsedH[0];
        if (wType != BackgroundInfo.BS_DIM_AUTO || hType != BackgroundInfo.BS_DIM_AUTO) {
          if (binfo == null) {
            binfo = new BackgroundInfo();
          }
          binfo.backgroundSizeMode = BackgroundInfo.BS_EXPLICIT;
          binfo.backgroundSizeWidthType = wType;
          binfo.backgroundSizeWidth = parsedW[1];
          binfo.backgroundSizeHeightType = hType;
          binfo.backgroundSizeHeight = parsedH[1];
        }
      }
    }
    return binfo;
  }

  private static boolean hasNonDefaultBackgroundSize(final BackgroundInfo binfo) {
    return binfo.backgroundSizeMode != BackgroundInfo.BS_EXPLICIT
        || binfo.backgroundSizeWidthType != BackgroundInfo.BS_DIM_AUTO
        || binfo.backgroundSizeHeightType != BackgroundInfo.BS_DIM_AUTO;
  }

  /**
   * Parses one background-size axis term into {@code out[0]} (dimension type) and {@code out[1]} (value).
   * Returns false if the term is negative or unsupported.
   */
  private boolean parseBackgroundSizeAxis(final Term<?> term, final double[] out) {
    if (term instanceof TermIdent) {
      if ("auto".equalsIgnoreCase(String.valueOf(term.getValue()))) {
        out[0] = BackgroundInfo.BS_DIM_AUTO;
        out[1] = 0.0;
        return true;
      }
      return false;
    } else if (term instanceof TermPercent) {
      final Number n = ((TermPercent) term).getValue();
      if (n == null) {
        return false;
      }
      final double val = n.doubleValue();
      if (!Double.isFinite(val) || val < 0.0) {
        return false;
      }
      out[0] = BackgroundInfo.BS_DIM_PERCENT;
      out[1] = val;
      return true;
    } else if (term instanceof TermLength) {
      final TermLength tl = (TermLength) term;
      final Number n = tl.getValue();
      if (n == null) {
        return false;
      }
      final double val = n.doubleValue();
      if (!Double.isFinite(val) || val < 0.0) {
        return false;
      }
      final TermNumeric.Unit u = tl.getUnit();
      // Format without Term.getOperator() so a leading '/' from the background shorthand is excluded.
      final String spec = n.toString() + (u == null || u == TermNumeric.Unit.none ? "" : u.value());
      final int px = HtmlValues.getPixelSize(spec, this, -1);
      if (px < 0) {
        return false;
      }
      out[0] = BackgroundInfo.BS_DIM_LENGTH;
      out[1] = px;
      return true;
    }
    return false;
  }

  private Integer cachedVisibility;

  public int getVisibility() {
    final Integer v = this.cachedVisibility;
    if (v != null) {
      return v.intValue();
    }
    final JStyleProperties props = this.getCssProperties();
    int visibility;
    if (props == null) {
      visibility = VISIBILITY_VISIBLE;
    } else {
      final String visibText = props.getVisibility();
      if ((visibText == null) || (visibText.length() == 0)) {
        visibility = VISIBILITY_VISIBLE;
      } else {
        final String visibTextTL = visibText.toLowerCase();
        if (visibTextTL.equals("hidden")) {
          visibility = VISIBILITY_HIDDEN;
        } else if (visibTextTL.equals("visible")) {
          visibility = VISIBILITY_VISIBLE;
        } else if (visibTextTL.equals("collapse")) {
          visibility = VISIBILITY_COLLAPSE;
        } else {
          visibility = VISIBILITY_VISIBLE;
        }
      }
    }
    this.cachedVisibility = Integer.valueOf(visibility);
    return visibility;
  }

  private Integer cachedPosition;

  public int getPosition() {
    final Integer p = this.cachedPosition;
    if (p != null) {
      return p.intValue();
    }
    final JStyleProperties props = this.getCssProperties();
    int position;
    if (props == null) {
      position = POSITION_STATIC;
    } else {
      final String positionText = props.getPosition();
      if ((positionText == null) || (positionText.length() == 0)) {
        position = POSITION_STATIC;
      } else {
        final String positionTextTL = positionText.toLowerCase();
        if (positionTextTL.equals("absolute")) {
          position = POSITION_ABSOLUTE;
        } else if (positionTextTL.equals("static")) {
          position = POSITION_STATIC;
        } else if (positionTextTL.equals("relative")) {
          position = POSITION_RELATIVE;
        } else if (positionTextTL.equals("fixed")) {
          position = POSITION_FIXED;
        } else if (positionTextTL.equals("sticky")) {
          position = POSITION_STICKY;
        } else {
          position = POSITION_STATIC;
        }
      }
    }
    this.cachedPosition = Integer.valueOf(position);
    return position;
  }

  private Integer cachedFloat;

  public int getFloat() {
    final Integer p = this.cachedFloat;
    if (p != null) {
      return p.intValue();
    }
    final JStyleProperties props = this.getCssProperties();
    int floatValue;
    if (props == null) {
      floatValue = FLOAT_NONE;
    } else {
      final String floatText = props.getFloat();
      if ((floatText == null) || (floatText.length() == 0)) {
        floatValue = FLOAT_NONE;
      } else {
        final String floatTextTL = floatText.toLowerCase();
        if (floatTextTL.equals("left")) {
          floatValue = FLOAT_LEFT;
        } else if (floatTextTL.equals("right")) {
          floatValue = FLOAT_RIGHT;
        } else {
          floatValue = FLOAT_NONE;
        }
      }
    }
    this.cachedFloat = Integer.valueOf(floatValue);
    return floatValue;
  }

  private Integer cachedClear = null;

  public int getClear() {
    if (cachedClear == null) {
      final JStyleProperties props = this.getCssProperties();
      if (props == null) {
        cachedClear = Integer.valueOf(LineBreak.NONE);
      } else {
        final String clearStr = getCssProperties().getClear();
        if ("both".equals(clearStr)) {
          cachedClear = Integer.valueOf(LineBreak.ALL);
        } else if ("left".equals(clearStr)) {
          cachedClear = Integer.valueOf(LineBreak.LEFT);
        } else if ("right".equals(clearStr)) {
          cachedClear = Integer.valueOf(LineBreak.RIGHT);
        } else {
          cachedClear = Integer.valueOf(LineBreak.NONE);
        }
      }
    }
    return cachedClear;
  }

  @Override
  public String toString() {
    return "StyleSheetRenderState[font=" + this.getFont() + ",textDecoration=" + this.getTextDecorationMask() + "]";
  }

  protected int overflowX = -1;
  protected int overflowY = -1;

  public int getOverflowX() {
    int overflow = this.overflowX;
    if (overflow != -1) {
      return overflow;
    }
    final JStyleProperties props = this.getCssProperties();
    if (props == null) {
      overflow = OVERFLOW_NONE;
    } else {
      // TODO need to implement specific method for this instead of using getPropertyValue.
      String overflowText = props.getPropertyValueInternal("overflow-x");
      if (overflowText == null) {
        overflowText = props.getOverflow();
      }
      if (overflowText == null) {
        overflow = OVERFLOW_NONE;
      } else {
        final String overflowTextTL = overflowText.toLowerCase();
        if ("scroll".equals(overflowTextTL)) {
          overflow = OVERFLOW_SCROLL;
        } else if ("auto".equals(overflowTextTL)) {
          overflow = OVERFLOW_AUTO;
        } else if ("hidden".equals(overflowTextTL)) {
          overflow = OVERFLOW_HIDDEN;
        } else if ("visible".equals(overflowTextTL)) {
          overflow = OVERFLOW_VISIBLE;
        } else {
          overflow = OVERFLOW_NONE;
        }
      }
    }
    this.overflowX = overflow;
    return overflow;
  }

  public int getOverflowY() {
    int overflow = this.overflowY;
    if (overflow != -1) {
      return overflow;
    }
    final JStyleProperties props = this.getCssProperties();
    if (props == null) {
      overflow = OVERFLOW_NONE;
    } else {
      // TODO need to implement specific method for this instead of using getPropertyValue.
      String overflowText = props.getPropertyValueInternal("overflow-y");
      if (overflowText == null) {
        overflowText = props.getOverflow();
      }
      if (overflowText == null) {
        overflow = OVERFLOW_NONE;
      } else {
        final String overflowTextTL = overflowText.toLowerCase();
        if ("scroll".equals(overflowTextTL)) {
          overflow = OVERFLOW_SCROLL;
        } else if ("auto".equals(overflowTextTL)) {
          overflow = OVERFLOW_AUTO;
        } else if ("hidden".equals(overflowTextTL)) {
          overflow = OVERFLOW_HIDDEN;
        } else if ("visible".equals(overflowTextTL)) {
          overflow = OVERFLOW_VISIBLE;
        } else {
          overflow = OVERFLOW_NONE;
        }
      }
    }
    this.overflowY = overflow;
    return overflow;
  }

  protected BorderInfo borderInfo = INVALID_BORDER_INFO;

  public BorderInfo getBorderInfo() {
    BorderInfo binfo = this.borderInfo;
    if (binfo != INVALID_BORDER_INFO) {
      return binfo;
    }
    final JStyleProperties props = this.getCssProperties();
    if (props != null) {
      binfo = HtmlValues.getBorderInfo(props, this);
    } else {
      binfo = null;
    }
    this.borderInfo = binfo;
    return binfo;
  }

  protected OutlineInfo outlineInfo = INVALID_OUTLINE_INFO;

  public OutlineInfo getOutlineInfo() {
    OutlineInfo oinfo = this.outlineInfo;
    if (oinfo != INVALID_OUTLINE_INFO) {
      return oinfo;
    }
    final JStyleProperties props = this.getCssProperties();
    if (props != null) {
      oinfo = HtmlValues.getOutlineInfo(props, this);
    } else {
      oinfo = null;
    }
    this.outlineInfo = oinfo;
    return oinfo;
  }

  public Optional<Cursor> getCursor() {
    final Optional<Cursor> prevCursorOpt = Optional.empty();
    final JStyleProperties props = this.getCssProperties();
    if (props == null) {
      return prevCursorOpt;
    } else {
      // TODO need to implement specific method for this instead of using getPropertyValue.
      final String cursor = props.getPropertyValueInternal("cursor");
      if (cursor == null) {
        return prevCursorOpt;
      } else {
        final String cursorTL = cursor.toLowerCase();
        // TODO: Handle more cursor types, defined here:
        if ("default".equals(cursorTL)) {
          return Optional.of(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));
        } else if ("pointer".equals(cursorTL)) {
          return Optional.of(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        } else if ("crosshair".equals(cursorTL)) {
          return Optional.of(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        } else if ("move".equals(cursorTL)) {
          return Optional.of(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        } else if ("text".equals(cursorTL)) {
          return Optional.of(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
        } else if ("wait".equals(cursorTL)) {
          return Optional.of(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        } else {
          return prevCursorOpt;
        }
      }
    }
  }

  public String getLeft() {
    final JStyleProperties props = this.getCssProperties();
    return props == null ? null : props.getLeft();
  }

  public String getTop() {
    final JStyleProperties props = this.getCssProperties();
    return props == null ? null : props.getTop();
  }

  public String getRight() {
    final JStyleProperties props = this.getCssProperties();
    return props == null ? null : props.getRight();
  }

  public String getBottom() {
    final JStyleProperties props = this.getCssProperties();
    return props == null ? null : props.getBottom();
  }

  public double getFontXHeight() {
    // TODO: Cache this
    final FontMetrics fm = getFontMetrics();
    final Font font = fm.getFont();
    if (font.getFamily().contains("Ahem")) {
      // This kludge is for https://github.com/gngrOrg/gngr/issues/195
      return 0.8 * font.getSize2D();
    } else {
      /*
      if (font instanceof OpenType) {
        final OpenType openType = (OpenType) font;
        final ByteBuffer bbOs2 = ByteBuffer.wrap(openType.getFontTable(OpenType.TAG_OS2));
        final short version = bbOs2.getShort();
        System.out.println("Version:" + version);
      }*/
      final GlyphVector glyphVector = font.createGlyphVector(fm.getFontRenderContext(), "xuwz");
      return glyphVector.getVisualBounds().getHeight();
    }
  }

  private static final String INVALID_FLEX_BASIS_VALUE = new String();
  private static final String INVALID_GAP_VALUE = new String();

  private CSSProperty.FlexDirection cachedFlexDirection = null;
  private CSSProperty.FlexWrap cachedFlexWrap = null;
  private CSSProperty.JustifyContent cachedJustifyContent = null;
  private CSSProperty.AlignItems cachedAlignItems = null;
  private CSSProperty.AlignContent cachedAlignContent = null;
  private CSSProperty.AlignSelf cachedAlignSelf = null;
  private Double cachedFlexGrow = null;
  private Double cachedFlexShrink = null;
  private CSSProperty.FlexBasis cachedFlexBasisType = null;
  private String cachedFlexBasisValue = INVALID_FLEX_BASIS_VALUE;
  private Integer cachedOrder = null;
  private CSSProperty.BoxSizing cachedBoxSizing = null;
  private String cachedRowGap = INVALID_GAP_VALUE;
  private String cachedColumnGap = INVALID_GAP_VALUE;

  private NodeData getNodeDataOrNull() {
    final JStyleProperties props = this.getCssProperties();
    return props == null ? null : props.getNodeData();
  }

  // TODO: This should return a more abstract type that can represent values like length and percentage
  public CSSProperty.VerticalAlign getVerticalAlign() {
    final NodeData nodeData = getNodeDataOrNull();
    return nodeData == null ? null : nodeData.getProperty("vertical-align");
  }

  @Override
  public CSSProperty.FlexDirection getFlexDirection() {
    CSSProperty.FlexDirection cached = this.cachedFlexDirection;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.FlexDirection prop = nodeData == null ? null : nodeData.getProperty("flex-direction");
    if (prop == CSSProperty.FlexDirection.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getFlexDirection() : CSSProperty.FlexDirection.ROW;
    } else if (prop == null || prop == CSSProperty.FlexDirection.INITIAL || prop == CSSProperty.FlexDirection.UNSET) {
      cached = CSSProperty.FlexDirection.ROW;
    } else {
      cached = prop;
    }
    this.cachedFlexDirection = cached;
    return cached;
  }

  @Override
  public CSSProperty.FlexWrap getFlexWrap() {
    CSSProperty.FlexWrap cached = this.cachedFlexWrap;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.FlexWrap prop = nodeData == null ? null : nodeData.getProperty("flex-wrap");
    if (prop == CSSProperty.FlexWrap.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getFlexWrap() : CSSProperty.FlexWrap.NOWRAP;
    } else if (prop == null || prop == CSSProperty.FlexWrap.INITIAL || prop == CSSProperty.FlexWrap.UNSET) {
      cached = CSSProperty.FlexWrap.NOWRAP;
    } else {
      cached = prop;
    }
    this.cachedFlexWrap = cached;
    return cached;
  }

  @Override
  public CSSProperty.JustifyContent getJustifyContent() {
    CSSProperty.JustifyContent cached = this.cachedJustifyContent;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.JustifyContent prop = nodeData == null ? null : nodeData.getProperty("justify-content");
    if (prop == CSSProperty.JustifyContent.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getJustifyContent() : CSSProperty.JustifyContent.FLEX_START;
    } else if (prop == null || prop == CSSProperty.JustifyContent.INITIAL || prop == CSSProperty.JustifyContent.UNSET) {
      cached = CSSProperty.JustifyContent.FLEX_START;
    } else {
      cached = prop;
    }
    this.cachedJustifyContent = cached;
    return cached;
  }

  @Override
  public CSSProperty.AlignItems getAlignItems() {
    CSSProperty.AlignItems cached = this.cachedAlignItems;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.AlignItems prop = nodeData == null ? null : nodeData.getProperty("align-items");
    if (prop == CSSProperty.AlignItems.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getAlignItems() : CSSProperty.AlignItems.STRETCH;
    } else if (prop == null || prop == CSSProperty.AlignItems.INITIAL || prop == CSSProperty.AlignItems.UNSET) {
      cached = CSSProperty.AlignItems.STRETCH;
    } else {
      cached = prop;
    }
    this.cachedAlignItems = cached;
    return cached;
  }

  @Override
  public CSSProperty.AlignContent getAlignContent() {
    CSSProperty.AlignContent cached = this.cachedAlignContent;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.AlignContent prop = nodeData == null ? null : nodeData.getProperty("align-content");
    if (prop == CSSProperty.AlignContent.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getAlignContent() : CSSProperty.AlignContent.STRETCH;
    } else if (prop == null || prop == CSSProperty.AlignContent.INITIAL || prop == CSSProperty.AlignContent.UNSET) {
      cached = CSSProperty.AlignContent.STRETCH;
    } else {
      cached = prop;
    }
    this.cachedAlignContent = cached;
    return cached;
  }

  @Override
  public CSSProperty.AlignSelf getAlignSelf() {
    CSSProperty.AlignSelf cached = this.cachedAlignSelf;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.AlignSelf prop = nodeData == null ? null : nodeData.getProperty("align-self");
    if (prop == CSSProperty.AlignSelf.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getAlignSelf() : CSSProperty.AlignSelf.AUTO;
    } else if (prop == null || prop == CSSProperty.AlignSelf.INITIAL || prop == CSSProperty.AlignSelf.UNSET) {
      cached = CSSProperty.AlignSelf.AUTO;
    } else {
      cached = prop;
    }
    this.cachedAlignSelf = cached;
    return cached;
  }

  @Override
  public double getFlexGrow() {
    Double cached = this.cachedFlexGrow;
    if (cached != null) {
      return cached.doubleValue();
    }
    double result = 0.0;
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.FlexGrow prop = nodeData == null ? null : nodeData.getProperty("flex-grow");
    if (prop == CSSProperty.FlexGrow.INHERIT) {
      result = this.prevRenderState != null ? this.prevRenderState.getFlexGrow() : 0.0;
    } else if (prop == CSSProperty.FlexGrow.number && nodeData != null) {
      final Term<?> val = nodeData.getValue(Term.class, "flex-grow");
      if (val != null && val.getValue() instanceof Number) {
        result = Math.max(0.0, ((Number) val.getValue()).doubleValue());
      }
    }
    this.cachedFlexGrow = Double.valueOf(result);
    return result;
  }

  @Override
  public double getFlexShrink() {
    Double cached = this.cachedFlexShrink;
    if (cached != null) {
      return cached.doubleValue();
    }
    double result = 1.0;
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.FlexShrink prop = nodeData == null ? null : nodeData.getProperty("flex-shrink");
    if (prop == CSSProperty.FlexShrink.INHERIT) {
      result = this.prevRenderState != null ? this.prevRenderState.getFlexShrink() : 1.0;
    } else if (prop == CSSProperty.FlexShrink.number && nodeData != null) {
      final Term<?> val = nodeData.getValue(Term.class, "flex-shrink");
      if (val != null && val.getValue() instanceof Number) {
        result = Math.max(0.0, ((Number) val.getValue()).doubleValue());
      }
    }
    this.cachedFlexShrink = Double.valueOf(result);
    return result;
  }

  @Override
  public CSSProperty.FlexBasis getFlexBasisType() {
    CSSProperty.FlexBasis cached = this.cachedFlexBasisType;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.FlexBasis prop = nodeData == null ? null : nodeData.getProperty("flex-basis");
    if (prop == CSSProperty.FlexBasis.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getFlexBasisType() : CSSProperty.FlexBasis.AUTO;
    } else if (prop == null || prop == CSSProperty.FlexBasis.INITIAL || prop == CSSProperty.FlexBasis.UNSET) {
      cached = CSSProperty.FlexBasis.AUTO;
    } else {
      cached = prop;
    }
    this.cachedFlexBasisType = cached;
    return cached;
  }

  @Override
  public String getFlexBasisValue() {
    final String cached = this.cachedFlexBasisValue;
    if (cached != INVALID_FLEX_BASIS_VALUE) {
      return cached;
    }
    String result = null;
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.FlexBasis rawProp = nodeData == null ? null : nodeData.getProperty("flex-basis");
    if (rawProp == CSSProperty.FlexBasis.INHERIT) {
      result = this.prevRenderState != null ? this.prevRenderState.getFlexBasisValue() : null;
    } else {
      final CSSProperty.FlexBasis basisType = getFlexBasisType();
      if ((basisType == CSSProperty.FlexBasis.length || basisType == CSSProperty.FlexBasis.percentage) && nodeData != null) {
        final Term<?> val = nodeData.getValue(Term.class, "flex-basis");
        result = val == null ? null : val.toString();
      }
    }
    this.cachedFlexBasisValue = result;
    return result;
  }

  @Override
  public int getOrder() {
    Integer cached = this.cachedOrder;
    if (cached != null) {
      return cached.intValue();
    }
    int result = 0;
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.Order prop = nodeData == null ? null : nodeData.getProperty("order");
    if (prop == CSSProperty.Order.INHERIT) {
      result = this.prevRenderState != null ? this.prevRenderState.getOrder() : 0;
    } else if (prop == CSSProperty.Order.integer && nodeData != null) {
      final Term<?> val = nodeData.getValue(Term.class, "order");
      if (val != null && val.getValue() instanceof Number) {
        result = ((Number) val.getValue()).intValue();
      }
    }
    this.cachedOrder = Integer.valueOf(result);
    return result;
  }

  @Override
  public CSSProperty.BoxSizing getBoxSizing() {
    CSSProperty.BoxSizing cached = this.cachedBoxSizing;
    if (cached != null) {
      return cached;
    }
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.BoxSizing prop = nodeData == null ? null : nodeData.getProperty("box-sizing");
    if (prop == CSSProperty.BoxSizing.INHERIT) {
      cached = this.prevRenderState != null ? this.prevRenderState.getBoxSizing() : CSSProperty.BoxSizing.CONTENT_BOX;
    } else if (prop == null || prop == CSSProperty.BoxSizing.INITIAL || prop == CSSProperty.BoxSizing.UNSET) {
      cached = CSSProperty.BoxSizing.CONTENT_BOX;
    } else {
      cached = prop;
    }
    this.cachedBoxSizing = cached;
    return cached;
  }

  @Override
  public String getRowGap() {
    final String cached = this.cachedRowGap;
    if (cached != INVALID_GAP_VALUE) {
      return cached;
    }
    String result = null;
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.RowGap prop = nodeData == null ? null : nodeData.getProperty("row-gap");
    if (prop == CSSProperty.RowGap.INHERIT) {
      result = this.prevRenderState != null ? this.prevRenderState.getRowGap() : null;
    } else if (prop == CSSProperty.RowGap.length && nodeData != null) {
      final Term<?> val = nodeData.getValue(Term.class, "row-gap");
      result = val == null ? null : val.toString().trim();
    }
    this.cachedRowGap = result;
    return result;
  }

  @Override
  public String getColumnGap() {
    final String cached = this.cachedColumnGap;
    if (cached != INVALID_GAP_VALUE) {
      return cached;
    }
    String result = null;
    final NodeData nodeData = getNodeDataOrNull();
    final CSSProperty.ColumnGap prop = nodeData == null ? null : nodeData.getProperty("column-gap");
    if (prop == CSSProperty.ColumnGap.INHERIT) {
      result = this.prevRenderState != null ? this.prevRenderState.getColumnGap() : null;
    } else if (prop == CSSProperty.ColumnGap.length && nodeData != null) {
      final Term<?> val = nodeData.getValue(Term.class, "column-gap");
      result = val == null ? null : val.toString().trim();
    }
    this.cachedColumnGap = result;
    return result;
  }
}
