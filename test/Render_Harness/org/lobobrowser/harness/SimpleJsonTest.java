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

package org.lobobrowser.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SimpleJsonTest {

  @Test
  void parsesObjectsArraysPrimitivesAndEscapes() {
    final String input = "{"
        + "\"name\": \"css21\\n\\t\\\"quote\\\"\\\\slash\\/\\u0041\","
        + "\"count\": 42,"
        + "\"neg\": -7,"
        + "\"ratio\": 1.25,"
        + "\"exp\": -2.5e2,"
        + "\"ok\": true,"
        + "\"bad\": false,"
        + "\"empty\": null,"
        + "\"items\": [1, \"two\", {\"nested\": []}, true]"
        + "}";

    final Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(input));
    assertEquals("css21\n\t\"quote\"\\slash/A", SimpleJson.asString(root.get("name")));
    assertEquals(42, SimpleJson.asInt(root.get("count"), 0));
    assertEquals(-7, SimpleJson.asInt(root.get("neg"), 0));
    assertEquals(1.25, SimpleJson.asDouble(root.get("ratio"), 0.0), 1e-9);
    assertEquals(-250.0, SimpleJson.asDouble(root.get("exp"), 0.0), 1e-9);
    assertTrue(SimpleJson.asBoolean(root.get("ok"), false));
    assertEquals(false, SimpleJson.asBoolean(root.get("bad"), true));
    assertNull(root.get("empty"));

    final List<Object> items = SimpleJson.asArray(root.get("items"));
    assertEquals(4, items.size());
    assertEquals(1, SimpleJson.asInt(items.get(0), 0));
    assertEquals("two", SimpleJson.asString(items.get(1)));
    assertEquals(0, SimpleJson.asArray(SimpleJson.asObject(items.get(2)).get("nested")).size());
    assertEquals(true, SimpleJson.asBoolean(items.get(3), false));
  }

  @Test
  void rejectsMalformedJsonWithIndex() {
    final IllegalArgumentException trailing = assertThrows(
        IllegalArgumentException.class, () -> SimpleJson.parse("{\"a\":1} extra"));
    assertTrue(trailing.getMessage().contains("index"));

    assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse("{\"a\": 01}"));
    assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse("[1, 2"));
    assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse("{\"a\": \"\\u12\"}"));
    assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse("{\"a\": \"line\nbreak\"}"));
  }

  @Test
  void roundTripsCompactAndPrettySerialization() {
    final Map<String, Object> root = new LinkedHashMap<>();
    root.put("id", "a\"b\\c\n");
    root.put("pass", Boolean.TRUE);
    root.put("diffPixels", 0);
    root.put("tags", List.of("css21", "z-index"));
    root.put("nullable", null);

    final Object compactParsed = SimpleJson.parse(SimpleJson.toJson(root));
    final Object prettyParsed = SimpleJson.parse(SimpleJson.toPrettyJson(root));
    assertEquals("a\"b\\c\n", SimpleJson.asString(SimpleJson.asObject(compactParsed).get("id")));
    assertEquals("a\"b\\c\n", SimpleJson.asString(SimpleJson.asObject(prettyParsed).get("id")));
    assertEquals(List.of("css21", "z-index"),
        SimpleJson.asArray(SimpleJson.asObject(prettyParsed).get("tags")));
  }
}
