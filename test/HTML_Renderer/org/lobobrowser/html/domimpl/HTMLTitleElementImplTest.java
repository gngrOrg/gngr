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
package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.html.io.WritableLineReader;
import org.lobobrowser.html.parser.HtmlParser;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.xml.sax.SAXException;

class HTMLTitleElementImplTest {

  private static final String TEST_URI = "http://example.test/";

  private static HTMLDocumentImpl parseHtml(final String html) throws IOException, SAXException {
    final UserAgentContext ucontext = new FakeUserAgentContext();
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "text/html");
    final HtmlParser parser = new HtmlParser(ucontext, doc);
    parser.parse(new StringReader(html));
    return doc;
  }

  private static HTMLDocumentImpl parseSvg(final String svg) throws IOException, SAXException {
    final UserAgentContext ucontext = new FakeUserAgentContext();
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, TEST_URI, "image/svg+xml");
    final HtmlParser parser = new HtmlParser(ucontext, doc, null, null, null, true, false);
    parser.parse(new StringReader(svg));
    return doc;
  }

  @Test
  void inlineSvgTitlesDoNotOverwriteHeadTitle() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head><title>Page Title</title></head>
          <body>
            <svg><title>Social Icon</title></svg>
            <svg><g><title>Nested Icon</title></g></svg>
            <svg:svg><svg:title>Prefixed Icon</svg:title></svg:svg>
          </body>
        </html>
        """);

    assertEquals("Page Title", doc.getTitle());
  }

  @Test
  void inlineSvgTitleWithoutHeadTitleLeavesDocumentTitleNull() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head></head>
          <body>
            <svg><title>Video Icon</title></svg>
          </body>
        </html>
        """);

    assertNull(doc.getTitle());
  }

  @ParameterizedTest
  @ValueSource(strings = { "svg", "math", "mathml", "template", "iframe" })
  void titlesInsideNonHtmlContainersAreIgnored(final String containerTag) throws Exception {
    final HTMLDocumentImpl withoutHeadTitle = parseHtml(
        "<html><head></head><body><" + containerTag + "><title>Ignored</title></" + containerTag + "></body></html>");
    assertNull(withoutHeadTitle.getTitle());

    final HTMLDocumentImpl beforeHeadTitle = parseHtml(
        "<html><body><" + containerTag + "><title>Ignored</title></" + containerTag + "></body>"
            + "<head><title>Page Title</title></head></html>");
    assertEquals("Page Title", beforeHeadTitle.getTitle());
  }

  @Test
  void firstHtmlTitleWins() throws Exception {
    final HTMLDocumentImpl multipleInHead = parseHtml("""
        <html>
          <head>
            <title>First</title>
            <title>Second</title>
          </head>
          <body></body>
        </html>
        """);
    assertEquals("First", multipleInHead.getTitle());

    final HTMLDocumentImpl headAndBody = parseHtml("""
        <html>
          <head><title>Head Title</title></head>
          <body><title>Body Title</title></body>
        </html>
        """);
    assertEquals("Head Title", headAndBody.getTitle());
  }

  @Test
  void emptyFirstTitlePreventsLaterTitlesFromOverwriting() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head><title></title></head>
          <body>
            <title>Later</title>
            <svg><title>Icon</title></svg>
          </body>
        </html>
        """);

    assertEquals("", doc.getTitle());
  }

  @Test
  void bodyHtmlTitleSetsTitleWhenHeadHasNone() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("""
        <html>
          <head></head>
          <body><title>Body Title</title></body>
        </html>
        """);

    assertEquals("Body Title", doc.getTitle());
  }

  @Test
  void standaloneSvgUsesOnlyFirstDirectChildTitle() throws Exception {
    final HTMLDocumentImpl svgWithTitle = parseSvg("""
        <svg xmlns="http://www.w3.org/2000/svg">
          <title>Chart Title</title>
          <title>Second Title</title>
          <g><title>Nested Title</title></g>
        </svg>
        """);
    assertEquals("Chart Title", svgWithTitle.getTitle());

    final HTMLDocumentImpl svgWithOnlyNestedTitle = parseSvg("""
        <svg xmlns="http://www.w3.org/2000/svg">
          <g><title>Nested Title</title></g>
        </svg>
        """);
    assertNull(svgWithOnlyNestedTitle.getTitle());
  }

  @Test
  void setInnerHtmlRespectsDetachedNodesAndExistingTitle() throws Exception {
    final HTMLDocumentImpl docWithoutTitle = parseHtml("<html><head></head><body></body></html>");
    final HTMLElementImpl detachedDiv = (HTMLElementImpl) docWithoutTitle.createElement("div");
    detachedDiv.setInnerHTML("<title>Detached</title>");
    assertNull(docWithoutTitle.getTitle());

    final HTMLElementImpl bodyWithoutTitle = (HTMLElementImpl) docWithoutTitle.getBody();
    bodyWithoutTitle.setInnerHTML("<svg><title>Icon</title></svg>");
    assertNull(docWithoutTitle.getTitle());

    final HTMLDocumentImpl docWithTitle = parseHtml("""
        <html>
          <head><title>Original</title></head>
          <body></body>
        </html>
        """);
    final HTMLElementImpl bodyWithTitle = (HTMLElementImpl) docWithTitle.getBody();
    bodyWithTitle.setInnerHTML("<title>Injected</title><svg><title>Icon</title></svg>");
    assertEquals("Original", docWithTitle.getTitle());
  }

  @Test
  void normalizesAsciiWhitespaceInTitle() throws Exception {
    final HTMLDocumentImpl doc = parseHtml("<html><head><title>  Multi\n\t  Line\r\fTitle  </title></head></html>");

    assertEquals("Multi Line Title", doc.getTitle());
  }

  @Test
  void documentReloadResetsAndReappliesTitle() throws Exception {
    final WritableLineReader reader = new WritableLineReader(
        new StringReader("<html><head><title>First Doc</title></head><body></body></html>"));
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(new FakeUserAgentContext(), null, reader, TEST_URI, "text/html");

    doc.load(false);
    assertEquals("First Doc", doc.getTitle());

    reader.write("<html><head><title>Second Doc</title></head><body><svg><title>Icon</title></svg></body></html>");
    doc.load(true);
    assertEquals("Second Doc", doc.getTitle());
  }
}
