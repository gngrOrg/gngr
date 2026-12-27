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
package org.lobobrowser.primary.clientlets.download;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Frame;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.net.URL;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.clientlet.CancelClientletException;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.context.ClientletContextImpl;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.primary.gui.download.DownloadDialog;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;

class DownloadClientletTest {

  private static final class StubClientletResponse implements ClientletResponse {
    private final @NonNull URL url;
    private final String method;
    private final String mimeType;
    private final byte[] body;
    private volatile boolean closed = false;

    StubClientletResponse(final @NonNull URL url, final String method, final String mimeType, final byte[] body) {
      this.url = url;
      this.method = method;
      this.mimeType = mimeType;
      this.body = body;
    }

    void closeResponse() {
      this.closed = true;
    }

    private void checkOpen() {
      if (this.closed) {
        throw new IllegalStateException("ClientletResponse already closed");
      }
    }

    @Override
    public @NonNull URL getResponseURL() {
      return url;
    }

    @Override
    public String getLastRequestMethod() {
      return method;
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
      checkOpen();
      return new ByteArrayInputStream(body);
    }

    @Override
    public String getContentType() {
      checkOpen();
      return mimeType;
    }

    @Override
    public String getMimeType() {
      checkOpen();
      return mimeType;
    }

    @Override
    public boolean matches(final String targetMimeType, final String[] fileExtension) {
      return false;
    }

    @Override
    public int getContentLength() {
      checkOpen();
      return body.length;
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
      return RequestType.ADDRESS_BAR;
    }
  }

  @Test
  @Timeout(30)
  void processMarshalsDialogOpeningOntoEdtWithSnapshottedResponseMetadata() throws Exception {
    final @NonNull URL url = new URL("https://example.test/archive.bin#frag");
    final byte[] body = new byte[128];
    final StubClientletResponse response = new StubClientletResponse(url, "GET", "application/octet-stream", body);
    final ClientletContextImpl context = new ClientletContextImpl(new FramePanel(), null, response);

    final CountDownLatch opened = new CountDownLatch(1);
    final AtomicBoolean onEdt = new AtomicBoolean(false);
    final AtomicReference<String> seenMime = new AtomicReference<>();
    final AtomicInteger seenLength = new AtomicInteger(-99);
    final AtomicReference<URL> seenUrl = new AtomicReference<>();
    final AtomicInteger seenSpeed = new AtomicInteger(-99);
    final AtomicReference<UserAgentContext> seenUaContext = new AtomicReference<>();

    final DownloadClientlet clientlet = new DownloadClientlet((mimeType, contentLength, targetUrl, transferSpeed, uaContext) -> {
      onEdt.set(SwingUtilities.isEventDispatchThread());
      seenMime.set(mimeType);
      seenLength.set(contentLength);
      seenUrl.set(targetUrl);
      seenSpeed.set(transferSpeed);
      seenUaContext.set(uaContext);
      opened.countDown();
    });

    final CancelClientletException thrown = assertThrows(CancelClientletException.class, () -> clientlet.process(context));
    assertEquals("download", thrown.getMessage());

    // Simulate RequestEngine closing the response immediately after CancelClientletException.
    response.closeResponse();

    assertTrue(opened.await(5, TimeUnit.SECONDS), "dialog opener should run on the EDT");
    assertTrue(onEdt.get(), "dialog opener must execute on the Swing EDT");
    assertEquals("application/octet-stream", seenMime.get());
    assertEquals(body.length, seenLength.get());
    assertEquals(url, seenUrl.get());
    // In-memory reads can complete in 0 ms, leaving transferSpeed at -1.
    assertTrue((seenSpeed.get() == -1) || (seenSpeed.get() >= 0),
        "transferSpeed should be -1 (unknown) or non-negative, got " + seenSpeed.get());
    assertNotNull(seenUaContext.get());
  }

  @Test
  @Timeout(5)
  void processMarshalsAlertOntoEdtForLocalFileAndNonGetRequests() throws Exception {
    assertAlertRunsOnEdt(new URL("file:///tmp/test.bin"), "GET", "There are no extensions that can render");
    assertAlertRunsOnEdt(new URL("https://example.test/upload"), "POST",
        "Cannot download document that is not accessed with method GET");
  }

  private static void assertAlertRunsOnEdt(final @NonNull URL url, final String method, final String expectedPrefix)
      throws Exception {
    final CountDownLatch alerted = new CountDownLatch(1);
    final AtomicBoolean onEdt = new AtomicBoolean(false);
    final AtomicReference<String> seenMessage = new AtomicReference<>();

    final FramePanel frame = new FramePanel() {
      private static final long serialVersionUID = 1L;

      @Override
      public void alert(final String message) {
        onEdt.set(SwingUtilities.isEventDispatchThread());
        seenMessage.set(message);
        alerted.countDown();
      }
    };

    final StubClientletResponse response = new StubClientletResponse(url, method, "application/octet-stream", new byte[16]);
    final ClientletContextImpl context = new ClientletContextImpl(frame, null, response);

    final CancelClientletException thrown = assertThrows(CancelClientletException.class,
        () -> new DownloadClientlet().process(context));
    assertEquals("cancel", thrown.getMessage());

    assertTrue(alerted.await(5, TimeUnit.SECONDS), "alert should be invoked on the EDT");
    assertTrue(onEdt.get(), "alert must execute on the Swing EDT");
    assertNotNull(seenMessage.get());
    assertTrue(seenMessage.get().startsWith(expectedPrefix),
        "unexpected alert message: " + seenMessage.get());
  }

  @Test
  @Tag("gui")
  @Timeout(30)
  void processOpensDownloadDialogOnEdt() throws Exception {
    final @NonNull URL url = new URL("https://example.test/archive.bin#frag");
    final String expectedTitle = "Download https://example.test/archive.bin";
    final StubClientletResponse response = new StubClientletResponse(url, "GET", "application/octet-stream", new byte[64]);
    final ClientletContextImpl context = new ClientletContextImpl(new FramePanel(), null, response);

    final CancelClientletException thrown = assertThrows(CancelClientletException.class,
        () -> new DownloadClientlet().process(context));
    assertEquals("download", thrown.getMessage());

    SwingUtilities.invokeAndWait(() -> {
      DownloadDialog found = null;
      try {
        for (final Frame frame : Frame.getFrames()) {
          if ((frame instanceof DownloadDialog) && expectedTitle.equals(frame.getTitle())) {
            found = (DownloadDialog) frame;
            break;
          }
        }
        assertNotNull(found, "Expected DownloadDialog with title: " + expectedTitle);
        assertTrue(found.isVisible(), "DownloadDialog should be visible");
      } finally {
        if (found != null) {
          found.dispose();
        }
      }
    });
  }
}
