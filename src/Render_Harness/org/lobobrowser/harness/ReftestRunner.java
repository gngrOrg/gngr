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

package org.lobobrowser.harness;

import java.awt.AWTError;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.lobobrowser.harness.ImageComparator.ComparisonConfig;
import org.lobobrowser.harness.ImageComparator.ComparisonResult;
import org.lobobrowser.harness.ImageComparator.RefEvaluation;
import org.lobobrowser.harness.ImageComparator.RefOutcome;
import org.lobobrowser.harness.ImageComparator.RefRelation;

/**
 * Inverted pull-based batch reftest runner and screenshot diff CLI for Render Harness.
 */
public final class ReftestRunner {

  public static final int DEFAULT_WIDTH = 800;
  public static final int DEFAULT_HEIGHT = 800;
  public static final int DEFAULT_WORKERS = 2;
  public static final int DEFAULT_REF_CACHE_SIZE = 24;

  private static final Set<String> DEFAULT_EXCLUDED_FLAGS =
      Set.of("dom", "script", "interact", "animated", "paged");

  private ReftestRunner() {
  }

  public enum TestStatus {
    PASS,
    FAIL,
    PROGRESSION,
    REGRESSION,
    ERROR,
    DUMPED
  }

  public static final class RefSpec {
    public final String path;
    public final RefRelation relation;

    public RefSpec(final String path, final RefRelation relation) {
      this.path = Objects.requireNonNull(path, "path");
      this.relation = Objects.requireNonNull(relation, "relation");
    }
  }

  public static final class TestCase {
    public final String id;
    public final String testUrl;
    public final List<RefSpec> refs;
    public final List<String> flags;
    public final List<String> tags;
    public final Integer width;
    public final Integer height;

    public TestCase(
        final String id,
        final String testUrl,
        final List<RefSpec> refs,
        final List<String> flags,
        final List<String> tags,
        final Integer width,
        final Integer height) {
      this.id = Objects.requireNonNull(id, "id");
      this.testUrl = Objects.requireNonNull(testUrl, "testUrl");
      this.refs = Collections.unmodifiableList(new ArrayList<>(refs));
      this.flags = Collections.unmodifiableList(new ArrayList<>(flags));
      this.tags = Collections.unmodifiableList(new ArrayList<>(tags));
      this.width = width;
      this.height = height;
    }

    String primaryRefKey() {
      return refs.isEmpty() ? "" : refs.get(0).path;
    }
  }

  public static final class Manifest {
    public final String baseUrl;
    public final int defaultWidth;
    public final int defaultHeight;
    public final int dpi;
    public final ComparisonConfig comparison;
    public final List<TestCase> tests;

    public Manifest(
        final String baseUrl,
        final int defaultWidth,
        final int defaultHeight,
        final int dpi,
        final ComparisonConfig comparison,
        final List<TestCase> tests) {
      this.baseUrl = baseUrl;
      this.defaultWidth = defaultWidth;
      this.defaultHeight = defaultHeight;
      this.dpi = dpi;
      this.comparison = comparison;
      this.tests = Collections.unmodifiableList(new ArrayList<>(tests));
    }
  }

  public static final class TestResult {
    public final String id;
    public final TestStatus status;
    public final boolean passed;
    public final Boolean baselinePassed;
    public final ComparisonResult comparison;
    public final long elapsedMs;
    public final String errorMessage;
    public final Path artifactDir;
    public final String layoutDump;

    public TestResult(
        final String id,
        final TestStatus status,
        final boolean passed,
        final Boolean baselinePassed,
        final ComparisonResult comparison,
        final long elapsedMs,
        final String errorMessage,
        final Path artifactDir) {
      this(id, status, passed, baselinePassed, comparison, elapsedMs, errorMessage, artifactDir, null);
    }

    public TestResult(
        final String id,
        final TestStatus status,
        final boolean passed,
        final Boolean baselinePassed,
        final ComparisonResult comparison,
        final long elapsedMs,
        final String errorMessage,
        final Path artifactDir,
        final String layoutDump) {
      this.id = id;
      this.status = status;
      this.passed = passed;
      this.baselinePassed = baselinePassed;
      this.comparison = comparison;
      this.elapsedMs = elapsedMs;
      this.errorMessage = errorMessage;
      this.artifactDir = artifactDir;
      this.layoutDump = layoutDump;
    }
  }

  public static final class RunSummary {
    public final List<TestResult> results;
    public final int passed;
    public final int failed;
    public final int errored;
    public final int progressions;
    public final int regressions;
    public final int refCacheHits;
    public final int refCacheMisses;
    public final long elapsedMs;
    public final int exitCode;

    public RunSummary(
        final List<TestResult> results,
        final int passed,
        final int failed,
        final int errored,
        final int progressions,
        final int regressions,
        final int refCacheHits,
        final int refCacheMisses,
        final long elapsedMs,
        final int exitCode) {
      this.results = Collections.unmodifiableList(new ArrayList<>(results));
      this.passed = passed;
      this.failed = failed;
      this.errored = errored;
      this.progressions = progressions;
      this.regressions = regressions;
      this.refCacheHits = refCacheHits;
      this.refCacheMisses = refCacheMisses;
      this.elapsedMs = elapsedMs;
      this.exitCode = exitCode;
    }
  }

  public static final class Options {
    public String serverUrl;
    public String manifestPath;
    public String testUrl;
    public String refUrl;
    public boolean mismatch;
    public String id;
    public final List<String> urls = new ArrayList<>();
    public String urlFile;
    public String baselinePath;
    public boolean noBaseline;
    public boolean onlyBaselineFail;
    public boolean onlyBaselinePass;
    public String filterRegex;
    public String globPattern;
    public final List<String> tests = new ArrayList<>();
    public String testsFile;
    public final List<String> requiredTags = new ArrayList<>();
    public final List<String> requiredFlags = new ArrayList<>();
    public final List<String> excludedFlags = new ArrayList<>();
    public boolean includeAllFlags;
    public Integer limit;
    public Integer width;
    public Integer height;
    public boolean exact;
    public Double failureScale;
    public int workers = DEFAULT_WORKERS;
    public int refCacheSize = DEFAULT_REF_CACHE_SIZE;
    public Path outDir;
    public boolean saveAll;
    public boolean dumpLayout;
    public boolean dumpLayoutOnFail;
    public boolean failOnRegression;
    public boolean failOnFailure;
    public boolean quiet;
    public boolean help;

    public static Options parseArgs(final String[] args) {
      final Options opts = new Options();
      if (args == null) {
        return opts;
      }
      for (int i = 0; i < args.length; i++) {
        final String raw = args[i];
        if (raw == null || raw.isEmpty()) {
          continue;
        }
        if ("--help".equals(raw) || "-h".equals(raw)) {
          opts.help = true;
          continue;
        }
        if (!raw.startsWith("--")) {
          throw new IllegalArgumentException("Unexpected positional argument: " + raw);
        }
        final int eq = raw.indexOf('=');
        final String flag = eq == -1 ? raw : raw.substring(0, eq);
        String value = eq == -1 ? null : raw.substring(eq + 1);

        if (isBooleanFlag(flag)) {
          if (value != null) {
            throw new IllegalArgumentException("Flag " + flag + " does not accept a value");
          }
          applyBooleanFlag(opts, flag);
        } else {
          if (value == null) {
            if (i + 1 >= args.length) {
              throw new IllegalArgumentException("Missing value for " + flag);
            }
            value = args[++i];
          }
          applyValueFlag(opts, flag, value);
        }
      }

      if (!opts.help) {
        validate(opts);
      }
      return opts;
    }

    private static boolean isBooleanFlag(final String flag) {
      switch (flag) {
        case "--mismatch":
        case "--no-baseline":
        case "--only-baseline-fail":
        case "--only-baseline-pass":
        case "--include-all-flags":
        case "--exact":
        case "--save-all":
        case "--dump-layout":
        case "--dump-layout-on-fail":
        case "--fail-on-regression":
        case "--fail-on-failure":
        case "--quiet":
          return true;
        default:
          return false;
      }
    }

    private static void applyBooleanFlag(final Options opts, final String flag) {
      switch (flag) {
        case "--mismatch":
          opts.mismatch = true;
          break;
        case "--no-baseline":
          opts.noBaseline = true;
          break;
        case "--only-baseline-fail":
          opts.onlyBaselineFail = true;
          break;
        case "--only-baseline-pass":
          opts.onlyBaselinePass = true;
          break;
        case "--include-all-flags":
          opts.includeAllFlags = true;
          break;
        case "--exact":
          opts.exact = true;
          break;
        case "--save-all":
          opts.saveAll = true;
          break;
        case "--dump-layout":
          opts.dumpLayout = true;
          break;
        case "--dump-layout-on-fail":
          opts.dumpLayoutOnFail = true;
          break;
        case "--fail-on-regression":
          opts.failOnRegression = true;
          break;
        case "--fail-on-failure":
          opts.failOnFailure = true;
          break;
        case "--quiet":
          opts.quiet = true;
          break;
        default:
          throw new IllegalArgumentException("Unknown flag: " + flag);
      }
    }

    private static void applyValueFlag(final Options opts, final String flag, final String value) {
      switch (flag) {
        case "--server":
          opts.serverUrl = value;
          break;
        case "--manifest":
          opts.manifestPath = value;
          break;
        case "--test":
          opts.testUrl = value;
          break;
        case "--ref":
          opts.refUrl = value;
          break;
        case "--id":
          opts.id = value;
          break;
        case "--urls":
          splitCommaValues(value, opts.urls);
          break;
        case "--url-file":
          opts.urlFile = value;
          break;
        case "--baseline":
          opts.baselinePath = value;
          break;
        case "--filter":
          opts.filterRegex = value;
          break;
        case "--glob":
          opts.globPattern = value;
          break;
        case "--tests":
          splitCommaValues(value, opts.tests);
          break;
        case "--tests-file":
          opts.testsFile = value;
          break;
        case "--tag":
          splitCommaValues(value, opts.requiredTags);
          break;
        case "--flag":
          splitCommaValues(value, opts.requiredFlags);
          break;
        case "--exclude-flag":
          splitCommaValues(value, opts.excludedFlags);
          break;
        case "--limit":
          opts.limit = Integer.valueOf(parsePositiveInt(flag, value));
          break;
        case "--width":
          opts.width = Integer.valueOf(parsePositiveInt(flag, value));
          break;
        case "--height":
          opts.height = Integer.valueOf(parsePositiveInt(flag, value));
          break;
        case "--failure-scale":
          final double scale = Double.parseDouble(value);
          if (scale <= 0.0 || !Double.isFinite(scale)) {
            throw new IllegalArgumentException("--failure-scale must be positive: " + value);
          }
          opts.failureScale = Double.valueOf(scale);
          break;
        case "--workers":
          opts.workers = parsePositiveInt(flag, value);
          break;
        case "--ref-cache-size":
          final int cacheSize = Integer.parseInt(value);
          if (cacheSize < 0) {
            throw new IllegalArgumentException("--ref-cache-size must be >= 0: " + value);
          }
          opts.refCacheSize = cacheSize;
          break;
        case "--out":
          opts.outDir = Paths.get(value);
          break;
        default:
          throw new IllegalArgumentException("Unknown option: " + flag);
      }
    }

    private static void validate(final Options opts) {
      if (opts.outDir != null) {
        for (final Path segment : opts.outDir.normalize()) {
          if ("grinder-report".equals(segment.toString())) {
            throw new IllegalArgumentException(
                "Refusing to write local dev outputs inside grinder-report: " + opts.outDir);
          }
        }
      }
      if (opts.onlyBaselineFail && opts.onlyBaselinePass) {
        throw new IllegalArgumentException("Cannot combine --only-baseline-fail and --only-baseline-pass");
      }
      final boolean hasUrlMode = !opts.urls.isEmpty() || opts.urlFile != null;
      final boolean hasPairMode = opts.testUrl != null || opts.refUrl != null;
      final boolean hasManifestMode = opts.serverUrl != null || opts.manifestPath != null;

      if ((opts.testUrl == null) != (opts.refUrl == null)) {
        throw new IllegalArgumentException("--test and --ref must be provided together");
      }
      final int modeCount = (hasUrlMode ? 1 : 0) + (hasPairMode ? 1 : 0) + (hasManifestMode ? 1 : 0);
      if (modeCount == 0) {
        throw new IllegalArgumentException(
            "Specify an input mode: --test/--ref, --urls/--url-file, --manifest, or --server");
      }
      if (modeCount > 1) {
        throw new IllegalArgumentException(
            "Cannot combine --test/--ref, --urls/--url-file, and --manifest/--server modes");
      }
      if (opts.filterRegex != null) {
        Pattern.compile(opts.filterRegex);
      }
    }

    public boolean isAdHocPairMode() {
      return testUrl != null && refUrl != null;
    }

    public boolean isUrlDumpMode() {
      return !urls.isEmpty() || urlFile != null;
    }

    public static String usage() {
      return String.join("\n",
          "Usage: ReftestRunner [options]",
          "Input modes:",
          "  --test=<url|file> --ref=<url|file> [--mismatch] [--id=<name>]",
          "  --urls=<u1,u2,...> | --url-file=<path>",
          "  --manifest=<url|file> | --server=<http://127.0.0.1:3010>",
          "Filtering & baseline:",
          "  --baseline=<url|file|ref>    URL, file, or shorthand when --server is set:",
          "                                 official | official/<browser> | latest | <runId>",
          "                                 (default with --server: official/gngr, fallback latest)",
          "  --no-baseline                Skip auto-fetching baseline in --server mode",
          "  --only-baseline-fail         Run only tests that failed in baseline",
          "  --only-baseline-pass         Run only tests that passed in baseline",
          "  --filter=<regex>             Regex matching test id",
          "  --glob=<pattern>             Glob matching test id (* and ?)",
          "  --tests=<id1,id2>            Comma-separated test ids",
          "  --tests-file=<path>          File with one test id per line",
          "  --tag=<tag>                  Require manifest tag",
          "  --flag=<flag>                Require manifest flag",
          "  --exclude-flag=<flag>        Exclude manifest flag",
          "  --include-all-flags          Do not skip dom/script/interact/animated/paged by default",
          "  --limit=<N>                  Stop after N filtered tests",
          "Viewport & comparison (default 800x800, grinder-fuzzy):",
          "  --width=<W> --height=<H>     Override manifest/default viewport",
          "  --exact                      Require exact ARGB pixel match",
          "  --failure-scale=<double>     Override Grinder failureThreshold scale",
          "Execution & output:",
          "  --workers=<N>                Worker sessions (default 2)",
          "  --ref-cache-size=<N>         LRU ref image cache entries (default 24)",
          "  --out=<dir>                  Write failure PNGs (and results.json) here",
          "  --save-all                   Write PNGs for passing tests too",
          "  --dump-layout                Dump render tree layout for all tests",
          "  --dump-layout-on-fail        Dump render tree layout for failing tests",
          "  --fail-on-regression         Exit 1 only if regressions or errors occur",
          "  --fail-on-failure            Exit 1 in manifest mode if any test fails",
          "  --quiet                      Suppress [PASS] lines");
    }
  }

  public static void main(final String[] args) {
    final int code = mainExitCode(args, System.out, System.err);
    System.exit(code);
  }

  public static int mainExitCode(final String[] args, final PrintStream out, final PrintStream err) {
    final Options opts;
    try {
      opts = Options.parseArgs(args);
    } catch (final IllegalArgumentException iae) {
      err.println("Error: " + iae.getMessage());
      err.println(Options.usage());
      return 2;
    }
    if (opts.help) {
      out.println(Options.usage());
      return 0;
    }
    try {
      return run(opts, out, err).exitCode;
    } catch (final Exception e) {
      err.println("Fatal error: " + e.getMessage());
      e.printStackTrace(err);
      return 2;
    }
  }

  public static RunSummary run(final Options opts, final PrintStream out, final PrintStream err)
      throws IOException, InterruptedException {
    Objects.requireNonNull(opts, "opts");
    final long runStartNanos = System.nanoTime();

    if (opts.isUrlDumpMode()) {
      return runUrlDumpMode(opts, out, err, runStartNanos);
    }

    final Manifest manifest;
    final Map<String, Boolean> baselineMap;

    if (opts.isAdHocPairMode()) {
      final String testId = opts.id != null ? opts.id : deriveTestId(opts.testUrl);
      final RefRelation rel = opts.mismatch ? RefRelation.MISMATCH : RefRelation.MATCH;
      final TestCase tc = new TestCase(
          testId,
          resolveEntryUrl(null, null, opts.testUrl),
          List.of(new RefSpec(resolveEntryUrl(null, null, opts.refUrl), rel)),
          List.of(),
          List.of(),
          null,
          null);
      manifest = new Manifest(null, DEFAULT_WIDTH, DEFAULT_HEIGHT, 96,
          ComparisonConfig.GRINDER_FUZZY_DEFAULT, List.of(tc));
      baselineMap = opts.baselinePath != null ? loadBaseline(opts.baselinePath) : null;
    } else {
      final String manifestSource = opts.manifestPath != null
          ? opts.manifestPath
          : trimTrailingSlash(opts.serverUrl) + "/api/manifest.json";
      manifest = loadManifest(manifestSource);
      if (opts.baselinePath != null) {
        baselineMap = loadBaseline(resolveBaselineSource(opts.serverUrl, opts.baselinePath));
      } else if (opts.serverUrl != null && !opts.noBaseline) {
        baselineMap = loadServerDefaultBaseline(opts.serverUrl, err);
      } else {
        baselineMap = null;
      }
    }

    final int effWidth = resolveWidth(opts, manifest, err);
    final int effHeight = resolveHeight(opts, manifest, err);
    final ComparisonConfig comparisonConfig = resolveComparisonConfig(opts, manifest, err);
    checkDpiParity(manifest, err);

    final List<TestCase> selected = opts.isAdHocPairMode()
        ? manifest.tests
        : filterAndGroupTests(manifest.tests, opts, baselineMap);

    final Path outDir = opts.outDir;
    if (outDir != null) {
      Files.createDirectories(outDir);
    }

    final int workerCount = Math.max(1, Math.min(opts.workers, Math.max(1, selected.size())));
    final RefImageCache refCache = new RefImageCache(opts.refCacheSize);
    final ConcurrentLinkedQueue<OffscreenRenderSession> createdSessions = new ConcurrentLinkedQueue<>();
    final ThreadLocal<OffscreenRenderSession> workerSession = ThreadLocal.withInitial(() -> {
      try {
        final OffscreenRenderSession s = OffscreenRenderSession.create(effWidth, effHeight);
        createdSessions.add(s);
        return s;
      } catch (final IOException e) {
        throw new CompletionException(e);
      }
    });

    final List<TestResult> results = new ArrayList<>(selected.size());
    final Set<String> usedArtifactDirs = Collections.synchronizedSet(new HashSet<>());
    final ExecutorService pool = Executors.newFixedThreadPool(workerCount, r -> {
      final Thread t = new Thread(r, "ReftestRunner-worker");
      t.setDaemon(true);
      return t;
    });

    try {
      final List<Callable<TestResult>> tasks = new ArrayList<>(selected.size());
      for (final TestCase tc : selected) {
        tasks.add(() -> executeSingleTest(
            tc, effWidth, effHeight, comparisonConfig, baselineMap,
            opts.saveAll, opts.dumpLayout, opts.dumpLayoutOnFail,
            outDir, usedArtifactDirs, workerSession.get(), refCache));
      }
      final List<Future<TestResult>> futures = pool.invokeAll(tasks);
      for (final Future<TestResult> future : futures) {
        final TestResult r;
        try {
          r = future.get();
        } catch (final ExecutionException ee) {
          throw new IOException("Worker execution failed", ee.getCause());
        }
        results.add(r);
        if (!opts.quiet || r.status != TestStatus.PASS) {
          printResultLine(out, r);
        }
        if (r.layoutDump != null && outDir == null) {
          out.println(r.layoutDump);
        }
      }
    } finally {
      pool.shutdownNow();
      for (final OffscreenRenderSession session : createdSessions) {
        session.close();
      }
    }

    int passed = 0;
    int failed = 0;
    int errored = 0;
    int progressions = 0;
    int regressions = 0;
    final List<String> progressionIds = new ArrayList<>();
    final List<String> regressionIds = new ArrayList<>();

    for (final TestResult r : results) {
      if (r.status == TestStatus.ERROR) {
        errored++;
      } else if (r.passed) {
        passed++;
        if (r.status == TestStatus.PROGRESSION) {
          progressions++;
          progressionIds.add(r.id);
        }
      } else {
        failed++;
        if (r.status == TestStatus.REGRESSION) {
          regressions++;
          regressionIds.add(r.id);
        }
      }
    }

    final long totalElapsedMs = (System.nanoTime() - runStartNanos) / 1_000_000L;
    if (outDir != null) {
      writeResultsJson(outDir, effWidth, effHeight, comparisonConfig, totalElapsedMs, results);
    }

    out.printf(Locale.ROOT,
        "Summary: total=%d passed=%d failed=%d errored=%d progressions=%d regressions=%d "
            + "refCacheHits=%d refCacheMisses=%d elapsedMs=%d%n",
        results.size(), passed, failed, errored, progressions, regressions,
        refCache.getHits(), refCache.getMisses(), totalElapsedMs);
    if (!progressionIds.isEmpty()) {
      out.println("Progressions: " + String.join(", ", progressionIds));
    }
    if (!regressionIds.isEmpty()) {
      out.println("Regressions: " + String.join(", ", regressionIds));
    }
    if (outDir != null) {
      out.println("Artifacts: " + outDir.toAbsolutePath());
    }

    final int exitCode;
    if (opts.failOnRegression) {
      exitCode = (regressions > 0 || errored > 0) ? 1 : 0;
    } else if (opts.isAdHocPairMode()) {
      exitCode = (failed > 0 || errored > 0) ? 1 : 0;
    } else {
      exitCode = (errored > 0 || (opts.failOnFailure && failed > 0)) ? 1 : 0;
    }

    return new RunSummary(
        results, passed, failed, errored, progressions, regressions,
        refCache.getHits(), refCache.getMisses(), totalElapsedMs, exitCode);
  }

  private static RunSummary runUrlDumpMode(
      final Options opts,
      final PrintStream out,
      final PrintStream err,
      final long runStartNanos) throws IOException, InterruptedException {
    final List<String> allUrls = new ArrayList<>(opts.urls);
    if (opts.urlFile != null) {
      for (final String line : Files.readAllLines(Paths.get(opts.urlFile), StandardCharsets.UTF_8)) {
        final String trimmed = line.trim();
        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
          allUrls.add(trimmed);
        }
      }
    }
    if (opts.limit != null && allUrls.size() > opts.limit.intValue()) {
      allUrls.subList(opts.limit.intValue(), allUrls.size()).clear();
    }

    final int effWidth = opts.width != null ? opts.width.intValue() : DEFAULT_WIDTH;
    final int effHeight = opts.height != null ? opts.height.intValue() : DEFAULT_HEIGHT;
    final Path outDir = opts.outDir != null ? opts.outDir : Paths.get("tmp-reftest-out");
    Files.createDirectories(outDir);

    final int workerCount = Math.max(1, Math.min(opts.workers, Math.max(1, allUrls.size())));
    final ConcurrentLinkedQueue<OffscreenRenderSession> createdSessions = new ConcurrentLinkedQueue<>();
    final ThreadLocal<OffscreenRenderSession> workerSession = ThreadLocal.withInitial(() -> {
      try {
        final OffscreenRenderSession s = OffscreenRenderSession.create(effWidth, effHeight);
        createdSessions.add(s);
        return s;
      } catch (final IOException e) {
        throw new CompletionException(e);
      }
    });

    final Set<String> usedNames = Collections.synchronizedSet(new HashSet<>());
    final List<TestResult> results = new ArrayList<>(allUrls.size());
    final ExecutorService pool = Executors.newFixedThreadPool(workerCount, r -> {
      final Thread t = new Thread(r, "ReftestRunner-dump");
      t.setDaemon(true);
      return t;
    });

    try {
      final List<Callable<TestResult>> tasks = new ArrayList<>(allUrls.size());
      for (int i = 0; i < allUrls.size(); i++) {
        final String url = allUrls.get(i);
        final int idx = i;
        tasks.add(() -> {
          final long t0 = System.nanoTime();
          final OffscreenRenderSession session = workerSession.get();
          try {
            final String resolved = OffscreenRenderSession.resolveURL(url).toExternalForm();
            session.load(resolved, effWidth, effHeight);
            final BufferedImage img = session.renderImage();
            final String baseName = allocateSafeName(deriveTestId(url) + "_" + idx, usedNames);
            final Path pngPath = outDir.resolve(baseName + ".png");
            ImageIO.write(img, "PNG", pngPath.toFile());
            final long ms = (System.nanoTime() - t0) / 1_000_000L;
            return new TestResult(url, TestStatus.DUMPED, true, null, null, ms, null, pngPath);
          } catch (final Exception e) {
            final long ms = (System.nanoTime() - t0) / 1_000_000L;
            return new TestResult(url, TestStatus.ERROR, false, null, null, ms, e.getMessage(), null);
          } finally {
            session.clear();
          }
        });
      }
      final List<Future<TestResult>> futures = pool.invokeAll(tasks);
      for (final Future<TestResult> f : futures) {
        try {
          final TestResult tr = f.get();
          results.add(tr);
          out.printf(Locale.ROOT, "[%s] %s -> %s (%d ms)%n",
              tr.status, tr.id, tr.artifactDir != null ? tr.artifactDir : tr.errorMessage, tr.elapsedMs);
        } catch (final ExecutionException ee) {
          throw new IOException("URL dump worker failed", ee.getCause());
        }
      }
    } finally {
      pool.shutdownNow();
      for (final OffscreenRenderSession s : createdSessions) {
        s.close();
      }
    }

    int errored = 0;
    for (final TestResult tr : results) {
      if (tr.status == TestStatus.ERROR) {
        errored++;
      }
    }
    final long elapsedMs = (System.nanoTime() - runStartNanos) / 1_000_000L;
    writeResultsJson(outDir, effWidth, effHeight, ComparisonConfig.GRINDER_FUZZY_DEFAULT, elapsedMs, results);
    out.printf(Locale.ROOT, "Dumped %d URLs (%d errors) to %s in %d ms%n",
        results.size(), errored, outDir.toAbsolutePath(), elapsedMs);
    return new RunSummary(results, results.size() - errored, 0, errored, 0, 0, 0, 0,
        elapsedMs, errored > 0 ? 1 : 0);
  }

  private static TestResult executeSingleTest(
      final TestCase tc,
      final int defaultWidth,
      final int defaultHeight,
      final ComparisonConfig config,
      final Map<String, Boolean> baselineMap,
      final boolean saveAll,
      final boolean dumpLayout,
      final boolean dumpLayoutOnFail,
      final Path outDir,
      final Set<String> usedArtifactDirs,
      final OffscreenRenderSession session,
      final RefImageCache refCache) {
    final long startNanos = System.nanoTime();
    final int w = tc.width != null ? tc.width.intValue() : defaultWidth;
    final int h = tc.height != null ? tc.height.intValue() : defaultHeight;
    final Boolean baselinePass = baselineMap != null ? baselineMap.get(tc.id) : null;

    try {
      final BufferedImage actual;
      String actualLayout = null;
      try {
        session.load(tc.testUrl, w, h);
        actual = session.renderImage();
        if (dumpLayout || dumpLayoutOnFail) {
          actualLayout = LayoutDumper.dumpPanel(session.getHtmlPanel());
        }
      } finally {
        session.clear();
      }

      final List<RefOutcome> outcomes = new ArrayList<>(tc.refs.size());
      for (final RefSpec ref : tc.refs) {
        final BufferedImage refImg = refCache.getOrRender(ref.path, w, h, session);
        final ComparisonResult comp = ImageComparator.compare(actual, refImg, config);
        outcomes.add(new RefOutcome(ref.path, ref.relation, refImg, comp));
      }

      final RefEvaluation eval = ImageComparator.evaluateRefs(outcomes);
      final boolean passed = eval.passed;
      final TestStatus status = classifyStatus(passed, baselinePass);

      final boolean shouldDump = dumpLayout || (dumpLayoutOnFail && !passed);
      String combinedLayoutDump = null;
      if (shouldDump) {
        final String refUrl = eval.primaryOutcome != null ? eval.primaryOutcome.refPath : null;
        String refLayout = null;
        if (refUrl != null) {
          try {
            session.load(refUrl, w, h);
            session.renderImage();
            refLayout = LayoutDumper.dumpPanel(session.getHtmlPanel());
          } finally {
            session.clear();
          }
        }
        final StringBuilder dumpSb = new StringBuilder();
        dumpSb.append("=== ACTUAL (").append(tc.testUrl).append(") ===\n");
        dumpSb.append(actualLayout != null ? actualLayout : "");
        if (refLayout != null) {
          dumpSb.append("\n=== REFERENCE (").append(refUrl).append(") ===\n");
          dumpSb.append(refLayout);
        }
        combinedLayoutDump = dumpSb.toString();
      }

      Path artifactDir = null;
      if (outDir != null && (!passed || saveAll || shouldDump)) {
        final String safeDir = allocateSafeName(tc.id, usedArtifactDirs);
        artifactDir = outDir.resolve(safeDir);
        Files.createDirectories(artifactDir);
        if (!passed || saveAll) {
          ImageIO.write(actual, "PNG", artifactDir.resolve("actual.png").toFile());
          if (eval.primaryOutcome != null && eval.primaryOutcome.refImage != null) {
            ImageIO.write(eval.primaryOutcome.refImage, "PNG", artifactDir.resolve("ref.png").toFile());
            final BufferedImage diffImg =
                ImageComparator.renderDiffImage(actual, eval.primaryOutcome.refImage, config);
            ImageIO.write(diffImg, "PNG", artifactDir.resolve("diff.png").toFile());
          }
        }
        if (combinedLayoutDump != null) {
          Files.writeString(artifactDir.resolve("layout.txt"), combinedLayoutDump, StandardCharsets.UTF_8);
        }
      }

      final long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
      return new TestResult(
          tc.id, status, passed, baselinePass,
          eval.primaryOutcome != null ? eval.primaryOutcome.result : null,
          elapsedMs, null, artifactDir, combinedLayoutDump);
    } catch (final Exception e) {
      final long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
      return new TestResult(
          tc.id, TestStatus.ERROR, false, baselinePass, null, elapsedMs,
          e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), null, null);
    }
  }

  private static TestStatus classifyStatus(final boolean passed, final Boolean baselinePass) {
    if (baselinePass != null) {
      if (!baselinePass.booleanValue() && passed) {
        return TestStatus.PROGRESSION;
      }
      if (baselinePass.booleanValue() && !passed) {
        return TestStatus.REGRESSION;
      }
    }
    return passed ? TestStatus.PASS : TestStatus.FAIL;
  }

  private static void printResultLine(final PrintStream out, final TestResult r) {
    if (r.status == TestStatus.ERROR) {
      out.printf(Locale.ROOT, "[ERROR] %s (%d ms): %s%n", r.id, r.elapsedMs, r.errorMessage);
      return;
    }
    final ComparisonResult c = r.comparison;
    if (c == null) {
      out.printf(Locale.ROOT, "[%s] %s (%d ms)%n", r.status, r.id, r.elapsedMs);
      return;
    }
    final String bbox = c.diffBBox == null
        ? "-"
        : String.format(Locale.ROOT, "%d,%d,%dx%d",
            c.diffBBox.x, c.diffBBox.y, c.diffBBox.width, c.diffBBox.height);
    out.printf(Locale.ROOT, "[%s] %s diffPixels=%d bbox=%s (%d ms)%n",
        r.status, r.id, c.diffPixels, bbox, r.elapsedMs);
  }

  static Manifest loadManifest(final String manifestSource) throws IOException {
    final String sourceUrl = OffscreenRenderSession.resolveURL(manifestSource).toExternalForm();
    final String raw = readText(sourceUrl);
    final Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(raw));
    if (root == null) {
      throw new IOException("Manifest root must be a JSON object: " + manifestSource);
    }

    final String baseUrl = SimpleJson.asString(root.get("baseUrl"));
    int defaultW = DEFAULT_WIDTH;
    int defaultH = DEFAULT_HEIGHT;
    final Map<String, Object> vp = SimpleJson.asObject(root.get("defaultViewport"));
    if (vp != null) {
      defaultW = SimpleJson.asInt(vp.get("width"), DEFAULT_WIDTH);
      defaultH = SimpleJson.asInt(vp.get("height"), DEFAULT_HEIGHT);
    }
    final int dpi = SimpleJson.asInt(root.get("dpi"), 96);

    ComparisonConfig comp = ComparisonConfig.GRINDER_FUZZY_DEFAULT;
    final Map<String, Object> cmpObj = SimpleJson.asObject(root.get("comparison"));
    if (cmpObj != null) {
      final String mode = SimpleJson.asString(cmpObj.get("mode"));
      if ("exact".equalsIgnoreCase(mode)) {
        comp = ComparisonConfig.EXACT;
      } else {
        final String resolvedMode = (mode != null && !mode.isEmpty()) ? mode : "grinder-fuzzy";
        final int ch = SimpleJson.asInt(cmpObj.get("channelThreshold"), 10);
        final int fail = SimpleJson.asInt(cmpObj.get("failureThreshold"), 25);
        final double scale = SimpleJson.asDouble(cmpObj.get("failureScale"), 1.0);
        comp = new ComparisonConfig(resolvedMode, ch, fail, scale);
      }
    }

    final List<Object> rawTests = SimpleJson.asArray(root.get("tests"));
    if (rawTests == null) {
      throw new IOException("Manifest missing 'tests' array: " + manifestSource);
    }

    final List<TestCase> tests = new ArrayList<>(rawTests.size());
    for (final Object item : rawTests) {
      final Map<String, Object> obj = SimpleJson.asObject(item);
      if (obj == null) {
        continue;
      }
      final String id = SimpleJson.asString(obj.get("id"));
      final String testPath = SimpleJson.asString(obj.get("testPath"));
      if (id == null || testPath == null) {
        continue;
      }
      final String resolvedTestUrl = resolveEntryUrl(sourceUrl, baseUrl, testPath);

      final List<RefSpec> refs = new ArrayList<>();
      final List<Object> rawRefs = SimpleJson.asArray(obj.get("refs"));
      if (rawRefs != null) {
        for (final Object refObj : rawRefs) {
          final Map<String, Object> rm = SimpleJson.asObject(refObj);
          if (rm == null) {
            continue;
          }
          final String refPath = SimpleJson.asString(rm.get("path"));
          if (refPath == null || refPath.isEmpty()) {
            continue;
          }
          final String relStr = SimpleJson.asString(rm.get("relation"));
          final RefRelation rel = "mismatch".equalsIgnoreCase(relStr)
              ? RefRelation.MISMATCH
              : RefRelation.MATCH;
          refs.add(new RefSpec(resolveEntryUrl(sourceUrl, baseUrl, refPath), rel));
        }
      }
      if (refs.isEmpty()) {
        continue;
      }

      final List<String> flags = readStringList(obj.get("flags"));
      final List<String> tags = readStringList(obj.get("tags"));
      Integer itemW = null;
      Integer itemH = null;
      final Map<String, Object> itemVp = SimpleJson.asObject(obj.get("viewport"));
      if (itemVp != null) {
        final int vw = SimpleJson.asInt(itemVp.get("width"), 0);
        final int vh = SimpleJson.asInt(itemVp.get("height"), 0);
        if (vw > 0 && vh > 0) {
          itemW = Integer.valueOf(vw);
          itemH = Integer.valueOf(vh);
        }
      }
      tests.add(new TestCase(id, resolvedTestUrl, refs, flags, tags, itemW, itemH));
    }

    return new Manifest(baseUrl, defaultW, defaultH, dpi, comp, tests);
  }

  static Map<String, Boolean> loadBaseline(final String urlOrPath) throws IOException {
    final String sourceUrl = OffscreenRenderSession.resolveURL(urlOrPath).toExternalForm();
    final String raw = readText(sourceUrl);
    final Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(raw));
    if (root == null) {
      throw new IOException("Baseline root must be a JSON object: " + urlOrPath);
    }

    final Map<String, Boolean> map = new HashMap<>();

    // 1 & 3. "results" as Map (projected Grinder API) or List (dev ReftestRunner output)
    final Object resultsVal = root.get("results");
    final Map<String, Object> resultsObj = SimpleJson.asObject(resultsVal);
    if (resultsObj != null) {
      for (final Map.Entry<String, Object> entry : resultsObj.entrySet()) {
        final Boolean parsed = parsePassValue(entry.getValue());
        if (parsed != null) {
          map.put(entry.getKey(), parsed);
        }
      }
      return map;
    }

    final List<Object> resultsArr = SimpleJson.asArray(resultsVal);
    if (resultsArr != null) {
      extractResultArray(resultsArr, map);
      return map;
    }

    // 2. Raw Grinder results.json ({ meta, css21-reftests: { results: [ { id, pass } ] } })
    final Map<String, Object> css21 = SimpleJson.asObject(root.get("css21-reftests"));
    if (css21 != null) {
      final List<Object> cssResults = SimpleJson.asArray(css21.get("results"));
      if (cssResults != null) {
        extractResultArray(cssResults, map);
        return map;
      }
    }

    throw new IOException("Unrecognized baseline results.json structure: " + urlOrPath);
  }

  private static void extractResultArray(final List<Object> arr, final Map<String, Boolean> dest) {
    for (final Object item : arr) {
      final Map<String, Object> row = SimpleJson.asObject(item);
      if (row == null) {
        continue;
      }
      final String id = SimpleJson.asString(row.get("id"));
      if (id == null) {
        continue;
      }
      final Boolean pass = parsePassValue(row.containsKey("pass") ? row.get("pass") : row.get("status"));
      if (pass != null) {
        dest.put(id, pass);
      }
    }
  }

  private static Boolean parsePassValue(final Object val) {
    if (val instanceof Boolean) {
      return (Boolean) val;
    }
    if (val instanceof String) {
      final String s = ((String) val).trim().toUpperCase(Locale.ROOT);
      if ("PASS".equals(s) || "PROGRESSION".equals(s) || "TRUE".equals(s)) {
        return Boolean.TRUE;
      }
      if ("FAIL".equals(s) || "REGRESSION".equals(s) || "ERROR".equals(s) || "FALSE".equals(s)) {
        return Boolean.FALSE;
      }
    }
    return null;
  }

  static String resolveBaselineSource(final String serverUrl, final String baselineVal) {
    if (baselineVal == null || serverUrl == null || serverUrl.isEmpty()
        || hasExplicitScheme(baselineVal) || Files.exists(Paths.get(baselineVal))) {
      return baselineVal;
    }
    final String base = trimTrailingSlash(serverUrl);
    if ("official".equalsIgnoreCase(baselineVal)) {
      return base + "/api/baselines/official/gngr/results.json";
    }
    final String officialPrefix = "official/";
    if (baselineVal.regionMatches(true, 0, officialPrefix, 0, officialPrefix.length())
        && baselineVal.length() > officialPrefix.length()) {
      return base + "/api/baselines/official/"
          + baselineVal.substring(officialPrefix.length()) + "/results.json";
    }
    if ("latest".equalsIgnoreCase(baselineVal)) {
      return base + "/api/baselines/latest/results.json?browser=gngr";
    }
    if (baselineVal.indexOf('/') == -1 && baselineVal.indexOf('\\') == -1 && baselineVal.indexOf(':') == -1) {
      return base + "/api/baselines/" + baselineVal + "/results.json";
    }
    return baselineVal;
  }

  private static Map<String, Boolean> loadServerDefaultBaseline(final String serverUrl, final PrintStream err) {
    final String base = trimTrailingSlash(serverUrl);
    final String officialUrl = base + "/api/baselines/official/gngr/results.json";
    try {
      return loadBaseline(officialUrl);
    } catch (final IOException officialErr) {
      final String latestUrl = base + "/api/baselines/latest/results.json?browser=gngr";
      try {
        final Map<String, Boolean> fallback = loadBaseline(latestUrl);
        err.println("Notice: Official gngr baseline unavailable (" + officialErr.getMessage()
            + "); using latest run baseline from " + latestUrl);
        return fallback;
      } catch (final IOException latestErr) {
        err.println("Notice: No baseline loaded from " + officialUrl + " or " + latestUrl
            + " (" + latestErr.getMessage() + ")");
        return null;
      }
    }
  }

  private static List<TestCase> filterAndGroupTests(
      final List<TestCase> all,
      final Options opts,
      final Map<String, Boolean> baseline) throws IOException {
    final Set<String> explicitIds = new LinkedHashSet<>(opts.tests);
    if (opts.testsFile != null) {
      for (final String line : Files.readAllLines(Paths.get(opts.testsFile), StandardCharsets.UTF_8)) {
        final String trimmed = line.trim();
        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
          explicitIds.add(trimmed);
        }
      }
    }

    final Pattern filterPattern = opts.filterRegex != null ? Pattern.compile(opts.filterRegex) : null;
    final Pattern globPattern = opts.globPattern != null ? compileGlob(opts.globPattern) : null;
    final Set<String> excludedFlags = new HashSet<>();
    if (!opts.includeAllFlags) {
      excludedFlags.addAll(DEFAULT_EXCLUDED_FLAGS);
    }
    for (final String f : opts.excludedFlags) {
      excludedFlags.add(f.toLowerCase(Locale.ROOT));
    }

    final List<TestCase> filtered = new ArrayList<>();
    for (final TestCase tc : all) {
      if (!explicitIds.isEmpty() && !explicitIds.contains(tc.id)) {
        continue;
      }
      if (filterPattern != null && !filterPattern.matcher(tc.id).find()) {
        continue;
      }
      if (globPattern != null && !globPattern.matcher(tc.id).matches()) {
        continue;
      }
      if (!containsAllIgnoreCase(tc.tags, opts.requiredTags)) {
        continue;
      }
      if (!containsAllIgnoreCase(tc.flags, opts.requiredFlags)) {
        continue;
      }
      if (containsAnyIgnoreCase(tc.flags, excludedFlags)) {
        continue;
      }
      if (opts.onlyBaselineFail || opts.onlyBaselinePass) {
        if (baseline == null || !baseline.containsKey(tc.id)) {
          continue;
        }
        final boolean basePass = baseline.get(tc.id).booleanValue();
        if (opts.onlyBaselineFail && basePass) {
          continue;
        }
        if (opts.onlyBaselinePass && !basePass) {
          continue;
        }
      }
      filtered.add(tc);
      if (opts.limit != null && filtered.size() >= opts.limit.intValue()) {
        break;
      }
    }

    // Group by primary reference URL to maximize bounded LRU refCache hits
    filtered.sort(Comparator.comparing(TestCase::primaryRefKey).thenComparing(tc -> tc.id));
    return filtered;
  }

  private static int resolveWidth(final Options opts, final Manifest manifest, final PrintStream err) {
    if (opts.width != null) {
      if (!opts.isAdHocPairMode() && opts.width.intValue() != manifest.defaultWidth) {
        err.println("WARNING: Parity override — --width=" + opts.width
            + " differs from manifest defaultViewport.width=" + manifest.defaultWidth);
      }
      return opts.width.intValue();
    }
    return manifest.defaultWidth > 0 ? manifest.defaultWidth : DEFAULT_WIDTH;
  }

  private static int resolveHeight(final Options opts, final Manifest manifest, final PrintStream err) {
    if (opts.height != null) {
      if (!opts.isAdHocPairMode() && opts.height.intValue() != manifest.defaultHeight) {
        err.println("WARNING: Parity override — --height=" + opts.height
            + " differs from manifest defaultViewport.height=" + manifest.defaultHeight);
      }
      return opts.height.intValue();
    }
    return manifest.defaultHeight > 0 ? manifest.defaultHeight : DEFAULT_HEIGHT;
  }

  private static ComparisonConfig resolveComparisonConfig(
      final Options opts,
      final Manifest manifest,
      final PrintStream err) {
    ComparisonConfig cfg = manifest.comparison != null
        ? manifest.comparison
        : ComparisonConfig.GRINDER_FUZZY_DEFAULT;
    if (opts.exact) {
      if (!opts.isAdHocPairMode() && !"exact".equalsIgnoreCase(cfg.mode)) {
        err.println("WARNING: Parity override — --exact overrides manifest comparison mode '" + cfg.mode + "'");
      }
      return ComparisonConfig.EXACT;
    }
    if (opts.failureScale != null) {
      final double s = opts.failureScale.doubleValue();
      if (!opts.isAdHocPairMode() && Double.compare(s, cfg.failureScale) != 0) {
        err.println("WARNING: Parity override — --failure-scale=" + s
            + " differs from manifest failureScale=" + cfg.failureScale);
      }
      cfg = cfg.withFailureScale(s);
    }
    return cfg;
  }

  private static void checkDpiParity(final Manifest manifest, final PrintStream err) {
    if (manifest.dpi <= 0 || GraphicsEnvironment.isHeadless()) {
      return;
    }
    try {
      final int actualDpi = Toolkit.getDefaultToolkit().getScreenResolution();
      if (actualDpi != manifest.dpi) {
        err.println("WARNING: Parity mismatch — screen DPI is " + actualDpi
            + " while manifest expects " + manifest.dpi + " (run under xvfb-run -dpi 96)");
      }
    } catch (final HeadlessException | AWTError ignored) {
    }
  }

  private static void writeResultsJson(
      final Path outDir,
      final int width,
      final int height,
      final ComparisonConfig config,
      final long elapsedMs,
      final List<TestResult> results) throws IOException {
    final Map<String, Object> root = new LinkedHashMap<>();
    final Map<String, Object> meta = new LinkedHashMap<>();
    meta.put("width", width);
    meta.put("height", height);
    meta.put("comparisonMode", config.mode);
    meta.put("channelThreshold", config.channelThreshold);
    meta.put("failureThreshold", config.failureThreshold);
    meta.put("failureScale", config.failureScale);
    meta.put("elapsedMs", elapsedMs);
    root.put("meta", meta);

    final List<Object> rows = new ArrayList<>(results.size());
    for (final TestResult r : results) {
      final Map<String, Object> row = new LinkedHashMap<>();
      row.put("id", r.id);
      row.put("status", r.status.name());
      row.put("pass", r.passed);
      if (r.baselinePassed != null) {
        row.put("baselinePass", r.baselinePassed);
      }
      if (r.comparison != null) {
        row.put("diffPixels", r.comparison.diffPixels);
        row.put("diffRatio", r.comparison.diffRatio);
        if (r.comparison.diffBBox != null) {
          final Rectangle b = r.comparison.diffBBox;
          final Map<String, Object> bbox = new LinkedHashMap<>();
          bbox.put("x", b.x);
          bbox.put("y", b.y);
          bbox.put("width", b.width);
          bbox.put("height", b.height);
          row.put("diffBBox", bbox);
        }
      }
      row.put("elapsedMs", r.elapsedMs);
      if (r.errorMessage != null) {
        row.put("error", r.errorMessage);
      }
      rows.add(row);
    }
    root.put("results", rows);
    Files.writeString(outDir.resolve("results.json"), SimpleJson.toPrettyJson(root), StandardCharsets.UTF_8);
  }

  static String resolveEntryUrl(final String manifestUrl, final String baseUrl, final String entryPath) {
    if (hasExplicitScheme(entryPath)) {
      return entryPath;
    }
    if (manifestUrl == null && (baseUrl == null || baseUrl.isEmpty())) {
      try {
        return OffscreenRenderSession.resolveURL(entryPath).toExternalForm();
      } catch (final IOException ignored) {
        return entryPath;
      }
    }
    URI base = manifestUrl != null ? URI.create(manifestUrl) : URI.create(baseUrl);
    if (baseUrl != null && !baseUrl.isEmpty()) {
      final String normalizedBase = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
      base = hasExplicitScheme(normalizedBase)
          ? URI.create(normalizedBase)
          : base.resolve(normalizedBase);
    }
    if (entryPath.startsWith("/")) {
      final URI resolved = URI.create(manifestUrl != null ? manifestUrl : base.toString()).resolve(entryPath);
      return resolved.toString();
    }
    return base.resolve(entryPath).toString();
  }

  private static boolean hasExplicitScheme(final String path) {
    return path.regionMatches(true, 0, "http:", 0, 5)
        || path.regionMatches(true, 0, "https:", 0, 6)
        || path.regionMatches(true, 0, "file:", 0, 5)
        || path.regionMatches(true, 0, "data:", 0, 5);
  }

  private static String readText(final String urlStr) throws IOException {
    final URL url = OffscreenRenderSession.resolveURL(urlStr);
    final URLConnection conn = HarnessNetworkRequest.encodeHttpUrl(url).openConnection();
    conn.setConnectTimeout(10000);
    conn.setReadTimeout(15000);
    if (conn instanceof HttpURLConnection) {
      final HttpURLConnection http = (HttpURLConnection) conn;
      final int code = http.getResponseCode();
      if (code >= 400) {
        HarnessNetworkRequest.drainQuietly(http.getErrorStream());
        if (code == 404) {
          throw new FileNotFoundException("HTTP " + code + " for " + urlStr);
        }
        throw new IOException("HTTP " + code + " for " + urlStr);
      }
    }
    try (InputStream in = conn.getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (final IOException ioe) {
      if (conn instanceof HttpURLConnection) {
        HarnessNetworkRequest.drainQuietly(((HttpURLConnection) conn).getErrorStream());
      }
      throw ioe;
    }
  }

  private static String trimTrailingSlash(final String url) {
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  private static int parsePositiveInt(final String flag, final String value) {
    final int n;
    try {
      n = Integer.parseInt(value);
    } catch (final NumberFormatException nfe) {
      throw new IllegalArgumentException("Invalid integer for " + flag + ": '" + value + "'", nfe);
    }
    if (n <= 0) {
      throw new IllegalArgumentException(flag + " must be positive: " + value);
    }
    return n;
  }

  private static void splitCommaValues(final String value, final List<String> dest) {
    for (final String part : value.split(",")) {
      final String trimmed = part.trim();
      if (!trimmed.isEmpty()) {
        dest.add(trimmed);
      }
    }
  }

  private static List<String> readStringList(final Object value) {
    final List<Object> arr = SimpleJson.asArray(value);
    if (arr == null || arr.isEmpty()) {
      return List.of();
    }
    final List<String> out = new ArrayList<>(arr.size());
    for (final Object o : arr) {
      final String s = SimpleJson.asString(o);
      if (s != null && !s.isEmpty()) {
        out.add(s);
      }
    }
    return out;
  }

  private static boolean containsAllIgnoreCase(final List<String> haystack, final List<String> needles) {
    for (final String needle : needles) {
      boolean found = false;
      for (final String h : haystack) {
        if (needle.equalsIgnoreCase(h)) {
          found = true;
          break;
        }
      }
      if (!found) {
        return false;
      }
    }
    return true;
  }

  private static boolean containsAnyIgnoreCase(final List<String> haystack, final Set<String> needles) {
    for (final String h : haystack) {
      if (needles.contains(h.toLowerCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  private static Pattern compileGlob(final String glob) {
    final StringBuilder rx = new StringBuilder("^");
    for (int i = 0; i < glob.length(); i++) {
      final char c = glob.charAt(i);
      if (c == '*') {
        rx.append(".*");
      } else if (c == '?') {
        rx.append('.');
      } else {
        if ("\\.[]{}()+-^$|".indexOf(c) != -1) {
          rx.append('\\');
        }
        rx.append(c);
      }
    }
    rx.append('$');
    return Pattern.compile(rx.toString());
  }

  private static String deriveTestId(final String pathOrUrl) {
    String s = pathOrUrl.replace('\\', '/');
    final int q = s.indexOf('?');
    if (q != -1) {
      s = s.substring(0, q);
    }
    final int slash = s.lastIndexOf('/');
    final String name = (slash >= 0 && slash + 1 < s.length()) ? s.substring(slash + 1) : s;
    return name.isEmpty() ? "test" : name;
  }

  private static String allocateSafeName(final String id, final Set<String> used) {
    final StringBuilder sb = new StringBuilder(id.length());
    for (int i = 0; i < id.length(); i++) {
      final char c = id.charAt(i);
      if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
          || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_') {
        sb.append(c);
      } else {
        sb.append('_');
      }
    }
    final String base = sb.length() == 0 ? "test" : sb.toString();
    String candidate = base;
    int suffix = 1;
    while (!used.add(candidate)) {
      candidate = base + "_" + (++suffix);
    }
    return candidate;
  }

  private static final class RefKey {
    final String url;
    final int width;
    final int height;

    RefKey(final String url, final int width, final int height) {
      this.url = url;
      this.width = width;
      this.height = height;
    }

    @Override
    public boolean equals(final Object obj) {
      if (!(obj instanceof RefKey)) {
        return false;
      }
      final RefKey other = (RefKey) obj;
      return width == other.width && height == other.height && url.equals(other.url);
    }

    @Override
    public int hashCode() {
      return Objects.hash(url, width, height);
    }
  }

  private static final class RefImageCache {
    private final int maxEntries;
    private final Map<RefKey, BufferedImage> lru;
    private final ConcurrentHashMap<RefKey, CompletableFuture<BufferedImage>> inFlight =
        new ConcurrentHashMap<>();
    private final AtomicInteger hits = new AtomicInteger(0);
    private final AtomicInteger misses = new AtomicInteger(0);

    RefImageCache(final int maxEntries) {
      this.maxEntries = Math.max(0, maxEntries);
      this.lru = new LinkedHashMap<>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(final Map.Entry<RefKey, BufferedImage> eldest) {
          return size() > RefImageCache.this.maxEntries;
        }
      };
    }

    int getHits() {
      return hits.get();
    }

    int getMisses() {
      return misses.get();
    }

    BufferedImage getOrRender(
        final String refUrl,
        final int width,
        final int height,
        final OffscreenRenderSession session) throws Exception {
      final RefKey key = new RefKey(refUrl, width, height);
      if (maxEntries > 0) {
        synchronized (lru) {
          final BufferedImage cached = lru.get(key);
          if (cached != null) {
            hits.incrementAndGet();
            return cached;
          }
        }
      }

      final CompletableFuture<BufferedImage> mine = new CompletableFuture<>();
      final CompletableFuture<BufferedImage> existing = inFlight.putIfAbsent(key, mine);
      if (existing != null) {
        hits.incrementAndGet();
        try {
          return existing.get();
        } catch (final ExecutionException ee) {
          final Throwable cause = ee.getCause();
          if (cause instanceof Exception) {
            throw (Exception) cause;
          }
          throw new IOException("Reference render failed", cause);
        }
      }

      misses.incrementAndGet();
      try {
        final BufferedImage rendered;
        try {
          session.load(refUrl, width, height);
          rendered = session.renderImage();
        } finally {
          session.clear();
        }
        if (maxEntries > 0) {
          synchronized (lru) {
            lru.put(key, rendered);
          }
        }
        mine.complete(rendered);
        return rendered;
      } catch (final Throwable t) {
        mine.completeExceptionally(t);
        if (t instanceof Exception) {
          throw (Exception) t;
        }
        throw new IOException("Reference render failed", t);
      } finally {
        inFlight.remove(key, mine);
      }
    }
  }
}
