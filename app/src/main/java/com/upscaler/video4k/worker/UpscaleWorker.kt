package com.upscaler.video4k.worker

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.upscaler.video4k.R
import com.upscaler.video4k.VideoUpscalerApp
import com.upscaler.video4k.data.model.ProcessingState
import com.upscaler.video4k.engine.VideoProcessor
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope

/**
 * Background worker for video upscaling that runs as a foreground service
 * with progress notifications. This ensures processing continues even
 * when the app is in the background.
 */
@HiltWorker
class UpscaleWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val videoProcessor: VideoProcessor
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_ERROR_MESSAGE = "error_message"
        const val KEY_PROGRESS = "progress"
        const val WORK_NAME = "video_upscale_work"
    }

    override suspend fun doWork(): Result {
        // Set as foreground service with notification
        setForeground(createForegroundInfo(0))

        return try {
            // Monitor processing state and update notification
            coroutineScope {
                launch {
                    videoProcessor.state.collectLatest { state ->
                        when (state) {
                            is ProcessingState.Upscaling -> {
                                val progress = (state.progress * 100).toInt()
                                setForeground(createForegroundInfo(progress))
                                setProgress(workDataOf(KEY_PROGRESS to progress))
                            }
                            is ProcessingState.ExtractingFrames -> {
                                setForeground(createForegroundInfo(
                                    progress = (state.progress * 100).toInt(),
                                    statusText = "Extracting frames..."
                                ))
                            }
                            is ProcessingState.AssemblingVideo -> {
                                setForeground(createForegroundInfo(
                                    progress = 95,
                                    statusText = "Assembling video..."
                                ))
                            }
                            is ProcessingState.Completed -> {
                                showCompletionNotification()
                            }
                            else -> { /* no-op */ }
                        }
                    }
                }
            }

            val state = videoProcessor.state.value
            if (state is ProcessingState.Completed) {
                Result.success(workDataOf(KEY_OUTPUT_PATH to state.outputPath))
            } else if (state is ProcessingState.Error) {
                Result.failure(workDataOf(KEY_ERROR_MESSAGE to state.message))
            } else {
                Result.failure()
            }
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR_MESSAGE to (e.message ?: "Unknown error")))
        }
    }

    private fun createForegroundInfo(
        progress: Int,
        statusText: String = "Upscaling video... $progress%"
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(
            applicationContext,
            VideoUpscalerApp.NOTIFICATION_CHANNEL_ID
        )
            .setContentTitle("Video Upscaler 4K")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setProgress(100, progress, false)
            .setOngoing(true)
            .setSilent(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(
                VideoUpscalerApp.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(VideoUpscalerApp.NOTIFICATION_ID, notification)
        }
    }

    private fun showCompletionNotification() {
        val notification = NotificationCompat.Builder(
            applicationContext,
            VideoUpscalerApp.NOTIFICATION_CHANNEL_ID
        )
            .setContentTitle("Video Upscaler 4K")
            .setContentText(applicationContext.getString(R.string.upscaling_complete))
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setAutoCancel(true)
            .build()

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
        manager.notify(VideoUpscalerApp.NOTIFICATION_ID + 1, notification)
    }
}
