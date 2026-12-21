package org.lobobrowser.request;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Collection;
import java.util.LinkedList;
import java.util.Locale;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.util.Urls;

import de.malkusch.whoisServerList.publicSuffixList.PublicSuffixList;
import de.malkusch.whoisServerList.publicSuffixList.PublicSuffixListFactory;

public final class DomainValidation {

  public static boolean isValidCookieDomain(String domain, final String requestHostName) {
    String plainDomain;
    if (!domain.startsWith(".")) {
      // Valid domains must start with a dot according to RFC 2109, but
      // RFC 2965 specifies a dot is prepended in the Set-Cookie2 header.
      plainDomain = domain;
      domain = "." + domain;
    } else {
      plainDomain = domain.substring(1);
    }
    final String plainDomainTL = plainDomain.toLowerCase();
    final String hostNameTL = requestHostName.toLowerCase();
    if (plainDomainTL.equals(hostNameTL)) {
      return true;
    } else {
      if (!hostNameTL.endsWith(plainDomainTL)) {
        return false;
      } else {
        // plainDomainTL is a suffix of hostName TL. Now ensure the first non-common character is a '.',
        // and there is a residual character after that
        final int nonCommonLength = hostNameTL.length() - plainDomainTL.length();
        final boolean residualCharacterExists = nonCommonLength >= 2;
        if (!residualCharacterExists) {
          return false;
        } else {
          final char firstNonCommonCharacter = hostNameTL.charAt(nonCommonLength - 1);
          if (firstNonCommonCharacter != '.') {
            return false;
          }
        }
      }
    }

    return !isPublicSuffix(plainDomain);
  }

  private static final PublicSuffixList suffixList = new PublicSuffixListFactory().build();

  /**
   * Returns true if the given domain is a public suffix.
   *
   * @param domain
   *          The domain to check. Expected <b>not</b> to have any leading or
   *          trailing '.'
   * @return true if the given domain is a public suffix
   */
  public static boolean isPublicSuffix(final String domain) {
    return suffixList.isPublicSuffix(domain);
  }

  /**
   * Returns a collection of domains that are acceptable for cookies originating
   * from the given hostname
   */
  public static Collection<String> getPossibleDomains(final String hostName) {
    // TODO: reuse collection object instead of creating a new one per recursive call.
    final Collection<String> domains = new LinkedList<>();
    domains.add(hostName);
    final int dotIdx = hostName.indexOf('.', 1);
    if (dotIdx == -1) {
      return domains;
    }
    final String testDomain = hostName.substring(dotIdx);
    if (!isValidCookieDomain(testDomain, hostName)) {
      return domains;
    }
    domains.addAll(getPossibleDomains(testDomain.substring(1)));
    return domains;
  }

  public static boolean isLikelyHostName(final String name) {
    final String nameTL = name.toLowerCase();
    if (nameTL.startsWith("www.")) {
      return true;
    }
    if (endsWithGTLD(name)) {
      return true;
    }
    final int lastDotIdx = nameTL.lastIndexOf('.');
    if (lastDotIdx == -1) {
      return false;
    }
    // Check for country code.
    return lastDotIdx == (nameTL.length() - 3);
  }

  private static boolean endsWithGTLD(final String name) {
    if (name.length() == 0) {
      return false;
    } else if (isPublicSuffix(name)) {
      return true;
    } else {
      final int sepIndex = name.indexOf('.');
      if (sepIndex < 0) {
        return false;
      } else {
        return endsWithGTLD(name.substring(sepIndex + 1));
      }
    }
  }

  public static @NonNull URL guessURL(URL baseURL, String spec) throws MalformedURLException {
    URL finalURL;
    try {
      if (baseURL != null) {
        final int colonIdx = spec.indexOf(':');
        final String newProtocol = colonIdx == -1 ? null : spec.substring(0, colonIdx);
        if ((newProtocol != null) && !newProtocol.equalsIgnoreCase(baseURL.getProtocol())) {
          baseURL = null;
        }
      }
      finalURL = Urls.createURL(baseURL, spec);
    } catch (final MalformedURLException mfu) {
      spec = spec.trim();
      final int idx = spec.indexOf(':');
      if (idx == -1) {
        final int slashIdx = spec.indexOf('/');
        if (slashIdx == 0) {
          // A file, absolute
          finalURL = new URL("file:" + spec);
        } else {
          if (slashIdx == -1) {
            // No slash, no colon, must be host.
            finalURL = new URL(baseURL, defaultSchemeForHost(spec) + spec);
          } else {
            final String possibleHost = spec.substring(0, slashIdx).toLowerCase(Locale.ROOT);
            finalURL = guessProtocol(baseURL, spec, possibleHost);
          }
        }
      } else if (spec.startsWith("[")) {
        final int closeBracket = spec.indexOf(']');
        final String possibleHost = closeBracket > 1 ? spec.substring(0, closeBracket + 1).toLowerCase(Locale.ROOT) : spec;
        finalURL = guessProtocol(baseURL, spec, possibleHost);
      } else {
        if (idx == 1) {
          // Likely a drive
          finalURL = new URL(baseURL, "file:" + spec);
        } else {
          final String possibleHost = spec.substring(0, idx).toLowerCase(Locale.ROOT);
          finalURL = guessProtocol(baseURL, spec, possibleHost);
        }
      }
    }
    if (!"".equals(finalURL.getHost()) && (finalURL.toExternalForm().indexOf(' ') != -1)) {
      throw new MalformedURLException("There are blanks in the URL: " + finalURL.toExternalForm());
    }
    return finalURL;
  }

  /**
   * Returns a schemeful site key (e.g. {@code https://example.com} or
   * {@code http://127.0.0.1}) used to partition network contexts. Returns
   * {@code null} for URLs without a host (such as {@code about:blank} or
   * {@code data:}).
   */
  public static String getSiteKey(final URL url) {
    if (url == null) {
      return null;
    }
    final String protocolRaw = url.getProtocol();
    if ((protocolRaw == null) || protocolRaw.isEmpty()) {
      return null;
    }
    final String protocol = protocolRaw.toLowerCase(Locale.ROOT);
    final String hostRaw = url.getHost();
    if ((hostRaw == null) || hostRaw.isEmpty()) {
      return null;
    }
    String normalizedHost = hostRaw.toLowerCase(Locale.ROOT);
    while (normalizedHost.endsWith(".")) {
      normalizedHost = normalizedHost.substring(0, normalizedHost.length() - 1);
    }
    if (normalizedHost.isEmpty()) {
      return null;
    }
    final String siteHost;
    if (isIpLiteral(normalizedHost) || (normalizedHost.indexOf('.') == -1)) {
      siteHost = normalizedHost;
    } else {
      final Collection<String> possibleDomains = getPossibleDomains(normalizedHost);
      String registrable = normalizedHost;
      for (final String candidate : possibleDomains) {
        registrable = candidate;
      }
      siteHost = registrable;
    }
    return protocol + "://" + siteHost;
  }

  private static boolean isIpLiteral(final String host) {
    return host.startsWith("[") || (host.indexOf(':') >= 0) || isIpv4Literal(host);
  }

  private static boolean isIpv4Literal(final String host) {
    final String[] parts = host.split("\\.", -1);
    if (parts.length != 4) {
      return false;
    }
    for (int i = 0; i < 4; i++) {
      final String part = parts[i];
      if (part.isEmpty() || (part.length() > 3)) {
        return false;
      }
      int value = 0;
      for (int j = 0; j < part.length(); j++) {
        final char c = part.charAt(j);
        if ((c < '0') || (c > '9')) {
          return false;
        }
        value = (value * 10) + (c - '0');
      }
      if (value > 255) {
        return false;
      }
    }
    return true;
  }

  private static boolean isLoopbackHost(final String host) {
    final String lower = host.toLowerCase(Locale.ROOT);
    if ("localhost".equals(lower) || lower.endsWith(".localhost") || "[::1]".equals(lower) || "::1".equals(lower)) {
      return true;
    }
    return isIpv4Literal(lower) && lower.startsWith("127.");
  }

  private static String defaultSchemeForHost(final String host) {
    return isLoopbackHost(host) ? "http://" : "https://";
  }

  private static URL guessProtocol(final URL baseURL, final String spec, final String possibleHost) throws MalformedURLException {
    if (isLoopbackHost(possibleHost)) {
      return new URL(baseURL, "http://" + spec);
    } else if (DomainValidation.isLikelyHostName(possibleHost)) {
      return new URL(baseURL, "https://" + spec);
    } else {
      // TODO: Should file URLs be guessed? Probably not.
      return new URL(baseURL, "file:" + spec);
    }
  }

  public static @NonNull URL guessURL(final String spec) throws MalformedURLException {
    return guessURL(null, spec);
  }
}
