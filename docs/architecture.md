# Architecture

Prose follows **unidirectional data flow (UDF)** with a clean, layered, multi-module structure. Data
moves in one direction — from data sources up to the UI — and user intent moves back down as method
calls. The same shape repeats in every feature, so once you understand one screen you understand all
of them.

```
 ┌─────────────────────────────────────────────────────────────┐
 │  Presentation (feature-* modules)                            │
 │  Compose screen  ⇄  ViewModel (StateFlow + effect Channel)   │
 └───────────────▲───────────────────────────┬─────────────────┘
                 │ UiState / Effect           │ Repository / UseCase call
 ┌───────────────┴───────────────────────────▼─────────────────┐
 │  Domain + Data API (core-data:api)                           │
 │  Repository interfaces + UseCases (feature-visible surface)  │
 └───────────────▲───────────────────────────┬─────────────────┘
                 │ implements                 │ Result<DomainModel>
 ┌───────────────┴───────────────────────────▼─────────────────┐
 │  Data impl (core-data:impl)                                  │
 │  Repository impls  →  transformers (DTO/Entity ↔ Model)      │
 └───────────────▲───────────────────────────┬─────────────────┘
                 │ Result<DomainModel>        │
 ┌───────────────┴──────────┬────────────────▼─────────────────┐
 │ core-network (Retrofit)  │ core-db (Room)   │ core-platform  │
 │ Google Books API         │ book-db          │ files, time    │
 └──────────────────────────┴──────────────────┴────────────────┘
```

The canonical pipeline (also stated in `AGENTS.md`):

```
Network / Database → Repository → (UseCase, where one exists) → ViewModel → Compose UI
```

A feature module **never** talks to `core-network`, `core-db`, or `core-data:impl` directly. Its
only data dependency is `core-data:api`, a thin module of repository interfaces and use cases;
`core-data:impl` holds the actual repository implementations and is wired in only by `app`, which
Hilt needs to see it to satisfy the bindings. This api/impl split means a change to the
implementation (swap a data source, rework a transformer) never forces a feature module to
recompile.

---

## Layers

### Domain models — `core-models`

Pure Kotlin (`java-library` + `kotlin-jvm`, no Android dependencies). Holds the three domain types
that flow through the whole app:

- [`Book` / `BookInfo`](../core-models/src/main/java/com/sriniketh/core_models/book/Book.kt)
- [`Highlight`](../core-models/src/main/java/com/sriniketh/core_models/book/Highlight.kt)
- [`BookSearch`](../core-models/src/main/java/com/sriniketh/core_models/search/BookSearch.kt)

These are the lingua franca: network DTOs and Room entities are mapped to/from them at the
`core-data:impl` boundary, so nothing above `core-data:api` ever sees a Retrofit or Room type.

### Data sources

| Module | Responsibility | Key types |
|--------|----------------|-----------|
| [`core-network`](../core-network) | Google Books API client. | [`BooksApi`](../core-network/src/main/java/com/sriniketh/prose/core_network/retrofit/BooksApi.kt), [`BooksRemoteDataSource`](../core-network/src/main/java/com/sriniketh/prose/core_network/BooksRemoteDataSource.kt), [`Volumes`](../core-network/src/main/java/com/sriniketh/prose/core_network/model/Volumes.kt) DTOs |
| [`core-db`](../core-db) | Room database `book-db`. | [`BookDatabase`](../core-db/src/main/java/com/sriniketh/core_db/BookDatabase.kt), [`BookDao`](../core-db/src/main/java/com/sriniketh/core_db/dao/BookDao.kt), [`HighlightDao`](../core-db/src/main/java/com/sriniketh/core_db/dao/HighlightDao.kt), entities |
| [`core-platform`](../core-platform) | OS abstractions that keep `core-data` testable. | [`FileSource`](../core-platform/src/main/java/com/sriniketh/core_platform/FileSource.kt), [`DateTimeSource`](../core-platform/src/main/java/com/sriniketh/core_platform/DateTimeSource.kt), URI/log extensions |

### Repository + domain — `core-data:api` / `core-data:impl`

`core-data` is split into a thin **api** module (what features see) and an **impl** module (how it's
actually done), so a feature only ever compiles against interfaces and use cases:

- **`core-data:api`** — [`BooksRepository`](../core-data/api/src/main/java/com/sriniketh/core_data/BooksRepository.kt)
  and [`HighlightsRepository`](../core-data/api/src/main/java/com/sriniketh/core_data/HighlightsRepository.kt)
  interfaces; use cases in
  [`usecases/`](../core-data/api/src/main/java/com/sriniketh/core_data/usecases) with an
  `operator fun invoke()`; and the export DTOs in
  [`models/`](../core-data/api/src/main/java/com/sriniketh/core_data/models). ViewModels inject the
  repository interfaces directly for single-repository operations; use cases exist only where logic
  spans sources or is worth sharing — `ExportHighlightsUseCase` (both repositories + `FileSource`)
  and `FormatHighlightTimestampUseCase`. Depends only on `core-models` and `core-platform` — never on
  `core-network` or `core-db`.
- **`core-data:impl`** — `*Impl` classes
  ([`BooksRepositoryImpl`](../core-data/impl/src/main/java/com/sriniketh/core_data/impl/BooksRepositoryImpl.kt),
  [`HighlightsRepositoryImpl`](../core-data/impl/src/main/java/com/sriniketh/core_data/impl/HighlightsRepositoryImpl.kt))
  that orchestrate network + db and map DTO/entity ↔ domain model via extension functions in
  [`transformers/`](../core-data/impl/src/main/java/com/sriniketh/core_data/impl/transformers) (e.g.
  `Volume.asBook()`, `Book.asBookEntity()`, `BookEntity.asBook()`), plus the `DataModule` Hilt
  bindings. Depends on `core-data:api`, `core-network`, `core-db`, `core-platform`, `core-models`.
  Nothing outside `core-data:impl` and `app` (which wires it in for Hilt) ever imports from it.

### Design system — `core-design`

Shared Compose theme ([`Theme.kt`](../core-design/src/main/kotlin/com/sriniketh/core_design/ui/theme/Theme.kt),
dynamic color), reusable components (`ProseTopAppBar`, `NavigationBack`, `Placeholder`), typography,
animation specs, and the
[`CompositionLocals`](../core-design/src/main/kotlin/com/sriniketh/core_design/ui/CompositionLocals.kt)
(`LocalSharedTransitionScope`, `LocalAnimatedVisibilityScope`) used for shared-element transitions.

### Presentation — `feature-*` and `app`

Each feature module owns its Compose screens, ViewModels, and feature-local DI. The `app` module
hosts the single Activity, the navigation graph, and app-level bindings.

---

## The UDF contract

Every ViewModel in the codebase follows the same pattern (`SearchBookViewModel` is state-only, with
no effect `Channel`). Use it as the template when adding a screen.

**State** — an immutable data class exposed as a read-only `StateFlow`:

```kotlin
private val _uiState = MutableStateFlow(SomeUiState())
internal val uiState: StateFlow<SomeUiState> = _uiState.asStateFlow()
```

**Effects** — one-shot events (snackbars, navigation, share sheet) exposed via a buffered `Channel`
so they fire exactly once and are not replayed on recomposition / config change:

```kotlin
private val _effects = Channel<SomeEffect>(Channel.BUFFERED)
internal val effects: Flow<SomeEffect> = _effects.receiveAsFlow()
```

**Actions** — user intent. Simpler screens expose plain functions (`viewModel.saveHighlight(...)`);
[`ViewHighlightsViewModel`](../feature-viewhighlights/src/main/java/com/sriniketh/feature_viewhighlights/ViewHighlightsViewModel.kt)
uses a sealed `ViewHighlightsAction` dispatched through a single `processAction(...)`.

**Collection in Compose** — screens read state with `collectAsStateWithLifecycle()` and drain effects
inside `repeatOnLifecycle(STARTED)`.

**Nav args and one-shot loads** — a ViewModel that loads data for a nav arg (`bookId`, `uri`,
`highlightId`) injects `SavedStateHandle`, which `hiltViewModel()` fills from the current
`NavBackStackEntry`, and starts the load from `init`. The key is the property name on the
`@Serializable` route in
[`Navigation.kt`](../app/src/main/java/com/sriniketh/prose/Navigation.kt), and the value is already
URL-decoded. Screens must not start the load from a `LaunchedEffect`: rotation rebuilds the
composition but keeps the ViewModel, so the effect would run the load again on the same instance.
State that must also survive process death is written back to the same `SavedStateHandle`:
`EditAndSaveHighlightViewModel` keeps the draft text and the original `savedOnEpochMillis`, and
`CaptureAndCropImageViewModel` keeps the photo URI and whether the photo has been taken.

**State design conventions:**
- UI state classes hold only what the screen renders. Domain models are mapped to per-screen
  `*UiState` types inside the ViewModel (e.g. `Book.asBookshelfUIState()`).
- List fields use `kotlinx.collections.immutable` (`ImmutableList`, `persistentListOf()`) so Compose
  treats them as stable and skips needless recomposition.
- `@StringRes Int` is carried in effects/state rather than resolved strings, keeping ViewModels free
  of `Context`.

**Error handling** — repositories and use cases return Kotlin `Result<T>`. Failures are logged with
Timber using the `T.logTag()` extension
([`LogExtensions.kt`](../core-platform/src/main/java/com/sriniketh/core_platform/LogExtensions.kt))
and surfaced to the user in one of two ways. ViewModels branch on `result.isSuccess` /
`result.isFailure`.
- **Persistent error state** — the bookshelf, book search, book info, and highlights loads set a
  `@StringRes errorMessage` in their UI state, and the screen shows it with a Retry button until the
  next attempt.
- **`ShowMessage` effect** — every other failure shows a one-shot snackbar.

---

## Dependency injection (Hilt)

Hilt wires everything. Conventions:

- One `@Module object`/`abstract class` per layer, installed in `SingletonComponent`.
- Interface → implementation bindings use `@Binds` (abstract module) or `@Provides` (object module).
- ViewModels are `@HiltViewModel` and obtained in Compose with `hiltViewModel()`.

| Module file | Binds / provides |
|-------------|------------------|
| [`NetworkModule`](../core-network/src/main/java/com/sriniketh/prose/core_network/di/NetworkModule.kt) | `Retrofit`/`BooksApi` (singleton), `BooksRemoteDataSource` |
| [`DatabaseModule`](../core-db/src/main/java/com/sriniketh/core_db/dagger/DatabaseModule.kt) | `BookDatabase` (singleton), `BookDao`, `HighlightDao` |
| [`DataModule`](../core-data/impl/src/main/java/com/sriniketh/core_data/impl/di/DataModule.kt) | `BooksRepository`, `HighlightsRepository`, `@IoDispatcher`-qualified `CoroutineDispatcher` |
| [`PlatformModule`](../core-platform/src/main/java/com/sriniketh/core_platform/dagger/PlatformModule.kt) | `DateTimeSource`, `java.time.Clock` |
| [`AppModule`](../app/src/main/java/com/sriniketh/prose/dagger/AppModule.kt) | `FileSource` → `FileSourceImpl` |
| [`TextAnalysisModule`](../feature-addhighlight/src/main/java/com/sriniketh/feature_addhighlight/dagger/TextAnalysisModule.kt) | `TextAnalyzer` → `TextAnalyzerImpl` |

> **Note — split interface/impl.** `FileSource` is *declared* in `core-platform` but *implemented*
> in `app` ([`FileSourceImpl`](../app/src/main/java/com/sriniketh/prose/files/FileSourceImpl.kt)),
> because the implementation needs `FileProvider` + the app's `packageName`/authority. `core-data:api`
> depends only on the interface. `DateTimeSource`, by contrast, is implemented and bound inside
> `core-platform`. `FileSource.writeToFile`/`deleteFile` are `suspend` and dispatch onto the
> `@IoDispatcher` `CoroutineDispatcher` inside `FileSourceImpl`, so callers never do disk I/O on Main.
>
> **Note — `core-data:impl` and Hilt aggregation.** Feature modules depend only on `core-data:api`,
> so nothing pulls `core-data:impl` (and its `DataModule`) into the app's dependency graph
> transitively. `app/build.gradle.kts` declares `implementation(project(":core-data:impl"))`
> explicitly so Hilt's aggregating component in `app` sees the `BooksRepository`/`HighlightsRepository`
> bindings.
>
> **Note — `@IoDispatcher` qualifier.** The qualifier annotation itself lives in `core-platform`
> ([`IoDispatcher`](../core-platform/src/main/java/com/sriniketh/core_platform/dagger/IoDispatcher.kt))
> so every module that depends on `core-platform` can inject the dispatcher, even ones (like `app`)
> that don't use `core-data:api`; the binding itself is provided by `core-data:impl`'s `DataModule`.

The application class [`ProseApplication`](../app/src/main/java/com/sriniketh/prose/ProseApplication.kt)
is `@HiltAndroidApp` and plants a Timber `DebugTree` in debug builds.
[`MainActivity`](../app/src/main/java/com/sriniketh/prose/MainActivity.kt) is `@AndroidEntryPoint`.

---

## Navigation

Navigation Compose with **type-safe `@Serializable` routes** (Navigation 2.8+ pattern), defined as
`@Serializable` `data object`/`data class` route types in
[`Navigation.kt`](../app/src/main/java/com/sriniketh/prose/Navigation.kt) and wired in
[`ProseAppScreen.kt`](../app/src/main/java/com/sriniketh/prose/ProseAppScreen.kt) via
`composable<RouteType> { ... }`. The start destination is the `Bookshelf` route object. Navigation
is done with route instances (`navController.navigate(ViewHighlights(bookId))`); arguments are read
in two ways:
- `ProseAppScreen` uses `backStackEntry.toRoute<RouteType>()`, which fails loudly on a missing or
  mismatched arg.
- ViewModels read `SavedStateHandle` by property name, so renaming a route property means changing the
  ViewModel's key too. `BookInfoViewModel` and `ViewHighlightsViewModel` throw if `bookId` is missing.
  `EditAndSaveHighlightViewModel` serves two routes, so a missing `uri` or `highlightId` is not an
  error there: it opens an empty editor.
  [`NavigationRouteTest`](../app/src/androidTest/java/com/sriniketh/prose/NavigationRouteTest.kt)
  checks that each route still delivers the keys the ViewModels read.

| Route type | Screen | Args |
|-------|--------|------|
| `Bookshelf` | Bookshelf (start) | — |
| `Search` | Book search | — |
| `BookInfo` | Book detail / add-to-shelf | `bookId: String` |
| `ViewHighlights` | Highlights list | `bookId: String` |
| `CaptureAndCropImage` | Camera + crop | `bookId: String` |
| `SaveHighlightFromUri` | OCR + save new highlight | `bookId: String`, `uri: String` |
| `SaveHighlightFromHighlightId` | Edit existing highlight | `bookId: String`, `highlightId: String` |

Notes:
- The image `uri` is carried as a plain `String` route arg; Navigation Compose handles the
  URL-encoding/decoding for type-safe routes, so no manual `encodeUri`/`decodeUri` round-trip is
  needed. `EditAndSaveHighlightViewModel` converts it back to a `Uri` with `String.toUri()`.
- `popBackStack`/`getBackStackEntry` also take route instances
  (`popBackStack(ViewHighlights(bookId), inclusive = false)`), so route type renames are compile-time
  checked rather than silent runtime string mismatches.
- Cross-screen results use `savedStateHandle` on a back-stack entry. Adding a book sets
  `BOOKSHELF_SHOW_ADDED_MESSAGE` on the bookshelf entry, then pops back to it; the bookshelf
  ViewModel observes that handle and shows a confirmation snackbar.
- The whole graph is wrapped in a `SharedTransitionLayout`; the shared scopes are passed down through
  the `core-design` composition locals to animate book covers between screens.

---

## Build logic

Gradle configuration is centralized in [`build-logic/`](../build-logic), an **included build** that
publishes seven convention plugins. Nothing shared is repeated in a module file: SDK levels, the JDK 17
toolchain, ProGuard wiring, Compose enablement, and Hilt/KSP wiring all arrive via a plugin.

| Plugin | Encodes |
|--------|---------|
| `prose.android.application` | AGP application + shared Android/Kotlin config + `targetSdk` |
| `prose.android.library` | AGP library + shared Android/Kotlin config + `consumerProguardFiles` |
| `prose.android.compose` | Compose compiler plugin, `buildFeatures.compose`, the Compose BOM and dependency set |
| `prose.android.hilt` | KSP + Hilt plugin and their dependencies |
| `prose.android.feature` | library + compose + hilt + the dependency set every feature shares |
| `prose.android.screenshot` | Compose Preview Screenshot Testing plugin, `screenshotTest` source set, its dependencies |
| `prose.jvm.library` | `java-library` + Kotlin JVM + toolchain |

The plugins are **composable rather than monolithic** — `prose.android.compose` never applies AGP,
so it works on `app` and on library modules alike, and `prose.android.feature` is defined by applying
the other three. A convention plugin should encode a decision ("this module renders Compose UI"),
not a module.

Two consequences worth knowing when touching the build:

- AGP 9 provides Kotlin support built in, so **no Android module applies
  `org.jetbrains.kotlin.android`** — doing so now fails the build. `core-models` still applies
  `org.jetbrains.kotlin.jvm`, which is not subsumed.
- The root [`build.gradle.kts`](../build.gradle.kts) `plugins { … apply false }` block is
  load-bearing: it puts AGP on the buildscript classpath so `build-logic` can declare it
  `compileOnly`.

[convention-plugins.md](convention-plugins.md) is the full reference — per-plugin source, the AGP 9
constraints that shape it, and how to add a module or change a convention.

---

## Cross-cutting conventions

- **No code comments.** The codebase is intentionally comment-free; names and small functions carry
  the meaning. Match this when contributing.
- **`Result<T>` everywhere** across the data/domain boundary; never throw across it.
- **Timber + `logTag()`** for logging; tags are prefixed `PROSE_DEBUG_LOG:`.
- **Immutable Compose inputs** via `kotlinx.collections.immutable`.
- **Version catalog only** — reference `libs.*` / `libs.versions.*` / `libs.plugins.*`, never
  hardcode versions ([`gradle/libs.versions.toml`](../gradle/libs.versions.toml)). Convention
  plugins read the same catalog through the runtime API (`libs.version("…")`,
  `libs.findLibrary("…")`) because type-safe accessors are not generated inside `build-logic`.
- **Shared build config lives in `build-logic`, never in a module** — a module's `build.gradle.kts`
  declares `namespace` and `dependencies` and little else. See [Build logic](#build-logic) below.
- **Testing** — ViewModels are unit-tested with Turbine + fake repositories and a
  `StandardTestDispatcher`; fakes live under each module's `src/test/.../fakes/`. UI tests use the
  Compose test rule. Screenshot tests render each screen's stateless composable host-side via
  `@PreviewTest` (see [convention-plugins.md](convention-plugins.md#screenshot-tests)). See
  `AGENTS.md` for the full testing notes.
