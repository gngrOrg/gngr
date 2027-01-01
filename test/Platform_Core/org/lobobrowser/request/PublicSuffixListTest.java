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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.net.URL;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PublicSuffixListTest {

  private final PublicSuffixList psl = PublicSuffixList.loadDefault();

  @Test
  void bundledListLoadsSubstantialRuleSet() {
    assertTrue(psl.getRuleCount() > 5000, "Expected > 5000 rules, got " + psl.getRuleCount());
  }

  @ParameterizedTest
  @CsvSource({
      "com, true,",
      "co.uk, true,",
      "example.com, false, example.com",
      "news.co.uk, false, news.co.uk",
      "a.b.example.com, false, example.com"
  })
  void standardAndMultiLevelSuffixes(final String domain, final boolean expectedPublicSuffix, final String expectedRegistrable) {
    assertEquals(expectedPublicSuffix, psl.isPublicSuffix(domain));
    assertEquals(expectedRegistrable, psl.getRegistrableDomain(domain));
  }

  @ParameterizedTest
  @CsvSource({
      "dev, true,",
      "example.dev, false, example.dev",
      "app, true,",
      "github.io, true,",
      "user.github.io, false, user.github.io",
      "pages.dev, true,",
      "site.pages.dev, false, site.pages.dev"
  })
  void modernGtldsAndPrivateSuffixes(final String domain, final boolean expectedPublicSuffix, final String expectedRegistrable) {
    assertEquals(expectedPublicSuffix, psl.isPublicSuffix(domain));
    assertEquals(expectedRegistrable, psl.getRegistrableDomain(domain));
  }

  @ParameterizedTest
  @CsvSource({
      "ck, true,",
      "foo.ck, true,",
      "bar.foo.ck, false, bar.foo.ck",
      "www.ck, false, www.ck",
      "sub.www.ck, false, www.ck",
      "kawasaki.jp, false, kawasaki.jp",
      "foo.kawasaki.jp, true,",
      "city.kawasaki.jp, false, city.kawasaki.jp",
      "sub.city.kawasaki.jp, false, city.kawasaki.jp"
  })
  void wildcardAndExceptionRules(final String domain, final boolean expectedPublicSuffix, final String expectedRegistrable) {
    assertEquals(expectedPublicSuffix, psl.isPublicSuffix(domain));
    assertEquals(expectedRegistrable, psl.getRegistrableDomain(domain));
  }

  @ParameterizedTest
  @CsvSource({
      "COM, true,",
      "Example.COM, false, example.com",
      "co.uk., true,",
      "Sub.News.CO.UK., false, news.co.uk"
  })
  void caseInsensitiveAndTrailingDot(final String domain, final boolean expectedPublicSuffix, final String expectedRegistrable) {
    assertEquals(expectedPublicSuffix, psl.isPublicSuffix(domain));
    assertEquals(expectedRegistrable, psl.getRegistrableDomain(domain));
  }

  @ParameterizedTest
  @CsvSource({
      "aéroport.ci, true,",
      "xn--aroport-bya.ci, true,",
      "example.aéroport.ci, false, example.xn--aroport-bya.ci",
      "example.xn--aroport-bya.ci, false, example.xn--aroport-bya.ci",
      "公司.cn, true,",
      "xn--55qx5d.cn, true,",
      "食狮.公司.cn, false, xn--85x722f.xn--55qx5d.cn",
      "xn--85x722f.xn--55qx5d.cn, false, xn--85x722f.xn--55qx5d.cn"
  })
  void idnUnicodeAndPunycodeEquivalence(final String domain, final boolean expectedPublicSuffix, final String expectedRegistrable) {
    assertEquals(expectedPublicSuffix, psl.isPublicSuffix(domain));
    assertEquals(expectedRegistrable, psl.getRegistrableDomain(domain));
  }

  @Test
  void implicitWildcardFallbackForUnknownTld() {
    assertTrue(psl.isPublicSuffix("unknown"));
    assertNull(psl.getRegistrableDomain("unknown"));
    assertFalse(psl.isPublicSuffix("example.unknown"));
    assertEquals("example.unknown", psl.getRegistrableDomain("example.unknown"));
    assertEquals("example.unknown", psl.getRegistrableDomain("sub.example.unknown"));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { ".", ".com", "a..com", ".." })
  void invalidInputsReturnFalseAndNull(final String input) {
    assertFalse(psl.isPublicSuffix(input));
    assertNull(psl.getRegistrableDomain(input));
  }

  @Test
  void syntheticListHandlesCommentsPrecedenceAndInteriorWildcard() throws IOException {
    final String rules = """
        // Full-line comment

          \s
        com // inline comment
        *.ck
        !www.ck
        a.*.c
        """;
    final PublicSuffixList synthetic = PublicSuffixList.parse(new StringReader(rules));

    assertEquals(4, synthetic.getRuleCount());
    assertTrue(synthetic.isPublicSuffix("com"));
    assertEquals("example.com", synthetic.getRegistrableDomain("sub.example.com"));

    assertTrue(synthetic.isPublicSuffix("foo.ck"));
    assertEquals("bar.foo.ck", synthetic.getRegistrableDomain("baz.bar.foo.ck"));
    assertFalse(synthetic.isPublicSuffix("www.ck"));
    assertEquals("www.ck", synthetic.getRegistrableDomain("sub.www.ck"));

    assertTrue(synthetic.isPublicSuffix("a.x.c"));
    assertFalse(synthetic.isPublicSuffix("d.a.x.c"));
    assertEquals("d.a.x.c", synthetic.getRegistrableDomain("e.d.a.x.c"));
    assertTrue(synthetic.isPublicSuffix("c"));
    assertEquals("b.c", synthetic.getRegistrableDomain("b.c"));
  }

  @Test
  void domainValidationIntegration() throws Exception {
    assertFalse(DomainValidation.isValidCookieDomain(".github.io", "a.github.io"));
    assertTrue(DomainValidation.isValidCookieDomain(".a.github.io", "sub.a.github.io"));
    assertNotEquals(
        DomainValidation.getSiteKey(new URL("https://a.github.io/")),
        DomainValidation.getSiteKey(new URL("https://b.github.io/")));
    assertTrue(DomainValidation.isValidCookieDomain("www.ck", "sub.www.ck"));
    assertFalse(DomainValidation.isValidCookieDomain("foo.ck", "bar.foo.ck"));

    // IP literals, empty/dot/double-dot domains, and exact-match public suffixes are rejected.
    assertFalse(DomainValidation.isValidCookieDomain("127.0.0.1", "127.0.0.1"));
    assertFalse(DomainValidation.isValidCookieDomain(".127.0.0.1", "127.0.0.1"));
    assertFalse(DomainValidation.isValidCookieDomain("[::1]", "[::1]"));
    assertFalse(DomainValidation.isValidCookieDomain(".[::1]", "[::1]"));
    assertFalse(DomainValidation.isValidCookieDomain("", "example.com"));
    assertFalse(DomainValidation.isValidCookieDomain(".", "example.com"));
    assertFalse(DomainValidation.isValidCookieDomain("..example.com", "sub.example.com"));
    assertFalse(DomainValidation.isValidCookieDomain("github.io", "github.io"));
    assertFalse(DomainValidation.isValidCookieDomain("com", "com"));

    // domainsOverlap (RFC 6265bis §5.6 step 12)
    assertTrue(DomainValidation.domainsOverlap("example.com", "example.com"));
    assertTrue(DomainValidation.domainsOverlap("app.example.com", "example.com"));
    assertTrue(DomainValidation.domainsOverlap("example.com", "app.example.com"));
    assertFalse(DomainValidation.domainsOverlap("a.example.com", "b.example.com"));
    assertFalse(DomainValidation.domainsOverlap("notexample.com", "example.com"));
    assertFalse(DomainValidation.domainsOverlap("127.0.0.1", "0.1"));
  }
}
