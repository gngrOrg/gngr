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
package org.lobobrowser.request;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.IDN;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Immutable, thread-safe Public Suffix List matcher backed by a label-reversed
 * trie loaded from the bundled plain-text {@value #RESOURCE_NAME} resource.
 */
public final class PublicSuffixList {
  public static final String RESOURCE_NAME = "public_suffix_list.dat";

  private static final class TrieNode {
    Map<String, TrieNode> children;
    boolean rule;
    boolean exception;

    TrieNode getOrCreateChild(final String label) {
      if (children == null) {
        children = new HashMap<>(4);
      }
      return children.computeIfAbsent(label, k -> new TrieNode());
    }

    TrieNode getChild(final String label) {
      return children == null ? null : children.get(label);
    }
  }

  private static final class MatchResult {
    int bestRuleLen;
    int bestExceptionLen;
  }

  private final TrieNode root;
  private final int ruleCount;

  private PublicSuffixList(final TrieNode root, final int ruleCount) {
    this.root = root;
    this.ruleCount = ruleCount;
  }

  public static PublicSuffixList loadDefault() {
    try (final InputStream in = PublicSuffixList.class.getResourceAsStream(RESOURCE_NAME)) {
      if (in == null) {
        throw new IllegalStateException("Bundled Public Suffix List resource not found: " + RESOURCE_NAME);
      }
      final PublicSuffixList list = parse(in);
      if (list.ruleCount == 0) {
        throw new IllegalStateException("Bundled Public Suffix List resource is empty: " + RESOURCE_NAME);
      }
      return list;
    } catch (final IOException e) {
      throw new IllegalStateException("Failed to load bundled Public Suffix List resource: " + RESOURCE_NAME, e);
    }
  }

  public static PublicSuffixList parse(final InputStream in) throws IOException {
    try (final BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      return parse(reader);
    }
  }

  public static PublicSuffixList parse(final Reader reader) throws IOException {
    final TrieNode root = new TrieNode();
    int ruleCount = 0;
    try (final BufferedReader buffered = reader instanceof BufferedReader ? (BufferedReader) reader : new BufferedReader(reader)) {
      String line;
      while ((line = buffered.readLine()) != null) {
        final String trimmed = line.trim();
        if (trimmed.isEmpty() || trimmed.startsWith("//")) {
          continue;
        }
        final String token = firstWhitespaceToken(trimmed);
        final boolean isException = token.startsWith("!");
        final String body = isException ? token.substring(1) : token;
        if (body.isEmpty()) {
          continue;
        }
        final String[] rawLabels = body.split("\\.", -1);
        TrieNode current = root;
        for (int i = rawLabels.length - 1; i >= 0; i--) {
          final String rawLabel = rawLabels[i];
          final String normalized = "*".equals(rawLabel) ? "*" : normalizeLabel(rawLabel);
          current = current.getOrCreateChild(normalized);
        }
        if (isException) {
          current.exception = true;
        } else {
          current.rule = true;
        }
        ruleCount++;
      }
    }
    return new PublicSuffixList(root, ruleCount);
  }

  public boolean isPublicSuffix(final String domain) {
    final String[] labels = normalizeToLabels(domain);
    if (labels == null) {
      return false;
    }
    return labels.length <= matchSuffixLength(labels);
  }

  public String getRegistrableDomain(final String domain) {
    final String[] labels = normalizeToLabels(domain);
    if (labels == null) {
      return null;
    }
    final int suffixLen = matchSuffixLength(labels);
    if (labels.length <= suffixLen) {
      return null;
    }
    final int startIdx = labels.length - suffixLen - 1;
    final StringBuilder sb = new StringBuilder();
    for (int i = startIdx; i < labels.length; i++) {
      if (i > startIdx) {
        sb.append('.');
      }
      sb.append(labels[i]);
    }
    return sb.toString();
  }

  public int getRuleCount() {
    return ruleCount;
  }

  private int matchSuffixLength(final String[] labels) {
    final MatchResult result = new MatchResult();
    search(root, labels, labels.length - 1, 0, result);
    if (result.bestExceptionLen > 0) {
      return result.bestExceptionLen - 1;
    }
    if (result.bestRuleLen > 0) {
      return result.bestRuleLen;
    }
    // Implicit "*" rule when no explicit rule matches.
    return 1;
  }

  private static void search(
      final TrieNode node,
      final String[] labels,
      final int labelIdx,
      final int depth,
      final MatchResult result) {
    if (node.exception && (depth > result.bestExceptionLen)) {
      result.bestExceptionLen = depth;
    }
    if (node.rule && (depth > result.bestRuleLen)) {
      result.bestRuleLen = depth;
    }
    if (labelIdx < 0) {
      return;
    }
    final String label = labels[labelIdx];
    final TrieNode exactChild = node.getChild(label);
    if (exactChild != null) {
      search(exactChild, labels, labelIdx - 1, depth + 1, result);
    }
    if (!"*".equals(label)) {
      final TrieNode wildcardChild = node.getChild("*");
      if (wildcardChild != null) {
        search(wildcardChild, labels, labelIdx - 1, depth + 1, result);
      }
    }
  }

  private static String firstWhitespaceToken(final String trimmed) {
    for (int i = 0; i < trimmed.length(); i++) {
      if (Character.isWhitespace(trimmed.charAt(i))) {
        return trimmed.substring(0, i);
      }
    }
    return trimmed;
  }

  private static String normalizeLabel(final String label) {
    if (isAscii(label)) {
      return label.toLowerCase(Locale.ROOT);
    }
    return IDN.toASCII(label, IDN.ALLOW_UNASSIGNED).toLowerCase(Locale.ROOT);
  }

  private static String[] normalizeToLabels(final String domain) {
    if ((domain == null) || domain.isEmpty()) {
      return null;
    }
    String normalized = domain;
    if (normalized.endsWith(".")) {
      normalized = normalized.substring(0, normalized.length() - 1);
      if (normalized.isEmpty()) {
        return null;
      }
    }
    if (normalized.startsWith(".")) {
      return null;
    }
    if (isAscii(normalized)) {
      normalized = normalized.toLowerCase(Locale.ROOT);
    } else {
      try {
        normalized = IDN.toASCII(normalized, IDN.ALLOW_UNASSIGNED).toLowerCase(Locale.ROOT);
      } catch (final IllegalArgumentException e) {
        return null;
      }
      if (normalized.endsWith(".")) {
        normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.isEmpty()) {
          return null;
        }
      }
      if (normalized.startsWith(".")) {
        return null;
      }
    }
    final String[] labels = normalized.split("\\.", -1);
    for (final String label : labels) {
      if (label.isEmpty()) {
        return null;
      }
    }
    return labels;
  }

  private static boolean isAscii(final String s) {
    for (int i = 0; i < s.length(); i++) {
      if (s.charAt(i) >= 0x80) {
        return false;
      }
    }
    return true;
  }
}
