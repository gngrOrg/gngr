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
package org.lobobrowser.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lobobrowser.security.KnownLibraryJar;

class ExtensionManagerTest {

  private static File createEmptyJar(final Path dir, final String fileName) throws IOException {
    final File jarFile = dir.resolve(fileName).toFile();
    try (final JarOutputStream jos = new JarOutputStream(new FileOutputStream(jarFile))) {
      jos.flush();
    }
    return jarFile;
  }

  private static File createExtensionJar(final Path dir, final String fileName, final String extClass) throws IOException {
    final File jarFile = dir.resolve(fileName).toFile();
    try (final JarOutputStream jos = new JarOutputStream(new FileOutputStream(jarFile))) {
      jos.putNextEntry(new JarEntry("gngr-extension.properties"));
      final String props = "extension.class=" + extClass + "\n";
      jos.write(props.getBytes(StandardCharsets.UTF_8));
      jos.closeEntry();
    }
    return jarFile;
  }

  private static File createExtensionDir(final Path parent, final String dirName, final String extClass) throws IOException {
    final Path dir = Files.createDirectory(parent.resolve(dirName));
    Files.writeString(dir.resolve("gngr-extension.properties"), "extension.class=" + extClass + "\n",
        StandardCharsets.UTF_8);
    return dir.toFile();
  }

  private static Set<String> fileNamesOfUrls(final List<URL> urls) {
    return urls.stream()
        .map(url -> new File(url.getPath()).getName())
        .collect(Collectors.toSet());
  }

  private static Set<String> fileNamesOfFiles(final List<File> files) {
    return files.stream()
        .map(File::getName)
        .collect(Collectors.toSet());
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

  @Test
  void loadsAllAllowedExtLibrariesIncludingUpgradedVersions(@TempDir final Path tempDir) throws IOException {
    createEmptyJar(tempDir, "slf4j-api-2.0.16.jar");
    createEmptyJar(tempDir, "jstyleparser-4.1.0.jar");
    createEmptyJar(tempDir, "sac-1.3.jar");
    createEmptyJar(tempDir, "js-1.9.2.jar");
    createEmptyJar(tempDir, "antlr4-runtime-4.14.0.jar");
    createEmptyJar(tempDir, "unbescape-1.2.0.jar");
    createEmptyJar(tempDir, "jstyleDomBridge-1.0.jar");

    final ExtensionManager.DiscoveryResult result = ExtensionManager.discoverExtensionsAndLibraries(
        new File[] { tempDir.toFile() }, new File[0]);

    assertEquals(7, result.libraryURLs.size());
    assertTrue(result.skippedStrayFiles.isEmpty());
    assertTrue(result.skippedDuplicateFiles.isEmpty());
    assertEquals(
        Set.of(
            "slf4j-api-2.0.16.jar",
            "jstyleparser-4.1.0.jar",
            "sac-1.3.jar",
            "js-1.9.2.jar",
            "antlr4-runtime-4.14.0.jar",
            "unbescape-1.2.0.jar",
            "jstyleDomBridge-1.0.jar"),
        fileNamesOfUrls(result.libraryURLs));
  }

  @Test
  void skipsStrayJarsCoreLibsAndNonExtensionDirsInExtDir(@TempDir final Path tempDir) throws IOException {
    createEmptyJar(tempDir, "sac.jar");
    createEmptyJar(tempDir, "junit-platform-console-standalone-1.11.4.jar");
    createEmptyJar(tempDir, "backup.jar");
    createEmptyJar(tempDir, "jstyleparser-backup.jar");
    createEmptyJar(tempDir, "h2-1.4.196.jar");
    Files.createDirectory(tempDir.resolve("stray-dir"));

    final ExtensionManager.DiscoveryResult result = ExtensionManager.discoverExtensionsAndLibraries(
        new File[] { tempDir.toFile() }, new File[0]);

    assertEquals(Set.of("sac.jar"), fileNamesOfUrls(result.libraryURLs));
    assertEquals(
        Set.of(
            "junit-platform-console-standalone-1.11.4.jar",
            "backup.jar",
            "jstyleparser-backup.jar",
            "h2-1.4.196.jar",
            "stray-dir"),
        fileNamesOfFiles(result.skippedStrayFiles));
    assertTrue(result.skippedDuplicateFiles.isEmpty());
  }

  @Test
  void deduplicatesMultipleVersionsKeepingNewerAndVersionedJars(@TempDir final Path tempDir) throws IOException {
    createEmptyJar(tempDir, "jstyleparser-4.0.2-SNAPSHOT.jar");
    createEmptyJar(tempDir, "jstyleparser-4.0.3-SNAPSHOT.jar");
    createEmptyJar(tempDir, "antlr4-runtime-4.13.1.jar");
    createEmptyJar(tempDir, "antlr4-runtime-4.13.2.jar");
    createEmptyJar(tempDir, "js.jar");
    createEmptyJar(tempDir, "js-1.9.2.jar");

    final ExtensionManager.DiscoveryResult result = ExtensionManager.discoverExtensionsAndLibraries(
        new File[] { tempDir.toFile() }, new File[0]);

    assertEquals(
        Set.of("jstyleparser-4.0.3-SNAPSHOT.jar", "antlr4-runtime-4.13.2.jar", "js-1.9.2.jar"),
        fileNamesOfUrls(result.libraryURLs));
    assertEquals(
        Set.of("jstyleparser-4.0.2-SNAPSHOT.jar", "antlr4-runtime-4.13.1.jar", "js.jar"),
        fileNamesOfFiles(result.skippedDuplicateFiles));
    assertTrue(result.skippedStrayFiles.isEmpty());
  }

  @Test
  void loadsValidExtensionsFromDirsAndJarsAndSkipsDuplicateIds(@TempDir final Path tempDir) throws IOException {
    final Path dirA = Files.createDirectory(tempDir.resolve("extA"));
    final Path dirB = Files.createDirectory(tempDir.resolve("extB"));
    createExtensionDir(dirA, "sampleExt", "example.SampleExt");
    createExtensionJar(dirA, "plugin.jar", "example.PluginExt");
    createExtensionJar(dirB, "sampleExt.jar", "example.DuplicateSampleExt");

    final ExtensionManager.DiscoveryResult result = ExtensionManager.discoverExtensionsAndLibraries(
        new File[] { dirA.toFile(), dirB.toFile() }, new File[0]);

    final Set<String> extIds = result.extensions.stream()
        .map(Extension::getId)
        .collect(Collectors.toSet());
    assertEquals(Set.of("sampleExt", "plugin"), extIds);
    assertEquals(Set.of("sampleExt.jar"), fileNamesOfFiles(result.skippedDuplicateFiles));
    assertTrue(result.libraryURLs.isEmpty());
    assertTrue(result.skippedStrayFiles.isEmpty());
  }

  @Test
  void acceptsExplicitExtFilesAndDeduplicatesExtLibrariesAcrossSources(@TempDir final Path tempDir) throws IOException {
    final Path extDir = Files.createDirectory(tempDir.resolve("ext"));
    final Path extraDir = Files.createDirectory(tempDir.resolve("extra"));
    createEmptyJar(extDir, "jstyleparser-4.0.2-SNAPSHOT.jar");
    final File explicitNewerJstyle = createEmptyJar(extraDir, "jstyleparser-4.0.3-SNAPSHOT.jar");
    final File htmlRendererBin = Files.createDirectory(extraDir.resolve("HTML_Renderer_bin")).toFile();
    final File customJar = createEmptyJar(extraDir, "custom-explicit.jar");

    final ExtensionManager.DiscoveryResult result = ExtensionManager.discoverExtensionsAndLibraries(
        new File[] { extDir.toFile() },
        new File[] { explicitNewerJstyle, htmlRendererBin, customJar });

    final Set<String> loaded = fileNamesOfUrls(result.libraryURLs);
    assertEquals(
        Set.of("jstyleparser-4.0.3-SNAPSHOT.jar", "HTML_Renderer_bin", "custom-explicit.jar"),
        loaded);
    assertFalse(loaded.contains("jstyleparser-4.0.2-SNAPSHOT.jar"));
    assertEquals(Set.of("jstyleparser-4.0.2-SNAPSHOT.jar"), fileNamesOfFiles(result.skippedDuplicateFiles));
    assertTrue(result.skippedStrayFiles.isEmpty());
  }

  @Test
  void repositoryExtDirectoryLoadsCleanlyWithNoStraysOrDuplicates() {
    final File extDir = locateRepoDir("src/XAMJ_Build/ext");
    final ExtensionManager.DiscoveryResult result = ExtensionManager.discoverExtensionsAndLibraries(
        new File[] { extDir }, new File[0]);

    assertEquals(7, result.libraryURLs.size());
    assertTrue(result.skippedStrayFiles.isEmpty(), "Unexpected stray files: " + result.skippedStrayFiles);
    assertTrue(result.skippedDuplicateFiles.isEmpty(), "Unexpected duplicate files: " + result.skippedDuplicateFiles);
    for (final URL url : result.libraryURLs) {
      assertTrue(KnownLibraryJar.matchExtLibrary(new File(url.getPath()).getName()).isPresent(),
          "Unexpected library URL: " + url);
    }
  }
}
