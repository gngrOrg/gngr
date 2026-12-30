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
package org.lobobrowser.request;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.lobobrowser.security.AddressSpace;

import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.Protocol;
import okhttp3.Response;

/**
 * Read-only {@link HttpURLConnection} adapter wrapping an executed OkHttp
 * {@link Call} and {@link Response}.
 */
final class OkHttpResponseConnection extends HttpURLConnection {
  private static final Comparator<String> HEADER_NAME_COMPARATOR = (a, b) -> {
    if (a == b) {
      return 0;
    }
    if (a == null) {
      return -1;
    }
    if (b == null) {
      return 1;
    }
    return String.CASE_INSENSITIVE_ORDER.compare(a, b);
  };

  private final Call call;
  private final Response response;
  private final Headers headers;
  private final String statusLine;
  private final InetAddress remoteAddress;
  private Map<String, List<String>> headerFieldsMap;

  OkHttpResponseConnection(final URL url, final Call call, final Response response) {
    this(url, call, response, null);
  }

  OkHttpResponseConnection(final URL url, final Call call, final Response response, final InetAddress remoteAddress) {
    super(url);
    this.call = call;
    this.response = response;
    this.headers = response.headers();
    this.responseCode = response.code();
    this.responseMessage = response.message();
    this.statusLine = formatStatusLine(response.protocol(), response.code(), response.message());
    this.remoteAddress = remoteAddress;
    this.connected = true;
  }

  InetAddress getRemoteAddress() {
    return this.remoteAddress;
  }

  AddressSpace getResolvedAddressSpace() {
    return this.remoteAddress != null ? AddressSpace.classify(this.remoteAddress) : AddressSpace.classifyUrl(this.url);
  }

  private static String formatStatusLine(final Protocol protocol, final int code, final String message) {
    final String protocolText = switch (protocol) {
    case HTTP_1_0 -> "HTTP/1.0";
    case HTTP_1_1 -> "HTTP/1.1";
    case HTTP_2, H2_PRIOR_KNOWLEDGE -> "HTTP/2.0";
    case HTTP_3 -> "HTTP/3.0";
    default -> protocol.toString();
    };
    if ((message != null) && !message.isEmpty()) {
      return protocolText + " " + code + " " + message;
    }
    return protocolText + " " + code;
  }

  @Override
  public void connect() throws IOException {
    // Already connected via OkHttp Call.execute().
  }

  @Override
  public boolean usingProxy() {
    return false;
  }

  @Override
  public int getResponseCode() throws IOException {
    return this.response.code();
  }

  @Override
  public String getResponseMessage() throws IOException {
    return this.response.message();
  }

  @Override
  public String getHeaderField(final int n) {
    if (n == 0) {
      return this.statusLine;
    }
    final int idx = n - 1;
    if ((idx >= 0) && (idx < this.headers.size())) {
      return this.headers.value(idx);
    }
    return null;
  }

  @Override
  public String getHeaderFieldKey(final int n) {
    if (n == 0) {
      return null;
    }
    final int idx = n - 1;
    if ((idx >= 0) && (idx < this.headers.size())) {
      return this.headers.name(idx);
    }
    return null;
  }

  @Override
  public String getHeaderField(final String name) {
    if (name == null) {
      return this.statusLine;
    }
    return this.response.header(name);
  }

  @Override
  public synchronized Map<String, List<String>> getHeaderFields() {
    if (this.headerFieldsMap == null) {
      final Map<String, List<String>> map = new TreeMap<>(HEADER_NAME_COMPARATOR);
      map.put(null, List.of(this.statusLine));
      final int size = this.headers.size();
      for (int i = 0; i < size; i++) {
        final String name = this.headers.name(i);
        final String value = this.headers.value(i);
        map.computeIfAbsent(name, k -> new ArrayList<>(1)).add(value);
      }
      final Map<String, List<String>> unmodifiable = new TreeMap<>(HEADER_NAME_COMPARATOR);
      for (final var entry : map.entrySet()) {
        unmodifiable.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
      }
      this.headerFieldsMap = Collections.unmodifiableMap(unmodifiable);
    }
    return this.headerFieldsMap;
  }

  @Override
  public long getContentLengthLong() {
    final String value = this.response.header("Content-Length");
    if (value == null) {
      return -1L;
    }
    try {
      return Long.parseLong(value.trim());
    } catch (final NumberFormatException e) {
      return -1L;
    }
  }

  @Override
  public int getContentLength() {
    final long len = getContentLengthLong();
    return len > Integer.MAX_VALUE ? -1 : (int) len;
  }

  @Override
  public String getContentType() {
    return this.response.header("Content-Type");
  }

  @Override
  public InputStream getInputStream() throws IOException {
    final int code = this.response.code();
    if (code >= 400) {
      throw new IOException("Server returned HTTP response code: " + code + " for URL: " + this.url);
    }
    return this.response.body().byteStream();
  }

  @Override
  public InputStream getErrorStream() {
    if (this.response.code() >= 400) {
      return this.response.body().byteStream();
    }
    return null;
  }

  void closeResponseQuietly() {
    this.response.close();
  }

  @Override
  public void disconnect() {
    this.call.cancel();
    this.response.close();
  }
}
