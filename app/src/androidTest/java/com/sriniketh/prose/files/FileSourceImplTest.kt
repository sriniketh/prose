package com.sriniketh.prose.files

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileSourceImplTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fileSource = FileSourceImpl(context, Dispatchers.IO)

    @Test
    fun whenCreateNewFileIsCalledThenItReturnsAResolvableContentUri() {
        val fileName = "created-file-${System.nanoTime()}.txt"

        val uri = fileSource.createNewFile(fileName)

        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.fileProvider", uri.authority)
    }

    @Test
    fun whenAConsumerWritesThroughTheCreateNewFileUriThenTheFileExistsInCacheDir() {
        val fileName = "created-file-${System.nanoTime()}.txt"
        val uri = fileSource.createNewFile(fileName)

        context.contentResolver.openOutputStream(uri)?.use { it.write("data".toByteArray()) }

        val expectedFile = File(context.cacheDir, fileName)
        assertTrue(expectedFile.exists())
    }

    @Test
    fun whenWriteToFileIsCalledThenTheReturnedUriContentIsReadableBack() = runBlocking {
        val fileName = "written-file-${System.nanoTime()}.txt"
        val content = "hello prose"

        val uri = fileSource.writeToFile(fileName, content)

        val readBack = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        assertEquals(content, readBack)
    }

    @Test
    fun whenDeleteFileIsCalledWithARealCreatedUriThenItReturnsTrue() = runBlocking {
        val fileName = "deletable-file-${System.nanoTime()}.txt"
        val uri = fileSource.writeToFile(fileName, "content to delete")

        val result = fileSource.deleteFile(uri)

        assertTrue(result)
    }

    @Test
    fun whenDeleteFileIsCalledWithAUriThatHasNoRealFileThenItReturnsFalse() = runBlocking {
        val fileName = "never-written-${System.nanoTime()}.txt"
        val uri = fileSource.createNewFile(fileName)

        val result = fileSource.deleteFile(uri)

        assertFalse(result)
        assertFalse(File(context.cacheDir, fileName).exists())
    }

    @Test
    fun whenCreateNewFileIsCalledWithAPathOutsideCacheDirThenItThrows() {
        pathsOutsideCacheDir().forEach { path ->
            assertThrows(SecurityException::class.java) { fileSource.createNewFile(path) }
        }
    }

    @Test
    fun whenWriteToFileIsCalledWithAPathOutsideCacheDirThenItThrowsAndWritesNothing() {
        val siblingDir = File(context.cacheDir.parentFile, "${context.cacheDir.name}_backup")
        siblingDir.mkdirs()
        try {
            pathsOutsideCacheDir().forEach { path ->
                assertThrows(SecurityException::class.java) {
                    runBlocking { fileSource.writeToFile(path, "content") }
                }
                assertFalse(File(context.cacheDir, path).exists())
            }
        } finally {
            siblingDir.deleteRecursively()
        }
    }

    private fun pathsOutsideCacheDir() = listOf(
        "../escape.json",
        "../${context.cacheDir.name}_backup/evil.json"
    )
}
