/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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
package org.lobobrowser.svg.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class SvgInlineStyleParserTest {

  @Test
  void parsesDeclarationsCommentsQuotesAndParens() {
    final Map<String, String> parsed = SvgInlineStyleParser.parse("""
        /* leading comment */
        Fill: rgb(10, 20, 30);
        font-family: "Foo;Bar:Baz", sans-serif;
        stroke: url(#a;b) /* mid */ red;
        empty:;
        :novalue;
        no-colon;
        """);
    assertEquals("rgb(10, 20, 30)", parsed.get("fill"));
    assertEquals("\"Foo;Bar:Baz\", sans-serif", parsed.get("font-family"));
    assertEquals("url(#a;b)  red", parsed.get("stroke"));
    assertEquals(3, parsed.size());
    assertThrows(UnsupportedOperationException.class, () -> parsed.put("a", "b"));
  }

  @Test
  void respectsImportantPrecedence() {
    final Map<String, String> parsed = SvgInlineStyleParser.parse(
        "fill: red !important; fill: blue; stroke: green !IMPORTANT; stroke: black ! important;");
    assertEquals("red", parsed.get("fill"));
    assertEquals("black", parsed.get("stroke"));
  }

  @Test
  void returnsEmptyMapForNullBlankOrCommentOnly() {
    assertTrue(SvgInlineStyleParser.parse(null).isEmpty());
    assertTrue(SvgInlineStyleParser.parse("   ").isEmpty());
    assertTrue(SvgInlineStyleParser.parse("/* comment only */").isEmpty());
  }
}
