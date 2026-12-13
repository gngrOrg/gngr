package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.BackgroundInfo;
import org.lobobrowser.test.FakeUserAgentContext;

class BackgroundSizeRenderTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private Collection<DelayedPair> delayedPairs;

    StubRenderableContainer(final int width, final int height) {
      this.width = width;
      this.height = height;
    }

    @Override
    public Component addComponent(final Component component) {
      return component;
    }

    @Override
    public void invalidateLayoutUpTree() {
    }

    @Override
    public void repaint(final int x, final int y, final int width, final int height) {
    }

    @Override
    public void relayout() {
    }

    @Override
    public void updateAllWidgetBounds() {
    }

    @Override
    public Color getPaintedBackgroundColor() {
      return null;
    }

    @Override
    public Point getGUIPoint(final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public void focus() {
    }

    @Override
    public void addDelayedPair(final DelayedPair pair) {
      if (this.delayedPairs == null) {
        this.delayedPairs = new ArrayList<>();
      }
      this.delayedPairs.add(pair);
    }

    @Override
    public Collection<DelayedPair> getDelayedPairs() {
      return this.delayedPairs;
    }

    @Override
    public RenderableContainer getParentContainer() {
      return null;
    }

    @Override
    public void clearDelayedPairs() {
      if (this.delayedPairs != null) {
        this.delayedPairs.clear();
      }
    }

    @Override
    public int getHeight() {
      return this.height;
    }

    @Override
    public int getWidth() {
      return this.width;
    }

    @Override
    public int getX() {
      return 0;
    }

    @Override
    public int getY() {
      return 0;
    }

    @Override
    public Insets getInsets(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Rectangle getVisualBounds() {
      return new Rectangle(0, 0, this.width, this.height);
    }

    @Override
    public int getVisualWidth() {
      return this.width;
    }

    @Override
    public int getVisualHeight() {
      return this.height;
    }

    @Override
    public Point translateDescendentPoint(final BoundableRenderable descendent, final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public Point getOriginRelativeTo(final RCollection bodyLayout) {
      return new Point(0, 0);
    }

    @Override
    public Point getOriginRelativeToAbs(final RCollection bodyLayout) {
      return new Point(0, 0);
    }
  }

  private static final FrameContext STUB_FRAME_CONTEXT = new FrameContext() {
    @Override
    public void resetSelection(final RenderableSpot rpoint) {
    }

    @Override
    public void expandSelection(final RenderableSpot rpoint) {
    }

    @Override
    public void delayedRelayout(final NodeImpl node) {
    }
  };

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/bgrender.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    doc.primeNodeData();
    return doc;
  }

  private static RBlock createLaidOutBlock(final NodeImpl node, final int width, final int height) {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRenderableContainer container = new StubRenderableContainer(width, height);
    final RBlock block = new RBlock(node, 0, uac, null, STUB_FRAME_CONTEXT, container);
    if (node instanceof HTMLElementImpl) {
      node.setUINode((UINode) block);
    }
    block.layout(width, height, false);
    return block;
  }

  /**
   * 4-quadrant 20x10 test image (aspect ratio 2:1):
   * top-left RED, top-right GREEN, bottom-left BLUE, bottom-right YELLOW.
   */
  private static BufferedImage createQuadrantImage(final int width, final int height) {
    final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    final int halfW = width / 2;
    final int halfH = height / 2;
    g.setColor(Color.RED);
    g.fillRect(0, 0, halfW, halfH);
    g.setColor(Color.GREEN);
    g.fillRect(halfW, 0, width - halfW, halfH);
    g.setColor(Color.BLUE);
    g.fillRect(0, halfH, halfW, height - halfH);
    g.setColor(Color.YELLOW);
    g.fillRect(halfW, halfH, width - halfW, height - halfH);
    g.dispose();
    return img;
  }

  private static BufferedImage createSolidImage(final int width, final int height, final Color color) {
    final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    g.setColor(color);
    g.fillRect(0, 0, width, height);
    g.dispose();
    return img;
  }

  @Test
  void computeBackgroundImageSizeCoversAllModesAndEdgeCases() {
    assertEquals(new Dimension(20, 10),
        BaseElementRenderable.computeBackgroundImageSize(null, 20, 10, 100, 100));

    final BackgroundInfo defInfo = new BackgroundInfo();
    assertEquals(new Dimension(20, 10),
        BaseElementRenderable.computeBackgroundImageSize(defInfo, 20, 10, 100, 100));

    // cover: 20x10 inside 100x100 -> scale 10x -> 200x100
    final BackgroundInfo coverInfo = new BackgroundInfo();
    coverInfo.backgroundSizeMode = BackgroundInfo.BS_COVER;
    assertEquals(new Dimension(200, 100),
        BaseElementRenderable.computeBackgroundImageSize(coverInfo, 20, 10, 100, 100));
    // cover: 20x10 inside 100x20 -> scale 5x -> 100x50
    assertEquals(new Dimension(100, 50),
        BaseElementRenderable.computeBackgroundImageSize(coverInfo, 20, 10, 100, 20));
    // cover downscale: 200x100 inside 50x50 -> scale 0.5x -> 100x50
    assertEquals(new Dimension(100, 50),
        BaseElementRenderable.computeBackgroundImageSize(coverInfo, 200, 100, 50, 50));
    // cover zero area
    assertEquals(new Dimension(0, 0),
        BaseElementRenderable.computeBackgroundImageSize(coverInfo, 20, 10, 0, 100));

    // contain: 20x10 inside 100x100 -> scale 5x -> 100x50
    final BackgroundInfo containInfo = new BackgroundInfo();
    containInfo.backgroundSizeMode = BackgroundInfo.BS_CONTAIN;
    assertEquals(new Dimension(100, 50),
        BaseElementRenderable.computeBackgroundImageSize(containInfo, 20, 10, 100, 100));
    // contain: 20x10 inside 100x20 -> scale 2x -> 40x20
    assertEquals(new Dimension(40, 20),
        BaseElementRenderable.computeBackgroundImageSize(containInfo, 20, 10, 100, 20));
    // contain zero area
    assertEquals(new Dimension(0, 0),
        BaseElementRenderable.computeBackgroundImageSize(containInfo, 20, 10, 100, 0));

    // single-axis auto preserves aspect ratio (length and percent)
    final BackgroundInfo widthOnlyPx = new BackgroundInfo();
    widthOnlyPx.backgroundSizeWidthType = BackgroundInfo.BS_DIM_LENGTH;
    widthOnlyPx.backgroundSizeWidth = 80.0;
    assertEquals(new Dimension(80, 40),
        BaseElementRenderable.computeBackgroundImageSize(widthOnlyPx, 20, 10, 100, 100));

    final BackgroundInfo heightOnlyPct = new BackgroundInfo();
    heightOnlyPct.backgroundSizeHeightType = BackgroundInfo.BS_DIM_PERCENT;
    heightOnlyPct.backgroundSizeHeight = 50.0;
    assertEquals(new Dimension(100, 50),
        BaseElementRenderable.computeBackgroundImageSize(heightOnlyPct, 20, 10, 100, 100));

    // two-axis stretching + fractional percentage
    final BackgroundInfo twoAxis = new BackgroundInfo();
    twoAxis.backgroundSizeWidthType = BackgroundInfo.BS_DIM_PERCENT;
    twoAxis.backgroundSizeWidth = 33.5;
    twoAxis.backgroundSizeHeightType = BackgroundInfo.BS_DIM_LENGTH;
    twoAxis.backgroundSizeHeight = 77.0;
    assertEquals(new Dimension(34, 77),
        BaseElementRenderable.computeBackgroundImageSize(twoAxis, 20, 10, 100, 100));

    // zero dimension and invalid intrinsic size
    final BackgroundInfo zeroW = new BackgroundInfo();
    zeroW.backgroundSizeWidthType = BackgroundInfo.BS_DIM_LENGTH;
    zeroW.backgroundSizeWidth = 0.0;
    zeroW.backgroundSizeHeightType = BackgroundInfo.BS_DIM_LENGTH;
    zeroW.backgroundSizeHeight = 100.0;
    assertEquals(new Dimension(0, 0),
        BaseElementRenderable.computeBackgroundImageSize(zeroW, 20, 10, 100, 100));
    assertEquals(new Dimension(0, 0),
        BaseElementRenderable.computeBackgroundImageSize(defInfo, 0, 10, 100, 100));
  }

  @Test
  void coverCentersAndCropsInsidePaddingBox() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#box { width: 100px; height: 100px; background-color: #000000; "
        + "background-size: cover; background-position: center; background-repeat: no-repeat; }"
        + "</style></head><body><div id='box'></div></body></html>");
    final HTMLElementImpl boxElem = (HTMLElementImpl) doc.getElementById("box");
    final RBlock block = createLaidOutBlock(boxElem, 100, 100);
    block.backgroundImage = createQuadrantImage(20, 10);

    final BufferedImage canvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = canvas.createGraphics();
    block.prePaintBackground(g, 100, 100, 0, 0, boxElem, boxElem.getRenderState(), null);
    g.dispose();

    // 20x10 image covered into 100x100 scales to 200x100 centered at (-50, 0).
    // All 4 quadrants remain represented symmetrically around x=50, y=50.
    assertEquals(Color.RED.getRGB(), canvas.getRGB(10, 10));
    assertEquals(Color.GREEN.getRGB(), canvas.getRGB(90, 10));
    assertEquals(Color.BLUE.getRGB(), canvas.getRGB(10, 90));
    assertEquals(Color.YELLOW.getRGB(), canvas.getRGB(90, 90));
  }

  @Test
  void containFitsInsidePaddingBoxWithLetterboxing() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#box { width: 100px; height: 100px; background-color: #112233; "
        + "background-size: contain; background-position: center; background-repeat: no-repeat; }"
        + "</style></head><body><div id='box'></div></body></html>");
    final HTMLElementImpl boxElem = (HTMLElementImpl) doc.getElementById("box");
    final RBlock block = createLaidOutBlock(boxElem, 100, 100);
    block.backgroundImage = createSolidImage(20, 10, Color.MAGENTA);

    final BufferedImage canvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = canvas.createGraphics();
    block.prePaintBackground(g, 100, 100, 0, 0, boxElem, boxElem.getRenderState(), null);
    g.dispose();

    // 20x10 contained in 100x100 -> 100x50 centered at (0, 25..74).
    final int bgRgb = new Color(0x11, 0x22, 0x33).getRGB();
    assertEquals(bgRgb, canvas.getRGB(50, 10));
    assertEquals(bgRgb, canvas.getRGB(50, 85));
    assertEquals(Color.MAGENTA.getRGB(), canvas.getRGB(10, 50));
    assertEquals(Color.MAGENTA.getRGB(), canvas.getRGB(90, 50));
  }

  @Test
  void percentSizeAndZeroDimensionAndRepeatTilingWithOffset() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#pct { background-color: #000000; background-size: 50% 50%; background-position: left top; background-repeat: no-repeat; }"
        + "#rep { background-color: #000000; background-size: 20px 20px; background-position: 15px 15px; background-repeat: repeat; }"
        + "#zero { background-color: #00ff00; background-size: 0px 100px; background-repeat: repeat; }"
        + "</style></head><body><div id='pct'></div><div id='rep'></div><div id='zero'></div></body></html>");

    // 1. 50% 50% at left top -> top-left 50x50 quadrant painted, rest is background color.
    final HTMLElementImpl pctElem = (HTMLElementImpl) doc.getElementById("pct");
    final RBlock pctBlock = createLaidOutBlock(pctElem, 100, 100);
    pctBlock.backgroundImage = createSolidImage(10, 10, Color.CYAN);
    final BufferedImage pctCanvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = pctCanvas.createGraphics();
    pctBlock.prePaintBackground(g, 100, 100, 0, 0, pctElem, pctElem.getRenderState(), null);
    g.dispose();
    assertEquals(Color.CYAN.getRGB(), pctCanvas.getRGB(25, 25));
    assertEquals(Color.BLACK.getRGB(), pctCanvas.getRGB(75, 25));
    assertEquals(Color.BLACK.getRGB(), pctCanvas.getRGB(25, 75));

    // 2. Repeated 20px x 20px with border insets and positive offset leaves zero unpainted gaps.
    final HTMLElementImpl repElem = (HTMLElementImpl) doc.getElementById("rep");
    final RBlock repBlock = createLaidOutBlock(repElem, 100, 100);
    repBlock.backgroundImage = createSolidImage(10, 10, Color.ORANGE);
    final BufferedImage repCanvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    g = repCanvas.createGraphics();
    g.setClip(new Rectangle(0, 0, 100, 100));
    repBlock.prePaintBackground(g, 100, 100, 0, 0, repElem, repElem.getRenderState(), new Insets(10, 10, 10, 10));
    g.dispose();
    for (int x = 0; x < 100; x += 7) {
      for (int y = 0; y < 100; y += 7) {
        assertEquals(Color.ORANGE.getRGB(), repCanvas.getRGB(x, y), "Gap at (" + x + "," + y + ")");
      }
    }

    // 3. Zero-sized background with repeat does not throw or hang, leaves background color intact.
    final HTMLElementImpl zeroElem = (HTMLElementImpl) doc.getElementById("zero");
    final RBlock zeroBlock = createLaidOutBlock(zeroElem, 100, 100);
    zeroBlock.backgroundImage = createSolidImage(10, 10, Color.RED);
    final BufferedImage zeroCanvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    g = zeroCanvas.createGraphics();
    zeroBlock.prePaintBackground(g, 100, 100, 0, 0, zeroElem, zeroElem.getRenderState(), null);
    g.dispose();
    assertEquals(Color.GREEN.getRGB(), zeroCanvas.getRGB(50, 50));
  }

  @Test
  void borderedElementSizesAgainstPaddingBox() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "#bordered { background-color: #000000; background-size: 100% 100%; background-position: right bottom; background-repeat: no-repeat; }"
        + "</style></head><body><div id='bordered'></div></body></html>");
    final HTMLElementImpl elem = (HTMLElementImpl) doc.getElementById("bordered");
    final RBlock block = createLaidOutBlock(elem, 100, 100);
    block.backgroundImage = createSolidImage(10, 10, Color.PINK);

    final BufferedImage canvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = canvas.createGraphics();
    // 100x100 border box with 10px border on all sides -> 80x80 padding box at [10..89, 10..89].
    block.prePaintBackground(g, 100, 100, 0, 0, elem, elem.getRenderState(), new Insets(10, 10, 10, 10));
    g.dispose();

    // Left border strip (x=5) is NOT covered by the image; inside padding box [10..89] IS covered.
    assertEquals(Color.BLACK.getRGB(), canvas.getRGB(5, 50));
    assertEquals(Color.PINK.getRGB(), canvas.getRGB(10, 10));
    assertEquals(Color.PINK.getRGB(), canvas.getRGB(89, 89));
    assertEquals(Color.BLACK.getRGB(), canvas.getRGB(95, 50));
  }

  @Test
  void rootDocumentBlockFallsBackToBodyBackgroundSize() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style>"
        + "body { background-color: #000000; background-size: 50% 50%; background-repeat: no-repeat; }"
        + "</style></head><body><div>hi</div></body></html>");
    final RBlock rootBlock = createLaidOutBlock(doc, 100, 100);
    rootBlock.backgroundImage = createSolidImage(20, 20, Color.YELLOW);

    final BufferedImage canvas = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = canvas.createGraphics();
    rootBlock.prePaintBackground(g, 100, 100, 0, 0, doc, doc.getRenderState(), null);
    g.dispose();

    assertEquals(Color.YELLOW.getRGB(), canvas.getRGB(25, 25));
    assertEquals(Color.BLACK.getRGB(), canvas.getRGB(75, 25));
    assertEquals(Color.BLACK.getRGB(), canvas.getRGB(25, 75));
  }
}
