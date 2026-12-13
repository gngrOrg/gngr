package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.HostnameVerifier;

import org.junit.jupiter.api.Test;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;

import com.sun.net.httpserver.HttpServer;

class ClientletResponseImplBrotliTest {

  // Brotli (quality 11) encoding of the dictionary text below.
  private static final String BR_DICT_TEXT =
      "1b8303888c946ee622d083a5ba905e13148d807c430b830d387048206f24be41a715ce66c7e34485a560239c88d51f260506";

  private static byte[] hexToBytes(final String hex) {
    final byte[] bytes = new byte[hex.length() / 2];
    for (int i = 0; i < bytes.length; i++) {
      bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
    }
    return bytes;
  }

  private static final class FakeRequestHandler implements RequestHandler {
    private final URL url;

    FakeRequestHandler(final URL url) {
      this.url = url;
    }

    @Override
    public ClientletRequest getRequest() {
      return null;
    }

    @Override
    public URL getLatestRequestURL() {
      return this.url;
    }

    @Override
    public String getLatestRequestMethod() {
      return "GET";
    }

    @Override
    public UserAgentContext getContext() {
      return null;
    }

    @Override
    public HostnameVerifier getHostnameVerifier() {
      return null;
    }

    @Override
    public void processResponse(final ClientletResponse response, final java.util.function.Consumer<Boolean> consumer)
        throws ClientletException, IOException {
    }

    @Override
    public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType)
        throws ClientletException {
      return false;
    }

    @Override
    public void handleProgress(final ProgressType progressType, final URL url, final String method, final int value, final int max) {
    }

    @Override
    public void cancel() {
    }

    @Override
    public boolean isCancelled() {
      return false;
    }
  }

  @Test
  void brotliEncodedHttpResponseIsDecoded() throws Exception {
    final byte[] compressed = hexToBytes(BR_DICT_TEXT);
    final byte[] expected = "the quick brown fox jumps over the lazy dog. ".repeat(20).getBytes(StandardCharsets.UTF_8);
    final AtomicReference<String> seenAcceptEncoding = new AtomicReference<>();
    final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      seenAcceptEncoding.set(exchange.getRequestHeaders().getFirst("Accept-Encoding"));
      exchange.getResponseHeaders().set("Content-Encoding", "br");
      exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
      exchange.sendResponseHeaders(200, compressed.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(compressed);
      }
    });
    server.start();
    URLConnection connection = null;
    try {
      final URL url = new URL("http://127.0.0.1:" + server.getAddress().getPort() + "/page.html");
      connection = url.openConnection();
      connection.addRequestProperty("Accept-Encoding", RequestEngine.getAcceptEncoding(url));
      assertEquals(200, ((HttpURLConnection) connection).getResponseCode());

      final ClientletResponseImpl response = new ClientletResponseImpl(new FakeRequestHandler(url), connection, url, false, null, false,
          RequestType.ELEMENT);

      // The decoded length differs from the compressed Content-Length.
      assertEquals(-1, response.getContentLength());
      try (InputStream in = response.getInputStream()) {
        assertArrayEquals(expected, in.readAllBytes());
      }
      assertEquals("gzip, deflate", seenAcceptEncoding.get());
    } finally {
      if (connection instanceof HttpURLConnection) {
        ((HttpURLConnection) connection).disconnect();
      }
      server.stop(0);
    }
  }
}
