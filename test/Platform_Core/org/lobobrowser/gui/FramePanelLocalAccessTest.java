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

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Properties;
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
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.security.LocalAccessBlockedException;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.ParameterInfo;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.TargetType;

import com.sun.net.httpserver.HttpServer;

@Tag("db")
@Timeout(10)
class FramePanelLocalAccessTest {

  private static final URLStreamHandler DUMMY_HANDLER = new URLStreamHandler() {
    @Override
    protected URLConnection openConnection(final URL u) {
      throw new UnsupportedOperationException("No network in unit test: " + u);
    }
  };

  private static @NonNull URL testUrl(final String spec) throws Exception {
    if (spec.startsWith("about:") || spec.startsWith("data:")) {
      return new URL(null, spec, DUMMY_HANDLER);
    }
    return new URL(spec);
  }

  private static final class TestFramePanel extends FramePanel {
    private static final long serialVersionUID = 1L;
    private final WindowCallback callback;

    TestFramePanel(final WindowCallback callback) {
      super();
      this.callback = callback;
    }

    TestFramePanel(final FramePanel parent, final WindowCallback callback) {
      super(parent);
      this.callback = callback;
    }

    @Override
    protected WindowCallback getWindowCallback() {
      return this.callback;
    }
  }

  private static final class RecordingCallback implements WindowCallback {
    final List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
    final List<URL> openInTabUrls = Collections.synchronizedList(new ArrayList<>());
    final List<RequestType> openInTabRequestTypes = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void handleDocumentAccess(final NavigatorFrame frame, final ClientletResponse response) {
    }

    @Override
    public void handleDocumentRendering(final NavigatorFrame frame, final ClientletResponse response,
        final ComponentContent content) {
    }

    @Override
    public void handleError(final NavigatorFrame frame, final ClientletResponse response, final Throwable exception,
        final RequestType requestType) {
      errors.add(exception);
    }

    @Override
    public void updateProgress(final org.lobobrowser.ua.NavigatorProgressEvent event) {
    }

    @Override
    public String getStatus() {
      return null;
    }

    @Override
    public void setStatus(final NavigatorFrame frame, final String status) {
    }

    @Override
    public String getDefaultStatus() {
      return null;
    }

    @Override
    public void setDefaultStatus(final NavigatorFrame frame, final String defaultStatus) {
    }

    @Override
    public NavigatorFrame openInTab(final NavigatorFrame opener, final URL url, final String method,
        final ParameterInfo pinfo, final String tabWindowId, final Properties windowProperties,
        final RequestType requestType) {
      openInTabUrls.add(url);
      openInTabRequestTypes.add(requestType);
      return opener;
    }
  }

  private static final class StubContent implements ComponentContent {
    private final Component component = new JPanel();

    @Override
    public Component getComponent() {
      return component;
    }

    @Override
    public Object getContentObject() {
      return null;
    }

    @Override
    public String getDescription() {
      return "";
    }

    @Override
    public String getMimeType() {
      return "text/html";
    }

    @Override
    public String getSourceCode() {
      return "";
    }

    @Override
    public String getTitle() {
      return "Stub";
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
    public void setProperty(final String name, final Object value) {
    }

    @Override
    public boolean canCopy() {
      return false;
    }

    @Override
    public boolean copy() {
      return false;
    }
  }

  private static final class StubResponse implements ClientletResponse {
    private final @NonNull URL url;
    private final RequestType requestType;

    StubResponse(final @NonNull URL url, final RequestType requestType) {
      this.url = url;
      this.requestType = requestType;
    }

    @Override
    public boolean isCacheable() {
      return false;
    }

    @Override
    public String getMimeType() {
      return "text/html";
    }

    @Override
    public String getContentType() {
      return "text/html; charset=UTF-8";
    }

    @Override
    public int getContentLength() {
      return 0;
    }

    @Override
    public String getCharset() {
      return "UTF-8";
    }

    @Override
    public boolean isCharsetProvided() {
      return true;
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(new byte[0]);
    }

    @Override
    public @NonNull URL getResponseURL() {
      return url;
    }

    @Override
    public String getHeader(final String name) {
      return null;
    }

    @Override
    public String[] getHeaders(final String name) {
      return new String[0];
    }

    @Override
    public Iterator<String> getHeaderNames() {
      return Collections.emptyIterator();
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
    public boolean isFromCache() {
      return false;
    }

    @Override
    public boolean matches(final String mimeType, final String[] fileExtensions) {
      return false;
    }

    @Override
    public Object getTransientCachedObject() {
      return null;
    }

    @Override
    public void setNewTransientCachedObject(final Object object, final int approxSize) {
    }

    @Override
    public <T extends Serializable> T getPersistentCachedObject(final ClassLoader classLoader, final Class<T> type) {
      return null;
    }

    @Override
    public void setNewPersistentCachedObject(final Serializable object) {
    }

    @Override
    public Date getDate() {
      return null;
    }

    @Override
    public String getLastRequestMethod() {
      return "GET";
    }

    @Override
    public RequestType getRequestType() {
      return requestType;
    }

    @Override
    public boolean isNewNavigationAction() {
      return true;
    }
  }

  private HttpServer server;
  private int port;
  private final AtomicInteger serverHits = new AtomicInteger();
  private volatile CountDownLatch hitLatch;

  @BeforeEach
  void startServer() throws IOException {
    serverHits.set(0);
    hitLatch = null;
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      serverHits.incrementAndGet();
      final byte[] body = "<html><body>local-ok</body></html>".getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
      final CountDownLatch latch = hitLatch;
      if (latch != null) {
        latch.countDown();
      }
    });
    server.start();
    port = server.getAddress().getPort();
  }

  @AfterEach
  void stopServer() {
    RequestEngine.getInstance().cancelAllRequests();
    if (server != null) {
      server.stop(0);
    }
  }

  private TestFramePanel createFrameAt(final RecordingCallback callback, final String initialUrl) throws Exception {
    final TestFramePanel frame = new TestFramePanel(callback);
    final @NonNull URL url = testUrl(initialUrl);
    SwingUtilities.invokeAndWait(() -> frame.replaceContentImpl(new StubResponse(url, RequestType.ADDRESS_BAR), new StubContent()));
    return frame;
  }

  @Test
  void hardBlocksNonClickAndNonHttpLocalNavigationsFromPublicFrameWithoutPrompting() throws Exception {
    final RecordingCallback callback = new RecordingCallback();
    final TestFramePanel frame = createFrameAt(callback, "https://example.test/");
    final AtomicInteger promptCount = new AtomicInteger();
    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> {
      promptCount.incrementAndGet();
      return true;
    });

    final @NonNull URL localHit = testUrl("http://127.0.0.1:" + port + "/hit");

    // 1. CLICK to file:// is hard-blocked and reports LocalAccessBlockedException
    frame.linkClicked(testUrl("file:///etc/passwd"), TargetType.SELF, null);
    assertEquals(1, callback.errors.size());
    assertInstanceOf(LocalAccessBlockedException.class, callback.errors.get(0));

    // 2. CLICK to about:bookmarks is hard-blocked
    frame.linkClicked(testUrl("about:bookmarks"), TargetType.SELF, null);
    assertEquals(2, callback.errors.size());
    assertInstanceOf(LocalAccessBlockedException.class, callback.errors.get(1));

    // 3. FORM POST, PROGRAMMATIC, FRAME, DOWNLOAD are hard-blocked
    frame.navigate(localHit, "POST", null, TargetType.SELF, RequestType.FORM);
    frame.navigate(localHit, "GET", null, TargetType.SELF, RequestType.PROGRAMMATIC);
    frame.navigate(localHit, "GET", null, TargetType.SELF, RequestType.FRAME);
    frame.navigate(localHit, "GET", null, TargetType.SELF, RequestType.DOWNLOAD);

    // 4. OPEN_WINDOW returns null and does not open tab
    assertNull(frame.open(localHit, "GET", null, null, new Properties()));
    assertTrue(callback.openInTabUrls.isEmpty());

    // 5. Child subframe SELF click is hard-blocked
    final TestFramePanel child = new TestFramePanel(frame, callback);
    child.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> {
      promptCount.incrementAndGet();
      return true;
    });
    assertEquals(AddressSpace.PUBLIC, child.getFrameAddressSpace());
    child.linkClicked(localHit, TargetType.SELF, null);

    assertEquals(0, promptCount.get(), "Prompt must never be shown for hard-blocked navigations");
    assertEquals(0, serverHits.get(), "Blocked navigations must never contact local server");
  }

  @Test
  void topLevelClickPromptsUserForCancelAndProceed() throws Exception {
    final RecordingCallback callback = new RecordingCallback();
    final TestFramePanel frame = createFrameAt(callback, "https://example.test/");
    final @NonNull URL localHit = testUrl("http://127.0.0.1:" + port + "/hit");

    final AtomicInteger promptCount = new AtomicInteger();
    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> {
      promptCount.incrementAndGet();
      return false; // Cancel
    });
    frame.linkClicked(localHit, TargetType.SELF, null);
    assertEquals(1, promptCount.get());
    assertEquals(0, serverHits.get());
    assertTrue(callback.errors.isEmpty(), "Cancel should stay on page without error page");

    hitLatch = new CountDownLatch(1);
    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> {
      promptCount.incrementAndGet();
      return true; // Proceed
    });
    frame.linkClicked(localHit, TargetType.SELF, null);
    assertEquals(2, promptCount.get());
    assertTrue(hitLatch.await(5, TimeUnit.SECONDS), "Proceed should navigate to local server");
  }

  @Test
  void privateFrameClickToLoopbackPromptsUser() throws Exception {
    final RecordingCallback callback = new RecordingCallback();
    final TestFramePanel frame = createFrameAt(callback, "http://192.168.1.10/");
    final @NonNull URL localHit = testUrl("http://127.0.0.1:" + port + "/hit");
    final AtomicInteger promptCount = new AtomicInteger();
    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> {
      promptCount.incrementAndGet();
      assertEquals(AddressSpace.PRIVATE, srcSpace);
      assertEquals(AddressSpace.LOOPBACK, tgtSpace);
      return false;
    });

    frame.linkClicked(localHit, TargetType.SELF, null);
    assertEquals(1, promptCount.get());
    assertEquals(0, serverHits.get());
  }

  @Test
  void blankTargetClickPromptsAndUsesChromeRequestTypeOnProceed() throws Exception {
    final RecordingCallback callback = new RecordingCallback();
    final TestFramePanel frame = createFrameAt(callback, "https://example.test/");
    final @NonNull URL localHit = testUrl("http://127.0.0.1:" + port + "/hit");

    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> false);
    frame.linkClicked(localHit, TargetType.BLANK, null);
    assertTrue(callback.openInTabUrls.isEmpty());

    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> true);
    frame.linkClicked(localHit, TargetType.BLANK, null);
    assertEquals(List.of(localHit), callback.openInTabUrls);
    assertEquals(List.of(RequestType.CHROME), callback.openInTabRequestTypes);
  }

  @Test
  void browserInitiatedNavigationsBypassPrompt() throws Exception {
    final RecordingCallback callback = new RecordingCallback();
    final TestFramePanel frame = createFrameAt(callback, "https://example.test/");
    final AtomicInteger promptCount = new AtomicInteger();
    frame.setLocalNavigationPrompt((f, src, tgt, srcSpace, tgtSpace) -> {
      promptCount.incrementAndGet();
      return false;
    });
    final @NonNull URL localHit = testUrl("http://127.0.0.1:" + port + "/hit");

    hitLatch = new CountDownLatch(1);
    frame.navigate(localHit, RequestType.ADDRESS_BAR);
    assertTrue(hitLatch.await(5, TimeUnit.SECONDS));

    hitLatch = new CountDownLatch(1);
    frame.navigate(localHit, RequestType.CHROME);
    assertTrue(hitLatch.await(5, TimeUnit.SECONDS));

    assertEquals(0, promptCount.get());
  }

  @Test
  void childFramesAndAboutBlankInheritParentAddressSpace() throws Exception {
    final RecordingCallback callback = new RecordingCallback();
    final TestFramePanel publicParent = createFrameAt(callback, "https://example.test/");
    final TestFramePanel publicChild = new TestFramePanel(publicParent, callback);
    assertEquals(AddressSpace.PUBLIC, publicChild.getFrameAddressSpace());

    final TestFramePanel loopbackParent = createFrameAt(callback, "http://127.0.0.1:" + port + "/");
    final TestFramePanel loopbackChild = new TestFramePanel(loopbackParent, callback);
    assertEquals(AddressSpace.LOOPBACK, loopbackChild.getFrameAddressSpace());

    publicParent.navigate(testUrl("about:blank"), RequestType.PROGRAMMATIC);
    assertEquals(AddressSpace.PUBLIC, publicParent.getFrameAddressSpace());
  }
}
