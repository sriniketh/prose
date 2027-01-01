package com.sriniketh.feature_viewhighlights.fakes

import android.net.Uri
import com.sriniketh.core_platform.FileSource

class FakeFileSource : FileSource {

    val exportedFileUri: Uri = Uri.parse("content://com.test.fileProvider/cache/export.json")

    override fun createNewFile(fileName: String): Uri = exportedFileUri

    override suspend fun writeToFile(fileName: String, content: String): Uri = exportedFileUri

    override suspend fun deleteFile(uri: Uri): Boolean = true
}
