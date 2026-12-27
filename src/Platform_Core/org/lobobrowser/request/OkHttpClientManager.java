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

import java.net.Proxy;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.X509TrustManager;

import org.lobobrowser.main.TrustManager;
import org.lobobrowser.main.TrustManager.SSLInfo;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;

/**
 * Holds the shared {@link OkHttpClient} instance used by {@link RequestEngine}.
 */
public final class OkHttpClientManager {
  static final long DEFAULT_CONNECT_TIMEOUT_SECONDS = 60L;
  static final long DEFAULT_READ_TIMEOUT_SECONDS = 90L;
  private static final List<Protocol> DEFAULT_PROTOCOLS = List.of(Protocol.HTTP_2, Protocol.HTTP_1_1);

  static final class OmitUserAgentTag {
    static final OmitUserAgentTag INSTANCE = new OmitUserAgentTag();

    private OmitUserAgentTag() {
    }
  }

  private static final Interceptor OMIT_USER_AGENT_INTERCEPTOR = chain -> {
    final okhttp3.Request req = chain.request();
    if (req.tag(OmitUserAgentTag.class) != null) {
      return chain.proceed(req.newBuilder().removeHeader("User-Agent").build());
    }
    return chain.proceed(req);
  };

  private static volatile OkHttpClient client;
  private static volatile X509TrustManager trustManager;

  private OkHttpClientManager() {
  }

  private static OkHttpClient.Builder createBaseBuilder() {
    return new OkHttpClient.Builder()
        .connectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .proxy(Proxy.NO_PROXY)
        .protocols(DEFAULT_PROTOCOLS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addNetworkInterceptor(OMIT_USER_AGENT_INTERCEPTOR);
  }

  public static void init(final SSLInfo sslInfo) {
    final OkHttpClient.Builder builder = createBaseBuilder();
    trustManager = sslInfo != null ? sslInfo.trustManager : null;
    if (sslInfo != null) {
      builder.sslSocketFactory(sslInfo.socketFactory, sslInfo.trustManager);
    }
    client = builder.build();
  }

  public static OkHttpClient getClient() {
    OkHttpClient current = client;
    if (current == null) {
      synchronized (OkHttpClientManager.class) {
        current = client;
        if (current == null) {
          current = createBaseBuilder().build();
          client = current;
        }
      }
    }
    return current;
  }

  public static X509TrustManager getTrustManager() {
    X509TrustManager current = trustManager;
    if (current == null) {
      synchronized (OkHttpClientManager.class) {
        current = trustManager;
        if (current == null) {
          current = TrustManager.getX509TM(null);
          trustManager = current;
        }
      }
    }
    return current;
  }

  public static HostnameVerifier getDefaultHostnameVerifier() {
    return getClient().hostnameVerifier();
  }

  static void setClient(final OkHttpClient customClient) {
    synchronized (OkHttpClientManager.class) {
      client = customClient;
    }
  }
}
