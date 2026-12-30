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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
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
  static final int DEFAULT_WINDOW_ID = 0;
  private static final int SOCKET_BACKLOG = 128;
  private static final int SOCKET_TIMEOUT_MS = 120_000;
  private static final long INITIAL_BLANK_TIMEOUT_MS = 5_000L;
  private static final long NAV_DONE_TIMEOUT_MS = 30_000L;
  private static final long CONTENT_SET_TIMEOUT_MS = 10_000L;
  private static final long LAYOUT_COMPLETION_TIMEOUT_MS = 15_000L;
  private static final long READY_TO_PAINT_TIMEOUT_MS = 15_000L;
  private static final long POLL_INTERVAL_MS = 20L;

  @FunctionalInterface
  interface WindowOpener {
    NavigatorFrame openBlankWindow() throws IOException;
  }

  private static final class WindowSession {
    final int id;
    final NavigatorFrame frame;
    final ReentrantLock lock = new ReentrantLock();
    volatile boolean closed = false;

    WindowSession(final int id, final NavigatorFrame frame) {
      this.id = id;
      this.frame = frame;
    }
  }

  private final WindowOpener windowOpener;
  private final Runnable shutdownHandler;
  private final ConcurrentHashMap<Integer, WindowSession> windows = new ConcurrentHashMap<>();
  private final AtomicInteger nextWindowId = new AtomicInteger(1);
  private final AtomicInteger workerThreadCounter = new AtomicInteger(1);
  private final Object lifecycleLock = new Object();
  private final CountDownLatch shutdownComplete = new CountDownLatch(1);
  private final ServerSocket socket;
  private final ExecutorService workerPool;
  private volatile boolean done = false;

  public GrinderServer(final NavigatorFrame frame) throws IOException {
    this(frame, () -> PlatformInit.getInstance().launch("about:blank"), PlatformInit::shutdown);
  }

  GrinderServer(final NavigatorFrame initialFrame, final WindowOpener windowOpener, final Runnable shutdownHandler)
      throws IOException {
    Objects.requireNonNull(initialFrame, "initialFrame");
    this.windowOpener = Objects.requireNonNull(windowOpener, "windowOpener");
    this.shutdownHandler = Objects.requireNonNull(shutdownHandler, "shutdownHandler");
    waitForInitialBlank(initialFrame);
    this.windows.put(DEFAULT_WINDOW_ID, new WindowSession(DEFAULT_WINDOW_ID, initialFrame));
    this.socket = new ServerSocket(0, SOCKET_BACKLOG, InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));
    this.workerPool = Executors.newCachedThreadPool(runnable -> {
      final Thread worker = new Thread(runnable, "GrinderServer-worker-" + workerThreadCounter.getAndIncrement());
      worker.setDaemon(true);
      return worker;
    });
    final Thread t = new Thread(this, "GrinderServer");
    t.setDaemon(true);
    t.start();
  }

  private static void waitForInitialBlank(final NavigatorFrame frame) {
    try {
      waitUntil(() -> {
        final NavigatorProgressEvent progressEvent = frame.getProgressEvent();
        return progressEvent != null
            && progressEvent.getProgressType() == ProgressType.DONE
            && frame.getComponentContent() != null;
      }, INITIAL_BLANK_TIMEOUT_MS, 10L, () -> "Timed out waiting for initial about:blank navigation");
      if (!SwingUtilities.isEventDispatchThread()) {
        SwingUtilities.invokeAndWait(() -> {
        });
      }
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted waiting for initial about:blank navigation", ie);
    } catch (final TimeoutException | InvocationTargetException e) {
      logger.log(Level.WARNING, "Initial about:blank settle wait did not complete cleanly: " + e.getMessage(), e);
    }
  }

  @Override
  public void run() {
    try {
      while (!done && !socket.isClosed()) {
        try {
          final Socket s = socket.accept();
          try {
            workerPool.execute(() -> handleConnection(s));
          } catch (final RejectedExecutionException ree) {
            closeQuietly(s);
          }
        } catch (final Exception t) {
          if (!done && !socket.isClosed()) {
            logger.log(Level.SEVERE, "Error while accepting a Grinder command connection.", t);
          }
        }
      }
    } finally {
      closeQuietly(socket);
      workerPool.shutdown();
    }
  }

  private void handleConnection(final Socket s) {
    try (s;
        final InputStream in = s.getInputStream();
        final Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
        final BufferedReader br = new BufferedReader(reader)) {
      s.setSoTimeout(SOCKET_TIMEOUT_MS);
      s.setTcpNoDelay(true);
      final String commandLine = br.readLine();
      if (commandLine == null) {
        return;
      }
      final String trimmed = commandLine.trim();
      if (trimmed.isEmpty()) {
        markDoneAndWaitForAck(s, br, 1);
        return;
      }
      final String[] top = splitFirstWord(trimmed);
      final String command = top[0];
      final String rest = top[1];
      logger.info("Received Grinder command: " + command + ".");

      if ("NEW_WINDOW".equals(command)) {
        if (!rest.isEmpty()) {
          logger.warning("Unexpected arguments for NEW_WINDOW: " + rest);
          writeErrorInt(s, -1);
          return;
        }
        handleNewWindow(s, br);
      } else if ("WIN".equals(command)) {
        handleWinCommand(s, br, rest);
      } else if ("TO".equals(command) || "SET_SIZE".equals(command) || "SCREENSHOT".equals(command)) {
        dispatchWindowCommand(s, br, DEFAULT_WINDOW_ID, command, rest, false);
      } else if ("CLOSE".equals(command)) {
        handleLegacyClose();
      } else if ("QUIT".equals(command)) {
        handleQuit();
      } else {
        logger.warning("Unknown Grinder command: " + command);
        markDoneAndWaitForAck(s, br, 1);
      }
    } catch (final Exception t) {
      if (!done) {
        logger.log(Level.SEVERE, "Error while handling a Grinder command.", t);
      }
    }
  }

  private static String[] splitFirstWord(final String text) {
    final String trimmed = text.trim();
    for (int i = 0; i < trimmed.length(); i++) {
      if (Character.isWhitespace(trimmed.charAt(i))) {
        return new String[] { trimmed.substring(0, i), trimmed.substring(i + 1).trim() };
      }
    }
    return new String[] { trimmed, "" };
  }

  private void handleNewWindow(final Socket s, final BufferedReader br) throws IOException {
    if (done) {
      writeErrorInt(s, -1);
      return;
    }
    final NavigatorFrame newFrame;
    try {
      newFrame = windowOpener.openBlankWindow();
      if (newFrame == null) {
        logger.warning("NEW_WINDOW failed: window opener returned null.");
        writeErrorInt(s, -1);
        return;
      }
      waitForInitialBlank(newFrame);
    } catch (final Exception e) {
      logger.log(Level.WARNING, "Failed to open new Grinder window.", e);
      writeErrorInt(s, -1);
      return;
    }

    final int windowId;
    synchronized (lifecycleLock) {
      if (done) {
        closeFrame(newFrame);
        writeErrorInt(s, -1);
        return;
      }
      windowId = nextWindowId.getAndIncrement();
      windows.put(windowId, new WindowSession(windowId, newFrame));
    }
    markDoneAndWaitForAck(s, br, windowId);
  }

  private void handleWinCommand(final Socket s, final BufferedReader br, final String rest) throws IOException {
    if (rest.isEmpty()) {
      markDoneAndWaitForAck(s, br, 1);
      return;
    }
    final String[] idAndRest = splitFirstWord(rest);
    final String idToken = idAndRest[0];
    final String afterId = idAndRest[1];
    if (afterId.isEmpty()) {
      markDoneAndWaitForAck(s, br, 1);
      return;
    }
    final String[] cmdAndArgs = splitFirstWord(afterId);
    final String subCommand = cmdAndArgs[0];
    final String subArgs = cmdAndArgs[1];

    final int windowId;
    try {
      windowId = Integer.parseInt(idToken);
    } catch (final NumberFormatException nfe) {
      logger.warning("Invalid Grinder window ID: " + idToken);
      sendWindowCommandError(s, br, subCommand);
      return;
    }
    if (windowId < 0) {
      logger.warning("Negative Grinder window ID: " + windowId);
      sendWindowCommandError(s, br, subCommand);
      return;
    }
    dispatchWindowCommand(s, br, windowId, subCommand, subArgs, true);
  }

  private void dispatchWindowCommand(final Socket s, final BufferedReader br, final int windowId,
      final String subCommand, final String subArgs, final boolean explicitWin) throws IOException {
    if ("CLOSE".equals(subCommand) && explicitWin) {
      final WindowSession removed = windows.remove(windowId);
      if (removed == null) {
        markDoneAndWaitForAck(s, br, 1);
        return;
      }
      removed.lock.lock();
      try {
        if (!removed.closed) {
          removed.closed = true;
          closeFrame(removed.frame);
        }
      } finally {
        removed.lock.unlock();
      }
      markDoneAndWaitForAck(s, br, 0);
      return;
    }

    if ("TO".equals(subCommand) || "SET_SIZE".equals(subCommand)) {
      if (subArgs.isEmpty()) {
        markDoneAndWaitForAck(s, br, 1);
        return;
      }
    } else if (!"SCREENSHOT".equals(subCommand)) {
      logger.warning("Invalid Grinder window subcommand: " + subCommand);
      markDoneAndWaitForAck(s, br, 1);
      return;
    }

    final WindowSession session = windows.get(windowId);
    if (session == null) {
      sendWindowCommandError(s, br, subCommand);
      return;
    }

    session.lock.lock();
    try {
      if (session.closed || done) {
        sendWindowCommandError(s, br, subCommand);
        return;
      }
      if ("TO".equals(subCommand)) {
        handleTo(session.frame, s, br, subArgs);
      } else if ("SET_SIZE".equals(subCommand)) {
        handleResize(session.frame, s, br, subArgs);
      } else {
        handleScreenShot(session.frame, s, br);
      }
    } finally {
      session.lock.unlock();
    }
  }

  private static void sendWindowCommandError(final Socket s, final BufferedReader br, final String subCommand)
      throws IOException {
    if ("SCREENSHOT".equals(subCommand)) {
      writeScreenshotError(s);
    } else {
      markDoneAndWaitForAck(s, br, 1);
    }
  }

  private void handleLegacyClose() {
    shutdownServer(false);
  }

  private void handleQuit() {
    shutdownServer(true);
  }

  void stop() {
    shutdownServer(false);
  }

  int getOpenWindowCount() {
    return windows.size();
  }

  boolean isDone() {
    return done;
  }

  boolean awaitShutdown(final long timeout, final TimeUnit unit) throws InterruptedException {
    return shutdownComplete.await(timeout, unit);
  }

  private void shutdownServer(final boolean invokeShutdownHandler) {
    final List<WindowSession> toClose;
    synchronized (lifecycleLock) {
      if (done) {
        return;
      }
      toClose = new ArrayList<>(windows.values());
      windows.clear();
      done = true;
    }
    try {
      closeQuietly(socket);
      workerPool.shutdownNow();
      // Clear interrupt status if invoked from a workerPool thread so invokeAndWait succeeds while closing frames.
      Thread.interrupted();

      for (final WindowSession session : toClose) {
        boolean locked = false;
        try {
          locked = session.lock.tryLock(1, TimeUnit.SECONDS);
        } catch (final InterruptedException ie) {
          Thread.interrupted();
        }
        try {
          if (!session.closed) {
            session.closed = true;
            closeFrame(session.frame);
          }
        } finally {
          if (locked) {
            session.lock.unlock();
          }
        }
      }
      if (invokeShutdownHandler) {
        shutdownHandler.run();
      }
    } finally {
      shutdownComplete.countDown();
    }
  }

  private static void closeFrame(final NavigatorFrame frame) {
    if (frame == null) {
      return;
    }
    if (SwingUtilities.isEventDispatchThread()) {
      frame.closeWindow();
      return;
    }
    try {
      SwingUtilities.invokeAndWait(frame::closeWindow);
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted closing Grinder window", ie);
    } catch (final InvocationTargetException | RuntimeException e) {
      logger.log(Level.WARNING, "Error closing Grinder window", e);
    }
  }

  private static void closeQuietly(final java.io.Closeable closeable) {
    if (closeable != null) {
      try {
        closeable.close();
      } catch (final IOException ignored) {
      }
    }
  }

  private void handleResize(final NavigatorFrame frame, final Socket s, final BufferedReader br, final String params)
      throws IOException {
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
      SwingUtilities.invokeAndWait(() -> resizeViewportTo(frame, w, h));
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted resizing viewport", ie);
    } catch (final InvocationTargetException e) {
      logger.log(Level.WARNING, "Error resizing viewport", e);
    }

    markDoneAndWaitForAck(s, br, 0);
  }

  private static void resizeViewportTo(final NavigatorFrame frame, final int w, final int h) {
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

  private static boolean isReadyToPaint(final NavigatorFrame frame)
      throws InterruptedException, InvocationTargetException {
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

  private static void waitUntilReadyToPaint(final NavigatorFrame frame, final String context)
      throws TimeoutException, InterruptedException, InvocationTargetException {
    final long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(READY_TO_PAINT_TIMEOUT_MS);
    final long deadlineNanos = System.nanoTime() + timeoutNanos;
    while (!isReadyToPaint(frame)) {
      final long remainingNanos = deadlineNanos - System.nanoTime();
      if (remainingNanos <= 0L) {
        throw new TimeoutException("Timed out after " + READY_TO_PAINT_TIMEOUT_MS + "ms waiting for " + context);
      }
      final long remainingMs = TimeUnit.NANOSECONDS.toMillis(remainingNanos);
      final long sleepMs = Math.max(1L, Math.min(POLL_INTERVAL_MS, remainingMs));
      Thread.sleep(sleepMs);
    }
  }

  private static void writeErrorInt(final Socket s, final int value) throws IOException {
    final DataOutputStream dos = new DataOutputStream(s.getOutputStream());
    dos.writeInt(value);
    dos.flush();
  }

  private static void writeScreenshotError(final Socket s) throws IOException {
    writeErrorInt(s, -1);
  }

  private void handleScreenShot(final NavigatorFrame frame, final Socket s, final BufferedReader br) throws IOException {
    try {
      waitUntilReadyToPaint(frame, "screenshot capture");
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

  private void handleTo(final NavigatorFrame frame, final Socket s, final BufferedReader br, final String path)
      throws IOException {
    final ComponentContent prevContent = frame.getComponentContent();
    final FramePanel fp = (frame instanceof FramePanel) ? (FramePanel) frame : null;
    final CountDownLatch contentSetLatch = new CountDownLatch(1);
    final var installedContent = new AtomicReference<ComponentContent>();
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
      frame.navigate(path, org.lobobrowser.ua.RequestType.CHROME);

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

      waitUntilReadyToPaint(frame, "navigation to " + path);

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