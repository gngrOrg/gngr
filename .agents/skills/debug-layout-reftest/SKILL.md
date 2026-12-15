---
name: debug-layout-reftest
description: >-
  Guides step-by-step diagnosis and regression testing of CSS layout and
  reftest failures in gngr using one-off Java inspection scripts and headless
  JUnit 5 tests. Use when the user asks to debug a failing reftest, compare a
  layout test against its reference, or isolate a box-sizing, positioning, or
  scrollbar mismatch in HTML_Renderer.
---

# Debug CSS Layout & Reftest Regressions

Follow this workflow when diagnosing a failing layout test or reftest mismatch in `HTML_Renderer`.

## 1. Compare Test, Reference Source, and Fast Visual Diff (`misc/runReftest.sh`)

0. **When triaging a batch reftest report (`results.json`):** Diff current vs. baseline `{id: pass}` results (only reading paths outside the repo when explicitly provided or approved per `AGENTS.md`), cluster regressions by test family/CSS feature, inspect one representative test/reference pair per cluster, and spot-check representative progressions touching the same layout path before finalizing a fix.
1. **Quick 96 DPI visual reproduction via `misc/runReftest.sh`:** When Grinder's read-only HTTP server (`grinder serve`) is available (default `http://127.0.0.1:3010`), or on a local `--test`/`--ref` pair, run `ReftestRunner` under 96 DPI Xvfb before writing custom scripts:
   ```sh
   misc/runReftest.sh --server=http://127.0.0.1:3010 --tests=<test.xht> --dump-layout-on-fail --out=<scratch-dir>
   ```
   - Compares against the checked-in `official/gngr` baseline by default (`--baseline=latest` or `--baseline=<runId>` selects run archives); writes `actual.png`, `ref.png`, `diff.png`, and `layout.txt` (both actual & reference `RBlock`/`RBlockViewport`/`PositionedRenderable` trees) on failures.
   - Pass `--no-build` on repeated queries and `--filter` / `--only-baseline-fail` / `--fail-on-regression` for fast batch regression checks after edits. Set `--workers=$(( $(nproc) + 2 ))` (number of processors + 2) to overlap HTTP/disk I/O and readiness waits with CPU work, and **omit `--out`** during fast sweeps (passing `--out` encodes 3 PNGs for every failing test, including known baseline failures; only pass `--out=<scratch-dir>` and `--dump-layout-on-fail` when inspecting specific failures).
2. Inspect the failing test markup/CSS and locate its `<link rel="match" ...>` reference document to confirm the expected visual result.
3. Check whether `RBlock`, `DelayedPair`, `RFlex`, `RTable`, `RUIControl`, or `RLine` owns the behavior under test (see `docs/HTML_Renderer.md`).

## 2. Run a One-Off Java Layout/Style Inspector

Write a standalone `.java` scratch file (per `AGENTS.md`, run directly with `java <file.java>` without a separate `javac` step), or pipe a short read-only snippet into `jshell --class-path ... - <<'EOF'` when no scratch file is needed:

- **No `package` declaration:** Keep the inspector in the default package when running from a scratch directory (or JDK single-file launch will fail on package/path mismatch); inspect protected/package-private fields (e.g., `bodyLayout`, `hasHScrollBar`, `hasVScrollBar`) via reflection if needed.
- **Always call `System.exit(0);`** at the end of `main()` so AWT/Swing or HTTP keepalive threads do not hang the process.
- **Use `FakeUserAgentContext().withInternalCSSEnabled(true)`** so inline/internal `<style>` sheets and UA CSS apply.
- **Sanitize `.xht` markup for `DocumentBuilderImpl` + `FakeUserAgentContext`:** Strip `<![CDATA[` and `]]>` from `<style>` blocks (HTML-mode parsing otherwise drops CDATA-wrapped CSS rules) and strip `background-image:[^;]+;` declarations so `FakeUserAgentContext.createHttpRequest()` does not throw `UnsupportedOperationException`.
- **Dump full trees including positioned/floated subtrees:** `BaseElementRenderable` is package-private, so inspect elements via `BoundableRenderable.getModelNode()`; unwrap `PositionedRenderable.renderable` via reflection when recursing `RCollection.getRenderables(false)` so floats and `position: absolute`/`relative` subtrees are not hidden.
- **Match `HtmlBlockPanel` overflow when inspecting scrollbars:** Set `root.setDefaultOverflowX(RenderState.OVERFLOW_AUTO)` and `root.setDefaultOverflowY(RenderState.OVERFLOW_AUTO)` before `root.layout(w, h, true, true, null, false)`.
- **Classpath (requires compiled `bin/` from `ant` / `ant test`):**
  ```bash
  java -cp "src/HTML_Renderer/bin:src/Platform_Core/bin:src/Platform_Public_API/bin:src/Common/bin:test/bin/support:src/XAMJ_Build/ext/*" /path/to/InspectLayout.java
  ```
- Inspect both the test and reference documents side-by-side (`getBounds()`, `getVisualBounds()`, `bodyLayout.getVisualWidth()/getVisualHeight()`, `hasHScrollBar`/`hasVScrollBar`, margins/borders/insets, and `UIControl` widget bounds via `root.updateWidgetBounds(0, 0)`).

## 3. Account for Headless 72 DPI, Box Model, and FontMetrics Quirks

- Headless Java runs at **72 DPI** (`1 CSS px = 0.75 device px` via `HtmlValues.getPixelSize(..., null, 0)`), whereas visual GUI runs under Xvfb use 96 DPI.
- Raw `availWidth`/`availHeight` passed to `root.layout(w, h, ...)` are device pixels.
- Explicit `font-size: 16px` scales to `12px` at 72 DPI, whereas unset/inherited default font size stays `HtmlValues.DEFAULT_FONT_SIZE` (`16.0f`); derive expectations from `getComputedFontSize()` and `HtmlValues.getPixelSize(...)`.
- `RBlock.getHeight()` includes vertical margins (margin-box height), while `bodyLayout.getHeight()` is content + padding height.
- Java AWT `FontMetrics` can report `ascent + descent = fontSize + 1` (e.g., Ahem at 16/72/96px), making `line-height: 1em` have `lead = -1`; check actual `FontMetrics` at both 72px and 96px when diagnosing 1px vertical shifts.
- When verifying layout math at 72 DPI:
  - Derive expected compound lengths from constituent `HtmlValues.getPixelSize(...)` values (do not assume `px(a + b) == px(a) + px(b)`).
  - Account for integer truncation in `HtmlInsets` percentages (`(dim * pct) / 100`).
  - Choose overflow test coordinates that still exceed container bounds at `0.75x` scale.

## 4. Triage Scope Before Editing

- **Fix in scope** if the mismatch comes from the layout change being worked on (regression, wrong constraint precedence, missing cache invalidation, wrong viewport height check, widget inset offset).
- **Defer to `plans/`** if the layout diff merely exposes an unrelated missing CSS feature (for example, `line-height` half-leading or unrelated inline box/stacking context behavior); document the exact cause and required follow-up in `plans/`.

## 5. Add Regression Test and Verify

1. Add a package-mirrored headless JUnit 5 test under `test/HTML_Renderer/org/lobobrowser/html/renderer/` (follow `docs/unit-testing.md`).
2. Run the targeted test, then the module suite, then the full suite:
   ```bash
   ant test -Dmodule=HTML_Renderer -Dtest=<TestClass>
   ant test -Dmodule=HTML_Renderer
   ant test
   ```
