package org.lobobrowser.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UrlsTest {

  private static URL toUrl(final String spec) throws MalformedURLException {
    return spec == null ? null : new URL(spec);
  }

  @ParameterizedTest
  @CsvSource(nullValues = "NULL", value = {
      "https://example.com/page.html, https://example.com/page.html#sec1, true",
      "https://example.com/page.html#a, https://example.com/page.html#b, true",
      "https://example.com/page.html, https://example.com/page.html#, true",
      "HTTP://Example.COM/p, http://example.com/p#a, true",
      "http://example.com/p, http://example.com:80/p#a, true",
      "https://example.com/p, https://example.com:443/p#a, true",
      "http://example.com:8080/p, http://example.com:8081/p#a, false",
      "https://example.com, https://example.com/#top, true",
      "https://example.com?q=1, https://example.com/?q=1#top, true",
      "https://example.com/page.html?a=1, https://example.com/page.html?a=2#s, false",
      "https://example.com/a, https://example.com/b#s, false",
      "https://user1@example.com/p, https://user2@example.com/p#s, false",
      "file:///tmp/page.html, file:///tmp/page.html#sec, true",
      "NULL, NULL, true",
      "NULL, https://example.com/p, false",
      "https://example.com/p, NULL, false"
  })
  void sameNoRefUrlNormalizesProtocolHostPortAndRootPath(
      final String spec1, final String spec2, final boolean expected) throws MalformedURLException {
    assertEquals(expected, Urls.sameNoRefURL(toUrl(spec1), toUrl(spec2)));
  }

  @ParameterizedTest
  @CsvSource(nullValues = "NULL", value = {
      "NULL, NULL",
      "abc, abc",
      "section%201, section 1",
      "c++, c++",
      "%E2%9C%93, ✓",
      "100%, 100%",
      "%2, %2",
      "%ZZ, %ZZ",
      "a%20%ZZb, a %ZZb"
  })
  void percentDecodeUtf8DecodesValidSequencesAndPreservesLiterals(
      final String input, final String expected) {
    assertEquals(expected, Urls.percentDecodeUtf8(input));
  }

  @Test
  void getCharsetDefaultsToUtf8ForRemoteUrlsAndHonorsExplicitCharset() throws IOException {
    final URL remoteUrl = new URL("https://example.com/script.js");

    final URLConnection noCharsetConn = new URLConnection(remoteUrl) {
      @Override
      public void connect() {
      }

      @Override
      public String getContentType() {
        return "application/javascript";
      }
    };
    assertEquals("UTF-8", Urls.getCharset(noCharsetConn));

    final URLConnection explicitConn = new URLConnection(remoteUrl) {
      @Override
      public void connect() {
      }

      @Override
      public String getContentType() {
        return "application/javascript; charset=ISO-8859-1";
      }
    };
    assertEquals("ISO-8859-1", Urls.getCharset(explicitConn));
  }
}
