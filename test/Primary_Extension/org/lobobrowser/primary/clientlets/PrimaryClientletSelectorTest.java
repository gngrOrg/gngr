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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.net.URL;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lobobrowser.clientlet.Clientlet;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.primary.clientlets.download.DownloadClientlet;
import org.lobobrowser.primary.clientlets.html.HtmlClientlet;
import org.lobobrowser.primary.clientlets.img.ImageClientlet;
import org.lobobrowser.request.ClientletRequestImpl;
import org.lobobrowser.ua.RequestType;

class PrimaryClientletSelectorTest {

  private final PrimaryClientletSelector selector = new PrimaryClientletSelector();

  private static final class StubClientletResponse implements ClientletResponse {
    private final @NonNull URL url;
    private final String mimeType;
    private final Map<String, String> headers;
    private final RequestType requestType;

    StubClientletResponse(final @NonNull URL url, final String mimeType, final Map<String, String> headers,
        final RequestType requestType) {
      this.url = url;
      this.mimeType = mimeType;
      this.headers = headers;
      this.requestType = requestType;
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
      return headers.get(name);
    }

    @Override
    public String[] getHeaders(final String name) {
      final String val = headers.get(name);
      return val == null ? null : new String[] { val };
    }

    @Override
    public Iterator<String> getHeaderNames() {
      return headers.keySet().iterator();
    }

    @Override
    public InputStream getInputStream() throws IOException {
      return new ByteArrayInputStream(new byte[0]);
    }

    @Override
    public String getContentType() {
      return mimeType;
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
      return 0;
    }

    @Override
    public boolean isFromCache() {
      return false;
    }

    @Override
    public String getCharset() {
      return "utf-8";
    }

    @Override
    public boolean isCharsetProvided() {
      return false;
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
      return requestType;
    }
  }

  private Clientlet dispatch(final ClientletRequest request, final ClientletResponse response) {
    final Clientlet primary = selector.select(request, response);
    return primary != null ? primary : selector.lastResortSelect(request, response);
  }

  private static ClientletRequest req(final @NonNull URL url, final RequestType requestType) {
    return new ClientletRequestImpl(url, requestType);
  }

  private static ClientletResponse resp(final @NonNull URL url, final String mimeType) {
    return new StubClientletResponse(url, mimeType, Collections.emptyMap(), RequestType.CLICK);
  }

  private static ClientletResponse respWithHeader(final @NonNull URL url, final String mimeType,
      final String headerName, final String headerValue) {
    final Map<String, String> headers = new LinkedHashMap<>();
    headers.put(headerName, headerValue);
    return new StubClientletResponse(url, mimeType, headers, RequestType.CLICK);
  }

  @ParameterizedTest
  @ValueSource(strings = { "text/html", "text/plain", "image/png", "application/json", "application/octet-stream", "" })
  void attachmentDispositionOverridesMimeType(final String rawMime) throws Exception {
    final String mime = rawMime.isEmpty() ? null : rawMime;
    final @NonNull URL url = new URL("https://example.test/page.html");
    final ClientletRequest request = req(url, RequestType.CLICK);

    for (final String[] header : new String[][] {
        { "Content-Disposition", "attachment" },
        { "Content-Disposition", "ATTACHMENT; filename=\"app.jar\"" },
        { "content-disposition", "  attachment ; filename*=UTF-8''a%20b.txt" },
        { "CoNtEnT-dIsPoSiTiOn", "attachment; filename=data.bin" }
    }) {
      final ClientletResponse response = respWithHeader(url, mime, header[0], header[1]);
      assertTrue(PrimaryClientletSelector.isAttachmentDisposition(response));
      assertInstanceOf(DownloadClientlet.class, selector.select(request, response));
      assertInstanceOf(DownloadClientlet.class, selector.lastResortSelect(request, response));
    }
  }

  @ParameterizedTest
  @CsvSource({
      "text/html, org.lobobrowser.primary.clientlets.html.HtmlClientlet",
      "text/plain, org.lobobrowser.primary.clientlets.TextClientlet"
  })
  void inlineDispositionWithAttachmentFilenameDoesNotForceDownload(final String mime, final String expectedClass)
      throws Exception {
    final @NonNull URL url = new URL("https://example.test/notes.txt");
    final ClientletResponse response = respWithHeader(
        url, mime, "Content-Disposition", "inline; filename=\"attachment.txt\"");
    assertFalse(PrimaryClientletSelector.isAttachmentDisposition(response));
    assertInstanceOf(Class.forName(expectedClass), dispatch(req(url, RequestType.CLICK), response));
  }

  @ParameterizedTest
  @ValueSource(strings = { "text/html", "text/plain", "image/png", "" })
  void downloadRequestTypeOverridesMimeType(final String rawMime) throws Exception {
    final String mime = rawMime.isEmpty() ? null : rawMime;
    final @NonNull URL url = new URL("https://example.test/index.html");

    final ClientletRequest downloadReq = req(url, RequestType.DOWNLOAD);
    final ClientletResponse clickResp = resp(url, mime);
    assertInstanceOf(DownloadClientlet.class, selector.select(downloadReq, clickResp));
    assertInstanceOf(DownloadClientlet.class, selector.lastResortSelect(downloadReq, clickResp));

    final ClientletRequest clickReq = req(url, RequestType.CLICK);
    final ClientletResponse downloadResp = new StubClientletResponse(
        url, mime, Collections.emptyMap(), RequestType.DOWNLOAD);
    assertInstanceOf(DownloadClientlet.class, selector.select(clickReq, downloadResp));
    assertInstanceOf(DownloadClientlet.class, selector.lastResortSelect(clickReq, downloadResp));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "https://example.test/download/latest",
      "https://example.test/v1.2.3/download",
      "https://example.test/app.jar",
      "https://example.test/readme.txt",
      "https://example.test/index.html",
      "https://example.test/page.xhtml"
  })
  void octetStreamAlwaysFallsBackToDownload(final String urlText) throws Exception {
    final @NonNull URL url = new URL(urlText);
    final ClientletRequest request = req(url, RequestType.CLICK);
    final ClientletResponse response = resp(url, "application/octet-stream");
    assertNull(selector.select(request, response));
    assertInstanceOf(DownloadClientlet.class, selector.lastResortSelect(request, response));
  }

  @ParameterizedTest
  @CsvSource({
      "application/java-archive, https://example.test/file.txt",
      "application/zip, https://example.test/file.xml",
      "application/pdf, https://example.test/doc.xhtml"
  })
  void explicitBinaryMimeTypesIgnoreTextAndHtmlExtensions(final String mime, final String urlText) throws Exception {
    final @NonNull URL url = new URL(urlText);
    final ClientletRequest request = req(url, RequestType.CLICK);
    final ClientletResponse response = resp(url, mime);
    assertNull(selector.select(request, response));
    assertInstanceOf(DownloadClientlet.class, selector.lastResortSelect(request, response));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { "   " })
  void missingMimeTypeRoutesByLastPathSegmentExtension(final String mime) throws Exception {
    for (final String downloadUrl : new String[] {
        "https://example.test/lib/app.jar",
        "https://example.test/files/archive.zip",
        "https://example.test/files/archive.tar.gz",
        "https://example.test/files/data.bin"
    }) {
      final @NonNull URL url = new URL(downloadUrl);
      assertNull(selector.select(req(url, RequestType.CLICK), resp(url, mime)));
      assertInstanceOf(DownloadClientlet.class, dispatch(req(url, RequestType.CLICK), resp(url, mime)));
    }

    for (final String htmlUrl : new String[] {
        "https://example.test/page.html",
        "https://example.test/page.htm",
        "https://example.test/page.xhtml",
        "https://example.test/page.xht",
        "https://example.test/icon.svg"
    }) {
      final @NonNull URL url = new URL(htmlUrl);
      assertInstanceOf(HtmlClientlet.class, selector.select(req(url, RequestType.CLICK), resp(url, mime)));
    }

    for (final String imgUrl : new String[] {
        "https://example.test/img.png",
        "https://example.test/img.jpg",
        "https://example.test/img.jpeg",
        "https://example.test/img.gif",
        "https://example.test/img.bmp"
    }) {
      final @NonNull URL url = new URL(imgUrl);
      assertInstanceOf(ImageClientlet.class, selector.select(req(url, RequestType.CLICK), resp(url, mime)));
    }

    for (final String textUrl : new String[] {
        "https://example.test/notes.txt",
        "https://example.test/data.xml",
        "https://example.test/feed.rss",
        "https://example.test/view.xaml"
    }) {
      final @NonNull URL url = new URL(textUrl);
      assertNull(selector.select(req(url, RequestType.CLICK), resp(url, mime)));
      assertInstanceOf(TextClientlet.class, selector.lastResortSelect(req(url, RequestType.CLICK), resp(url, mime)));
    }

    for (final String extensionlessUrl : new String[] {
        "https://example.test/",
        "https://example.test/status",
        "https://example.test/v1.2/status",
        "https://example.test/.hidden"
    }) {
      final @NonNull URL url = new URL(extensionlessUrl);
      assertNull(selector.select(req(url, RequestType.CLICK), resp(url, mime)));
      assertInstanceOf(HtmlClientlet.class, selector.lastResortSelect(req(url, RequestType.CLICK), resp(url, mime)));
    }
  }

  @Test
  void contentUnknownRoutesExtensionlessAndBinaryToDownload() throws Exception {
    for (final String downloadUrl : new String[] {
        "https://example.test/download",
        "https://example.test/app.jar"
    }) {
      final @NonNull URL url = new URL(downloadUrl);
      assertNull(selector.select(req(url, RequestType.CLICK), resp(url, "content/unknown")));
      assertInstanceOf(DownloadClientlet.class, dispatch(req(url, RequestType.CLICK), resp(url, "content/unknown")));
    }

    final @NonNull URL xhtUrl = new URL("https://example.test/doc.xht");
    assertInstanceOf(HtmlClientlet.class, selector.select(req(xhtUrl, RequestType.CLICK), resp(xhtUrl, "content/unknown")));

    final @NonNull URL htmlUrl = new URL("https://example.test/doc.html");
    assertInstanceOf(HtmlClientlet.class, selector.select(req(htmlUrl, RequestType.CLICK), resp(htmlUrl, "content/unknown")));

    final @NonNull URL txtUrl = new URL("https://example.test/doc.txt");
    assertInstanceOf(TextClientlet.class, dispatch(req(txtUrl, RequestType.CLICK), resp(txtUrl, "content/unknown")));

    final @NonNull URL pngUrl = new URL("https://example.test/img.png");
    assertInstanceOf(ImageClientlet.class, selector.select(req(pngUrl, RequestType.CLICK), resp(pngUrl, "content/unknown")));

    final @NonNull URL svgUnknownUrl = new URL("https://example.test/icon.svg");
    assertInstanceOf(HtmlClientlet.class, selector.select(req(svgUnknownUrl, RequestType.CLICK), resp(svgUnknownUrl, "content/unknown")));

    final @NonNull URL fileSvgUrl = new URL("file:///test/icon.svg");
    assertInstanceOf(HtmlClientlet.class, selector.select(req(fileSvgUrl, RequestType.CLICK), resp(fileSvgUrl, null)));
  }

  @ParameterizedTest
  @CsvSource({
      "text/html, org.lobobrowser.primary.clientlets.html.HtmlClientlet",
      "text/plain, org.lobobrowser.primary.clientlets.TextClientlet",
      "application/json, org.lobobrowser.primary.clientlets.TextClientlet",
      "image/png, org.lobobrowser.primary.clientlets.img.ImageClientlet",
      "image/svg+xml, org.lobobrowser.primary.clientlets.html.HtmlClientlet"
  })
  void normalRenderableMimeTypesKeepExistingRouting(final String mime, final String expectedClass) throws Exception {
    final @NonNull URL url = new URL("https://example.test/resource");
    assertInstanceOf(Class.forName(expectedClass), dispatch(req(url, RequestType.CLICK), resp(url, mime)));
  }
}
