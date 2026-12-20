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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.MalformedURLException;
import java.net.URL;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DomainValidationGuessUrlTest {

  @ParameterizedTest
  @CsvSource({
      "example.com, https://example.com",
      "www.example.com, https://www.example.com",
      "sub.example.co.uk, https://sub.example.co.uk",
      "example.com/a/b?x=1#top, https://example.com/a/b?x=1#top",
      "example.com:8443, https://example.com:8443",
      "example.com:8443/path, https://example.com:8443/path",
      "'  example.com  ', https://example.com"
  })
  void schemelessHostsDefaultToHttps(final String input, final String expected) throws MalformedURLException {
    final URL actual = DomainValidation.guessURL(input);
    assertEquals(expected, actual.toExternalForm());
  }

  @ParameterizedTest
  @CsvSource({
      "localhost, http://localhost",
      "localhost/test, http://localhost/test",
      "localhost:8000/files/nightly-unstable/xhtml1/z-index-010.xht, http://localhost:8000/files/nightly-unstable/xhtml1/z-index-010.xht",
      "sub.localhost:3000/app, http://sub.localhost:3000/app",
      "127.0.0.1, http://127.0.0.1",
      "127.0.0.1:8000/test, http://127.0.0.1:8000/test",
      "[::1]:8000/test, http://[::1]:8000/test"
  })
  void schemelessLoopbackHostsDefaultToHttp(final String input, final String expected) throws MalformedURLException {
    final URL actual = DomainValidation.guessURL(input);
    assertEquals(expected, actual.toExternalForm());
  }

  @ParameterizedTest
  @CsvSource({
      "http://example.com, http://example.com",
      "http://localhost:8000/test, http://localhost:8000/test",
      "https://localhost:8443/test, https://localhost:8443/test",
      "https://example.com, https://example.com",
      "file:///tmp/test.html, file:/tmp/test.html"
  })
  void explicitSchemesArePreserved(final String input, final String expected) throws MalformedURLException {
    final URL actual = DomainValidation.guessURL(input);
    assertEquals(expected, actual.toExternalForm());
  }

  @ParameterizedTest
  @CsvSource({
      "/tmp/test.html, file:/tmp/test.html",
      "C:/temp/test.html, file:C:/temp/test.html"
  })
  void localPathsResolveToFileScheme(final String input, final String expected) throws MalformedURLException {
    final URL actual = DomainValidation.guessURL(input);
    assertEquals(expected, actual.toExternalForm());
  }

  @Test
  void relativeUrlResolvesAgainstBaseUrl() throws MalformedURLException {
    final URL base = new URL("http://example.com/dir/page.html");
    final URL actual = DomainValidation.guessURL(base, "other.html");
    assertEquals("http://example.com/dir/other.html", actual.toExternalForm());
  }

  @Test
  void urlWithBlanksThrowsMalformedUrlException() {
    assertThrows(MalformedURLException.class, () -> DomainValidation.guessURL("example.com/a b"));
  }
}
