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
package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.renderer.BoundableRenderable;
import org.lobobrowser.html.renderer.DelayedPair;
import org.lobobrowser.html.renderer.FrameContext;
import org.lobobrowser.html.renderer.RBlock;
import org.lobobrowser.html.renderer.RCollection;
import org.lobobrowser.html.renderer.RenderableContainer;
import org.lobobrowser.html.renderer.RenderableSpot;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.js.HideFromJS;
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
import org.w3c.dom.NodeList;
import org.w3c.dom.html.HTMLElement;

class HTMLDocumentImageCacheTest {

  private static final String BASE_URI = "http://example.test/page.html";

  private static final class ResponseSpec {
    final int status;
    final @NonNull ImageResponse imageResponse;

    ResponseSpec(final int status, final @NonNull ImageResponse imageResponse) {
      this.status = status;
      this.imageResponse = imageResponse;
    }
  }

  private static final class RecordingUserAgentContext extends FakeUserAgentContext {
    private final boolean permitImages;
    private final Map<String, ResponseSpec> responses = new ConcurrentHashMap<>();
    private final AtomicInteger totalImageChecks = new AtomicInteger();
    private final AtomicInteger totalImageSends = new AtomicInteger();
    private final Map<String, AtomicInteger> imageChecksByUrl = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> imageSendsByUrl = new ConcurrentHashMap<>();
    private final Image defaultImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    private volatile CountDownLatch releaseAsyncLatch;
    private volatile CountDownLatch asyncStartedLatch;
    private volatile ExecutorService asyncExecutor;

    RecordingUserAgentContext(final boolean permitImages) {
      super(false, true, false);
      this.permitImages = permitImages;
    }

    RecordingUserAgentContext withResponse(final String url, final int status, final @NonNull ImageResponse imageResponse) {
      this.responses.put(url, new ResponseSpec(status, imageResponse));
      return this;
    }

    RecordingUserAgentContext withAsyncGate(final CountDownLatch startedLatch, final CountDownLatch releaseLatch,
        final ExecutorService executor) {
      this.asyncStartedLatch = startedLatch;
      this.releaseAsyncLatch = releaseLatch;
      this.asyncExecutor = executor;
      return this;
    }

    int getTotalImageChecks() {
      return this.totalImageChecks.get();
    }

    int getTotalImageSends() {
      return this.totalImageSends.get();
    }

    int getImageChecksFor(final String url) {
      final AtomicInteger count = this.imageChecksByUrl.get(url);
      return count == null ? 0 : count.get();
    }

    int getImageSendsFor(final String url) {
      final AtomicInteger count = this.imageSendsByUrl.get(url);
      return count == null ? 0 : count.get();
    }

    Image getDefaultImage() {
      return this.defaultImage;
    }

    @Override
    public boolean isRequestPermitted(final Request request) {
      if (request.kind == RequestKind.Image) {
        this.totalImageChecks.incrementAndGet();
        final String key = request.url.toExternalForm();
        this.imageChecksByUrl.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
        return this.permitImages;
      }
      return false;
    }

    @Override
    public NetworkRequest createHttpRequest() {
      return new FakeNetworkRequest(this);
    }

    private ResponseSpec resolveResponse(final URL url) {
      final ResponseSpec configured = this.responses.get(url.toExternalForm());
      if (configured != null) {
        return configured;
      }
      return new ResponseSpec(200, new ImageResponse(State.loaded, this.defaultImage));
    }

    private void recordImageSend(final Request request) {
      if (request.kind == RequestKind.Image) {
        this.totalImageSends.incrementAndGet();
        final String key = request.url.toExternalForm();
        this.imageSendsByUrl.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
      }
    }
  }

  private static final class FakeNetworkRequest implements NetworkRequest {
    private final RecordingUserAgentContext uac;
    private final List<NetworkRequestListener> listeners = new CopyOnWriteArrayList<>();
    private volatile int readyState = STATE_UNINITIALIZED;
    private volatile URL requestUrl;
    private volatile int status = 0;
    private volatile @NonNull ImageResponse imageResponse = new ImageResponse();

    FakeNetworkRequest(final RecordingUserAgentContext uac) {
      this.uac = uac;
    }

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
      if (!this.uac.isRequestPermitted(requestType)) {
        abort();
        return;
      }
      this.uac.recordImageSend(requestType);
      final URL url = this.requestUrl;
      final ResponseSpec spec = this.uac.resolveResponse(url);
      final ExecutorService exec = this.uac.asyncExecutor;
      final CountDownLatch started = this.uac.asyncStartedLatch;
      final CountDownLatch release = this.uac.releaseAsyncLatch;
      if ((exec != null) && (started != null) && (release != null)) {
        exec.submit(() -> {
          started.countDown();
          try {
            if (!release.await(5, TimeUnit.SECONDS)) {
              abort();
              return;
            }
          } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            abort();
            return;
          }
          this.status = spec.status;
          this.imageResponse = spec.imageResponse;
          fireState(STATE_COMPLETE);
        });
      } else {
        this.status = spec.status;
        this.imageResponse = spec.imageResponse;
        fireState(STATE_COMPLETE);
      }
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
      return true;
    }

    @Override
    public void addRequestedHeader(final String header, final String value) {
    }
  }

  private static final class RecordingRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;
    private final CountDownLatch jobsFinishedLatch = new CountDownLatch(1);

    RecordingRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return this.uac;
    }

    @Override
    public boolean isImageLoadingEnabled() {
      return true;
    }

    @Override
    public void jobsFinished() {
      this.jobsFinishedLatch.countDown();
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    boolean awaitJobsFinished() throws InterruptedException {
      return this.jobsFinishedLatch.await(5, TimeUnit.SECONDS);
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target, final String enctype,
        final FormInput[] formInputs) {
    }

    @Override
    public void setCursor(final Optional<Cursor> cursorOpt) {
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
      return Color.WHITE;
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
      this.delayedPairs = null;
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
      return new Insets(0, 0, 0, 0);
    }

    @Override
    public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
      return new Insets(0, 0, 0, 0);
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

  private static HTMLDocumentImpl parseDocument(final String html, final RecordingUserAgentContext uac,
      final RecordingRendererContext rcontext) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    return (HTMLDocumentImpl) builder.parse(new InputSourceImpl(new StringReader(html), BASE_URI));
  }

  @Test
  @Timeout(5)
  void repeatedImgElementsShareSingleImageRequestAfterCompletion() throws Exception {
    final RecordingUserAgentContext uac = new RecordingUserAgentContext(true);
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final StringBuilder html = new StringBuilder("<html><body>");
    for (int i = 0; i < 50; i++) {
      html.append("<img src=\"spacer.gif\">");
    }
    html.append("</body></html>");

    final HTMLDocumentImpl doc = parseDocument(html.toString(), uac, rcontext);
    doc.finishModifications();
    assertTrue(rcontext.awaitJobsFinished(), "Image jobs did not finish in time");

    assertFalse(doc.hasPendingJobs());
    assertEquals(1, uac.getTotalImageChecks());
    assertEquals(1, uac.getTotalImageSends());

    final NodeList imgs = doc.getElementsByTagName("img");
    assertEquals(50, imgs.getLength());
    final HTMLImageElementImpl lastImg = (HTMLImageElementImpl) imgs.item(49);
    final AtomicReference<ImageResponse> received = new AtomicReference<>();
    lastImg.addImageListener(new ImageListener() {
      @Override
      public void imageLoaded(final ImageEvent event) {
        received.set(event.imageResponse);
      }

      @Override
      public void imageAborted() {
      }
    });
    assertEquals(State.loaded, received.get().state);
    assertSame(uac.getDefaultImage(), received.get().img);
  }

  @Test
  @Timeout(5)
  void repeatedImgElementsWhenBlockedShareSinglePermissionCheck() throws Exception {
    final RecordingUserAgentContext uac = new RecordingUserAgentContext(false);
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final StringBuilder html = new StringBuilder("<html><body>");
    for (int i = 0; i < 50; i++) {
      html.append("<img src=\"spacer.gif\">");
    }
    html.append("</body></html>");

    final HTMLDocumentImpl doc = parseDocument(html.toString(), uac, rcontext);
    doc.finishModifications();
    assertTrue(rcontext.awaitJobsFinished(), "Blocked image jobs did not finish in time");

    assertFalse(doc.hasPendingJobs());
    assertEquals(1, uac.getTotalImageChecks());
    assertEquals(0, uac.getTotalImageSends());
  }

  @Test
  @Timeout(5)
  void repeatedImgElementsWithDecodeErrorOrHttp404ShareSingleRequest() throws Exception {
    final String decodeErrorUrl = "http://example.test/decode-error.png";
    final String missingUrl = "http://example.test/missing.png";
    final RecordingUserAgentContext uac = new RecordingUserAgentContext(true)
        .withResponse(decodeErrorUrl, 200, new ImageResponse(State.error, null))
        .withResponse(missingUrl, 404, new ImageResponse(State.loaded, new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)));
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);

    final StringBuilder html = new StringBuilder("<html><body>");
    for (int i = 0; i < 20; i++) {
      html.append("<img src=\"decode-error.png\">");
      html.append("<img src=\"missing.png\">");
    }
    html.append("</body></html>");

    final HTMLDocumentImpl doc = parseDocument(html.toString(), uac, rcontext);
    doc.finishModifications();
    assertTrue(rcontext.awaitJobsFinished(), "Error image jobs did not finish in time");

    assertFalse(doc.hasPendingJobs());
    assertEquals(1, uac.getImageChecksFor(decodeErrorUrl));
    assertEquals(1, uac.getImageSendsFor(decodeErrorUrl));
    assertEquals(1, uac.getImageChecksFor(missingUrl));
    assertEquals(1, uac.getImageSendsFor(missingUrl));
    assertEquals(2, uac.getTotalImageChecks());
  }

  @Test
  @Timeout(5)
  void concurrentInFlightImageRequestsCoalesceIntoSingleRequest() throws Exception {
    final ExecutorService exec = Executors.newSingleThreadExecutor();
    try {
      final CountDownLatch started = new CountDownLatch(1);
      final CountDownLatch release = new CountDownLatch(1);
      final RecordingUserAgentContext uac = new RecordingUserAgentContext(true)
          .withAsyncGate(started, release, exec);
      final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
      final HTMLDocumentImpl doc = parseDocument("<html><body></body></html>", uac, rcontext);

      final int listenerCount = 5;
      final CountDownLatch allLoaded = new CountDownLatch(listenerCount);
      final List<ImageResponse> results = Collections.synchronizedList(new ArrayList<>());

      for (int i = 0; i < listenerCount; i++) {
        doc.loadImage("async.png", new ImageListener() {
          @Override
          public void imageLoaded(final ImageEvent event) {
            results.add(event.imageResponse);
            allLoaded.countDown();
          }

          @Override
          public void imageAborted() {
            allLoaded.countDown();
          }
        });
      }

      assertTrue(started.await(5, TimeUnit.SECONDS), "Async request did not start");
      release.countDown();
      assertTrue(allLoaded.await(5, TimeUnit.SECONDS), "Not all listeners received image");

      assertEquals(1, uac.getTotalImageChecks());
      assertEquals(1, uac.getTotalImageSends());
      assertEquals(listenerCount, results.size());
      for (final ImageResponse resp : results) {
        assertEquals(State.loaded, resp.state);
        assertSame(uac.getDefaultImage(), resp.img);
      }
    } finally {
      exec.shutdownNow();
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = { true, false })
  @Timeout(5)
  void cssBackgroundImagesAcrossTableCellsAndRelayoutsShareSingleRequest(final boolean loadSucceeds) throws Exception {
    final String iconUrl = "http://example.test/icon.png";
    final RecordingUserAgentContext uac = new RecordingUserAgentContext(true);
    if (!loadSucceeds) {
      uac.withResponse(iconUrl, 200, new ImageResponse(State.error, null));
    }
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);

    final StringBuilder html = new StringBuilder(
        "<html><head><style>.icon { width: 10px; height: 10px; background-image: url(\"icon.png\"); }</style></head><body>");
    for (int i = 0; i < 30; i++) {
      html.append("<table><tr><td><div class=\"icon\"></div></td></tr></table>");
    }
    html.append("</body></html>");

    final HTMLDocumentImpl doc = parseDocument(html.toString(), uac, rcontext);
    doc.layoutBlocked.set(false);
    doc.primeNodeData();

    final StubRenderableContainer container = new StubRenderableContainer(800, 600);
    final RBlock root = new RBlock(doc, 0, uac, rcontext, STUB_FRAME_CONTEXT, container);
    root.layout(800, 600, true, false, null, RenderState.OVERFLOW_VISIBLE, RenderState.OVERFLOW_VISIBLE, true);
    root.invalidateLayoutDeep();
    root.layout(800, 600, true, false, null, RenderState.OVERFLOW_VISIBLE, RenderState.OVERFLOW_VISIBLE, true);

    assertTrue(root.isReadyToPaint());
    assertEquals(1, uac.getImageChecksFor(iconUrl));
    assertEquals(1, uac.getImageSendsFor(iconUrl));
    assertEquals(1, uac.getTotalImageChecks());
  }

  @Test
  @Timeout(5)
  void imgAndCssBackgroundSharingSameUrlMakeSingleRequest() throws Exception {
    final String sharedUrl = "http://example.test/shared.png";
    final RecordingUserAgentContext uac = new RecordingUserAgentContext(true);
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final String html = "<html><body>"
        + "<img src=\"shared.png\">"
        + "<div style=\"width:10px;height:10px;background-image:url('shared.png')\"></div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = parseDocument(html, uac, rcontext);
    doc.finishModifications();
    assertTrue(rcontext.awaitJobsFinished(), "Image jobs did not finish in time");
    doc.layoutBlocked.set(false);
    doc.primeNodeData();

    final StubRenderableContainer container = new StubRenderableContainer(800, 600);
    final RBlock root = new RBlock(doc, 0, uac, rcontext, STUB_FRAME_CONTEXT, container);
    root.layout(800, 600, true, false, null, RenderState.OVERFLOW_VISIBLE, RenderState.OVERFLOW_VISIBLE, true);

    assertTrue(root.isReadyToPaint());
    assertEquals(1, uac.getImageChecksFor(sharedUrl));
    assertEquals(1, uac.getImageSendsFor(sharedUrl));
    assertEquals(1, uac.getTotalImageChecks());
  }

  @Test
  void loadImageUrlOverloadIsHiddenFromJs() throws Exception {
    final Method method = HTMLDocumentImpl.class.getMethod("loadImage", URL.class, UserAgentContext.class,
        ImageListener.class);
    assertTrue(method.isAnnotationPresent(HideFromJS.class));
  }
}
