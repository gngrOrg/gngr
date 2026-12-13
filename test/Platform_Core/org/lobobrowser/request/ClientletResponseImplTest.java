package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.util.io.IORoutines;
import org.lobobrowser.util.io.RecordedInputStream;

class ClientletResponseImplTest {

  private static final class StubUrlConnection extends URLConnection {
    private final String contentType;

    StubUrlConnection(final URL url, final String contentType) {
      super(url);
      this.contentType = contentType;
    }

    @Override
    public void connect() throws IOException {
    }

    @Override
    public String getContentType() {
      return contentType;
    }
  }

  private static ClientletResponseImpl responseWithContentType(final @NonNull URL url, final String contentType) {
    return new ClientletResponseImpl(null, new StubUrlConnection(url, contentType), url,
        false, null, false, RequestType.ELEMENT);
  }

  @Test
  void remoteResponseDefaultsToUtf8WhenCharsetOmittedAndHonorsExplicitCharset() throws Exception {
    final @NonNull URL url = new URL("https://example.com/app.js");

    final ClientletResponseImpl noCharset = responseWithContentType(url, "application/javascript");
    assertEquals("UTF-8", noCharset.getCharset());
    assertFalse(noCharset.isCharsetProvided());

    final ClientletResponseImpl nullContentType = responseWithContentType(url, null);
    assertEquals("UTF-8", nullContentType.getCharset());
    assertFalse(nullContentType.isCharsetProvided());

    final ClientletResponseImpl explicitLatin1 = responseWithContentType(url, "application/javascript; charset=ISO-8859-1");
    assertEquals("ISO-8859-1", explicitLatin1.getCharset());
    assertTrue(explicitLatin1.isCharsetProvided());

    final ClientletResponseImpl quotedUtf8 = responseWithContentType(url, "text/plain; charset=\"utf-8\"");
    assertEquals("utf-8", quotedUtf8.getCharset());
    assertTrue(quotedUtf8.isCharsetProvided());
  }

  private static final class TrackingStream extends InputStream {
    private final ByteArrayInputStream delegate;
    final AtomicInteger closeCount = new AtomicInteger();

    TrackingStream(final byte[] bytes) {
      this.delegate = new ByteArrayInputStream(bytes);
    }

    @Override
    public int read() {
      return delegate.read();
    }

    @Override
    public int read(final byte[] b, final int off, final int len) {
      return delegate.read(b, off, len);
    }

    @Override
    public void close() throws IOException {
      closeCount.incrementAndGet();
      delegate.close();
    }
  }

  private static final class StubHttpUrlConnection extends HttpURLConnection {
    private final InputStream stream;
    private final String contentEncoding;

    StubHttpUrlConnection(final URL url, final InputStream stream, final String contentEncoding) {
      super(url);
      this.stream = stream;
      this.contentEncoding = contentEncoding;
    }

    @Override
    public void connect() {
    }

    @Override
    public void disconnect() {
    }

    @Override
    public boolean usingProxy() {
      return false;
    }

    @Override
    public InputStream getInputStream() {
      return stream;
    }

    @Override
    public String getContentEncoding() {
      return contentEncoding;
    }
  }

  @Test
  void closeClosesStreamIdempotentlyAndPreservesRecordedBytes() throws Exception {
    final @NonNull URL url = new URL("https://example.com/page.html");

    final ClientletResponseImpl unopened = responseWithContentType(url, "text/html");
    assertFalse(unopened.close());

    final byte[] payload = "<html><body>hello</body></html>".getBytes(StandardCharsets.UTF_8);
    final TrackingStream raw = new TrackingStream(payload);
    final StubHttpUrlConnection conn = new StubHttpUrlConnection(url, raw, null);
    final ClientletResponseImpl cacheable = new ClientletResponseImpl(
        null, conn, url, false, null, true, RequestType.ELEMENT);

    final InputStream in = cacheable.getInputStream();
    assertTrue(in instanceof RecordedInputStream);
    assertArrayEquals(payload, IORoutines.load(in));

    assertTrue(cacheable.close());
    assertTrue(cacheable.close());
    assertEquals(1, raw.closeCount.get());
    assertArrayEquals(payload, ((RecordedInputStream) in).getBytesRead());
  }

  @Test
  void getInputStreamClosesRawStreamWhenGzipHeaderFails() throws Exception {
    final @NonNull URL url = new URL("https://example.com/bad.gz");
    final TrackingStream raw = new TrackingStream("not-gzip".getBytes(StandardCharsets.UTF_8));
    final StubHttpUrlConnection conn = new StubHttpUrlConnection(url, raw, "gzip");
    final ClientletResponseImpl response = new ClientletResponseImpl(
        null, conn, url, false, null, false, RequestType.ELEMENT);

    assertThrows(IOException.class, response::getInputStream);
    assertEquals(1, raw.closeCount.get());
    assertFalse(response.close());
  }
}
