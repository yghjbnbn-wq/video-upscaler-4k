package com.upscaler.video4k.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.upscaler.video4k.data.model.OutputFormat
import com.upscaler.video4k.data.model.OutputQuality
import com.upscaler.video4k.data.model.ScaleFactor
import com.upscaler.video4k.data.model.UpscaleConfig
import com.upscaler.video4k.ui.theme.CardDark
import com.upscaler.video4k.ui.theme.NeonBlue
import com.upscaler.video4k.ui.theme.TextSecondary

/**
 * Expandable settings panel for configuring upscaling parameters.
 */
@Composable
fun SettingsPanel(
    config: UpscaleConfig,
    onScaleFactorChange: (ScaleFactor) -> Unit,
    onQualityChange: (OutputQuality) -> Unit,
    onGpuChange: (Boolean) -> Unit,
    onFormatChange: (OutputFormat) -> Unit,
    onPreserveAudioChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = NeonBlue
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Upscaling Settings",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = TextSecondary
                )
            }

            // Quick summary when collapsed
            if (!isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${config.scaleFactor.label} upscale • ${config.outputQuality.label} • " +
                            if (config.useGpuAcceleration) "GPU ON" else "CPU",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Expandable content
            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    // Scale Factor
                    SettingSection(
                        icon = Icons.Default.ZoomIn,
                        title = "Scale Factor"
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScaleFactor.entries.forEach { factor ->
                                FilterChip(
                                    selected = config.scaleFactor == factor,
                                    onClick = { onScaleFactorChange(factor) },
                                    label = { Text(factor.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonBlue.copy(alpha = 0.3f),
                                        selectedLabelColor = NeonBlue
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Output Quality
                    SettingSection(
                        icon = Icons.Default.Movie,
                        title = "Output Quality"
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutputQuality.entries.forEach { quality ->
                                FilterChip(
                                    selected = config.outputQuality == quality,
                                    onClick = { onQualityChange(quality) },
                                    label = {
                                        Text(
                                            text = quality.name.lowercase()
                                                .replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonBlue.copy(alpha = 0.3f),
                                        selectedLabelColor = NeonBlue
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // GPU Acceleration
                    SettingSection(
                        icon = Icons.Default.Memory,
                        title = "GPU Acceleration"
                    ) {
                        Switch(
                            checked = config.useGpuAcceleration,
                            onCheckedChange = onGpuChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NeonBlue,
                                checkedTrackColor = NeonBlue.copy(alpha = 0.3f)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Preserve Audio
                    SettingSection(
                        icon = Icons.Default.MusicNote,
                        title = "Preserve Audio"
                    ) {
                        Switch(
                            checked = config.preserveAudio,
                            onCheckedChange = onPreserveAudioChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NeonBlue,
                                checkedTrackColor = NeonBlue.copy(alpha = 0.3f)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Output Format
                    SettingSection(
                        icon = Icons.Default.Movie,
                        title = "Output Format"
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutputFormat.entries.forEach { format ->
                                FilterChip(
                                    selected = config.outputFormat == format,
                                    onClick = { onFormatChange(format) },
                                    label = { Text(format.extension.uppercase()) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonBlue.copy(alpha = 0.3f),
                                        selectedLabelColor = NeonBlue
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSection(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = TextSecondary,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        content()
    }
}
