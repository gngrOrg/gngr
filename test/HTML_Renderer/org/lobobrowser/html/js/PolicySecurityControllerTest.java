package org.lobobrowser.html.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.security.CodeSource;
import java.security.Policy;
import java.security.cert.Certificate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Optional;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.lobobrowser.util.NotImplementedYetException;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Script;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.w3c.dom.html.HTMLElement;

class PolicySecurityControllerTest {

  private static final class JsEnabledUserAgentContext extends FakeUserAgentContext {
    JsEnabledUserAgentContext() {
      super(true, false, false);
    }

    @Override
    public boolean isRequestPermitted(final Request request) {
      return request != null && request.kind == RequestKind.JavaScript;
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

  private static HTMLDocumentImpl createDocument(final String url, final TestRendererContext rcontext) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(rcontext.getUserAgentContext(), rcontext);
    return (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader("<html><body></body></html>"), url));
  }

  @Test
  void evaluateStringThroughExecutorWorksWithPolicySecurityController() throws Exception {
    final String urlStr = "https://example.com/index.html";
    final URL url = new URL(urlStr);
    final CodeSource cs = new CodeSource(url, (Certificate[]) null);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, null);
    final HTMLDocumentImpl doc = createDocument(urlStr, rcontext);
    final Window window = doc.getWindow();

    final Context ctx = Executor.createContext(url, uac, window.getContextFactory());
    try {
      final Scriptable scope = window.getWindowScope();
      assertEquals(3.0, ctx.evaluateString(scope, "1 + 2", "t1.js", 1, cs));
      assertEquals(30.0,
          ctx.evaluateString(scope, "function add(a, b) { return a + b; } add(10, 20)", "t2.js", 1, cs));
      assertEquals(12.0, ctx.evaluateString(scope, "eval('3 * 4')", "t3.js", 1, cs));
      assertEquals(42.0, ctx.evaluateString(scope, "(new Function('x', 'return x * 2'))(21)", "t4.js", 1, cs));

      final Function compiledFn = ctx.compileFunction(scope, "function() { return true; }", "fn.js", 1, cs);
      assertTrue(Executor.executeFunction(scope, compiledFn, url, uac, window.getContextFactory()));
    } finally {
      Context.exit();
    }
  }

  @Test
  void callWithDomainScriptOverloadPreservesThisObj() throws Exception {
    final String urlStr = "https://example.com/index.html";
    final URL url = new URL(urlStr);
    final CodeSource cs = new CodeSource(url, (Certificate[]) null);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, null);
    final HTMLDocumentImpl doc = createDocument(urlStr, rcontext);
    final Window window = doc.getWindow();

    final Context ctx = window.getContextFactory().enterContext();
    try {
      final PolicySecurityController controller = new PolicySecurityController();
      ctx.setSecurityController(controller);
      final Scriptable scope = window.getWindowScope();
      final Scriptable customThis = ctx.newObject(scope);
      ScriptableObject.putProperty(customThis, "marker", "custom");

      final Script script = ctx.compileString("this.marker", "this_check.js", 1, cs);
      final Object result = controller.callWithDomain(cs, ctx, script, scope, customThis, new Object[0]);
      assertEquals("custom", result);
    } finally {
      Context.exit();
    }
  }

  @Test
  @Timeout(5)
  void windowEvalInScopeExecutesWithoutException() throws Exception {
    final String urlStr = "https://example.com/index.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final HTMLDocumentImpl doc = createDocument(urlStr, rcontext);

    doc.getWindow().evalInScope("window.status = 'ok:' + (20 + 22);");
    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for Window.evalInScope to execute");
    assertEquals("ok:42", rcontext.lastStatus.get());
  }

  @Test
  @Timeout(5)
  void inlineScriptElementExecutesOnFinishModifications() throws Exception {
    final String urlStr = "https://example.com/page.html";
    final CountDownLatch latch = new CountDownLatch(1);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final TestRendererContext rcontext = new TestRendererContext(uac, urlStr, latch);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(
            new StringReader("<html><body><script>window.status = 'script:' + (6 * 7);</script></body></html>"),
            urlStr));

    doc.finishModifications();
    assertTrue(latch.await(3, TimeUnit.SECONDS), "Timed out waiting for inline <script> to execute");
    assertEquals("script:42", rcontext.lastStatus.get());
  }

  @Test
  void getDynamicSecurityDomainRejectsNullAndReturnsCodeSource() throws Exception {
    final PolicySecurityController controller = new PolicySecurityController();
    assertThrows(NotImplementedYetException.class, () -> controller.getDynamicSecurityDomain(null));

    final CodeSource cs = new CodeSource(new URL("https://example.com/"), (Certificate[]) null);
    assertSame(cs, controller.getDynamicSecurityDomain(cs));
  }

  @Test
  void securityControllerImplSupportsScriptOverload() throws Exception {
    final URL url = new URL("https://example.com/index.html");
    final Policy emptyPolicy = new Policy() {};
    final SecurityControllerImpl controller = new SecurityControllerImpl(url, emptyPolicy);
    final Object domain = controller.getDynamicSecurityDomain(null);

    final Context ctx = Context.enter();
    try {
      ctx.setOptimizationLevel(-1);
      ctx.setSecurityController(controller);
      final Scriptable scope = ctx.initSafeStandardObjects();

      assertEquals(15.0, ctx.evaluateString(scope, "7 + 8", "sci.js", 1, domain));

      final Script script = ctx.compileString("'direct:' + (3 + 4)", "sci_direct.js", 1, domain);
      assertEquals("direct:7", controller.callWithDomain(null, ctx, script, scope, scope, new Object[0]));
      assertEquals("direct:7", controller.callWithDomain(domain, ctx, script, scope, scope, new Object[0]));
    } finally {
      Context.exit();
    }
  }
}
