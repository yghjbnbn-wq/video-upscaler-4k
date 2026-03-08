package com.upscaler.video4k.data.repository

import android.content.Context
import android.net.Uri
import com.upscaler.video4k.data.model.ProcessingState
import com.upscaler.video4k.data.model.UpscaleConfig
import com.upscaler.video4k.data.model.VideoInfo
import com.upscaler.video4k.engine.VideoProcessor
import com.upscaler.video4k.util.FileUtils
import com.upscaler.video4k.util.VideoUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository layer that coordinates video operations.
 * Acts as the single source of truth for video processing state.
 */
@Singleton
class VideoRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoProcessor: VideoProcessor
) {

    val processingState: StateFlow<ProcessingState> = videoProcessor.state

    /**
     * Extract video metadata from a URI.
     */
    fun getVideoInfo(uri: Uri): VideoInfo {
        return VideoUtils.getVideoInfo(context, uri)
    }

    /**
     * Start the video upscaling process.
     *
     * @return Path to the output video file
     */
    suspend fun upscaleVideo(videoInfo: VideoInfo, config: UpscaleConfig): String {
        return videoProcessor.processVideo(videoInfo, config)
    }

    /**
     * Cancel the current processing operation.
     */
    fun cancelProcessing() {
        videoProcessor.cancel()
    }

    /**
     * Reset the processing state to idle.
     */
    fun resetState() {
        videoProcessor.resetState()
    }

    /**
     * Save the processed video to the device gallery.
     */
    fun saveToGallery(videoPath: String, fileName: String? = null): Uri? {
        val file = File(videoPath)
        if (!file.exists()) return null

        val outputName = fileName ?: "upscaled_4k_${System.currentTimeMillis()}.mp4"
        return FileUtils.saveVideoToGallery(context, file, outputName)
    }

    /**
     * Clean up temporary files created during processing.
     */
    fun cleanupTempFiles() {
        FileUtils.cleanupTempFiles(context)
    }

    /**
     * Get available storage space.
     */
    fun getAvailableStorageMB(): Long {
        return FileUtils.getAvailableStorage(context) / (1024 * 1024)
    }
}
