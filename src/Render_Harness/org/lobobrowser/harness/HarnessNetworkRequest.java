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

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.ua.ImageResponse;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.NetworkRequestEvent;
import org.lobobrowser.ua.NetworkRequestListener;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.util.Urls;
import org.w3c.dom.Document;

/**
 * Lightweight NetworkRequest implementation for the Render Harness.
 * Uses standard java.net.URLConnection with no cache, cookies, or security filtering.
 */
public class HarnessNetworkRequest implements NetworkRequest {
  private static final Logger logger = Logger.getLogger(HarnessNetworkRequest.class.getName());
  private static final AtomicInteger ACTIVE_REQUESTS = new AtomicInteger(0);
  private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

  /**
   * Percent-encodes illegal characters (e.g. spaces, non-ASCII, unsafe delimiters)
   * in HTTP(S) URL paths/queries to match OkHttp's HttpUrl behavior without
   * double-encoding existing {@code %XX} escapes. Leaves non-HTTP URLs unchanged.
   */
  static URL encodeHttpUrl(final URL url) {
    if (url == null) {
      return null;
    }
    final String protocol = url.getProtocol();
    if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
      return url;
    }
    final String path = url.getPath();
    final String query = url.getQuery();
    final String encodedPath = encodeUrlComponent(path, true);
    final String encodedQuery = encodeUrlComponent(query, false);
    if (encodedPath == path && encodedQuery == query) {
      return url;
    }
    final String authority = url.getAuthority();
    final String ref = url.getRef();
    final StringBuilder rebuilt = new StringBuilder();
    rebuilt.append(protocol).append(':');
    if (authority != null) {
      rebuilt.append("//").append(authority);
    }
    if (encodedPath != null) {
      rebuilt.append(encodedPath);
    }
    if (encodedQuery != null) {
      rebuilt.append('?').append(encodedQuery);
    }
    if (ref != null) {
      rebuilt.append('#').append(ref);
    }
    try {
      return new URL(rebuilt.toString());
    } catch (final MalformedURLException e) {
      return url;
    }
  }

  private static String encodeUrlComponent(final String input, final boolean isPath) {
    if (input == null || input.isEmpty()) {
      return input;
    }
    StringBuilder sb = null;
    final int len = input.length();
    for (int i = 0; i < len;) {
      final int cp = input.codePointAt(i);
      final int charCount = Character.charCount(cp);
      if (isPath && cp == '\\') {
        if (sb == null) {
          sb = new StringBuilder(len);
          sb.append(input, 0, i);
        }
        sb.append('/');
      } else if (needsPercentEncoding(cp, isPath)) {
        if (sb == null) {
          sb = new StringBuilder(len + 8);
          sb.append(input, 0, i);
        }
        final byte[] utf8 = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8);
        for (final byte b : utf8) {
          sb.append('%');
          sb.append(HEX_DIGITS[(b >> 4) & 0xF]);
          sb.append(HEX_DIGITS[b & 0xF]);
        }
      } else if (sb != null) {
        sb.append(input, i, i + charCount);
      }
      i += charCount;
    }
    return sb == null ? input : sb.toString();
  }

  private static boolean needsPercentEncoding(final int cp, final boolean isPath) {
    if (cp <= 0x20 || cp >= 0x7F) {
      return true;
    }
    switch (cp) {
      case '"':
      case '<':
      case '>':
        return true;
      case '{':
      case '}':
      case '|':
      case '^':
      case '`':
        return isPath;
      case '#':
        return !isPath;
      default:
        return false;
    }
  }

  public static int getActiveRequestCount() {
    return ACTIVE_REQUESTS.get();
  }

  static void incrementActiveRequests() {
    ACTIVE_REQUESTS.incrementAndGet();
  }

  static void decrementActiveRequests() {
    ACTIVE_REQUESTS.decrementAndGet();
  }

  private final AtomicInteger activeRequestCounter;
  private volatile int readyState = STATE_UNINITIALIZED;
  private volatile int status = 0;
  private volatile String statusText = "";
  private volatile byte[] responseBytes = null;
  private volatile String responseCharset = "UTF-8";
  private volatile ImageResponse imageResponse = null;
  private volatile URL requestURL = null;
  private volatile String method = "GET";
  private volatile boolean async = false;

  private final Map<String, String> requestHeaders = new HashMap<>();
  private volatile Map<String, List<String>> responseHeaders = Map.of();
  private final List<NetworkRequestListener> listeners = new CopyOnWriteArrayList<>();

  public HarnessNetworkRequest() {
    this(ACTIVE_REQUESTS);
  }

  HarnessNetworkRequest(final AtomicInteger activeRequestCounter) {
    this.activeRequestCounter = activeRequestCounter != null ? activeRequestCounter : ACTIVE_REQUESTS;
  }

  @Override
  public int getReadyState() {
    return readyState;
  }

  @Override
  public String getResponseText() {
    final byte[] bytes = this.responseBytes;
    if (bytes == null) {
      return null;
    }
    final String charset = this.responseCharset;
    try {
      return new String(bytes, charset != null ? charset : "UTF-8");
    } catch (Exception e) {
      return new String(bytes, StandardCharsets.UTF_8);
    }
  }

  @Override
  public Document getResponseXML() {
    return null;
  }

  @Override
  public @NonNull ImageResponse getResponseImage() {
    final ImageResponse ir = this.imageResponse;
    if (ir != null) {
      return ir;
    }
    final byte[] bytes = this.responseBytes;
    if (bytes == null || bytes.length == 0) {
      final ImageResponse empty = new ImageResponse(ImageResponse.State.error, null);
      this.imageResponse = empty;
      return empty;
    }
    try {
      final BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
      final ImageResponse result = img != null
          ? new ImageResponse(ImageResponse.State.loaded, img)
          : new ImageResponse(ImageResponse.State.error, null);
      this.imageResponse = result;
      return result;
    } catch (Exception e) {
      final ImageResponse err = new ImageResponse(ImageResponse.State.error, null);
      this.imageResponse = err;
      return err;
    }
  }

  @Override
  public byte[] getResponseBytes() {
    return responseBytes;
  }

  @Override
  public int getStatus() {
    return status;
  }

  @Override
  public String getStatusText() {
    return statusText;
  }

  @Override
  public void abort() {
    changeReadyState(STATE_ABORTED);
  }

  @Override
  public String getAllResponseHeaders(final List<String> excludedHeadersLowerCase) {
    final StringBuilder sb = new StringBuilder();
    for (final var entry : responseHeaders.entrySet()) {
      final String key = entry.getKey();
      if (key != null) {
        if (excludedHeadersLowerCase == null || !excludedHeadersLowerCase.contains(key.toLowerCase())) {
          for (String val : entry.getValue()) {
            sb.append(key).append(": ").append(val).append("\r\n");
          }
        }
      }
    }
    return sb.toString();
  }

  @Override
  public String getResponseHeader(final String headerName) {
    if (headerName == null) {
      return null;
    }
    for (final var entry : responseHeaders.entrySet()) {
      if (headerName.equalsIgnoreCase(entry.getKey())) {
        final List<String> vals = entry.getValue();
        return (vals != null && !vals.isEmpty()) ? vals.get(0) : null;
      }
    }
    return null;
  }

  @Override
  public void open(final String method, final String url) throws IOException {
    open(method, new URL(url), true);
  }

  @Override
  public void open(final String method, final @NonNull URL url) throws IOException {
    open(method, url, true);
  }

  @Override
  public void open(final String method, final @NonNull URL url, final boolean asyncFlag) throws IOException {
    this.method = method;
    this.requestURL = url;
    this.async = asyncFlag;
    changeReadyState(STATE_LOADING);
  }

  @Override
  public void open(final String method, final String url, final boolean asyncFlag, final String integrity) throws IOException {
    open(method, new URL(url), asyncFlag);
  }

  @Override
  public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName) throws IOException {
    open(method, url, asyncFlag);
  }

  @Override
  public void open(final String method, final @NonNull URL url, final boolean asyncFlag, final String userName, final String password, final String integrity) throws IOException {
    open(method, url, asyncFlag);
  }

  @Override
  public void send(final String content, final Request requestType) throws IOException {
    // Execute synchronously in the headless render harness so resources (such as
    // CSS background images and <img> elements) are immediately available during layout/paint.
    activeRequestCounter.incrementAndGet();
    try {
      executeRequest();
    } finally {
      activeRequestCounter.decrementAndGet();
    }
  }

  static void drainQuietly(final InputStream in) {
    if (in == null) {
      return;
    }
    try (in) {
      final byte[] buf = new byte[4096];
      while (in.read(buf) != -1) {
        // Drain body so HttpURLConnection can reuse persistent keep-alive sockets.
      }
    } catch (final IOException ignored) {
    }
  }

  private void executeRequest() {
    HttpURLConnection httpConn = null;
    try {
      final URL url = this.requestURL;
      if (url == null) {
        throw new IOException("Request URL not set");
      }
      final URLConnection conn = encodeHttpUrl(url).openConnection();
      conn.setConnectTimeout(10000);
      conn.setReadTimeout(15000);
      for (final var header : requestHeaders.entrySet()) {
        conn.setRequestProperty(header.getKey(), header.getValue());
      }
      if (conn instanceof HttpURLConnection) {
        httpConn = (HttpURLConnection) conn;
        httpConn.setRequestMethod(method);
        httpConn.setInstanceFollowRedirects(true);
        httpConn.connect();
        this.status = httpConn.getResponseCode();
        this.statusText = httpConn.getResponseMessage();
        this.responseHeaders = httpConn.getHeaderFields();
      } else {
        conn.connect();
        this.status = 200;
        this.statusText = "OK";
        this.responseHeaders = conn.getHeaderFields();
      }
      this.responseCharset = Urls.getCharset(conn);

      changeReadyState(STATE_LOADED);

      if (httpConn != null && status >= 400) {
        try (InputStream err = httpConn.getErrorStream()) {
          this.responseBytes = (err != null) ? err.readAllBytes() : new byte[0];
        }
      } else {
        try (InputStream in = conn.getInputStream()) {
          this.responseBytes = (in != null) ? in.readAllBytes() : new byte[0];
        } catch (final IOException ioe) {
          if (httpConn != null) {
            drainQuietly(httpConn.getErrorStream());
          }
          throw ioe;
        }
      }

      // Pre-decode image if possible
      try {
        final BufferedImage img = ImageIO.read(new ByteArrayInputStream(responseBytes));
        this.imageResponse = img != null
            ? new ImageResponse(ImageResponse.State.loaded, img)
            : new ImageResponse(ImageResponse.State.error, null);
      } catch (Exception ignored) {
        this.imageResponse = new ImageResponse(ImageResponse.State.error, null);
      }

      changeReadyState(STATE_COMPLETE);
    } catch (Exception e) {
      if (httpConn != null) {
        drainQuietly(httpConn.getErrorStream());
      }
      logger.log(Level.FINE, "Failed to load resource: " + requestURL, e);
      this.status = 500;
      this.statusText = e.getMessage() != null ? e.getMessage() : "Error";
      this.imageResponse = new ImageResponse(ImageResponse.State.error, null);
      changeReadyState(STATE_ABORTED);
    }
  }

  private void changeReadyState(final int state) {
    this.readyState = state;
    final NetworkRequestEvent event = new NetworkRequestEvent(this, state);
    for (NetworkRequestListener listener : listeners) {
      try {
        listener.readyStateChanged(event);
      } catch (Exception e) {
        logger.log(Level.WARNING, "Error notifying NetworkRequestListener", e);
      }
    }
  }

  @Override
  public void addNetworkRequestListener(final NetworkRequestListener listener) {
    listeners.add(listener);
  }

  @Override
  public Optional<URL> getURL() {
    return Optional.ofNullable(requestURL);
  }

  @Override
  public boolean isAsnyc() {
    return async;
  }

  @Override
  public void addRequestedHeader(final String header, final String value) {
    requestHeaders.put(header, value);
  }
}
