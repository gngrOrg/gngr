# Guidelines
* Don't attempt to access any files or processes outside this repository. If necessary, explain the reason and plan, and ask before going ahead.
* Don't try to disassemble binaries or jar files, unless explicitly commanded to do so. Exceptions to this rule are the * jar files in `src/XAMJ_Build/ext/`.
* Prefer running standalone or one-off Java source files directly with `java <file.java>` (supported in modern JDKs) instead of compiling them separately with `javac`.
* Don't mention website URLs or website names, which might have been used during debugging, in comments and commit messages.
* When creating new files, apply LGPL license header with copyright notice as "Copyright (C) <year> gngrOrg". Don't change the license of existing files
* Group related changes together and keep unrelated changes separate; when a task spans multiple unrelated areas or phases, pause at logical commit boundaries so the user can review and commit before continuing.

# Java Coding guidelines
* Prefer immutability wherever possible.
* Use `final` to declare immutable variables and parameters wherever possible.
* Prefer multi-strings over concatenated strings with new-lines.
* Use Java source features available upto and including JDK 17.


# Documentation

Consult the relevant doc in docs/ before exploring a module or writing/running tests:

- [docs/Common.md](docs/Common.md) — src/Common/: thread pools, caches, event dispatch, URL/string/DOM helpers, Swing color/font/layout utilities, I/O streams.
- [docs/Platform_Public_API.md](docs/Platform_Public_API.md) — src/Platform_Public_API/: zero-dependency public contracts (ua, clientlet, io) shared across runtime, extensions, renderer, and harness.
- [docs/Platform_Core.md](docs/Platform_Core.md) — src/Platform_Core/: startup/reuse/Grinder server, OkHttp networking/caching/cookies, extension loader, per-origin request firewall & JVM security policy, H2/jOOQ storage, Swing frame/window shell.
- [docs/HTML_Renderer.md](docs/HTML_Renderer.md) — src/HTML_Renderer/: HTML/XHTML parser, DOM, jStyleParser CSS cascade & RenderState, box/inline/float/table layout & Swing painting, Rhino JS runtime & bridge.
- [docs/Primary_Extension.md](docs/Primary_Extension.md) — src/Primary_Extension/: browser chrome/menus/address bar, HTML/image/text/download clientlets, about:/data: protocols, history/bookmarks, search engines, preferences UI.
- [docs/Render_Harness.md](docs/Render_Harness.md) — src/Render_Harness/: standalone offscreen Grinder rendering harness (run-harness) for fast CSS/layout tests without chrome, firewall, or JS.
- [docs/XAMJ_Build.md](docs/XAMJ_Build.md) — src/XAMJ_Build/: shared third-party JARs (JDT annotations, ext/*.jar), -Dext.dirs classloading, LocalSecurityPolicy version-sync notes, legacy Lobo packaging.
- [docs/security.md](docs/security.md) — Local-access isolation: 5-tier `AddressSpace` lattice, subresource/pre-cache/DNS/socket/proxy/redirect gates, `RequestType.CHROME` provenance, and modal confirmation dialog.
- [docs/render-n-ui-tests.md](docs/render-n-ui-tests.md) — Running one-off GUI and rendering tests under Xvfb with Grinder (misc/GrinderTestClient.java, misc/runTest.sh).
- [docs/unit-testing.md](docs/unit-testing.md) — Writing and running JUnit 5 unit tests via Ant (test/, layout, @Tag rules, isolation).
