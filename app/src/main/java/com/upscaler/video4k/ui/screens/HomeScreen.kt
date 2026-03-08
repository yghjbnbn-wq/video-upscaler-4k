package com.upscaler.video4k.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FourK
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.upscaler.video4k.data.model.UpscaleConfig
import com.upscaler.video4k.data.model.VideoInfo
import com.upscaler.video4k.ui.components.SettingsPanel
import com.upscaler.video4k.ui.components.VideoPlayerPreview
import com.upscaler.video4k.ui.theme.CardDark
import com.upscaler.video4k.ui.theme.GradientEnd
import com.upscaler.video4k.ui.theme.GradientStart
import com.upscaler.video4k.ui.theme.NeonBlue
import com.upscaler.video4k.ui.theme.NeonGreen
import com.upscaler.video4k.ui.theme.TextSecondary
import com.upscaler.video4k.util.VideoUtils
import com.upscaler.video4k.viewmodel.UpscalerViewModel

@Composable
fun HomeScreen(
    viewModel: UpscalerViewModel,
    onStartProcessing: () -> Unit
) {
    val context = LocalContext.current
    val selectedVideo by viewModel.selectedVideo.collectAsState()
    val config by viewModel.config.collectAsState()
    val outputResolution by viewModel.outputResolution.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasPermission by remember { mutableStateOf(false) }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions.values.all { it }
    }

    // Video picker launcher
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val videoInfo = VideoUtils.getVideoInfo(context, it)
            viewModel.onVideoSelected(videoInfo)
        }
    }

    // Request permissions on launch
    LaunchedEffect(Unit) {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(permissions)
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(48.dp))

            // App Title
            Text(
                text = "Video Upscaler",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    brush = Brush.horizontalGradient(
                        colors = listOf(GradientStart, NeonBlue, NeonGreen)
                    )
                )
            )
            Text(
                text = "AI-Powered 4K Enhancement",
                style = MaterialTheme.typography.titleMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Feature badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FeatureBadge(
                    icon = Icons.Default.FourK,
                    text = "4K Output",
                    modifier = Modifier.weight(1f)
                )
                FeatureBadge(
                    icon = Icons.Default.Speed,
                    text = "GPU Powered",
                    modifier = Modifier.weight(1f)
                )
                FeatureBadge(
                    icon = Icons.Default.AutoAwesome,
                    text = "AI Enhanced",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Video selection area
            if (selectedVideo == null) {
                // Upload area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            width = 2.dp,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    NeonBlue.copy(alpha = 0.5f),
                                    GradientEnd.copy(alpha = 0.5f)
                                )
                            ),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .background(CardDark)
                        .clickable { videoPickerLauncher.launch("video/*") },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = "Upload Video",
                            modifier = Modifier.size(64.dp),
                            tint = NeonBlue
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Tap to Select Video",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "MP4, MKV, AVI, MOV supported",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                // Video preview and info
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + slideInVertically()
                ) {
                    Column {
                        // Video preview
                        selectedVideo?.let { video ->
                            VideoPlayerPreview(
                                videoUri = video.uri,
                                aspectRatio = if (video.width > 0 && video.height > 0)
                                    video.width.toFloat() / video.height else 16f / 9f
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Video info card
                        selectedVideo?.let { video ->
                            VideoInfoCard(video = video, outputResolution = outputResolution)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Change video button
                        Button(
                            onClick = {
                                viewModel.resetForNewVideo()
                                videoPickerLauncher.launch("video/*")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CardDark
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = "Change Video"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Change Video")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Settings panel
            SettingsPanel(
                config = config,
                onScaleFactorChange = { viewModel.updateScaleFactor(it) },
                onQualityChange = { viewModel.updateOutputQuality(it) },
                onGpuChange = { viewModel.updateGpuAcceleration(it) },
                onFormatChange = { viewModel.updateOutputFormat(it) },
                onPreserveAudioChange = { viewModel.updatePreserveAudio(it) }
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Start Upscaling button
            Button(
                onClick = {
                    viewModel.startUpscaling()
                    onStartProcessing()
                },
                enabled = selectedVideo != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonBlue,
                    disabledContainerColor = CardDark
                )
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Start"
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Start 4K Upscaling",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun VideoInfoCard(
    video: VideoInfo,
    outputResolution: Pair<Int, Int>?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = video.fileName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InfoItem(label = "Resolution", value = video.resolution)
                InfoItem(label = "Duration", value = video.durationFormatted)
                InfoItem(label = "Size", value = video.sizeFormatted)
            }

            if (outputResolution != null) {
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(NeonBlue.copy(alpha = 0.1f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Output",
                        tint = NeonBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Output: ${outputResolution.first}x${outputResolution.second} " +
                                "(${VideoUtils.getResolutionLabel(outputResolution.first, outputResolution.second)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun FeatureBadge(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = NeonBlue,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                fontSize = 10.sp
            )
        }
    }
}
