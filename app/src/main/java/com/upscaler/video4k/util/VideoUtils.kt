package com.upscaler.video4k.util

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.upscaler.video4k.data.model.VideoInfo

/**
 * Utility functions for extracting video metadata
 * using MediaMetadataRetriever.
 */
object VideoUtils {

    /**
     * Extract comprehensive video information from a URI.
     */
    fun getVideoInfo(context: Context, uri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()

        try {
            retriever.setDataSource(context, uri)

            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull() ?: 0L
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: "video/mp4"

            // Try to get frame rate
            val frameRate = try {
                val frameRateStr = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE
                )
                frameRateStr?.toFloatOrNull() ?: 30f
            } catch (_: Exception) {
                30f // Default to 30fps
            }

            val fileName = getFileName(context, uri) ?: "video"
            val fileSize = getFileSize(context, uri)

            // Try to get real file path
            val filePath = getFilePath(context, uri)

            return VideoInfo(
                uri = uri,
                fileName = fileName,
                durationMs = duration,
                width = width,
                height = height,
                frameRate = frameRate,
                bitrate = bitrate,
                sizeBytes = fileSize,
                mimeType = mimeType,
                filePath = filePath
            )
        } finally {
            retriever.release()
        }
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        var name: String? = null
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    private fun getFileSize(context: Context, uri: Uri): Long {
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst() && sizeIndex >= 0) {
                size = cursor.getLong(sizeIndex)
            }
        }
        return size
    }

    private fun getFilePath(context: Context, uri: Uri): String? {
        // Copy the video to cache for processing
        return try {
            val cacheFile = java.io.File(
                context.cacheDir,
                "input_video_${System.currentTimeMillis()}.${getExtension(uri)}"
            )
            context.contentResolver.openInputStream(uri)?.use { input ->
                cacheFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            cacheFile.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    private fun getExtension(uri: Uri): String {
        val path = uri.path ?: return "mp4"
        val lastDot = path.lastIndexOf('.')
        return if (lastDot >= 0) path.substring(lastDot + 1) else "mp4"
    }

    /**
     * Get a human-readable description of the output resolution.
     */
    fun getResolutionLabel(width: Int, height: Int): String {
        return when {
            height >= 2160 || width >= 3840 -> "4K UHD"
            height >= 1440 || width >= 2560 -> "2K QHD"
            height >= 1080 || width >= 1920 -> "Full HD"
            height >= 720 || width >= 1280 -> "HD"
            height >= 480 || width >= 854 -> "SD"
            else -> "${width}x${height}"
        }
    }
}
