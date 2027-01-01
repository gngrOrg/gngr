/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.lobobrowser.store.StoredCookie;
import org.lobobrowser.store.UserDataStore;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;

class SilentUserAgentContextCookieTest {

  private static final URLStreamHandler DUMMY_HANDLER = new URLStreamHandler() {
    @Override
    protected URLConnection openConnection(final URL u) throws IOException {
      throw new UnsupportedOperationException("No network in unit test");
    }
  };

  private static final class InMemoryUserDataStore implements UserDataStore {
    private final List<StoredCookie> cookies = new ArrayList<>();
    private final Map<String, Integer> masks = new HashMap<>();
    private boolean initialized;

    @Override
    public boolean isPermissionsInitialized() {
      return initialized;
    }

    @Override
    public void setPermissionsInitialized(final boolean initialized) {
      this.initialized = initialized;
    }

    @Override
    public OptionalInt getPermissionMask(final String frameHost, final String requestHost) {
      final Integer mask = masks.get(frameHost + "\0" + requestHost);
      return mask != null ? OptionalInt.of(mask) : OptionalInt.empty();
    }

    @Override
    public void putPermissionMask(final String frameHost, final String requestHost, final int mask) {
      masks.put(frameHost + "\0" + requestHost, mask);
    }

    @Override
    public List<StoredCookie> getCookiesForHost(final String hostName) {
      return cookies.stream().filter(c -> c.getHostName().equals(hostName)).toList();
    }

    @Override
    public List<StoredCookie> getSecureCookiesByName(final String name) {
      return cookies.stream().filter(c -> c.isSecure() && c.getName().equals(name)).toList();
    }

    @Override
    public void putCookie(final StoredCookie cookie) {
      deleteCookie(cookie.getHostName(), cookie.getName(), cookie.getPath());
      cookies.add(cookie);
    }

    @Override
    public void deleteCookie(final String hostName, final String name, final String path) {
      cookies.removeIf(c -> c.getHostName().equals(hostName) && c.getName().equals(name) && c.getPath().equals(path));
    }

    @Override
    public void close() {
    }
  }

  private static NavigatorFrame fakeFrame(final AtomicBoolean allowCookies, final AtomicInteger permissionChecks) {
    return (NavigatorFrame) Proxy.newProxyInstance(
        NavigatorFrame.class.getClassLoader(),
        new Class<?>[] { NavigatorFrame.class },
        (proxy, method, args) -> {
          if ("isRequestPermitted".equals(method.getName())) {
            permissionChecks.incrementAndGet();
            final Request req = (Request) args[0];
            return (req.kind == RequestKind.Cookie) && allowCookies.get();
          }
          if ("toString".equals(method.getName())) {
            return "FakeNavigatorFrame";
          }
          throw new UnsupportedOperationException("Unexpected call: " + method.getName());
        });
  }

  @Test
  void gatesDocumentCookieOnCookiePermission() throws Exception {
    final AtomicBoolean allowCookies = new AtomicBoolean(false);
    final AtomicInteger permissionChecks = new AtomicInteger();
    final CookieStore store = new CookieStore(new InMemoryUserDataStore());
    final SilentUserAgentContextImpl ctx = new SilentUserAgentContextImpl(fakeFrame(allowCookies, permissionChecks), store);
    final URL httpsUrl = new URL("https://example.com/");

    store.saveCookie(httpsUrl.toURI(), "existing=1; Path=/; Max-Age=3600", true);

    assertEquals("", ctx.getCookie(httpsUrl));
    ctx.setCookie(httpsUrl, "blocked=2; Path=/; Max-Age=3600");
    assertEquals(2, permissionChecks.get());
    assertTrue(store.getCookies("https", "example.com", "/", true).stream()
        .noneMatch(c -> c.getName().equals("blocked")));

    allowCookies.set(true);
    assertEquals("existing=1", ctx.getCookie(httpsUrl));
    ctx.setCookie(httpsUrl, "allowed=3; Path=/; Max-Age=3600");
    assertEquals("existing=1; allowed=3", ctx.getCookie(httpsUrl));
  }

  @Test
  void enforcesHttpOnlyAndStrictSecureViaDocumentCookie() throws Exception {
    final AtomicBoolean allowCookies = new AtomicBoolean(true);
    final AtomicInteger permissionChecks = new AtomicInteger();
    final CookieStore store = new CookieStore(new InMemoryUserDataStore());
    final SilentUserAgentContextImpl ctx = new SilentUserAgentContextImpl(fakeFrame(allowCookies, permissionChecks), store);
    final URL httpsUrl = new URL("https://example.com/");
    final URL httpUrl = new URL("http://example.com/");

    store.saveCookie(URI.create("https://example.com/"), "ho=secret; Path=/; Max-Age=3600; HttpOnly", true);
    store.saveCookie(URI.create("https://example.com/"), "sec=safe; Path=/; Max-Age=3600; Secure", true);
    store.saveCookie(URI.create("https://example.com/"), "plain=ok; Path=/; Max-Age=3600", true);

    // HttpOnly hidden from document.cookie; Secure + plain visible on https://.
    assertEquals("sec=safe; plain=ok", ctx.getCookie(httpsUrl));
    // Non-HTTP writes cannot create or clobber HttpOnly cookies.
    ctx.setCookie(httpsUrl, "ho=evil; Path=/; Max-Age=3600");
    ctx.setCookie(httpsUrl, "ho=gone; Path=/; Max-Age=0");
    ctx.setCookie(httpsUrl, "newHo=1; Path=/; HttpOnly");
    // http:// document.cookie cannot create Secure cookies or overwrite existing Secure cookies.
    ctx.setCookie(httpUrl, "httpSec=1; Path=/; Secure");
    ctx.setCookie(httpUrl, "sec=evil; Path=/; Max-Age=3600");

    final var httpApiCookies = store.getCookies("https", "example.com", "/", true);
    assertEquals(3, httpApiCookies.size());
    assertTrue(httpApiCookies.stream().anyMatch(c -> c.getName().equals("ho") && c.getValue().equals("secret")));
    assertTrue(httpApiCookies.stream().anyMatch(c -> c.getName().equals("sec") && c.getValue().equals("safe")));
    assertTrue(httpApiCookies.stream().anyMatch(c -> c.getName().equals("plain") && c.getValue().equals("ok")));
  }

  @Test
  void ignoresNonHttpSchemesWithoutQueryingPermissions() throws Exception {
    final AtomicBoolean allowCookies = new AtomicBoolean(true);
    final AtomicInteger permissionChecks = new AtomicInteger();
    final CookieStore store = new CookieStore(new InMemoryUserDataStore());
    final SilentUserAgentContextImpl ctx = new SilentUserAgentContextImpl(fakeFrame(allowCookies, permissionChecks), store);
    final URL aboutBlank = new URL(null, "about:blank", DUMMY_HANDLER);
    final URL dataUrl = new URL(null, "data:text/html,hi", DUMMY_HANDLER);

    assertEquals("", ctx.getCookie(null));
    assertEquals("", ctx.getCookie(aboutBlank));
    assertEquals("", ctx.getCookie(dataUrl));
    ctx.setCookie(null, "a=1");
    ctx.setCookie(aboutBlank, "a=1");
    ctx.setCookie(dataUrl, "a=1");

    assertEquals(0, permissionChecks.get());
  }

  @Test
  void userAgentContextImplDeniesCookieAccess() throws Exception {
    final AtomicBoolean allowCookies = new AtomicBoolean(true);
    final AtomicInteger permissionChecks = new AtomicInteger();
    final CookieStore store = new CookieStore(new InMemoryUserDataStore());
    final UserAgentContextImpl ctx = new UserAgentContextImpl(fakeFrame(allowCookies, permissionChecks), store);
    final URL httpsUrl = new URL("https://example.com/");

    store.saveCookie(httpsUrl.toURI(), "k=v; Path=/; Max-Age=3600", true);

    assertEquals("", ctx.getCookie(httpsUrl));
    ctx.setCookie(httpsUrl, "new=1; Path=/");
    assertEquals(0, permissionChecks.get());
    assertFalse(store.getCookies("https", "example.com", "/", true).stream()
        .anyMatch(c -> c.getName().equals("new")));
  }
}
