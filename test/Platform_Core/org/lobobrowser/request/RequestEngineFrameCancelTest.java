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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.SimpleThreadPool;
import org.lobobrowser.util.SimpleThreadPoolTask;

class RequestEngineFrameCancelTest {

  private static final class StubHandler extends AbstractRequestHandler {
    StubHandler(final ClientletRequest request, final UserAgentContext uaContext) {
      super(request, null, uaContext);
    }

    @Override
    public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType)
        throws ClientletException {
      return false;
    }

    @Override
    public void handleProgress(final ProgressType progressType, final @NonNull URL url, final String method, final int value,
        final int max) {
    }

    @Override
    public void processResponse(final ClientletResponse response, final Consumer<Boolean> consumer)
        throws ClientletException, IOException {
    }
  }

  private static final class TaggedTask implements SimpleThreadPoolTask {
    final String tag;
    final AtomicBoolean cancelled = new AtomicBoolean(false);
    final CountDownLatch started = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);

    TaggedTask(final String tag) {
      this.tag = tag;
    }

    @Override
    public void run() {
      started.countDown();
      try {
        release.await(5, TimeUnit.SECONDS);
      } catch (final InterruptedException ignored) {
        Thread.currentThread().interrupt();
      }
    }

    @Override
    public void cancel() {
      cancelled.set(true);
      release.countDown();
    }
  }

  @Test
  void belongsToTopFrameMatchesTopFrameAndSubframesOnly() throws Exception {
    final FramePanel tabA = new FramePanel();
    final FramePanel tabAChild = new FramePanel(tabA);
    final FramePanel tabB = new FramePanel();
    final URL url = new URL("http://127.0.0.1/page");
    final ClientletRequest req = new ClientletRequestImpl(false, url, "GET", null, RequestType.PROGRAMMATIC);

    final RequestHandler topAHandler = new ClientletRequestHandler(req, null, tabA, new SilentUserAgentContextImpl(tabA));
    final RequestHandler childAHandler = new ClientletRequestHandler(req, null, tabAChild,
        new SilentUserAgentContextImpl(tabAChild));
    final RequestHandler subresourceAHandler = new StubHandler(req, new SilentUserAgentContextImpl(tabAChild));
    final RequestHandler topBHandler = new ClientletRequestHandler(req, null, tabB, new SilentUserAgentContextImpl(tabB));

    assertTrue(RequestEngine.belongsToTopFrame(topAHandler, tabA));
    assertTrue(RequestEngine.belongsToTopFrame(childAHandler, tabA));
    assertTrue(RequestEngine.belongsToTopFrame(subresourceAHandler, tabA));
    assertFalse(RequestEngine.belongsToTopFrame(topBHandler, tabA));
    assertFalse(RequestEngine.belongsToTopFrame(topAHandler, tabB));
    assertFalse(RequestEngine.belongsToTopFrame(null, tabA));
    assertFalse(RequestEngine.belongsToTopFrame(topAHandler, null));
  }

  @Test
  @Timeout(5)
  void cancelMatchingCancelsOnlyMatchingRunningAndQueuedTasks() throws Exception {
    final SimpleThreadPool pool = new SimpleThreadPool("CancelMatchTest", 1, 1, 1000);
    final TaggedTask runningA = new TaggedTask("A");
    final TaggedTask queuedB = new TaggedTask("B");
    final TaggedTask queuedA = new TaggedTask("A");

    pool.schedule(runningA);
    assertTrue(runningA.started.await(2, TimeUnit.SECONDS));
    pool.schedule(queuedB);
    pool.schedule(queuedA);

    pool.cancelMatching(task -> (task instanceof TaggedTask) && "A".equals(((TaggedTask) task).tag));

    assertTrue(runningA.cancelled.get());
    assertTrue(queuedA.cancelled.get());
    assertFalse(queuedB.cancelled.get());

    // Cleanup queuedB
    queuedB.release.countDown();
  }
}
