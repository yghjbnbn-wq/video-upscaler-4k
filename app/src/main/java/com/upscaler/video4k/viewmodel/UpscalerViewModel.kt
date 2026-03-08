package com.upscaler.video4k.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.upscaler.video4k.data.model.OutputFormat
import com.upscaler.video4k.data.model.OutputQuality
import com.upscaler.video4k.data.model.ProcessingState
import com.upscaler.video4k.data.model.ScaleFactor
import com.upscaler.video4k.data.model.UpscaleConfig
import com.upscaler.video4k.data.model.VideoInfo
import com.upscaler.video4k.data.repository.VideoRepository
import com.upscaler.video4k.util.MemoryManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpscalerViewModel @Inject constructor(
    private val repository: VideoRepository
) : ViewModel() {

    // Processing state from the engine
    val processingState: StateFlow<ProcessingState> = repository.processingState

    // Selected video info
    private val _selectedVideo = MutableStateFlow<VideoInfo?>(null)
    val selectedVideo: StateFlow<VideoInfo?> = _selectedVideo.asStateFlow()

    // Upscale configuration
    private val _config = MutableStateFlow(UpscaleConfig())
    val config: StateFlow<UpscaleConfig> = _config.asStateFlow()

    // Output video URI after saving to gallery
    private val _savedVideoUri = MutableStateFlow<Uri?>(null)
    val savedVideoUri: StateFlow<Uri?> = _savedVideoUri.asStateFlow()

    // Error messages for UI
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // Output resolution preview
    private val _outputResolution = MutableStateFlow<Pair<Int, Int>?>(null)
    val outputResolution: StateFlow<Pair<Int, Int>?> = _outputResolution.asStateFlow()

    private var processingJob: Job? = null

    /**
     * Handle video selection from the picker.
     */
    fun onVideoSelected(videoInfo: VideoInfo) {
        _selectedVideo.value = videoInfo
        _savedVideoUri.value = null
        _errorMessage.value = null
        updateOutputResolution()
    }

    /**
     * Update the scale factor setting.
     */
    fun updateScaleFactor(scaleFactor: ScaleFactor) {
        _config.value = _config.value.copy(scaleFactor = scaleFactor)
        updateOutputResolution()
    }

    /**
     * Update the output quality setting.
     */
    fun updateOutputQuality(quality: OutputQuality) {
        _config.value = _config.value.copy(outputQuality = quality)
    }

    /**
     * Update GPU acceleration setting.
     */
    fun updateGpuAcceleration(enabled: Boolean) {
        _config.value = _config.value.copy(useGpuAcceleration = enabled)
    }

    /**
     * Update output format setting.
     */
    fun updateOutputFormat(format: OutputFormat) {
        _config.value = _config.value.copy(outputFormat = format)
    }

    /**
     * Update audio preservation setting.
     */
    fun updatePreserveAudio(preserve: Boolean) {
        _config.value = _config.value.copy(preserveAudio = preserve)
    }

    /**
     * Start the upscaling process.
     */
    fun startUpscaling() {
        val video = _selectedVideo.value ?: run {
            _errorMessage.value = "No video selected"
            return
        }

        _errorMessage.value = null

        processingJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.upscaleVideo(video, _config.value)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Processing failed"
            }
        }
    }

    /**
     * Cancel the current processing.
     */
    fun cancelProcessing() {
        processingJob?.cancel()
        repository.cancelProcessing()
    }

    /**
     * Save the output video to the device gallery.
     */
    fun saveToGallery() {
        val state = processingState.value
        if (state is ProcessingState.Completed) {
            viewModelScope.launch(Dispatchers.IO) {
                val uri = repository.saveToGallery(state.outputPath)
                _savedVideoUri.value = uri
                if (uri == null) {
                    _errorMessage.value = "Failed to save video to gallery"
                }
            }
        }
    }

    /**
     * Reset everything for a new video.
     */
    fun resetForNewVideo() {
        processingJob?.cancel()
        repository.resetState()
        _selectedVideo.value = null
        _savedVideoUri.value = null
        _errorMessage.value = null
        _outputResolution.value = null
        repository.cleanupTempFiles()
    }

    /**
     * Dismiss error message.
     */
    fun dismissError() {
        _errorMessage.value = null
    }

    private fun updateOutputResolution() {
        val video = _selectedVideo.value ?: return
        val config = _config.value
        _outputResolution.value = config.calculateOutputResolution(video.width, video.height)
    }

    override fun onCleared() {
        super.onCleared()
        processingJob?.cancel()
        repository.cleanupTempFiles()
    }
}
