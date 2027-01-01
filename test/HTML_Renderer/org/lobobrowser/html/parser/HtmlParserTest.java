package org.lobobrowser.html.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.HTMLStyleElementImpl;
import org.lobobrowser.html.domimpl.HTMLSvgElementImpl;
import org.lobobrowser.html.io.WritableLineReader;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Comment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;
import org.xml.sax.SAXException;

import co.uproot.css.domimpl.JStyleSheetWrapper;

class HtmlParserTest {

  private static final String TEST_URI = "http://example.test/";

  private static HTMLDocumentImpl parseHtml(final String html) throws IOException, SAXException {
    return parseHtml(html, new FakeUserAgentContext());
  }

  private static HTMLDocumentImpl parseHtml(final String html, final UserAgentContext ucontext)
      throws IOException, SAXException {
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final HtmlParser parser = new HtmlParser(ucontext, doc);
    parser.parse(new StringReader(html));
    return doc;
  }

  private static Element parseFragment(final String html) throws IOException, SAXException {
    return parseFragment(html, new FakeUserAgentContext());
  }

  private static Element parseFragment(final String html, final UserAgentContext ucontext)
      throws IOException, SAXException {
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final Element container = doc.createElement("DIV");
    final HtmlParser parser = new HtmlParser(ucontext, doc, null, null, null, false, false);
    parser.parse(new StringReader(html), container);
    return container;
  }

  private static Element parseFragment(final String html, final boolean xml) throws IOException, SAXException {
    final UserAgentContext ucontext = new FakeUserAgentContext();
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, xml ? "application/xhtml+xml" : "text/html");
    final Element container = doc.createElement("DIV");
    final HtmlParser parser = new HtmlParser(ucontext, doc, null, null, null, xml, false);
    parser.parse(new StringReader(html), container);
    return container;
  }

  private static HTMLDocumentImpl parseXml(final String xml) throws IOException, SAXException {
    final UserAgentContext ucontext = new FakeUserAgentContext();
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "application/xhtml+xml");
    final HtmlParser parser = new HtmlParser(ucontext, doc, null, null, null, true, false);
    parser.parse(new StringReader(xml));
    return doc;
  }

  private static List<Element> childElements(final Node parent) {
    final List<Element> elements = new ArrayList<>();
    final NodeList children = parent.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      final Node child = children.item(i);
      if (child instanceof Element) {
        elements.add((Element) child);
      }
    }
    return elements;
  }

  private static List<String> childTagNames(final Node parent) {
    final List<String> names = new ArrayList<>();
    for (final Element el : childElements(parent)) {
      names.add(el.getTagName());
    }
    return names;
  }

  // ---------------------------------------------------------------------------
  // 1. Document structure & auto-insertion (needRoot = true / false)
  // ---------------------------------------------------------------------------

  @Test
  void parsesWellFormedHtmlDocument() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><title>  Hello Title  </title></head><body><p>Hello</p></body></html>");

    final Element root = doc.getDocumentElement();
    assertNotNull(root);
    assertEquals("HTML", root.getTagName());
    assertEquals(List.of("HEAD", "BODY"), childTagNames(root));
    assertEquals("Hello Title", doc.getTitle());

    final Element body = childElements(root).get(1);
    final List<Element> bodyChildren = childElements(body);
    assertEquals(1, bodyChildren.size());
    assertEquals("P", bodyChildren.get(0).getTagName());
    assertEquals("Hello", bodyChildren.get(0).getTextContent());
  }

  @Test
  void emptyInputAutoInsertsHtmlHeadAndBody() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("");

    final Element root = doc.getDocumentElement();
    assertNotNull(root);
    assertEquals("HTML", root.getTagName());
    assertEquals(List.of("HEAD", "BODY"), childTagNames(root));
  }

  @Test
  void bareBodyElementAutoInsertsHtmlHeadAndBody() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<div>hello</div>");

    final Element root = doc.getDocumentElement();
    assertNotNull(root);
    assertEquals("HTML", root.getTagName());
    assertEquals(List.of("BODY", "HEAD"), childTagNames(root));

    final Element body = childElements(root).get(0);
    assertEquals(List.of("DIV"), childTagNames(body));
    assertEquals("hello", childElements(body).get(0).getTextContent());
  }

  @Test
  void bareHeadElementsAutoInsertHeadAndBody() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<title>Only Head</title><meta name=\"k\" content=\"v\">");

    final Element root = doc.getDocumentElement();
    assertNotNull(root);
    assertEquals("HTML", root.getTagName());
    assertEquals(List.of("HEAD", "BODY"), childTagNames(root));
    assertEquals("Only Head", doc.getTitle());

    final Element head = childElements(root).get(0);
    assertEquals(List.of("TITLE", "META"), childTagNames(head));
    assertEquals("v", childElements(head).get(1).getAttribute("content"));
  }

  @Test
  void framesetPlacesFramesetDirectlyUnderHtml() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<frameset><frame src=\"a.html\"></frameset>");

    final Element root = doc.getDocumentElement();
    assertNotNull(root);
    assertEquals("HTML", root.getTagName());
    final List<Element> rootChildren = childElements(root);
    assertEquals("FRAMESET", rootChildren.get(0).getTagName());
    assertEquals(List.of("FRAME"), childTagNames(rootChildren.get(0)));
    assertEquals("a.html", childElements(rootChildren.get(0)).get(0).getAttribute("src"));
  }

  @Test
  void fragmentParsingAppendsDirectlyToContainerWithoutHtmlWrapper() throws Exception {
    final Element container = parseFragment("<span>a</span><b>b</b>");

    assertEquals(List.of("SPAN", "B"), childTagNames(container));
    assertEquals("a", childElements(container).get(0).getTextContent());
    assertEquals("b", childElements(container).get(1).getTextContent());
  }

  // ---------------------------------------------------------------------------
  // 2. Tag casing, XML mode, and namespace prefixes
  // ---------------------------------------------------------------------------

  @Test
  void htmlModeUppercasesTagNames() throws Exception {
    final Element container = parseFragment("<DiV><SpAn>ok</SpAn></DiV>");

    final Element div = childElements(container).get(0);
    assertEquals("DIV", div.getTagName());
    final Element span = childElements(div).get(0);
    assertEquals("SPAN", span.getTagName());
    assertEquals("ok", span.getTextContent());
  }

  @Test
  void xmlModePreservesTagCase() throws Exception {
    final HTMLDocumentImpl doc = parseXml(
        "<html xmlns=\"http://www.w3.org/1999/xhtml\"><Body><CustomTag>ok</CustomTag></Body></html>");

    assertTrue(doc.isXML());
    final Element root = doc.getDocumentElement();
    assertEquals("html", root.getNodeName());
    final Element body = childElements(root).get(0);
    assertEquals("Body", body.getNodeName());
    final Element custom = childElements(body).get(0);
    assertEquals("CustomTag", custom.getNodeName());
    assertEquals("ok", custom.getTextContent());
  }

  @Test
  void namespacePrefixStrippedInHtmlAndXmlModes() throws Exception {
    final Element htmlContainer = parseFragment("<svg:rect width=\"10\"/>");
    final Element htmlRect = childElements(htmlContainer).get(0);
    assertEquals("RECT", htmlRect.getNodeName());
    assertEquals("10", htmlRect.getAttribute("width"));

    final HTMLDocumentImpl xmlDoc = parseXml("<html><svg:rect width=\"10\"/></html>");
    final Element xmlRect = childElements(xmlDoc.getDocumentElement()).get(0);
    assertEquals("rect", xmlRect.getNodeName());
    assertEquals("10", xmlRect.getAttribute("width"));
  }

  // ---------------------------------------------------------------------------
  // 3. Void (END_ELEMENT_FORBIDDEN) and self-closing tags
  // ---------------------------------------------------------------------------

  @ParameterizedTest
  @ValueSource(strings = { "img", "meta", "link", "base", "input", "frame", "br", "hr", "embed", "spacer" })
  void voidElementsCannotHaveChildrenAndLeaveTrailingTextAsSibling(final String voidTag) throws Exception {
    final Element container = parseFragment("<div>before<" + voidTag + ">after</div>");

    final Element div = childElements(container).get(0);
    assertEquals("DIV", div.getTagName());
    assertEquals(3, div.getChildNodes().getLength());
    assertEquals("before", div.getChildNodes().item(0).getTextContent());
    final Element el = (Element) div.getChildNodes().item(1);
    assertEquals(voidTag.toUpperCase(), el.getTagName());
    assertEquals(0, el.getChildNodes().getLength());
    assertEquals("after", div.getChildNodes().item(2).getTextContent());
  }

  @Test
  void strayClosingTagsForVoidElementsDoNotCloseParent() throws Exception {
    final Element container = parseFragment("<div>a<br></br>b<img src=\"x\"></img><span>ok</span></div>");

    final Element div = childElements(container).get(0);
    assertEquals(List.of("BR", "IMG", "SPAN"), childTagNames(div));
    assertEquals("abok", div.getTextContent());
  }

  @Test
  void selfClosingTagsDoNotNestSubsequentNodes() throws Exception {
    final Element container = parseFragment("<span/>text<div id=\"a\"/>more<div id=\"b\" />end");

    assertEquals(List.of("SPAN", "DIV", "DIV"), childTagNames(container));
    assertEquals(0, childElements(container).get(0).getChildNodes().getLength());
    assertEquals("a", childElements(container).get(1).getAttribute("id"));
    assertEquals(0, childElements(container).get(1).getChildNodes().getLength());
    assertEquals("b", childElements(container).get(2).getAttribute("id"));
    assertEquals(0, childElements(container).get(2).getChildNodes().getLength());
    assertEquals("textmoreend", container.getTextContent());
  }

  // ---------------------------------------------------------------------------
  // 4. Optional end tags & StopException unwinding
  // ---------------------------------------------------------------------------

  @ParameterizedTest
  @ValueSource(strings = { "p", "div", "table", "pre", "ul", "ol" })
  void paragraphImplicitlyClosedByStopTag(final String stopTag) throws Exception {
    final Element container = parseFragment("<p>one<" + stopTag + ">two</" + stopTag + ">");

    final List<Element> children = childElements(container);
    assertEquals(List.of("P", stopTag.toUpperCase()), childTagNames(container));
    assertEquals("one", children.get(0).getTextContent());
    assertEquals("two", children.get(1).getTextContent());
  }

  @Test
  void inlineElementRemainsNestedInsideParagraph() throws Exception {
    final Element container = parseFragment("<p>text<span>inline</span></p>");

    final List<Element> children = childElements(container);
    assertEquals(List.of("P"), childTagNames(container));
    assertEquals(List.of("SPAN"), childTagNames(children.get(0)));
    assertEquals("inline", childElements(children.get(0)).get(0).getTextContent());
  }

  @Test
  void listItemsImplicitlyClosePreviousListItem() throws Exception {
    final Element container = parseFragment("<ul><li>one<li>two<li>three</ul>");

    final Element ul = childElements(container).get(0);
    final List<Element> items = childElements(ul);
    assertEquals(List.of("LI", "LI", "LI"), childTagNames(ul));
    assertEquals("one", items.get(0).getTextContent());
    assertEquals("two", items.get(1).getTextContent());
    assertEquals("three", items.get(2).getTextContent());
  }

  @Test
  void definitionTermsAndDescriptionsImplicitlyCloseEachOther() throws Exception {
    final Element dtContainer = parseFragment("<dl><dt>a<dt>b</dl>");
    final Element dtList = childElements(dtContainer).get(0);
    assertEquals(List.of("DT", "DT"), childTagNames(dtList));
    assertEquals("a", childElements(dtList).get(0).getTextContent());
    assertEquals("b", childElements(dtList).get(1).getTextContent());

    final Element ddContainer = parseFragment("<dl><dd>x<dd>y</dl>");
    final Element ddList = childElements(ddContainer).get(0);
    assertEquals(List.of("DD", "DD"), childTagNames(ddList));
    assertEquals("x", childElements(ddList).get(0).getTextContent());
    assertEquals("y", childElements(ddList).get(1).getTextContent());
  }

  @Test
  void tableRowsAndCellsImplicitlyCloseViaMultiLevelStopUnwinding() throws Exception {
    final Element container = parseFragment("<table><tr><td>a<td>b<th>c<tr><td>d</table>");

    final Element table = childElements(container).get(0);
    final List<Element> rows = childElements(table);
    assertEquals(List.of("TR", "TR"), childTagNames(table));

    final List<Element> row1Cells = childElements(rows.get(0));
    assertEquals(List.of("TD", "TD", "TH"), childTagNames(rows.get(0)));
    assertEquals("a", row1Cells.get(0).getTextContent());
    assertEquals("b", row1Cells.get(1).getTextContent());
    assertEquals("c", row1Cells.get(2).getTextContent());

    final List<Element> row2Cells = childElements(rows.get(1));
    assertEquals(List.of("TD"), childTagNames(rows.get(1)));
    assertEquals("d", row2Cells.get(0).getTextContent());
  }

  @Test
  void selectOptionsImplicitlyClose() throws Exception {
    final Element container = parseFragment("<select><option value=\"1\">One<option value=\"2\">Two</select>");

    final Element select = childElements(container).get(0);
    final List<Element> options = childElements(select);
    assertEquals(List.of("OPTION", "OPTION"), childTagNames(select));
    assertEquals("1", options.get(0).getAttribute("value"));
    assertEquals("One", options.get(0).getTextContent());
    assertEquals("2", options.get(1).getAttribute("value"));
    assertEquals("Two", options.get(1).getTextContent());
  }

  @Test
  void anchorsImplicitlyCloseOnNextAnchor() throws Exception {
    final Element container = parseFragment("<a href=\"1\">one<a href=\"2\">two</a>");

    final List<Element> anchors = childElements(container);
    assertEquals(List.of("A", "A"), childTagNames(container));
    assertEquals("1", anchors.get(0).getAttribute("href"));
    assertEquals("one", anchors.get(0).getTextContent());
    assertEquals("2", anchors.get(1).getAttribute("href"));
    assertEquals("two", anchors.get(1).getTextContent());
  }

  @Test
  void unclosedHeadImplicitlyClosedByBody() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<html><head><title>T</title><body><p>hi</p></body></html>");

    final Element root = doc.getDocumentElement();
    assertEquals(List.of("HEAD", "BODY"), childTagNames(root));
    assertEquals("T", doc.getTitle());
    assertEquals(List.of("P"), childTagNames(childElements(root).get(1)));
  }

  @Test
  void selfClosingStopTagUnwindsWithoutEatingSubsequentText() throws Exception {
    final Element container = parseFragment("<p>before<div/>after");

    final List<Element> children = childElements(container);
    assertEquals(List.of("P", "DIV"), childTagNames(container));
    assertEquals("before", children.get(0).getTextContent());
    assertEquals(0, children.get(1).getChildNodes().getLength());
    assertEquals("after", container.getLastChild().getTextContent());
  }

  // ---------------------------------------------------------------------------
  // 5. Mismatched, stray, and unclosed tags
  // ---------------------------------------------------------------------------

  @Test
  void outerEndTagClosesUnclosedInnerElements() throws Exception {
    final Element container = parseFragment("<div><span><b>hi</div><p>next</p>");

    assertEquals(List.of("DIV", "P"), childTagNames(container));
    final Element div = childElements(container).get(0);
    final Element span = childElements(div).get(0);
    final Element bold = childElements(span).get(0);
    assertEquals("hi", bold.getTextContent());
    assertEquals("next", childElements(container).get(1).getTextContent());
  }

  @Test
  void strayClosingTagWithNoMatchingAncestorIsIgnored() throws Exception {
    final Element container = parseFragment("<div>hello</span>world</div>");

    assertEquals(List.of("DIV"), childTagNames(container));
    assertEquals("helloworld", childElements(container).get(0).getTextContent());
  }

  @Test
  void unclosedTagsAtEofClearModifyingKey() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<div><span>tail");

    final Element body = childElements(doc.getDocumentElement()).get(0);
    final Element div = childElements(body).get(0);
    final Element span = childElements(div).get(0);
    assertEquals("tail", span.getTextContent());
    assertEquals(Boolean.FALSE, doc.getUserData(HtmlParser.MODIFYING_KEY));
    assertEquals(Boolean.FALSE, div.getUserData(HtmlParser.MODIFYING_KEY));
    assertEquals(Boolean.FALSE, span.getUserData(HtmlParser.MODIFYING_KEY));
  }

  // ---------------------------------------------------------------------------
  // 6. Attributes
  // ---------------------------------------------------------------------------

  @Test
  void parsesQuotedSingleQuotedUnquotedAndSpacedAttributes() throws Exception {
    final Element container = parseFragment(
        "<div a=\"one\" b='say \"hi\"' c=plain d = \"spaced\" e='' f=\"\"></div>");

    final Element div = childElements(container).get(0);
    assertEquals("one", div.getAttribute("a"));
    assertEquals("say \"hi\"", div.getAttribute("b"));
    assertEquals("plain", div.getAttribute("c"));
    assertEquals("spaced", div.getAttribute("d"));
    assertEquals("", div.getAttribute("e"));
    assertEquals("", div.getAttribute("f"));
    assertNull(div.getAttribute("missing"));
  }

  @Test
  void parsesBooleanAndEmptyEqualsAttributes() throws Exception {
    final Element container = parseFragment("<input disabled checked><input disabled type=\"text\"><div a=></div>");

    final List<Element> children = childElements(container);
    final Element input1 = children.get(0);
    assertEquals("disabled", input1.getAttribute("disabled"));
    assertEquals("checked", input1.getAttribute("checked"));

    final Element input2 = children.get(1);
    assertEquals("disabled", input2.getAttribute("disabled"));
    assertEquals("text", input2.getAttribute("type"));

    final Element div = children.get(2);
    assertEquals("a", div.getAttribute("a"));
  }

  @Test
  void decodesEntitiesInAttributes() throws Exception {
    final Element container = parseFragment(
        "<a title=\"a &amp; b &lt; c &quot;d&quot; &#65;\" data-s='x &amp; y' data-u=1&amp;2></a>");

    final Element a = childElements(container).get(0);
    assertEquals("a & b < c \"d\" A", a.getAttribute("title"));
    assertEquals("x & y", a.getAttribute("data-s"));
    assertEquals("1&2", a.getAttribute("data-u"));
  }

  @Test
  void unquotedAttributeTrailingSlashIsPreservedAndNotSelfClosing() throws Exception {
    final Element container = parseFragment("<a href=http://example.test/>link</a>");

    final Element a = childElements(container).get(0);
    assertEquals("http://example.test/", a.getAttribute("href"));
    assertEquals("link", a.getTextContent());
  }

  @Test
  void truncatedAttributesAtEofDoNotFail() throws Exception {
    final Element c1 = parseFragment("<div id=\"abc");
    assertEquals("abc", childElements(c1).get(0).getAttribute("id"));

    final Element c2 = parseFragment("<input disabled");
    assertEquals("disabled", childElements(c2).get(0).getAttribute("disabled"));
  }

  @Test
  void attributeLookupIsCaseInsensitive() throws Exception {
    final Element container = parseFragment("<div ID=\"foo\" Data-Val=\"bar\"></div>");

    final Element div = childElements(container).get(0);
    assertEquals("foo", div.getAttribute("id"));
    assertEquals("bar", div.getAttribute("data-val"));
  }

  // ---------------------------------------------------------------------------
  // 7. Raw text elements (SCRIPT, STYLE, TEXTAREA), CDATA, and isDecodeEntities
  // ---------------------------------------------------------------------------

  @ParameterizedTest
  @CsvSource({
      "script, false",
      "SCRIPT, false",
      "style, false",
      "STYLE, false",
      "textarea, true",
      "TEXTAREA, true",
      "div, true",
      "p, true",
      "unknown, true"
  })
  void isDecodeEntitiesMatchesElementRules(final String tagName, final boolean expected) {
    assertEquals(expected, HtmlParser.isDecodeEntities(tagName));
  }

  @Test
  void scriptPreservesRawTextOperatorsAndEntitiesInHtmlMode() throws Exception {
    final Element container = parseFragment(
        "<script>if (a < b && c > d) { var s = \"<b>&amp;\"; }</script>");

    final Element script = childElements(container).get(0);
    assertEquals("SCRIPT", script.getTagName());
    assertEquals(0, childElements(script).size());
    assertEquals("if (a < b && c > d) { var s = \"<b>&amp;\"; }", script.getTextContent());
  }

  @Test
  void scriptMatchesUppercaseAndWhitespacePaddedEndTagsAndUnclosedEof() throws Exception {
    final Element c1 = parseFragment("<script>x = 1;</SCRIPT><p>after</p>");
    assertEquals(List.of("SCRIPT", "P"), childTagNames(c1));
    assertEquals("x = 1;", childElements(c1).get(0).getTextContent());

    final Element c2 = parseFragment("<script>y = 2;</ script ><p>after</p>");
    assertEquals(List.of("SCRIPT", "P"), childTagNames(c2));
    assertEquals("y = 2;", childElements(c2).get(0).getTextContent());

    final Element c3 = parseFragment("<script>unclosed()");
    assertEquals(List.of("SCRIPT"), childTagNames(c3));
    assertEquals("unclosed()", childElements(c3).get(0).getTextContent());
  }

  @Test
  void scriptDoesNotTreatCdataAsSpecialInHtmlMode() throws Exception {
    final Element container = parseFragment(
        "<script><![CDATA[var x = '</script>'; a[0] = b[1]; ]]> <!-- note --></script><p>after</p>");

    // "<![CDATA[" is not special in HTML mode, so the embedded "</script>" closes the element.
    final Element script = childElements(container).get(0);
    assertEquals("SCRIPT", script.getTagName());
    assertEquals("<![CDATA[var x = '", script.getTextContent());
  }

  @Test
  void scriptExtractsCdataAndPreservesNonCdataBangSequencesInXmlMode() throws Exception {
    final Element container = parseFragment(
        "<script><![CDATA[var x = '</script>'; a[0] = b[1]; ]]> <!-- note --></script><p>after</p>", true);

    assertEquals(List.of("SCRIPT", "P"), childTagNames(container));
    final Element script = childElements(container).get(0);
    assertEquals("var x = '</script>'; a[0] = b[1];  <!-- note -->", script.getTextContent());
  }

  static Stream<Arguments> rawTextCases() {
    return Stream.of(
        // HTML mode
        Arguments.of(false, "<style>/*<</style><p>after</p>", "style", "/*<"),
        Arguments.of(false, "<style>/*<<</style><p>after</p>", "style", "/*<<"),
        Arguments.of(false, "<style>x<<![CDATA[y]]></style><p>after</p>", "style", "x<<![CDATA[y]]>"),
        Arguments.of(false, "<style>a</div>b</style><p>after</p>", "style", "a</div>b"),
        Arguments.of(false, "<style>/*</x</style><p>after</p>", "style", "/*</x"),
        Arguments.of(false, "<style>a</</style><p>after</p>", "style", "a</"),
        Arguments.of(false, "<style>a</", "style", "a</"),
        Arguments.of(false, "<style>a</x", "style", "a</x"),
        Arguments.of(false, "<style>a<", "style", "a<"),
        Arguments.of(false, "<style>a<!b</style><p>after</p>", "style", "a<!b"),
        Arguments.of(false, "<style><![CDATA[x]]></style><p>after</p>", "style", "<![CDATA[x]]>"),
        Arguments.of(false, "<style><![CDATA[/*]]]></style><p>after</p>", "style", "<![CDATA[/*]]]>"),
        Arguments.of(false, "<style>#a[data-v=\"<![CDATA[x]]>\"] { display: none; }</style><p>after</p>", "style",
            "#a[data-v=\"<![CDATA[x]]>\"] { display: none; }"),
        Arguments.of(false, "<script>if (a<<b) x();</script><p>after</p>", "script", "if (a<<b) x();"),
        Arguments.of(false, "<textarea><![CDATA[&lt;]]></textarea><p>after</p>", "textarea", "<![CDATA[<]]>"),
        // XML mode
        Arguments.of(true, "<style><![CDATA[x]]></style><p>after</p>", "style", "x"),
        Arguments.of(true, "<style><![CDATA[/*]]]></style><p>after</p>", "style", "/*]"),
        Arguments.of(true, "<style><![CDATA[a]]]]></style><p>after</p>", "style", "a]]"),
        Arguments.of(true, "<style><![CDATA[/*]x]]></style><p>after</p>", "style", "/*]x"),
        Arguments.of(true, "<style><![CDATA[a]]x]]></style><p>after</p>", "style", "a]]x"),
        Arguments.of(true, "<style><![CDATA[a]b]]></style><p>after</p>", "style", "a]b"),
        Arguments.of(true, "<style><![CDATA[a]>b]]></style><p>after</p>", "style", "a]>b"),
        Arguments.of(true, "<style><![CDATA[a]", "style", "a]"),
        Arguments.of(true, "<style><![CDATA[a]]", "style", "a]]"),
        Arguments.of(true, "<style><![CDATA[abc</style>", "style", "abc</style>"),
        Arguments.of(true, "<style>a &lt; <![CDATA[&lt; ]]> &gt; b</style><p>after</p>", "style", "a < &lt;  > b"),
        Arguments.of(true, "<style><![CDATA[&amp;]]><![CDATA[&amp;]]>&amp;</style><p>after</p>", "style", "&amp;&amp;&"),
        Arguments.of(true, "<style>&l<![CDATA[t;]]></style><p>after</p>", "style", "&lt;"),
        Arguments.of(true, "<style><![CDATA[&lt]]>;</style><p>after</p>", "style", "&lt;"),
        Arguments.of(true, "<style>x<<![CDATA[y]]>z</style><p>after</p>", "style", "x<yz"),
        Arguments.of(true, "<style><![CDATA</style><p>after</p>", "style", "<![CDATA"),
        Arguments.of(true, "<style><![CDAT</style><p>after</p>", "style", "<![CDAT"),
        Arguments.of(true, "<style><![x</style><p>after</p>", "style", "<![x"),
        Arguments.of(true, "<style><!", "style", "<!"),
        Arguments.of(true, "<style><![CD", "style", "<![CD"),
        Arguments.of(true, "<style><![CDATA[]]></style><p>after</p>", "style", ""),
        Arguments.of(true, "<style><![CDATA[", "style", ""),
        Arguments.of(true, "<style>a</div>b</style><p>after</p>", "style", "a</div>b"),
        Arguments.of(true, "<style>/*</x</style><p>after</p>", "style", "/*</x"),
        Arguments.of(true, "<style>a</</style><p>after</p>", "style", "a</"),
        Arguments.of(true, "<textarea><![CDATA[&lt;]]></textarea><p>after</p>", "textarea", "&lt;"));
  }

  @ParameterizedTest
  @MethodSource("rawTextCases")
  void rawTextContentAndFollowingNode(final boolean xml, final String input, final String tag, final String expected)
      throws Exception {
    final Element container = parseFragment(input, xml);

    final List<Element> elements = childElements(container);
    assertEquals(tag, elements.get(0).getTagName().toLowerCase());
    assertEquals(expected, elements.get(0).getTextContent());
    if (input.contains("<p>after</p>")) {
      assertEquals(2, elements.size());
      assertEquals("after", elements.get(1).getTextContent());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = { "<style>a<", "<style>a</", "<style>a</x", "<style>a<!", "<style>a<![CDA", "<style><![CDATA[a",
      "<style><![CDATA[a]]" })
  void readErrorsInsideRawTextPropagate(final String prefix) {
    for (final boolean xml : new boolean[] { false, true }) {
      final Reader failing = new Reader() {
        private final StringReader head = new StringReader(prefix);

        @Override
        public int read(final char[] buf, final int off, final int len) throws IOException {
          final int n = head.read(buf, off, len);
          if (n == -1) {
            throw new IOException("boom");
          }
          return n;
        }

        @Override
        public void close() {
        }
      };
      final UserAgentContext ucontext = new FakeUserAgentContext();
      final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI,
          xml ? "application/xhtml+xml" : "text/html");
      final HtmlParser parser = new HtmlParser(ucontext, doc, null, null, null, xml, false);
      final IOException e = assertThrows(IOException.class, () -> parser.parse(failing, doc.createElement("DIV")));
      assertEquals("boom", e.getMessage());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = { "<style>a<", "<style>a</", "<style>a</x", "<style>a<!", "<style>a<![CD",
      "<style><![CDATA[a", "<style><![CDATA[a]]" })
  void rawTextDoesNotPerformRedundantReadAfterEof(final String input) throws Exception {
    for (final boolean xml : new boolean[] { false, true }) {
      final int[] eofReads = new int[1];
      final Reader counting = new Reader() {
        private final StringReader head = new StringReader(input);

        @Override
        public int read(final char[] buf, final int off, final int len) throws IOException {
          final int n = head.read(buf, off, len);
          if (n == -1) {
            eofReads[0]++;
          }
          return n;
        }

        @Override
        public void close() {
        }
      };
      final UserAgentContext ucontext = new FakeUserAgentContext();
      final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI,
          xml ? "application/xhtml+xml" : "text/html");
      final HtmlParser parser = new HtmlParser(ucontext, doc, null, null, null, xml, false);
      parser.parse(counting, doc.createElement("DIV"));
      assertEquals(1, eofReads[0], "xml=" + xml + " input=" + input);
    }
  }

  @Test
  void skippedNoscriptContentIsConsumedWithoutDecodingEntities() throws Exception {
    // Scripting is enabled, so the noscript content is discarded; malformed entities in it must not break parsing.
    final UserAgentContext ucontext = new FakeUserAgentContext().withScriptingEnabled(true);
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "application/xhtml+xml");
    final Element container = doc.createElement("DIV");
    new HtmlParser(ucontext, doc, null, null, null, true, false)
        .parse(new StringReader("<noscript>&#xZZ;<![CDATA[x]]>&#99999999999;</noscript><p>after</p>"), container);

    assertEquals(List.of("NOSCRIPT", "P"), childTagNames(container));
    assertEquals("", childElements(container).get(0).getTextContent());
    assertEquals("after", childElements(container).get(1).getTextContent());
  }

  @Test
  void skippedNoscriptHandlesEdgeSequencesInHtmlAndXmlModes() throws Exception {
    final UserAgentContext ucontext = new FakeUserAgentContext().withScriptingEnabled(true);

    final HTMLDocumentImpl htmlDoc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final Element c1 = htmlDoc.createElement("DIV");
    new HtmlParser(ucontext, htmlDoc, null, null, null, false, false)
        .parse(new StringReader("<noscript>a<<b</noscript><p>after</p>"), c1);
    assertEquals(List.of("NOSCRIPT", "P"), childTagNames(c1));
    assertEquals("", childElements(c1).get(0).getTextContent());
    assertEquals("after", childElements(c1).get(1).getTextContent());

    final Element c2 = htmlDoc.createElement("DIV");
    new HtmlParser(ucontext, htmlDoc, null, null, null, false, false)
        .parse(new StringReader("<noscript>a</x</noscript><p>after</p>"), c2);
    assertEquals(List.of("NOSCRIPT", "P"), childTagNames(c2));
    assertEquals("", childElements(c2).get(0).getTextContent());
    assertEquals("after", childElements(c2).get(1).getTextContent());

    final Element c3 = htmlDoc.createElement("DIV");
    new HtmlParser(ucontext, htmlDoc, null, null, null, false, false)
        .parse(new StringReader("<noscript>a</x"), c3);
    assertEquals(List.of("NOSCRIPT"), childTagNames(c3));
    assertEquals("", childElements(c3).get(0).getTextContent());

    final HTMLDocumentImpl xmlDoc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "application/xhtml+xml");
    final Element c4 = xmlDoc.createElement("DIV");
    new HtmlParser(ucontext, xmlDoc, null, null, null, true, false)
        .parse(new StringReader("<noscript><![CDATA[</noscript>]]></noscript><p>after</p>"), c4);
    assertEquals(List.of("NOSCRIPT", "P"), childTagNames(c4));
    assertEquals("", childElements(c4).get(0).getTextContent());
    assertEquals("after", childElements(c4).get(1).getTextContent());
  }

  @Test
  void loadResetsXhtmlDoctypeAndUsesContentTypeOnReload() throws Exception {
    final WritableLineReader reader = new WritableLineReader(new StringReader(
        "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" "
            + "\"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\">"
            + "<html><body><p>first</p></body></html>"));
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, reader, TEST_URI, "text/html");

    doc.load(false);
    assertNotNull(doc.getDoctype());
    assertTrue(doc.isXML());
    assertFalse(doc.isXMLContentType());

    reader.write("<html><body><style><![CDATA[p { color: red }]]></style><p>second</p></body></html>");
    doc.load(true);

    assertNull(doc.getDoctype());
    assertFalse(doc.isXML());
    assertFalse(doc.isXMLContentType());
    assertEquals("<![CDATA[p { color: red }]]>", doc.getElementsByTagName("style").item(0).getTextContent());
    assertEquals("second", doc.getElementsByTagName("p").item(0).getTextContent());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "application/xhtml+xml",
      "application/xhtml+xml; charset=utf-8",
      " APPLICATION/XHTML+XML ; charset=UTF-8 ",
      "application/xml",
      "application/xml; charset=ISO-8859-1",
      "TEXT/XML",
      "text/xml; charset=utf-8",
      "image/svg+xml",
      "image/svg+xml; charset=utf-8",
      "application/atom+xml; type=entry"
  })
  void isXMLContentTypeMatchesXmlMimeTypesIgnoringCaseAndParameters(final String contentType) {
    assertTrue(HTMLDocumentImpl.isXMLContentType(contentType));
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, TEST_URI, contentType);
    assertTrue(doc.isXMLContentType());
    assertTrue(doc.isXML());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "",
      "   ",
      "text/html",
      "text/html; charset=utf-8",
      "text/plain",
      "+xml",
      "/+xml",
      "application/+xml",
      "application/a/b+xml",
      "application/xhtml+xml-extra"
  })
  void isXMLContentTypeRejectsNonXmlMimeTypes(final String contentType) {
    assertFalse(HTMLDocumentImpl.isXMLContentType(contentType));
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, TEST_URI, contentType);
    assertFalse(doc.isXMLContentType());
    assertFalse(doc.isXML());
  }

  @Test
  void isXMLContentTypeRejectsNull() {
    assertFalse(HTMLDocumentImpl.isXMLContentType(null));
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, TEST_URI, null);
    assertFalse(doc.isXMLContentType());
    assertFalse(doc.isXML());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "application/xhtml+xml; charset=utf-8",
      "APPLICATION/XHTML+XML; charset=UTF-8",
      "image/svg+xml; charset=utf-8",
      "application/xml; charset=utf-8"
  })
  void documentBuilderLoadUsesXmlModeForParameterizedXmlContentTypes(final String contentType) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(new FakeUserAgentContext());
    final InputSourceImpl is = new InputSourceImpl(
        new StringReader("<html><Body><style><![CDATA[p { color: red }]]></style><CustomTag>ok</CustomTag></Body></html>"),
        TEST_URI);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, contentType);
    assertTrue(doc.isXMLContentType());
    assertTrue(doc.isXML());

    doc.load();
    final Element root = doc.getDocumentElement();
    assertEquals("html", root.getNodeName());
    final Element body = childElements(root).get(0);
    assertEquals("Body", body.getNodeName());
    assertEquals("p { color: red }", childElements(body).get(0).getTextContent());
    assertEquals("CustomTag", childElements(body).get(1).getNodeName());
  }

  @Test
  void documentWriteIgnoresXhtmlDoctypeInHtmlDocuments() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" "
        + "\"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\"><html><body></body></html>");
    assertTrue(doc.isXML());
    assertFalse(doc.isXMLContentType());

    doc.open();
    doc.write("<style><![CDATA[p { color: red }]]></style><p>after</p>");
    doc.close();

    assertEquals("<![CDATA[p { color: red }]]>", doc.getElementsByTagName("style").item(0).getTextContent());
    assertEquals("after", doc.getElementsByTagName("p").item(0).getTextContent());
  }

  @Test
  void documentWriteUnwrapsCdataOnlyForXmlContentType() {
    final String markup = "<style><![CDATA[p { color: red }]]></style><p>after</p>";
    for (final String[] c : new String[][] {
        { "text/html", "<![CDATA[p { color: red }]]>" },
        { "text/html; charset=utf-8", "<![CDATA[p { color: red }]]>" },
        { "application/xhtml+xml", "p { color: red }" },
        { "application/xhtml+xml; charset=utf-8", "p { color: red }" }
    }) {
      final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, TEST_URI, c[0]);
      doc.open();
      doc.write(markup);
      doc.close();

      assertEquals(c[1], doc.getElementsByTagName("style").item(0).getTextContent(), c[0]);
      assertEquals("after", doc.getElementsByTagName("p").item(0).getTextContent(), c[0]);
    }

    final HTMLDocumentImpl emptyDoc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, TEST_URI, "text/html");
    emptyDoc.open();
    emptyDoc.write("");
    emptyDoc.write(null);
    emptyDoc.close();
  }

  @Test
  void setInnerHtmlIgnoresXhtmlDoctypeInHtmlDocuments() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" "
        + "\"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\"><html><body><div id=\"t\"></div></body></html>");
    final HTMLElementImpl target = (HTMLElementImpl) doc.getElementById("t");

    target.setInnerHTML("<style><![CDATA[p { color: red }]]></style>");

    // The document was loaded as text/html, so the fragment is parsed with HTML rules as well.
    assertEquals("<![CDATA[p { color: red }]]>", childElements(target).get(0).getTextContent());
  }

  @Test
  void setInnerHtmlUnwrapsCdataOnlyForXmlContentType() throws Exception {
    final String fragment = "<style><![CDATA[p { color: red }]]></style><p>after</p>";
    for (final String[] c : new String[][] {
        { "text/html", "<![CDATA[p { color: red }]]>" },
        { "text/html; charset=utf-8", "<![CDATA[p { color: red }]]>" },
        { "application/xhtml+xml", "p { color: red }" },
        { "application/xhtml+xml; charset=utf-8", "p { color: red }" },
        { "APPLICATION/XHTML+XML; charset=UTF-8", "p { color: red }" },
        { "image/svg+xml; charset=utf-8", "p { color: red }" }
    }) {
      final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, TEST_URI, c[0]);
      final HTMLElementImpl target = (HTMLElementImpl) doc.createElement("div");
      target.setInnerHTML(fragment);

      assertEquals(c[1], childElements(target).get(0).getTextContent(), c[0]);
      assertEquals("after", childElements(target).get(1).getTextContent(), c[0]);
    }
  }

  @Test
  void stylePreservesRawCssWithoutChildElementsOrEntityDecodingInHtmlMode() throws Exception {
    final Element container = parseFragment(
        "<style>div > p { content: \"<b>&amp;\"; }</style>");

    final Element style = childElements(container).get(0);
    assertEquals("STYLE", style.getTagName());
    assertEquals(0, childElements(style).size());
    assertEquals("div > p { content: \"<b>&amp;\"; }", style.getTextContent());
  }

  @Test
  void textareaKeepsLiteralTagsAsTextAndDecodesEntities() throws Exception {
    final Element container = parseFragment("<textarea><b>1 &lt; 2 &amp; &#65;<br/></textarea>");

    final Element textarea = childElements(container).get(0);
    assertEquals("TEXTAREA", textarea.getTagName());
    assertEquals(0, childElements(textarea).size());
    assertEquals(1, textarea.getChildNodes().getLength());
    assertEquals("<b>1 < 2 & A<br/>", textarea.getTextContent());
  }

  @Test
  void xmlModeDecodesEntitiesInsideScriptAndStyle() throws Exception {
    final HTMLDocumentImpl doc = parseXml(
        "<html><head><style>a &lt; b &amp; c</style><script>x &lt; y &amp; z</script></head></html>");

    final Element head = childElements(doc.getDocumentElement()).get(0);
    final List<Element> headChildren = childElements(head);
    assertEquals("a < b & c", headChildren.get(0).getTextContent());
    assertEquals("x < y & z", headChildren.get(1).getTextContent());
  }

  @Test
  void nonCdataBangInsideStylePreservesLessThanAndFollowingChar() throws Exception {
    final Element container = parseFragment("<style>#fail1[data-v=\"<!\"] { display: none; }</style>");

    assertEquals(List.of("STYLE"), childTagNames(container));
    assertEquals("#fail1[data-v=\"<!\"] { display: none; }", childElements(container).get(0).getTextContent());
  }

  @Test
  void nonCdataCdoCommentInsideStylePreservesVerbatimText() throws Exception {
    final Element container = parseFragment("<style><!--\n  #fail2 { display: none; }\n  --></style>");

    assertEquals(List.of("STYLE"), childTagNames(container));
    assertEquals("<!--\n  #fail2 { display: none; }\n  -->", childElements(container).get(0).getTextContent());
  }

  @Test
  void cdoWrappedStyleSheetIsParsedCleanlyByJStyleParser() throws Exception {
    final UserAgentContext ucontext = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><style><!--\n  #fail2 { display: none; }\n  --></style></head>"
            + "<body><div id=\"fail2\"></div></body></html>",
        ucontext);

    final HTMLStyleElementImpl styleEl = (HTMLStyleElementImpl) doc.getElementsByTagName("STYLE").item(0);
    assertNotNull(styleEl);
    final JStyleSheetWrapper sheet = (JStyleSheetWrapper) styleEl.getSheet();
    assertNotNull(sheet);
    assertNotNull(sheet.getJStyleSheet());
    assertEquals(1, sheet.getJStyleSheet().size());

    final HTMLElementImpl fail2 = (HTMLElementImpl) doc.getElementById("fail2");
    assertNotNull(fail2);
    assertEquals("none", fail2.getCurrentStyle().getDisplay());
  }

  @Test
  void nonCdataBangImmediatelyBeforeEndTagDoesNotSwallowEndTag() throws Exception {
    final Element styleSimple = parseFragment("<style>/*<!</style><style>#fail3 { display: none; }</style>");
    assertEquals(List.of("STYLE", "STYLE"), childTagNames(styleSimple));
    assertEquals("/*<!", childElements(styleSimple).get(0).getTextContent());
    assertEquals("#fail3 { display: none; }", childElements(styleSimple).get(1).getTextContent());

    final Element stylePartialCdata = parseFragment(
        "<style>/*<![CD</style><style>#fail4 { display: none; }</style>");
    assertEquals(List.of("STYLE", "STYLE"), childTagNames(stylePartialCdata));
    assertEquals("/*<![CD", childElements(stylePartialCdata).get(0).getTextContent());
    assertEquals("#fail4 { display: none; }", childElements(stylePartialCdata).get(1).getTextContent());

    final Element textarea = parseFragment("<textarea><!</textarea><style>#fail5 { display: none; }</style>");
    assertEquals(List.of("TEXTAREA", "STYLE"), childTagNames(textarea));
    assertEquals("<!", childElements(textarea).get(0).getTextContent());
    assertEquals("#fail5 { display: none; }", childElements(textarea).get(1).getTextContent());

    final Element script = parseFragment("<script>/*<!</script><p>after</p>");
    assertEquals(List.of("SCRIPT", "P"), childTagNames(script));
    assertEquals("/*<!", childElements(script).get(0).getTextContent());
    assertEquals("after", childElements(script).get(1).getTextContent());
  }

  @Test
  void nonCdataBangAtEofAndConsecutiveBangsInRawText() throws Exception {
    final Element eofBang = parseFragment("<style><!");
    assertEquals(List.of("STYLE"), childTagNames(eofBang));
    assertEquals("<!", childElements(eofBang).get(0).getTextContent());

    final Element eofPartialCdata = parseFragment("<style><![CD");
    assertEquals(List.of("STYLE"), childTagNames(eofPartialCdata));
    assertEquals("<![CD", childElements(eofPartialCdata).get(0).getTextContent());

    final Element consecutiveBangs = parseFragment("<style><!<!</style><p>ok</p>");
    assertEquals(List.of("STYLE", "P"), childTagNames(consecutiveBangs));
    assertEquals("<!<!", childElements(consecutiveBangs).get(0).getTextContent());
    assertEquals("ok", childElements(consecutiveBangs).get(1).getTextContent());
  }

  // ---------------------------------------------------------------------------
  // 8. <noscript> handling
  // ---------------------------------------------------------------------------

  @Test
  void noscriptParsesChildrenWhenScriptingDisabled() throws Exception {
    final FakeUserAgentContext ua = new FakeUserAgentContext().withScriptingEnabled(false);
    final Element container = parseFragment("<noscript><p>Fallback</p></noscript>", ua);

    final Element noscript = childElements(container).get(0);
    assertEquals("NOSCRIPT", noscript.getTagName());
    assertEquals(List.of("P"), childTagNames(noscript));
    assertEquals("Fallback", childElements(noscript).get(0).getTextContent());
  }

  @Test
  void noscriptIgnoresContentWhenScriptingEnabledOrContextNull() throws Exception {
    final FakeUserAgentContext scriptingOn = new FakeUserAgentContext().withScriptingEnabled(true);
    final Element c1 = parseFragment("<noscript><p>Fallback</p></noscript><span>after</span>", scriptingOn);
    assertEquals(List.of("NOSCRIPT", "SPAN"), childTagNames(c1));
    assertEquals(0, childElements(c1).get(0).getChildNodes().getLength());
    assertEquals("after", childElements(c1).get(1).getTextContent());

    final Element c2 = parseFragment("<noscript><p>Fallback</p></noscript><span>after</span>", null);
    assertEquals(List.of("NOSCRIPT", "SPAN"), childTagNames(c2));
    assertEquals(0, childElements(c2).get(0).getChildNodes().getLength());
    assertEquals("after", childElements(c2).get(1).getTextContent());
  }

  // ---------------------------------------------------------------------------
  // 9. Entity decoding
  // ---------------------------------------------------------------------------

  static Stream<Arguments> entityCases() {
    return Stream.of(
        Arguments.of("&amp;", "&"),
        Arguments.of("&lt;", "<"),
        Arguments.of("&gt;", ">"),
        Arguments.of("&quot;", "\""),
        Arguments.of("&nbsp;", "\u00A0"),
        Arguments.of("&copy;", "\u00A9"),
        Arguments.of("&mdash;", "\u2014"),
        Arguments.of("&euro;", "\u20AC"),
        Arguments.of("&alpha;", "\u03B1"),
        Arguments.of("&Alpha;", "\u0391"),
        Arguments.of("&Agrave;", "\u00C0"),
        Arguments.of("&agrave;", "\u00E0"),
        Arguments.of("&AMP;", "&"),
        Arguments.of("&LT;", "<"),
        Arguments.of("&NBSP;", "\u00A0"),
        Arguments.of("&#65;", "A"),
        Arguments.of("&#169;", "\u00A9"),
        Arguments.of("&#8364;", "\u20AC"),
        Arguments.of("&#x41;", "A"),
        Arguments.of("&#X41;", "A"),
        Arguments.of("&#x20ac;", "\u20AC"),
        Arguments.of("&notanentity;", "&notanentity;"),
        Arguments.of("a & b", "a & b"),
        Arguments.of("1 &lt; 2 &amp;&amp; 3 &gt; 1", "1 < 2 && 3 > 1")
    );
  }

  @ParameterizedTest
  @MethodSource("entityCases")
  void decodesNamedAndNumericEntities(final String input, final String expected) throws Exception {
    final Element container = parseFragment("<span>" + input + "</span>");

    assertEquals(expected, childElements(container).get(0).getTextContent());
  }

  @Test
  void invalidNumericEntityProducesNulCharWithoutThrowing() throws Exception {
    final Element container = parseFragment("<span>&#notanumber;</span>");

    assertEquals("\u0000", childElements(container).get(0).getTextContent());
  }

  // ---------------------------------------------------------------------------
  // 10. Comments, DOCTYPE, PIs, stray '<', MODIFYING_KEY hooks, InputStreams
  // ---------------------------------------------------------------------------

  @Test
  void parsesCommentsWithDashesEntitiesAndUnclosedEof() throws Exception {
    final Element container = parseFragment(
        "<!-- hello --><!-- a - b --><!-- hi ----><!-- a -- b --><!-- a &amp; b -->");

    final NodeList nodes = container.getChildNodes();
    assertEquals(5, nodes.getLength());
    assertEquals(" hello ", ((Comment) nodes.item(0)).getData());
    assertEquals(" a - b ", ((Comment) nodes.item(1)).getData());
    assertEquals(" hi ", ((Comment) nodes.item(2)).getData());
    assertEquals(" a -- b ", ((Comment) nodes.item(3)).getData());
    assertEquals(" a & b ", ((Comment) nodes.item(4)).getData());

    final Element unclosed = parseFragment("<!-- unclosed");
    assertEquals(1, unclosed.getChildNodes().getLength());
    assertEquals(" unclosed", ((Comment) unclosed.getFirstChild()).getData());
  }

  @Test
  void parsesXhtmlStrictDoctypeSetsXmlModeAndDisablesNeedRoot() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" "
            + "\"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\">"
            + "<html><head><title>X</title></head><body><Custom>ok</Custom></body></html>");

    final DocumentType doctype = doc.getDoctype();
    assertNotNull(doctype);
    assertEquals("html", doctype.getName());
    assertEquals("-//W3C//DTD XHTML 1.0 Strict//EN", doctype.getPublicId());
    assertEquals("http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd", doctype.getSystemId());
    assertTrue(doc.isXML());

    final Element root = doc.getDocumentElement();
    assertEquals("html", root.getNodeName());
    final Element body = childElements(root).get(1);
    assertEquals("Custom", childElements(body).get(0).getNodeName());
  }

  @Test
  void parsesHtml4PublicDoctypeWithoutXmlMode() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.01 Transitional//EN\" "
            + "\"http://www.w3.org/TR/html4/loose.dtd\">"
            + "<html><body><p>ok</p></body></html>");

    final DocumentType doctype = doc.getDoctype();
    assertNotNull(doctype);
    assertEquals("HTML", doctype.getName());
    assertEquals("-//W3C//DTD HTML 4.01 Transitional//EN", doctype.getPublicId());
    assertEquals("http://www.w3.org/TR/html4/loose.dtd", doctype.getSystemId());
    assertFalse(doc.isXML());
  }

  @Test
  void parsesHtml5DoctypeAndSkipsUnknownBangDeclarations() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<!DOCTYPE html><!ENTITY foo \"bar\"><html><body><p>ok</p></body></html>");

    assertNull(doc.getDoctype());
    assertFalse(doc.isXML());
    assertEquals("HTML", doc.getDocumentElement().getTagName());
    assertEquals("ok", doc.getDocumentElement().getTextContent());
  }

  @Test
  void parsesProcessingInstructions() throws Exception {
    final Element container = parseFragment("<?xml version=\"1.0\"?><?custom key=\"val\"?>");

    final NodeList nodes = container.getChildNodes();
    assertEquals(2, nodes.getLength());
    final ProcessingInstruction pi1 = (ProcessingInstruction) nodes.item(0);
    assertEquals("xml", pi1.getTarget());
    assertEquals("version=\"1.0\"?", pi1.getData());

    final ProcessingInstruction pi2 = (ProcessingInstruction) nodes.item(1);
    assertEquals("custom", pi2.getTarget());
    assertEquals("key=\"val\"?", pi2.getData());
  }

  @Test
  void handlesStrayLessThanCharacters() throws Exception {
    final Element c1 = parseFragment("<div>1 < 2 and 3 < 4</div>");
    assertEquals("1 < 2 and 3 < 4", childElements(c1).get(0).getTextContent());

    final Element c2 = parseFragment("<div>a <<<span>b</span></div>");
    final Element div2 = childElements(c2).get(0);
    assertEquals(List.of("SPAN"), childTagNames(div2));
    assertEquals(3, div2.getChildNodes().getLength());
    assertEquals("a ", ((Text) div2.getChildNodes().item(0)).getData());
    assertEquals("<<", ((Text) div2.getChildNodes().item(1)).getData());
    assertEquals("b", childElements(div2).get(0).getTextContent());

    final Element c3 = parseFragment("<div>abc<</div>");
    // Trailing '<' at EOF before closing tag or standalone EOF
    assertNotNull(c3.getFirstChild());
    final Element c4 = parseFragment("<div>abc<");
    assertEquals("abc", childElements(c4).get(0).getTextContent());
  }

  @Test
  void baseTagSetsDocumentBaseUriAndTargetOnModifyingFalse() throws Exception {
    final HTMLDocumentImpl doc = parseHtml(
        "<html><head><base href=\"http://example.test/sub/\" target=\"_blank\"></head><body></body></html>");

    assertEquals("http://example.test/sub/", doc.getBaseURI());
    assertEquals("_blank", doc.getDefaultTarget());
    assertEquals(Boolean.FALSE, doc.getUserData(HtmlParser.MODIFYING_KEY));
  }

  @Test
  void parsesInputStreamDefaultIso88591AndExplicitUtf8() throws Exception {
    final UserAgentContext ucontext = new FakeUserAgentContext();

    final HTMLDocumentImpl isoDoc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final HtmlParser isoParser = new HtmlParser(ucontext, isoDoc);
    isoParser.parse(new ByteArrayInputStream(new byte[] { '<', 'p', '>', (byte) 0xE9, '<', '/', 'p', '>' }));
    assertEquals("\u00E9", isoDoc.getDocumentElement().getTextContent());

    final HTMLDocumentImpl utfDoc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final HtmlParser utfParser = new HtmlParser(ucontext, utfDoc);
    final String utfText = "caf\u00E9 \u2014 \u65E5\u672C\u8A9E";
    utfParser.parse(new ByteArrayInputStream(("<p>" + utfText + "</p>").getBytes(StandardCharsets.UTF_8)), "UTF-8");
    assertEquals(utfText, utfDoc.getDocumentElement().getTextContent());

    final HTMLDocumentImpl badDoc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final HtmlParser badParser = new HtmlParser(ucontext, badDoc);
    assertThrows(
        UnsupportedEncodingException.class,
        () -> badParser.parse(new ByteArrayInputStream(new byte[0]), "NO_SUCH_CHARSET"));
  }

  @Test
  void parsesInlineSvgWithSelfClosingShapesNestedSvgAndTrailingSibling() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <body>
            <svg id="root" width="24" height="24" viewBox="0 0 24 24">
              <defs><rect id="d" width="4" height="4"/></defs>
              <g><path d="M0 0 L10 10"/><rect x="0" y="0" width="10" height="10" /><g/></g>
              <svg id="nested" x="4" y="4" width="10" height="10"><circle cx="5" cy="5" r="4"/></svg>
            </svg>
            <p id="after">OK</p>
          </body>
        </html>
        """);

    final Element svg = doc.getElementById("root");
    assertTrue(svg instanceof HTMLSvgElementImpl);
    assertEquals(List.of("DEFS", "G", "SVG"), childTagNames(svg));

    final Element g = childElements(svg).get(1);
    assertEquals(List.of("PATH", "RECT", "G"), childTagNames(g));
    assertEquals("M0 0 L10 10", childElements(g).get(0).getAttribute("d"));

    final Element nested = doc.getElementById("nested");
    assertTrue(nested instanceof HTMLSvgElementImpl);
    assertEquals(List.of("CIRCLE"), childTagNames(nested));

    final Element after = doc.getElementById("after");
    assertNotNull(after);
    assertEquals("OK", after.getTextContent());
  }
}
