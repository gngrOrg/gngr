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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.lobobrowser.util.io.IORoutines;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

@Tag("isolated")
@Timeout(10)
class RequestEngineRedirectTest {

  private HttpServer server;
  private HttpServer otherServer;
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
    if (otherServer != null) {
      otherServer.stop(0);
    }
    if (serverExecutor != null) {
      serverExecutor.shutdownNow();
    }
  }

  private @NonNull URL url(final String path) throws IOException {
    return new URL("http://127.0.0.1:" + port + path);
  }

  private static String readBody(final HttpExchange ex) throws IOException {
    return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
  }

  private static void sendText(final HttpExchange ex, final int status, final String text) throws IOException {
    final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    ex.sendResponseHeaders(status, bytes.length);
    ex.getResponseBody().write(bytes);
    ex.close();
  }

  private static void sendRedirect(final HttpExchange ex, final int status, final String location) throws IOException {
    ex.getResponseHeaders().add("Location", location);
    sendText(ex, status, "redirect");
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

  private static RequestHandler handlerFor(final ClientletRequest req, final Map<String, String> requestedHeaders,
      final AtomicReference<String> lastMethod, final AtomicReference<String> respBody, final AtomicInteger statusOut) {
    final UserAgentContext uac = new FakeUserAgentContext();
    return new RequestHandler() {
      private volatile boolean cancelled;

      @Override
      public ClientletRequest getRequest() {
        return req;
      }

      @Override
      public @NonNull URL getLatestRequestURL() {
        return req.getRequestURL();
      }

      @Override
      public String getLatestRequestMethod() {
        return req.getMethod();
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
      public Optional<Map<String, String>> getRequestedHeaders() {
        return requestedHeaders == null ? Optional.empty() : Optional.of(requestedHeaders);
      }

      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        if (lastMethod != null) {
          lastMethod.set(response.getLastRequestMethod());
        }
        if (statusOut != null) {
          statusOut.set(response.getResponseCode());
        }
        if (respBody != null) {
          respBody.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        }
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

  @ParameterizedTest
  @ValueSource(ints = { 307, 308 })
  void postFormUrlEncodedPreservesMethodBodyAndContentTypeFixedAndChunked(final int code) throws Exception {
    final AtomicReference<String> seenMethod = new AtomicReference<>();
    final AtomicReference<String> seenBody = new AtomicReference<>();
    final AtomicReference<String> seenContentType = new AtomicReference<>();

    server.createContext("/start", ex -> {
      readBody(ex);
      sendRedirect(ex, code, "/target");
    });
    server.createContext("/target", ex -> {
      seenMethod.set(ex.getRequestMethod());
      seenContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
      seenBody.set(readBody(ex));
      sendText(ex, 200, "done");
    });
    server.start();

    final ParameterInfo pinfo = paramInfo("application/x-www-form-urlencoded",
        textParam("a", "hello world"), textParam("b", "2"));

    for (final boolean chunked : new boolean[] { false, true }) {
      BooleanSettings.getInstance().setHttpUseChunkedEncodingPOST(chunked);
      final AtomicReference<String> lastMethod = new AtomicReference<>();
      final AtomicReference<String> respBody = new AtomicReference<>();
      final ClientletRequest req = new ClientletRequestImpl(false, url("/start"), "POST", pinfo, RequestType.FORM);
      RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

      assertEquals("done", respBody.get());
      assertEquals("POST", seenMethod.get());
      assertEquals("POST", lastMethod.get());
      assertEquals("a=hello+world&b=2", seenBody.get());
      assertNotNull(seenContentType.get());
      assertTrue(seenContentType.get().startsWith("application/x-www-form-urlencoded"));
    }
  }

  @ParameterizedTest
  @ValueSource(ints = { 307, 308 })
  void postMultipartPreservesMethodBodyAndBoundaryHeader(final int code) throws Exception {
    final AtomicReference<String> seenMethod = new AtomicReference<>();
    final AtomicReference<String> seenBody = new AtomicReference<>();
    final AtomicReference<String> seenContentType = new AtomicReference<>();

    server.createContext("/start", ex -> {
      readBody(ex);
      sendRedirect(ex, code, "/target");
    });
    server.createContext("/target", ex -> {
      seenMethod.set(ex.getRequestMethod());
      seenContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
      seenBody.set(readBody(ex));
      sendText(ex, 200, "uploaded");
    });
    server.start();

    final ParameterInfo pinfo = paramInfo("multipart/form-data", textParam("field", "value123"));
    final AtomicReference<String> lastMethod = new AtomicReference<>();
    final AtomicReference<String> respBody = new AtomicReference<>();
    final ClientletRequest req = new ClientletRequestImpl(false, url("/start"), "POST", pinfo, RequestType.FORM);
    RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

    assertEquals("uploaded", respBody.get());
    assertEquals("POST", seenMethod.get());
    assertEquals("POST", lastMethod.get());
    assertNotNull(seenContentType.get());
    assertTrue(seenContentType.get().startsWith("multipart/form-data; boundary="));
    assertTrue(seenBody.get().contains("name=\"field\""));
    assertTrue(seenBody.get().contains("value123"));
  }

  @ParameterizedTest
  @ValueSource(ints = { 307, 308 })
  void postAltPostDataPreservesMethodAndRawBody(final int code) throws Exception {
    final AtomicReference<String> seenMethod = new AtomicReference<>();
    final AtomicReference<String> seenBody = new AtomicReference<>();

    server.createContext("/start", ex -> {
      readBody(ex);
      sendRedirect(ex, code, "/target");
    });
    server.createContext("/target", ex -> {
      seenMethod.set(ex.getRequestMethod());
      seenBody.set(readBody(ex));
      sendText(ex, 200, "ok");
    });
    server.start();

    final AtomicReference<String> lastMethod = new AtomicReference<>();
    final AtomicReference<String> respBody = new AtomicReference<>();
    final SimpleRequestHandler handler = new SimpleRequestHandler(
        url("/start"), "POST", "raw=body&x=1", RequestType.ELEMENT, new FakeUserAgentContext()) {
      @Override
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
          throws ClientletException, IOException {
        lastMethod.set(response.getLastRequestMethod());
        respBody.set(IORoutines.loadAsText(response.getInputStream(), "UTF-8"));
        consumer.accept(false);
      }
    };
    RequestEngine.getInstance().inlineRequest(handler);

    assertEquals("ok", respBody.get());
    assertEquals("POST", seenMethod.get());
    assertEquals("POST", lastMethod.get());
    assertEquals("raw=body&x=1", seenBody.get());
  }

  @ParameterizedTest
  @ValueSource(ints = { 307, 308 })
  void nonPostMethodsPreserveMethodAndBodyWithoutDuplicatingGetQuery(final int code) throws Exception {
    final AtomicReference<String> seenMethod = new AtomicReference<>();
    final AtomicReference<String> seenBody = new AtomicReference<>();
    final AtomicReference<String> seenQuery = new AtomicReference<>();

    server.createContext("/start", ex -> {
      readBody(ex);
      sendRedirect(ex, code, "/target?dest=1");
    });
    server.createContext("/target", ex -> {
      seenMethod.set(ex.getRequestMethod());
      seenQuery.set(ex.getRequestURI().getRawQuery());
      seenBody.set(readBody(ex));
      if ("HEAD".equals(ex.getRequestMethod())) {
        ex.sendResponseHeaders(200, -1);
        ex.close();
      } else {
        sendText(ex, 200, "ok");
      }
    });
    server.start();

    for (final String method : new String[] { "PUT", "PATCH", "DELETE" }) {
      final AtomicReference<String> lastMethod = new AtomicReference<>();
      final AtomicReference<String> respBody = new AtomicReference<>();
      final ClientletRequest req = new ClientletRequestImpl(url("/start"), method, "k=v", RequestType.ELEMENT);
      RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

      assertEquals("ok", respBody.get());
      assertEquals(method, seenMethod.get());
      assertEquals(method, lastMethod.get());
      assertEquals("k=v", seenBody.get());
    }

    // HEAD
    final AtomicReference<String> headMethod = new AtomicReference<>();
    final AtomicInteger headStatus = new AtomicInteger();
    final ClientletRequest headReq = new ClientletRequestImpl(url("/start"), "HEAD", null, RequestType.ELEMENT);
    RequestEngine.getInstance().inlineRequest(handlerFor(headReq, null, headMethod, null, headStatus));
    assertEquals(200, headStatus.get());
    assertEquals("HEAD", seenMethod.get());
    assertEquals("HEAD", headMethod.get());

    // GET with ParameterInfo must not re-append form params to the Location target
    final AtomicReference<String> getMethod = new AtomicReference<>();
    final AtomicReference<String> getBody = new AtomicReference<>();
    final ParameterInfo getParams = paramInfo("application/x-www-form-urlencoded", textParam("orig", "yes"));
    final ClientletRequest getReq = new ClientletRequestImpl(false, url("/start"), "GET", getParams, RequestType.FORM);
    RequestEngine.getInstance().inlineRequest(handlerFor(getReq, null, getMethod, getBody, null));
    assertEquals("ok", getBody.get());
    assertEquals("GET", seenMethod.get());
    assertEquals("GET", getMethod.get());
    assertEquals("dest=1", seenQuery.get());
  }

  @ParameterizedTest
  @ValueSource(ints = { 301, 302, 303 })
  void legacyRedirectsConvertPostToGetAndDropBody(final int code) throws Exception {
    final AtomicReference<String> seenMethod = new AtomicReference<>();
    final AtomicReference<String> seenBody = new AtomicReference<>();

    server.createContext("/start", ex -> {
      readBody(ex);
      sendRedirect(ex, code, "/target");
    });
    server.createContext("/target", ex -> {
      seenMethod.set(ex.getRequestMethod());
      seenBody.set(readBody(ex));
      sendText(ex, 200, "ok");
    });
    server.start();

    final AtomicReference<String> lastMethod = new AtomicReference<>();
    final AtomicReference<String> respBody = new AtomicReference<>();
    final ParameterInfo pinfo = paramInfo("application/x-www-form-urlencoded", textParam("secret", "123"));
    final ClientletRequest req = new ClientletRequestImpl(false, url("/start"), "POST", pinfo, RequestType.FORM);
    RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

    assertEquals("ok", respBody.get());
    assertEquals("GET", seenMethod.get());
    assertEquals("GET", lastMethod.get());
    assertEquals("", seenBody.get());
  }

  @Test
  void multiHopPost307Then308PreservesMethodAndBody() throws Exception {
    final AtomicReference<String> hop2Method = new AtomicReference<>();
    final AtomicReference<String> hop2Body = new AtomicReference<>();
    final AtomicReference<String> finalMethod = new AtomicReference<>();
    final AtomicReference<String> finalBody = new AtomicReference<>();

    server.createContext("/hop1", ex -> {
      readBody(ex);
      sendRedirect(ex, 307, "/hop2");
    });
    server.createContext("/hop2", ex -> {
      hop2Method.set(ex.getRequestMethod());
      hop2Body.set(readBody(ex));
      sendRedirect(ex, 308, "/final");
    });
    server.createContext("/final", ex -> {
      finalMethod.set(ex.getRequestMethod());
      finalBody.set(readBody(ex));
      sendText(ex, 200, "chain-ok");
    });
    server.start();

    final AtomicReference<String> lastMethod = new AtomicReference<>();
    final AtomicReference<String> respBody = new AtomicReference<>();
    final ClientletRequest req = new ClientletRequestImpl(url("/hop1"), "POST", "step=chain", RequestType.ELEMENT);
    RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

    assertEquals("chain-ok", respBody.get());
    assertEquals("POST", hop2Method.get());
    assertEquals("step=chain", hop2Body.get());
    assertEquals("POST", finalMethod.get());
    assertEquals("step=chain", finalBody.get());
    assertEquals("POST", lastMethod.get());
  }

  @Test
  void multiHopPost302Then307DoesNotResurrectDroppedBody() throws Exception {
    final AtomicReference<String> hop2Method = new AtomicReference<>();
    final AtomicReference<String> hop2Body = new AtomicReference<>();
    final AtomicReference<String> finalMethod = new AtomicReference<>();
    final AtomicReference<String> finalBody = new AtomicReference<>();

    server.createContext("/hop1", ex -> {
      readBody(ex);
      sendRedirect(ex, 302, "/hop2");
    });
    server.createContext("/hop2", ex -> {
      hop2Method.set(ex.getRequestMethod());
      hop2Body.set(readBody(ex));
      sendRedirect(ex, 307, "/final");
    });
    server.createContext("/final", ex -> {
      finalMethod.set(ex.getRequestMethod());
      finalBody.set(readBody(ex));
      sendText(ex, 200, "ok");
    });
    server.start();

    final AtomicReference<String> lastMethod = new AtomicReference<>();
    final AtomicReference<String> respBody = new AtomicReference<>();
    final ClientletRequest req = new ClientletRequestImpl(url("/hop1"), "POST", "secret=dropme", RequestType.ELEMENT);
    RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

    assertEquals("ok", respBody.get());
    assertEquals("GET", hop2Method.get());
    assertEquals("", hop2Body.get());
    assertEquals("GET", finalMethod.get());
    assertEquals("", finalBody.get());
    assertEquals("GET", lastMethod.get());
  }

  @Test
  void multiHopPost307Then303ConvertsToGetOn303() throws Exception {
    final AtomicReference<String> hop2Method = new AtomicReference<>();
    final AtomicReference<String> hop2Body = new AtomicReference<>();
    final AtomicReference<String> finalMethod = new AtomicReference<>();
    final AtomicReference<String> finalBody = new AtomicReference<>();

    server.createContext("/hop1", ex -> {
      readBody(ex);
      sendRedirect(ex, 307, "/hop2");
    });
    server.createContext("/hop2", ex -> {
      hop2Method.set(ex.getRequestMethod());
      hop2Body.set(readBody(ex));
      sendRedirect(ex, 303, "/final");
    });
    server.createContext("/final", ex -> {
      finalMethod.set(ex.getRequestMethod());
      finalBody.set(readBody(ex));
      sendText(ex, 200, "see-other-ok");
    });
    server.start();

    final AtomicReference<String> lastMethod = new AtomicReference<>();
    final AtomicReference<String> respBody = new AtomicReference<>();
    final ClientletRequest req = new ClientletRequestImpl(url("/hop1"), "POST", "data=123", RequestType.ELEMENT);
    RequestEngine.getInstance().inlineRequest(handlerFor(req, null, lastMethod, respBody, null));

    assertEquals("see-other-ok", respBody.get());
    assertEquals("POST", hop2Method.get());
    assertEquals("data=123", hop2Body.get());
    assertEquals("GET", finalMethod.get());
    assertEquals("", finalBody.get());
    assertEquals("GET", lastMethod.get());
  }

  @ParameterizedTest
  @ValueSource(ints = { 307, 308 })
  void redirectWithoutLocationDeliversOriginalResponse(final int code) throws Exception {
    server.createContext("/no-loc", ex -> {
      readBody(ex);
      sendText(ex, code, "no location here");
    });
    server.start();

    final AtomicInteger status = new AtomicInteger();
    final AtomicReference<String> body = new AtomicReference<>();
    final ClientletRequest req = new ClientletRequestImpl(url("/no-loc"), "POST", "a=1", RequestType.ELEMENT);
    RequestEngine.getInstance().inlineRequest(handlerFor(req, null, null, body, status));

    assertEquals(code, status.get());
    assertEquals("no location here", body.get());
  }

  @Test
  void requestedHeadersFilteredByOriginAndBodyPreservation() throws Exception {
    otherServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    otherServer.setExecutor(serverExecutor);
    final int otherPort = otherServer.getAddress().getPort();

    final AtomicReference<String> sameOriginCustom = new AtomicReference<>();
    final AtomicReference<String> sameOriginAuth = new AtomicReference<>();
    final AtomicReference<String> sameOriginContentType = new AtomicReference<>();
    final AtomicReference<String> dropBodyContentType = new AtomicReference<>();
    final AtomicReference<String> crossOriginCustom = new AtomicReference<>();
    final AtomicReference<String> crossOriginAuth = new AtomicReference<>();

    server.createContext("/same-307", ex -> {
      readBody(ex);
      sendRedirect(ex, 307, "/same-target");
    });
    server.createContext("/same-target", ex -> {
      sameOriginCustom.set(ex.getRequestHeaders().getFirst("X-Custom"));
      sameOriginAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
      sameOriginContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
      readBody(ex);
      sendText(ex, 200, "same");
    });
    server.createContext("/drop-302", ex -> {
      readBody(ex);
      sendRedirect(ex, 302, "/drop-target");
    });
    server.createContext("/drop-target", ex -> {
      dropBodyContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
      sendText(ex, 200, "dropped");
    });
    server.createContext("/cross-307", ex -> {
      readBody(ex);
      sendRedirect(ex, 307, "http://127.0.0.1:" + otherPort + "/cross-target");
    });
    otherServer.createContext("/cross-target", ex -> {
      crossOriginCustom.set(ex.getRequestHeaders().getFirst("X-Custom"));
      crossOriginAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
      readBody(ex);
      sendText(ex, 200, "cross");
    });
    server.start();
    otherServer.start();

    final Map<String, String> headers = Map.of(
        "X-Custom", "keep-me",
        "Authorization", "Bearer secret-token",
        "Content-Type", "application/x-www-form-urlencoded");

    RequestEngine.getInstance().inlineRequest(
        handlerFor(new ClientletRequestImpl(url("/same-307"), "POST", "x=1", RequestType.ELEMENT), headers, null, null, null));
    assertEquals("keep-me", sameOriginCustom.get());
    assertEquals("Bearer secret-token", sameOriginAuth.get());
    assertNotNull(sameOriginContentType.get());

    RequestEngine.getInstance().inlineRequest(
        handlerFor(new ClientletRequestImpl(url("/drop-302"), "POST", "x=1", RequestType.ELEMENT), headers, null, null, null));
    assertNull(dropBodyContentType.get());

    RequestEngine.getInstance().inlineRequest(
        handlerFor(new ClientletRequestImpl(url("/cross-307"), "POST", "x=1", RequestType.ELEMENT), headers, null, null, null));
    assertEquals("keep-me", crossOriginCustom.get());
    assertNull(crossOriginAuth.get());
  }
}
