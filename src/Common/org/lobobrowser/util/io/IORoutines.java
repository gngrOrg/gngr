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
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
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

  public static boolean isDecodedContentEncoding(final String contentEncoding) {
    if (contentEncoding == null) {
      return false;
    }
    for (final String coding : contentEncoding.split(",")) {
      final String enc = coding.trim();
      if ("gzip".equalsIgnoreCase(enc) || "x-gzip".equalsIgnoreCase(enc) || "deflate".equalsIgnoreCase(enc)
          || "br".equalsIgnoreCase(enc)) {
        return true;
      }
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
      if ("gzip".equalsIgnoreCase(enc) || "x-gzip".equalsIgnoreCase(enc)) {
        in = new GZIPInputStream(in);
      } else if ("deflate".equalsIgnoreCase(enc)) {
        in = new InflaterInputStream(in);
      } else if ("br".equalsIgnoreCase(enc)) {
        final BrotliInputStream brotliIn = new BrotliInputStream(in);
        brotliIn.enableLargeWindow();
        in = brotliIn;
      }
      // Unknown codings (e.g. identity) leave the stream as-is.
    }
    return in;
  }

  public static InputStream getDecodedStream(final URLConnection connection) throws IOException {
    return getDecodedStream(connection.getInputStream(), connection.getContentEncoding());
  }

  public static InputStream getDecodedErrorStream(final HttpURLConnection connection) throws IOException {
    return getDecodedStream(connection.getErrorStream(), connection.getContentEncoding());
  }

}
