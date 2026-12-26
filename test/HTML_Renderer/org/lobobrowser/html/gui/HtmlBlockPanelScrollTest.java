package org.lobobrowser.html.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.StringReader;
import java.net.URL;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.ScrollLogicalPosition;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.renderer.FrameContext;
import org.lobobrowser.html.renderer.RBlock;
import org.lobobrowser.html.renderer.RenderableSpot;
import org.lobobrowser.html.renderer.ScrollableRenderable;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Element;
import org.w3c.dom.html.HTMLElement;

class HtmlBlockPanelScrollTest {

  private static final class StubRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;

    StubRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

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
    public void setCursor(final Optional<Cursor> cursorOpt) {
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

  private static final class LaidOutPanel {
    final HTMLDocumentImpl doc;
    final HtmlBlockPanel panel;

    LaidOutPanel(final HTMLDocumentImpl doc, final HtmlBlockPanel panel) {
      this.doc = doc;
      this.panel = panel;
    }
  }

  private static LaidOutPanel createAndLayout(final String uri, final String html) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), uri));
    doc.layoutBlocked.set(false);
    final AtomicReference<HtmlBlockPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final HtmlBlockPanel panel = new HtmlBlockPanel(uac, rcontext, STUB_FRAME_CONTEXT);
      panel.setSize(400, 200);
      panel.setRootNode(doc);
      panel.doLayout();
      panelRef.set(panel);
    });
    return new LaidOutPanel(doc, panelRef.get());
  }

  private static RBlock rblockFor(final Element el) {
    final UINode ui = ((HTMLElementImpl) el).getUINode();
    return assertInstanceOf(RBlock.class, ui);
  }

  private static int scrollOffsetY(final RBlock block) {
    return -block.getRBlockViewport().getY();
  }

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static void scrollToFragmentOnEdt(final HtmlBlockPanel panel, final String ref) throws Exception {
    SwingUtilities.invokeAndWait(() -> panel.scrollToFragment(ref));
  }

  @Test
  void findFragmentTargetSupportsIdAnchorNameAndPercentDecoding() throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, new StubRendererContext(uac));
    final String html = "<html><body>"
        + "<input name='onlyInput'>"
        + "<a id='namedA' name='anchorA'>A</a>"
        + "<div id='section 1'>Space</div>"
        + "<a id='anchorSpace' name='anchor 2'>A2</a>"
        + "<div id='c++'>Plus</div>"
        + "<div id='raw%20id'>Raw</div>"
        + "<div id='raw id'>Decoded</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "https://example.com/page.html"));

    assertSame(doc.getElementById("namedA"), HtmlBlockPanel.findFragmentTarget(doc, "anchorA"));
    assertNull(HtmlBlockPanel.findFragmentTarget(doc, "onlyInput"));
    assertSame(doc.getElementById("section 1"), HtmlBlockPanel.findFragmentTarget(doc, "section%201"));
    assertSame(doc.getElementById("anchorSpace"), HtmlBlockPanel.findFragmentTarget(doc, "anchor%202"));
    assertSame(doc.getElementById("c++"), HtmlBlockPanel.findFragmentTarget(doc, "c++"));
    // Raw match takes priority over percent-decoded fallback
    assertSame(doc.getElementById("raw%20id"), HtmlBlockPanel.findFragmentTarget(doc, "raw%20id"));
    assertNull(HtmlBlockPanel.findFragmentTarget(doc, ""));
    assertNull(HtmlBlockPanel.findFragmentTarget(doc, null));
  }

  @Test
  void scrollToFragmentScrollsDefaultHtmlViewportDownUpToTopAndIgnoresMissing() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:400px'>top</div>"
        + "<div id='s1' style='height:50px'>Section 1</div>"
        + "<div style='height:600px'>middle</div>"
        + "<div id='s2' style='height:50px'>Section 2</div>"
        + "<div style='height:600px'>bottom</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/page.html", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    assertTrue(rootBlock.isScrollable());
    assertFalse(htmlBlock.isScrollable());
    assertEquals(0, scrollOffsetY(rootBlock));

    // Scroll down to #s2
    scrollToFragmentOnEdt(lp.panel, "s2");
    final int s2Scroll = scrollOffsetY(rootBlock);
    assertTrue(Math.abs(s2Scroll - px(1050)) <= 2,
        "Expected scroll near " + px(1050) + " for #s2, was " + s2Scroll);
    SwingUtilities.invokeAndWait(() -> {
      final Rectangle bounds = lp.panel.getNodeBounds(lp.doc.getElementById("s2"), false);
      assertNotNull(bounds);
      assertTrue(Math.abs(bounds.y) <= 2, "Target #s2 should be near top of viewport, y=" + bounds.y);
    });

    // Missing fragment must preserve current scroll offset
    scrollToFragmentOnEdt(lp.panel, "does-not-exist");
    assertEquals(s2Scroll, scrollOffsetY(rootBlock));

    // Scroll back up to #s1
    scrollToFragmentOnEdt(lp.panel, "s1");
    final int s1Scroll = scrollOffsetY(rootBlock);
    assertTrue(Math.abs(s1Scroll - px(400)) <= 2 && s1Scroll < s2Scroll,
        "Expected scroll near " + px(400) + " for #s1, was " + s1Scroll);

    // Empty fragment scrolls to top
    scrollToFragmentOnEdt(lp.panel, "");
    assertEquals(0, scrollOffsetY(rootBlock));

    // Scroll down again then #TOP scrolls back to top
    scrollToFragmentOnEdt(lp.panel, "s2");
    assertTrue(scrollOffsetY(rootBlock) > 0);
    scrollToFragmentOnEdt(lp.panel, "TOP");
    assertEquals(0, scrollOffsetY(rootBlock));
  }

  @Test
  void scrollToFragmentWorksWhenHtmlOverflowIsVisibleUsingRootBlock() throws Exception {
    final String html = "<!DOCTYPE html><html style='overflow:visible'><body style='margin:0'>"
        + "<div style='height:800px'>spacer</div>"
        + "<div id='target' style='height:50px'>Target</div>"
        + "<div style='height:400px'>tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/page.html", html);
    assertTrue(lp.panel.rblock.isScrollable());

    scrollToFragmentOnEdt(lp.panel, "target");
    assertTrue(Math.abs(scrollOffsetY(lp.panel.rblock) - px(800)) <= 2);
  }

  @Test
  void scrollToFragmentScrollsBothNestedOverflowContainerAndOuterDocument() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:500px'>outer spacer</div>"
        + "<div id='scroller' style='overflow:auto; height:150px; width:300px'>"
        + "  <div style='height:400px'>inner spacer</div>"
        + "  <div id='nested' style='height:40px'>Nested</div>"
        + "  <div style='height:300px'>inner tail</div>"
        + "</div>"
        + "<div style='height:500px'>outer tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/page.html", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    final RBlock scrollerBlock = rblockFor(lp.doc.getElementById("scroller"));
    assertTrue(rootBlock.isScrollable());
    assertFalse(htmlBlock.isScrollable());
    assertTrue(scrollerBlock.isScrollable());

    scrollToFragmentOnEdt(lp.panel, "nested");
    assertTrue(scrollOffsetY(scrollerBlock) >= px(200), "Inner scroller should scroll to #nested");
    assertTrue(scrollOffsetY(rootBlock) >= px(300), "Outer document should scroll #scroller into view");
  }

  @Test
  void scrollToFragmentHandlesInlineEmptyAnchorRelativeAbsoluteAndHiddenTargets() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:400px'>spacer</div>"
        + "<a name='empty-anchor'></a>"
        + "<div style='height:300px'>spacer2</div>"
        + "<p><span id='inline'>Inline Target</span></p>"
        + "<div style='height:300px'>spacer3</div>"
        + "<div id='rel' style='position:relative; top:10px; height:30px'>Relative</div>"
        + "<div style='position:relative; height:600px'>"
        + "  <div id='abs' style='position:absolute; top:450px; height:30px'>Absolute</div>"
        + "</div>"
        + "<div id='hidden' style='display:none; height:30px'>Hidden</div>"
        + "<div style='height:800px'>tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/page.html", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    assertFalse(htmlBlock.isScrollable());

    scrollToFragmentOnEdt(lp.panel, "empty-anchor");
    final int anchorScroll = scrollOffsetY(rootBlock);
    assertTrue(anchorScroll >= px(350));

    scrollToFragmentOnEdt(lp.panel, "inline");
    final int inlineScroll = scrollOffsetY(rootBlock);
    assertTrue(inlineScroll > anchorScroll);

    scrollToFragmentOnEdt(lp.panel, "rel");
    final int relScroll = scrollOffsetY(rootBlock);
    assertTrue(relScroll > inlineScroll);

    scrollToFragmentOnEdt(lp.panel, "abs");
    final int absScroll = scrollOffsetY(rootBlock);
    assertTrue(absScroll > relScroll);
    SwingUtilities.invokeAndWait(() -> {
      final Rectangle bounds = lp.panel.getNodeBounds(lp.doc.getElementById("abs"), false);
      assertNotNull(bounds);
      assertTrue(Math.abs(bounds.y) <= 2, "Target #abs should be near top of viewport, y=" + bounds.y);
    });

    scrollToFragmentOnEdt(lp.panel, "hidden");
    assertEquals(absScroll, scrollOffsetY(rootBlock));
  }

  @Test
  void initialLoadWithFragmentScrollsDuringDoLayout() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:900px'>spacer</div>"
        + "<div id='s2' style='height:50px'>Section 2</div>"
        + "<div style='height:500px'>tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/page.html#s2", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    assertFalse(htmlBlock.isScrollable());
    assertTrue(Math.abs(scrollOffsetY(rootBlock) - px(900)) <= 2);
  }

  @Test
  void updateDocumentUrlForFragmentUpdatesMatchingUrlAndRejectsMismatchedBase() throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext();
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, new StubRendererContext(uac));
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader("<html></html>"), "https://example.com/page.html"));

    final URL fragUrl = new URL("https://example.com/page.html#sec1");
    doc.updateDocumentURLForFragment(fragUrl);
    assertEquals(fragUrl, doc.getDocumentURL());
    assertEquals("https://example.com/page.html#sec1", doc.getDocumentURI());

    final URL otherUrl = new URL("https://example.com/other.html#sec1");
    assertThrows(IllegalArgumentException.class, () -> doc.updateDocumentURLForFragment(otherUrl));
  }

  @Test
  void scrollToTableRowAndRowGroupWithTextAndEmptyCellsHonorsAlignment() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:500px'>top</div>"
        + "<table cellpadding='0' cellspacing='0'>"
        + "<tbody id='body-rows'>"
        + "  <tr id='text-row'><td style='height:40px'>Text Row</td></tr>"
        + "  <tr style='height:400px'><td>Middle Row</td></tr>"
        + "  <tr id='empty-row'><td style='height:30px'></td></tr>"
        + "</tbody>"
        + "</table>"
        + "<div style='height:600px'>tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/table.html", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    assertFalse(htmlBlock.isScrollable());
    final Element textRow = lp.doc.getElementById("text-row");
    final Element emptyRow = lp.doc.getElementById("empty-row");
    final Element tbody = lp.doc.getElementById("body-rows");

    // START alignment on text row
    SwingUtilities.invokeAndWait(() -> lp.panel.scrollTo(textRow, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST));
    final int textStartScroll = scrollOffsetY(rootBlock);
    assertTrue(Math.abs(textStartScroll - px(500)) <= 4,
        "Expected scroll near " + px(500) + " for #text-row, was " + textStartScroll);

    // START alignment on empty-cell row
    SwingUtilities.invokeAndWait(() -> lp.panel.scrollTo(emptyRow, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST));
    final int emptyStartScroll = scrollOffsetY(rootBlock);
    assertTrue(emptyStartScroll > textStartScroll,
        "Empty-cell <tr> should scroll past #text-row, was " + emptyStartScroll);

    // END alignment puts bottom of #empty-row at bottom of viewport (differs from START)
    SwingUtilities.invokeAndWait(() -> lp.panel.scrollTo(emptyRow, ScrollLogicalPosition.END, ScrollLogicalPosition.NEAREST));
    final int emptyEndScroll = scrollOffsetY(rootBlock);
    assertTrue(emptyEndScroll < emptyStartScroll,
        "END alignment should scroll less than START for a short row, was " + emptyEndScroll);

    // CENTER alignment places it between END and START
    SwingUtilities.invokeAndWait(() -> lp.panel.scrollTo(emptyRow, ScrollLogicalPosition.CENTER, ScrollLogicalPosition.NEAREST));
    final int emptyCenterScroll = scrollOffsetY(rootBlock);
    assertTrue(emptyCenterScroll > emptyEndScroll && emptyCenterScroll < emptyStartScroll,
        "CENTER alignment should be between END and START, was " + emptyCenterScroll);

    // NEAREST when #empty-row is already visible preserves current scroll
    SwingUtilities.invokeAndWait(() -> lp.panel.scrollTo(emptyRow, ScrollLogicalPosition.NEAREST, ScrollLogicalPosition.NEAREST));
    assertEquals(emptyCenterScroll, scrollOffsetY(rootBlock));

    // tbody target scrolls cleanly to top of tbody
    SwingUtilities.invokeAndWait(() -> lp.panel.scrollTo(tbody, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST));
    assertTrue(Math.abs(scrollOffsetY(rootBlock) - textStartScroll) <= 4);
  }

  @Test
  void scrollToFragmentScrollsNestedScrollableRFlexAndOuterDocument() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div style='height:300px'>outer spacer</div>"
        + "<div id='flexScroller' style='display:flex; flex-direction:column; overflow:auto; height:120px; width:300px;'>"
        + "  <div style='height:250px; flex-shrink:0;'>flex spacer</div>"
        + "  <div id='flexTarget' style='height:40px; flex-shrink:0;'>Flex Target</div>"
        + "  <div style='height:250px; flex-shrink:0;'>flex tail</div>"
        + "</div>"
        + "<div style='height:400px'>outer tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/flex-frag.html", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    final ScrollableRenderable flexScroller = assertInstanceOf(ScrollableRenderable.class,
        ((HTMLElementImpl) lp.doc.getElementById("flexScroller")).getUINode());
    assertTrue(rootBlock.isScrollable());
    assertFalse(htmlBlock.isScrollable());
    assertTrue(flexScroller.isScrollable());

    scrollToFragmentOnEdt(lp.panel, "flexTarget");
    assertTrue(-flexScroller.getScrollContentOrigin().y >= px(200),
        "Inner RFlex should scroll to #flexTarget, originY=" + flexScroller.getScrollContentOrigin().y);
    assertTrue(scrollOffsetY(rootBlock) >= px(200),
        "Outer document should scroll #flexScroller into view, offset=" + scrollOffsetY(rootBlock));
  }

  @Test
  void mouseWheelScrollsNestedRFlexAndBubblesToOuterDocumentAtLimit() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0'>"
        + "<div id='flexScroller' style='display:flex; flex-direction:column; overflow:auto; height:100px; width:300px;'>"
        + "  <div style='height:150px; flex-shrink:0;'>top</div>"
        + "  <div style='height:150px; flex-shrink:0;'>bottom</div>"
        + "</div>"
        + "<div style='height:500px'>outer tail</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/flex-wheel.html", html);
    final RBlock rootBlock = lp.panel.rblock;
    final RBlock htmlBlock = rblockFor(lp.doc.getDocumentElement());
    final ScrollableRenderable flexScroller = assertInstanceOf(ScrollableRenderable.class,
        ((HTMLElementImpl) lp.doc.getElementById("flexScroller")).getUINode());
    assertTrue(rootBlock.isScrollable());
    assertFalse(htmlBlock.isScrollable());
    assertTrue(flexScroller.isScrollable());
    assertEquals(0, flexScroller.getScrollContentOrigin().y);
    assertEquals(0, scrollOffsetY(rootBlock));

    // Wheel down inside RFlex scrolls RFlex without scrolling outer document
    SwingUtilities.invokeAndWait(() -> lp.panel.dispatchEvent(new MouseWheelEvent(
        lp.panel, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0,
        50, 50, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 2, 1)));
    assertTrue(flexScroller.getScrollContentOrigin().y < 0, "Expected RFlex to scroll on wheel down");
    assertEquals(0, scrollOffsetY(rootBlock));

    // Scroll RFlex to bottom, then wheel down must bubble to outer document
    SwingUtilities.invokeAndWait(() -> {
      flexScroller.scrollTo(new Rectangle(0, 5000, 1, 1), false, false);
      lp.panel.dispatchEvent(new MouseWheelEvent(
          lp.panel, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0,
          50, 50, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1));
    });
    assertTrue(scrollOffsetY(rootBlock) > 0, "Expected wheel to bubble to outer document at RFlex bottom");
  }

  @Test
  void getSelectionTextExtractsAcrossFlexItemsInHtmlBlockPanel() throws Exception {
    final String html = "<!DOCTYPE html><html><body style='margin:0; font-size:14px;'>"
        + "<div id='row' style='display:flex; width:300px;'>"
        + "  <div id='a' style='width:100px;'>Alpha</div>"
        + "  <div id='b' style='width:100px;'>Beta</div>"
        + "</div>"
        + "</body></html>";
    final LaidOutPanel lp = createAndLayout("https://example.com/flex-sel.html", html);
    final AtomicReference<String> selectedRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final RenderableSpot start = lp.panel.getRootRenderable().getLowestRenderableSpot(2, 5);
      final RenderableSpot end = lp.panel.getRootRenderable().getLowestRenderableSpot(180, 5);
      lp.panel.setSelectionStart(start);
      lp.panel.setSelectionEnd(end);
      selectedRef.set(lp.panel.getSelectionText());
    });
    final String selected = selectedRef.get();
    assertNotNull(selected);
    assertTrue(selected.contains("Alpha") && selected.contains("Beta"),
        "Expected Alpha and Beta in selection text, got: " + selected);
    assertTrue(selected.indexOf("Alpha") < selected.indexOf("Beta"),
        "Expected Alpha before Beta, got: " + selected);
  }
}
