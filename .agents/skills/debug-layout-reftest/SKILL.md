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

## 1. Compare Test and Reference Source

1. Inspect the failing test markup/CSS and locate its `<link rel="match" ...>` reference document to confirm the expected visual result.
2. Check whether `RBlock`, `DelayedPair`, `RFlex`, `RTable`, `RUIControl`, or `RLine` owns the behavior under test (see `docs/HTML_Renderer.md`).

## 2. Run a One-Off Java Layout/Style Inspector

Write a standalone `.java` scratch file (per `AGENTS.md`, run directly with `java <file.java>` without a separate `javac` step):

- **No `package` declaration:** Keep the inspector in the default package when running from a scratch directory (or JDK single-file launch will fail on package/path mismatch); inspect protected/package-private fields (e.g., `bodyLayout`, `hasHScrollBar`, `hasVScrollBar`) via reflection if needed.
- **Always call `System.exit(0);`** at the end of `main()` so AWT/Swing or HTTP keepalive threads do not hang the process.
- **Use `FakeUserAgentContext().withInternalCSSEnabled(true)`** so inline/internal `<style>` sheets and UA CSS apply.
- **Match `HtmlBlockPanel` overflow when inspecting scrollbars:** Set `root.setDefaultOverflowX(RenderState.OVERFLOW_AUTO)` and `root.setDefaultOverflowY(RenderState.OVERFLOW_AUTO)` before `root.layout(w, h, true, true, null, false)`.
- **Classpath (requires compiled `bin/` from `ant` / `ant test`):**
  ```bash
  java -cp "src/HTML_Renderer/bin:src/Platform_Core/bin:src/Platform_Public_API/bin:src/Common/bin:test/bin/support:src/XAMJ_Build/ext/*" /path/to/InspectLayout.java
  ```
- Inspect both the test and reference documents side-by-side (`getBounds()`, `getVisualBounds()`, `bodyLayout.getVisualWidth()/getVisualHeight()`, `hasHScrollBar`/`hasVScrollBar`, margins/borders/insets, and `UIControl` widget bounds via `root.updateWidgetBounds(0, 0)`).

## 3. Account for Headless 72 DPI Scaling

- Headless Java runs at **72 DPI** (`1 CSS px = 0.75 device px` via `HtmlValues.getPixelSize(..., null, 0)`), whereas visual GUI runs under Xvfb use 96 DPI.
- Raw `availWidth`/`availHeight` passed to `root.layout(w, h, ...)` are device pixels.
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
