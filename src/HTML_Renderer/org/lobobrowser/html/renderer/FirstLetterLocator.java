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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.lobobrowser.html.domimpl.DocumentFragmentImpl;
import org.lobobrowser.html.domimpl.FirstLetterElement;
import org.lobobrowser.html.domimpl.GeneratedElement;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Node;

/**
 * Pre-scan helper that locates the CSS 2.1 §5.12.2 {@code ::first-letter}
 * segment(s) or delegated child block container inside a formatted block.
 */
final class FirstLetterLocator {

  private static final Set<String> REPLACED_OR_BREAK_TAGS = Set.of(
      "IMG", "INPUT", "TEXTAREA", "SELECT", "HR", "IFRAME",
      "OBJECT", "APPLET", "EMBED", "CANVAS", "SVG", "BR");

  private static final Set<String> NON_CONTAINER_TAGS = Set.of(
      "IMG", "INPUT", "TEXTAREA", "SELECT", "HR", "IFRAME",
      "OBJECT", "APPLET", "EMBED", "CANVAS", "SVG", "BR",
      "SCRIPT", "STYLE", "HEAD", "TITLE", "META", "LINK");

  private enum State {
    SEARCHING,
    LEADING_PUNCT,
    TRAILING_PUNCT,
    DONE,
    ABORTED
  }

  private enum BlockProbeResult {
    EMPTY,
    MATCH,
    ABORT
  }

  static final class Segment {
    final NodeImpl textNode;
    final HTMLElementImpl enclosingElement;
    final int startOffset;
    final int endOffset;

    Segment(
        final NodeImpl textNode,
        final HTMLElementImpl enclosingElement,
        final int startOffset,
        final int endOffset) {
      this.textNode = textNode;
      this.enclosingElement = enclosingElement;
      this.startOffset = startOffset;
      this.endOffset = endOffset;
    }
  }

  static final class Plan {
    final List<HTMLElementImpl> origins;
    final List<Segment> segments;
    final HTMLElementImpl delegateToBlock;

    private Plan(
        final List<HTMLElementImpl> origins,
        final List<Segment> segments,
        final HTMLElementImpl delegateToBlock) {
      this.origins = origins;
      this.segments = segments;
      this.delegateToBlock = delegateToBlock;
    }

    static Plan withSegments(final List<HTMLElementImpl> origins, final List<Segment> segments) {
      return new Plan(origins, segments, null);
    }

    static Plan delegateTo(final List<HTMLElementImpl> origins, final HTMLElementImpl childBlock) {
      return new Plan(origins, Collections.emptyList(), childBlock);
    }

    Segment findSegment(final NodeImpl textNode) {
      for (int i = 0, size = this.segments.size(); i < size; i++) {
        final Segment seg = this.segments.get(i);
        if (seg.textNode == textNode) {
          return seg;
        }
      }
      return null;
    }

    String combinedText() {
      if (this.segments.size() == 1) {
        final Segment seg = this.segments.get(0);
        return seg.textNode.getNodeValue().substring(seg.startOffset, seg.endOffset);
      }
      final StringBuilder sb = new StringBuilder();
      for (int i = 0, size = this.segments.size(); i < size; i++) {
        final Segment seg = this.segments.get(i);
        final String text = seg.textNode.getNodeValue();
        sb.append(text, seg.startOffset, seg.endOffset);
      }
      return sb.toString();
    }
  }

  private State state = State.SEARCHING;
  private boolean matchedLetter = false;
  private HTMLElementImpl delegatedBlock = null;
  private final ArrayList<Segment> segments;
  private final UserAgentContext userAgentContext;
  private final boolean allowDelegate;

  private FirstLetterLocator(final UserAgentContext userAgentContext, final boolean allowDelegate) {
    this.userAgentContext = userAgentContext;
    this.allowDelegate = allowDelegate;
    this.segments = allowDelegate ? new ArrayList<>(2) : null;
  }

  static boolean isEligibleBlockContainer(final NodeImpl node) {
    if (!(node instanceof HTMLElementImpl) || (node instanceof FirstLetterElement)
        || (node instanceof GeneratedElement)) {
      return false;
    }
    final HTMLElementImpl el = (HTMLElementImpl) node;
    final String upperTag = el.getNodeName().toUpperCase(Locale.ROOT);
    if (NON_CONTAINER_TAGS.contains(upperTag)) {
      return false;
    }
    final RenderState rs = el.getRenderState();
    if (rs == null) {
      return false;
    }
    int display = rs.getDisplay();
    if (display == RenderState.DISPLAY_NONE) {
      return false;
    }
    final int pos = rs.getPosition();
    if ((pos == RenderState.POSITION_ABSOLUTE) || (pos == RenderState.POSITION_FIXED)
        || (rs.getFloat() != RenderState.FLOAT_NONE)) {
      display = RBlockViewport.blockifyDisplay(display);
    }
    return isBlockContainerDisplay(display);
  }

  private static boolean isBlockContainerDisplay(final int display) {
    return (display == RenderState.DISPLAY_BLOCK)
        || (display == RenderState.DISPLAY_FLOW_ROOT)
        || (display == RenderState.DISPLAY_LIST_ITEM)
        || (display == RenderState.DISPLAY_INLINE_BLOCK)
        || (display == RenderState.DISPLAY_TABLE_CELL)
        || (display == RenderState.DISPLAY_TABLE_CAPTION);
  }

  static Plan locate(
      final NodeImpl rootNode,
      final List<HTMLElementImpl> origins,
      final UserAgentContext uac) {
    if (!(rootNode instanceof HTMLElementImpl) || origins == null || origins.isEmpty()) {
      return null;
    }
    final FirstLetterLocator locator = new FirstLetterLocator(uac, true);
    locator.scanChildren(rootNode, (HTMLElementImpl) rootNode);
    if (locator.delegatedBlock != null) {
      return Plan.delegateTo(origins, locator.delegatedBlock);
    }
    if (locator.matchedLetter && !locator.segments.isEmpty()) {
      return Plan.withSegments(origins, locator.segments);
    }
    return null;
  }

  private BlockProbeResult probeChildBlock(final HTMLElementImpl childBlock) {
    final FirstLetterLocator probe = new FirstLetterLocator(this.userAgentContext, false);
    probe.scanChildren(childBlock, childBlock);
    if (probe.matchedLetter) {
      return BlockProbeResult.MATCH;
    }
    if (probe.state == State.ABORTED || probe.state == State.LEADING_PUNCT) {
      return BlockProbeResult.ABORT;
    }
    return BlockProbeResult.EMPTY;
  }

  private void scanChildren(final NodeImpl parent, final HTMLElementImpl enclosingElement) {
    final NodeImpl[] children = RBlockViewport.getAllNodeChildren(parent);
    if (children == null) {
      return;
    }
    for (int i = 0; i < children.length; i++) {
      if ((this.state == State.DONE) || (this.state == State.ABORTED) || (this.delegatedBlock != null)) {
        return;
      }
      final NodeImpl child = children[i];
      final short nodeType = child.getNodeType();
      if ((nodeType == Node.TEXT_NODE) || (nodeType == Node.CDATA_SECTION_NODE)) {
        scanTextNode(child, enclosingElement);
      } else if (nodeType == Node.ELEMENT_NODE) {
        scanElement((HTMLElementImpl) child);
      } else if (nodeType == Node.DOCUMENT_FRAGMENT_NODE) {
        final DocumentFragmentImpl frag = (DocumentFragmentImpl) child;
        final NodeImpl[] fragChildren = frag.getChildrenArray();
        if (fragChildren != null) {
          for (final NodeImpl fragChild : fragChildren) {
            if ((this.state == State.DONE) || (this.state == State.ABORTED) || (this.delegatedBlock != null)) {
              return;
            }
            scanChildren(fragChild, enclosingElement);
          }
        }
      }
      // COMMENT_NODE and PROCESSING_INSTRUCTION_NODE are ignored.
    }
  }

  private void scanElement(final HTMLElementImpl child) {
    final String upperTag = child.getNodeName().toUpperCase(Locale.ROOT);
    if (RBlockViewport.isNonRenderedTag(upperTag, this.userAgentContext)) {
      return;
    }
    final RenderState rs = child.getRenderState();
    if (rs != null) {
      final int display = rs.getDisplay();
      if ((display == RenderState.DISPLAY_NONE)
          || (display == RenderState.DISPLAY_TABLE_COLUMN)
          || (display == RenderState.DISPLAY_TABLE_COLUMN_GROUP)) {
        return;
      }
      final int pos = rs.getPosition();
      if ((pos == RenderState.POSITION_ABSOLUTE) || (pos == RenderState.POSITION_FIXED)
          || (rs.getFloat() != RenderState.FLOAT_NONE)) {
        return;
      }
    }
    if (RBlockViewport.isFloatableAlignTag(upperTag)) {
      final String align = child.getAttribute("align");
      if ("left".equalsIgnoreCase(align) || "right".equalsIgnoreCase(align)) {
        return;
      }
    }
    if (REPLACED_OR_BREAK_TAGS.contains(upperTag)) {
      this.state = (this.state == State.TRAILING_PUNCT) ? State.DONE : State.ABORTED;
      return;
    }
    final int display = rs == null ? RenderState.DISPLAY_INLINE : rs.getDisplay();
    switch (display) {
    case RenderState.DISPLAY_INLINE:
      scanChildren(child, child);
      return;
    case RenderState.DISPLAY_INLINE_BLOCK:
    case RenderState.DISPLAY_INLINE_TABLE:
    case RenderState.DISPLAY_INLINE_FLEX:
    case RenderState.DISPLAY_TABLE:
    case RenderState.DISPLAY_FLEX:
      this.state = (this.state == State.TRAILING_PUNCT) ? State.DONE : State.ABORTED;
      return;
    case RenderState.DISPLAY_BLOCK:
    case RenderState.DISPLAY_LIST_ITEM:
    case RenderState.DISPLAY_FLOW_ROOT:
    case RenderState.DISPLAY_TABLE_CAPTION:
      if (this.state == State.TRAILING_PUNCT) {
        this.state = State.DONE;
        return;
      }
      if (this.state == State.LEADING_PUNCT) {
        this.state = State.ABORTED;
        return;
      }
      final BlockProbeResult probe = probeChildBlock(child);
      if (probe == BlockProbeResult.EMPTY) {
        return;
      }
      if (probe == BlockProbeResult.MATCH) {
        if (this.allowDelegate) {
          this.delegatedBlock = child;
        } else {
          this.matchedLetter = true;
          this.state = State.DONE;
        }
        return;
      }
      this.state = State.ABORTED;
      return;
    default:
      scanChildren(child, child);
    }
  }

  private void scanTextNode(final NodeImpl textNode, final HTMLElementImpl enclosingElement) {
    final String text = textNode.getNodeValue();
    if (text == null || text.isEmpty()) {
      return;
    }
    final RenderState rs = textNode.getRenderState();
    final boolean collapseWs = (rs == null) || (rs.getWhiteSpace() != RenderState.WS_PRE);
    final int len = text.length();
    int segStart = -1;
    int segEnd = -1;

    int i = 0;
    while (i < len) {
      final int cp = text.codePointAt(i);
      final int step = Character.charCount(cp);

      if (collapseWs && isCssCollapsibleWhitespace(cp)) {
        if (this.state == State.SEARCHING) {
          i += step;
          continue;
        }
        if (this.state == State.LEADING_PUNCT) {
          this.state = State.ABORTED;
          break;
        }
        this.state = State.DONE;
        break;
      }

      if (isNonCollapsibleWhitespace(cp, collapseWs)) {
        this.state = (this.state == State.TRAILING_PUNCT) ? State.DONE : State.ABORTED;
        break;
      }

      if (isFirstLetterPunctuation(cp)) {
        final int clusterEnd = consumeCombiningMarks(text, i + step, len);
        if (segStart == -1) {
          segStart = i;
        }
        segEnd = clusterEnd;
        if (this.state == State.SEARCHING) {
          this.state = State.LEADING_PUNCT;
        }
        i = clusterEnd;
        continue;
      }

      if (isFirstLetterBase(cp)) {
        if ((this.state == State.SEARCHING) || (this.state == State.LEADING_PUNCT)) {
          final int clusterEnd = consumeCombiningMarks(text, i + step, len);
          if (segStart == -1) {
            segStart = i;
          }
          segEnd = clusterEnd;
          this.matchedLetter = true;
          this.state = State.TRAILING_PUNCT;
          i = clusterEnd;
          continue;
        }
        this.state = State.DONE;
        break;
      }

      this.state = (this.state == State.TRAILING_PUNCT) ? State.DONE : State.ABORTED;
      break;
    }

    if ((this.segments != null) && (segStart != -1) && (segEnd > segStart)) {
      this.segments.add(new Segment(textNode, enclosingElement, segStart, segEnd));
    }
  }

  private static int consumeCombiningMarks(final String text, int index, final int len) {
    while (index < len) {
      final int cp = text.codePointAt(index);
      final int type = Character.getType(cp);
      if ((type == Character.NON_SPACING_MARK)
          || (type == Character.COMBINING_SPACING_MARK)
          || (type == Character.ENCLOSING_MARK)) {
        index += Character.charCount(cp);
      } else {
        break;
      }
    }
    return index;
  }

  private static boolean isCssCollapsibleWhitespace(final int cp) {
    return (cp == ' ') || (cp == '\t') || (cp == '\n') || (cp == '\r') || (cp == '\f');
  }

  private static boolean isNonCollapsibleWhitespace(final int cp, final boolean collapseWs) {
    if (!collapseWs && isCssCollapsibleWhitespace(cp)) {
      return true;
    }
    final int type = Character.getType(cp);
    return (type == Character.SPACE_SEPARATOR)
        || (type == Character.LINE_SEPARATOR)
        || (type == Character.PARAGRAPH_SEPARATOR);
  }

  private static boolean isFirstLetterPunctuation(final int cp) {
    final int type = Character.getType(cp);
    return (type == Character.START_PUNCTUATION)
        || (type == Character.END_PUNCTUATION)
        || (type == Character.INITIAL_QUOTE_PUNCTUATION)
        || (type == Character.FINAL_QUOTE_PUNCTUATION)
        || (type == Character.OTHER_PUNCTUATION);
  }

  private static boolean isFirstLetterBase(final int cp) {
    final int type = Character.getType(cp);
    return (type == Character.UPPERCASE_LETTER)
        || (type == Character.LOWERCASE_LETTER)
        || (type == Character.TITLECASE_LETTER)
        || (type == Character.MODIFIER_LETTER)
        || (type == Character.OTHER_LETTER)
        || (type == Character.DECIMAL_DIGIT_NUMBER)
        || (type == Character.LETTER_NUMBER)
        || (type == Character.OTHER_NUMBER)
        || (type == Character.MATH_SYMBOL)
        || (type == Character.CURRENCY_SYMBOL)
        || (type == Character.MODIFIER_SYMBOL)
        || (type == Character.OTHER_SYMBOL);
  }
}
