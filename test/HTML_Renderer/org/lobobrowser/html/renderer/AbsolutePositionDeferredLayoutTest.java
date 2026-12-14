package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import javax.swing.JPanel;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.BrowserFrame;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Document;
import org.w3c.dom.html.HTMLElement;

class AbsolutePositionDeferredLayoutTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private Collection<DelayedPair> delayedPairs;
    final List<Component> addedComponents = new ArrayList<>();

    StubRenderableContainer(final int width, final int height) {
      this.width = width;
      this.height = height;
    }

    @Override
    public Component addComponent(final Component component) {
      this.addedComponents.add(component);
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

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutWithRoot(final String html, final int viewportW, final int viewportH,
      final StubRenderableContainer rootContainer) throws Exception {
    return layoutWithRoot(html, viewportW, viewportH, rootContainer, null);
  }

  private static RBlock layoutWithRoot(final String html, final int viewportW, final int viewportH,
      final StubRenderableContainer rootContainer, final HtmlRendererContext rcontext) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/abs-deferred.html"));
    final RBlock root = new RBlock(doc, 0, uac, rcontext, STUB_FRAME_CONTEXT, rootContainer);
    root.layout(viewportW, viewportH, true, true, null, false);
    return root;
  }

  private static HTMLDocumentImpl layoutHtml(final String html, final int viewportW, final int viewportH)
      throws Exception {
    return (HTMLDocumentImpl) layoutWithRoot(html, viewportW, viewportH,
        new StubRenderableContainer(viewportW, viewportH)).getModelNode();
  }

  private static BaseElementRenderable renderable(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl el = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(el, "Element #" + id + " should exist");
    final UINode ui = el.getUINode();
    return assertInstanceOf(BaseElementRenderable.class, ui, "UINode for #" + id);
  }

  @Test
  void stretchedAbsoluteRBlockAndRFlexReLayoutChildrenForResolvedWidth() throws Exception {
    final String html = "<html><body style='margin:0'>"
        // Narrow static wrapper inside wide positioned CB; abs child stretches to CB width
        + "<div id='cb' style='position:relative; width:400px; height:300px;'>"
        + "  <div style='width:80px; height:20px;'>"
        + "    <div id='absBlock' style='position:absolute; left:20px; right:40px; top:10px;"
        + "         margin:5px; border:2px solid black; padding:3px;'>"
        + "      <div id='pctChild' style='width:50%; height:10px;'></div>"
        + "      <div id='wrapText'>one two three four five six seven eight nine ten</div>"
        + "    </div>"
        + "  </div>"
        // Reference unstretched block of width 80px to prove wrapping differs from stretched width
        + "  <div id='narrowRef' style='width:80px;'>one two three four five six seven eight nine ten</div>"
        // Stretched absolute RFlex distributes items across final stretched width
        + "  <div style='width:60px;'>"
        + "    <div id='absFlex' style='position:absolute; left:20px; right:80px; top:180px; height:40px;"
        + "         display:flex; justify-content:space-between;'>"
        + "      <div id='fx1' style='width:30px; height:20px;'></div>"
        + "      <div id='fx2' style='width:30px; height:20px;'></div>"
        + "    </div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 600, 600);

    final RBlock absBlock = assertInstanceOf(RBlock.class, renderable(doc, "absBlock"));
    // Margin-box width = 400 - 20 - 40 = 340; margin = 10, border = 4, padding = 6 -> content = 320
    assertEquals(px(340), absBlock.getWidth());
    assertEquals(px(20), absBlock.getX());
    assertEquals(px(10), absBlock.getY());

    final RBlock pctChild = assertInstanceOf(RBlock.class, renderable(doc, "pctChild"));
    assertEquals(px(160), pctChild.getWidth(), "50% child should resolve against 320px content width");

    final RBlock wrapText = assertInstanceOf(RBlock.class, renderable(doc, "wrapText"));
    final RBlock narrowRef = assertInstanceOf(RBlock.class, renderable(doc, "narrowRef"));
    assertTrue(wrapText.getHeight() < narrowRef.getHeight(),
        "Text inside 320px stretched block (" + wrapText.getHeight()
            + ") should wrap into fewer lines than 80px narrowRef (" + narrowRef.getHeight() + ")");

    final RFlex absFlex = assertInstanceOf(RFlex.class, renderable(doc, "absFlex"));
    assertEquals(px(300), absFlex.getWidth());
    final BaseElementRenderable fx1 = renderable(doc, "fx1");
    final BaseElementRenderable fx2 = renderable(doc, "fx2");
    assertEquals(0, fx1.getX());
    assertEquals(px(300) - px(30), fx2.getX());
  }

  @Test
  void absoluteChildInsideNarrowWrapperResolvesPercentagesAndShrinkToFitAgainstContainingBlock() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb' style='position:relative; width:400px; height:200px;'>"
        + "  <div style='width:80px; height:40px;'>"
        + "    <div id='absPct' style='position:absolute; left:10%; top:25%; width:50%; height:40%; padding:5%;'>"
        + "    </div>"
        + "    <div id='absMax' style='position:absolute; left:0; top:0; width:300px; max-width:50%; max-height:50%; height:180px;'>"
        + "    </div>"
        + "    <div id='absStf' style='position:absolute; left:0; top:120px; display:flex;'>"
        + "      <div style='width:120px; height:20px;'></div>"
        + "      <div style='width:120px; height:20px;'></div>"
        + "    </div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 600, 400);

    final RBlock absPct = assertInstanceOf(RBlock.class, renderable(doc, "absPct"));
    assertEquals(px(40), absPct.getX());
    assertEquals(px(50), absPct.getY());
    // width 50% of 400 = 200 content + 5%*2 padding (40) = 240
    assertEquals(px(200) + 2 * px(20), absPct.getWidth());
    // height 40% of 200 = 80 content + 5%*2 padding (40) = 120
    assertEquals(px(80) + 2 * px(20), absPct.getHeight());

    final RBlock absMax = assertInstanceOf(RBlock.class, renderable(doc, "absMax"));
    assertEquals(px(200), absMax.getWidth(), "max-width: 50% should clamp against CB 400px -> 200px");
    assertEquals(px(100), absMax.getHeight(), "max-height: 50% should clamp against CB 200px -> 100px");

    final RFlex absStf = assertInstanceOf(RFlex.class, renderable(doc, "absStf"));
    assertEquals(px(240), absStf.getWidth(),
        "shrink-to-fit abs flex should use CB 400px upper bound rather than 80px static wrapper");
  }

  @Test
  void autoHeightContainingBlockResolvesPercentHeightAndStretchedTopBottom() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb' style='position:relative; width:300px; padding:10px;'>"
        + "  <div style='height:180px;'></div>"
        + "  <div id='absPctH' style='position:absolute; left:0; top:0; width:40px; height:50%;'>"
        + "    <div id='grandChild' style='width:20px; height:50%;'></div>"
        + "  </div>"
        + "  <div id='absStretchV' style='position:absolute; left:60px; top:20px; bottom:30px; width:40px;'>"
        + "    <div id='stretchChild' style='width:20px; height:50%;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 500, 500);

    // CB padding-box height = px(180) + 2*px(10)
    final int cbInnerH = px(180) + 2 * px(10);
    final int expectedPctH = (int) Math.round(cbInnerH * 0.5);
    final RBlock absPctH = assertInstanceOf(RBlock.class, renderable(doc, "absPctH"));
    assertEquals(expectedPctH, absPctH.getHeight());
    final RBlock grandChild = assertInstanceOf(RBlock.class, renderable(doc, "grandChild"));
    assertEquals((int) Math.round(expectedPctH * 0.5), grandChild.getHeight());

    // Stretched top:20 bottom:30 -> height = cbInnerH - px(20) - px(30)
    final int expectedStretchH = cbInnerH - px(20) - px(30);
    final RBlock absStretchV = assertInstanceOf(RBlock.class, renderable(doc, "absStretchV"));
    assertEquals(expectedStretchH, absStretchV.getHeight());
    final RBlock stretchChild = assertInstanceOf(RBlock.class, renderable(doc, "stretchChild"));
    assertEquals((int) Math.round(expectedStretchH * 0.5), stretchChild.getHeight());
  }

  @Test
  void nestedAbsoluteFixedAndWidgetPropagationAcrossStaticWrappers() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb' style='position:relative; width:400px; height:300px;'>"
        + "  <div style='width:50px;'>"
        + "    <div id='outerAbs' style='position:absolute; left:20px; right:80px; top:10px; bottom:90px;'>"
        + "      <div id='innerAbs' style='position:absolute; left:10px; right:30px; top:20px; height:50%;'>"
        + "        <div id='innerPct' style='width:50%; height:10px;'></div>"
        + "      </div>"
        + "      <div id='nestedFixed' style='position:fixed; right:10px; bottom:20px; width:100px; height:40px;'></div>"
        + "      <input id='absInput' type='text' value='hi' style='width:80px; height:20px;'>"
        + "    </div>"
        + "  </div>"
        + "</div>"
        + "<div id='rootAbs' style='position:absolute; left:5px; top:5px; width:100px; height:80px;'>"
        + "  <div id='rootAbsChildFixed' style='position:fixed; left:15px; top:15px; width:20px; height:20px;'></div>"
        + "</div>"
        + "<div id='rootAbsSibling' style='position:absolute; left:25px; top:25px; width:30px; height:30px;'></div>"
        + "</body></html>";

    final StubRenderableContainer rootContainer = new StubRenderableContainer(600, 500);
    final RBlock root = layoutWithRoot(html, 600, 500, rootContainer);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    // outerAbs: (400 - 20 - 80) x (300 - 10 - 90)
    final int outerW = px(400) - px(20) - px(80);
    final int outerH = px(300) - px(10) - px(90);
    final RBlock outerAbs = assertInstanceOf(RBlock.class, renderable(doc, "outerAbs"));
    assertEquals(outerW, outerAbs.getWidth());
    assertEquals(outerH, outerAbs.getHeight());

    // innerAbs: width = outerW - px(10) - px(30), height = 50% of outerH
    final int innerW = outerW - px(10) - px(30);
    final int innerH = (int) Math.round(outerH * 0.5);
    final RBlock innerAbs = assertInstanceOf(RBlock.class, renderable(doc, "innerAbs"));
    assertEquals(innerW, innerAbs.getWidth());
    assertEquals(innerH, innerAbs.getHeight());
    final RBlock innerPct = assertInstanceOf(RBlock.class, renderable(doc, "innerPct"));
    assertEquals((int) Math.round(innerW * 0.5), innerPct.getWidth());

    // nestedFixed reaches root (600x500 device px): right:10 -> x=600-px(100)-px(10), bottom:20 -> y=500-px(40)-px(20)
    final RBlock nestedFixed = assertInstanceOf(RBlock.class, renderable(doc, "nestedFixed"));
    assertEquals(600 - px(100) - px(10), nestedFixed.getX());
    assertEquals(500 - px(40) - px(20), nestedFixed.getY());
    boolean foundFixedInRoot = false;
    final Iterator<? extends Renderable> rootRenderables = root.bodyLayout.getRenderables(false);
    if (rootRenderables != null) {
      while (rootRenderables.hasNext()) {
        final Renderable r = rootRenderables.next();
        if ((r instanceof PositionedRenderable) && (((PositionedRenderable) r).renderable == nestedFixed)) {
          foundFixedInRoot = true;
          break;
        }
      }
    }
    assertTrue(foundFixedInRoot, "nestedFixed should be imported into root's positionedRenderables");

    // Swing widget inside abs element inside static wrapper propagates to root container
    final RUIControl absInput = assertInstanceOf(RUIControl.class, renderable(doc, "absInput"));
    assertTrue(rootContainer.addedComponents.contains(absInput.widget.getComponent()),
        "RUIControl component inside deferred abs element should propagate to root container");

    // position:fixed inside position:absolute both targeting root preserves depth-first DOM order without CME
    final RBlock rootAbs = assertInstanceOf(RBlock.class, renderable(doc, "rootAbs"));
    final RBlock rootAbsChildFixed = assertInstanceOf(RBlock.class, renderable(doc, "rootAbsChildFixed"));
    final RBlock rootAbsSibling = assertInstanceOf(RBlock.class, renderable(doc, "rootAbsSibling"));
    final List<Renderable> rootPosOrder = new ArrayList<>();
    final Iterator<? extends Renderable> rootRenderables2 = root.bodyLayout.getRenderables(false);
    if (rootRenderables2 != null) {
      while (rootRenderables2.hasNext()) {
        final Renderable r = rootRenderables2.next();
        if (r instanceof PositionedRenderable) {
          rootPosOrder.add(((PositionedRenderable) r).renderable);
        }
      }
    }
    final int idxRootAbs = rootPosOrder.indexOf(rootAbs);
    final int idxChildFixed = rootPosOrder.indexOf(rootAbsChildFixed);
    final int idxSibling = rootPosOrder.indexOf(rootAbsSibling);
    assertTrue(idxRootAbs >= 0 && idxChildFixed > idxRootAbs && idxSibling > idxChildFixed,
        "Expected depth-first order rootAbs < rootAbsChildFixed < rootAbsSibling, got indices "
            + idxRootAbs + ", " + idxChildFixed + ", " + idxSibling);
  }

  @Test
  void borderBoxAbsoluteAndPositionedRTableContainingBlock() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb' style='position:relative; width:400px; height:200px;'>"
        + "  <div id='bbox' style='position:absolute; box-sizing:border-box; left:0; top:0;"
        + "       width:50%; height:50%; padding:10px; border:5px solid black;'>"
        + "    <div id='bboxChild' style='width:100%; height:10px;'></div>"
        + "  </div>"
        + "</div>"
        + "<table id='tblCb' cellpadding='0' cellspacing='0' border='0'"
        + "       style='position:relative; width:240px; height:120px;'>"
        + "  <tr><td>"
        + "    <div id='tblAbsPct' style='position:absolute; left:0; top:0; width:50%; height:50%;'></div>"
        + "    <div id='tblAbsRB' style='position:absolute; right:10px; bottom:20px; width:40px; height:30px;'></div>"
        + "  </td></tr>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 600, 600);

    final RBlock bbox = assertInstanceOf(RBlock.class, renderable(doc, "bbox"));
    // border-box width 50% of 400 = 200, height 50% of 200 = 100
    final int bboxW = (int) Math.round(px(400) * 0.5);
    final int bboxH = (int) Math.round(px(200) * 0.5);
    assertEquals(bboxW, bbox.getWidth());
    assertEquals(bboxH, bbox.getHeight());
    final RBlock bboxChild = assertInstanceOf(RBlock.class, renderable(doc, "bboxChild"));
    // content width = bboxW - 2*(px(10) + px(5))
    assertEquals(bboxW - 2 * (px(10) + px(5)), bboxChild.getWidth());

    final RTable tblCb = assertInstanceOf(RTable.class, renderable(doc, "tblCb"));
    assertEquals(px(240), tblCb.getWidth());
    assertEquals(px(120), tblCb.getHeight());

    final RBlock tblAbsPct = assertInstanceOf(RBlock.class, renderable(doc, "tblAbsPct"));
    assertEquals(px(120), tblAbsPct.getWidth());
    assertEquals(px(60), tblAbsPct.getHeight());

    final RBlock tblAbsRB = assertInstanceOf(RBlock.class, renderable(doc, "tblAbsRB"));
    assertEquals(px(240) - px(40) - px(10), tblAbsRB.getX());
    assertEquals(px(120) - px(30) - px(20), tblAbsRB.getY());
  }

  @Test
  void staticFlexInsidePositionedRBlockUsesFinalPercentageChildSizeForStaticPosition() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='posBlock' style='position:relative; width:400px; height:200px; padding:10px;'>"
        + "  <div id='statFlex' style='display:flex; justify-content:center; align-items:center; width:200px; height:100px;'>"
        + "    <div id='absInStatFlex' style='position:absolute; width:25%; height:25%;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 600, 400);

    // posBlock inner size = (px(400) + 2*px(10)) x (px(200) + 2*px(10))
    // absInStatFlex width = 25% of posInnerW, height = 25% of posInnerH
    final RBlock abs = assertInstanceOf(RBlock.class, renderable(doc, "absInStatFlex"));
    final int posInnerW = px(400) + 2 * px(10);
    final int posInnerH = px(200) + 2 * px(10);
    final int expectedW = (int) Math.round(posInnerW * 0.25);
    final int expectedH = (int) Math.round(posInnerH * 0.25);
    assertEquals(expectedW, abs.getWidth());
    assertEquals(expectedH, abs.getHeight());
    // Centered inside 200x100 statFlex at posBlock padding (10, 10)
    assertEquals(px(10) + (px(200) - expectedW) / 2, abs.getX());
    assertEquals(px(10) + (px(100) - expectedH) / 2, abs.getY());
  }

  @Test
  void autoWidthHeightWithMaxConstraintsAndMarginAutoCentersPerCss21Reentry() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb' style='position:relative; width:100px; height:100px;'>"
        + "  <div id='box' style='position:absolute; left:0; right:0; top:0; bottom:0;"
        + "       width:auto; height:auto; margin:auto; max-width:34px; max-height:34px;'></div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 400);
    final RBlock cb = assertInstanceOf(RBlock.class, renderable(doc, "cb"));
    final RBlock box = assertInstanceOf(RBlock.class, renderable(doc, "box"));

    final int expectedSize = px(34);
    assertEquals(expectedSize, box.getWidth());
    assertEquals(expectedSize, box.getHeight());
    assertEquals((cb.getInnerWidth() - expectedSize) / 2, box.getX());
    assertEquals((cb.getInnerHeight() - expectedSize) / 2, box.getY());
  }

  @Test
  void explicitSizeMarginAutoCenteringNegativeRemainingAndSingleSideAuto() throws Exception {
    final String html = "<html><body style='margin:0'>"
        // Positive remaining space: both axes center
        + "<div id='cbPos' style='position:relative; width:200px; height:160px;'>"
        + "  <div id='centerBoth' style='position:absolute; left:20px; right:40px; top:10px; bottom:30px;"
        + "       width:60px; height:40px; margin:auto;'></div>"
        + "  <div id='mLeftAuto' style='position:absolute; left:20px; right:40px; top:0; width:60px; height:20px; margin-left:auto;'></div>"
        + "  <div id='mRightAuto' style='position:absolute; left:20px; right:40px; top:0; width:60px; height:20px; margin-right:auto;'></div>"
        + "  <div id='mTopAuto' style='position:absolute; left:0; top:10px; bottom:30px; width:20px; height:40px; margin-top:auto;'></div>"
        + "  <div id='mBottomAuto' style='position:absolute; left:0; top:10px; bottom:30px; width:20px; height:40px; margin-bottom:auto;'></div>"
        + "</div>"
        // Negative remaining space in LTR & RTL
        + "<div id='cbLtr' style='position:relative; direction:ltr; width:100px; height:100px;'>"
        + "  <div id='negLtr' style='position:absolute; left:10px; right:10px; top:10px; bottom:10px;"
        + "       width:120px; height:120px; margin:auto;'></div>"
        + "</div>"
        + "<div id='cbRtl' style='position:relative; direction:rtl; width:100px; height:100px;'>"
        + "  <div id='negRtl' style='position:absolute; left:10px; right:10px; top:10px; bottom:10px;"
        + "       width:120px; height:120px; margin:auto;'></div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 600);

    final RBlock centerBoth = assertInstanceOf(RBlock.class, renderable(doc, "centerBoth"));
    final int remX = px(200) - px(20) - px(40) - px(60);
    final int remY = px(160) - px(10) - px(30) - px(40);
    assertEquals(px(20) + remX / 2, centerBoth.getX());
    assertEquals(px(10) + remY / 2, centerBoth.getY());

    assertEquals(px(20) + remX, renderable(doc, "mLeftAuto").getX());
    assertEquals(px(20), renderable(doc, "mRightAuto").getX());
    assertEquals(px(10) + remY, renderable(doc, "mTopAuto").getY());
    assertEquals(px(10), renderable(doc, "mBottomAuto").getY());

    final RBlock negLtr = assertInstanceOf(RBlock.class, renderable(doc, "negLtr"));
    final int negRem = px(100) - px(10) - px(10) - px(120);
    assertEquals(px(10), negLtr.getX(), "LTR negative remaining horizontal space sets margin-left=0");
    assertEquals(px(10) + (negRem / 2), negLtr.getY(), "Vertical margin:auto splits negative space equally");

    final RBlock negRtl = assertInstanceOf(RBlock.class, renderable(doc, "negRtl"));
    assertEquals(px(10) + negRem, negRtl.getX(), "RTL negative remaining horizontal space sets margin-right=0");
    assertEquals(px(10) + (negRem / 2), negRtl.getY());
  }

  @Test
  void overConstrainedInsetsRespectDirectionAndVerticalPrecedence() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div style='position:relative; direction:ltr; width:200px; height:160px;'>"
        + "  <div id='overLtr' style='position:absolute; left:20px; right:30px; top:15px; bottom:25px; width:50px; height:40px;'></div>"
        + "</div>"
        + "<div style='position:relative; direction:rtl; width:200px; height:160px;'>"
        + "  <div id='overRtl' style='position:absolute; left:20px; right:30px; top:15px; bottom:25px; width:50px; height:40px;'></div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 400);

    final RBlock overLtr = assertInstanceOf(RBlock.class, renderable(doc, "overLtr"));
    assertEquals(px(50), overLtr.getWidth());
    assertEquals(px(40), overLtr.getHeight());
    assertEquals(px(20), overLtr.getX());
    assertEquals(px(15), overLtr.getY());

    final RBlock overRtl = assertInstanceOf(RBlock.class, renderable(doc, "overRtl"));
    assertEquals(px(50), overRtl.getWidth());
    assertEquals(px(40), overRtl.getHeight());
    assertEquals(px(200) - px(50) - px(30), overRtl.getX());
    assertEquals(px(15), overRtl.getY());
  }

  @Test
  void minConstraintsReentryAndMinWinsOverMaxPrecedence() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div style='position:relative; width:100px; height:100px;'>"
        // Stretched tentative 60px (100 - 20 - 20) floored by min-width: 80px -> definite, margin:auto centers
        + "  <div id='minStretch' style='position:absolute; left:20px; right:20px; top:20px; bottom:20px;"
        + "       width:auto; height:auto; min-width:80px; min-height:80px; margin:auto;'></div>"
        // min > max: min wins
        + "  <div id='minOverMax' style='position:absolute; left:0; top:0; width:50px; max-width:40px; min-width:70px; height:30px; max-height:20px; min-height:60px;'></div>"
        + "</div>"
        // Shrink-to-fit RBlock with width:auto; min-width:40px and 120px child keeps 120px, while min>max shrinks-to-fit floored by min
        + "<div style='position:relative; width:300px; height:200px;'>"
        + "  <div id='stfMin' style='position:absolute; left:0; top:0; width:auto; min-width:40px;'>"
        + "    <div style='width:120px; height:10px;'></div>"
        + "  </div>"
        + "  <div id='stfMinOverMax' style='position:absolute; left:0; top:20px; width:auto; max-width:50px; min-width:80px;'>"
        + "    <div style='width:120px; height:10px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 400);

    final RBlock minStretch = assertInstanceOf(RBlock.class, renderable(doc, "minStretch"));
    assertEquals(px(80), minStretch.getWidth());
    assertEquals(px(80), minStretch.getHeight());
    final int rem = px(100) - px(20) - px(20) - px(80);
    assertEquals(px(20), minStretch.getX(), "LTR negative rem sets margin-left=0");
    assertEquals(px(20) + (rem / 2), minStretch.getY(), "Vertical margin:auto splits negative rem equally");

    final RBlock minOverMax = assertInstanceOf(RBlock.class, renderable(doc, "minOverMax"));
    assertEquals(px(70), minOverMax.getWidth());
    assertEquals(px(60), minOverMax.getHeight());

    final RBlock stfMin = assertInstanceOf(RBlock.class, renderable(doc, "stfMin"));
    assertEquals(px(120), stfMin.getWidth());

    final RBlock stfMinOverMax = assertInstanceOf(RBlock.class, renderable(doc, "stfMinOverMax"));
    assertEquals(px(80), stfMinOverMax.getWidth());
  }

  @Test
  void shrinkToFitRespectsLeftOffsetWhilePercentPaddingUsesContainingBlockWidth() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div style='position:relative; width:300px; height:200px;'>"
        + "  <div id='stfLeft' style='position:absolute; left:100px; top:0; padding-left:10%; padding-right:10%;'>"
        + "    <span style='display:inline-block; width:90px; height:10px;'></span>"
        + "    <span style='display:inline-block; width:90px; height:10px;'></span>"
        + "  </div>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 500, 400);
    final RBlock stfLeft = assertInstanceOf(RBlock.class, renderable(doc, "stfLeft"));

    // Available width from left:100px to right edge of 300px CB is 200px.
    // % padding resolves against CB 300px -> 30px each (60px total), leaving 140px content,
    // so two 90px inline-blocks wrap onto two lines instead of fitting on one 180px line.
    final int expectedPad = (px(300) * 10) / 100;
    assertEquals(expectedPad, stfLeft.paddingInsets.left);
    assertEquals(expectedPad, stfLeft.paddingInsets.right);
    assertTrue(stfLeft.getWidth() <= px(300) - px(100),
        "Shrink-to-fit box with left:100px should fit within remaining CB width, got " + stfLeft.getWidth());
    assertTrue(stfLeft.getHeight() >= 2 * px(10),
        "Two 90px inline-blocks should wrap inside 140px content width, got height " + stfLeft.getHeight());
  }

  @Test
  void replacedAbsoluteElementUsesIntrinsicSizeAndCentersWithMarginAuto() throws Exception {
    final String html = "<html><body style='margin:0'>"
        + "<div id='cb' style='position:relative; width:300px; height:200px;'>"
        + "  <input id='absInputCenter' type='text' value='hi'"
        + "         style='position:absolute; left:0; right:0; top:0; bottom:0; margin:auto;'>"
        + "</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 500, 400);
    final RBlock cb = assertInstanceOf(RBlock.class, renderable(doc, "cb"));
    final RUIControl absInput = assertInstanceOf(RUIControl.class, renderable(doc, "absInputCenter"));

    assertTrue(absInput.getWidth() > 0 && absInput.getWidth() < cb.getInnerWidth(),
        "Replaced input with auto width should keep intrinsic width, got " + absInput.getWidth());
    assertTrue(absInput.getHeight() > 0 && absInput.getHeight() < cb.getInnerHeight(),
        "Replaced input with auto height should keep intrinsic height, got " + absInput.getHeight());
    assertEquals((cb.getInnerWidth() - absInput.getWidth()) / 2, absInput.getX());
    assertEquals((cb.getInnerHeight() - absInput.getHeight()) / 2, absInput.getY());
  }

  @Test
  void iframeReplacedAbsoluteDefaultsPercentHeightAndMarginWidgetBounds() throws Exception {
    final List<JPanel> createdFramePanels = new ArrayList<>();
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final HtmlRendererContext rcontext = new AbstractHtmlRendererContext() {
      @Override
      public UserAgentContext getUserAgentContext() {
        return uac;
      }

      @Override
      public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
      }

      @Override
      public void navigate(final @NonNull URL url, final String target) {
      }

      @Override
      public void submitForm(final String method, final @NonNull URL action, final String target,
          final String enctype, final FormInput[] formInputs) {
      }

      @Override
      public void setCursor(final Optional<java.awt.Cursor> cursorOpt) {
      }

      @Override
      public void jobsFinished() {
      }

      @Override
      public void setJobFinishedHandler(final Runnable runnable) {
      }

      @Override
      public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
        return true;
      }

      @Override
      public BrowserFrame createBrowserFrame() {
        final JPanel panel = new JPanel();
        createdFramePanels.add(panel);
        return new BrowserFrame() {
          private Document contentDoc;

          @Override
          public Component getComponent() {
            return panel;
          }

          @Override
          public void loadURL(final @NonNull URL url) {
          }

          @Override
          public Document getContentDocument() {
            return contentDoc;
          }

          @Override
          public void setContentDocument(final Document d) {
            this.contentDoc = d;
          }

          @Override
          public HtmlRendererContext getHtmlRendererContext() {
            return null;
          }

          @Override
          public void setDefaultMarginInsets(final Insets insets) {
          }

          @Override
          public void setDefaultOverflowX(final int overflowX) {
          }

          @Override
          public void setDefaultOverflowY(final int overflowY) {
          }
        };
      }
    };

    final String html = "<html><body style='margin:0'>"
        // 1. Default iframe (auto width/height) with top:1in bottom:1in gets 300x150 content + borders
        + "<div style='position:relative;'>"
        + "  <iframe id='ifDefault' style='position:absolute; top:1in; bottom:1in; width:auto; height:auto; border:solid red;'></iframe>"
        + "  <div id='refDefault' style='position:absolute; top:1in; width:300px; height:150px; border:solid green;'></div>"
        + "</div>"
        // 2. iframe height='50%' inside 2in CB gets 300x1in content
        + "<div id='cbPct' style='position:relative; height:2in;'>"
        + "  <iframe id='ifPct' height='50%' style='position:absolute; top:1in; bottom:1in; width:auto; border:solid red;'></iframe>"
        + "  <div id='refPct' style='position:absolute; top:1in; width:300px; height:1in; border:solid green;'></div>"
        + "</div>"
        // 3. iframe with top:0.5in, margin-top:0.5in, bottom:1in, margin-bottom:auto & margin-bottom:0.5in
        + "<div id='cbMarginAuto' style='position:relative;'>"
        + "  <iframe id='ifMarginAuto' style='position:absolute; top:0.5in; bottom:1in; margin-top:0.5in; margin-bottom:auto; width:auto; height:auto; border:solid red;'></iframe>"
        + "</div>"
        + "<div id='cbMarginOver' style='position:relative;'>"
        + "  <iframe id='ifMarginOver' style='position:absolute; top:0.5in; bottom:1in; margin-top:0.5in; margin-bottom:0.5in; width:auto; height:auto; border:solid red;'></iframe>"
        + "</div>"
        + "</body></html>";

    final StubRenderableContainer rootContainer = new StubRenderableContainer(800, 800);
    final RBlock root = layoutWithRoot(html, 800, 800, rootContainer, rcontext);
    root.updateWidgetBounds(0, 0);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) root.getModelNode();

    final RUIControl ifDefault = assertInstanceOf(RUIControl.class, renderable(doc, "ifDefault"));
    final RBlock refDefault = assertInstanceOf(RBlock.class, renderable(doc, "refDefault"));
    assertEquals(refDefault.getWidth(), ifDefault.getWidth(), "Default iframe width should match 300px + border");
    assertEquals(refDefault.getHeight(), ifDefault.getHeight(), "Default iframe height should match 150px + border");
    assertEquals(refDefault.getY(), ifDefault.getY());

    final RUIControl ifPct = assertInstanceOf(RUIControl.class, renderable(doc, "ifPct"));
    final RBlock refPct = assertInstanceOf(RBlock.class, renderable(doc, "refPct"));
    assertEquals(refPct.getWidth(), ifPct.getWidth(), "iframe height=50% width should match 300px + border");
    assertEquals(refPct.getHeight(), ifPct.getHeight(), "iframe height=50% height should match 1in + border");
    assertEquals(refPct.getY(), ifPct.getY());

    final int inHalf = HtmlValues.getPixelSize("0.5in", null, 0);
    final int inOne = HtmlValues.getPixelSize("1in", null, 0);
    final int defW = px(300);
    final int defH = px(150);

    final RBlock cbMarginAuto = assertInstanceOf(RBlock.class, renderable(doc, "cbMarginAuto"));
    final RUIControl ifMarginAuto = assertInstanceOf(RUIControl.class, renderable(doc, "ifMarginAuto"));
    assertEquals(inHalf, ifMarginAuto.getY());
    assertEquals(inHalf, ifMarginAuto.getMarginTop());
    // Border-box sits at top (0.5in) + margin-top (0.5in) = 1in; widget bounds exclude margin + border
    final JPanel panelAuto = createdFramePanels.get(2);
    final Insets biAuto = ifMarginAuto.getBorderInsets();
    assertEquals(cbMarginAuto.getY() + inHalf + inHalf + biAuto.top, panelAuto.getY());
    assertEquals(defW, panelAuto.getWidth());
    assertEquals(defH, panelAuto.getHeight());

    final RBlock cbMarginOver = assertInstanceOf(RBlock.class, renderable(doc, "cbMarginOver"));
    final RUIControl ifMarginOver = assertInstanceOf(RUIControl.class, renderable(doc, "ifMarginOver"));
    assertEquals(inHalf, ifMarginOver.getY());
    final JPanel panelOver = createdFramePanels.get(3);
    final Insets biOver = ifMarginOver.getBorderInsets();
    assertEquals(cbMarginOver.getY() + inHalf + inHalf + biOver.top, panelOver.getY());
    assertEquals(defW, panelOver.getWidth());
    assertEquals(defH, panelOver.getHeight());
    assertEquals(inOne, inHalf + inHalf, "Sanity: 0.5in + 0.5in == 1in");
  }

  private static RBlock layoutAutoOverflowRoot(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, null);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/abs-overflow.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.setDefaultOverflowX(RenderState.OVERFLOW_AUTO);
    root.setDefaultOverflowY(RenderState.OVERFLOW_AUTO);
    root.layout(viewportW, viewportH, true, true, null, false);
    return root;
  }

  @Test
  void testAutoOverflowRootAndContainerScrollbarsWithOverflowingAbsChild() throws Exception {
    // Case A: abs body overflows html's 50% height, but still fits within the 800x600 root viewport.
    final String caseAHtml = "<html style='position:relative; height:50%;'>"
        + "<body id='b' style='position:absolute; width:50%; top:50px; left:50px; height:100%; margin:0; border:10px solid black;'>"
        + "</body></html>";
    final RBlock caseARoot = layoutAutoOverflowRoot(caseAHtml, 800, 600);
    assertFalse(caseARoot.hasVScrollBar, "Root should not show vscroll when visual height fits viewport");
    assertFalse(caseARoot.hasHScrollBar, "Root should not show hscroll when visual width fits viewport");

    final String refHtml = "<html><body style='margin:0'>"
        + "<div id='ref' style='position:fixed; width:50%; height:50%; left:50px; top:50px; border:10px solid black;'></div>"
        + "</body></html>";
    final RBlock refRoot = layoutAutoOverflowRoot(refHtml, 800, 600);
    assertFalse(refRoot.hasVScrollBar);
    assertFalse(refRoot.hasHScrollBar);
    final BaseElementRenderable bodyRenderable = renderable((HTMLDocumentImpl) caseARoot.getModelNode(), "b");
    final BaseElementRenderable refRenderable = renderable((HTMLDocumentImpl) refRoot.getModelNode(), "ref");
    assertEquals(refRenderable.getBounds(), bodyRenderable.getBounds());

    // Case B: abs body pushed past the 600px viewport bottom triggers a root vertical scrollbar.
    final String caseBHtml = "<html style='position:relative; height:50%;'>"
        + "<body id='b' style='position:absolute; width:50%; top:500px; left:50px; height:100%; margin:0; border:10px solid black;'>"
        + "</body></html>";
    final RBlock caseBRoot = layoutAutoOverflowRoot(caseBHtml, 800, 600);
    assertTrue(caseBRoot.hasVScrollBar, "Root should show vscroll when content overflows 600px viewport");

    // Case C: Fixed-height overflow-y:auto container containing an inner relative box whose abs child
    // overflows the inner box (50px) yet stays inside the outer 200px container (vs overflowing it).
    final String caseCHtml = "<html><body style='margin:0'>"
        + "<div id='fit' style='overflow-y:auto; width:300px; height:200px;'>"
        + "  <div style='position:relative; height:50px;'>"
        + "    <div style='position:absolute; top:20px; width:40px; height:80px;'></div>"
        + "  </div>"
        + "</div>"
        + "<div id='overflow' style='overflow-y:auto; width:300px; height:200px;'>"
        + "  <div style='position:relative; height:50px;'>"
        + "    <div style='position:absolute; top:100px; width:40px; height:250px;'></div>"
        + "  </div>"
        + "</div>"
        + "</body></html>";
    final HTMLDocumentImpl caseCDoc = layoutHtml(caseCHtml, 800, 600);
    final RBlock fit = assertInstanceOf(RBlock.class, renderable(caseCDoc, "fit"));
    final RBlock overflow = assertInstanceOf(RBlock.class, renderable(caseCDoc, "overflow"));
    assertFalse(fit.hasVScrollBar, "Outer auto container should not show vscroll when content fits 200px height");
    assertTrue(overflow.hasVScrollBar, "Outer auto container should show vscroll when content exceeds 200px height");
  }
}
