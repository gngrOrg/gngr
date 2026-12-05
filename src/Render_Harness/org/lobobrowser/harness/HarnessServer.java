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
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.io.StringReader;
import java.lang.reflect.InvocationTargetException;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;

import org.lobobrowser.html.BrowserFrame;
import org.lobobrowser.html.domimpl.FrameNode;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.gui.FrameSetPanel;
import org.lobobrowser.html.gui.HtmlBlockPanel;
import org.lobobrowser.html.gui.HtmlPanel;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLCollection;

/**
 * Grinder command server for the Render Harness.
 * Handles single-window and multi-window commands (NEW_WINDOW, WIN, TO, SET_SIZE, SCREENSHOT, CLOSE, QUIT).
 */
public class HarnessServer implements Runnable {
  private static final Logger logger = Logger.getLogger(HarnessServer.class.getName());

  static final int DEFAULT_WINDOW_ID = 0;
  static final int DEFAULT_WIDTH = 900;
  static final int DEFAULT_HEIGHT = 900;
  static final long DEFAULT_LAYOUT_BLOCK_TIMEOUT_MS = 10_000L;
  static final long DEFAULT_LAYOUT_COMPLETION_TIMEOUT_MS = 10_000L;
  static final long DEFAULT_READY_TO_PAINT_TIMEOUT_MS = 5_000L;
  private static final int SOCKET_BACKLOG = 128;
  private static final int SOCKET_TIMEOUT_MS = 120_000;
  private static final long BLANK_DOC_TIMEOUT_MS = 2_000L;
  private static final long BLANK_DOC_POLL_INTERVAL_MS = 5L;
  private static final long LAYOUT_BLOCK_POLL_INTERVAL_MS = 10L;
  private static final long READY_POLL_INTERVAL_MS = 20L;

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
    final HtmlPanel panel;
    final UserAgentContext ucontext;
    final HarnessHtmlRendererContext rcontext;
    final ReentrantLock lock = new ReentrantLock();
    volatile int currentWidth;
    volatile int currentHeight;
    volatile boolean closed = false;

    WindowSession(final int id, final HtmlPanel panel, final UserAgentContext ucontext,
        final HarnessHtmlRendererContext rcontext, final int width, final int height) {
      this.id = id;
      this.panel = panel;
      this.ucontext = ucontext;
      this.rcontext = rcontext;
      this.currentWidth = width;
      this.currentHeight = height;
    }

    int getActiveRequestCount() {
      if (ucontext instanceof HarnessUserAgentContext) {
        return ((HarnessUserAgentContext) ucontext).getActiveRequestCount();
      }
      return HarnessNetworkRequest.getActiveRequestCount();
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

    final WindowSession initialSession = new WindowSession(
        DEFAULT_WINDOW_ID, panel, ucontext, rcontext, initialWidth, initialHeight);
    this.windows.put(DEFAULT_WINDOW_ID, initialSession);
    loadBlankDocument(initialSession);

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

  private void loadBlankDocument(final WindowSession session) {
    try {
      session.rcontext.setCurrentURL("http://localhost/blank");
      final DocumentBuilderImpl builder = new DocumentBuilderImpl(session.ucontext, session.rcontext);
      final InputSourceImpl is = new InputSourceImpl(new StringReader("<!DOCTYPE html><html><body></body></html>"), "http://localhost/blank");
      final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(is);
      final int width = session.currentWidth;
      final int height = session.currentHeight;
      SwingUtilities.invokeAndWait(() -> {
        session.panel.setSize(width, height);
        session.panel.setBounds(0, 0, width, height);
        session.panel.setDocument(doc, session.rcontext);
      });
      doc.finishModifications();
      waitUntil(() -> !doc.layoutBlocked.get(), BLANK_DOC_TIMEOUT_MS, BLANK_DOC_POLL_INTERVAL_MS,
          () -> "Timed out after " + BLANK_DOC_TIMEOUT_MS + "ms waiting for blank document layout unblock");
      SwingUtilities.invokeAndWait(() -> layoutComponentTree(session.panel));
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted initializing blank document", ie);
    } catch (Exception e) {
      logger.log(Level.WARNING, "Error initializing blank document", e);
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
        clearPanel(res.panel);
        writeErrorInt(s, -1);
        return;
      }
      windowId = nextWindowId.getAndIncrement();
      newSession = new WindowSession(windowId, res.panel, res.ucontext, res.rcontext, initialWidth, initialHeight);
      windows.put(windowId, newSession);
    }

    newSession.lock.lock();
    try {
      if (!newSession.closed && !done) {
        loadBlankDocument(newSession);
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
          clearPanel(removed.panel);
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
    session.currentWidth = w;
    session.currentHeight = h;

    try {
      SwingUtilities.invokeAndWait(() -> {
        session.panel.setSize(w, h);
        session.panel.setBounds(0, 0, w, h);
        layoutComponentTree(session.panel);
      });
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted resizing viewport", ie);
    } catch (InvocationTargetException e) {
      logger.log(Level.WARNING, "Error resizing viewport", e);
    }

    markDoneAndWaitForAck(s, br, 0);
  }

  public static URL resolveURL(final String path) throws MalformedURLException {
    if (path == null || path.isEmpty()) {
      throw new MalformedURLException("Empty path");
    }

    // 1. If it already has a protocol scheme, parse directly
    if (path.regionMatches(true, 0, "data:", 0, 5)) {
      RenderHarnessMain.registerProtocolHandlers();
      return new URL(path);
    }
    if (path.contains("://") || path.startsWith("file:") || path.startsWith("jar:")) {
      return new URL(path);
    }

    // 2. Absolute filesystem paths (/... or C:\...)
    if (path.startsWith("/") || (path.length() > 2 && Character.isLetter(path.charAt(0)) && path.charAt(1) == ':' && (path.charAt(2) == '/' || path.charAt(2) == '\\'))) {
      return new File(path).toURI().toURL();
    }

    // 3. Explicit relative filesystem paths (./... or ../...)
    if (path.startsWith("./") || path.startsWith("../")) {
      return new File(path).toURI().toURL();
    }

    // 4. Existing file or directory on local filesystem
    final File localFile = new File(path);
    if (localFile.exists()) {
      return localFile.toURI().toURL();
    }

    // 5. Hostname or host:port (e.g. localhost:8000/..., 127.0.0.1:8000/..., example.com/...)
    return new URL("http://" + path);
  }

  private void handleTo(final WindowSession session, final Socket s, final BufferedReader br, final String path)
      throws IOException {
    final URL url;
    try {
      url = resolveURL(path);
    } catch (Exception e) {
      logger.warning("Invalid URL or path: " + path);
      markDoneAndWaitForAck(s, br, 1);
      return;
    }

    try {
      session.rcontext.setCurrentURL(url.toExternalForm());

      final URLConnection conn = HarnessNetworkRequest.encodeHttpUrl(url).openConnection();
      conn.setConnectTimeout(10000);
      conn.setReadTimeout(15000);
      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; gngr/1.0; RenderHarness)");

      final String rawContentType = conn.getContentType();
      final String charset = resolveCharset(rawContentType);
      final String mimeType = resolveMimeType(rawContentType, url);

      final HTMLDocumentImpl doc;
      try (InputStream in = conn.getInputStream()) {
        final InputSourceImpl is = new InputSourceImpl(in, url.toExternalForm(), charset);
        final DocumentBuilderImpl builder = new DocumentBuilderImpl(session.ucontext, session.rcontext);
        doc = (HTMLDocumentImpl) builder.createDocument(is, mimeType);
        doc.load(false);
      }

      final int width = session.currentWidth;
      final int height = session.currentHeight;
      SwingUtilities.invokeAndWait(() -> {
        session.panel.setSize(width, height);
        session.panel.setBounds(0, 0, width, height);
        session.panel.setDocument(doc, session.rcontext);
      });

      doc.finishModifications();

      // Wait for layout-blocking jobs (e.g. external <link> stylesheets) and in-flight requests to finish
      waitUntil(() -> !doc.layoutBlocked.get() && session.getActiveRequestCount() == 0,
          layoutBlockTimeoutMs, LAYOUT_BLOCK_POLL_INTERVAL_MS, () ->
              "Timed out after " + layoutBlockTimeoutMs + "ms waiting for layout unblock/network requests for " + url
                  + " (layoutBlocked=" + doc.layoutBlocked.get()
                  + ", activeRequests=" + session.getActiveRequestCount() + ")");

      // Trigger layout on EDT now that layout is unblocked and external stylesheets are loaded
      @SuppressWarnings("unchecked")
      final Future<Boolean>[] layoutFutureHolder = new Future[1];
      SwingUtilities.invokeAndWait(() -> {
        session.panel.setSize(width, height);
        session.panel.setBounds(0, 0, width, height);
        layoutComponentTree(session.panel);
        if (session.panel.getFrameSetPanel() == null) {
          layoutFutureHolder[0] = session.panel.layoutCompletion();
        }
      });

      // Wait for layout completion
      final Future<Boolean> layoutFuture = layoutFutureHolder[0];
      if (layoutFuture != null) {
        try {
          final Boolean completed = layoutFuture.get(layoutCompletionTimeoutMs, TimeUnit.MILLISECONDS);
          if (Boolean.FALSE.equals(completed)) {
            throw new IOException("Layout failed for " + url);
          }
        } catch (TimeoutException te) {
          throw new TimeoutException(
              "Timed out after " + layoutCompletionTimeoutMs + "ms waiting for layout completion for " + url);
        }
      }

      // Wait until ready to paint and no active network requests remain
      waitUntilReadyToPaint(session, "ready-to-paint after navigation to " + url);

      markDoneAndWaitForAck(s, br, 0);
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted while navigating to: " + path, ie);
      markDoneAndWaitForAck(s, br, 1);
    } catch (TimeoutException te) {
      logger.log(Level.WARNING, "Timed out while navigating to: " + path + " - " + te.getMessage(), te);
      markDoneAndWaitForAck(s, br, 1);
    } catch (Exception e) {
      logger.log(Level.WARNING, "Failed to navigate to: " + path, e);
      markDoneAndWaitForAck(s, br, 1);
    }
  }

  private void handleScreenShot(final WindowSession session, final Socket s, final BufferedReader br)
      throws IOException {
    try {
      waitUntilReadyToPaint(session, "screenshot capture");
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted while waiting for screenshot readiness", ie);
      writeScreenshotError(s);
      return;
    } catch (TimeoutException te) {
      logger.log(Level.WARNING, "Screenshot readiness timeout: " + te.getMessage(), te);
      writeScreenshotError(s);
      return;
    } catch (InvocationTargetException ite) {
      logger.log(Level.SEVERE, "Error checking screenshot readiness", ite);
      writeScreenshotError(s);
      return;
    }

    final int width = Math.max(1, session.currentWidth);
    final int height = Math.max(1, session.currentHeight);
    final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      SwingUtilities.invokeAndWait(() -> {
        session.panel.setSize(width, height);
        session.panel.setBounds(0, 0, width, height);
        disableRenderHintsTree(session.panel);
        layoutComponentTree(session.panel);
        session.panel.paint(g);
      });
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.SEVERE, "Interrupted while painting component for screenshot", ie);
      writeScreenshotError(s);
      return;
    } catch (Exception e) {
      logger.log(Level.SEVERE, "Error painting component", e);
      writeScreenshotError(s);
      return;
    } finally {
      g.dispose();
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
            clearPanel(session.panel);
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

  private static void clearPanel(final HtmlPanel panel) {
    if (panel == null) {
      return;
    }
    if (SwingUtilities.isEventDispatchThread()) {
      panel.clearDocument();
      return;
    }
    try {
      SwingUtilities.invokeAndWait(panel::clearDocument);
    } catch (final InterruptedException ie) {
      Thread.currentThread().interrupt();
      logger.log(Level.WARNING, "Interrupted clearing HtmlPanel", ie);
    } catch (final InvocationTargetException | RuntimeException e) {
      logger.log(Level.WARNING, "Error clearing HtmlPanel", e);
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

  @FunctionalInterface
  private interface ReadyCondition {
    boolean isSatisfied() throws InterruptedException, InvocationTargetException;
  }

  private static void waitUntil(final ReadyCondition condition, final long timeoutMs, final long pollIntervalMs,
      final Supplier<String> timeoutMessageSupplier)
      throws TimeoutException, InterruptedException, InvocationTargetException {
    final long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMs));
    final long deadlineNanos = System.nanoTime() + timeoutNanos;
    while (!condition.isSatisfied()) {
      final long remainingNanos = deadlineNanos - System.nanoTime();
      if (remainingNanos <= 0L) {
        throw new TimeoutException(timeoutMessageSupplier.get());
      }
      final long remainingMs = TimeUnit.NANOSECONDS.toMillis(remainingNanos);
      final long sleepMs = Math.max(1L, Math.min(pollIntervalMs, remainingMs));
      Thread.sleep(sleepMs);
    }
  }

  private void waitUntilReadyToPaint(final WindowSession session, final String context)
      throws TimeoutException, InterruptedException, InvocationTargetException {
    final boolean[] lastReady = { false };
    waitUntil(() -> {
      final boolean ready = isReadyToPaint(session);
      lastReady[0] = ready;
      return ready && session.getActiveRequestCount() == 0;
    }, readyToPaintTimeoutMs, READY_POLL_INTERVAL_MS, () ->
        "Timed out after " + readyToPaintTimeoutMs + "ms waiting for " + context
            + " (readyToPaint=" + lastReady[0]
            + ", activeRequests=" + session.getActiveRequestCount() + ")");
  }

  private static final class ReadyChecker implements Runnable {
    private final HtmlPanel targetPanel;
    private final UserAgentContext ucontext;
    boolean isReady = false;

    ReadyChecker(final HtmlPanel targetPanel, final UserAgentContext ucontext) {
      this.targetPanel = targetPanel;
      this.ucontext = ucontext;
    }

    @Override
    public void run() {
      isReady = isPanelTreeReadyToPaint(targetPanel, ucontext, new HashSet<>());
    }
  }

  private static boolean isPanelTreeReadyToPaint(final HtmlPanel targetPanel, final UserAgentContext ucontext,
      final Set<HtmlPanel> visited) {
    if (targetPanel == null || !visited.add(targetPanel)) {
      return true;
    }
    final NodeImpl rootNode = targetPanel.getRootNode();
    if (!(rootNode instanceof HTMLDocumentImpl)) {
      return targetPanel.isReadyToPaint();
    }
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) rootNode;
    if (doc.layoutBlocked.get()) {
      return false;
    }
    if (targetPanel.getFrameSetPanel() == null) {
      final Future<Boolean> layoutFuture = targetPanel.layoutCompletion();
      if (layoutFuture != null && !layoutFuture.isDone()) {
        layoutComponentTree(targetPanel);
        if (!layoutFuture.isDone()) {
          return false;
        }
      }
      if (!targetPanel.isReadyToPaint()) {
        return false;
      }
    }
    final HTMLCollection frames = doc.getFrames();
    if (frames != null) {
      final int len = frames.getLength();
      for (int i = 0; i < len; i++) {
        final Node node = frames.item(i);
        if (!(node instanceof FrameNode)) {
          continue;
        }
        final BrowserFrame bf = ((FrameNode) node).getBrowserFrame();
        if (bf == null) {
          continue;
        }
        if (bf instanceof HarnessHtmlRendererContext.HarnessBrowserFrame) {
          final HarnessHtmlRendererContext.HarnessBrowserFrame hbf =
              (HarnessHtmlRendererContext.HarnessBrowserFrame) bf;
          if (hbf.isLoading()) {
            return false;
          }
          boolean expectsLoad = false;
          if (node instanceof Element) {
            final String src = ((Element) node).getAttribute("src");
            if (src != null) {
              try {
                final URL fullUrl = doc.getFullURL(src);
                expectsLoad = fullUrl != null && ucontext.isRequestPermitted(
                    new UserAgentContext.Request(fullUrl, UserAgentContext.RequestKind.Frame));
              } catch (final MalformedURLException ignored) {
              }
            }
          }
          if (expectsLoad && !hbf.isLoadAttempted()) {
            return false;
          }
        }
        final Component comp = bf.getComponent();
        if (comp instanceof HtmlPanel) {
          final HtmlPanel subPanel = (HtmlPanel) comp;
          if (subPanel.getRootNode() != null && !isPanelTreeReadyToPaint(subPanel, ucontext, visited)) {
            return false;
          }
        }
      }
    }
    return true;
  }

  private static boolean isFrameContainer(final Component comp) {
    return (comp instanceof HtmlPanel)
        || (comp instanceof HtmlBlockPanel)
        || (comp instanceof FrameSetPanel)
        || (comp instanceof JSplitPane);
  }

  static void layoutComponentTree(final Component comp) {
    if (comp == null) {
      return;
    }
    comp.validate();
    comp.doLayout();
    if (comp instanceof Container) {
      for (final Component child : ((Container) comp).getComponents()) {
        layoutComponentTree(child);
      }
    }
  }

  private static void disableRenderHintsTree(final Component comp) {
    if (!isFrameContainer(comp)) {
      return;
    }
    if (comp instanceof HtmlPanel) {
      final HtmlPanel hp = (HtmlPanel) comp;
      if (hp.getFrameSetPanel() == null && hp.getComponentCount() > 0 && hp.getComponent(0) instanceof HtmlBlockPanel) {
        hp.disableRenderHints();
      }
    }
    if (comp instanceof Container) {
      for (final Component child : ((Container) comp).getComponents()) {
        if (isFrameContainer(child)) {
          disableRenderHintsTree(child);
        }
      }
    }
  }

  private static boolean isReadyToPaint(final WindowSession session)
      throws InterruptedException, InvocationTargetException {
    final ReadyChecker checker = new ReadyChecker(session.panel, session.ucontext);
    SwingUtilities.invokeAndWait(checker);
    return checker.isReady;
  }

  private static void markDoneAndWaitForAck(final Socket s, final BufferedReader br, final int status) throws IOException {
    final DataOutputStream dos = new DataOutputStream(s.getOutputStream());
    dos.writeInt(status);
    dos.flush();
    br.readLine();
  }

  static String resolveMimeType(final String contentType, final URL url) {
    String mimeType = extractMimeType(contentType);
    if (mimeType == null || "content/unknown".equalsIgnoreCase(mimeType) || "application/octet-stream".equalsIgnoreCase(mimeType)) {
      final String lowerPath = url.getPath().toLowerCase(Locale.ROOT);
      if (lowerPath.endsWith(".xht") || lowerPath.endsWith(".xhtml") || lowerPath.endsWith(".xml")) {
        mimeType = "application/xhtml+xml";
      } else {
        mimeType = "text/html";
      }
    }
    return mimeType;
  }

  static String resolveCharset(final String contentType) {
    final String candidate = extractCharset(contentType);
    if (candidate != null && !candidate.isEmpty()) {
      try {
        if (Charset.isSupported(candidate)) {
          return candidate;
        }
        logger.warning("Unsupported charset '" + candidate + "', falling back to UTF-8");
      } catch (final IllegalCharsetNameException e) {
        logger.warning("Illegal charset name '" + candidate + "', falling back to UTF-8");
      }
    }
    return "UTF-8";
  }

  private static String extractMimeType(final String contentType) {
    if (contentType == null) {
      return null;
    }
    final int semi = contentType.indexOf(';');
    final String mime = (semi == -1 ? contentType : contentType.substring(0, semi)).trim();
    return mime.isEmpty() ? null : mime.toLowerCase(Locale.ROOT);
  }

  private static String extractCharset(final String contentType) {
    if (contentType == null) {
      return null;
    }
    for (String param : contentType.split(";")) {
      param = param.trim();
      final int eqIdx = param.indexOf('=');
      if (eqIdx > 0 && "charset".equalsIgnoreCase(param.substring(0, eqIdx).trim())) {
        String val = param.substring(eqIdx + 1).trim();
        if (val.length() >= 2 && ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'")))) {
          val = val.substring(1, val.length() - 1).trim();
        }
        return val.isEmpty() ? null : val;
      }
    }
    return null;
  }
}
