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
package org.lobobrowser.svg.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.geom.Path2D;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.parse.SvgColorParser;
import org.lobobrowser.svg.parse.SvgColorParser.Kind;
import org.lobobrowser.svg.parse.SvgColorParser.PaintValue;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgInlineStyleParser;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.w3c.dom.Element;

/**
 * Immutable resolved SVG presentation style for a single node, derived from its
 * parent style, SVG presentation attributes, inline {@code style="..."}, and
 * host CSS context.
 */
public final class SvgStyle {

  public enum TextAnchor {
    START,
    MIDDLE,
    END
  }

  public enum DominantBaseline {
    AUTO,
    ALPHABETIC,
    MIDDLE,
    CENTRAL,
    HANGING,
    MATHEMATICAL,
    TEXT_BEFORE_EDGE,
    TEXT_AFTER_EDGE,
    IDEOGRAPHIC
  }

  public enum PointerEvents {
    NONE,
    VISIBLE_PAINTED,
    VISIBLE_FILL,
    VISIBLE_STROKE,
    VISIBLE,
    PAINTED,
    FILL,
    STROKE,
    ALL,
    BOUNDING_BOX
  }

  public static final int TEXT_DECORATION_NONE = 0;
  public static final int TEXT_DECORATION_UNDERLINE = 1;
  public static final int TEXT_DECORATION_OVERLINE = 2;
  public static final int TEXT_DECORATION_LINE_THROUGH = 4;

  private static final double DEFAULT_FONT_SIZE = 16.0;
  private static final String DEFAULT_FONT_FAMILY = "SansSerif";
  private static final String DEFAULT_FONT_WEIGHT = "normal";
  private static final String DEFAULT_FONT_STYLE = "normal";
  private static final PaintValue DEFAULT_FILL = PaintValue.ofColor(Color.BLACK);

  private final Color color;
  private final double fontSize;
  private final double rootFontSize;
  private final String fontFamily;
  private final String fontWeight;
  private final String fontStyle;
  private final TextAnchor textAnchor;
  private final DominantBaseline dominantBaseline;
  private final double letterSpacing;
  private final int textDecoration;
  private final PaintValue fill;
  private final double fillOpacity;
  private final int fillRule;
  private final PaintValue stroke;
  private final double strokeOpacity;
  private final double strokeWidth;
  private final int strokeLineCap;
  private final int strokeLineJoin;
  private final float strokeMiterLimit;
  private final float @Nullable [] strokeDashArray;
  private final float strokeDashOffset;
  private final int clipRule;
  private final @Nullable String clipPathId;
  private final @Nullable String maskId;
  private final boolean maskTypeAlpha;
  private final @Nullable String filterId;
  private final PointerEvents pointerEvents;
  private final boolean visible;
  private final boolean displayNone;
  private final double opacity;

  private SvgStyle(
      final Color color,
      final double fontSize,
      final double rootFontSize,
      final String fontFamily,
      final String fontWeight,
      final String fontStyle,
      final TextAnchor textAnchor,
      final DominantBaseline dominantBaseline,
      final double letterSpacing,
      final int textDecoration,
      final PaintValue fill,
      final double fillOpacity,
      final int fillRule,
      final PaintValue stroke,
      final double strokeOpacity,
      final double strokeWidth,
      final int strokeLineCap,
      final int strokeLineJoin,
      final float strokeMiterLimit,
      final float @Nullable [] strokeDashArray,
      final float strokeDashOffset,
      final int clipRule,
      final @Nullable String clipPathId,
      final @Nullable String maskId,
      final boolean maskTypeAlpha,
      final @Nullable String filterId,
      final PointerEvents pointerEvents,
      final boolean visible,
      final boolean displayNone,
      final double opacity) {
    this.color = color;
    this.fontSize = fontSize;
    this.rootFontSize = rootFontSize;
    this.fontFamily = fontFamily;
    this.fontWeight = fontWeight;
    this.fontStyle = fontStyle;
    this.textAnchor = textAnchor;
    this.dominantBaseline = dominantBaseline;
    this.letterSpacing = letterSpacing;
    this.textDecoration = textDecoration;
    this.fill = fill;
    this.fillOpacity = fillOpacity;
    this.fillRule = fillRule;
    this.stroke = stroke;
    this.strokeOpacity = strokeOpacity;
    this.strokeWidth = strokeWidth;
    this.strokeLineCap = strokeLineCap;
    this.strokeLineJoin = strokeLineJoin;
    this.strokeMiterLimit = strokeMiterLimit;
    this.strokeDashArray = strokeDashArray == null ? null : Arrays.copyOf(strokeDashArray, strokeDashArray.length);
    this.strokeDashOffset = strokeDashOffset;
    this.clipRule = clipRule;
    this.clipPathId = clipPathId;
    this.maskId = maskId;
    this.maskTypeAlpha = maskTypeAlpha;
    this.filterId = filterId;
    this.pointerEvents = pointerEvents;
    this.visible = visible;
    this.displayNone = displayNone;
    this.opacity = opacity;
  }

  /**
   * Creates the resolved root style for {@code svgRoot}, seeded with inherited
   * CSS {@code color} and font sizes from {@code host}.
   */
  public static SvgStyle root(
      final Element svgRoot,
      final SvgHostContext host,
      final double viewportUserWidth,
      final double viewportUserHeight) {
    final SvgHostContext effectiveHost = host == null ? SvgHostContext.STANDALONE : host;
    final Color inherited = effectiveHost.getInheritedColor(svgRoot);
    final double rawFontSize = effectiveHost.getFontSize(svgRoot);
    final double fontSize = rawFontSize > 0.0 ? rawFontSize : DEFAULT_FONT_SIZE;
    final double rawRootFontSize = effectiveHost.getRootFontSize();
    final double rootFontSize = rawRootFontSize > 0.0 ? rawRootFontSize : DEFAULT_FONT_SIZE;

    final String inheritedFontFamily = effectiveHost.getInheritedFontFamily(svgRoot);
    final String fontFamily = (inheritedFontFamily != null && !inheritedFontFamily.isBlank())
        ? inheritedFontFamily.trim()
        : DEFAULT_FONT_FAMILY;
    final String inheritedFontWeight = effectiveHost.getInheritedFontWeight(svgRoot);
    final String fontWeight = (inheritedFontWeight != null && !inheritedFontWeight.isBlank())
        ? inheritedFontWeight.trim()
        : DEFAULT_FONT_WEIGHT;
    final String inheritedFontStyle = effectiveHost.getInheritedFontStyle(svgRoot);
    final String fontStyle = (inheritedFontStyle != null && !inheritedFontStyle.isBlank())
        ? inheritedFontStyle.trim()
        : DEFAULT_FONT_STYLE;

    final SvgStyle initial = new SvgStyle(
        inherited == null ? Color.BLACK : inherited,
        fontSize,
        rootFontSize,
        fontFamily,
        fontWeight,
        fontStyle,
        TextAnchor.START,
        DominantBaseline.AUTO,
        0.0,
        TEXT_DECORATION_NONE,
        DEFAULT_FILL,
        1.0,
        Path2D.WIND_NON_ZERO,
        PaintValue.NONE,
        1.0,
        1.0,
        BasicStroke.CAP_BUTT,
        BasicStroke.JOIN_MITER,
        4.0f,
        null,
        0.0f,
        Path2D.WIND_NON_ZERO,
        null,
        null,
        false,
        null,
        PointerEvents.VISIBLE_PAINTED,
        true,
        false,
        1.0);
    return initial.deriveFor(svgRoot, effectiveHost, viewportUserWidth, viewportUserHeight);
  }

  /**
   * Derives an immutable child style for {@code element} from this parent
   * style.
   */
  public SvgStyle deriveFor(
      final Element element,
      final SvgHostContext host,
      final double viewportUserWidth,
      final double viewportUserHeight) {
    final SvgHostContext effectiveHost = host == null ? SvgHostContext.STANDALONE : host;
    final Map<String, String> inline = SvgInlineStyleParser.parse(SvgDom.getAttribute(element, "style"));
    final double diag = normalizedDiagonal(viewportUserWidth, viewportUserHeight);

    final double hostRootFontSize = effectiveHost.getRootFontSize();
    final double newRootFontSize = hostRootFontSize > 0.0 ? hostRootFontSize : this.rootFontSize;
    final double newFontSize = resolveFontSize(element, inline, effectiveHost, this.fontSize, newRootFontSize);
    final String newFontFamily = resolveStringProperty(element, inline, effectiveHost, "font-family", this.fontFamily);
    final String newFontWeight = resolveStringProperty(element, inline, effectiveHost, "font-weight", this.fontWeight);
    final String newFontStyle = resolveStringProperty(element, inline, effectiveHost, "font-style", this.fontStyle);
    final TextAnchor newTextAnchor = resolveTextAnchor(element, inline, effectiveHost, this.textAnchor);
    final DominantBaseline newDominantBaseline = resolveDominantBaseline(
        element, inline, effectiveHost, this.dominantBaseline);
    final double newLetterSpacing = resolveLetterSpacing(
        element, inline, effectiveHost, diag, newFontSize, newRootFontSize, this.letterSpacing);
    final int newTextDecoration = resolveTextDecoration(element, inline, effectiveHost, this.textDecoration);

    // color: host declared CSS color > inline style > color attribute > parent.
    final Color newColor = resolveColorProperty(element, inline, effectiveHost, this.color);

    // display (non-inherited): host CSS display:none > inline style > attribute.
    final boolean newDisplayNone = resolveDisplayNone(element, inline, effectiveHost);

    // visibility (inherited): host declared CSS visibility > inline style > attribute > parent.
    final boolean newVisible = resolveVisible(element, inline, effectiveHost, this.visible);

    // opacity (non-inherited): host declared CSS opacity > inline style > attribute > 1.0.
    final double newOpacity = resolveOpacity(element, inline, effectiveHost);

    final PaintValue newFill = resolvePaint(element, inline, effectiveHost, "fill", this.fill);
    final double newFillOpacity = resolveClampedOpacity(element, inline, effectiveHost, "fill-opacity", this.fillOpacity);
    final int newFillRule = resolveFillRule(element, inline, effectiveHost, this.fillRule);

    final PaintValue newStroke = resolvePaint(element, inline, effectiveHost, "stroke", this.stroke);
    final double newStrokeOpacity = resolveClampedOpacity(element, inline, effectiveHost, "stroke-opacity", this.strokeOpacity);
    final double newStrokeWidth = resolveNonNegativeLength(
        element, inline, effectiveHost, "stroke-width", diag, newFontSize, newRootFontSize, this.strokeWidth);
    final int newLineCap = resolveLineCap(element, inline, effectiveHost, this.strokeLineCap);
    final int newLineJoin = resolveLineJoin(element, inline, effectiveHost, this.strokeLineJoin);
    final float newMiterLimit = resolveMiterLimit(element, inline, effectiveHost, this.strokeMiterLimit);
    final float @Nullable [] newDashArray = resolveDashArray(
        element, inline, effectiveHost, diag, newFontSize, newRootFontSize, this.strokeDashArray);
    final float newDashOffset = resolveDashOffset(
        element, inline, effectiveHost, diag, newFontSize, newRootFontSize, this.strokeDashOffset);

    final int newClipRule = resolveRule(element, inline, effectiveHost, "clip-rule", this.clipRule);
    final @Nullable String newClipPathId = resolveRefId(element, inline, effectiveHost, "clip-path");
    final @Nullable String newMaskId = resolveRefId(element, inline, effectiveHost, "mask");
    final boolean newMaskTypeAlpha = resolveMaskTypeAlpha(element, inline, effectiveHost);
    final @Nullable String newFilterId = resolveRefId(element, inline, effectiveHost, "filter");
    final PointerEvents newPointerEvents = resolvePointerEvents(element, inline, effectiveHost, this.pointerEvents);

    return new SvgStyle(
        newColor,
        newFontSize,
        newRootFontSize,
        newFontFamily,
        newFontWeight,
        newFontStyle,
        newTextAnchor,
        newDominantBaseline,
        newLetterSpacing,
        newTextDecoration,
        newFill,
        newFillOpacity,
        newFillRule,
        newStroke,
        newStrokeOpacity,
        newStrokeWidth,
        newLineCap,
        newLineJoin,
        newMiterLimit,
        newDashArray,
        newDashOffset,
        newClipRule,
        newClipPathId,
        newMaskId,
        newMaskTypeAlpha,
        newFilterId,
        newPointerEvents,
        newVisible,
        newDisplayNone,
        newOpacity);
  }

  public Color color() {
    return this.color;
  }

  public double fontSize() {
    return this.fontSize;
  }

  public double rootFontSize() {
    return this.rootFontSize;
  }

  public String fontFamily() {
    return this.fontFamily;
  }

  public String fontWeight() {
    return this.fontWeight;
  }

  public String fontStyle() {
    return this.fontStyle;
  }

  public TextAnchor textAnchor() {
    return this.textAnchor;
  }

  public DominantBaseline dominantBaseline() {
    return this.dominantBaseline;
  }

  public double letterSpacing() {
    return this.letterSpacing;
  }

  public int textDecoration() {
    return this.textDecoration;
  }

  public PaintValue fill() {
    return this.fill;
  }

  public double fillOpacity() {
    return this.fillOpacity;
  }

  public int fillRule() {
    return this.fillRule;
  }

  public PaintValue stroke() {
    return this.stroke;
  }

  public double strokeOpacity() {
    return this.strokeOpacity;
  }

  public double strokeWidth() {
    return this.strokeWidth;
  }

  public int strokeLineCap() {
    return this.strokeLineCap;
  }

  public int strokeLineJoin() {
    return this.strokeLineJoin;
  }

  public float strokeMiterLimit() {
    return this.strokeMiterLimit;
  }

  public float @Nullable [] strokeDashArray() {
    return this.strokeDashArray == null ? null : Arrays.copyOf(this.strokeDashArray, this.strokeDashArray.length);
  }

  public float strokeDashOffset() {
    return this.strokeDashOffset;
  }

  public int clipRule() {
    return this.clipRule;
  }

  public @Nullable String clipPathId() {
    return this.clipPathId;
  }

  public @Nullable String maskId() {
    return this.maskId;
  }

  public boolean maskTypeAlpha() {
    return this.maskTypeAlpha;
  }

  public @Nullable String filterId() {
    return this.filterId;
  }

  public PointerEvents pointerEvents() {
    return this.pointerEvents;
  }

  public boolean visible() {
    return this.visible;
  }

  public boolean displayNone() {
    return this.displayNone;
  }

  public double opacity() {
    return this.opacity;
  }

  /**
   * Resolves the effective fill color including {@code currentColor} and
   * {@code fill-opacity}, returning {@code null} when transparent or
   * {@code none}.
   */
  public @Nullable Color resolveFillColor() {
    return resolvePaintColor(this.fill, this.fillOpacity);
  }

  /**
   * Resolves the effective stroke color including {@code currentColor} and
   * {@code stroke-opacity}, returning {@code null} when transparent or
   * {@code none}.
   */
  public @Nullable Color resolveStrokeColor() {
    return resolvePaintColor(this.stroke, this.strokeOpacity);
  }

  @Nullable
  Color resolvePaintColor(final PaintValue paint, final double alphaScale) {
    if (paint.kind() == Kind.NONE || paint.kind() == Kind.URL || alphaScale <= 0.0) {
      return null;
    }
    final Color base = paint.kind() == Kind.CURRENT_COLOR ? this.color : paint.color();
    if (base == null) {
      return null;
    }
    final int alpha = (int) Math.round(base.getAlpha() * Math.max(0.0, Math.min(1.0, alphaScale)));
    if (alpha <= 0) {
      return null;
    }
    if (alpha == base.getAlpha()) {
      return base;
    }
    return new Color(base.getRed(), base.getGreen(), base.getBlue(), Math.min(255, alpha));
  }

  /**
   * Builds a Java2D {@link BasicStroke} matching the resolved stroke
   * properties, or {@code null} when {@code stroke-width <= 0}.
   */
  public @Nullable BasicStroke createStroke() {
    if (this.strokeWidth <= 0.0 || !Double.isFinite(this.strokeWidth)) {
      return null;
    }
    final float width = (float) this.strokeWidth;
    final float miter = Math.max(1.0f, this.strokeMiterLimit);
    final float @Nullable [] dashes = this.strokeDashArray;
    if (dashes == null || dashes.length == 0) {
      return new BasicStroke(width, this.strokeLineCap, this.strokeLineJoin, miter);
    }
    double period = 0.0;
    for (final float dash : dashes) {
      period += dash;
    }
    if (period <= 0.0 || !Double.isFinite(period)) {
      return new BasicStroke(width, this.strokeLineCap, this.strokeLineJoin, miter);
    }
    // Wrap negative or large offsets into [0, period) for BasicStroke.
    double offset = this.strokeDashOffset % period;
    if (offset < 0.0) {
      offset += period;
    }
    return new BasicStroke(width, this.strokeLineCap, this.strokeLineJoin, miter, dashes, (float) offset);
  }

  /**
   * Returns {@code true} if {@code element} explicitly declares
   * {@code overflow: visible} via inline style, host CSS, or attribute.
   */
  public static boolean isOverflowVisible(final Element element, final SvgHostContext host) {
    final Map<String, String> inline = SvgInlineStyleParser.parse(SvgDom.getAttribute(element, "style"));
    final String inlineOverflow = inline.get("overflow");
    if (inlineOverflow != null) {
      return "visible".equalsIgnoreCase(inlineOverflow.trim());
    }
    if (host != null && host.isOverflowVisible(element)) {
      return true;
    }
    final String attrOverflow = SvgDom.getNonBlankAttribute(element, "overflow");
    return attrOverflow != null && "visible".equalsIgnoreCase(attrOverflow);
  }

  public static double normalizedDiagonal(final double viewportWidth, final double viewportHeight) {
    if (viewportWidth <= 0.0 && viewportHeight <= 0.0) {
      return 0.0;
    }
    return Math.hypot(Math.max(0.0, viewportWidth), Math.max(0.0, viewportHeight)) / Math.sqrt(2.0);
  }

  private static Color resolveColorProperty(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final Color inherited) {
    final Color cssColor = host.getDeclaredCssColor(element);
    if (cssColor != null) {
      return cssColor;
    }
    final String inlineVal = inline.get("color");
    if (inlineVal != null) {
      final String lower = inlineVal.trim().toLowerCase(Locale.ROOT);
      if ("inherit".equals(lower) || "currentcolor".equals(lower)) {
        return inherited;
      }
      final Color parsed = SvgColorParser.parseColor(inlineVal);
      if (parsed != null) {
        return parsed;
      }
    }
    final String attrVal = SvgDom.getNonBlankAttribute(element, "color");
    if (attrVal != null) {
      final String lower = attrVal.toLowerCase(Locale.ROOT);
      if ("inherit".equals(lower) || "currentcolor".equals(lower)) {
        return inherited;
      }
      final Color parsed = SvgColorParser.parseColor(attrVal);
      if (parsed != null) {
        return parsed;
      }
    }
    return inherited;
  }

  private static boolean resolveDisplayNone(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host) {
    if (host.isDisplayNone(element)) {
      return true;
    }
    final String inlineVal = inline.get("display");
    if (inlineVal != null) {
      final String lower = inlineVal.trim().toLowerCase(Locale.ROOT);
      if (!lower.isEmpty()) {
        return "none".equals(lower);
      }
    }
    final String attrVal = SvgDom.getNonBlankAttribute(element, "display");
    return attrVal != null && "none".equalsIgnoreCase(attrVal);
  }

  private static boolean resolveVisible(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final boolean inherited) {
    final Boolean cssVisible = host.isVisible(element);
    if (cssVisible != null) {
      return cssVisible;
    }
    final String inlineVal = inline.get("visibility");
    if (inlineVal != null) {
      final Boolean parsed = parseVisibility(inlineVal, inherited);
      if (parsed != null) {
        return parsed;
      }
    }
    final String attrVal = SvgDom.getNonBlankAttribute(element, "visibility");
    if (attrVal != null) {
      final Boolean parsed = parseVisibility(attrVal, inherited);
      if (parsed != null) {
        return parsed;
      }
    }
    return inherited;
  }

  private static @Nullable Boolean parseVisibility(final String raw, final boolean inherited) {
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "visible" -> Boolean.TRUE;
      case "hidden", "collapse" -> Boolean.FALSE;
      case "inherit" -> inherited;
      default -> null;
    };
  }

  private static double resolveOpacity(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host) {
    final Double cssOpacity = host.getDeclaredOpacity(element);
    if (cssOpacity != null && Double.isFinite(cssOpacity)) {
      return Math.max(0.0, Math.min(1.0, cssOpacity));
    }
    final String inlineVal = inline.get("opacity");
    if (inlineVal != null) {
      final double parsed = SvgLengthParser.parseOpacity(inlineVal, Double.NaN);
      if (Double.isFinite(parsed)) {
        return parsed;
      }
    }
    final String attrVal = SvgDom.getNonBlankAttribute(element, "opacity");
    if (attrVal != null) {
      final double parsed = SvgLengthParser.parseOpacity(attrVal, Double.NaN);
      if (Double.isFinite(parsed)) {
        return parsed;
      }
    }
    return 1.0;
  }

  private static PaintValue resolvePaint(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName,
      final PaintValue inherited) {
    final String raw = getPropertyValue(element, inline, host, propName);
    if (raw == null) {
      return inherited;
    }
    final PaintValue parsed = SvgColorParser.parsePaint(raw);
    if (parsed == null || parsed.kind() == Kind.INHERIT) {
      return inherited;
    }
    return parsed;
  }

  private static double resolveClampedOpacity(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName,
      final double inherited) {
    final String raw = getPropertyValue(element, inline, host, propName);
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    return SvgLengthParser.parseOpacity(raw, inherited);
  }

  private static int resolveFillRule(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final int inherited) {
    return resolveRule(element, inline, host, "fill-rule", inherited);
  }

  private static int resolveRule(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName,
      final int inherited) {
    final String raw = getPropertyValue(element, inline, host, propName);
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "evenodd" -> Path2D.WIND_EVEN_ODD;
      case "nonzero" -> Path2D.WIND_NON_ZERO;
      case "inherit" -> inherited;
      default -> inherited;
    };
  }

  private static @Nullable String resolveRefId(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName) {
    final String raw = getPropertyValue(element, inline, host, propName);
    if (raw == null || "none".equalsIgnoreCase(raw)) {
      return null;
    }
    return SvgIdResolver.extractFragmentId(raw);
  }

  private static boolean resolveMaskTypeAlpha(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host) {
    final String raw = getPropertyValue(element, inline, host, "mask-type");
    return raw != null && "alpha".equalsIgnoreCase(raw);
  }

  private static PointerEvents resolvePointerEvents(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final PointerEvents inherited) {
    final String raw = getPropertyValue(element, inline, host, "pointer-events");
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "none" -> PointerEvents.NONE;
      case "auto", "visiblepainted" -> PointerEvents.VISIBLE_PAINTED;
      case "visiblefill" -> PointerEvents.VISIBLE_FILL;
      case "visiblestroke" -> PointerEvents.VISIBLE_STROKE;
      case "visible" -> PointerEvents.VISIBLE;
      case "painted" -> PointerEvents.PAINTED;
      case "fill" -> PointerEvents.FILL;
      case "stroke" -> PointerEvents.STROKE;
      case "all" -> PointerEvents.ALL;
      case "bounding-box" -> PointerEvents.BOUNDING_BOX;
      case "inherit" -> inherited;
      default -> inherited;
    };
  }

  private static double resolveNonNegativeLength(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize,
      final double inherited) {
    final String raw = getPropertyValue(element, inline, host, propName);
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    final double parsed = SvgLengthParser.parseAndResolve(raw, referenceSize, fontSize, rootFontSize, Double.NaN);
    if (!Double.isFinite(parsed) || parsed < 0.0) {
      return inherited;
    }
    return parsed;
  }

  private static int resolveLineCap(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final int inherited) {
    final String raw = getPropertyValue(element, inline, host, "stroke-linecap");
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "butt" -> BasicStroke.CAP_BUTT;
      case "round" -> BasicStroke.CAP_ROUND;
      case "square" -> BasicStroke.CAP_SQUARE;
      case "inherit" -> inherited;
      default -> inherited;
    };
  }

  private static int resolveLineJoin(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final int inherited) {
    final String raw = getPropertyValue(element, inline, host, "stroke-linejoin");
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "miter" -> BasicStroke.JOIN_MITER;
      case "round" -> BasicStroke.JOIN_ROUND;
      case "bevel" -> BasicStroke.JOIN_BEVEL;
      case "inherit" -> inherited;
      default -> inherited;
    };
  }

  private static float resolveMiterLimit(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final float inherited) {
    final String raw = getPropertyValue(element, inline, host, "stroke-miterlimit");
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    final double parsed = SvgLengthParser.parseAndResolve(raw, 0.0, DEFAULT_FONT_SIZE, DEFAULT_FONT_SIZE, Double.NaN);
    if (!Double.isFinite(parsed) || parsed < 1.0) {
      return inherited;
    }
    return (float) parsed;
  }

  private static float @Nullable [] resolveDashArray(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize,
      final float @Nullable [] inherited) {
    final String raw = getPropertyValue(element, inline, host, "stroke-dasharray");
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    if ("none".equalsIgnoreCase(raw)) {
      return null;
    }
    final String[] tokens = raw.split("[,\\s]+");
    if (tokens.length == 0) {
      return null;
    }
    final float[] values = new float[tokens.length];
    double sum = 0.0;
    for (int i = 0; i < tokens.length; i++) {
      final SvgLengthParser.Length length = SvgLengthParser.parse(tokens[i]);
      if (length == null) {
        return inherited;
      }
      final double resolved = SvgLengthParser.resolve(length, referenceSize, fontSize, rootFontSize);
      if (!Double.isFinite(resolved) || resolved < 0.0) {
        return inherited;
      }
      values[i] = (float) resolved;
      sum += values[i];
    }
    // Java2D BasicStroke rejects all-zero dash arrays; treat as solid per SVG spec.
    if (sum <= 0.0) {
      return null;
    }
    if ((values.length & 1) == 1) {
      final float[] doubled = new float[values.length * 2];
      System.arraycopy(values, 0, doubled, 0, values.length);
      System.arraycopy(values, 0, doubled, values.length, values.length);
      return doubled;
    }
    return values;
  }

  private static float resolveDashOffset(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize,
      final float inherited) {
    final String raw = getPropertyValue(element, inline, host, "stroke-dashoffset");
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    final double parsed = SvgLengthParser.parseAndResolve(raw, referenceSize, fontSize, rootFontSize, Double.NaN);
    return Double.isFinite(parsed) ? (float) parsed : inherited;
  }

  private static double resolveFontSize(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final double inherited,
      final double rootFontSize) {
    final String raw = getPropertyValue(element, inline, host, "font-size");
    if (raw == null) {
      return inherited;
    }
    final String lower = raw.toLowerCase(Locale.ROOT);
    return switch (lower) {
      case "inherit" -> inherited;
      case "larger" -> inherited * 1.2;
      case "smaller" -> inherited / 1.2;
      case "xx-small" -> 9.0;
      case "x-small" -> 10.0;
      case "small" -> 13.0;
      case "medium" -> 16.0;
      case "large" -> 18.0;
      case "x-large" -> 24.0;
      case "xx-large" -> 32.0;
      default -> {
        final double parsed = SvgLengthParser.parseAndResolve(raw, inherited, inherited, rootFontSize, Double.NaN);
        yield (Double.isFinite(parsed) && parsed >= 0.0) ? parsed : inherited;
      }
    };
  }

  private static String resolveStringProperty(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName,
      final String inherited) {
    final String raw = getPropertyValue(element, inline, host, propName);
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    return raw;
  }

  private static TextAnchor resolveTextAnchor(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final TextAnchor inherited) {
    final String raw = getPropertyValue(element, inline, host, "text-anchor");
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "start" -> TextAnchor.START;
      case "middle" -> TextAnchor.MIDDLE;
      case "end" -> TextAnchor.END;
      case "inherit" -> inherited;
      default -> inherited;
    };
  }

  private static DominantBaseline resolveDominantBaseline(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final DominantBaseline inherited) {
    final String raw = getPropertyValue(element, inline, host, "dominant-baseline");
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "auto" -> DominantBaseline.AUTO;
      case "alphabetic" -> DominantBaseline.ALPHABETIC;
      case "middle" -> DominantBaseline.MIDDLE;
      case "central" -> DominantBaseline.CENTRAL;
      case "hanging" -> DominantBaseline.HANGING;
      case "mathematical" -> DominantBaseline.MATHEMATICAL;
      case "text-before-edge", "text-top" -> DominantBaseline.TEXT_BEFORE_EDGE;
      case "text-after-edge", "text-bottom" -> DominantBaseline.TEXT_AFTER_EDGE;
      case "ideographic" -> DominantBaseline.IDEOGRAPHIC;
      case "inherit" -> inherited;
      default -> inherited;
    };
  }

  private static double resolveLetterSpacing(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize,
      final double inherited) {
    final String raw = getPropertyValue(element, inline, host, "letter-spacing");
    if (raw == null || "inherit".equalsIgnoreCase(raw)) {
      return inherited;
    }
    if ("normal".equalsIgnoreCase(raw)) {
      return 0.0;
    }
    final double parsed = SvgLengthParser.parseAndResolve(raw, referenceSize, fontSize, rootFontSize, Double.NaN);
    return Double.isFinite(parsed) ? parsed : inherited;
  }

  private static int resolveTextDecoration(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final int inherited) {
    final String raw = getPropertyValue(element, inline, host, "text-decoration");
    if (raw == null) {
      return TEXT_DECORATION_NONE;
    }
    final String lower = raw.toLowerCase(Locale.ROOT);
    if ("inherit".equals(lower)) {
      return inherited;
    }
    if ("none".equals(lower)) {
      return TEXT_DECORATION_NONE;
    }
    int flags = TEXT_DECORATION_NONE;
    for (final String token : lower.split("\\s+")) {
      switch (token) {
        case "underline" -> flags |= TEXT_DECORATION_UNDERLINE;
        case "overline" -> flags |= TEXT_DECORATION_OVERLINE;
        case "line-through" -> flags |= TEXT_DECORATION_LINE_THROUGH;
        default -> {
        }
      }
    }
    return flags;
  }

  private static @Nullable String getPropertyValue(
      final Element element,
      final Map<String, String> inline,
      final SvgHostContext host,
      final String propName) {
    final String cssVal = host.getDeclaredCssProperty(element, propName);
    if (cssVal != null && !cssVal.isBlank()) {
      return cssVal.trim();
    }
    final String inlineVal = inline.get(propName);
    if (inlineVal != null && !inlineVal.isBlank()) {
      return inlineVal.trim();
    }
    return SvgDom.getNonBlankAttribute(element, propName);
  }
}
