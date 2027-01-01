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
package org.lobobrowser.request;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.io.UnsupportedEncodingException;
import java.net.CookieHandler;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.AccessControlContext;
import java.security.AccessController;
import java.security.PrivilegedAction;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.StringTokenizer;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.clientlet.CancelClientletException;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.Header;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.main.ExtensionManager;
import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.security.LocalAccessBlockedException;
import org.lobobrowser.security.LocalAccessPolicy;
import org.lobobrowser.settings.BooleanSettings;
import org.lobobrowser.settings.CacheSettings;
import org.lobobrowser.settings.ConnectionSettings;
import org.lobobrowser.store.CacheManager;
import org.lobobrowser.ua.Parameter;
import org.lobobrowser.ua.ParameterInfo;
import org.lobobrowser.ua.ProgressType;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.UserAgent;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.ua.UserAgentContext.Request;
import org.lobobrowser.ua.UserAgentContext.RequestKind;
import org.lobobrowser.util.BoxedObject;
import org.lobobrowser.util.ID;
import org.lobobrowser.util.NameValuePair;
import org.lobobrowser.util.SimpleThreadPool;
import org.lobobrowser.util.SimpleThreadPoolTask;
import org.lobobrowser.util.Strings;
import org.lobobrowser.util.Urls;
import org.lobobrowser.util.io.Files;
import org.lobobrowser.util.io.IORoutines;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSink;

public final class RequestEngine {
  private static final int MAX_REDIRECT_COUNT = 30;
  private static final int HTTP_TEMP_REDIRECT = 307;
  private static final int HTTP_PERM_REDIRECT = 308;
  private static final Logger logger = Logger.getLogger(RequestEngine.class.getName());
  private static final boolean loggerInfo = logger.isLoggable(Level.INFO);

  private final SimpleThreadPool threadPool;
  private final Collection<RequestInfo> processingRequests = new HashSet<>();
  private final CookieStore cookieStore = CookieStore.getInstance();
  private final CacheSettings cacheSettings;
  private final BooleanSettings booleanSettings;
  private final ConnectionSettings connectionSettings;

  private RequestEngine() {
    // Use few threads to avoid excessive parallelism. Note that
    // downloads are not handled by this thread pool.
    this.threadPool = new SimpleThreadPool("RequestEngineThreadPool", 3, 5, 60 * 1000);

    // Security: Private fields that require privileged access to get
    // initialized.
    this.cacheSettings = CacheSettings.getInstance();
    this.connectionSettings = ConnectionSettings.getInstance();
    this.booleanSettings = BooleanSettings.getInstance();
  }

  private static final RequestEngine instance = new RequestEngine();

  public static RequestEngine getInstance() {
    return instance;
  }

  public String getCookie(final java.net.URL url) {
    return getCookie(this.cookieStore, url);
  }

  static String getCookie(final CookieStore store, final java.net.URL url) {
    if ((url == null) || !isHttpProtocol(url.getProtocol())) {
      return "";
    }
    final Collection<Cookie> cookies = store.getCookies(url.getProtocol(), url.getHost(), url.getPath(), false);
    final StringBuilder cookieText = new StringBuilder();
    boolean first = true;
    for (final Cookie cookie : cookies) {
      if (first) {
        first = false;
      } else {
        cookieText.append("; ");
      }
      cookieText.append(cookie.getName());
      cookieText.append('=');
      cookieText.append(cookie.getValue());
    }
    // Note: Return blank if there are no cookies, not null.
    return cookieText.toString();
  }

  public void setCookie(final URL url, final String cookieSpec) {
    setCookie(this.cookieStore, url, cookieSpec);
  }

  static void setCookie(final CookieStore store, final URL url, final String cookieSpec) {
    if ((url == null) || !isHttpProtocol(url.getProtocol()) || (cookieSpec == null)) {
      return;
    }
    try {
      store.saveCookie(url.toURI(), cookieSpec, false);
    } catch (final URISyntaxException e) {
      throw new RuntimeException(e);
    }
  }

  public void cancelAllRequests() {
    this.threadPool.cancelAll();
  }

  static boolean belongsToTopFrame(final RequestHandler handler, final org.lobobrowser.ua.NavigatorFrame topFrame) {
    if ((handler == null) || (topFrame == null)) {
      return false;
    }
    if (handler instanceof ClientletRequestHandler) {
      final org.lobobrowser.ua.NavigatorFrame handlerFrame = ((ClientletRequestHandler) handler).getFrame();
      if ((handlerFrame != null) && (handlerFrame.getTopFrame() == topFrame)) {
        return true;
      }
    }
    final UserAgentContext ctx = handler.getContext();
    if (ctx instanceof SilentUserAgentContextImpl) {
      final org.lobobrowser.ua.NavigatorFrame ctxFrame = ((SilentUserAgentContextImpl) ctx).getFrame();
      return (ctxFrame != null) && (ctxFrame.getTopFrame() == topFrame);
    }
    return false;
  }

  public void cancelRequestsForTopFrame(final org.lobobrowser.ua.NavigatorFrame topFrame) {
    if (topFrame == null) {
      return;
    }
    this.threadPool.cancelMatching(
        task -> (task instanceof RequestHandlerTask) && belongsToTopFrame(((RequestHandlerTask) task).handler, topFrame));
    final List<RequestInfo> handlersToCancel = new ArrayList<>();
    synchronized (this.processingRequests) {
      for (final RequestInfo rinfo : this.processingRequests) {
        if (belongsToTopFrame(rinfo.getRequestHandler(), topFrame)) {
          handlersToCancel.add(rinfo);
        }
      }
    }
    for (final RequestInfo rinfo : handlersToCancel) {
      rinfo.getRequestHandler().cancel();
      rinfo.abort();
    }
  }

  public void cancelRequest(final RequestHandler rhToDelete) {
    this.threadPool.cancel(new RequestHandlerTask(rhToDelete));
    this.cancelRequestIfRunning(rhToDelete);
  }

  public void cancelRequestIfRunning(final RequestHandler rhToDelete) {
    rhToDelete.cancel();
    final List<RequestInfo> handlersToCancel = new ArrayList<>();
    synchronized (this.processingRequests) {
      final Iterator<RequestInfo> ri = this.processingRequests.iterator();
      while (ri.hasNext()) {
        final RequestInfo rinfo = ri.next();
        if (matchesRequestHandler(rinfo.getRequestHandler(), rhToDelete)) {
          handlersToCancel.add(rinfo);
        }
      }
    }
    final Iterator<RequestInfo> ri2 = handlersToCancel.iterator();
    while (ri2.hasNext()) {
      final RequestInfo rinfo = ri2.next();
      rinfo.abort();
    }
  }

  private static boolean isRedirectResponseCode(final int responseCode) {
    return (responseCode == HttpURLConnection.HTTP_MOVED_PERM)
        || (responseCode == HttpURLConnection.HTTP_MOVED_TEMP)
        || (responseCode == HttpURLConnection.HTTP_SEE_OTHER)
        || (responseCode == HTTP_TEMP_REDIRECT)
        || (responseCode == HTTP_PERM_REDIRECT);
  }

  private static boolean isMethodPreservingRedirect(final int responseCode) {
    return (responseCode == HTTP_TEMP_REDIRECT) || (responseCode == HTTP_PERM_REDIRECT);
  }

  private static boolean shouldSendRequestBody(final RequestHandler rhandler) {
    return !(rhandler instanceof RedirectRequestHandler)
        || ((RedirectRequestHandler) rhandler).shouldPreserveRequestBody();
  }

  private static boolean matchesRequestHandler(RequestHandler candidate, final RequestHandler target) {
    while (candidate != null) {
      if (candidate == target) {
        return true;
      }
      if (candidate instanceof RedirectRequestHandler) {
        candidate = ((RedirectRequestHandler) candidate).getOriginalHandler();
      } else {
        break;
      }
    }
    return false;
  }

  private static void closeHttpResponseQuietly(final HttpURLConnection hconnection) {
    if (hconnection == null) {
      return;
    }
    if (hconnection instanceof OkHttpResponseConnection) {
      ((OkHttpResponseConnection) hconnection).closeResponseQuietly();
      return;
    }
    try {
      InputStream stream = hconnection.getErrorStream();
      if (stream == null) {
        stream = hconnection.getInputStream();
      }
      if (stream != null) {
        stream.close();
      }
    } catch (final IOException ignored) {
      // ignore
    }
  }

  public void scheduleRequest(final RequestHandler handler) {
    // Note: Important to create task with current access context if there's
    // a security manager.
    final SecurityManager sm = System.getSecurityManager();
    final AccessControlContext context = sm == null ? null : AccessController.getContext();
    this.threadPool.schedule(new RequestHandlerTask(handler, context));
  }

  private static final String NORMAL_FORM_ENCODING = "application/x-www-form-urlencoded";

  private static boolean isHttpProtocol(final String protocol) {
    return "http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol);
  }

  private byte[] buildFormEncodedBytes(final ParameterInfo pinfo, final String altPostData) throws IOException {
    final ByteArrayOutputStream bufOut = new ByteArrayOutputStream();
    if (pinfo != null) {
      final Parameter[] parameters = pinfo.getParameters();
      boolean firstParam = true;
      for (final Parameter parameter : parameters) {
        final String name = parameter.getName();
        final String encName = URLEncoder.encode(name, StandardCharsets.UTF_8);
        if (parameter.isText()) {
          if (firstParam) {
            firstParam = false;
          } else {
            bufOut.write((byte) '&');
          }
          final String valueStr = parameter.getTextValue();
          final String encValue = URLEncoder.encode(valueStr, StandardCharsets.UTF_8);
          bufOut.write(encName.getBytes(StandardCharsets.UTF_8));
          bufOut.write((byte) '=');
          bufOut.write(encValue.getBytes(StandardCharsets.UTF_8));
        } else {
          logger.warning("postData(): Ignoring non-textual parameter " + name + " for POST with encoding " + NORMAL_FORM_ENCODING + ".");
        }
      }
    } else if (altPostData != null) {
      // No pinfo provided - check alternative POST data
      bufOut.write(altPostData.getBytes(StandardCharsets.UTF_8));
    }
    // Do not add a line break to post content. Some servers can be picky about that.
    return bufOut.toByteArray();
  }

  private static void writeMultipartData(final OutputStream mfstream, final String boundary, final ParameterInfo pinfo, final String encoding)
      throws IOException {
    final MultipartFormDataWriter writer = new MultipartFormDataWriter(mfstream, boundary);
    try {
      if (pinfo != null) {
        final Parameter[] parameters = pinfo.getParameters();
        for (final Parameter parameter : parameters) {
          final String name = parameter.getName();
          if (parameter.isText()) {
            writer.writeText(name, parameter.getTextValue(), "UTF-8");
          } else if (parameter.isFile()) {
            final File file = parameter.getFileValue();
            try (final FileInputStream in = new FileInputStream(file)) {
              final BufferedInputStream bin = new BufferedInputStream(in, 8192);
              writer.writeFileData(name, file.getName(), Files.getContentType(file), bin);
            }
          } else {
            logger.warning("postData(): Skipping parameter " + name + " of unknown type for POST with encoding " + encoding + ".");
          }
        }
      }
    } finally {
      writer.send();
    }
  }

  private RequestBody createPostRequestBody(final ParameterInfo pinfo, final String altPostData) throws IOException {
    if ((pinfo == null) && (altPostData == null)) {
      logger.info("POST has no parameter information");
      return RequestBody.create(new byte[0], null);
    }
    final boolean chunked = this.booleanSettings.isHttpUseChunkedEncodingPOST();
    final String encoding = pinfo != null ? pinfo.getEncoding() : NORMAL_FORM_ENCODING;
    if ((encoding == null) || NORMAL_FORM_ENCODING.equalsIgnoreCase(encoding)) {
      final byte[] postContent = buildFormEncodedBytes(pinfo, altPostData);
      logInfo("postData(): Will post: " + new String(postContent, StandardCharsets.UTF_8));
      final MediaType mediaType = MediaType.parse(NORMAL_FORM_ENCODING);
      if (chunked) {
        return new RequestBody() {
          @Override
          public MediaType contentType() {
            return mediaType;
          }

          @Override
          public long contentLength() {
            return -1L;
          }

          @Override
          public void writeTo(final BufferedSink sink) throws IOException {
            sink.write(postContent);
          }
        };
      }
      return RequestBody.create(postContent, mediaType);
    } else if ("multipart/form-data".equalsIgnoreCase(encoding)) {
      final long id = ID.generateLong();
      final String boundary = "----------------" + id;
      final MediaType mediaType = MediaType.parse(encoding + "; boundary=" + boundary);
      if (chunked) {
        return new RequestBody() {
          @Override
          public MediaType contentType() {
            return mediaType;
          }

          @Override
          public long contentLength() {
            return -1L;
          }

          @Override
          public void writeTo(final BufferedSink sink) throws IOException {
            writeMultipartData(sink.outputStream(), boundary, pinfo, encoding);
            sink.flush();
          }
        };
      }
      final ByteArrayOutputStream bufOut = new ByteArrayOutputStream();
      writeMultipartData(bufOut, boundary, pinfo, encoding);
      return RequestBody.create(bufOut.toByteArray(), mediaType);
    } else {
      throw new IllegalArgumentException("Unknown encoding: " + encoding);
    }
  }

  private void postData(final URLConnection connection, final ParameterInfo pinfo, final String altPostData) throws IOException {
    final BooleanSettings boolSettings = this.booleanSettings;
    final String encoding = pinfo != null ? pinfo.getEncoding() : NORMAL_FORM_ENCODING;
    if ((encoding == null) || NORMAL_FORM_ENCODING.equalsIgnoreCase(encoding)) {
      final ByteArrayOutputStream bufOut = new ByteArrayOutputStream();
      if (pinfo != null) {
        final Parameter[] parameters = pinfo.getParameters();
        boolean firstParam = true;
        for (final Parameter parameter : parameters) {
          final String name = parameter.getName();
          final String encName = URLEncoder.encode(name, StandardCharsets.UTF_8);
          if (parameter.isText()) {
            if (firstParam) {
              firstParam = false;
            } else {
              bufOut.write((byte) '&');
            }
            final String valueStr = parameter.getTextValue();
            final String encValue = URLEncoder.encode(valueStr, StandardCharsets.UTF_8);
            bufOut.write(encName.getBytes("UTF-8"));
            bufOut.write((byte) '=');
            bufOut.write(encValue.getBytes("UTF-8"));
          } else {
            logger.warning("postData(): Ignoring non-textual parameter " + name + " for POST with encoding " + encoding + ".");
          }
        }
      } else {
        // No pinfo provided - check alternative POST data
        if (altPostData != null) {
          bufOut.write(altPostData.getBytes("UTF-8"));
        }
      }
      // Do not add a line break to post content. Some servers
      // can be picky about that (namely, java.net).
      final byte[] postContent = bufOut.toByteArray();
      logInfo("postData(): Will post: " + new String(postContent));
      if (connection instanceof HttpURLConnection) {
        if (boolSettings.isHttpUseChunkedEncodingPOST()) {
          ((HttpURLConnection) connection).setChunkedStreamingMode(8192);
        } else {
          ((HttpURLConnection) connection).setFixedLengthStreamingMode(postContent.length);
        }
      }
      connection.setRequestProperty("Content-Type", NORMAL_FORM_ENCODING);
      // connection.setRequestProperty("Content-Length",
      // String.valueOf(postContent.length));
      try (final OutputStream postOut = connection.getOutputStream()) {
        postOut.write(postContent);
        postOut.flush();
      }
    } else if ("multipart/form-data".equalsIgnoreCase(encoding)) {
      final long id = ID.generateLong();
      final String boundary = "----------------" + id;
      final boolean chunked = boolSettings.isHttpUseChunkedEncodingPOST();
      OutputStream mfstream;
      if (chunked) {
        mfstream = connection.getOutputStream();
      } else {
        mfstream = new ByteArrayOutputStream();
      }
      final MultipartFormDataWriter writer = new MultipartFormDataWriter(mfstream, boundary);
      try {
        if (pinfo != null) {
          final Parameter[] parameters = pinfo.getParameters();
          for (final Parameter parameter : parameters) {
            final String name = parameter.getName();
            if (parameter.isText()) {
              writer.writeText(name, parameter.getTextValue(), "UTF-8");
            } else if (parameter.isFile()) {
              final File file = parameter.getFileValue();
              try (
                final FileInputStream in = new FileInputStream(parameter.getFileValue())) {
                final BufferedInputStream bin = new BufferedInputStream(in, 8192);
                writer.writeFileData(name, file.getName(), Files.getContentType(file), bin);
              }
            } else {
              logger.warning("postData(): Skipping parameter " + name + " of unknown type for POST with encoding " + encoding + ".");
            }
          }
        }
      } finally {
        try {
          writer.send();
        } finally {
          if (chunked) {
            mfstream.close();
          }
        }
      }
      connection.addRequestProperty("Content-Type", encoding + "; boundary=" + boundary);
      if (chunked) {
        if (connection instanceof HttpURLConnection) {
          ((HttpURLConnection) connection).setChunkedStreamingMode(8192);
        }
      } else {
        final byte[] content = ((ByteArrayOutputStream) mfstream).toByteArray();
        if (connection instanceof HttpURLConnection) {
          ((HttpURLConnection) connection).setFixedLengthStreamingMode(content.length);
        }
        try (final OutputStream out = connection.getOutputStream()) {
          out.write(content);
        }
      }
    } else {
      throw new IllegalArgumentException("Unknown encoding: " + encoding);
    }
  }

  private static String completeGetUrl(final String baseURL, final ParameterInfo pinfo, final String ref) {
    String newNoRefURL;
    final Parameter[] parameters = pinfo.getParameters();
    if ((parameters != null) && (parameters.length > 0)) {
      final StringBuffer sb = new StringBuffer(baseURL);
      final int qmIdx = baseURL.indexOf('?');
      char separator = qmIdx == -1 ? '?' : '&';
      for (final Parameter parameter : parameters) {
        if (parameter.isText()) {
          sb.append(separator);
          sb.append(parameter.getName());
          sb.append('=');
          final String paramText = parameter.getTextValue();
          sb.append(URLEncoder.encode(paramText, StandardCharsets.UTF_8));
          separator = '&';
        } else {
          logger.warning("completeGetUrl(): Skipping non-textual parameter " + parameter.getName() + " in GET request.");
        }
      }
      newNoRefURL = sb.toString();
    } else {
      newNoRefURL = baseURL;
    }
    if ((ref != null) && (ref.length() != 0)) {
      return newNoRefURL + "#" + ref;
    } else {
      return newNoRefURL;
    }
  }

  // Brotli is only advertised for secure requests, mirroring other browsers.
  static String getAcceptEncoding(final URL url) {
    return "https".equalsIgnoreCase(url.getProtocol()) ? "gzip, deflate, br" : "gzip, deflate";
  }

  private static void addRequestProperties(final URLConnection connection, final ClientletRequest request, final CacheInfo cacheInfo,
      final String requestMethod,
      final URL lastRequestURL, final RequestHandler rhandler) throws ProtocolException {
    final UserAgent userAgent = request.getUserAgent();
    final String userAgentString = userAgent != null ? userAgent.getUserAgentString() : null;
    if (userAgentString != null) {
      connection.addRequestProperty("User-Agent", userAgentString);
    }
    connection.addRequestProperty("Accept-Encoding", getAcceptEncoding(connection.getURL()));

    // The following two headers are for GH #174
    connection.addRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
    connection.addRequestProperty("Accept-Language", "en-US,en;q=0.5");

    // TODO: Harshad: Commenting out X-Java-Version. Check if required.
    // connection.addRequestProperty("X-Java-Version", userAgent.getJavaVersion());

    // TODO: Commenting out X-Session-ID. Needs to be privately generated
    // or available with the right permissions only. Extensions should not
    // have access to the private field. This is not doable if extensions
    // should have a permission to open up access to any member.
    //
    // connection.addRequestProperty("X-Session-ID",
    // userAgent.getSessionID(connection.getURL()));
    final String referrer = request.getReferrer();
    if (referrer != null) {
      if (rhandler.getContext().isRequestPermitted(new Request(request.getRequestURL(), RequestKind.Referrer))) {
        connection.addRequestProperty("Referer", referrer);
      }
    }
    if (cacheInfo != null) {
      final String date = cacheInfo.getDateAsText();
      if (date != null) {
        connection.addRequestProperty("If-Modified-Since", date);
      }
    }
    if (connection instanceof HttpURLConnection) {
      final HttpURLConnection hconnection = (HttpURLConnection) connection;
      hconnection.setRequestMethod(requestMethod);
    }
    final Header[] headers = request.getExtraHeaders();
    if (headers != null) {
      for (final Header header : headers) {
        final String headerName = header.getName();
        if (headerName.startsWith("X-")) {
          connection.addRequestProperty(headerName, header.getValue());
        } else {
          logger.warning("run(): Ignoring request header: " + headerName);
        }
      }
    }
  }

  private static CacheInfo getCacheInfo(final RequestHandler rhandler, final URL url, final boolean isGet) throws Exception {
    final RequestType requestType = rhandler.getRequestType();

    if (isGet && isOKToRetrieveFromCache(requestType)) {
      return AccessController.doPrivileged(new PrivilegedAction<CacheInfo>() {
        // Reason: Caller in context may not have privilege to access
        // the local file system, yet it's necessary to be able to load
        // a cache file.
        public CacheInfo run() {
          byte[] persistentContent = null;
          final CacheManager cm = CacheManager.getInstance();
          final MemoryCacheEntry entry = (MemoryCacheEntry) cm.getTransient(url);
          if (entry == null) {
            if (!"file".equalsIgnoreCase(url.getProtocol()) || !Strings.isBlank(url.getHost())) {
              try {
                persistentContent = CacheManager.getPersistent(url, false);
              } catch (final java.io.IOException ioe) {
                logger.log(Level.WARNING, "getCacheInfo(): Unable to load cache file.", ioe);
              }
            }
          }
          if ((persistentContent == null) && (entry == null)) {
            return null;
          }
          final CacheInfo cinfo = new CacheInfo(entry, persistentContent, url);
          return cinfo;
        }
      });
    } else {
      return null;
    }
  }

  private static void cache(final RequestHandler rhandler, final java.net.URL url, final URLConnection connection, final byte[] content,
      final java.io.Serializable altPersistentObject, final Object altObject, final int approxAltObjectSize) {
    AccessController.doPrivileged(new PrivilegedAction<Object>() {
      // Reason: Caller might not have permission to access the
      // file system. Yet, caching should be allowed.
      public Object run() {
        try {
          final long currentTime = System.currentTimeMillis();
          logInfo("cache(): url=" + url + ",content.length=" + content.length + ",currentTime=" + currentTime);
          final Long expiration = Urls.getExpiration(connection, currentTime);
          if ((expiration != null) && (expiration > 0)) {
            storeCacheEntry(url, connection, content, altPersistentObject, altObject, approxAltObjectSize, currentTime, expiration);
          }
        } catch (final Exception err) {
          logger.log(Level.WARNING, "cache()", err);
        }
        return null;
      }

    });
  }

  private static void storeCacheEntry(final java.net.URL url, final URLConnection connection, final byte[] content,
      final java.io.Serializable altPersistentObject, final Object altObject, final int approxAltObjectSize, final long currentTime,
      final Long expiration) throws UnsupportedEncodingException, IOException {
    int actualApproxObjectSize = 0;
    if (altObject != null) {
      if (approxAltObjectSize < content.length) {
        actualApproxObjectSize = content.length;
      } else {
        actualApproxObjectSize = approxAltObjectSize;
      }
    }
    final List<NameValuePair> headers = Urls.getHeaders(connection);
    final List<NameValuePair> cachedHeaders = new ArrayList<>(headers.size() + 1);
    for (final NameValuePair pair : headers) {
      if ("content-encoding".equalsIgnoreCase(pair.name) || "content-length".equalsIgnoreCase(pair.name)) {
        continue;
      }
      cachedHeaders.add(pair);
    }
    cachedHeaders.add(new NameValuePair("Content-Length", String.valueOf(content.length)));
    final MemoryCacheEntry memEntry = new MemoryCacheEntry(content, cachedHeaders, expiration, altObject, actualApproxObjectSize);
    final int approxMemEntrySize = content.length + (altObject == null ? 0 : approxAltObjectSize);
    final CacheManager cm = CacheManager.getInstance();
    cm.putTransient(url, memEntry, approxMemEntrySize);
    try (
      final ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      boolean hadDate = false;
      for (int counter = 0; true; counter++) {
        final String headerKey = connection.getHeaderFieldKey(counter);
        if (headerKey != null) {
          if (!hadDate && "date".equalsIgnoreCase(headerKey)) {
            hadDate = true;
          }
        }
        final String headerValue = connection.getHeaderField(counter);
        if (headerValue == null) {
          break;
        }
        if (CacheInfo.HEADER_REQUEST_TIME.equalsIgnoreCase(headerKey)) {
          continue;
        }

        // Fix #142: When stored in cache, decoding of input stream has been already done.  Hence, don't store the content-encoding header
        // TODO: Evaluate the trade-offs of storing the original response with compression. Will save disk-space but increase read-back time.
        if ("content-encoding".equalsIgnoreCase(headerKey) || "content-length".equalsIgnoreCase(headerKey)) {
          continue;
        }

        final String headerPrefix = (headerKey == null) || (headerKey.length() == 0) ? "" : headerKey + ": ";
        final byte[] headerBytes = (headerPrefix + headerValue + "\r\n").getBytes("ISO-8859-1");
        out.write(headerBytes);
      }
      if (!hadDate) {
        final String currentDate = Urls.PATTERN_RFC1123.format(new java.util.Date());
        final byte[] headerBytes = ("Date: " + currentDate + "\r\n").getBytes("ISO-8859-1");
        out.write(headerBytes);
      }
      final byte[] contentLengthHeaderBytes = ("Content-Length: " + content.length + "\r\n").getBytes("ISO-8859-1");
      out.write(contentLengthHeaderBytes);
      final byte[] rtHeaderBytes = (CacheInfo.HEADER_REQUEST_TIME + ": " + currentTime + "\r\n").getBytes("ISO-8859-1");
      out.write(rtHeaderBytes);
      out.write(IORoutines.LINE_BREAK_BYTES);
      out.write(content);
      try {
        CacheManager.putPersistent(url, out.toByteArray(), false);
      } catch (final IOException err) {
        logger.log(Level.WARNING, "cache(): Unable to cache response content.", err);
      }
    }
    if (altPersistentObject != null) {
      try {
        final ByteArrayOutputStream fileOut = new ByteArrayOutputStream();
        // No need to buffer - Java API already does.
        final ObjectOutputStream objOut = new ObjectOutputStream(fileOut);
        objOut.writeObject(altPersistentObject);
        objOut.flush();
        final byte[] byteArray = fileOut.toByteArray();
        if (byteArray.length == 0) {
          logger
              .log(Level.WARNING, "cache(): Serialized content has zero bytes for persistent object " + altPersistentObject + ".");
        }
        CacheManager.putPersistent(url, byteArray, true);
      } catch (final Exception err) {
        logger.log(Level.WARNING, "cache(): Unable to write persistent cached object.", err);
      }
    }
  }

  private static boolean mayBeCached(final HttpURLConnection connection) {
    final String cacheControl = connection.getHeaderField("Cache-Control");
    if (cacheControl != null) {
      final StringTokenizer tok = new StringTokenizer(cacheControl, ",");
      while (tok.hasMoreTokens()) {
        final String token = tok.nextToken().trim();
        if ("no-cache".equalsIgnoreCase(token)) {
          return false;
        }
      }
    }
    return true;
  }

  private static void printRequestHeaders(final URLConnection connection) {
    final var headers = connection.getRequestProperties();
    final StringBuffer buffer = new StringBuffer();
    for (final var entry : headers.entrySet()) {
      buffer.append(entry.getKey() + ": " + entry.getValue());
      buffer.append(System.getProperty("line.separator"));
    }
    logger.info("printRequestHeaders(): Request headers for URI=[" + connection.getURL() + "]\r\n" + buffer.toString());
  }

  public void inlineRequest(final RequestHandler rhandler) {
    // Security checked by low-level APIs in this case.
    this.processHandler(rhandler, 0, false);
  }

  public byte[] loadBytes(final String urlOrPath, final UserAgentContext uaContext) throws Exception {
    return this.loadBytes(DomainValidation.guessURL(urlOrPath), uaContext, null);
  }

  public byte[] loadBytes(final String urlOrPath, final UserAgentContext uaContext, final AddressSpace initiatorSpace) throws Exception {
    return this.loadBytes(DomainValidation.guessURL(urlOrPath), uaContext, initiatorSpace);
  }

  private byte[] loadBytes(final @NonNull URL url, final UserAgentContext uaContext, final AddressSpace initiatorSpace) throws Exception {
    final BoxedObject boxed = new BoxedObject();
    final AtomicReference<Throwable> failure = new AtomicReference<>();
    this.inlineRequest(new SimpleRequestHandler(url, RequestType.ELEMENT, uaContext) {
      @Override
      public Optional<AddressSpace> getInitiatorAddressSpace() {
        return initiatorSpace != null ? Optional.of(initiatorSpace) : super.getInitiatorAddressSpace();
      }

      @Override
      public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType)
          throws ClientletException {
        failure.set(exception);
        return true;
      }

      public void processResponse(final ClientletResponse response, Consumer<Boolean> consumer) throws ClientletException, IOException {
        final byte[] bytes;
        try (final InputStream in = response.getInputStream()) {
          bytes = org.lobobrowser.util.io.IORoutines.load(in, 4096);
        }
        boxed.setObject(bytes);
        consumer.accept(true);
      }
    });
    final Throwable err = failure.get();
    if (err != null) {
      if (err instanceof ClientletException) {
        throw (ClientletException) err;
      }
      throw new ClientletException(err);
    }
    return (byte[]) boxed.getObject();
  }

  /*
  public AsyncResult<byte[]> loadBytesAsync(final String urlOrPath, final UserAgentContext uaContext) throws java.net.MalformedURLException {
    return this.loadBytesAsync(Urls.guessURL(urlOrPath), uaContext);
  }

  public AsyncResult<byte[]> loadBytesAsync(final URL url, final UserAgentContext uaContext) {
    final AsyncResultImpl<byte[]> asyncResult = new AsyncResultImpl<>();
    this.scheduleRequest(new SimpleRequestHandler(url, RequestType.ELEMENT, uaContext) {
      @Override
      public boolean handleException(final ClientletResponse response, final Throwable exception, final RequestType requestType) throws ClientletException {
        asyncResult.setException(exception);
        return true;
      }

      public void processResponse(final ClientletResponse response) throws ClientletException, IOException {
        final byte[] bytes = org.lobobrowser.util.io.IORoutines.load(response.getInputStream(), 4096);
        asyncResult.setResult(bytes);
      }
    });
    return asyncResult;
  } */

  /**
   * Whether possibly cached request should always be revalidated, i.e. any
   * expiration information is ignored.
   */
  private static boolean shouldRevalidateAlways(final URL connectionUrl, final RequestType requestType) {
    return requestType == RequestType.ADDRESS_BAR;
  }

  /**
   * Whether the request type should always be obtained from cache if it is
   * there.
   */
  private static boolean doesNotExpire(final RequestType requestType) {
    return requestType == RequestType.HISTORY;
  }

  private static ExtensionManager getSafeExtensionManager() {
    return AccessController.doPrivileged(new PrivilegedAction<ExtensionManager>() {
      public ExtensionManager run() {
        return ExtensionManager.getInstance();
      }
    });
  }

  private URLConnection getCachedURLConnection(final URL connectionUrl, final RequestHandler rhandler, final CacheInfo cacheInfo) {
    if (cacheInfo == null) {
      return null;
    }
    final RequestType requestType = rhandler.getRequestType();
    if (doesNotExpire(requestType)) {
      if (loggerInfo) {
        if (cacheInfo.hasTransientEntry()) {
          logger.info("getURLConnection(): FROM-RAM: " + connectionUrl + ".");
        } else {
          logger.info("getURLConnection(): FROM-FILE: " + connectionUrl + ".");
        }
      }
      return cacheInfo.getURLConnection();
    } else if (!shouldRevalidateAlways(connectionUrl, requestType)) {
      Long expires = cacheInfo.getExpires();
      if (expires == null) {
        final int defaultOffset = this.cacheSettings.getDefaultCacheExpirationOffset();
        expires = cacheInfo.getExpiresGivenOffset(defaultOffset);
        if (loggerInfo) {
          final java.util.Date expiresDate = expires == null ? null : new Date(expires);
          logger.info("getURLConnection(): Used default offset for " + connectionUrl + ": expires=" + expiresDate);
        }
      }
      if (expires != null) {
        if (expires.longValue() > System.currentTimeMillis()) {
          if (loggerInfo) {
            final long secondsToExpiration = (expires.longValue() - System.currentTimeMillis()) / 1000;
            if (cacheInfo.hasTransientEntry()) {
              logger.info("getURLConnection(): FROM-RAM: " + connectionUrl + ". Expires in " + secondsToExpiration + " seconds.");
            } else {
              logger.info("getURLConnection(): FROM-FILE: " + connectionUrl + ". Expires in " + secondsToExpiration + " seconds.");
            }
          }
          return cacheInfo.getURLConnection();
        } else {
          if (loggerInfo) {
            logger.info("getURLConnection(): EXPIRED: " + connectionUrl + ". Expired on " + new Date(expires) + ".");
          }
        }
      }
      // If the document has expired, the cache may still
      // be used, but only after validation.
    }
    return null;
  }

  private static boolean isConstrainedAddressSpace(final AddressSpace space) {
    return (space == AddressSpace.PUBLIC) || (space == AddressSpace.PRIVATE);
  }

  private okhttp3.Request buildOkHttpRequest(final URL connectionUrl, final ClientletRequest request, final CacheInfo cacheInfo,
      final String requestMethod, final RequestHandler rhandler, final Optional<AddressSpace> initiatorSpaceOpt,
      final OkHttpClientManager.ResolvedAddressHolder resolvedAddressHolder) throws IOException {
    final boolean isPost = "POST".equalsIgnoreCase(requestMethod);
    final List<NameValuePair> reqHeaders = new ArrayList<>();
    final UserAgent userAgent = request.getUserAgent();
    final String userAgentString = userAgent != null ? userAgent.getUserAgentString() : null;
    if (userAgentString != null) {
      reqHeaders.add(new NameValuePair("User-Agent", userAgentString));
    }
    // Explicitly set Accept-Encoding so OkHttp does not transparently decompress,
    // keeping ClientletResponseImpl / IORoutines.getDecodedStream (gzip, deflate, br) intact.
    reqHeaders.add(new NameValuePair("Accept-Encoding", getAcceptEncoding(connectionUrl)));
    // The following two headers are for GH #174
    reqHeaders.add(new NameValuePair("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"));
    reqHeaders.add(new NameValuePair("Accept-Language", "en-US,en;q=0.5"));

    final String referrer = request.getReferrer();
    if (referrer != null) {
      if (rhandler.getContext().isRequestPermitted(new Request(request.getRequestURL(), RequestKind.Referrer))) {
        reqHeaders.add(new NameValuePair("Referer", referrer));
      }
    }
    if (cacheInfo != null) {
      final String date = cacheInfo.getDateAsText();
      if (date != null) {
        reqHeaders.add(new NameValuePair("If-Modified-Since", date));
      }
    }
    final Header[] headers = request.getExtraHeaders();
    if (headers != null) {
      for (final Header header : headers) {
        final String headerName = header.getName();
        if (headerName.startsWith("X-")) {
          reqHeaders.add(new NameValuePair(headerName, header.getValue()));
        } else {
          logger.warning("run(): Ignoring request header: " + headerName);
        }
      }
    }
    rhandler.getRequestedHeaders()
        .ifPresent(requestedHeaders -> requestedHeaders.forEach((k, v) -> reqHeaders.add(new NameValuePair(k, v))));
    addCookiesToHeaders(connectionUrl, reqHeaders, rhandler);

    String method = requestMethod;
    final ExtensionManager extManager = getSafeExtensionManager();
    if (extManager.hasConnectionProcessors()) {
      final PreConnectionShim shim = new PreConnectionShim(connectionUrl, method, reqHeaders);
      final URLConnection processed = extManager.dispatchPreConnection(shim);
      if (processed == shim) {
        method = shim.getRequestMethod();
        reqHeaders.clear();
        reqHeaders.addAll(shim.toNameValuePairs());
      } else if (processed != null) {
        reqHeaders.clear();
        for (final var entry : processed.getRequestProperties().entrySet()) {
          if (entry.getKey() != null) {
            for (final String value : entry.getValue()) {
              reqHeaders.add(new NameValuePair(entry.getKey(), value));
            }
          }
        }
      }
    }

    final okhttp3.Request.Builder reqBuilder = new okhttp3.Request.Builder().url(connectionUrl);
    reqBuilder.tag(OkHttpClientManager.ResolvedAddressHolder.class, resolvedAddressHolder);
    if (initiatorSpaceOpt.map(RequestEngine::isConstrainedAddressSpace).orElse(false)) {
      reqBuilder.tag(OkHttpClientManager.ConstrainedAddressSpace.class,
          new OkHttpClientManager.ConstrainedAddressSpace(initiatorSpaceOpt.get(), connectionUrl));
    }
    boolean hasUserAgentHeader = false;
    for (final NameValuePair pair : reqHeaders) {
      if ("User-Agent".equalsIgnoreCase(pair.name)) {
        hasUserAgentHeader = true;
      }
      reqBuilder.addHeader(pair.name, pair.value);
    }
    if (!hasUserAgentHeader) {
      reqBuilder.tag(OkHttpClientManager.OmitUserAgentTag.class, OkHttpClientManager.OmitUserAgentTag.INSTANCE);
    }
    if (logger.isLoggable(Level.FINE)) {
      final StringBuilder buffer = new StringBuilder();
      for (final NameValuePair pair : reqHeaders) {
        buffer.append(pair.name).append(": ").append(pair.value).append(System.lineSeparator());
      }
      logger.info("printRequestHeaders(): Request headers for URI=[" + connectionUrl + "]\r\n" + buffer);
    }

    final boolean sendBody = shouldSendRequestBody(rhandler);
    final RequestBody body;
    if (isPost || "PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method)) {
      final ParameterInfo pinfo = sendBody ? request.getParameterInfo() : null;
      final String altPostData = sendBody ? request.getAltPostData() : null;
      body = createPostRequestBody(pinfo, altPostData);
    } else if ("DELETE".equalsIgnoreCase(method)) {
      final ParameterInfo pinfo = sendBody ? request.getParameterInfo() : null;
      final String altPostData = sendBody ? request.getAltPostData() : null;
      body = ((pinfo != null) || (altPostData != null)) ? createPostRequestBody(pinfo, altPostData) : null;
    } else {
      body = null;
    }
    reqBuilder.method(method, body);
    return reqBuilder.build();
  }

  private OkHttpClient buildPerRequestClient(final URL connectionUrl, final String protocol, final RequestHandler rhandler,
      final Optional<AddressSpace> initiatorSpaceOpt) {
    final OkHttpClient baseClient = rhandler.getNetworkContext()
        .map(NetworkContext::getClient)
        .orElseGet(OkHttpClientManager::getClient);
    final boolean constrained = initiatorSpaceOpt.map(RequestEngine::isConstrainedAddressSpace).orElse(false);
    final String host = connectionUrl.getHost();
    final Proxy proxy = ((host != null) && !host.isEmpty()) ? this.connectionSettings.getProxy(host, !constrained) : Proxy.NO_PROXY;
    final boolean needsProxyOverride = !Objects.equals(proxy, baseClient.proxy());
    final HostnameVerifier hv = "https".equalsIgnoreCase(protocol) ? rhandler.getHostnameVerifier() : null;
    final boolean needsVerifierOverride = (hv != null) && !hv.equals(baseClient.hostnameVerifier());
    final int connectTimeoutMillis = (int) TimeUnit.SECONDS.toMillis(OkHttpClientManager.DEFAULT_CONNECT_TIMEOUT_SECONDS);
    final int readTimeoutMillis = (int) TimeUnit.SECONDS.toMillis(OkHttpClientManager.DEFAULT_READ_TIMEOUT_SECONDS);
    final boolean needsTimeoutOverride = (baseClient.connectTimeoutMillis() != connectTimeoutMillis)
        || (baseClient.readTimeoutMillis() != readTimeoutMillis);
    final boolean needsDnsOverride = constrained;
    if (!needsProxyOverride && !needsVerifierOverride && !needsTimeoutOverride && !needsDnsOverride) {
      return baseClient;
    }
    final OkHttpClient.Builder builder = baseClient.newBuilder();
    if (needsTimeoutOverride) {
      builder.connectTimeout(OkHttpClientManager.DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
          .readTimeout(OkHttpClientManager.DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
    if (needsProxyOverride) {
      builder.proxy(proxy);
    }
    if (needsVerifierOverride) {
      builder.hostnameVerifier(hv);
    }
    if (needsDnsOverride) {
      builder.dns(new AddressSpaceValidatingDns(initiatorSpaceOpt.get(), baseClient.dns(), connectionUrl));
    }
    return builder.build();
  }

  private static RequestHandler unwrapRedirectHandler(final RequestHandler handler) {
    RequestHandler current = handler;
    while (current instanceof RedirectRequestHandler) {
      current = ((RedirectRequestHandler) current).getOriginalHandler();
    }
    return current;
  }

  private URLConnection getNonHttpURLConnection(final URL connectionUrl, final ClientletRequest request, final String protocol,
      final String method, final RequestHandler rhandler, final CacheInfo cacheInfo) throws IOException {
    final boolean isPost = "POST".equalsIgnoreCase(method);
    final String host = connectionUrl.getHost();
    final boolean isResURL = "res".equalsIgnoreCase(protocol);
    URLConnection connection;
    if (isResURL || (host == null) || (host.length() == 0)) {
      connection = connectionUrl.openConnection();
    } else {
      final Proxy proxy = this.connectionSettings.getProxy(host);
      if (proxy == Proxy.NO_PROXY) {
        // Workaround for JRE 1.5.0.
        connection = connectionUrl.openConnection();
      } else {
        connection = connectionUrl.openConnection(proxy);
      }
    }
    try {
      if (connection instanceof HttpsURLConnection) {
        ((HttpsURLConnection) connection).setHostnameVerifier(rhandler.getHostnameVerifier());
      }
      if (isPost) {
        connection.setDoOutput(true);
      }
      connection.setUseCaches(false);
      if (connection instanceof HttpURLConnection) {
        final HttpURLConnection hconnection = (HttpURLConnection) connection;
        hconnection.setConnectTimeout(60000);
        hconnection.setReadTimeout(90000);
      }
      addRequestProperties(connection, request, cacheInfo, method, connectionUrl, rhandler);
      addRequestedHeadersToRequest(connection, rhandler);
      addCookiesToRequest(connection, rhandler);
      connection = getSafeExtensionManager().dispatchPreConnection(connection);
      if (logger.isLoggable(Level.FINE)) {
        printRequestHeaders(connection);
      }
      if (isPost) {
        final boolean sendBody = shouldSendRequestBody(rhandler);
        final ParameterInfo pinfo = sendBody ? request.getParameterInfo() : null;
        final String altPostData = sendBody ? request.getAltPostData() : null;
        if ((pinfo == null) && (altPostData == null)) {
          logger.info("POST has no parameter information");
        } else {
          this.postData(connection, pinfo, altPostData);
        }
      }
      return connection;
    } catch (final IOException | RuntimeException err) {
      if (connection instanceof HttpURLConnection) {
        ((HttpURLConnection) connection).disconnect();
      }
      throw err;
    }
  }

  private static boolean isOKToRetrieveFromCache(final RequestType requestType) {
    return (requestType != RequestType.SOFT_RELOAD) && (requestType !=
        RequestType.HARD_RELOAD) && (requestType != RequestType.DOWNLOAD);

  }

  private static void logInfo(final String msg) {
    if (loggerInfo) {
      logger.info(msg);
    }
  }

  private static void logInfo(final String msg, final Throwable cce) {
    if (loggerInfo) {
      logger.log(Level.INFO, msg, cce);
    }
  }

  @SuppressWarnings("unused")
  private static void dumpRequestInfo(final URLConnection connection) {
    if (PlatformInit.getInstance().debugOn) {
      System.out.println("URL: " + connection.getURL());
      System.out.println("  Request Headers: ");
      connection.getRequestProperties().forEach((key, value) -> System.out.println("    " + key + " : " + value));
    }
  }

  private static void dumpResponseInfo(final URLConnection connection) {
    if (PlatformInit.getInstance().debugOn) {
      System.out.println("URL: " + connection.getURL());
      System.out.println("  Response Headers: ");
      connection.getHeaderFields().forEach((key, value) -> System.out.println("    " + key + " : " + value));
    }
  }

  private void processHandler(final RequestHandler rhandler, final int recursionLevel, final boolean trackRequestInfo) {
    // Method must be private.
    final @NonNull URL baseURL = rhandler.getLatestRequestURL();
    @NonNull URL requestURL = baseURL;
    RequestInfo rinfo = null;
    ClientletResponseImpl response = null;
    final String method = rhandler.getLatestRequestMethod().toUpperCase();
    final boolean isPost = "POST".equalsIgnoreCase(method);
    try {
      final ClientletRequest request = rhandler.getRequest();
      // TODO: Hack: instanceof below
      final ParameterInfo pinfo = rhandler instanceof RedirectRequestHandler ? null : request.getParameterInfo();
      final boolean isGet = "GET".equals(method);
      final @NonNull URL url = makeCompleteURL(baseURL, pinfo, isGet);
      requestURL = url;
      final String protocol = url.getProtocol();
      final URL connectionUrl = makeConnectionURL(url, protocol);
      final Optional<AddressSpace> initiatorSpaceOpt = rhandler.getInitiatorAddressSpace();
      if (initiatorSpaceOpt.isPresent()) {
        final AddressSpace initiatorSpace = initiatorSpaceOpt.get();
        if (rhandler.getRequestKind().isPresent()) {
          if (!LocalAccessPolicy.isSubresourceAllowed(initiatorSpace, url)) {
            throw new LocalAccessBlockedException(url, initiatorSpace, AddressSpace.classifyUrl(url));
          }
        } else if (isConstrainedAddressSpace(initiatorSpace)) {
          final AddressSpace targetSpace = AddressSpace.classifyUrl(url);
          if (targetSpace.isMoreLocalThan(initiatorSpace)) {
            throw new LocalAccessBlockedException(url, initiatorSpace, targetSpace);
          }
        }
      }
      final CacheInfo cacheInfo = getCacheInfo(rhandler, connectionUrl, isGet);
      try {
        URLConnection connection = getCachedURLConnection(connectionUrl, rhandler, cacheInfo);
        boolean isContentCached = (cacheInfo != null) && (connection != null) && cacheInfo.isCacheConnection(connection);
        final boolean useOkHttp = !isContentCached && isHttpProtocol(protocol);

        Call okCall = null;
        final OkHttpClientManager.ResolvedAddressHolder resolvedAddressHolder = useOkHttp
            ? new OkHttpClientManager.ResolvedAddressHolder()
            : null;
        if (useOkHttp) {
          final OkHttpClient perRequestClient = buildPerRequestClient(connectionUrl, protocol, rhandler, initiatorSpaceOpt);
          final okhttp3.Request okRequest = buildOkHttpRequest(connectionUrl, request, cacheInfo, method, rhandler,
              initiatorSpaceOpt, resolvedAddressHolder);
          okCall = perRequestClient.newCall(okRequest);
          rinfo = new RequestInfo(okCall, rhandler);
        } else {
          if (!isContentCached) {
            connection = this.getNonHttpURLConnection(connectionUrl, request, protocol, method, rhandler, cacheInfo);
          }
          rinfo = new RequestInfo(connection, rhandler);
        }

        if (trackRequestInfo) {
          synchronized (this.processingRequests) {
            this.processingRequests.add(rinfo);
          }
        }
        HttpURLConnection httpConnectionToClose = null;
        try {
          if (rhandler.isCancelled()) {
            throw new CancelClientletException("cancelled");
          }
          rhandler.handleProgress(ProgressType.CONNECTING, url, method, 0, -1);

          if (useOkHttp) {
            final Response okResponse;
            try {
              okResponse = okCall.execute();
            } catch (final IOException ioe) {
              if (ioe instanceof LocalAccessBlockedException) {
                throw ioe;
              }
              if (ioe.getCause() instanceof LocalAccessBlockedException blocked) {
                throw blocked;
              }
              throw ioe;
            }
            final OkHttpResponseConnection okConn = new OkHttpResponseConnection(connectionUrl, okCall, okResponse,
                resolvedAddressHolder.get());
            connection = okConn;
            httpConnectionToClose = okConn;
            rinfo.setConnection(okConn);
          }

          // Handle response
          boolean isCacheable = false;
          if ((connection instanceof HttpURLConnection) && !isContentCached) {
            final HttpURLConnection hconnection = (HttpURLConnection) connection;
            if (!(hconnection instanceof OkHttpResponseConnection)) {
              hconnection.setInstanceFollowRedirects(false);
            }
            final int responseCode = hconnection.getResponseCode();
            httpConnectionToClose = hconnection;
            logInfo("run(): ResponseCode=" + responseCode + " for url=" + connectionUrl);
            // dumpResponseInfo(connection);
            handleCookies(connectionUrl, hconnection, rhandler);

            if (responseCode == HttpURLConnection.HTTP_OK) {
              logInfo("run(): FROM-HTTP: " + connectionUrl);
              if (isGet && (rhandler.getRequestType() != RequestType.DOWNLOAD) && mayBeCached(hconnection)) {
                isCacheable = true;
              } else {
                logInfo("run(): NOT CACHEABLE: " + connectionUrl);
                if (cacheInfo != null) {
                  cacheInfo.delete();
                }
              }
              // responseIn = connection.getInputStream();
              // rinfo.setConnection(connection, responseIn);
              rinfo.setConnection(connection);
            } else if (responseCode == HttpURLConnection.HTTP_NOT_MODIFIED) {
              if (cacheInfo == null) {
                throw new IllegalStateException("Cache info missing but it is necessary to process response code " + responseCode + ".");
              }
              logInfo("run(): FROM-VALIDATION: " + connectionUrl);
              // Close the validation response body so OkHttp releases/reuses the connection.
              closeHttpResponseQuietly(hconnection);
              httpConnectionToClose = null;
              isContentCached = true;
              // Even though the response is actually from the cache,
              // we need to cache it again, if only to update the
              // request time (used to calculate default expiration).
              // TODO: Can this special case be optimized?
              isCacheable = true;
              connection = cacheInfo.getURLConnection();
              // responseIn = connection.getInputStream();
              // rinfo.setConnection(connection, responseIn);
              rinfo.setConnection(connection);
            } else if (isRedirectResponseCode(responseCode)) {
              final String location = hconnection.getHeaderField("Location");
              if ((location != null) && !location.isBlank()) {
                logInfo("run(): REDIRECTING: ResponseCode=" + responseCode + " for url=" + url);
                final URL redirectTargetUrl = Urls.createURL(hconnection.getURL(), location);
                final AddressSpace responseSpace = (hconnection instanceof OkHttpResponseConnection okConn)
                    ? okConn.getResolvedAddressSpace()
                    : AddressSpace.classifyUrl(hconnection.getURL());
                final AddressSpace effectiveRedirectorSpace = initiatorSpaceOpt
                    .map(init -> AddressSpace.stricter(init, responseSpace))
                    .orElse(responseSpace);
                if (!LocalAccessPolicy.isRedirectAllowed(effectiveRedirectorSpace, hconnection.getURL(), redirectTargetUrl)) {
                  closeHttpResponseQuietly(hconnection);
                  httpConnectionToClose = null;
                  throw new LocalAccessBlockedException(redirectTargetUrl, effectiveRedirectorSpace,
                      AddressSpace.classifyUrl(redirectTargetUrl));
                }
                final RequestHandler rootHandler = unwrapRedirectHandler(rhandler);
                final Optional<RequestKind> kindOpt = rhandler.getRequestKind();
                if (kindOpt.isPresent()) {
                  final RequestKind kind = kindOpt.get();
                  if ((kind == RequestKind.XHR)
                      && !RedirectRequestHandler.isSameOrigin(rootHandler.getLatestRequestURL(), redirectTargetUrl)) {
                    closeHttpResponseQuietly(hconnection);
                    httpConnectionToClose = null;
                    throw new IOException("Cross-origin XHR redirect blocked: " + redirectTargetUrl);
                  }
                  final UserAgentContext ctx = rhandler.getContext();
                  if ((ctx != null) && !ctx.isRequestPermitted(new Request(redirectTargetUrl, kind))) {
                    closeHttpResponseQuietly(hconnection);
                    httpConnectionToClose = null;
                    throw new IOException("Subresource redirect blocked by permission policy: " + redirectTargetUrl);
                  }
                }
                final RequestHandler newHandler = new RedirectRequestHandler(rhandler, hconnection,
                    isMethodPreservingRedirect(responseCode), effectiveRedirectorSpace);
                if ((rhandler.getRequestType() != RequestType.DOWNLOAD) && (rootHandler instanceof ClientletRequestHandler)) {
                  final FramePanel frame = ((ClientletRequestHandler) rootHandler).getFrame();
                  if ((frame != null) && (frame.getTopFrame() == frame)) {
                    frame.updateNetworkContextForNavigation(newHandler.getLatestRequestURL());
                  }
                }
                closeHttpResponseQuietly(hconnection);
                httpConnectionToClose = null;
                rinfo.setConnection(null);
                if (trackRequestInfo) {
                  synchronized (this.processingRequests) {
                    this.processingRequests.remove(rinfo);
                  }
                }
                Thread.yield();
                if (recursionLevel > MAX_REDIRECT_COUNT) {
                  throw new ClientletException("Exceeded redirect recursion limit.");
                }
                this.processHandler(newHandler, recursionLevel + 1, trackRequestInfo);
                return;
              }
              rinfo.setConnection(connection);
            }
          } else {
            // Force it to throw exception if file does not exist
            // responseIn = connection.getInputStream();
            // rinfo.setConnection(connection, responseIn);
            rinfo.setConnection(connection);
          }
          if (rinfo.isAborted()) {
            throw new CancelClientletException("Stopped");
          }

          // Give a chance to extensions to post-process the connection.
          final URLConnection newConnection = getSafeExtensionManager().dispatchPostConnection(connection);
          if (newConnection != connection) {
            // responseIn = newConnection.getInputStream();
            connection = newConnection;
          }

          final RequestHandler rootHandlerForResponse = unwrapRedirectHandler(rhandler);
          if ((rhandler.getRequestType() != RequestType.DOWNLOAD)
              && (rootHandlerForResponse instanceof ClientletRequestHandler)
              && (connection instanceof OkHttpResponseConnection okConn)) {
            final FramePanel frame = ((ClientletRequestHandler) rootHandlerForResponse).getFrame();
            if (frame != null) {
              frame.updateResolvedAddressSpace(okConn.getResolvedAddressSpace());
            }
          }

          // Create clientlet response.
          response = new ClientletResponseImpl(rhandler, connection, url, isContentCached, cacheInfo, isCacheable,
              rhandler.getRequestType());
          final ClientletResponseImpl resp = response;
          final URLConnection con = connection;
          final boolean isCache = isCacheable;
          rhandler.processResponse(response, (valid) -> {
            if(valid)
              try {
                updateCache(rhandler, resp, connectionUrl, cacheInfo , con, isCache);
              } catch (IOException e) {
                // TODO Auto-generated catch block
                e.printStackTrace();
              }
          });
        } finally {
          if (trackRequestInfo) {
            synchronized (this.processingRequests) {
              this.processingRequests.remove(rinfo);
            }
          }
          final boolean closedResponseStream = (response != null) && response.close();
          if ((httpConnectionToClose != null) && (!closedResponseStream || (connection != httpConnectionToClose))) {
            closeHttpResponseQuietly(httpConnectionToClose);
          } else if ((httpConnectionToClose == null) && !closedResponseStream && isPost
              && (connection instanceof HttpURLConnection)
              && ((cacheInfo == null) || !cacheInfo.isCacheConnection(connection))) {
            ((HttpURLConnection) connection).disconnect();
          }
        }
      } finally {
        if (cacheInfo != null) {
          // This is necessary so that the file stream doesn't stay open potentially.
          cacheInfo.dispose();
        }
      }
    } catch (final CancelClientletException cce) {
      logInfo("run(): Clientlet cancelled: " + baseURL, cce);
    } catch (final Exception exception) {
      if ((rinfo != null) && rinfo.isAborted()) {
        logInfo("run(): Exception ignored because request aborted.", exception);
      } else {
        try {
          final ClientletResponse errorResponse = response != null ? response
              : new ErrorClientletResponse(requestURL, method, rhandler.getRequestType(), exception);
          if (!rhandler.handleException(errorResponse, exception, rhandler.getRequestType())) {
            logger.log(Level.WARNING, "Was unable to handle exception.", exception);
          }
        } catch (final Exception err) {
          System.out.println("Exception while handling exception:" + exception);
          exception.printStackTrace();
          logger.log(Level.WARNING, "Exception handler threw an exception.", err);
        }
      }
    } finally {
      rhandler.handleProgress(ProgressType.DONE, baseURL, method, 0, 0);
    }
  }

  final private CookieHandler cookieHandler = new CookieHandlerImpl();

  private static void addRequestedHeadersToRequest(final URLConnection connection, final RequestHandler rhandler) {
    rhandler.getRequestedHeaders()
        .ifPresent(requestedHeaders -> requestedHeaders.forEach(connection::addRequestProperty));
  }

  private void addCookiesToHeaders(final URL url, final List<NameValuePair> reqHeaders, final RequestHandler rhandler) {
    try {
      final String protocol = url.getProtocol();
      if ("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol)) {
        final URI uri = url.toURI();
        final var cookieHeaders = cookieHandler.get(uri, null);
        if (!cookieHeaders.isEmpty()) {
          if (rhandler.getContext().isRequestPermitted(new Request(url, RequestKind.Cookie))) {
            final List<String> cookieValue = cookieHeaders.get("Cookie");
            if (cookieValue != null) {
              reqHeaders.add(new NameValuePair("Cookie", cookieValue.stream().collect(Collectors.joining(";"))));
            }
          }
        }
      }
    } catch (IOException | URISyntaxException e) {
      logger.warning("Couldn't add cookies for : " + url);
      logger.warning("  .. reason: " + e.getMessage());
    }
  }

  private void addCookiesToRequest(final URLConnection connection, final RequestHandler rhandler) {
    try {
      final String protocol = connection.getURL().getProtocol();
      if ("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol)) {
        final URL url = connection.getURL();
        final URI uri = url.toURI();
        // TODO: optimization #1: list is not required if we directly call our CookieHandler implementation
        // TODO: optimization #2: even if we use the CookieHandler interface, we can avoid the joining of List entries, since our impl always returns a single element list
        final var cookieHeaders = cookieHandler.get(uri, null);
        if (!cookieHeaders.isEmpty()) {
          if (rhandler.getContext().isRequestPermitted(new Request(url, RequestKind.Cookie))) {
            addCookieHeaderToRequest(connection, cookieHeaders, "Cookie");
          }
        }
      }
    } catch (IOException | URISyntaxException e) {
      logger.warning("Couldn't add cookies for : " + connection.getURL());
      logger.warning("  .. reason: " + e.getMessage());
      // TODO: These exceptions should be either not captured, or failure should be
      // propagated to caller by return value.
    }
  }

  private static void addCookieHeaderToRequest(final URLConnection connection, final Map<String, List<String>> cookieHeaders,
      final String cookieKey) {
    final List<String> cookieValue = cookieHeaders.get(cookieKey);
    if (cookieValue != null) {
      final String cookieValueStr = cookieValue.stream().collect(Collectors.joining(";"));
      connection.addRequestProperty(cookieKey, cookieValueStr);
    }
  }

  private void handleCookies(final URL url, final HttpURLConnection hconnection, final RequestHandler rhandler) throws URISyntaxException,
      IOException {
    final var headerFields = hconnection.getHeaderFields();
    final boolean cookieSetterExists = headerFields.keySet().stream().anyMatch(key ->
        "Set-Cookie".equalsIgnoreCase(key) // || "Set-Cookie2".equalsIgnoreCase(key)
        );
    if (cookieSetterExists) {
      if (rhandler.getContext().isRequestPermitted(new Request(url, RequestKind.Cookie))) {
        cookieHandler.put(url.toURI(), headerFields);
      }
    }
  }

  private static void updateCache(final RequestHandler rhandler, final ClientletResponseImpl response, final URL connectionUrl,
      final CacheInfo cacheInfo,
      final URLConnection connection, final boolean isCacheable) throws IOException {
    if (isCacheable) {
      // Make sure stream reaches EOF so we don't get null stored content.
      response.ensureReachedEOF();

      final byte[] content = response.getStoredContent();
      if (content != null) {
        final Serializable persObject = response.getNewPersistentCachedObject();
        final Object altObject = response.getNewTransientCachedObject();
        final int altObjectSize = response.getNewTransientObjectSize();
        cache(rhandler, connectionUrl, connection, content, persObject, altObject, altObjectSize);
      } else {
        logger.warning("processHandler(): Cacheable response not available: " + connectionUrl);
      }
    } else if ((cacheInfo != null) && !cacheInfo.hasTransientEntry()) {
      // Content that came from cache cannot be cached again, but a RAM entry was missing.
      final byte[] persContent = cacheInfo.getPersistentContent();
      final Object altObject = response.getNewTransientCachedObject();
      final int altObjectSize = response.getNewTransientObjectSize();
      final MemoryCacheEntry newMemEntry = new MemoryCacheEntry(persContent, cacheInfo.getExpires(), cacheInfo.getRequestTime(), altObject,
          altObjectSize);
      final int actualApproxObjectSize = altObject == null ? 0 : Math.max(altObjectSize, persContent.length);
      // Reason: Privileges needed to access CacheManager.
      AccessController.doPrivileged((PrivilegedAction<Object>) () -> {
        CacheManager.getInstance().putTransient(connectionUrl, newMemEntry, actualApproxObjectSize + persContent.length);
        return null;
      });
    }
  }

  private static URL makeConnectionURL(final URL url, final String protocol) throws MalformedURLException {
    if ((url.getQuery() != null) && "file".equalsIgnoreCase(protocol)) {
      // Remove query (replace file with path) if "file" protocol.
      final String ref = url.getRef();
      final String refText = (ref == null) || (ref.length() == 0) ? "" : "#" + ref;
      return new URL(protocol, url.getHost(), url.getPort(), url.getPath() + refText);
    } else {
      return url;
    }
  }

  private static @NonNull URL makeCompleteURL(final @NonNull URL baseURL, final ParameterInfo pinfo, final boolean isGet)
      throws MalformedURLException {
    if (isGet && (pinfo != null)) {
      final String ref = baseURL.getRef();
      final String noRefForm = Urls.getNoRefForm(baseURL);
      final String newURLText = completeGetUrl(noRefForm, pinfo, ref);
      return new URL(newURLText);
    } else {
      return baseURL;
    }
  }

  private static class PreConnectionShim extends HttpURLConnection {
    private final Map<String, List<String>> properties = new LinkedHashMap<>();

    PreConnectionShim(final URL url, final String method, final List<NameValuePair> initialHeaders) {
      super(url);
      this.method = method;
      for (final NameValuePair pair : initialHeaders) {
        addRequestProperty(pair.name, pair.value);
      }
    }

    @Override
    public void connect() {
    }

    @Override
    public void disconnect() {
    }

    @Override
    public boolean usingProxy() {
      return false;
    }

    @Override
    public void setRequestProperty(final String key, final String value) {
      if (key == null) {
        return;
      }
      final List<String> list = new ArrayList<>(1);
      list.add(value);
      this.properties.put(key, list);
    }

    @Override
    public void addRequestProperty(final String key, final String value) {
      if (key == null) {
        return;
      }
      this.properties.computeIfAbsent(key, k -> new ArrayList<>(1)).add(value);
    }

    @Override
    public String getRequestProperty(final String key) {
      final List<String> values = this.properties.get(key);
      return (values == null) || values.isEmpty() ? null : values.get(values.size() - 1);
    }

    @Override
    public Map<String, List<String>> getRequestProperties() {
      return this.properties;
    }

    List<NameValuePair> toNameValuePairs() {
      final List<NameValuePair> out = new ArrayList<>();
      for (final var entry : this.properties.entrySet()) {
        final String key = entry.getKey();
        if (key != null) {
          for (final String value : entry.getValue()) {
            out.add(new NameValuePair(key, value));
          }
        }
      }
      return out;
    }
  }

  private static class RequestInfo {
    private final RequestHandler requestHandler;

    private volatile boolean isAborted = false;
    private volatile Call call;
    private volatile URLConnection connection;

    RequestInfo(final URLConnection connection, final RequestHandler rhandler) {
      this.connection = connection;
      this.requestHandler = rhandler;
    }

    RequestInfo(final Call call, final RequestHandler rhandler) {
      this.call = call;
      this.requestHandler = rhandler;
    }

    boolean isAborted() {
      return this.isAborted;
    }

    void abort() {
      try {
        this.isAborted = true;
        final Call c = this.call;
        if (c != null) {
          c.cancel();
        }
        final URLConnection conn = this.connection;
        if (conn instanceof OkHttpResponseConnection) {
          ((OkHttpResponseConnection) conn).disconnect();
        } else if (conn instanceof HttpURLConnection) {
          ((HttpURLConnection) conn).disconnect();
        }
      } catch (final Exception err) {
        logger.log(Level.SEVERE, "abort()", err);
      }
    }

    RequestHandler getRequestHandler() {
      return this.requestHandler;
    }

    void setConnection(final URLConnection connection) {
      this.connection = connection;
    }
  }

  private class RequestHandlerTask implements SimpleThreadPoolTask {
    private final RequestHandler handler;

    private final AccessControlContext accessContext;

    private RequestHandlerTask(final RequestHandler handler, final AccessControlContext accessContext) {
      this.handler = handler;
      this.accessContext = accessContext;
    }

    private RequestHandlerTask(final RequestHandler handler) {
      this.handler = handler;
      this.accessContext = null;
    }

    public void run() {
      final SecurityManager sm = System.getSecurityManager();
      if ((sm != null) && (this.accessContext != null)) {
        final PrivilegedAction<Object> action = () -> {
          processHandler(handler, 0, true);
          return null;
        };
        // This way we ensure scheduled requests have the same
        // protection as inline requests, particularly in relation
        // to file and host name checks.
        AccessController.doPrivileged(action, this.accessContext);
      } else {
        processHandler(this.handler, 0, true);
      }
    }

    public void cancel() {
      cancelRequestIfRunning(this.handler);
    }

    @Override
    public int hashCode() {
      return this.handler.hashCode();
    }

    @Override
    public boolean equals(final Object other) {
      return (other instanceof RequestHandlerTask) && ((RequestHandlerTask) other).handler.equals(this.handler);
    }

    @Override
    public String toString() {
      return "RequestHandlerTask[host=" + this.handler.getLatestRequestURL().getHost() + "]";
    }
  }
}
