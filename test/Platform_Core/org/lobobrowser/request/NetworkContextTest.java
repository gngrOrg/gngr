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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.X509TrustManager;
import javax.swing.JPanel;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.main.TrustManager;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.io.IORoutines;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsExchange;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;

import okhttp3.OkHttpClient;

@Tag("isolated")
@Timeout(20)
class NetworkContextTest {

  private static final char[] STORE_PASSWORD = "changeit".toCharArray();

  @TempDir
  static Path tempDir;

  private static SSLContext serverSslContext;
  private static X509TrustManager testTrustManager;
  private static OkHttpClient baseClient;

  private HttpServer httpServer;
  private HttpsServer httpsServer;
  private ExecutorService serverExecutor;
  private int httpPort;
  private int httpsPort;

  @BeforeAll
  static void setUpTls() throws Exception {
    final Path keystorePath = tempDir.resolve("test-server.p12");
    final Path keytool = Paths.get(System.getProperty("java.home"), "bin", "keytool");
    final ProcessBuilder pb = new ProcessBuilder(
        keytool.toString(),
        "-genkeypair",
        "-alias", "localhost",
        "-keyalg", "RSA",
        "-keysize", "2048",
        "-storetype", "PKCS12",
        "-keystore", keystorePath.toString(),
        "-storepass", new String(STORE_PASSWORD),
        "-keypass", new String(STORE_PASSWORD),
        "-dname", "CN=localhost",
        "-ext", "SAN=dns:localhost,ip:127.0.0.1",
        "-validity", "365");
    pb.redirectErrorStream(true);
    final Process proc = pb.start();
    final String output = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertEquals(0, proc.waitFor(), "keytool failed: " + output);

    final KeyStore ks = KeyStore.getInstance("PKCS12");
    try (InputStream in = Files.newInputStream(keystorePath)) {
      ks.load(in, STORE_PASSWORD);
    }

    final KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    kmf.init(ks, STORE_PASSWORD);

    serverSslContext = SSLContext.getInstance("TLSv1.2");
    serverSslContext.init(kmf.getKeyManagers(), null, null);

    testTrustManager = TrustManager.getX509TM(ks);
    baseClient = OkHttpClientManager.getClient();
  }

  @BeforeEach
  void setUpServers() throws IOException {
    serverExecutor = Executors.newCachedThreadPool();

    httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    httpServer.setExecutor(serverExecutor);
    httpPort = httpServer.getAddress().getPort();

    httpsServer = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    httpsServer.setExecutor(serverExecutor);
    httpsServer.setHttpsConfigurator(new HttpsConfigurator(serverSslContext) {
      @Override
      public void configure(final HttpsParameters params) {
        final SSLParameters sslParams = getSSLContext().getDefaultSSLParameters();
        sslParams.setProtocols(new String[] {"TLSv1.2"});
        params.setSSLParameters(sslParams);
      }
    });
    httpsPort = httpsServer.getAddress().getPort();
  }

  @AfterEach
  void tearDownServers() {
    if (httpServer != null) {
      httpServer.stop(0);
    }
    if (httpsServer != null) {
      httpsServer.stop(0);
    }
    if (serverExecutor != null) {
      serverExecutor.shutdownNow();
    }
  }

  private NetworkContext newTestContext() {
    return new NetworkContext(baseClient, testTrustManager);
  }

  private static String fetchBody(final @NonNull URL url, final NetworkContext ctx, final HostnameVerifier verifier) {
    final AtomicReference<String> body = new AtomicReference<>();
    final SimpleRequestHandler handler = new SimpleRequestHandler(url, RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public Optional<NetworkContext> getNetworkContext() {
        return Optional.of(ctx);
      }

      @Override
      public HostnameVerifier getHostnameVerifier() {
        return verifier != null ? verifier : super.getHostnameVerifier();
      }

      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        body.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(false);
      }
    };
    RequestEngine.getInstance().inlineRequest(handler);
    return body.get();
  }

  private static String sessionIdHex(final SSLSession session) {
    final byte[] id = session.getId();
    final StringBuilder sb = new StringBuilder(id.length * 2);
    for (final byte b : id) {
      sb.append(String.format("%02x", b & 0xff));
    }
    return sb.toString();
  }

  private static void waitUntilDisposed(final NetworkContext ctx) throws InterruptedException {
    final long deadline = System.currentTimeMillis() + 3000L;
    while (!ctx.isDisposed() && (System.currentTimeMillis() < deadline)) {
      Thread.sleep(10L);
    }
    assertTrue(ctx.isDisposed(), "Expected NetworkContext to be disposed asynchronously");
  }

  @Test
  void domainValidationSiteKeyComputation() throws Exception {
    assertEquals("https://example.com", DomainValidation.getSiteKey(new URL("https://a.b.example.com/path")));
    assertEquals("https://example.com", DomainValidation.getSiteKey(new URL("https://c.example.com:8443/other")));
    assertEquals("https://news.co.uk", DomainValidation.getSiteKey(new URL("https://www.news.co.uk/a")));
    assertEquals("https://news.co.uk", DomainValidation.getSiteKey(new URL("https://shop.news.co.uk/b")));
    assertEquals("http://example.com", DomainValidation.getSiteKey(new URL("http://example.com/a")));
    assertNotEquals(
        DomainValidation.getSiteKey(new URL("http://example.com/a")),
        DomainValidation.getSiteKey(new URL("https://example.com/a")));
    assertEquals("http://127.0.0.1", DomainValidation.getSiteKey(new URL("http://127.0.0.1:8080/a")));
    assertEquals("http://[::1]", DomainValidation.getSiteKey(new URL("http://[::1]:8080/a")));
    assertEquals("http://localhost", DomainValidation.getSiteKey(new URL("http://LOCALHOST.:8080/a")));
    final URLStreamHandler dummyHandler = new URLStreamHandler() {
      @Override
      protected URLConnection openConnection(final URL u) {
        return null;
      }
    };
    assertNull(DomainValidation.getSiteKey(new URL(null, "about:blank", dummyHandler)));
    assertNull(DomainValidation.getSiteKey(new URL(null, "data:text/plain,hello", dummyHandler)));
    assertNull(DomainValidation.getSiteKey(new URL("file:///tmp/example.html")));
    assertNull(DomainValidation.getSiteKey(null));
  }

  @Test
  void intraContextHttpsReusesSocketAcrossRequests() throws Exception {
    httpsServer.createContext("/echo-port", ex -> {
      final byte[] payload = String.valueOf(ex.getRemoteAddress().getPort()).getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "text/plain");
      ex.getResponseHeaders().add("Cache-Control", "no-store");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    httpsServer.start();

    final NetworkContext ctx = newTestContext();
    try {
      final @NonNull URL target = new URL("https://127.0.0.1:" + httpsPort + "/echo-port");
      final String silentPort1 = fetchBody(target, ctx, null);
      final String silentPort2 = fetchBody(target, ctx, null);
      assertEquals(silentPort1, silentPort2, "Silent HTTPS requests in the same context must reuse the socket");

      final Component dummyComponent = new JPanel();
      final String interactivePort1 = fetchBody(target, ctx, NetworkContext.interactiveHostnameVerifier(dummyComponent));
      final String interactivePort2 = fetchBody(target, ctx, NetworkContext.interactiveHostnameVerifier(dummyComponent));
      assertEquals(interactivePort1, interactivePort2, "Interactive HTTPS requests for the same component must reuse the socket");
    } finally {
      ctx.dispose();
    }
  }

  @Test
  void crossContextIsolatesTcpSocketsForHttpAndHttps() throws Exception {
    httpServer.createContext("/echo-port", ex -> {
      final byte[] payload = String.valueOf(ex.getRemoteAddress().getPort()).getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "text/plain");
      ex.getResponseHeaders().add("Cache-Control", "no-store");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    httpsServer.createContext("/echo-port", ex -> {
      final byte[] payload = String.valueOf(ex.getRemoteAddress().getPort()).getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "text/plain");
      ex.getResponseHeaders().add("Cache-Control", "no-store");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    httpServer.start();
    httpsServer.start();

    final NetworkContext ctx1 = newTestContext();
    final NetworkContext ctx2 = newTestContext();
    try {
      final @NonNull URL httpUrl = new URL("http://127.0.0.1:" + httpPort + "/echo-port");
      final String httpC1P1 = fetchBody(httpUrl, ctx1, null);
      final String httpC1P2 = fetchBody(httpUrl, ctx1, null);
      final String httpC2P1 = fetchBody(httpUrl, ctx2, null);
      assertEquals(httpC1P1, httpC1P2);
      assertNotEquals(httpC1P1, httpC2P1, "HTTP sockets must not be shared across NetworkContexts");

      final @NonNull URL httpsUrl = new URL("https://127.0.0.1:" + httpsPort + "/echo-port");
      final String httpsC1P1 = fetchBody(httpsUrl, ctx1, null);
      final String httpsC1P2 = fetchBody(httpsUrl, ctx1, null);
      final String httpsC2P1 = fetchBody(httpsUrl, ctx2, null);
      assertEquals(httpsC1P1, httpsC1P2);
      assertNotEquals(httpsC1P1, httpsC2P1, "HTTPS sockets must not be shared across NetworkContexts");
    } finally {
      ctx1.dispose();
      ctx2.dispose();
    }
  }

  @Test
  void crossContextIsolatesTlsSessionResumption() throws Exception {
    httpsServer.createContext("/tls-info", ex -> {
      final HttpsExchange httpsExchange = (HttpsExchange) ex;
      final String info = ex.getRemoteAddress().getPort() + ":" + sessionIdHex(httpsExchange.getSSLSession());
      final byte[] payload = info.getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "text/plain");
      ex.getResponseHeaders().add("Cache-Control", "no-store");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    httpsServer.start();

    final NetworkContext ctx1 = newTestContext();
    final NetworkContext ctx2 = newTestContext();
    try {
      final @NonNull URL tlsUrl = new URL("https://127.0.0.1:" + httpsPort + "/tls-info");
      final String[] first = fetchBody(tlsUrl, ctx1, null).split(":", 2);
      ctx1.getConnectionPool().evictAll();
      final String[] resumed = fetchBody(tlsUrl, ctx1, null).split(":", 2);
      assertNotEquals(first[0], resumed[0], "Evicting connection pool should force a new TCP socket");
      assertEquals(first[1], resumed[1], "Same NetworkContext should resume its own TLSv1.2 session");

      final String[] otherContext = fetchBody(tlsUrl, ctx2, null).split(":", 2);
      assertNotEquals(first[0], otherContext[0]);
      assertNotEquals(first[1], otherContext[1], "Different NetworkContext must not resume ctx1's TLS session");
    } finally {
      ctx1.dispose();
      ctx2.dispose();
    }
  }

  @Test
  void contextsShareDispatcherAndDisposeIndependently() throws Exception {
    httpServer.createContext("/ping", ex -> {
      final byte[] payload = "pong".getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Cache-Control", "no-store");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    httpServer.start();

    final NetworkContext ctx1 = newTestContext();
    final NetworkContext ctx2 = newTestContext();
    try {
      assertSame(
          ctx1.getClient().dispatcher().executorService(),
          ctx2.getClient().dispatcher().executorService(),
          "Derived clients must share OkHttp's Dispatcher executor");

      final @NonNull URL pingUrl = new URL("http://127.0.0.1:" + httpPort + "/ping");
      assertEquals("pong", fetchBody(pingUrl, ctx1, null));
      assertEquals("pong", fetchBody(pingUrl, ctx2, null));
      assertTrue(ctx1.getConnectionPool().connectionCount() >= 1);
      assertTrue(ctx2.getConnectionPool().connectionCount() >= 1);

      ctx1.dispose();
      assertTrue(ctx1.isDisposed());
      assertEquals(0, ctx1.getConnectionPool().connectionCount(), "dispose() must immediately evict idle connections");
      assertTrue(ctx2.getConnectionPool().connectionCount() >= 1, "Disposing ctx1 must not affect ctx2");

      final List<NetworkContext> extra = new ArrayList<>();
      for (int i = 0; i < 10; i++) {
        final NetworkContext c = newTestContext();
        assertSame(ctx2.getClient().dispatcher().executorService(), c.getClient().dispatcher().executorService());
        extra.add(c);
      }
      for (final NetworkContext c : extra) {
        c.dispose();
      }
    } finally {
      ctx1.dispose();
      ctx2.dispose();
    }
  }

  @Test
  void framePanelContextRotationInheritanceAndDisposal() throws Exception {
    final FramePanel top = new FramePanel("top-test");
    final FramePanel child = new FramePanel(top);
    try {
      top.updateNetworkContextForNavigation(new URL("https://a.example.com/1"));
      final NetworkContext ctx1 = top.getNetworkContext();
      assertSame(ctx1, child.getNetworkContext(), "Child frame must inherit top-level frame's NetworkContext");

      top.updateNetworkContextForNavigation(new URL("https://b.example.com/2"));
      assertSame(ctx1, top.getNetworkContext(), "Same-site navigation must keep the same NetworkContext");

      top.updateNetworkContextForNavigation(new URL("https://other.org/1"));
      final NetworkContext ctx2 = top.getNetworkContext();
      assertNotSame(ctx1, ctx2, "Cross-site navigation must rotate NetworkContext");
      waitUntilDisposed(ctx1);

      top.updateNetworkContextForNavigation(new URL("http://other.org/1"));
      final NetworkContext ctx3 = top.getNetworkContext();
      assertNotSame(ctx2, ctx3, "Scheme change must rotate NetworkContext");
      waitUntilDisposed(ctx2);

      top.disposeNetworkContext();
      waitUntilDisposed(ctx3);
      final NetworkContext ctx4 = top.getNetworkContext();
      assertNotSame(ctx3, ctx4);
      assertFalse(ctx4.isDisposed());
    } finally {
      top.disposeNetworkContext();
    }
  }

  @Test
  void crossSiteTopLevelRedirectRotatesFrameNetworkContext() throws Exception {
    httpServer.createContext("/start", ex -> {
      ex.getResponseHeaders().add("Location", "http://localhost:" + httpPort + "/end");
      ex.sendResponseHeaders(302, -1);
      ex.close();
    });
    httpServer.createContext("/end", ex -> {
      final byte[] payload = "redirected".getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Cache-Control", "no-store");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    httpServer.start();

    final FramePanel top = new FramePanel("redirect-test");
    try {
      final @NonNull URL startUrl = new URL("http://127.0.0.1:" + httpPort + "/start");
      top.updateNetworkContextForNavigation(startUrl);
      final NetworkContext before = top.getNetworkContext();

      final AtomicReference<String> body = new AtomicReference<>();
      final ClientletRequest req = new ClientletRequestImpl(startUrl, RequestType.ADDRESS_BAR);
      final UserAgentContext uac = new SilentUserAgentContextImpl(top);
      final ClientletRequestHandler handler = new ClientletRequestHandler(req, null, top, uac) {
        @Override
        public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
            throws ClientletException, IOException {
          body.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
          consumer.accept(false);
        }
      };

      RequestEngine.getInstance().inlineRequest(handler);
      assertEquals("redirected", body.get());
      final NetworkContext after = top.getNetworkContext();
      assertNotSame(before, after, "Cross-site top-level redirect must rotate FramePanel's NetworkContext");
      waitUntilDisposed(before);
    } finally {
      top.disposeNetworkContext();
    }
  }
}
