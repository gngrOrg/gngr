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

import java.awt.Component;
import java.lang.reflect.InvocationTargetException;
import java.net.Proxy;
import java.util.Enumeration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSessionContext;
import javax.net.ssl.X509TrustManager;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import org.lobobrowser.main.TrustManager;
import org.lobobrowser.util.SecurityUtil;

import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;

/**
 * Isolates transport-layer state (TCP/HTTP2 {@link ConnectionPool} and JSSE
 * {@link SSLContext} / {@link SSLSessionContext}) per browsing context while
 * sharing OkHttp's {@code Dispatcher} and {@code TaskRunner} thread pools.
 */
public final class NetworkContext {
  static final int DEFAULT_MAX_IDLE_CONNECTIONS = 5;
  static final long DEFAULT_KEEP_ALIVE_MINUTES = 3L;

  public static final HostnameVerifier SILENT_HOSTNAME_VERIFIER = new ContextHostnameVerifier(null);

  private static final ExecutorService CLEANUP_EXECUTOR = createCleanupExecutor();

  private final ConnectionPool connectionPool;
  private final SSLContext sslContext;
  private final OkHttpClient client;
  private final AtomicBoolean disposed = new AtomicBoolean(false);

  public NetworkContext() {
    this(OkHttpClientManager.getClient(), OkHttpClientManager.getTrustManager());
  }

  NetworkContext(final OkHttpClient baseClient, final X509TrustManager trustManager) {
    final OkHttpClient effectiveBase = baseClient != null ? baseClient : OkHttpClientManager.getClient();
    final X509TrustManager effectiveTM = trustManager != null ? trustManager : OkHttpClientManager.getTrustManager();
    this.connectionPool = SecurityUtil.doPrivileged(
        () -> new ConnectionPool(DEFAULT_MAX_IDLE_CONNECTIONS, DEFAULT_KEEP_ALIVE_MINUTES, TimeUnit.MINUTES));
    this.sslContext = SecurityUtil.doPrivileged(() -> TrustManager.newIsolatedSSLContext(effectiveTM));
    this.client = SecurityUtil.doPrivileged(() -> effectiveBase.newBuilder()
        .connectionPool(this.connectionPool)
        .sslSocketFactory(this.sslContext.getSocketFactory(), effectiveTM)
        .hostnameVerifier(SILENT_HOSTNAME_VERIFIER)
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(OkHttpClientManager.DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(OkHttpClientManager.DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build());
  }

  public static HostnameVerifier interactiveHostnameVerifier(final Component dialogComponent) {
    if (dialogComponent == null) {
      return SILENT_HOSTNAME_VERIFIER;
    }
    return new ContextHostnameVerifier(dialogComponent);
  }

  public OkHttpClient getClient() {
    return this.client;
  }

  ConnectionPool getConnectionPool() {
    return this.connectionPool;
  }

  SSLContext getSslContext() {
    return this.sslContext;
  }

  public boolean isDisposed() {
    return this.disposed.get();
  }

  public void dispose() {
    if (!this.disposed.compareAndSet(false, true)) {
      return;
    }
    SecurityUtil.doPrivileged(() -> {
      this.connectionPool.evictAll();
      final SSLSessionContext sessionContext = this.sslContext.getClientSessionContext();
      if (sessionContext != null) {
        final Enumeration<byte[]> ids = sessionContext.getIds();
        while (ids.hasMoreElements()) {
          final byte[] id = ids.nextElement();
          final SSLSession session = sessionContext.getSession(id);
          if (session != null) {
            session.invalidate();
          }
        }
      }
      return null;
    });
  }

  public void disposeAsync() {
    if (this.disposed.get()) {
      return;
    }
    SecurityUtil.doPrivileged(() -> {
      CLEANUP_EXECUTOR.execute(this::dispose);
      return null;
    });
  }

  private static ExecutorService createCleanupExecutor() {
    final AtomicInteger counter = new AtomicInteger(1);
    final ThreadFactory factory = runnable -> {
      final Thread thread = new Thread(runnable, "gngr-NetworkContext-Cleanup-" + counter.getAndIncrement());
      thread.setDaemon(true);
      return thread;
    };
    return new ThreadPoolExecutor(0, 2, 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), factory);
  }

  /**
   * Thread-safe, value-equal {@link HostnameVerifier} delegating first to
   * OkHttp's default verifier, then {@link VerifiedHostsStore}, and optionally
   * prompting via {@link #dialogComponent}.
   */
  private static final class ContextHostnameVerifier implements HostnameVerifier {
    private final Component dialogComponent;

    ContextHostnameVerifier(final Component dialogComponent) {
      this.dialogComponent = dialogComponent;
    }

    @Override
    public boolean verify(final String host, final SSLSession session) {
      if (OkHttpClientManager.getDefaultHostnameVerifier().verify(host, session)) {
        return true;
      }
      final VerifiedHostsStore vhs = VerifiedHostsStore.getInstance();
      if (vhs.contains(host)) {
        return true;
      }
      final Component dc = this.dialogComponent;
      if (dc == null) {
        return false;
      }
      final AtomicBoolean approved = new AtomicBoolean(false);
      // TODO: call with doPrivileged()
      try {
        SwingUtilities.invokeAndWait(() -> {
          final int result = JOptionPane.showConfirmDialog(dc, "Host " + host
              + " does not match SSL certificate or CA not recognized. Proceed anyway?", "Security Warning",
              JOptionPane.YES_NO_OPTION);
          final boolean accepted = result == JOptionPane.YES_OPTION;
          if (accepted) {
            vhs.add(host);
          }
          approved.set(accepted);
        });
      } catch (final InterruptedException ie) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(ie);
      } catch (final InvocationTargetException ite) {
        throw new IllegalStateException(ite.getCause());
      }
      return approved.get();
    }

    @Override
    public boolean equals(final Object obj) {
      if (this == obj) {
        return true;
      }
      if (!(obj instanceof ContextHostnameVerifier)) {
        return false;
      }
      return this.dialogComponent == ((ContextHostnameVerifier) obj).dialogComponent;
    }

    @Override
    public int hashCode() {
      return System.identityHashCode(this.dialogComponent);
    }
  }
}
