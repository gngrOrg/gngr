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
package org.lobobrowser.primary.clientlets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;

import javax.swing.JScrollPane;
import javax.swing.JTextArea;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.ComponentContent;
import org.lobobrowser.context.ClientletContextImpl;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.settings.AppearanceSettings;
import org.lobobrowser.ua.RequestType;

class TextClientletTest {

  private static final class StubClientletResponse implements ClientletResponse {
    private final @NonNull URL url;
    private final String mimeType;
    private final String charset;
    private final byte[] body;

    StubClientletResponse(final @NonNull URL url, final String mimeType, final String charset, final byte[] body) {
      this.url = url;
      this.mimeType = mimeType;
      this.charset = charset;
      this.body = body;
    }

    @Override
    public @NonNull URL getResponseURL() {
      return url;
    }

    @Override
    public String getLastRequestMethod() {
      return "GET";
    }

    @Override
    public String getHeader(final String name) {
      return null;
    }

    @Override
    public String[] getHeaders(final String name) {
      return null;
    }

    @Override
    public Iterator<String> getHeaderNames() {
      return Collections.emptyIterator();
    }

    @Override
    public InputStream getInputStream() throws IOException {
      return new ByteArrayInputStream(body);
    }

    @Override
    public String getContentType() {
      return mimeType + "; charset=" + charset;
    }

    @Override
    public String getMimeType() {
      return mimeType;
    }

    @Override
    public boolean matches(final String targetMimeType, final String[] fileExtension) {
      return false;
    }

    @Override
    public int getContentLength() {
      return body.length;
    }

    @Override
    public boolean isFromCache() {
      return false;
    }

    @Override
    public String getCharset() {
      return charset;
    }

    @Override
    public boolean isCharsetProvided() {
      return charset != null;
    }

    @Override
    public int getResponseCode() {
      return 200;
    }

    @Override
    public String getResponseMessage() {
      return "OK";
    }

    @Override
    public boolean isCacheable() {
      return false;
    }

    @Override
    public boolean isNewNavigationAction() {
      return true;
    }

    @Override
    public <T extends Serializable> T getPersistentCachedObject(final ClassLoader classLoader,
        final Class<T> expectedClass) {
      return null;
    }

    @Override
    public void setNewPersistentCachedObject(final Serializable object) {
    }

    @Override
    public Object getTransientCachedObject() {
      return null;
    }

    @Override
    public void setNewTransientCachedObject(final Object object, final int approxSize) {
    }

    @Override
    public Date getDate() {
      return null;
    }

    @Override
    public RequestType getRequestType() {
      return RequestType.ADDRESS_BAR;
    }
  }

  @AfterEach
  void resetAppearanceSettings() {
    AppearanceSettings.getInstance().restoreDefaults();
  }

  @Test
  void processUsesResponseUrlTitleMimeTypeAndCharset() throws Exception {
    final @NonNull URL url = new URL("https://example.test/sample.txt#frag");
    final String expectedText = "h\u00e9llo world";
    final StubClientletResponse response = new StubClientletResponse(
        url, "text/plain", "utf-8", expectedText.getBytes(StandardCharsets.UTF_8));
    final ClientletContextImpl context = new ClientletContextImpl(new FramePanel(), null, response);

    new TextClientlet().process(context);

    final ComponentContent content = context.getResultingContent();
    assertNotNull(content);
    assertEquals("https://example.test/sample.txt", content.getTitle());
    assertFalse(content.getTitle().contains("JScrollPane"));
    assertEquals(expectedText, content.getSourceCode());
    assertEquals("text/plain", content.getMimeType());
    final JScrollPane scrollPane = assertInstanceOf(JScrollPane.class, content.getComponent());
    final JTextArea textArea = assertInstanceOf(JTextArea.class, scrollPane.getViewport().getView());
    assertEquals(expectedText, textArea.getText());
  }

  @Test
  void processFallsBackToUtf8ForUnsupportedCharsetAndSetsUrlTitle() throws Exception {
    final @NonNull URL url = new URL("https://example.test/empty.txt");
    final StubClientletResponse response = new StubClientletResponse(
        url, "text/plain", "not-a-real-charset", new byte[0]);
    final ClientletContextImpl context = new ClientletContextImpl(new FramePanel(), null, response);

    new TextClientlet().process(context);

    final ComponentContent content = context.getResultingContent();
    assertNotNull(content);
    assertEquals("https://example.test/empty.txt", content.getTitle());
    assertFalse(content.getTitle().contains("JScrollPane"));
    assertEquals("", content.getSourceCode());
  }

  @Test
  void processAndRefreshRespectConfiguredMinimumFontSize() throws Exception {
    final AppearanceSettings settings = AppearanceSettings.getInstance();
    settings.setContentFontScale(0.5f);
    settings.setMinContentFontSize(8);

    final @NonNull URL url = new URL("https://example.test/font.txt");
    final StubClientletResponse response = new StubClientletResponse(
        url, "text/plain", "utf-8", "hello".getBytes(StandardCharsets.UTF_8));
    final ClientletContextImpl context = new ClientletContextImpl(new FramePanel(), null, response);

    new TextClientlet().process(context);

    final ComponentContent content = context.getResultingContent();
    final JScrollPane scrollPane = assertInstanceOf(JScrollPane.class, content.getComponent());
    final JTextArea textArea = assertInstanceOf(JTextArea.class, scrollPane.getViewport().getView());
    assertEquals(8, textArea.getFont().getSize());

    settings.setMinContentFontSize(22);
    TextClientlet.refreshAllTextViewsForFontScale();
    javax.swing.SwingUtilities.invokeAndWait(() -> {
    });
    assertEquals(22, textArea.getFont().getSize());
  }
}
