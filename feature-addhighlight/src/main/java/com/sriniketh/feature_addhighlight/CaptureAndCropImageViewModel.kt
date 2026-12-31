package com.sriniketh.feature_addhighlight

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sriniketh.core_platform.FileSource
import com.sriniketh.core_platform.dagger.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class CaptureAndCropImageViewModel @Inject constructor(
    private val fileSource: FileSource,
    private val getRotatedBitmapUseCase: GetRotatedBitmapUseCase,
    private val saveCroppedImageUseCase: SaveCroppedImageUseCase,
    private val savedStateHandle: SavedStateHandle,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val imageUri: Uri by lazy {
        savedStateHandle.get<Uri>(IMAGE_URI_KEY) ?: fileSource.createNewFile("${UUID.randomUUID()}.jpg").also {
            savedStateHandle[IMAGE_URI_KEY] = it
        }
    }

    private val _screenState: MutableStateFlow<CaptureAndCropImageScreenState> =
        MutableStateFlow(CaptureAndCropImageScreenState.CaptureImage(imageUri))
    internal val screenState: StateFlow<CaptureAndCropImageScreenState> = _screenState.asStateFlow()

    private val _effects = Channel<CaptureAndCropImageEffect>(Channel.BUFFERED)
    internal val effects: Flow<CaptureAndCropImageEffect> = _effects.receiveAsFlow()

    init {
        if (savedStateHandle.get<Boolean>(IS_PHOTO_CAPTURED_KEY) == true) loadCapturedPhoto()
    }

    internal fun onImageCaptured() {
        savedStateHandle[IS_PHOTO_CAPTURED_KEY] = true
        loadCapturedPhoto()
    }

    private fun loadCapturedPhoto() {
        _screenState.update { CaptureAndCropImageScreenState.CropImage() }
        viewModelScope.launch {
            val photo = getRotatedBitmapUseCase(imageUri)?.let { CropPhoto.Loaded(it) } ?: CropPhoto.LoadFailed
            _screenState.update { CaptureAndCropImageScreenState.CropImage(photo) }
        }
    }

    internal fun onRetakePhoto() {
        savedStateHandle[IS_PHOTO_CAPTURED_KEY] = false
        _screenState.update { CaptureAndCropImageScreenState.CaptureImage(imageUri) }
    }

    internal fun onImageCropped(croppedBitmap: Bitmap) {
        val cropState = _screenState.value as? CaptureAndCropImageScreenState.CropImage ?: return
        if (cropState.isSaving) return
        _screenState.update { cropState.copy(isSaving = true) }
        viewModelScope.launch {
            val croppedImageUri = saveCroppedImageUseCase(croppedBitmap)
            if (croppedImageUri != null) {
                _screenState.update { CaptureAndCropImageScreenState.ImageCapturedAndCropped(croppedImageUri) }
            } else {
                _screenState.update { cropState }
                _effects.trySend(CaptureAndCropImageEffect.ShowMessage(R.string.crop_image_error_message))
            }
        }
    }

    override fun onCleared() {
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            fileSource.deleteFile(imageUri)
        }
        savedStateHandle.remove<Uri>(IMAGE_URI_KEY)
        savedStateHandle.remove<Boolean>(IS_PHOTO_CAPTURED_KEY)
        super.onCleared()
    }

    private companion object {
        const val IMAGE_URI_KEY = "imageUri"
        const val IS_PHOTO_CAPTURED_KEY = "isPhotoCaptured"
    }
}

internal sealed interface CaptureAndCropImageScreenState {
    data class CaptureImage(val imageUri: Uri) : CaptureAndCropImageScreenState
    data class CropImage(val photo: CropPhoto = CropPhoto.Loading, val isSaving: Boolean = false) :
        CaptureAndCropImageScreenState
    data class ImageCapturedAndCropped(val croppedImageUri: Uri) : CaptureAndCropImageScreenState
}

internal sealed interface CropPhoto {
    data object Loading : CropPhoto
    data class Loaded(val bitmap: Bitmap) : CropPhoto
    data object LoadFailed : CropPhoto
}

internal sealed interface CaptureAndCropImageEffect {
    data class ShowMessage(@StringRes val messageRes: Int) : CaptureAndCropImageEffect
}
