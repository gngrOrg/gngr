package org.lobobrowser.context;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.RequestType;

class NetworkRequestImplTest {

  private static final String EMPTY_SHA256 = "sha256-47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU=";
  private static final String HELLO_SHA256 = "sha256-LPJNul+wow4m6DsqxbninhsWHlwfp0JecwQzYpOLmCQ=";
  private static final String WRONG_SHA256 = "sha256-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

  @Test
  void emptyResponseWithZeroContentLengthCompletesWithoutNpeAndReachesEof() throws Exception {
    final NetworkRequestImpl request = new NetworkRequestImpl(new FakeUserAgentContext());
    final EofTrackingInputStream stream = new EofTrackingInputStream(new byte[0]);
    final FakeClientletResponse response = new FakeClientletResponse(
        new URL("https://example.test/empty.jpeg"),
        0,
        null,
        200,
        stream);
    final AtomicReference<Boolean> validRef = new AtomicReference<>();

    request.setResponse(response, validRef::set);

    assertEquals(NetworkRequest.STATE_COMPLETE, request.getReadyState());
    assertEquals(Boolean.TRUE, validRef.get());
    final byte[] responseBytes = request.getResponseBytes();
    assertNotNull(responseBytes);
    assertEquals(0, responseBytes.length);
    assertEquals("", request.getResponseText());
    assertEquals(ImageResponse.State.error, request.getResponseImage().state);
    assertTrue(stream.reachedEof.get(), "Input stream should be drained until EOF (-1)");
  }

  @Test
  void emptyResponseWithUnknownContentLengthCompletesWithoutNpe() throws Exception {
    final NetworkRequestImpl request = new NetworkRequestImpl(new FakeUserAgentContext());
    final EofTrackingInputStream stream = new EofTrackingInputStream(new byte[0]);
    final FakeClientletResponse response = new FakeClientletResponse(
        new URL("https://example.test/empty"),
        -1,
        null,
        200,
        stream);
    final AtomicReference<Boolean> validRef = new AtomicReference<>();

    request.setResponse(response, validRef::set);

    assertEquals(NetworkRequest.STATE_COMPLETE, request.getReadyState());
    assertEquals(Boolean.TRUE, validRef.get());
    final byte[] responseBytes = request.getResponseBytes();
    assertNotNull(responseBytes);
    assertEquals(0, responseBytes.length);
    assertEquals("", request.getResponseText());
    assertTrue(stream.reachedEof.get(), "Input stream should be drained until EOF (-1)");
  }

  @Test
  void emptyResponseWithMatchingSriIntegritySucceeds() throws Exception {
    final NetworkRequestImpl request = new NetworkRequestImpl(new FakeUserAgentContext());
    request.open("GET", "https://example.test/empty.js", false, EMPTY_SHA256);
    final FakeClientletResponse response = new FakeClientletResponse(
        new URL("https://example.test/empty.js"),
        0,
        "application/javascript",
        200,
        new EofTrackingInputStream(new byte[0]));
    final AtomicReference<Boolean> validRef = new AtomicReference<>();

    request.setResponse(response, validRef::set);

    assertEquals(NetworkRequest.STATE_COMPLETE, request.getReadyState());
    assertEquals(Boolean.TRUE, validRef.get());
    final byte[] responseBytes = request.getResponseBytes();
    assertNotNull(responseBytes);
    assertEquals(0, responseBytes.length);
  }

  @Test
  void emptyResponseWithMismatchingSriIntegrityIsRejected() throws Exception {
    final NetworkRequestImpl request = new NetworkRequestImpl(new FakeUserAgentContext());
    request.open("GET", "https://example.test/empty.js", false, WRONG_SHA256);
    final FakeClientletResponse response = new FakeClientletResponse(
        new URL("https://example.test/empty.js"),
        0,
        "application/javascript",
        200,
        new EofTrackingInputStream(new byte[0]));
    final AtomicReference<Boolean> validRef = new AtomicReference<>();

    request.setResponse(response, validRef::set);

    assertEquals(NetworkRequest.STATE_COMPLETE, request.getReadyState());
    assertEquals(Boolean.FALSE, validRef.get());
    assertNull(request.getResponseBytes());
    assertNull(request.getResponseText());
  }

  @Test
  void cachedEmptyResponseHandlesSriWithoutNpe() throws Exception {
    final URL url = new URL("https://example.test/cached-empty.js");
    final NetworkRequestImpl uncachedRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    final FakeClientletResponse uncachedResponse = new FakeClientletResponse(
        url,
        0,
        "application/javascript",
        200,
        new EofTrackingInputStream(new byte[0]));
    final AtomicReference<Boolean> uncachedValid = new AtomicReference<>();

    uncachedRequest.setResponse(uncachedResponse, uncachedValid::set);
    assertEquals(Boolean.TRUE, uncachedValid.get());
    final Object cachedObject = uncachedResponse.newTransientCachedObject;
    assertNotNull(cachedObject);

    final NetworkRequestImpl validCachedRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    validCachedRequest.open("GET", url.toExternalForm(), false, EMPTY_SHA256);
    final FakeClientletResponse cachedResponseValid = new FakeClientletResponse(url, 0, "application/javascript", 200, null);
    cachedResponseValid.fromCache = true;
    cachedResponseValid.transientCachedObject = cachedObject;
    final AtomicReference<Boolean> cachedValidRef = new AtomicReference<>();

    validCachedRequest.setResponse(cachedResponseValid, cachedValidRef::set);
    assertEquals(NetworkRequest.STATE_COMPLETE, validCachedRequest.getReadyState());
    assertEquals(Boolean.TRUE, cachedValidRef.get());
    final byte[] cachedBytes = validCachedRequest.getResponseBytes();
    assertNotNull(cachedBytes);
    assertEquals(0, cachedBytes.length);

    final NetworkRequestImpl invalidCachedRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    invalidCachedRequest.open("GET", url.toExternalForm(), false, WRONG_SHA256);
    final FakeClientletResponse cachedResponseInvalid = new FakeClientletResponse(url, 0, "application/javascript", 200, null);
    cachedResponseInvalid.fromCache = true;
    cachedResponseInvalid.transientCachedObject = cachedObject;
    final AtomicReference<Boolean> cachedInvalidRef = new AtomicReference<>();

    invalidCachedRequest.setResponse(cachedResponseInvalid, cachedInvalidRef::set);
    assertEquals(NetworkRequest.STATE_COMPLETE, invalidCachedRequest.getReadyState());
    assertEquals(Boolean.FALSE, cachedInvalidRef.get());
    assertNull(invalidCachedRequest.getResponseBytes());
  }

  @Test
  void nonEmptyResponseValidatesSriCorrectly() throws Exception {
    final byte[] payload = "hello".getBytes(StandardCharsets.UTF_8);
    final URL url = new URL("https://example.test/hello.js");

    final NetworkRequestImpl validRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    validRequest.open("GET", url.toExternalForm(), false, HELLO_SHA256);
    final FakeClientletResponse validResponse = new FakeClientletResponse(
        url,
        payload.length,
        "application/javascript",
        200,
        new EofTrackingInputStream(payload));
    final AtomicReference<Boolean> validRef = new AtomicReference<>();

    validRequest.setResponse(validResponse, validRef::set);
    assertEquals(NetworkRequest.STATE_COMPLETE, validRequest.getReadyState());
    assertEquals(Boolean.TRUE, validRef.get());
    assertArrayEquals(payload, validRequest.getResponseBytes());
    assertEquals("hello", validRequest.getResponseText());

    final NetworkRequestImpl invalidRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    invalidRequest.open("GET", url.toExternalForm(), false, WRONG_SHA256);
    final FakeClientletResponse invalidResponse = new FakeClientletResponse(
        url,
        payload.length,
        "application/javascript",
        200,
        new EofTrackingInputStream(payload));
    final AtomicReference<Boolean> invalidRef = new AtomicReference<>();

    invalidRequest.setResponse(invalidResponse, invalidRef::set);
    assertEquals(NetworkRequest.STATE_COMPLETE, invalidRequest.getReadyState());
    assertEquals(Boolean.FALSE, invalidRef.get());
    assertNull(invalidRequest.getResponseBytes());
  }

  @Test
  void algorithmDigestValidateHandlesNullInputSafely() {
    assertFalse(AlgorithmDigest.validate(null, EMPTY_SHA256));
    assertTrue(AlgorithmDigest.validate(null, null));
  }

  @Test
  void getResponseTextDefaultsToUtf8AndStripsUtf8Bom() throws Exception {
    final byte[] utf8Payload = "— £ €".getBytes(StandardCharsets.UTF_8);
    final byte[] bomPayload = new byte[3 + utf8Payload.length];
    bomPayload[0] = (byte) 0xEF;
    bomPayload[1] = (byte) 0xBB;
    bomPayload[2] = (byte) 0xBF;
    System.arraycopy(utf8Payload, 0, bomPayload, 3, utf8Payload.length);

    final NetworkRequestImpl nullCharsetRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    final FakeClientletResponse nullCharsetResponse = new FakeClientletResponse(
        new URL("https://example.test/null-charset.js"),
        utf8Payload.length,
        "application/javascript",
        200,
        new EofTrackingInputStream(utf8Payload));
    nullCharsetResponse.charset = null;
    nullCharsetRequest.setResponse(nullCharsetResponse, valid -> assertTrue(valid));
    assertEquals("— £ €", nullCharsetRequest.getResponseText());

    final NetworkRequestImpl invalidCharsetRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    final FakeClientletResponse invalidCharsetResponse = new FakeClientletResponse(
        new URL("https://example.test/bom-invalid-charset.js"),
        bomPayload.length,
        "application/javascript",
        200,
        new EofTrackingInputStream(bomPayload));
    invalidCharsetResponse.charset = "NO_SUCH_CHARSET";
    invalidCharsetRequest.setResponse(invalidCharsetResponse, valid -> assertTrue(valid));
    assertEquals("— £ €", invalidCharsetRequest.getResponseText());

    final NetworkRequestImpl bomUtf8Request = new NetworkRequestImpl(new FakeUserAgentContext());
    final FakeClientletResponse bomUtf8Response = new FakeClientletResponse(
        new URL("https://example.test/bom-utf8.js"),
        bomPayload.length,
        "application/javascript",
        200,
        new EofTrackingInputStream(bomPayload));
    bomUtf8Request.setResponse(bomUtf8Response, valid -> assertTrue(valid));
    assertEquals("— £ €", bomUtf8Request.getResponseText());
  }

  @Test
  void setResponseClosesInputStreamOnSuccessAndReadFailure() throws Exception {
    final byte[] payload = "ok".getBytes(StandardCharsets.UTF_8);
    final EofTrackingInputStream okStream = new EofTrackingInputStream(payload);
    final NetworkRequestImpl okRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    final FakeClientletResponse okResponse = new FakeClientletResponse(
        new URL("https://example.test/ok.txt"),
        payload.length,
        "text/plain",
        200,
        okStream);

    okRequest.setResponse(okResponse, valid -> assertTrue(valid));
    assertTrue(okStream.closed.get(), "Input stream should be closed after setResponse completes");

    final AtomicBoolean failingClosed = new AtomicBoolean(false);
    final InputStream failingStream = new InputStream() {
      @Override
      public int read() throws IOException {
        throw new IOException("boom");
      }

      @Override
      public int read(final byte[] b, final int off, final int len) throws IOException {
        throw new IOException("boom");
      }

      @Override
      public void close() {
        failingClosed.set(true);
      }
    };
    final NetworkRequestImpl failingRequest = new NetworkRequestImpl(new FakeUserAgentContext());
    final FakeClientletResponse failingResponse = new FakeClientletResponse(
        new URL("https://example.test/fail.txt"),
        -1,
        "text/plain",
        200,
        failingStream);

    failingRequest.setResponse(failingResponse, valid -> {
    });
    assertEquals(NetworkRequest.STATE_COMPLETE, failingRequest.getReadyState());
    assertTrue(failingClosed.get(), "Input stream should be closed when reading fails");
  }

  private static final class EofTrackingInputStream extends InputStream {
    private final ByteArrayInputStream delegate;
    final AtomicBoolean reachedEof = new AtomicBoolean(false);
    final AtomicBoolean closed = new AtomicBoolean(false);

    EofTrackingInputStream(final byte[] bytes) {
      this.delegate = new ByteArrayInputStream(bytes);
    }

    @Override
    public int read() {
      final int b = delegate.read();
      if (b == -1) {
        reachedEof.set(true);
      }
      return b;
    }

    @Override
    public int read(final byte[] b, final int off, final int len) {
      assertTrue(len > 0, "Read buffer length must be > 0");
      final int n = delegate.read(b, off, len);
      if (n == -1) {
        reachedEof.set(true);
      }
      return n;
    }

    @Override
    public void close() throws IOException {
      closed.set(true);
      delegate.close();
    }
  }

  private static final class FakeClientletResponse implements ClientletResponse {
    private final @NonNull URL responseURL;
    private final int contentLength;
    private final String mimeType;
    private final int responseCode;
    private final InputStream inputStream;
    boolean fromCache;
    String charset = "UTF-8";
    Object transientCachedObject;
    Object newTransientCachedObject;

    FakeClientletResponse(
        final @NonNull URL responseURL,
        final int contentLength,
        final String mimeType,
        final int responseCode,
        final InputStream inputStream) {
      this.responseURL = responseURL;
      this.contentLength = contentLength;
      this.mimeType = mimeType;
      this.responseCode = responseCode;
      this.inputStream = inputStream;
    }

    @Override
    public @NonNull URL getResponseURL() {
      return responseURL;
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
    public InputStream getInputStream() throws IOException {
      return inputStream;
    }

    @Override
    public String getContentType() {
      return mimeType;
    }

    @Override
    public String getMimeType() {
      return mimeType;
    }

    @Override
    public boolean matches(final String mimeType, final String[] fileExtension) {
      return false;
    }

    @Override
    public int getContentLength() {
      return contentLength;
    }

    @Override
    public boolean isFromCache() {
      return fromCache;
    }

    @Override
    public String getCharset() {
      return charset;
    }

    @Override
    public boolean isCharsetProvided() {
      return false;
    }

    @Override
    public int getResponseCode() throws IOException {
      return responseCode;
    }

    @Override
    public String getResponseMessage() throws IOException {
      return "";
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
    public <T extends Serializable> T getPersistentCachedObject(final ClassLoader classLoader, final Class<T> expectedClass) {
      return null;
    }

    @Override
    public void setNewPersistentCachedObject(final Serializable object) {
    }

    @Override
    public Object getTransientCachedObject() {
      return transientCachedObject;
    }

    @Override
    public void setNewTransientCachedObject(final Object object, final int approxSize) {
      this.newTransientCachedObject = object;
    }

    @Override
    public Date getDate() {
      return null;
    }

    @Override
    public RequestType getRequestType() {
      return RequestType.ELEMENT;
    }
  }
}
