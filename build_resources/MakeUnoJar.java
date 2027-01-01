/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Packages a canonical, byte-reproducible Uno fat JAR directly from the Uno
 * launcher JAR, compiled module output directories, and dependency JARs.
 * <p>
 * Usage:
 * <pre>
 * java build_resources/MakeUnoJar.java \
 *   --output &lt;path&gt; \
 *   --uno-jar &lt;path&gt; \
 *   --flat-extensions &lt;path&gt; \
 *   --main-class &lt;fqcn&gt; \
 *   --module &lt;name&gt;=&lt;dir1&gt;[,&lt;dir2&gt;,...] \
 *   [--lib-dir &lt;dir&gt;]... \
 *   [--timestamp &lt;epoch-seconds&gt;]
 * </pre>
 */
public final class MakeUnoJar {
  private static final String META_INF_DIR = "META-INF/";
  private static final String MANIFEST_ENTRY = "META-INF/MANIFEST.MF";
  private static final String FLAT_EXTENSIONS_ENTRY = "flat-extensions";
  private static final String UNO_CONFIG_ENTRY = "unoConfig";
  private static final String UNO_MODULE_PREFIX = "uno$$$";

  // 1980-02-01T00:00:00Z: safely inside DOS ZIP range in every timezone.
  private static final long DEFAULT_EPOCH_SECONDS = 318211200L;
  // 1980-01-01T00:00:00Z .. 2099-12-31T23:59:58Z
  private static final long MIN_DOS_EPOCH_SECONDS = 315532800L;
  private static final long MAX_DOS_EPOCH_SECONDS = 4102444798L;

  private static final byte[] JAR_MAGIC_EXTRA = new byte[] { (byte) 0xFE, (byte) 0xCA, 0x00, 0x00 };
  // Explicit CRLF is required by the JAR manifest specification; do not use a text block.
  private static final byte[] MANIFEST_BYTES =
      ("Manifest-Version: 1.0\r\nMain-Class: uno.Uno\r\n\r\n").getBytes(StandardCharsets.UTF_8);

  private static final int COPY_BUFFER_SIZE = 8192;

  private MakeUnoJar() {
  }

  public static void main(final String[] args) throws Exception {
    final Config config = parseArgs(args);
    final long normalizedEpoch = resolveTimestamp(config.timestampArg);
    final LocalDateTime canonicalUtcTime =
        LocalDateTime.ofInstant(Instant.ofEpochSecond(normalizedEpoch), ZoneOffset.UTC);

    final List<ZipFile> openZipFiles = new ArrayList<>();
    try {
      final Set<String> dirEntries = new HashSet<>();
      final Map<String, EntrySource> fileEntries = new HashMap<>();
      final List<String> unoConfigEntries = new ArrayList<>();
      final Set<String> usedContainerNames = new HashSet<>();

      addUnoLauncherEntries(config.unoJar, openZipFiles, dirEntries, fileEntries);
      addFlatExtensionsEntry(config.flatExtensions, dirEntries, fileEntries);

      for (final ModuleSpec module : config.modules) {
        if (!usedContainerNames.add(module.name)) {
          throw new IllegalArgumentException("Duplicate module name: " + module.name);
        }
        unoConfigEntries.add(module.name);
        addModuleEntries(module, dirEntries, fileEntries);
      }

      final List<LibrarySpec> libraries = collectLibraries(config.libDirs, usedContainerNames);
      libraries.sort((final LibrarySpec a, final LibrarySpec b) -> compareUtf8(a.name, b.name));
      for (final LibrarySpec lib : libraries) {
        unoConfigEntries.add(lib.name);
        addLibraryEntries(lib, openZipFiles, dirEntries, fileEntries);
      }

      addUnoConfigEntry(config.mainClass, unoConfigEntries, dirEntries, fileEntries);

      // META-INF/ and META-INF/MANIFEST.MF are always emitted first with canonical headers.
      dirEntries.remove(META_INF_DIR);
      fileEntries.remove(MANIFEST_ENTRY);

      final int entryCount = writeCanonicalJar(
          config.output,
          canonicalUtcTime,
          dirEntries,
          fileEntries);

      System.out.printf("Wrote %s (%d entries, timestamp %sZ)%n",
          config.output, entryCount, canonicalUtcTime);
    } finally {
      closeQuietly(openZipFiles);
    }
  }

  private static Config parseArgs(final String[] args) {
    Path output = null;
    Path unoJar = null;
    Path flatExtensions = null;
    String mainClass = null;
    final List<ModuleSpec> modules = new ArrayList<>();
    final List<Path> libDirs = new ArrayList<>();
    String timestampArg = null;

    for (int i = 0; i < args.length; i++) {
      final String arg = args[i];
      switch (arg) {
        case "--output" -> output = Path.of(requireArgValue(args, ++i, "--output"));
        case "--uno-jar" -> unoJar = Path.of(requireArgValue(args, ++i, "--uno-jar"));
        case "--flat-extensions" -> flatExtensions = Path.of(requireArgValue(args, ++i, "--flat-extensions"));
        case "--main-class" -> mainClass = requireArgValue(args, ++i, "--main-class");
        case "--module" -> modules.add(parseModuleSpec(requireArgValue(args, ++i, "--module")));
        case "--lib-dir" -> libDirs.add(Path.of(requireArgValue(args, ++i, "--lib-dir")));
        case "--timestamp" -> timestampArg = requireArgValue(args, ++i, "--timestamp");
        default -> throw new IllegalArgumentException("""
            Unknown argument: %s
            Expected --output, --uno-jar, --flat-extensions, --main-class, \
            --module, --lib-dir, or --timestamp.""".formatted(arg));
      }
    }

    if (output == null) {
      throw new IllegalArgumentException("Missing required argument: --output");
    }
    if (unoJar == null) {
      throw new IllegalArgumentException("Missing required argument: --uno-jar");
    }
    if (flatExtensions == null) {
      throw new IllegalArgumentException("Missing required argument: --flat-extensions");
    }
    if (mainClass == null || mainClass.isBlank()) {
      throw new IllegalArgumentException("Missing required argument: --main-class");
    }
    if (modules.isEmpty()) {
      throw new IllegalArgumentException("At least one --module argument is required");
    }

    requireRegularFile(unoJar, "--uno-jar");
    requireRegularFile(flatExtensions, "--flat-extensions");
    for (final ModuleSpec module : modules) {
      for (final Path dir : module.dirs) {
        requireDirectory(dir, "--module " + module.name);
      }
    }
    for (final Path libDir : libDirs) {
      requireDirectory(libDir, "--lib-dir");
    }

    return new Config(output, unoJar, flatExtensions, mainClass, modules, libDirs, timestampArg);
  }

  private static String requireArgValue(final String[] args, final int index, final String flag) {
    if (index >= args.length) {
      throw new IllegalArgumentException("Missing value for " + flag);
    }
    return args[index];
  }

  private static ModuleSpec parseModuleSpec(final String spec) {
    final int eqIdx = spec.indexOf('=');
    if (eqIdx <= 0 || eqIdx == spec.length() - 1) {
      throw new IllegalArgumentException(
          "Invalid --module value (expected <name>=<dir1>[,<dir2>,...]): " + spec);
    }
    final String name = spec.substring(0, eqIdx);
    validateContainerName(name, "--module");

    final String[] rawDirs = spec.substring(eqIdx + 1).split(",", -1);
    final List<Path> dirs = new ArrayList<>(rawDirs.length);
    for (final String rawDir : rawDirs) {
      if (rawDir.isEmpty()) {
        throw new IllegalArgumentException("Empty directory path in --module " + name);
      }
      dirs.add(Path.of(rawDir));
    }
    return new ModuleSpec(name, List.copyOf(dirs));
  }

  private static void validateContainerName(final String name, final String context) {
    if (name.isEmpty() || ".".equals(name) || "..".equals(name)
        || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) {
      throw new IllegalArgumentException("Invalid container name for " + context + ": " + name);
    }
  }

  private static void requireRegularFile(final Path path, final String context) {
    if (!Files.isRegularFile(path)) {
      throw new IllegalArgumentException("Missing or non-file path for " + context + ": " + path);
    }
  }

  private static void requireDirectory(final Path path, final String context) {
    if (!Files.isDirectory(path)) {
      throw new IllegalArgumentException("Missing or non-directory path for " + context + ": " + path);
    }
  }

  private static long resolveTimestamp(final String timestampArg) {
    final String raw;
    final String source;
    if (timestampArg != null) {
      raw = timestampArg.trim();
      source = "--timestamp";
    } else {
      final String env = System.getenv("SOURCE_DATE_EPOCH");
      if (env != null && !env.isBlank()) {
        raw = env.trim();
        source = "SOURCE_DATE_EPOCH";
      } else {
        return DEFAULT_EPOCH_SECONDS;
      }
    }

    final long parsed;
    try {
      parsed = Long.parseLong(raw);
    } catch (final NumberFormatException e) {
      throw new IllegalArgumentException("Invalid epoch seconds in " + source + ": " + raw, e);
    }

    if (parsed < MIN_DOS_EPOCH_SECONDS || parsed > MAX_DOS_EPOCH_SECONDS) {
      throw new IllegalArgumentException(
          "Timestamp out of DOS ZIP range (1980-01-01..2099-12-31) in " + source + ": " + parsed);
    }

    // DOS ZIP timestamps have 2-second granularity; round odd seconds down to even.
    return parsed & ~1L;
  }

  private static void addUnoLauncherEntries(
      final Path unoJar,
      final List<ZipFile> openZipFiles,
      final Set<String> dirEntries,
      final Map<String, EntrySource> fileEntries) throws IOException {
    final ZipFile zipFile = new ZipFile(unoJar.toFile(), StandardCharsets.UTF_8);
    openZipFiles.add(zipFile);

    final Enumeration<? extends ZipEntry> entries = zipFile.entries();
    while (entries.hasMoreElements()) {
      final ZipEntry entry = entries.nextElement();
      final String normalized = normalizeAndValidateEntryName(entry.getName(), entry.isDirectory(), unoJar.toString());
      if (entry.isDirectory()) {
        final String dirPath = normalized + "/";
        if (META_INF_DIR.equals(dirPath)) {
          continue;
        }
        dirEntries.add(dirPath);
        addAncestorDirs(dirPath, dirEntries);
      } else {
        if (MANIFEST_ENTRY.equals(normalized)) {
          continue;
        }
        final EntrySource previous = fileEntries.putIfAbsent(normalized, zipEntrySource(zipFile, entry));
        if (previous != null) {
          throw new IllegalArgumentException("Duplicate entry in --uno-jar: " + normalized);
        }
        addAncestorDirs(normalized, dirEntries);
      }
    }
  }

  private static void addFlatExtensionsEntry(
      final Path flatExtensions,
      final Set<String> dirEntries,
      final Map<String, EntrySource> fileEntries) throws IOException {
    if (fileEntries.containsKey(FLAT_EXTENSIONS_ENTRY) || dirEntries.contains(FLAT_EXTENSIONS_ENTRY + "/")) {
      throw new IllegalArgumentException("Entry collision for " + FLAT_EXTENSIONS_ENTRY);
    }
    final byte[] bytes = Files.readAllBytes(flatExtensions);
    fileEntries.put(FLAT_EXTENSIONS_ENTRY, byteArraySource(bytes));
  }

  private static void addModuleEntries(
      final ModuleSpec module,
      final Set<String> dirEntries,
      final Map<String, EntrySource> fileEntries) throws IOException {
    final String rootDir = UNO_MODULE_PREFIX + module.name + "/";
    dirEntries.add(rootDir);

    for (final Path dir : module.dirs) {
      final List<Path> files = new ArrayList<>();
      try (final Stream<Path> stream = Files.walk(dir)) {
        stream.filter(Files::isRegularFile).forEach(files::add);
      }
      for (final Path file : files) {
        final String relPath = toRelativeZipPath(dir, file);
        final String normalized = normalizeAndValidateEntryName(relPath, false, file.toString());
        final String fullEntry = rootDir + normalized;
        // First directory wins on duplicates, matching Ant's duplicate="preserve".
        if (fileEntries.putIfAbsent(fullEntry, fileSource(file)) == null) {
          addAncestorDirs(fullEntry, dirEntries);
        }
      }
    }
  }

  private static List<LibrarySpec> collectLibraries(
      final List<Path> libDirs,
      final Set<String> usedContainerNames) throws IOException {
    final List<LibrarySpec> libraries = new ArrayList<>();
    for (final Path libDir : libDirs) {
      try (final Stream<Path> stream = Files.list(libDir)) {
        final List<Path> jarPaths = stream
            .filter(Files::isRegularFile)
            .filter((final Path p) -> p.getFileName().toString().endsWith(".jar"))
            .toList();
        for (final Path jarPath : jarPaths) {
          final String fileName = jarPath.getFileName().toString();
          final String libName = fileName.substring(0, fileName.length() - 4);
          validateContainerName(libName, jarPath.toString());
          if (!usedContainerNames.add(libName)) {
            throw new IllegalArgumentException(
                "Duplicate module/library name '" + libName + "' from " + jarPath);
          }
          libraries.add(new LibrarySpec(libName, jarPath));
        }
      }
    }
    return libraries;
  }

  private static void addLibraryEntries(
      final LibrarySpec lib,
      final List<ZipFile> openZipFiles,
      final Set<String> dirEntries,
      final Map<String, EntrySource> fileEntries) throws IOException {
    final String rootDir = UNO_MODULE_PREFIX + lib.name + "/";
    dirEntries.add(rootDir);

    final ZipFile zipFile = new ZipFile(lib.jarPath.toFile(), StandardCharsets.UTF_8);
    openZipFiles.add(zipFile);

    final Enumeration<? extends ZipEntry> entries = zipFile.entries();
    while (entries.hasMoreElements()) {
      final ZipEntry entry = entries.nextElement();
      final String normalized = normalizeAndValidateEntryName(
          entry.getName(), entry.isDirectory(), lib.jarPath.toString());
      final String fullEntry = rootDir + normalized;
      if (entry.isDirectory()) {
        final String dirPath = fullEntry + "/";
        dirEntries.add(dirPath);
        addAncestorDirs(dirPath, dirEntries);
      } else {
        final EntrySource previous = fileEntries.putIfAbsent(fullEntry, zipEntrySource(zipFile, entry));
        if (previous != null) {
          throw new IllegalArgumentException("Duplicate entry in " + lib.jarPath + ": " + normalized);
        }
        addAncestorDirs(fullEntry, dirEntries);
      }
    }
  }

  private static void addUnoConfigEntry(
      final String mainClass,
      final List<String> unoConfigEntries,
      final Set<String> dirEntries,
      final Map<String, EntrySource> fileEntries) {
    if (fileEntries.containsKey(UNO_CONFIG_ENTRY) || dirEntries.contains(UNO_CONFIG_ENTRY + "/")) {
      throw new IllegalArgumentException("Entry collision for " + UNO_CONFIG_ENTRY);
    }
    final StringBuilder sb = new StringBuilder();
    sb.append(mainClass).append('\n');
    for (final String name : unoConfigEntries) {
      sb.append(name).append('\n');
    }
    fileEntries.put(UNO_CONFIG_ENTRY, byteArraySource(sb.toString().getBytes(StandardCharsets.UTF_8)));
  }

  private static String toRelativeZipPath(final Path root, final Path file) {
    final Path relative = root.relativize(file);
    final StringBuilder sb = new StringBuilder();
    final int count = relative.getNameCount();
    for (int i = 0; i < count; i++) {
      if (i > 0) {
        sb.append('/');
      }
      sb.append(relative.getName(i).toString());
    }
    return sb.toString();
  }

  private static String normalizeAndValidateEntryName(
      final String rawName,
      final boolean isDirectory,
      final String origin) {
    if (rawName == null || rawName.isEmpty()) {
      throw new IllegalArgumentException("Empty ZIP entry name in " + origin);
    }
    if (rawName.indexOf('\\') >= 0) {
      throw new IllegalArgumentException("Backslash in ZIP entry name '" + rawName + "' in " + origin);
    }
    if (rawName.startsWith("/")) {
      throw new IllegalArgumentException("Leading slash in ZIP entry name '" + rawName + "' in " + origin);
    }
    final String stripped;
    if (isDirectory && rawName.endsWith("/")) {
      stripped = rawName.substring(0, rawName.length() - 1);
    } else {
      if (rawName.endsWith("/")) {
        throw new IllegalArgumentException("File entry ends with '/' ('" + rawName + "') in " + origin);
      }
      stripped = rawName;
    }
    if (stripped.isEmpty()) {
      throw new IllegalArgumentException("Invalid ZIP entry name '" + rawName + "' in " + origin);
    }
    final String[] segments = stripped.split("/", -1);
    for (final String segment : segments) {
      if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
        throw new IllegalArgumentException("Invalid path segment in ZIP entry '" + rawName + "' in " + origin);
      }
    }
    return stripped;
  }

  private static void addAncestorDirs(final String entryPath, final Set<String> dirEntries) {
    final int limit = entryPath.endsWith("/") ? entryPath.length() - 1 : entryPath.length();
    int slashIdx = entryPath.indexOf('/');
    while (slashIdx >= 0 && slashIdx < limit) {
      dirEntries.add(entryPath.substring(0, slashIdx + 1));
      slashIdx = entryPath.indexOf('/', slashIdx + 1);
    }
  }

  private static int writeCanonicalJar(
      final Path output,
      final LocalDateTime canonicalUtcTime,
      final Set<String> dirEntries,
      final Map<String, EntrySource> fileEntries) throws IOException {
    final Path parentDir = output.toAbsolutePath().getParent();
    if (parentDir != null) {
      Files.createDirectories(parentDir);
    }

    final Path tmpFile = Files.createTempFile(parentDir, ".make-uno-", ".tmp");
    int count = 0;
    try {
      try (final ZipOutputStream zos = new ZipOutputStream(
          new BufferedOutputStream(Files.newOutputStream(tmpFile)), StandardCharsets.UTF_8)) {
        zos.setLevel(Deflater.DEFAULT_COMPRESSION);

        final ZipEntry metaInfEntry = createStoredDirEntry(META_INF_DIR, canonicalUtcTime, JAR_MAGIC_EXTRA);
        zos.putNextEntry(metaInfEntry);
        zos.closeEntry();
        count++;

        final ZipEntry manifestEntry = createDeflatedFileEntry(MANIFEST_ENTRY, canonicalUtcTime);
        zos.putNextEntry(manifestEntry);
        zos.write(MANIFEST_BYTES);
        zos.closeEntry();
        count++;

        final List<String> allKeys = new ArrayList<>(dirEntries.size() + fileEntries.size());
        allKeys.addAll(dirEntries);
        allKeys.addAll(fileEntries.keySet());
        allKeys.sort(MakeUnoJar::compareUtf8);

        for (final String key : allKeys) {
          if (key.endsWith("/")) {
            zos.putNextEntry(createStoredDirEntry(key, canonicalUtcTime, null));
            zos.closeEntry();
          } else {
            zos.putNextEntry(createDeflatedFileEntry(key, canonicalUtcTime));
            fileEntries.get(key).writeTo(zos);
            zos.closeEntry();
          }
          count++;
        }
      }

      moveAtomically(tmpFile, output);
      return count;
    } catch (final IOException | RuntimeException e) {
      try {
        Files.deleteIfExists(tmpFile);
      } catch (final IOException suppressed) {
        e.addSuppressed(suppressed);
      }
      throw e;
    }
  }

  private static ZipEntry createStoredDirEntry(
      final String name,
      final LocalDateTime canonicalUtcTime,
      final byte[] extra) {
    final ZipEntry entry = new ZipEntry(name);
    entry.setMethod(ZipEntry.STORED);
    entry.setSize(0L);
    entry.setCompressedSize(0L);
    entry.setCrc(0L);
    entry.setTimeLocal(canonicalUtcTime);
    entry.setExtra(extra);
    return entry;
  }

  private static ZipEntry createDeflatedFileEntry(
      final String name,
      final LocalDateTime canonicalUtcTime) {
    final ZipEntry entry = new ZipEntry(name);
    entry.setMethod(ZipEntry.DEFLATED);
    entry.setTimeLocal(canonicalUtcTime);
    entry.setExtra(null);
    return entry;
  }

  private static void moveAtomically(final Path source, final Path target) throws IOException {
    try {
      Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } catch (final AtomicMoveNotSupportedException e) {
      Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private static int compareUtf8(final String a, final String b) {
    return Arrays.compareUnsigned(
        a.getBytes(StandardCharsets.UTF_8),
        b.getBytes(StandardCharsets.UTF_8));
  }

  private static EntrySource byteArraySource(final byte[] bytes) {
    return (final OutputStream out) -> out.write(bytes);
  }

  private static EntrySource fileSource(final Path path) {
    return (final OutputStream out) -> {
      try (final InputStream in = Files.newInputStream(path)) {
        copyStream(in, out);
      }
    };
  }

  private static EntrySource zipEntrySource(final ZipFile zipFile, final ZipEntry entry) {
    return (final OutputStream out) -> {
      try (final InputStream in = zipFile.getInputStream(entry)) {
        copyStream(in, out);
      }
    };
  }

  private static void copyStream(final InputStream in, final OutputStream out) throws IOException {
    final byte[] buffer = new byte[COPY_BUFFER_SIZE];
    int read;
    while ((read = in.read(buffer)) != -1) {
      out.write(buffer, 0, read);
    }
  }

  private static void closeQuietly(final List<ZipFile> zipFiles) {
    for (int i = zipFiles.size() - 1; i >= 0; i--) {
      try {
        zipFiles.get(i).close();
      } catch (final IOException ignored) {
        // Best-effort cleanup of read-only input archives.
      }
    }
  }

  @FunctionalInterface
  private interface EntrySource {
    void writeTo(OutputStream out) throws IOException;
  }

  private record Config(
      Path output,
      Path unoJar,
      Path flatExtensions,
      String mainClass,
      List<ModuleSpec> modules,
      List<Path> libDirs,
      String timestampArg) {
  }

  private record ModuleSpec(String name, List<Path> dirs) {
  }

  private record LibrarySpec(String name, Path jarPath) {
  }
}
