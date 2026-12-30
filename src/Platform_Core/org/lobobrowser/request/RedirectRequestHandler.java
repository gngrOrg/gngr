/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    verion 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: lobochief@users.sourceforge.net
 */
/*
 * Created on May 27, 2005
 */
package org.lobobrowser.request;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import javax.net.ssl.HostnameVerifier;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgentContext;

/**
 * @author J. H. S.
 */
public class RedirectRequestHandler implements RequestHandler {
  private static final Set<String> CROSS_ORIGIN_STRIPPED_HEADERS = Set.of(
      "authorization", "proxy-authorization", "cookie");
  private static final Set<String> BODY_DROPPED_STRIPPED_HEADERS = Set.of(
      "content-type", "content-length", "content-encoding", "content-language", "content-location");

  private final RequestHandler origHandler;
  private final @NonNull URL latestRequestURL;
  private final String latestRequestMethod;
  private final boolean preserveRequestBody;
  private final boolean sameOrigin;
  private final AddressSpace effectiveAddressSpace;

  @Override
  public UserAgentContext getContext() {
    return origHandler.getContext();
  }

  @Override
  public Optional<NetworkContext> getNetworkContext() {
    return origHandler.getNetworkContext();
  }

  @Override
  public Optional<UserAgentContext.RequestKind> getRequestKind() {
    return origHandler.getRequestKind();
  }

  @Override
  public Optional<AddressSpace> getInitiatorAddressSpace() {
    return Optional.of(this.effectiveAddressSpace);
  }

  /**
   * Creates a redirect handler that converts the request method to {@code GET}
   * and drops any request body (for 301/302/303 responses).
   */
  public RedirectRequestHandler(final RequestHandler origHandler, final HttpURLConnection origConnection) throws MalformedURLException {
    this(origHandler, origConnection, false);
  }

  /**
   * Creates a redirect handler, optionally preserving the original HTTP method
   * and request body (for RFC 7231 / RFC 9110 307/308 responses).
   */
  public RedirectRequestHandler(final RequestHandler origHandler, final HttpURLConnection origConnection,
      final boolean preserveMethodAndBody) throws MalformedURLException {
    this(origHandler, origConnection, preserveMethodAndBody,
        AddressSpace.stricter(
            origHandler.getInitiatorAddressSpace().orElse(AddressSpace.BROWSER_INTERNAL),
            AddressSpace.classifyUrl(origConnection.getURL())));
  }

  /**
   * Creates a redirect handler with an explicit effective {@link AddressSpace}.
   */
  public RedirectRequestHandler(final RequestHandler origHandler, final HttpURLConnection origConnection,
      final boolean preserveMethodAndBody, final AddressSpace effectiveAddressSpace) throws MalformedURLException {
    this.origHandler = origHandler;
    final String location = origConnection.getHeaderField("Location");
    final URL origURL = origConnection.getURL();
    if (location == null) {
      throw new IllegalArgumentException("No Location header in redirect response for " + origConnection.getURL());
    }
    final URL finalURL = org.lobobrowser.util.Urls.createURL(origURL, location);
    this.sameOrigin = isSameOrigin(origURL, finalURL);
    if (this.sameOrigin && Objects.equals(origURL.getFile(), finalURL.getFile())) {
      throw new IllegalArgumentException("Redirecting URL '" + origURL + "' and target URL '" + finalURL + "' are equal!");
    }
    this.latestRequestURL = finalURL;
    this.effectiveAddressSpace = effectiveAddressSpace != null ? effectiveAddressSpace : AddressSpace.PUBLIC;
    if (preserveMethodAndBody) {
      final String origMethod = origHandler.getLatestRequestMethod();
      this.latestRequestMethod = ((origMethod == null) || origMethod.isBlank()) ? "GET" : origMethod;
      this.preserveRequestBody = !(origHandler instanceof RedirectRequestHandler)
          || ((RedirectRequestHandler) origHandler).shouldPreserveRequestBody();
    } else {
      this.latestRequestMethod = "GET";
      this.preserveRequestBody = false;
    }
  }

  static boolean isSameOrigin(final URL a, final URL b) {
    final String protoA = a.getProtocol();
    final String protoB = b.getProtocol();
    if ((protoA == null) || !protoA.equalsIgnoreCase(protoB)) {
      return false;
    }
    final String hostA = a.getHost();
    final String hostB = b.getHost();
    if (hostA == null ? hostB != null : !hostA.equalsIgnoreCase(hostB)) {
      return false;
    }
    final int portA = a.getPort() != -1 ? a.getPort() : a.getDefaultPort();
    final int portB = b.getPort() != -1 ? b.getPort() : b.getDefaultPort();
    return portA == portB;
  }

  boolean shouldPreserveRequestBody() {
    return this.preserveRequestBody;
  }

  RequestHandler getOriginalHandler() {
    return this.origHandler;
  }

  /*
   * (non-Javadoc)
   *
   * @see net.sourceforge.xamj.http.RequestHandler#getHostnameVerifier()
   */
  public HostnameVerifier getHostnameVerifier() {
    return this.origHandler.getHostnameVerifier();
  }

  /*
   * (non-Javadoc)
   *
   * @see net.sourceforge.xamj.http.RequestHandler#getLatestRequestMethod()
   */
  public String getLatestRequestMethod() {
    return this.latestRequestMethod;
  }

  /*
   * (non-Javadoc)
   *
   * @see net.sourceforge.xamj.http.RequestHandler#getLatestRequestURL()
   */
  public @NonNull URL getLatestRequestURL() {
    return this.latestRequestURL;
  }

  /*
   * (non-Javadoc)
   *
   * @see net.sourceforge.xamj.http.RequestHandler#getRequest()
   */
  public ClientletRequest getRequest() {
    return this.origHandler.getRequest();
  }

  @Override
  public Optional<Map<String, String>> getRequestedHeaders() {
    final Optional<Map<String, String>> origHeaders = this.origHandler.getRequestedHeaders();
    if (origHeaders.isEmpty()) {
      return Optional.empty();
    }
    final Map<String, String> filtered = new LinkedHashMap<>();
    for (final var entry : origHeaders.get().entrySet()) {
      final String name = entry.getKey();
      if (name == null) {
        continue;
      }
      final String lower = name.toLowerCase(Locale.ROOT);
      if (!this.sameOrigin && CROSS_ORIGIN_STRIPPED_HEADERS.contains(lower)) {
        continue;
      }
      if (!this.preserveRequestBody && BODY_DROPPED_STRIPPED_HEADERS.contains(lower)) {
        continue;
      }
      filtered.put(name, entry.getValue());
    }
    return filtered.isEmpty() ? Optional.empty() : Optional.of(filtered);
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * net.sourceforge.xamj.http.RequestHandler#handleException(java.lang.Exception
   * )
   */
  public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType)
      throws ClientletException {
    return this.origHandler.handleException(response, exception, requestType);
  }

  /*
   * (non-Javadoc)
   *
   * @see net.sourceforge.xamj.http.RequestHandler#handleProgress(java.net.URL,
   * int, int)
   */
  public void handleProgress(final ProgressType progressType, final @NonNull URL url, final String method, final int value, final int max) {
    this.origHandler.handleProgress(progressType, url, method, value, max);
  }

  /*
   * (non-Javadoc)
   *
   * @see
   * net.sourceforge.xamj.http.RequestHandler#processResponse(org.xamjwg.clientlet
   * .ClientletResponse)
   */
  public void processResponse(final ClientletResponse response, Consumer<Boolean> consumer) throws ClientletException, IOException {
    this.origHandler.processResponse(response, consumer);
  }

  private volatile boolean cancelled;

  public void cancel() {
    this.cancelled = true;
  }

  public boolean isCancelled() {
    return this.cancelled || this.origHandler.isCancelled();
  }
}
