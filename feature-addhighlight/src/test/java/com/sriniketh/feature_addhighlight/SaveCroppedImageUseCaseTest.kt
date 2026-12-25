package com.sriniketh.feature_addhighlight

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.sriniketh.feature_addhighlight.fakes.FakeFileSource
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SaveCroppedImageUseCaseTest {

    private val croppedImageUri = mockk<Uri>()
    private val fileSource = FakeFileSource().apply { uriToReturnForNewFile = croppedImageUri }
    private val contentResolver = mockk<ContentResolver>()
    private val context = mockk<Context>()
    private val outputStream = mockk<OutputStream>(relaxed = true)
    private val bitmap = mockk<Bitmap>()

    @Before
    fun setup() {
        every { context.contentResolver } returns contentResolver
        every { contentResolver.openOutputStream(croppedImageUri) } returns outputStream
        every { bitmap.compress(any(), any(), any()) } returns true
    }

    private fun TestScope.buildUseCase() =
        SaveCroppedImageUseCase(context, fileSource, StandardTestDispatcher(testScheduler))

    @Test
    fun `when write succeeds then uri of the new file is returned and file is kept`() = runTest {
        val result = buildUseCase()(bitmap)

        assertEquals(croppedImageUri, result)
        assertTrue(fileSource.deletedUris.isEmpty())
        verify { outputStream.close() }
    }

    @Test
    fun `when output stream is null then null is returned and file is deleted`() = runTest {
        every { contentResolver.openOutputStream(croppedImageUri) } returns null

        assertNull(buildUseCase()(bitmap))
        assertEquals(listOf(croppedImageUri), fileSource.deletedUris)
    }

    @Test
    fun `when opening output stream throws then null is returned and file is deleted`() = runTest {
        every { contentResolver.openOutputStream(croppedImageUri) } throws FileNotFoundException()

        assertNull(buildUseCase()(bitmap))
        assertEquals(listOf(croppedImageUri), fileSource.deletedUris)
    }

    @Test
    fun `when compress fails then null is returned and partial file is deleted`() = runTest {
        every { bitmap.compress(any(), any(), any()) } returns false

        assertNull(buildUseCase()(bitmap))
        assertEquals(listOf(croppedImageUri), fileSource.deletedUris)
    }

    @Test
    fun `when closing output stream throws then null is returned and partial file is deleted`() = runTest {
        every { outputStream.close() } throws IOException()

        assertNull(buildUseCase()(bitmap))
        assertEquals(listOf(croppedImageUri), fileSource.deletedUris)
    }

    @Test
    fun `when cancelled while saving then cancellation propagates and file is deleted`() = runTest {
        val useCase = buildUseCase()
        lateinit var job: Job
        var thrown: Throwable? = null
        every { bitmap.compress(any(), any(), any()) } answers {
            job.cancel()
            true
        }
        job = launch {
            try {
                useCase(bitmap)
            } catch (exception: CancellationException) {
                thrown = exception
                throw exception
            }
        }
        advanceUntilIdle()

        assertTrue(thrown is CancellationException)
        assertEquals(listOf(croppedImageUri), fileSource.deletedUris)
    }
}
