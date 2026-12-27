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
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.IDN;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Set;
import java.util.TreeSet;

/**
 * Downloads Mozilla's Public Suffix List, strips comments and blank lines,
 * validates rules, and writes a sorted plain-text resource suitable for
 * reviewable git diffs.
 * <p>
 * Usage: {@code java misc/UpdatePublicSuffixList.java [--output <path>] [--input <local-file>]}
 */
public class UpdatePublicSuffixList {
  private static final String DEFAULT_SOURCE_URL = "https://publicsuffix.org/list/public_suffix_list.dat";
  private static final String DEFAULT_OUTPUT_PATH = "src/Platform_Core/org/lobobrowser/request/public_suffix_list.dat";
  private static final int MIN_RULE_COUNT = 5000;
  private static final Duration TIMEOUT = Duration.ofSeconds(30);

  public static void main(final String[] args) throws Exception {
    Path outputPath = Path.of(DEFAULT_OUTPUT_PATH);
    Path inputPath = null;

    for (int i = 0; i < args.length; i++) {
      final String arg = args[i];
      if ("--output".equals(arg)) {
        if ((i + 1) >= args.length) {
          throw new IllegalArgumentException("Missing value for --output");
        }
        outputPath = Path.of(args[++i]);
      } else if ("--input".equals(arg)) {
        if ((i + 1) >= args.length) {
          throw new IllegalArgumentException("Missing value for --input");
        }
        inputPath = Path.of(args[++i]);
      } else {
        throw new IllegalArgumentException("Unknown argument: " + arg
            + " (expected --output <path> or --input <local-file>)");
      }
    }

    final Set<String> rules;
    if (inputPath != null) {
      try (final InputStream in = Files.newInputStream(inputPath)) {
        rules = parseAndValidate(in);
      }
    } else {
      rules = fetchAndParse(URI.create(DEFAULT_SOURCE_URL));
    }

    validateSanity(rules);
    writeAtomically(outputPath, rules);

    int wildcardCount = 0;
    int exceptionCount = 0;
    for (final String rule : rules) {
      if (rule.startsWith("!")) {
        exceptionCount++;
      }
      if (rule.indexOf('*') >= 0) {
        wildcardCount++;
      }
    }

    System.out.printf("Wrote %d rules (%d wildcards, %d exceptions) to %s%n",
        rules.size(), wildcardCount, exceptionCount, outputPath);
  }

  private static Set<String> fetchAndParse(final URI sourceUri) throws IOException, InterruptedException {
    final HttpClient client = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(TIMEOUT)
        .build();
    final HttpRequest request = HttpRequest.newBuilder(sourceUri)
        .timeout(TIMEOUT)
        .GET()
        .build();
    final HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
    if (response.statusCode() != 200) {
      try (final InputStream body = response.body()) {
        // close response body
      }
      throw new IOException("Unexpected HTTP status " + response.statusCode() + " fetching " + sourceUri);
    }
    try (final InputStream body = response.body()) {
      return parseAndValidate(body);
    }
  }

  private static Set<String> parseAndValidate(final InputStream in) throws IOException {
    final Set<String> rules = new TreeSet<>();
    int lineNumber = 0;
    try (final BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        lineNumber++;
        final String trimmed = line.trim();
        if (trimmed.isEmpty() || trimmed.startsWith("//")) {
          continue;
        }
        final String token = firstWhitespaceToken(trimmed);
        validateRule(token, lineNumber);
        rules.add(token);
      }
    }
    return rules;
  }

  private static String firstWhitespaceToken(final String trimmed) {
    for (int i = 0; i < trimmed.length(); i++) {
      if (Character.isWhitespace(trimmed.charAt(i))) {
        return trimmed.substring(0, i);
      }
    }
    return trimmed;
  }

  private static void validateRule(final String token, final int lineNumber) {
    String body = token;
    if (body.startsWith("!")) {
      body = body.substring(1);
    }
    if (body.startsWith("*.")) {
      body = body.substring(2);
    }
    if (body.isEmpty()) {
      throw new IllegalArgumentException("Empty rule on line " + lineNumber + ": '" + token + "'");
    }
    final String[] labels = body.split("\\.", -1);
    for (final String label : labels) {
      if (label.isEmpty()) {
        throw new IllegalArgumentException("Empty label on line " + lineNumber + ": '" + token + "'");
      }
      if ("*".equals(label)) {
        continue;
      }
      try {
        IDN.toASCII(label, IDN.ALLOW_UNASSIGNED);
      } catch (final IllegalArgumentException e) {
        throw new IllegalArgumentException("Invalid IDN label '" + label + "' on line " + lineNumber + ": '" + token + "'", e);
      }
    }
  }

  private static void validateSanity(final Set<String> rules) {
    if (rules.size() < MIN_RULE_COUNT) {
      throw new IllegalStateException("Sanity check failed: expected at least " + MIN_RULE_COUNT
          + " rules, got " + rules.size());
    }
    if (!rules.contains("com") || !rules.contains("co.uk")) {
      throw new IllegalStateException("Sanity check failed: missing core rules ('com', 'co.uk')");
    }
  }

  private static void writeAtomically(final Path outputPath, final Set<String> rules) throws IOException {
    final Path parent = outputPath.toAbsolutePath().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    final Path tempFile = Files.createTempFile(parent, "psl-update-", ".tmp");
    try {
      try (final BufferedWriter writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
        writer.write("// Public Suffix List (Mozilla Public License 2.0)\n");
        writer.write("// Source: " + DEFAULT_SOURCE_URL + "\n");
        writer.write("// Generated by: java misc/UpdatePublicSuffixList.java\n");
        for (final String rule : rules) {
          writer.write(rule);
          writer.write('\n');
        }
      }
      try {
        Files.move(tempFile, outputPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (final AtomicMoveNotSupportedException e) {
        Files.move(tempFile, outputPath, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (final IOException | RuntimeException e) {
      Files.deleteIfExists(tempFile);
      throw e;
    }
  }
}
