package org.lobobrowser.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class HarnessServerMultiWindowTest {

  private static final int CONNECT_TIMEOUT_MS = 5_000;
  private static final int READ_TIMEOUT_MS = 15_000;

  private HttpServer httpServer;
  private final List<HarnessServer> harnessServers = new ArrayList<>();
  private volatile CountDownLatch slowCssArrived;
  private volatile CountDownLatch releaseSlowCss;

  @BeforeEach
  void setUp() throws IOException {
    slowCssArrived = new CountDownLatch(1);
    releaseSlowCss = new CountDownLatch(1);
    httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    httpServer.setExecutor(Executors.newCachedThreadPool(r -> {
      final Thread t = new Thread(r, "TestHttpServer-worker");
      t.setDaemon(true);
      return t;
    }));
    httpServer.createContext("/red", ex -> respondHtml(ex, solidColorHtml("#FF0000")));
    httpServer.createContext("/green", ex -> respondHtml(ex, solidColorHtml("#00FF00")));
    httpServer.createContext("/blue", ex -> respondHtml(ex, solidColorHtml("#0000FF")));
    httpServer.createContext("/yellow", ex -> respondHtml(ex, solidColorHtml("#FFFF00")));
    httpServer.createContext("/slow-page", ex -> respondHtml(ex,
        "<!DOCTYPE html><html><head><link rel=\"stylesheet\" href=\"/slow.css\"></head>"
            + "<body></body></html>"));
    httpServer.createContext("/slow.css", ex -> {
      slowCssArrived.countDown();
      try {
        releaseSlowCss.await(10, TimeUnit.SECONDS);
      } catch (final InterruptedException ie) {
        Thread.currentThread().interrupt();
      }
      respondText(ex, "text/css; charset=utf-8", "html, body { margin: 0; background-color: #112233; }");
    });
    httpServer.start();
  }

  @AfterEach
  void tearDown() {
    if (releaseSlowCss != null) {
      releaseSlowCss.countDown();
    }
    for (final HarnessServer server : harnessServers) {
      server.stop();
    }
    harnessServers.clear();
    if (httpServer != null) {
      httpServer.stop(0);
    }
  }

  private static String solidColorHtml(final String hex) {
    return "<!DOCTYPE html><html><body style=\"margin:0;background-color:" + hex + ";\"></body></html>";
  }

  private static void respondHtml(final HttpExchange ex, final String html) throws IOException {
    respondText(ex, "text/html; charset=utf-8", html);
  }

  private static void respondText(final HttpExchange ex, final String contentType, final String body) throws IOException {
    final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", contentType);
    ex.sendResponseHeaders(200, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  private String urlFor(final String path) {
    return "http://127.0.0.1:" + httpServer.getAddress().getPort() + path;
  }

  private HarnessServer startHarnessServer(final int initW, final int initH, final Runnable shutdownHandler)
      throws IOException {
    final HarnessServer.WindowResources initial = RenderHarnessMain.createOffscreenWindow(initW, initH);
    final HarnessServer server = new HarnessServer(
        initial.panel,
        initial.ucontext,
        initial.rcontext,
        initW,
        initH,
        HarnessServer.DEFAULT_LAYOUT_BLOCK_TIMEOUT_MS,
        HarnessServer.DEFAULT_LAYOUT_COMPLETION_TIMEOUT_MS,
        HarnessServer.DEFAULT_READY_TO_PAINT_TIMEOUT_MS,
        RenderHarnessMain::createOffscreenWindow,
        shutdownHandler);
    harnessServers.add(server);
    return server;
  }

  private static Socket connectAndSend(final int port, final String command) throws IOException {
    final Socket socket = new Socket();
    try {
      socket.connect(new InetSocketAddress("127.0.0.1", port), CONNECT_TIMEOUT_MS);
      socket.setSoTimeout(READ_TIMEOUT_MS);
      socket.getOutputStream().write((command + "\r\n").getBytes(StandardCharsets.UTF_8));
      socket.getOutputStream().flush();
      return socket;
    } catch (final IOException e) {
      socket.close();
      throw e;
    }
  }

  private static int sendIntCommand(final int port, final String command) throws IOException {
    try (Socket socket = connectAndSend(port, command);
        DataInputStream in = new DataInputStream(socket.getInputStream())) {
      final int result = in.readInt();
      if (result >= 0) {
        socket.getOutputStream().write("\r\n".getBytes(StandardCharsets.UTF_8));
        socket.getOutputStream().flush();
      }
      return result;
    }
  }

  private static byte[] sendScreenshotCommand(final int port, final String command) throws IOException {
    try (Socket socket = connectAndSend(port, command);
        DataInputStream in = new DataInputStream(socket.getInputStream())) {
      final int length = in.readInt();
      if (length < 0) {
        return null;
      }
      final byte[] bytes = new byte[length];
      in.readFully(bytes);
      socket.getOutputStream().write("\r\n".getBytes(StandardCharsets.UTF_8));
      socket.getOutputStream().flush();
      return bytes;
    }
  }

  private static void sendFireAndForget(final int port, final String command) throws IOException {
    try (Socket socket = connectAndSend(port, command)) {
      // No response or ACK expected for legacy CLOSE/QUIT.
    }
  }

  @Test
  @Timeout(15)
  void legacySingleWindowCommandsWorkOnDefaultWindow() throws Exception {
    final AtomicInteger shutdownCount = new AtomicInteger();
    final HarnessServer server = startHarnessServer(100, 100, shutdownCount::incrementAndGet);
    final int port = server.getPort();

    assertEquals(0, sendIntCommand(port, "SET_SIZE 120 80"));
    assertEquals(0, sendIntCommand(port, "TO " + urlFor("/red")));

    final byte[] png = sendScreenshotCommand(port, "SCREENSHOT");
    assertNotNull(png);
    final BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
    assertEquals(120, img.getWidth());
    assertEquals(80, img.getHeight());
    assertEquals(Color.RED.getRGB(), img.getRGB(10, 10));

    sendFireAndForget(port, "CLOSE");
    final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (!server.isDone() && System.nanoTime() < deadline) {
      Thread.onSpinWait();
    }
    assertTrue(server.isDone());
    assertEquals(0, server.getOpenWindowCount());
    assertEquals(0, shutdownCount.get());
  }

  @Test
  @Timeout(20)
  void multiWindowFlowProducesIndependentScreenshots() throws Exception {
    final HarnessServer server = startHarnessServer(80, 60, () -> {});
    final int port = server.getPort();

    final int win1 = sendIntCommand(port, "NEW_WINDOW");
    final int win2 = sendIntCommand(port, "NEW_WINDOW");
    assertEquals(1, win1);
    assertEquals(2, win2);
    assertEquals(3, server.getOpenWindowCount());

    assertEquals(0, sendIntCommand(port, "TO " + urlFor("/red")));
    assertEquals(0, sendIntCommand(port, "WIN 1 SET_SIZE 110 70"));
    assertEquals(0, sendIntCommand(port, "WIN 1 TO " + urlFor("/green")));
    assertEquals(0, sendIntCommand(port, "WIN 2 SET_SIZE 140 90"));
    assertEquals(0, sendIntCommand(port, "WIN 2 TO " + urlFor("/blue")));

    final BufferedImage img0 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "SCREENSHOT")));
    final BufferedImage img1 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 1 SCREENSHOT")));
    final BufferedImage img2 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 2 SCREENSHOT")));

    assertEquals(80, img0.getWidth());
    assertEquals(60, img0.getHeight());
    assertEquals(Color.RED.getRGB(), img0.getRGB(5, 5));

    assertEquals(110, img1.getWidth());
    assertEquals(70, img1.getHeight());
    assertEquals(Color.GREEN.getRGB(), img1.getRGB(5, 5));

    assertEquals(140, img2.getWidth());
    assertEquals(90, img2.getHeight());
    assertEquals(Color.BLUE.getRGB(), img2.getRGB(5, 5));

    assertEquals(0, sendIntCommand(port, "WIN 1 CLOSE"));
    assertEquals(2, server.getOpenWindowCount());
    assertEquals(1, sendIntCommand(port, "WIN 1 TO " + urlFor("/red")));
    assertNull(sendScreenshotCommand(port, "WIN 1 SCREENSHOT"));

    // Window 2 and default window 0 remain unaffected.
    assertEquals(Color.BLUE.getRGB(),
        ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 2 SCREENSHOT"))).getRGB(5, 5));
  }

  @Test
  @Timeout(20)
  void perWindowActiveRequestsDoNotBlockOtherWindows() throws Exception {
    final HarnessServer server = startHarnessServer(80, 80, () -> {});
    final int port = server.getPort();
    final int win1 = sendIntCommand(port, "NEW_WINDOW");
    final int win2 = sendIntCommand(port, "NEW_WINDOW");
    assertEquals(1, win1);
    assertEquals(2, win2);

    final ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      final Future<Integer> slowFuture = pool.submit(
          () -> sendIntCommand(port, "WIN 1 TO " + urlFor("/slow-page")));

      assertTrue(slowCssArrived.await(5, TimeUnit.SECONDS));

      // Window 2 must navigate and screenshot while Window 1's CSS request is still blocked.
      assertEquals(0, sendIntCommand(port, "WIN 2 TO " + urlFor("/green")));
      final BufferedImage img2 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 2 SCREENSHOT")));
      assertEquals(Color.GREEN.getRGB(), img2.getRGB(10, 10));
      assertFalse(slowFuture.isDone());

      // Release Window 1's stylesheet and verify it completes with the loaded background color.
      releaseSlowCss.countDown();
      assertEquals(0, slowFuture.get(10, TimeUnit.SECONDS));
      final BufferedImage img1 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 1 SCREENSHOT")));
      assertEquals(0xFF112233, img1.getRGB(10, 10));
    } finally {
      releaseSlowCss.countDown();
      pool.shutdownNow();
    }
  }

  @Test
  @Timeout(20)
  void concurrentWorkersRenderIndependentlyOverSinglePort() throws Exception {
    final HarnessServer server = startHarnessServer(80, 80, () -> {});
    final int port = server.getPort();

    final String[] paths = { "/red", "/green", "/blue", "/yellow" };
    final Color[] expectedColors = { Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW };
    final ExecutorService pool = Executors.newFixedThreadPool(paths.length);
    final CountDownLatch startGate = new CountDownLatch(1);
    final List<Future<Void>> futures = new ArrayList<>();
    try {
      for (int i = 0; i < paths.length; i++) {
        final int idx = i;
        final int expectedW = 70 + idx * 20;
        final int expectedH = 50 + idx * 15;
        final Callable<Void> worker = () -> {
          startGate.await(5, TimeUnit.SECONDS);
          final int winId = sendIntCommand(port, "NEW_WINDOW");
          assertTrue(winId >= 1);
          assertEquals(0, sendIntCommand(port, "WIN " + winId + " SET_SIZE " + expectedW + " " + expectedH));
          assertEquals(0, sendIntCommand(port, "WIN " + winId + " TO " + urlFor(paths[idx])));
          final byte[] png = sendScreenshotCommand(port, "WIN " + winId + " SCREENSHOT");
          assertNotNull(png);
          final BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
          assertEquals(expectedW, img.getWidth());
          assertEquals(expectedH, img.getHeight());
          assertEquals(expectedColors[idx].getRGB(), img.getRGB(10, 10));
          assertEquals(0, sendIntCommand(port, "WIN " + winId + " CLOSE"));
          return null;
        };
        futures.add(pool.submit(worker));
      }
      startGate.countDown();
      for (final Future<Void> f : futures) {
        f.get(15, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertEquals(1, server.getOpenWindowCount());
  }

  @Test
  @Timeout(15)
  void errorResponsesAndQuitCleanup() throws Exception {
    final AtomicBoolean shutdownCalled = new AtomicBoolean(false);
    final CountDownLatch shutdownLatch = new CountDownLatch(1);
    final HarnessServer server = startHarnessServer(80, 80, () -> {
      shutdownCalled.set(true);
      shutdownLatch.countDown();
    });
    final int port = server.getPort();

    assertNull(sendScreenshotCommand(port, "WIN 999 SCREENSHOT"));
    assertEquals(1, sendIntCommand(port, "WIN 999 TO " + urlFor("/red")));
    assertEquals(1, sendIntCommand(port, "WIN 999 CLOSE"));
    assertEquals(-1, sendIntCommand(port, "NEW_WINDOW unexpected"));

    // Closing default window 0 causes subsequent unprefixed commands to fail.
    assertEquals(0, sendIntCommand(port, "WIN 0 CLOSE"));
    assertEquals(1, sendIntCommand(port, "TO " + urlFor("/red")));
    assertNull(sendScreenshotCommand(port, "SCREENSHOT"));

    assertEquals(1, sendIntCommand(port, "NEW_WINDOW"));
    sendFireAndForget(port, "QUIT");

    assertTrue(shutdownLatch.await(5, TimeUnit.SECONDS));
    assertTrue(shutdownCalled.get());
    assertTrue(server.isDone());
    assertEquals(0, server.getOpenWindowCount());
  }
}
