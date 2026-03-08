package com.upscaler.video4k.engine

import android.graphics.Bitmap

/**
 * Interface for AI-based image upscaling engines.
 * Implementations use deep learning models (e.g., Real-ESRGAN) running on-device
 * with GPU acceleration via TensorFlow Lite.
 */
interface UpscalerEngine {

    /**
     * Initialize the upscaling engine and load the model.
     * Must be called before any upscaling operations.
     *
     * @param useGpu Whether to enable GPU acceleration
     * @param scaleFactor The upscaling factor (2, 3, or 4)
     * @param numThreads Number of CPU threads for fallback inference
     */
    suspend fun initialize(useGpu: Boolean = true, scaleFactor: Int = 4, numThreads: Int = 4)

    /**
     * Upscale a single frame/bitmap.
     *
     * @param input The input bitmap to upscale
     * @return The upscaled bitmap at the target resolution
     */
    suspend fun upscaleFrame(input: Bitmap): Bitmap

    /**
     * Upscale a batch of frames for better throughput.
     *
     * @param inputs List of input bitmaps
     * @return List of upscaled bitmaps
     */
    suspend fun upscaleBatch(inputs: List<Bitmap>): List<Bitmap>

    /**
     * Check if the engine is initialized and ready.
     */
    fun isReady(): Boolean

    /**
     * Check if GPU acceleration is available and active.
     */
    fun isGpuEnabled(): Boolean

    /**
     * Get the current scale factor.
     */
    fun getScaleFactor(): Int

    /**
     * Release all resources held by the engine.
     * Must be called when the engine is no longer needed.
     */
    fun release()
}
