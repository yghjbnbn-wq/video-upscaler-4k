package com.upscaler.video4k.data.model

sealed class ProcessingState {
    data object Idle : ProcessingState()

    data object Preparing : ProcessingState()

    data class ExtractingFrames(
        val currentFrame: Int,
        val totalFrames: Int
    ) : ProcessingState() {
        val progress: Float
            get() = if (totalFrames > 0) currentFrame.toFloat() / totalFrames else 0f
    }

    data class Upscaling(
        val currentFrame: Int,
        val totalFrames: Int,
        val currentBatch: Int,
        val totalBatches: Int,
        val fps: Float = 0f,
        val estimatedTimeRemainingMs: Long = 0L
    ) : ProcessingState() {
        val progress: Float
            get() = if (totalFrames > 0) currentFrame.toFloat() / totalFrames else 0f

        val estimatedTimeFormatted: String
            get() {
                val totalSeconds = estimatedTimeRemainingMs / 1000
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60
                return when {
                    minutes > 0 -> "${minutes}m ${seconds}s remaining"
                    seconds > 0 -> "${seconds}s remaining"
                    else -> "Almost done..."
                }
            }
    }

    data class AssemblingVideo(
        val progress: Float
    ) : ProcessingState()

    data class Completed(
        val outputPath: String,
        val outputVideoInfo: VideoInfo? = null,
        val processingTimeMs: Long = 0L
    ) : ProcessingState() {
        val processingTimeFormatted: String
            get() {
                val totalSeconds = processingTimeMs / 1000
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60
                return when {
                    minutes > 0 -> "${minutes}m ${seconds}s"
                    else -> "${seconds}s"
                }
            }
    }

    data class Error(
        val message: String,
        val exception: Throwable? = null
    ) : ProcessingState()

    data object Cancelled : ProcessingState()
}
