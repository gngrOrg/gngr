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

import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HostnameVerifier;

import org.lobobrowser.main.TrustManager.SSLInfo;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;

/**
 * Holds the shared {@link OkHttpClient} instance used by {@link RequestEngine}.
 */
public final class OkHttpClientManager {
  private static final List<Protocol> DEFAULT_PROTOCOLS = List.of(Protocol.HTTP_2, Protocol.HTTP_1_1);
  private static volatile OkHttpClient client;

  private OkHttpClientManager() {
  }

  public static void init(final SSLInfo sslInfo) {
    final OkHttpClient.Builder builder = new OkHttpClient.Builder()
        .connectTimeout(100, TimeUnit.SECONDS)
        .protocols(DEFAULT_PROTOCOLS)
        .followRedirects(false)
        .followSslRedirects(false);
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
          current = new OkHttpClient.Builder()
              .connectTimeout(100, TimeUnit.SECONDS)
              .protocols(DEFAULT_PROTOCOLS)
              .followRedirects(false)
              .followSslRedirects(false)
              .build();
          client = current;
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
