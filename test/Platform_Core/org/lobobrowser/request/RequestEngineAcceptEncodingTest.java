package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URL;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RequestEngineAcceptEncodingTest {

  @ParameterizedTest
  @CsvSource(value = {
      "https://example.com/page.html, 'gzip, deflate, br'",
      "http://example.com/page.html, 'gzip, deflate'",
      "ftp://example.com/file, 'gzip, deflate'",
      "file:///tmp/page.html, 'gzip, deflate'"
  })
  void acceptEncodingAdvertisesBrotliOnlyForHttps(final String url, final String expected) throws Exception {
    assertEquals(expected, RequestEngine.getAcceptEncoding(new URL(url)));
  }
}
