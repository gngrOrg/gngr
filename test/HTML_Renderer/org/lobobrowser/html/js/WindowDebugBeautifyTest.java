package org.lobobrowser.html.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.cert.Certificate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.security.LocalSecurityPolicy;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.Scriptable;
import org.w3c.dom.html.HTMLElement;

@Tag("isolated")
class WindowDebugBeautifyTest {

  private boolean originalDebugOn;

  @BeforeEach
  void saveDebugFlag() {
    originalDebugOn = PlatformInit.getInstance().debugOn;
  }

  @AfterEach
  void restoreDebugFlag() {
    PlatformInit.getInstance().debugOn = originalDebugOn;
  }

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

    TestRendererContext(final UserAgentContext uac, final String currentUrl) {
      this.uac = uac;
      this.currentUrl = currentUrl;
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

  private static HTMLDocumentImpl createDocument(final String url, final UserAgentContext uac) throws Exception {
    final TestRendererContext rcontext = new TestRendererContext(uac, url);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    return (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader("<html><body></body></html>"), url));
  }

  private static void deleteDirectoryIfExists(final Path dir) throws Exception {
    if (Files.exists(dir)) {
      try (var paths = Files.walk(dir)) {
        final List<Path> toDelete = paths.sorted((a, b) -> b.compareTo(a)).collect(Collectors.toList());
        for (final Path p : toDelete) {
          Files.deleteIfExists(p);
        }
      }
    }
  }

  @Test
  void debugModeBeautifiesExecutesAndDumpsAllCompilationPaths() throws Exception {
    final Path debugDir = LocalSecurityPolicy.STORE_DIRECTORY.toPath().resolve("debug-js");
    deleteDirectoryIfExists(debugDir);

    PlatformInit.getInstance().debugOn = true;
    final String urlStr = "https://example.com/debug-test.html";
    final URL url = new URL(urlStr);
    final CodeSource cs = new CodeSource(url, (Certificate[]) null);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final HTMLDocumentImpl doc = createDocument(urlStr, uac);
    final Window window = doc.getWindow();

    final Context ctx = Executor.createContext(url, uac, window.getContextFactory());
    try {
      final Scriptable scope = window.getWindowScope();

      // 1-line minified script throwing on the 3rd statement must report lineNumber() > 1
      final String minifiedThrow = "var x=1;var y=2;throw new Error('boom');";
      final JavaScriptException thrown = assertThrows(JavaScriptException.class,
          () -> ctx.evaluateString(scope, minifiedThrow, "https://example.com/throw.min.js", 1, cs));
      assertTrue(thrown.lineNumber() > 1, "Expected beautified line number > 1, got " + thrown.lineNumber());

      // eval() and new Function() and compileFunction() also route through compileImpl
      assertEquals(12.0, ctx.evaluateString(scope, "eval('var k=3;k*4');", "https://example.com/eval.min.js", 1, cs));
      assertEquals(20.0, ctx.evaluateString(scope, "(new Function('a','var b=10;return a+b;'))(10);",
          "https://example.com/newfn.min.js", 1, cs));
      final Function fn = ctx.compileFunction(scope, "function(){var a=1;return a+2;}", "BTN[id].onclick", 1, cs);
      assertEquals(3.0, fn.call(ctx, scope, scope, new Object[0]));
    } finally {
      Context.exit();
    }

    assertTrue(Files.isDirectory(debugDir), "Expected debug-js directory to be created");
    final List<Path> dumpedFiles;
    try (var stream = Files.list(debugDir)) {
      dumpedFiles = stream.filter(Files::isRegularFile).collect(Collectors.toList());
    }
    assertTrue(dumpedFiles.size() >= 4, "Expected at least 4 dumped debug JS files, got " + dumpedFiles.size());

    final Path throwDump = dumpedFiles.stream()
        .filter(p -> p.getFileName().toString().startsWith("https_example.com_throw.min.js-"))
        .findFirst()
        .orElseThrow();
    assertEquals(
        "var x = 1;\nvar y = 2;\nthrow new Error('boom');",
        Files.readString(throwDump, StandardCharsets.UTF_8));
  }

  @Test
  void nonDebugModeRunsOriginalSourceAndDoesNotCreateDumpFiles() throws Exception {
    final Path debugDir = LocalSecurityPolicy.STORE_DIRECTORY.toPath().resolve("debug-js");
    deleteDirectoryIfExists(debugDir);

    PlatformInit.getInstance().debugOn = false;
    final String urlStr = "https://example.com/nodebug-test.html";
    final URL url = new URL(urlStr);
    final CodeSource cs = new CodeSource(url, (Certificate[]) null);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final HTMLDocumentImpl doc = createDocument(urlStr, uac);
    final Window window = doc.getWindow();

    final Context ctx = Executor.createContext(url, uac, window.getContextFactory());
    try {
      final Scriptable scope = window.getWindowScope();
      final String minifiedThrow = "var x=1;var y=2;throw new Error('boom');";
      final JavaScriptException thrown = assertThrows(JavaScriptException.class,
          () -> ctx.evaluateString(scope, minifiedThrow, "https://example.com/nodebug.min.js", 1, cs));
      assertEquals(1, thrown.lineNumber());
    } finally {
      Context.exit();
    }

    assertTrue(!Files.exists(debugDir) || Files.list(debugDir).count() == 0,
        "Expected no debug-js files when debugOn is false");
  }
}
