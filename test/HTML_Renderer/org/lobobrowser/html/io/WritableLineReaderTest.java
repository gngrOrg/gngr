package org.lobobrowser.html.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.parser.HtmlParser;
import org.lobobrowser.test.FakeUserAgentContext;
import org.w3c.dom.NodeList;

class WritableLineReaderTest {

  private static String readAll(final WritableLineReader reader) throws IOException {
    final StringBuilder sb = new StringBuilder();
    int ch;
    while ((ch = reader.read()) != -1) {
      sb.append((char) ch);
    }
    return sb.toString();
  }

  @Test
  void readsUnderlyingReaderAndReturnsMinusOneAtEof() throws Exception {
    try (WritableLineReader reader = new WritableLineReader(new StringReader("abc"))) {
      assertTrue(reader.ready());
      assertEquals('a', reader.read());
      final char[] buf = new char[4];
      assertEquals(2, reader.read(buf, 1, 3));
      assertEquals("bc", new String(buf, 1, 2));
      assertEquals(-1, reader.read());
      assertEquals(-1, reader.read(buf, 0, 4));
    }
  }

  @Test
  void writePrependsTextBeforeRemainingUnderlyingContent() throws Exception {
    try (WritableLineReader reader = new WritableLineReader(new StringReader("ABrest"))) {
      assertEquals('A', reader.read());
      assertEquals('B', reader.read());
      reader.write("INJECT-");
      assertEquals("INJECT-rest", readAll(reader));
    }
  }

  @Test
  void multipleWritesDrainInFifoOrderBeforeUnderlyingReader() throws Exception {
    try (WritableLineReader reader = new WritableLineReader(new StringReader("end"))) {
      reader.write("first-");
      reader.write("second-");
      assertEquals("first-second-end", readAll(reader));
    }
  }

  @Test
  void partialArrayReadLeavesRemainingWriteBufferIntact() throws Exception {
    try (WritableLineReader reader = new WritableLineReader(new StringReader("tail"))) {
      reader.write("abcdef");
      final char[] buf = new char[5];
      assertEquals(3, reader.read(buf, 1, 3));
      assertEquals("abc", new String(buf, 1, 3));
      assertEquals("deftail", readAll(reader));
    }
  }

  @Test
  void readyReturnsTrueWhileWriteBufferIsNonEmpty() throws Exception {
    try (WritableLineReader reader = new WritableLineReader(new StringReader(""))) {
      assertEquals(-1, reader.read());
      reader.write("x");
      assertTrue(reader.ready());
      assertEquals('x', reader.read());
      assertEquals(-1, reader.read());
    }
  }

  @Test
  void closeDiscardsWriteBufferAndClosesDelegate() throws Exception {
    final boolean[] closed = { false };
    final StringReader delegate = new StringReader("abc") {
      @Override
      public void close() {
        super.close();
        closed[0] = true;
      }
    };
    final WritableLineReader reader = new WritableLineReader(delegate);
    reader.write("pending");
    reader.close();

    assertTrue(closed[0]);
    assertThrows(IOException.class, reader::ready);
    assertThrows(IOException.class, reader::read);
  }

  @Test
  void integratesWithHtmlParserToParseInjectedHtmlBeforeOriginal() throws Exception {
    final FakeUserAgentContext ua = new FakeUserAgentContext();
    final HTMLDocumentImpl doc = new HTMLDocumentImpl(ua, null, null, "http://example.test/", "text/html");
    final HtmlParser parser = new HtmlParser(ua, doc);

    try (WritableLineReader reader = new WritableLineReader(new StringReader("<p>original</p>"))) {
      reader.write("<p>injected</p>");
      parser.parse(reader);
    }

    final NodeList paragraphs = doc.getElementsByTagName("P");
    assertEquals(2, paragraphs.getLength());
    assertEquals("injected", paragraphs.item(0).getTextContent());
    assertEquals("original", paragraphs.item(1).getTextContent());
  }
}
