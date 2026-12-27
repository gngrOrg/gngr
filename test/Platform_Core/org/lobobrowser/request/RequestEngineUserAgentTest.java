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
package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.net.ssl.HostnameVerifier;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.settings.GeneralSettings;
import org.lobobrowser.settings.UserAgentMode;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

@Tag("isolated")
@Timeout(10)
class RequestEngineUserAgentTest {

  private HttpServer server;
  private ExecutorService serverExecutor;
  private int port;
  private AtomicReference<Headers> capturedHeaders;

  @BeforeEach
  void setUp() throws IOException {
    GeneralSettings.getInstance().restoreDefaults();
    capturedHeaders = new AtomicReference<>();
    serverExecutor = Executors.newCachedThreadPool();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(serverExecutor);
    server.createContext("/ua", ex -> {
      capturedHeaders.set(ex.getRequestHeaders());
      final byte[] resp = "ok".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, resp.length);
      ex.getResponseBody().write(resp);
      ex.close();
    });
    server.start();
    port = server.getAddress().getPort();
  }

  @AfterEach
  void tearDown() {
    GeneralSettings.getInstance().restoreDefaults();
    if (server != null) {
      server.stop(0);
    }
    if (serverExecutor != null) {
      serverExecutor.shutdownNow();
    }
  }

  private @NonNull URL url(final String path) throws IOException {
    return new URL("http://127.0.0.1:" + port + path);
  }

  private static Headers sendGet(final @NonNull URL targetUrl, final NetworkContext networkContext,
      final AtomicReference<Headers> capturedHeaders) throws Exception {
    capturedHeaders.set(null);
    final ClientletRequest req = new ClientletRequestImpl(false, targetUrl, "GET", null, RequestType.PROGRAMMATIC);
    final UserAgentContext uac = new FakeUserAgentContext();
    final RequestHandler handler = new RequestHandler() {
      private volatile boolean cancelled;

      @Override
      public ClientletRequest getRequest() {
        return req;
      }

      @Override
      public @NonNull URL getLatestRequestURL() {
        return targetUrl;
      }

      @Override
      public String getLatestRequestMethod() {
        return "GET";
      }

      @Override
      public UserAgentContext getContext() {
        return uac;
      }

      @Override
      public HostnameVerifier getHostnameVerifier() {
        return OkHttpClientManager.getDefaultHostnameVerifier();
      }

      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        response.getInputStream().readAllBytes();
        consumer.accept(false);
      }

      @Override
      public boolean handleException(final ClientletResponse response, final Throwable exception,
          final RequestType requestType) {
        throw new AssertionError("Unexpected request failure", exception);
      }

      @Override
      public void handleProgress(final ProgressType progressType, final @NonNull URL url, final String method,
          final int value, final int max) {
      }

      @Override
      public void cancel() {
        this.cancelled = true;
      }

      @Override
      public boolean isCancelled() {
        return this.cancelled;
      }

      @Override
      public Optional<NetworkContext> getNetworkContext() {
        return Optional.ofNullable(networkContext);
      }
    };
    RequestEngine.getInstance().inlineRequest(handler);
    return capturedHeaders.get();
  }

  @Test
  void allUserAgentModesSentCorrectlyOnWireWithDefaultAndNetworkContextClients() throws Exception {
    final GeneralSettings settings = GeneralSettings.getInstance();
    final String expectedGngrUa = "gngr.info/" + PlatformInit.getInstance().getReleaseMajorVersion();
    final NetworkContext networkContext = new NetworkContext();
    try {
      for (final NetworkContext ctx : new NetworkContext[] { null, networkContext }) {
        // NONE: header must be completely omitted (not okhttp/... and not empty)
        settings.setUserAgentMode(UserAgentMode.NONE);
        final Headers noneHeaders = sendGet(url("/ua?mode=none"), ctx, capturedHeaders);
        assertFalse(noneHeaders.containsKey("User-Agent"),
            "Expected no User-Agent header in NONE mode, got: " + noneHeaders.get("User-Agent"));

        // EMPTY: header must be present with empty value
        settings.setUserAgentMode(UserAgentMode.EMPTY);
        final Headers emptyHeaders = sendGet(url("/ua?mode=empty"), ctx, capturedHeaders);
        assertTrue(emptyHeaders.containsKey("User-Agent"), "Expected User-Agent header in EMPTY mode");
        assertEquals("", emptyHeaders.getFirst("User-Agent"));

        // GNGR_VERSION
        settings.setUserAgentMode(UserAgentMode.GNGR_VERSION);
        final Headers gngrHeaders = sendGet(url("/ua?mode=gngr"), ctx, capturedHeaders);
        assertEquals(expectedGngrUa, gngrHeaders.getFirst("User-Agent"));

        // CUSTOM
        settings.setUserAgentMode(UserAgentMode.CUSTOM);
        settings.setCustomUserAgent("CustomBrowser/2.5 (Test)");
        final Headers customHeaders = sendGet(url("/ua?mode=custom"), ctx, capturedHeaders);
        assertEquals("CustomBrowser/2.5 (Test)", customHeaders.getFirst("User-Agent"));
      }
    } finally {
      networkContext.dispose();
    }
  }

  @Test
  void userAgentContextImplementationsMirrorSetting() {
    final GeneralSettings settings = GeneralSettings.getInstance();
    final String expectedGngrUa = "gngr.info/" + PlatformInit.getInstance().getReleaseMajorVersion();
    final FramePanel frame = new FramePanel();
    final UserAgentContext silent = new SilentUserAgentContextImpl(frame);
    final UserAgentContext impl = new UserAgentContextImpl(frame);

    settings.setUserAgentMode(UserAgentMode.NONE);
    assertEquals("", silent.getUserAgent());
    assertEquals("", impl.getUserAgent());

    settings.setUserAgentMode(UserAgentMode.EMPTY);
    assertEquals("", silent.getUserAgent());
    assertEquals("", impl.getUserAgent());

    settings.setUserAgentMode(UserAgentMode.GNGR_VERSION);
    assertEquals(expectedGngrUa, silent.getUserAgent());
    assertEquals(expectedGngrUa, impl.getUserAgent());

    settings.setUserAgentMode(UserAgentMode.CUSTOM);
    settings.setCustomUserAgent("CustomBrowser/2.5 (Test)");
    assertEquals("CustomBrowser/2.5 (Test)", silent.getUserAgent());
    assertEquals("CustomBrowser/2.5 (Test)", impl.getUserAgent());
  }
}
