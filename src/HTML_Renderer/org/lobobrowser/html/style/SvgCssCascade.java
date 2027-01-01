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
package org.lobobrowser.html.style;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import cz.vutbr.web.css.CombinedSelector;
import cz.vutbr.web.css.CombinedSelector.Specificity;
import cz.vutbr.web.css.CombinedSelector.Specificity.Level;
import cz.vutbr.web.css.CustomProperties;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.ElementMatcher;
import cz.vutbr.web.css.MatchCondition;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.Selector;
import cz.vutbr.web.css.Selector.Combinator;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;
import cz.vutbr.web.domassign.AnalyzerUtil;

/**
 * Resolves raw stylesheet and inline-style CSS declarations for SVG
 * presentation properties that jStyleParser retains in {@link RuleSet}s without
 * built-in {@code CSSProperty} enums.
 */
public final class SvgCssCascade {

  public static final Set<String> SVG_PROPERTIES = Set.of(
      "fill", "fill-opacity", "fill-rule",
      "stroke", "stroke-width", "stroke-opacity",
      "stroke-linecap", "stroke-linejoin", "stroke-miterlimit",
      "stroke-dasharray", "stroke-dashoffset",
      "stop-color", "stop-opacity",
      "clip-path", "clip-rule",
      "mask", "mask-type",
      "filter", "flood-color", "flood-opacity",
      "text-anchor", "dominant-baseline",
      "pointer-events");

  private record Candidate(
      boolean important,
      boolean inlineRule,
      int layerOrder,
      Specificity specificity,
      int sourceOrder,
      int declIndex,
      String value) {

    boolean beats(final Candidate other) {
      if (this.important != other.important) {
        return this.important;
      }
      if (this.inlineRule != other.inlineRule) {
        return this.inlineRule;
      }
      if (this.layerOrder != other.layerOrder) {
        final boolean thisUnlayered = this.layerOrder == 0;
        final boolean otherUnlayered = other.layerOrder == 0;
        if (this.important) {
          if (thisUnlayered != otherUnlayered) {
            return otherUnlayered;
          }
          return this.layerOrder < other.layerOrder;
        }
        if (thisUnlayered != otherUnlayered) {
          return thisUnlayered;
        }
        return this.layerOrder > other.layerOrder;
      }
      final int specCmp = this.specificity.compareTo(other.specificity);
      if (specCmp != 0) {
        return specCmp > 0;
      }
      if (this.sourceOrder != other.sourceOrder) {
        return this.sourceOrder > other.sourceOrder;
      }
      return this.declIndex > other.declIndex;
    }
  }

  private SvgCssCascade() {
  }

  /**
   * Computes winning SVG presentation property declarations for
   * {@code element} from {@code rules}, substituting CSS custom properties when
   * present.
   */
  public static Map<String, String> compute(
      final Element element,
      final OrderedRule @Nullable [] rules,
      final ElementMatcher matcher,
      final MatchCondition condition,
      final @Nullable CustomProperties customProperties) {
    if (rules == null || rules.length == 0 || !hasAnySvgDeclaration(rules)) {
      return Map.of();
    }

    final Map<String, Candidate> winners = new HashMap<>();

    for (final OrderedRule orderedRule : rules) {
      final RuleSet rule = orderedRule.getRule();
      final List<Declaration> svgDecls = extractSvgDeclarations(rule);
      if (svgDecls.isEmpty()) {
        continue;
      }

      final Specificity bestSpec = findBestMatchingSpecificity(rule, element, matcher, condition);
      if (bestSpec == null) {
        continue;
      }

      final List<Declaration> resolvedDecls = (customProperties != null && !customProperties.isEmpty())
          ? AnalyzerUtil.substituteVars(svgDecls, customProperties)
          : svgDecls;
      final boolean isInline = bestSpec.get(Level.A) > 0;
      final int layerOrder = orderedRule.getLayerOrder();
      final int sourceOrder = orderedRule.getOrder();

      for (int i = 0; i < resolvedDecls.size(); i++) {
        final Declaration decl = resolvedDecls.get(i);
        final String prop = decl.getProperty().toLowerCase(Locale.ROOT);
        if (!SVG_PROPERTIES.contains(prop)) {
          continue;
        }
        final String value = formatDeclaration(decl);
        if (value.isEmpty()) {
          continue;
        }
        final Candidate candidate = new Candidate(
            decl.isImportant(), isInline, layerOrder, bestSpec, sourceOrder, i, value);
        final Candidate current = winners.get(prop);
        if (current == null || candidate.beats(current)) {
          winners.put(prop, candidate);
        }
      }
    }

    if (winners.isEmpty()) {
      return Map.of();
    }
    final Map<String, String> result = new LinkedHashMap<>(winners.size());
    for (final Map.Entry<String, Candidate> entry : winners.entrySet()) {
      result.put(entry.getKey(), entry.getValue().value());
    }
    return Collections.unmodifiableMap(result);
  }

  private static boolean hasAnySvgDeclaration(final OrderedRule[] rules) {
    for (final OrderedRule or : rules) {
      for (final Declaration decl : or.getRule()) {
        final String prop = decl.getProperty();
        if (prop != null && SVG_PROPERTIES.contains(prop.toLowerCase(Locale.ROOT))) {
          return true;
        }
      }
    }
    return false;
  }

  private static List<Declaration> extractSvgDeclarations(final RuleSet rule) {
    List<Declaration> list = null;
    for (final Declaration decl : rule) {
      final String prop = decl.getProperty();
      if (prop != null && SVG_PROPERTIES.contains(prop.toLowerCase(Locale.ROOT))) {
        if (list == null) {
          list = new ArrayList<>(4);
        }
        list.add(decl);
      }
    }
    return list == null ? List.of() : list;
  }

  private static @Nullable Specificity findBestMatchingSpecificity(
      final RuleSet rule,
      final Element element,
      final ElementMatcher matcher,
      final MatchCondition condition) {
    Specificity best = null;
    final CombinedSelector[] selectors = rule.getSelectors();
    if (selectors == null) {
      return null;
    }
    for (final CombinedSelector cs : selectors) {
      if (cs.getPseudoElementType() != null) {
        continue;
      }
      if (!matchesCombinedSelector(cs, element, matcher, condition)) {
        continue;
      }
      final Specificity spec = cs.computeSpecificity();
      if (best == null || spec.compareTo(best) > 0) {
        best = spec;
      }
    }
    return best;
  }

  private static boolean matchesCombinedSelector(
      final CombinedSelector cs,
      final Element element,
      final ElementMatcher matcher,
      final MatchCondition condition) {
    final int size = cs.size();
    if (size == 0) {
      return false;
    }
    return matchesAt(cs, size - 1, element, matcher, condition);
  }

  private static boolean matchesAt(
      final CombinedSelector cs,
      final int index,
      final Element element,
      final ElementMatcher matcher,
      final MatchCondition condition) {
    final Selector selector = cs.get(index);
    if (!selector.matches(element, matcher, condition)) {
      return false;
    }
    if (index == 0) {
      return true;
    }
    final Combinator combinator = selector.getCombinator();
    if (combinator == null) {
      return false;
    }
    return switch (combinator) {
      case CHILD -> {
        final Node parent = element.getParentNode();
        yield (parent instanceof Element parentEl) && matchesAt(cs, index - 1, parentEl, matcher, condition);
      }
      case DESCENDANT -> {
        for (Node parent = element.getParentNode(); parent != null; parent = parent.getParentNode()) {
          if (parent instanceof Element parentEl && matchesAt(cs, index - 1, parentEl, matcher, condition)) {
            yield true;
          }
        }
        yield false;
      }
      case ADJACENT -> {
        final Element prev = previousElementSibling(element);
        yield prev != null && matchesAt(cs, index - 1, prev, matcher, condition);
      }
      case PRECEDING -> {
        for (Element prev = previousElementSibling(element); prev != null; prev = previousElementSibling(prev)) {
          if (matchesAt(cs, index - 1, prev, matcher, condition)) {
            yield true;
          }
        }
        yield false;
      }
    };
  }

  private static @Nullable Element previousElementSibling(final Element element) {
    for (Node prev = element.getPreviousSibling(); prev != null; prev = prev.getPreviousSibling()) {
      if (prev instanceof Element prevEl) {
        return prevEl;
      }
    }
    return null;
  }

  private static String formatDeclaration(final Declaration decl) {
    final StringBuilder sb = new StringBuilder();
    for (final Term<?> term : decl) {
      final String raw = term.toString().trim();
      if (raw.isEmpty()) {
        continue;
      }
      if (sb.length() > 0 && !raw.startsWith(",") && !raw.startsWith("/")) {
        sb.append(' ');
      }
      sb.append(raw);
    }
    return sb.toString().trim();
  }
}
