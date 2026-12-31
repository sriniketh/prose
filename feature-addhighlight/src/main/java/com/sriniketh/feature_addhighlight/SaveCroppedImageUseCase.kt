package com.sriniketh.feature_addhighlight

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.sriniketh.core_platform.FileSource
import com.sriniketh.core_platform.dagger.IoDispatcher
import com.sriniketh.core_platform.logTag
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber

class SaveCroppedImageUseCase @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val fileSource: FileSource,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    suspend operator fun invoke(croppedBitmap: Bitmap): Uri? {
        val croppedImageUri = fileSource.createNewFile("${UUID.randomUUID()}.jpg")
        var isSaved = false
        try {
            isSaved = withContext(ioDispatcher) { writeBitmap(croppedImageUri, croppedBitmap) }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Timber.e(exception, logTag())
        } finally {
            if (!isSaved) {
                withContext(NonCancellable) { fileSource.deleteFile(croppedImageUri) }
            }
        }
        return croppedImageUri.takeIf { isSaved }
    }

    private fun writeBitmap(uri: Uri, bitmap: Bitmap): Boolean {
        val outputStream = appContext.contentResolver.openOutputStream(uri) ?: return false
        return outputStream.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
    }
}
