package com.upscaler.video4k.util

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.util.Log

/**
 * Memory management utilities to prevent OOM errors during
 * video processing. Monitors available memory and adjusts
 * batch sizes dynamically.
 */
object MemoryManager {

    private const val TAG = "MemoryManager"
    private const val MIN_AVAILABLE_MEMORY_MB = 200L
    private const val MEMORY_WARNING_THRESHOLD = 0.8f

    /**
     * Get available memory in MB.
     */
    fun getAvailableMemoryMB(context: Context): Long {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        return memInfo.availMem / (1024 * 1024)
    }

    /**
     * Get the max heap size in MB.
     */
    fun getMaxHeapMB(): Long {
        return Runtime.getRuntime().maxMemory() / (1024 * 1024)
    }

    /**
     * Get currently used heap memory in MB.
     */
    fun getUsedHeapMB(): Long {
        val runtime = Runtime.getRuntime()
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
    }

    /**
     * Check if memory is running low.
     */
    fun isMemoryLow(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        return memInfo.lowMemory || getAvailableMemoryMB(context) < MIN_AVAILABLE_MEMORY_MB
    }

    /**
     * Calculate optimal batch size based on available memory and frame dimensions.
     *
     * @param frameWidth Width of each frame
     * @param frameHeight Height of each frame
     * @param scaleFactor Upscaling factor
     * @return Recommended batch size
     */
    fun calculateOptimalBatchSize(
        context: Context,
        frameWidth: Int,
        frameHeight: Int,
        scaleFactor: Int
    ): Int {
        val availableMB = getAvailableMemoryMB(context)
        val maxHeapMB = getMaxHeapMB()
        val usedHeapMB = getUsedHeapMB()
        val freeHeapMB = maxHeapMB - usedHeapMB

        // Estimate memory per frame (input + output + processing buffers)
        // Input: width * height * 4 bytes (ARGB)
        // Output: width * scaleFactor * height * scaleFactor * 4 bytes
        // TFLite buffers: roughly 2x the frame sizes
        val inputFrameBytes = frameWidth.toLong() * frameHeight * 4
        val outputFrameBytes = (frameWidth * scaleFactor).toLong() * (frameHeight * scaleFactor) * 4
        val bufferBytes = (inputFrameBytes + outputFrameBytes) * 2
        val totalPerFrameMB = (inputFrameBytes + outputFrameBytes + bufferBytes) / (1024 * 1024)

        // Use at most 60% of free heap for frame processing
        val usableMemoryMB = (freeHeapMB * 0.6).toLong()
        val maxBatchSize = if (totalPerFrameMB > 0) {
            (usableMemoryMB / totalPerFrameMB).toInt()
        } else {
            4
        }

        val batchSize = maxBatchSize.coerceIn(1, 8)
        Log.d(TAG, "Optimal batch size: $batchSize (avail=${availableMB}MB, " +
                "freeHeap=${freeHeapMB}MB, perFrame=${totalPerFrameMB}MB)")

        return batchSize
    }

    /**
     * Force garbage collection and log memory status.
     */
    fun requestGarbageCollection(context: Context) {
        System.gc()
        Runtime.getRuntime().gc()

        Log.d(TAG, "After GC - Used heap: ${getUsedHeapMB()}MB, " +
                "Available: ${getAvailableMemoryMB(context)}MB, " +
                "Native heap: ${Debug.getNativeHeapAllocatedSize() / (1024 * 1024)}MB")
    }

    /**
     * Estimate total memory needed for processing a video.
     */
    fun estimateRequiredMemoryMB(
        frameWidth: Int,
        frameHeight: Int,
        scaleFactor: Int,
        batchSize: Int
    ): Long {
        val inputFrameBytes = frameWidth.toLong() * frameHeight * 4
        val outputFrameBytes = (frameWidth * scaleFactor).toLong() * (frameHeight * scaleFactor) * 4
        val perBatchBytes = (inputFrameBytes + outputFrameBytes) * batchSize * 3 // 3x for buffers
        return perBatchBytes / (1024 * 1024)
    }
}
