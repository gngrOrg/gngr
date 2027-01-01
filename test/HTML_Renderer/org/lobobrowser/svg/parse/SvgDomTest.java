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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.parser.HtmlParser;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class SvgDomTest {

  private static Document parseXml(final String xml, final boolean namespaceAware) throws Exception {
    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(namespaceAware);
    return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
  }

  private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
    final UserAgentContext ucontext = new FakeUserAgentContext();
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ucontext, null, null, "http://example.test/", "text/html");
    final HtmlParser parser = new HtmlParser(ucontext, doc);
    parser.parse(new StringReader(html));
    return doc;
  }

  @Test
  void localTagNameHandlesNullXmlPrefixedAndHtmlElements() throws Exception {
    assertEquals("", SvgDom.localTagName(null));

    final Document xmlNs = parseXml("""
        <svg:svg xmlns:svg="http://www.w3.org/2000/svg">
          <svg:path d="M0 0"/>
          <Rect/>
        </svg:svg>
        """, true);
    final Element root = xmlNs.getDocumentElement();
    assertEquals("svg", SvgDom.localTagName(root));
    assertEquals("path", SvgDom.localTagName((Element) root.getElementsByTagNameNS("http://www.w3.org/2000/svg", "path").item(0)));
    assertEquals("rect", SvgDom.localTagName((Element) root.getElementsByTagName("Rect").item(0)));

    final Document xmlNoNs = parseXml("<svg:svg><svg:G/></svg:svg>", false);
    assertEquals("svg", SvgDom.localTagName(xmlNoNs.getDocumentElement()));
    assertEquals("g", SvgDom.localTagName((Element) xmlNoNs.getDocumentElement().getElementsByTagName("svg:G").item(0)));

    final HTMLDocumentImpl htmlDoc = parseHtml("<html><body><svg><PATH d=\"M0 0\"></PATH></svg></body></html>");
    final Element htmlSvg = (Element) htmlDoc.getElementsByTagName("svg").item(0);
    final Element htmlPath = (Element) htmlDoc.getElementsByTagName("path").item(0);
    assertEquals("svg", SvgDom.localTagName(htmlSvg));
    assertEquals("path", SvgDom.localTagName(htmlPath));
  }

  @Test
  void getAttributeHandlesCamelCaseLowercaseAndEmptyVsAbsent() throws Exception {
    assertNull(SvgDom.getAttribute(null, "viewBox"));
    assertNull(SvgDom.getNonBlankAttribute(null, "viewBox"));

    final Document xmlDoc = parseXml("""
        <svg viewBox="0 0 100 50" preserveAspectRatio="" fill="  "/>
        """, true);
    final Element xmlSvg = xmlDoc.getDocumentElement();
    assertEquals("0 0 100 50", SvgDom.getAttribute(xmlSvg, "viewBox"));
    assertEquals("", SvgDom.getAttribute(xmlSvg, "preserveAspectRatio"));
    assertNull(SvgDom.getNonBlankAttribute(xmlSvg, "preserveAspectRatio"));
    assertNull(SvgDom.getNonBlankAttribute(xmlSvg, "fill"));
    assertNull(SvgDom.getAttribute(xmlSvg, "width"));

    final HTMLDocumentImpl htmlDoc = parseHtml("""
        <html><body><svg viewBox="0 0 24 24" preserveAspectRatio="none"></svg></body></html>
        """);
    final Element htmlSvg = (Element) htmlDoc.getElementsByTagName("svg").item(0);
    assertEquals("0 0 24 24", SvgDom.getAttribute(htmlSvg, "viewBox"));
    assertEquals("none", SvgDom.getAttribute(htmlSvg, "preserveAspectRatio"));
    assertNull(SvgDom.getAttribute(htmlSvg, "strokeWidth"));
  }
}
