package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.Collection;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class CookieStoreTest {

  @Test
  void hostOnlyCookieDoesNotLeakToParentOrChildDomain() throws Exception {
    final CookieStore store = CookieStore.getInstance();
    store.saveCookie(new URI("https://sub.hostonly.example/test"), "sid=secret");

    assertTrue(hasCookie(store.getCookies("https", "sub.hostonly.example", "/test"), "sid", "secret"));
    assertFalse(hasCookie(store.getCookies("https", "child.sub.hostonly.example", "/test"), "sid", "secret"));
    assertFalse(hasCookie(store.getCookies("https", "hostonly.example", "/test"), "sid", "secret"));
  }

  @Test
  void domainCookieIsSentOnlyToMatchingSubdomains() throws Exception {
    final CookieStore store = CookieStore.getInstance();
    store.saveCookie(new URI("https://sub.domain.example/test"), "cid=value; Domain=domain.example");

    assertTrue(hasCookie(store.getCookies("https", "sub.domain.example", "/test"), "cid", "value"));
    assertTrue(hasCookie(store.getCookies("https", "domain.example", "/test"), "cid", "value"));
    assertTrue(hasCookie(store.getCookies("https", "other.domain.example", "/test"), "cid", "value"));
    assertFalse(hasCookie(store.getCookies("https", "notdomain.example", "/test"), "cid", "value"));
  }

  @Test
  void publicSuffixAndIpDomainAttributesAreRejected() throws Exception {
    assertFalse(DomainValidation.isValidCookieDomain("com", "example.com"));
    assertFalse(DomainValidation.isValidCookieDomain("co.uk", "example.co.uk"));
    assertFalse(DomainValidation.isValidCookieDomain("127.0.0.1", "127.0.0.1"));
  }

  @Test
  void secureCookieIsNotSentOverHttpAndPathMustMatch() throws Exception {
    final CookieStore store = CookieStore.getInstance();
    store.saveCookie(new URI("https://securepath.example/account"), "token=abc; Secure; Path=/account");

    assertTrue(hasCookie(store.getCookies("https", "securepath.example", "/account"), "token", "abc"));
    assertFalse(hasCookie(store.getCookies("http", "securepath.example", "/account"), "token", "abc"));
    assertFalse(hasCookie(store.getCookies("https", "securepath.example", "/public"), "token", "abc"));
  }

  @Test
  void sameNameAtDifferentPathsKeepsBothTransientCookies() throws Exception {
    final CookieStore store = CookieStore.getInstance();
    store.saveCookie(new URI("https://paths.example/account"), "item=account; Path=/account");
    store.saveCookie(new URI("https://paths.example/"), "item=root; Path=/");

    final Collection<Cookie> cookies = store.getCookies("https", "paths.example", "/account/profile");
    assertEquals(2, cookies.size());
  }

  @Test
  @Tag("db")
  void persistentCookiePreservesScopeSecureAndHostOnlyFlags() throws Exception {
    final CookieStore store = CookieStore.getInstance();
    store.saveCookie(
        new URI("https://persisted.example/account"),
        "session=abc; Path=/account; Secure; HttpOnly; Max-Age=3600");

    assertTrue(hasCookie(store.getCookies("https", "persisted.example", "/account/profile"), "session", "abc"));
    assertFalse(hasCookie(store.getCookies("http", "persisted.example", "/account"), "session", "abc"));
    assertFalse(hasCookie(store.getCookies("https", "child.persisted.example", "/account"), "session", "abc"));
  }

  private static boolean hasCookie(final Collection<Cookie> cookies, final String name, final String value) {
    for (final Cookie cookie : cookies) {
      if (cookie.getName().equals(name) && cookie.getValue().equals(value)) {
        return true;
      }
    }
    return false;
  }
}
