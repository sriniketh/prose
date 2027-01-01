# Build Logic & Convention Plugins

Prose's Gradle configuration lives in [`build-logic/`](../build-logic), an **included build** that
publishes seven convention plugins into the main build. Module `build.gradle.kts` files declare
*identity* (namespace, dependencies) and nothing else; everything shared — SDK levels, the JDK
toolchain, ProGuard wiring, Compose, Hilt — comes from a plugin.

This document is the reference for that setup: what each plugin does, why the set is shaped this
way, and the AGP 9 constraints that dictate how the plugins are written.

> **Toolchain:** AGP 9.2.1, Kotlin 2.4.0, KSP 2.3.9, Hilt 2.60, Gradle 9.6.1, JDK 17.
> The AGP 9 notes in [Constraints](#agp-9-constraints) matter — most convention-plugin material
> online (Now in Android included) targets AGP 8 and **will not compile here**.

---

## Contents

- [Layout](#layout)
- [The plugins](#the-plugins)
- [Which module applies what](#which-module-applies-what)
- [Coverage reporting](#coverage-reporting)
- [Screenshot tests](#screenshot-tests)
- [Static analysis](#static-analysis)
- [AGP 9 constraints](#agp-9-constraints)
- [How the pieces fit](#how-the-pieces-fit)
- [Adding a new module](#adding-a-new-module)
- [Changing a convention](#changing-a-convention)
- [Troubleshooting](#troubleshooting)

---

## Layout

```
build-logic/
├── settings.gradle.kts                  # separate build; points at the shared version catalog
└── convention/
    ├── build.gradle.kts                 # kotlin-dsl, plugin deps, plugin ID registration
    └── src/main/kotlin/com/sriniketh/prose/buildlogic/
        ├── ProjectExtensions.kt         # version-catalog access helper
        ├── KotlinConfig.kt              # shared Kotlin config (toolchain, compiler args)
        ├── AndroidConfig.kt             # shared Android config (SDKs, ProGuard)
        ├── JacocoConfig.kt              # shared unit-test JaCoCo wiring (Android side)
        ├── AndroidApplicationConventionPlugin.kt
        ├── AndroidLibraryConventionPlugin.kt
        ├── AndroidComposeConventionPlugin.kt
        ├── AndroidHiltConventionPlugin.kt
        ├── AndroidFeatureConventionPlugin.kt
        ├── AndroidScreenshotConventionPlugin.kt
        └── JvmLibraryConventionPlugin.kt
```

`build-logic` is a **separate Gradle build**, not a `buildSrc` directory, so editing one convention
plugin does not invalidate the whole main build's configuration cache. It is wired in from the root
[`settings.gradle.kts`](../settings.gradle.kts), whose `pluginManagement { }` block calls
`includeBuild("build-logic")` and declares the repositories (`google()`, `mavenCentral()`,
`gradlePluginPortal()`) an included build needs for itself, since it inherits none from the root.

`includeBuild` must be inside `pluginManagement`. A top-level `includeBuild` composites builds for
*dependency* substitution, not plugin resolution, and the plugin IDs will not be found.

[`build-logic/settings.gradle.kts`](../build-logic/settings.gradle.kts) declares its own repositories
(an included build inherits none) and its `dependencyResolutionManagement { versionCatalogs { } }`
block points a catalog also named `"libs"` at the very same `../gradle/libs.versions.toml` the
modules use, so plugin versions can never drift between the two builds.

The catalog carries the plugins' own JAR coordinates under `[libraries]` in
[`gradle/libs.versions.toml`](../gradle/libs.versions.toml) — separate from the `[plugins]` markers,
which only work in a `plugins { }` block. Look for `android-gradlePlugin`, `kotlin-gradlePlugin`,
`compose-gradlePlugin`, `ksp-gradlePlugin`, `hilt-gradlePlugin`, and `screenshot-gradlePlugin` there.

These are `compileOnly` in `build-logic/convention/build.gradle.kts` — the convention plugins need
AGP's *types* to compile, but AGP is already on the buildscript classpath at runtime via the root
`plugins { … apply false }` block. That root block is load-bearing; see
[constraint 4](#4-agp-as-compileonly-depends-on-the-root-plugins-block).

---

## The plugins

Seven plugins, deliberately **composable** — a module applies the two or three it needs rather than
one monolith. Each encodes *a decision*, not *a module*.

### `prose.jvm.library`

[`JvmLibraryConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/JvmLibraryConventionPlugin.kt)

Pure Kotlin/JVM module: applies `java-library` and `org.jetbrains.kotlin.jvm` — the latter **is**
still required here, since AGP 9's built-in Kotlin support covers Android modules only — then
`configureKotlin()`, which sets the JDK toolchain and with it the Java toolchain, so no separate
`java { toolchain { … } }` block is needed. It also applies `jacoco` and turns on XML + HTML reports
for the plugin's own default `jacocoTestReport` task (see [Coverage reporting](#coverage-reporting)).

### `prose.android.library`

[`AndroidLibraryConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidLibraryConventionPlugin.kt)

Applies AGP's library plugin, the shared Android + Kotlin configuration (`configureAndroidCommon`,
`configureKotlin`), and the shared unit-test JaCoCo wiring (`configureAndroidUnitTestJacoco`, see
[Coverage reporting](#coverage-reporting)), plus `consumerProguardFiles("consumer-rules.pro")` and a
`dependencies { }` block covering `junit`, `android-junit`, and `android-test-runner`.
`consumerProguardFiles`
is library-only (it lives on `LibraryVariantDimension`, not `CommonExtension`), so it sits here
rather than in the shared helper. Every library module already has a `consumer-rules.pro`; a new one
without it fails at `mergeDebugConsumerProguardFiles` with a clear message.

Note there is **no** `org.jetbrains.kotlin.android` — see [constraint 1](#1-do-not-apply-orgjetbrainskotlinandroid).

The dependency block gives every library module the JVM-unit-test basics (`junit`) and the two
things any `androidTest` needs regardless of Compose: `android-junit` (`androidx.test.ext:junit`,
the `AndroidJUnit4` class behind `@RunWith(AndroidJUnit4::class)`) and `android-test-runner`
(`androidx.test:runner`, the `AndroidJUnitRunner` *instrumentation* class every module's
`testInstrumentationRunner` — set in [`AndroidConfig.kt`](#shared-helpers) — names). Both are
declared explicitly rather than left to arrive transitively through `compose-junit`, so a module
gets them the moment it applies this plugin, whether or not it also has Compose.

### `prose.android.application`

[`AndroidApplicationConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidApplicationConventionPlugin.kt)

Structurally identical to the library plugin (same `configureAndroidCommon`, `configureKotlin`,
`configureAndroidUnitTestJacoco`, and an `android-junit`/`android-test-runner` dependencies block),
plus `targetSdk` (an application-only property) and
`buildFeatures.buildConfig = true` — `app` is the only module that gets `BuildConfig` generation for
free; every other module opts in per-module (`core-network` does, in its own `build.gradle.kts`).
`applicationId`, `versionCode`, and `versionName` deliberately stay in `app/build.gradle.kts` —
they are identity, not convention.

It also layers a second `buildTypes { release { } }` call on top of `configureAndroidCommon`'s,
turning on `isMinifyEnabled`/`isShrinkResources` and re-adding the same ProGuard files — `app` is the
only module where an R8 pass has full-program visibility (library modules' own isolated R8 passes
strip classes only referenced from sibling modules), so minification is enabled here rather than in
the shared helper.

The `android-junit`/`android-test-runner` pair is duplicated here rather than shared with the
library plugin because `app` applies `com.android.application`, not `com.android.library` — the two
plugins are siblings, not one built on the other, so each needs its own copy.

### `prose.android.compose`

[`AndroidComposeConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidComposeConventionPlugin.kt)

Applies *only* the Compose compiler plugin (`org.jetbrains.kotlin.plugin.compose`) and never AGP —
that is what makes it composable across `app` and library modules alike — then, deferred behind
`pluginManager.withPlugin("com.android.base")`, turns on `buildFeatures.compose` via a plain
`CommonExtension` lookup (the supertype of both `ApplicationExtension` and `LibraryExtension`, so one
lookup serves both). Its `dependencies { }` block adds the Compose BOM + bundle + tooling to
`implementation`/`debugImplementation`, and the BOM + `compose-junit` to `androidTestImplementation`.

The `pluginManager.withPlugin("com.android.base")` callback is what makes plugin **order in the
module's `plugins { }` block irrelevant**. `getByType` is eager, so a direct call would require the
Android plugin to be applied first; deferring until AGP's base plugin lands removes that trap.

`compose-junit` (`androidx.compose.ui:ui-test-junit4`, `createComposeRule()` and the
`onNodeWith*`/`assert*` semantics-tree API) is the **only** androidTest dependency this plugin adds —
`android-junit`/`android-test-runner` live in the library/application plugins instead, because those
two are useful to *any* module with `androidTest`, Compose or not (`core-db`'s DAO tests,
`core-platform`'s `UriExtensionsTest`), while `compose-junit` only matters to a module that actually
drives a `ComposeTestRule`.

### `prose.android.hilt`

[`AndroidHiltConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidHiltConventionPlugin.kt)

Applies KSP (`com.google.devtools.ksp`) then Hilt (`com.google.dagger.hilt.android`), and adds
`hilt-android` on `implementation` plus `hilt-compiler` on `ksp`. KSP is applied first because the
Hilt plugin looks for an annotation processor to attach to, and
because the `"ksp"` configuration only exists once the KSP plugin is applied.

Bundling KSP with Hilt is a judgement call: in this repo every KSP consumer is also a Hilt consumer
(`core-db` uses both Room and Hilt). If a module ever needs KSP without Hilt, split out a
`prose.android.ksp` plugin.

### `prose.android.feature`

[`AndroidFeatureConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidFeatureConventionPlugin.kt)

Applies `prose.android.library` + `prose.android.compose` + `prose.android.hilt`, then a
`dependencies { }` block: `implementation` on `core-design`, `core-data:api`, `core-models`, the
lifecycle/Compose-ViewModel libraries, and immutable collections; `testImplementation` on
`coroutines-test` and Turbine.

The one deliberate bundle: "this is a Prose feature module". A convention plugin can apply other
convention plugins by ID, which is the payoff of the composable design.

What is **not** here, and why:

- `junit` (`testImplementation`) and `android-junit`/`android-test-runner`/`compose-junit`
  (`androidTestImplementation`) — inherited transitively from `prose.android.library` and
  `prose.android.compose`, which this plugin already applies. Declaring them again here would be a
  pure duplicate.
- `core-platform` — `feature-viewhighlights` needs it only on `testImplementation`, so it stays a
  per-module line.
- `mockk` — only two of the four features use it. Two explicit lines beat two unused dependencies.
- `prose.android.screenshot` — applied alongside `prose.android.feature` in each module's `plugins { }`
  block rather than bundled, so a future feature module opts into carrying reference images only once
  it actually has screenshot tests.

### `prose.android.screenshot`

[`AndroidScreenshotConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidScreenshotConventionPlugin.kt)

Compose Preview Screenshot Testing: applies `com.android.compose.screenshot`, sets the
`android.experimental.enableScreenshotTest` experimental property on the module's `android { }`
extension, and adds the Compose BOM, `ui-tooling`, and `screenshot-validation-api` to
`screenshotTestImplementation`. Everything happens inside `pluginManager.withPlugin("com.android.base")`
because the screenshot plugin needs AGP applied first and the `screenshotTestImplementation`
configuration only exists after it is. It also sets each `PreviewScreenshotValidationTask`'s
`testEngineInput.threshold` to `0.00001` — the reason `screenshot-gradlePlugin` is `compileOnly` in
`build-logic` (AGP 9.4's `testOptions.screenshotTests` is the test-suite container, so the old
`imageDifferenceThreshold` DSL property is gone). The plugin's default threshold is `0`, and Linux CI
renders differ from macOS-generated references by 1–5 pixels at ±1 colour level around gradients;
`0.00001` absorbs that while a one-character text change still fails. The same flag also has to be on in
[`gradle.properties`](../gradle.properties); the screenshot plugin reads both.

This is the **standalone plugin** setup, which Google has deprecated in favour of AGP test suites
(`testOptions { screenshotTests.create(…) }`). Test suites need AGP 9.5.0-alpha03 or higher; moving to
them is a follow-up to an AGP upgrade, done by rewriting this one plugin. See
[Screenshot tests](#screenshot-tests) for how the tests themselves are laid out.

### Shared helpers

**[`ProjectExtensions.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/ProjectExtensions.kt)** —
Gradle does not generate type-safe catalog accessors for code compiled inside another build, so
`libs.versions.minSdkVersion` does not exist in plugin source. It reaches the catalog through its
runtime API instead: a `Project.libs` extension property (`VersionCatalogsExtension` lookup by name)
and a `VersionCatalog.version(name)` helper (`findVersion(name).get().requiredVersion`) — these are
what every `libs.version("…")` / `libs.findLibrary("…")` call in the other plugins resolves to.

The trade-off is that catalog keys become strings — a typo is a configuration-time
`NoSuchElementException` rather than a compile error. It still fails on the first build after the
mistake. Keys keep their dashes in this form: `findLibrary("cashapp-turbine")`.

**[`KotlinConfig.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/KotlinConfig.kt)** —
the shared `kotlin { }` configuration for both Android and JVM modules: a `configureKotlin()`
extension function that does one thing, `jvmToolchain(libs.version("jvmToolchainVersion").toInt())`,
against a plain `KotlinBaseExtension` lookup.

`KotlinBaseExtension` is the common supertype of the Android and JVM Kotlin extensions, and Gradle's
`getByType` matches on subtype — so one function serves `prose.android.library` and
`prose.jvm.library` both.

**[`AndroidConfig.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/AndroidConfig.kt)** —
the shared `android { }` configuration, taking a plain `CommonExtension` so it serves both `app` and
every library. `configureAndroidCommon(extension)` sets `compileSdk` and `compileSdkMinor` (two catalog
versions, since `compileSdk` only takes the major API level), `defaultConfig.minSdk` and
`testInstrumentationRunner`, `buildTypes["debug"].enableAndroidTestCoverage = true`,
`buildTypes["release"]`'s `isMinifyEnabled = false` + ProGuard files
(`proguard-android-optimize.txt` + the module's own `proguard-rules.pro`), and a `lint` block
(see [Static analysis](#static-analysis)). A module that needs different lint behavior layers a second
`lint { }` call in its own `build.gradle.kts` — AGP merges repeated calls into the same `Lint` object
rather than replacing it.

The property-access style (`defaultConfig.apply { }`, `buildTypes.getByName(…)`) is required, not
stylistic — see [constraint 3](#3-commonextension-exposes-defaultconfig-and-buildtypes-as-properties-only).

`buildConfig` generation is **not** part of this shared helper — only `app` and `core-network` read
a generated `BuildConfig` class, so `prose.android.application` sets
`buildFeatures.buildConfig = true` itself, and `core-network/build.gradle.kts` opts in explicitly.
The other nine Android modules get no `BuildConfig` class or compile task at all.

`enableAndroidTestCoverage` makes AGP instrument the debug variant so `connectedDebugAndroidTest`
produces its own JaCoCo data, surfaced through the auto-generated `createDebugAndroidTestCoverageReport`
task (HTML + XML, no custom task needed) — see [Coverage reporting](#coverage-reporting) below.

---

## Which module applies what

| Module | Plugins | Module-local configuration |
|---|---|---|
| `app` | `prose.android.application`, `prose.android.compose`, `prose.android.hilt` | `applicationId`, `versionCode`, `versionName` |
| `core-models` | `prose.jvm.library` | — |
| `core-platform` | `prose.android.library`, `prose.android.hilt` | — |
| `core-db` | `prose.android.library`, `prose.android.hilt` | `ksp { arg("room.schemaLocation", …) }` |
| `core-network` | `prose.android.library`, `prose.android.hilt`, `kotlin.serialization` | `apikey.properties` loading, `buildFeatures.buildConfig = true`, `buildConfigField`, `optIn` |
| `core-data:api` | `prose.android.library`, `prose.android.hilt`, `kotlin.serialization` | — |
| `core-data:impl` | `prose.android.library`, `prose.android.hilt` | — |
| `core-design` | `prose.android.library`, `prose.android.compose` | — |
| `feature-bookshelf` | `prose.android.feature`, `prose.android.screenshot` | — |
| `feature-searchbooks` | `prose.android.feature`, `prose.android.screenshot` | — |
| `feature-viewhighlights` | `prose.android.feature`, `prose.android.screenshot` | — |
| `feature-addhighlight` | `prose.android.feature`, `prose.android.screenshot` | — |

`kotlin.serialization` stays a catalog alias rather than a convention plugin — only two modules use
it, so a plugin would not earn its keep. Applying it *after* a convention plugin works fine.

Every module additionally declares its `namespace` and its own `dependencies { }` block.

---

## Coverage reporting

Every module gets a `jacocoTestReport` task producing HTML + XML from its unit tests — Android
modules via [`JacocoConfig.kt`](../build-logic/convention/src/main/kotlin/com/sriniketh/prose/buildlogic/JacocoConfig.kt)'s
`configureAndroidUnitTestJacoco()` (called from `prose.android.library` and
`prose.android.application`), JVM modules via the `jacoco` plugin's own default wiring to the plain
`test` task (`prose.jvm.library`). The task name is deliberately the same in both cases, so
`./gradlew jacocoTestReport` runs it project-wide regardless of module type.

Instrumented-test coverage needs no custom task at all: `enableAndroidTestCoverage = true` on the
debug build type (set in `AndroidConfig.kt`, see [above](#shared-helpers)) makes AGP instrument that
variant, and `connectedDebugAndroidTest` gets a sibling task, `createDebugAndroidTestCoverageReport`,
that runs the tests and writes `build/reports/coverage/androidTest/debug/connected/report.xml`.

CI (`.github/workflows/build.yml`) uploads both to Codecov as separate flags — `unittests` from the
`unit-tests` job, `androidtests` from the `ui-tests` job (the job that already has a device to run
`connectedDebugAndroidTest` on) — which Codecov merges into one project view. The `jacocoVersion`
catalog entry is the single source of truth both wiring paths read from, so it never drifts between
the Android and JVM cases. [`codecov.yml`](../codecov.yml) at the repo root excludes generated code
(Hilt, `R`, `BuildConfig`, DI modules) from the numbers and has both status checks (`project`,
`patch`) turned off — reporting only, no merge gating, until real thresholds are chosen.

`codecov.yml` also sets `max_report_age: false`. CI restores `jacocoTestReport` from the Gradle build
cache when a module's inputs haven't changed, and the restored XML keeps the session timestamp of the
run that first produced it. By default Codecov rejects an upload whose timestamp is more than 12 hours
old (`REPORT_EXPIRED`), which drops the whole `unittests` flag from the project number while CI stays
green.

### Excluding `@Preview` functions from coverage

JaCoCo ships a built-in bytecode filter (`AnnotationGeneratedFilter`, part of `org.jacoco.core`
itself, so it applies to both `jacocoTestReport` and AGP's `createDebugAndroidTestCoverageReport`
without any extra wiring) that drops a class or method from analysis if it carries an annotation
with `CLASS` or `RUNTIME` retention whose simple name **contains** `"Generated"`. The rule started
as an exact-match on `Generated` in JaCoCo 0.8.2 and was loosened to a contains-match in 0.8.3; the
`jacocoVersion` this repo pins (0.8.12) and the newer version AGP bundles for the instrumented-test
report path (0.8.14, visible in the HTML report footer) both carry the loosened rule.

[`GeneratedPreview`](../core-design/src/main/kotlin/com/sriniketh/core_design/ui/GeneratedPreview.kt)
is a marker annotation (`@Retention(AnnotationRetention.BINARY)`, `@Target(FUNCTION)`) declared in
`core-design` that leans on this filter. It is applied directly on every `@Preview`/`@PreviewLightDark`
function repo-wide, alongside the existing preview annotation:

```kotlin
@GeneratedPreview
@PreviewLightDark
@Composable
internal fun BookshelfScreenSuccessPreview() { … }
```

This was chosen over `classDirectories.exclude()` glob patterns: excludes operate at the whole-class
level, and a preview function's `FooKt` class is frequently shared with a real production composable
in the same file (`ProseTopAppBarKt` holds both `ProseTopAppBar` and `ProseTopAppBarPreview`) — a
glob exclude would hide that production composable's real coverage too. The annotation filter instead
removes only the annotated *method*, verified empirically (before/after `jacocoTestReport`/
`createDebugAndroidTestCoverageReport` HTML+XML) on `Typography.kt` first: `TypographyKt` disappeared
from the report entirely (it had exactly one method, and it was the annotated preview), while in a
mixed file like `ProseTopAppBar.kt`, `ProseTopAppBarKt` kept its production `ProseTopAppBar` method
at full coverage and only lost the `ProseTopAppBarPreview` method.

**Known residual gap:** the Compose compiler hoists a composable's non-capturing lambdas into a
synthetic `ComposableSingletons$FooKt` class, shared by every composable in that file. That class's
methods are never themselves annotated with `@GeneratedPreview` — only the enclosing source function
is — so they still count as missed. All nine annotated previews are affected, because each one wraps
its content in an `AppTheme { … }` lambda that gets hoisted. `Typography.kt`'s preview builds all of
its UI inline, so although `TypographyKt` disappears from the report, its
`ComposableSingletons$TypographyKt` entry stays. `ProseTopAppBarPreview` leaves its `AppTheme` body
and its `title = { Text(…) }` lambda. The other seven delegate to a production composable, and leave
the sample-data construction, that call, and the no-op callbacks.

Excluding `ComposableSingletons$FooKt` wholesale via `classDirectories.exclude()` was
considered and rejected for the same reason as above: that class also holds real, tested production
lambdas (default parameter values, etc.) in every one of these files.

---

## Screenshot tests

Feature modules that apply `prose.android.screenshot` keep host-side screenshot tests under
`src/screenshotTest/java/`, one `<Screen>ScreenshotTest.kt` per screen. Each test is a
`@PreviewTest` composable that wraps the screen's `internal` stateless composable in `AppTheme` and
feeds it a fixed UI state, so no ViewModel, Hilt, or network is involved. Reference PNGs are
committed under `src/screenshotTestDebug/reference/`.

The preview configurations come from multi-preview annotations in
[`core-design`'s `ScreenPreviews.kt`](../core-design/src/main/kotlin/com/sriniketh/core_design/ui/preview/ScreenPreviews.kt):

| Annotation | Configurations | Used for |
|---|---|---|
| `@ScreenSizePreviews` | 9 sizes: widths 400 / 610 / 900 dp × heights 400 / 500 / 1000 dp | the screen's main content state |
| `@ScreenVariantPreviews` | 400×500 dark theme, 400×500 at 1.5× font scale | the screen's main content state |
| `@ScreenStatePreviews` | 400×500 light and dark | secondary states (loading, empty, error) |

Preview names end up in the reference file names, and a `.` in one breaks them — hence
`large-font`, not `font 1.5x`.

```bash
./gradlew validateDebugScreenshotTest                         # compare against the references
./gradlew :feature-bookshelf:updateDebugScreenshotTest        # regenerate one module's references
```

The HTML report lands in `<module>/build/reports/screenshotTest/preview/debug/index.html`. CI runs
`validateDebugScreenshotTest` in its own `screenshot-tests` job and uploads that report as an artifact.

Known rendering gaps: layoutlib can't fetch Google Fonts, so text renders in the fallback font
rather than Noto Serif. Coil never loads network images, so thumbnails show `gradientPlaceholder()`.
`feature-addhighlight`'s `CropImageScreen` has no screenshot test: it decodes a real camera-image
`Uri` through `ContentResolver` and Cropify, which layoutlib has no way to supply.

---

## Static analysis

CI's `static-analysis` job runs `./gradlew ktlintCheck detekt lint`. ktlint and detekt are applied to
every module by the root [`build.gradle.kts`](../build.gradle.kts); Android Lint is configured in
`AndroidConfig.kt`.

| Tool | Configuration | Baseline |
|---|---|---|
| ktlint | [`.editorconfig`](../.editorconfig): `android_studio` style, 120 columns, composables exempt from function naming | None. Fix violations with `./gradlew ktlintFormat` |
| detekt | [`config/detekt/detekt.yml`](../config/detekt/detekt.yml) on top of detekt's defaults | `<module>/config/detekt/baseline.xml`, regenerated with `./gradlew detektBaseline` |
| Android Lint | `warningsAsErrors = true`; `AndroidGradlePluginVersion`, `GradleDependency` and `NewerVersionAvailable` are disabled because Renovate covers them | `<module>/lint-baseline.xml`, used only if the file exists |

ktlint tasks are excluded from the Gradle build cache: their results embed absolute paths, which leak
between checkouts sharing a cache, and a cached `ktlintFormat` does not rewrite the sources.

A new module needs no baseline files. AGP fails the build when a configured lint baseline is missing,
so `AndroidConfig.kt` sets `baseline` only when `lint-baseline.xml` is present.
To baseline an issue in a module that has no baseline yet, create `lint-baseline.xml` containing
`<issues />` and run `./gradlew :<module>:updateLintBaseline`; without the file the task writes nothing.

---

## AGP 9 constraints

Four AGP 9 behaviours differ from every AGP 8 tutorial, and each produces a confusing error.

### 1. Do **not** apply `org.jetbrains.kotlin.android`

AGP 9 has built-in Kotlin support. Applying the Kotlin Android plugin now fails hard:

```
> Failed to apply plugin 'org.jetbrains.kotlin.android'.
   > The 'org.jetbrains.kotlin.android' plugin is no longer required for Kotlin
     support since AGP 9.0.
```

This is why the Android convention plugins apply only AGP, yet modules still get a working
`kotlin { }` block. Only the *Android* Kotlin plugin is subsumed — `org.jetbrains.kotlin.jvm` is
still needed for `core-models`.

### 2. `CommonExtension` is no longer generic

In AGP 8 it was `CommonExtension<*, *, *, *, *, *>`. In AGP 9.2.1:

```kotlin
interface CommonExtension : ExtensionAware
interface LibraryExtension : CommonExtension, TestedExtension
interface ApplicationExtension : CommonExtension, ApkExtension, TestedExtension
```

Shared helpers take a plain `CommonExtension` — no star projections. Copying the NiA signature will
not compile.

### 3. `CommonExtension` exposes `defaultConfig` and `buildTypes` as properties only

The *action* overloads (`defaultConfig { … }`, `buildTypes { release { … } }`) are declared on the
concrete `LibraryExtension` / `ApplicationExtension` interfaces, not on `CommonExtension`. Inside a
helper typed as `CommonExtension` this fails with `Unresolved reference 'defaultConfig'`:

```kotlin
// ✗
defaultConfig {
	minSdk = 26
}

// ✓
defaultConfig.apply {
	minSdk = 26
}

// ✓ — the release { } / debug { } shortcuts are LibraryExtension member extensions
buildTypes.getByName("release") { … }
```

### 4. AGP as `compileOnly` depends on the root plugins block

`build-logic` declares AGP as `compileOnly`, which keeps it off the convention plugins' runtime
classpath. That works **only** because the root [`build.gradle.kts`](../build.gradle.kts) declares
every plugin with `apply false`, putting them on the shared buildscript classpath. Do not delete
that block — the failure is opaque:

```
> Could not generate a decorated class for type AndroidLibraryConventionPlugin.
   > com/android/build/api/dsl/LibraryExtension
```

---

## How the pieces fit

```
gradle/libs.versions.toml ──┬─→ build-logic (compileOnly plugin JARs, versions via runtime API)
                            │        │
                            │        ├─ prose.jvm.library ─────────→ core-models
                            │        │
                            │        ├─ prose.android.library ──┬──→ core-platform, core-db,
                            │        │                          │    core-network, core-data:api,
                            │        │                          │    core-data:impl, core-design
                            │        ├─ prose.android.compose ──┤
                            │        ├─ prose.android.hilt ─────┤
                            │        │                          │
                            │        ├─ prose.android.feature ──┴──→ the 4 feature-* modules
                            │        │   (= library + compose + hilt + shared deps)
                            │        │
                            │        ├─ prose.android.screenshot ──→ the 4 feature-* modules
                            │        │
                            │        └─ prose.android.application ─→ app
                            │
                            └─→ modules (libs.* accessors in build.gradle.kts)
```

---

## Adding a new module

1. `include(":new-module")` in the root [`settings.gradle.kts`](../settings.gradle.kts).
2. `touch new-module/consumer-rules.pro` (Android library modules only).
3. Write the build file — normally four lines:

```kotlin
plugins {
	id("prose.android.library")
}

android {
	namespace = "com.sriniketh.new_module"
}
```

Add `id("prose.android.compose")` if it has Compose UI, `id("prose.android.hilt")` if it has
injection, or replace all of them with `id("prose.android.feature")` if it is a feature module.

4. Update [`modules.md`](modules.md) — per-module entry, dependency graph, and the plugin table.

Do **not** re-add `compileSdk`, `minSdk`, `jvmToolchain`, `buildTypes`, or `buildFeatures.buildConfig`
to a module file. If you find yourself needing one of those, that is a signal the convention should
change instead — see below.

## Changing a convention

Anything that should apply to *every* module of a kind goes in `build-logic`, never copy-pasted
into module files. After editing:

```bash
./gradlew -p build-logic :convention:compileKotlin   # plugins compile
./gradlew assembleDebug                              # modules still configure and build
./gradlew test
./gradlew assembleDebug --configuration-cache        # run twice; second must say "reused"
```

To prove a dependency change did what you meant, diff the resolved graph:

```bash
./gradlew :feature-bookshelf:dependencies --configuration debugRuntimeClasspath
```

---

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `Plugin with id 'prose.android.library' not found` | `includeBuild("build-logic")` missing or outside `pluginManagement` | [Layout](#layout) |
| `Could not generate a decorated class … com/android/build/api/dsl/LibraryExtension` | AGP not on the runtime classpath | Keep the root `plugins { … apply false }` block ([4](#4-agp-as-compileonly-depends-on-the-root-plugins-block)) |
| `The 'org.jetbrains.kotlin.android' plugin is no longer required … since AGP 9.0` | A convention plugin applies the Kotlin Android plugin | Remove it ([1](#1-do-not-apply-orgjetbrainskotlinandroid)) |
| `Unresolved reference 'defaultConfig'` in a helper | Using the action form on `CommonExtension` | `defaultConfig.apply { }` ([3](#3-commonextension-exposes-defaultconfig-and-buildtypes-as-properties-only)) |
| `CommonExtension` "expects 6 type arguments" | Copied an AGP 8 snippet | Drop the star projections ([2](#2-commonextension-is-no-longer-generic)) |
| `Extension of type 'CommonExtension' does not exist` | Eager `getByType` before AGP is applied | Defer with `pluginManager.withPlugin("com.android.base")` |
| `libs` unresolved in `build-logic/convention/build.gradle.kts` | `versionCatalogs` block missing from `build-logic/settings.gradle.kts` | [Layout](#layout) |
| `libs.versions.minSdkVersion` unresolved in plugin *source* | Type-safe accessors are not generated for plugin projects | Use the `Project.libs` helper |
| `NoSuchElementException` at configuration time | Typo in a `findLibrary` / `findVersion` key | Check the key against `gradle/libs.versions.toml` |
| `Supplied consumer proguard configuration does not exist` | New library module without `consumer-rules.pro` | `touch <module>/consumer-rules.pro` |

---

## History

The `viewBinding = true` flag was also dropped during the migration — `app` and all four feature
modules enabled it despite the repo having no `res/layout` directory and no reference to a generated
binding class.

The migration landed as one commit per module (`ab2b200` through `5eb5c89`), each verified with
`./gradlew assembleDebug` before moving on. Module build files went from 617 lines total to 190,
against 259 lines of `build-logic`. The line count is roughly flat; the win is that `compileSdk`,
the Compose BOM, and the Hilt wiring each now have exactly one definition site instead of ten, six,
and nine.
