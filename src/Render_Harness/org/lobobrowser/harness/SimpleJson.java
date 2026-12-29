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

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal zero-dependency RFC 8259 JSON parser and serializer for Render Harness.
 */
public final class SimpleJson {

  private SimpleJson() {
  }

  public static Object parse(final String json) {
    if (json == null) {
      throw new IllegalArgumentException("JSON input must not be null at index 0");
    }
    final Parser parser = new Parser(json);
    final Object value = parser.parseValue();
    parser.skipWhitespace();
    if (!parser.isAtEnd()) {
      throw parser.error("Unexpected trailing character '" + parser.peek() + "'");
    }
    return value;
  }

  public static String toJson(final Object value) {
    final StringBuilder sb = new StringBuilder(128);
    writeValue(sb, value, false, 0);
    return sb.toString();
  }

  public static String toPrettyJson(final Object value) {
    final StringBuilder sb = new StringBuilder(256);
    writeValue(sb, value, true, 0);
    sb.append('\n');
    return sb.toString();
  }

  @SuppressWarnings("unchecked")
  public static Map<String, Object> asObject(final Object value) {
    if (value instanceof Map<?, ?>) {
      return (Map<String, Object>) value;
    }
    return null;
  }

  @SuppressWarnings("unchecked")
  public static List<Object> asArray(final Object value) {
    if (value instanceof List<?>) {
      return (List<Object>) value;
    }
    return null;
  }

  public static String asString(final Object value) {
    return value == null ? null : value.toString();
  }

  public static int asInt(final Object value, final int defaultVal) {
    if (value instanceof Number) {
      return ((Number) value).intValue();
    }
    if (value instanceof String) {
      try {
        return Integer.parseInt(((String) value).trim());
      } catch (final NumberFormatException ignored) {
      }
    }
    return defaultVal;
  }

  public static double asDouble(final Object value, final double defaultVal) {
    if (value instanceof Number) {
      return ((Number) value).doubleValue();
    }
    if (value instanceof String) {
      try {
        return Double.parseDouble(((String) value).trim());
      } catch (final NumberFormatException ignored) {
      }
    }
    return defaultVal;
  }

  public static boolean asBoolean(final Object value, final boolean defaultVal) {
    if (value instanceof Boolean) {
      return ((Boolean) value).booleanValue();
    }
    if (value instanceof String) {
      final String s = ((String) value).trim();
      if ("true".equalsIgnoreCase(s)) {
        return true;
      }
      if ("false".equalsIgnoreCase(s)) {
        return false;
      }
    }
    return defaultVal;
  }

  private static void writeValue(final StringBuilder sb, final Object value, final boolean pretty, final int depth) {
    if (value == null) {
      sb.append("null");
    } else if (value instanceof Boolean || value instanceof Number) {
      if (value instanceof Double && (!Double.isFinite((Double) value))) {
        sb.append("null");
      } else if (value instanceof Float && (!Float.isFinite((Float) value))) {
        sb.append("null");
      } else {
        sb.append(value);
      }
    } else if (value instanceof CharSequence) {
      writeString(sb, value.toString());
    } else if (value instanceof Map<?, ?>) {
      writeObject(sb, (Map<?, ?>) value, pretty, depth);
    } else if (value instanceof Iterable<?>) {
      writeArray(sb, (Iterable<?>) value, pretty, depth);
    } else {
      writeString(sb, value.toString());
    }
  }

  private static void writeObject(final StringBuilder sb, final Map<?, ?> map, final boolean pretty, final int depth) {
    sb.append('{');
    if (!map.isEmpty()) {
      boolean first = true;
      for (final Map.Entry<?, ?> entry : map.entrySet()) {
        if (!first) {
          sb.append(',');
        }
        first = false;
        if (pretty) {
          sb.append('\n');
          appendIndent(sb, depth + 1);
        }
        writeString(sb, String.valueOf(entry.getKey()));
        sb.append(pretty ? ": " : ":");
        writeValue(sb, entry.getValue(), pretty, depth + 1);
      }
      if (pretty) {
        sb.append('\n');
        appendIndent(sb, depth);
      }
    }
    sb.append('}');
  }

  private static void writeArray(final StringBuilder sb, final Iterable<?> list, final boolean pretty, final int depth) {
    sb.append('[');
    boolean first = true;
    boolean hasItems = false;
    for (final Object item : list) {
      hasItems = true;
      if (!first) {
        sb.append(',');
      }
      first = false;
      if (pretty) {
        sb.append('\n');
        appendIndent(sb, depth + 1);
      }
      writeValue(sb, item, pretty, depth + 1);
    }
    if (hasItems && pretty) {
      sb.append('\n');
      appendIndent(sb, depth);
    }
    sb.append(']');
  }

  private static void appendIndent(final StringBuilder sb, final int depth) {
    for (int i = 0; i < depth; i++) {
      sb.append("  ");
    }
  }

  private static void writeString(final StringBuilder sb, final String s) {
    sb.append('"');
    for (int i = 0; i < s.length(); i++) {
      final char c = s.charAt(i);
      switch (c) {
        case '"':
          sb.append("\\\"");
          break;
        case '\\':
          sb.append("\\\\");
          break;
        case '\b':
          sb.append("\\b");
          break;
        case '\f':
          sb.append("\\f");
          break;
        case '\n':
          sb.append("\\n");
          break;
        case '\r':
          sb.append("\\r");
          break;
        case '\t':
          sb.append("\\t");
          break;
        default:
          if (c < 0x20) {
            sb.append("\\u").append(HexFormat.of().toHexDigits(c));
          } else {
            sb.append(c);
          }
          break;
      }
    }
    sb.append('"');
  }

  private static final class Parser {
    private final String src;
    private final int len;
    private int pos = 0;

    Parser(final String src) {
      this.src = src;
      this.len = src.length();
    }

    boolean isAtEnd() {
      return pos >= len;
    }

    char peek() {
      return src.charAt(pos);
    }

    void skipWhitespace() {
      while (pos < len) {
        final char c = src.charAt(pos);
        if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
          pos++;
        } else {
          break;
        }
      }
    }

    IllegalArgumentException error(final String message) {
      return new IllegalArgumentException(message + " at index " + pos);
    }

    Object parseValue() {
      skipWhitespace();
      if (isAtEnd()) {
        throw error("Unexpected end of JSON input");
      }
      final char c = peek();
      switch (c) {
        case '{':
          return parseObject();
        case '[':
          return parseArray();
        case '"':
          return parseString();
        case 't':
          expectKeyword("true");
          return Boolean.TRUE;
        case 'f':
          expectKeyword("false");
          return Boolean.FALSE;
        case 'n':
          expectKeyword("null");
          return null;
        default:
          if (c == '-' || (c >= '0' && c <= '9')) {
            return parseNumber();
          }
          throw error("Unexpected character '" + c + "'");
      }
    }

    private void expectKeyword(final String kw) {
      if (src.regionMatches(pos, kw, 0, kw.length())) {
        pos += kw.length();
      } else {
        throw error("Expected '" + kw + "'");
      }
    }

    private Map<String, Object> parseObject() {
      pos++; // '{'
      final Map<String, Object> map = new LinkedHashMap<>();
      skipWhitespace();
      if (!isAtEnd() && peek() == '}') {
        pos++;
        return map;
      }
      for (;;) {
        skipWhitespace();
        if (isAtEnd() || peek() != '"') {
          throw error("Expected string key in object");
        }
        final String key = parseString();
        skipWhitespace();
        if (isAtEnd() || peek() != ':') {
          throw error("Expected ':' after object key");
        }
        pos++;
        final Object val = parseValue();
        map.put(key, val);
        skipWhitespace();
        if (isAtEnd()) {
          throw error("Unterminated object");
        }
        final char next = peek();
        if (next == '}') {
          pos++;
          return map;
        }
        if (next != ',') {
          throw error("Expected ',' or '}' in object, got '" + next + "'");
        }
        pos++;
      }
    }

    private List<Object> parseArray() {
      pos++; // '['
      final List<Object> list = new ArrayList<>();
      skipWhitespace();
      if (!isAtEnd() && peek() == ']') {
        pos++;
        return list;
      }
      for (;;) {
        list.add(parseValue());
        skipWhitespace();
        if (isAtEnd()) {
          throw error("Unterminated array");
        }
        final char next = peek();
        if (next == ']') {
          pos++;
          return list;
        }
        if (next != ',') {
          throw error("Expected ',' or ']' in array, got '" + next + "'");
        }
        pos++;
      }
    }

    private String parseString() {
      pos++; // '"'
      final StringBuilder sb = new StringBuilder();
      while (pos < len) {
        final char c = src.charAt(pos++);
        if (c == '"') {
          return sb.toString();
        }
        if (c < 0x20) {
          pos--;
          throw error("Unescaped control character in string");
        }
        if (c == '\\') {
          if (pos >= len) {
            throw error("Unterminated escape sequence");
          }
          final char esc = src.charAt(pos++);
          switch (esc) {
            case '"':
            case '\\':
            case '/':
              sb.append(esc);
              break;
            case 'b':
              sb.append('\b');
              break;
            case 'f':
              sb.append('\f');
              break;
            case 'n':
              sb.append('\n');
              break;
            case 'r':
              sb.append('\r');
              break;
            case 't':
              sb.append('\t');
              break;
            case 'u':
              if (pos + 4 > len) {
                throw error("Incomplete unicode escape");
              }
              final String hex = src.substring(pos, pos + 4);
              try {
                sb.append((char) Integer.parseInt(hex, 16));
              } catch (final NumberFormatException nfe) {
                throw error("Invalid unicode escape '\\u" + hex + "'");
              }
              pos += 4;
              break;
            default:
              pos--;
              throw error("Invalid escape '\\" + esc + "'");
          }
        } else {
          sb.append(c);
        }
      }
      throw error("Unterminated string literal");
    }

    private Number parseNumber() {
      final int start = pos;
      if (src.charAt(pos) == '-') {
        pos++;
      }
      if (pos >= len) {
        throw error("Invalid number");
      }
      if (src.charAt(pos) == '0') {
        pos++;
        if (pos < len && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
          throw error("Leading zeros not allowed in JSON number");
        }
      } else if (src.charAt(pos) >= '1' && src.charAt(pos) <= '9') {
        while (pos < len && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
          pos++;
        }
      } else {
        throw error("Invalid number");
      }

      boolean isFloat = false;
      if (pos < len && src.charAt(pos) == '.') {
        isFloat = true;
        pos++;
        if (pos >= len || src.charAt(pos) < '0' || src.charAt(pos) > '9') {
          throw error("Expected digit after decimal point");
        }
        while (pos < len && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
          pos++;
        }
      }
      if (pos < len && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
        isFloat = true;
        pos++;
        if (pos < len && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
          pos++;
        }
        if (pos >= len || src.charAt(pos) < '0' || src.charAt(pos) > '9') {
          throw error("Expected exponent digit");
        }
        while (pos < len && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
          pos++;
        }
      }

      final String numStr = src.substring(start, pos);
      try {
        if (isFloat) {
          return Double.valueOf(numStr);
        }
        return Long.valueOf(numStr);
      } catch (final NumberFormatException nfe) {
        return Double.valueOf(numStr);
      }
    }
  }
}
