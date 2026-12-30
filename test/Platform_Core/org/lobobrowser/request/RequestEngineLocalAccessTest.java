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
package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.security.LocalAccessBlockedException;
import org.lobobrowser.settings.ConnectionSettings;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.RequestKind;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import okhttp3.Dns;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

@Tag("isolated")
@Timeout(10)
class RequestEngineLocalAccessTest {

  private HttpServer server;
  private ExecutorService serverExecutor;
  private int port;

  @BeforeEach
  void setUp() throws IOException {
    serverExecutor = Executors.newCachedThreadPool();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(serverExecutor);
    port = server.getAddress().getPort();
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
    if (serverExecutor != null) {
      serverExecutor.shutdownNow();
    }
  }

  private static void sendText(final HttpExchange ex, final int status, final String text) throws IOException {
    final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    ex.sendResponseHeaders(status, bytes.length);
    ex.getResponseBody().write(bytes);
    ex.close();
  }

  private static Response syntheticRedirect(final okhttp3.Request req, final int code, final String location) {
    return new Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("Found")
        .header("Location", location)
        .body(ResponseBody.create("redirect", MediaType.get("text/plain")))
        .build();
  }

  private static Response syntheticOk(final okhttp3.Request req, final String body) {
    return new Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(ResponseBody.create(body, MediaType.get("text/plain")))
        .build();
  }

  private static NetworkContext contextWith(final Dns dns, final Interceptor appInterceptor) {
    final OkHttpClient.Builder builder = OkHttpClientManager.getClient().newBuilder();
    if (dns != null) {
      builder.dns(dns);
    }
    if (appInterceptor != null) {
      builder.addInterceptor(appInterceptor);
    }
    return new NetworkContext(builder.build(), OkHttpClientManager.getTrustManager());
  }

  private static Dns loopbackFakeDns(final String... hosts) throws IOException {
    final InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
    return hostname -> {
      for (final String host : hosts) {
        if (host.equalsIgnoreCase(hostname)) {
          return List.of(loopback);
        }
      }
      throw new UnknownHostException("Unexpected DNS lookup in test: " + hostname);
    };
  }

  private static final class RecordingHandler extends SimpleRequestHandler {
    private final AddressSpace initiatorSpace;
    private final RequestKind requestKind;
    private final NetworkContext networkContext;
    final AtomicBoolean responseProcessed = new AtomicBoolean(false);
    final AtomicReference<Throwable> error = new AtomicReference<>();
    final AtomicReference<String> body = new AtomicReference<>();
    final AtomicReference<ClientletResponse> lastResponse = new AtomicReference<>();
    final AtomicReference<AddressSpace> observedResolvedSpace = new AtomicReference<>();
    final AtomicReference<InetAddress> observedRemoteAddress = new AtomicReference<>();

    RecordingHandler(final @NonNull URL url, final RequestType requestType, final UserAgentContext uaContext,
        final AddressSpace initiatorSpace, final RequestKind requestKind, final NetworkContext networkContext) {
      super(url, requestType, uaContext);
      this.initiatorSpace = initiatorSpace;
      this.requestKind = requestKind;
      this.networkContext = networkContext;
    }

    @Override
    public Optional<AddressSpace> getInitiatorAddressSpace() {
      return Optional.ofNullable(this.initiatorSpace);
    }

    @Override
    public Optional<RequestKind> getRequestKind() {
      return Optional.ofNullable(this.requestKind);
    }

    @Override
    public Optional<NetworkContext> getNetworkContext() {
      return Optional.ofNullable(this.networkContext);
    }

    @Override
    public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
        throws IOException {
      responseProcessed.set(true);
      lastResponse.set(response);
      if (response instanceof ClientletResponseImpl impl) {
        // Check captured OkHttp metadata via response stream read.
        body.set(new String(impl.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
      } else {
        body.set(new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
      }
      consumer.accept(true);
    }

    @Override
    public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType) {
      error.set(exception);
      return true;
    }
  }

  @Test
  void dnsRebindingIsBlockedBeforeTcpConnect() throws Exception {
    final AtomicInteger serverHits = new AtomicInteger();
    server.createContext("/secret", ex -> {
      serverHits.incrementAndGet();
      sendText(ex, 200, "top-secret");
    });
    server.start();

    final NetworkContext ctx = contextWith(loopbackFakeDns("rebind.test"), null);
    try {
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://rebind.test:" + port + "/secret"),
          RequestType.ELEMENT,
          new FakeUserAgentContext(),
          AddressSpace.PUBLIC,
          RequestKind.Image,
          ctx);

      RequestEngine.getInstance().inlineRequest(handler);

      assertFalse(handler.responseProcessed.get());
      assertInstanceOf(LocalAccessBlockedException.class, handler.error.get());
      assertEquals(0, serverHits.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void httpRedirectToFileIsBlocked() throws Exception {
    server.createContext("/to-file", ex -> {
      ex.getResponseHeaders().add("Location", "file:///etc/passwd");
      sendText(ex, 302, "redirect");
    });
    server.start();

    final NetworkContext ctx = contextWith(null, null);
    try {
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://127.0.0.1:" + port + "/to-file"),
          RequestType.ELEMENT,
          new FakeUserAgentContext(),
          AddressSpace.BROWSER_INTERNAL,
          null,
          ctx);

      RequestEngine.getInstance().inlineRequest(handler);

      assertFalse(handler.responseProcessed.get());
      assertInstanceOf(LocalAccessBlockedException.class, handler.error.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void publicRedirectToLoopbackIsBlockedEvenForBrowserInitiatedRequest() throws Exception {
    final AtomicInteger serverHits = new AtomicInteger();
    server.createContext("/secret", ex -> {
      serverHits.incrementAndGet();
      sendText(ex, 200, "secret");
    });
    server.start();

    final String target = "http://127.0.0.1:" + port + "/secret";
    final Interceptor interceptor = chain -> {
      final okhttp3.Request req = chain.request();
      if ("public.test".equals(req.url().host())) {
        return syntheticRedirect(req, 302, target);
      }
      return chain.proceed(req);
    };

    final NetworkContext ctx = contextWith(null, interceptor);
    try {
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://public.test/redir-local"),
          RequestType.PROGRAMMATIC,
          new FakeUserAgentContext(),
          AddressSpace.BROWSER_INTERNAL,
          null,
          ctx);

      RequestEngine.getInstance().inlineRequest(handler);

      assertFalse(handler.responseProcessed.get());
      assertInstanceOf(LocalAccessBlockedException.class, handler.error.get());
      assertEquals(0, serverHits.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void publicRedirectToDnsRebindingHostIsBlockedBeforeTcpConnect() throws Exception {
    final AtomicInteger serverHits = new AtomicInteger();
    server.createContext("/secret", ex -> {
      serverHits.incrementAndGet();
      sendText(ex, 200, "secret");
    });
    server.start();

    final String target = "http://rebind.test:" + port + "/secret";
    final Interceptor interceptor = chain -> {
      final okhttp3.Request req = chain.request();
      if ("public.test".equals(req.url().host())) {
        return syntheticRedirect(req, 302, target);
      }
      return chain.proceed(req);
    };

    final NetworkContext ctx = contextWith(loopbackFakeDns("rebind.test"), interceptor);
    try {
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://public.test/redir-rebind"),
          RequestType.PROGRAMMATIC,
          new FakeUserAgentContext(),
          AddressSpace.BROWSER_INTERNAL,
          null,
          ctx);

      RequestEngine.getInstance().inlineRequest(handler);

      assertFalse(handler.responseProcessed.get());
      assertInstanceOf(LocalAccessBlockedException.class, handler.error.get());
      assertEquals(0, serverHits.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void preCacheGateBlocksPublicContextFromReadingCachedLoopbackResource() throws Exception {
    final AtomicInteger serverHits = new AtomicInteger();
    server.createContext("/cached.png", ex -> {
      serverHits.incrementAndGet();
      ex.getResponseHeaders().add("Cache-Control", "max-age=3600");
      sendText(ex, 200, "local-cached-data");
    });
    server.start();

    final URL cachedUrl = new URL("http://127.0.0.1:" + port + "/cached.png");
    final NetworkContext ctx = contextWith(null, null);
    try {
      final RecordingHandler seedHandler = new RecordingHandler(
          cachedUrl, RequestType.ELEMENT, new FakeUserAgentContext(), AddressSpace.LOOPBACK, RequestKind.Image, ctx);
      RequestEngine.getInstance().inlineRequest(seedHandler);
      assertTrue(seedHandler.responseProcessed.get());
      assertEquals("local-cached-data", seedHandler.body.get());
      assertEquals(1, serverHits.get());

      // Sanity check: second LOOPBACK read comes from cache without hitting the server.
      final RecordingHandler cachedLoopback = new RecordingHandler(
          cachedUrl, RequestType.ELEMENT, new FakeUserAgentContext(), AddressSpace.LOOPBACK, RequestKind.Image, ctx);
      RequestEngine.getInstance().inlineRequest(cachedLoopback);
      assertTrue(cachedLoopback.responseProcessed.get());
      assertEquals("local-cached-data", cachedLoopback.body.get());
      assertEquals(1, serverHits.get());

      // PUBLIC context must be rejected before cache lookup.
      final RecordingHandler publicHandler = new RecordingHandler(
          cachedUrl, RequestType.ELEMENT, new FakeUserAgentContext(), AddressSpace.PUBLIC, RequestKind.Image, ctx);
      RequestEngine.getInstance().inlineRequest(publicHandler);
      assertFalse(publicHandler.responseProcessed.get());
      assertInstanceOf(LocalAccessBlockedException.class, publicHandler.error.get());
      assertEquals(1, serverHits.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void crossOriginXhrRedirectIsBlocked() throws Exception {
    final AtomicInteger otherHits = new AtomicInteger();
    final Interceptor interceptor = chain -> {
      final okhttp3.Request req = chain.request();
      if ("public.test".equals(req.url().host())) {
        return syntheticRedirect(req, 302, "http://other.test/secret");
      }
      if ("other.test".equals(req.url().host())) {
        otherHits.incrementAndGet();
        return syntheticOk(req, "other-secret");
      }
      return chain.proceed(req);
    };

    final NetworkContext ctx = contextWith(null, interceptor);
    try {
      final UserAgentContext permitAll = new FakeUserAgentContext() {
        @Override
        public boolean isRequestPermitted(final Request request) {
          return true;
        }
      };
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://public.test/api"),
          RequestType.ELEMENT,
          permitAll,
          AddressSpace.PUBLIC,
          RequestKind.XHR,
          ctx);

      RequestEngine.getInstance().inlineRequest(handler);

      assertFalse(handler.responseProcessed.get());
      assertInstanceOf(IOException.class, handler.error.get());
      assertEquals(0, otherHits.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void subresourcePermissionIsRecheckedOnRedirect() throws Exception {
    final AtomicInteger blockedHits = new AtomicInteger();
    final Interceptor interceptor = chain -> {
      final okhttp3.Request req = chain.request();
      if ("public.test".equals(req.url().host())) {
        return syntheticRedirect(req, 302, "http://blocked.test/img.png");
      }
      if ("blocked.test".equals(req.url().host())) {
        blockedHits.incrementAndGet();
        return syntheticOk(req, "img-bytes");
      }
      return chain.proceed(req);
    };

    final NetworkContext ctx = contextWith(null, interceptor);
    try {
      final UserAgentContext denyBlockedHost = new FakeUserAgentContext() {
        @Override
        public boolean isRequestPermitted(final Request request) {
          return !"blocked.test".equalsIgnoreCase(request.url.getHost());
        }
      };
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://public.test/img.png"),
          RequestType.ELEMENT,
          denyBlockedHost,
          AddressSpace.PUBLIC,
          RequestKind.Image,
          ctx);

      RequestEngine.getInstance().inlineRequest(handler);

      assertFalse(handler.responseProcessed.get());
      assertInstanceOf(IOException.class, handler.error.get());
      assertEquals(0, blockedHits.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void resolvedIpCaptureAndLoopbackNavigationSucceed() throws Exception {
    server.createContext("/ok", ex -> sendText(ex, 200, "hello-loopback"));
    server.start();

    final NetworkContext ctx = contextWith(loopbackFakeDns("alias.home"), null);
    try {
      // Direct OkHttp call verifies the network interceptor records the connected IP.
      final OkHttpClientManager.ResolvedAddressHolder holder = new OkHttpClientManager.ResolvedAddressHolder();
      final okhttp3.Request okReq = new okhttp3.Request.Builder()
          .url("http://alias.home:" + port + "/ok")
          .tag(OkHttpClientManager.ResolvedAddressHolder.class, holder)
          .build();
      try (final Response resp = ctx.getClient().newCall(okReq).execute()) {
        assertEquals(200, resp.code());
        assertNotNull(holder.get());
        final OkHttpResponseConnection conn = new OkHttpResponseConnection(
            new URL("http://alias.home:" + port + "/ok"),
            ctx.getClient().newCall(okReq),
            resp,
            holder.get());
        assertEquals(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), conn.getRemoteAddress());
        assertEquals(AddressSpace.LOOPBACK, conn.getResolvedAddressSpace());
      }

      // Browser-initiated navigation through RequestEngine succeeds for alias.home -> 127.0.0.1.
      final RecordingHandler handler = new RecordingHandler(
          new URL("http://alias.home:" + port + "/ok"),
          RequestType.ADDRESS_BAR,
          new FakeUserAgentContext(),
          AddressSpace.BROWSER_INTERNAL,
          null,
          ctx);
      RequestEngine.getInstance().inlineRequest(handler);
      assertTrue(handler.responseProcessed.get());
      assertEquals("hello-loopback", handler.body.get());
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void loadBytesAllowsLocalResourceForBrowserInternalButBlocksDefaultPublicFrame(@TempDir final Path tempDir)
      throws Exception {
    final byte[] expectedBytes = "icon-bytes".getBytes(StandardCharsets.UTF_8);
    final Path localFile = tempDir.resolve("logo.png");
    Files.write(localFile, expectedBytes);
    final String localFileUrl = localFile.toUri().toURL().toExternalForm();

    final FramePanel freshFrame = new FramePanel();
    assertEquals(AddressSpace.PUBLIC, freshFrame.getFrameAddressSpace());
    final UserAgentContext uaContext = new SilentUserAgentContextImpl(freshFrame);

    final byte[] loaded = RequestEngine.getInstance().loadBytes(
        localFileUrl, uaContext, AddressSpace.BROWSER_INTERNAL);
    assertArrayEquals(expectedBytes, loaded);

    final ClientletException ex = assertThrows(ClientletException.class,
        () -> RequestEngine.getInstance().loadBytes(localFileUrl, uaContext));
    assertInstanceOf(LocalAccessBlockedException.class, ex.getCause());
  }

  @Test
  void connectionSettingsDisablesLocalProxyBypassWhenRequested() {
    final ConnectionSettings settings = ConnectionSettings.getInstance();
    final Proxy.Type origType = settings.getProxyType();
    final InetSocketAddress origAddr = settings.getInetSocketAddress();
    final boolean origBypass = settings.isDisableProxyForLocalAddresses();
    try {
      final InetSocketAddress proxyAddr = new InetSocketAddress("127.0.0.1", 8888);
      settings.setProxyType(Proxy.Type.HTTP);
      settings.setInetSocketAddress(proxyAddr);
      settings.setDisableProxyForLocalAddresses(true);

      assertEquals(Proxy.NO_PROXY, settings.getProxy("localhost"));
      assertEquals(Proxy.NO_PROXY, settings.getProxy("localhost", true));
      assertEquals(new Proxy(Proxy.Type.HTTP, proxyAddr), settings.getProxy("localhost", false));
    } finally {
      settings.setProxyType(origType);
      settings.setInetSocketAddress(origAddr);
      settings.setDisableProxyForLocalAddresses(origBypass);
    }
  }
}
