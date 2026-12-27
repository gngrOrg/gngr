# XAMJ_Build Design Overview

Scope: src/XAMJ_Build/ (0 Java files; shared third-party JAR dependency store for all modules + legacy Lobo 0.98.5 / IzPack packaging and documentation artifacts).
Active role: Supplies compile-time @NonNull/@Nullable annotations to every module and runtime CSS/JS extension JARs (ext/) loaded by Platform_Core's ExtensionManager (-Dext.dirs=../XAMJ_Build/ext) and Render_Harness.
Legacy role: Retains disabled Ant/IzPack installer scripts (build.xml.disabled, install.xml) and historical Lobo project docs; **not executed by src/build.xml**.

## 1. Active JAR Inventory & Module Consumers

| File (src/XAMJ_Build/) | Size | Library / Role | Compile / Runtime Consumers |
|---|---:|---|---|
| org.eclipse.jdt.annotation_2.0.100.v20150311-1658.jar | 17 KB | Eclipse JDT @NonNull / @Nullable annotations | **All 6 Java modules** (Common, Platform_Public_API, Platform_Core, HTML_Renderer, Primary_Extension, Render_Harness) |
| ext/js.jar | 1.2 MB | Mozilla Rhino JavaScript engine | HTML_Renderer (compile/runtime), Primary_Extension (SimpleDocument imports Scriptable), Render_Harness (runtime), Platform_Core (-Dext.dirs) |
| ext/jstyleparser-xxx.jar | ~700 KB | jStyleParser CSS parser & cascade engine (cz.vutbr.web.css.*) | HTML_Renderer, Render_Harness, Platform_Core (-Dext.dirs) |
| ext/antlr4-runtime-4.13.2.jar | 319 KB | ANTLR 4 runtime (required by jStyleParser 4.x) | HTML_Renderer, Render_Harness, Platform_Core (-Dext.dirs) |
| ext/unbescape-1.1.5.RELEASE.jar | 162 KB | Unbescape HTML/CSS/JS unescaping (used by jStyleParser / HTML_Renderer) | HTML_Renderer, Render_Harness, Platform_Core (-Dext.dirs) |
| ext/slf4j-api-1.7.25.jar | 41 KB | SLF4J API facade (used by jStyleParser) | HTML_Renderer, Render_Harness, Platform_Core (-Dext.dirs) |
| ext/jstyleDomBridge.jar | 18 KB | co.uproot.css.domimpl.* (JStyleSheetWrapper, StyleSheetBridge) | HTML_Renderer, Render_Harness, Platform_Core (-Dext.dirs) |
| ext/sac.jar | 15 KB | W3C SAC (Simple API for CSS) interfaces | HTML_Renderer, Render_Harness, Platform_Core (-Dext.dirs) |

*(Note: Core runtime dependencies — okhttp-jvm-5.5.1, okio-jvm-3.18.1, kotlin-stdlib-2.1.21, annotations-13.0, h2-1.4.196, jooq-3.4.2, javatuples-1.2, public-suffix-list — live in src/Platform_Core/lib/, not XAMJ_Build/.)*

## 2. How XAMJ_Build Integrates with Build & Runtime

```
Compile time (Ant & Eclipse):
  Common / Platform_Public_API / Platform_Core ──► XAMJ_Build/org.eclipse.jdt.annotation_*.jar
  HTML_Renderer / Primary_Extension / Render_Harness ──► annotations + XAMJ_Build/ext/*.jar

Runtime (Browser — Platform_Core/build.xml EntryPoint & misc/gngrDev.launch):
  java -Dext.dirs=../XAMJ_Build/ext -Dext.files=../HTML_Renderer/bin,../Primary_Extension/bin ...
    └─ ExtensionManager scans XAMJ_Build/ext/*.jar:
         • Only JARs matching KnownLibraryJar Scope.EXT_LIB (deduplicated to highest version) join shared librariesCL (URLClassLoader)
         • Stray/unrecognized JARs or non-extension directories in ext/ are skipped with a warning
         • librariesCL is parent ClassLoader of HTML_Renderer & Primary_Extension
    └─ LocalSecurityPolicy.getPermissions(CodeSource):
         • Grants per-JAR least-privilege permissions matched version-agnostically via KnownLibraryJar

Runtime (Render_Harness — Render_Harness/build.xml run):
  • Places all 8 XAMJ_Build JARs directly on JVM classpath (no ExtensionManager or SecurityManager)
```

## 3. Legacy Packaging & Documentation Artifacts

| File (src/XAMJ_Build/) | Status | Role |
|---|---|---|
| build.xml.disabled | Disabled | Legacy Lobo 0.98.5 Ant script (hardcoded /opt/XAMJ_Project, /opt/IzPack/, Java 1.4/1.5, removed modules cssparser/JWebContentExtension/Console/Detect_Ext/IzPack_RegistryPanel, AdSense Javadoc templates). Renamed .disabled so src/build.xml (includes="*/build.xml") skips it. |
| install.xml, process-panel.xml, default-shortcut-spec.xml, windows-shortcut-spec.xml | Unused | Legacy IzPack GUI installer config and Unix/Windows desktop shortcut specs for Lobo 0.98.5 (references legacy JavaFX 1.0 JARs and RegistryPanel.jar). |
| re_manifest.mf | Unused | Legacy executable JAR manifest for lobo.jar (Main-Class: org.lobobrowser.main.EntryPoint, Class-Path: lobo-pub.jar, Sealed: true). |
| .project, .externalToolBuilders/{Ant Builder,Installer Builder,API_Doc_Builder}.launch | Disabled | Legacy Eclipse external tool builders (all ATTR_BUILDER_ENABLED=false, hardcoded C:\opt\XAMJ_Project\XAMJ_Build\build.xml). |
| LICENSE.txt, README.txt, ACKNOWLEDGMENTS.txt, CONTRIBUTORS.txt, CHANGELOG.txt | Historical | GPLv2 license text, Lobo launch README, third-party acknowledgments (IzPack/Rhino/cssparser/JavaFX), Lobo contributors, and 1,869-line Lobo changelog through v0.98.5. |

## 4. Maintenance Invariants & Known Quirks

1. **Multi-file sync required when upgrading any JAR in XAMJ_Build/:**
   - Update src/HTML_Renderer/build.xml + .classpath, src/Primary_Extension/build.xml + .classpath, src/Render_Harness/build.xml + .classpath (and all 6 modules if updating org.eclipse.jdt.annotation_*.jar).
   - `LocalSecurityPolicy.getPermissions()` matches JARs version-agnostically via `src/Platform_Core/org/lobobrowser/security/KnownLibraryJar.java` (`<baseName>.jar` or `<baseName>[-_]<digit>...jar`). Routine version bumps no longer require editing `LocalSecurityPolicy`; adding a brand-new JAR requires registering it in `KnownLibraryJar` and adding a case in `LocalSecurityPolicy.addLibraryPermissions()`.
2. **`ext/` auto-loading is guarded:** `ExtensionManager` only auto-loads valid extensions (`gngr-extension.properties`) and `KnownLibraryJar` entries with `Scope.EXT_LIB` from `-Dext.dirs`. Stray JARs or non-extension directories are skipped with a `WARNING`, and duplicate versions of the same artifact log `SEVERE` and keep only the higher/versioned JAR. Still, keep `src/XAMJ_Build/ext/` free of backup or duplicate JARs.
3. **Audited permissions for all `ext/` JARs:** Every JAR in `src/XAMJ_Build/ext/` has an explicit entry in `KnownLibraryJar` and `LocalSecurityPolicy.addLibraryPermissions()`: `antlr4-runtime` receives read-only `line.separator` (its `getSafeEnv()` catches `SecurityException` and unused file helpers receive no `FilePermission`), while `unbescape` and `jstyleDomBridge` explicitly receive no extra runtime permissions.
4. **Do not rename build.xml.disabled to build.xml:** Root src/build.xml globs */build.xml and would attempt to run the broken legacy Lobo script.

## 5. Task-to-File Quick Index

| If working on… | Start at |
|---|---|
| Upgrading jStyleParser / Rhino / ANTLR / Unbescape / SLF4J | src/XAMJ_Build/ext/, src/HTML_Renderer/build.xml, src/Render_Harness/build.xml, src/Primary_Extension/build.xml, src/Platform_Core/org/lobobrowser/security/LocalSecurityPolicy.java |
| Upgrading @NonNull / @Nullable annotation JAR | src/XAMJ_Build/org.eclipse.jdt.annotation_*.jar + all 6 src/*/build.xml and .classpath files |
| Understanding how ext/ JARs are classloaded at runtime | src/Platform_Core/build.xml (EntryPoint -Dext.dirs), src/Platform_Core/org/lobobrowser/main/ExtensionManager.java |
| Inspecting legacy Lobo packaging / changelog history | src/XAMJ_Build/build.xml.disabled, install.xml, CHANGELOG.txt, ACKNOWLEDGMENTS.txt |
