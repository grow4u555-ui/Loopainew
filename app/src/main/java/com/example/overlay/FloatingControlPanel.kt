package com.example.overlay

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AiStatus
import com.example.model.AutomationTelemetry
import com.example.ui.theme.AiAnalyzingBlue
import com.example.ui.theme.AiCompletedEmerald
import com.example.ui.theme.AiOffRed
import com.example.ui.theme.AiOffRedContainer
import com.example.ui.theme.AiOnGreen
import com.example.ui.theme.AiOnGreenContainer
import com.example.ui.theme.AiPausedAmber
import com.example.ui.theme.DeepIndigoSurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OverlayCardPurple
import com.example.ui.theme.SubtleVioletOutline

@Composable
fun FloatingControlPanel(
    telemetry: AutomationTelemetry,
    isMinimized: Boolean,
    overlayOpacity: Float,
    onToggleMinimize: () -> Unit,
    onAiOn: () -> Unit,
    onAiOff: () -> Unit,
    onPauseResume: () -> Unit,
    onCloseOverlay: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit
) {
    val statusAccent by animateColorAsState(
        targetValue = when {
            telemetry.status == AiStatus.LEVEL_COMPLETED -> AiCompletedEmerald
            telemetry.isPaused -> AiPausedAmber
            telemetry.status == AiStatus.RECOVERING_ERROR -> AiOffRed
            telemetry.isAiOn -> AiOnGreen
            telemetry.status == AiStatus.WAITING_FOR_GAME -> AiAnalyzingBlue
            else -> ElectricViolet
        },
        label = "statusAccent"
    )

    if (isMinimized) {
        Surface(
            modifier = Modifier
                .alpha(overlayOpacity)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                },
            shape = RoundedCornerShape(28.dp),
            color = OverlayCardPurple,
            border = BorderStroke(1.5.dp, statusAccent.copy(alpha = 0.7f)),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusAccent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (telemetry.currentLevel != null) "Lv ${telemetry.currentLevel}" else "LoopShot",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (telemetry.isPaused) "Paused" else if (telemetry.isAiOn) "AI ON" else "AI OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusAccent,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = { if (telemetry.isAiOn) onAiOff() else onAiOn() },
                    modifier = Modifier.testTag("mini_toggle_ai_button")
                ) {
                    Icon(
                        imageVector = if (telemetry.isAiOn) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = if (telemetry.isAiOn) "Turn AI OFF" else "Turn AI ON",
                        tint = if (telemetry.isAiOn) AiOffRed else AiOnGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onToggleMinimize,
                    modifier = Modifier.testTag("overlay_expand_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = "Expand control panel",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        return
    }

    Surface(
        modifier = Modifier
            .width(256.dp)
            .alpha(overlayOpacity),
        shape = RoundedCornerShape(22.dp),
        color = OverlayCardPurple,
        border = BorderStroke(1.2.dp, SubtleVioletOutline),
        shadowElevation = 14.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1D1A42),
                            DeepIndigoSurface
                        )
                    )
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Draggable Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.DragIndicator,
                    contentDescription = "Drag floating panel",
                    tint = NeonCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LoopShot AI",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (telemetry.currentLevel != null) {
                            "Level ${telemetry.currentLevel}"
                        } else {
                            "Level: Waiting"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onToggleMinimize,
                    modifier = Modifier.testTag("overlay_minimize_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandLess,
                        contentDescription = "Minimize panel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onCloseOverlay,
                    modifier = Modifier.testTag("overlay_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close overlay",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Live Status Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusAccent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (telemetry.isPaused) "Paused" else telemetry.status.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("overlay_status_text")
                    )
                }
            }

            // Compact Telemetry Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniMetricPill(
                    label = "Obj",
                    value = "${telemetry.completedObjectives}/${telemetry.totalObjectives.coerceAtLeast(0)}",
                    modifier = Modifier.weight(1f)
                )
                MiniMetricPill(
                    label = "Acts",
                    value = "${telemetry.actionsPerformed}",
                    modifier = Modifier.weight(1f)
                )
                MiniMetricPill(
                    label = "Conf",
                    value = "${(telemetry.confidence * 100).toInt()}%",
                    modifier = Modifier.weight(1f)
                )
            }

            // Action Summary
            Text(
                text = telemetry.lastActionSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // AI ON / AI OFF Primary Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAiOn,
                    enabled = !telemetry.isAiOn || telemetry.isPaused,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AiOnGreen,
                        contentColor = Color(0xFF031F0E),
                        disabledContainerColor = AiOnGreenContainer,
                        disabledContentColor = AiOnGreen.copy(alpha = 0.65f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("overlay_ai_on_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AI ON", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onAiOff,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.isAiOn) AiOffRed else AiOffRedContainer,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("overlay_ai_off_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AI OFF", fontWeight = FontWeight.Bold)
                }
            }

            // Pause / Resume Control
            OutlinedButton(
                onClick = onPauseResume,
                enabled = telemetry.isAiOn,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SubtleVioletOutline),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("overlay_pause_resume_button")
            ) {
                Icon(
                    imageVector = if (telemetry.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = null,
                    tint = if (telemetry.isPaused) AiOnGreen else AiPausedAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (telemetry.isPaused) "Resume Automation" else "Pause Automation",
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MiniMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF19173B),
        border = BorderStroke(1.dp, Color(0xFF2D2A59))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
