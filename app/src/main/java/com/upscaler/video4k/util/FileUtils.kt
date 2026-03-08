package com.upscaler.video4k.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream

/**
 * Utility functions for file operations, including saving
 * upscaled videos to the device's media library.
 */
object FileUtils {

    /**
     * Save the upscaled video to the device's Movies directory
     * using MediaStore for proper media library integration.
     *
     * @return The content URI of the saved video
     */
    fun saveVideoToGallery(
        context: Context,
        videoFile: File,
        fileName: String = "upscaled_4k_${System.currentTimeMillis()}.mp4",
        mimeType: String = "video/mp4"
    ): Uri? {
        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType)
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            put(MediaStore.Video.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VideoUpscaler4K")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)

        uri?.let { outputUri ->
            resolver.openOutputStream(outputUri)?.use { outputStream ->
                FileInputStream(videoFile).use { inputStream ->
                    inputStream.copyTo(outputStream, bufferSize = 8192)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(outputUri, contentValues, null, null)
            }
        }

        return uri
    }

    /**
     * Get total available storage space in bytes.
     */
    fun getAvailableStorage(context: Context): Long {
        val cacheDir = context.cacheDir
        val stat = android.os.StatFs(cacheDir.absolutePath)
        return stat.availableBytes
    }

    /**
     * Clean up all temporary working directories.
     */
    fun cleanupTempFiles(context: Context) {
        val cacheDir = context.cacheDir
        cacheDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("upscaler_work_") || file.name.startsWith("input_video_")) {
                deleteRecursively(file)
            }
        }
    }

    private fun deleteRecursively(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursively(it) }
        }
        file.delete()
    }

    /**
     * Format file size in human-readable format.
     */
    fun formatFileSize(sizeBytes: Long): String {
        val kb = sizeBytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.1f GB", gb)
            mb >= 1.0 -> String.format("%.1f MB", mb)
            else -> String.format("%.1f KB", kb)
        }
    }
}
