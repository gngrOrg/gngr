package org.lobobrowser.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javax.imageio.ImageIO;
import javax.swing.JPanel;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.clientlet.AbstractComponentContent;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.ComponentContent;
import org.lobobrowser.ua.NavigationEntry;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NavigatorProgressEvent;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.ParameterInfo;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestStats;
import org.lobobrowser.ua.RequestStatsListener;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.TargetType;
import org.lobobrowser.ua.UserAgentContext.Request;

class GrinderServerTest {

  private static final int CONNECT_TIMEOUT_MS = 5_000;
  private static final int READ_TIMEOUT_MS = 10_000;

  private final List<GrinderServer> servers = new ArrayList<>();

  @AfterEach
  void tearDown() {
    for (final GrinderServer server : servers) {
      server.stop();
    }
    servers.clear();
  }

  private static final class ColoredPanelContent extends AbstractComponentContent {
    private final JPanel panel;
    private final String title;

    ColoredPanelContent(final Color color, final String title, final int width, final int height) {
      this.panel = new JPanel();
      this.panel.setOpaque(true);
      this.panel.setBackground(color);
      this.panel.setSize(width, height);
      this.panel.setBounds(0, 0, width, height);
      this.title = title;
    }

    @Override
    public Component getComponent() {
      return panel;
    }

    @Override
    public String getSourceCode() {
      return title;
    }

    @Override
    public String getTitle() {
      return title;
    }

    @Override
    public void navigatedNotify() {
    }
  }

  private static final class FakeNavigatorFrame implements NavigatorFrame {
    private final Map<String, Color> urlColors;
    private final Consumer<String> onNavigate;
    private final CountDownLatch closedLatch = new CountDownLatch(1);
    private volatile NavigatorProgressEvent progressEvent;
    private volatile ComponentContent content;
    private volatile int width = 200;
    private volatile int height = 150;
    private volatile boolean closed = false;
    private volatile int allowFirstPartyCalls = 0;

    FakeNavigatorFrame(final Map<String, Color> urlColors, final Consumer<String> onNavigate) {
      this.urlColors = urlColors;
      this.onNavigate = onNavigate;
      try {
        this.progressEvent = new NavigatorProgressEvent(
            this, this, ProgressType.DONE, new URL("http://localhost/blank"), "GET", 0, 0);
      } catch (final MalformedURLException e) {
        throw new IllegalStateException(e);
      }
      this.content = new ColoredPanelContent(Color.WHITE, "about:blank", width, height);
    }

    boolean isClosed() {
      return closed;
    }

    boolean awaitClosed(final long timeout, final TimeUnit unit) throws InterruptedException {
      return closedLatch.await(timeout, unit);
    }

    int getAllowFirstPartyCalls() {
      return allowFirstPartyCalls;
    }

    @Override
    public void navigate(final String urlOrPath) throws MalformedURLException {
      if (onNavigate != null) {
        onNavigate.accept(urlOrPath);
      }
      final Color color = urlColors.getOrDefault(urlOrPath, Color.LIGHT_GRAY);
      this.content = new ColoredPanelContent(color, urlOrPath, width, height);
      this.progressEvent = new NavigatorProgressEvent(
          this, this, ProgressType.DONE, new URL(urlOrPath), "GET", 1, 1);
    }

    @Override
    public void resizeWindowTo(final int width, final int height) {
      this.width = width;
      this.height = height;
      final ComponentContent cc = this.content;
      if (cc != null && cc.getComponent() != null) {
        cc.getComponent().setSize(width, height);
        cc.getComponent().setBounds(0, 0, width, height);
      }
    }

    @Override
    public void closeWindow() {
      this.closed = true;
      closedLatch.countDown();
    }

    @Override
    public boolean isWindowClosed() {
      return closed;
    }

    @Override
    public void setProgressEvent(final NavigatorProgressEvent event) {
      this.progressEvent = event;
    }

    @Override
    public NavigatorProgressEvent getProgressEvent() {
      return progressEvent;
    }

    @Override
    public ComponentContent getComponentContent() {
      return content;
    }

    @Override
    public void allowAllFirstPartyRequests() {
      allowFirstPartyCalls++;
    }

    @Override public NavigatorFrame open(final String urlOrPath) { return null; }
    @Override public NavigatorFrame open(final @NonNull URL url) { return null; }
    @Override public NavigatorFrame open(final @NonNull URL url, final Properties windowProperties) { return null; }
    @Override public NavigatorFrame open(final @NonNull URL url, final String method, final ParameterInfo pinfo, final String windowId, final Properties windowProperties) { return null; }
    @Override public NavigatorFrame open(final @NonNull URL url, final String method, final ParameterInfo pinfo) { return null; }
    @Override public void navigate(final String urlOrPath, final RequestType requestType) throws MalformedURLException {
      navigate(urlOrPath);
    }
    @Override public void navigate(final @NonNull URL url) {}
    @Override public void navigate(final @NonNull URL url, final RequestType requestType) {}
    @Override public void navigate(final @NonNull URL url, final String method, final ParameterInfo paramInfo, final TargetType targetType, final RequestType requestType) {}
    @Override public void navigate(final @NonNull URL url, final String method, final ParameterInfo paramInfo, final TargetType targetType, final RequestType requestType, final NavigatorFrame originatingFrame) {}
    @Override public void linkClicked(final @NonNull URL url, final TargetType targetType, final Object linkObject) {}
    @Override public void invokeLater(final Runnable runnable) {}
    @Override public void windowToBack() {}
    @Override public void windowToFront() {}
    @Override public boolean confirm(final String message) { return false; }
    @Override public String prompt(final String message, final String inputDefault) { return inputDefault; }
    @Override public Component getComponent() { return null; }
    @Override public void alert(final String message) {}
    @Override public NavigatorFrame getParentFrame() { return null; }
    @Override public NavigatorFrame getTopFrame() { return this; }
    @Override public boolean back() { return false; }
    @Override public boolean forward() { return false; }
    @Override public boolean canForward() { return false; }
    @Override public boolean canBack() { return false; }
    @Override public NavigatorFrame createFrame() { return null; }
    @Override public String getDefaultStatus() { return ""; }
    @Override public void setDefaultStatus(final String value) {}
    @Override public String getWindowId() { return null; }
    @Override public NavigatorFrame getOpenerFrame() { return null; }
    @Override public String getStatus() { return ""; }
    @Override public void setStatus(final String status) {}
    @Override public void reload() {}
    @Override public void replaceContent(final ClientletResponse response, final ComponentContent component) {}
    @Override public String getSourceCode() { return ""; }
    @Override public NetworkRequest createNetworkRequest() { return null; }
    @Override public void resizeWindowBy(final int byWidth, final int byHeight) {}
    @Override public NavigationEntry getCurrentNavigationEntry() { return null; }
    @Override public Optional<NavigationEntry> getPreviousNavigationEntry() { return Optional.empty(); }
    @Override public Optional<NavigationEntry> getNextNavigationEntry() { return Optional.empty(); }
    @Override public void moveInHistory(final int offset) {}
    @Override public void navigateInHistory(final String absoluteURL) {}
    @Override public int getHistoryLength() { return 0; }
    @Override public void setProperty(final String name, final Object value) {}
    @Override public boolean isRequestPermitted(final Request request) { return true; }
    @Override public void manageRequests(final Object initiator) {}
    @Override public RequestStats getRequestStats() { return null; }
    @Override public void addRequestStatsListener(final RequestStatsListener listener) {}
    @Override public void removeRequestStatsListener(final RequestStatsListener listener) {}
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

  private GrinderServer startServer(
      final FakeNavigatorFrame initialFrame,
      final GrinderServer.WindowOpener opener,
      final Runnable shutdownHandler) throws IOException {
    final GrinderServer server = new GrinderServer(initialFrame, opener, shutdownHandler);
    servers.add(server);
    return server;
  }

  @Test
  @Timeout(10)
  void legacySingleWindowCommandsWorkOnDefaultWindow() throws Exception {
    final Map<String, Color> colors = Map.of("http://example.test/red", Color.RED);
    final FakeNavigatorFrame initialFrame = new FakeNavigatorFrame(colors, null);
    final AtomicInteger shutdownCalls = new AtomicInteger();
    final GrinderServer server = startServer(
        initialFrame,
        () -> new FakeNavigatorFrame(colors, null),
        shutdownCalls::incrementAndGet);
    final int port = server.getPort();

    assertEquals(0, sendIntCommand(port, "SET_SIZE 120 80"));
    assertEquals(0, sendIntCommand(port, "TO http://example.test/red"));
    assertEquals(1, initialFrame.getAllowFirstPartyCalls());

    final byte[] png = sendScreenshotCommand(port, "SCREENSHOT");
    assertTrue(png != null && png.length > 0);
    final BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
    assertEquals(120, img.getWidth());
    assertEquals(80, img.getHeight());
    assertEquals(Color.RED.getRGB(), img.getRGB(10, 10));

    sendFireAndForget(port, "CLOSE");
    assertTrue(initialFrame.awaitClosed(5, TimeUnit.SECONDS));
    assertTrue(server.awaitShutdown(5, TimeUnit.SECONDS));
    assertTrue(server.isDone());
    assertEquals(0, server.getOpenWindowCount());
    assertEquals(0, shutdownCalls.get());
  }

  @Test
  @Timeout(10)
  void multiWindowOpenNavigateResizeScreenshotAndClose() throws Exception {
    final Map<String, Color> colors = Map.of(
        "http://example.test/red", Color.RED,
        "http://example.test/green", Color.GREEN,
        "http://example.test/blue", Color.BLUE);
    final FakeNavigatorFrame frame0 = new FakeNavigatorFrame(colors, null);
    final List<FakeNavigatorFrame> openedFrames = Collections.synchronizedList(new ArrayList<>());
    final GrinderServer server = startServer(frame0, () -> {
      final FakeNavigatorFrame f = new FakeNavigatorFrame(colors, null);
      openedFrames.add(f);
      return f;
    }, () -> {});
    final int port = server.getPort();

    final int win1 = sendIntCommand(port, "NEW_WINDOW");
    final int win2 = sendIntCommand(port, "NEW_WINDOW");
    assertEquals(1, win1);
    assertEquals(2, win2);
    assertEquals(3, server.getOpenWindowCount());

    assertEquals(0, sendIntCommand(port, "SET_SIZE 60 50"));
    assertEquals(0, sendIntCommand(port, "TO http://example.test/red"));

    assertEquals(0, sendIntCommand(port, "WIN 1 SET_SIZE 90 70"));
    assertEquals(0, sendIntCommand(port, "WIN 1 TO http://example.test/green"));

    assertEquals(0, sendIntCommand(port, "WIN 2 SET_SIZE 110 40"));
    assertEquals(0, sendIntCommand(port, "WIN 2 TO http://example.test/blue"));

    final BufferedImage img0 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 0 SCREENSHOT")));
    final BufferedImage img1 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 1 SCREENSHOT")));
    final BufferedImage img2 = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 2 SCREENSHOT")));

    assertEquals(60, img0.getWidth());
    assertEquals(50, img0.getHeight());
    assertEquals(Color.RED.getRGB(), img0.getRGB(5, 5));

    assertEquals(90, img1.getWidth());
    assertEquals(70, img1.getHeight());
    assertEquals(Color.GREEN.getRGB(), img1.getRGB(5, 5));

    assertEquals(110, img2.getWidth());
    assertEquals(40, img2.getHeight());
    assertEquals(Color.BLUE.getRGB(), img2.getRGB(5, 5));

    // Close only window 1; windows 0 and 2 remain usable.
    assertEquals(0, sendIntCommand(port, "WIN 1 CLOSE"));
    assertTrue(openedFrames.get(0).isClosed());
    assertFalse(frame0.isClosed());
    assertFalse(openedFrames.get(1).isClosed());
    assertEquals(2, server.getOpenWindowCount());

    // Commands targeting closed window 1 must fail cleanly.
    assertEquals(1, sendIntCommand(port, "WIN 1 TO http://example.test/red"));
    assertEquals(1, sendIntCommand(port, "WIN 1 SET_SIZE 50 50"));
    assertEquals(1, sendIntCommand(port, "WIN 1 CLOSE"));
    assertEquals(null, sendScreenshotCommand(port, "WIN 1 SCREENSHOT"));

    // Windows 0 and 2 still work.
    assertEquals(0, sendIntCommand(port, "WIN 2 TO http://example.test/red"));
    final BufferedImage img2After = ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "WIN 2 SCREENSHOT")));
    assertEquals(Color.RED.getRGB(), img2After.getRGB(5, 5));
    assertEquals(Color.RED.getRGB(),
        ImageIO.read(new ByteArrayInputStream(sendScreenshotCommand(port, "SCREENSHOT"))).getRGB(5, 5));
  }

  @Test
  @Timeout(10)
  void errorResponsesForInvalidAndUnknownWindowCommands() throws Exception {
    final Map<String, Color> colors = Map.of("http://example.test/red", Color.RED);
    final FakeNavigatorFrame frame0 = new FakeNavigatorFrame(colors, null);
    final GrinderServer server = startServer(
        frame0, () -> new FakeNavigatorFrame(colors, null), () -> {});
    final int port = server.getPort();

    assertEquals(-1, sendIntCommand(port, "NEW_WINDOW extra"));
    assertEquals(1, sendIntCommand(port, "UNKNOWN_CMD"));
    assertEquals(1, sendIntCommand(port, "WIN"));
    assertEquals(1, sendIntCommand(port, "WIN 0"));
    assertEquals(1, sendIntCommand(port, "WIN 0 QUIT"));
    assertEquals(1, sendIntCommand(port, "WIN 0 NEW_WINDOW"));
    assertEquals(1, sendIntCommand(port, "WIN 0 TO"));
    assertEquals(1, sendIntCommand(port, "WIN 0 SET_SIZE 100"));
    assertEquals(1, sendIntCommand(port, "WIN 999 TO http://example.test/red"));
    assertEquals(1, sendIntCommand(port, "WIN -1 TO http://example.test/red"));
    assertEquals(1, sendIntCommand(port, "WIN abc TO http://example.test/red"));
    assertEquals(1, sendIntCommand(port, "WIN 999 CLOSE"));
    assertEquals(null, sendScreenshotCommand(port, "WIN 999 SCREENSHOT"));
    assertEquals(null, sendScreenshotCommand(port, "WIN -1 SCREENSHOT"));
    assertEquals(null, sendScreenshotCommand(port, "WIN abc SCREENSHOT"));
  }

  @Test
  @Timeout(15)
  void concurrentWorkersOperateIndependentlyOverSinglePort() throws Exception {
    final Map<String, Color> colors = new ConcurrentHashMap<>();
    colors.put("http://example.test/w0", new Color(10, 20, 30));
    colors.put("http://example.test/w1", new Color(40, 50, 60));
    colors.put("http://example.test/w2", new Color(70, 80, 90));
    colors.put("http://example.test/w3", new Color(100, 110, 120));

    // Barrier proves two different windows execute TO simultaneously over the single port.
    final CountDownLatch overlapLatch = new CountDownLatch(2);
    final Consumer<String> overlapNavigate = url -> {
      if (url.endsWith("/w0") || url.endsWith("/w1")) {
        overlapLatch.countDown();
        try {
          if (!overlapLatch.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for concurrent navigation overlap");
          }
        } catch (final InterruptedException ie) {
          Thread.currentThread().interrupt();
          throw new IllegalStateException(ie);
        }
      }
    };

    final FakeNavigatorFrame frame0 = new FakeNavigatorFrame(colors, null);
    final GrinderServer server = startServer(
        frame0, () -> new FakeNavigatorFrame(colors, overlapNavigate), () -> {});
    final int port = server.getPort();

    final int workerCount = 4;
    final ExecutorService pool = Executors.newFixedThreadPool(workerCount);
    final CountDownLatch startGate = new CountDownLatch(1);
    final List<Future<Void>> futures = new ArrayList<>();
    try {
      for (int i = 0; i < workerCount; i++) {
        final int workerIdx = i;
        final String url = "http://example.test/w" + workerIdx;
        final int expectedW = 50 + workerIdx * 15;
        final int expectedH = 40 + workerIdx * 10;
        final Callable<Void> task = () -> {
          startGate.await(5, TimeUnit.SECONDS);
          final int winId = sendIntCommand(port, "NEW_WINDOW");
          assertTrue(winId >= 1);
          assertEquals(0, sendIntCommand(port, "WIN " + winId + " SET_SIZE " + expectedW + " " + expectedH));
          assertEquals(0, sendIntCommand(port, "WIN " + winId + " TO " + url));
          final byte[] png = sendScreenshotCommand(port, "WIN " + winId + " SCREENSHOT");
          assertTrue(png != null && png.length > 0);
          final BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
          assertEquals(expectedW, img.getWidth());
          assertEquals(expectedH, img.getHeight());
          assertEquals(colors.get(url).getRGB(), img.getRGB(5, 5));
          assertEquals(0, sendIntCommand(port, "WIN " + winId + " CLOSE"));
          return null;
        };
        futures.add(pool.submit(task));
      }
      startGate.countDown();
      for (final Future<Void> f : futures) {
        f.get(10, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }

    assertEquals(1, server.getOpenWindowCount());
  }

  @Test
  @Timeout(10)
  void quitClosesAllWindowsAndInvokesShutdownHandler() throws Exception {
    final Map<String, Color> colors = Map.of("http://example.test/red", Color.RED);
    final FakeNavigatorFrame frame0 = new FakeNavigatorFrame(colors, null);
    final List<FakeNavigatorFrame> openedFrames = Collections.synchronizedList(new ArrayList<>());
    final CountDownLatch shutdownLatch = new CountDownLatch(1);
    final GrinderServer server = startServer(frame0, () -> {
      final FakeNavigatorFrame f = new FakeNavigatorFrame(colors, null);
      openedFrames.add(f);
      return f;
    }, shutdownLatch::countDown);
    final int port = server.getPort();

    assertEquals(1, sendIntCommand(port, "NEW_WINDOW"));
    assertEquals(2, sendIntCommand(port, "NEW_WINDOW"));
    assertEquals(3, server.getOpenWindowCount());

    sendFireAndForget(port, "QUIT");

    assertTrue(shutdownLatch.await(5, TimeUnit.SECONDS));
    assertTrue(frame0.awaitClosed(5, TimeUnit.SECONDS));
    assertTrue(openedFrames.get(0).awaitClosed(5, TimeUnit.SECONDS));
    assertTrue(openedFrames.get(1).awaitClosed(5, TimeUnit.SECONDS));
    assertTrue(server.isDone());
    assertEquals(0, server.getOpenWindowCount());
  }
}
