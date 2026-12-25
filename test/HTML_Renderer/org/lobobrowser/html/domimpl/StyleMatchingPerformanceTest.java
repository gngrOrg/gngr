package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import cz.vutbr.web.css.ElementMatcher;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;
import cz.vutbr.web.domassign.AnalyzerUtil;

class StyleMatchingPerformanceTest {

  private static HTMLDocumentImpl parseHtml(final String html, final String contentType) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/perf.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, contentType);
    doc.load();
    assertNotNull(doc);
    return doc;
  }

  @Test
  @Timeout(5)
  void deduplicatesWildcardRulesAndPrimesLargeDomQuickly() throws Exception {
    final StringBuilder rootClasses = new StringBuilder();
    for (int i = 0; i < 30; i++) {
      if (i > 0) {
        rootClasses.append(' ');
      }
      rootClasses.append("vector-feature-flag-").append(i);
    }
    assertTrue(rootClasses.length() > 500);

    final StringBuilder wildcardRule = new StringBuilder();
    for (int i = 0; i < 120; i++) {
      if (i > 0) {
        wildcardRule.append(", ");
      }
      wildcardRule.append(".s").append(i).append(".s").append(i).append(", .s").append(i).append(" *");
    }
    wildcardRule.append(" { color: #008000; }");

    final StringBuilder bodyContent = new StringBuilder();
    bodyContent.append("<div class='s50'><span id='matched'>in</span></div>");
    bodyContent.append("<div id='plain'>out</div>");
    bodyContent.append("<div id='gen' class='has-pseudo'>pseudo</div>");
    bodyContent.append("<div id='hoverable' class='hover-target'>hover</div>");
    bodyContent.append("<blockquote><p id='bq-first'>first</p><p id='bq-second'>second</p></blockquote>");
    bodyContent.append("<div class='box'><span class='a'>a</span><span id='after-a'>b</span><span id='box-last'>c</span></div>");
    for (int i = 0; i < 380; i++) {
      bodyContent.append("<div class='item-").append(i % 10).append("'><span>text ").append(i).append("</span></div>");
    }

    final String html = "<!DOCTYPE html><html class='" + rootClasses + "'><head><style>"
        + wildcardRule
        + " blockquote > :first-child { font-weight: bold; }"
        + " .box > :last-child { font-style: italic; }"
        + " .a ~ * { text-decoration: underline; }"
        + " .has-pseudo::before { content: '['; }"
        + " .has-pseudo::after { content: ']'; }"
        + " .hover-target:hover { color: #ff0000; }"
        + "</style></head><body class='" + rootClasses + "'>"
        + bodyContent
        + "</body></html>";

    final HTMLDocumentImpl doc = parseHtml(html, "text/html");
    doc.primeNodeData();

    final HTMLElementImpl matched = (HTMLElementImpl) doc.getElementById("matched");
    final HTMLElementImpl plain = (HTMLElementImpl) doc.getElementById("plain");
    final HTMLElementImpl gen = (HTMLElementImpl) doc.getElementById("gen");

    final Field cachedRulesField = HTMLElementImpl.class.getDeclaredField("cachedRules");
    cachedRulesField.setAccessible(true);
    final OrderedRule[] matchedRules = (OrderedRule[]) cachedRulesField.get(matched);
    assertNotNull(matchedRules);
    final Set<RuleSet> seenRuleSets = Collections.newSetFromMap(new IdentityHashMap<>());
    for (final OrderedRule or : matchedRules) {
      assertTrue(seenRuleSets.add(or.getRule()), "cachedRules must not contain duplicate RuleSet entries");
    }

    assertEquals("#008000", matched.getCurrentStyle().getColor());
    assertFalse("#008000".equals(plain.getCurrentStyle().getColor()));
    assertNotNull(gen.getBeforeNode());
    assertNotNull(gen.getAfterNode());
    assertNull(plain.getBeforeNode());
    assertNull(plain.getAfterNode());
    assertEquals("bold", ((HTMLElementImpl) doc.getElementById("bq-first")).getCurrentStyle().getFontWeight());
    assertEquals("italic", ((HTMLElementImpl) doc.getElementById("box-last")).getCurrentStyle().getFontStyle());
    assertEquals("underline", ((HTMLElementImpl) doc.getElementById("after-a")).getCurrentStyle().getTextDecoration());
  }

  @Test
  void cachedClassSetAndIdStayInSyncAcrossMutations() throws Exception {
    final HTMLDocumentImpl htmlDoc = parseHtml("<!DOCTYPE html><html><body><div id='target'></div></body></html>", "text/html");
    final HTMLDocumentImpl xmlDoc = parseHtml("<!DOCTYPE html><html><body><div id='target'></div></body></html>", "application/xhtml+xml");

    final ElementImpl el = (ElementImpl) htmlDoc.getElementById("target");
    assertEquals("target", el.getCachedId());
    assertTrue(el.getClassSet().isEmpty());

    el.setAttribute("class", "alpha  beta\tgamma\ndelta alpha");
    assertEquals(Set.of("alpha", "beta", "gamma", "delta"), el.getClassSet());

    final ElementMatcher stdMatcher = htmlDoc.getMatcher();
    final ElementMatcher csMatcher = xmlDoc.getMatcher();
    assertTrue(stdMatcher.matchesClass(el, "alpha"));
    assertTrue(stdMatcher.matchesClass(el, "gamma"));
    assertFalse(stdMatcher.matchesClass(el, "Alpha"));
    assertFalse(stdMatcher.matchesClass(el, ""));
    assertFalse(stdMatcher.matchesClass(el, "alpha beta"));
    assertTrue(csMatcher.matchesClass(el, "delta"));

    assertTrue(stdMatcher.matchesID(el, "target"));
    assertFalse(stdMatcher.matchesID(el, "Target"));
    assertTrue(stdMatcher.matchesName(el, "DIV"));
    assertTrue(stdMatcher.matchesName(el, "div"));

    el.setAttribute("class", "only-one");
    assertEquals(Set.of("only-one"), el.getClassSet());
    assertFalse(stdMatcher.matchesClass(el, "alpha"));
    assertTrue(stdMatcher.matchesClass(el, "only-one"));

    el.removeAttribute("class");
    assertTrue(el.getClassSet().isEmpty());
    assertFalse(stdMatcher.matchesClass(el, "only-one"));

    el.setAttribute("id", "renamed");
    assertEquals("renamed", el.getCachedId());
    assertTrue(stdMatcher.matchesID(el, "renamed"));
    assertFalse(stdMatcher.matchesID(el, "target"));

    el.removeAttribute("id");
    assertEquals("", el.getCachedId());
    assertTrue(stdMatcher.matchesID(el, ""));
    assertFalse(stdMatcher.matchesID(el, "renamed"));
  }

  @Test
  void siblingNavigationHandlesMutationsAndBoundariesWithoutExceptions() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<!DOCTYPE html><html><body><div id='container'></div></body></html>", "text/html");
    final Element container = doc.getElementById("container");

    assertNull(container.getFirstChild());
    assertNull(container.getLastChild());

    final Element a = doc.createElement("span");
    final Element b = doc.createElement("span");
    final Element c = doc.createElement("span");
    final Element d = doc.createElement("span");

    container.appendChild(a);
    assertSame(a, container.getFirstChild());
    assertSame(a, container.getLastChild());
    assertNull(a.getPreviousSibling());
    assertNull(a.getNextSibling());

    container.appendChild(b);
    container.appendChild(c);
    assertSame(a, container.getFirstChild());
    assertSame(c, container.getLastChild());
    assertNull(a.getPreviousSibling());
    assertSame(b, a.getNextSibling());
    assertSame(a, b.getPreviousSibling());
    assertSame(c, b.getNextSibling());
    assertSame(b, c.getPreviousSibling());
    assertNull(c.getNextSibling());

    // insertBefore shifts subsequent children
    container.insertBefore(d, b);
    assertSame(d, a.getNextSibling());
    assertSame(a, d.getPreviousSibling());
    assertSame(b, d.getNextSibling());
    assertSame(d, b.getPreviousSibling());
    assertSame(c, b.getNextSibling());
    assertSame(b, c.getPreviousSibling());

    // removeChild shifts subsequent children back
    container.removeChild(d);
    assertSame(b, a.getNextSibling());
    assertSame(a, b.getPreviousSibling());
    assertSame(c, b.getNextSibling());

    // replaceChild updates index consistency
    container.replaceChild(d, b);
    assertSame(d, a.getNextSibling());
    assertSame(a, d.getPreviousSibling());
    assertSame(c, d.getNextSibling());
    assertSame(d, c.getPreviousSibling());

    // removeChildAt shifts remaining children
    final Node removed = ((NodeImpl) container).removeChildAt(0);
    assertSame(a, removed);
    assertSame(d, container.getFirstChild());
    assertNull(d.getPreviousSibling());
    assertSame(c, d.getNextSibling());
    assertSame(d, c.getPreviousSibling());
    assertNull(c.getNextSibling());
  }

  @Test
  @Timeout(5)
  void applicableRulesUseDocumentMatcherForClassesIdsAndCompoundSelectors() throws Exception {
    final String html = "<!DOCTYPE html><html><head><style>"
        + ".alpha { color: #008000; }"
        + ".beta { font-style: italic; }"
        + "#only-id { font-weight: bold; }"
        + "div.cls#comp { text-decoration: underline; }"
        + "*.wild { color: #0000ff; }"
        + "</style></head><body>"
        + "<div id='ws-classes' class='  alpha\tbeta\n'>ws</div>"
        + "<div id='only-id'>id</div>"
        + "<div id='comp' class='cls' style='color: #123456;'>comp</div>"
        + "<p id='wild-el' class='wild'>wild</p>"
        + "<div id='plain-el'>plain</div>"
        + "</body></html>";

    final HTMLDocumentImpl doc = parseHtml(html, "text/html");
    doc.primeNodeData();

    final HTMLElementImpl wsClasses = (HTMLElementImpl) doc.getElementById("ws-classes");
    final HTMLElementImpl onlyId = (HTMLElementImpl) doc.getElementById("only-id");
    final HTMLElementImpl comp = (HTMLElementImpl) doc.getElementById("comp");
    final HTMLElementImpl wildEl = (HTMLElementImpl) doc.getElementById("wild-el");
    final HTMLElementImpl plainEl = (HTMLElementImpl) doc.getElementById("plain-el");

    assertEquals("#008000", wsClasses.getCurrentStyle().getColor());
    assertEquals("italic", wsClasses.getCurrentStyle().getFontStyle());
    assertEquals("bold", onlyId.getCurrentStyle().getFontWeight());
    assertEquals("underline", comp.getCurrentStyle().getTextDecoration());
    assertEquals("#123456", comp.getCurrentStyle().getColor());
    assertEquals("#0000ff", wildEl.getCurrentStyle().getColor());

    assertFalse("#008000".equals(plainEl.getCurrentStyle().getColor()));
    assertFalse("italic".equals(plainEl.getCurrentStyle().getFontStyle()));
    assertFalse("bold".equals(plainEl.getCurrentStyle().getFontWeight()));
    assertFalse("underline".equals(plainEl.getCurrentStyle().getTextDecoration()));
    assertFalse("#0000ff".equals(plainEl.getCurrentStyle().getColor()));

    final OrderedRule[] compRules = AnalyzerUtil.getApplicableRules(
        comp, doc.getClassifiedRules(), null, doc.getMatcher());
    final Set<RuleSet> seenRuleSets = Collections.newSetFromMap(new IdentityHashMap<>());
    boolean foundCompRule = false;
    for (final OrderedRule or : compRules) {
      assertTrue(seenRuleSets.add(or.getRule()), "getApplicableRules must not contain duplicate RuleSet entries");
      if (or.getRule().toString().contains("div.cls#comp")) {
        foundCompRule = true;
      }
    }
    assertTrue(foundCompRule, "Expected div.cls#comp rule in applicable rules");

    final OrderedRule[] wildRules = AnalyzerUtil.getApplicableRules(
        wildEl, doc.getClassifiedRules(), null, doc.getMatcher());
    seenRuleSets.clear();
    boolean foundWildRule = false;
    for (final OrderedRule or : wildRules) {
      assertTrue(seenRuleSets.add(or.getRule()), "getApplicableRules must not contain duplicate RuleSet entries");
      if (or.getRule().toString().contains(".wild")) {
        foundWildRule = true;
      }
    }
    assertTrue(foundWildRule, "Expected *.wild rule in applicable rules");
  }
}
