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

import java.net.URI;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.main.PlatformInit;
import org.lobobrowser.security.StoreHostPermission;
import org.lobobrowser.store.StorageManager;
import org.lobobrowser.store.StoredCookie;
import org.lobobrowser.store.UserDataStore;

/**
 * @author J. H. S.
 */
public class CookieStore {
  private static final String COOKIE_PATH_PREFIX = ".W$Cookies/";
  private static final String COOKIE_PATH_PATTERN = "\\.W\\$Cookies/.*";
  private static final CookieStore instance = new CookieStore();

  private static final Logger logger = Logger.getLogger(CookieStore.class.getName());

  private record CookieKey(String name, String path) {}

  private record ExistingCookieKey(String host, String name, String path) {}

  private final Map<String, Map<CookieKey, CookieValue>> transientMapByHost = new HashMap<>();
  private final Supplier<UserDataStore> dataStoreSupplier;

  private CookieStore() {
    this(() -> StorageManager.getInstance().getUserDataStore());
  }

  CookieStore(final UserDataStore dataStore) {
    this(() -> dataStore);
  }

  private CookieStore(final Supplier<UserDataStore> dataStoreSupplier) {
    this.dataStoreSupplier = dataStoreSupplier;
  }

  public static CookieStore getInstance() {
    return instance;
  }

  public void saveCookie(final URI url, final String cookieSpec) {
    saveCookie(url, cookieSpec, true);
  }

  public void saveCookie(final URI url, final String cookieSpec, final boolean fromHttpApi) {
    if ((url == null) || (cookieSpec == null)) {
      return;
    }
    final String scheme = url.getScheme();
    if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
      return;
    }
    final boolean isSecureOrigin = "https".equalsIgnoreCase(scheme);
    final String urlHostName = url.getHost();
    if ((urlHostName == null) || urlHostName.isEmpty()) {
      return;
    }
    if (logger.isLoggable(Level.INFO)) {
      logger.info("saveCookie(): host=" + urlHostName + ",cookieSpec=[" + cookieSpec + "]");
    }
    CookieParsing.parseCookieSpec(url, cookieSpec).ifPresent(cookieDetails -> {
      if (PlatformInit.getInstance().debugOn) {
        System.out.println("Cookie details: " + cookieDetails);
      }

      if ((cookieDetails.name == null) || cookieDetails.name.isEmpty()) {
        logger.log(Level.SEVERE, "saveCookie(): Invalid name in cookie spec from '" + urlHostName + "'");
        return;
      }

      // RFC 6265bis §5.6 step 11: reject Secure cookies from non-secure origins.
      if (cookieDetails.secure && !isSecureOrigin) {
        logger.log(Level.WARNING, "saveCookie(): Rejecting Secure cookie '" + cookieDetails.name
            + "' from non-secure origin '" + urlHostName + "'");
        return;
      }

      // RFC 6265 §5.3 step 10: reject HttpOnly cookies from non-HTTP APIs (e.g. document.cookie).
      if (!fromHttpApi && cookieDetails.httpOnly) {
        logger.log(Level.WARNING, "saveCookie(): Rejecting HttpOnly cookie '" + cookieDetails.name
            + "' from non-HTTP API for '" + urlHostName + "'");
        return;
      }

      if (!cookieDetails.isValidDomain()) {
        logger.log(Level.WARNING, "saveCookie(): Invalid domain in cookie spec from '" + urlHostName + "'");
        return;
      }

      // RFC 6265bis §5.6 steps 16-17: enforce __Secure- and __Host- prefixes case-insensitively.
      final String lowerName = cookieDetails.name.toLowerCase(Locale.ROOT);
      if (lowerName.startsWith("__secure-")) {
        if (!cookieDetails.secure || !isSecureOrigin) {
          logger.log(Level.WARNING, "saveCookie(): Rejecting __Secure- cookie '" + cookieDetails.name
              + "' missing Secure attribute or secure origin from '" + urlHostName + "'");
          return;
        }
      } else if (lowerName.startsWith("__host-")) {
        if (!cookieDetails.secure || !isSecureOrigin || cookieDetails.hasDomainAttribute() || !"/".equals(cookieDetails.getRawPath())) {
          logger.log(Level.WARNING, "saveCookie(): Rejecting __Host- cookie '" + cookieDetails.name
              + "' violating prefix requirements from '" + urlHostName + "'");
          return;
        }
      }

      this.saveCookie(cookieDetails, isSecureOrigin, fromHttpApi);
    });
  }

  private static boolean isExpired(final Optional<Long> expirationTimeOpt) {
    return expirationTimeOpt.map(exp -> exp.longValue() <= System.currentTimeMillis()).orElse(false);
  }

  private void saveCookie(final CookieDetails cookieDetails, final boolean isSecureOrigin, final boolean fromHttpApi) {
    final String name = cookieDetails.name;
    final String domain = cookieDetails.getEffectiveDomain();
    final String domainTL = domain.toLowerCase(Locale.ROOT);
    final String effectivePath = cookieDetails.getEffectivePath();
    final boolean hostOnly = cookieDetails.isHostOnly();
    final Optional<java.util.Date> expiresOpt = cookieDetails.getExpiresDate();
    if (logger.isLoggable(Level.INFO)) {
      logger.info("saveCookie(): " + cookieDetails);
    }
    final Optional<Long> expiresLongOpt = expiresOpt.map(e -> e.getTime());
    final CookieKey key = new CookieKey(name, effectivePath);
    synchronized (this) {
      final UserDataStore dataStore = this.dataStoreSupplier.get();

      // Check A (RFC 6265 §5.3 step 11.2): non-HTTP API cannot overwrite or expire an existing HttpOnly cookie.
      if (!fromHttpApi) {
        final var hostMap = this.transientMapByHost.get(domainTL);
        final CookieValue existingInMemory = hostMap != null ? hostMap.get(key) : null;
        if (existingInMemory != null) {
          if (!existingInMemory.isExpired() && existingInMemory.isHttpOnly()) {
            logger.log(Level.WARNING, "saveCookie(): Rejecting non-HTTP overwrite of HttpOnly cookie '" + name
                + "' for '" + domainTL + "' path '" + effectivePath + "'");
            return;
          }
        } else {
          for (final StoredCookie sc : dataStore.getCookiesForHost(domainTL)) {
            if (name.equals(sc.getName()) && effectivePath.equals(sc.getPath())) {
              if (!isExpired(sc.getExpirationTime()) && sc.isHttpOnly()) {
                logger.log(Level.WARNING, "saveCookie(): Rejecting non-HTTP overwrite of persistent HttpOnly cookie '" + name
                    + "' for '" + domainTL + "' path '" + effectivePath + "'");
                return;
              }
              break;
            }
          }
        }
      }

      // Check B (RFC 6265bis §5.6 step 12): non-secure origin cannot overwrite, shadow, or expire an existing Secure cookie.
      if (!isSecureOrigin) {
        final Set<ExistingCookieKey> seenInMemory = new HashSet<>();
        for (final var hostEntry : this.transientMapByHost.entrySet()) {
          final String existingHost = hostEntry.getKey();
          if (!DomainValidation.domainsOverlap(domainTL, existingHost)) {
            continue;
          }
          for (final var cookieEntry : hostEntry.getValue().entrySet()) {
            final CookieKey existingKey = cookieEntry.getKey();
            if (!name.equals(existingKey.name())) {
              continue;
            }
            seenInMemory.add(new ExistingCookieKey(existingHost, existingKey.name(), existingKey.path()));
            final CookieValue existingVal = cookieEntry.getValue();
            if (!existingVal.isExpired() && existingVal.isSecure() && pathMatch(existingVal.getPath(), effectivePath)) {
              logger.log(Level.WARNING, "saveCookie(): Rejecting non-secure cookie '" + name
                  + "' conflicting with Secure cookie for '" + existingHost + "' path '" + existingVal.getPath() + "'");
              return;
            }
          }
        }
        for (final StoredCookie sc : dataStore.getSecureCookiesByName(name)) {
          final String existingHost = sc.getHostName().toLowerCase(Locale.ROOT);
          if (seenInMemory.contains(new ExistingCookieKey(existingHost, sc.getName(), sc.getPath()))) {
            continue;
          }
          if (!isExpired(sc.getExpirationTime())
              && sc.isSecure()
              && DomainValidation.domainsOverlap(domainTL, existingHost)
              && pathMatch(sc.getPath(), effectivePath)) {
            logger.log(Level.WARNING, "saveCookie(): Rejecting non-secure cookie '" + name
                + "' conflicting with persistent Secure cookie for '" + existingHost + "' path '" + sc.getPath() + "'");
            return;
          }
        }
      }

      final CookieValue cookieValue = new CookieValue(
          name,
          cookieDetails.value,
          effectivePath,
          expiresLongOpt,
          cookieDetails.secure,
          cookieDetails.httpOnly,
          hostOnly,
          getMonotonicTime());

      if (cookieValue.isExpired()) {
        final var hostMap = this.transientMapByHost.get(domainTL);
        if (hostMap != null) {
          hostMap.remove(key);
        }
        dataStore.deleteCookie(domainTL, name, effectivePath);
      } else {
        var hostMap = this.transientMapByHost.get(domainTL);
        if (hostMap == null) {
          hostMap = new HashMap<>(2);
          this.transientMapByHost.put(domainTL, hostMap);
        }
        hostMap.put(key, cookieValue);
        if (expiresLongOpt.isPresent()) {
          dataStore.putCookie(new StoredCookie(
              domainTL,
              name,
              cookieValue.getValue(),
              effectivePath,
              cookieValue.isSecure(),
              cookieValue.isHttpOnly(),
              hostOnly,
              cookieValue.getCreationTime(),
              expiresLongOpt));
        } else {
          // Session cookie replaces any stale persistent cookie for the exact same (domain, name, path).
          dataStore.deleteCookie(domainTL, name, effectivePath);
        }
      }
    }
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
  private List<CookieValue> getCookiesStrict(final String protocol, final String hostName, String path,
      final boolean exactHostMatch, final boolean fromHttpApi) {
    final String hostNameTL = hostName.toLowerCase(Locale.ROOT);
    if ((path == null) || (path.length() == 0)) {
      path = "/"; // TODO: Confirm that this is correct. Issue #14 in browserTesting
    }
    final boolean secureProtocol = "https".equalsIgnoreCase(protocol);
    final boolean liflag = logger.isLoggable(Level.INFO);
    final var transientCookieNames = new HashSet<CookieKey>();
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
            final var cookieNameAndPath = entry.getKey();
            transientCookieNames.add(cookieNameAndPath);
            if ((!cookieValue.isHostOnly() || exactHostMatch)
                && pathMatch(cookieValue.getPath(), path)
                && cookieValue.checkSecure(secureProtocol)
                && (fromHttpApi || !cookieValue.isHttpOnly())) {
              selectedCookies.add(cookieValue);
            } else if (liflag) {
              logger.info("getCookiesStrict(): Skipping cookie " + cookieValue + " for path " + path);
            }
          }
        }
      }
    }
    final SecurityManager sm = System.getSecurityManager();
    if (sm != null) {
      sm.checkPermission(StoreHostPermission.forHost(hostNameTL));
    }
    final UserDataStore dataStore = this.dataStoreSupplier.get();
    final List<StoredCookie> storedCookies = dataStore.getCookiesForHost(hostNameTL);

    for (final StoredCookie storedCookie : storedCookies) {
      final String cookieName = storedCookie.getName();
      final CookieValue cookieValue = new CookieValue(
          storedCookie.getName(),
          storedCookie.getValue(),
          storedCookie.getPath(),
          storedCookie.getExpirationTime(),
          storedCookie.isSecure(),
          storedCookie.isHttpOnly(),
          storedCookie.isHostOnly(),
          storedCookie.getCreationTime());
      if (!transientCookieNames.contains(new CookieKey(cookieName, cookieValue.getPath()))) {
        if (cookieValue.isExpired()) {
          if (logger.isLoggable(Level.INFO)) {
            logger.info("getCookiesStrict(): Cookie " + cookieName + " from " + hostNameTL + " expired: " + cookieValue.getExpires());
          }
          dataStore.deleteCookie(hostNameTL, cookieName, cookieValue.getPath());
        } else {
          // Found one that is not in main memory. Cache it under the canonical lower-case host.
          synchronized (this) {
            var hostMap = this.transientMapByHost.get(hostNameTL);
            if (hostMap == null) {
              hostMap = new HashMap<>();
              this.transientMapByHost.put(hostNameTL, hostMap);
            }
            hostMap.put(new CookieKey(cookieName, cookieValue.getPath()), cookieValue);
          }
          if ((!cookieValue.isHostOnly() || exactHostMatch)
              && pathMatch(cookieValue.getPath(), path)
              && cookieValue.checkSecure(secureProtocol)
              && (fromHttpApi || !cookieValue.isHttpOnly())) {
            // Now add cookie to the collection.
            selectedCookies.add(cookieValue);
          } else if (logger.isLoggable(Level.INFO)) {
            logger.info("getCookiesStrict(): Skipping cookie " + cookieValue + " for path " + path);
          }
        }
      }
    }

    return selectedCookies;
  }

  public Collection<Cookie> getCookies(final String protocol, final String hostName, final String path) {
    return getCookies(protocol, hostName, path, true);
  }

  public Collection<Cookie> getCookies(final String protocol, final String hostName, final String path, final boolean fromHttpApi) {
    if ((protocol == null) || (hostName == null) || hostName.isEmpty()) {
      return List.of();
    }
    if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
      return List.of();
    }
    final String requestHostTL = hostName.toLowerCase(Locale.ROOT);
    // Security provided by RestrictedStore.
    final Collection<String> possibleDomains = DomainValidation.getPossibleDomains(requestHostTL);
    final List<CookieValue> allCookies = new LinkedList<>();
    for (final String domain : possibleDomains) {
      final boolean exactHostMatch = domain.equalsIgnoreCase(requestHostTL);
      allCookies.addAll(this.getCookiesStrict(protocol, domain, path, exactHostMatch, fromHttpApi));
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
