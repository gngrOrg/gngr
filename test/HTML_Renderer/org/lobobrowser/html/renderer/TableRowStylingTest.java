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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.JPanel;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.DocumentNotificationListener;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.domimpl.UINode;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.ImageResponse.State;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.NetworkRequestEvent;
import org.lobobrowser.ua.NetworkRequestListener;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.w3c.dom.Document;

class TableRowStylingTest {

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
    public int getWidth() {
      return this.width;
    }

    @Override
    public int getHeight() {
      return this.height;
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

  private static final class ImageStubUserAgentContext extends FakeUserAgentContext {
    private final @NonNull Image image;

    ImageStubUserAgentContext(final @NonNull Image image) {
      super(false, true, false);
      this.image = image;
    }

    @Override
    public boolean isRequestPermitted(final Request request) {
      return request.kind == RequestKind.Image;
    }

    @Override
    public NetworkRequest createHttpRequest() {
      final Image img = this.image;
      return new NetworkRequest() {
        private final List<NetworkRequestListener> listeners = new CopyOnWriteArrayList<>();
        private volatile int readyState = STATE_UNINITIALIZED;
        private volatile URL requestUrl;
        private volatile int status = 0;
        private volatile @NonNull ImageResponse imageResponse = new ImageResponse();

        private void fireState(final int newState) {
          this.readyState = newState;
          final NetworkRequestEvent event = new NetworkRequestEvent(this, newState);
          for (final NetworkRequestListener listener : this.listeners) {
            listener.readyStateChanged(event);
          }
        }

        @Override
        public int getReadyState() {
          return this.readyState;
        }

        @Override
        public String getResponseText() {
          return null;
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
          return null;
        }

        @Override
        public int getStatus() {
          return this.status;
        }

        @Override
        public String getStatusText() {
          return this.status == 200 ? "OK" : "Error";
        }

        @Override
        public void abort() {
          fireState(STATE_ABORTED);
        }

        @Override
        public String getAllResponseHeaders(final List<String> excludedHeadersLowerCase) {
          return "";
        }

        @Override
        public String getResponseHeader(final String headerName) {
          return null;
        }

        @Override
        public void open(final String method, final String url) throws IOException {
          open(method, new URL(url));
        }

        @Override
        public void open(final String method, final @NonNull URL url) {
          this.requestUrl = url;
          fireState(STATE_LOADING);
        }

        @Override
        public void open(final String method, final @NonNull URL url, final boolean asyncFlag) {
          open(method, url);
        }

        @Override
        public void open(final String method, final String url, final boolean asyncFlag, final String integrity)
            throws IOException {
          open(method, new URL(url));
        }

        @Override
        public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName) {
          open(method, url);
        }

        @Override
        public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName,
            final String password, final String integrity) {
          open(method, url);
        }

        @Override
        public void send(final String content, final Request requestType) {
          this.status = 200;
          this.imageResponse = new ImageResponse(State.loaded, img);
          fireState(STATE_COMPLETE);
        }

        @Override
        public void addNetworkRequestListener(final NetworkRequestListener listener) {
          this.listeners.add(listener);
        }

        @Override
        public Optional<URL> getURL() {
          return Optional.ofNullable(this.requestUrl);
        }

        @Override
        public boolean isAsnyc() {
          return false;
        }

        @Override
        public void addRequestedHeader(final String header, final String value) {
        }
      };
    }
  }

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    return parseHtml(html, new FakeUserAgentContext().withInternalCSSEnabled(true));
  }

  private static HTMLDocumentImpl parseHtml(final String html, final UserAgentContext uac) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/table-row.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertNotNull(doc);
    return doc;
  }

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static RBlock layoutRoot(final HTMLDocumentImpl doc, final int w, final int h) {
    final RBlock root = new RBlock(doc, 0, doc.getUserAgentContext(), null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(w, h));
    root.setDefaultOverflowX(RenderState.OVERFLOW_AUTO);
    root.setDefaultOverflowY(RenderState.OVERFLOW_AUTO);
    root.layout(w, h, true, true, null, false);
    return root;
  }

  private static BufferedImage render(final RBlock root, final int w, final int h) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, w, h);
      g.setClip(0, 0, w, h);
      root.paint(g);
    } finally {
      g.dispose();
    }
    return img;
  }

  private static Color pixel(final BufferedImage img, final int x, final int y) {
    return new Color(img.getRGB(x, y), true);
  }

  private static int countPixels(final BufferedImage img, final Color target) {
    final int rgb = target.getRGB();
    int count = 0;
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if (img.getRGB(x, y) == rgb) {
          count++;
        }
      }
    }
    return count;
  }

  private static Rectangle boundingBoxOfColor(final BufferedImage img, final Color target) {
    final int rgb = target.getRGB();
    int minX = img.getWidth();
    int minY = img.getHeight();
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if (img.getRGB(x, y) == rgb) {
          if (x < minX) {
            minX = x;
          }
          if (y < minY) {
            minY = y;
          }
          if (x > maxX) {
            maxX = x;
          }
          if (y > maxY) {
            maxY = y;
          }
        }
      }
    }
    if (maxX < minX) {
      return null;
    }
    return new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
  }

  @Test
  void trCssBackgroundInlineAndStylesheetPaintBehindTransparentCells() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-collapse: separate; border-spacing: 0; }
          td { width: 40px; height: 20px; padding: 0; }
          tr.striped { background-color: #00ff00; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr style="background-color: #ff0000;">
              <td></td>
              <td style="background-color: #0000ff;"></td>
            </tr>
            <tr class="striped">
              <td></td>
              <td></td>
            </tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = render(root, 200, 100);

    // Row 0: red behind transparent cell, blue on opaque cell
    assertEquals(Color.RED, pixel(img, w / 2, h / 2));
    assertEquals(Color.BLUE, pixel(img, w + w / 2, h / 2));
    // Row 1: stylesheet class selector paints green across both cells
    assertEquals(Color.GREEN, pixel(img, w / 2, h + h / 2));
    assertEquals(Color.GREEN, pixel(img, w + w / 2, h + h / 2));
  }

  @Test
  void tableLayerOrderTableBelowTbodyBelowTrBelowTd() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { background-color: #ff0000; border-spacing: 0; }
          tbody { background-color: #ffff00; }
          td { width: 40px; height: 20px; padding: 0; }
          tr.green { background-color: #00ff00; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tbody>
              <tr class="green">
                <td></td>
                <td style="background-color: #0000ff;"></td>
              </tr>
              <tr>
                <td></td>
                <td></td>
              </tr>
            </tbody>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = render(root, 200, 100);

    assertEquals(Color.GREEN, pixel(img, w / 2, h / 2));
    assertEquals(Color.BLUE, pixel(img, w + w / 2, h / 2));
    assertEquals(Color.YELLOW, pixel(img, w / 2, h + h / 2));
    assertEquals(Color.YELLOW, pixel(img, w + w / 2, h + h / 2));
  }

  @Test
  void trCssBackgroundImagePaintsBehindCellsAcrossRow() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final BufferedImage pattern = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D pg = pattern.createGraphics();
    try {
      pg.setColor(Color.MAGENTA);
      pg.fillRect(0, 0, 4, 4);
    } finally {
      pg.dispose();
    }

    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-spacing: 0; }
          td { width: 40px; height: 20px; padding: 0; }
          tr { background-image: url("http://example.test/bg.png"); background-repeat: repeat; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr>
              <td></td>
              <td style="background-color: #0000ff;"></td>
            </tr>
          </table>
        </body></html>
        """, new ImageStubUserAgentContext(pattern));

    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = render(root, 200, 100);

    assertEquals(Color.MAGENTA, pixel(img, w / 2, h / 2));
    assertEquals(Color.BLUE, pixel(img, w + w / 2, h / 2));
  }

  @Test
  void trHtmlBgcolorWorksAndCssBackgroundTakesPrecedence() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-spacing: 0; }
          td { width: 40px; height: 20px; padding: 0; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr bgcolor="#ff0000">
              <td></td>
            </tr>
            <tr bgcolor="#ff0000" style="background-color: #00ff00;">
              <td></td>
            </tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = render(root, 200, 100);

    assertEquals(Color.RED, pixel(img, w / 2, h / 2));
    assertEquals(Color.GREEN, pixel(img, w / 2, h + h / 2));
  }

  @Test
  void displayTableRowOnNonTrElementIsStyled() throws Exception {
    final int w = px(40);
    final int h = px(30);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          .t { display: table; }
          .r { display: table-row; background-color: #00ff00; height: 30px; }
          .c { display: table-cell; width: 40px; padding: 0; }
        </style></head><body>
          <div class="t">
            <div class="r"><div class="c"></div></div>
          </div>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = render(root, 200, 100);

    assertEquals(new Rectangle(0, 0, w, h), boundingBoxOfColor(img, Color.GREEN));
  }

  @Test
  void cellspacingDoesNotLeakTrBackgroundIntoSpacingGaps() throws Exception {
    final int spacing = 10;
    final int cellW = px(40);
    final int cellH = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { background-color: #ffff00; }
          tr { background-color: #ff0000; }
          td { width: 40px; height: 20px; padding: 0; }
        </style></head><body>
          <table cellspacing="10" cellpadding="0">
            <tr>
              <td></td>
              <td></td>
            </tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 300, 100);
    final BufferedImage img = render(root, 300, 100);

    // Inside cell 0 and cell 1: red
    assertEquals(Color.RED, pixel(img, spacing + cellW / 2, spacing + cellH / 2));
    assertEquals(Color.RED, pixel(img, spacing * 2 + cellW + cellW / 2, spacing + cellH / 2));
    // Spacing gap between cells and outer spacing: yellow (table background)
    assertEquals(Color.YELLOW, pixel(img, spacing + cellW + spacing / 2, spacing + cellH / 2));
    assertEquals(Color.YELLOW, pixel(img, spacing / 2, spacing + cellH / 2));
    assertEquals(Color.YELLOW, pixel(img, spacing + cellW / 2, spacing / 2));
  }

  @Test
  void rowspanShowsEachRowsBackgroundAndColspanDoesNotDoublePaintTranslucentTr() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          td { width: 40px; height: 20px; padding: 0; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr style="background-color: #ff0000;">
              <td rowspan="2"></td>
              <td></td>
            </tr>
            <tr style="background-color: #00ff00;">
              <td></td>
            </tr>
          </table>
          <table cellspacing="10" cellpadding="0" style="background-color: #ffffff;">
            <tr style="background-color: rgba(255, 0, 0, 0.5);">
              <td colspan="2"></td>
            </tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 300, 200);
    final BufferedImage img = render(root, 300, 200);

    // First table: rowspan cell shows row 0 red on top half, row 1 green on bottom half
    assertEquals(Color.RED, pixel(img, w / 2, h / 2));
    assertEquals(Color.GREEN, pixel(img, w / 2, h + h / 2));

    // Second table: single composite of rgba(255,0,0,0.5) over white (not double-painted)
    final Color singleComposite = pixel(img, 10 + w / 2, 2 * h + 10 + h / 2);
    assertEquals(255, singleComposite.getRed());
    assertTrue(singleComposite.getGreen() >= 120 && singleComposite.getGreen() <= 135,
        "Expected single 50% alpha composite green channel ~127, got " + singleComposite);
    assertTrue(singleComposite.getBlue() >= 120 && singleComposite.getBlue() <= 135,
        "Expected single 50% alpha composite blue channel ~127, got " + singleComposite);
  }

  @Test
  void trCssHeightHtmlHeightAndEmptyTrRenderAtDeclaredHeight() throws Exception {
    final int h30 = px(30);
    final int h40 = px(40);
    final int h24 = HtmlValues.getPixelSize("24", null, 0);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          td { width: 40px; padding: 0; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr style="height: 30px; background-color: #ff0000;"></tr>
            <tr style="height: 40px; background-color: #00ff00;">
              <td style="height: 10px;"></td>
            </tr>
            <tr height="24" style="background-color: #0000ff;">
              <td style="height: 10px;"></td>
            </tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 200);
    final BufferedImage img = render(root, 200, 200);

    final Rectangle redBox = boundingBoxOfColor(img, Color.RED);
    final Rectangle greenBox = boundingBoxOfColor(img, Color.GREEN);
    final Rectangle blueBox = boundingBoxOfColor(img, Color.BLUE);

    assertNotNull(redBox, "Empty <tr> with height and background should paint");
    assertEquals(h30, redBox.height);
    assertEquals(0, redBox.y);

    assertNotNull(greenBox);
    assertEquals(h40, greenBox.height);
    assertEquals(h30, greenBox.y);

    assertNotNull(blueBox);
    assertEquals(h24, blueBox.height);
    assertEquals(h30 + h40, blueBox.y);
  }

  @Test
  void trVisibilityHiddenSuppressesRowBackgroundBorderAndOutlineButKeepsVisibleCell() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-collapse: collapse; margin: 20px; }
          tr.hidden {
            visibility: hidden;
            background-color: #ff0000;
            border: 4px solid #ff0000;
            outline: 4px solid #ff0000;
          }
          td { width: 40px; height: 20px; padding: 0; }
          td.vis { visibility: visible; background-color: #00ff00; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr class="hidden">
              <td></td>
              <td class="vis"></td>
            </tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 100);
    final BufferedImage img = render(root, 200, 100);

    assertEquals(0, countPixels(img, Color.RED));
    final Rectangle greenBox = boundingBoxOfColor(img, Color.GREEN);
    assertNotNull(greenBox);
    assertEquals(w, greenBox.width);
    assertEquals(h, greenBox.height);
  }

  @Test
  void trBordersIgnoredInSeparateModelAndResolvedInCollapseModel() throws Exception {
    final int h = px(20);
    final int b4 = px(4);
    final int b2 = px(2);

    // Separated borders model (default): tr border must be ignored
    final HTMLDocumentImpl separateDoc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-collapse: separate; border-spacing: 0; }
          tr { border: 6px solid #ff0000; }
          td { width: 40px; height: 20px; padding: 0; }
        </style></head><body>
          <table id="t" cellspacing="0" cellpadding="0">
            <tr><td></td></tr>
          </table>
        </body></html>
        """);
    final RBlock separateRoot = layoutRoot(separateDoc, 200, 100);
    final BufferedImage separateImg = render(separateRoot, 200, 100);
    assertEquals(0, countPixels(separateImg, Color.RED));
    final RTable separateTable = (RTable) ((HTMLElementImpl) separateDoc.getElementById("t")).getUINode();
    assertEquals(h, separateTable.getHeight());

    // Collapsed borders model:
    // Row 0 has border-bottom: 4px solid red; Row 1 has border-top: 2px solid yellow -> row 0 wins (4px red, no doubling)
    // Row 1 cell has border-bottom: 4px solid blue; row 1 has border-bottom: 4px solid green -> cell wins on tie
    // Row 2 has border-bottom: 4px solid magenta; tbody has border-bottom: 4px solid cyan -> row wins over tbody on tie
    final HTMLDocumentImpl collapseDoc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-collapse: collapse; border-spacing: 0; }
          tbody { border-bottom: 4px solid #00ffff; }
          td { width: 40px; height: 20px; padding: 0; }
          #r0 { border-bottom: 4px solid #ff0000; }
          #r1 { border-top: 2px solid #ffff00; border-bottom: 4px solid #00ff00; }
          #c1 { border-bottom: 4px solid #0000ff; }
          #r2 { border-bottom: 4px solid #ff00ff; }
          #c2 { border-bottom: 2px solid #ffa500; }
        </style></head><body>
          <table id="t" cellspacing="0" cellpadding="0">
            <tbody>
              <tr id="r0"><td></td></tr>
              <tr id="r1"><td id="c1"></td></tr>
              <tr id="r2"><td id="c2"></td></tr>
            </tbody>
          </table>
        </body></html>
        """);
    final RBlock collapseRoot = layoutRoot(collapseDoc, 200, 200);
    final BufferedImage collapseImg = render(collapseRoot, 200, 200);

    // Adjacent row collapse: red wins over yellow
    final Rectangle redBox = boundingBoxOfColor(collapseImg, Color.RED);
    assertNotNull(redBox);
    assertEquals(b4, redBox.height);
    assertEquals(0, countPixels(collapseImg, Color.YELLOW));

    // Cell border wins over equal-width row border
    final Rectangle blueBox = boundingBoxOfColor(collapseImg, Color.BLUE);
    assertNotNull(blueBox);
    assertEquals(b4, blueBox.height);
    assertEquals(0, countPixels(collapseImg, Color.GREEN));

    // Row border beats narrower cell border and equal-width tbody border
    final Rectangle magentaBox = boundingBoxOfColor(collapseImg, Color.MAGENTA);
    assertNotNull(magentaBox);
    assertEquals(b4, magentaBox.height);
    assertEquals(0, countPixels(collapseImg, new Color(255, 165, 0)));
    assertEquals(0, countPixels(collapseImg, Color.CYAN));

    // Ensure no double border between r0 and r1 (r0 and r2 contribute row border margins; c1's border is inside its declared row height)
    assertEquals(3 * h + 2 * b4, ((RTable) ((HTMLElementImpl) collapseDoc.getElementById("t")).getUINode()).getHeight());
    assertTrue(b2 < b4);
  }

  @Test
  void trDynamicStyleUpdateAndHoverApplyViaInvalidateRenderStyle() throws Exception {
    final int w = px(40);
    final int h = px(20);
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          table { border-spacing: 0; }
          tr { background-color: #ff0000; }
          tr:hover { background-color: #00ff00; }
          td { width: 40px; height: 20px; padding: 0; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0">
            <tr id="r"><td id="c"></td></tr>
          </table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 200, 100);
    assertEquals(Color.RED, pixel(render(root, 200, 100), w / 2, h / 2));

    final HTMLElementImpl tr = (HTMLElementImpl) doc.getElementById("r");
    final HTMLElementImpl td = (HTMLElementImpl) doc.getElementById("c");
    final UINode ui = tr.findUINode();
    assertNotNull(ui);

    // Hover triggered via HtmlController from child <td> propagates to ancestor <tr>
    final MouseEvent me = new MouseEvent(new JPanel(), MouseEvent.MOUSE_MOVED, 0, 0, w / 2, h / 2, 0, false);
    HtmlController.getInstance().onMouseOver((BoundableRenderable) td.getUINode(), td, me, w / 2, h / 2, null);
    ((RElement) ui).invalidateRenderStyle();
    assertEquals(Color.GREEN, pixel(render(root, 200, 100), w / 2, h / 2));

    // Unhover returns to red
    HtmlController.getInstance().onMouseOut(td, me, w / 2, h / 2, null);
    ((RElement) ui).invalidateRenderStyle();
    assertEquals(Color.RED, pixel(render(root, 200, 100), w / 2, h / 2));

    // Direct dynamic style update via invalidateRenderStyle
    tr.setAttribute("style", "background-color: #0000ff;");
    tr.informLocalInvalid();
    ((RElement) ui).invalidateRenderStyle();
    assertEquals(Color.BLUE, pixel(render(root, 200, 100), w / 2, h / 2));
  }

  @Test
  void trAncestorHoverInvalidatesAndRepaintsDescendantsWithoutOwnHoverRule() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; background: #eff; }
          table { border-spacing: 0; }
          td { padding: 0; }
          div.bordered { width: 40px; height: 40px; background: #ddd; margin: 10px; border-color: rgba(200, 50, 50, 0.8); }
          div.dotted { border-style: dotted; }
          div.thick { border-width: 6px; }
          div.medium { border-width: 4px; }
          div.thin { border-width: 1px; }
          tr { background: orange; }
          tr:hover div.bordered { border-color: #0000ff; background: #ffc0cb; }
        </style></head><body>
          <table cellspacing="0" cellpadding="0"><tbody>
            <tr id="row">
              <td><div id="d1" class="bordered dotted thick" /></td>
              <td><div id="d2" class="bordered dotted medium" /></td>
              <td><div id="d3" class="bordered dotted thin" /></td>
            </tr>
          </tbody></table>
        </body></html>
        """);

    final RBlock root = layoutRoot(doc, 300, 150);
    final List<NodeImpl> lookInvalidatedNodes = new ArrayList<>();
    doc.addDocumentNotificationListener(new DocumentNotificationListener() {
      @Override
      public void sizeInvalidated(final NodeImpl node) {
      }

      @Override
      public void lookInvalidated(final NodeImpl node) {
        lookInvalidatedNodes.add(node);
        final UINode ui = node.findUINode();
        if (ui instanceof RElement) {
          ((RElement) ui).invalidateRenderStyle();
        }
      }

      @Override
      public void positionInvalidated(final NodeImpl node) {
      }

      @Override
      public void invalidated(final NodeImpl node) {
      }

      @Override
      public void nodeLoaded(final NodeImpl node) {
      }

      @Override
      public void structureInvalidated(final NodeImpl node) {
      }

      @Override
      public void externalScriptLoading(final NodeImpl node) {
      }

      @Override
      public void allInvalidated() {
      }
    });

    final HTMLElementImpl d1 = (HTMLElementImpl) doc.getElementById("d1");
    final HTMLElementImpl d2 = (HTMLElementImpl) doc.getElementById("d2");
    final HTMLElementImpl d3 = (HTMLElementImpl) doc.getElementById("d3");
    final Color orangeBg = new Color(255, 165, 0);
    final Color initialBg = new Color(0xdd, 0xdd, 0xdd);
    final Color hoverBg = new Color(0xff, 0xc0, 0xcb);

    final BufferedImage beforeImg = render(root, 300, 150);
    assertTrue(countPixels(beforeImg, orangeBg) > 0);
    assertTrue(countPixels(beforeImg, initialBg) > 0);
    assertEquals(0, countPixels(beforeImg, hoverBg));
    assertEquals(0, countPixels(beforeImg, Color.BLUE));

    // Hover over first descendant div inside the row
    final MouseEvent me = new MouseEvent(new JPanel(), MouseEvent.MOUSE_MOVED, 0, 0, 20, 20, 0, false);
    HtmlController.getInstance().onMouseOver((BoundableRenderable) d1.getUINode(), d1, me, 20, 20, null);

    assertTrue(lookInvalidatedNodes.contains(d1), "Expected d1 to be look-invalidated on tr hover");
    assertTrue(lookInvalidatedNodes.contains(d2), "Expected d2 to be look-invalidated on tr hover");
    assertTrue(lookInvalidatedNodes.contains(d3), "Expected d3 to be look-invalidated on tr hover");

    final BufferedImage hoverImg = render(root, 300, 150);
    assertTrue(countPixels(hoverImg, orangeBg) > 0);
    assertEquals(0, countPixels(hoverImg, initialBg));
    assertTrue(countPixels(hoverImg, hoverBg) > 0);
    assertTrue(countPixels(hoverImg, Color.BLUE) > 0);

    // Unhover reverts all three descendant divs
    lookInvalidatedNodes.clear();
    HtmlController.getInstance().onMouseOut(d1, me, 20, 20, null);

    assertTrue(lookInvalidatedNodes.contains(d1), "Expected d1 to be look-invalidated on tr unhover");
    assertTrue(lookInvalidatedNodes.contains(d2), "Expected d2 to be look-invalidated on tr unhover");
    assertTrue(lookInvalidatedNodes.contains(d3), "Expected d3 to be look-invalidated on tr unhover");

    final BufferedImage afterImg = render(root, 300, 150);
    assertTrue(countPixels(afterImg, orangeBg) > 0);
    assertTrue(countPixels(afterImg, initialBg) > 0);
    assertEquals(0, countPixels(afterImg, hoverBg));
    assertEquals(0, countPixels(afterImg, Color.BLUE));
  }

  @Test
  void divAncestorHoverInvalidatesDescendantWithoutOwnHoverRule() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html><head><style>
          body { margin: 0; }
          div.parent { width: 80px; height: 40px; }
          span.child { color: #000000; }
          div.parent:hover span.child { color: #0000ff; }
        </style></head><body>
          <div id="parent" class="parent"><span id="child" class="child">hello</span></div>
        </body></html>
        """);

    layoutRoot(doc, 200, 100);
    final List<NodeImpl> lookInvalidatedNodes = new ArrayList<>();
    doc.addDocumentNotificationListener(new DocumentNotificationListener() {
      @Override
      public void sizeInvalidated(final NodeImpl node) {
      }

      @Override
      public void lookInvalidated(final NodeImpl node) {
        lookInvalidatedNodes.add(node);
      }

      @Override
      public void positionInvalidated(final NodeImpl node) {
      }

      @Override
      public void invalidated(final NodeImpl node) {
      }

      @Override
      public void nodeLoaded(final NodeImpl node) {
      }

      @Override
      public void structureInvalidated(final NodeImpl node) {
      }

      @Override
      public void externalScriptLoading(final NodeImpl node) {
      }

      @Override
      public void allInvalidated() {
      }
    });

    final HTMLElementImpl parent = (HTMLElementImpl) doc.getElementById("parent");
    final HTMLElementImpl child = (HTMLElementImpl) doc.getElementById("child");
    final MouseEvent me = new MouseEvent(new JPanel(), MouseEvent.MOUSE_MOVED, 0, 0, 10, 10, 0, false);

    assertEquals("#000000", child.getCurrentStyle().getColor());

    HtmlController.getInstance().onMouseOver((BoundableRenderable) parent.getUINode(), parent, me, 10, 10, null);
    assertTrue(lookInvalidatedNodes.contains(child), "Expected child to be look-invalidated on parent hover");
    assertEquals("#0000ff", child.getCurrentStyle().getColor());

    lookInvalidatedNodes.clear();
    HtmlController.getInstance().onMouseOut(parent, me, 10, 10, null);
    assertTrue(lookInvalidatedNodes.contains(child), "Expected child to be look-invalidated on parent unhover");
    assertEquals("#000000", child.getCurrentStyle().getColor());
  }
}
