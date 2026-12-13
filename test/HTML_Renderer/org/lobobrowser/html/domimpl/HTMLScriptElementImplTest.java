package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.w3c.dom.Document;
import org.w3c.dom.html.HTMLElement;

class HTMLScriptElementImplTest {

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

  private static final class ScriptTestUserAgentContext extends FakeUserAgentContext {
    private final String externalScriptText;

    ScriptTestUserAgentContext(final String externalScriptText) {
      super(true, false, false);
      this.externalScriptText = externalScriptText;
    }

    @Override
    public boolean isRequestPermitted(final Request request) {
      return request != null && request.kind == RequestKind.JavaScript;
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
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  @Test
  @Timeout(5)
  void inlineHtmlScriptPreservesXmlEntityStringsVerbatim() throws Exception {
    final String urlStr = "https://example.com/inline-html.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final ScriptTestUserAgentContext uac = new ScriptTestUserAgentContext("");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final String html = "<html><body><script>"
        + "function esc(c){switch(c){case \"'\":return \"&#039;\";case '\"':return \"&quot;\";"
        + "case \"<\":return \"&lt;\";case \">\":return \"&gt;\";case \"&\":return \"&amp;\";}}"
        + "window.status = esc(\"'\") + '|' + esc('\"') + '|' + esc('<') + '|' + esc('>') + '|' + esc('&');"
        + "</script></body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), urlStr));

    doc.finishModifications();
    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for inline HTML script");
    assertEquals("&#039;|&quot;|&lt;|&gt;|&amp;", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void externalScriptPreservesEntityStringsAndUtf8Characters() throws Exception {
    final String urlStr = "https://example.com/external-page.html";
    final String externalJs =
        "function esc(c){switch(c){case \"'\":return \"&#039;\";case '\"':return \"&quot;\";"
            + "case \"<\":return \"&lt;\";case \">\":return \"&gt;\";case \"&\":return \"&amp;\";}}"
            + "window.status = esc('\"') + '|' + esc('&') + '|—|£|€';";
    final CountDownLatch latch = new CountDownLatch(1);
    final ScriptTestUserAgentContext uac = new ScriptTestUserAgentContext(externalJs);
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader("<html><body><script src=\"app.js\"></script></body></html>"), urlStr));

    doc.finishModifications();
    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for external script");
    assertEquals("&quot;|&amp;|—|£|€", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void xmlInlineScriptDecodesEntitiesOnceOutsideCdataAndPreservesCdata() throws Exception {
    final String urlStr = "https://example.com/page.xhtml";
    final CountDownLatch latch = new CountDownLatch(1);
    final ScriptTestUserAgentContext uac = new ScriptTestUserAgentContext("");
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final String xhtml = "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><script>"
        + "var ok = (1 &lt; 2); "
        + "<![CDATA[var q = \"&quot;\"; if (ok) { window.status = q; }]]>"
        + "</script></body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(
        new InputSourceImpl(new StringReader(xhtml), urlStr), "application/xhtml+xml");
    doc.load();

    doc.finishModifications();
    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for XHTML inline script");
    assertEquals("&quot;", rcontext.lastStatus.get());
  }
}
