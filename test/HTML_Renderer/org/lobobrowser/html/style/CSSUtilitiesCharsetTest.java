package org.lobobrowser.html.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.NetworkRequestListener;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.w3c.dom.Document;

import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.css.StyleSheet;

class CSSUtilitiesCharsetTest {

  private static final class StubCssNetworkRequest implements NetworkRequest {
    private final byte[] bytes;
    private final String contentType;
    private int status;

    StubCssNetworkRequest(final byte[] bytes, final String contentType) {
      this.bytes = bytes;
      this.contentType = contentType;
    }

    @Override
    public int getReadyState() {
      return STATE_COMPLETE;
    }

    @Override
    public String getResponseText() {
      return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public Document getResponseXML() {
      return null;
    }

    @Override
    public @NonNull ImageResponse getResponseImage() {
      return new ImageResponse();
    }

    @Override
    public byte[] getResponseBytes() {
      return bytes;
    }

    @Override
    public int getStatus() {
      return status;
    }

    @Override
    public String getStatusText() {
      return "OK";
    }

    @Override
    public void abort() {
    }

    @Override
    public String getAllResponseHeaders(final List<String> excludedHeadersLowerCase) {
      return null;
    }

    @Override
    public String getResponseHeader(final String headerName) {
      if ("Content-Type".equalsIgnoreCase(headerName)) {
        return contentType;
      }
      return null;
    }

    @Override
    public void open(final String method, final String url) throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url) throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag) throws IOException {
    }

    @Override
    public void open(final String method, final String url, final boolean asyncFlag, final String integrity)
        throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName)
        throws IOException {
    }

    @Override
    public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName,
        final String password, final String integrity) throws IOException {
    }

    @Override
    public void send(final String content, final Request requestType) throws IOException {
      this.status = 200;
    }

    @Override
    public void addNetworkRequestListener(final NetworkRequestListener listener) {
    }

    @Override
    public Optional<URL> getURL() {
      return Optional.empty();
    }

    @Override
    public boolean isAsnyc() {
      return false;
    }

    @Override
    public void addRequestedHeader(final String header, final String value) {
    }
  }

  private static byte[] concat(final byte[] first, final byte[] second) {
    final ByteArrayOutputStream out = new ByteArrayOutputStream(first.length + second.length);
    out.writeBytes(first);
    out.writeBytes(second);
    return out.toByteArray();
  }

  @Test
  void atCharsetIso88591DecodesSelectorBytesAndMatchesInXhtmlDocument() throws Exception {
    final byte[] cssBytes = "@charset \"iso-8859-1\";\n.tést { color: white; background: green; }"
        .getBytes(StandardCharsets.ISO_8859_1);

    final String decoded = CSSUtilities.decodeCssBytes(cssBytes, "text/css", null);
    assertTrue(decoded.contains(".tést {"));

    final FakeUserAgentContext uac = new FakeUserAgentContext() {
      @Override
      public boolean isRequestPermitted(final Request request) {
        return request != null && request.kind == RequestKind.CSS;
      }

      @Override
      public NetworkRequest createHttpRequest() {
        return new StubCssNetworkRequest(cssBytes, "text/css");
      }
    }.withInternalCSSEnabled(true).withExternalCSSEnabled(true);

    final String xhtml = "<?xml version=\"1.0\" encoding=\"us-ascii\"?>\n"
        + "<html xmlns=\"http://www.w3.org/1999/xhtml\">\n"
        + "<head>\n"
        + "  <style type=\"text/css\">p { background: red; color: yellow; }</style>\n"
        + "  <link rel=\"stylesheet\" href=\"sheet.css\"/>\n"
        + "</head>\n"
        + "<body><p id=\"target\" class=\"t&#xE9;st\">Green</p></body>\n"
        + "</html>";
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.createDocument(
        new InputSourceImpl(new StringReader(xhtml), "https://example.com/test.xht"), "application/xhtml+xml");
    doc.load();

    final CountDownLatch jobsLatch = new CountDownLatch(1);
    doc.addJob(() -> jobsLatch.countDown(), false);
    doc.finishModifications();
    assertTrue(jobsLatch.await(3, TimeUnit.SECONDS), "Timed out waiting for stylesheet load job");

    doc.primeNodeData();
    final HTMLElementImpl target = (HTMLElementImpl) doc.getElementById("target");
    assertEquals("#008000", target.getCurrentStyle().getBackgroundColor());
  }

  @Test
  @Timeout(5)
  void jParseDecodesAtCharsetAndParsesRuleSet() throws Exception {
    final byte[] cssBytes = "@charset \"iso-8859-1\";\n.tést { background: green; }"
        .getBytes(StandardCharsets.ISO_8859_1);
    final FakeUserAgentContext uac = new FakeUserAgentContext() {
      @Override
      public boolean isRequestPermitted(final Request request) {
        return true;
      }

      @Override
      public NetworkRequest createHttpRequest() {
        return new StubCssNetworkRequest(cssBytes, "text/css");
      }
    };
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader("<html></html>"), "https://example.com/page.html"));

    final StyleSheet sheet = CSSUtilities.jParse(null, "sheet.css", null, doc, "https://example.com/page.html", false);
    assertEquals(1, sheet.size());
    final RuleSet rule = (RuleSet) sheet.get(0);
    assertTrue(rule.toString().contains("008000"));
  }

  @Test
  void bomTakesPrecedenceOverContentTypeAndAtCharset() {
    final byte[] utf8Payload = "@charset \"iso-8859-1\";\n.tést { color: green; }".getBytes(StandardCharsets.UTF_8);
    final byte[] utf8BomBytes = concat(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, utf8Payload);
    assertEquals("@charset \"iso-8859-1\";\n.tést { color: green; }",
        CSSUtilities.decodeCssBytes(utf8BomBytes, "text/css; charset=iso-8859-1", "iso-8859-1"));

    final byte[] utf16bePayload = "@charset \"iso-8859-1\";\n.tést{}".getBytes(StandardCharsets.UTF_16BE);
    final byte[] utf16beBomBytes = concat(new byte[] { (byte) 0xFE, (byte) 0xFF }, utf16bePayload);
    assertEquals("@charset \"iso-8859-1\";\n.tést{}",
        CSSUtilities.decodeCssBytes(utf16beBomBytes, "text/css; charset=iso-8859-1", null));

    final byte[] utf16lePayload = "@charset \"iso-8859-1\";\n.tést{}".getBytes(StandardCharsets.UTF_16LE);
    final byte[] utf16leBomBytes = concat(new byte[] { (byte) 0xFF, (byte) 0xFE }, utf16lePayload);
    assertEquals("@charset \"iso-8859-1\";\n.tést{}",
        CSSUtilities.decodeCssBytes(utf16leBomBytes, "text/css; charset=utf-8", null));
  }

  @Test
  void contentTypeCharsetTakesPrecedenceOverAtCharsetAndLinkAttribute() {
    final byte[] latin1WithUtf8Decl = "@charset \"utf-8\";\n.tést{}".getBytes(StandardCharsets.ISO_8859_1);
    assertEquals("@charset \"utf-8\";\n.tést{}",
        CSSUtilities.decodeCssBytes(latin1WithUtf8Decl, "text/css; charset=iso-8859-1", "utf-8"));

    final byte[] utf8WithLatin1Decl = "@charset \"iso-8859-1\";\n.tést{}".getBytes(StandardCharsets.UTF_8);
    assertEquals("@charset \"iso-8859-1\";\n.tést{}",
        CSSUtilities.decodeCssBytes(utf8WithLatin1Decl, "text/css; charset=\"UTF-8\"", "iso-8859-1"));
  }

  @Test
  void strictAtCharsetSyntaxRulesAndLinkAndUtf8Fallbacks() {
    // Valid UTF-8 sequence preceded by invalid @charset forms should ignore @charset and decode as UTF-8
    final byte[] leadingSpace = " @charset \"iso-8859-1\";\n.tést{}".getBytes(StandardCharsets.UTF_8);
    assertEquals(" @charset \"iso-8859-1\";\n.tést{}",
        CSSUtilities.decodeCssBytes(leadingSpace, "text/css", null));

    final byte[] uppercase = "@CHARSET \"iso-8859-1\";\n.tést{}".getBytes(StandardCharsets.UTF_8);
    assertEquals("@CHARSET \"iso-8859-1\";\n.tést{}",
        CSSUtilities.decodeCssBytes(uppercase, "text/css", null));

    final byte[] singleQuoted = "@charset 'iso-8859-1';\n.tést{}".getBytes(StandardCharsets.UTF_8);
    assertEquals("@charset 'iso-8859-1';\n.tést{}",
        CSSUtilities.decodeCssBytes(singleQuoted, "text/css", null));

    final byte[] missingSemicolon = "@charset \"iso-8859-1\"\n.tést{}".getBytes(StandardCharsets.UTF_8);
    assertEquals("@charset \"iso-8859-1\"\n.tést{}",
        CSSUtilities.decodeCssBytes(missingSemicolon, "text/css", null));

    // CSS Syntax §3.2: ASCII @charset "utf-16" / "utf-16be" / "utf-16le" maps to UTF-8
    final byte[] utf16Declared = "@charset \"utf-16\";\n.tést{}".getBytes(StandardCharsets.UTF_8);
    assertEquals("@charset \"utf-16\";\n.tést{}",
        CSSUtilities.decodeCssBytes(utf16Declared, "text/css", null));

    // <link charset="..."> fallback when no BOM, no HTTP charset, and no @charset
    final byte[] plainLatin1 = ".tést { color: green; }".getBytes(StandardCharsets.ISO_8859_1);
    assertEquals(".tést { color: green; }",
        CSSUtilities.decodeCssBytes(plainLatin1, "text/css", "iso-8859-1"));

    // Default UTF-8 fallback when nothing specifies an encoding
    final byte[] plainUtf8 = ".tést { content: '€'; }".getBytes(StandardCharsets.UTF_8);
    assertEquals(".tést { content: '€'; }",
        CSSUtilities.decodeCssBytes(plainUtf8, null, null));
  }
}
