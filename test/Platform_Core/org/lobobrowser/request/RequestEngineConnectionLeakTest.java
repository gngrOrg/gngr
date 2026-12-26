package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.zip.DeflaterOutputStream;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.clientlet.CancelClientletException;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.util.Urls;
import org.lobobrowser.util.io.IORoutines;
import org.lobobrowser.util.io.RecordedInputStream;

import com.sun.net.httpserver.HttpServer;

import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;

@Tag("isolated")
@Timeout(10)
class RequestEngineConnectionLeakTest {

  private static ConnectionPool connectionPool;
  private static OkHttpClient okHttpClient;
  private static Logger okHttpLogger;
  private static Handler leakLogHandler;
  private static final List<String> leakWarnings = Collections.synchronizedList(new ArrayList<>());

  private HttpServer server;
  private ExecutorService serverExecutor;
  private int port;

  @BeforeAll
  static void installOkHttpFactory() {
    connectionPool = new ConnectionPool(5, 5, TimeUnit.SECONDS);
    okHttpClient = new OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .followRedirects(false)
        .followSslRedirects(false)
        .build();
    OkHttpClientManager.setClient(okHttpClient);

    okHttpLogger = Logger.getLogger(OkHttpClient.class.getName());
    leakLogHandler = new Handler() {
      @Override
      public void publish(final LogRecord record) {
        if (record != null && record.getMessage() != null && record.getMessage().contains("was leaked")) {
          leakWarnings.add(record.getMessage());
        }
      }

      @Override
      public void flush() {
      }

      @Override
      public void close() {
      }
    };
    okHttpLogger.addHandler(leakLogHandler);
  }

  @AfterAll
  static void removeLogHandler() {
    OkHttpClientManager.setClient(null);
    if (okHttpLogger != null && leakLogHandler != null) {
      okHttpLogger.removeHandler(leakLogHandler);
    }
  }

  @BeforeEach
  void startServer() throws IOException {
    leakWarnings.clear();
    serverExecutor = Executors.newCachedThreadPool();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(serverExecutor);
    port = server.getAddress().getPort();
  }

  @AfterEach
  void stopServer() {
    if (server != null) {
      server.stop(0);
    }
    if (serverExecutor != null) {
      serverExecutor.shutdownNow();
    }
    connectionPool.evictAll();
  }

  private static void assertNoLeakedConnections() {
    final int active = connectionPool.connectionCount() - connectionPool.idleConnectionCount();
    assertEquals(0, active, "Expected zero active (non-idle) OkHttp connections");
    assertTrue(leakWarnings.isEmpty(), "Expected no OkHttp leak warnings, got: " + leakWarnings);
  }

  private @NonNull URL url(final String path) throws IOException {
    return new URL("http://127.0.0.1:" + port + path);
  }

  @Test
  void redirect302ClosesOriginalResponseBodyWithoutLeakingConnection() throws Exception {
    server.createContext("/redir", ex -> {
      final byte[] body = "moved".getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Location", "/ok");
      ex.sendResponseHeaders(302, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.createContext("/ok", ex -> {
      final byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.start();

    final AtomicReference<String> receivedBody = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(url("/redir"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        receivedBody.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(false);
      }
    });

    assertEquals("ok", receivedBody.get());
    assertNoLeakedConnections();
  }

  @Test
  void redirects307And308CloseOriginalResponseBodiesWithoutLeakingConnections() throws Exception {
    server.createContext("/redir307", ex -> {
      final byte[] body = "temp redirect".getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Location", "/redir308");
      ex.sendResponseHeaders(307, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.createContext("/redir308", ex -> {
      final byte[] body = "perm redirect".getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Location", "/ok");
      ex.sendResponseHeaders(308, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.createContext("/ok", ex -> {
      final byte[] body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.start();

    final AtomicReference<String> receivedBody = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(
        new SimpleRequestHandler(url("/redir307"), "POST", "payload=ok", RequestType.ELEMENT, new FakeUserAgentContext()) {
          @Override
          public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
              throws ClientletException, IOException {
            assertEquals("POST", response.getLastRequestMethod());
            receivedBody.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
            consumer.accept(false);
          }
        });

    assertEquals("payload=ok", receivedBody.get());
    assertNoLeakedConnections();
  }

  @Test
  void abortedInFlightRequestClosesResponseBodyWithoutLeakingConnection() throws Exception {
    final CountDownLatch serverRelease = new CountDownLatch(1);
    final CountDownLatch firstChunkRead = new CountDownLatch(1);
    final CountDownLatch requestDone = new CountDownLatch(1);

    server.createContext("/slow", ex -> {
      ex.sendResponseHeaders(200, 0);
      try {
        final OutputStream os = ex.getResponseBody();
        os.write("chunk1".getBytes(StandardCharsets.UTF_8));
        os.flush();
        serverRelease.await(5, TimeUnit.SECONDS);
      } catch (final Exception ignored) {
      } finally {
        ex.close();
      }
    });
    server.start();

    final SimpleRequestHandler handler = new SimpleRequestHandler(url("/slow"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void handleProgress(final ProgressType progressType, final @NonNull URL url, final String method,
          final int value, final int max) {
        if (progressType == ProgressType.DONE) {
          requestDone.countDown();
        }
      }

      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        final InputStream in = response.getInputStream();
        final byte[] buf = new byte[64];
        final int n = in.read(buf);
        if (n > 0) {
          firstChunkRead.countDown();
        }
        while (in.read(buf) != -1) {
          if (isCancelled()) {
            break;
          }
        }
        consumer.accept(false);
      }
    };

    RequestEngine.getInstance().scheduleRequest(handler);
    assertTrue(firstChunkRead.await(5, TimeUnit.SECONDS), "Timed out waiting for first chunk");
    RequestEngine.getInstance().cancelAllRequests();
    try {
      assertTrue(requestDone.await(5, TimeUnit.SECONDS), "Timed out waiting for aborted request to finish");
    } finally {
      serverRelease.countDown();
    }

    assertNoLeakedConnections();
  }

  @Test
  void cancelledHandlerBeforeReadingStreamDoesNotLeakConnection() throws Exception {
    server.createContext("/ok", ex -> {
      final byte[] body = "hello".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.start();

    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(url("/ok"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        throw new CancelClientletException("cancel");
      }
    });

    assertNoLeakedConnections();
  }

  @Test
  void http404WithoutReadingStreamClosesErrorStreamWithoutLeakingConnection() throws Exception {
    server.createContext("/notfound", ex -> {
      final byte[] body = "not found".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(404, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.start();

    final AtomicInteger status = new AtomicInteger();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(url("/notfound"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        status.set(response.getResponseCode());
        consumer.accept(false);
      }
    });

    assertEquals(404, status.get());
    assertNoLeakedConnections();
  }

  @Test
  void deflateEncodedResponseClosesStreamWithoutLeakingConnection() throws Exception {
    final String expected = "hello deflate payload";
    server.createContext("/deflate", ex -> {
      final ByteArrayOutputStream baos = new ByteArrayOutputStream();
      try (DeflaterOutputStream df = new DeflaterOutputStream(baos)) {
        df.write(expected.getBytes(StandardCharsets.UTF_8));
      }
      final byte[] compressed = baos.toByteArray();
      ex.getResponseHeaders().add("Content-Encoding", "deflate");
      ex.sendResponseHeaders(200, 0);
      ex.getResponseBody().write(compressed);
      ex.close();
    });
    server.start();

    final AtomicReference<String> decoded = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(url("/deflate"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        decoded.set(new String(IORoutines.load(response.getInputStream()), StandardCharsets.UTF_8));
        consumer.accept(false);
      }
    });

    assertEquals(expected, decoded.get());
    assertNoLeakedConnections();
  }

  @Test
  void notModified304RevalidationClosesResponseWithoutLeakingConnection() throws Exception {
    final byte[] payload = "cached body".getBytes(StandardCharsets.UTF_8);
    final String dateHeader = Urls.PATTERN_RFC1123.format(new Date(System.currentTimeMillis() - 60_000));
    final AtomicInteger hits = new AtomicInteger();

    server.createContext("/cached", ex -> {
      final int call = hits.incrementAndGet();
      if (call > 1 && ex.getRequestHeaders().containsKey("If-Modified-Since")) {
        ex.sendResponseHeaders(304, -1);
      } else {
        ex.getResponseHeaders().add("Cache-Control", "max-age=3600");
        ex.getResponseHeaders().add("Date", dateHeader);
        ex.sendResponseHeaders(200, payload.length);
        ex.getResponseBody().write(payload);
      }
      ex.close();
    });
    server.start();

    final @NonNull URL targetUrl = url("/cached");
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(targetUrl, RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        IORoutines.load(response.getInputStream());
        consumer.accept(true);
      }
    });

    final AtomicReference<String> revalidatedBody = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(targetUrl, RequestType.ADDRESS_BAR, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        revalidatedBody.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(true);
      }
    });

    assertEquals("cached body", revalidatedBody.get());
    assertEquals(2, hits.get());
    assertNoLeakedConnections();
  }

  @Test
  void cacheableLoadExactResponsePreservesRecordedBytesAndClosesStream() throws Exception {
    final byte[] payload = "exact-length-cacheable-payload".getBytes(StandardCharsets.UTF_8);
    server.createContext("/fixed", ex -> {
      ex.getResponseHeaders().add("Cache-Control", "max-age=3600");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    server.start();

    final AtomicReference<RecordedInputStream> recordedRef = new AtomicReference<>();
    final AtomicReference<byte[]> readRef = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(url("/fixed"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        final InputStream in = response.getInputStream();
        if (in instanceof RecordedInputStream) {
          recordedRef.set((RecordedInputStream) in);
        }
        readRef.set(IORoutines.loadExact(in, response.getContentLength()));
        consumer.accept(true);
      }
    });

    assertArrayEquals(payload, readRef.get());
    final RecordedInputStream rin = recordedRef.get();
    assertNotNull(rin);
    assertTrue(rin.hasReachedEOF(), "Caching should drain RecordedInputStream to EOF before closing");
    assertArrayEquals(payload, rin.getBytesRead());
    assertNoLeakedConnections();
  }

  @Test
  void corruptGzipResponseClosesRawStreamWithoutLeakingConnection() throws Exception {
    server.createContext("/badgzip", ex -> {
      final byte[] bad = "not-gzip".getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Encoding", "gzip");
      ex.sendResponseHeaders(200, bad.length);
      ex.getResponseBody().write(bad);
      ex.close();
    });
    server.start();

    final AtomicReference<Throwable> caught = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(url("/badgzip"), RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType) {
        caught.set(exception);
        return true;
      }

      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        response.getInputStream();
        consumer.accept(false);
      }
    });

    assertNotNull(caught.get());
    assertNoLeakedConnections();
  }
}
