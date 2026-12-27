/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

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

    Contact info: lobochief@users.sourceforge.net
 */
/*
 * Created on Mar 19, 2005
 */
package org.lobobrowser.util.io;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLConnection;
import java.nio.charset.Charset;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

import org.brotli.dec.BrotliInputStream;

/**
 * @author J. H. S.
 */
public class IORoutines {
  public static final byte[] LINE_BREAK_BYTES = { (byte) 13, (byte) 10 };

  public static String loadAsText(final InputStream in, final String encoding) throws IOException {
    return new String(in.readAllBytes(), encoding);
  }

  public static String loadAsText(final InputStream in, final String encoding, final int bufferSize) throws IOException {
    return loadAsText(in, encoding);
  }

  public static byte[] load(final File file) throws IOException {
    try {
      return java.nio.file.Files.readAllBytes(file.toPath());
    } catch (final NoSuchFileException e) {
      final FileNotFoundException fnfe = new FileNotFoundException(file.getPath());
      fnfe.initCause(e);
      throw fnfe;
    }
  }

  public static byte[] load(final InputStream in) throws IOException {
    return in.readAllBytes();
  }

  public static byte[] load(final InputStream in, final int initialBufferSize) throws IOException {
    return in.readAllBytes();
  }

  public static byte[] loadExact(final InputStream in, final int length) throws IOException {
    final byte[] buffer = in.readNBytes(length);
    if (buffer.length < length) {
      throw new IOException("Reached EOF, read " + buffer.length + " expecting " + length);
    }
    return buffer;
  }

  public static boolean equalContent(final File file, final byte[] content) throws IOException {
    return Arrays.equals(content, load(file));
  }

  public static void save(final File file, final byte[] content) throws IOException {
    java.nio.file.Files.write(file.toPath(), content);
  }

  /**
   * Reads line without buffering.
   */
  public static String readLine(final InputStream in) throws IOException {
    int b;
    StringBuffer sb = null;
    OUTER: while ((b = in.read()) != -1) {
      if (sb == null) {
        sb = new StringBuffer();
      }
      switch (b) {
      case (byte) '\n':
        break OUTER;
      case (byte) '\r':
        break;
      default:
        sb.append((char) b);
        break;
      }
    }
    return sb == null ? null : sb.toString();
  }

  public static void touch(final File file) {
    file.setLastModified(System.currentTimeMillis());
  }

  public static void saveStrings(final File file, final Collection<String> list) throws IOException {
    java.nio.file.Files.write(file.toPath(), list, Charset.defaultCharset());
  }

  public static List<String> loadStrings(final File file) throws IOException {
    return java.nio.file.Files.readAllLines(file.toPath(), Charset.defaultCharset());
  }

  private static boolean isSupportedContentCoding(final String enc) {
    return "gzip".equalsIgnoreCase(enc) || "x-gzip".equalsIgnoreCase(enc) || "deflate".equalsIgnoreCase(enc)
        || "br".equalsIgnoreCase(enc);
  }

  public static boolean isDecodedContentEncoding(final String contentEncoding) {
    if (contentEncoding == null) {
      return false;
    }
    // Codings are listed in the order they were applied, so decoding removes
    // them right-to-left. Only report "decoded" if a supported coding is
    // reached before any unknown outer coding; inner codings cannot be
    // decoded until the unknown outer coding is removed.
    final String[] codings = contentEncoding.split(",");
    for (int i = codings.length - 1; i >= 0; i--) {
      final String enc = codings[i].trim();
      if (enc.isEmpty() || "identity".equalsIgnoreCase(enc)) {
        continue;
      }
      return isSupportedContentCoding(enc);
    }
    return false;
  }

  public static InputStream getDecodedStream(final InputStream cis, final String contentEncoding) throws IOException {
    if ((cis == null) || (contentEncoding == null)) {
      return cis;
    }
    // Content-Encoding lists the codings in the order they were applied,
    // so they must be removed in reverse order.
    InputStream in = cis;
    final String[] codings = contentEncoding.split(",");
    for (int i = codings.length - 1; i >= 0; i--) {
      final String enc = codings[i].trim();
      if (enc.isEmpty() || "identity".equalsIgnoreCase(enc)) {
        continue;
      } else if ("gzip".equalsIgnoreCase(enc) || "x-gzip".equalsIgnoreCase(enc)) {
        in = new GZIPInputStream(in);
      } else if ("deflate".equalsIgnoreCase(enc)) {
        in = new InflaterInputStream(in);
      } else if ("br".equalsIgnoreCase(enc)) {
        // Do not enable large-window Brotli: RFC 7932 limits windowBits to
        // 24; large-window streams may declare up to 30 (1 GiB ring buffer).
        in = new BrotliInputStream(in);
      } else {
        // Unknown coding: inner codings cannot be decoded until this outer
        // coding is removed, so stop here and leave the stream as-is.
        break;
      }
    }
    return in;
  }

  /**
   * Returns the combined {@code Content-Encoding} value for a connection,
   * joining all header lines in wire order (URLConnection.getContentEncoding()
   * returns only the last one when a server sends multiple header lines).
   */
  public static String getContentEncoding(final URLConnection connection) {
    if (connection == null) {
      return null;
    }
    final List<String> indexedValues = new ArrayList<>();
    for (int i = 0;; i++) {
      final String key = connection.getHeaderFieldKey(i);
      final String value = connection.getHeaderField(i);
      if ((key == null) && (value == null)) {
        if (i == 0) {
          continue;
        }
        break;
      }
      if ("Content-Encoding".equalsIgnoreCase(key) && (value != null) && !value.isBlank()) {
        indexedValues.add(value.trim());
      }
    }
    if (!indexedValues.isEmpty()) {
      return String.join(", ", indexedValues);
    }
    final Map<String, List<String>> headerFields = connection.getHeaderFields();
    if (headerFields != null) {
      final List<String> values = new ArrayList<>();
      for (final Map.Entry<String, List<String>> entry : headerFields.entrySet()) {
        if ((entry.getKey() != null) && "Content-Encoding".equalsIgnoreCase(entry.getKey()) && (entry.getValue() != null)) {
          for (final String value : entry.getValue()) {
            if ((value != null) && !value.isBlank()) {
              values.add(value.trim());
            }
          }
        }
      }
      if (!values.isEmpty()) {
        return String.join(", ", values);
      }
    }
    return connection.getContentEncoding();
  }

  public static InputStream getDecodedStream(final URLConnection connection) throws IOException {
    return getDecodedStream(connection.getInputStream(), getContentEncoding(connection));
  }

  public static InputStream getDecodedErrorStream(final HttpURLConnection connection) throws IOException {
    return getDecodedStream(connection.getErrorStream(), getContentEncoding(connection));
  }

}
