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

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Optional;
import java.util.function.Consumer;

import javax.net.ssl.HostnameVerifier;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.request.RedirectRequestHandler;
import org.lobobrowser.request.RequestHandler;
import org.lobobrowser.security.PermissionSystem.Permission;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestStats;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;

class RequestManagerLocalAccessTest {

  private static NavigatorFrame stubFrame() {
    return (NavigatorFrame) Proxy.newProxyInstance(
        NavigatorFrame.class.getClassLoader(),
        new Class<?>[] { NavigatorFrame.class },
        (proxy, method, args) -> {
          final Class<?> returnType = method.getReturnType();
          if (returnType == boolean.class) {
            return false;
          }
          if (returnType == int.class) {
            return 0;
          }
          if (returnType == Optional.class) {
            return Optional.empty();
          }
          return null;
        });
  }

  private static RequestManager newManager(final InMemoryRequestRuleStore store) {
    return new RequestManager(stubFrame(), store);
  }

  @Test
  void publicPageIsBlockedFromLocalImageAndCssDespiteDefaultsAndExplicitAllow() throws Exception {
    final InMemoryRequestRuleStore store = new InMemoryRequestRuleStore();
    // Explicitly allow localhost and 127.0.0.1 for example.test; policy must still block.
    store.storePermissions("*.example.test", "localhost", Optional.empty(), Permission.Allow);
    store.storePermissions("*.example.test", "127.0.0.1", Optional.empty(), Permission.Allow);

    final RequestManager manager = newManager(store);
    final String[] frameUrls = { "http://example.test/", "https://example.test/" };
    final String[] blockedTargets = {
        "http://localhost:8080/a.png",
        "https://localhost/a.css",
        "http://127.0.0.1/a.png",
        "http://192.168.1.1/a.png",
        "http://169.254.169.254/latest",
        "http://0.0.0.0/a.png",
        "http://[::1]/a.png",
        "file:///etc/passwd"
    };

    for (final String frameUrl : frameUrls) {
      manager.reset(new URL(frameUrl));
      assertEquals(AddressSpace.PUBLIC, manager.getFrameAddressSpace());
      final int initialRows = manager.getPermissionSystem().orElseThrow().getLastBoard().getRowCount();

      int expectedBlocked = 0;
      for (final String target : blockedTargets) {
        final URL targetUrl = new URL(target);
        assertFalse(manager.isRequestPermitted(new Request(targetUrl, RequestKind.Image)),
            "Expected Image blocked: " + frameUrl + " -> " + target);
        expectedBlocked++;
        assertFalse(manager.isRequestPermitted(new Request(targetUrl, RequestKind.CSS)),
            "Expected CSS blocked: " + frameUrl + " -> " + target);
        expectedBlocked++;
      }

      final RequestStats stats = manager.getRequestStats();
      assertEquals(expectedBlocked, stats.blocked);
      assertEquals(0, stats.allowed);
      assertEquals(initialRows, manager.getPermissionSystem().orElseThrow().getLastBoard().getRowCount(),
          "Blocked local targets must not be added to PermissionSystem rows");
    }
  }

  @Test
  void privatePageAllowsPrivateAndPublicButBlocksLoopback() throws Exception {
    final RequestManager manager = newManager(new InMemoryRequestRuleStore());
    manager.reset(new URL("http://192.168.1.10/"));
    assertEquals(AddressSpace.PRIVATE, manager.getFrameAddressSpace());

    assertTrue(manager.isRequestPermitted(new Request(new URL("http://192.168.1.20/a.png"), RequestKind.Image)));
    assertTrue(manager.isRequestPermitted(new Request(new URL("http://192.168.1.20/a.css"), RequestKind.CSS)));
    assertTrue(manager.isRequestPermitted(new Request(new URL("http://example.test/a.png"), RequestKind.Image)));

    assertFalse(manager.isRequestPermitted(new Request(new URL("http://127.0.0.1/a.png"), RequestKind.Image)));
    assertFalse(manager.isRequestPermitted(new Request(new URL("http://localhost/a.css"), RequestKind.CSS)));
  }

  @Test
  void loopbackPageAllowsLoopbackAndPrivateButBlocksFile() throws Exception {
    final RequestManager manager = newManager(new InMemoryRequestRuleStore());
    manager.reset(new URL("http://localhost:8000/"));
    assertEquals(AddressSpace.LOOPBACK, manager.getFrameAddressSpace());

    assertTrue(manager.isRequestPermitted(new Request(new URL("http://localhost:8000/a.png"), RequestKind.Image)));
    assertTrue(manager.isRequestPermitted(new Request(new URL("http://127.0.0.1:9000/a.css"), RequestKind.CSS)));
    assertTrue(manager.isRequestPermitted(new Request(new URL("http://192.168.1.1/a.png"), RequestKind.Image)));

    assertFalse(manager.isRequestPermitted(new Request(new URL("file:///etc/passwd"), RequestKind.Image)));
  }

  @Test
  void aboutBlankAndDataFramesInheritPublicSpace() throws Exception {
    final RequestManager manager = newManager(new InMemoryRequestRuleStore());

    for (final String url : new String[] { "about:blank", "data:text/html,<img src='http://localhost/'>" }) {
      manager.reset(AddressSpaceTest.testUrl(url), AddressSpace.PUBLIC);
      assertEquals(AddressSpace.PUBLIC, manager.getFrameAddressSpace());
      assertFalse(manager.isRequestPermitted(new Request(new URL("http://localhost/a.png"), RequestKind.Image)));
      assertFalse(manager.isRequestPermitted(new Request(new URL("http://192.168.1.1/a.css"), RequestKind.CSS)));
    }
  }

  @Test
  void updateResolvedAddressSpacePromotesHostnameToPrivate() throws Exception {
    final RequestManager manager = newManager(new InMemoryRequestRuleStore());
    manager.reset(new URL("http://router.home/"));
    assertEquals(AddressSpace.PUBLIC, manager.getFrameAddressSpace());
    assertFalse(manager.isRequestPermitted(new Request(new URL("http://192.168.1.1/logo.png"), RequestKind.Image)));

    manager.updateResolvedAddressSpace(AddressSpace.PRIVATE);
    assertEquals(AddressSpace.PRIVATE, manager.getFrameAddressSpace());
    assertTrue(manager.isRequestPermitted(new Request(new URL("http://192.168.1.1/logo.png"), RequestKind.Image)));
    assertFalse(manager.isRequestPermitted(new Request(new URL("http://127.0.0.1/secret.png"), RequestKind.Image)));
  }

  @Test
  void redirectRequestHandlerPreservesRequestKind() throws Exception {
    final URL origUrl = new URL("http://example.test/img.png");
    final RequestHandler origHandler = new RequestHandler() {
      @Override
      public ClientletRequest getRequest() {
        return null;
      }

      @Override
      public @NonNull URL getLatestRequestURL() {
        return origUrl;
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
      public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer) {
      }

      @Override
      public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType) {
        return false;
      }

      @Override
      public void handleProgress(final ProgressType progressType, final @NonNull URL url, final String method, final int value, final int max) {
      }

      @Override
      public void cancel() {
      }

      @Override
      public boolean isCancelled() {
        return false;
      }

      @Override
      public Optional<RequestKind> getRequestKind() {
        return Optional.of(RequestKind.Image);
      }
    };

    final HttpURLConnection fakeConn = new HttpURLConnection(origUrl) {
      @Override
      public void disconnect() {
      }

      @Override
      public boolean usingProxy() {
        return false;
      }

      @Override
      public void connect() {
      }

      @Override
      public String getHeaderField(final String name) {
        return "Location".equalsIgnoreCase(name) ? "http://example.test/redirected.png" : null;
      }
    };

    final RedirectRequestHandler redirectHandler = new RedirectRequestHandler(origHandler, fakeConn);
    assertEquals(Optional.of(RequestKind.Image), redirectHandler.getRequestKind());
  }
}
