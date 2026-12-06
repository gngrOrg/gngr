package org.lobobrowser.html.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.security.CodeSource;
import java.security.cert.Certificate;
import java.util.Optional;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.w3c.dom.html.HTMLElement;

class WindowTest {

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

  @Test
  void contextFactoryConfiguresEcmascriptLanguageVersion() throws Exception {
    final String urlStr = "https://example.com/index.html";
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final HTMLDocumentImpl doc = createDocument(urlStr, uac);
    final Window window = doc.getWindow();

    final Context ctx = window.getContextFactory().enterContext();
    try {
      assertEquals(Context.VERSION_ECMASCRIPT, ctx.getLanguageVersion());
    } finally {
      Context.exit();
    }
  }

  @Test
  void modernEcmascriptBuiltinsAndSyntaxEvaluateInWindowScope() throws Exception {
    final String urlStr = "https://example.com/index.html";
    final URL url = new URL(urlStr);
    final CodeSource cs = new CodeSource(url, (Certificate[]) null);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final HTMLDocumentImpl doc = createDocument(urlStr, uac);
    final Window window = doc.getWindow();

    final Context ctx = Executor.createContext(url, uac, window.getContextFactory());
    try {
      final Scriptable scope = window.getWindowScope();
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "new Map([['a', 1]]).get('a') === 1", "map.js", 1, cs));
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "new Set([1, 1, 2]).size === 2", "set.js", 1, cs));
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "typeof Symbol === 'function'", "symbol.js", 1, cs));
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "typeof Promise === 'function'", "promise.js", 1, cs));
      assertEquals(Boolean.TRUE,
          ctx.evaluateString(scope, "Object.values({a: 1, b: 2}).length === 2", "obj_values.js", 1, cs));
      assertEquals(Boolean.TRUE,
          ctx.evaluateString(scope, "Object.entries({x: 9})[0][1] === 9", "obj_entries.js", 1, cs));
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "2 ** 10 === 1024", "exp.js", 1, cs));
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "typeof Proxy === 'function'", "proxy.js", 1, cs));
      assertEquals(Boolean.TRUE, ctx.evaluateString(scope, "typeof Reflect === 'object'", "reflect.js", 1, cs));
      assertTrue((Boolean) ctx.evaluateString(scope, "true", "sanity.js", 1, cs));
    } finally {
      Context.exit();
    }
  }

  @Test
  void singleScriptExercisesModernJsFeatures() throws Exception {
    final String urlStr = "https://example.com/index.html";
    final URL url = new URL(urlStr);
    final CodeSource cs = new CodeSource(url, (Certificate[]) null);
    final JsEnabledUserAgentContext uac = new JsEnabledUserAgentContext();
    final HTMLDocumentImpl doc = createDocument(urlStr, uac);
    final Window window = doc.getWindow();

    // Exercises modern ECMAScript syntax and built-ins supported by Rhino 1.9.2
    // under VERSION_ECMASCRIPT. Syntax not yet supported by Rhino 1.9.2's parser
    // (class, async/await, for...of, call spread, arrow/destructuring rest) is excluded.
    final String script = String.join("\n",
        "(function() {",
        "  function assert(cond, msg) {",
        "    if (!cond) { throw new Error('Assertion failed: ' + msg); }",
        "  }",
        "",
        "  // 1. let / const and block scoping",
        "  let a = 1;",
        "  const b = 2;",
        "  { let a = 10; assert(a === 10, 'block let'); }",
        "  assert(a + b === 3, 'outer let + const');",
        "",
        "  // 2. Arrow functions & default parameters",
        "  const addDefault = (x, y = 5) => x + y;",
        "  assert(addDefault(3) === 8 && addDefault(3, 4) === 7, 'arrow + defaults');",
        "",
        "  // 3. Function rest parameters",
        "  function sumRest(first, ...rest) {",
        "    return first + rest.reduce((acc, n) => acc + n, 0);",
        "  }",
        "  assert(sumRest(1, 2, 3, 4) === 10, 'function rest params');",
        "",
        "  // 4. Template literals & tagged template literals",
        "  const who = 'world';",
        "  assert(`hi ${who}` === 'hi world', 'template literal');",
        "  const tag = (strings, val) => strings[0] + val.toUpperCase();",
        "  assert(tag`a:${'ok'}` === 'a:OK', 'tagged template');",
        "",
        "  // 5. Array & object destructuring with defaults",
        "  const { x, y: z = 4 } = { x: 1 };",
        "  const [p, , q = 9] = [2, 3];",
        "  assert(x + z + p + q === 16, 'destructuring with defaults');",
        "",
        "  // 6. Array literal spread & object literal spread",
        "  const mid = [2, 3];",
        "  assert([1, ...mid, 4].join(',') === '1,2,3,4', 'array spread');",
        "  const merged = { a: 1, ...{ b: 2 } };",
        "  assert(merged.a + merged.b === 3, 'object spread');",
        "",
        "  // 7. Object shorthand, computed keys, shorthand methods & super",
        "  const dynKey = 'k1';",
        "  const val = 7;",
        "  const base = { f() { return 10; } };",
        "  const obj = {",
        "    __proto__: base,",
        "    val,",
        "    [dynKey]: 8,",
        "    m() { return this.val + this[dynKey]; },",
        "    f() { return super.f() + 5; }",
        "  };",
        "  assert(obj.m() === 15 && obj.f() === 15, 'object enhancements + super');",
        "",
        "  // 8. ES6 generators & yield*",
        "  function* gen() { yield 1; yield* [2, 3]; }",
        "  assert([...gen()].join(',') === '1,2,3', 'generators');",
        "",
        "  // 9. Exponentiation operators (**, **=)",
        "  let exp = 2;",
        "  exp **= 3;",
        "  assert(exp === 8 && (exp ** 2) === 64, 'exponentiation');",
        "",
        "  // 10. Optional chaining (?.), nullish coalescing (??), logical assignment",
        "  const nested = { inner: { answer: 42 } };",
        "  assert(nested?.inner?.answer === 42 && nested?.missing?.answer === undefined, 'optional chaining');",
        "  assert((null ?? 'fallback') === 'fallback' && (0 ?? 'fallback') === 0, 'nullish coalescing');",
        "  let l1 = null, l2 = 1, l3 = 0;",
        "  l1 ??= 5; l2 &&= 6; l3 ||= 7;",
        "  assert(l1 + l2 + l3 === 18, 'logical assignment');",
        "",
        "  // 11. BigInt literals & arithmetic",
        "  assert((100000000000000000000n + 1n) === 100000000000000000001n, 'BigInt');",
        "",
        "  // 12. Numeric separators, binary & octal literals",
        "  assert(1_000 + 0b1010 + 0o10 === 1018, 'numeric literals');",
        "",
        "  // 13. Optional catch binding",
        "  let caught = false;",
        "  try { throw new Error('boom'); } catch { caught = true; }",
        "  assert(caught, 'optional catch binding');",
        "",
        "  // 14. Modern RegExp flags (/s, /u, /y)",
        "  assert(/a.b/s.test('a\\nb') && /\\u{1F600}/u.test('\\uD83D\\uDE00') && /foo/y.sticky, 'regexp flags');",
        "",
        "  // 15. Symbol & custom Symbol.iterator protocol",
        "  const iter = {",
        "    [Symbol.iterator]() {",
        "      let i = 0;",
        "      return { next() { return i < 2 ? { value: ++i, done: false } : { done: true }; } };",
        "    }",
        "  };",
        "  assert(typeof Symbol === 'function' && [...iter].join(',') === '1,2', 'Symbol.iterator');",
        "",
        "  // 16. Collections: Map, Set (+ union), WeakMap, WeakSet",
        "  const m = new Map([['a', 1]]);",
        "  const s = new Set([1, 1, 2]);",
        "  const wk = {};",
        "  const wm = new WeakMap([[wk, 99]]);",
        "  const ws = new WeakSet([wk]);",
        "  assert(m.get('a') === 1 && s.size === 2 && s.union(new Set([2, 3])).size === 3, 'Map/Set');",
        "  assert(wm.get(wk) === 99 && ws.has(wk), 'WeakMap/WeakSet');",
        "",
        "  // 17. Proxy & Reflect",
        "  const proxy = new Proxy({ a: 3 }, { get(t, k, r) { return Reflect.get(t, k, r) * 2; } });",
        "  assert(proxy.a === 6, 'Proxy + Reflect');",
        "",
        "  // 18. Promise constructor",
        "  assert(new Promise((res) => res(1)) instanceof Promise, 'Promise constructor');",
        "",
        "  // 19. TypedArray / ArrayBuffer",
        "  const buf = new ArrayBuffer(4);",
        "  const u8 = new Uint8Array([1, 2, 3]);",
        "  assert(buf.byteLength === 4 && u8.reduce((acc, n) => acc + n, 0) === 6, 'TypedArray/ArrayBuffer');",
        "",
        "  // 20. Modern Object, Array & String methods",
        "  const proto = { inherited: 7 };",
        "  const child = Object.setPrototypeOf({}, proto);",
        "  assert(child.inherited === 7, 'Object.setPrototypeOf');",
        "  assert(Object.hasOwn({ a: 1 }, 'a'), 'Object.hasOwn');",
        "  assert(Object.fromEntries(Object.entries({ x: 9 })).x === 9, 'Object.entries/fromEntries');",
        "  assert(Object.values({ a: 1, b: 2 }).length === 2, 'Object.values');",
        "  assert(Object.assign({}, { a: 4 }).a === 4, 'Object.assign');",
        "  assert(Object.groupBy([1, 2, 3, 4], n => n % 2 ? 'odd' : 'even').odd.length === 2, 'Object.groupBy');",
        "  const unsorted = [3, 1, 2];",
        "  assert(unsorted.toSorted().join(',') === '1,2,3' && unsorted[0] === 3, 'Array.toSorted');",
        "  assert([1, [2, [3]]].flat(2).at(-1) === 3, 'Array.flat/at');",
        "  assert([1, 2, 3].includes(2) && [1, 2, 3].find(n => n > 1) === 2, 'Array.includes/find');",
        "  assert(Array.from('ab').join('') === 'ab', 'Array.from');",
        "  assert('hi'.padStart(4, '0') === '00hi' && 'a-b-c'.replaceAll('-', '_') === 'a_b_c', 'String padStart/replaceAll');",
        "  assert('abc'.includes('b') && 'abc'.at(-1) === 'c', 'String includes/at');",
        "",
        "  return 'ok';",
        "})()");

    final Context ctx = Executor.createContext(url, uac, window.getContextFactory());
    try {
      final Scriptable scope = window.getWindowScope();
      assertEquals("ok", ctx.evaluateString(scope, script, "modern_js.js", 1, cs));
    } finally {
      Context.exit();
    }
  }
}
