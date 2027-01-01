package com.sriniketh.prose

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.IntentCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sriniketh.core_db.BookDatabase
import com.sriniketh.core_db.entity.BookEntity
import com.sriniketh.core_db.entity.HighlightEntity
import com.sriniketh.core_db.migrations.MIGRATION_1_2
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

private const val BOOK_DATABASE_NAME = "book-db"

private class SeededBookRule : ExternalResource() {

    val book = BookEntity(
        id = "prose-app-screen-navigation-test-book-${System.nanoTime()}",
        title = "Navigation Test Book",
        subtitle = null,
        authors = listOf("Navigation Test Author"),
        thumbnailLink = null,
        publisher = null,
        publishedDate = null,
        description = null,
        pageCount = null,
        averageRating = null,
        ratingsCount = null
    )

    override fun before() {
        withDatabase { it.bookDao().insertBook(book) }
    }

    override fun after() {
        withDatabase { it.bookDao().deleteBook(book) }
    }

    fun seedHighlight(text: String) {
        withDatabase {
            it.highlightDao().insertHighlight(
                HighlightEntity(id = "${book.id}-highlight", bookId = book.id, text = text, savedOnEpochMillis = 0L)
            )
        }
    }

    private fun withDatabase(action: suspend (BookDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.databaseBuilder(context, BookDatabase::class.java, BOOK_DATABASE_NAME)
            .addMigrations(MIGRATION_1_2)
            .build()
        try {
            runBlocking { action(database) }
        } finally {
            database.close()
        }
    }
}

private class FakeCameraMonitor(private val context: Context, private val isCancelled: Boolean) :
    Instrumentation.ActivityMonitor() {

    override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
        if (intent.action != MediaStore.ACTION_IMAGE_CAPTURE) return null
        if (isCancelled) return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
        val outputUri = checkNotNull(IntentCompat.getParcelableExtra(intent, MediaStore.EXTRA_OUTPUT, Uri::class.java))
        val photo = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        checkNotNull(context.contentResolver.openOutputStream(outputUri)).use { outputStream ->
            photo.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
        }
        return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
    }
}

@RunWith(AndroidJUnit4::class)
class ProseAppScreenNavigationTest {

    private val seededBookRule = SeededBookRule()
    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(seededBookRule).around(composeTestRule)

    private val seededBookId get() = seededBookRule.book.id

    @Test
    fun whenSearchButtonIsClickedThenSearchScreenIsDisplayed() {
        composeTestRule.onNodeWithContentDescription("search for a book button").performClick()

        composeTestRule.onNodeWithTag("SearchBookTextField").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bookshelf").assertDoesNotExist()
    }

    @Test
    fun whenBackIsPressedFromSearchScreenThenBookshelfScreenIsDisplayedAgain() {
        composeTestRule.onNodeWithContentDescription("search for a book button").performClick()
        composeTestRule.onNodeWithTag("SearchBookClearButton").assertIsDisplayed()

        pressBack()
        composeTestRule.onNodeWithTag("SearchBookClearButton").assertDoesNotExist()
        composeTestRule.onNodeWithTag("SearchBookTextField").assertIsDisplayed()

        pressBack()
        composeTestRule.onNodeWithTag("SearchBookTextField").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bookshelf").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("search for a book button").assertIsDisplayed()
    }

    @Test
    fun whenASeededBookItemIsClickedThenViewHighlightsScreenIsDisplayedForThatBook() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeTestRule.onNodeWithTag("BookItem_$seededBookId").assertIsDisplayed() }.isSuccess
        }

        composeTestRule.onNodeWithTag("BookItem_$seededBookId").performClick()

        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
        composeTestRule.onNodeWithText("No saved highlights").assertIsDisplayed()
    }

    @Test
    fun whenBackIsPressedFromViewHighlightsScreenThenBookshelfScreenIsDisplayedAgain() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeTestRule.onNodeWithTag("BookItem_$seededBookId").assertIsDisplayed() }.isSuccess
        }
        composeTestRule.onNodeWithTag("BookItem_$seededBookId").performClick()
        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Go back").performClick()

        composeTestRule.onNodeWithText("Bookshelf").assertIsDisplayed()
        composeTestRule.onNodeWithTag("BookItem_$seededBookId").assertIsDisplayed()
    }

    @Test
    fun whenBackIsPressedFromTheEditorAfterCapturingThenViewHighlightsScreenIsDisplayed() = withFakeCamera {
        captureHighlightFromSeededBook()

        pressBack()

        composeTestRule.onNodeWithTag("AddHighlightTextField").assertDoesNotExist()
        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
    }

    @Test
    fun whenGoBackIsClickedInTheEditorAfterCapturingThenViewHighlightsScreenIsDisplayed() = withFakeCamera {
        captureHighlightFromSeededBook()

        composeTestRule.onNodeWithContentDescription("Go back").performClick()

        composeTestRule.onNodeWithTag("AddHighlightTextField").assertDoesNotExist()
        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
    }

    @Test
    fun whenCameraIsCancelledThenViewHighlightsScreenIsDisplayedAgain() = withFakeCamera(isCancelled = true) {
        openHighlightsOfSeededBook()

        composeTestRule.onNodeWithContentDescription("Add highlight").performClick()

        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodes(hasText("Saved highlights")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
        composeTestRule.onNodeWithTag("AddHighlightCropImageScreen").assertDoesNotExist()
    }

    @Test
    fun whenEditedHighlightIsSavedThenViewHighlightsScreenShowsTheNewText() {
        seededBookRule.seedHighlight("Original text")
        openSeededHighlightInEditor("Original text")
        composeTestRule.onNodeWithTag("AddHighlightTextField").performTextReplacement("Updated text")

        composeTestRule.onNodeWithTag("SaveHighlightButton").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("AddHighlightTextField").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
        composeTestRule.onNodeWithText("Updated text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Original text").assertDoesNotExist()
    }

    @Test
    fun whenActivityIsRecreatedWhileEditingAHighlightThenUnsavedEditsAreKept() {
        seededBookRule.seedHighlight("Original text")
        openSeededHighlightInEditor("Original text")
        composeTestRule.onNodeWithTag("AddHighlightTextField").performTextReplacement("Unsaved edit")

        composeTestRule.activityRule.scenario.recreate()

        composeTestRule.onNodeWithTag("AddHighlightTextField").assertTextEquals("Unsaved edit")
    }

    private fun withFakeCamera(isCancelled: Boolean = false, action: () -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = ApplicationProvider.getApplicationContext<Context>()
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        val fakeCameraMonitor = FakeCameraMonitor(context, isCancelled)
        instrumentation.addMonitor(fakeCameraMonitor)
        try {
            action()
        } finally {
            instrumentation.removeMonitor(fakeCameraMonitor)
        }
    }

    private fun captureHighlightFromSeededBook() {
        openHighlightsOfSeededBook()
        composeTestRule.onNodeWithContentDescription("Add highlight").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodes(hasContentDescription("Done cropping button") and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription("Done cropping button").performClick()
        waitUntilEditorIsDisplayed()
    }

    private fun openSeededHighlightInEditor(text: String) {
        openHighlightsOfSeededBook()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription("Options Menu").performClick()
        composeTestRule.onNodeWithTag("HighlightMenuItemEdit").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        waitUntilEditorIsDisplayed()
    }

    private fun openHighlightsOfSeededBook() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeTestRule.onNodeWithTag("BookItem_$seededBookId").assertIsDisplayed() }.isSuccess
        }
        composeTestRule.onNodeWithTag("BookItem_$seededBookId").performClick()
        composeTestRule.onNodeWithText("Saved highlights").assertIsDisplayed()
    }

    private fun waitUntilEditorIsDisplayed() {
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithTag("AddHighlightTextField").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun pressBack() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
    }
}
