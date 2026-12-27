package org.lobobrowser.util.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IORoutinesTest {

  // Brotli-compressed test vectors (quality 11 unless noted otherwise).
  private static final String BR_HELLO_WORLD = "0b058068656c6c6f20776f726c6403";
  private static final String BR_EMPTY = "3b";
  private static final String BR_DICT_TEXT =
      "1b8303888c946ee622d083a5ba905e13148d807c430b830d387048206f24be41a715ce66c7e34485a560239c88d51f260506";
  private static final String BR_BIG_TEXT = "1b776de89d07d999e60ced3e229a7531d406ce092243c8cac7e0bc92f34e71705eaa87d2631fe08173fa84b3ea172f68"
      + "c6017bdd3d418081c098476203a4819bac360a184c46b2db6780934d833936ecd87622a75c43a1aeff6fe7366383ae6f"
      + "236a99233618007693d84d8b505cdc646169df588e17444956540d7000aa41ab81acc12d6ef6e3042118f9309c20299a"
      + "919ea04b374ccb765ccf0fc2284ed22c2fcaaa6edaae1fc6695ed66d3fceeb7e5e6f8830a18c0ba9b4b1ce879872a9ad"
      + "8fb93edfdf1f846004c57082a46886e57841946445d574c3b46cc7f5fc208ce224cdf2a2aceaa6edfa619ce665ddf6e3"
      + "bceee7fd7c7f7f00c1088ae10449d10ccbf18228c98aaae98669d98eebf94118c5499ae54559d54ddbf5c338cdcbbaed"
      + "c779ddcffbfd4b01";
  // Brotli stream encoded with a large window (28), quality 5. Large-window
  // streams are non-RFC-7932 for HTTP and must be rejected (see test below).
  private static final String BR_LARGE_WINDOW = "115c5c6d0010a893a57a217d4b42b131824d261e8c07082600ac93f13f624b00";
  // Wire bytes for Content-Encoding: gzip, br (gzip applied first, then brotli).
  private static final String BR_OF_GZIP_DICT_TEXT =
      "0b24801f8b08000000000002032bc94855282ccd4cce56482aca2fcf5348cbaf50c82acd2d2856c82f4b2d5228014ae72456552aa4e4a7eb8179a38a47158f2aa6aa62001eae05ca8403000003";
  private static final String GZIP_DICT_TEXT =
      "1f8b08000000000002032bc94855282ccd4cce56482aca2fcf5348cbaf50c82acd2d2856c82f4b2d5228014ae72456552aa4e4a7eb8179a38a47158f2aa6aa62001eae05ca84030000";
  private static final String DEFLATE_DICT_TEXT =
      "789c2bc94855282ccd4cce56482aca2fcf5348cbaf50c82acd2d2856c82f4b2d5228014ae72456552aa4e4a7eb8179a38a47158f2aa6aa6200e521459c";

  private static byte[] hexToBytes(final String hex) {
    final byte[] bytes = new byte[hex.length() / 2];
    for (int i = 0; i < bytes.length; i++) {
      bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
    }
    return bytes;
  }

  private static byte[] decode(final String hex, final String contentEncoding) throws IOException {
    try (InputStream in = IORoutines.getDecodedStream(new ByteArrayInputStream(hexToBytes(hex)), contentEncoding)) {
      return in.readAllBytes();
    }
  }

  private static byte[] dictText() {
    return "the quick brown fox jumps over the lazy dog. ".repeat(20).getBytes(StandardCharsets.UTF_8);
  }

  private static byte[] bigText() {
    final String line = "The lazy dog and the quick brown fox. Pack my box with five dozen liquor jugs! 0123456789\n";
    final byte[] head = line.repeat(300).getBytes(StandardCharsets.UTF_8);
    final byte[] allBytes = new byte[256 * 4];
    for (int i = 0; i < allBytes.length; i++) {
      allBytes[i] = (byte) i;
    }
    final byte[] expected = new byte[head.length + allBytes.length];
    System.arraycopy(head, 0, expected, 0, head.length);
    System.arraycopy(allBytes, 0, expected, head.length, allBytes.length);
    return expected;
  }

  @Test
  void brotliDecodesHelloWorld() throws IOException {
    assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), decode(BR_HELLO_WORLD, "br"));
  }

  @Test
  void brotliDecodesEmptyStream() throws IOException {
    assertEquals(0, decode(BR_EMPTY, "br").length);
  }

  @Test
  void brotliDecodesDictionaryText() throws IOException {
    assertArrayEquals(dictText(), decode(BR_DICT_TEXT, "br"));
  }

  @Test
  void brotliDecodesLargeText() throws IOException {
    assertArrayEquals(bigText(), decode(BR_BIG_TEXT, "BR"));
  }

  @Test
  void brotliRejectsLargeWindowStream() {
    // Large-window Brotli (windowBits > 24) is not enabled for HTTP "br":
    // a crafted stream could otherwise force a huge ring-buffer allocation.
    assertThrows(IOException.class, () -> decode(BR_LARGE_WINDOW, "br"));
  }

  @Test
  void brotliDecodesChainedContentEncodingInReverseOrder() throws IOException {
    assertArrayEquals(dictText(), decode(BR_OF_GZIP_DICT_TEXT, "gzip, br"));
  }

  @Test
  void brotliRejectsGarbageBytes() {
    assertThrows(IOException.class, () -> decode("010203040506070809", "br"));
  }

  @Test
  void gzipAndDeflateStillDecode() throws IOException {
    assertArrayEquals(dictText(), decode(GZIP_DICT_TEXT, "gzip"));
    assertArrayEquals(dictText(), decode(DEFLATE_DICT_TEXT, "deflate"));
  }

  @Test
  void unknownCodingLeavesStreamUnchanged() throws IOException {
    final byte[] raw = "identity content".getBytes(StandardCharsets.UTF_8);
    try (InputStream in = IORoutines.getDecodedStream(new ByteArrayInputStream(raw), "identity")) {
      assertArrayEquals(raw, in.readAllBytes());
    }
  }

  @Test
  void unknownOuterCodingStopsDecoding() throws IOException {
    // "gzip, zstd": zstd is the outer coding and is unknown, so the gzip
    // bytes must be left untouched rather than fed to GZIPInputStream.
    final byte[] gzipBytes = hexToBytes(GZIP_DICT_TEXT);
    try (InputStream in = IORoutines.getDecodedStream(new ByteArrayInputStream(gzipBytes), "gzip, zstd")) {
      assertArrayEquals(gzipBytes, in.readAllBytes());
    }
    // "br, zstd": likewise, the brotli bytes are left untouched.
    final byte[] brBytes = hexToBytes(BR_HELLO_WORLD);
    try (InputStream in = IORoutines.getDecodedStream(new ByteArrayInputStream(brBytes), "br, zstd")) {
      assertArrayEquals(brBytes, in.readAllBytes());
    }
  }

  @Test
  void unknownInnerCodingStillDecodesOuter() throws IOException {
    // "zstd, br": br is outer and known, so it is removed; the remaining
    // (still zstd-coded) payload is returned as-is.
    assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), decode(BR_HELLO_WORLD, "zstd, br"));
  }

  @Test
  void identityOuterCodingIsSkipped() throws IOException {
    assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), decode(BR_HELLO_WORLD, "br, identity"));
    assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), decode(BR_HELLO_WORLD, "identity, br"));
  }

  @Test
  void emptyInputWithBrotliThrows() {
    assertThrows(IOException.class, () -> decode("", "br"));
  }

  @Test
  void brotliSingleByteReads() throws IOException {
    try (InputStream in = IORoutines.getDecodedStream(new ByteArrayInputStream(hexToBytes(BR_HELLO_WORLD)), "br")) {
      final ByteArrayOutputStream out = new ByteArrayOutputStream();
      int b;
      while ((b = in.read()) != -1) {
        out.write(b);
      }
      assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), out.toByteArray());
    }
  }

  @Test
  void multipleContentEncodingHeadersAreJoined() throws IOException {
    final URLConnection connection = new URLConnection(new URL("http://127.0.0.1/")) {
      @Override
      public void connect() {
      }

      @Override
      public InputStream getInputStream() {
        return new ByteArrayInputStream(hexToBytes(BR_OF_GZIP_DICT_TEXT));
      }

      @Override
      public Map<String, List<String>> getHeaderFields() {
        return Map.of("Content-Encoding", List.of("gzip", "br"));
      }

      @Override
      public String getContentEncoding() {
        // URLConnection returns only the last header line.
        return "br";
      }
    };
    assertEquals("gzip, br", IORoutines.getContentEncoding(connection));
    try (InputStream in = IORoutines.getDecodedStream(connection)) {
      assertArrayEquals(dictText(), in.readAllBytes());
    }
  }

  @Test
  void mixedCaseDuplicateContentEncodingPreservesWireOrderOverHeaderFieldsMap() throws IOException {
    final String[] keys = { null, "Content-Encoding", "content-encoding" };
    final String[] vals = { "HTTP/1.1 200 OK", "gzip", "br" };
    final Map<String, List<String>> inverted = new LinkedHashMap<>();
    inverted.put("content-encoding", List.of("br"));
    inverted.put("Content-Encoding", List.of("gzip"));

    final URLConnection connection = new URLConnection(new URL("http://127.0.0.1/")) {
      @Override
      public void connect() {
      }

      @Override
      public InputStream getInputStream() {
        return new ByteArrayInputStream(hexToBytes(BR_OF_GZIP_DICT_TEXT));
      }

      @Override
      public String getHeaderFieldKey(final int n) {
        return (n >= 0) && (n < keys.length) ? keys[n] : null;
      }

      @Override
      public String getHeaderField(final int n) {
        return (n >= 0) && (n < vals.length) ? vals[n] : null;
      }

      @Override
      public Map<String, List<String>> getHeaderFields() {
        return inverted;
      }

      @Override
      public String getContentEncoding() {
        return "br";
      }
    };

    assertEquals("gzip, br", IORoutines.getContentEncoding(connection));
    try (InputStream in = IORoutines.getDecodedStream(connection)) {
      assertArrayEquals(dictText(), in.readAllBytes());
    }
  }

  @Test
  void zeroIndexedHeadersPreserveMixedCaseContentEncodingOrder() throws IOException {
    final String[] keys = { "Content-Encoding", "CONTENT-ENCODING" };
    final String[] vals = { "gzip", "br" };

    final URLConnection connection = new URLConnection(new URL("http://127.0.0.1/")) {
      @Override
      public void connect() {
      }

      @Override
      public String getHeaderFieldKey(final int n) {
        return (n >= 0) && (n < keys.length) ? keys[n] : null;
      }

      @Override
      public String getHeaderField(final int n) {
        return (n >= 0) && (n < vals.length) ? vals[n] : null;
      }
    };

    assertEquals("gzip, br", IORoutines.getContentEncoding(connection));
  }

  @Test
  @Timeout(5)
  void jdkHttpUrlConnectionPreservesMixedCaseContentEncodingWireOrder() throws IOException {
    final byte[] payload = hexToBytes(BR_OF_GZIP_DICT_TEXT);
    try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
      final int port = server.getLocalPort();
      final Thread worker = new Thread(() -> {
        try (Socket socket = server.accept()) {
          final InputStream in = socket.getInputStream();
          // Consume HTTP request headers until blank line.
          int prev = -1;
          int matched = 0;
          int b;
          while ((b = in.read()) != -1) {
            if ((b == '\n') && ((prev == '\r') || (prev == '\n'))) {
              matched++;
              if ((matched == 2) || (prev == '\n')) {
                break;
              }
            } else if (b != '\r') {
              matched = 0;
            }
            prev = b;
          }
          final String headers = "HTTP/1.1 200 OK\r\n"
              + "Content-Encoding: gzip\r\n"
              + "content-encoding: br\r\n"
              + "Content-Length: " + payload.length + "\r\n"
              + "Connection: close\r\n\r\n";
          final OutputStream out = socket.getOutputStream();
          out.write(headers.getBytes(StandardCharsets.ISO_8859_1));
          out.write(payload);
          out.flush();
        } catch (final IOException ignored) {
          // Test assertions will report any socket failure.
        }
      }, "IORoutinesTest-MixedCaseCE");
      worker.setDaemon(true);
      worker.start();

      final HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/").openConnection();
      try {
        assertEquals("gzip, br", IORoutines.getContentEncoding(conn));
        try (InputStream in = IORoutines.getDecodedStream(conn)) {
          assertArrayEquals(dictText(), in.readAllBytes());
        }
      } finally {
        conn.disconnect();
      }
    }
  }

  @ParameterizedTest
  @CsvSource(nullValues = "NULL", value = {
      "NULL, false",
      ", false",
      "identity, false",
      "compress, false",
      "gzip, true",
      "x-gzip, true",
      "deflate, true",
      "br, true",
      "BR, true",
      " br , true",
      "'gzip, deflate, br', true",
      "'gzip, br', true",
      "'identity, br', true",
      "'br, identity', true",
      "'identity, gzip', true",
      "'gzip, zstd', false",
      "'br, zstd', false",
      "'zstd, br', true"
  })
  void isDecodedContentEncodingCoversBrotliAndLists(final String contentEncoding, final boolean expected) {
    assertEquals(expected, IORoutines.isDecodedContentEncoding(contentEncoding));
  }

  @Test
  void isDecodedContentEncodingRejectsUnknownOnly() {
    assertFalse(IORoutines.isDecodedContentEncoding("zstd"));
  }

  @Test
  void nullContentEncodingLeavesStreamUnchanged() throws IOException {
    final byte[] raw = "plain".getBytes(StandardCharsets.UTF_8);
    try (InputStream in = IORoutines.getDecodedStream(new ByteArrayInputStream(raw), null)) {
      assertArrayEquals(raw, in.readAllBytes());
    }
    assertNull(IORoutines.getDecodedStream(null, "br"));
  }
}
