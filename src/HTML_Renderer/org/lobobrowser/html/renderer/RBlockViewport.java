/*    GNU LESSER GENERAL PUBLIC LICENSE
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
package org.lobobrowser.html.renderer;

import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.logging.Level;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.BrowserFrame;
import org.lobobrowser.html.HtmlObject;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.DocumentFragmentImpl;
import org.lobobrowser.html.domimpl.FirstLetterElement;
import org.lobobrowser.html.domimpl.HTMLBaseInputElement;
import org.lobobrowser.html.domimpl.HTMLCanvasElementImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLIFrameElementImpl;
import org.lobobrowser.html.domimpl.HTMLImageElementImpl;
import org.lobobrowser.html.domimpl.HTMLSvgElementImpl;
import org.lobobrowser.html.domimpl.HTMLTableElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.style.BorderInfo;
import org.lobobrowser.html.style.HtmlInsets;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.ArrayUtilities;
import org.lobobrowser.util.CollectionUtilities;
import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLDocument;
import org.w3c.dom.html.HTMLHtmlElement;

/**
 * A substantial portion of the HTML rendering logic of the package can be found
 * in this class. This class is in charge of laying out the DOM subtree of a
 * node, usually on behalf of an RBlock. It creates a renderer subtree
 * consisting of RLine's or RBlock's. RLine's in turn contain RWord's and so on.
 * This class also happens to be used as an RBlock scrollable viewport.
 *
 * @author J. H. S.
 */
public class RBlockViewport extends BaseRCollection {
  // GENERAL NOTES
  // An RBlockViewport basically consists of two collections:
  // seqRenderables and positionedRenderables. The seqRenderables
  // collection is a sequential list of RLine's and RBlock's
  // that is amenable to a binary search by Y position. The
  // positionedRenderables collection is a z-index ordered
  // collection meant for blocks with position=absolute and such.
  //
  // HOW FLOATS WORK
  // Float boxes are scheduled to be added on the next available line.
  // Line layout is bounded by the current floatBounds.
  // When a float is placed with placeFloat(), an absolutely positioned
  // box is added. Whether the float height expands the RBlockViewport
  // height is determined by isFloatLimit().
  //
  // FloatingBounds are inherited by sub-boxes, but the bounds are
  // shifted.
  //
  // The RBlockViewport also publishes a collection of "exporatable
  // floating bounds." These are float boxes that go beyond the bounds
  // of the RBlockViewport, so ancestor blocks can obtain them to adjust
  // their own bounds.

  public static final @NonNull Insets ZERO_INSETS = new Insets(0, 0, 0, 0);

  // private final ArrayList awtComponents = new ArrayList();
  private final int listNesting;
  private final UserAgentContext userAgentContext;
  private final HtmlRendererContext rendererContext;
  private final FrameContext frameContext;

  private final PositionedRenderables positioned = new PositionedRenderables(this);
  private ArrayList<@NonNull BoundableRenderable> seqRenderables = null;
  private ArrayList<ExportableFloat> exportableFloats = null;
  // private Collection exportedRenderables;
  private RLine currentLine;
  private int maxX;
  private int maxY;
  // private int availHeight;
  private int desiredWidth; // includes insets
  private int desiredHeight; // includes insets
  private int availContentHeight; // does not include insets
  private int availContentWidth; // does not include insets
  private int yLimit;
  private int currentCollapsibleMarginPos;
  private int currentCollapsibleMarginNeg;
  private int trailingCollapsedBottomMargin;
  private boolean clearedMarginChain;
  private int lastContentBottomY;
  private Insets paddingInsets;
  private boolean overrideNoWrap;
  private FloatingBounds floatBounds = null;
  private boolean sizeOnly;
  private BoundableRenderable lastSeqBlock;
  private @Nullable RPositionedInline activePositionedInline = null;
  private @Nullable ArrayList<RPositionedInline> positionedInlines = null;

  int scrollX = 0, scrollY = 0;

  private boolean atTopEdge = true;
  private boolean lastElementBeingProcessed = false;
  private @Nullable List<HTMLElementImpl> inheritedFirstLetterOrigins = null;
  private FirstLetterLocator.@Nullable Plan firstLetterPlan = null;
  private boolean floatedFirstLetterEmitted = false;

  void setInheritedFirstLetterOrigins(final @Nullable List<HTMLElementImpl> origins) {
    this.inheritedFirstLetterOrigins = origins;
  }

  private static final Map<String, MarkupLayout> elementLayout;
  private static final MarkupLayout commonLayout = new CommonLayout();

  static {
    final NopLayout nop = new NopLayout();
    final ObjectLayout ol = new ObjectLayout(false, true);
    elementLayout = Map.ofEntries(
        Map.entry("BR", new BrLayout()),
        Map.entry("NOSCRIPT", new NoScriptLayout()),
        Map.entry("SCRIPT", nop),
        Map.entry("HEAD", nop),
        Map.entry("TITLE", nop),
        Map.entry("META", nop),
        Map.entry("STYLE", nop),
        Map.entry("LINK", nop),
        Map.entry("IMG", new ImgLayout()),
        Map.entry("INPUT", new InputLayout2()),
        Map.entry("TEXTAREA", new TextAreaLayout2()),
        Map.entry("SELECT", new SelectLayout()),
        Map.entry("HR", new HrLayout()),
        Map.entry("OBJECT", new ObjectLayout(true, true)),
        Map.entry("APPLET", ol),
        Map.entry("EMBED", ol),
        Map.entry("IFRAME", new IFrameLayout()),
        Map.entry("CANVAS", new CanvasLayout()),
        Map.entry("SVG", new SvgLayout()));
  }

  /**
   * Constructs an HtmlBlockLayout.
   *
   * @param container
   *          This is usually going to be an RBlock.
   * @param listNesting
   *          The nesting level for lists. This is zero except inside a list.
   * @param pcontext
   *          The HTMLParserContext instance.
   * @param frameContext
   *          This is usually going to be HtmlBlock, an object where text
   *          selections are contained.
   * @param parent
   *          This is usually going to be the parent of <code>container</code>.
   */
  public RBlockViewport(final ModelNode modelNode, final RenderableContainer container, final int listNesting,
      final UserAgentContext pcontext,
      final HtmlRendererContext rcontext, final FrameContext frameContext, final RCollection parent) {
    super(container, modelNode);
    this.parent = parent;
    this.userAgentContext = pcontext;
    this.rendererContext = rcontext;
    this.frameContext = frameContext;
    this.listNesting = listNesting;
    // Layout here can always be "invalidated"
    this.layoutUpTreeCanBeInvalidated = true;
  }

  @Override
  public void invalidateLayoutLocal() {
    // Workaround for fact that RBlockViewport does not
    // get validated or invalidated.
    this.layoutUpTreeCanBeInvalidated = true;
  }

  public int getAvailContentWidth() {
    return this.availContentWidth;
  }

  boolean hasExportableFloats() {
    return (this.exportableFloats != null) && !this.exportableFloats.isEmpty();
  }

  HtmlRendererContext getRendererContext() {
    return this.rendererContext;
  }

  private int initCollapsibleMargin() {
    final Object parent = this.parent;
    if (!(parent instanceof RBlock)) {
      return 0;
    }
    final RBlock parentBlock = (RBlock) parent;
    return parentBlock.getCollapsibleMarginTop();
  }

  /**
   * Builds the layout/renderer tree from scratch. Note: Returned dimension
   * needs to be actual size needed for rendered content, not the available
   * container size. This is relied upon by table layout.
   *
   * @param yLimit
   *          If other than -1, <code>layout</code> will throw
   *          <code>SizeExceededException</code> in the event that the layout
   *          goes beyond this y-coordinate point.
   */
  public void layout(final int desiredWidth, final int desiredHeight, final Insets paddingInsets, final int yLimit,
      final FloatingBounds floatBounds, final boolean sizeOnly) {
    this.cachedVisualHeight = null;
    this.cachedVisualWidth = null;

    // final RenderableContainer container = this.container;
    this.paddingInsets = paddingInsets;
    this.yLimit = yLimit;
    this.desiredHeight = desiredHeight;
    this.desiredWidth = desiredWidth;
    this.floatBounds = floatBounds;
    this.isFloatLimit = null;
    this.pendingFloats = null;
    this.sizeOnly = sizeOnly;
    this.lastSeqBlock = null;
    this.currentCollapsibleMarginPos = 0;
    this.currentCollapsibleMarginNeg = 0;
    this.trailingCollapsedBottomMargin = 0;
    this.clearedMarginChain = false;
    this.lastContentBottomY = paddingInsets.top;

    // maxX and maxY should not be reset by layoutPass.
    this.maxX = paddingInsets.left;
    this.maxY = paddingInsets.top;

    int availw = desiredWidth - paddingInsets.left - paddingInsets.right;
    if (availw < 0) {
      availw = 0;
    }
    int availh = desiredHeight - paddingInsets.top - paddingInsets.bottom;
    if (availh < 0) {
      availh = 0;
    }
    this.availContentHeight = availh;
    this.availContentWidth = availw;

    // New floating algorithm.
    this.layoutPass((NodeImpl) this.modelNode);

    // Compute maxY according to last block.
    int maxY = this.maxY;
    int maxYWholeBlock = maxY;
    final BoundableRenderable lastSeqBlock = this.lastSeqBlock;
    final boolean lastIsCollapsedToParentBottom = (lastSeqBlock instanceof RBlock)
        && ((RBlock) lastSeqBlock).isSelfCollapsed()
        && ((RBlock) lastSeqBlock).isCollapseBottomMargin()
        && !this.clearedMarginChain;
    if (lastSeqBlock != null) {
      if (lastIsCollapsedToParentBottom) {
        if (this.lastContentBottomY > maxY) {
          this.maxY = maxY = this.lastContentBottomY;
          maxYWholeBlock = this.lastContentBottomY;
        }
      } else {
        final int effBlockHeight = this.getEffectiveBlockHeight(lastSeqBlock);
        if ((lastSeqBlock.getY() + effBlockHeight) > maxY) {
          this.maxY = maxY = lastSeqBlock.getY() + effBlockHeight;
          maxYWholeBlock = lastSeqBlock.getY() + lastSeqBlock.getHeight();
        }
      }
    }

    // See if line should increase maxY. Empty
    // lines shouldn't, except in cases where
    // there was a BR.
    final RLine lastLine = this.currentLine;
    final Rectangle lastBounds = lastLine.getBounds();
    if ((lastBounds.height > 0) || (lastBounds.width > 0)
        || (!lastIsCollapsedToParentBottom && (lastBounds.y > maxYWholeBlock))) {
      final int lastTopX = lastBounds.x + lastBounds.width;
      if (lastTopX > this.maxX) {
        this.maxX = lastTopX;
      }
      final int lastTopY = lastBounds.y + lastBounds.height;
      if (lastTopY > maxY) {
        this.maxY = maxY = lastTopY;
      }
    }

    // Check positioned renderables for maxX and maxY
    final SortedSet<PositionedRenderable> posRenderables = this.positioned.getSet();
    if (posRenderables != null) {
      final boolean isFloatLimit = this.isFloatLimit();
      final Iterator<PositionedRenderable> i = posRenderables.iterator();
      while (i.hasNext()) {
        final PositionedRenderable pr = i.next();
        final BoundableRenderable br = pr.renderable;
        if ((br.getX() + br.getWidth()) > this.maxX) {
          this.maxX = br.getX() + br.getWidth();
        }
        if (isFloatLimit || !pr.isFloat) {
          if ((br.getY() + br.getHeight()) > maxY) {
            this.maxY = maxY = br.getY() + br.getHeight();
          }
        }
      }
    }

    this.width = paddingInsets.right + this.maxX;
    this.height = paddingInsets.bottom + maxY;
  }

  private void layoutPass(final NodeImpl rootNode) {
    final RenderableContainer container = this.container;
    container.clearDelayedPairs();

    // Remove sequential renderables...
    this.seqRenderables = null;

    // Remove other renderables...
    this.positioned.reset();
    this.activePositionedInline = null;
    this.positionedInlines = null;

    // Remove exporatable floats...
    this.exportableFloats = null;

    this.cachedVisualHeight = null;
    this.cachedVisualWidth = null;

    // Pre-scan for CSS ::first-letter when active.
    this.firstLetterPlan = null;
    this.floatedFirstLetterEmitted = false;
    final List<HTMLElementImpl> inheritedOrigins = this.inheritedFirstLetterOrigins;
    final boolean hasInherited = (inheritedOrigins != null) && !inheritedOrigins.isEmpty();
    final boolean selfHasFirstLetter = FirstLetterLocator.isEligibleBlockContainer(rootNode)
        && ((HTMLElementImpl) rootNode).hasFirstLetterRules();
    if (hasInherited || selfHasFirstLetter) {
      final ArrayList<HTMLElementImpl> activeOrigins = new ArrayList<>(
          (hasInherited ? inheritedOrigins.size() : 0) + (selfHasFirstLetter ? 1 : 0));
      if (hasInherited) {
        activeOrigins.addAll(inheritedOrigins);
      }
      if (selfHasFirstLetter) {
        activeOrigins.add((HTMLElementImpl) rootNode);
      }
      this.firstLetterPlan = FirstLetterLocator.locate(rootNode, activeOrigins, this.userAgentContext);
    }

    // Call addLine after setting margins
    this.currentLine = this.addLine(rootNode, null, this.paddingInsets.top);

    this.atTopEdge = true;
    this.clearedMarginChain = false;
    this.lastContentBottomY = this.paddingInsets.top;
    this.lastElementBeingProcessed = false;

    // Start laying out...
    // The parent is expected to have set the RenderState already.
    this.layoutChildren(rootNode, true);

    // This adds last-line floats.
    this.lineDone(this.currentLine);
  }

  /**
   * Applies any horizonal aLignment. It may adjust height if necessary.
   *
   * @param canvasWidth
   *          The new width of the viewport. It could be different to the
   *          previously calculated width.
   * @param paddingInsets
   */
  public void alignX(final int alignXPercent, final int canvasWidth, final Insets paddingInsets) {
    final int prevMaxY = this.maxY;
    // Horizontal alignment
    if (alignXPercent > 0) {
      final ArrayList<@NonNull BoundableRenderable> renderables = this.seqRenderables;
      if (renderables != null) {
        final Insets insets = this.paddingInsets;
        // final FloatingBounds floatBounds = this.floatBounds;
        final int numRenderables = renderables.size();
        final int yoffset = 0; // This may get adjusted due to blocks and floats.
        for (int i = 0; i < numRenderables; i++) {
          final Object r = renderables.get(i);
          if (r instanceof BoundableRenderable) {
            final BoundableRenderable seqRenderable = (BoundableRenderable) r;
            final int y = seqRenderable.getY();
            int newY;
            if (yoffset > 0) {
              newY = y + yoffset;
              seqRenderable.setY(newY);
              if ((newY + seqRenderable.getHeight()) > this.maxY) {
                this.maxY = newY + seqRenderable.getHeight();
              }
            } else {
              newY = y;
            }
            final boolean isVisibleBlock = (seqRenderable instanceof RBlock) && ((RBlock) seqRenderable).isOverflowVisibleX();
            final int leftOffset = isVisibleBlock ? insets.left : this.fetchLeftOffset(y);
            final int rightOffset = isVisibleBlock ? insets.right : this.fetchRightOffset(y);
            final int actualAvailWidth = canvasWidth - leftOffset - rightOffset;
            final int difference = actualAvailWidth - seqRenderable.getWidth();
            if (difference > 0) {
              // The difference check means that only
              // blocks with a declared width would get adjusted?
              /*
              if (floatBounds != null && isVisibleBlock) {
                RBlock block = (RBlock) seqRenderable;
                // Block needs to layed out again. Contents need
                // to shift because of float.
                final int expectedWidth = availContentWidth;
                final int blockShiftRight = insets.right;
                final int newX = leftOffset;
                FloatingBoundsSource floatBoundsSource = new ParentFloatingBoundsSource(blockShiftRight, expectedWidth, newX, newY, floatBounds);
                block.layout(actualAvailWidth, this.availContentHeight, true, false, floatBoundsSource, true);
              }*/
              final int shift = (difference * alignXPercent) / 100;
              if (!isVisibleBlock) {
                final int newX = leftOffset + shift;
                seqRenderable.setX(newX);
              }
            }
          }
        }
      }
    }
    if (prevMaxY != this.maxY) {
      this.height += (this.maxY - prevMaxY);
    }
  }

  /**
   * Applies vertical alignment.
   *
   * @param canvasHeight
   * @param paddingInsets
   */
  public void alignY(final int alignYPercent, final int canvasHeight, final Insets paddingInsets) {
    final int prevMaxY = this.maxY;
    if (alignYPercent > 0) {
      final int availContentHeight = canvasHeight - paddingInsets.top - paddingInsets.bottom;
      final int usedHeight = this.maxY - paddingInsets.top;
      final int difference = availContentHeight - usedHeight;
      if (difference > 0) {
        final int shift = (difference * alignYPercent) / 100;
        final ArrayList<BoundableRenderable> rlist = this.seqRenderables;
        if (rlist != null) {
          // Try sequential renderables first.
          final Iterator<BoundableRenderable> renderables = rlist.iterator();
          while (renderables.hasNext()) {
            final Object r = renderables.next();
            if (r instanceof BoundableRenderable) {
              final BoundableRenderable line = (BoundableRenderable) r;
              final int newY = line.getY() + shift;
              line.setY(newY);
              if ((newY + line.getHeight()) > this.maxY) {
                this.maxY = newY + line.getHeight();
              }
            }
          }
        }

        // Now other renderables, but only those that can be
        // vertically aligned
        final Set<PositionedRenderable> others = this.positioned.getSet();
        if (others != null) {
          final Iterator<PositionedRenderable> i2 = others.iterator();
          while (i2.hasNext()) {
            final PositionedRenderable pr = i2.next();
            if (pr.verticalAlignable) {
              final BoundableRenderable br = pr.renderable;
              final int newY = br.getY() + shift;
              br.setY(newY);
              if ((newY + br.getHeight()) > this.maxY) {
                this.maxY = newY + br.getHeight();
              }
            }
          }
        }
      }
    }
    if (prevMaxY != this.maxY) {
      this.height += (this.maxY - prevMaxY);
    }
  }

  // /**
  // *
  // * @param block A block needing readjustment due to horizontal alignment.
  // * @return
  // */
  // private int readjustBlock(RBlock block, final int newX, final int newY,
  // final FloatingBounds floatBounds) {
  // final int rightInsets = this.paddingInsets.right;
  // final int expectedWidth = this.desiredWidth - rightInsets - newX;
  // final int blockShiftRight = rightInsets;
  // final int prevHeight = block.height;
  // FloatingBoundsSource floatBoundsSource = new FloatingBoundsSource() {
  // public FloatingBounds getChildBlockFloatingBounds(int apparentBlockWidth) {
  // int actualRightShift = blockShiftRight + (expectedWidth -
  // apparentBlockWidth);
  // return new ShiftedFloatingBounds(floatBounds, -newX, -actualRightShift,
  // -newY);
  // }
  // };
  // block.adjust(expectedWidth, this.availContentHeight, true, false,
  // floatBoundsSource, true);
  // return block.height - prevHeight;
  // }
  //
  private RLine addLine(final ModelNode startNode, final RLine prevLine, final int newLineY) {
    // lineDone must be called before we try to
    // get float bounds.
    this.lineDone(prevLine);
    this.checkY(newLineY);
    final int leftOffset = this.fetchLeftOffset(newLineY);
    int newX = leftOffset;
    int newMaxWidth = this.desiredWidth - this.fetchRightOffset(newLineY) - leftOffset;
    RLine rline;
    boolean initialAllowOverflow;
    if (prevLine == null) {
      // Note: Assumes that prevLine == null means it's the first line.
      final RenderState rs = this.modelNode.getRenderState();
      initialAllowOverflow = rs == null ? false : rs.getWhiteSpace() == RenderState.WS_NOWRAP;
      // Text indentation only applies to the first line in the block.
      final int textIndent = rs == null ? 0 : rs.getTextIndent(this.availContentWidth);
      if (textIndent != 0) {
        newX += textIndent;
        // Line width also changes!
        newMaxWidth += (leftOffset - newX);
      }
    } else {
      final int prevLineHeight = prevLine.getHeight();
      if ((prevLineHeight > 0) || !prevLine.isEmpty()) {
        this.currentCollapsibleMarginPos = 0;
        this.currentCollapsibleMarginNeg = 0;
        this.trailingCollapsedBottomMargin = 0;
        this.atTopEdge = false;
        this.clearedMarginChain = false;
        final int lineBottom = prevLine.y + prevLineHeight;
        if (lineBottom > this.lastContentBottomY) {
          this.lastContentBottomY = lineBottom;
        }
      }
      initialAllowOverflow = prevLine.isAllowOverflow();
      if ((prevLine.x + prevLine.width) > this.maxX) {
        this.maxX = prevLine.x + prevLine.width;
      }
    }
    rline = new RLine(startNode, this.container, newX, newLineY, newMaxWidth, 0, initialAllowOverflow);
    rline.setParent(this);
    ArrayList<@NonNull BoundableRenderable> sr = this.seqRenderables;
    if (sr == null) {
      sr = new ArrayList<>(1);
      this.seqRenderables = sr;
    }
    sr.add(rline);
    this.currentLine = rline;
    return rline;
  }

  private RenderableContainer effectiveContainer() {
    return this.activePositionedInline != null ? this.activePositionedInline : this.container;
  }

  private void layoutMarkup(final NodeImpl node) {
    // This is the "inline" layout of an element.
    // The difference with layoutChildren is that this
    // method checks for padding and margin insets.
    final RenderState rs = node.getRenderState();
    final HtmlInsets mi = rs.getMarginInsets();
    final Insets marginInsets = mi == null ? null : mi.getSimpleBoxAWTInsets(this.availContentWidth);
    final HtmlInsets pi = rs.getPaddingInsets();
    final Insets paddingInsets = pi == null ? null : pi.getSimpleBoxAWTInsets(this.availContentWidth);

    final int position = rs == null ? RenderState.POSITION_STATIC : rs.getPosition();
    final boolean isPositionedInline = (node instanceof HTMLElementImpl)
        && ((position == RenderState.POSITION_RELATIVE) || (position == RenderState.POSITION_STICKY));

    int leftMargin = 0;
    int rightMargin = 0;
    int leftPadding = 0;
    int rightPadding = 0;
    if (marginInsets != null) {
      leftMargin = marginInsets.left;
      rightMargin = marginInsets.right;
    }
    if (paddingInsets != null) {
      leftPadding = paddingInsets.left;
      rightPadding = paddingInsets.right;
    }

    final boolean allowLast = this.lastElementBeingProcessed && (rightMargin <= 0) && (rightPadding <= 0);
    final RLine startLine = this.currentLine;
    if (!isPositionedInline) {
      final int leftSpacing = leftMargin + leftPadding;
      if (leftSpacing > 0) {
        final RLine line = this.currentLine;
        line.addSpacing(new RSpacing(node, this.container, leftSpacing, line.height));
      }
      this.layoutChildren(node, allowLast);
      if ((this.currentLine != null) && (rs != null)
          && ((this.currentLine == startLine) || !this.currentLine.isEmpty())) {
        this.currentLine.recordInlineBoxMetrics(node, rs);
      }
      final int rightSpacing = rightMargin + rightPadding;
      if (rightSpacing > 0) {
        final RLine line = this.currentLine;
        line.addSpacing(new RSpacing(node, this.container, rightSpacing, line.height));
      }
      return;
    }

    final ModelNode parentModel = node.getParentModelNode();
    if (leftMargin > 0) {
      final RLine line = this.currentLine;
      line.addSpacing(new RSpacing(parentModel, this.container, leftMargin, line.height));
    }

    final HTMLElementImpl htmlEl = (HTMLElementImpl) node;
    final UINode existingUi = htmlEl.getUINode();
    final RPositionedInline inlineBox;
    if (existingUi instanceof RPositionedInline) {
      inlineBox = (RPositionedInline) existingUi;
    } else {
      inlineBox = new RPositionedInline(this.container, htmlEl);
      htmlEl.setUINode(inlineBox);
    }
    final RenderableContainer parentCont = this.effectiveContainer();
    inlineBox.resetForLayout(this, parentCont, this.activePositionedInline, paddingInsets,
        this.currentLine, this.currentLine.getXOffset());
    inlineBox.setParent(this);
    inlineBox.setOriginalParent(this);
    if (this.positionedInlines == null) {
      this.positionedInlines = new ArrayList<>(4);
    }
    this.positionedInlines.add(inlineBox);

    if (leftPadding > 0) {
      final RLine line = this.currentLine;
      line.addSpacing(new RSpacing(node, this.container, leftPadding, line.height));
    }

    final RPositionedInline prevInline = this.activePositionedInline;
    this.activePositionedInline = inlineBox;
    try {
      this.layoutChildren(node, allowLast);
    } finally {
      this.activePositionedInline = prevInline;
    }

    if ((this.currentLine != null) && (rs != null)
        && ((this.currentLine == startLine) || !this.currentLine.isEmpty())) {
      this.currentLine.recordInlineBoxMetrics(node, rs);
    }
    if (rightPadding > 0) {
      final RLine line = this.currentLine;
      line.addSpacing(new RSpacing(node, this.container, rightPadding, line.height));
    }
    if (rightMargin > 0) {
      final RLine line = this.currentLine;
      line.addSpacing(new RSpacing(parentModel, this.container, rightMargin, line.height));
    }
  }

  static boolean isFloatableAlignTag(final String upperTag) {
    return "TABLE".equals(upperTag) || "IMG".equals(upperTag) || "INPUT".equals(upperTag)
        || "SELECT".equals(upperTag) || "TEXTAREA".equals(upperTag) || "IFRAME".equals(upperTag)
        || "OBJECT".equals(upperTag) || "APPLET".equals(upperTag) || "EMBED".equals(upperTag);
  }

  private boolean isOutOfFlowOrNonRendered(final HTMLElementImpl el) {
    final String upperTag = el.getNodeName().toUpperCase();
    if (isNonRenderedTag(upperTag, this.userAgentContext)) {
      return true;
    }
    final RenderState rs = el.getRenderState();
    if (rs != null) {
      final int display = rs.getDisplay();
      if ((display == RenderState.DISPLAY_NONE)
          || (display == RenderState.DISPLAY_TABLE_COLUMN)
          || (display == RenderState.DISPLAY_TABLE_COLUMN_GROUP)) {
        return true;
      }
      final int pos = rs.getPosition();
      if ((pos == RenderState.POSITION_ABSOLUTE) || (pos == RenderState.POSITION_FIXED)) {
        return true;
      }
      if (rs.getFloat() != RenderState.FLOAT_NONE) {
        return true;
      }
    }
    if (isFloatableAlignTag(upperTag)) {
      final String align = el.getAttribute("align");
      if ("left".equalsIgnoreCase(align) || "right".equalsIgnoreCase(align)) {
        return true;
      }
    }
    return false;
  }

  private boolean hasInFlowText(final NodeImpl textNode) {
    final String text = textNode.getNodeValue();
    if ((text == null) || text.isEmpty()) {
      return false;
    }
    final RenderState rs = textNode.getRenderState();
    if ((rs != null) && (rs.getWhiteSpace() == RenderState.WS_PRE)) {
      return true;
    }
    final int len = text.length();
    for (int i = 0; i < len; i++) {
      if (!Character.isWhitespace(text.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  private boolean hasInFlowChildren(final NodeImpl parent) {
    final NodeImpl[] children = parent.getChildrenArray();
    if (children == null) {
      return false;
    }
    return !this.isLastInFlowChild(-1, children);
  }

  private boolean isLastInFlowChild(final int indx, final NodeImpl[] childrenArray) {
    for (int i = indx + 1; i < childrenArray.length; i++) {
      final NodeImpl sibling = childrenArray[i];
      final short nodeType = sibling.getNodeType();
      if (nodeType == Node.ELEMENT_NODE) {
        if (!this.isOutOfFlowOrNonRendered((HTMLElementImpl) sibling)) {
          return false;
        }
      } else if (nodeType == Node.TEXT_NODE) {
        if (this.hasInFlowText(sibling)) {
          return false;
        }
      } else if (nodeType == Node.DOCUMENT_FRAGMENT_NODE) {
        if (this.hasInFlowChildren(sibling)) {
          return false;
        }
      }
    }
    return true;
  }

  private void layoutChildren(final NodeImpl node, final boolean allowLastCollapse) {
    final NodeImpl[] childrenArray = getAllNodeChildren(node);
    if (childrenArray != null) {
      final int length = childrenArray.length;
      for (int i = 0; i < length; i++) {
        final NodeImpl child = childrenArray[i];
        final short nodeType = child.getNodeType();
        if ((nodeType == Node.TEXT_NODE) || (nodeType == Node.CDATA_SECTION_NODE)) {
          this.layoutText(child);
        } else if (nodeType == Node.ELEMENT_NODE) {
          final HTMLElementImpl htmlChild = (HTMLElementImpl) child;
          final boolean outOfFlowOrNonRendered = this.isOutOfFlowOrNonRendered(htmlChild);
          // Note that scanning for node bounds (anchor location)
          // depends on there being a style changer for inline elements.
          this.currentLine.addStyleChanger(new RStyleChanger(child));
          final String nodeName = child.getNodeName().toUpperCase();
          MarkupLayout ml = elementLayout.get(nodeName);
          if (ml == null) {
            ml = commonLayout;
          }
          this.lastElementBeingProcessed = !outOfFlowOrNonRendered && allowLastCollapse && this.isLastInFlowChild(i, childrenArray);
          ml.layoutMarkup(this, htmlChild);
          this.currentLine.addStyleChanger(new RStyleChanger(node));
        } else if ((nodeType == Node.COMMENT_NODE) || (nodeType == Node.PROCESSING_INSTRUCTION_NODE)) {
          // ignore
        } else if (nodeType == Node.DOCUMENT_FRAGMENT_NODE) {
          final boolean fragAllowLast = allowLastCollapse && this.isLastInFlowChild(i, childrenArray);
          final DocumentFragmentImpl fragment = (DocumentFragmentImpl) child;
          for (final NodeImpl fragChild : fragment.getChildrenArray()) {
            layoutChildren(fragChild, fragAllowLast);
          }
        } else {

          /* TODO: This case is encountered in some web-platform-tests,
           * for example: /dom/ranges/Range-deleteContents.html
           */
          // throw new IllegalStateException("Unknown node: " + child);
          System.err.println("Unknown node: " + child);

        }
      }
    }
  }

  static NodeImpl[] getAllNodeChildren(final NodeImpl node) {
    final NodeImpl[] childrenArray = node.getChildrenArray();
    NodeImpl beforeNode = null;
    NodeImpl afterNode = null;
    if (node instanceof HTMLElementImpl) {
      HTMLElementImpl htmlElementImpl = (HTMLElementImpl) node;
      beforeNode = htmlElementImpl.getBeforeNode();
      afterNode = htmlElementImpl.getAfterNode();
    }
    if (beforeNode == null && afterNode == null) {
      return childrenArray;
    } else {
      final int totalNodes = (childrenArray == null ? 0 : childrenArray.length) +
          (beforeNode == null ? 0 : 1) +
          (afterNode == null ? 0 : 1);
      if (totalNodes == 0) {
        return null;
      } else {
        NodeImpl[] result = new NodeImpl[totalNodes];
        int count = 0;
        if (beforeNode != null) {
          result[count++] = beforeNode;
        }
        if (childrenArray != null) {
          System.arraycopy(childrenArray, 0, result, count, childrenArray.length);
          count += childrenArray.length;
        }
        if (afterNode != null) {
          result[count++] = afterNode;
        }
        return result;
      }
    }
  }

  private static int getFloatClearY(final FloatingBounds fb, final int clear, final int y) {
    if ((fb == null) || (clear == LineBreak.NONE)) {
      return y;
    }
    switch (clear) {
    case LineBreak.LEFT:
      return fb.getLeftClearY(y);
    case LineBreak.RIGHT:
      return fb.getRightClearY(y);
    default:
      return fb.getClearY(y);
    }
  }

  private static void setElementCollapse(final RElement element, final boolean top, final boolean bottom) {
    if (element instanceof RBlock) {
      final RBlock rb = (RBlock) element;
      rb.setCollapseTop(top);
      rb.setCollapseBottom(bottom);
    } else if (element instanceof RTable) {
      final RTable rt = (RTable) element;
      rt.setCollapseTop(top);
      rt.setCollapseBottom(bottom);
    } else if (element instanceof RFlex) {
      final RFlex rf = (RFlex) element;
      rf.setCollapseTop(top);
      rf.setCollapseBottom(bottom);
    }
  }

  private static boolean isElementCollapseBottom(final RElement element) {
    if (element instanceof RBlock) {
      return ((RBlock) element).isCollapseBottomMargin();
    } else if (element instanceof RTable) {
      return ((RTable) element).isCollapseBottomMargin();
    } else if (element instanceof RFlex) {
      return ((RFlex) element).isCollapseBottomMargin();
    }
    return false;
  }

  private static int getElementOrigMarginTop(final RElement element) {
    if (element instanceof RBlock) {
      return ((RBlock) element).getOwnCollapsedMarginTopPos() + ((RBlock) element).getOwnCollapsedMarginTopNeg();
    } else if (element instanceof RTable) {
      return ((RTable) element).getOrigMarginTop();
    } else if (element instanceof RFlex) {
      return ((RFlex) element).getOrigMarginTop();
    }
    return element.getMarginTop();
  }

  private static int getElementOrigMarginBottom(final RElement element) {
    if (element instanceof RTable) {
      return ((RTable) element).getOrigMarginBottom();
    } else if (element instanceof RFlex) {
      return ((RFlex) element).getOrigMarginBottom();
    }
    return element.getMarginBottom();
  }

  private int computeHypotheticalBorderTop(final RLine line, final boolean canCollapseTopWithParent,
      final int ownTopPos, final int ownTopNeg) {
    final int baseY = line == null ? this.paddingInsets.top : line.y + line.height;
    final int ownTopNet = ownTopPos + ownTopNeg;
    if (canCollapseTopWithParent && (this.parent instanceof RBlock)) {
      final RBlock pBlock = (RBlock) this.parent;
      final int curParentTop = pBlock.getCollapsedMarginTopPos() + pBlock.getCollapsedMarginTopNeg();
      final int mergedParentTop = Math.max(pBlock.getCollapsedMarginTopPos(), ownTopPos)
          + Math.min(pBlock.getCollapsedMarginTopNeg(), ownTopNeg);
      return baseY + (mergedParentTop - curParentTop);
    }
    final boolean prevLineEmpty = (line == null) || ((line.height == 0) && line.isEmpty());
    if (prevLineEmpty) {
      final int prevPos = this.currentCollapsibleMarginPos;
      final int prevNeg = this.currentCollapsibleMarginNeg;
      final int prevNet = prevPos + prevNeg;
      final int mergedNet = Math.max(prevPos, ownTopPos) + Math.min(prevNeg, ownTopNeg);
      final int overlap = (prevNet + ownTopNet) - mergedNet;
      return (baseY - overlap) + ownTopNet;
    }
    return baseY + ownTopNet;
  }

  private void removeChildGuiComponents(final RElement renderable) {
    if ((renderable instanceof BaseElementRenderable) && (this.container instanceof BaseElementRenderable)) {
      ((BaseElementRenderable) this.container).removeGUIComponents(
          ((BaseElementRenderable) renderable).getGUIComponents());
    }
  }

  private void layoutNonBfcRBlock(final RBlock renderable, final int newY) {
    final Insets paddingInsets = this.paddingInsets;
    final FloatingBounds floatBounds = this.floatBounds;
    final FloatingBoundsSource floatBoundsSource = floatBounds == null ? null : new ParentFloatingBoundsSource(
        paddingInsets.right,
        this.availContentWidth,
        paddingInsets.left, newY, floatBounds);
    renderable.layout(this.availContentWidth, this.availContentHeight, true, false, floatBoundsSource, this.sizeOnly);
  }

  private final void positionRBlock(final HTMLElementImpl markupElement, final RBlock renderable) {
    if (!this.addElsewhereIfPositioned(renderable, markupElement, false, true, false)) {
      final RLine line = this.currentLine;
      // Inform line done before layout so floats are considered.
      this.lineDone(line);

      final RenderState rs = markupElement.getRenderState();
      final int clear = rs == null ? LineBreak.NONE : rs.getClear();
      final boolean isBfc = establishesBFC(markupElement);
      final boolean canCollapseTopWithParent = isFirstCollapsibleBlock(renderable);
      final boolean canCollapseBottomWithParent = isLastCollapsibleBlock(renderable);
      final Insets paddingInsets = this.paddingInsets;
      final int baseY = line == null ? paddingInsets.top : line.y + line.height;

      bubbleUpIfRelative(markupElement, renderable);

      if ((clear != LineBreak.NONE) && (this.floatBounds != null)) {
        // CSS 2.1 §9.5.2: probe with uncollapsed margins to find hypothetical top border edge.
        renderable.setCollapseTop(false);
        renderable.setCollapseBottom(false);
        if (isBfc) {
          this.layoutBlockAtWidth(renderable, this.availContentWidth, true, false);
        } else {
          this.layoutNonBfcRBlock(renderable, baseY);
        }
        final int ownTopPos = renderable.getOwnCollapsedMarginTopPos();
        final int ownTopNeg = renderable.getOwnCollapsedMarginTopNeg();
        final int ownTopNet = ownTopPos + ownTopNeg;
        final int hypBorderTop = this.computeHypotheticalBorderTop(line, canCollapseTopWithParent, ownTopPos, ownTopNeg);
        final int floatBottomY = getFloatClearY(this.floatBounds, clear, hypBorderTop);
        if (floatBottomY > hypBorderTop) {
          // Clearance applies: do not collapse top margin with parent or preceding sibling.
          final int clearedBlockY = floatBottomY - ownTopNet;
          final boolean allowBottomCollapse = canCollapseBottomWithParent && !renderable.isSelfCollapsed();
          if (allowBottomCollapse) {
            renderable.setCollapseBottom(true);
          }
          if (isBfc) {
            if (allowBottomCollapse) {
              this.removeChildGuiComponents(renderable);
              renderable.clearDelayedPairs();
              this.layoutAndAddBlockObeyingFloats(renderable, true, true, false, true, clearedBlockY, false);
            } else {
              this.layoutAndAddBlockObeyingFloats(renderable, true, true, false, true, clearedBlockY, true);
            }
            if (allowBottomCollapse && (this.parent instanceof RBlock)) {
              final RBlock pBlock = (RBlock) this.parent;
              pBlock.absorbMarginBottomChild(renderable.getCollapsedMarginBottomPos(), renderable.getCollapsedMarginBottomNeg());
            }
            return;
          }
          if ((clearedBlockY != baseY) || allowBottomCollapse) {
            this.removeChildGuiComponents(renderable);
            renderable.clearDelayedPairs();
            this.layoutNonBfcRBlock(renderable, clearedBlockY);
          }
          if (allowBottomCollapse && !renderable.isSelfCollapsed() && (this.parent instanceof RBlock)) {
            final RBlock pBlock = (RBlock) this.parent;
            pBlock.absorbMarginBottomChild(renderable.getCollapsedMarginBottomPos(), renderable.getCollapsedMarginBottomNeg());
          }
          this.addAsSeqBlockAt(renderable, paddingInsets.left, clearedBlockY, true, true, false, false, false);
          final FloatingInfo floatingInfo = renderable.getExportableFloatingInfo();
          if (floatingInfo != null) {
            this.importFloatingInfo(floatingInfo, renderable);
          }
          this.addLineAfterBlock(renderable, false);
          return;
        }
        // No clearance applies: fall through to normal collapsing behavior.
        final boolean needRelayoutForCollapse = canCollapseTopWithParent
            || (canCollapseBottomWithParent && (!this.clearedMarginChain || !renderable.isSelfCollapsed()));
        if (!needRelayoutForCollapse) {
          if (isBfc) {
            this.layoutAndAddBlockObeyingFloats(renderable, true, true, false, false, Integer.MIN_VALUE, true);
            return;
          }
          this.addAsSeqBlock(renderable, false, false, false, false, false);
          final FloatingInfo floatingInfo = renderable.getExportableFloatingInfo();
          if (floatingInfo != null) {
            this.importFloatingInfo(floatingInfo, renderable);
          }
          this.addLineAfterBlock(renderable, false);
          return;
        }
        this.removeChildGuiComponents(renderable);
        renderable.clearDelayedPairs();
      }

      if (canCollapseTopWithParent) {
        this.currentCollapsibleMarginPos = 0;
        this.currentCollapsibleMarginNeg = 0;
        this.trailingCollapsedBottomMargin = 0;
      }

      final boolean initialCollapseBottom = canCollapseBottomWithParent && (isBfc || !this.clearedMarginChain);
      renderable.setCollapseTop(canCollapseTopWithParent);
      renderable.setCollapseBottom(initialCollapseBottom);

      if (isBfc) {
        this.layoutAndAddBlockObeyingFloats(renderable, true, true, false);
        if (canCollapseTopWithParent && (this.parent instanceof RBlock)) {
          final RBlock pBlock = (RBlock) this.parent;
          pBlock.absorbMarginTopChild(renderable.getCollapsedMarginTopPos(), renderable.getCollapsedMarginTopNeg());
        }
        if (renderable.isCollapseBottomMargin() && !renderable.isSelfCollapsed() && (this.parent instanceof RBlock)) {
          final RBlock pBlock = (RBlock) this.parent;
          pBlock.absorbMarginBottomChild(renderable.getCollapsedMarginBottomPos(), renderable.getCollapsedMarginBottomNeg());
        }
        return;
      }

      this.layoutNonBfcRBlock(renderable, baseY);

      if (this.clearedMarginChain && canCollapseBottomWithParent && !renderable.isSelfCollapsed()) {
        this.removeChildGuiComponents(renderable);
        renderable.clearDelayedPairs();
        renderable.setCollapseBottom(true);
        this.layoutNonBfcRBlock(renderable, baseY);
      }

      if (canCollapseTopWithParent && (this.parent instanceof RBlock)) {
        final RBlock pBlock = (RBlock) this.parent;
        pBlock.absorbMarginTopChild(renderable.getCollapsedMarginTopPos(), renderable.getCollapsedMarginTopNeg());
      }
      if (renderable.isCollapseBottomMargin() && !renderable.isSelfCollapsed() && (this.parent instanceof RBlock)) {
        final RBlock pBlock = (RBlock) this.parent;
        pBlock.absorbMarginBottomChild(renderable.getCollapsedMarginBottomPos(), renderable.getCollapsedMarginBottomNeg());
      }

      // if pos:relative then send it to parent for drawing along with other positioned elements.
      this.addAsSeqBlock(renderable, false, false, false, false, false);
      // Calculate new floating bounds after block has been put in place.
      final FloatingInfo floatingInfo = renderable.getExportableFloatingInfo();
      if (floatingInfo != null) {
        this.importFloatingInfo(floatingInfo, renderable);
      }
      // Now add line, after float is set.
      this.addLineAfterBlock(renderable, false);
    }
  }

  private static boolean isRelativeOrSticky(final @Nullable ModelNode node) {
    final int position = node == null ? RenderState.POSITION_STATIC : getPosition(node);
    return (position == RenderState.POSITION_RELATIVE) || (position == RenderState.POSITION_STICKY);
  }

  /* This is used to bubble up relative elements (on the z-axis) */
  private boolean bubbleUpIfRelative(final HTMLElementImpl markupElement, final @NonNull RElement renderable) {
    return bubbleUpIfRelative(markupElement, renderable, false);
  }

  private boolean bubbleUpIfRelative(final HTMLElementImpl markupElement, final @NonNull RElement renderable,
      final boolean forFloat) {
    final int position = getPosition(markupElement);
    final boolean isRelative = (position == RenderState.POSITION_RELATIVE) || (position == RenderState.POSITION_STICKY);
    if (isRelative) {
      final RenderableContainer queueTarget = this.effectiveContainer();
      final RenderableContainer immediateCB = forFloat ? this.container : queueTarget;
      final RenderableContainer con = getStackingContextAncestor(this.activePositionedInline != null
          ? this.activePositionedInline
          : this.container);
      final DelayedPair dp = new DelayedPair(immediateCB, con, renderable, null, null, null, null, null, null, null, 0, 0, position);
      queueTarget.addDelayedPair(dp);
      if (renderable instanceof RUIControl) {
        this.container.addComponent(((RUIControl) renderable).widget.getComponent());
      }
      return true;
    }

    return false;
  }

  private final void positionRElement(final HTMLElementImpl markupElement, final @NonNull RElement renderable, final boolean usesAlignAttribute,
      final boolean obeysFloats,
      final boolean alignCenterAttribute) {
    if (!this.addElsewhereIfPositioned(renderable, markupElement, usesAlignAttribute, true, true)) {
      final RLine line = this.currentLine;
      // Inform line done before layout so floats are considered.
      this.lineDone(line);
      bubbleUpIfRelative(markupElement, renderable);
      boolean centerBlock = false;
      if (alignCenterAttribute) {
        final String align = markupElement.getAttribute("align");
        centerBlock = (align != null) && align.equalsIgnoreCase("center");
      }

      final boolean isCollapsibleElem = (renderable instanceof RTable) || (renderable instanceof RFlex);
      final RenderState rs = markupElement.getRenderState();
      final int clear = rs == null ? LineBreak.NONE : rs.getClear();
      final boolean canCollapseTopWithParent = isCollapsibleElem && isFirstCollapsibleBlock(renderable);
      final boolean canCollapseBottomWithParent = isCollapsibleElem && isLastCollapsibleBlock(renderable);

      if ((clear != LineBreak.NONE) && (this.floatBounds != null)) {
        setElementCollapse(renderable, false, false);
        if (obeysFloats) {
          this.layoutBlockAtWidth(renderable, this.availContentWidth, false, false);
        } else {
          renderable.layout(this.availContentWidth, this.availContentHeight, this.sizeOnly);
        }
        final int ownTopNet = getElementOrigMarginTop(renderable);
        final int ownTopPos = Math.max(0, ownTopNet);
        final int ownTopNeg = Math.min(0, ownTopNet);
        final int hypBorderTop = this.computeHypotheticalBorderTop(line, canCollapseTopWithParent, ownTopPos, ownTopNeg);
        final int floatBottomY = getFloatClearY(this.floatBounds, clear, hypBorderTop);
        if (floatBottomY > hypBorderTop) {
          final int clearedBlockY = floatBottomY - ownTopNet;
          setElementCollapse(renderable, false, canCollapseBottomWithParent);
          if (obeysFloats) {
            if (canCollapseBottomWithParent) {
              this.removeChildGuiComponents(renderable);
            }
            this.layoutAndAddBlockObeyingFloats(renderable, false, true, centerBlock, true, clearedBlockY, !canCollapseBottomWithParent);
          } else {
            if (canCollapseBottomWithParent) {
              this.removeChildGuiComponents(renderable);
              renderable.layout(this.availContentWidth, this.availContentHeight, this.sizeOnly);
            }
            int blockX = this.paddingInsets.left;
            if (centerBlock) {
              final int roomX = this.availContentWidth - renderable.getWidth();
              if (roomX > 0) {
                blockX += (roomX / 2);
              }
            }
            this.addAsSeqBlockAt(renderable, blockX, clearedBlockY, true, true, false, true, false);
          }
          if (canCollapseBottomWithParent && (this.parent instanceof RBlock)) {
            final int mb = getElementOrigMarginBottom(renderable);
            ((RBlock) this.parent).absorbMarginBottomChild(Math.max(0, mb), Math.min(0, mb));
          }
          return;
        }
        if (canCollapseTopWithParent || canCollapseBottomWithParent) {
          this.removeChildGuiComponents(renderable);
        }
      }

      if (canCollapseTopWithParent) {
        this.currentCollapsibleMarginPos = 0;
        this.currentCollapsibleMarginNeg = 0;
        this.trailingCollapsedBottomMargin = 0;
      }
      setElementCollapse(renderable, canCollapseTopWithParent, canCollapseBottomWithParent);

      if (obeysFloats) {
        this.layoutAndAddBlockObeyingFloats(renderable, false, true, centerBlock);
      } else {
        renderable.layout(this.availContentWidth, this.availContentHeight, this.sizeOnly);
        this.addAsSeqBlock(renderable, false, false, true, centerBlock, false);
      }
      if (canCollapseTopWithParent && (this.parent instanceof RBlock)) {
        final int mt = getElementOrigMarginTop(renderable);
        ((RBlock) this.parent).absorbMarginTopChild(Math.max(0, mt), Math.min(0, mt));
      }
      if (canCollapseBottomWithParent && (this.parent instanceof RBlock)) {
        final int mb = getElementOrigMarginBottom(renderable);
        ((RBlock) this.parent).absorbMarginBottomChild(Math.max(0, mb), Math.min(0, mb));
      }
    }
  }

  private final void layoutRBlock(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode uiNode = markupElement.getUINode();
    RBlock renderable = null;
    if ((uiNode instanceof RBlock) && (((RBlock) uiNode).getParentContainer() == effContainer)) {
      renderable = (RBlock) uiNode;
    }
    if (renderable == null) {
      renderable = new RBlock(markupElement, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext,
          effContainer);
      markupElement.setUINode(renderable);
    }
    renderable.setOriginalParent(this);
    if ((this.firstLetterPlan != null) && (this.firstLetterPlan.delegateToBlock == markupElement)) {
      renderable.setInheritedFirstLetterOrigins(this.firstLetterPlan.origins);
      try {
        this.positionRBlock(markupElement, renderable);
      } finally {
        renderable.setInheritedFirstLetterOrigins(null);
      }
    } else {
      this.positionRBlock(markupElement, renderable);
    }
  }

  private final void layoutRTable(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode uiNode = markupElement.getUINode();
    RElement renderable = ((uiNode instanceof RTable) && (((RTable) uiNode).getParentContainer() == effContainer))
        ? (RTable) uiNode : null;
    if (renderable == null) {
      renderable = new RTable(markupElement, this.userAgentContext, this.rendererContext, this.frameContext, effContainer);
      markupElement.setUINode(renderable);
    }
    renderable.setOriginalParent(this);
    this.positionRElement(markupElement, renderable, markupElement instanceof HTMLTableElementImpl, true, true);
  }

  private final void layoutRFlex(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode uiNode = markupElement.getUINode();
    RFlex renderable = null;
    if ((uiNode instanceof RFlex) && (((RFlex) uiNode).getParentContainer() == effContainer)) {
      renderable = (RFlex) uiNode;
    }
    if (renderable == null) {
      renderable = new RFlex(markupElement, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext,
          effContainer);
      markupElement.setUINode(renderable);
    }
    renderable.setOriginalParent(this);
    this.positionRElement(markupElement, renderable, false, true, false);
  }

  private final void layoutListItem(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode uiNode = markupElement.getUINode();
    RListItem renderable = ((uiNode instanceof RListItem) && (((RListItem) uiNode).getParentContainer() == effContainer))
        ? (RListItem) uiNode : null;
    if (renderable == null) {
      renderable = new RListItem(markupElement, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext,
          effContainer, null);
      markupElement.setUINode(renderable);
    }
    renderable.setOriginalParent(this);
    if ((this.firstLetterPlan != null) && (this.firstLetterPlan.delegateToBlock == markupElement)) {
      renderable.setInheritedFirstLetterOrigins(this.firstLetterPlan.origins);
      try {
        this.positionRBlock(markupElement, renderable);
      } finally {
        renderable.setInheritedFirstLetterOrigins(null);
      }
    } else {
      this.positionRBlock(markupElement, renderable);
    }
  }

  private final void layoutList(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode uiNode = markupElement.getUINode();
    RList renderable = ((uiNode instanceof RList) && (((RList) uiNode).getParentContainer() == effContainer))
        ? (RList) uiNode : null;
    if (renderable == null) {
      renderable = new RList(markupElement, this.listNesting, this.userAgentContext, this.rendererContext, this.frameContext,
          effContainer, null);
      markupElement.setUINode(renderable);
    }
    renderable.setOriginalParent(this);
    if ((this.firstLetterPlan != null) && (this.firstLetterPlan.delegateToBlock == markupElement)) {
      renderable.setInheritedFirstLetterOrigins(this.firstLetterPlan.origins);
      try {
        this.positionRBlock(markupElement, renderable);
      } finally {
        renderable.setInheritedFirstLetterOrigins(null);
      }
    } else {
      this.positionRBlock(markupElement, renderable);
    }
  }

  // private void addParagraphBreak(ModelNode startNode) {
  // // This needs to get replaced with paragraph collapsing
  // this.addLineBreak(startNode, LineBreak.NONE);
  // this.addLineBreak(startNode, LineBreak.NONE);
  // }

  private void addLineBreak(final ModelNode startNode, final int breakType) {
    RLine line = this.currentLine;
    if (line == null) {
      final Insets insets = this.paddingInsets;
      this.addLine(startNode, null, insets.top);
      line = this.currentLine;
    }
    if ((line.getHeight() == 0) && line.isEmpty()) {
      final RenderState rs = startNode.getRenderState();
      line.applyEmptyLineBreakHeight(rs);
    }
    this.atTopEdge = false;
    this.clearedMarginChain = false;
    line.setLineBreak(new LineBreak(breakType));
    int newLineY;
    final FloatingBounds fb = this.floatBounds;
    if ((breakType == LineBreak.NONE) || (fb == null)) {
      newLineY = line.y + line.height;
    } else {
      final int prevY = line.y + line.height;
      switch (breakType) {
      case LineBreak.LEFT:
        newLineY = fb.getLeftClearY(prevY);
        break;
      case LineBreak.RIGHT:
        newLineY = fb.getRightClearY(prevY);
        break;
      default:
        newLineY = fb.getClearY(prevY);
        break;
      }
    }
    this.currentLine = this.addLine(startNode, line, newLineY);
  }

  private boolean addElsewhereIfFloat(final RElement renderable, final HTMLElementImpl element,
      final boolean usesAlignAttribute,
      final JStyleProperties style, final boolean layout) {
    // "static" handled here
    String align = null;
    if (style != null) {
      align = style.getFloat();
      if ((align != null) && (align.length() == 0)) {
        align = null;
      }
    }
    if ((align == null) && usesAlignAttribute) {
      align = element.getAttribute("align");
    }
    if (align != null) {
      if ("left".equalsIgnoreCase(align)) {
        setElementCollapse(renderable, false, false);
        this.layoutFloat(renderable, layout, true);
        return true;
      } else if ("right".equalsIgnoreCase(align)) {
        setElementCollapse(renderable, false, false);
        this.layoutFloat(renderable, layout, false);
        return true;
      } else {
        // fall through
      }
    }
    return false;
  }

  // final RBlockViewport getParentViewport(ExportedRenderable er) {
  // if(er.alignment == 0) {
  // return this.getParentViewport();
  // }
  // else {
  // return this.getParentViewportForAlign();
  // }
  // }
  //
  // final boolean isImportable(ExportedRenderable er) {
  // if(er.alignment == 0) {
  // return this.positionsAbsolutes();
  // }
  // else {
  // return this.getParentViewportForAlign() == null;
  // }
  // }

  final RBlockViewport getParentViewport() {
    // Use originalParent, which for one, is not going to be null during layout.
    RCollection parent = this.getOriginalOrCurrentParent();
    while ((parent != null) && !(parent instanceof RBlockViewport)) {
      parent = parent.getOriginalOrCurrentParent();
    }
    return (RBlockViewport) parent;
  }

  // final RBlockViewport getParentViewportForAlign() {
  // // Use originalParent, which for one, is not going to be null during
  // layout.
  // Object parent = this.getOriginalOrCurrentParent();
  // if(parent instanceof RBlock) {
  // RBlock block = (RBlock) parent;
  // if(!block.couldBeScrollable()) {
  // parent = ((BaseElementRenderable) parent).getOriginalOrCurrentParent();
  // if(parent instanceof RBlockViewport) {
  // return (RBlockViewport) parent;
  // }
  // }
  // }
  // return null;
  // }
  //
  private static int getPosition(final ModelNode node) {
    final RenderState rs = node.getRenderState();
    return rs == null ? RenderState.POSITION_STATIC : rs.getPosition();
  }

  /**
   * Checks for position and float attributes.
   *
   * @param container
   * @param containerSize
   * @param insets
   * @param renderable
   * @param element
   * @param usesAlignAttribute
   * @return True if it was added elsewhere.
   */
  private boolean addElsewhereIfPositioned(final @NonNull RElement renderable, final HTMLElementImpl element, final boolean usesAlignAttribute,
      final boolean layoutIfPositioned, final boolean obeysFloats) {
    // At this point block already has bounds.
    final JStyleProperties style = element.getCurrentStyle();
    final int position = getPosition(element);
    final boolean absolute = position == RenderState.POSITION_ABSOLUTE;
    final boolean fixed = position == RenderState.POSITION_FIXED;
    if (absolute || fixed) {
      renderable.setDelegator(null);
      setElementCollapse(renderable, false, false);
      final RenderState rs = element.getRenderState();
      final int origDisplay = rs == null ? RenderState.DISPLAY_INLINE : rs.getDisplay();
      final boolean inlineStatic = (origDisplay == RenderState.DISPLAY_INLINE)
          || (origDisplay == RenderState.DISPLAY_INLINE_BLOCK)
          || (origDisplay == RenderState.DISPLAY_INLINE_TABLE)
          || (origDisplay == RenderState.DISPLAY_INLINE_FLEX);
      final int staticX = inlineStatic ? (currentLine.getX() + currentLine.getXOffset()) : currentLine.getX();
      final int staticY = (inlineStatic ? currentLine.getY() : (currentLine.getY() + currentLine.getHeight()))
          + this.trailingCollapsedBottomMargin;
      final String leftText = style.getLeft();
      final String rightText = style.getRight();
      final String bottomText = style.getBottom();
      final String topText = style.getTop();
      final String widthText = style.getWidth();
      final String heightText = style.getHeight();

      // Defer out-of-flow layout until the containing block's final size is known.
      this.scheduleAbsDelayedPair(renderable, leftText, rightText, topText, bottomText, widthText, heightText, rs, staticX, staticY, absolute);

      // Does not affect bounds of this viewport yet.
      return true;
    } else {
      if (this.addElsewhereIfFloat(renderable, element, usesAlignAttribute, style, layoutIfPositioned)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Checks property 'float' and in some cases attribute 'align'.
   */
  private void addRenderableToLineCheckStyle(final @NonNull RElement renderable, final HTMLElementImpl element, final boolean usesAlignAttribute) {
    if (this.addElsewhereIfPositioned(renderable, element, usesAlignAttribute, true, true)) {
      return;
    }
    bubbleUpIfRelative(element, renderable);
    renderable.layout(this.availContentWidth, this.availContentHeight, this.sizeOnly);
    this.addRenderableToLine(renderable);
  }

  private void addRenderableToLine(final Renderable renderable) {
    // this.skipLineBreakBefore = false;
    this.trailingCollapsedBottomMargin = 0;
    this.atTopEdge = false;
    this.clearedMarginChain = false;
    final RLine line = this.currentLine;
    final int liney = line.y;
    final boolean emptyLine = line.isEmpty();
    final FloatingBounds floatBounds = this.floatBounds;
    int cleary;
    if (floatBounds != null) {
      cleary = floatBounds.getFirstClearY(liney);
    } else {
      cleary = liney + line.height;
    }
    try {
      line.add(renderable);
      // Check if the line goes into the float.
      if ((floatBounds != null) && (cleary > liney)) {
        final int rightOffset = this.fetchRightOffset(liney);
        final int topLineX = this.desiredWidth - rightOffset;
        if ((line.getX() + line.getWidth()) > topLineX) {
          // Shift line down to clear area
          line.setY(cleary);
        }
      }
    } catch (final OverflowException oe) {
      final int nextY = emptyLine ? cleary : liney + line.height;
      this.addLine(renderable.getModelNode(), line, nextY);
      final Collection<Renderable> renderables = oe.getRenderables();
      final Iterator<Renderable> i = renderables.iterator();
      while (i.hasNext()) {
        final Renderable r = i.next();
        this.addRenderableToLine(r);
      }
    }
    if (renderable instanceof RUIControl) {
      this.container.addComponent(((RUIControl) renderable).widget.getComponent());
    }
  }

  private void addWordToLine(final RWord renderable) {
    // this.skipLineBreakBefore = false;
    this.trailingCollapsedBottomMargin = 0;
    this.atTopEdge = false;
    this.clearedMarginChain = false;
    final RLine line = this.currentLine;
    final int liney = line.y;
    final boolean emptyLine = line.isEmpty();
    final FloatingBounds floatBounds = this.floatBounds;
    int cleary;
    if (floatBounds != null) {
      cleary = floatBounds.getFirstClearY(liney);
    } else {
      cleary = liney + line.height;
    }
    try {
      line.addWord(renderable);
      // Check if the line goes into the float.
      if (!line.isAllowOverflow() && (floatBounds != null) && (cleary > liney)) {
        final int rightOffset = this.fetchRightOffset(liney);
        final int topLineX = this.desiredWidth - rightOffset;
        if ((line.getX() + line.getWidth()) > topLineX) {
          // Shift line down to clear area
          line.setY(cleary);
        }
      }
    } catch (final OverflowException oe) {
      final int nextY = emptyLine ? cleary : liney + line.height;
      this.addLine(renderable.getModelNode(), line, nextY);
      final Collection<Renderable> renderables = oe.getRenderables();
      final Iterator<Renderable> i = renderables.iterator();
      while (i.hasNext()) {
        final Renderable r = i.next();
        this.addRenderableToLine(r);
      }
    }
  }

  /*
  private void addAsSeqBlockCheckStyle(final @NonNull RElement block, final HTMLElementImpl element, final boolean usesAlignAttribute) {
    if (this.addElsewhereIfPositioned(block, element, usesAlignAttribute, false, true)) {
      return;
    }
    this.addAsSeqBlock(block);
  }*/

  private void addAsSeqBlock(final RElement block) {
    this.addAsSeqBlock(block, true, true, true, false, false);
  }

  private static int marginCollapseOverlap(final int marginA, final int marginB) {
    if ((marginA > 0) && (marginB > 0)) {
      return Math.min(marginA, marginB);
    }
    if ((marginA < 0) && (marginB < 0)) {
      return Math.max(marginA, marginB);
    }
    return 0;
  }

  private int getNewBlockY(final BoundableRenderable newBlock, final int expectedY) {
    // Assumes the previous block is not a line with height > 0.
    if (!(newBlock instanceof RElement)) {
      return expectedY;
    }
    final int prevPos = this.currentCollapsibleMarginPos;
    final int prevNeg = this.currentCollapsibleMarginNeg;
    final int nextPos;
    final int nextNeg;
    if (newBlock instanceof RBlock) {
      final RBlock rb = (RBlock) newBlock;
      if (rb.isCollapseTopMargin()) {
        nextPos = 0;
        nextNeg = 0;
      } else {
        nextPos = rb.getCollapsedMarginTopPos();
        nextNeg = rb.getCollapsedMarginTopNeg();
      }
    } else {
      final int topMargin = ((RElement) newBlock).getMarginTop();
      nextPos = Math.max(0, topMargin);
      nextNeg = Math.min(0, topMargin);
    }
    final int prevNet = prevPos + prevNeg;
    final int nextNet = nextPos + nextNeg;
    final int mergedNet = Math.max(prevPos, nextPos) + Math.min(prevNeg, nextNeg);
    final int overlap = (prevNet + nextNet) - mergedNet;
    return expectedY - overlap;
  }

  private int getEffectiveBlockHeight(final BoundableRenderable block) {
    // Assumes block is the last one in the sequence.
    if (!(block instanceof RElement)) {
      return block.getHeight();
    }
    final RCollection parent = this.getParent();
    if (!(parent instanceof RElement)) {
      return block.getHeight();
    }
    final int blockMarginBottom = ((RElement) block).getMarginBottom();
    final int parentMarginBottom = ((RElement) parent).getCollapsibleMarginBottom();
    return block.getHeight() - marginCollapseOverlap(blockMarginBottom, parentMarginBottom);
  }

  private void layoutBlockAtWidth(final RElement renderable, final int availWidth,
      final boolean isRBlock, final boolean isRetry) {
    if (isRetry && (renderable instanceof BaseElementRenderable) && (this.container instanceof BaseElementRenderable)) {
      ((BaseElementRenderable) this.container).removeGUIComponents(
          ((BaseElementRenderable) renderable).getGUIComponents());
    }
    final boolean overridePctBase = (availWidth != this.availContentWidth) && (renderable instanceof BaseElementRenderable);
    final BaseElementRenderable ber = overridePctBase ? (BaseElementRenderable) renderable : null;
    final Integer prevPctBase = ber != null ? ber.getContainingBlockPercentWidth() : null;
    if (ber != null) {
      ber.setContainingBlockPercentWidth(Integer.valueOf(this.availContentWidth));
    }
    try {
      if (isRBlock) {
        ((RBlock) renderable).layout(availWidth, this.availContentHeight, true, false, null, this.sizeOnly);
      } else {
        renderable.layout(availWidth, this.availContentHeight, this.sizeOnly);
      }
    } finally {
      if (ber != null) {
        ber.setContainingBlockPercentWidth(prevPctBase);
      }
    }
  }

  private void layoutAndAddBlockObeyingFloats(final RElement renderable, final boolean isRBlock,
      final boolean addLine, final boolean centerBlock) {
    this.layoutAndAddBlockObeyingFloats(renderable, isRBlock, addLine, centerBlock, false, Integer.MIN_VALUE, false);
  }

  private void layoutAndAddBlockObeyingFloats(final RElement renderable, final boolean isRBlock,
      final boolean addLine, final boolean centerBlock, final boolean clearanceApplied,
      final int forcedInitialBlockY, final boolean alreadyLaidOutAtFullWidth) {
    final Insets insets = this.paddingInsets;
    final int insetsl = insets.left;
    final int insetsr = insets.right;
    final RLine prevLine = this.currentLine;
    final int prevLineHeight = prevLine == null ? 0 : prevLine.height;
    final boolean prevLineEmpty = (prevLine == null) || ((prevLineHeight == 0) && prevLine.isEmpty());
    final int newLineY = prevLine == null ? insets.top : prevLine.y + prevLineHeight;
    final int fullAvailWidth = this.availContentWidth;
    final FloatingBounds floatBounds = this.floatBounds;

    if (floatBounds == null) {
      if (!alreadyLaidOutAtFullWidth) {
        this.layoutBlockAtWidth(renderable, fullAvailWidth, isRBlock, false);
      }
      final int blockY = forcedInitialBlockY != Integer.MIN_VALUE
          ? forcedInitialBlockY
          : (prevLineEmpty ? this.getNewBlockY(renderable, newLineY) : newLineY);
      int blockX = insetsl;
      if (centerBlock) {
        final int roomX = fullAvailWidth - renderable.getWidth();
        if (roomX > 0) {
          blockX += (roomX / 2);
        }
      }
      this.addAsSeqBlockAt(renderable, blockX, blockY, false, clearanceApplied, false, addLine, false);
      return;
    }

    int candidateY = (forcedInitialBlockY != Integer.MIN_VALUE)
        ? forcedInitialBlockY + renderable.getMarginTop()
        : newLineY;
    int initialBlockY = forcedInitialBlockY;
    int lastLaidOutWidth = alreadyLaidOutAtFullWidth ? fullAvailWidth : Integer.MIN_VALUE;
    boolean clearedFloat = clearanceApplied;
    int blockX = insetsl;
    int blockY = forcedInitialBlockY != Integer.MIN_VALUE ? forcedInitialBlockY : newLineY;
    int actualAvailWidth = fullAvailWidth;

    for (;;) {
      final int leftOffset = this.fetchLeftOffset(candidateY);
      final int rightOffset = this.fetchRightOffset(candidateY);
      final boolean hasActiveFloatAtY = (leftOffset > insetsl) || (rightOffset > insetsr);
      final int bandAvailWidth = this.desiredWidth - rightOffset - leftOffset;
      if (hasActiveFloatAtY && (bandAvailWidth <= 0) && (fullAvailWidth > 0)) {
        final int nextY = floatBounds.getFirstClearY(candidateY);
        if (nextY > candidateY) {
          candidateY = nextY;
          clearedFloat = true;
          continue;
        }
      }

      final int layoutWidth = Math.max(0, bandAvailWidth);
      if (layoutWidth != lastLaidOutWidth) {
        this.layoutBlockAtWidth(renderable, layoutWidth, isRBlock, lastLaidOutWidth != Integer.MIN_VALUE);
        lastLaidOutWidth = layoutWidth;
      }

      final int marginTop = renderable.getMarginTop();
      if (initialBlockY == Integer.MIN_VALUE) {
        initialBlockY = prevLineEmpty ? this.getNewBlockY(renderable, newLineY) : newLineY;
        final int initialBorderTop = initialBlockY + marginTop;
        if (initialBorderTop > candidateY) {
          final int newLeft = this.fetchLeftOffset(initialBorderTop);
          final int newRight = this.fetchRightOffset(initialBorderTop);
          final int newBandAvail = this.desiredWidth - newRight - newLeft;
          candidateY = initialBorderTop;
          if ((newLeft != leftOffset) || (newRight != rightOffset) || (newBandAvail != bandAvailWidth)) {
            continue;
          }
        }
      }

      blockY = clearedFloat ? Math.max(initialBlockY, candidateY - marginTop) : initialBlockY;
      int borderTop = blockY + marginTop;
      int borderHeight = Math.max(0, renderable.getHeight() - marginTop - renderable.getMarginBottom());
      int borderBottom = borderTop + borderHeight;
      final int spanLeft = borderHeight > 0 ? this.fetchLeftOffset(borderTop, borderBottom) : leftOffset;
      final int spanRight = borderHeight > 0 ? this.fetchRightOffset(borderTop, borderBottom) : rightOffset;
      final int spanAvailWidth = this.desiredWidth - spanRight - spanLeft;
      final boolean hasActiveFloatInSpan = (spanLeft > insetsl) || (spanRight > insetsr);

      if (!hasActiveFloatInSpan) {
        if (layoutWidth != fullAvailWidth) {
          this.layoutBlockAtWidth(renderable, fullAvailWidth, isRBlock, true);
        }
        blockX = insetsl;
        actualAvailWidth = fullAvailWidth;
        break;
      }

      if ((spanAvailWidth > 0) && (spanAvailWidth < layoutWidth)) {
        this.layoutBlockAtWidth(renderable, spanAvailWidth, isRBlock, true);
        lastLaidOutWidth = spanAvailWidth;
        final int newMarginTop = renderable.getMarginTop();
        borderHeight = Math.max(0, renderable.getHeight() - newMarginTop - renderable.getMarginBottom());
        borderTop = blockY + newMarginTop;
        borderBottom = borderTop + borderHeight;
        final int newSpanLeft = borderHeight > 0 ? this.fetchLeftOffset(borderTop, borderBottom) : spanLeft;
        final int newSpanRight = borderHeight > 0 ? this.fetchRightOffset(borderTop, borderBottom) : spanRight;
        final int newSpanAvail = this.desiredWidth - newSpanRight - newSpanLeft;
        if ((newSpanAvail > 0) && (renderable.getWidth() <= newSpanAvail)) {
          blockX = newSpanLeft;
          actualAvailWidth = newSpanAvail;
          break;
        }
      } else if ((spanAvailWidth > 0) && (renderable.getWidth() <= spanAvailWidth)) {
        blockX = spanLeft;
        actualAvailWidth = spanAvailWidth;
        break;
      }

      final int nextY = borderHeight > 0
          ? floatBounds.getFirstClearY(borderTop, borderBottom)
          : floatBounds.getFirstClearY(borderTop);
      if (nextY <= candidateY) {
        blockX = spanLeft;
        actualAvailWidth = Math.max(0, spanAvailWidth);
        break;
      }
      candidateY = nextY;
      clearedFloat = true;
    }

    if (centerBlock) {
      final int roomX = actualAvailWidth - renderable.getWidth();
      if (roomX > 0) {
        blockX += (roomX / 2);
      }
    }
    this.addAsSeqBlockAt(renderable, blockX, blockY, clearedFloat, clearanceApplied, false, addLine, false);
  }

  private void addAsSeqBlock(final BoundableRenderable block, final boolean obeysFloats, final boolean informLineDone,
      final boolean addLine, final boolean centerBlock, final boolean isRelative) {
    final Insets insets = this.paddingInsets;
    final int insetsl = insets.left;
    final RLine prevLine = this.currentLine;
    final int prevLineHeight = prevLine == null ? 0 : prevLine.height;
    final boolean prevLineEmpty = (prevLine == null) || ((prevLineHeight == 0) && prevLine.isEmpty());
    final int newLineY = prevLine == null ? insets.top : prevLine.y + prevLineHeight;
    int blockX;
    int blockY = prevLineEmpty ? this.getNewBlockY(block, newLineY) : newLineY;
    final int blockWidth = block.getWidth();
    boolean clearedFloat = false;
    if (obeysFloats) {
      final FloatingBounds floatBounds = this.floatBounds;
      int actualAvailWidth;
      if (floatBounds != null) {
        final int marginTop = (block instanceof RElement) ? ((RElement) block).getMarginTop() : 0;
        final int marginBottom = (block instanceof RElement) ? ((RElement) block).getMarginBottom() : 0;
        final int borderHeight = Math.max(0, block.getHeight() - marginTop - marginBottom);
        int candidateY = blockY + marginTop;
        for (;;) {
          final int leftOffset = borderHeight > 0
              ? this.fetchLeftOffset(candidateY, candidateY + borderHeight)
              : this.fetchLeftOffset(candidateY);
          final int rightOffset = borderHeight > 0
              ? this.fetchRightOffset(candidateY, candidateY + borderHeight)
              : this.fetchRightOffset(candidateY);
          blockX = leftOffset;
          actualAvailWidth = this.desiredWidth - rightOffset - leftOffset;
          if ((blockWidth <= actualAvailWidth) || ((leftOffset == insetsl) && (rightOffset == insets.right))) {
            break;
          }
          final int nextY = borderHeight > 0
              ? floatBounds.getFirstClearY(candidateY, candidateY + borderHeight)
              : floatBounds.getFirstClearY(candidateY);
          if (nextY <= candidateY) {
            break;
          }
          candidateY = nextY;
          blockY = candidateY - marginTop;
          clearedFloat = true;
        }
      } else {
        actualAvailWidth = this.availContentWidth;
        blockX = insetsl;
      }
      if (centerBlock) {
        final int roomX = actualAvailWidth - blockWidth;
        if (roomX > 0) {
          blockX += (roomX / 2);
        }
      }
    } else {
      // Block does not obey alignment margins
      blockX = insetsl;
    }
    this.addAsSeqBlockAt(block, blockX, blockY, clearedFloat, false, informLineDone, addLine, isRelative);
  }

  private void addAsSeqBlockAt(final BoundableRenderable block, final int blockX, final int blockY,
      final boolean clearedFloat, final boolean clearanceApplied, final boolean informLineDone,
      final boolean addLine, final boolean isRelative) {
    ArrayList<@NonNull BoundableRenderable> sr = this.seqRenderables;
    if (sr == null) {
      sr = new ArrayList<>(1);
      this.seqRenderables = sr;
    }
    final RLine prevLine = this.currentLine;
    boolean initialAllowOverflow;
    if (prevLine != null) {
      initialAllowOverflow = prevLine.isAllowOverflow();
      if (informLineDone) {
        this.lineDone(prevLine);
      }
      if ((prevLine.x + prevLine.width) > this.maxX) {
        this.maxX = prevLine.x + prevLine.width;
      }
      // Check height only with floats.
    } else {
      initialAllowOverflow = false;
    }
    final int prevLineHeight = prevLine == null ? 0 : prevLine.height;
    final boolean prevLineEmpty = (prevLine == null) || ((prevLineHeight == 0) && prevLine.isEmpty());
    if (!prevLineEmpty && (prevLine != null)) {
      final int prevLineBottom = prevLine.y + prevLineHeight;
      if (prevLineBottom > this.lastContentBottomY) {
        this.lastContentBottomY = prevLineBottom;
      }
    }
    final int prevPos = prevLineEmpty ? this.currentCollapsibleMarginPos : 0;
    final int prevNeg = prevLineEmpty ? this.currentCollapsibleMarginNeg : 0;
    final int blockWidth = block.getWidth();
    int effectiveBlockY = blockY;
    block.setOrigin(blockX, effectiveBlockY);
    if (!isRelative) {
      sr.add(block);
      block.setParent(this);
    }
    if ((blockX + blockWidth) > this.maxX) {
      this.maxX = blockX + blockWidth;
    }
    this.lastSeqBlock = block;
    if (block instanceof RBlock) {
      final RBlock rb = (RBlock) block;
      if (rb.isSelfCollapsed()) {
        if (clearanceApplied) {
          this.atTopEdge = false;
          this.clearedMarginChain = true;
          this.trailingCollapsedBottomMargin = 0;
          this.currentCollapsibleMarginPos = rb.getCollapsedMarginBottomPos();
          this.currentCollapsibleMarginNeg = rb.getCollapsedMarginBottomNeg();
          this.lastContentBottomY = effectiveBlockY;
        } else if (rb.isCollapseBottomMargin() && !this.clearedMarginChain) {
          final int mergedPos = prevLineEmpty
              ? Math.max(prevPos, rb.getCollapsedMarginBottomPos())
              : rb.getCollapsedMarginBottomPos();
          final int mergedNeg = prevLineEmpty
              ? Math.min(prevNeg, rb.getCollapsedMarginBottomNeg())
              : rb.getCollapsedMarginBottomNeg();
          if (this.parent instanceof RBlock) {
            ((RBlock) this.parent).absorbMarginBottomChild(mergedPos, mergedNeg);
          }
          // Keep rb's origin at its CSS 2.1 §8.3.1 top border edge (after the collapsed
          // preceding-sibling / own-top margin group) so exported floats and abspos descendants
          // stay correctly placed while layout() caps the parent's bodyHeight at lastContentBottomY.
          if (!rb.isCollapseTopMargin()) {
            final int ownTopPos = rb.getOwnCollapsedMarginTopPos();
            final int ownTopNeg = rb.getOwnCollapsedMarginTopNeg();
            final int topGroupNet = Math.max(prevPos, ownTopPos) + Math.min(prevNeg, ownTopNeg);
            effectiveBlockY = this.lastContentBottomY + topGroupNet;
            rb.setOrigin(blockX, effectiveBlockY);
          }
          this.trailingCollapsedBottomMargin = (this.lastContentBottomY + mergedPos + mergedNeg) - effectiveBlockY;
          this.currentCollapsibleMarginPos = 0;
          this.currentCollapsibleMarginNeg = 0;
        } else if (rb.isCollapseTopMargin()) {
          this.currentCollapsibleMarginPos = 0;
          this.currentCollapsibleMarginNeg = 0;
          this.trailingCollapsedBottomMargin = 0;
        } else {
          this.trailingCollapsedBottomMargin = 0;
          if (prevLineEmpty && !clearedFloat) {
            this.currentCollapsibleMarginPos = Math.max(prevPos, rb.getCollapsedMarginBottomPos());
            this.currentCollapsibleMarginNeg = Math.min(prevNeg, rb.getCollapsedMarginBottomNeg());
          } else {
            this.currentCollapsibleMarginPos = rb.getCollapsedMarginBottomPos();
            this.currentCollapsibleMarginNeg = rb.getCollapsedMarginBottomNeg();
          }
        }
      } else {
        this.atTopEdge = false;
        this.clearedMarginChain = false;
        this.lastContentBottomY = effectiveBlockY + rb.getHeight() - rb.getMarginBottom();
        if (rb.isCollapseBottomMargin()) {
          this.currentCollapsibleMarginPos = 0;
          this.currentCollapsibleMarginNeg = 0;
          this.trailingCollapsedBottomMargin = rb.getCollapsedMarginBottomPos() + rb.getCollapsedMarginBottomNeg();
        } else {
          this.currentCollapsibleMarginPos = rb.getCollapsedMarginBottomPos();
          this.currentCollapsibleMarginNeg = rb.getCollapsedMarginBottomNeg();
          this.trailingCollapsedBottomMargin = 0;
        }
      }
    } else if (block instanceof RElement) {
      final RElement elem = (RElement) block;
      this.atTopEdge = false;
      this.clearedMarginChain = false;
      this.lastContentBottomY = effectiveBlockY + elem.getHeight() - elem.getMarginBottom();
      if (isElementCollapseBottom(elem)) {
        this.currentCollapsibleMarginPos = 0;
        this.currentCollapsibleMarginNeg = 0;
        this.trailingCollapsedBottomMargin = getElementOrigMarginBottom(elem);
      } else {
        final int mb = elem.getMarginBottom();
        this.currentCollapsibleMarginPos = Math.max(0, mb);
        this.currentCollapsibleMarginNeg = Math.min(0, mb);
        this.trailingCollapsedBottomMargin = 0;
      }
    } else {
      this.atTopEdge = false;
      this.clearedMarginChain = false;
      this.lastContentBottomY = effectiveBlockY + block.getHeight();
      this.currentCollapsibleMarginPos = 0;
      this.currentCollapsibleMarginNeg = 0;
      this.trailingCollapsedBottomMargin = 0;
    }
    if (addLine) {
      final int newLineY = effectiveBlockY + block.getHeight();
      this.checkY(newLineY);
      final int leftOffset = this.fetchLeftOffset(newLineY);
      final int newX = leftOffset;
      final int newMaxWidth = this.desiredWidth - this.fetchRightOffset(newLineY) - leftOffset;
      final ModelNode lineNode = block.getModelNode().getParentModelNode();
      final RLine newLine = new RLine(lineNode, this.container, newX, newLineY, newMaxWidth, 0, initialAllowOverflow);
      newLine.setParent(this);
      sr.add(newLine);
      this.currentLine = newLine;
    }
    if (!isRelative) {
      if (block instanceof RUIControl) {
        this.container.addComponent(((RUIControl) block).widget.getComponent());
      }
    }
  }

  private static boolean isCollapsibleParentBlockType(final ModelNode mn, final RenderState rs) {
    final int display = rs.getDisplay();
    final boolean isDisplayBlock = (display == RenderState.DISPLAY_BLOCK) || (display == RenderState.DISPLAY_LIST_ITEM);
    final int pos = rs.getPosition();
    final boolean isPosStaticOrRelative = (pos == RenderState.POSITION_STATIC)
        || (pos == RenderState.POSITION_RELATIVE)
        || (pos == RenderState.POSITION_STICKY);
    return (!(mn instanceof HTMLHtmlElement)) && isDisplayBlock && isPosStaticOrRelative
        && (rs.getFloat() == RenderState.FLOAT_NONE);
  }

  private static boolean isCollapsibleChildBlockType(final ModelNode mn, final RenderState rs) {
    final int display = rs.getDisplay();
    final boolean isDisplayBlock = (display == RenderState.DISPLAY_BLOCK)
        || (display == RenderState.DISPLAY_FLOW_ROOT)
        || (display == RenderState.DISPLAY_LIST_ITEM)
        || (display == RenderState.DISPLAY_TABLE)
        || (display == RenderState.DISPLAY_FLEX);
    final int pos = rs.getPosition();
    final boolean isPosStaticOrRelative = (pos == RenderState.POSITION_STATIC)
        || (pos == RenderState.POSITION_RELATIVE)
        || (pos == RenderState.POSITION_STICKY);
    return (!(mn instanceof HTMLHtmlElement)) && isDisplayBlock && isPosStaticOrRelative
        && (rs.getFloat() == RenderState.FLOAT_NONE);
  }

  private static boolean isCollapsibleChildBlock(final RElement child) {
    final ModelNode mn = child.getModelNode();
    final RenderState rs = mn == null ? null : mn.getRenderState();
    return (rs != null) && isCollapsibleChildBlockType(mn, rs);
  }

  private static boolean isCollapsibleParentBlock(final RBlock parent, final boolean checkTop) {
    if (parent.isMarginBoundary() || (!checkTop && !parent.canCollapseBottomWithChild())) {
      return false;
    }
    final ModelNode mn = parent.getModelNode();
    final RenderState rs = mn.getRenderState();
    if (!isCollapsibleParentBlockType(mn, rs) || !isOverflowVisibleOrNone(rs)) {
      return false;
    }
    final Insets usedBorder = parent.borderInsets;
    final Insets usedPadding = parent.paddingInsets;
    final int borderVal = usedBorder == null ? 0 : (checkTop ? usedBorder.top : usedBorder.bottom);
    final int paddingVal = usedPadding == null ? 0 : (checkTop ? usedPadding.top : usedPadding.bottom);
    return (borderVal == 0) && (paddingVal == 0);
  }

  private static boolean isOverflowVisibleOrNone(final RenderState rs) {
    final int overflowX = rs.getOverflowX();
    final int overflowY = rs.getOverflowY();
    final boolean xOverflowFine = (overflowX == RenderState.OVERFLOW_VISIBLE) || (overflowX == RenderState.OVERFLOW_NONE);
    final boolean yOverflowFine = (overflowY == RenderState.OVERFLOW_VISIBLE) || (overflowY == RenderState.OVERFLOW_NONE);
    final boolean overflowFine = xOverflowFine && yOverflowFine;
    return overflowFine;
  }

  private boolean isFirstCollapsibleBlock(final RElement child) {
    return (this.parent instanceof RBlock) && isFirstBlock() && isCollapsibleChildBlock(child)
        && isCollapsibleParentBlock((RBlock) this.parent, true);
  }

  private boolean isLastCollapsibleBlock(final RElement child) {
    return (this.parent instanceof RBlock) && lastElementBeingProcessed && isCollapsibleChildBlock(child)
        && isCollapsibleParentBlock((RBlock) this.parent, false);
  }

  private boolean isFirstBlock() {
    return this.atTopEdge;
  }

  private void addLineAfterBlock(final RBlock block, final boolean informLineDone) {
    ArrayList<@NonNull BoundableRenderable> sr = this.seqRenderables;
    if (sr == null) {
      sr = new ArrayList<>(1);
      this.seqRenderables = sr;
    }
    final RLine prevLine = this.currentLine;
    boolean initialAllowOverflow;
    if (prevLine != null) {
      initialAllowOverflow = prevLine.isAllowOverflow();
      if (informLineDone) {
        this.lineDone(prevLine);
      }
      if ((prevLine.x + prevLine.width) > this.maxX) {
        this.maxX = prevLine.x + prevLine.width;
      }
      // Check height only with floats.
    } else {
      initialAllowOverflow = false;
    }
    final ModelNode lineNode = block.getModelNode().getParentModelNode();
    final int newLineY = block.getY() + block.getHeight();
    this.checkY(newLineY);
    final int leftOffset = this.fetchLeftOffset(newLineY);
    final int newX = leftOffset;
    final int newMaxWidth = this.desiredWidth - this.fetchRightOffset(newLineY) - leftOffset;
    final RLine newLine = new RLine(lineNode, this.container, newX, newLineY, newMaxWidth, 0, initialAllowOverflow);
    newLine.setParent(this);
    sr.add(newLine);
    this.currentLine = newLine;
  }

  private void layoutText(final NodeImpl textNode) {
    final String text = textNode.getNodeValue();
    final FirstLetterLocator.Plan plan = this.firstLetterPlan;
    if (plan == null) {
      layoutTextSlice(textNode, text, 0, text.length(), false);
      return;
    }
    final FirstLetterLocator.Segment seg = plan.findSegment(textNode);
    if (seg == null) {
      layoutTextSlice(textNode, text, 0, text.length(), false);
      return;
    }
    if (seg.startOffset > 0) {
      layoutTextSlice(textNode, text, 0, seg.startOffset, false);
    }
    final FirstLetterElement flElem = new FirstLetterElement(
        seg.enclosingElement, plan.origins, text.substring(seg.startOffset, seg.endOffset));
    final RenderState flRs = flElem.getRenderState();
    if (flRs.getFloat() != RenderState.FLOAT_NONE) {
      if (!this.floatedFirstLetterEmitted) {
        this.floatedFirstLetterEmitted = true;
        final FirstLetterElement floatElem = (plan.segments.size() == 1)
            ? flElem
            : new FirstLetterElement(seg.enclosingElement, plan.origins, plan.combinedText());
        commonLayout.layoutMarkup(this, floatElem);
      }
    } else {
      this.currentLine.addStyleChanger(new RStyleChanger(flElem));
      commonLayout.layoutMarkup(this, flElem);
      this.currentLine.addStyleChanger(new RStyleChanger(seg.enclosingElement));
    }
    if (seg.endOffset < text.length()) {
      final boolean suppressCap = (seg.endOffset > seg.startOffset)
          && !Character.isWhitespace(text.charAt(seg.endOffset));
      layoutTextSlice(textNode, text, seg.endOffset, text.length(), suppressCap);
    }
  }

  private void layoutTextSlice(
      final NodeImpl textNode,
      final String text,
      final int start,
      final int end,
      final boolean suppressFirstWordCapitalize) {
    final RenderState renderState = textNode.getRenderState();
    final FontMetrics fm = renderState.getFontMetrics();
    final int descent = fm.getDescent();
    final int ascentPlusLeading = fm.getAscent() + fm.getLeading();
    final int wordHeight = fm.getHeight();
    final int lineHeight = renderState.getLineHeight();
    final int blankWidth = fm.charWidth(' ');
    final int whiteSpace = this.overrideNoWrap ? RenderState.WS_NOWRAP : renderState.getWhiteSpace();
    final int textTransform = renderState.getTextTransform();
    boolean suppressCap = suppressFirstWordCapitalize && (textTransform == RenderState.TEXTTRANSFORM_CAPITALIZE);
    if (whiteSpace != RenderState.WS_PRE) {
      final boolean prevAllowOverflow = this.currentLine.isAllowOverflow();
      final boolean allowOverflow = whiteSpace == RenderState.WS_NOWRAP;
      this.currentLine.setAllowOverflow(allowOverflow);
      try {
        final StringBuffer word = new StringBuffer(12);
        for (int i = start; i < end; i++) {
          char ch = text.charAt(i);
          if (Character.isWhitespace(ch)) {
            final int wlen = word.length();
            if (wlen > 0) {
              final int wordTransform = suppressCap ? RenderState.TEXTTRANSFORM_NONE : textTransform;
              suppressCap = false;
              final RWord rword = new RWord(textNode, word.toString(), container, fm, descent, ascentPlusLeading, wordHeight, lineHeight, wordTransform);
              this.addWordToLine(rword);
              word.delete(0, wlen);
            }
            final RLine line = this.currentLine;
            if (line.width > 0) {
              final RBlank rblank = new RBlank(textNode, fm, container, descent, ascentPlusLeading, blankWidth, wordHeight, lineHeight);
              line.addBlank(rblank);
            }
            for (i++; i < end; i++) {
              ch = text.charAt(i);
              if (!Character.isWhitespace(ch)) {
                word.append(ch);
                break;
              }
            }
          } else {
            word.append(ch);
          }
        }
        if (word.length() > 0) {
          final int wordTransform = suppressCap ? RenderState.TEXTTRANSFORM_NONE : textTransform;
          final RWord rword = new RWord(textNode, word.toString(), container, fm, descent, ascentPlusLeading, wordHeight, lineHeight, wordTransform);
          this.addWordToLine(rword);
        }
      } finally {
        this.currentLine.setAllowOverflow(prevAllowOverflow);
      }
    } else {
      boolean lastCharSlashR = false;
      final StringBuffer line = new StringBuffer();
      for (int i = start; i < end; i++) {
        final char ch = text.charAt(i);
        switch (ch) {
        case '\r':
          lastCharSlashR = true;
          break;
        case '\n':
          final int nlWordTransform = (suppressCap && line.length() > 0) ? RenderState.TEXTTRANSFORM_NONE : textTransform;
          if (line.length() > 0) {
            suppressCap = false;
          }
          final RWord rword = new RWord(textNode, line.toString(), container, fm, descent, ascentPlusLeading, wordHeight, lineHeight, nlWordTransform);
          this.addWordToLine(rword);
          line.delete(0, line.length());
          final RLine prevLine = this.currentLine;
          prevLine.setLineBreak(new LineBreak(LineBreak.NONE));
          this.addLine(textNode, prevLine, prevLine.y + prevLine.height);
          break;
        default:
          if (lastCharSlashR) {
            line.append('\r');
            lastCharSlashR = false;
          }
          if (ch == '\t') {
            /* Tabs are not recognized as advancing width in FontMetrics. There are two approaches possible:
               1. Convert to spaces. Simple, but when copying selection spaces are copied.
               2. Define a new class call RTab, that manages tabs.
               3. Modify the width calculation logic of RWord to account for tab character.
            */

            // TODO: The number of spaces is hard-coded right now. But when CSS `tab-size` property is supported, it could be made variable.
            final int NUM_SPACES = 8;

            // Solution 1.
            // line.append("        ");

            // Solution 2.
            addWordToLine(new RTab(textNode, container, fm, descent, ascentPlusLeading, wordHeight, lineHeight, NUM_SPACES));
          } else {
            line.append(ch);
          }
          break;
        }
      }
      if (line.length() > 0) {
        final int endWordTransform = suppressCap ? RenderState.TEXTTRANSFORM_NONE : textTransform;
        final RWord rword = new RWord(textNode, line.toString(), container, fm, descent, ascentPlusLeading, wordHeight, lineHeight, endWordTransform);
        this.addWordToLine(rword);
      }
    }
  }

  /**
   *
   * @param others
   *          An ordered collection.
   * @param seqRenderables
   * @param destination
   */
  /*
  private static void populateZIndexGroupsIterator(final Collection<PositionedRenderable> others,
      final Collection<? extends Renderable> seqRenderables,
      final ArrayList<Renderable> destination) {
    populateZIndexGroups(others, seqRenderables == null ? null : seqRenderables.iterator(), destination);
  }*/

  /**
   *
   * @param others
   *          An ordered collection.
   * @param seqRenderablesIterator
   * @param destination
   */
  private static void populateZIndexGroups(final Collection<PositionedRenderable> others,
      final Iterator<? extends Renderable> seqRenderablesIterator,
      final ArrayList<Renderable> destination) {
    final ArrayList<PositionedRenderable> negZ = new ArrayList<>();
    final ArrayList<PositionedRenderable> floats = new ArrayList<>();
    final ArrayList<PositionedRenderable> nonNegZ = new ArrayList<>();
    for (final PositionedRenderable pr : others) {
      if (pr.isNonPositionedFloat()) {
        floats.add(pr);
      } else if (pr.renderable.getZIndex() < 0) {
        negZ.add(pr);
      } else {
        nonNegZ.add(pr);
      }
    }

    final ArrayList<Renderable> blockSeq = new ArrayList<>();
    final ArrayList<Renderable> inlineSeq = new ArrayList<>();
    if (seqRenderablesIterator != null) {
      while (seqRenderablesIterator.hasNext()) {
        final Renderable r = seqRenderablesIterator.next();
        if (r instanceof RLine) {
          inlineSeq.add(r);
        } else {
          blockSeq.add(r);
        }
      }
    }

    // CSS 2.1 Appendix E order:
    // 1. Positioned children with z-index < 0
    destination.addAll(negZ);
    // 2. Non-inline (block) in-flow children
    destination.addAll(blockSeq);
    // 3. Non-positioned floats
    destination.addAll(floats);
    // 4. Inline lines / text
    destination.addAll(inlineSeq);
    // 5. Positioned children with z-index >= 0 (including z-index: auto)
    destination.addAll(nonNegZ);
  }

  private static void populateZIndexGroupsTopFirst(final List<PositionedRenderable> others,
      final Iterator<? extends Renderable> seqRenderablesIterator,
      final ArrayList<Renderable> destination) {
    final ArrayList<PositionedRenderable> negZ = new ArrayList<>();
    final ArrayList<PositionedRenderable> floats = new ArrayList<>();
    final ArrayList<PositionedRenderable> nonNegZ = new ArrayList<>();
    for (final PositionedRenderable pr : others) {
      if (pr.isNonPositionedFloat()) {
        floats.add(pr);
      } else if (pr.renderable.getZIndex() < 0) {
        negZ.add(pr);
      } else {
        nonNegZ.add(pr);
      }
    }

    final ArrayList<Renderable> blockSeq = new ArrayList<>();
    final ArrayList<Renderable> inlineSeq = new ArrayList<>();
    if (seqRenderablesIterator != null) {
      while (seqRenderablesIterator.hasNext()) {
        final Renderable r = seqRenderablesIterator.next();
        if (r instanceof RLine) {
          inlineSeq.add(r);
        } else {
          blockSeq.add(r);
        }
      }
    }

    for (int i = nonNegZ.size() - 1; i >= 0; i--) {
      destination.add(nonNegZ.get(i));
    }
    for (int i = inlineSeq.size() - 1; i >= 0; i--) {
      destination.add(inlineSeq.get(i));
    }
    for (int i = floats.size() - 1; i >= 0; i--) {
      destination.add(floats.get(i));
    }
    for (int i = blockSeq.size() - 1; i >= 0; i--) {
      destination.add(blockSeq.get(i));
    }
    for (int i = negZ.size() - 1; i >= 0; i--) {
      destination.add(negZ.get(i));
    }
  }

  public Iterator<@NonNull ? extends Renderable> getRenderables(final boolean topFirst) {
    final SortedSet<PositionedRenderable> others = this.positioned.getSet();
    final ArrayList<@NonNull ? extends Renderable> sr = this.seqRenderables;
    if ((others == null) || (others.size() == 0)) {
      return sr == null ? null : sr.iterator();
    } else {
      final ArrayList<@NonNull Renderable> allRenderables = new ArrayList<>();
      Iterator<? extends Renderable> srIterator = sr == null ? null : sr.iterator();
      if (topFirst) {
        populateZIndexGroupsTopFirst(new ArrayList<>(others), srIterator, allRenderables);
      } else {
        populateZIndexGroups(others, srIterator, allRenderables);
      }
      return allRenderables.iterator();
    }
  }

  @Override
  protected Iterator<@NonNull ? extends Renderable> getSelectionRenderables() {
    final SortedSet<PositionedRenderable> others = this.positioned.getSet();
    final ArrayList<@NonNull ? extends Renderable> sr = this.seqRenderables;
    if ((others == null) || others.isEmpty()) {
      return sr == null ? null : sr.iterator();
    }
    final ArrayList<@NonNull Renderable> result = new ArrayList<>((sr == null ? 0 : sr.size()) + others.size());
    if (sr != null) {
      result.addAll(sr);
    }
    for (final PositionedRenderable pr : others) {
      if (!(pr.renderable instanceof TranslatedRenderable)) {
        result.add(pr);
      }
    }
    return result.iterator();
  }

  private Iterator<Renderable> getRenderables(final Rectangle clipBounds) {
    final ArrayList<BoundableRenderable> sr = this.seqRenderables;
    Iterator<Renderable> baseIterator = null;
    if (sr != null) {
      final Renderable[] array = sr.toArray(Renderable.EMPTY_ARRAY);
      final Range range = MarkupUtilities.findRenderables(array, clipBounds, true);
      baseIterator = ArrayUtilities.iterator(array, range.offset, range.length);
    }

    final SortedSet<PositionedRenderable> others = this.positioned.getSet();
    if ((others == null) || (others.size() == 0)) {
      return baseIterator;
    } else {
      final ArrayList<PositionedRenderable> matches = new ArrayList<>();
      // ArrayList "matches" keeps the order from "others".
      final Iterator<PositionedRenderable> i = others.iterator();
      while (i.hasNext()) {
        final PositionedRenderable pr = i.next();
        if (pr.isFixed() || (clipBounds == null) || clipBounds.intersects(pr.getPaintBounds())) {
          matches.add(pr);
        }
        // matches.add(pr);
      }
      if (matches.size() == 0) {
        return baseIterator;
      } else {
        final ArrayList<Renderable> destination = new ArrayList<>();
        populateZIndexGroups(matches, baseIterator, destination);
        return destination.iterator();
      }
    }
  }

  /*
  @Override
  public BoundableRenderable getRenderable(final int x, final int y) {
    // TODO: Optimize. Find only the first renderable instead of all of them
    final Iterator<? extends Renderable> i = this.getRenderables(x, y);
    return i == null ? null : (i.hasNext() ? (BoundableRenderable) i.next() : null);
  }
  */

  public BoundableRenderable getRenderable(final java.awt.Point point) {
    return this.getRenderable(point.x, point.y);
  }

  public Iterator<? extends Renderable> getRenderables(final java.awt.Point point) {
    return this.getRenderables(point.x, point.y);
  }

  public Iterator<? extends Renderable> getRenderables(final int pointx, final int pointy) {
    Collection<BoundableRenderable> result = null;
    final SortedSet<PositionedRenderable> others = this.positioned.getSet();
    final int size = others == null ? 0 : others.size();
    final PositionedRenderable[] otherArray = size == 0 ? null : others.toArray(PositionedRenderable.EMPTY_ARRAY);
    // Try to find in other renderables with z-index >= 0 first.
    int index = 0;
    if (otherArray != null) {
      // Must go in reverse order
      for (index = size; --index >= 0;) {
        final PositionedRenderable pr = otherArray[index];
        final BoundableRenderable br = pr.renderable;
        if (br.getZIndex() < 0) {
          break;
        }
        if (pr.isDelegated()) {
          continue;
        }
        if (br.contains(pointx, pointy)) {
          if (result == null) {
            result = new LinkedList<>();
          }
          result.add(br);
        }
      }
    }

    // Now do a "binary" search on sequential renderables.
    /*
    final ArrayList<BoundableRenderable> sr = this.seqRenderables;
    if (sr != null) {
      final Renderable[] array = sr.toArray(Renderable.EMPTY_ARRAY);
      final BoundableRenderable found = MarkupUtilities.findRenderable(array, pointx, pointy, true);
      if (found != null) {
        if (result == null) {
          result = new LinkedList<>();
        }
        result.add(found);
      }
    }*/

    /* Get all sequential renderables that contain the point */
    final ArrayList<BoundableRenderable> sr = this.seqRenderables;
    if (sr != null) {
      final Renderable[] array = sr.toArray(Renderable.EMPTY_ARRAY);
      final List<BoundableRenderable> found = MarkupUtilities.findRenderables(array, pointx, pointy, true);
      if (found != null) {
        if (result == null) {
          result = new LinkedList<>();
        }
        result.addAll(found);
      }
    }

    // Finally, try to find it in renderables with z-index < 0.
    if (otherArray != null) {
      // Must go in reverse order
      for (; index >= 0; index--) {
        final PositionedRenderable pr = otherArray[index];
        if (pr.isDelegated()) {
          continue;
        }
        final BoundableRenderable br = pr.renderable;
        if (br.contains(pointx, pointy)) {
          if (result == null) {
            result = new LinkedList<>();
          }
          result.add(br);
        }
      }
    }
    return result == null ? null : result.iterator();
  }

  private RElement setupNewUIControl(final RenderableContainer container, final HTMLElementImpl element, final UIControl control) {
    final RElement renderable = new RUIControl(element, control, container, this.frameContext, this.userAgentContext);
    element.setUINode(renderable);
    return renderable;
  }

  private final void addAlignableAsBlock(final HTMLElementImpl markupElement, final RElement renderable) {
    // TODO: Get rid of this method?
    // At this point block already has bounds.
    boolean regularAdd = false;
    final String align = markupElement.getAttribute("align");
    if (align != null) {
      if ("left".equalsIgnoreCase(align)) {
        this.layoutFloat(renderable, false, true);
      } else if ("right".equalsIgnoreCase(align)) {
        this.layoutFloat(renderable, false, false);
      } else {
        regularAdd = true;
      }
    } else {
      regularAdd = true;
    }
    if (regularAdd) {
      this.addAsSeqBlock(renderable);
    }
  }

  private final void layoutHr(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode existing = markupElement.getUINode();
    RElement renderable = (existing instanceof RElement) && !(existing instanceof RPositionedInline)
        ? (RElement) existing : null;
    if (renderable == null) {
      renderable = this.setupNewUIControl(effContainer, markupElement, new HrControl(markupElement));
    }
    renderable.setOriginalParent(this);
    this.positionRElement(markupElement, renderable, true, true, false);
  }

  private final static BaseInputControl createInputControl(final HTMLBaseInputElement markupElement) {
    String type = markupElement.getAttribute("type");
    if (type == null) {
      return new InputTextControl(markupElement);
    }
    type = type.toLowerCase();
    if ("text".equals(type) || "url".equals(type) || "number".equals(type) || "search".equals(type) || (type.length() == 0)) {
      return new InputTextControl(markupElement);
    } else if ("hidden".equals(type)) {
      return null;
    } else if ("submit".equals(type)) {
      return new InputButtonControl(markupElement);
    } else if ("password".equals(type)) {
      return new InputPasswordControl(markupElement);
    } else if ("radio".equals(type)) {
      return new InputRadioControl(markupElement);
    } else if ("checkbox".equals(type)) {
      return new InputCheckboxControl(markupElement);
    } else if ("image".equals(type)) {
      return new InputImageControl(markupElement);
    } else if ("reset".equals(type)) {
      return new InputButtonControl(markupElement);
    } else if ("button".equals(type)) {
      return new InputButtonControl(markupElement);
    } else if ("file".equals(type)) {
      return new InputFileControl(markupElement);
    } else {
      return null;
    }
  }

  /**
   * Gets offset from the left due to floats. It includes padding.
   */
  private final int fetchLeftOffset(final int newLineY) {
    final Insets paddingInsets = this.paddingInsets;
    final FloatingBounds floatBounds = this.floatBounds;
    if (floatBounds == null) {
      return paddingInsets.left;
    }
    final int left = floatBounds.getLeft(newLineY);
    return Math.max(left, paddingInsets.left);
  }

  private final int fetchLeftOffset(final int yStart, final int yEnd) {
    final Insets paddingInsets = this.paddingInsets;
    final FloatingBounds floatBounds = this.floatBounds;
    if (floatBounds == null) {
      return paddingInsets.left;
    }
    final int left = floatBounds.getLeft(yStart, yEnd);
    return Math.max(left, paddingInsets.left);
  }

  /**
   * Gets offset from the right due to floats. It includes padding.
   */
  private final int fetchRightOffset(final int newLineY) {
    final Insets paddingInsets = this.paddingInsets;
    final FloatingBounds floatBounds = this.floatBounds;
    if (floatBounds == null) {
      return paddingInsets.right;
    }
    final int right = floatBounds.getRight(newLineY);
    return Math.max(right, paddingInsets.right);
  }

  private final int fetchRightOffset(final int yStart, final int yEnd) {
    final Insets paddingInsets = this.paddingInsets;
    final FloatingBounds floatBounds = this.floatBounds;
    if (floatBounds == null) {
      return paddingInsets.right;
    }
    final int right = floatBounds.getRight(yStart, yEnd);
    return Math.max(right, paddingInsets.right);
  }

  private static final SizeExceededException SEE = new SizeExceededException();

  private final void checkY(final int y) {
    if ((this.yLimit != -1) && (y > this.yLimit)) {
      throw SEE;
    }
  }

  private final void layoutFloat(final RElement renderable, final boolean layout, final boolean leftFloat) {
    renderable.setDelegator(null);
    renderable.setOriginalParent(this);
    final ModelNode floatNode = renderable.getModelNode();
    if (floatNode instanceof HTMLElementImpl) {
      bubbleUpIfRelative((HTMLElementImpl) floatNode, renderable, true);
    }
    if (layout) {
      final int availWidth = this.availContentWidth;
      final int availHeight = this.availContentHeight;
      if (renderable instanceof BaseBlockyRenderable) {
        final BaseBlockyRenderable block = (BaseBlockyRenderable) renderable;
        // Float boxes don't inherit float bounds?
        block.layout(availWidth, availHeight, false, false, null, this.sizeOnly);
      } else {
        renderable.layout(availWidth, availHeight, this.sizeOnly);
      }
    }
    final RFloatInfo floatInfo = new RFloatInfo(renderable.getModelNode(), renderable, leftFloat);

    // TODO: WHy is this required? Could RFloatInfo be removed completely?
    this.currentLine.simplyAdd(floatInfo);

    this.scheduleFloat(floatInfo);
  }

  /**
   * @param absolute    if true, then position is absolute, else fixed
   */
  private void scheduleAbsDelayedPair(final @NonNull BoundableRenderable renderable,
      final String leftText, final String rightText, final String topText, final String bottomText,
      final String widthText, final String heightText,
      final RenderState rs, final int currX, final int currY, final boolean absolute) {
    // It gets reimported in the local
    // viewport if it turns out it can't be exported up.
    final RenderableContainer immediateCB = this.effectiveContainer();
    final RenderableContainer containingBlock = absolute
        ? (this.activePositionedInline != null ? this.activePositionedInline : getPositionedAncestor(this.container))
        : getRootContainer(this.container);
    final int pos = absolute ? RenderState.POSITION_ABSOLUTE : RenderState.POSITION_FIXED;
    final DelayedPair pair = new DelayedPair(immediateCB, containingBlock, renderable, leftText, rightText, topText, bottomText, widthText, heightText, rs, currX, currY, pos);
    immediateCB.addDelayedPair(pair);
  }

  static RenderableContainer getRootContainer(final RenderableContainer container) {
    RenderableContainer c = container.getParentContainer();
    RenderableContainer prevC = container;
    for (;;) {
      final RenderableContainer newContainer = c.getParentContainer();
      if (newContainer == null) {
        break;
      }
      prevC = c;
      c = newContainer;
    }
    return prevC;
  }

  /** Gets an ancestor which is "positioned" (that is whose position is not static).
   *  Stops searching when HTML element is encountered.
   */
  static RenderableContainer getPositionedAncestor(RenderableContainer containingBlock) {
    for (;;) {
      if (containingBlock instanceof Renderable) {
        final ModelNode node = ((Renderable) containingBlock).getModelNode();
        if (node instanceof HTMLElementImpl) {
          final HTMLElementImpl element = (HTMLElementImpl) node;
          final int position = getPosition(element);
          // if (position != RenderState.POSITION_STATIC || (element instanceof HTMLHtmlElement)) {
          if (position != RenderState.POSITION_STATIC) {
            break;
          }
          final RenderableContainer newContainer = containingBlock.getParentContainer();
          if (newContainer == null) {
            break;
          }
          containingBlock = newContainer;
        } else {
          break;
        }
      } else {
        break;
      }
    }
    return containingBlock;
  }

  static RenderableContainer getStackingContextAncestor(RenderableContainer c) {
    while (c != null) {
      if (c instanceof RInlineBlock) {
        c = c.getEffectiveParentContainer();
        continue;
      }
      if (!(c instanceof Renderable)) {
        return c;
      }
      final ModelNode mn = ((Renderable) c).getModelNode();
      if (!(mn instanceof HTMLElementImpl)) {
        return c;
      }
      if (c.createsStackingContext()) {
        return c;
      }
      final RenderableContainer next = c.getEffectiveParentContainer();
      if ((next == null) || !(next instanceof Renderable)) {
        return c;
      }
      c = next;
    }
    return null;
  }

  void importDelayedPair(final DelayedPair pair) {
    importDelayedPair(pair, this.sizeOnly);
  }

  void importDelayedPair(final DelayedPair pair, final boolean sizeOnly) {
    this.positioned.importDelayedPair(pair, sizeOnly, this.container, null);
    this.cachedVisualHeight = null;
    this.cachedVisualWidth = null;
  }

  private final void addPositionedRenderable(final @NonNull BoundableRenderable renderable, final boolean verticalAlignable, final boolean isFloat, final boolean isFixed) {
    addPositionedRenderable(renderable, verticalAlignable, isFloat, isFixed, false);
  }

  private final void addPositionedRenderable(final @NonNull BoundableRenderable renderable, final boolean verticalAlignable, final boolean isFloat, final boolean isFixed, final boolean isDelegated) {
    this.positioned.add(renderable, verticalAlignable, isFloat, isFixed, isDelegated, this.container);
  }

  public int getFirstLineHeight() {
    final ArrayList<BoundableRenderable> renderables = this.seqRenderables;
    if (renderables != null) {
      final int size = renderables.size();
      if (size == 0) {
        return 0;
      }
      for (int i = 0; i < size; i++) {
        final BoundableRenderable br = renderables.get(i);
        final int height = br.getHeight();
        if (height != 0) {
          return height;
        }
      }
    }
    // Not found!!
    return 1;
  }

  public int getFirstBaselineOffset() {
    final ArrayList<BoundableRenderable> renderables = this.seqRenderables;
    if (renderables != null) {
      final Iterator<BoundableRenderable> i = renderables.iterator();
      while (i.hasNext()) {
        final Object r = i.next();
        if (r instanceof RLine) {
          final int blo = ((RLine) r).getBaselineOffset();
          if (blo != 0) {
            return blo;
          }
        } else if (r instanceof RBlock) {
          final RBlock block = (RBlock) r;
          if (block.getHeight() > 0) {
            final Insets insets = block.getInsetsMarginBorder(false, false);
            final Insets paddingInsets = this.paddingInsets;
            return block.getFirstBaselineOffset() + insets.top + (paddingInsets == null ? 0 : paddingInsets.top);
          }
        }
      }
    }
    return 0;
  }

  Integer getFlexFirstBaselineOffset() {
    final ArrayList<BoundableRenderable> renderables = this.seqRenderables;
    if (renderables != null) {
      for (final BoundableRenderable r : renderables) {
        if (r instanceof RLine) {
          final RLine line = (RLine) r;
          final int blo = line.getBaselineOffset();
          if (blo > 0) {
            return Integer.valueOf(line.getY() + blo);
          } else if (line.getHeight() > 0) {
            final RenderState lineRs = line.getModelNode() == null ? null : line.getModelNode().getRenderState();
            final int strutAscent;
            if (lineRs != null) {
              final FontMetrics fm = lineRs.getFontMetrics();
              strutAscent = Math.min(line.getHeight(), fm.getAscent() + fm.getLeading());
            } else {
              strutAscent = line.getHeight();
            }
            return Integer.valueOf(line.getY() + strutAscent);
          }
        } else if (r instanceof BaseElementRenderable) {
          final Integer childBl = ((BaseElementRenderable) r).getFlexFirstBaselineOffset();
          if (childBl != null) {
            return Integer.valueOf(r.getY() + childBl.intValue());
          }
        }
      }
    }
    return null;
  }

  // ----------------------------------------------------------------

  public RenderableSpot getLowestRenderableSpot(final int x, final int y) {
    final BoundableRenderable br = this.getRenderable(new Point(x, y));
    if (br != null) {
      return br.getLowestRenderableSpot(x - br.getX(), y - br.getY());
    } else {
      return new RenderableSpot(this, x, y);
    }
  }

  @Override
  public RenderableSpot hitTest(final int x, final int y) {
    return this.hitTestInViewport(x, y, true, x + this.getVisualX(), y + this.getVisualY());
  }

  RenderableSpot hitTestInViewport(final int vpX, final int vpY, final boolean allowClippedContent,
      final int blockX, final int blockY) {
    final SortedSet<PositionedRenderable> others = this.positioned.getSet();
    final int size = others == null ? 0 : others.size();
    final PositionedRenderable[] otherArray = size == 0 ? null : others.toArray(PositionedRenderable.EMPTY_ARRAY);
    final ArrayList<BoundableRenderable> sr = this.seqRenderables;
    int index = size - 1;

    // 1. Positioned renderables with z-index >= 0 (including explicit z-index >= 0,
    // z-index: auto, and positioned floats; reverse paint order).
    if (otherArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = otherArray[index];
        if (!pr.isNonPositionedFloat() && (pr.renderable.getZIndex() < 0)) {
          break;
        }
        if (pr.isNonPositionedFloat()) {
          continue;
        }
        final RenderableSpot spot = hitTestPositioned(pr, vpX, vpY, allowClippedContent, blockX, blockY);
        if (spot != null) {
          return spot;
        }
      }
    }

    if (allowClippedContent) {
      // 2a. Inline lines / text (top-first: reverse order).
      if (sr != null) {
        for (int i = sr.size() - 1; i >= 0; i--) {
          final BoundableRenderable br = sr.get(i);
          if ((br instanceof RLine) && !br.isDelegated() && br.contains(vpX, vpY)) {
            final RenderableSpot spot = br.hitTest(vpX - br.getVisualX(), vpY - br.getVisualY());
            if (spot != null) {
              return spot;
            }
          }
        }
      }

      // 2b. Non-positioned floats (top-first: reverse order).
      if (otherArray != null) {
        for (int f = size - 1; f > index; f--) {
          final PositionedRenderable pr = otherArray[f];
          if (!pr.isNonPositionedFloat()) {
            continue;
          }
          final RenderableSpot spot = hitTestPositioned(pr, vpX, vpY, allowClippedContent, blockX, blockY);
          if (spot != null) {
            return spot;
          }
        }
      }

      // 2c. Non-inline (block) in-flow sequential renderables (top-first: reverse order).
      if (sr != null) {
        for (int i = sr.size() - 1; i >= 0; i--) {
          final BoundableRenderable br = sr.get(i);
          if (!(br instanceof RLine) && !br.isDelegated() && br.contains(vpX, vpY)) {
            final RenderableSpot spot = br.hitTest(vpX - br.getVisualX(), vpY - br.getVisualY());
            if (spot != null) {
              return spot;
            }
          }
        }
      }
    }

    // 3. Positioned renderables with z-index < 0 (top-first: reverse order).
    if (otherArray != null) {
      for (; index >= 0; index--) {
        final PositionedRenderable pr = otherArray[index];
        final RenderableSpot spot = hitTestPositioned(pr, vpX, vpY, allowClippedContent, blockX, blockY);
        if (spot != null) {
          return spot;
        }
      }
    }

    return null;
  }

  private static RenderableSpot hitTestPositioned(final PositionedRenderable pr, final int vpX, final int vpY,
      final boolean allowClippedContent, final int blockX, final int blockY) {
    if (pr.isDelegated() || (!allowClippedContent && !pr.isFixed())) {
      return null;
    }
    final int px = pr.isFixed() ? blockX : vpX;
    final int py = pr.isFixed() ? blockY : vpY;
    return PositionedRenderables.findChildSpot(pr, px, py, true);
  }

  public void paint(final Graphics gIn) {
    final boolean translationRequired = (x | y) != 0;
    final Graphics g = translationRequired ? gIn.create() : gIn;
    if (translationRequired) {
      g.translate(x, y);
    }
    try {
      final Rectangle clipBounds = g.getClipBounds();
      final Iterator<Renderable> i = this.getRenderables(clipBounds);
      if (i != null) {
        while (i.hasNext()) {
          final Renderable robj = i.next();
          if (robj instanceof BoundableRenderable) {
            final BoundableRenderable renderable = (BoundableRenderable) robj;
            if (!renderable.isDelegated()) {
              renderable.paintTranslated(g);
            }
          } else {
            final Graphics selectedG = robj.isFixed() ? gIn : g;

            if (getModelNode() instanceof HTMLDocument) {
              Renderable htmlRenderable = RenderUtils.findHtmlRenderable(this);
              if (htmlRenderable instanceof PositionedRenderable) {
                final PositionedRenderable htmlPR = (PositionedRenderable) htmlRenderable;
                htmlRenderable = htmlPR.renderable;
              }
              if (htmlRenderable instanceof RBlock) {
                final RBlock htmlBlock = (RBlock) htmlRenderable;
                if (htmlBlock.hasHScrollBar || htmlBlock.hasVScrollBar) {
                  final int clipW = Math.max(0, htmlBlock.getWidth() - (htmlBlock.hasVScrollBar ? RBlock.SCROLL_BAR_THICKNESS : 0));
                  final int clipH = Math.max(0, htmlBlock.getHeight() - (htmlBlock.hasHScrollBar ? RBlock.SCROLL_BAR_THICKNESS : 0));
                  final Graphics clippedG = selectedG.create(0, 0, clipW, clipH);
                  try {
                    robj.paint(clippedG);
                  } finally {
                    clippedG.dispose();
                  }
                } else {
                  robj.paint(selectedG);
                }
              } else {
                robj.paint(selectedG);
              }
            } else {
              robj.paint(selectedG);
            }
          }
        }
      }
    } finally {
      if (translationRequired) {
        g.dispose();
      }
    }
  }

  // ----------------------------------------------------------------

  private static class NopLayout implements MarkupLayout {
    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
    }
  }

  private static class NoScriptLayout implements MarkupLayout {
    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final UserAgentContext ucontext = bodyLayout.userAgentContext;
      if (!ucontext.isScriptingEnabled()) {
        bodyLayout.layoutMarkup(markupElement);
      } else {
        // NOP
      }
    }
  }

  private static class BrLayout implements MarkupLayout {
    /*
     * (non-Javadoc)
     *
     * @see
     * org.xamjwg.html.renderer.MarkupLayout#layoutMarkup(java.awt.Container,
     * java.awt.Insets, org.xamjwg.html.domimpl.HTMLElementImpl)
     */
    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final String clear = markupElement.getAttribute("clear");
      bodyLayout.addLineBreak(markupElement, LineBreak.getBreakType(clear));
    }
  }

  private static class HrLayout implements MarkupLayout {
    /*
     * (non-Javadoc)
     *
     * @see
     * org.xamjwg.html.renderer.MarkupLayout#layoutMarkup(java.awt.Container,
     * java.awt.Insets, org.xamjwg.html.domimpl.HTMLElementImpl)
     */
    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      bodyLayout.layoutHr(markupElement);
    }
  }

  private static class ObjectLayout extends CommonWidgetLayout {
    private final boolean tryToRenderContent;

    /**
     * @param tryToRenderContent
     *          If the object is unknown, content is rendered as HTML.
     * @param usesAlignAttribute
     */
    public ObjectLayout(final boolean tryToRenderContent, final boolean usesAlignAttribute) {
      super(ADD_INLINE, usesAlignAttribute);
      this.tryToRenderContent = tryToRenderContent;
    }

    /**
     * Must use this ThreadLocal because an ObjectLayout instance is shared
     * across renderers.
     */
    private final ThreadLocal<HtmlObject> htmlObject = new ThreadLocal<>();

    @Override
    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final HtmlObject ho = bodyLayout.rendererContext.getHtmlObject(markupElement);
      if ((ho == null) && this.tryToRenderContent) {
        // Don't know what to do with it - render contents.
        bodyLayout.layoutMarkup(markupElement);
      } else if (ho != null) {
        this.htmlObject.set(ho);
        super.layoutMarkup(bodyLayout, markupElement);
      }
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final HtmlObject ho = this.htmlObject.get();
      final UIControl uiControl = new UIControlWrapper(ho);
      final RUIControl ruiControl = new RUIControl(markupElement, uiControl, bodyLayout.effectiveContainer(), bodyLayout.frameContext,
          bodyLayout.userAgentContext);
      return ruiControl;
    }
  }

  static boolean isNonRenderedTag(final String upperTagName, final UserAgentContext ucontext) {
    if ("SCRIPT".equals(upperTagName) || "HEAD".equals(upperTagName) || "TITLE".equals(upperTagName)
        || "META".equals(upperTagName) || "STYLE".equals(upperTagName) || "LINK".equals(upperTagName)) {
      return true;
    }
    if ("NOSCRIPT".equals(upperTagName)) {
      return ucontext != null && ucontext.isScriptingEnabled();
    }
    return false;
  }

  static boolean isReplacedWidgetTag(final String upperTagName) {
    return "IMG".equals(upperTagName) || "INPUT".equals(upperTagName) || "TEXTAREA".equals(upperTagName)
        || "SELECT".equals(upperTagName) || "HR".equals(upperTagName) || "OBJECT".equals(upperTagName)
        || "APPLET".equals(upperTagName) || "EMBED".equals(upperTagName) || "IFRAME".equals(upperTagName)
        || "CANVAS".equals(upperTagName) || "SVG".equals(upperTagName);
  }

  static RElement createWidgetRenderable(final HTMLElementImpl element, final RenderableContainer container,
      final UserAgentContext ucontext, final HtmlRendererContext rcontext, final FrameContext frameContext) {
    final String upperTag = element.getNodeName().toUpperCase();
    if ("IMG".equals(upperTag)) {
      return new RImgControl(element, new ImgControl((HTMLImageElementImpl) element), container, frameContext, ucontext);
    } else if ("CANVAS".equals(upperTag)) {
      return new RUIControl(element, new CanvasLayout.CanvasControl((HTMLCanvasElementImpl) element), container, frameContext, ucontext);
    } else if ("SVG".equals(upperTag) && (element instanceof HTMLSvgElementImpl)) {
      return new RSvgControl(element, new SvgControl((HTMLSvgElementImpl) element), container, frameContext, ucontext);
    } else if ("INPUT".equals(upperTag)) {
      final HTMLBaseInputElement bie = (HTMLBaseInputElement) element;
      final BaseInputControl uiControl = createInputControl(bie);
      if (uiControl == null) {
        return null;
      }
      bie.setInputContext(uiControl);
      return new RUIControl(element, uiControl, container, frameContext, ucontext);
    } else if ("SELECT".equals(upperTag)) {
      final HTMLBaseInputElement bie = (HTMLBaseInputElement) element;
      final BaseInputControl uiControl = new InputSelectControl(bie);
      bie.setInputContext(uiControl);
      return new RUIControl(element, uiControl, container, frameContext, ucontext);
    } else if ("TEXTAREA".equals(upperTag)) {
      final HTMLBaseInputElement bie = (HTMLBaseInputElement) element;
      final BaseInputControl control = new InputTextAreaControl(bie);
      bie.setInputContext(control);
      return new RUIControl(element, control, container, frameContext, ucontext);
    } else if ("IFRAME".equals(upperTag)) {
      final BrowserFrame frame = rcontext.createBrowserFrame();
      ((HTMLIFrameElementImpl) element).setBrowserFrame(frame);
      final UIControl control = new BrowserFrameUIControl(element, frame);
      return new RUIControl(element, control, container, frameContext, ucontext);
    } else if ("HR".equals(upperTag)) {
      return new RUIControl(element, new HrControl(element), container, frameContext, ucontext);
    } else if ("OBJECT".equals(upperTag) || "APPLET".equals(upperTag) || "EMBED".equals(upperTag)) {
      final HtmlObject ho = rcontext.getHtmlObject(element);
      return ho == null ? null : new RUIControl(element, new UIControlWrapper(ho), container, frameContext, ucontext);
    }
    return null;
  }

  private static class ImgLayout extends CommonWidgetLayout {
    public ImgLayout() {
      super(ADD_INLINE, true);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      return createWidgetRenderable(markupElement, bodyLayout.effectiveContainer(), bodyLayout.userAgentContext,
          bodyLayout.rendererContext, bodyLayout.frameContext);
    }
  }

  private static class SvgLayout extends CommonWidgetLayout {
    public SvgLayout() {
      super(ADD_INLINE, false);
    }

    @Override
    protected int getDefaultMethod(final HTMLElementImpl markupElement) {
      return (markupElement.getParentNode() instanceof org.w3c.dom.Document)
          ? ADD_AS_BLOCK
          : super.getDefaultMethod(markupElement);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      return createWidgetRenderable(markupElement, bodyLayout.effectiveContainer(), bodyLayout.userAgentContext,
          bodyLayout.rendererContext, bodyLayout.frameContext);
    }
  }

  private static class CanvasLayout extends CommonWidgetLayout {
    public CanvasLayout() {
      super(ADD_INLINE, false);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final HTMLCanvasElementImpl canvasImpl = (HTMLCanvasElementImpl) markupElement;
      return new RUIControl(markupElement, new CanvasControl(canvasImpl), bodyLayout.effectiveContainer(), bodyLayout.frameContext, bodyLayout.userAgentContext);
    }

    static class CanvasControl extends BaseControl {
      private static final long serialVersionUID = -3487994653091311061L;
      private final HTMLCanvasElementImpl canvasNode;

      public CanvasControl(HTMLCanvasElementImpl canvasNode) {
        super(canvasNode);
        this.canvasNode = canvasNode;
      }

      public void paintComponent(final Graphics g) {
        canvasNode.paintComponent(g);
      }

      @Override
      public void setBounds(int x, int y, int width, int height) {
        super.setBounds(x, y, width, height);
        final Insets insets = ruicontrol.getInsetsMarginPadding();
        canvasNode.setBounds(insets.left, insets.top, width - (insets.left + insets.right), height - (insets.top + insets.bottom));
      }

    }
  }

  private static class InputLayout2 extends CommonWidgetLayout {
    public InputLayout2() {
      super(ADD_INLINE, true);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final HTMLBaseInputElement bie = (HTMLBaseInputElement) markupElement;
      final BaseInputControl uiControl = createInputControl(bie);
      if (uiControl == null) {
        return null;
      }
      bie.setInputContext(uiControl);
      return new RUIControl(markupElement, uiControl, bodyLayout.effectiveContainer(), bodyLayout.frameContext, bodyLayout.userAgentContext);
    }
  }

  private static class SelectLayout extends CommonWidgetLayout {
    public SelectLayout() {
      super(ADD_INLINE, true);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final HTMLBaseInputElement bie = (HTMLBaseInputElement) markupElement;
      final BaseInputControl uiControl = new InputSelectControl(bie);
      bie.setInputContext(uiControl);
      return new RUIControl(markupElement, uiControl, bodyLayout.effectiveContainer(), bodyLayout.frameContext, bodyLayout.userAgentContext);
    }
  }

  private static class TextAreaLayout2 extends CommonWidgetLayout {
    public TextAreaLayout2() {
      super(ADD_INLINE, true);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final HTMLBaseInputElement bie = (HTMLBaseInputElement) markupElement;
      final BaseInputControl control = new InputTextAreaControl(bie);
      bie.setInputContext(control);
      return new RUIControl(markupElement, control, bodyLayout.effectiveContainer(), bodyLayout.frameContext, bodyLayout.userAgentContext);
    }
  }

  private static class IFrameLayout extends CommonWidgetLayout {
    public IFrameLayout() {
      super(ADD_INLINE, true);
    }

    @Override
    protected RElement createRenderable(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final BrowserFrame frame = bodyLayout.rendererContext.createBrowserFrame();
      ((HTMLIFrameElementImpl) markupElement).setBrowserFrame(frame);
      final UIControl control = new BrowserFrameUIControl(markupElement, frame);
      return new RUIControl(markupElement, control, bodyLayout.effectiveContainer(), bodyLayout.frameContext, bodyLayout.userAgentContext);
    }
  }

  // ------------------------------------------------------------------------

  /**
   * This is layout common to elements that render themselves, except RBlock,
   * RTable and RList.
   */
  private static abstract class CommonWidgetLayout implements MarkupLayout {
    protected static final int ADD_INLINE = 0;
    protected static final int ADD_AS_BLOCK = 1;
    protected static final int ADD_INLINE_BLOCK = 2;
    private final int method;
    private final boolean useAlignAttribute;

    public CommonWidgetLayout(final int method, final boolean usesAlignAttribute) {
      this.method = method;
      this.useAlignAttribute = usesAlignAttribute;
    }

    protected int getDefaultMethod(final HTMLElementImpl markupElement) {
      return this.method;
    }

    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final JStyleProperties style = markupElement.getCurrentStyle();
      int currMethod = this.getDefaultMethod(markupElement);
      {
        final String display = style.getDisplay();
        if (display != null) {
          if ("none".equalsIgnoreCase(display)) {
            // For hidden iframes: GH-140
            // return;
            if (!"iframe".equalsIgnoreCase(markupElement.getNodeName())) {
              return;
            }
          } else if ("block".equalsIgnoreCase(display) || "flow-root".equalsIgnoreCase(display)) {
            currMethod = ADD_AS_BLOCK;
          } else if ("inline".equalsIgnoreCase(display)) {
            currMethod = ADD_INLINE;
          } else if ("inline-block".equalsIgnoreCase(display)) {
            currMethod = ADD_INLINE_BLOCK;
          }
        }
      }
      final RenderableContainer effContainer = bodyLayout.effectiveContainer();
      final UINode node = markupElement.getUINode();
      RElement renderable = null;
      if (!(node instanceof RElement) || (node instanceof RPositionedInline)
          || ((node instanceof BaseElementRenderable) && (((BaseElementRenderable) node).getParentContainer() != effContainer))) {
        renderable = this.createRenderable(bodyLayout, markupElement);
        if (renderable == null) {
          if (logger.isLoggable(Level.INFO)) {
            logger.info("layoutMarkup(): Don't know how to render " + markupElement + ".");
          }
          return;
        }
        markupElement.setUINode(renderable);
      } else {
        renderable = (RElement) node;
      }
      renderable.setOriginalParent(bodyLayout);
      switch (currMethod) {
      case ADD_INLINE:
      case ADD_INLINE_BLOCK:
        bodyLayout.addRenderableToLineCheckStyle(renderable, markupElement, this.useAlignAttribute);
        break;
      case ADD_AS_BLOCK:
        bodyLayout.positionRElement(markupElement, renderable, this.useAlignAttribute, true, false);
        break;
      }
    }

    protected abstract RElement createRenderable(RBlockViewport bodyLayout, HTMLElementImpl markupElement);
  }

  static int blockifyDisplay(final int display) {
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

  private static final class CommonLayout implements MarkupLayout {
    public CommonLayout() {
    }

    public void layoutMarkup(final RBlockViewport bodyLayout, final HTMLElementImpl markupElement) {
      final RenderState rs = markupElement.getRenderState();
      int display = rs.getDisplay();
      if (display != RenderState.DISPLAY_NONE) {
        final int position = rs.getPosition();
        if ((position == RenderState.POSITION_ABSOLUTE) || (position == RenderState.POSITION_FIXED)
            || (rs.getFloat() != RenderState.FLOAT_NONE)) {
          display = blockifyDisplay(display);
        }
      }
      switch (display) {
      case RenderState.DISPLAY_TABLE_COLUMN:
      case RenderState.DISPLAY_TABLE_COLUMN_GROUP:
      case RenderState.DISPLAY_NONE:
        // skip it completely.
        final UINode node = markupElement.getUINode();
        if (node instanceof BaseBoundableRenderable) {
          // This is necessary so that if the element is made
          // visible again, it can be invalidated.
          ((BaseBoundableRenderable) node).markLayoutValid();
        }
        break;
      case RenderState.DISPLAY_BLOCK:
      case RenderState.DISPLAY_FLOW_ROOT:
        //TODO refer issue #87
        final String tagName = markupElement.getTagName();
        if ("UL".equalsIgnoreCase(tagName) || "OL".equalsIgnoreCase(tagName)) {
          bodyLayout.layoutList(markupElement);
        } else {
          bodyLayout.layoutRBlock(markupElement);
        }
        break;
      case RenderState.DISPLAY_LIST_ITEM:
        bodyLayout.layoutListItem(markupElement);
        break;
      case RenderState.DISPLAY_TABLE_CAPTION:
        bodyLayout.layoutRBlock(markupElement);
        break;
      case RenderState.DISPLAY_TABLE:
        bodyLayout.layoutRTable(markupElement);
        break;
      case RenderState.DISPLAY_INLINE_TABLE:
        bodyLayout.layoutRInlineBlock(markupElement);
        break;
      case RenderState.DISPLAY_INLINE_BLOCK:
        bodyLayout.layoutRInlineBlock(markupElement);
        break;
      case RenderState.DISPLAY_FLEX:
        bodyLayout.layoutRFlex(markupElement);
        break;
      case RenderState.DISPLAY_INLINE_FLEX:
        bodyLayout.layoutRInlineBlock(markupElement);
        break;
      default:
        // Assume INLINE
        bodyLayout.layoutMarkup(markupElement);
        break;
      }
    }
  }

  public boolean isContainedByNode() {
    return false;
  }

  private void layoutRInlineBlock(final HTMLElementImpl markupElement) {
    final RenderableContainer effContainer = this.effectiveContainer();
    final UINode uINode = markupElement.getUINode();
    RInlineBlock inlineBlock = null;
    if ((uINode instanceof RInlineBlock) && (((RInlineBlock) uINode).getParentContainer() == effContainer)) {
      inlineBlock = (RInlineBlock) uINode;
    } else {
      final RInlineBlock newInlineBlock = new RInlineBlock(effContainer, markupElement, userAgentContext, rendererContext, frameContext);
      markupElement.setUINode(newInlineBlock);
      inlineBlock = newInlineBlock;
    }
    bubbleUpIfRelative(markupElement, inlineBlock);
    inlineBlock.doLayout(availContentWidth, availContentHeight, sizeOnly);
    addRenderableToLine(inlineBlock);
    inlineBlock.setOriginalParent(inlineBlock.getParent());
  }

  @Override
  public String toString() {
    return "RBlockViewport[node=" + this.modelNode + "]";
  }

  // /**
  // * Performs layout adjustment step.
  // * @param desiredWidth The desired viewport width, including padding.
  // * @param desiredHeight The desired viewport height, including padding.
  // * @param paddingInsets The padding insets.
  // * @param floatBounds The starting float bounds, including floats
  // * in ancestors.
  // */
  // public void adjust(int desiredWidth, int desiredHeight, Insets
  // paddingInsets, FloatingBounds floatBounds) {
  // // Initializations
  // this.paddingInsets = paddingInsets;
  // this.desiredHeight = desiredHeight;
  // this.desiredWidth = desiredWidth;
  // this.floatBounds = floatBounds;
  //
  // int availw = desiredWidth - paddingInsets.left - paddingInsets.right;
  // if(availw < 0) {
  // availw = 0;
  // }
  // int availh = desiredHeight - paddingInsets.top - paddingInsets.bottom;
  // if(availh < 0) {
  // availh = 0;
  // }
  // this.availContentWidth = availw;
  // this.availContentHeight = availh;
  //
  // // maxX and maxY should not be reset by layoutPass.
  // this.maxX = paddingInsets.left;
  // this.maxY = paddingInsets.top;
  //
  // // Keep copy of old sequential renderables,
  // // and clear the list.
  // ArrayList oldSeqRenderables = this.seqRenderables;
  // this.seqRenderables = null;
  //
  // // Clear current line
  // this.currentLine = null;
  //
  // // Reprocess all sequential renderables
  // if(oldSeqRenderables != null) {
  // Iterator i = oldSeqRenderables.iterator();
  // while(i.hasNext()) {
  // Renderable r = (Renderable) i.next();
  // this.reprocessSeqRenderable(r);
  // }
  // }
  //
  // RLine lastLine = this.currentLine;
  //
  // // This adds any pending floats
  // this.lineDone(this.currentLine);
  //
  // // Calculate maxX and maxY.
  // if(lastLine != null) {
  // Rectangle lastBounds = lastLine.getBounds();
  // int lastTopX = lastBounds.x + lastBounds.width;
  // if(lastTopX > this.maxX) {
  // this.maxX = lastTopX;
  // }
  // int lastTopY = lastBounds.y + lastBounds.height;
  // int maxY = this.maxY;
  // if(lastTopY > maxY) {
  // this.maxY = maxY = lastTopY;
  // }
  // }
  //
  // // Check positioned renderables for maxX and maxY
  // SortedSet posRenderables = this.positioned.getSet();
  // if(posRenderables != null) {
  // Iterator i = posRenderables.iterator();
  // while(i.hasNext()) {
  // PositionedRenderable pr = (PositionedRenderable) i.next();
  // BoundableRenderable br = pr.renderable;
  // if(br.getX() + br.getWidth() > this.maxX) {
  // this.maxX = br.getX() + br.getWidth();
  // }
  // if(br.getY() + br.getHeight() > this.maxY) {
  // this.maxY = br.getY() + br.getHeight();
  // }
  // }
  // }
  //
  // this.width = paddingInsets.right + this.maxX;
  // this.height = paddingInsets.bottom + maxY;
  // }

  // private void reprocessSeqRenderable(Renderable r) {
  // if(r instanceof RLine) {
  // this.reprocessLine((RLine) r);
  // }
  // else if(r instanceof RElement) {
  // this.reprocessElement((RElement) r);
  // }
  // else if(r instanceof RRelative) {
  // this.reprocessRelative((RRelative) r);
  // }
  // else {
  // throw new IllegalStateException("Unexpected Renderable: " + r);
  // }
  // }
  //
  // private void reprocessLine(RLine line) {
  // Iterator renderables = line.getRenderables();
  // if(renderables != null) {
  // while(renderables.hasNext()) {
  // Renderable r = (Renderable) renderables.next();
  // if(this.currentLine == null) {
  // // Must add at this point in case there was a float.
  // this.currentLine = this.addLine(r.getModelNode(), null,
  // this.paddingInsets.top);
  // }
  // if(r instanceof RWord) {
  // RWord word = (RWord) r;
  // this.addWordToLine(word);
  // }
  // else if (r instanceof RFloatInfo) {
  // RFloatInfo oldr = (RFloatInfo) r;
  // // Switch to a float info with registerElement=true.
  // this.scheduleFloat(new RFloatInfo(oldr.getModelNode(),
  // oldr.getRenderable(), oldr.isLeftFloat()));
  // }
  // else if (r instanceof RStyleChanger) {
  // RStyleChanger sc = (RStyleChanger) r;
  // RenderState rs = sc.getModelNode().getRenderState();
  // int whiteSpace = rs == null ? RenderState.WS_NORMAL : rs.getWhiteSpace();
  // boolean isAO = this.currentLine.isAllowOverflow();
  // if(!isAO && whiteSpace == RenderState.WS_NOWRAP) {
  // this.currentLine.setAllowOverflow(true);
  // }
  // else if(isAO && whiteSpace != RenderState.WS_NOWRAP) {
  // this.currentLine.setAllowOverflow(false);
  // }
  // this.addRenderableToLine(r);
  // }
  // else {
  // this.addRenderableToLine(r);
  // }
  // }
  // }
  // LineBreak br = line.getLineBreak();
  // if(br != null) {
  // this.addLineBreak(br.getModelNode(), br.getBreakType());
  // }
  // }
  //
  // private void reprocessElement(RElement element) {
  // RLine line = this.currentLine;
  // this.lineDone(line);
  // boolean isRBlock = element instanceof RBlock;
  // boolean obeysFloats = !isRBlock || !((RBlock) element).isOverflowVisibleY()
  // || !((RBlock) element).isOverflowVisibleY();
  // if(obeysFloats) {
  // if(isRBlock) {
  // RBlock block = (RBlock) element;
  // int newLineY = line == null ? this.paddingInsets.top : line.y +
  // line.height;
  // int leftOffset = this.fetchLeftOffset(newLineY);
  // int rightOffset = this.fetchRightOffset(newLineY);
  // int availContentWidth = this.desiredWidth - leftOffset - rightOffset;
  // block.adjust(availContentWidth, this.availContentHeight, true, false, null,
  // true);
  // // Because a block that obeys margins is also a float limit,
  // // we don't expect exported float bounds.
  // }
  // else if(element instanceof RTable) {
  // RTable table = (RTable) element;
  // int newLineY = line == null ? this.paddingInsets.top : line.y +
  // line.height;
  // int leftOffset = this.fetchLeftOffset(newLineY);
  // int rightOffset = this.fetchRightOffset(newLineY);
  // int availContentWidth = this.desiredWidth - leftOffset - rightOffset;
  // table.adjust(availContentWidth, this.availContentHeight);
  // }
  // }
  // else {
  // RBlock block = (RBlock) element;
  // final FloatingBounds currentFloatBounds = this.floatBounds;
  // FloatingBoundsSource blockFloatBoundsSource = null;
  // if(currentFloatBounds != null) {
  // Insets paddingInsets = this.paddingInsets;
  // final int blockShiftX = paddingInsets.left;
  // final int blockShiftRight = paddingInsets.right;
  // final int blockShiftY = line == null ? paddingInsets.top : line.y +
  // line.height;
  // final int expectedBlockWidth = this.availContentWidth;
  // blockFloatBoundsSource = new FloatingBoundsSource() {
  // public FloatingBounds getChildBlockFloatingBounds(int apparentBlockWidth) {
  // int actualRightShift = blockShiftRight + (expectedBlockWidth -
  // apparentBlockWidth);
  // return new ShiftedFloatingBounds(currentFloatBounds, -blockShiftX,
  // -actualRightShift, -blockShiftY);
  // }
  // };
  // }
  // block.adjust(this.availContentWidth, this.availContentHeight, true, false,
  // blockFloatBoundsSource, true);
  // FloatingBounds blockBounds = block.getExportableFloatingBounds();
  // if(blockBounds != null) {
  // FloatingBounds prevBounds = this.floatBounds;
  // FloatingBounds newBounds;
  // if(prevBounds == null) {
  // newBounds = blockBounds;
  // }
  // else {
  // newBounds = new CombinedFloatingBounds(prevBounds, blockBounds);
  // }
  // if(newBounds.getMaxY() > this.maxY && this.isFloatLimit()) {
  // this.maxY = newBounds.getMaxY();
  // }
  // }
  // }
  // this.addAsSeqBlock(element, obeysFloats, false);
  // }

  // private void reprocessRelative(RRelative relative) {
  // RLine line = this.currentLine;
  // this.lineDone(line);
  // boolean obeysFloats = false;
  // RElement element = relative.getElement();
  // if(element instanceof RBlock) {
  // obeysFloats = false;
  // RBlock block = (RBlock) element;
  // final FloatingBounds currentFloatBounds = this.floatBounds;
  // FloatingBoundsSource blockFloatBoundsSource = null;
  // if(currentFloatBounds != null) {
  // Insets paddingInsets = this.paddingInsets;
  // final int blockShiftX = paddingInsets.left + relative.getXOffset();
  // final int blockShiftRight = paddingInsets.right - relative.getXOffset();
  // final int blockShiftY = (line == null ? paddingInsets.top : line.y +
  // line.height) + relative.getYOffset();
  // final int expectedBlockWidth = this.availContentWidth;
  // blockFloatBoundsSource = new FloatingBoundsSource() {
  // public FloatingBounds getChildBlockFloatingBounds(int apparentBlockWidth) {
  // int actualRightShift = blockShiftRight + (expectedBlockWidth -
  // apparentBlockWidth);
  // return new ShiftedFloatingBounds(currentFloatBounds, -blockShiftX,
  // -actualRightShift, -blockShiftY);
  // }
  // };
  // }
  // block.adjust(this.availContentWidth, this.availContentHeight, true, false,
  // blockFloatBoundsSource, true);
  // relative.assignDimension();
  // FloatingBounds blockBounds = relative.getExportableFloatingBounds();
  // if(blockBounds != null) {
  // FloatingBounds prevBounds = this.floatBounds;
  // FloatingBounds newBounds;
  // if(prevBounds == null) {
  // newBounds = blockBounds;
  // }
  // else {
  // newBounds = new CombinedFloatingBounds(prevBounds, blockBounds);
  // }
  // if(newBounds.getMaxY() > this.maxY && this.isFloatLimit()) {
  // this.maxY = newBounds.getMaxY();
  // }
  // }
  // }
  // else {
  // obeysFloats = true;
  // }
  // this.addAsSeqBlock(relative, obeysFloats, false);
  // }

  private static boolean lineHasContent(final RLine line) {
    if (!line.isEmpty() || (line.getHeight() > 0) || (line.getLineBreak() != null)) {
      return true;
    }
    final Iterator<? extends Renderable> it = line.getRenderables();
    while (it.hasNext()) {
      final Renderable r = it.next();
      if (!(r instanceof RStyleChanger) && !(r instanceof RFloatInfo)) {
        return true;
      }
    }
    return false;
  }

  boolean canCollapseThrough() {
    final ArrayList<@NonNull BoundableRenderable> sr = this.seqRenderables;
    if (sr != null) {
      for (int i = 0; i < sr.size(); i++) {
        final BoundableRenderable br = sr.get(i);
        if (br instanceof RLine) {
          if (lineHasContent((RLine) br)) {
            return false;
          }
        } else if (br instanceof RBlock) {
          if (!((RBlock) br).canCollapseThrough()) {
            return false;
          }
        } else {
          return false;
        }
      }
    }
    return true;
  }

  private void scheduleFloat(final RFloatInfo floatInfo) {
    final RLine line = this.currentLine;
    if (line == null) {
      final int y = this.paddingInsets.top;
      this.placeFloat(floatInfo.getRenderable(), y, floatInfo.isLeftFloat());
    } else if (line.getWidth() == 0) {
      final int y = line.getY() + this.trailingCollapsedBottomMargin;
      this.placeFloat(floatInfo.getRenderable(), y, floatInfo.isLeftFloat());
      final int leftOffset = this.fetchLeftOffset(y);
      final int rightOffset = this.fetchRightOffset(y);
      line.changeLimits(leftOffset, this.desiredWidth - leftOffset - rightOffset);
    } else {
      // These pending floats are positioned when
      // lineDone() is called.
      Collection<RFloatInfo> c = this.pendingFloats;
      if (c == null) {
        c = new LinkedList<>();
        this.pendingFloats = c;
      }
      c.add(floatInfo);
    }
  }

  private Collection<RFloatInfo> pendingFloats = null;

  private void lineDone(final RLine line) {
    final Collection<RFloatInfo> pfs = this.pendingFloats;
    if (pfs != null) {
      this.pendingFloats = null;
      final Iterator<RFloatInfo> i = pfs.iterator();
      int yAfterLine = 0;
      boolean yComputed = false;
      while (i.hasNext()) {
        final RFloatInfo pf = i.next();
        if (!yComputed) {
          yAfterLine = line == null ? this.paddingInsets.top : (line.checkFit(pf.getRenderable()) ? line.y : line.y + line.height);
          yComputed = true;
        }
        this.placeFloat(pf.getRenderable(), yAfterLine, pf.isLeftFloat());
      }
    }
  }

  private void addExportableFloat(final RElement element, final boolean leftFloat, final int origX, final int origY, final boolean pendingPlacement) {
    ArrayList<ExportableFloat> ep = this.exportableFloats;
    if (ep == null) {
      ep = new ArrayList<>(1);
      this.exportableFloats = ep;
    }
    ExportableFloat ef = new ExportableFloat(element, leftFloat, origX, origY);
    ef.pendingPlacement = pendingPlacement;
    ep.add(ef);
  }

  private void addFloat(final RElement renderable, final int newX, final int newY, final boolean isDelegated) {
    renderable.setOrigin(newX, newY);
    this.addPositionedRenderable(renderable, true, true, false, isDelegated);
  }

  /**
   *
   * @param element
   * @param y
   *          The desired top position of the float element.
   * @param floatType
   *          -1 (left) or +1 (right)
   */
  private void placeFloat(final RElement element, final int y, final boolean leftFloat) {
    final Insets insets = this.paddingInsets;
    int boxY = y;
    final ModelNode floatNode = element.getModelNode();
    final RenderState floatRs = floatNode == null ? null : floatNode.getRenderState();
    if ((floatRs != null) && (this.floatBounds != null)) {
      final int clear = floatRs.getClear();
      if (clear != LineBreak.NONE) {
        boxY = getFloatClearY(this.floatBounds, clear, boxY);
      }
    }
    int boxWidth = element.getWidth();
    int boxHeight = element.getHeight();
    final int desiredWidth = this.desiredWidth;
    int boxX;
    for (;;) {
      final int leftOffset = this.fetchLeftOffset(boxY);
      final int rightOffset = this.fetchRightOffset(boxY);
      boxX = leftFloat ? leftOffset : desiredWidth - rightOffset - boxWidth;
      if ((leftOffset == insets.left) && (rightOffset == insets.right)) {
        // Probably typical scenario. If it's overflowing to the left,
        // we need to correct.
        if (!leftFloat && (boxX < leftOffset)) {
          boxX = leftOffset;
        }
        break;
      }
      if ((desiredWidth <= 0) || (boxWidth <= (desiredWidth - rightOffset - leftOffset))) {
        // Size is fine.
        break;
      }
      // At this point the float doesn't fit at the current Y position.
      if (element instanceof RBlock) {
        // Try shrinking it.
        final RBlock relement = (RBlock) element;
        if (!relement.hasDeclaredWidth()) {
          final int availableBoxWidth = desiredWidth - rightOffset - leftOffset;
          relement.layout(availableBoxWidth, this.availContentHeight, this.sizeOnly);
          if (relement.getWidth() < boxWidth) {
            if (relement.getWidth() > (desiredWidth - rightOffset - leftOffset)) {
              // Didn't work out. Put it back the way it was.
              relement.layout(this.availContentWidth, this.availContentHeight, this.sizeOnly);
            } else {
              // Retry
              boxWidth = relement.getWidth();
              boxHeight = relement.getHeight();
              continue;
            }
          }
        }
      }
      final FloatingBounds fb = this.floatBounds;
      final int newY = fb == null ? boxY + boxHeight : fb.getFirstClearY(boxY);
      if (newY == boxY) {
        // Possible if prior box has height zero?
        break;
      }
      boxY = newY;
    }
    // Position element
    // element.setOrigin(boxX, boxY);
    // Update float bounds accordingly
    final int offsetFromBorder = leftFloat ? boxX + boxWidth : desiredWidth - boxX;
    this.floatBounds = new FloatingViewportBounds(this.floatBounds, leftFloat, boxY, offsetFromBorder, boxHeight);
    // Add element to collection
    final boolean isFloatLimit = this.isFloatLimit();

    boolean placementPending = true;
    final boolean isFloatPositioned = isRelativeOrSticky(element.getModelNode());
    if (isFloatPositioned || (getPosition(modelNode) != RenderState.POSITION_STATIC)) {
      addFloat(element, boxX, boxY, isFloatPositioned);
      placementPending = false;
    }

    if (isFloatLimit) {
      // System.out.println("Created float as renderable in " + this);
      // System.out.println("  r: " + element);
      if (placementPending) {
        addFloat(element, boxX, boxY, false);
      }
    } else {
      this.addExportableFloat(element, leftFloat, boxX, boxY, placementPending);
    }
    // Adjust maxX based on float.
    if ((boxX + boxWidth) > this.maxX) {
      this.maxX = boxX + boxWidth;
    }
    // Adjust maxY based on float, but only if this viewport is the float limit.
    if (isFloatLimit) {
      if ((boxY + boxHeight) > this.maxY) {
        this.maxY = boxY + boxHeight;
      }
    }
  }

  private Boolean isFloatLimit = null;

  private boolean isFloatLimit() {
    Boolean fl = this.isFloatLimit;
    if (fl == null) {
      fl = this.isFloatLimitImpl();
      this.isFloatLimit = fl;
    }
    return fl.booleanValue();
  }

  private static boolean establishesBFC(final HTMLElementImpl element) {
    if (element instanceof HTMLHtmlElement) {
      return true;
    }
    final RenderState rs = element.getRenderState();
    if (rs == null) {
      return false;
    }
    final int position = rs.getPosition();
    if ((position == RenderState.POSITION_ABSOLUTE) || (position == RenderState.POSITION_FIXED)) {
      return true;
    }
    if (rs.getFloat() != RenderState.FLOAT_NONE) {
      return true;
    }
    final int display = rs.getDisplay();
    if ((display == RenderState.DISPLAY_FLOW_ROOT)
        || (display == RenderState.DISPLAY_INLINE_BLOCK)
        || (display == RenderState.DISPLAY_TABLE)
        || (display == RenderState.DISPLAY_INLINE_TABLE)
        || (display == RenderState.DISPLAY_TABLE_CELL)
        || (display == RenderState.DISPLAY_TABLE_CAPTION)
        || (display == RenderState.DISPLAY_FLEX)
        || (display == RenderState.DISPLAY_INLINE_FLEX)) {
      return true;
    }
    return !isOverflowVisibleOrNone(rs);
  }

  private Boolean isFloatLimitImpl() {
    final Object parent = this.getOriginalOrCurrentParent();
    if (!(parent instanceof RBlock)) {
      return Boolean.TRUE;
    }
    final RBlock blockParent = (RBlock) parent;
    final RenderableContainer parentContainer = blockParent.getParentContainer();
    if ((blockParent instanceof RAbstractCell)
        || (parentContainer instanceof RFlex)
        || (parentContainer instanceof RInlineBlock)) {
      return Boolean.TRUE;
    }
    final Object grandParent = blockParent.getOriginalOrCurrentParent();
    if (!(grandParent instanceof RBlockViewport)) {
      // Could be contained in a table, or it could
      // be a list item, for example.
      return Boolean.TRUE;
    }
    final ModelNode node = this.modelNode;
    if (!(node instanceof HTMLElementImpl)) {
      // Can only be a document here.
      return Boolean.TRUE;
    }
    return Boolean.valueOf(establishesBFC((HTMLElementImpl) node));
  }

  // /**
  // * Gets FloatingBounds from this viewport that should
  // * be considered by an ancestor block.
  // */
  // public FloatingBounds getExportableFloatingBounds() {
  // FloatingBounds floatBounds = this.floatBounds;
  // if(floatBounds == null) {
  // return null;
  // }
  // if(this.isFloatLimit()) {
  // return null;
  // }
  // int maxY = floatBounds.getMaxY();
  // if(maxY > this.height) {
  // return floatBounds;
  // }
  // return null;
  // }

  public FloatingInfo getExportableFloatingInfo() {
    final ArrayList<ExportableFloat> ef = this.exportableFloats;
    if (ef == null) {
      return null;
    }
    final ExportableFloat[] floats = ef.toArray(ExportableFloat.EMPTY_ARRAY);
    return new FloatingInfo(0, 0, floats);
  }

  private void importFloatingInfo(final FloatingInfo floatingInfo, final BoundableRenderable block) {
    final int shiftX = floatingInfo.shiftX + block.getX();
    final int shiftY = floatingInfo.shiftY + block.getY();
    final ExportableFloat[] floats = floatingInfo.floats;
    final int length = floats.length;
    for (int i = 0; i < length; i++) {
      final ExportableFloat ef = floats[i];
      this.importFloat(ef, shiftX, shiftY);
    }
  }

  private void importFloat(final ExportableFloat ef, final int shiftX, final int shiftY) {
    final RElement renderable = ef.element;
    final int newX = ef.origX + shiftX;
    final int newY = ef.origY + shiftY;
    // final int newX = ef.origX;
    // final int newY = ef.origY;
    // renderable.setOrigin(ef.origX + ef.visualX, ef.origY + ef.visualY);
    final FloatingBounds prevBounds = this.floatBounds;
    int offsetFromBorder;
    final boolean leftFloat = ef.leftFloat;
    if (leftFloat) {
      offsetFromBorder = newX + renderable.getWidth();
    } else {
      offsetFromBorder = this.desiredWidth - newX;
    }
    this.floatBounds = new FloatingViewportBounds(prevBounds, leftFloat, newY, offsetFromBorder, renderable.getHeight());

    boolean pending = ef.pendingPlacement;
    if (pending && getPosition(modelNode) != RenderState.POSITION_STATIC) {
      // System.out.println("Adding float as renderable to " + this);
      addFloat(renderable, newX, newY, false);
      pending = false;
    }

    if (this.isFloatLimit()) {
      // this.addPositionedRenderable(renderable, true, true, false);
      if (pending) {
        // System.out.println("  r: " + renderable);
        addFloat(renderable, newX, newY, false);
        pending = false;
      }
      if ((newY + renderable.getHeight()) > this.maxY) {
        this.maxY = newY + renderable.getHeight();
      }
    } else {
      this.addExportableFloat(renderable, leftFloat, newX, newY, pending);
    }
  }

  private void finalizePositionedInlines() {
    final ArrayList<RPositionedInline> inlines = this.positionedInlines;
    if ((inlines == null) || inlines.isEmpty()) {
      return;
    }
    final java.util.IdentityHashMap<ModelNode, RPositionedInline> inlineMap = new java.util.IdentityHashMap<>(inlines.size() * 2);
    for (final RPositionedInline inlineBox : inlines) {
      inlineMap.put(inlineBox.getModelNode(), inlineBox);
    }

    final ArrayList<@NonNull BoundableRenderable> sr = this.seqRenderables;
    if (sr != null) {
      for (final BoundableRenderable seq : sr) {
        if (seq instanceof RLine) {
          final RLine line = (RLine) seq;
          final int lineX = line.getX();
          final int lineY = line.getY();
          final Iterator<@NonNull Renderable> li = line.getRenderables(false);
          while (li.hasNext()) {
            final Renderable r = li.next();
            if (!(r instanceof BoundableRenderable)) {
              continue;
            }
            final BoundableRenderable item = (BoundableRenderable) r;
            final int minX = lineX + item.getX();
            final int minY = lineY + item.getY();
            final int maxX = minX + item.getWidth();
            final int maxY = minY + item.getHeight();
            final RPositionedInline innermost = this.recordInlineAncestorBounds(
                item.getModelNode(), inlineMap, minX, minY, maxX, maxY);
            if ((innermost != null) && !item.isDelegated()) {
              innermost.addFragment(line, item);
              item.setDelegator(innermost);
            }
          }
        } else {
          final int minX = seq.getX();
          final int minY = seq.getY();
          final int maxX = minX + seq.getWidth();
          final int maxY = minY + seq.getHeight();
          final RPositionedInline innermost = this.recordInlineAncestorBounds(
              seq.getModelNode(), inlineMap, minX, minY, maxX, maxY);
          if ((innermost != null) && !seq.isDelegated()) {
            innermost.addFragment(null, seq);
            seq.setDelegator(innermost);
          }
        }
      }
    }

    for (int i = 0; i < inlines.size(); i++) {
      final RPositionedInline inlineBox = inlines.get(i);
      final ModelNode mn = inlineBox.getModelNode();
      final RenderState rs = mn != null ? mn.getRenderState() : null;
      inlineBox.finalizeBounds(rs);
      inlineBox.computeOffset(rs);
      inlineBox.setOriginalParent(this);
      if (!this.container.createsStackingContext()) {
        this.addPositionedRenderable(inlineBox, false, false, false, true);
        final RenderableContainer sc = getStackingContextAncestor(this.container.getEffectiveParentContainer());
        if ((sc != null) && (sc != this.container)) {
          this.container.addDelayedPair(DelayedPair.forStackingDelegation(this.container, sc, inlineBox));
        }
      } else {
        this.addPositionedRenderable(inlineBox, false, false, false, false);
      }
    }

    for (int i = inlines.size() - 1; i >= 0; i--) {
      inlines.get(i).drainDelayedPairs(this.sizeOnly);
    }

    this.cachedVisualHeight = null;
    this.cachedVisualWidth = null;
  }

  private @Nullable RPositionedInline recordInlineAncestorBounds(final @Nullable ModelNode startNode,
      final java.util.IdentityHashMap<ModelNode, RPositionedInline> inlineMap,
      final int minX, final int minY, final int maxX, final int maxY) {
    RPositionedInline innermost = null;
    ModelNode cur = startNode;
    while ((cur != null) && (cur != this.modelNode)) {
      final RPositionedInline hit = inlineMap.get(cur);
      if (hit != null) {
        if (innermost == null) {
          innermost = hit;
        }
        hit.includeFragmentBounds(minX, minY, maxX, maxY);
      }
      cur = cur.getParentModelNode();
    }
    return innermost;
  }

  public void positionDelayed() {
    this.finalizePositionedInlines();
    if (container instanceof BaseElementRenderable) {
      ((BaseElementRenderable) container).drainDelayedPairsForSelf(pair -> this.importDelayedPair(pair, this.sizeOnly));
      return;
    }
    final Collection<DelayedPair> delayedPairs = container.getDelayedPairs();
    if ((delayedPairs != null) && (delayedPairs.size() > 0)) {
      // Add positioned renderables that belong here
      final Iterator<DelayedPair> i = delayedPairs.iterator();
      while (i.hasNext()) {
        final DelayedPair pair = i.next();
        if (pair.containingBlock == container) {
          this.importDelayedPair(pair, this.sizeOnly);
        }
      }
    }
  }

  private Integer cachedVisualHeight = null;
  private Integer cachedVisualWidth = null;

  @Override
  public int getVisualHeight() {
    if (cachedVisualHeight != null) {
      return cachedVisualHeight;
    }
    double maxY = getHeight();
    final Iterator<? extends Renderable> renderables = getRenderables();
    if (renderables != null) {
      while (renderables.hasNext()) {
        final Renderable r = renderables.next();
        if (r instanceof RenderableContainer) {
          final RenderableContainer rc = (RenderableContainer) r;
          // double rcMaxY = rc.getVisualBounds().getMaxY();
          // final Insets rcInsets = rc.getInsetsMarginBorder(false, false);
          // double rcMaxY = rc.getY() + rc.getVisualHeight() + rcInsets.top + rcInsets.bottom;
          // double rcMaxY = rc.getVisualBounds().getMaxY() + rcInsets.top + rcInsets.bottom;
          double rcMaxY = rc.getVisualBounds().getMaxY(); //  + rcInsets.bottom;
          if (rcMaxY > maxY) {
            maxY = rcMaxY;
          }
        } else if (r instanceof BoundableRenderable) {
          final BoundableRenderable br = (BoundableRenderable) r;
          double brMaxY = br.getVisualBounds().getMaxY();
          if (brMaxY > maxY) {
            maxY = brMaxY;
          }
        } else if (r instanceof PositionedRenderable) {
          final PositionedRenderable pr = (PositionedRenderable) r;
          if (pr.isFixed()) {
            continue;
          }
          Rectangle vb = (pr.renderable instanceof TranslatedRenderable) ? pr.getVisualBounds() : pr.renderable.getVisualBounds();
          if (pr.renderable instanceof TranslatedRenderable) {
            final Rectangle clip = pr.getClipBoundsInParent();
            if (clip != null) {
              vb = vb.intersection(clip);
            }
          }
          if (vb.isEmpty()) {
            continue;
          }
          final double rcMaxY = vb.getMaxY();
          if (rcMaxY > maxY) {
            maxY = rcMaxY;
          }
        } else {
          System.err.println("Unhandled renderable: " + r);
        }
      }
    }
    cachedVisualHeight = (int) maxY;
    return cachedVisualHeight;
  }

  @Override
  public int getVisualWidth() {
    if (cachedVisualWidth != null) {
      return cachedVisualWidth;
    }
    double maxX = getWidth();
    final Iterator<? extends Renderable> renderables = getRenderables();
    if (renderables != null) {
      while (renderables.hasNext()) {
        final Renderable r = renderables.next();
        if (r instanceof RenderableContainer) {
          final RenderableContainer rc = (RenderableContainer) r;
          final double rcMaxX = rc.getVisualBounds().getMaxX();
          if (rcMaxX > maxX) {
            maxX = rcMaxX;
          }
        } else if (r instanceof BoundableRenderable) {
          final BoundableRenderable br = (BoundableRenderable) r;
          final double brMaxX = br.getVisualBounds().getMaxX();
          if (brMaxX > maxX) {
            maxX = brMaxX;
          }
        } else if (r instanceof PositionedRenderable) {
          final PositionedRenderable pr = (PositionedRenderable) r;
          if (pr.isFixed()) {
            continue;
          }
          Rectangle vb = (pr.renderable instanceof TranslatedRenderable) ? pr.getVisualBounds() : pr.renderable.getVisualBounds();
          if (pr.renderable instanceof TranslatedRenderable) {
            final Rectangle clip = pr.getClipBoundsInParent();
            if (clip != null) {
              vb = vb.intersection(clip);
            }
          }
          if (vb.isEmpty()) {
            continue;
          }
          final double rcMaxX = vb.getMaxX();
          if (rcMaxX > maxX) {
            maxX = rcMaxX;
          }
        } else {
          System.err.println("Unhandled renderable: " + r);
          Thread.dumpStack();
        }
      }
    }
    cachedVisualWidth = (int) maxX;
    return cachedVisualWidth;
  }

  @Nullable Integer getLastLineBaseline() {
    final ArrayList<BoundableRenderable> sr = this.seqRenderables;
    if (sr == null) {
      return null;
    }
    for (int i = sr.size() - 1; i >= 0; i--) {
      final BoundableRenderable r = sr.get(i);
      if (r instanceof RLine) {
        final RLine line = (RLine) r;
        if (line.hasLineBoxContent()) {
          return Integer.valueOf(line.getY() + line.getBaselineOffset());
        }
      } else if ((r instanceof RBlock) && !r.isDelegated()) {
        final Integer childBl = ((RBlock) r).getLastLineBaseline();
        if (childBl != null) {
          return Integer.valueOf(r.getY() + childBl.intValue());
        }
      }
    }
    return null;
  }

  @Override
  public Rectangle getClipBounds() {
    final RBlock rb = (RBlock) this.container;
    final Rectangle cb = rb.getClipBounds();
    if (cb == null) {
      return null;
    }
    final Insets insets = rb.getInsetsMarginBorder(rb.hasHScrollBar, rb.hasVScrollBar);
    return new Rectangle(cb.x - insets.left, cb.y - insets.top, cb.width, cb.height);
  }
}
