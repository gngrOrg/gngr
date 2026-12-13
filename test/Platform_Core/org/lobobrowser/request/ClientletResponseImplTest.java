package org.lobobrowser.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.ua.RequestType;

class ClientletResponseImplTest {

  private static final class StubUrlConnection extends URLConnection {
    private final String contentType;

    StubUrlConnection(final URL url, final String contentType) {
      super(url);
      this.contentType = contentType;
    }

    @Override
    public void connect() throws IOException {
    }

    @Override
    public String getContentType() {
      return contentType;
    }
  }

  private static ClientletResponseImpl responseWithContentType(final @NonNull URL url, final String contentType) {
    return new ClientletResponseImpl(null, new StubUrlConnection(url, contentType), url,
        false, null, false, RequestType.ELEMENT);
  }

  @Test
  void remoteResponseDefaultsToUtf8WhenCharsetOmittedAndHonorsExplicitCharset() throws Exception {
    final @NonNull URL url = new URL("https://example.com/app.js");

    final ClientletResponseImpl noCharset = responseWithContentType(url, "application/javascript");
    assertEquals("UTF-8", noCharset.getCharset());
    assertFalse(noCharset.isCharsetProvided());

    final ClientletResponseImpl nullContentType = responseWithContentType(url, null);
    assertEquals("UTF-8", nullContentType.getCharset());
    assertFalse(nullContentType.isCharsetProvided());

    final ClientletResponseImpl explicitLatin1 = responseWithContentType(url, "application/javascript; charset=ISO-8859-1");
    assertEquals("ISO-8859-1", explicitLatin1.getCharset());
    assertTrue(explicitLatin1.isCharsetProvided());

    final ClientletResponseImpl quotedUtf8 = responseWithContentType(url, "text/plain; charset=\"utf-8\"");
    assertEquals("utf-8", quotedUtf8.getCharset());
    assertTrue(quotedUtf8.isCharsetProvided());
  }
}
