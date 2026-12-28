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
package org.lobobrowser.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class ThreadsTest {

  private static final String START_MARKER = "--- 8< ------------[START]------------ >8 ---";
  private static final String END_MARKER = "--- 8< ------------[ END ]------------ >8 ---";

  private static List<String> captureDumpStack(final int maxStacks) {
    final PrintStream originalOut = System.out;
    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (PrintStream capture = new PrintStream(baos, true, StandardCharsets.UTF_8)) {
      System.setOut(capture);
      Threads.dumpStack(maxStacks);
    } finally {
      System.setOut(originalOut);
    }
    return baos.toString(StandardCharsets.UTF_8).lines().toList();
  }

  @Test
  void dumpStackLimitsFramesAndReportsSkipped() {
    final List<String> lines = captureDumpStack(2);

    assertEquals(START_MARKER, lines.get(0));
    assertEquals(END_MARKER, lines.get(lines.size() - 1));
    assertEquals(5, lines.size(), () -> "Expected start + 2 frames + skipped + end, got: " + lines);
    assertFalse(lines.stream().anyMatch(l -> l.contains("Threads.dumpStack")),
        "Output should skip Threads.dumpStack itself");
    assertTrue(lines.get(1).contains("ThreadsTest.captureDumpStack"),
        () -> "Expected first frame to be captureDumpStack, got: " + lines.get(1));
    assertTrue(lines.get(2).contains("ThreadsTest.dumpStackLimitsFramesAndReportsSkipped"),
        () -> "Expected second frame to be test method, got: " + lines.get(2));
    assertTrue(lines.get(3).matches("\\.\\.\\. skipped [1-9]\\d* traces"),
        () -> "Expected skipped line, got: " + lines.get(3));
  }

  @Test
  void dumpStackPrintsAllFramesWhenLimitExceedsDepth() {
    final List<String> lines = captureDumpStack(1000);

    assertEquals(START_MARKER, lines.get(0));
    assertEquals(END_MARKER, lines.get(lines.size() - 1));
    assertFalse(lines.stream().anyMatch(l -> l.contains("Threads.dumpStack")),
        "Output should skip Threads.dumpStack itself");
    assertFalse(lines.stream().anyMatch(l -> l.startsWith("... skipped ")),
        () -> "Did not expect skipped line, got: " + lines);
    assertTrue(lines.stream().anyMatch(l -> l.contains("ThreadsTest.dumpStackPrintsAllFramesWhenLimitExceedsDepth")));
  }

  @Test
  void dumpStackWithZeroLimitPrintsNoFramesAndReportsSkipped() {
    final List<String> lines = captureDumpStack(0);

    assertEquals(START_MARKER, lines.get(0));
    assertEquals(END_MARKER, lines.get(lines.size() - 1));
    assertEquals(3, lines.size(), () -> "Expected start + skipped + end, got: " + lines);
    assertTrue(lines.get(1).matches("\\.\\.\\. skipped [1-9]\\d* traces"),
        () -> "Expected skipped line, got: " + lines.get(1));
  }
}
