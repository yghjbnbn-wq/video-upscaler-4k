package com.upscaler.video4k.engine

import android.content.Context
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.upscaler.video4k.data.model.ProcessingState
import com.upscaler.video4k.data.model.UpscaleConfig
import com.upscaler.video4k.data.model.VideoInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Orchestrates the complete video upscaling pipeline:
 * 1. Extract frames from input video using FFmpeg
 * 2. Upscale each frame using the AI engine (Real-ESRGAN via TFLite)
 * 3. Reassemble upscaled frames + original audio into output video
 *
 * All heavy processing runs on background dispatchers to keep UI responsive.
 */
@Singleton
class VideoProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val upscalerEngine: RealESRGANEngine,
    private val frameProcessor: FrameProcessor
) {

    private val _state = MutableStateFlow<ProcessingState>(ProcessingState.Idle)
    val state: StateFlow<ProcessingState> = _state.asStateFlow()

    @Volatile
    private var isCancelled = false

    companion object {
        private const val TAG = "VideoProcessor"
        private const val FRAMES_DIR = "frames"
        private const val UPSCALED_DIR = "upscaled"
        private const val OUTPUT_DIR = "output"
    }

    /**
     * Start the complete video upscaling pipeline.
     */
    suspend fun processVideo(
        videoInfo: VideoInfo,
        config: UpscaleConfig
    ): String = withContext(Dispatchers.IO) {
        isCancelled = false
        val startTime = System.currentTimeMillis()

        try {
            _state.value = ProcessingState.Preparing

            // Initialize the upscaler engine
            upscalerEngine.initialize(
                useGpu = config.useGpuAcceleration,
                scaleFactor = config.scaleFactor.value
            )

            // Create working directories
            val workDir = createWorkingDirectories()
            val framesDir = File(workDir, FRAMES_DIR)
            val upscaledDir = File(workDir, UPSCALED_DIR)
            val outputDir = File(workDir, OUTPUT_DIR)

            // Resolve input file path
            val inputPath = resolveInputPath(videoInfo)

            // Step 1: Extract frames
            checkCancellation()
            val framePaths = extractFrames(inputPath, framesDir, videoInfo)

            // Step 2: Upscale frames
            checkCancellation()
            val upscaledPaths = upscaleFrames(framePaths, upscaledDir, config)

            // Step 3: Assemble output video
            checkCancellation()
            _state.value = ProcessingState.AssemblingVideo(0f)

            val (outputWidth, outputHeight) = config.calculateOutputResolution(
                videoInfo.width, videoInfo.height
            )
            val outputPath = assembleVideo(
                upscaledDir = upscaledDir,
                outputDir = outputDir,
                inputVideoPath = inputPath,
                config = config,
                frameRate = videoInfo.frameRate,
                outputWidth = outputWidth,
                outputHeight = outputHeight
            )

            // Clean up temporary frames
            cleanupDirectory(framesDir)
            cleanupDirectory(upscaledDir)

            val processingTime = System.currentTimeMillis() - startTime

            _state.value = ProcessingState.Completed(
                outputPath = outputPath,
                processingTimeMs = processingTime
            )

            Log.i(TAG, "Video processing completed in ${processingTime}ms")
            outputPath

        } catch (e: CancellationException) {
            _state.value = ProcessingState.Cancelled
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video processing failed: ${e.message}", e)
            _state.value = ProcessingState.Error(
                message = e.message ?: "Unknown error occurred",
                exception = e
            )
            throw e
        } finally {
            upscalerEngine.release()
        }
    }

    /**
     * Cancel the current processing operation.
     */
    fun cancel() {
        isCancelled = true
        FFmpegKit.cancel()
        _state.value = ProcessingState.Cancelled
    }

    fun resetState() {
        _state.value = ProcessingState.Idle
        isCancelled = false
    }

    /**
     * Extract all frames from the video using FFmpeg.
     */
    private suspend fun extractFrames(
        inputPath: String,
        outputDir: File,
        videoInfo: VideoInfo
    ): List<String> = withContext(Dispatchers.IO) {
        val totalFrames = videoInfo.totalFrames.coerceAtLeast(1)
        _state.value = ProcessingState.ExtractingFrames(0, totalFrames)

        val outputPattern = File(outputDir, "frame_%06d.jpg").absolutePath

        // Use FFmpeg to extract frames at original quality
        val command = buildString {
            append("-i \"$inputPath\" ")
            append("-qscale:v 2 ") // High quality JPEG
            append("-vsync vfr ")
            append("-threads 4 ")
            append("\"$outputPattern\"")
        }

        Log.d(TAG, "FFmpeg extract command: $command")

        val session = FFmpegKit.execute(command)

        if (!ReturnCode.isSuccess(session.returnCode)) {
            val errorLog = session.allLogsAsString
            throw RuntimeException("Frame extraction failed: $errorLog")
        }

        // Collect extracted frame paths
        val framePaths = outputDir.listFiles()
            ?.filter { it.extension == "jpg" }
            ?.sortedBy { it.name }
            ?.map { it.absolutePath }
            ?: emptyList()

        if (framePaths.isEmpty()) {
            throw RuntimeException("No frames were extracted from the video")
        }

        _state.value = ProcessingState.ExtractingFrames(framePaths.size, framePaths.size)
        Log.i(TAG, "Extracted ${framePaths.size} frames")

        framePaths
    }

    /**
     * Upscale all extracted frames using the AI engine.
     */
    private suspend fun upscaleFrames(
        framePaths: List<String>,
        outputDir: File,
        config: UpscaleConfig
    ): List<String> {
        val totalFrames = framePaths.size
        val startTime = System.currentTimeMillis()
        var lastUpdateTime = startTime

        return frameProcessor.processInBatches(
            inputFramePaths = framePaths,
            outputDir = outputDir,
            batchSize = config.batchSize
        ) { currentFrame, total, batchIndex, totalBatches ->
            if (isCancelled) return@processInBatches

            val now = System.currentTimeMillis()
            val elapsed = now - startTime
            val fps = if (elapsed > 0) currentFrame * 1000f / elapsed else 0f
            val remaining = if (fps > 0) ((total - currentFrame) / fps * 1000).toLong() else 0L

            // Throttle state updates to every 100ms to avoid UI overhead
            if (now - lastUpdateTime > 100 || currentFrame == total) {
                _state.value = ProcessingState.Upscaling(
                    currentFrame = currentFrame,
                    totalFrames = total,
                    currentBatch = batchIndex,
                    totalBatches = totalBatches,
                    fps = fps,
                    estimatedTimeRemainingMs = remaining
                )
                lastUpdateTime = now
            }
        }
    }

    /**
     * Reassemble upscaled frames into a video with the original audio track.
     */
    private suspend fun assembleVideo(
        upscaledDir: File,
        outputDir: File,
        inputVideoPath: String,
        config: UpscaleConfig,
        frameRate: Float,
        outputWidth: Int,
        outputHeight: Int
    ): String = withContext(Dispatchers.IO) {
        val outputFile = File(outputDir, "upscaled_4k.${config.outputFormat.extension}")
        val inputPattern = File(upscaledDir, "upscaled_%06d.jpg").absolutePath

        val command = buildString {
            // Input: upscaled frames
            append("-framerate $frameRate ")
            append("-i \"$inputPattern\" ")

            // Input: original video (for audio)
            if (config.preserveAudio) {
                append("-i \"$inputVideoPath\" ")
            }

            // Video encoding settings
            append("-c:v ${config.outputFormat.codec} ")
            append("-crf ${config.outputQuality.crf} ")
            append("-preset medium ")
            append("-pix_fmt yuv420p ")
            append("-s ${outputWidth}x${outputHeight} ")

            // Audio settings
            if (config.preserveAudio) {
                append("-map 0:v:0 ") // Video from frames
                append("-map 1:a:0? ") // Audio from original (optional)
                append("-c:a aac ")
                append("-b:a 192k ")
            }

            append("-movflags +faststart ")
            append("-threads 4 ")
            append("-y ") // Overwrite output
            append("\"${outputFile.absolutePath}\"")
        }

        Log.d(TAG, "FFmpeg assemble command: $command")

        _state.value = ProcessingState.AssemblingVideo(0.5f)

        val session = FFmpegKit.execute(command)

        if (!ReturnCode.isSuccess(session.returnCode)) {
            val errorLog = session.allLogsAsString
            throw RuntimeException("Video assembly failed: $errorLog")
        }

        _state.value = ProcessingState.AssemblingVideo(1f)
        Log.i(TAG, "Video assembled: ${outputFile.absolutePath}")

        outputFile.absolutePath
    }

    private fun resolveInputPath(videoInfo: VideoInfo): String {
        // If we already have a file path, use it
        videoInfo.filePath?.let { return it }

        // Otherwise, copy from URI to cache
        val cacheFile = File(context.cacheDir, "input_video_${System.currentTimeMillis()}")
        context.contentResolver.openInputStream(videoInfo.uri)?.use { input ->
            cacheFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw RuntimeException("Cannot open video URI: ${videoInfo.uri}")

        return cacheFile.absolutePath
    }

    private fun createWorkingDirectories(): File {
        val workDir = File(context.cacheDir, "upscaler_work_${System.currentTimeMillis()}")
        listOf(FRAMES_DIR, UPSCALED_DIR, OUTPUT_DIR).forEach {
            File(workDir, it).mkdirs()
        }
        return workDir
    }

    private fun cleanupDirectory(dir: File) {
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
    }

    private suspend fun checkCancellation() {
        if (isCancelled || !coroutineContext.isActive) {
            throw CancellationException("Processing was cancelled")
        }
    }

    private class CancellationException(message: String) : Exception(message)
}
