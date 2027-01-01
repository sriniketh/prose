package com.sriniketh.feature_addhighlight.fakes

import android.net.Uri
import com.sriniketh.core_platform.FileSource

class FakeFileSource(private val uriToReturn: Uri = Uri.parse("content://test.jpg")) : FileSource {

    override fun createNewFile(fileName: String): Uri = uriToReturn

    override suspend fun writeToFile(fileName: String, content: String): Uri = uriToReturn

    override suspend fun deleteFile(uri: Uri): Boolean = true
}
