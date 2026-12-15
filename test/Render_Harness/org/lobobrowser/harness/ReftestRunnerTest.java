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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.lobobrowser.harness.ReftestRunner.Options;
import org.lobobrowser.harness.ReftestRunner.RunSummary;
import org.lobobrowser.harness.ReftestRunner.TestStatus;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ReftestRunnerTest {

  private HttpServer server;
  private final AtomicInteger sharedRefHits = new AtomicInteger(0);
  private final AtomicBoolean officialGngrAvailable = new AtomicBoolean(true);
  private final AtomicInteger officialGngrHits = new AtomicInteger(0);

  @BeforeEach
  void setUp() throws IOException {
    sharedRefHits.set(0);
    officialGngrAvailable.set(true);
    officialGngrHits.set(0);
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(Executors.newCachedThreadPool());

    server.createContext("/suites/css21/pass-green.xht",
        ex -> send(ex, "application/xhtml+xml; charset=utf-8", boxPage("#00AA00")));
    server.createContext("/suites/css21/pass-green-2.xht",
        ex -> send(ex, "application/xhtml+xml; charset=utf-8", boxPage("#00AA00")));
    server.createContext("/suites/css21/near-green.xht",
        ex -> send(ex, "application/xhtml+xml; charset=utf-8", boxPage("#05AF05")));
    server.createContext("/suites/css21/fail-red.xht",
        ex -> send(ex, "application/xhtml+xml; charset=utf-8", boxPage("#CC0000")));
    server.createContext("/suites/css21/ref-green.xht", ex -> {
      sharedRefHits.incrementAndGet();
      send(ex, "application/xhtml+xml; charset=utf-8", boxPage("#00AA00"));
    });

    server.createContext("/api/manifest.json", ex -> send(ex, "application/json; charset=utf-8",
        "{\n"
            + "  \"schemaVersion\": 1,\n"
            + "  \"suite\": \"css21\",\n"
            + "  \"baseUrl\": \"/suites/css21/\",\n"
            + "  \"defaultViewport\": { \"width\": 120, \"height\": 90 },\n"
            + "  \"dpi\": 96,\n"
            + "  \"comparison\": { \"mode\": \"grinder-fuzzy\", \"channelThreshold\": 10, \"failureThreshold\": 25, \"failureScale\": 1.0 },\n"
            + "  \"tests\": [\n"
            + "    { \"id\": \"fail-red.xht\", \"testPath\": \"fail-red.xht\", \"refs\": [{ \"path\": \"ref-green.xht\", \"relation\": \"match\" }], \"flags\": [], \"tags\": [\"color\"] },\n"
            + "    { \"id\": \"pass-green.xht\", \"testPath\": \"pass-green.xht\", \"refs\": [{ \"path\": \"ref-green.xht\", \"relation\": \"match\" }], \"flags\": [], \"tags\": [\"color\"] },\n"
            + "    { \"id\": \"near-green.xht\", \"testPath\": \"near-green.xht\", \"refs\": [{ \"path\": \"ref-green.xht\", \"relation\": \"match\" }], \"flags\": [], \"tags\": [\"fuzzy\"] },\n"
            + "    { \"id\": \"pass-green-2.xht\", \"testPath\": \"pass-green-2.xht\", \"refs\": [{ \"path\": \"ref-green.xht\", \"relation\": \"match\" }], \"flags\": [], \"tags\": [\"color\"] },\n"
            + "    { \"id\": \"dom-skipped.xht\", \"testPath\": \"fail-red.xht\", \"refs\": [{ \"path\": \"ref-green.xht\", \"relation\": \"match\" }], \"flags\": [\"dom\"] }\n"
            + "  ]\n"
            + "}"));

    server.createContext("/api/baselines/official/gngr/results.json", ex -> {
      officialGngrHits.incrementAndGet();
      if (!officialGngrAvailable.get()) {
        final byte[] msg = "Not Found".getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(404, msg.length);
        try (OutputStream os = ex.getResponseBody()) {
          os.write(msg);
        }
        return;
      }
      send(ex, "application/json; charset=utf-8",
          "{\n"
              + "  \"runId\": \"official/gngr\",\n"
              + "  \"kind\": \"official\",\n"
              + "  \"browser\": \"gngr\",\n"
              + "  \"results\": {\n"
              + "    \"pass-green.xht\": \"FAIL\",\n"
              + "    \"fail-red.xht\": \"PASS\",\n"
              + "    \"near-green.xht\": \"PASS\",\n"
              + "    \"pass-green-2.xht\": \"PASS\"\n"
              + "  }\n"
              + "}");
    });

    server.createContext("/api/baselines/official/firefox/results.json", ex -> send(ex,
        "application/json; charset=utf-8",
        "{\n"
            + "  \"runId\": \"official/firefox\",\n"
            + "  \"kind\": \"official\",\n"
            + "  \"browser\": \"firefox\",\n"
            + "  \"results\": {\n"
            + "    \"pass-green.xht\": \"PASS\",\n"
            + "    \"fail-red.xht\": \"FAIL\",\n"
            + "    \"near-green.xht\": \"PASS\",\n"
            + "    \"pass-green-2.xht\": \"PASS\"\n"
            + "  }\n"
            + "}"));

    server.createContext("/api/baselines/latest/results.json", ex -> send(ex, "application/json; charset=utf-8",
        "{\n"
            + "  \"runId\": \"20261215-000001\",\n"
            + "  \"browser\": \"gngr\",\n"
            + "  \"results\": {\n"
            + "    \"pass-green.xht\": \"PASS\",\n"
            + "    \"fail-red.xht\": \"PASS\",\n"
            + "    \"near-green.xht\": \"PASS\",\n"
            + "    \"pass-green-2.xht\": \"PASS\"\n"
            + "  }\n"
            + "}"));

    server.start();
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  private String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private static String boxPage(final String hex) {
    return "<!DOCTYPE html><html xmlns=\"http://www.w3.org/1999/xhtml\">"
        + "<body style=\"margin:0;background-color:" + hex + ";\"></body></html>";
  }

  private static void send(final HttpExchange ex, final String contentType, final String body) throws IOException {
    final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", contentType);
    ex.sendResponseHeaders(200, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  @Test
  @Timeout(30)
  void adHocPairPassFailMismatchAndArtifacts(@TempDir final Path tempDir) throws Exception {
    final ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
    final ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
    final Path outDir = tempDir.resolve("pair-fail");

    final Options failOpts = Options.parseArgs(new String[] {
        "--test=" + baseUrl() + "/suites/css21/fail-red.xht",
        "--ref=" + baseUrl() + "/suites/css21/ref-green.xht",
        "--width=100",
        "--height=80",
        "--out=" + outDir
    });
    final RunSummary failSummary = ReftestRunner.run(failOpts, new PrintStream(outBuf), new PrintStream(errBuf));
    assertEquals(1, failSummary.failed);
    assertEquals(1, failSummary.exitCode);
    assertNotNull(failSummary.results.get(0).comparison.diffBBox);
    assertTrue(Files.isRegularFile(outDir.resolve("fail-red.xht/actual.png")));
    assertTrue(Files.isRegularFile(outDir.resolve("fail-red.xht/ref.png")));
    assertTrue(Files.isRegularFile(outDir.resolve("fail-red.xht/diff.png")));
    assertTrue(Files.isRegularFile(outDir.resolve("results.json")));

    final Options mismatchOpts = Options.parseArgs(new String[] {
        "--test=" + baseUrl() + "/suites/css21/fail-red.xht",
        "--ref=" + baseUrl() + "/suites/css21/ref-green.xht",
        "--mismatch",
        "--width=100",
        "--height=80"
    });
    final RunSummary mismatchSummary =
        ReftestRunner.run(mismatchOpts, new PrintStream(outBuf), new PrintStream(errBuf));
    assertEquals(1, mismatchSummary.passed);
    assertEquals(0, mismatchSummary.exitCode);
  }

  @Test
  @Timeout(30)
  void serverManifestAdoptsParityGroupsRefsAndDetectsRegressions(@TempDir final Path tempDir) throws Exception {
    final ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
    final ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
    final Path outDir = tempDir.resolve("manifest-out");

    final Options opts = Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--workers=2",
        "--fail-on-regression",
        "--out=" + outDir
    });
    final RunSummary summary = ReftestRunner.run(opts, new PrintStream(outBuf), new PrintStream(errBuf));

    // --server defaults to official/gngr baseline (getting 1 progression + 1 regression, unlike latest which has 0 progressions)
    assertEquals(1, officialGngrHits.get());
    assertEquals(4, summary.results.size());
    assertEquals(3, summary.passed);
    assertEquals(1, summary.failed);
    assertEquals(1, summary.progressions);
    assertEquals(1, summary.regressions);
    assertEquals(1, summary.exitCode);

    // Reference image should be fetched & rendered only once across all 4 tests
    assertEquals(1, sharedRefHits.get(), "Shared reference URL should render once across refCache/single-flight");
    assertEquals(1, summary.refCacheMisses);
    assertEquals(3, summary.refCacheHits);

    // Baseline shorthands: official/firefox and latest
    assertEquals(baseUrl() + "/api/baselines/official/gngr/results.json",
        ReftestRunner.resolveBaselineSource(baseUrl(), "official"));
    assertEquals(baseUrl() + "/api/baselines/official/firefox/results.json",
        ReftestRunner.resolveBaselineSource(baseUrl(), "official/firefox"));
    assertEquals(baseUrl() + "/api/baselines/latest/results.json?browser=gngr",
        ReftestRunner.resolveBaselineSource(baseUrl(), "latest"));
    assertEquals(baseUrl() + "/api/baselines/20261214-180813/results.json",
        ReftestRunner.resolveBaselineSource(baseUrl(), "20261214-180813"));

    final RunSummary firefoxBaseSummary = ReftestRunner.run(Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--baseline=official/firefox",
        "--workers=2"
    }), new PrintStream(outBuf), new PrintStream(new ByteArrayOutputStream()));
    assertEquals(0, firefoxBaseSummary.progressions);
    assertEquals(0, firefoxBaseSummary.regressions);

    final RunSummary latestBaseSummary = ReftestRunner.run(Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--baseline=latest",
        "--workers=2"
    }), new PrintStream(outBuf), new PrintStream(new ByteArrayOutputStream()));
    assertEquals(0, latestBaseSummary.progressions);
    assertEquals(1, latestBaseSummary.regressions);

    // Fallback to latest when official/gngr returns 404
    officialGngrAvailable.set(false);
    final ByteArrayOutputStream fallbackErr = new ByteArrayOutputStream();
    final RunSummary fallbackSummary = ReftestRunner.run(Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--filter=fail-red"
    }), new PrintStream(outBuf), new PrintStream(fallbackErr));
    assertEquals(1, fallbackSummary.regressions);
    assertTrue(fallbackErr.toString(StandardCharsets.UTF_8).contains("falling back")
        || fallbackErr.toString(StandardCharsets.UTF_8).contains("latest run baseline"));
    officialGngrAvailable.set(true);

    // Check --exact parity warning + near-green failure
    final Options exactOpts = Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--filter=near-green",
        "--no-baseline",
        "--exact"
    });
    final ByteArrayOutputStream exactErr = new ByteArrayOutputStream();
    final RunSummary exactSummary = ReftestRunner.run(exactOpts, new PrintStream(outBuf), new PrintStream(exactErr));
    assertEquals(1, exactSummary.failed);
    assertTrue(exactErr.toString(StandardCharsets.UTF_8).contains("Parity override"));

    // Verify outputs from first run can be reloaded as --baseline for next dev run
    final Options reloadBaselineOpts = Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--baseline=" + outDir.resolve("results.json"),
        "--only-baseline-fail",
        "--fail-on-regression"
    });
    final RunSummary onlyFailSummary = ReftestRunner.run(
        reloadBaselineOpts, new PrintStream(outBuf), new PrintStream(new ByteArrayOutputStream()));
    assertEquals(1, onlyFailSummary.results.size());
    assertEquals("fail-red.xht", onlyFailSummary.results.get(0).id);
    assertEquals(TestStatus.FAIL, onlyFailSummary.results.get(0).status);
    assertEquals(0, onlyFailSummary.regressions);
    assertEquals(0, onlyFailSummary.exitCode);
  }

  @Test
  @Timeout(30)
  void urlDumpModeAndRawGrinderBaselineFormatsWork(@TempDir final Path tempDir) throws Exception {
    final Path dumpDir = tempDir.resolve("dumps");
    final Options dumpOpts = Options.parseArgs(new String[] {
        "--urls=" + baseUrl() + "/suites/css21/pass-green.xht",
        "--width=90",
        "--height=60",
        "--out=" + dumpDir
    });
    final RunSummary dumpSummary = ReftestRunner.run(
        dumpOpts,
        new PrintStream(new ByteArrayOutputStream()),
        new PrintStream(new ByteArrayOutputStream()));
    assertEquals(1, dumpSummary.passed);
    assertEquals(0, dumpSummary.exitCode);
    final BufferedImage dumped = ImageIO.read(dumpSummary.results.get(0).artifactDir.toFile());
    assertEquals(90, dumped.getWidth());
    assertEquals(60, dumped.getHeight());

    // Raw Grinder results.json format ({ meta, css21-reftests: { results: [...] } })
    final Path rawGrinderJson = tempDir.resolve("grinder-raw.json");
    Files.writeString(rawGrinderJson,
        "{\n"
            + "  \"meta\": { \"browser\": \"gngr\", \"startDate\": \"2026-12-14\" },\n"
            + "  \"css21-reftests\": {\n"
            + "    \"totalCount\": 2,\n"
            + "    \"results\": [\n"
            + "      { \"id\": \"pass-green.xht\", \"pass\": false },\n"
            + "      { \"id\": \"fail-red.xht\", \"pass\": true }\n"
            + "    ]\n"
            + "  }\n"
            + "}",
        StandardCharsets.UTF_8);

    final Map<String, Boolean> loaded = ReftestRunner.loadBaseline(rawGrinderJson.toString());
    assertEquals(Boolean.FALSE, loaded.get("pass-green.xht"));
    assertEquals(Boolean.TRUE, loaded.get("fail-red.xht"));

    // Guard against writing inside grinder-report
    assertThrows(IllegalArgumentException.class, () -> Options.parseArgs(new String[] {
        "--test=" + baseUrl() + "/suites/css21/pass-green.xht",
        "--ref=" + baseUrl() + "/suites/css21/ref-green.xht",
        "--out=" + tempDir.resolve("grinder-report/run1")
    }));
  }

  @Test
  @Timeout(30)
  void dumpLayoutOnFailAndAlways(@TempDir final Path tempDir) throws Exception {
    final Path failOut = tempDir.resolve("dump-on-fail");
    final RunSummary failSummary = ReftestRunner.run(Options.parseArgs(new String[] {
        "--server=" + baseUrl(),
        "--tests=fail-red.xht,pass-green.xht",
        "--no-baseline",
        "--dump-layout-on-fail",
        "--out=" + failOut
    }), new PrintStream(new ByteArrayOutputStream()), new PrintStream(new ByteArrayOutputStream()));

    assertEquals(1, failSummary.failed);
    assertEquals(1, failSummary.passed);
    final Path failLayoutPath = failOut.resolve("fail-red.xht/layout.txt");
    assertTrue(Files.isRegularFile(failLayoutPath));
    final String failLayout = Files.readString(failLayoutPath, StandardCharsets.UTF_8);
    assertTrue(failLayout.contains("=== ACTUAL"));
    assertTrue(failLayout.contains("=== REFERENCE"));
    assertTrue(failLayout.contains("RBlock"));
    assertTrue(failLayout.contains("bounds="));
    assertTrue(failLayout.contains("scroll="));
    assertFalse(Files.exists(failOut.resolve("pass-green.xht/layout.txt")));

    final Path alwaysOut = tempDir.resolve("dump-always");
    final RunSummary alwaysSummary = ReftestRunner.run(Options.parseArgs(new String[] {
        "--test=" + baseUrl() + "/suites/css21/pass-green.xht",
        "--ref=" + baseUrl() + "/suites/css21/ref-green.xht",
        "--dump-layout",
        "--out=" + alwaysOut
    }), new PrintStream(new ByteArrayOutputStream()), new PrintStream(new ByteArrayOutputStream()));
    assertEquals(1, alwaysSummary.passed);
    assertTrue(Files.isRegularFile(alwaysOut.resolve("pass-green.xht/layout.txt")));
  }
}
