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
