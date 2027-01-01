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
package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLSvgElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.NetworkRequestEvent;
import org.lobobrowser.ua.NetworkRequestListener;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Document;
import org.w3c.dom.html.HTMLElement;

class InlineSvgLayoutTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private final AtomicInteger repaintCount = new AtomicInteger();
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
      this.repaintCount.incrementAndGet();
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
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/svg.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    doc.primeNodeData();
    return doc;
  }

  private static RBlock layoutRoot(final HTMLDocumentImpl doc, final int width, final int height) {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final StubRenderableContainer container = new StubRenderableContainer(width, height);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
    root.layout(width, height, false);
    root.updateWidgetBounds(0, 0);
    return root;
  }

  private static BufferedImage paintToImage(final RBlock root, final int width, final int height) {
    final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setClip(0, 0, width, height);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      root.paint(g);
    } finally {
      g.dispose();
    }
    return img;
  }

  @Test
  void inlineSvgSizesFromAttributesAndPaintsInsideBox() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="s" width="40" height="20" viewBox="0 0 40 20">
              <rect x="0" y="0" width="40" height="20" fill="#ff0000"/>
            </svg>
          </body>
        </html>
        """);
    final RBlock root = layoutRoot(doc, 400, 300);
    final HTMLSvgElementImpl svgEl = assertInstanceOf(HTMLSvgElementImpl.class, doc.getElementById("s"));
    final RSvgControl rsvg = assertInstanceOf(RSvgControl.class, svgEl.getUINode());

    final int expW = HtmlValues.scaleToDevicePixels(40);
    final int expH = HtmlValues.scaleToDevicePixels(20);
    assertEquals(expW, rsvg.getWidth());
    assertEquals(expH, rsvg.getHeight());
    assertTrue(rsvg.isReplacedElement());

    final BufferedImage img = paintToImage(root, 100, 100);
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), new Color(img.getRGB(expW / 2, expH / 2), true));
  }

  @Test
  void cssRuleOverridesAttributesAndSingleAxisDerivesAspectRatio() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head>
            <style>
              body { margin: 0; }
              #override { width: 100px; height: 60px; }
              #ratio { width: 80px; }
            </style>
          </head>
          <body>
            <svg id="override" width="20" height="20" viewBox="0 0 20 20"></svg>
            <svg id="ratio" viewBox="0 0 100 50"></svg>
            <svg id="bare"></svg>
          </body>
        </html>
        """);
    layoutRoot(doc, 800, 600);

    final RSvgControl override = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("override")).getUINode());
    assertEquals(HtmlValues.scaleToDevicePixels(100), override.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(60), override.getHeight());

    final RSvgControl ratio = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("ratio")).getUINode());
    assertEquals(HtmlValues.scaleToDevicePixels(80), ratio.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(40), ratio.getHeight());

    final RSvgControl bare = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("bare")).getUINode());
    assertEquals(HtmlValues.scaleToDevicePixels(300), bare.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(150), bare.getHeight());
  }

  @Test
  void displayBlockDisplayNoneAndFlexItemWork() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="blk" style="display: block" width="40" height="20"></svg>
            <svg id="hidden" style="display: none" width="40" height="20"></svg>
            <div style="display: flex">
              <svg id="flexSvg" width="40" height="20"></svg>
            </div>
          </body>
        </html>
        """);
    layoutRoot(doc, 400, 300);

    final RSvgControl blk = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("blk")).getUINode());
    assertEquals(HtmlValues.scaleToDevicePixels(40), blk.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(20), blk.getHeight());

    final UINode hiddenNode = ((HTMLElementImpl) doc.getElementById("hidden")).getUINode();
    assertNull(hiddenNode);

    final RSvgControl flexSvg = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("flexSvg")).getUINode());
    assertEquals(HtmlValues.scaleToDevicePixels(40), flexSvg.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(20), flexSvg.getHeight());
  }

  @Test
  void currentColorInheritsFromHtmlParentAndPaddingBorderInsetContentBox() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head>
            <style>
              body { margin: 0; }
              #wrap { color: #0000ff; }
              #s { padding: 10px; border: 4px solid #ff0000; }
            </style>
          </head>
          <body>
            <div id="wrap">
              <svg id="s" width="40" height="20" viewBox="0 0 40 20">
                <rect x="0" y="0" width="40" height="20" fill="currentColor"/>
              </svg>
            </div>
          </body>
        </html>
        """);
    final RBlock root = layoutRoot(doc, 400, 300);
    final RSvgControl rsvg = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("s")).getUINode());

    final int pad = HtmlValues.scaleToDevicePixels(10);
    final int bor = HtmlValues.scaleToDevicePixels(4);
    final int contentW = HtmlValues.scaleToDevicePixels(40);
    final int contentH = HtmlValues.scaleToDevicePixels(20);
    final Insets insets = rsvg.getWidgetInsets();
    assertEquals(pad + bor, insets.left);
    assertEquals(pad + bor, insets.top);
    assertEquals(contentW + 2 * (pad + bor), rsvg.getWidth());
    assertEquals(contentH + 2 * (pad + bor), rsvg.getHeight());

    final BufferedImage img = paintToImage(root, 120, 120);
    final int cx = pad + bor + contentW / 2;
    final int cy = pad + bor + contentH / 2;
    assertEquals(new Color(0x00, 0x00, 0xff, 0xff), new Color(img.getRGB(cx, cy), true));
  }

  @Test
  void defaultOverflowHiddenClipsOutsideBoxAndFirstLetterSkipsSvg() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="clip" width="20" height="20" viewBox="0 0 20 20">
              <rect x="0" y="0" width="60" height="60" fill="#00ff00"/>
            </svg>
            <p id="p"><svg width="10" height="10"><title>T</title></svg>Hello</p>
          </body>
        </html>
        """);
    final RBlock root = layoutRoot(doc, 400, 300);
    final int boxW = HtmlValues.scaleToDevicePixels(20);
    final int boxH = HtmlValues.scaleToDevicePixels(20);

    final BufferedImage img = paintToImage(root, 100, 100);
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), new Color(img.getRGB(boxW / 2, boxH / 2), true));
    assertEquals(0, (img.getRGB(boxW + 10, boxH / 2) >>> 24) & 0xFF);

    final HTMLElementImpl p = (HTMLElementImpl) doc.getElementById("p");
    final FirstLetterLocator.Plan plan = FirstLetterLocator.locate(p, List.of(p), new FakeUserAgentContext());
    assertNull(plan);
  }

  @Test
  void stylesheetRulesVarsImportantAndNestedSvgStyleCascadeProperly() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head>
            <style>
              body { margin: 0; }
              :root { --accent: #ff00ff; }
              .box { fill: #00ff00; stroke: #0000ff; stroke-width: 4; }
              svg > g .inner { fill: var(--accent); }
              #imp { fill: #00ff00 !important; }
              #norm { fill: #00ff00; }
            </style>
          </head>
          <body>
            <svg width="100" height="40" viewBox="0 0 100 40">
              <style>.nested { fill: #008000; }</style>
              <rect class="box" x="0" y="0" width="20" height="20" fill="#ff0000"/>
              <g><rect class="inner" x="20" y="0" width="20" height="20"/></g>
              <rect id="imp" x="40" y="0" width="20" height="20" style="fill: #ff0000" fill="#0000ff"/>
              <rect id="norm" x="60" y="0" width="20" height="20" style="fill: #ff0000" fill="#0000ff"/>
              <rect class="nested" x="80" y="0" width="20" height="20"/>
            </svg>
          </body>
        </html>
        """);
    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = paintToImage(root, 100, 50);

    final int h = HtmlValues.scaleToDevicePixels(40);
    final int cy = Math.max(1, h / 4);
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), new Color(img.getRGB(HtmlValues.scaleToDevicePixels(10), cy), true));
    assertEquals(new Color(0xff, 0x00, 0xff, 0xff), new Color(img.getRGB(HtmlValues.scaleToDevicePixels(30), cy), true));
    // !important stylesheet rule beats inline style.
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), new Color(img.getRGB(HtmlValues.scaleToDevicePixels(50), cy), true));
    // Inline style beats normal stylesheet rule.
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), new Color(img.getRGB(HtmlValues.scaleToDevicePixels(70), cy), true));
    // Nested <style> inside <svg>.
    assertEquals(new Color(0x00, 0x80, 0x00, 0xff), new Color(img.getRGB(HtmlValues.scaleToDevicePixels(90), cy), true));
  }

  @Test
  void htmlCrossSvgSpriteWithCssStyledGradientStopsClipAndMask() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head>
            <style>
              body { margin: 0; }
              .stop1 { stop-color: #ff0000; }
              .stop2 { stop-color: #ff0000; }
              .sp-fill { fill: url(#grad); }
            </style>
          </head>
          <body>
            <svg style="display: none">
              <defs>
                <linearGradient id="grad">
                  <stop class="stop1" offset="0%"/>
                  <stop class="stop2" offset="100%"/>
                </linearGradient>
                <symbol id="sp" viewBox="0 0 20 20">
                  <rect class="sp-fill" x="0" y="0" width="20" height="20"/>
                </symbol>
                <clipPath id="halfClip">
                  <rect x="0" y="0" width="20" height="40"/>
                </clipPath>
              </defs>
            </svg>
            <svg width="40" height="40" viewBox="0 0 40 40">
              <use href="#sp" width="40" height="40" clip-path="url(#halfClip)"/>
            </svg>
          </body>
        </html>
        """);
    final RBlock root = layoutRoot(doc, 100, 100);
    final BufferedImage img = paintToImage(root, 60, 60);

    final int leftX = HtmlValues.scaleToDevicePixels(10);
    final int rightX = HtmlValues.scaleToDevicePixels(30);
    final int midY = HtmlValues.scaleToDevicePixels(20);
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), new Color(img.getRGB(leftX, midY), true));
    assertEquals(0, (img.getRGB(rightX, midY) >>> 24) & 0xFF);
  }

  @Test
  void cssStyledTextTspanVarsAndAnchorRenderInInlineSvg() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head>
            <style>
              body { margin: 0; font-family: Monospaced; }
              :root { --txt-color: #00ff00; }
              svg text { font-size: 32px; font-weight: bold; text-anchor: middle; dominant-baseline: central; }
              .accent { fill: var(--txt-color); }
            </style>
          </head>
          <body>
            <svg width="240" height="80" viewBox="0 0 240 80">
              <text x="120" y="40">
                <a href="https://example.invalid"><tspan class="accent">LINK</tspan></a>
              </text>
            </svg>
          </body>
        </html>
        """);
    final RBlock root = layoutRoot(doc, 260, 120);
    final int w = HtmlValues.scaleToDevicePixels(240);
    final int h = HtmlValues.scaleToDevicePixels(80);
    final BufferedImage img = paintToImage(root, w + 10, h + 10);

    int greenPixels = 0;
    int leftGreen = 0;
    int rightGreen = 0;
    final int midX = w / 2;
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        final int argb = img.getRGB(x, y);
        if (((argb >>> 24) & 0xFF) < 128) {
          continue;
        }
        final int r = (argb >>> 16) & 0xFF;
        final int g = (argb >>> 8) & 0xFF;
        final int b = argb & 0xFF;
        if (g > 200 && r < 50 && b < 50) {
          greenPixels++;
          if (x < midX) {
            leftGreen++;
          } else {
            rightGreen++;
          }
        }
      }
    }
    assertTrue(greenPixels > 60, "expected CSS var(--txt-color) green text pixels, got " + greenPixels);
    assertTrue(leftGreen > 15 && rightGreen > 15, "text-anchor: middle should center text around midX");
  }

  private static final class ManualImageRequest implements NetworkRequest {
    private final List<NetworkRequestListener> listeners = new CopyOnWriteArrayList<>();
    private final CountDownLatch sentLatch = new CountDownLatch(1);
    private volatile int readyState = STATE_UNINITIALIZED;
    private volatile int status;
    private volatile @NonNull ImageResponse imageResponse = new ImageResponse();
    private volatile byte[] responseBytes = new byte[0];
    private volatile String contentType;
    private volatile URL url;

    boolean awaitSent(final long timeout, final TimeUnit unit) throws InterruptedException {
      return this.sentLatch.await(timeout, unit);
    }

    void completeWith(final BufferedImage image) {
      this.status = 200;
      this.imageResponse = new ImageResponse(ImageResponse.State.loaded, image);
      this.readyState = STATE_COMPLETE;
      for (final NetworkRequestListener listener : this.listeners) {
        listener.readyStateChanged(new NetworkRequestEvent(this, STATE_COMPLETE));
      }
    }

    void completeWithBytes(final byte[] bytes, final String contentType) {
      this.status = 200;
      this.responseBytes = bytes;
      this.contentType = contentType;
      this.imageResponse = new ImageResponse(ImageResponse.State.error, null);
      this.readyState = STATE_COMPLETE;
      for (final NetworkRequestListener listener : this.listeners) {
        listener.readyStateChanged(new NetworkRequestEvent(this, STATE_COMPLETE));
      }
    }

    @Override
    public int getReadyState() {
      return this.readyState;
    }

    @Override
    public String getResponseText() {
      return "";
    }

    @Override
    public Document getResponseXML() {
      return null;
    }

    @Override
    public @NonNull ImageResponse getResponseImage() {
      return this.imageResponse;
    }

    @Override
    public byte[] getResponseBytes() {
      return this.responseBytes;
    }

    @Override
    public int getStatus() {
      return this.status;
    }

    @Override
    public String getStatusText() {
      return this.status == 200 ? "OK" : "";
    }

    @Override
    public void abort() {
      this.readyState = STATE_ABORTED;
    }

    @Override
    public String getAllResponseHeaders(final List<String> excludedHeadersLowerCase) {
      return "";
    }

    @Override
    public String getResponseHeader(final String headerName) {
      return "Content-Type".equalsIgnoreCase(headerName) ? this.contentType : null;
    }

    @Override
    public void open(final String method, final String url) {
      this.readyState = STATE_LOADING;
    }

    @Override
    public void open(final String method, final @NonNull URL url) {
      this.url = url;
      this.readyState = STATE_LOADING;
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag) {
      this.url = url;
      this.readyState = STATE_LOADING;
    }

    @Override
    public void open(final String method, final String url, final boolean asyncFlag, final String integrity) {
      this.readyState = STATE_LOADING;
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName) {
      this.url = url;
      this.readyState = STATE_LOADING;
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName,
        final String password, final String integrity) {
      this.url = url;
      this.readyState = STATE_LOADING;
    }

    @Override
    public void send(final String content, final UserAgentContext.Request requestType) {
      this.readyState = STATE_INTERACTIVE;
      this.sentLatch.countDown();
    }

    @Override
    public void addNetworkRequestListener(final NetworkRequestListener listener) {
      this.listeners.add(listener);
    }

    @Override
    public Optional<URL> getURL() {
      return Optional.ofNullable(this.url);
    }

    @Override
    public boolean isAsnyc() {
      return true;
    }

    @Override
    public void addRequestedHeader(final String header, final String value) {
    }
  }

  private static HTMLDocumentImpl parseHtmlWithUac(final String html, final UserAgentContext uac) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final InputSourceImpl source = new InputSourceImpl(new StringReader(html), "https://example.invalid/test.html");
    return (HTMLDocumentImpl) builder.parse(source);
  }

  @Test
  @Timeout(5)
  void svgImageLoadsAsynchronouslyTracksReadinessAndRepaints() throws Exception {
    final AtomicReference<ManualImageRequest> pendingReq = new AtomicReference<>();
    final AtomicInteger permittedChecks = new AtomicInteger();
    final UserAgentContext uac = new FakeUserAgentContext(false, true, false) {
      @Override
      public boolean isRequestPermitted(final Request request) {
        if (request.kind == RequestKind.Image) {
          permittedChecks.incrementAndGet();
          return true;
        }
        return false;
      }

      @Override
      public NetworkRequest createHttpRequest() {
        final ManualImageRequest req = new ManualImageRequest();
        pendingReq.set(req);
        return req;
      }
    };

    final HTMLDocumentImpl doc = parseHtmlWithUac("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="s" width="60" height="40" viewBox="0 0 60 40">
              <image href="https://example.invalid/pic.png" x="0" y="0" width="60" height="40"/>
            </svg>
          </body>
        </html>
        """, uac);

    final StubRenderableContainer container = new StubRenderableContainer(100, 100);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
    root.layout(100, 100, false);
    root.updateWidgetBounds(0, 0);

    final RSvgControl rsvg = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("s")).getUINode());
    assertNotNull(pendingReq.get(), "allowed SVG <image> should issue a NetworkRequest");
    assertTrue(permittedChecks.get() >= 1, "isRequestPermitted must be checked for RequestKind.Image");
    assertFalse(rsvg.isReadyToPaint(), "should not be ready while SVG <image> load is in-flight");

    final BufferedImage green = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D gg = green.createGraphics();
    try {
      gg.setColor(Color.GREEN);
      gg.fillRect(0, 0, 10, 10);
    } finally {
      gg.dispose();
    }

    pendingReq.get().completeWith(green);
    SwingUtilities.invokeAndWait(() -> {
    });

    assertTrue(rsvg.isReadyToPaint(), "should be ready after SVG <image> completes");
    assertTrue(container.repaintCount.get() >= 1, "should trigger repaint after SVG <image> decodes");

    final BufferedImage out = paintToImage(root, 80, 60);
    final int cx = HtmlValues.scaleToDevicePixels(30);
    final int cy = HtmlValues.scaleToDevicePixels(20);
    assertEquals(Color.GREEN.getRGB(), out.getRGB(cx, cy));
  }

  @Test
  @Timeout(5)
  void svgImageDeniedByFirewallNeverIssuesRequestAndStaysReady() throws Exception {
    final AtomicInteger requestCount = new AtomicInteger();
    final UserAgentContext uac = new FakeUserAgentContext(false, true, false) {
      @Override
      public boolean isRequestPermitted(final Request request) {
        return false;
      }

      @Override
      public NetworkRequest createHttpRequest() {
        requestCount.incrementAndGet();
        throw new AssertionError("createHttpRequest must not be called when firewall denies request");
      }
    };

    final HTMLDocumentImpl doc = parseHtmlWithUac("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="s" width="60" height="40" viewBox="0 0 60 40">
              <image href="https://example.invalid/blocked.png" x="0" y="0" width="60" height="40"/>
            </svg>
          </body>
        </html>
        """, uac);

    final RBlock root = layoutRoot(doc, 100, 100);
    final RSvgControl rsvg = assertInstanceOf(RSvgControl.class, ((HTMLElementImpl) doc.getElementById("s")).getUINode());
    assertEquals(0, requestCount.get());
    assertTrue(rsvg.isReadyToPaint());

    final BufferedImage out = paintToImage(root, 80, 60);
    final int cx = HtmlValues.scaleToDevicePixels(30);
    final int cy = HtmlValues.scaleToDevicePixels(20);
    assertEquals(0, (out.getRGB(cx, cy) >>> 24) & 0xFF);
  }

  private static final class RecordingRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;
    URL lastUrl;
    String lastTarget;
    int clickCount;
    Optional<Cursor> lastCursor = Optional.empty();

    RecordingRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return this.uac;
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
      this.clickCount++;
      this.lastUrl = url;
      this.lastTarget = target;
    }

    @Override
    public void setCursor(final Optional<Cursor> cursorOpt) {
      this.lastCursor = cursorOpt == null ? Optional.empty() : cursorOpt;
    }

    @Override
    public void setJobFinishedHandler(final Runnable handler) {
    }

    @Override
    public void jobsFinished() {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final org.lobobrowser.html.FormInput[] formInputs) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  private static HTMLDocumentImpl parseHtmlWithContexts(
      final String html,
      final UserAgentContext uac,
      final HtmlRendererContext rcontext) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final InputSourceImpl source = new InputSourceImpl(new StringReader(html), "https://example.invalid/page.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(source);
    doc.primeNodeData();
    return doc;
  }

  private static MouseEvent mouseEvent(final int id, final int x, final int y) {
    return new MouseEvent(new JPanel(), id, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1);
  }

  @Test
  void clickingSvgAnchorNavigatesWhileEmptySpaceDoesNot() throws Exception {
    final UserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final HTMLDocumentImpl doc = parseHtmlWithContexts("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="s" width="100" height="60" viewBox="0 0 100 60">
              <a href="https://example.invalid/dest" target="_blank">
                <rect x="10" y="10" width="30" height="30" fill="#ff0000"/>
              </a>
            </svg>
          </body>
        </html>
        """, uac, rcontext);

    final StubRenderableContainer container = new StubRenderableContainer(120, 80);
    final RBlock root = new RBlock(doc, 0, uac, rcontext, STUB_FRAME_CONTEXT, container);
    root.layout(120, 80, false);
    root.updateWidgetBounds(0, 0);

    final int missX = HtmlValues.scaleToDevicePixels(75);
    final int missY = HtmlValues.scaleToDevicePixels(30);
    final RenderableSpot missSpot = root.hitTest(missX, missY);
    assertNotNull(missSpot);
    HtmlController.getInstance().onMouseClick(missSpot.renderable.getModelNode(),
        mouseEvent(MouseEvent.MOUSE_CLICKED, missX, missY), missX, missY);
    assertEquals(0, rcontext.clickCount);

    final int hitX = HtmlValues.scaleToDevicePixels(25);
    final int hitY = HtmlValues.scaleToDevicePixels(25);
    final RenderableSpot hitSpot = root.hitTest(hitX, hitY);
    assertNotNull(hitSpot);
    HtmlController.getInstance().onMouseClick(hitSpot.renderable.getModelNode(),
        mouseEvent(MouseEvent.MOUSE_CLICKED, hitX, hitY), hitX, hitY);
    assertEquals(1, rcontext.clickCount);
    assertEquals("https://example.invalid/dest", rcontext.lastUrl.toExternalForm());
    assertEquals("_blank", rcontext.lastTarget);
  }

  @Test
  void legacyXlinkHrefNavigatesAndUpdatesHoverCursorAndHoverFill() throws Exception {
    final UserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final HTMLDocumentImpl doc = parseHtmlWithContexts("""
        <html>
          <head>
            <style>
              body { margin: 0; color: #ff0000; }
              a:hover rect { fill: #00ff00; }
            </style>
          </head>
          <body>
            <svg id="s" width="80" height="40" viewBox="0 0 80 40">
              <a id="lnk" xlink:href="https://example.invalid/legacy">
                <rect id="r" x="0" y="0" width="80" height="40" fill="currentColor"/>
              </a>
            </svg>
          </body>
        </html>
        """, uac, rcontext);

    final StubRenderableContainer container = new StubRenderableContainer(100, 60);
    final RBlock root = new RBlock(doc, 0, uac, rcontext, STUB_FRAME_CONTEXT, container);
    root.layout(100, 60, false);
    root.updateWidgetBounds(0, 0);

    final int cx = HtmlValues.scaleToDevicePixels(40);
    final int cy = HtmlValues.scaleToDevicePixels(20);

    // svg a[href] UA rule preserves inherited color (#ff0000) instead of HTML blue.
    final BufferedImage before = paintToImage(root, 100, 60);
    assertEquals(new Color(0xff, 0x00, 0x00, 0xff), new Color(before.getRGB(cx, cy), true));

    final RenderableSpot hitSpot = root.hitTest(cx, cy);
    assertNotNull(hitSpot);
    final var hitNode = hitSpot.renderable.getModelNode();
    HtmlController.getInstance().onMouseOver(hitSpot.renderable, hitNode,
        mouseEvent(MouseEvent.MOUSE_MOVED, cx, cy), cx, cy, null);
    assertTrue(rcontext.lastCursor.isPresent());
    assertEquals(Cursor.HAND_CURSOR, rcontext.lastCursor.get().getType());

    final BufferedImage hovered = paintToImage(root, 100, 60);
    assertEquals(new Color(0x00, 0xff, 0x00, 0xff), new Color(hovered.getRGB(cx, cy), true));

    HtmlController.getInstance().onMouseOut(hitNode,
        mouseEvent(MouseEvent.MOUSE_MOVED, 0, 0), 0, 0, null);
    assertTrue(rcontext.lastCursor.isEmpty());

    HtmlController.getInstance().onMouseClick(hitNode,
        mouseEvent(MouseEvent.MOUSE_CLICKED, cx, cy), cx, cy);
    assertEquals(1, rcontext.clickCount);
    assertEquals("https://example.invalid/legacy", rcontext.lastUrl.toExternalForm());
  }

  private static UserAgentContext svgBytesUac(final AtomicReference<ManualImageRequest> pendingReq) {
    return new FakeUserAgentContext(false, true, false) {
      @Override
      public boolean isRequestPermitted(final Request request) {
        return request.kind == RequestKind.Image;
      }

      @Override
      public NetworkRequest createHttpRequest() {
        final ManualImageRequest req = new ManualImageRequest();
        pendingReq.set(req);
        return req;
      }
    }.withInternalCSSEnabled(true);
  }

  @Test
  @Timeout(5)
  void imgElementRendersSvgViaRasterizerFallback() throws Exception {
    final AtomicReference<ManualImageRequest> pendingReq = new AtomicReference<>();
    final CountDownLatch requestCreated = new CountDownLatch(1);
    final UserAgentContext uac = new FakeUserAgentContext(false, true, false) {
      @Override
      public boolean isRequestPermitted(final Request request) {
        return request.kind == RequestKind.Image;
      }

      @Override
      public NetworkRequest createHttpRequest() {
        final ManualImageRequest req = new ManualImageRequest();
        pendingReq.set(req);
        requestCreated.countDown();
        return req;
      }
    }.withInternalCSSEnabled(true);
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final HTMLDocumentImpl doc = parseHtmlWithContexts("""
        <html>
          <head><style>body { margin: 0; } img { display: block; }</style></head>
          <body><img id="i" src="https://example.invalid/icon.svg"></body>
        </html>
        """, uac, rcontext);

    final StubRenderableContainer container = new StubRenderableContainer(100, 100);
    final RBlock root = new RBlock(doc, 0, uac, rcontext, STUB_FRAME_CONTEXT, container);
    root.layout(100, 100, false);
    root.updateWidgetBounds(0, 0);

    doc.finishModifications();
    assertTrue(requestCreated.await(3, TimeUnit.SECONDS), "Timed out waiting for SVG <img> request");

    final byte[] svgBytes = """
        <svg xmlns="http://www.w3.org/2000/svg" width="40" height="20">
          <rect width="40" height="20" fill="#00ff00"/>
        </svg>
        """.getBytes(StandardCharsets.UTF_8);
    final ManualImageRequest req = pendingReq.get();
    assertNotNull(req);
    assertTrue(req.awaitSent(3, TimeUnit.SECONDS), "Timed out waiting for SVG <img> request send()");
    req.completeWithBytes(svgBytes, "image/svg+xml");
    SwingUtilities.invokeAndWait(() -> {
    });

    final RImgControl rimg = assertInstanceOf(RImgControl.class, ((HTMLElementImpl) doc.getElementById("i")).getUINode());
    rimg.invalidateLayoutUpTree();
    root.layout(100, 100, false);
    root.updateWidgetBounds(0, 0);

    assertEquals(HtmlValues.scaleToDevicePixels(40), rimg.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(20), rimg.getHeight());

    final BufferedImage out = paintToImage(root, 60, 40);
    assertEquals(Color.GREEN.getRGB(), out.getRGB(HtmlValues.scaleToDevicePixels(20), HtmlValues.scaleToDevicePixels(10)));
  }

  @Test
  @Timeout(5)
  void cssBackgroundImageRendersSvgViaRasterizerFallback() throws Exception {
    final AtomicReference<ManualImageRequest> pendingReq = new AtomicReference<>();
    final UserAgentContext uac = svgBytesUac(pendingReq);
    final HTMLDocumentImpl doc = parseHtmlWithUac("""
        <html>
          <head>
            <style>
              body { margin: 0; }
              #box { width: 40px; height: 40px; background-image: url("https://example.invalid/bg.svg"); }
            </style>
          </head>
          <body><div id="box"></div></body>
        </html>
        """, uac);

    final StubRenderableContainer container = new StubRenderableContainer(100, 100);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
    root.layout(100, 100, false);
    root.updateWidgetBounds(0, 0);

    final byte[] svgBytes = """
        <svg xmlns="http://www.w3.org/2000/svg" width="40" height="40">
          <rect width="40" height="40" fill="#0000ff"/>
        </svg>
        """.getBytes(StandardCharsets.UTF_8);
    assertNotNull(pendingReq.get());
    pendingReq.get().completeWithBytes(svgBytes, "image/svg+xml");
    SwingUtilities.invokeAndWait(() -> {
    });

    final BufferedImage out = paintToImage(root, 60, 60);
    assertEquals(Color.BLUE.getRGB(), out.getRGB(HtmlValues.scaleToDevicePixels(20), HtmlValues.scaleToDevicePixels(20)));
  }

  @Test
  @Timeout(5)
  void svgImageElementRendersNestedSvgViaRasterizerFallback() throws Exception {
    final AtomicReference<ManualImageRequest> pendingReq = new AtomicReference<>();
    final UserAgentContext uac = svgBytesUac(pendingReq);
    final HTMLDocumentImpl doc = parseHtmlWithUac("""
        <html>
          <head><style>body { margin: 0; }</style></head>
          <body>
            <svg id="s" width="60" height="40" viewBox="0 0 60 40">
              <image href="https://example.invalid/nested.svg" x="0" y="0" width="60" height="40"/>
            </svg>
          </body>
        </html>
        """, uac);

    final StubRenderableContainer container = new StubRenderableContainer(100, 100);
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT, container);
    root.layout(100, 100, false);
    root.updateWidgetBounds(0, 0);

    final byte[] svgBytes = """
        <svg xmlns="http://www.w3.org/2000/svg" width="60" height="40">
          <rect width="60" height="40" fill="#ff00ff"/>
        </svg>
        """.getBytes(StandardCharsets.UTF_8);
    assertNotNull(pendingReq.get());
    pendingReq.get().completeWithBytes(svgBytes, "image/svg+xml");
    SwingUtilities.invokeAndWait(() -> {
    });

    final BufferedImage out = paintToImage(root, 80, 60);
    assertEquals(Color.MAGENTA.getRGB(), out.getRGB(HtmlValues.scaleToDevicePixels(30), HtmlValues.scaleToDevicePixels(20)));
  }

  @Test
  void standaloneSvgMimeTypeFillsViewportWithoutHtmlWrapper() throws Exception {
    final UserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final InputSourceImpl is = new InputSourceImpl(
        new StringReader("""
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 50">
              <rect width="100" height="50" fill="#00ff00"/>
            </svg>
            """),
        "https://example.invalid/graphic");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, "image/svg+xml");
    doc.load();

    final HTMLSvgElementImpl svgEl = assertInstanceOf(HTMLSvgElementImpl.class, doc.getDocumentElement());
    assertNull(doc.getBody());

    final RBlock root = layoutRoot(doc, 200, 100);
    final RSvgControl rsvg = assertInstanceOf(RSvgControl.class, svgEl.getUINode());
    assertEquals(0, rsvg.getX());
    assertEquals(0, rsvg.getY());
    assertEquals(200, rsvg.getWidth());
    assertEquals(100, rsvg.getHeight());

    final BufferedImage out = paintToImage(root, 200, 100);
    assertEquals(Color.GREEN.getRGB(), out.getRGB(1, 1));
    assertEquals(Color.GREEN.getRGB(), out.getRGB(100, 50));
    assertEquals(Color.GREEN.getRGB(), out.getRGB(198, 98));
  }

  @Test
  void standaloneSvgExtensionWithEmptyContentTypeUsesExplicitSize() throws Exception {
    final UserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final InputSourceImpl is = new InputSourceImpl(
        new StringReader("""
            <svg xmlns="http://www.w3.org/2000/svg" width="80" height="40">
              <rect width="80" height="40" fill="#ff0000"/>
            </svg>
            """),
        "file:///test/icon.svg");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, "");
    doc.load();

    final HTMLSvgElementImpl svgEl = assertInstanceOf(HTMLSvgElementImpl.class, doc.getDocumentElement());
    assertNull(doc.getBody());

    final RBlock root = layoutRoot(doc, 200, 100);
    final RSvgControl rsvg = assertInstanceOf(RSvgControl.class, svgEl.getUINode());
    assertEquals(HtmlValues.scaleToDevicePixels(80), rsvg.getWidth());
    assertEquals(HtmlValues.scaleToDevicePixels(40), rsvg.getHeight());

    final BufferedImage out = paintToImage(root, 200, 100);
    assertEquals(Color.RED.getRGB(), out.getRGB(HtmlValues.scaleToDevicePixels(40), HtmlValues.scaleToDevicePixels(20)));
  }

  @Test
  void stylesheetCascadeAppliesPatternFillAndFilterUrl() throws Exception {
    final UserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final HTMLDocumentImpl doc = parseHtmlWithUac("""
        <html>
          <head>
            <style>
              body { margin: 0; }
              #target { fill: url(#pat); filter: url(#swap); }
            </style>
          </head>
          <body>
            <svg width="60" height="40" viewBox="0 0 60 40">
              <defs>
                <pattern id="pat" patternUnits="userSpaceOnUse" width="20" height="20">
                  <rect width="20" height="20" fill="#ff0000"/>
                </pattern>
                <filter id="swap">
                  <feColorMatrix type="matrix" values="0 0 0 0 0  1 0 0 0 0  0 0 0 0 0  0 0 0 1 0"/>
                </filter>
              </defs>
              <rect id="target" x="0" y="0" width="60" height="40"/>
            </svg>
          </body>
        </html>
        """, uac);

    final RBlock root = layoutRoot(doc, 80, 60);
    final BufferedImage out = paintToImage(root, 80, 60);
    final Color center = new Color(out.getRGB(HtmlValues.scaleToDevicePixels(30), HtmlValues.scaleToDevicePixels(20)), true);
    assertEquals(Color.GREEN, center);
  }
}
