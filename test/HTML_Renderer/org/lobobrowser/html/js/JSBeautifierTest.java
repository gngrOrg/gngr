package org.lobobrowser.html.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

class JSBeautifierTest {

  @Test
  void nullAndEmptyInputsPassThrough() {
    assertNull(JSBeautifier.beautify(null));
    assertEquals("", JSBeautifier.beautify(""));
  }

  @Test
  void formatsMinifiedFunctionsBlocksLoopsAndObjects() {
    final String minified =
        "var a=1,b=2;function sum(n){let t=0;for(let i=0;i<n;i++){if(i%2===0){t+=i;}else{t-=1;}}return t;}"
            + "const o={x:1,y:{z:2},empty:{}};";
    final String pretty = JSBeautifier.beautify(minified);

    assertEquals(
        "var a = 1, b = 2;\n"
            + "function sum(n) {\n"
            + "  let t = 0;\n"
            + "  for (let i = 0; i < n; i++) {\n"
            + "    if (i % 2 === 0) {\n"
            + "      t += i;\n"
            + "    } else {\n"
            + "      t -= 1;\n"
            + "    }\n"
            + "  }\n"
            + "  return t;\n"
            + "}\n"
            + "const o = {\n"
            + "  x: 1,\n"
            + "  y: {\n"
            + "    z: 2\n"
            + "  },\n"
            + "  empty: {}\n"
            + "};",
        pretty);
  }

  @Test
  void formatsSwitchCaseAndDefaultWithProperIndentation() {
    final String minified = "switch(x){case 1:a();break;case 2:{let y=1;b(y);break;}default:c();}";
    final String pretty = JSBeautifier.beautify(minified);

    assertEquals(
        "switch (x) {\n"
            + "  case 1:\n"
            + "    a();\n"
            + "    break;\n"
            + "  case 2:\n"
            + "    {\n"
            + "      let y = 1;\n"
            + "      b(y);\n"
            + "      break;\n"
            + "    }\n"
            + "  default:\n"
            + "    c();\n"
            + "}",
        pretty);
  }

  @Test
  void preservesTemplateLiteralsIncludingQuotesAndNestedExpressions() {
    final String src = "const s=`it's \"ok\" ${a+b} and ${`nested ${x?{k:1}:{k:2}}`} \\`escaped\\` \\${nope}`;";
    final String pretty = JSBeautifier.beautify(src);

    assertTrue(pretty.contains("`it's \"ok\" ${a + b} and ${"));
    assertTrue(pretty.contains("} \\`escaped\\` \\${nope}`"));
    assertFalse(pretty.contains("it 's"));
  }

  @Test
  void distinguishesRegexLiteralsFromDivisionAcrossContexts() {
    final String src =
        "function test(x,obj){const r=/a\\/[b/c]/gi;if(x)/foo/i.test('foo');const d=(x+1)/2;"
            + "const e=x++/2;const f=obj.return/2;const g=obj.in/2;return /bar/g;}";
    final String pretty = JSBeautifier.beautify(src);

    assertTrue(pretty.contains("const r = /a\\/[b/c]/gi;"));
    assertTrue(pretty.contains("/foo/i.test('foo');"));
    assertTrue(pretty.contains("(x + 1) / 2;"));
    assertTrue(pretty.contains("x++ / 2;"));
    assertTrue(pretty.contains("obj.return / 2;"));
    assertTrue(pretty.contains("obj.in / 2;"));
    assertTrue(pretty.contains("return /bar/g;"));
  }

  @Test
  void preservesAsiAndTokenSeparationHazards() {
    final String retNl = "function f(){return\n1;}";
    final String prettyRet = JSBeautifier.beautify(retNl);
    assertEquals("function f() {\n  return\n  1;\n}", prettyRet);

    final String plusMinus = "const x=a+ +b;const y=a- -b;const z=1 .toString();";
    final String prettyOps = JSBeautifier.beautify(plusMinus);
    assertTrue(prettyOps.contains("a + +b;"));
    assertTrue(prettyOps.contains("a - -b;"));
    assertTrue(prettyOps.contains("1 .toString();"));

    final String sci = "const a=1e-5+1e+5+1_000+0xFF+0b101+0o77+.5;";
    final String prettySci = JSBeautifier.beautify(sci);
    assertTrue(prettySci.contains("1e-5 + 1e+5 + 1_000 + 0xFF + 0b101 + 0o77 + .5;"));

    final String ternaryDot = "const t=flag?.5:1;";
    final String prettyTernary = JSBeautifier.beautify(ternaryDot);
    assertEquals("const t = flag ? .5 : 1;", prettyTernary);
  }

  @Test
  void preservesCommentsAndOptionalCatchAndIife() {
    final String src = "a();// tail\n/* block */\n(function(){try{throw 1;}catch{return 2;}})();";
    final String pretty = JSBeautifier.beautify(src);

    assertTrue(pretty.contains("a(); // tail\n/* block */\n(function() {"));
    assertTrue(pretty.contains("} catch {"));
    assertTrue(pretty.contains("})();"));
  }

  @Test
  void preservesTernaryDepthAcrossNestedBracesParensAndBrackets() {
    final String pretty = JSBeautifier.beautify("const x=a?{k:1,m:2}:{n:3,p:4};");
    assertEquals(
        "const x = a ? {\n"
            + "  k: 1,\n"
            + "  m: 2\n"
            + "} : {\n"
            + "  n: 3,\n"
            + "  p: 4\n"
            + "};",
        pretty);

    final String nested = JSBeautifier.beautify("const y=a?(b?1:2):[c?3:4];");
    assertEquals("const y = a ? (b ? 1 : 2) : [c ? 3 : 4];", nested);
  }

  @Test
  void keepsWhileInlineOnlyForDoBlocks() {
    final String doWhile = JSBeautifier.beautify("do{a();}while(x);");
    assertEquals("do {\n  a();\n} while (x);", doWhile);

    final String ifThenWhile = JSBeautifier.beautify("if(a){b();}while(c){d();}");
    assertEquals("if (a) {\n  b();\n}\nwhile (c) {\n  d();\n}", ifThenWhile);
  }

  @Test
  void keepsEs6BracedAndFourDigitUnicodeIdentifierEscapesIntact() {
    final String src = "const \\u{61}=1;const a\\u{62}c=2;const \\u0063=3;return \\u{61}+a\\u{62}c+\\u0063;";
    final String pretty = JSBeautifier.beautify(src);
    assertEquals(
        "const \\u{61} = 1;\n"
            + "const a\\u{62}c = 2;\n"
            + "const \\u0063 = 3;\n"
            + "return \\u{61} + a\\u{62}c + \\u0063;",
        pretty);
  }

  @Test
  void preservesHtmlStyleSingleLineCommentsWithoutBreakingOperators() {
    final String classicWrapped =
        "<!--\n    try {\n        if (a) {\n            b=\"ok\";\n        }\n    } catch(err) {}\n//-->";
    assertEquals(
        "<!--\n"
            + "try {\n"
            + "  if (a) {\n"
            + "    b = \"ok\";\n"
            + "  }\n"
            + "} catch (err) {}\n"
            + "//-->",
        JSBeautifier.beautify(classicWrapped));

    final String openWithTextAndTrailing = "<!-- don't break { ;\nvar a=1;<!-- note ' { ;\nvar b=2;";
    assertEquals(
        "<!-- don't break { ;\n"
            + "var a = 1; <!-- note ' { ;\n"
            + "var b = 2;",
        JSBeautifier.beautify(openWithTextAndTrailing));

    final String closeAtLineStarts = "--> top ' { ;\nvar x=1;\n--> next ' { ;\n  --> indented ' { ;\nvar y=2;";
    assertEquals(
        "--> top ' { ;\n"
            + "var x = 1;\n"
            + "--> next ' { ;\n"
            + "--> indented ' { ;\n"
            + "var y = 2;",
        JSBeautifier.beautify(closeAtLineStarts));

    final String decrementGreaterThan = "while(n-->0){sum+=n;}";
    assertEquals(
        "while (n-- > 0) {\n"
            + "  sum += n;\n"
            + "}",
        JSBeautifier.beautify(decrementGreaterThan));

    final String lessThanNotDecrement = "if(a< !--b){x();}";
    assertEquals(
        "if (a < !--b) {\n"
            + "  x();\n"
            + "}",
        JSBeautifier.beautify(lessThanNotDecrement));

    final String stringsRegexesAndRegexAfterComment =
        "<!--\n/foo/.test('foo');const s=\"<!-- -->\";const r=/<!--|-->/;";
    assertEquals(
        "<!--\n"
            + "/foo/.test('foo');\n"
            + "const s = \"<!-- -->\";\n"
            + "const r = /<!--|-->/;",
        JSBeautifier.beautify(stringsRegexesAndRegexAfterComment));
  }

  private static Stream<String> rhinoEquivalenceSnippets() {
    return Stream.of(
        // Arithmetic, loops, conditionals, ASI return
        "(function(){var a=1,b=2;function f(x){if(x>2){return x*3;}else{return x+1;}}function g(){return\n99;}return f(a+b)+(g()===undefined?10:0);})()",
        // Regular function default+rest params, arrow function default params, destructuring, spread
        "(function(){function f(a=1,...b){return [a,...b];}const add=(x=2,y=3)=>x+y;const {x,y:z}={x:4,y:5};const [p,,q]=[7,8,9];return [...f(10,20,30),add(),x,z,p,q].join(',');})()",
        // Template literals, nested objects/templates, escapes
        "(function(){const name='gngr';const fn=x=>({k:x*2});const s=`it's ${name}:${`n=${fn(3).k}`}:\\${lit}`;return s;})()",
        // Optional chaining, ternary with .5, nullish coalescing, logical assignment, exponentiation
        "(function(){const o={a:{b:[x=>x+1]}};const v1=o?.a?.b?.[0]?.(5)??0;const v2=o?.missing?.b??42;let x=null;x??=7;const t=true?.5:1;return v1+v2+x+(2**3)+t;})()",
        // Generators
        "(function(){function* inner(){yield 2;yield 3;}function* gen(){yield 1;yield* inner();}const g=gen();return [g.next().value,g.next().value,g.next().value].join('-');})()",
        // Optional catch binding, switch/case/default
        "(function(){let out='';for(let i=0;i<3;i++){switch(i){case 0:out+='a';break;case 1:{out+='b';break;}default:try{throw new Error('x');}catch{out+='c';}}}return out;})()",
        // Regex literals vs division, keyword properties, postfix ++/--
        "(function(){const obj={'return':10,'in':4};let n=6;const a=n++/2;const b=obj.return/2;const c=obj.in/2;const r=/foo\\/bar/i.test('FOO/BAR');return [a,b,c,n,r].join(':');})()",
        // Numeric formats, unary + + / - -, 1 .toString(), comments
        "(function(){const a=5,b=-3;return (a- -b)+(1e-2*100)+(0x10+0b10+0o10)+Number(1 .toString())+/*c*/(1,2);})()",
        // Object methods, getters/setters, computed property keys, shorthand
        "(function(){const k='dyn';const o={[k]:7,a:3,m(x){return this.a+x;},get v(){return this[k];}};return o.m(o.v);})()",
        // IIFE & callback block inside call args
        "(function(){return [1,2,3].map(function(n){return n*n;}).reduce(function(acc,n){return acc+n;},0);})()",
        // Ternary with object literals, do-while vs if-while, and Unicode identifier escapes
        "(function(){const x=true?{k:1,m:2}:{n:3,p:4};let i=0;do{i+=x.k;}while(i<2);if(i>0){i++;}while(i<4){i++;}const \\u{61}=10;const \\u0062=5;return x.m+i+\\u{61}+\\u0062;})()",
        // HTML-style single-line comments vs '-->' / '< !--' operators
        "<!-- don't break { ;\n(function(){let out=0;try{let n=3;while(n-->0){out+=n;}let a=1,b=2;if(a< !--b){out+=10;}}catch(e){}out+=1;<!-- inline comment ' { ;\n  --> line-start close ' { ;\nreturn out;})();\n//-->"
    );
  }

  @ParameterizedTest
  @MethodSource("rhinoEquivalenceSnippets")
  void beautifiedCodeProducesIdenticalResultsInRhinoAndBecomesMultiline(final String original) {
    final String beautified = JSBeautifier.beautify(original);
    assertTrue(beautified.contains("\n"), "Expected beautified code to be multiline:\n" + beautified);

    final Context cx = Context.enter();
    try {
      cx.setLanguageVersion(Context.VERSION_ECMASCRIPT);
      cx.setOptimizationLevel(-1);
      final Scriptable scope1 = cx.initSafeStandardObjects();
      final Scriptable scope2 = cx.initSafeStandardObjects();

      final Object expected = cx.evaluateString(scope1, original, "orig.js", 1, null);
      final Object actual = cx.evaluateString(scope2, beautified, "pretty.js", 1, null);
      assertEquals(Context.toString(expected), Context.toString(actual));
    } finally {
      Context.exit();
    }
  }
}
