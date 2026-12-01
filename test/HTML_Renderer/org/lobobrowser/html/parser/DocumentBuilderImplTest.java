package org.lobobrowser.html.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

class DocumentBuilderImplTest {

  private static final String TEST_URI = "http://example.test/page.html";

  private static DocumentBuilderImpl newBuilder() {
    return new DocumentBuilderImpl(new FakeUserAgentContext());
  }

  @Test
  void parseWithReaderInputSourcePopulatesDocumentAndUrls() throws Exception {
    final DocumentBuilderImpl builder = newBuilder();
    final InputSource is = new InputSourceImpl(
        new StringReader("<html><head><title>DocTitle</title></head><body><p>Body</p></body></html>"),
        TEST_URI);

    final Document doc = builder.parse(is);
    final HTMLDocumentImpl htmlDoc = assertInstanceOf(HTMLDocumentImpl.class, doc);
    assertEquals(TEST_URI, htmlDoc.getDocumentURI());
    assertNotNull(htmlDoc.getDocumentURL());
    assertEquals(TEST_URI, htmlDoc.getDocumentURL().toExternalForm());
    assertEquals("DocTitle", htmlDoc.getTitle());
    assertEquals("Body", htmlDoc.getElementsByTagName("P").item(0).getTextContent());
  }

  @Test
  void parseWithInputStreamUsesSpecifiedEncoding() throws Exception {
    final DocumentBuilderImpl builder = newBuilder();
    final String text = "caf\u00E9 \u2014 \u65E5\u672C\u8A9E";
    final byte[] bytes = ("<p>" + text + "</p>").getBytes(StandardCharsets.UTF_8);
    final InputSource is = new InputSourceImpl(new ByteArrayInputStream(bytes), TEST_URI, "UTF-8");

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertEquals(text, doc.getElementsByTagName("P").item(0).getTextContent());
  }

  @Test
  void parseWithInputStreamAndNullEncodingDefaultsToUsAscii() throws Exception {
    final DocumentBuilderImpl builder = newBuilder();
    final byte[] bytes = new byte[] { '<', 'p', '>', 'A', (byte) 0xE9, 'B', '<', '/', 'p', '>' };
    final InputSource is = new InputSource(new ByteArrayInputStream(bytes));
    is.setSystemId(TEST_URI);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
    assertEquals("A\uFFFD" + "B", doc.getElementsByTagName("P").item(0).getTextContent());
  }

  @Test
  void createDocumentDefersParsingUntilLoad() throws Exception {
    final DocumentBuilderImpl builder = newBuilder();
    final InputSource is = new InputSourceImpl(new StringReader("<p>Deferred</p>"), TEST_URI);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, "text/html");
    assertFalse(doc.isXML());
    assertNull(doc.getDocumentElement());

    doc.load();
    assertNotNull(doc.getDocumentElement());
    assertEquals("Deferred", doc.getElementsByTagName("P").item(0).getTextContent());
  }

  @Test
  void createDocumentWithXhtmlContentTypeEnablesXmlModeAndPreservesCase() throws Exception {
    final DocumentBuilderImpl builder = newBuilder();
    final InputSource is = new InputSourceImpl(
        new StringReader("<html><Body><CustomTag>ok</CustomTag></Body></html>"),
        TEST_URI);

    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(is, "application/xhtml+xml");
    assertTrue(doc.isXML());
    doc.load();

    final Element root = doc.getDocumentElement();
    assertEquals("html", root.getNodeName());
    assertEquals(1, doc.getElementsByTagName("CustomTag").getLength());
    assertEquals("CustomTag", root.getFirstChild().getFirstChild().getNodeName());
  }

  @Test
  void createDocumentRejectsInputSourceWithoutStreamOrReader() {
    final DocumentBuilderImpl builder = newBuilder();

    assertThrows(
        IllegalArgumentException.class,
        () -> builder.createDocument(new InputSourceImpl(TEST_URI), "text/html"));
    assertThrows(
        IllegalArgumentException.class,
        () -> builder.createDocument(new InputSource(), "text/html"));
  }

  @Test
  void newDocumentAndDomImplementationAndFlags() {
    final DocumentBuilderImpl builder = newBuilder();

    final Document emptyDoc = builder.newDocument();
    assertInstanceOf(HTMLDocumentImpl.class, emptyDoc);
    assertNull(emptyDoc.getDocumentElement());

    final DOMImplementation impl1 = builder.getDOMImplementation();
    final DOMImplementation impl2 = builder.getDOMImplementation();
    assertNotNull(impl1);
    assertSame(impl1, impl2);

    assertFalse(builder.isNamespaceAware());
    assertFalse(builder.isValidating());
  }

  @Test
  void errorHandlerAndEntityResolverRoundTrip() {
    final DocumentBuilderImpl builder = newBuilder();
    final ErrorHandler eh = new ErrorHandler() {
      @Override
      public void warning(final SAXParseException exception) {
      }

      @Override
      public void error(final SAXParseException exception) {
      }

      @Override
      public void fatalError(final SAXParseException exception) {
      }
    };
    final EntityResolver er = (publicId, systemId) -> null;

    builder.setErrorHandler(eh);
    builder.setEntityResolver(er);

    assertSame(eh, builder.getErrorHandler());
    assertSame(er, builder.getResolver());
  }

  @Test
  void inputSourceImplConstructorsPopulateFields() {
    final Reader reader = new StringReader("hi");
    final InputSourceImpl fromReader = new InputSourceImpl(reader, TEST_URI);
    assertSame(reader, fromReader.getCharacterStream());
    assertEquals(TEST_URI, fromReader.getSystemId());

    final InputStream stream = new ByteArrayInputStream(new byte[0]);
    final InputSourceImpl fromStream = new InputSourceImpl(stream, TEST_URI, "UTF-8");
    assertSame(stream, fromStream.getByteStream());
    assertEquals("UTF-8", fromStream.getEncoding());
    assertEquals(TEST_URI, fromStream.getSystemId());
    assertEquals(TEST_URI, fromStream.getPublicId());

    final InputSourceImpl uriOnly = new InputSourceImpl(TEST_URI);
    assertEquals(TEST_URI, uriOnly.getSystemId());
  }

  @Test
  void locatorImplExposesCoordinatesAndIds() {
    final LocatorImpl locator = new LocatorImpl("pub-id", "sys-id", 12, 34);

    assertEquals("pub-id", locator.getPublicId());
    assertEquals("sys-id", locator.getSystemId());
    assertEquals(12, locator.getLineNumber());
    assertEquals(34, locator.getColumnNumber());
  }
}
