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
 * Created on Jun 1, 2005
 */
package org.lobobrowser.request;

import java.io.IOException;
import java.net.URI;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.javatuples.Pair;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Record9;
import org.jooq.Result;
import org.jooq.impl.DSL;
import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.store.RestrictedStore;
import org.lobobrowser.store.StorageManager;

import info.gngr.db.tables.Cookies;

/**
 * @author J. H. S.
 */
public class CookieStore {
  private static final String COOKIE_PATH_PREFIX = ".W$Cookies/";
  private static final String COOKIE_PATH_PATTERN = "\\.W\\$Cookies/.*";
  private static final CookieStore instance = new CookieStore();

  private static final Logger logger = Logger.getLogger(CookieStore.class.getName());

  private final Map<String, Map<Pair<String, String>, CookieValue>> transientMapByHost = new HashMap<>();

  private CookieStore() {
  }

  public static CookieStore getInstance() {
    return instance;
  }

  public void saveCookie(final URI url, final String cookieSpec) {
    final String urlHostName = url.getHost();
    if (logger.isLoggable(Level.INFO)) {
      logger.info("saveCookie(): host=" + urlHostName + ",cookieSpec=[" + cookieSpec + "]");
    }
    CookieParsing.parseCookieSpec(url, cookieSpec).ifPresent(cookieDetails -> {
      if (PlatformInit.getInstance().debugOn) {
        System.out.println("Cookie details: " + cookieDetails);
      }

      if (cookieDetails.name == null) {
        logger.log(Level.SEVERE, "saveCookie(): Invalid name in cookie spec from '" + urlHostName + "'");
        return;
      }

      if (!cookieDetails.isValidDomain()) {
        logger.log(Level.SEVERE, "saveCookie(): Invalid domain in cookie spec from '" + urlHostName + "'");
        return;
      }

      this.saveCookie(cookieDetails);
    });
  }

  private void saveCookie(final CookieDetails cookieDetails) {
    final String name = cookieDetails.name;
    final String domain = cookieDetails.getEffectiveDomain();
    final String domainTL = domain.toLowerCase();
    final Optional<java.util.Date> expiresOpt = cookieDetails.getExpiresDate();
    if (logger.isLoggable(Level.INFO)) {
      logger.info("saveCookie(): " + cookieDetails);
    }
    final Optional<Long> expiresLongOpt = expiresOpt.map(e -> e.getTime());
    final CookieValue cookieValue = new CookieValue(cookieDetails.name, cookieDetails.value, cookieDetails.getEffectivePath(),
        expiresLongOpt, cookieDetails.secure, cookieDetails.httpOnly, cookieDetails.hostOnly, getMonotonicTime());
    synchronized (this) {
      // Always save a transient cookie. It acts as a cache.
      var hostMap = this.transientMapByHost.get(domainTL);
      if (hostMap == null) {
        hostMap = new HashMap<>(2);
        this.transientMapByHost.put(domainTL, hostMap);
      }
      hostMap.put(new Pair<>(cookieDetails.name, cookieDetails.getEffectivePath()), cookieValue);
    }
    expiresLongOpt.ifPresent(expiresLong -> {
      try {
        StorageManager.getInstance().getRestrictedStore(domainTL, true);
      } catch (final IOException ioe) {
        logger.log(Level.SEVERE, "saveCookie(): Could not prepare persistent cookie store", ioe);
        return;
      }
      final DSLContext userDB = StorageManager.getInstance().getDB();
      userDB.execute(
          "MERGE INTO COOKIES "
              + "(HOSTNAME, NAME, VALUE, PATH, SECURE, HTTPONLY, HOSTONLY, CREATIONTIME, EXPIRATIONTIME) "
              + "KEY(HOSTNAME, NAME, PATH) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
          domainTL, name, cookieValue.getValue(), cookieValue.getPath(), cookieDetails.secure, cookieDetails.httpOnly,
          cookieDetails.hostOnly, cookieValue.getCreationTime(), expiresLong);
    });
  }

  // This should be 1000 * 1000, but for optimization has been converted to 1024*1024
  // TODO: This seems like premature optimisation, since cookies are not that frequently stored.
  private static final long MILLION_LIKE = 1024 * 1024;

  private long previousTimeNanos = System.currentTimeMillis() * MILLION_LIKE;

  private long getMonotonicTime() {
    final long previousTimeMillis = previousTimeNanos / MILLION_LIKE;
    final long currentMillis = System.currentTimeMillis();
    if (previousTimeMillis == currentMillis) {
      previousTimeNanos += 1;
      return previousTimeNanos;
    } else {
      final long currentNanos = currentMillis * MILLION_LIKE;
      previousTimeNanos = currentNanos;
      return currentNanos;
    }
  }

  private static String getPathFromCookieName(final String cookieName) {
    return COOKIE_PATH_PREFIX + cookieName;
  }

  private static String getCookieNameFromPath(final String path) {
    if (!path.startsWith(COOKIE_PATH_PREFIX)) {
      throw new IllegalArgumentException("Invalid path: " + path);
    }
    return path.substring(COOKIE_PATH_PREFIX.length());
  }

  /* Path-match algorithm as per section 5.4.1 of RFC 6264. */
  private static boolean pathMatch(final String cookiePath, final String requestPath) {
    if (cookiePath.equals(requestPath)) {
      return true;
    } else if (requestPath.startsWith(cookiePath)) {
      return ((cookiePath.charAt(cookiePath.length() - 1) == '/') || (requestPath.charAt(cookiePath.length()) == '/'));
    } else {
      return false;
    }
  }

  /**
   * Gets cookies belonging exactly to the host name given, not to a broader
   * domain.
   */
  private List<CookieValue> getCookiesStrict(final String protocol, final String hostName, final String path,
      final String requestHostName) {
    final String hostNameTL = hostName.toLowerCase();
    final String effectivePath =
        (path == null) || (path.length() == 0) ? "/" : path; // TODO: Confirm that this is correct. Issue #14 in browserTesting
    final String requestHostNameTL = requestHostName.toLowerCase();
    final boolean secureProtocol = "https".equalsIgnoreCase(protocol);
    final boolean liflag = logger.isLoggable(Level.INFO);
    // final Set<String> transientCookieNames = new HashSet<>();
    final var transientCookieNames = new HashSet<Pair<String, String>>();
    final List<CookieValue> selectedCookies = new LinkedList<>();
    synchronized (this) {
      final var hostMap = this.transientMapByHost.get(hostNameTL);
      if (hostMap != null) {
        for (final var entry : hostMap.entrySet()) {
          final CookieValue cookieValue = entry.getValue();
          if (cookieValue.isExpired()) {
            if (liflag) {
              logger.info("getCookiesStrict(): Cookie " + entry.getKey() + " from " + hostNameTL + " expired: " + cookieValue.getExpires());
            }
          } else {
            if (cookieValue.isHostOnly() && !hostNameTL.equals(requestHostNameTL)) {
              if (liflag) {
                logger.info("getCookiesStrict(): Skipping host-only cookie " + cookieValue + " for " + requestHostName);
              }
            } else if (pathMatch(cookieValue.getPath(), effectivePath)) {
              if (cookieValue.checkSecure(secureProtocol)) {
                final var cookieNameAndPath = entry.getKey();
                // transientCookieNames.add(new Pair<>(cookieName, cookieValue.getPath()));
                transientCookieNames.add(cookieNameAndPath);
                selectedCookies.add(cookieValue);
              }
            } else {
              if (liflag) {
                logger.info("getCookiesStrict(): Skipping cookie " + cookieValue + " since it does not match path " + path);
              }
            }
          }
        }
      }
    }
    try {
      final RestrictedStore store = StorageManager.getInstance().getRestrictedStore(hostNameTL, false);
      if (store != null) {
        final DSLContext userDB = StorageManager.getInstance().getDB();
        final Result<Record9<String, String, String, String, Boolean, Boolean, Long, Long, Boolean>> cookieResult = userDB
            .select(
                Cookies.COOKIES.HOSTNAME,
                Cookies.COOKIES.NAME,
                Cookies.COOKIES.VALUE,
                Cookies.COOKIES.PATH,
                Cookies.COOKIES.SECURE,
                Cookies.COOKIES.HTTPONLY,
                Cookies.COOKIES.CREATIONTIME,
                Cookies.COOKIES.EXPIRATIONTIME,
                DSL.field("HOSTONLY", Boolean.class))
            .from(Cookies.COOKIES)
            .where(Cookies.COOKIES.HOSTNAME.eq(hostNameTL))
            .fetch();

        for (final Record9<String, String, String, String, Boolean, Boolean, Long, Long, Boolean> record : cookieResult) {
          final String cookieName = (String) record.getValue(1);
          final String cookieValueText = (String) record.getValue(2);
          final String cookiePath = (String) record.getValue(3);
          final Boolean secure = (Boolean) record.getValue(4);
          final Boolean httpOnly = (Boolean) record.getValue(5);
          final Long creationTime = (Long) record.getValue(6);
          final Long expirationTime = (Long) record.getValue(7);
          final Boolean hostOnly = (Boolean) record.getValue(8);
          final CookieValue cookieValue = new CookieValue(
              cookieName,
              cookieValueText,
              cookiePath,
              Optional.ofNullable(expirationTime),
              Boolean.TRUE.equals(secure), Boolean.TRUE.equals(httpOnly), Boolean.TRUE.equals(hostOnly),
              creationTime == null ? 0L : creationTime);
          if (!transientCookieNames.contains(new Pair<>(cookieName, cookieValue.getPath()))) {
            if (cookieValue.isExpired()) {
              if (logger.isLoggable(Level.INFO)) {
                logger.info("getCookiesStrict(): Cookie " + cookieName + " from " + hostName + " expired: " + cookieValue.getExpires());
              }
              userDB.delete(Cookies.COOKIES)
                  .where(Cookies.COOKIES.HOSTNAME.eq(hostNameTL)
                      .and(Cookies.COOKIES.NAME.eq(cookieName))
                      .and(Cookies.COOKIES.PATH.eq(cookieValue.getPath())))
                  .execute();
            } else if (cookieValue.isHostOnly() && !hostNameTL.equals(requestHostNameTL)) {
              if (logger.isLoggable(Level.INFO)) {
                logger.info("getCookiesStrict(): Skipping host-only cookie " + cookieValue + " for " + requestHostName);
              }
            } else {
              if (pathMatch(cookieValue.getPath(), effectivePath)) {
                // Found one that is not in main memory. Cache it.
                synchronized (this) {
                  var hostMap = this.transientMapByHost.get(hostName);
                  if (hostMap == null) {
                    hostMap = new HashMap<>();
                    this.transientMapByHost.put(hostName, hostMap);
                  }
                  hostMap.put(new Pair<>(cookieName, cookieValue.getPath()), cookieValue);
                }
                if (cookieValue.checkSecure(secureProtocol)) {
                  // Now add cookie to the collection.
                  selectedCookies.add(cookieValue);
                }
              } else {
                if (logger.isLoggable(Level.INFO)) {
                  logger.info("getCookiesStrict(): Skipping cookie " + cookieValue + " since it does not match path " + effectivePath);
                }
              }
            }
          }
        }
      }
    } catch (final IOException ioe) {
      logger.log(Level.SEVERE, "getCookiesStrict()", ioe);
    }

    return selectedCookies;
  }

  public Collection<Cookie> getCookies(final String protocol, final String hostName, final String path) {
    // Security provided by RestrictedStore.
    final Collection<String> possibleDomains = DomainValidation.getPossibleDomains(hostName);
    final List<CookieValue> allCookies = new LinkedList<>();
    for (final String domain : possibleDomains) {
      allCookies.addAll(this.getCookiesStrict(protocol, domain, path, hostName));
    }
    allCookies.sort(null);
    final List<Cookie> cookies = new LinkedList<>();
    for (final CookieValue cookieValue : allCookies) {
      cookies.add(new Cookie(cookieValue.getName(), cookieValue.getValue()));
    }
    if (logger.isLoggable(Level.INFO)) {
      logger.info("getCookies(): For host=" + hostName + ", found " + cookies.size() + " cookies: " + cookies);
    }
    return cookies;
  }
}
