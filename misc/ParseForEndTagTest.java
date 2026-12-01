import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.lobobrowser.harness.HarnessUserAgentContext;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

/**
 * Regression tests for the raw-text parsing in HtmlParser.parseForEndTag and
 * readCData. Run after "ant -f src/build.xml build", from the repository root:
 *
 * <pre>
 * java -cp "$(find src -type d -name bin -prune -printf '%p:')$(find src -name '*.jar' -printf '%p:')" misc/ParseForEndTagTest.java
 * </pre>
 *
 * The exit status is non-zero when a check fails.
 */
public class ParseForEndTagTest {
  private static final String HTML = "text/html";
  private static final String XHTML = "application/xhtml+xml";

  private static final List<String> failures = new ArrayList<>();
  private static int checks = 0;

  public static void main(final String[] args) throws Exception {
    htmlMode();
    xmlMode();
    innerHtml();
    ioErrors();
    System.out.println(checks + " checks, " + failures.size() + " failed");
    failures.forEach(f -> System.out.println("FAIL " + f));
    System.exit(failures.isEmpty() ? 0 : 1);
  }

  private static void htmlMode() throws Exception {
    expectStyle("html: second '<' of '<<' is re-checked", HTML, "<style>/*<</style><p>after</p>", "/*<");
    expectAfter("html: node after '<<</style>'", HTML, "<style>/*<</style><p>after</p>", "after");
    expectStyle("html: '<<' before a CDATA opener", HTML, "<style>x<<![CDATA[y]]></style><p>after</p>", "x<<![CDATA[y]]>");
    expectStyle("html: non-matching end tag keeps '>'", HTML, "<style>a</div>b</style><p>after</p>", "a</div>b");
    expectAfter("html: node after non-matching end tag", HTML, "<style>a</div>b</style><p>after</p>", "after");
    expectStyle("html: '</x' does not swallow the real end tag", HTML, "<style>/*</x</style><p>after</p>", "/*</x");
    expectAfter("html: node after '</x</style>'", HTML, "<style>/*</x</style><p>after</p>", "after");
    expectStyle("html: '</' at EOF", HTML, "<style>a</", "a</");
    expectStyle("html: unterminated end tag at EOF", HTML, "<style>a</x", "a</x");
    expectStyle("html: '<' at EOF", HTML, "<style>a<", "a<");
    expectStyle("html: '<!' stays literal", HTML, "<style>a<!b</style><p>after</p>", "a<!b");
    expectStyle("html: CDATA is not stripped", HTML, "<style><![CDATA[x]]></style><p>after</p>", "<![CDATA[x]]>");
    expectStyle("html: CDATA inside a CSS string is not stripped", HTML,
        "<style>#a[data-v=\"<![CDATA[x]]>\"] { display: none; }</style><p>after</p>",
        "#a[data-v=\"<![CDATA[x]]>\"] { display: none; }");
    expectAfter("html: node after unstripped CDATA", HTML, "<style><![CDATA[/*]]]></style><p>after</p>", "after");
    expectStyle("html: script uses the same raw-text path", HTML, "<script>if (a<<b) x();</script><p>after</p>", "if (a<<b) x();", "script");
  }

  private static void xmlMode() throws Exception {
    expectStyle("xml: CDATA section is unwrapped", XHTML, "<style><![CDATA[x]]></style><p>after</p>", "x");
    expectStyle("xml: ']]]>' closes the section", XHTML, "<style><![CDATA[/*]]]></style><p>after</p>", "/*]");
    expectAfter("xml: node after ']]]>'", XHTML, "<style><![CDATA[/*]]]></style><p>after</p>", "after");
    expectStyle("xml: ']]]]>' closes the section", XHTML, "<style><![CDATA[a]]]]></style><p>after</p>", "a]]");
    expectStyle("xml: ']x]]>' closes the section", XHTML, "<style><![CDATA[/*]x]]></style><p>after</p>", "/*]x");
    expectAfter("xml: node after ']x]]>'", XHTML, "<style><![CDATA[/*]x]]></style><p>after</p>", "after");
    expectStyle("xml: single ']' is kept", XHTML, "<style><![CDATA[a]b]]></style><p>after</p>", "a]b");
    expectStyle("xml: ']>' does not close the section", XHTML, "<style><![CDATA[a]>b]]></style><p>after</p>", "a]>b");
    expectStyle("xml: trailing ']' at EOF is kept", XHTML, "<style><![CDATA[a]", "a]");
    expectStyle("xml: trailing ']]' at EOF is kept", XHTML, "<style><![CDATA[a]]", "a]]");
    expectStyle("xml: unclosed section runs to EOF", XHTML, "<style><![CDATA[abc</style>", "abc</style>");
    expectStyle("xml: entities are decoded outside CDATA sections only", XHTML,
        "<style>a &lt; <![CDATA[&lt; ]]> &gt; b</style><p>after</p>", "a < &lt;  > b");
    expectStyle("xml: CDATA directly followed by a second section", XHTML,
        "<style><![CDATA[&amp;]]><![CDATA[&amp;]]>&amp;</style><p>after</p>", "&amp;&amp;&");
    expectStyle("xml: '<<' before a CDATA opener", XHTML, "<style>x<<![CDATA[y]]>z</style><p>after</p>", "x<yz");
    expectStyle("xml: partial CDATA prefix before end tag", XHTML, "<style><![CDATA</style><p>after</p>", "<![CDATA");
    expectAfter("xml: node after partial CDATA prefix", XHTML, "<style><![CDATA</style><p>after</p>", "after");
    expectStyle("xml: shorter CDATA prefix", XHTML, "<style><![CDAT</style><p>after</p>", "<![CDAT");
    expectStyle("xml: '<![' prefix", XHTML, "<style><![x</style><p>after</p>", "<![x");
    expectStyle("xml: non-matching end tag keeps '>'", XHTML, "<style>a</div>b</style><p>after</p>", "a</div>b");
    expectStyle("xml: '</x' does not swallow the real end tag", XHTML, "<style>/*</x</style><p>after</p>", "/*</x");
  }

  private static void innerHtml() throws Exception {
    final String fragment = "<style><![CDATA[p { color: red }]]></style><p>after</p>";
    expectInnerHtml("html: setInnerHTML keeps CDATA", HTML, fragment, "<![CDATA[p { color: red }]]>");
    expectInnerHtml("xml: setInnerHTML unwraps CDATA", XHTML, fragment, "p { color: red }");
    final String entities = "<style>a &lt; <![CDATA[p::before { content: \"&lt;\"; }]]> &gt; b</style><p>after</p>";
    expectInnerHtml("xml: setInnerHTML decodes entities outside CDATA only", XHTML, entities, "a < p::before { content: \"&lt;\"; } > b");
  }

  private static void expectInnerHtml(final String name, final String contentType, final String fragment, final String expected)
      throws Exception {
    final Document doc = load(new StringReader("<div id=\"target\"></div>"), contentType);
    final var target = (HTMLElementImpl) doc.getElementsByTagName("div").item(0);
    target.setInnerHTML(fragment);
    check(name, expected, target.getElementsByTagName("style").item(0).getTextContent());
    check(name + " (node after the style element)", "after", target.getElementsByTagName("p").item(0).getTextContent());
  }

  private static void ioErrors() {
    final String[] prefixes = { "<style>a<", "<style>a</", "<style>a</x", "<style>a<!", "<style>a<![CDA", "<style><![CDATA[a", "<style><![CDATA[a]]" };
    for (final String contentType : new String[] { HTML, XHTML }) {
      for (final String prefix : prefixes) {
        final String name = contentType + ": IOException after \"" + prefix + "\" propagates";
        checks++;
        try {
          load(new FailingReader(prefix), contentType);
          failures.add(name + " (no exception)");
        } catch (final IOException expected) {
          if (!"boom".equals(expected.getMessage())) {
            failures.add(name + " (unexpected message " + expected.getMessage() + ")");
          }
        } catch (final Exception other) {
          failures.add(name + " (got " + other + ")");
        }
      }
    }
  }

  private static void expectStyle(final String name, final String contentType, final String html, final String expected) throws Exception {
    expectStyle(name, contentType, html, expected, "style");
  }

  private static void expectStyle(final String name, final String contentType, final String html, final String expected, final String tag)
      throws Exception {
    final Document doc = load(new StringReader(html), contentType);
    check(name, expected, doc.getElementsByTagName(tag).item(0).getTextContent());
  }

  private static void expectAfter(final String name, final String contentType, final String html, final String expected) throws Exception {
    final Document doc = load(new StringReader(html), contentType);
    final var paragraphs = doc.getElementsByTagName("p");
    check(name, expected, paragraphs.getLength() == 0 ? "<no p element>" : paragraphs.item(0).getTextContent());
  }

  private static void check(final String name, final String expected, final String actual) {
    checks++;
    if (!expected.equals(actual)) {
      failures.add(name + ": expected [" + expected + "] but got [" + actual + "]");
    }
  }

  private static Document load(final Reader reader, final String contentType) throws Exception {
    final var builder = new DocumentBuilderImpl(new HarnessUserAgentContext());
    final var source = new InputSource(reader);
    source.setSystemId("http://example.test/");
    final var doc = (HTMLDocumentImpl) builder.createDocument(source, contentType);
    doc.load();
    return doc;
  }

  private static final class FailingReader extends Reader {
    private final StringReader prefix;

    FailingReader(final String prefix) {
      this.prefix = new StringReader(prefix);
    }

    @Override
    public int read(final char[] buf, final int off, final int len) throws IOException {
      final int n = prefix.read(buf, off, len);
      if (n == -1) {
        throw new IOException("boom");
      }
      return n;
    }

    @Override
    public void close() {
    }
  }
}
