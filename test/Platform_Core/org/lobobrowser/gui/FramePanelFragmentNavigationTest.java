package org.lobobrowser.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.ComponentContent;
import org.lobobrowser.request.RequestEngine;
import org.lobobrowser.ua.NavigationEntry;
import org.lobobrowser.ua.NavigationEvent;
import org.lobobrowser.ua.NavigationListener;
import org.lobobrowser.ua.NavigationVetoException;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestStats;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.TargetType;

import com.sun.net.httpserver.HttpServer;

class FramePanelFragmentNavigationTest {

  private static final class TestFramePanel extends FramePanel {
    private static final long serialVersionUID = 1L;
    private final WindowCallback callback;

    TestFramePanel(final WindowCallback callback) {
      this.callback = callback;
    }

    @Override
    protected WindowCallback getWindowCallback() {
      return callback;
    }
  }

  private static final class RecordingWindowCallback implements WindowCallback {
    final List<NavigatorFrame> renderedFrames = new ArrayList<>();
    final List<ClientletResponse> renderedResponses = new ArrayList<>();
    final List<ComponentContent> renderedContents = new ArrayList<>();

    void clear() {
      renderedFrames.clear();
      renderedResponses.clear();
      renderedContents.clear();
    }

    @Override
    public void handleDocumentAccess(final NavigatorFrame frame, final ClientletResponse response) {
    }

    @Override
    public void handleDocumentRendering(final NavigatorFrame frame, final ClientletResponse response,
        final ComponentContent content) {
      renderedFrames.add(frame);
      renderedResponses.add(response);
      renderedContents.add(content);
    }

    @Override
    public void updateProgress(final NavigatorProgressEvent event) {
    }

    @Override
    public void handleError(final NavigatorFrame frame, final ClientletResponse response, final Throwable exception,
        final RequestType requestType) {
    }

    @Override
    public void setStatus(final NavigatorFrame frame, final String status) {
    }

    @Override
    public void setDefaultStatus(final NavigatorFrame frame, final String defaultStatus) {
    }

    @Override
    public String getStatus() {
      return null;
    }

    @Override
    public String getDefaultStatus() {
      return null;
    }
  }

  private static final class FakeComponentContent implements ComponentContent {
    private final Component component = new JPanel();
    private final String title;
    private final String description;
    boolean acceptFragment = true;
    final List<URL> fragmentNavigations = new ArrayList<>();

    FakeComponentContent(final String title, final String description) {
      this.title = title;
      this.description = description;
    }

    @Override
    public Component getComponent() {
      return component;
    }

    @Override
    public String getTitle() {
      return title;
    }

    @Override
    public String getDescription() {
      return description;
    }

    @Override
    public boolean canCopy() {
      return false;
    }

    @Override
    public boolean copy() {
      return false;
    }

    @Override
    public String getSourceCode() {
      return "";
    }

    @Override
    public void addNotify() {
    }

    @Override
    public void navigatedNotify() {
    }

    @Override
    public void removeNotify() {
    }

    @Override
    public Object getContentObject() {
      return null;
    }

    @Override
    public String getMimeType() {
      return "text/html";
    }

    @Override
    public void setProperty(final String name, final Object value) {
    }

    @Override
    public boolean navigateToFragment(final URL url) {
      fragmentNavigations.add(url);
      return acceptFragment;
    }
  }

  private static final class FakeClientletResponse implements ClientletResponse {
    private final @NonNull URL url;
    private final RequestType requestType;

    FakeClientletResponse(final @NonNull URL url, final RequestType requestType) {
      this.url = url;
      this.requestType = requestType;
    }

    @Override
    public @NonNull URL getResponseURL() {
      return url;
    }

    @Override
    public String getLastRequestMethod() {
      return "GET";
    }

    @Override
    public String getHeader(final String name) {
      return null;
    }

    @Override
    public String[] getHeaders(final String name) {
      return null;
    }

    @Override
    public Iterator<String> getHeaderNames() {
      return Collections.emptyIterator();
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(new byte[0]);
    }

    @Override
    public String getContentType() {
      return "text/html; charset=UTF-8";
    }

    @Override
    public String getMimeType() {
      return "text/html";
    }

    @Override
    public boolean matches(final String mimeType, final String[] fileExtension) {
      return false;
    }

    @Override
    public int getContentLength() {
      return 0;
    }

    @Override
    public boolean isFromCache() {
      return false;
    }

    @Override
    public String getCharset() {
      return StandardCharsets.UTF_8.name();
    }

    @Override
    public boolean isCharsetProvided() {
      return true;
    }

    @Override
    public int getResponseCode() {
      return 200;
    }

    @Override
    public String getResponseMessage() {
      return "OK";
    }

    @Override
    public boolean isCacheable() {
      return false;
    }

    @Override
    public boolean isNewNavigationAction() {
      return true;
    }

    @Override
    public <T extends Serializable> T getPersistentCachedObject(final ClassLoader classLoader,
        final Class<T> expectedClass) {
      return null;
    }

    @Override
    public void setNewPersistentCachedObject(final Serializable object) {
    }

    @Override
    public Object getTransientCachedObject() {
      return null;
    }

    @Override
    public void setNewTransientCachedObject(final Object object, final int approxSize) {
    }

    @Override
    public Date getDate() {
      return null;
    }

    @Override
    public RequestType getRequestType() {
      return requestType;
    }
  }

  private HttpServer server;
  private final AtomicInteger serverRequestCount = new AtomicInteger();
  private volatile CountDownLatch serverHitLatch;
  private String baseUrl;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      serverRequestCount.incrementAndGet();
      final byte[] body = "<html><body>ok</body></html>".getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
      final CountDownLatch latch = serverHitLatch;
      if (latch != null) {
        latch.countDown();
      }
    });
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/page.html";
  }

  @AfterEach
  void stopServer() {
    RequestEngine.getInstance().cancelAllRequests();
    if (server != null) {
      server.stop(0);
    }
  }

  private TestFramePanel installInitialContent(final RecordingWindowCallback callback,
      final FakeComponentContent content, final String initialUrl) throws Exception {
    final TestFramePanel frame = new TestFramePanel(callback);
    final @NonNull URL url = new URL(initialUrl);
    final FakeClientletResponse response = new FakeClientletResponse(url, RequestType.ADDRESS_BAR);
    SwingUtilities.invokeAndWait(() -> frame.replaceContentImpl(response, content));
    callback.clear();
    return frame;
  }

  @Test
  @Timeout(5)
  void sameDocumentFragmentClicksNavigateInPlaceWithoutReloadOrRequestManagerReset() throws Exception {
    final RecordingWindowCallback callback = new RecordingWindowCallback();
    final FakeComponentContent content = new FakeComponentContent("Page Title", "Page Desc");
    final TestFramePanel frame = installInitialContent(callback, content, baseUrl);
    final List<ContentEvent> contentEvents = new ArrayList<>();
    frame.addContentListener(contentEvents::add);
    final List<RequestStats> statsUpdates = new ArrayList<>();
    frame.addRequestStatsListener(statsUpdates::add);

    frame.linkClicked(new URL(baseUrl + "#s1"), TargetType.SELF, null);
    frame.linkClicked(new URL(baseUrl + "#s2"), TargetType.SELF, null);
    frame.linkClicked(new URL(baseUrl + "#"), TargetType.SELF, null);

    assertEquals(0, serverRequestCount.get());
    assertEquals(3, content.fragmentNavigations.size());
    assertEquals(baseUrl + "#s1", content.fragmentNavigations.get(0).toExternalForm());
    assertEquals(baseUrl + "#s2", content.fragmentNavigations.get(1).toExternalForm());
    assertEquals(baseUrl + "#", content.fragmentNavigations.get(2).toExternalForm());
    assertEquals(4, frame.getHistoryLength());
    assertEquals(baseUrl + "#", frame.getCurrentNavigationEntry().getUrl().toExternalForm());
    assertNotNull(frame.getProgressEvent());
    assertEquals(ProgressType.DONE, frame.getProgressEvent().getProgressType());
    assertEquals(3, callback.renderedContents.size());
    assertNull(callback.renderedResponses.get(0));
    assertEquals(3, contentEvents.size());
    assertTrue(statsUpdates.isEmpty(), "RequestManager.reset() must not run on same-document fragment clicks");
  }

  @Test
  @Timeout(5)
  void clickingSameExactFragmentTwiceDeduplicatesHistoryEntry() throws Exception {
    final RecordingWindowCallback callback = new RecordingWindowCallback();
    final FakeComponentContent content = new FakeComponentContent("Title", null);
    final TestFramePanel frame = installInitialContent(callback, content, baseUrl);

    frame.linkClicked(new URL(baseUrl + "#s2"), TargetType.SELF, null);
    frame.linkClicked(new URL(baseUrl + "#s2"), TargetType.SELF, null);

    assertEquals(2, content.fragmentNavigations.size());
    assertEquals(2, frame.getHistoryLength());
    assertEquals(baseUrl + "#s2", frame.getCurrentNavigationEntry().getUrl().toExternalForm());
    assertEquals(0, serverRequestCount.get());
  }

  @Test
  @Timeout(5)
  void backForwardAndGoToBetweenFragmentsAndBaseUrlNavigateInPlace() throws Exception {
    final RecordingWindowCallback callback = new RecordingWindowCallback();
    final FakeComponentContent content = new FakeComponentContent("Title", null);
    final TestFramePanel frame = installInitialContent(callback, content, baseUrl);
    final NavigationEntry baseEntry = frame.getCurrentNavigationEntry();

    frame.linkClicked(new URL(baseUrl + "#s1"), TargetType.SELF, null);
    frame.linkClicked(new URL(baseUrl + "#s2"), TargetType.SELF, null);
    final NavigationEntry s2Entry = frame.getCurrentNavigationEntry();

    assertTrue(frame.back());
    assertEquals(baseUrl + "#s1", frame.getCurrentNavigationEntry().getUrl().toExternalForm());

    assertTrue(frame.back());
    assertEquals(baseUrl, frame.getCurrentNavigationEntry().getUrl().toExternalForm());
    assertFalse(frame.canBack());

    assertTrue(frame.forward());
    assertEquals(baseUrl + "#s1", frame.getCurrentNavigationEntry().getUrl().toExternalForm());

    assertTrue(frame.goTo(s2Entry));
    assertEquals(baseUrl + "#s2", frame.getCurrentNavigationEntry().getUrl().toExternalForm());

    assertTrue(frame.goTo(baseEntry));
    assertEquals(baseUrl, frame.getCurrentNavigationEntry().getUrl().toExternalForm());

    assertEquals(0, serverRequestCount.get());
    assertEquals(7, content.fragmentNavigations.size());
    assertEquals(3, frame.getHistoryLength());
  }

  @Test
  @Timeout(5)
  void vetoedFragmentNavigationDoesNotScrollOrPushHistory() throws Exception {
    final RecordingWindowCallback callback = new RecordingWindowCallback();
    final FakeComponentContent content = new FakeComponentContent("Title", null);
    final TestFramePanel frame = installInitialContent(callback, content, baseUrl);
    frame.addNavigationListener(new NavigationListener() {
      @Override
      public void beforeNavigate(final NavigationEvent event) {
      }

      @Override
      public void beforeLocalNavigate(final NavigationEvent event) throws NavigationVetoException {
        throw new NavigationVetoException("vetoed");
      }

      @Override
      public void beforeWindowOpen(final NavigationEvent event) {
      }
    });

    frame.linkClicked(new URL(baseUrl + "#s1"), TargetType.SELF, null);

    assertTrue(content.fragmentNavigations.isEmpty());
    assertEquals(0, serverRequestCount.get());
    assertEquals(1, frame.getHistoryLength());
  }

  @Test
  @Tag("db")
  @Timeout(15)
  void reloadDifferentPathNoRefQueryChangePostAndDeclinedContentFallBackToNetwork() throws Exception {
    final RecordingWindowCallback callback = new RecordingWindowCallback();
    final FakeComponentContent content = new FakeComponentContent("Title", null);
    final TestFramePanel frame = installInitialContent(callback, content, baseUrl + "#s1");

    // 1. Soft reload
    serverHitLatch = new CountDownLatch(1);
    frame.reload();
    assertTrue(serverHitLatch.await(10, TimeUnit.SECONDS), "reload() should hit server");
    assertTrue(content.fragmentNavigations.isEmpty());

    // 2. Different path with fragment
    final String otherUrl = baseUrl.replace("/page.html", "/other.html#s1");
    serverHitLatch = new CountDownLatch(1);
    frame.linkClicked(new URL(otherUrl), TargetType.SELF, null);
    assertTrue(serverHitLatch.await(5, TimeUnit.SECONDS), "different path should hit server");
    assertTrue(content.fragmentNavigations.isEmpty());

    // 3. Same page without ref via CLICK
    serverHitLatch = new CountDownLatch(1);
    frame.linkClicked(new URL(baseUrl), TargetType.SELF, null);
    assertTrue(serverHitLatch.await(5, TimeUnit.SECONDS), "same page without ref CLICK should hit server");
    assertTrue(content.fragmentNavigations.isEmpty());

    // 4. Query change with fragment
    serverHitLatch = new CountDownLatch(1);
    frame.linkClicked(new URL(baseUrl + "?q=2#s1"), TargetType.SELF, null);
    assertTrue(serverHitLatch.await(5, TimeUnit.SECONDS), "query change should hit server");
    assertTrue(content.fragmentNavigations.isEmpty());

    // 5. POST request with fragment
    serverHitLatch = new CountDownLatch(1);
    frame.navigate(new URL(baseUrl + "#s2"), "POST", null, TargetType.SELF, RequestType.FORM);
    assertTrue(serverHitLatch.await(5, TimeUnit.SECONDS), "POST should hit server");
    assertTrue(content.fragmentNavigations.isEmpty());

    // 6. Content declines fragment handling
    content.acceptFragment = false;
    serverHitLatch = new CountDownLatch(1);
    frame.linkClicked(new URL(baseUrl + "#s2"), TargetType.SELF, null);
    assertTrue(serverHitLatch.await(5, TimeUnit.SECONDS), "declined fragment navigation should fall back to server");
    assertEquals(1, content.fragmentNavigations.size());
  }
}
