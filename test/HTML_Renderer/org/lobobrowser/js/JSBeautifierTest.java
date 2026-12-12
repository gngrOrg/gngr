package org.lobobrowser.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lobobrowser.main.PlatformInit;

class JSBeautifierTest {
  @Test
  void beautifiesMinifiedCode() {
    final String beautified = JSBeautifier.beautify("function f(){return 1;}");
    assertEquals("function f() {\n    return 1;\n}", beautified);
  }

  @Test
  void indentsNestedStatements() {
    final String beautified = JSBeautifier.beautify("if(x){y();}");
    assertEquals("if (x) {\n    y();\n}", beautified);
  }

  @Test
  void keepsStringsAndCommentsIntact() {
    final String beautified = JSBeautifier.beautify("var s=\"a;b\";// comment\nif(x){y();}");
    assertTrue(beautified.contains("\"a;b\""));
    assertTrue(beautified.contains("// comment"));
  }

  // ES6+ cases called out in the updated issue #63: multi-character
  // operators must stay single tokens instead of being split with spaces.

  @Test
  void keepsArrowFunctionOperatorIntact() {
    assertEquals("const f = (x) => x + 1;", JSBeautifier.beautify("const f=(x)=>x+1;"));
  }

  @Test
  void keepsOptionalChainingAndNullishOperatorsIntact() {
    final String beautified = JSBeautifier.beautify("a?.b?.[0]?.(1);a??b;x??=1;y&&=2;z||=3;");
    assertTrue(beautified.contains("a?.b?.[0]?.(1);"), beautified);
    assertTrue(beautified.contains("a ?? b;"), beautified);
    assertTrue(beautified.contains("x ??= 1;"), beautified);
    assertTrue(beautified.contains("y &&= 2;"), beautified);
    assertTrue(beautified.contains("z ||= 3;"), beautified);
  }

  @Test
  void keepsExponentOperatorsIntact() {
    final String beautified = JSBeautifier.beautify("2**3;p**=2;");
    assertTrue(beautified.contains("2 ** 3;"), beautified);
    assertTrue(beautified.contains("p **= 2;"), beautified);
  }

  @Test
  void doesNotMistakeTernaryForOptionalChaining() {
    // '?.' followed by a digit is '?' plus the number '.5', not chaining.
    assertTrue(JSBeautifier.beautify("var v=c?.5:0;").contains("c ? .5 : 0;"));
  }

  @Test
  void keepsTemplateLiteralsVerbatim() {
    final String source = "const s=`hello ${name}! a+b; if(x){y}`;";
    assertEquals("const s = `hello ${name}! a+b; if(x){y}`;", JSBeautifier.beautify(source));
  }

  @Test
  void apostropheInsideTemplateLiteralDoesNotStartString() {
    final String beautified = JSBeautifier.beautify("const s=`it's a test`;let y=1;");
    assertTrue(beautified.contains("`it's a test`"), beautified);
    assertTrue(beautified.contains("let y = 1;"), beautified);
  }

  @Test
  void keepsNestedTemplatesAndBracesInInterpolationsVerbatim() {
    final String beautified = JSBeautifier.beautify("const t=`a ${`b ${x}`} ${\"}\"} c`;");
    assertTrue(beautified.contains("`a ${`b ${x}`} ${\"}\"} c`"), beautified);
  }

  @Test
  void distinguishesRegexLiteralsFromDivision() {
    final String beautified = JSBeautifier.beautify("var r=/a+b[/]/;var q=x/y;");
    assertTrue(beautified.contains("/a+b[/]/"), beautified);
    assertTrue(beautified.contains("x / y;"), beautified);
  }

  @Test
  void preservesLineBreakAfterReturn() {
    // 'return\n1' returns undefined; joining the lines would change it.
    assertTrue(JSBeautifier.beautify("function f(){return\n1;}").contains("return\n    1;"));
  }

  @Test
  void preservesLineBreakBeforePrefixIncrement() {
    // 'a\n++b' is not 'a++ b'; the source line break must survive.
    assertEquals("x = a\n++b;", JSBeautifier.beautify("x=a\n++b;"));
  }

  @Test
  void formatsForLoopHeaderAndObjectLiteral() {
    assertEquals("for (let i = 0; i < 3; i++) {\n    y(i);\n}", JSBeautifier.beautify("for(let i=0;i<3;i++){y(i);}"));
    assertEquals("var o = {\n    a: 1,\n    b: 2\n};", JSBeautifier.beautify("var o={a:1,b:2};"));
  }

  @Test
  void formatsSwitchCases() {
    assertEquals("switch (x) {\n    case 1:\n        y();\n        break;\n    default:\n        z();\n}",
        JSBeautifier.beautify("switch(x){case 1:y();break;default:z();}"));
  }

  @Test
  void keepsSpreadDefaultParamsAndPrivateFieldsIntact() {
    final String beautified = JSBeautifier.beautify("function f(a=1,...r){return[a,...r];}");
    assertTrue(beautified.contains("a = 1"), beautified);
    assertTrue(beautified.contains("[a, ...r]"), beautified);
    final String cls = JSBeautifier.beautify("class A{#x=1;get(){return this.#x;}}");
    assertTrue(cls.contains("#x = 1"), cls);
    assertTrue(cls.contains("this.#x"), cls);
  }

  @Test
  void keepsElseCatchAndDoWhileOnClosingBraceLine() {
    assertTrue(JSBeautifier.beautify("if(x){y()}else{z()}").contains("} else {"));
    assertTrue(JSBeautifier.beautify("try{a()}catch(e){b()}finally{c()}").contains("} catch (e) {"));
    assertTrue(JSBeautifier.beautify("try{a()}catch(e){b()}finally{c()}").contains("} finally {"));
    assertTrue(JSBeautifier.beautify("do{y()}while(x);").contains("} while (x);"));
    assertEquals("if (x) y();", JSBeautifier.beautify("if(x)y();"));
  }

  @Test
  void toleratesIncompleteCode() {
    assertNotNull(JSBeautifier.beautify("var x = {"));
  }

  @Test
  void returnsNullForNullSource() {
    assertNull(JSBeautifier.beautify(null));
  }

  @Test
  @Tag("isolated")
  void beautifyIfDebugOnlyBeautifiesWhenDebugIsOn() {
    final PlatformInit platformInit = PlatformInit.getInstance();
    final boolean previous = platformInit.debugOn;
    final String source = "function f(){return 1;}";
    try {
      platformInit.debugOn = false;
      assertEquals(source, JSBeautifier.beautifyIfDebug(source));
      platformInit.debugOn = true;
      assertNotEquals(source, JSBeautifier.beautifyIfDebug(source));
    } finally {
      platformInit.debugOn = previous;
    }
  }
}
