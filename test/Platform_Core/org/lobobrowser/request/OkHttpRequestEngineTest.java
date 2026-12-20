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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.lobobrowser.settings.BooleanSettings;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.Parameter;
import org.lobobrowser.ua.ParameterInfo;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.Urls;
import org.lobobrowser.util.io.IORoutines;

import com.sun.net.httpserver.HttpServer;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@Tag("isolated")
@Timeout(10)
class OkHttpRequestEngineTest {

  private HttpServer server;
  private ExecutorService serverExecutor;
  private int port;
  private boolean originalChunkedPost;

  @BeforeEach
  void setUp() throws IOException {
    originalChunkedPost = BooleanSettings.getInstance().isHttpUseChunkedEncodingPOST();
    serverExecutor = Executors.newCachedThreadPool();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(serverExecutor);
    port = server.getAddress().getPort();
  }

  @AfterEach
  void tearDown() {
    BooleanSettings.getInstance().setHttpUseChunkedEncodingPOST(originalChunkedPost);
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

  private static Parameter textParam(final String name, final String value) {
    return new Parameter() {
      @Override
      public String getName() {
        return name;
      }

      @Override
      public boolean isText() {
        return true;
      }

      @Override
      public String getTextValue() {
        return value;
      }

      @Override
      public boolean isFile() {
        return false;
      }

      @Override
      public File getFileValue() {
        return null;
      }
    };
  }

  private static ParameterInfo paramInfo(final String encoding, final Parameter... params) {
    return new ParameterInfo() {
      @Override
      public String getEncoding() {
        return encoding;
      }

      @Override
      public Parameter[] getParameters() {
        return params;
      }
    };
  }

  private static RequestHandler postHandler(final @NonNull URL targetUrl, final ParameterInfo pinfo,
      final AtomicReference<String> receivedBody) {
    final ClientletRequest req = new ClientletRequestImpl(false, targetUrl, "POST", pinfo, RequestType.FORM);
    final UserAgentContext uac = new FakeUserAgentContext();
    return new RequestHandler() {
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
        return "POST";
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
        receivedBody.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(false);
      }

      @Override
      public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType) {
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
    };
  }

  @Test
  void formPostWorksFixedLengthAndChunked() throws Exception {
    final AtomicReference<String> seenContentType = new AtomicReference<>();
    final AtomicReference<String> seenTransferEncoding = new AtomicReference<>();
    final AtomicReference<String> seenContentLength = new AtomicReference<>();
    final AtomicReference<String> seenServerBody = new AtomicReference<>();
    server.createContext("/form", ex -> {
      seenContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
      seenTransferEncoding.set(ex.getRequestHeaders().getFirst("Transfer-Encoding"));
      seenContentLength.set(ex.getRequestHeaders().getFirst("Content-Length"));
      seenServerBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      final byte[] resp = "ok".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, resp.length);
      ex.getResponseBody().write(resp);
      ex.close();
    });
    server.start();

    final ParameterInfo pinfo = paramInfo("application/x-www-form-urlencoded",
        textParam("a", "hello world"), textParam("b", "2"));

    // Fixed length
    BooleanSettings.getInstance().setHttpUseChunkedEncodingPOST(false);
    final AtomicReference<String> respBody1 = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(postHandler(url("/form"), pinfo, respBody1));
    assertEquals("ok", respBody1.get());
    assertTrue(seenContentType.get().startsWith("application/x-www-form-urlencoded"));
    assertNotNull(seenContentLength.get());
    assertNull(seenTransferEncoding.get());
    assertEquals("a=hello+world&b=2", seenServerBody.get());

    // Chunked
    BooleanSettings.getInstance().setHttpUseChunkedEncodingPOST(true);
    final AtomicReference<String> respBody2 = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(postHandler(url("/form"), pinfo, respBody2));
    assertEquals("ok", respBody2.get());
    assertTrue(seenContentType.get().startsWith("application/x-www-form-urlencoded"));
    assertEquals("chunked", seenTransferEncoding.get());
    assertEquals("a=hello+world&b=2", seenServerBody.get());
  }

  @Test
  void multipartPostSendsBoundaryHeaderBeforeBodyFixedAndChunked() throws Exception {
    final AtomicReference<String> seenContentType = new AtomicReference<>();
    final AtomicReference<String> seenTransferEncoding = new AtomicReference<>();
    final AtomicReference<String> seenServerBody = new AtomicReference<>();
    server.createContext("/upload", ex -> {
      seenContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
      seenTransferEncoding.set(ex.getRequestHeaders().getFirst("Transfer-Encoding"));
      seenServerBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      final byte[] resp = "uploaded".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, resp.length);
      ex.getResponseBody().write(resp);
      ex.close();
    });
    server.start();

    final ParameterInfo pinfo = paramInfo("multipart/form-data", textParam("field", "value123"));

    for (final boolean chunked : new boolean[] { false, true }) {
      BooleanSettings.getInstance().setHttpUseChunkedEncodingPOST(chunked);
      final AtomicReference<String> respBody = new AtomicReference<>();
      RequestEngine.getInstance().inlineRequest(postHandler(url("/upload"), pinfo, respBody));
      assertEquals("uploaded", respBody.get());
      assertNotNull(seenContentType.get());
      assertTrue(seenContentType.get().startsWith("multipart/form-data; boundary="),
          "Expected multipart boundary Content-Type, got: " + seenContentType.get());
      assertTrue(seenServerBody.get().contains("name=\"field\""));
      assertTrue(seenServerBody.get().contains("value123"));
      if (chunked) {
        assertEquals("chunked", seenTransferEncoding.get());
      } else {
        assertNull(seenTransferEncoding.get());
      }
    }
  }

  @Test
  void okHttpResponseConnectionExposesStatusLineHeadersAndErrorStream() throws Exception {
    server.createContext("/headers", ex -> {
      ex.getResponseHeaders().add("Set-Cookie", "a=1");
      ex.getResponseHeaders().add("Set-Cookie", "b=2");
      ex.getResponseHeaders().add("Content-Encoding", "identity");
      ex.getResponseHeaders().add("X-Multi", "first");
      ex.getResponseHeaders().add("x-multi", "second");
      ex.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
      final byte[] body = "hello".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.createContext("/fail", ex -> {
      final byte[] body = "boom".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(404, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.start();

    final OkHttpClient client = OkHttpClientManager.getClient();
    final Call okCall = client.newCall(new Request.Builder().url(url("/headers")).build());
    try (Response okResp = okCall.execute()) {
      final OkHttpResponseConnection conn = new OkHttpResponseConnection(url("/headers"), okCall, okResp);
      assertNull(conn.getHeaderFieldKey(0));
      assertTrue(conn.getHeaderField(0).startsWith("HTTP/1.1 200"));
      assertEquals(200, conn.getResponseCode());
      assertEquals(5, conn.getContentLength());
      assertEquals("text/plain; charset=UTF-8", conn.getContentType());

      final Map<String, List<String>> map = conn.getHeaderFields();
      assertEquals(List.of("a=1", "b=2"), map.get("set-cookie"));
      assertEquals(List.of("first", "second"), map.get("X-MULTI"));
      assertNull(conn.getErrorStream());
      assertEquals("hello", IORoutines.loadAsText(conn.getInputStream(), "UTF-8"));
    }

    final Call failCall = client.newCall(new Request.Builder().url(url("/fail")).build());
    try (Response failResp = failCall.execute()) {
      final OkHttpResponseConnection conn = new OkHttpResponseConnection(url("/fail"), failCall, failResp);
      assertEquals(404, conn.getResponseCode());
      assertThrows(IOException.class, conn::getInputStream);
      assertEquals("boom", IORoutines.loadAsText(conn.getErrorStream(), "UTF-8"));
    }
  }

  @Test
  void diskCacheRoundTripsOkHttpResponse() throws Exception {
    final byte[] payload = "cached-via-okhttp5".getBytes(StandardCharsets.UTF_8);
    final String dateHeader = Urls.PATTERN_RFC1123.format(new Date());
    final AtomicInteger serverHits = new AtomicInteger();
    server.createContext("/cacheable", ex -> {
      serverHits.incrementAndGet();
      ex.getResponseHeaders().add("Cache-Control", "max-age=3600");
      ex.getResponseHeaders().add("Date", dateHeader);
      ex.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
      ex.sendResponseHeaders(200, payload.length);
      ex.getResponseBody().write(payload);
      ex.close();
    });
    server.start();

    final @NonNull URL targetUrl = url("/cacheable");
    final AtomicReference<String> first = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(targetUrl, RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        first.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(true);
      }
    });
    assertEquals("cached-via-okhttp5", first.get());
    assertEquals(1, serverHits.get());

    final AtomicReference<String> second = new AtomicReference<>();
    RequestEngine.getInstance().inlineRequest(new SimpleRequestHandler(targetUrl, RequestType.HISTORY, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        assertTrue(response.isFromCache());
        second.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(false);
      }
    });
    assertEquals("cached-via-okhttp5", second.get());
    assertEquals(1, serverHits.get());
  }

  @Test
  void defaultHostnameVerifierIsProvidedByOkHttp() {
    final HostnameVerifier verifier = OkHttpClientManager.getDefaultHostnameVerifier();
    assertNotNull(verifier);
    assertTrue(verifier.getClass().getName().startsWith("okhttp3."),
        "Expected OkHttp's hardened HostnameVerifier, got: " + verifier.getClass().getName());
  }
}
