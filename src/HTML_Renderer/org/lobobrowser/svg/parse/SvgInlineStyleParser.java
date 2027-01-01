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

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;

/**
 * Lightweight parser for SVG inline {@code style="..."} attribute
 * declarations.
 */
public final class SvgInlineStyleParser {

  private SvgInlineStyleParser() {
  }

  /**
   * Parses semicolon-delimited CSS declarations into an unmodifiable map of
   * lowercased property names to trimmed values. Strips comments outside quotes,
   * respects quoted strings and parentheses when splitting, and preserves
   * {@code !important} precedence.
   */
  public static Map<String, String> parse(final @Nullable String styleAttr) {
    if (styleAttr == null) {
      return Map.of();
    }
    final String stripped = stripComments(styleAttr);
    if (stripped.isEmpty()) {
      return Map.of();
    }

    final Map<String, String> declarations = new LinkedHashMap<>();
    final Set<String> importantProps = new HashSet<>();

    final int len = stripped.length();
    int start = 0;
    int parenDepth = 0;
    char quote = 0;
    boolean escaped = false;

    for (int i = 0; i <= len; i++) {
      final boolean atEnd = i == len;
      final char ch = atEnd ? ';' : stripped.charAt(i);
      if (!atEnd) {
        if (escaped) {
          escaped = false;
          continue;
        }
        if (ch == '\\' && quote != 0) {
          escaped = true;
          continue;
        }
        if (quote != 0) {
          if (ch == quote) {
            quote = 0;
          }
          continue;
        }
        if (ch == '\'' || ch == '"') {
          quote = ch;
          continue;
        }
        if (ch == '(') {
          parenDepth++;
          continue;
        }
        if (ch == ')' && parenDepth > 0) {
          parenDepth--;
          continue;
        }
      }

      if (atEnd || (ch == ';' && parenDepth == 0)) {
        processDeclaration(stripped.substring(start, i), declarations, importantProps);
        start = i + 1;
      }
    }

    return declarations.isEmpty() ? Map.of() : Collections.unmodifiableMap(declarations);
  }

  private static void processDeclaration(
      final String rawDecl,
      final Map<String, String> declarations,
      final Set<String> importantProps) {
    final int colon = rawDecl.indexOf(':');
    if (colon <= 0) {
      return;
    }
    final String name = rawDecl.substring(0, colon).trim().toLowerCase(Locale.ROOT);
    if (name.isEmpty()) {
      return;
    }
    String value = rawDecl.substring(colon + 1).trim();
    if (value.isEmpty()) {
      return;
    }

    final boolean important = isImportant(value);
    if (important) {
      value = stripImportant(value);
      if (value.isEmpty()) {
        return;
      }
      importantProps.add(name);
      declarations.put(name, value);
    } else if (!importantProps.contains(name)) {
      declarations.put(name, value);
    }
  }

  private static boolean isImportant(final String value) {
    final int bang = findTrailingImportantBang(value);
    return bang >= 0;
  }

  private static String stripImportant(final String value) {
    final int bang = findTrailingImportantBang(value);
    return bang >= 0 ? value.substring(0, bang).trim() : value;
  }

  private static int findTrailingImportantBang(final String value) {
    final String lower = value.toLowerCase(Locale.ROOT);
    if (!lower.endsWith("important")) {
      return -1;
    }
    int idx = lower.length() - "important".length() - 1;
    while (idx >= 0 && SvgNumberScanner.isSvgWhitespace(lower.charAt(idx))) {
      idx--;
    }
    if (idx >= 0 && lower.charAt(idx) == '!') {
      return idx;
    }
    return -1;
  }

  private static String stripComments(final String input) {
    final int len = input.length();
    if (input.indexOf("/*") < 0) {
      return input;
    }
    final StringBuilder sb = new StringBuilder(len);
    char quote = 0;
    boolean escaped = false;
    int i = 0;
    while (i < len) {
      final char ch = input.charAt(i);
      if (escaped) {
        sb.append(ch);
        escaped = false;
        i++;
        continue;
      }
      if (quote != 0) {
        sb.append(ch);
        if (ch == '\\') {
          escaped = true;
        } else if (ch == quote) {
          quote = 0;
        }
        i++;
        continue;
      }
      if (ch == '\'' || ch == '"') {
        quote = ch;
        sb.append(ch);
        i++;
        continue;
      }
      if (ch == '/' && i + 1 < len && input.charAt(i + 1) == '*') {
        final int end = input.indexOf("*/", i + 2);
        if (end < 0) {
          break;
        }
        i = end + 2;
        continue;
      }
      sb.append(ch);
      i++;
    }
    return sb.toString();
  }
}
