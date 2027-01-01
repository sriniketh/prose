# Important Flows

Each flow is traced from the UI down to the data source and back. File paths are given so any step
can be opened directly. The shared UDF mechanics (StateFlow + effect Channel) are described once in
[architecture.md](architecture.md#the-udf-contract); this document focuses on what is specific to each
flow.

---

## 0. App bootstrap

```
ProseApplication (@HiltAndroidApp, plants Timber in debug)
  → MainActivity (@AndroidEntryPoint, enableEdgeToEdge, AppTheme)
    → ProseAppScreen  (SharedTransitionLayout + NavHost, start = Bookshelf)
```

- [`ProseApplication.kt`](../app/src/main/java/com/sriniketh/prose/ProseApplication.kt) initializes
  Hilt and logging.
- [`MainActivity.kt`](../app/src/main/java/com/sriniketh/prose/MainActivity.kt) sets the Compose
  content inside `AppTheme`.
- [`ProseAppScreen.kt`](../app/src/main/java/com/sriniketh/prose/ProseAppScreen.kt) builds the
  `NavHost` and provides the shared-transition composition locals. Start destination is the bookshelf.

---

## 1. Bookshelf — list saved books

**Reads the local DB as a stream; UI updates automatically when books change.**

```
BookshelfScreen
  → BookshelfViewModel.init
      → BooksRepository.getAllSavedBooksFromDb(): Flow<Result<List<Book>>>   (core-data)
        → BookDao.getAllBooks(): Flow<List<BookEntity>>   (Room, core-db)
      ← entities.map { it.asBook() }  → map to BookUIState (ImmutableList)
```

Details:
- The ViewModel collects the DB `Flow` in `init`, so the list is reactive — inserting or deleting a
  book elsewhere re-emits here. See
  [`BookshelfViewModel`](../feature-bookshelf/src/main/java/com/sriniketh/feature_bookshelf/BookshelfViewModel.kt).
- A second `init` collector watches `savedStateHandle[BOOKSHELF_SHOW_ADDED_MESSAGE]`; when the
  add-book flow sets it `true`, a `ShowMessage` effect fires a confirmation snackbar and the flag is
  reset.
- DB errors map to `Result.failure` (caught in the repository's `.catch`) and set
  `BookshelfUIState.errorMessage`. The screen shows that message with a **Retry** button in place of
  the list or the empty-shelf text; there is no error snackbar. Retry calls `retryLoadBooks()`, which
  cancels the previous collector, clears the error, and collects the DB `Flow` again.
- Tapping a book navigates to `ViewHighlights(bookId)`; the FAB navigates to `Search`.

---

## 2. Search books — debounced search-as-you-type

**Type a query; results refresh after a short pause, and stale in-flight responses are discarded.**

```
SearchBookScreen (text field) → SearchBookViewModel.searchForBook(query)
  → queryFlow (MutableStateFlow)
      .filter { length > 3 }
      .debounce(300ms)
      .distinctUntilChanged()
      .flatMapLatest { BooksRepository.searchForBooks(query) }     ← cancels the previous search
        → BooksRepository.searchForBooks
          → BooksRemoteDataSource.getVolumes(query)  (projection = "lite")
          ← Volumes.asBookSearchResult()  → BookSearch  → BookUiState list
```

Details ([`SearchBookViewModel`](../feature-searchbooks/src/main/java/com/sriniketh/feature_searchbooks/SearchBookViewModel.kt)):
- Query, retry, and reset are modeled as a `SearchAction` sealed type and `merge`d into one pipeline.
- `flatMapLatest` is the key to correctness: when a newer query arrives, the in-flight request for the
  older query is cancelled, so a slow earlier response can never overwrite newer results (the
  search-as-you-type race condition this design fixes).
- `resetSearch()` emits `SearchAction.Clear`, restoring the empty state.
- A failed search replaces the whole state with `BookSearchUiState(errorMessage = …)`, so results from
  an earlier query are cleared. The screen shows the message with a **Retry** button inside the
  expanded search bar; there is no error snackbar.
- `retrySearch()` resends the last searched query through its own channel, which bypasses
  `debounce` and `distinctUntilChanged` so an identical query can run again.
- Pressing Search on the keyboard hides the keyboard and keeps the search bar expanded, so results or
  the error stay visible.
- Tapping a result navigates to `BookInfo(bookId)`.

---

## 3. Book info & add to shelf

```
BookInfoScreen → BookInfoViewModel init reads bookId from SavedStateHandle, loads once
  → BooksRepository.fetchBookInfo
       → BooksRemoteDataSource.getVolume(volumeId)  → Volume.asBook()
  → BooksRepository.doesBookExistInDb → BookDao.doesBookExist(bookId)   → canAddToShelf = !isInDb

[user taps "Add to shelf"]
  → BooksRepository.insertBookIntoDb
       → BookDao.insertBook(book.asBookEntity())   (onConflict = IGNORE)
  → Effect.NavigateToBookshelf
```

Details ([`BookInfoViewModel`](../feature-searchbooks/src/main/java/com/sriniketh/feature_searchbooks/BookInfoViewModel.kt)):
- `canAddToShelf` is computed up front so an already-saved book can't be added twice (DB insert also
  uses `IGNORE` as a safety net).
- A failed fetch sets `BookInfoUiState.errorMessage`, which the screen shows with a **Retry** button.
  There is no error snackbar. Retry calls `retryLoadBookDetail()`, which clears the error and fetches
  again. A failed add to shelf still shows a snackbar.
- On success the screen emits `NavigateToBookshelf`. The navigation layer
  ([`ProseAppScreen.kt`](../app/src/main/java/com/sriniketh/prose/ProseAppScreen.kt)) sets
  `BOOKSHELF_SHOW_ADDED_MESSAGE = true` on the bookshelf back-stack entry and pops back to it — that
  is what triggers the bookshelf's "added" snackbar (flow 1).

---

## 4. View highlights

```
ViewHighlightsScreen → ViewHighlightsViewModel init reads bookId from SavedStateHandle, collects once
  → HighlightsRepository.getAllHighlightsForBookFromDb(bookId): Flow<...>
      → HighlightDao.getAllHighlightsForBook(bookId): Flow<List<HighlightEntity>>
              (ORDER BY savedOnEpochMillis ASC, in SQL)
  ← FormatHighlightTimestampUseCase(savedOnEpochMillis) → HighlightUIState list
```

DB errors map to `Result.failure` and end the repository's flow. The ViewModel sets
`ViewHighlightsUIState.errorMessage`, and the screen shows it with a **Retry** button: above the
highlights if some are already on screen, otherwise in place of the empty text. There is no error
snackbar. Retry dispatches `OnRetryLoadHighlights`, which clears the error and collects the flow again.

Actions are dispatched through `processAction(ViewHighlightsAction)`
([`ViewHighlightsViewModel`](../feature-viewhighlights/src/main/java/com/sriniketh/feature_viewhighlights/ViewHighlightsViewModel.kt)):
- **Delete** → `HighlightsRepository.deleteHighlightFromDb` → `HighlightDao.deleteHighlightById(id)`. The
  progress bar is cleared when the delete returns; the row disappears with the next flow emission.
- **Export** → see flow 6.
- **Camera permission** → gated by local Composable state in
  [`CameraPermissionGate`](../feature-viewhighlights/src/main/java/com/sriniketh/feature_viewhighlights/CameraPermissionGate.kt),
  not the ViewModel. Each FAB tap checks, in order:
  1. `CAMERA` is granted → navigate into the capture flow. The live grant is read on every tap, so a
     grant made in Settings is picked up on return.
  2. `shouldShowRequestPermissionRationale` is true → rationale `AlertDialog`, whose confirm action
     requests the permission.
  3. The last request was a permanent denial → Settings `AlertDialog`, whose confirm action opens
     `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the app.
  4. Otherwise → request the permission directly.

  A denial counts as permanent only when the rationale flag was true before the request and false
  after it, so dismissing the system prompt leads to another request. Every denied result also
  dispatches `OnCameraPermissionDenied`, which shows the `permission_denied` snackbar with an
  "Open settings" action. That action is the way out when a permanent denial predates the current
  screen instance, because the flag then reads false both before and after the request.
- Adding a highlight navigates to `CaptureAndCropImage(bookId)`; editing one navigates to
  `SaveHighlightFromHighlightId(bookId, highlightId)`.

---

## 5. Add a highlight — capture → crop → OCR → save

This is the most involved flow and spans two ViewModels and three navigation destinations.

### 5a. Capture & crop

```
CaptureAndCropImage(bookId)
  → CaptureAndCropImageScreen + CaptureAndCropImageViewModel
      imageUri = FileSource.createNewFile("<uuid>.jpg")
                 (cacheDir file, exposed via FileProvider; stored in SavedStateHandle,
                  along with whether the photo has been taken)
      state: CaptureImage → CropImage → ImageCapturedAndCropped
```

Steps ([`CaptureAndCropImageViewModel`](../feature-addhighlight/src/main/java/com/sriniketh/feature_addhighlight/CaptureAndCropImageViewModel.kt),
[`CaptureAndCropImageScreen`](../feature-addhighlight/src/main/java/com/sriniketh/feature_addhighlight/CaptureAndCropImageScreen.kt)):
1. **CaptureImage** — a `TakePicture` activity-result launcher writes the photo into the temp
   FileProvider URI. On success the screen calls `viewModel.onImageCaptured()`, advancing to
   `CropImage`; on cancel/failure it calls `goBack()`.
2. **CropImage** — entering this state runs `GetRotatedBitmapUseCase(imageUri)` (EXIF-aware rotation,
   off Main via `@IoDispatcher`). [`CropImageScreen`](../feature-addhighlight/src/main/java/com/sriniketh/feature_addhighlight/CropImageScreen.kt)
   renders the state's `CropPhoto`: a progress bar while `Loading`, Cropify once `Loaded`, or an error
   with a **Retake photo** button on `LoadFailed`, which returns to `CaptureImage` and relaunches the
   camera. A crop calls `viewModel.onImageCropped(bitmap)`, which sets `isSaving` (disabling the crop
   button and ignoring further crops) and writes the bitmap to a *new* temp file via
   `SaveCroppedImageUseCase` (also off Main). The original photo is never overwritten, so if the write
   fails the partial file is deleted, `CaptureAndCropImageEffect.ShowMessage` shows a snackbar, and the
   user can crop again.
3. **ImageCapturedAndCropped** — the screen invokes its `onImageCaptured(uri)` callback; the
   navigation layer ([`ProseAppScreen.kt`](../app/src/main/java/com/sriniketh/prose/ProseAppScreen.kt))
   navigates to `SaveHighlightFromUri(bookId, uri.toString())`, and Navigation Compose URL-encodes
   the URI string for the type-safe route. The callback runs in a `LaunchedEffect`, so recomposition
   can't navigate twice, and the navigation pops `CaptureAndCropImage`, so Back from the editor returns
   to `ViewHighlights(bookId)`.
4. **Cleanup** — `onCleared()` always deletes the original photo, off Main, on a short-lived
   `CoroutineScope(SupervisorJob() + ioDispatcher)` (since `viewModelScope` is already cancelled by the
   time `onCleared()` runs). The cropped file is handed off to the editor, which deletes it when the
   editor is closed (see 5b).
5. **Process death** — if the camera had already returned the photo, the recreated ViewModel reloads it
   and resumes at `CropImage`. If the app is killed while the camera is still in front, the camera opens
   again, even if the photo was taken.

### 5b. OCR & save

```
SaveHighlightFromUri(bookId, uri)
  → EditAndSaveHighlightScreen + EditAndSaveHighlightViewModel
      init reads uri from SavedStateHandle, then once:
        → TextAnalyzer.analyzeImage(uri)        (ML Kit on-device Latin OCR)
        → visionText.text.replace("\n", " ")    → editable highlightText

[user edits text, taps save]
  → saveHighlight(bookId, text)
      → HighlightsRepository.insertHighlightIntoDb
          → HighlightDao.insertHighlight(highlight.asHighlightEntity())  (onConflict = REPLACE)
      savedOnEpochMillis = DateTimeSource.now().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
  → Effect.HighlightSaved → goBack to ViewHighlights(bookId)

[editor leaves the back stack, by saving or pressing Back]
  → onCleared() → FileSource.deleteFile(uri)     (delete the temp image)
```

Details:
- [`TextAnalyzer`](../feature-addhighlight/src/main/java/com/sriniketh/feature_addhighlight/TextAnalyzer.kt)
  wraps the callback-based ML Kit recognizer in `suspendCancellableCoroutine` and closes the
  recognizer on cancellation. OCR runs fully on-device.
- OCR failure → `image_processing_failure` snackbar.
- The recognized text and every edit are saved as a draft in `SavedStateHandle`. If a draft exists when
  the ViewModel is created, it is restored and OCR is skipped.
- The cropped image is kept until `onCleared()`, not deleted after OCR. If OCR finishes in the background,
  after the saved state was captured, the draft is lost when the process is killed, and the restored
  editor runs OCR on the image again.
- A new highlight gets a random `UUID` and the current time as epoch millis (formatting for display
  happens later, at the view-highlights UI edge, via `FormatHighlightTimestampUseCase`).

### 5c. Edit an existing highlight

```
SaveHighlightFromHighlightId(bookId, highlightId)
  → EditAndSaveHighlightViewModel init reads highlightId from SavedStateHandle, loads once
      → HighlightsRepository.loadHighlightFromDb → HighlightDao.getHighlightById
  ← prefilled text + screen title switches to "edit"; original savedOnEpochMillis is preserved
[save] → updateHighlight(bookId, text, highlightId)   (same UUID → REPLACE updates the row)
```

The same [`EditAndSaveHighlightViewModel`](../feature-addhighlight/src/main/java/com/sriniketh/feature_addhighlight/EditAndSaveHighlightViewModel.kt)
serves both new and edit cases. For edits, `savedOnEpochMillis` is retained in `SavedStateHandle` so the
original capture time is not overwritten, even after process death, and the existing `highlightId` makes the REPLACE insert an update.

---

## 6. Export & share highlights

```
ViewHighlights "share" → ViewHighlightsViewModel.processAction(OnExportHighlights(bookId))
  → ExportHighlightsUseCase(bookId)
       book       = BooksRepository.getBookByIdFromDb(bookId).getOrThrow()
       highlights = HighlightsRepository.getAllHighlightsForBookFromDb(bookId).first().getOrThrow()
       → build HighlightsExport (book info + highlights)
       → Json { prettyPrint; explicitNulls = false }.encodeToString(...)
       → FileSource.writeToFile("<title>_<bookId>_export.json", json)   (cacheDir + FileProvider URI)
  → Effect.ShareHighlights(uri)
  → screen launches Intent.ACTION_SEND chooser
       (type application/json, EXTRA_STREAM = uri, FLAG_GRANT_READ_URI_PERMISSION)
```

Details:
- [`ExportHighlightsUseCase`](../core-data/api/src/main/java/com/sriniketh/core_data/usecases/ExportHighlightsUseCase.kt)
  is the only use case that coordinates **both** repositories. It takes a one-shot snapshot of
  the highlights `Flow` via `.first()`.
- The serialized shape is the `*Export` DTO set in
  [`HighlightsExport.kt`](../core-data/api/src/main/java/com/sriniketh/core_data/models/HighlightsExport.kt)
  (kept separate from domain models so the on-disk format is independent of internal types).
  `explicitNulls = false` omits null fields from the JSON. `HighlightExport.savedOnTimestamp` is a
  human-readable string produced by `FormatHighlightTimestampUseCase` from the domain
  `Highlight.savedOnEpochMillis`; the export DTO intentionally stays display-formatted even though
  storage moved to epoch millis.
- `<title>` is lowercased, each run of characters other than letters, digits, `_` and `-` becomes
  one `_`, it is cut to 60 characters, and `_` is trimmed from both ends. The book id keeps names
  unique across books.
  `FileSourceImpl` throws `SecurityException` for any path that resolves outside `cacheDir`.
- The file lands in the app cache dir and is shared through the `${applicationId}.fileProvider`
  declared in [`AndroidManifest.xml`](../app/src/main/AndroidManifest.xml); the share intent grants
  temporary read permission to the receiving app.
- Export failure → `export` error snackbar.

---

## Flow ↔ source map (quick index)

| Flow | Screen / ViewModel | Use case / repository call(s) | Data source |
|------|--------------------|-------------|-------------|
| Bookshelf | `feature-bookshelf` | `BooksRepository.getAllSavedBooksFromDb` | Room `BookDao` (Flow) |
| Search | `feature-searchbooks` (`SearchBookViewModel`) | `BooksRepository.searchForBooks` | Books API `getVolumes` |
| Book info / add | `feature-searchbooks` (`BookInfoViewModel`) | `BooksRepository.fetchBookInfo`, `BooksRepository.doesBookExistInDb`, `BooksRepository.insertBookIntoDb` | API `getVolume` + `BookDao` |
| View highlights | `feature-viewhighlights` | `HighlightsRepository.getAllHighlightsForBookFromDb`, `HighlightsRepository.deleteHighlightFromDb`, `FormatHighlightTimestampUseCase` | Room `HighlightDao` (Flow, DB-ordered) |
| Capture / crop | `feature-addhighlight` (`CaptureAndCropImageViewModel`) | `FileSource.createNewFile`, `FileSource.deleteFile` | `FileSource` (cacheDir) |
| OCR / save | `feature-addhighlight` (`EditAndSaveHighlightViewModel`) | `HighlightsRepository.insertHighlightIntoDb`, `HighlightsRepository.loadHighlightFromDb`, `FileSource.deleteFile` | ML Kit + `HighlightDao` |
| Export / share | `feature-viewhighlights` | `ExportHighlightsUseCase`, `FormatHighlightTimestampUseCase` | both repos + `FileSource` |
