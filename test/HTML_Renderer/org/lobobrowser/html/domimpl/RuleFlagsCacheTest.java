package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;

import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.RuleBlock;
import cz.vutbr.web.css.RuleFactory;
import cz.vutbr.web.css.RuleLayer;
import cz.vutbr.web.css.RuleMedia;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.StyleSheet;

class RuleFlagsCacheTest {

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(
        new FakeUserAgentContext().withInternalCSSEnabled(true));
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/layers.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, "text/html");
    doc.load();
    assertNotNull(doc);
    return doc;
  }

  @Test
  void collectsRuleFlagsAcrossNestedLayersAndMedia() throws Exception {
    final String css = ""
        + "@layer base, theme;"
        + ".top { color: #112233; }"
        + "@layer outer { @layer inner { .before-target::before { content: '['; } } }"
        + "@layer wrapped { @media screen { .after-target::after { content: ']'; } } }"
        + "@media screen { @layer inmedia { .hover-target:hover { color: #ff0000; } } }"
        + "tr:hover div.bordered { border-color: blue; background: pink; }"
        + ".fl-single:first-letter { color: green; }"
        + ".fl-double::first-letter { color: blue; }"
        + ".fl-mixed:fIrSt-LeTter { color: purple; }";

    final StyleSheet sheet = CSSFactory.parseString(css, null);
    final List<RuleSet> expectedRules = new ArrayList<>();
    // Locate each RuleSet by structure to verify exact flag mapping
    final RuleSet topRule = (RuleSet) sheet.get(1);
    final RuleLayer outerLayer = (RuleLayer) sheet.get(2);
    final RuleLayer innerLayer = (RuleLayer) outerLayer.get(0);
    final RuleSet beforeRule = (RuleSet) innerLayer.get(0);
    final RuleLayer wrappedLayer = (RuleLayer) sheet.get(3);
    final RuleMedia wrappedMedia = (RuleMedia) wrappedLayer.get(0);
    final RuleSet afterRule = (RuleSet) wrappedMedia.get(0);
    final RuleMedia outerMedia = (RuleMedia) sheet.get(4);
    final RuleLayer inMediaLayer = (RuleLayer) outerMedia.get(0);
    final RuleSet hoverRule = (RuleSet) inMediaLayer.get(0);
    final RuleSet ancestorHoverRule = (RuleSet) sheet.get(5);
    final RuleSet flSingleRule = (RuleSet) sheet.get(6);
    final RuleSet flDoubleRule = (RuleSet) sheet.get(7);
    final RuleSet flMixedRule = (RuleSet) sheet.get(8);
    expectedRules.add(topRule);
    expectedRules.add(beforeRule);
    expectedRules.add(afterRule);
    expectedRules.add(hoverRule);
    expectedRules.add(ancestorHoverRule);
    expectedRules.add(flSingleRule);
    expectedRules.add(flDoubleRule);
    expectedRules.add(flMixedRule);

    final IdentityHashMap<RuleSet, Integer> cache = HTMLDocumentImpl.buildRuleFlagsCache(List.of(sheet));

    assertEquals(expectedRules.size(), cache.size());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_NORMAL, cache.get(topRule).intValue());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_BEFORE, cache.get(beforeRule).intValue());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_AFTER, cache.get(afterRule).intValue());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_NORMAL | HTMLDocumentImpl.RULE_FLAG_HOVER, cache.get(hoverRule).intValue());
    assertEquals(
        HTMLDocumentImpl.RULE_FLAG_NORMAL | HTMLDocumentImpl.RULE_FLAG_HOVER | HTMLDocumentImpl.RULE_FLAG_ANCESTOR_HOVER,
        cache.get(ancestorHoverRule).intValue());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_FIRST_LETTER, cache.get(flSingleRule).intValue());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_FIRST_LETTER, cache.get(flDoubleRule).intValue());
    assertEquals(HTMLDocumentImpl.RULE_FLAG_FIRST_LETTER, cache.get(flMixedRule).intValue());

    final String html = "<!DOCTYPE html><html><head><style>" + css + "</style></head>"
        + "<body>"
        + "<div id='t' class='top'>top</div>"
        + "<div id='b' class='before-target'>before</div>"
        + "<div id='a' class='after-target'>after</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = parseHtml(html);
    doc.primeNodeData();

    final HTMLElementImpl topEl = (HTMLElementImpl) doc.getElementById("t");
    final HTMLElementImpl beforeEl = (HTMLElementImpl) doc.getElementById("b");
    final HTMLElementImpl afterEl = (HTMLElementImpl) doc.getElementById("a");
    assertEquals("#112233", topEl.getCurrentStyle().getColor());
    assertNotNull(beforeEl.getBeforeNode());
    assertNotNull(afterEl.getAfterNode());
  }

  @Test
  @Timeout(5)
  void handlesDeeplyNestedRuleContainersWithoutStackOverflow() throws Exception {
    final RuleFactory rf = CSSFactory.getRuleFactory();
    final StyleSheet sheet = rf.createStyleSheet();
    sheet.unlock();

    RuleBlock<RuleBlock<?>> current = rf.createLayer();
    current.unlock();
    sheet.add(current);

    for (int i = 0; i < 50_000; i++) {
      final RuleBlock<RuleBlock<?>> next = (i % 2 == 0) ? rf.createMedia() : rf.createLayer();
      next.unlock();
      current.add(next);
      current = next;
    }

    final StyleSheet leafSheet = CSSFactory.parseString(".target:hover::before { content: 'x'; }", null);
    final RuleSet leaf = (RuleSet) leafSheet.get(0);
    current.add(leaf);

    final IdentityHashMap<RuleSet, Integer> cache = HTMLDocumentImpl.buildRuleFlagsCache(List.of(sheet));

    assertEquals(1, cache.size());
    assertTrue(cache.containsKey(leaf));
    assertEquals(HTMLDocumentImpl.RULE_FLAG_BEFORE | HTMLDocumentImpl.RULE_FLAG_HOVER, cache.get(leaf).intValue());
  }
}
