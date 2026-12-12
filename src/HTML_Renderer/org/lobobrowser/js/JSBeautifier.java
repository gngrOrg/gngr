package org.lobobrowser.js;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.CodeSource;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.main.PlatformInit;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.SecurityController;

/**
 * Beautifies Javascript source code when the browser is running with the
 * {@code -debug} switch, so that stack traces are easier to analyse.
 */
public final class JSBeautifier {
  private static final Logger logger = Logger.getLogger(JSBeautifier.class.getName());
  private static final String BEAUTIFY_RESOURCE = "beautify.js";

  private static Function beautifyFunction;
  private static Scriptable beautifyScope;

  private JSBeautifier() {
  }

  /**
   * Returns the beautified source when debugging is enabled, and the source
   * unchanged otherwise.
   */
  public static String beautifyIfDebug(final String source) {
    if ((source == null) || !PlatformInit.getInstance().debugOn) {
      return source;
    }
    return beautify(source);
  }

  public static synchronized String beautify(final String source) {
    if (source == null) {
      return null;
    }
    final Context current = Context.getCurrentContext();
    final boolean ownContext = current == null;
    final Context cx = ownContext ? new ContextFactory().enterContext() : current;
    try {
      if (beautifyFunction == null) {
        init(cx);
      }
      final Object result = beautifyFunction.call(cx, beautifyScope, beautifyScope, new Object[] { source });
      return Context.toString(result);
    } catch (final Exception | LinkageError err) {
      logger.log(Level.WARNING, "Unable to beautify Javascript code; using the original source", err);
      return source;
    } finally {
      if (ownContext) {
        Context.exit();
      }
    }
  }

  private static void init(final Context cx) throws IOException {
    if (!cx.isSealed()) {
      cx.setOptimizationLevel(-1);
    }
    final Scriptable scope = cx.initStandardObjects();
    try (InputStream in = JSBeautifier.class.getResourceAsStream(BEAUTIFY_RESOURCE)) {
      if (in == null) {
        throw new IOException("Missing resource: " + BEAUTIFY_RESOURCE);
      }
      final CodeSource codeSource = JSBeautifier.class.getProtectionDomain().getCodeSource();
      final Object securityDomain = SecurityController.getStaticSecurityDomainClass() == null ? null : codeSource;
      cx.evaluateReader(scope, new InputStreamReader(in, StandardCharsets.UTF_8), BEAUTIFY_RESOURCE, 1, securityDomain);
    }
    final Object fn = scope.get("js_beautify", scope);
    if (!(fn instanceof Function)) {
      throw new IllegalStateException("js_beautify is not defined by " + BEAUTIFY_RESOURCE);
    }
    beautifyScope = scope;
    beautifyFunction = (Function) fn;
  }
}
