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
package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import cz.vutbr.web.css.NodeData;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.html.domimpl.FirstLetterElement;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.test.FakeUserAgentContext;

class FirstLetterTest {

  private static final class StubContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private Collection<DelayedPair> delayedPairs;

    StubContainer(final int width, final int height) {
      this.width = width;
      this.height = height;
    }

    @Override
    public Component addComponent(final Component component) {
      return component;
    }

    @Override
    public void invalidateLayoutUpTree() {
    }

    @Override
    public void repaint(final int x, final int y, final int width, final int height) {
    }

    @Override
    public void relayout() {
    }

    @Override
    public void updateAllWidgetBounds() {
    }

    @Override
    public Color getPaintedBackgroundColor() {
      return null;
    }

    @Override
    public Point getGUIPoint(final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public void focus() {
    }

    @Override
    public void addDelayedPair(final DelayedPair pair) {
      if (this.delayedPairs == null) {
        this.delayedPairs = new ArrayList<>();
      }
      this.delayedPairs.add(pair);
    }

    @Override
    public Collection<DelayedPair> getDelayedPairs() {
      return this.delayedPairs;
    }

    @Override
    public RenderableContainer getParentContainer() {
      return null;
    }

    @Override
    public void clearDelayedPairs() {
      if (this.delayedPairs != null) {
        this.delayedPairs.clear();
      }
    }

    @Override
    public int getWidth() {
      return this.width;
    }

    @Override
    public int getHeight() {
      return this.height;
    }

    @Override
    public int getX() {
      return 0;
    }

    @Override
    public int getY() {
      return 0;
    }

    @Override
    public Insets getInsets(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Rectangle getVisualBounds() {
      return new Rectangle(0, 0, this.width, this.height);
    }

    @Override
    public int getVisualWidth() {
      return this.width;
    }

    @Override
    public int getVisualHeight() {
      return this.height;
    }

    @Override
    public Point translateDescendentPoint(final BoundableRenderable descendent, final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public Point getOriginRelativeTo(final RCollection bodyLayout) {
      return new Point(0, 0);
    }

    @Override
    public Point getOriginRelativeToAbs(final RCollection bodyLayout) {
      return new Point(0, 0);
    }
  }

  private static final class WordRun {
    final String text;
    final Color color;
    final float fontSize;
    final boolean isFirstLetter;
    final ModelNode node;

    WordRun(final String text, final Color color, final float fontSize, final boolean isFirstLetter, final ModelNode node) {
      this.text = text;
      this.color = color;
      this.fontSize = fontSize;
      this.isFirstLetter = isFirstLetter;
      this.node = node;
    }
  }

  private static final class LayoutResult {
    final HTMLDocumentImpl doc;
    final RBlock root;
    final List<WordRun> words;
    final List<RBlock> floatedFirstLetters;

    LayoutResult(
        final HTMLDocumentImpl doc,
        final RBlock root,
        final List<WordRun> words,
        final List<RBlock> floatedFirstLetters) {
      this.doc = doc;
      this.root = root;
      this.words = words;
      this.floatedFirstLetters = floatedFirstLetters;
    }
  }

  private static LayoutResult layoutHtml(final String html, final String contentType) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final InputSourceImpl is = new InputSourceImpl(new StringReader(html), "http://example.test/first-letter.html");
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, contentType);
    doc.load();
    doc.primeNodeData();
    final RBlock root = new RBlock(doc, 0, uac, null, null, new StubContainer(600, 600));
    root.layout(600, 600, true, true, null, false);
    final List<WordRun> words = new ArrayList<>();
    final List<RBlock> floatedFirstLetters = new ArrayList<>();
    collectRenderables(root, words, floatedFirstLetters);
    return new LayoutResult(doc, root, words, floatedFirstLetters);
  }

  private static LayoutResult layoutHtml(final String html) throws Exception {
    return layoutHtml(html, "text/html");
  }

  private static void collectRenderables(
      final Renderable r,
      final List<WordRun> words,
      final List<RBlock> floatedFirstLetters) {
    if (r == null) {
      return;
    }
    if (r instanceof PositionedRenderable) {
      final PositionedRenderable pr = (PositionedRenderable) r;
      if (pr.isFloat && pr.renderable instanceof RBlock) {
        final RBlock fb = (RBlock) pr.renderable;
        if (fb.getModelNode() instanceof FirstLetterElement) {
          floatedFirstLetters.add(fb);
        }
      }
      collectRenderables(pr.renderable, words, floatedFirstLetters);
      return;
    }
    if (r instanceof RWord) {
      final RWord rw = (RWord) r;
      final ModelNode mn = rw.getModelNode();
      final RenderState rs = mn.getRenderState();
      final boolean isFl = isInsideFirstLetter(mn);
      words.add(new WordRun(rw.shownWord, rs.getColor(), rs.getComputedFontSize(), isFl, mn));
      return;
    }
    if (r instanceof RCollection) {
      final Iterator<? extends Renderable> it = ((RCollection) r).getRenderables(false);
      if (it != null) {
        while (it.hasNext()) {
          collectRenderables(it.next(), words, floatedFirstLetters);
        }
      }
    }
  }

  private static boolean isInsideFirstLetter(final ModelNode node) {
    ModelNode cur = node;
    while (cur != null) {
      if (cur instanceof FirstLetterElement) {
        return true;
      }
      cur = cur.getParentModelNode();
    }
    return false;
  }

  private static String firstLetterText(final LayoutResult res) {
    final StringBuilder sb = new StringBuilder();
    for (final WordRun w : res.words) {
      if (w.isFirstLetter) {
        sb.append(w.text);
      }
    }
    return sb.toString();
  }

  private static String allText(final LayoutResult res) {
    final StringBuilder sb = new StringBuilder();
    for (final WordRun w : res.words) {
      sb.append(w.text);
    }
    return sb.toString();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "div:first-letter { color: green; }",
      "div::first-letter { color: green; }",
      "div:fIrSt-LeTter { color: green; }"
  })
  void matchesSingleDoubleAndMixedCaseSyntax(final String rule) throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>div { color: black; } " + rule + "</style></head>"
            + "<body><div>Filler Text</div></body></html>");
    assertEquals("F", firstLetterText(res));
    assertEquals(new Color(0, 128, 0), res.words.get(0).color);
    assertFalse(res.words.get(1).isFirstLetter);
    assertEquals("iller", res.words.get(1).text);
    assertEquals(Color.BLACK, res.words.get(1).color);
  }

  @Test
  void matchesLeadingDigitAndLeadingCollapsibleWhitespaceAndComments() throws Exception {
    final LayoutResult digitRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div>42 Filler</div></body></html>");
    assertEquals("4", firstLetterText(digitRes));
    assertEquals("2", digitRes.words.get(1).text);

    final LayoutResult wsCommentRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div> \n <!-- comment -->  Test</div></body></html>");
    assertEquals("T", firstLetterText(wsCommentRes));
    assertEquals("est", wsCommentRes.words.get(1).text);
  }

  @Test
  void matchesXmlCdataSection() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.1//EN\" \"http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd\">"
            + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div><![CDATA[E]]></div></body></html>",
        "application/xhtml+xml");
    assertEquals("E", firstLetterText(res));
    assertEquals(new Color(0, 128, 0), res.words.get(0).color);
  }

  @Test
  void includesLeadingAndTrailingPunctuationAndNonBmpAndCombiningMarks() throws Exception {
    final LayoutResult punctRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div>)T)est</div></body></html>");
    assertEquals(")T)", firstLetterText(punctRes));
    assertEquals("est", punctRes.words.get(1).text);

    final String aegeanSep = new String(Character.toChars(0x10100));
    final LayoutResult nonBmpRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div>" + aegeanSep + "T" + aegeanSep + "est</div></body></html>");
    assertEquals(aegeanSep + "T" + aegeanSep, firstLetterText(nonBmpRes));
    assertEquals("est", nonBmpRes.words.get(1).text);

    final LayoutResult combiningRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div>e\u0301cole</div></body></html>");
    assertEquals("e\u0301", firstLetterText(combiningRes));
    assertEquals("cole", combiningRes.words.get(1).text);
  }

  @Test
  void abortsOnPunctuationOnlyDashNonCollapsibleSpacesBrAndImg() throws Exception {
    final String[] nonMatching = {
        "<div>()</div>",
        "<div>-test</div>",
        "<div>\u00A0A</div>",
        "<div>\u2002B</div>",
        "<div>\u2003C</div>",
        "<div>\u2009D</div>",
        "<div>( T</div>",
        "<div><br/>Filler</div>",
        "<div><img alt='x'/>Filler</div>"
    };
    for (final String body : nonMatching) {
      final LayoutResult res = layoutHtml(
          "<!DOCTYPE html><html><head><style>div:first-letter { color: red; }</style></head>"
              + "<body>" + body + "</body></html>");
      assertEquals("", firstLetterText(res), "Expected no ::first-letter match for " + body);
    }
  }

  @Test
  void handlesNestedInlinesEmptyInlinesAndCrossNodeQuotes() throws Exception {
    final LayoutResult nested = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div><span>  </span><span> This is text</span></div></body></html>");
    assertEquals("T", firstLetterText(nested));
    assertEquals(new Color(0, 128, 0), nested.words.get(0).color);

    final LayoutResult singleSpan = layoutHtml(
        "<!DOCTYPE html><html><head><style>div:first-letter { color: green; }</style></head>"
            + "<body><div><span>T</span>his is text</div></body></html>");
    assertEquals("T", firstLetterText(singleSpan));

    final LayoutResult crossNode = layoutHtml(
        "<!DOCTYPE html><html><head><style>div { color: black; } div:first-letter { color: green; }</style></head>"
            + "<body><div><a>\"<span>This is text</span>\"</a></div></body></html>");
    assertEquals("\"T", firstLetterText(crossNode));
    assertEquals(Color.BLACK, crossNode.words.get(2).color);
  }

  @Test
  void delegatesToFirstNonEmptyInFlowBlockChildAndLayersNestedOrigins() throws Exception {
    final LayoutResult delegated = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "div { color: black; }"
            + "#test:first-letter { color: blue; }"
            + "</style></head>"
            + "<body><div id='test'><div></div><div>Adivtest</div></div></body></html>");
    assertEquals("A", firstLetterText(delegated));
    assertEquals(Color.BLUE, delegated.words.get(0).color);

    final LayoutResult layered = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "#outer:first-letter { color: green; font-size: 40px; }"
            + "#inner:first-letter { color: blue; }"
            + "</style></head>"
            + "<body><div id='outer'><div id='inner'>Hello</div></div></body></html>");
    assertEquals("H", firstLetterText(layered));
    assertEquals(Color.BLUE, layered.words.get(0).color);
    assertTrue(layered.words.get(0).fontSize > layered.words.get(1).fontSize);
  }

  @Test
  void enforcesBlockContainerApplicability() throws Exception {
    final String[] eligible = { "block", "inline-block", "list-item" };
    for (final String display : eligible) {
      final LayoutResult res = layoutHtml(
          "<!DOCTYPE html><html><head><style>.t { display: " + display + "; } .t:first-letter { color: green; }</style></head>"
              + "<body><div class='t'>Filler</div></body></html>");
      assertEquals("F", firstLetterText(res), "Expected match for display: " + display);
    }

    final LayoutResult tdRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>td:first-letter { color: green; }</style></head>"
            + "<body><table><tr><td>Filler</td></tr></table></body></html>");
    assertEquals("F", firstLetterText(tdRes));

    final String[] ineligible = { "inline", "table", "flex" };
    for (final String display : ineligible) {
      final LayoutResult res = layoutHtml(
          "<!DOCTYPE html><html><head><style>.t { display: " + display + "; } .t:first-letter { color: green; }</style></head>"
              + "<body><div class='t'>Filler</div></body></html>");
      assertEquals("", firstLetterText(res), "Expected no match for display: " + display);
    }
  }

  @Test
  void appliesToBeforePseudoElementAndResolvesQuotes() throws Exception {
    final LayoutResult beforeRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "div:before { content: 'Filler Text'; color: green; }"
            + "div:first-letter { font-size: 48px; }"
            + "</style></head><body><div></div></body></html>");
    assertEquals("F", firstLetterText(beforeRes));
    assertEquals(new Color(0, 128, 0), beforeRes.words.get(0).color);
    assertTrue(beforeRes.words.get(0).fontSize > beforeRes.words.get(1).fontSize);

    final LayoutResult quoteRes = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "div { color: black; }"
            + "div:first-letter { color: green; }"
            + "span { quotes: '\"' '\"'; }"
            + "span:before { content: open-quote; }"
            + "span:after { content: close-quote; }"
            + "</style></head><body><div><span>This is text</span></div></body></html>");
    assertEquals("\"T", firstLetterText(quoteRes));
    assertTrue(allText(quoteRes).endsWith("\""));
  }

  @Test
  void createsFloatedBlockForFloatLeftAndFloatInherit() throws Exception {
    final LayoutResult floatLeft = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "div:first-letter { float: left; font-size: 40px; }"
            + "</style></head><body><div>Drop cap text</div></body></html>");
    assertEquals(1, floatLeft.floatedFirstLetters.size());
    assertEquals("D", firstLetterText(floatLeft));

    final LayoutResult floatInherit = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "div { float: left; width: 200px; }"
            + "div:first-letter { float: inherit; }"
            + "</style></head><body><div>Text</div></body></html>");
    assertEquals(1, floatInherit.floatedFirstLetters.size());
    assertEquals("T", firstLetterText(floatInherit));
  }

  @Test
  void doesNotRecapitalizeRemainderAfterFirstLetterSplit() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "div { text-transform: capitalize; }"
            + "div:first-letter { color: green; }"
            + "</style></head><body><div>this is text</div></body></html>");
    assertEquals("T", firstLetterText(res));
    assertEquals("his", res.words.get(1).text);
    assertEquals("Is", res.words.get(2).text);
    assertEquals("Text", res.words.get(3).text);
  }

  @Test
  void filtersDisallowedPropertiesAndIsolatesGetComputedStyleCache() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "#t { color: black; }"
            + "#t:first-letter { color: green; display: block; width: 200px; position: absolute; }"
            + "</style></head><body><div id='t'>Hello</div></body></html>");
    final HTMLElementImpl el = (HTMLElementImpl) res.doc.getElementById("t");
    final JStyleProperties pseudo = el.getComputedStyle("::first-letter");
    final JStyleProperties upperPseudo = el.getComputedStyle(":FIRST-LETTER");
    final JStyleProperties elemStyle = el.getCurrentStyle();
    assertNotNull(pseudo);
    assertEquals("#008000", pseudo.getColor());
    assertEquals("#008000", upperPseudo.getColor());
    assertNull(pseudo.getDisplay());
    assertNull(pseudo.getPosition());
    assertEquals("#000000", elemStyle.getColor());
    assertEquals("block", elemStyle.getDisplay());
    assertEquals(RenderState.DISPLAY_INLINE, res.words.get(0).node.getRenderState().getDisplay());
    assertEquals(RenderState.POSITION_STATIC, res.words.get(0).node.getRenderState().getPosition());
    assertNull(el.getBeforeNode());
  }

  @Test
  void blockifiedGeneratedElementWithStructuralPseudoClassDoesNotThrow() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "*:first-child { color: blue; }"
            + "#box { position: relative; }"
            + "#box::before { content: \"y\"; display: block; }"
            + "#box::after { content: \"x\"; position: absolute; top: 0; left: 0; }"
            + "</style></head><body><div id='box'>Content</div></body></html>");
    final HTMLElementImpl el = (HTMLElementImpl) res.doc.getElementById("box");
    final HTMLElementImpl before = (HTMLElementImpl) el.getBeforeNode();
    final HTMLElementImpl after = (HTMLElementImpl) el.getAfterNode();
    assertNotNull(before);
    assertNotNull(after);
    assertFalse(before.hasFirstLetterRules());
    assertNull(before.computeRawFirstLetterNodeData());
    assertFalse(after.hasFirstLetterRules());
    assertNull(after.computeRawFirstLetterNodeData());
  }

  private static void collectNonFloatedFirstLetterBlocks(final Renderable r, final List<RBlock> out) {
    if (r == null) {
      return;
    }
    if (r instanceof PositionedRenderable) {
      final PositionedRenderable pr = (PositionedRenderable) r;
      if (pr.isFloat && pr.renderable instanceof RBlock
          && ((RBlock) pr.renderable).getModelNode() instanceof FirstLetterElement) {
        return;
      }
      collectNonFloatedFirstLetterBlocks(pr.renderable, out);
      return;
    }
    if (r instanceof RBlock) {
      final RBlock b = (RBlock) r;
      if (b.getModelNode() instanceof FirstLetterElement) {
        out.add(b);
      }
    }
    if (r instanceof RCollection) {
      final Iterator<? extends Renderable> it = ((RCollection) r).getRenderables(false);
      if (it != null) {
        while (it.hasNext()) {
          collectNonFloatedFirstLetterBlocks(it.next(), out);
        }
      }
    }
  }

  @Test
  void doesNotMatchNonMatchingPseudoClassOrAncestorSelector() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "p { margin: 16px 0; }"
            + ".article.dropcap > p:first-of-type:first-letter { float: left; color: orange; font-size: 48px; }"
            + "</style></head><body>"
            + "<p id='outside'>A subtitle outside article.</p>"
            + "<article class='article dropcap'>"
            + "<p id='p1'>I first paragraph.</p>"
            + "<h2>Heading</h2>"
            + "<p id='p2'>I second paragraph.</p>"
            + "<p id='p3'>Within third paragraph.</p>"
            + "</article>"
            + "</body></html>");
    assertFalse(((HTMLElementImpl) res.doc.getElementById("outside")).hasFirstLetterRules());
    assertTrue(((HTMLElementImpl) res.doc.getElementById("p1")).hasFirstLetterRules());
    assertFalse(((HTMLElementImpl) res.doc.getElementById("p2")).hasFirstLetterRules());
    assertFalse(((HTMLElementImpl) res.doc.getElementById("p3")).hasFirstLetterRules());
    assertEquals(1, res.floatedFirstLetters.size());
    assertEquals("I", firstLetterText(res));
    assertTrue(res.words.stream().anyMatch(w -> "Within".equals(w.text) && !w.isFirstLetter));
    assertTrue(res.words.stream().anyMatch(w -> "A".equals(w.text) && !w.isFirstLetter));
    assertTrue(res.words.stream().anyMatch(w -> "subtitle".equals(w.text) && !w.isFirstLetter));
    assertTrue(res.words.stream().anyMatch(w -> "I".equals(w.text) && !w.isFirstLetter));
    assertTrue(res.words.stream().anyMatch(w -> "second".equals(w.text) && !w.isFirstLetter));
    final List<RBlock> nonFloatedBlocks = new ArrayList<>();
    collectNonFloatedFirstLetterBlocks(res.root, nonFloatedBlocks);
    assertTrue(nonFloatedBlocks.isEmpty());
  }

  @Test
  void doesNotDelegateFromUnmatchedAncestorFirstLetterRule() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + ".special > div::first-letter { color: green; }"
            + "</style></head><body>"
            + "<div id='plain'><p id='child'>Hello world</p></div>"
            + "</body></html>");
    assertFalse(((HTMLElementImpl) res.doc.getElementById("plain")).hasFirstLetterRules());
    assertEquals("", firstLetterText(res));
    assertEquals("Hello", res.words.get(0).text);
    assertFalse(res.words.get(0).isFirstLetter);
  }

  @Test
  void emptyFirstLetterElementDoesNotInheritBlockBoxProperties() throws Exception {
    final LayoutResult res = layoutHtml(
        "<!DOCTYPE html><html><head><style>"
            + "#p { display: block; margin-top: 20px; color: green; }"
            + "</style></head><body><p id='p'>Hello</p></body></html>");
    final HTMLElementImpl p = (HTMLElementImpl) res.doc.getElementById("p");
    final FirstLetterElement fl = new FirstLetterElement(p, Collections.emptyList(), "H");
    assertEquals(RenderState.DISPLAY_INLINE, fl.getRenderState().getDisplay());
    final var margins = fl.getRenderState().getMarginInsets();
    assertTrue(margins == null || margins.top == 0);
    assertEquals(new Color(0, 128, 0), fl.getRenderState().getColor());
    final NodeData resolved = FirstLetterElement.resolveNodeData(p, Collections.emptyList(), null);
    assertNull(resolved.getProperty("display"));
    assertNull(resolved.getProperty("margin-top"));
  }
}
