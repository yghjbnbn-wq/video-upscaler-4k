package com.upscaler.video4k.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles frame-level operations: loading frames from disk,
 * processing them through the upscaler, and saving the results.
 *
 * Implements batch processing with configurable batch sizes and
 * aggressive memory management to prevent OOM on mobile devices.
 */
@Singleton
class FrameProcessor @Inject constructor(
    private val upscalerEngine: RealESRGANEngine
) {

    companion object {
        private const val TAG = "FrameProcessor"
        private const val JPEG_QUALITY = 95
    }

    /**
     * Process a batch of frames: load -> upscale -> save.
     *
     * @param inputFramePaths List of paths to input frame files
     * @param outputDir Directory to save upscaled frames
     * @param onFrameComplete Callback for each completed frame (frameIndex, totalFrames)
     * @return List of paths to the upscaled frame files
     */
    suspend fun processBatch(
        inputFramePaths: List<String>,
        outputDir: File,
        onFrameComplete: (Int, Int) -> Unit = { _, _ -> }
    ): List<String> = withContext(Dispatchers.Default) {
        val outputPaths = mutableListOf<String>()
        val totalFrames = inputFramePaths.size

        for ((index, framePath) in inputFramePaths.withIndex()) {
            try {
                val inputBitmap = loadFrame(framePath)
                val upscaledBitmap = upscalerEngine.upscaleFrame(inputBitmap)
                inputBitmap.recycle()

                val outputPath = File(outputDir, "upscaled_${String.format("%06d", index)}.jpg").absolutePath
                saveFrame(upscaledBitmap, outputPath)
                upscaledBitmap.recycle()

                outputPaths.add(outputPath)
                onFrameComplete(index + 1, totalFrames)

                // Force garbage collection periodically to manage memory
                if (index % 10 == 0) {
                    System.gc()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing frame $index: ${e.message}", e)
                throw e
            }
        }

        outputPaths
    }

    /**
     * Process frames in configurable batch sizes for better throughput.
     */
    suspend fun processInBatches(
        inputFramePaths: List<String>,
        outputDir: File,
        batchSize: Int = 4,
        onBatchComplete: (currentFrame: Int, totalFrames: Int, batchIndex: Int, totalBatches: Int) -> Unit = { _, _, _, _ -> }
    ): List<String> = withContext(Dispatchers.Default) {
        val outputPaths = mutableListOf<String>()
        val totalFrames = inputFramePaths.size
        val batches = inputFramePaths.chunked(batchSize)
        val totalBatches = batches.size
        var processedFrames = 0

        for ((batchIndex, batch) in batches.withIndex()) {
            val batchInputs = batch.map { loadFrame(it) }

            try {
                val batchOutputs = upscalerEngine.upscaleBatch(batchInputs)

                // Save upscaled frames
                for ((frameIndex, upscaledBitmap) in batchOutputs.withIndex()) {
                    val globalIndex = processedFrames + frameIndex
                    val outputPath = File(
                        outputDir,
                        "upscaled_${String.format("%06d", globalIndex)}.jpg"
                    ).absolutePath
                    saveFrame(upscaledBitmap, outputPath)
                    upscaledBitmap.recycle()
                    outputPaths.add(outputPath)
                }

                // Recycle input bitmaps
                batchInputs.forEach { it.recycle() }

                processedFrames += batch.size
                onBatchComplete(processedFrames, totalFrames, batchIndex + 1, totalBatches)

                // Memory management between batches
                System.gc()
            } catch (e: Exception) {
                batchInputs.forEach { it.recycle() }
                Log.e(TAG, "Error processing batch $batchIndex: ${e.message}", e)
                throw e
            }
        }

        outputPaths
    }

    private suspend fun loadFrame(path: String): Bitmap = withContext(Dispatchers.IO) {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }
        BitmapFactory.decodeFile(path, options)
            ?: throw IllegalStateException("Failed to decode frame: $path")
    }

    private suspend fun saveFrame(bitmap: Bitmap, outputPath: String) = withContext(Dispatchers.IO) {
        FileOutputStream(outputPath).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            fos.flush()
        }
    }
}
