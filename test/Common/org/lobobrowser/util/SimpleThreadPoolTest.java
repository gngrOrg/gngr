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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class SimpleThreadPoolTest {

  @Test
  @Timeout(5)
  void cancelAllCancelsRunningTaskWithoutHoldingMonitor() throws Exception {
    final SimpleThreadPool pool = new SimpleThreadPool("TestCancelAll", 1, 1, 60_000);
    final CountDownLatch running = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final CountDownLatch cancelEntered = new CountDownLatch(1);
    final CountDownLatch followupRan = new CountDownLatch(1);
    final AtomicBoolean concurrentScheduleSucceeded = new AtomicBoolean(false);
    final AtomicBoolean cancelled = new AtomicBoolean(false);

    pool.schedule(new SimpleThreadPoolTask() {
      @Override
      public void run() {
        running.countDown();
        try {
          release.await(5, TimeUnit.SECONDS);
        } catch (final InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }

      @Override
      public void cancel() {
        cancelled.set(true);
        cancelEntered.countDown();
        // Calling back into the pool from a separate thread while cancel() is
        // still executing would deadlock if cancelAll() held taskMonitor.
        final Thread caller = new Thread(() -> {
          pool.schedule(new SimpleThreadPoolTask() {
            @Override
            public void run() {
              followupRan.countDown();
            }

            @Override
            public void cancel() {
            }
          });
        }, "TestCancelAll-ConcurrentScheduler");
        caller.start();
        try {
          caller.join(3_000);
        } catch (final InterruptedException e) {
          Thread.currentThread().interrupt();
        }
        concurrentScheduleSucceeded.set(!caller.isAlive());
        release.countDown();
      }
    });

    assertTrue(running.await(5, TimeUnit.SECONDS), "running task should have started");
    pool.cancelAll();

    assertTrue(cancelEntered.await(5, TimeUnit.SECONDS), "running task cancel() should be called");
    assertTrue(cancelled.get(), "running task should be marked cancelled");
    assertTrue(concurrentScheduleSucceeded.get(),
        "pool.schedule() from another thread must not block on taskMonitor during cancel()");
    assertTrue(followupRan.await(5, TimeUnit.SECONDS), "follow-up task scheduled during cancel() should run");
  }

  @Test
  @Timeout(5)
  void cancelAllCancelsQueuedAndRunningTasks() throws Exception {
    final SimpleThreadPool pool = new SimpleThreadPool("TestCancelQueued", 1, 1, 60_000);
    final CountDownLatch runningStarted = new CountDownLatch(1);
    final CountDownLatch releaseRunning = new CountDownLatch(1);
    final AtomicInteger queuedExecuted = new AtomicInteger(0);
    final AtomicInteger runningCancelled = new AtomicInteger(0);
    final AtomicInteger queuedCancelled = new AtomicInteger(0);

    pool.schedule(new SimpleThreadPoolTask() {
      @Override
      public void run() {
        runningStarted.countDown();
        try {
          releaseRunning.await(5, TimeUnit.SECONDS);
        } catch (final InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }

      @Override
      public void cancel() {
        runningCancelled.incrementAndGet();
        releaseRunning.countDown();
      }
    });

    assertTrue(runningStarted.await(5, TimeUnit.SECONDS), "first task should occupy the sole worker thread");

    final JoinableTask queuedTask = new JoinableTask() {
      @Override
      protected void execute() {
        queuedExecuted.incrementAndGet();
      }

      @Override
      public void cancel() {
        queuedCancelled.incrementAndGet();
        super.cancel();
      }
    };
    pool.schedule(queuedTask);

    pool.cancelAll();
    queuedTask.join();

    assertEquals(1, runningCancelled.get(), "running task should be cancelled exactly once");
    assertEquals(1, queuedCancelled.get(), "queued task should be cancelled exactly once");
    assertEquals(0, queuedExecuted.get(), "cancelled queued task must not execute");
  }
}
