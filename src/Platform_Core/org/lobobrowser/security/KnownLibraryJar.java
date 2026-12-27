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
package org.lobobrowser.security;

import java.util.Optional;

/**
 * Registry of known third-party library JARs used by gngr, keyed by
 * version-agnostic artifact base name(s) and runtime scope.
 * <p>
 * This enum must not reference {@code LocalSecurityPolicy},
 * {@code ExtensionManager}, {@code StorageManager}, or {@code PlatformInit}
 * to avoid class-initialization cycles during startup.
 */
public enum KnownLibraryJar {
  // ext/ runtime libraries (src/XAMJ_Build/ext/)
  SLF4J_API(Scope.EXT_LIB, "slf4j-api"),
  JSTYLEPARSER(Scope.EXT_LIB, "jstyleparser"),
  SAC(Scope.EXT_LIB, "sac"),
  RHINO(Scope.EXT_LIB, "js", "rhino"),
  ANTLR4_RUNTIME(Scope.EXT_LIB, "antlr4-runtime"),
  UNBESCAPE(Scope.EXT_LIB, "unbescape"),
  JSTYLE_DOM_BRIDGE(Scope.EXT_LIB, "jstyleDomBridge"),

  // Core runtime libraries (src/Platform_Core/lib/)
  H2(Scope.CORE_LIB, "h2"),
  JOOQ(Scope.CORE_LIB, "jooq"),
  OKHTTP(Scope.CORE_LIB, "okhttp-jvm", "okhttp"),
  OKIO(Scope.CORE_LIB, "okio-jvm", "okio"),
  KOTLIN_STDLIB(Scope.CORE_LIB, "kotlin-stdlib"),
  JETBRAINS_ANNOTATIONS(Scope.CORE_LIB, "annotations"),
  JAVATUPLES(Scope.CORE_LIB, "javatuples"),
  PUBLIC_SUFFIX_LIST(Scope.CORE_LIB, "public-suffix-list"),

  // Compile-time only annotations (src/XAMJ_Build/)
  JDT_ANNOTATIONS(Scope.BUILD_ONLY, "org.eclipse.jdt.annotation");

  public enum Scope {
    CORE_LIB,
    EXT_LIB,
    BUILD_ONLY
  }

  private final Scope scope;
  private final String[] baseNames;

  KnownLibraryJar(final Scope scope, final String... baseNames) {
    this.scope = scope;
    this.baseNames = baseNames;
  }

  public Scope getScope() {
    return scope;
  }

  /**
   * Extracts the JAR filename from a URL string or filesystem path, stripping
   * nested archive entry suffixes starting at {@code !/}.
   */
  public static String extractJarFileName(final String path) {
    if (path == null) {
      return "";
    }
    final int entrySeparator = path.indexOf("!/");
    final String normalized = entrySeparator == -1 ? path : path.substring(0, entrySeparator);
    final int lastSlash = Math.max(normalized.lastIndexOf('/'), normalized.lastIndexOf('\\'));
    return lastSlash == -1 ? normalized : normalized.substring(lastSlash + 1);
  }

  /**
   * Returns {@code true} if {@code fileName} is {@code <baseName>.jar} or
   * {@code <baseName>[-_]<digit>...jar}, preventing spoofed prefixes/suffixes
   * such as {@code evil-h2-1.4.196.jar} or {@code h2-evil.jar}.
   */
  public static boolean matchesArtifactFileName(final String fileName, final String baseName) {
    return extractArtifactVersion(fileName, baseName) != null;
  }

  private static String extractArtifactVersion(final String fileName, final String baseName) {
    if (fileName == null || fileName.length() <= 4
        || !fileName.regionMatches(true, fileName.length() - 4, ".jar", 0, 4)) {
      return null;
    }
    final String stem = fileName.substring(0, fileName.length() - 4);
    if (stem.equals(baseName)) {
      return "";
    }
    if (stem.length() > baseName.length() + 1 && stem.startsWith(baseName)) {
      final char sep = stem.charAt(baseName.length());
      final char next = stem.charAt(baseName.length() + 1);
      if ((sep == '-' || sep == '_') && Character.isDigit(next)) {
        return stem.substring(baseName.length() + 1);
      }
    }
    return null;
  }

  public boolean matchesFileName(final String fileName) {
    for (final String baseName : baseNames) {
      if (matchesArtifactFileName(fileName, baseName)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns the version suffix after {@code -} or {@code _} if {@code fileName}
   * matches a versioned form of this library, or {@code ""} otherwise.
   */
  public String extractVersion(final String fileName) {
    for (final String baseName : baseNames) {
      final String version = extractArtifactVersion(fileName, baseName);
      if (version != null) {
        return version;
      }
    }
    return "";
  }

  public static Optional<KnownLibraryJar> matchFileName(final String fileName) {
    for (final KnownLibraryJar library : values()) {
      if (library.matchesFileName(fileName)) {
        return Optional.of(library);
      }
    }
    return Optional.empty();
  }

  public static Optional<KnownLibraryJar> matchPath(final String path) {
    return matchFileName(extractJarFileName(path));
  }

  public static Optional<KnownLibraryJar> matchExtLibrary(final String fileName) {
    return matchFileName(fileName).filter(library -> library.scope == Scope.EXT_LIB);
  }
}
