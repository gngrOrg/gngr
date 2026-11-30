/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2015 Uproot Labs India Pvt Ltd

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

package org.lobobrowser.main;

import java.awt.Component;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.lang.reflect.InvocationTargetException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import org.lobobrowser.clientlet.ComponentContent;
import org.lobobrowser.gui.ContentListener;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.util.SecurityUtil;

class GrinderServer implements Runnable {
  private static final Logger logger = Logger.getLogger(GrinderServer.class.getName());
  private static final long INITIAL_BLANK_TIMEOUT_MS = 5_000L;
  private static final long NAV_DONE_TIMEOUT_MS = 30_000L;
  private static final long CONTENT_SET_TIMEOUT_MS = 10_000L;
  private static final long LAYOUT_COMPLETION_TIMEOUT_MS = 15_000L;
  private static final long READY_TO_PAINT_TIMEOUT_MS = 15_000L;
  private static final long POLL_INTERVAL_MS = 20L;

  private final NavigatorFrame frame;
  private final ServerSocket socket;

  public GrinderServer(final NavigatorFrame frame) throws IOException {
    this.frame = frame;
    waitForInitialBlank();
    socket = new ServerSocket(0, 50, InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));
    final Thread t = new Thread(this, "GrinderServer");
    t.setDaemon(true);
    t.start();

  }

  private void waitForInitialBlank() {
    try {
      waitUntil(() -> {
        final NavigatorProgressEvent progressEvent = frame.getProgressEvent();
        return progressEvent != null
            && progressEvent.getProgressType() == ProgressType.DONE
            && frame.getComponentContent() != null;
      }, INITIAL_BLANK_TIMEOUT_MS, 10L, () -> "Timed out waiting for initial about:blank navigation");
      SwingUtilities.invokeAndWait(() -> {
      });
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted waiting for initial about:blank navigation", ie);
    } catch (final TimeoutException | InvocationTargetException e) {
      logger.log(Level.WARNING, "Initial about:blank settle wait did not complete cleanly: " + e.getMessage(), e);
    }
  }

  @Override
  public void run() {
    boolean done = false;
    while (!done) {
      try {
        final ServerSocket ss = socket;
        try (
          final Socket s = ss.accept()) {
          s.setSoTimeout(120000);
          s.setTcpNoDelay(true);
          try (
            final InputStream in = s.getInputStream()) {
            final Reader reader = new InputStreamReader(in);
            final BufferedReader br = new BufferedReader(reader);
            String commandLine = br.readLine();
            if (commandLine != null) {
              final int blankIdx = commandLine.indexOf(' ');
              final String command = blankIdx == -1 ? commandLine : commandLine.substring(0, blankIdx).trim();
              logger.info("Received Grinder command: " + command + ".");
              if ("TO".equals(command)) {
                if (blankIdx != -1) {
                  final String path = commandLine.substring(blankIdx + 1).trim();
                  handleTo(s, br, path);
                } else {
                  markDoneAndWaitForAck(s, br, 1);
                }
              } else if ("SET_SIZE".equals(command)) {
                if (blankIdx != -1) {
                  final String params = commandLine.substring(blankIdx + 1).trim();
                  handleResize(s, br, params);
                } else {
                  markDoneAndWaitForAck(s, br, 1);
                }
              } else if ("SCREENSHOT".equals(command)) {
                handleScreenShot(s, br);
              } else if ("CLOSE".equals(command)) {
                frame.closeWindow();
                done = true;
              } else if ("QUIT".equals(command)) {
                frame.closeWindow();
                PlatformInit.shutdown();
                done = true;
              }
            }
          }
        }
      } catch (final Exception t) {
        logger.log(Level.SEVERE, "Error while handling a Grinder command.", t);
      }
    }

  }

  private void handleResize(final Socket s, final BufferedReader br, final String params) throws IOException {
    final String[] parts = params.split("[,\\s]+");
    if (parts.length < 2) {
      markDoneAndWaitForAck(s, br, 1);
      return;
    }
    final int w;
    final int h;
    try {
      w = Integer.parseInt(parts[0]);
      h = Integer.parseInt(parts[1]);
    } catch (final NumberFormatException nfe) {
      logger.warning("Invalid SET_SIZE dimensions: " + params);
      markDoneAndWaitForAck(s, br, 1);
      return;
    }
    if (w <= 0 || h <= 0) {
      logger.warning("Non-positive SET_SIZE dimensions: " + w + "x" + h);
      markDoneAndWaitForAck(s, br, 1);
      return;
    }
    try {
      SwingUtilities.invokeAndWait(() -> resizeViewportTo(w, h));
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted resizing viewport", ie);
    } catch (final InvocationTargetException e) {
      logger.log(Level.WARNING, "Error resizing viewport", e);
    }

    markDoneAndWaitForAck(s, br, 0);
  }

  private void resizeViewportTo(final int w, final int h) {
    final ComponentContent componentContent = frame.getComponentContent();
    Component viewportComp = componentContent != null ? componentContent.getComponent() : null;
    if (viewportComp == null && frame instanceof Component) {
      viewportComp = (Component) frame;
    }
    final Window window = viewportComp != null ? SwingUtilities.getWindowAncestor(viewportComp) : null;
    if (window == null) {
      frame.resizeWindowTo(w, h);
      return;
    }
    if (window instanceof Frame) {
      final Frame awtFrame = (Frame) window;
      final int state = awtFrame.getExtendedState();
      if ((state & Frame.MAXIMIZED_BOTH) != 0) {
        awtFrame.setExtendedState(state & ~Frame.MAXIMIZED_BOTH);
      }
    }
    for (int attempt = 0; attempt < 2; attempt++) {
      window.validate();
      final int currentW = viewportComp.getWidth();
      final int currentH = viewportComp.getHeight();
      if (currentW <= 0 || currentH <= 0) {
        window.setSize(w, h);
        window.validate();
        break;
      }
      if (attempt > 0 && currentW == w && currentH == h) {
        break;
      }
      final int chromeW = Math.max(0, window.getWidth() - currentW);
      final int chromeH = Math.max(0, window.getHeight() - currentH);
      window.setSize(w + chromeW, h + chromeH);
      window.validate();
    }
    if (logger.isLoggable(Level.INFO)) {
      logger.info("resizeViewportTo(): requested=" + w + "x" + h
          + ", viewport=" + viewportComp.getWidth() + "x" + viewportComp.getHeight()
          + ", window=" + window.getWidth() + "x" + window.getHeight());
    }
  }

  private static void markDoneAndWaitForAck(final Socket s, final BufferedReader br, final int status) throws IOException {
    final DataOutputStream dos = new DataOutputStream(s.getOutputStream());
    dos.writeInt(status);
    dos.flush();

    // Wait for ACK
    br.readLine();
  }

  private boolean isReadyToPaint() throws InterruptedException, InvocationTargetException {
    final boolean[] isReady = { false };
    SwingUtilities.invokeAndWait(() -> {
      final ComponentContent cc = frame.getComponentContent();
      isReady[0] = cc != null && cc.isReadyToPaint();
    });
    return isReady[0];
  }

  private static void waitUntil(final BooleanSupplier condition, final long timeoutMs, final long pollIntervalMs,
      final Supplier<String> timeoutMessageSupplier) throws TimeoutException, InterruptedException {
    final long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMs));
    final long deadlineNanos = System.nanoTime() + timeoutNanos;
    while (!condition.getAsBoolean()) {
      final long remainingNanos = deadlineNanos - System.nanoTime();
      if (remainingNanos <= 0L) {
        throw new TimeoutException(timeoutMessageSupplier.get());
      }
      final long remainingMs = TimeUnit.NANOSECONDS.toMillis(remainingNanos);
      final long sleepMs = Math.max(1L, Math.min(pollIntervalMs, remainingMs));
      Thread.sleep(sleepMs);
    }
  }

  private void waitUntilReadyToPaint(final String context)
      throws TimeoutException, InterruptedException, InvocationTargetException {
    final long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(READY_TO_PAINT_TIMEOUT_MS);
    final long deadlineNanos = System.nanoTime() + timeoutNanos;
    while (!isReadyToPaint()) {
      final long remainingNanos = deadlineNanos - System.nanoTime();
      if (remainingNanos <= 0L) {
        throw new TimeoutException("Timed out after " + READY_TO_PAINT_TIMEOUT_MS + "ms waiting for " + context);
      }
      final long remainingMs = TimeUnit.NANOSECONDS.toMillis(remainingNanos);
      final long sleepMs = Math.max(1L, Math.min(POLL_INTERVAL_MS, remainingMs));
      Thread.sleep(sleepMs);
    }
  }

  private static void writeScreenshotError(final Socket s) throws IOException {
    final DataOutputStream dos = new DataOutputStream(s.getOutputStream());
    dos.writeInt(-1);
    dos.flush();
  }

  private void handleScreenShot(final Socket s, final BufferedReader br) throws IOException {
    try {
      waitUntilReadyToPaint("screenshot capture");
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted while waiting for screenshot readiness", ie);
      writeScreenshotError(s);
      return;
    } catch (final TimeoutException te) {
      logger.log(Level.WARNING, "Screenshot readiness timeout: " + te.getMessage(), te);
      writeScreenshotError(s);
      return;
    } catch (final InvocationTargetException ite) {
      logger.log(Level.SEVERE, "Error checking screenshot readiness", ite);
      writeScreenshotError(s);
      return;
    }

    final BufferedImage[] imgHolder = new BufferedImage[1];
    try {
      SwingUtilities.invokeAndWait(() -> {
        final ComponentContent componentContent = frame.getComponentContent();
        if (componentContent == null) {
          return;
        }
        componentContent.disableRenderHints();

        final Component component = componentContent.getComponent();
        if (component == null) {
          return;
        }
        component.validate();
        final int width = component.getWidth();
        final int height = component.getHeight();
        if (width <= 0 || height <= 0) {
          return;
        }
        final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = img.createGraphics();
        try {
          component.paint(g);
        } finally {
          g.dispose();
        }
        imgHolder[0] = img;
      });
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.SEVERE, "Interrupted while painting component for screenshot", ie);
      writeScreenshotError(s);
      return;
    } catch (final InvocationTargetException ite) {
      logger.log(Level.SEVERE, "Error painting component for screenshot", ite);
      writeScreenshotError(s);
      return;
    }

    final BufferedImage img = imgHolder[0];
    if (img == null) {
      logger.warning("Cannot capture screenshot: component not ready or has zero size.");
      writeScreenshotError(s);
      return;
    }

    final ByteArrayOutputStream bos = new ByteArrayOutputStream();
    ImageIO.write(img, "PNG", bos);
    final OutputStream os = s.getOutputStream();
    {
      final DataOutputStream dos = new DataOutputStream(os);
      dos.writeInt(bos.size());
      dos.flush();
    }
    bos.writeTo(os);
    os.flush();

    // Wait for ACK
    br.readLine();
  }

  private void handleTo(final Socket s, final BufferedReader br, final String path) throws IOException {
    final ComponentContent prevContent = frame.getComponentContent();
    final FramePanel fp = (frame instanceof FramePanel) ? (FramePanel) frame : null;
    final CountDownLatch contentSetLatch = new CountDownLatch(1);
    final AtomicReference<ComponentContent> installedContent = new AtomicReference<>();
    final ContentListener contentListener = fp == null ? null : event -> {
      installedContent.set(event.getContent());
      contentSetLatch.countDown();
    };

    try {
      if (fp != null) {
        SecurityUtil.doPrivileged(() -> {
          fp.addContentListener(contentListener);
          return null;
        });
      }

      frame.setProgressEvent(null);
      frame.navigate(path);

      waitUntil(() -> {
        final NavigatorProgressEvent progressEvent = frame.getProgressEvent();
        return progressEvent != null && progressEvent.getProgressType() == ProgressType.DONE;
      }, NAV_DONE_TIMEOUT_MS, 10L,
          () -> "Timed out after " + NAV_DONE_TIMEOUT_MS + "ms waiting for navigation DONE for " + path);

      if (fp != null) {
        if (!contentSetLatch.await(CONTENT_SET_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
          throw new TimeoutException(
              "Timed out after " + CONTENT_SET_TIMEOUT_MS + "ms waiting for content installation for " + path);
        }
      } else {
        SwingUtilities.invokeAndWait(() -> {
        });
        waitUntil(() -> {
          final ComponentContent cc = frame.getComponentContent();
          return cc != null && cc != prevContent;
        }, CONTENT_SET_TIMEOUT_MS, 10L,
            () -> "Timed out after " + CONTENT_SET_TIMEOUT_MS + "ms waiting for content replacement for " + path);
      }

      final ComponentContent[] contentHolder = new ComponentContent[1];
      @SuppressWarnings("unchecked")
      final Future<Boolean>[] layoutFutureHolder = new Future[1];
      SwingUtilities.invokeAndWait(() -> {
        final ComponentContent cc = installedContent.get() != null ? installedContent.get() : frame.getComponentContent();
        contentHolder[0] = cc;
        if (cc != null) {
          final Component component = cc.getComponent();
          if (component instanceof DefferedLayoutSupport) {
            layoutFutureHolder[0] = ((DefferedLayoutSupport) component).layoutCompletion();
          }
        }
      });

      if (contentHolder[0] == null) {
        throw new IOException("ComponentContent is null after navigation to " + path);
      }

      final Future<Boolean> layoutFuture = layoutFutureHolder[0];
      if (layoutFuture != null) {
        try {
          layoutFuture.get(LAYOUT_COMPLETION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (final TimeoutException te) {
          throw new TimeoutException(
              "Timed out after " + LAYOUT_COMPLETION_TIMEOUT_MS + "ms waiting for layout completion for " + path);
        }
      }

      waitUntilReadyToPaint("navigation to " + path);

      // TODO: reload and wait for navigation after enabling all requests?
      frame.allowAllFirstPartyRequests();

      markDoneAndWaitForAck(s, br, 0);
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted while navigating to: " + path, ie);
      markDoneAndWaitForAck(s, br, 1);
    } catch (final TimeoutException te) {
      logger.log(Level.WARNING, "Timed out while navigating to: " + path + " - " + te.getMessage(), te);
      markDoneAndWaitForAck(s, br, 1);
    } catch (final Exception e) {
      logger.log(Level.WARNING, "Failed to navigate to: " + path, e);
      markDoneAndWaitForAck(s, br, 1);
    } finally {
      if (fp != null && contentListener != null) {
        SecurityUtil.doPrivileged(() -> {
          fp.removeContentListener(contentListener);
          return null;
        });
      }
    }
  }

  public int getPort() {
    return socket.getLocalPort();
  }
}