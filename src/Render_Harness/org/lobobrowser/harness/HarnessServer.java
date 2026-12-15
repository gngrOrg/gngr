/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngr authors

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.
*/

package org.lobobrowser.harness;

import java.awt.Component;
import java.awt.Dimension;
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
import java.net.MalformedURLException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import org.lobobrowser.html.gui.HtmlPanel;
import org.lobobrowser.ua.UserAgentContext;

/**
 * Grinder command server for the Render Harness.
 * Handles single-window and multi-window commands (NEW_WINDOW, WIN, TO, SET_SIZE, SCREENSHOT, CLOSE, QUIT).
 */
public class HarnessServer implements Runnable {
  private static final Logger logger = Logger.getLogger(HarnessServer.class.getName());

  static final int DEFAULT_WINDOW_ID = 0;
  static final int DEFAULT_WIDTH = 900;
  static final int DEFAULT_HEIGHT = 900;
  static final long DEFAULT_LAYOUT_BLOCK_TIMEOUT_MS = OffscreenRenderSession.DEFAULT_LAYOUT_BLOCK_TIMEOUT_MS;
  static final long DEFAULT_LAYOUT_COMPLETION_TIMEOUT_MS = OffscreenRenderSession.DEFAULT_LAYOUT_COMPLETION_TIMEOUT_MS;
  static final long DEFAULT_READY_TO_PAINT_TIMEOUT_MS = OffscreenRenderSession.DEFAULT_READY_TO_PAINT_TIMEOUT_MS;
  private static final int SOCKET_BACKLOG = 128;
  private static final int SOCKET_TIMEOUT_MS = 120_000;

  static final class WindowResources {
    final HtmlPanel panel;
    final UserAgentContext ucontext;
    final HarnessHtmlRendererContext rcontext;

    WindowResources(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext) {
      this.panel = Objects.requireNonNull(panel, "panel");
      this.ucontext = Objects.requireNonNull(ucontext, "ucontext");
      this.rcontext = Objects.requireNonNull(rcontext, "rcontext");
    }
  }

  @FunctionalInterface
  interface WindowFactory {
    WindowResources createWindow(int width, int height) throws IOException;
  }

  private static final class WindowSession {
    final int id;
    final OffscreenRenderSession renderSession;
    final ReentrantLock lock = new ReentrantLock();
    volatile boolean closed = false;

    WindowSession(final int id, final OffscreenRenderSession renderSession) {
      this.id = id;
      this.renderSession = renderSession;
    }
  }

  private final int initialWidth;
  private final int initialHeight;
  private final WindowFactory windowFactory;
  private final Runnable shutdownHandler;
  private final ServerSocket socket;
  private final ExecutorService workerPool;
  private final ConcurrentHashMap<Integer, WindowSession> windows = new ConcurrentHashMap<>();
  private final AtomicInteger nextWindowId = new AtomicInteger(1);
  private final AtomicInteger workerThreadCounter = new AtomicInteger(1);
  private final Object lifecycleLock = new Object();
  private final CountDownLatch shutdownComplete = new CountDownLatch(1);
  private final long layoutBlockTimeoutMs;
  private final long layoutCompletionTimeoutMs;
  private final long readyToPaintTimeoutMs;

  private volatile boolean done = false;

  public HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext) throws IOException {
    this(panel, ucontext, rcontext, resolveInitialSize(panel));
  }

  private HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext,
      final Dimension initialSize) throws IOException {
    this(panel, ucontext, rcontext, initialSize.width, initialSize.height);
  }

  public HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext,
      final int initialWidth, final int initialHeight) throws IOException {
    this(panel, ucontext, rcontext, initialWidth, initialHeight,
        DEFAULT_LAYOUT_BLOCK_TIMEOUT_MS,
        DEFAULT_LAYOUT_COMPLETION_TIMEOUT_MS,
        DEFAULT_READY_TO_PAINT_TIMEOUT_MS);
  }

  HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext,
      final long layoutBlockTimeoutMs, final long layoutCompletionTimeoutMs, final long readyToPaintTimeoutMs) throws IOException {
    this(panel, ucontext, rcontext, resolveInitialSize(panel),
        layoutBlockTimeoutMs, layoutCompletionTimeoutMs, readyToPaintTimeoutMs);
  }

  private HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext,
      final Dimension initialSize,
      final long layoutBlockTimeoutMs, final long layoutCompletionTimeoutMs, final long readyToPaintTimeoutMs) throws IOException {
    this(panel, ucontext, rcontext, initialSize.width, initialSize.height,
        layoutBlockTimeoutMs, layoutCompletionTimeoutMs, readyToPaintTimeoutMs);
  }

  HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext,
      final int initialWidth, final int initialHeight,
      final long layoutBlockTimeoutMs, final long layoutCompletionTimeoutMs, final long readyToPaintTimeoutMs) throws IOException {
    this(panel, ucontext, rcontext, initialWidth, initialHeight,
        layoutBlockTimeoutMs, layoutCompletionTimeoutMs, readyToPaintTimeoutMs,
        RenderHarnessMain::createOffscreenWindow, RenderHarnessMain::shutdown);
  }

  HarnessServer(final HtmlPanel panel, final UserAgentContext ucontext, final HarnessHtmlRendererContext rcontext,
      final int initialWidth, final int initialHeight,
      final long layoutBlockTimeoutMs, final long layoutCompletionTimeoutMs, final long readyToPaintTimeoutMs,
      final WindowFactory windowFactory, final Runnable shutdownHandler) throws IOException {
    if (initialWidth <= 0 || initialHeight <= 0) {
      throw new IllegalArgumentException("Initial dimensions must be positive: " + initialWidth + "x" + initialHeight);
    }
    Objects.requireNonNull(panel, "panel");
    Objects.requireNonNull(ucontext, "ucontext");
    Objects.requireNonNull(rcontext, "rcontext");
    this.windowFactory = Objects.requireNonNull(windowFactory, "windowFactory");
    this.shutdownHandler = Objects.requireNonNull(shutdownHandler, "shutdownHandler");
    this.initialWidth = initialWidth;
    this.initialHeight = initialHeight;
    this.layoutBlockTimeoutMs = Math.max(0L, layoutBlockTimeoutMs);
    this.layoutCompletionTimeoutMs = Math.max(0L, layoutCompletionTimeoutMs);
    this.readyToPaintTimeoutMs = Math.max(0L, readyToPaintTimeoutMs);
    this.socket = new ServerSocket(0, SOCKET_BACKLOG, InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));
    this.workerPool = Executors.newCachedThreadPool(runnable -> {
      final Thread worker = new Thread(runnable, "HarnessGrinderServer-worker-" + workerThreadCounter.getAndIncrement());
      worker.setDaemon(true);
      return worker;
    });

    final OffscreenRenderSession initialRenderSession = new OffscreenRenderSession(
        panel, ucontext, rcontext, initialWidth, initialHeight,
        this.layoutBlockTimeoutMs, this.layoutCompletionTimeoutMs, this.readyToPaintTimeoutMs);
    final WindowSession initialSession = new WindowSession(DEFAULT_WINDOW_ID, initialRenderSession);
    this.windows.put(DEFAULT_WINDOW_ID, initialSession);
    initialRenderSession.loadBlankDocument();

    final Thread t = new Thread(this, "HarnessGrinderServer");
    t.setDaemon(true);
    t.start();
  }

  private static Dimension resolveInitialSize(final HtmlPanel panel) {
    final int[] size = { 0, 0 };
    if (panel != null) {
      final Runnable reader = () -> {
        size[0] = panel.getWidth();
        size[1] = panel.getHeight();
      };
      if (SwingUtilities.isEventDispatchThread()) {
        reader.run();
      } else {
        try {
          SwingUtilities.invokeAndWait(reader);
        } catch (final InterruptedException ie) {
          Thread.currentThread().interrupt();
          logger.log(Level.WARNING, "Interrupted reading initial panel size", ie);
        } catch (final InvocationTargetException ite) {
          logger.log(Level.WARNING, "Error reading initial panel size", ite);
        }
      }
    }
    return new Dimension(
        size[0] > 0 ? size[0] : DEFAULT_WIDTH,
        size[1] > 0 ? size[1] : DEFAULT_HEIGHT);
  }

  public int getPort() {
    return socket.getLocalPort();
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
            logger.log(Level.SEVERE, "Error accepting Harness Grinder connection", t);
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
      logger.info("Received Harness Grinder command: " + command);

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
        handleClose();
      } else if ("QUIT".equals(command)) {
        handleQuit();
      } else {
        logger.warning("Unknown command: " + command);
        markDoneAndWaitForAck(s, br, 1);
      }
    } catch (final Exception t) {
      if (!done) {
        logger.log(Level.SEVERE, "Error handling Grinder command", t);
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
    final WindowResources res;
    try {
      res = windowFactory.createWindow(initialWidth, initialHeight);
      if (res == null) {
        logger.warning("NEW_WINDOW failed: window factory returned null.");
        writeErrorInt(s, -1);
        return;
      }
    } catch (final Exception e) {
      logger.log(Level.WARNING, "Failed to create new offscreen window", e);
      writeErrorInt(s, -1);
      return;
    }

    final WindowSession newSession;
    final int windowId;
    synchronized (lifecycleLock) {
      if (done) {
        OffscreenRenderSession.clearPanel(res.panel);
        writeErrorInt(s, -1);
        return;
      }
      windowId = nextWindowId.getAndIncrement();
      final OffscreenRenderSession renderSession = new OffscreenRenderSession(
          res.panel, res.ucontext, res.rcontext, initialWidth, initialHeight,
          layoutBlockTimeoutMs, layoutCompletionTimeoutMs, readyToPaintTimeoutMs);
      newSession = new WindowSession(windowId, renderSession);
      windows.put(windowId, newSession);
    }

    newSession.lock.lock();
    try {
      if (!newSession.closed && !done) {
        newSession.renderSession.loadBlankDocument();
      }
    } finally {
      newSession.lock.unlock();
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
      logger.warning("Invalid Harness Grinder window ID: " + idToken);
      sendWindowCommandError(s, br, subCommand);
      return;
    }
    if (windowId < 0) {
      logger.warning("Negative Harness Grinder window ID: " + windowId);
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
          removed.renderSession.clear();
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
      logger.warning("Invalid Harness Grinder window subcommand: " + subCommand);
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
        handleTo(session, s, br, subArgs);
      } else if ("SET_SIZE".equals(subCommand)) {
        handleResize(session, s, br, subArgs);
      } else {
        handleScreenShot(session, s, br);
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

  private void handleResize(final WindowSession session, final Socket s, final BufferedReader br, final String params)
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
      session.renderSession.setSize(w, h);
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted resizing viewport", ie);
    } catch (final InvocationTargetException e) {
      logger.log(Level.WARNING, "Error resizing viewport", e);
    }

    markDoneAndWaitForAck(s, br, 0);
  }

  public static URL resolveURL(final String path) throws MalformedURLException {
    return OffscreenRenderSession.resolveURL(path);
  }

  private void handleTo(final WindowSession session, final Socket s, final BufferedReader br, final String path)
      throws IOException {
    try {
      session.renderSession.load(path);
      markDoneAndWaitForAck(s, br, 0);
    } catch (final MalformedURLException mue) {
      logger.warning("Invalid URL or path: " + path);
      markDoneAndWaitForAck(s, br, 1);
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
    }
  }

  private void handleScreenShot(final WindowSession session, final Socket s, final BufferedReader br)
      throws IOException {
    final BufferedImage img;
    try {
      img = session.renderSession.renderImage();
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted while waiting/painting for screenshot", ie);
      writeScreenshotError(s);
      return;
    } catch (final TimeoutException te) {
      logger.log(Level.WARNING, "Screenshot readiness timeout: " + te.getMessage(), te);
      writeScreenshotError(s);
      return;
    } catch (final Exception e) {
      logger.log(Level.SEVERE, "Error painting component", e);
      writeScreenshotError(s);
      return;
    }

    final ByteArrayOutputStream bos = new ByteArrayOutputStream();
    ImageIO.write(img, "PNG", bos);

    final OutputStream os = s.getOutputStream();
    final DataOutputStream dos = new DataOutputStream(os);
    dos.writeInt(bos.size());
    dos.flush();
    bos.writeTo(os);
    os.flush();

    // Wait for ACK
    br.readLine();
  }

  private static void writeErrorInt(final Socket s, final int value) throws IOException {
    final DataOutputStream dos = new DataOutputStream(s.getOutputStream());
    dos.writeInt(value);
    dos.flush();
  }

  private static void writeScreenshotError(final Socket s) throws IOException {
    writeErrorInt(s, -1);
  }

  private void handleClose() {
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
      // Clear interrupt status if invoked from a workerPool thread so invokeAndWait succeeds while clearing panels.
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
            session.renderSession.clear();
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

  private static void closeQuietly(final java.io.Closeable closeable) {
    if (closeable != null) {
      try {
        closeable.close();
      } catch (final IOException ignored) {
      }
    }
  }

  private static void markDoneAndWaitForAck(final Socket s, final BufferedReader br, final int status) throws IOException {
    final DataOutputStream dos = new DataOutputStream(s.getOutputStream());
    dos.writeInt(status);
    dos.flush();
    br.readLine();
  }

  static void layoutComponentTree(final Component comp) {
    OffscreenRenderSession.layoutComponentTree(comp);
  }

  static String resolveMimeType(final String contentType, final URL url) {
    return OffscreenRenderSession.resolveMimeType(contentType, url);
  }

  static String resolveCharset(final String contentType) {
    return OffscreenRenderSession.resolveCharset(contentType);
  }
}
