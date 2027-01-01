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

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineMetrics;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.parse.SvgDom;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.lobobrowser.svg.render.SvgStyle.DominantBaseline;
import org.lobobrowser.svg.render.SvgStyle.TextAnchor;
import org.lobobrowser.util.gui.FontFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Pure Java2D layout engine for SVG {@code <text>}, {@code <tspan>}, and
 * inline {@code <a>} text runs.
 */
final class SvgTextLayout {

  private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
  private static final float TINY_FONT_REF_SIZE = 100.0f;
  private static final int MAX_TEXT_DEPTH = 64;
  private static final double[] EMPTY_COORDS = new double[0];

  private static final Set<String> IGNORED_TEXT_CHILDREN = Set.of(
      "defs", "title", "desc", "metadata", "style", "script");

  record PositionedRun(
      Element ownerElement,
      SvgStyle style,
      Shape outline,
      Rectangle2D cellBounds,
      double baselineY,
      double startX,
      double endX,
      int effectiveDecoration,
      float underlineOffset,
      float underlineThickness,
      float strikethroughOffset,
      float strikethroughThickness,
      float ascent) {
  }

  record LayoutResult(List<PositionedRun> runs, @Nullable Rectangle2D combinedBounds) {
    static final LayoutResult EMPTY = new LayoutResult(List.of(), null);
  }

  private sealed interface Event {
    record Enter(
        Element element,
        SvgStyle style,
        int effectiveDecoration,
        double[] xList,
        double[] yList,
        double[] dxList,
        double[] dyList) implements Event {
    }

    record Leave() implements Event {
    }

    record GlyphChar(
        char ch,
        Element ownerElement,
        SvgStyle style,
        int effectiveDecoration,
        boolean preserveSpace) implements Event {
    }
  }

  private record CoordFrame(
      int startCharIndex,
      double[] xList,
      double[] yList,
      double[] dxList,
      double[] dyList) {
  }

  private record PositionedChar(
      char ch,
      Element ownerElement,
      SvgStyle style,
      int effectiveDecoration,
      @Nullable Double x,
      @Nullable Double y,
      @Nullable Double dx,
      @Nullable Double dy) {
  }

  private static final class PendingRun {
    final Element ownerElement;
    final SvgStyle style;
    final Shape rawOutline;
    final double startX;
    final double endX;
    final double baselineY;
    final int effectiveDecoration;
    final float underlineOffset;
    final float underlineThickness;
    final float strikethroughOffset;
    final float strikethroughThickness;
    final float ascent;
    final float descent;

    PendingRun(
        final Element ownerElement,
        final SvgStyle style,
        final Shape rawOutline,
        final double startX,
        final double endX,
        final double baselineY,
        final int effectiveDecoration,
        final float underlineOffset,
        final float underlineThickness,
        final float strikethroughOffset,
        final float strikethroughThickness,
        final float ascent,
        final float descent) {
      this.ownerElement = ownerElement;
      this.style = style;
      this.rawOutline = rawOutline;
      this.startX = startX;
      this.endX = endX;
      this.baselineY = baselineY;
      this.effectiveDecoration = effectiveDecoration;
      this.underlineOffset = underlineOffset;
      this.underlineThickness = underlineThickness;
      this.strikethroughOffset = strikethroughOffset;
      this.strikethroughThickness = strikethroughThickness;
      this.ascent = ascent;
      this.descent = descent;
    }
  }

  private static final class TextChunk {
    final double anchorX;
    final TextAnchor textAnchor;
    final List<PendingRun> runs = new ArrayList<>();
    double maxEndX;

    TextChunk(final double anchorX, final TextAnchor textAnchor) {
      this.anchorX = anchorX;
      this.textAnchor = textAnchor;
      this.maxEndX = anchorX;
    }

    void add(final PendingRun run) {
      this.runs.add(run);
      if (run.endX > this.maxEndX) {
        this.maxEndX = run.endX;
      }
    }
  }

  private SvgTextLayout() {
  }

  /**
   * Lays out a {@code <text>} element into positioned glyph outline runs and
   * their combined bounding box.
   */
  static LayoutResult layout(
      final Element textElement,
      final SvgStyle textStyle,
      final SvgHostContext host,
      final double vpUserW,
      final double vpUserH) {
    final List<Event> rawEvents = new ArrayList<>();
    final boolean rootPreserve = resolvePreserveSpace(textElement, false);
    collectEvents(textElement, textStyle, textStyle.textDecoration(), rootPreserve, host, vpUserW, vpUserH, rawEvents, 0);

    final List<Event> normalized = normalizeWhitespace(rawEvents);
    final List<PositionedChar> chars = assignCoordinates(normalized);
    if (chars.isEmpty()) {
      return LayoutResult.EMPTY;
    }

    final List<TextChunk> chunks = buildChunks(chars);
    if (chunks.isEmpty()) {
      return LayoutResult.EMPTY;
    }

    final List<PositionedRun> finalRuns = new ArrayList<>();
    Rectangle2D combined = null;

    for (final TextChunk chunk : chunks) {
      final double chunkWidth = Math.max(0.0, chunk.maxEndX - chunk.anchorX);
      final double shiftX = switch (chunk.textAnchor) {
        case START -> 0.0;
        case MIDDLE -> -chunkWidth * 0.5;
        case END -> -chunkWidth;
      };
      for (final PendingRun pending : chunk.runs) {
        final double startX = pending.startX + shiftX;
        final double endX = pending.endX + shiftX;
        final Shape outline = (shiftX == 0.0 && pending.baselineY == 0.0 && pending.startX == 0.0)
            ? pending.rawOutline
            : AffineTransform.getTranslateInstance(startX, pending.baselineY).createTransformedShape(pending.rawOutline);
        final Rectangle2D cellBounds = new Rectangle2D.Double(
            startX,
            pending.baselineY - pending.ascent,
            Math.max(0.0, endX - startX),
            Math.max(0.0, pending.ascent + pending.descent));
        final PositionedRun run = new PositionedRun(
            pending.ownerElement,
            pending.style,
            outline,
            cellBounds,
            pending.baselineY,
            startX,
            endX,
            pending.effectiveDecoration,
            pending.underlineOffset,
            pending.underlineThickness,
            pending.strikethroughOffset,
            pending.strikethroughThickness,
            pending.ascent);
        finalRuns.add(run);
        final Rectangle2D runBounds = outline.getBounds2D();
        final Rectangle2D contrib = (runBounds.getWidth() > 0.0 || runBounds.getHeight() > 0.0) ? runBounds : cellBounds;
        if (contrib.getWidth() > 0.0 || contrib.getHeight() > 0.0) {
          combined = combined == null
              ? new Rectangle2D.Double(contrib.getX(), contrib.getY(), contrib.getWidth(), contrib.getHeight())
              : combined.createUnion(contrib);
        }
      }
    }

    return finalRuns.isEmpty() ? LayoutResult.EMPTY : new LayoutResult(finalRuns, combined);
  }

  /**
   * Builds a combined glyph outline path for all visible runs inside
   * {@code textElement}, or {@code null} when empty.
   */
  static @Nullable Shape buildCombinedOutline(
      final Element textElement,
      final SvgStyle textStyle,
      final SvgHostContext host,
      final double vpUserW,
      final double vpUserH) {
    final LayoutResult result = layout(textElement, textStyle, host, vpUserW, vpUserH);
    if (result.runs().isEmpty()) {
      return null;
    }
    final Path2D.Double combined = new Path2D.Double(Path2D.WIND_NON_ZERO);
    boolean hasAny = false;
    for (final PositionedRun run : result.runs()) {
      if (!run.style().visible()) {
        continue;
      }
      combined.append(run.outline(), false);
      hasAny = true;
    }
    return hasAny ? combined : null;
  }

  /**
   * Computes the combined bounding box of {@code textElement}.
   */
  static @Nullable Rectangle2D computeBounds(
      final Element textElement,
      final SvgStyle textStyle,
      final SvgHostContext host,
      final double vpUserW,
      final double vpUserH) {
    return layout(textElement, textStyle, host, vpUserW, vpUserH).combinedBounds();
  }

  /**
   * Builds filled decoration bars for active {@code underline},
   * {@code line-through}, and {@code overline} flags on {@code run}.
   */
  static List<Shape> buildDecorationShapes(final PositionedRun run) {
    final int deco = run.effectiveDecoration();
    final double width = run.endX() - run.startX();
    if (deco == SvgStyle.TEXT_DECORATION_NONE || width <= 0.0) {
      return List.of();
    }
    final List<Shape> shapes = new ArrayList<>(3);
    if ((deco & SvgStyle.TEXT_DECORATION_UNDERLINE) != 0) {
      final double thickness = Math.max(0.5, run.underlineThickness());
      shapes.add(new Rectangle2D.Double(run.startX(), run.baselineY() + run.underlineOffset(), width, thickness));
    }
    if ((deco & SvgStyle.TEXT_DECORATION_LINE_THROUGH) != 0) {
      final double thickness = Math.max(0.5, run.strikethroughThickness());
      shapes.add(new Rectangle2D.Double(run.startX(), run.baselineY() + run.strikethroughOffset(), width, thickness));
    }
    if ((deco & SvgStyle.TEXT_DECORATION_OVERLINE) != 0) {
      final double thickness = Math.max(0.5, run.underlineThickness());
      shapes.add(new Rectangle2D.Double(run.startX(), run.baselineY() - run.ascent(), width, thickness));
    }
    return shapes;
  }

  private static void collectEvents(
      final Element element,
      final SvgStyle style,
      final int effectiveDecoration,
      final boolean preserveSpace,
      final SvgHostContext host,
      final double vpUserW,
      final double vpUserH,
      final List<Event> out,
      final int depth) {
    if (depth > MAX_TEXT_DEPTH) {
      return;
    }
    final double[] xList = parseCoordList(SvgDom.getAttribute(element, "x"), vpUserW, style.fontSize(), style.rootFontSize());
    final double[] yList = parseCoordList(SvgDom.getAttribute(element, "y"), vpUserH, style.fontSize(), style.rootFontSize());
    final double[] dxList = parseCoordList(SvgDom.getAttribute(element, "dx"), vpUserW, style.fontSize(), style.rootFontSize());
    final double[] dyList = parseCoordList(SvgDom.getAttribute(element, "dy"), vpUserH, style.fontSize(), style.rootFontSize());
    out.add(new Event.Enter(element, style, effectiveDecoration, xList, yList, dxList, dyList));

    for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
      final short nodeType = child.getNodeType();
      if (nodeType == Node.TEXT_NODE || nodeType == Node.CDATA_SECTION_NODE) {
        final String text = child.getNodeValue();
        if (text != null) {
          for (int i = 0; i < text.length(); i++) {
            final char raw = text.charAt(i);
            final char normalized;
            if (raw == '\r') {
              if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                i++;
              }
              normalized = ' ';
            } else if (raw == '\n' || raw == '\t') {
              normalized = ' ';
            } else {
              normalized = raw;
            }
            out.add(new Event.GlyphChar(normalized, element, style, effectiveDecoration, preserveSpace));
          }
        }
      } else if (child instanceof Element childEl) {
        final String tag = SvgDom.localTagName(childEl);
        if (IGNORED_TEXT_CHILDREN.contains(tag)) {
          continue;
        }
        if ("tspan".equals(tag) || "a".equals(tag)) {
          final SvgStyle childStyle = style.deriveFor(childEl, host, vpUserW, vpUserH);
          if (childStyle.displayNone()) {
            continue;
          }
          final int childDeco = effectiveDecoration | childStyle.textDecoration();
          final boolean childPreserve = resolvePreserveSpace(childEl, preserveSpace);
          collectEvents(childEl, childStyle, childDeco, childPreserve, host, vpUserW, vpUserH, out, depth + 1);
        }
      }
    }
    out.add(new Event.Leave());
  }

  private static List<Event> normalizeWhitespace(final List<Event> rawEvents) {
    final List<Event> collapsed = new ArrayList<>(rawEvents.size());
    boolean lastWasDefaultSpace = false;
    int firstNonSpaceIdx = -1;
    int lastNonSpaceIdx = -1;

    for (final Event event : rawEvents) {
      if (event instanceof Event.GlyphChar gc) {
        if (!gc.preserveSpace() && gc.ch() == ' ') {
          if (lastWasDefaultSpace) {
            continue;
          }
          lastWasDefaultSpace = true;
          collapsed.add(gc);
        } else {
          lastWasDefaultSpace = false;
          final int idx = collapsed.size();
          if (firstNonSpaceIdx < 0) {
            firstNonSpaceIdx = idx;
          }
          lastNonSpaceIdx = idx;
          collapsed.add(gc);
        }
      } else {
        collapsed.add(event);
      }
    }

    if (firstNonSpaceIdx < 0) {
      // Only default whitespace (if any); keep preserved spaces only.
      return List.of();
    }

    final List<Event> trimmed = new ArrayList<>(collapsed.size());
    for (int i = 0; i < collapsed.size(); i++) {
      final Event event = collapsed.get(i);
      if (event instanceof Event.GlyphChar gc && !gc.preserveSpace() && gc.ch() == ' ') {
        if (i < firstNonSpaceIdx || i > lastNonSpaceIdx) {
          continue;
        }
      }
      trimmed.add(event);
    }
    return trimmed;
  }

  private static List<PositionedChar> assignCoordinates(final List<Event> events) {
    final List<PositionedChar> chars = new ArrayList<>();
    final Deque<CoordFrame> stack = new ArrayDeque<>();
    int charIndex = 0;

    for (final Event event : events) {
      if (event instanceof Event.Enter enter) {
        stack.push(new CoordFrame(charIndex, enter.xList(), enter.yList(), enter.dxList(), enter.dyList()));
      } else if (event instanceof Event.Leave) {
        if (!stack.isEmpty()) {
          stack.pop();
        }
      } else if (event instanceof Event.GlyphChar gc) {
        Double x = null;
        Double y = null;
        Double dx = null;
        Double dy = null;
        for (final CoordFrame frame : stack) {
          final int localIdx = charIndex - frame.startCharIndex();
          if (localIdx < 0) {
            continue;
          }
          if (x == null && localIdx < frame.xList().length) {
            x = frame.xList()[localIdx];
          }
          if (y == null && localIdx < frame.yList().length) {
            y = frame.yList()[localIdx];
          }
          if (dx == null && localIdx < frame.dxList().length) {
            dx = frame.dxList()[localIdx];
          }
          if (dy == null && localIdx < frame.dyList().length) {
            dy = frame.dyList()[localIdx];
          }
          if (x != null && y != null && dx != null && dy != null) {
            break;
          }
        }
        chars.add(new PositionedChar(gc.ch(), gc.ownerElement(), gc.style(), gc.effectiveDecoration(), x, y, dx, dy));
        charIndex++;
      }
    }
    return chars;
  }

  private static List<TextChunk> buildChunks(final List<PositionedChar> chars) {
    final List<TextChunk> chunks = new ArrayList<>();
    TextChunk currentChunk = null;
    double cursorX = 0.0;
    double cursorY = 0.0;

    int i = 0;
    final int n = chars.size();
    while (i < n) {
      final PositionedChar first = chars.get(i);
      final boolean startsNewChunk = (currentChunk == null) || first.x() != null || first.y() != null;

      if (first.x() != null) {
        cursorX = first.x();
      }
      if (first.y() != null) {
        cursorY = first.y();
      }
      if (first.dx() != null) {
        cursorX += first.dx();
      }
      if (first.dy() != null) {
        cursorY += first.dy();
      }

      if (startsNewChunk) {
        currentChunk = new TextChunk(cursorX, first.style().textAnchor());
        chunks.add(currentChunk);
      }

      final StringBuilder sb = new StringBuilder();
      sb.append(first.ch());
      int j = i + 1;
      while (j < n) {
        final PositionedChar next = chars.get(j);
        if (next.ownerElement() != first.ownerElement()
            || next.style() != first.style()
            || next.effectiveDecoration() != first.effectiveDecoration()
            || next.x() != null || next.y() != null || next.dx() != null || next.dy() != null) {
          break;
        }
        sb.append(next.ch());
        j++;
      }

      final PendingRun run = shapeRun(first, sb.toString(), cursorX, cursorY);
      if (run != null) {
        currentChunk.add(run);
        cursorX = run.endX;
      }
      i = j;
    }

    return chunks;
  }

  private static @Nullable PendingRun shapeRun(
      final PositionedChar first,
      final String text,
      final double startX,
      final double anchorY) {
    final SvgStyle style = first.style();
    final double fontSize = style.fontSize();
    if (!Double.isFinite(fontSize) || fontSize <= 0.0 || text.isEmpty()) {
      return null;
    }

    final boolean tiny = fontSize < 1.0;
    final float layoutSize = tiny ? TINY_FONT_REF_SIZE : (float) fontSize;
    final double scale = tiny ? (fontSize / TINY_FONT_REF_SIZE) : 1.0;

    final Font baseFont = FontFactory.getInstance().getFont(
        style.fontFamily(), style.fontStyle(), null, style.fontWeight(), Math.max(1.0f, layoutSize), null, null);
    final Font font = baseFont.deriveFont(layoutSize);

    final GlyphVector gv = font.createGlyphVector(FRC, text);
    final int numGlyphs = gv.getNumGlyphs();
    final double letterSpacing = style.letterSpacing();
    if (letterSpacing != 0.0 && numGlyphs > 1) {
      final double spacedDelta = letterSpacing / scale;
      for (int gi = 1; gi < numGlyphs; gi++) {
        final Point2D pos = gv.getGlyphPosition(gi);
        gv.setGlyphPosition(gi, new Point2D.Double(pos.getX() + gi * spacedDelta, pos.getY()));
      }
    }

    final LineMetrics lm = font.getLineMetrics(text, FRC);
    final float ascent = (float) (lm.getAscent() * scale);
    final float descent = (float) (lm.getDescent() * scale);
    final float underlineOffset = (float) (lm.getUnderlineOffset() * scale);
    final float underlineThickness = (float) (lm.getUnderlineThickness() * scale);
    final float strikethroughOffset = (float) (lm.getStrikethroughOffset() * scale);
    final float strikethroughThickness = (float) (lm.getStrikethroughThickness() * scale);

    final double baselineShift = computeBaselineShift(style.dominantBaseline(), ascent, descent, strikethroughOffset);
    final double baselineY = anchorY + baselineShift;

    final double rawAdvance = gv.getGlyphPosition(numGlyphs).getX();
    final double extraSpacing = (letterSpacing != 0.0 && numGlyphs > 1) ? (numGlyphs - 1) * letterSpacing : 0.0;
    final double advance = rawAdvance * scale + extraSpacing;

    Shape rawOutline = gv.getOutline();
    if (scale != 1.0) {
      rawOutline = AffineTransform.getScaleInstance(scale, scale).createTransformedShape(rawOutline);
    }

    return new PendingRun(
        first.ownerElement(),
        style,
        rawOutline,
        startX,
        startX + advance,
        baselineY,
        first.effectiveDecoration(),
        underlineOffset,
        underlineThickness,
        strikethroughOffset,
        strikethroughThickness,
        ascent,
        descent);
  }

  private static double computeBaselineShift(
      final DominantBaseline baseline,
      final float ascent,
      final float descent,
      final float strikethroughOffset) {
    return switch (baseline) {
      case AUTO, ALPHABETIC -> 0.0;
      case CENTRAL -> (ascent - descent) * 0.5;
      case MIDDLE -> Math.abs(strikethroughOffset) > 0.01f ? -strikethroughOffset : ascent * 0.35;
      case HANGING -> ascent * 0.8;
      case MATHEMATICAL -> ascent * 0.5;
      case TEXT_BEFORE_EDGE -> ascent;
      case TEXT_AFTER_EDGE, IDEOGRAPHIC -> -descent;
    };
  }

  private static boolean resolvePreserveSpace(final Element element, final boolean inherited) {
    final String raw = SvgDom.getNonBlankAttribute(element, "xml:space");
    if (raw == null) {
      return inherited;
    }
    final String lower = raw.toLowerCase(Locale.ROOT);
    if ("preserve".equals(lower)) {
      return true;
    }
    if ("default".equals(lower)) {
      return false;
    }
    return inherited;
  }

  private static double[] parseCoordList(
      final @Nullable String raw,
      final double referenceSize,
      final double fontSize,
      final double rootFontSize) {
    if (raw == null || raw.isBlank()) {
      return EMPTY_COORDS;
    }
    final String[] tokens = raw.trim().split("[,\\s]+");
    if (tokens.length == 0) {
      return EMPTY_COORDS;
    }
    final double[] coords = new double[tokens.length];
    int count = 0;
    for (final String token : tokens) {
      if (token.isEmpty()) {
        continue;
      }
      final double resolved = SvgLengthParser.parseAndResolve(token, referenceSize, fontSize, rootFontSize, Double.NaN);
      if (!Double.isFinite(resolved)) {
        break;
      }
      coords[count++] = resolved;
    }
    if (count == 0) {
      return EMPTY_COORDS;
    }
    if (count == coords.length) {
      return coords;
    }
    final double[] trimmed = new double[count];
    System.arraycopy(coords, 0, trimmed, 0, count);
    return trimmed;
  }
}
