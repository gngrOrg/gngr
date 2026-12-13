package org.lobobrowser.html.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DebugJSBeautifierTest {

  @Test
  void escapesUrlsSafelyForFilenames() {
    assertEquals("unknown", DebugJSBeautifier.escapeUrlForFilename(null));
    assertEquals("unknown", DebugJSBeautifier.escapeUrlForFilename("   "));
    assertEquals("unknown", DebugJSBeautifier.escapeUrlForFilename(".."));

    final String escaped = DebugJSBeautifier.escapeUrlForFilename("https://example.com:8443/a/b/app.js?v=1&x=2#top");
    assertFalse(escaped.contains("/"));
    assertFalse(escaped.contains(":"));
    assertFalse(escaped.contains("?"));
    assertFalse(escaped.contains(".."));
    assertTrue(escaped.startsWith("https_example.com_8443_a_b_app.js_v_1_x_2_top"));

    final String traversal = DebugJSBeautifier.escapeUrlForFilename("../../etc/passwd");
    assertFalse(traversal.contains(".."));
    assertFalse(traversal.contains("/"));
  }

  @Test
  void truncatesVeryLongUrlsWithDeterministicHash() {
    final String base = "https://example.com/" + "segment/".repeat(40);
    final String urlA = base + "one.js";
    final String urlB = base + "two.js";

    final String escapedA = DebugJSBeautifier.escapeUrlForFilename(urlA);
    final String escapedB = DebugJSBeautifier.escapeUrlForFilename(urlB);

    assertTrue(escapedA.length() <= 150);
    assertTrue(escapedB.length() <= 150);
    assertNotEquals(escapedA, escapedB);
    assertEquals(escapedA, DebugJSBeautifier.escapeUrlForFilename(urlA));
  }

  @Test
  void writesBeautifiedScriptAndHandlesTimestampCollisions(@TempDir final Path tempDir) throws Exception {
    final Path debugDir = tempDir.resolve("debug-js");
    final Instant ts = Instant.parse("2026-12-12T18:35:00.123Z");
    final String expectedTs = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss.SSS")
        .withZone(ZoneId.systemDefault())
        .format(ts);
    final String url = "https://example.com/app.min.js";

    final String pretty1 = DebugJSBeautifier.beautifyAndDump("var a=1;var b=2;", url, debugDir, ts);
    final String pretty2 = DebugJSBeautifier.beautifyAndDump("var c=3;", url, debugDir, ts);

    assertEquals("var a = 1;\nvar b = 2;", pretty1);
    assertEquals("var c = 3;", pretty2);

    final Path firstFile = debugDir.resolve("https_example.com_app.min.js-" + expectedTs + ".txt");
    final Path secondFile = debugDir.resolve("https_example.com_app.min.js-" + expectedTs + "-1.txt");
    assertTrue(Files.isRegularFile(firstFile));
    assertTrue(Files.isRegularFile(secondFile));
    assertEquals(pretty1, Files.readString(firstFile, StandardCharsets.UTF_8));
    assertEquals(pretty2, Files.readString(secondFile, StandardCharsets.UTF_8));

    final List<Path> allFiles;
    try (var stream = Files.list(debugDir)) {
      allFiles = stream.collect(Collectors.toList());
    }
    assertEquals(2, allFiles.size());
  }
}
