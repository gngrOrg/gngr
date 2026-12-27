package org.lobobrowser.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FilePermission;
import java.io.IOException;
import java.net.SocketPermission;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.security.CodeSource;
import java.security.PermissionCollection;
import java.security.cert.Certificate;
import java.util.EnumSet;
import java.util.Optional;
import java.util.PropertyPermission;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LocalSecurityPolicyTest {

  private static PermissionCollection permissionsFor(final URL url) {
    return LocalSecurityPolicy.getInstance().getPermissions(new CodeSource(url, (Certificate[]) null));
  }

  private static PermissionCollection permissionsForFile(final String path) throws Exception {
    return permissionsFor(new File(path).getAbsoluteFile().toURI().toURL());
  }

  private static File locateRepoDir(final String relativePath) {
    final File fromRoot = new File(relativePath);
    if (fromRoot.isDirectory()) {
      return fromRoot;
    }
    final File fromSubdir = new File("..", relativePath);
    assertTrue(fromSubdir.isDirectory(), "Could not locate directory: " + relativePath);
    return fromSubdir;
  }

  @ParameterizedTest
  @ValueSource(strings = { "js.jar", "js-1.9.2.jar", "rhino-1.9.2.jar" })
  void jsJarGetsExpectedRhinoPermissions(final String jarName) throws Exception {
    final PermissionCollection permissions = permissionsForFile(jarName);

    assertTrue(permissions.implies(new PropertyPermission("rhino.debugConfig", "read")));
    assertTrue(permissions.implies(new PropertyPermission("java.vm.name", "read")));
    assertTrue(permissions.implies(new PropertyPermission("line.separator", "read")));
    assertTrue(permissions.implies(new PropertyPermission("rhino.stack.style", "read")));
    assertTrue(permissions.implies(new RuntimePermission("getClassLoader")));

    // Required on JDK 11+ (e.g. System.getProperties() and Rhino config/env lookups)
    assertTrue(permissions.implies(new PropertyPermission("*", "read,write")));
    assertTrue(permissions.implies(new RuntimePermission("getenv.*")));
    assertTrue(permissions.implies(new FilePermission("rhino.config", "read")));
    assertTrue(permissions.implies(new FilePermission("rhino-test.config", "read")));

    // Ensure Rhino still does not receive unrelated privileged permissions
    assertFalse(permissions.implies(new RuntimePermission("createClassLoader")));
    assertFalse(permissions.implies(new RuntimePermission("exitVM")));
    assertFalse(permissions.implies(new FilePermission("<<ALL FILES>>", "read")));
    assertFalse(permissions.implies(new SocketPermission("*", "connect")));
  }

  @Test
  void okHttpJarsMatchVersionAgnosticallyWithMinimalPermissions() throws Exception {
    final PermissionCollection okHttpPerms = permissionsForFile("okhttp-jvm-5.6.0.jar");
    assertTrue(okHttpPerms.implies(new PropertyPermission("okhttp.debug", "read")));
    assertTrue(okHttpPerms.implies(new PropertyPermission("java.specification.version", "read")));
    assertTrue(okHttpPerms.implies(new RuntimePermission("modifyThread")));
    assertFalse(okHttpPerms.implies(new PropertyPermission("*", "read,write")));

    final PermissionCollection okioPerms = permissionsForFile("okio-jvm-3.19.0.jar");
    assertTrue(okioPerms.implies(new RuntimePermission("modifyThread")));
    assertFalse(okioPerms.implies(new PropertyPermission("*", "read,write")));

    final PermissionCollection kotlinPerms = permissionsForFile("kotlin-stdlib-2.2.0.jar");
    assertTrue(kotlinPerms.implies(new PropertyPermission("java.specification.version", "read")));
    assertFalse(kotlinPerms.implies(new PropertyPermission("*", "read,write")));
  }

  @ParameterizedTest
  @ValueSource(strings = { "h2-1.4.196.jar", "h2-2.2.224.jar", "h2.jar" })
  void h2MatchesVersionAgnostically(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);

    assertTrue(perms.implies(new PropertyPermission("h2.baseDir", "read")));
    assertTrue(perms.implies(new PropertyPermission("file.encoding", "read")));
    assertTrue(perms.implies(new RuntimePermission("shutdownHooks")));
    assertFalse(perms.implies(new PropertyPermission("*", "read,write")));
  }

  @ParameterizedTest
  @ValueSource(strings = { "jooq-3.4.2.jar", "jooq-3.19.0.jar" })
  void jooqMatchesVersionAgnostically(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);

    assertTrue(perms.implies(new PropertyPermission("org.jooq.settings", "read")));
    assertFalse(perms.implies(new PropertyPermission("*", "read,write")));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "slf4j-api-1.7.25.jar",
      "slf4j-api-2.0.16.jar",
      "jstyleparser-4.0.3-SNAPSHOT.jar",
      "jstyleparser-4.1.0.jar"
  })
  void slf4jAndJstyleParserMatchVersionAgnostically(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);

    assertTrue(perms.implies(new PropertyPermission("slf4j.detectLoggerNameMismatch", "read")));
    assertTrue(perms.implies(new PropertyPermission("java.vendor.url", "read")));
    assertFalse(perms.implies(new PropertyPermission("*", "read,write")));
  }

  @ParameterizedTest
  @ValueSource(strings = { "sac.jar", "sac-1.3.jar" })
  void sacMatchesVersionAgnostically(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);

    assertTrue(perms.implies(new PropertyPermission("org.w3c.css.sac.parser", "read")));
    assertFalse(perms.implies(new PropertyPermission("*", "read,write")));
  }

  @ParameterizedTest
  @ValueSource(strings = { "antlr4-runtime-4.13.2.jar", "antlr4-runtime-4.14.0.jar" })
  void antlr4RuntimeGetsOnlyLineSeparatorPermission(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);

    assertTrue(perms.implies(new PropertyPermission("line.separator", "read")));
    assertFalse(perms.implies(new RuntimePermission("getenv.*")));
    assertFalse(perms.implies(new RuntimePermission("getenv.TURN_OFF_LR_LOOP_ENTRY_BRANCH_OPT")));
    assertFalse(perms.implies(new FilePermission("<<ALL FILES>>", "read")));
    assertFalse(perms.implies(new PropertyPermission("*", "read,write")));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "unbescape-1.1.5.RELEASE.jar",
      "unbescape-1.2.0.jar",
      "jstyleDomBridge.jar",
      "jstyleDomBridge-1.0.jar"
  })
  void auditedPureExtJarsReceiveNoExtraPermissions(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);
    assertFalse(perms.elements().hasMoreElements());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "evil-h2-1.4.196.jar",
      "h2-evil.jar",
      "jstyleparser-backup.jar",
      "evil-core.jar",
      "unknown-1.0.jar"
  })
  void spoofedAndUnknownJarNamesReceiveNoPermissions(final String jarName) throws Exception {
    final PermissionCollection perms = permissionsForFile(jarName);
    assertFalse(perms.elements().hasMoreElements());
  }

  @Test
  void nestedArchiveUrlsMatchKnownLibraryJarPermissions() throws Exception {
    final String fileUrl = new File("jstyleparser-4.1.0.jar").getAbsoluteFile().toURI().toURL().toExternalForm();
    final URL jarSchemeUrl = new URL("jar:" + fileUrl + "!/");
    final PermissionCollection jarPerms = permissionsFor(jarSchemeUrl);
    assertTrue(jarPerms.implies(new PropertyPermission("slf4j.detectLoggerNameMismatch", "read")));
    assertTrue(jarPerms.implies(new PropertyPermission("java.vendor.url", "read")));

    final String zipEntrySpec = "zipentry://bundle.jar/jstyleparser-4.1.0.jar!/";
    assertEquals(Optional.of(KnownLibraryJar.JSTYLEPARSER), KnownLibraryJar.matchPath(zipEntrySpec));
    final URL zipEntryUrl = new URL(null, zipEntrySpec, new URLStreamHandler() {
      @Override
      protected URLConnection openConnection(final URL u) throws IOException {
        throw new IOException("Not used in test");
      }
    });
    final PermissionCollection zipPerms = permissionsFor(zipEntryUrl);
    assertTrue(zipPerms.implies(new PropertyPermission("slf4j.detectLoggerNameMismatch", "read")));
    assertTrue(zipPerms.implies(new PropertyPermission("java.vendor.url", "read")));
  }

  @Test
  void knownLibraryJarInsideModuleNamedDirectoryDoesNotGetCorePermissions() throws Exception {
    final PermissionCollection perms = permissionsForFile("HTML_Renderer/unbescape-1.1.5.RELEASE.jar");
    assertFalse(perms.elements().hasMoreElements());
    assertFalse(perms.implies(new RuntimePermission("createClassLoader")));
  }

  @Test
  void allRepositoryRuntimeJarsMatchUniqueKnownLibraryJarEntries() {
    assertDirectoryMatchesScope("src/XAMJ_Build/ext", KnownLibraryJar.Scope.EXT_LIB);
    assertDirectoryMatchesScope("src/Platform_Core/lib", KnownLibraryJar.Scope.CORE_LIB);
  }

  private static void assertDirectoryMatchesScope(final String relativeDir, final KnownLibraryJar.Scope expectedScope) {
    final File dir = locateRepoDir(relativeDir);
    final File[] jars = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".jar"));
    assertTrue(jars != null && jars.length > 0, "Expected JARs in " + dir);

    final Set<KnownLibraryJar> seen = EnumSet.noneOf(KnownLibraryJar.class);
    for (final File jar : jars) {
      final Optional<KnownLibraryJar> match = KnownLibraryJar.matchFileName(jar.getName());
      assertTrue(match.isPresent(), "Unlisted JAR in " + relativeDir + ": " + jar.getName());
      final KnownLibraryJar library = match.get();
      assertEquals(expectedScope, library.getScope(),
          "Unexpected scope for " + jar.getName() + " in " + relativeDir);
      assertTrue(seen.add(library), "Duplicate JAR for " + library + " in " + relativeDir + ": " + jar.getName());
    }

    final Set<KnownLibraryJar> expected = EnumSet.noneOf(KnownLibraryJar.class);
    for (final KnownLibraryJar library : KnownLibraryJar.values()) {
      if (library.getScope() == expectedScope) {
        expected.add(library);
      }
    }
    assertEquals(expected, seen, "Mismatch between " + relativeDir + " and KnownLibraryJar " + expectedScope);
  }
}
