# Unit Testing Guide

JUnit 5 (`junit-platform-console-standalone` in `test/lib/`) running via Ant (`test/build.xml`, Java 17 target). Keep visual layout, Swing painting, and browser-chrome integration tests in Grinder / `Render_Harness` ([render-n-ui-tests.md](render-n-ui-tests.md)).

## Running Tests

| Command | Behavior |
|---|---|
| `ant test` | Build all modules and run headless tests (`--exclude-tag=gui`, plus isolated `db`/`isolated` forks). |
| `ant test -Dmodule=<Module>` | Compile & test one module (`Common`, `Platform_Public_API`, `Platform_Core`, `HTML_Renderer`, `Primary_Extension`, `Render_Harness`). |
| `ant test -Dtest=<FQCN>` | Run one test class using its fully qualified class name (or `<FQCN>#<method>`); combine with `-Dmodule=<Module>` to scope compilation/classpath. |
| `ant test-gui` | Run `@Tag("gui")` tests without `-Djava.awt.headless=true` (run under Xvfb when headless). |
| `ant clean` | Remove `src/*/bin`, `test/bin/`, `test/reports/`, and `test/tmp-profile/`. |

JUnit XML reports are written under `test/reports/`.

## Layout & Dependencies

- **Mirror production packages:** Place `<ClassUnderTest>Test.java` under `test/<Module>/org/lobobrowser/...` matching the target class's package for package-private access without keeping test classes in `src/`.
- **Shared fakes:** Put reusable lightweight fakes in `test/support/` (visible to `Platform_Core`, `HTML_Renderer`, `Primary_Extension`, and `Render_Harness`). `Common` and `Platform_Public_API` stay zero-internal-dep.
- **No extra frameworks:** Zero mocking libraries or annotation processors. Never place test JARs in `src/XAMJ_Build/ext/` (`ExtensionManager` loads all JARs there at browser runtime).

## Writing Guidelines

- **Structure & naming:** Follow Arrange → Act → Assert with descriptive method names; use `@ParameterizedTest` (`@CsvSource`, `@ValueSource`, `@MethodSource`) for parsers, formatters, URL rules, and MIME tables.
- **Fakes over mocks:** Implement small interfaces (`RequestRuleStore`, `UserAgentContext`, `ClientletRequest`, `ClientletResponse`, etc.) directly; avoid refactoring production code beyond tiny package-private seams when needed.
- **No external network:** Never contact external hosts or DNS. Use `com.sun.net.httpserver.HttpServer` on `new InetSocketAddress("127.0.0.1", 0)` and stop it in `@AfterEach`.
- **No `Thread.sleep()`:** Synchronize async/pool tests with `CountDownLatch` or `CompletableFuture` and bound with `@Timeout(5)`.
- **Profile isolation:** Forked test JVMs pass `-Dfile.encoding=UTF-8` and a wiped `-Dgngr.profile` under `test/tmp-profile/`; never read or mutate `~/.gngr/default`.
- **Custom URL schemes in untagged tests:** `about:`, `data:`, `res:`, and `vc:` handlers are not registered in plain unit tests. Construct them with `new URL(null, spec, dummyHandler)` rather than calling `URL.setURLStreamHandlerFactory` (which requires `@Tag("isolated")`).
- **Headless renderer tests (72 DPI):** Headless JVMs scale CSS `px` by `0.75` (`HtmlValues.getPixelSize(n + "px", null, 0)`), while `root.layout(w, h, ...)` takes raw device pixels. Derive compound expectations from constituent `getPixelSize` values (and integer-truncated `%` insets), pick overflow test sizes that exceed bounds at both 72 DPI and 96 DPI, and set `OVERFLOW_AUTO` on root `RBlock` when testing viewport scrollbars.
- **Bug fixes:** Write a failing regression test reproducing the bug first, fix production code, and keep the test in `test/`.

## `@Tag` Discipline

- **Untagged (default):** Pure, deterministic, headless-safe, `<100 ms` per test.
- **`@Tag("db")`:** Exercises H2/jOOQ (`StorageManager`); runs in a separate forked JVM with a fresh temp profile.
- **`@Tag("isolated")`:** Mutates JVM-global static state (`URL.setURLStreamHandlerFactory`, `JavaScript.init()`, `System.setProperty`); runs in a separate forked JVM.
- **`@Tag("gui")`:** Requires a display / Xvfb (e.g., `FontFactory`, Swing components); excluded from `ant test`, run via `ant test-gui`.
