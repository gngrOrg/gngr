package org.lobobrowser.html.js;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.security.LocalSecurityPolicy;
import org.lobobrowser.util.SecurityUtil;

/**
 * Beautifies JavaScript source and writes the formatted script to
 * {@code $profile/debug-js/$URL-$timestamp.txt} when debug mode is active.
 */
public final class DebugJSBeautifier {
  private static final Logger logger = Logger.getLogger(DebugJSBeautifier.class.getName());
  private static final String DEBUG_JS_DIR_NAME = "debug-js";
  private static final int MAX_ESCAPED_URL_LENGTH = 150;
  private static final int MAX_COLLISION_ATTEMPTS = 1000;
  private static final DateTimeFormatter TIMESTAMP_FORMATTER =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss.SSS").withZone(ZoneId.systemDefault());

  private DebugJSBeautifier() {
  }

  /**
   * Beautifies {@code source}, writes it into {@code $profile/debug-js/},
   * and returns the beautified source (falling back to {@code source} on failure).
   */
  public static String beautifyAndDump(final String source, final String sourceName) {
    final Path debugDir = LocalSecurityPolicy.STORE_DIRECTORY.toPath().resolve(DEBUG_JS_DIR_NAME);
    return beautifyAndDump(source, sourceName, debugDir, Instant.now());
  }

  static String beautifyAndDump(final String source, final String sourceName,
      final Path debugDir, final Instant timestamp) {
    if (source == null) {
      return null;
    }

    String beautified;
    try {
      beautified = JSBeautifier.beautify(source);
    } catch (final RuntimeException err) {
      logger.log(Level.WARNING, "Failed to beautify JS for " + sourceName + "; running original source", err);
      beautified = source;
    }

    final String escapedUrl = escapeUrlForFilename(sourceName);
    final String formattedTimestamp = TIMESTAMP_FORMATTER.format(timestamp);
    final String baseName = escapedUrl + "-" + formattedTimestamp;
    final String contentToWrite = beautified;

    SecurityUtil.doPrivileged(() -> {
      try {
        Files.createDirectories(debugDir);
        writeUniqueFile(debugDir, baseName, contentToWrite);
      } catch (final IOException | SecurityException err) {
        logger.log(Level.WARNING, "Unable to write beautified debug JS file for " + sourceName, err);
      }
      return null;
    });

    return beautified;
  }

  private static void writeUniqueFile(final Path debugDir, final String baseName, final String content)
      throws IOException {
    for (int attempt = 0; attempt <= MAX_COLLISION_ATTEMPTS; attempt++) {
      final String fileName = attempt == 0 ? baseName + ".txt" : baseName + "-" + attempt + ".txt";
      final Path target = debugDir.resolve(fileName);
      try {
        Files.writeString(target, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        return;
      } catch (final FileAlreadyExistsException ignored) {
        // Retry with collision suffix
      }
    }
    throw new IOException("Exhausted collision suffixes for " + baseName);
  }

  static String escapeUrlForFilename(final String url) {
    if (url == null || url.isBlank()) {
      return "unknown";
    }

    final StringBuilder sb = new StringBuilder(url.length());
    boolean lastWasUnderscore = false;
    for (int i = 0; i < url.length(); i++) {
      final char ch = url.charAt(i);
      final boolean safe = (ch >= 'a' && ch <= 'z')
          || (ch >= 'A' && ch <= 'Z')
          || (ch >= '0' && ch <= '9')
          || ch == '.' || ch == '_' || ch == '-';
      if (safe) {
        sb.append(ch);
        lastWasUnderscore = (ch == '_');
      } else if (!lastWasUnderscore) {
        sb.append('_');
        lastWasUnderscore = true;
      }
    }

    String sanitized = sb.toString();
    while (sanitized.contains("..")) {
      sanitized = sanitized.replace("..", "_");
    }
    sanitized = sanitized.replaceAll("_+", "_");
    sanitized = trimDotsAndUnderscores(sanitized);

    if (sanitized.isEmpty()) {
      return "unknown";
    }

    if (sanitized.length() > MAX_ESCAPED_URL_LENGTH) {
      final String hash8 = shortSha256Hex(url);
      final int prefixLimit = MAX_ESCAPED_URL_LENGTH - hash8.length() - 1;
      String prefix = trimDotsAndUnderscores(sanitized.substring(0, Math.max(0, prefixLimit)));
      if (prefix.isEmpty()) {
        prefix = "url";
      }
      return prefix + "_" + hash8;
    }
    return sanitized;
  }

  private static String trimDotsAndUnderscores(final String s) {
    int start = 0;
    int end = s.length();
    while (start < end && (s.charAt(start) == '.' || s.charAt(start) == '_')) {
      start++;
    }
    while (end > start && (s.charAt(end - 1) == '.' || s.charAt(end - 1) == '_')) {
      end--;
    }
    return s.substring(start, end);
  }

  private static String shortSha256Hex(final String input) {
    try {
      final MessageDigest md = MessageDigest.getInstance("SHA-256");
      final byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
      final StringBuilder hex = new StringBuilder(8);
      for (int i = 0; i < 4; i++) {
        hex.append(String.format("%02x", digest[i] & 0xff));
      }
      return hex.toString();
    } catch (final NoSuchAlgorithmException err) {
      return Integer.toHexString(input.hashCode());
    }
  }
}
