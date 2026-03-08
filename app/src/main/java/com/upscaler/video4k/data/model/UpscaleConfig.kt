package com.upscaler.video4k.data.model

data class UpscaleConfig(
    val scaleFactor: ScaleFactor = ScaleFactor.X4,
    val outputQuality: OutputQuality = OutputQuality.HIGH,
    val useGpuAcceleration: Boolean = true,
    val batchSize: Int = 4,
    val outputFormat: OutputFormat = OutputFormat.MP4,
    val preserveAudio: Boolean = true,
    val denoiseLevel: Int = 0
) {
    val targetWidth: Int
        get() = -1 // Calculated based on input

    val targetHeight: Int
        get() = -1 // Calculated based on input

    fun calculateOutputResolution(inputWidth: Int, inputHeight: Int): Pair<Int, Int> {
        val factor = scaleFactor.value
        val outWidth = (inputWidth * factor).let { if (it % 2 != 0) it + 1 else it }
        val outHeight = (inputHeight * factor).let { if (it % 2 != 0) it + 1 else it }
        return Pair(outWidth, outHeight)
    }
}

enum class ScaleFactor(val value: Int, val label: String) {
    X2(2, "2x"),
    X3(3, "3x"),
    X4(4, "4x");

    companion object {
        fun fromValue(value: Int): ScaleFactor =
            entries.find { it.value == value } ?: X4
    }
}

enum class OutputQuality(val crf: Int, val label: String) {
    LOW(28, "Low (Smaller file)"),
    MEDIUM(23, "Medium"),
    HIGH(18, "High"),
    ULTRA(14, "Ultra (Largest file)");

    companion object {
        fun fromCrf(crf: Int): OutputQuality =
            entries.minByOrNull { kotlin.math.abs(it.crf - crf) } ?: HIGH
    }
}

enum class OutputFormat(val extension: String, val mimeType: String, val codec: String) {
    MP4("mp4", "video/mp4", "libx264"),
    MKV("mkv", "video/x-matroska", "libx264"),
    WEBM("webm", "video/webm", "libvpx-vp9")
}
