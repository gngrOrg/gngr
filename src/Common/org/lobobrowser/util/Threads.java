/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2014 Uproot Labs India Pvt Ltd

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

import java.util.ArrayList;
import java.util.List;

public final class Threads {

  final private static int STACKS_TO_SKIP_AT_START = 1;

  public static void dumpStack(final int maxStacks) {
    final int limit = Math.max(0, maxStacks);
    final List<StackTraceElement> frames = new ArrayList<>();
    final long skipped = StackWalker.getInstance().walk(stream -> {
      final long[] count = { 0 };
      stream.skip(STACKS_TO_SKIP_AT_START).forEach(frame -> {
        if (frames.size() < limit) {
          frames.add(frame.toStackTraceElement());
        } else {
          count[0]++;
        }
      });
      return count[0];
    });
    System.out.println("--- 8< ------------[START]------------ >8 ---");
    for (final StackTraceElement frame : frames) {
      System.out.println(frame);
    }
    if (skipped > 0) {
      System.out.println("... skipped " + skipped + " traces");
    }
    System.out.println("--- 8< ------------[ END ]------------ >8 ---");
  }

  /** Sleep until interrupted */
  public static void sleep(int ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException e) {
      e.printStackTrace();
    }
  }
}
