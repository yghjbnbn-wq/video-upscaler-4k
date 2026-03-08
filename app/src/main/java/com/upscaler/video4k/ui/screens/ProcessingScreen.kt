package com.upscaler.video4k.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.upscaler.video4k.data.model.ProcessingState
import com.upscaler.video4k.ui.components.CircularProgressIndicator
import com.upscaler.video4k.ui.components.GradientLinearProgress
import com.upscaler.video4k.ui.theme.CardDark
import com.upscaler.video4k.ui.theme.ErrorRed
import com.upscaler.video4k.ui.theme.TextSecondary
import com.upscaler.video4k.viewmodel.UpscalerViewModel

@Composable
fun ProcessingScreen(
    viewModel: UpscalerViewModel,
    onComplete: () -> Unit,
    onCancelled: () -> Unit
) {
    val processingState by viewModel.processingState.collectAsState()

    // Navigate on completion or cancellation
    LaunchedEffect(processingState) {
        when (processingState) {
            is ProcessingState.Completed -> onComplete()
            is ProcessingState.Cancelled -> onCancelled()
            else -> { /* stay on this screen */ }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AnimatedContent(
            targetState = processingState,
            label = "processingState"
        ) { state ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                when (state) {
                    is ProcessingState.Preparing -> {
                        CircularProgressIndicator(
                            progress = 0f,
                            statusText = "Preparing...",
                            detailText = "Initializing AI engine and loading model"
                        )
                    }

                    is ProcessingState.ExtractingFrames -> {
                        CircularProgressIndicator(
                            progress = state.progress,
                            statusText = "Extracting Frames",
                            detailText = "${state.currentFrame} / ${state.totalFrames} frames"
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        GradientLinearProgress(
                            progress = state.progress,
                            label = "Frame extraction"
                        )
                    }

                    is ProcessingState.Upscaling -> {
                        CircularProgressIndicator(
                            progress = state.progress,
                            statusText = "AI Upscaling in Progress",
                            detailText = buildString {
                                append("Frame ${state.currentFrame}/${state.totalFrames}")
                                if (state.fps > 0) append(" • ${String.format("%.1f", state.fps)} fps")
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        GradientLinearProgress(
                            progress = state.progress,
                            label = "Upscaling progress"
                        )
                        if (state.estimatedTimeRemainingMs > 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.estimatedTimeFormatted,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Batch ${state.currentBatch}/${state.totalBatches}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    is ProcessingState.AssemblingVideo -> {
                        CircularProgressIndicator(
                            progress = state.progress,
                            statusText = "Assembling Video",
                            detailText = "Combining upscaled frames with audio"
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        GradientLinearProgress(
                            progress = state.progress,
                            label = "Video assembly"
                        )
                    }

                    is ProcessingState.Error -> {
                        Text(
                            text = "Error",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = ErrorRed
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    else -> {
                        // Idle, Completed, Cancelled handled by LaunchedEffect
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(48.dp))

        // Cancel button
        if (processingState !is ProcessingState.Completed &&
            processingState !is ProcessingState.Cancelled &&
            processingState !is ProcessingState.Error
        ) {
            Button(
                onClick = { viewModel.cancelProcessing() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CardDark
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(0.6f)
            ) {
                Icon(
                    imageVector = Icons.Default.Cancel,
                    contentDescription = "Cancel"
                )
                Spacer(modifier = Modifier.padding(4.dp))
                Text("Cancel")
            }
        }

        // Retry / Go back on error
        if (processingState is ProcessingState.Error) {
            Button(
                onClick = { onCancelled() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErrorRed
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(0.6f)
            ) {
                Text("Go Back")
            }
        }
    }
}
