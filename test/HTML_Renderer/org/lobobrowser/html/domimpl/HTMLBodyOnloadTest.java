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
package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.NetworkRequestListener;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.w3c.dom.Document;
import org.w3c.dom.html.HTMLElement;

class HTMLBodyOnloadTest {

  private static final class StubNetworkRequest implements NetworkRequest {
    private final String responseText;
    private int status;

    StubNetworkRequest(final String responseText) {
      this.responseText = responseText;
    }

    @Override
    public int getReadyState() {
      return STATE_COMPLETE;
    }

    @Override
    public String getResponseText() {
      return responseText;
    }

    @Override
    public Document getResponseXML() {
      return null;
    }

    @Override
    public @NonNull ImageResponse getResponseImage() {
      return new ImageResponse();
    }

    @Override
    public byte[] getResponseBytes() {
      return null;
    }

    @Override
    public int getStatus() {
      return status;
    }

    @Override
    public String getStatusText() {
      return "OK";
    }

    @Override
    public void abort() {
    }

    @Override
    public String getAllResponseHeaders(final List<String> excludedHeadersLowerCase) {
      return null;
    }

    @Override
    public String getResponseHeader(final String headerName) {
      return null;
    }

    @Override
    public void open(final String method, final String url) throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url) throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag) throws IOException {
    }

    @Override
    public void open(final String method, final String url, final boolean asyncFlag, final String integrity)
        throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName)
        throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName,
        final String password, final String integrity) throws IOException {
    }

    @Override
    public void send(final String content, final Request requestType) throws IOException {
      this.status = 200;
    }

    @Override
    public void addNetworkRequestListener(final NetworkRequestListener listener) {
    }

    @Override
    public Optional<URL> getURL() {
      return Optional.empty();
    }

    @Override
    public boolean isAsnyc() {
      return false;
    }

    @Override
    public void addRequestedHeader(final String header, final String value) {
    }
  }

  private static final class JsTestUserAgentContext extends FakeUserAgentContext {
    private final boolean jsPermitted;
    private final String externalScriptText;
    final AtomicInteger jsPermissionChecks = new AtomicInteger(0);

    JsTestUserAgentContext(final boolean scriptingEnabled, final boolean jsPermitted, final String externalScriptText) {
      super(scriptingEnabled, false, false);
      this.jsPermitted = jsPermitted;
      this.externalScriptText = externalScriptText;
    }

    @Override
    public boolean isRequestPermitted(final Request request) {
      if (request != null && request.kind == RequestKind.JavaScript) {
        jsPermissionChecks.incrementAndGet();
        return jsPermitted;
      }
      return false;
    }

    @Override
    public NetworkRequest createHttpRequest() {
      return new StubNetworkRequest(externalScriptText);
    }
  }

  private static final class TestRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;
    private final String currentUrl;
    private final CountDownLatch statusLatch;
    final CountDownLatch jobsFinishedLatch = new CountDownLatch(1);
    final AtomicReference<String> lastStatus = new AtomicReference<>();

    TestRendererContext(final UserAgentContext uac, final String currentUrl, final CountDownLatch statusLatch) {
      this.uac = uac;
      this.currentUrl = currentUrl;
      this.statusLatch = statusLatch;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return uac;
    }

    @Override
    public String getCurrentURL() {
      return currentUrl;
    }

    @Override
    public void setStatus(final String message) {
      lastStatus.set(message);
      if (statusLatch != null) {
        statusLatch.countDown();
      }
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final FormInput[] formInputs) {
    }

    @Override
    public void setCursor(final Optional<Cursor> cursorOpt) {
    }

    @Override
    public void jobsFinished() {
      jobsFinishedLatch.countDown();
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  private static HTMLDocumentImpl parseHtml(final String html, final String urlStr, final UserAgentContext uac,
      final TestRendererContext rcontext) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    return (HTMLDocumentImpl) builder.parse(new InputSourceImpl(new StringReader(html), urlStr));
  }

  @Test
  @Timeout(5)
  void bodyOnloadCallsInlineScriptFunction() throws Exception {
    final String urlStr = "https://example.com/inline-body-onload.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = """
        <html>
          <body onload="f()">
            <script>
              function f() { window.status = 'from-inline-script'; }
            </script>
          </body>
        </html>
        """;

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for body onload");
    assertEquals("from-inline-script", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void bodyOnloadRunsWithoutAnyScriptTags() throws Exception {
    final String urlStr = "https://example.com/no-scripts.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = "<html><body onload=\"window.status = 'loaded'\">Hello</body></html>";

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for body onload without scripts");
    assertEquals("loaded", rcontext.lastStatus.get());
    assertEquals(1, uac.jsPermissionChecks.get(), "Permission should be checked exactly once");
  }

  @Test
  @Timeout(5)
  void bodyOnloadCallsExternalScriptFunction() throws Exception {
    final String urlStr = "https://example.com/external-body-onload.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true,
        "function extInit() { window.status = 'from-external-script'; }");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = """
        <html>
          <head><script src="app.js"></script></head>
          <body onload="extInit()"></body>
        </html>
        """;

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for external script body onload");
    assertEquals("from-external-script", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void bodyOnloadReceivesEventAndWindowThisAndSupportsTrailingComment() throws Exception {
    final String urlStr = "https://example.com/event-and-this.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = """
        <html>
          <body onload="handle(event, this) // trailing comment">
            <script>
              function handle(evt, ctx) {
                window.status = evt.type + '|' + (ctx === window);
              }
            </script>
          </body>
        </html>
        """;

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for body onload event");
    assertEquals("load|true", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void bodyOnloadHandlesUppercaseAttributeAndImplicitHtml() throws Exception {
    final String urlStr = "https://example.com/uppercase-implicit.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = "<head><title>t</title><BODY ONLOAD=\"window.status = 'upper'\">hi</BODY>";

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for uppercase BODY ONLOAD");
    assertEquals("upper", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void windowAndBodyOnloadReflectAndOverrideEachOther() throws Exception {
    final String urlStr = "https://example.com/reflect.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = """
        <html>
          <body onload="window.status = 'body-attr'">
            <script>
              var sameAttr = (document.body.onload === window.onload);
              window.onload = function() { window.status = 'win-prop|' + sameAttr; };
              var sameAfterWin = (document.body.onload === window.onload);
              document.body.onload = function() {
                window.status = 'body-prop|' + sameAttr + '|' + sameAfterWin + '|' + (document.body.onload === window.onload);
              };
            </script>
          </body>
        </html>
        """;

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for reflected onload");
    assertEquals("body-prop|true|true|true", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void windowOnloadNullOverridesBodyOnloadAttribute() throws Exception {
    final String urlStr = "https://example.com/null-override.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = """
        <html>
          <body onload="window.status = 'should-not-run'">
            <script>
              window.onload = null;
              window.addEventListener('load', function() {
                window.status = 'null-cleared|' + (document.body.onload === null);
              });
            </script>
          </body>
        </html>
        """;

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for load listener");
    assertEquals("null-cleared|true", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void dynamicSetAttributeAndRemoveAttributeControlOnload() throws Exception {
    final String urlStrSet = "https://example.com/dyn-set.html";
    final CountDownLatch setLatch = new CountDownLatch(1);
    final JsTestUserAgentContext setUac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext setRcontext = new TestRendererContext(setUac, urlStrSet, setLatch);
    final String htmlSet = """
        <html>
          <body>
            <script>
              function g() { window.status = 'dyn-set'; }
              document.body.setAttribute('onload', 'g()');
            </script>
          </body>
        </html>
        """;
    final HTMLDocumentImpl setDoc = parseHtml(htmlSet, urlStrSet, setUac, setRcontext);
    setDoc.finishModifications();
    assertTrue(setLatch.await(3, TimeUnit.SECONDS), "Timed out waiting for dynamic setAttribute onload");
    assertEquals("dyn-set", setRcontext.lastStatus.get());

    final String urlStrRemove = "https://example.com/dyn-remove.html";
    final CountDownLatch removeLatch = new CountDownLatch(1);
    final JsTestUserAgentContext removeUac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext removeRcontext = new TestRendererContext(removeUac, urlStrRemove, removeLatch);
    final String htmlRemove = """
        <html>
          <body onload="window.status = 'should-not-run'">
            <script>
              document.body.removeAttribute('onload');
              window.addEventListener('load', function() {
                window.status = 'removed|' + (window.onload === null);
              });
            </script>
          </body>
        </html>
        """;
    final HTMLDocumentImpl removeDoc = parseHtml(htmlRemove, urlStrRemove, removeUac, removeRcontext);
    removeDoc.finishModifications();
    assertTrue(removeLatch.await(3, TimeUnit.SECONDS), "Timed out waiting for load listener after removeAttribute");
    assertEquals("removed|true", removeRcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void syntaxErrorInBodyOnloadLogsGracefullyAndPreservesDomContentLoaded() throws Exception {
    final String urlStr = "https://example.com/syntax-error.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsTestUserAgentContext uac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final String html = """
        <html>
          <body onload="(((">
            <script>
              document.addEventListener('DOMContentLoaded', function() {
                window.status = 'dcl-fired';
              });
            </script>
          </body>
        </html>
        """;

    final HTMLDocumentImpl doc = parseHtml(html, urlStr, uac, rcontext);
    doc.finishModifications();

    assertTrue(rcontext.jobsFinishedLatch.await(3, TimeUnit.SECONDS), "jobsFinished should still complete");
    assertTrue(latch.await(3, TimeUnit.SECONDS), "DOMContentLoaded should still fire");
    assertEquals("dcl-fired", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void permissionAndScriptingGatingForBodyOnload() throws Exception {
    // 1. Scripting disabled: does not execute and does not query isRequestPermitted.
    final String disabledUrl = "https://example.com/disabled.html";
    final JsTestUserAgentContext disabledUac = new JsTestUserAgentContext(false, true, "");
    final TestRendererContext disabledRctx = new TestRendererContext(disabledUac, disabledUrl, null);
    final HTMLDocumentImpl disabledDoc = parseHtml(
        "<html><body onload=\"window.status = 'nope'\"></body></html>", disabledUrl, disabledUac, disabledRctx);
    disabledDoc.finishModifications();
    assertTrue(disabledRctx.jobsFinishedLatch.await(3, TimeUnit.SECONDS));
    assertFalse(disabledDoc.getWindow().hasPendingTasks());
    assertNull(disabledRctx.lastStatus.get());
    assertEquals(0, disabledUac.jsPermissionChecks.get());

    // 2. Scripting enabled, JS permission denied: does not execute.
    final String deniedUrl = "https://example.com/denied.html";
    final JsTestUserAgentContext deniedUac = new JsTestUserAgentContext(true, false, "");
    final TestRendererContext deniedRctx = new TestRendererContext(deniedUac, deniedUrl, null);
    final HTMLDocumentImpl deniedDoc = parseHtml(
        "<html><body onload=\"window.status = 'nope'\"></body></html>", deniedUrl, deniedUac, deniedRctx);
    deniedDoc.finishModifications();
    assertTrue(deniedRctx.jobsFinishedLatch.await(3, TimeUnit.SECONDS));
    assertFalse(deniedDoc.getWindow().hasPendingTasks());
    assertNull(deniedRctx.lastStatus.get());
    assertEquals(1, deniedUac.jsPermissionChecks.get());

    // 3. No onload handler and no window.onload: 0 permission checks.
    final String emptyUrl = "https://example.com/empty.html";
    final JsTestUserAgentContext emptyUac = new JsTestUserAgentContext(true, true, "");
    final TestRendererContext emptyRctx = new TestRendererContext(emptyUac, emptyUrl, null);
    final HTMLDocumentImpl emptyDoc = parseHtml("<html><body>plain</body></html>", emptyUrl, emptyUac, emptyRctx);
    emptyDoc.finishModifications();
    assertTrue(emptyRctx.jobsFinishedLatch.await(3, TimeUnit.SECONDS));
    assertEquals(0, emptyUac.jsPermissionChecks.get());
  }
}
