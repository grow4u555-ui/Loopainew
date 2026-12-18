package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiStatus
import com.example.model.AutomationTelemetry
import com.example.ui.PermissionReadiness
import com.example.ui.theme.AbyssalMidnight
import com.example.ui.theme.AiAnalyzingBlue
import com.example.ui.theme.AiCompletedEmerald
import com.example.ui.theme.AiOffRed
import com.example.ui.theme.AiOnGreen
import com.example.ui.theme.AiPausedAmber
import com.example.ui.theme.DeepIndigoSurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedSlateViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SubtleVioletOutline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboardScreen(
    telemetry: AutomationTelemetry,
    readiness: PermissionReadiness,
    isInspectingPhoto: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onLaunchFloatingPanel: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onAiOn: () -> Unit,
    onAiOff: () -> Unit,
    onPauseResume: () -> Unit,
    onStopOverlay: () -> Unit,
    onInspectScreenshotClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = AbyssalMidnight,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("LoopShot AI", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("dashboard_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Open Solver Settings",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AbyssalMidnight,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Status Banner
                item {
                    HeroTelemetryCard(
                        telemetry = telemetry,
                        readiness = readiness,
                        onLaunchFloatingPanel = onLaunchFloatingPanel,
                        onStopOverlay = onStopOverlay,
                        onAiOn = onAiOn,
                        onAiOff = onAiOff,
                        onPauseResume = onPauseResume
                    )
                }

                // System Permissions & Readiness Checklist
                item {
                    PermissionsCard(
                        readiness = readiness,
                        onRequestOverlayPermission = onRequestOverlayPermission,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onLaunchFloatingPanel = onLaunchFloatingPanel,
                        onRequestNotificationPermission = onRequestNotificationPermission
                    )
                }

                // Screenshot Vision Tester (Photo Picker -> Local CV + Gemini Vision)
                item {
                    VisionInspectorCard(
                        telemetry = telemetry,
                        isInspecting = isInspectingPhoto,
                        onInspectScreenshotClick = onInspectScreenshotClick
                    )
                }

                // Learned Mechanics & Live Board State
                item {
                    LearnedMechanicsCard(telemetry = telemetry)
                }

                // Recent Execution Logs
                item {
                    Text(
                        text = "Automation Activity Log",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                }

                if (telemetry.recentLogs.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface),
                            border = BorderStroke(1.dp, SubtleVioletOutline),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = "No actions recorded yet. Launch the floating AI panel, open a Loop Shot level, and press AI ON.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(telemetry.recentLogs.take(12), key = { it.id }) { log ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = DeepIndigoSurface,
                            border = BorderStroke(
                                1.dp,
                                if (log.isSuccess) SubtleVioletOutline else AiOffRed.copy(alpha = 0.5f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (log.isSuccess) AiOnGreen else AiOffRed)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.stepTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                    Text(
                                        text = log.detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun HeroTelemetryCard(
    telemetry: AutomationTelemetry,
    readiness: PermissionReadiness,
    onLaunchFloatingPanel: () -> Unit,
    onStopOverlay: () -> Unit,
    onAiOn: () -> Unit,
    onAiOff: () -> Unit,
    onPauseResume: () -> Unit
) {
    val accent = when {
        telemetry.status == AiStatus.LEVEL_COMPLETED -> AiCompletedEmerald
        telemetry.isPaused -> AiPausedAmber
        telemetry.status == AiStatus.RECOVERING_ERROR -> AiOffRed
        telemetry.isAiOn -> AiOnGreen
        else -> ElectricViolet
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface)
    ) {
        Box {
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner_1797598935523),
                contentDescription = "LoopShot AI Tactical Grid",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(24.dp)),
                alpha = 0.34f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xCC0E0C24),
                                Color(0xEE13122B)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (telemetry.isPaused) "Paused" else telemetry.status.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.testTag("dashboard_status_badge")
                            )
                        }
                    }

                    Text(
                        text = if (telemetry.currentLevel != null) "Level ${telemetry.currentLevel}" else "Level --",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                }

                Text(
                    text = telemetry.lastActionSummary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (telemetry.lastErrorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AiOffRed.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, AiOffRed.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = telemetry.lastErrorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFD6D6),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatTile(
                        label = "Objectives",
                        value = "${telemetry.completedObjectives}/${telemetry.totalObjectives}",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Actions",
                        value = "${telemetry.actionsPerformed}",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Confidence",
                        value = "${(telemetry.confidence * 100).toInt()}%",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Curtains",
                        value = "${telemetry.coveredCurtainsRemaining}",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Floating Panel Launch / Stop CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = if (readiness.overlayServiceRunning) onStopOverlay else onLaunchFloatingPanel,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (readiness.overlayServiceRunning) ElevatedSlateViolet else ElectricViolet
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("launch_floating_panel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (readiness.overlayServiceRunning) "Close Floating Panel" else "Launch Floating AI Panel",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Direct AI ON / Pause / OFF Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAiOn,
                        enabled = !telemetry.isAiOn || telemetry.isPaused,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AiOnGreen,
                            contentColor = Color(0xFF042411)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_ai_on_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("AI ON", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onPauseResume,
                        enabled = telemetry.isAiOn,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_pause_button")
                    ) {
                        Icon(
                            imageVector = if (telemetry.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (telemetry.isPaused) "Resume" else "Pause")
                    }

                    Button(
                        onClick = onAiOff,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AiOffRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_ai_off_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("AI OFF", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xCC1B193D),
        border = BorderStroke(1.dp, SubtleVioletOutline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}

@Composable
private fun PermissionsCard(
    readiness: PermissionReadiness,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onLaunchFloatingPanel: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface),
        border = BorderStroke(1.dp, SubtleVioletOutline),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "System Permissions & Automation Setup",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
            PermissionRow(
                icon = Icons.Filled.Layers,
                title = "Floating Overlay Permission",
                subtitle = "Keeps the AI control panel above Loop Shot.",
                granted = readiness.overlayGranted,
                actionLabel = if (readiness.overlayGranted) "Ready" else "Grant",
                testTag = "permission_overlay_button",
                onClick = onRequestOverlayPermission
            )
            PermissionRow(
                icon = Icons.Filled.AccessibilityNew,
                title = "Accessibility Gesture Engine",
                subtitle = "Performs taps & swipes strictly while AI is ON.",
                granted = readiness.accessibilityEnabled,
                actionLabel = if (readiness.accessibilityEnabled) "Active" else "Enable",
                testTag = "permission_accessibility_button",
                onClick = onOpenAccessibilitySettings
            )
            PermissionRow(
                icon = Icons.Filled.ScreenShare,
                title = "Screen Capture (MediaProjection)",
                subtitle = "Captures live Loop Shot frames for local CV & Gemini.",
                granted = readiness.screenCaptureReady,
                actionLabel = if (readiness.screenCaptureReady) "Ready" else "Allow",
                testTag = "permission_capture_button",
                onClick = onLaunchFloatingPanel
            )
            if (!readiness.notificationsGranted) {
                PermissionRow(
                    icon = Icons.Filled.Notifications,
                    title = "Foreground Service Notification",
                    subtitle = "Displays active automation & emergency stop control.",
                    granted = false,
                    actionLabel = "Allow",
                    testTag = "permission_notifications_button",
                    onClick = onRequestNotificationPermission
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ElevatedSlateViolet,
        border = BorderStroke(1.dp, if (granted) AiOnGreen.copy(alpha = 0.4f) else SubtleVioletOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) AiOnGreen else AiAnalyzingBlue
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (granted) AiOnGreen else NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun VisionInspectorCard(
    telemetry: AutomationTelemetry,
    isInspecting: Boolean,
    onInspectScreenshotClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface),
        border = BorderStroke(1.dp, SubtleVioletOutline),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Screenshot Vision Diagnostic",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan
                )
                if (isInspecting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            Text(
                text = "Test the local HSV/symbol detector + Gemini Vision analyzer on any Loop Shot screenshot via the zero-permission Photo Picker.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isInspecting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            telemetry.latestState?.let { state ->
                Text(
                    text = "Last Board Scan: ${state.frameSummary}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
            Button(
                onClick = onInspectScreenshotClick,
                enabled = !isInspecting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("inspect_screenshot_button")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Analyze Loop Shot Screenshot")
            }
        }
    }
}

@Composable
private fun LearnedMechanicsCard(telemetry: AutomationTelemetry) {
    val rules = telemetry.learnedRules
    Card(
        colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface),
        border = BorderStroke(1.dp, SubtleVioletOutline),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Learned Game Mechanics & Curtain Protocol",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
            Text(
                text = "Observations: ${rules.confirmedObservations} confirmed | ${rules.verifiedColorMatches} color matches | ${rules.rejectedAttempts} rejected",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            rules.mechanicNotes.forEach { note ->
                Text(
                    text = "• $note",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }
        }
    }
}
