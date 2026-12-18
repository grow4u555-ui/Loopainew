package com.example.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.automation.AutoPlayControllerHolder
import com.example.data.SettingsRepository
import com.example.model.SolverSettings
import com.example.ui.theme.AiOnGreen
import com.example.ui.theme.DeepIndigoSurface
import com.example.ui.theme.ElevatedSlateViolet
import com.example.ui.theme.LoopShotTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SubtleVioletOutline
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = SettingsRepository(applicationContext)
        val controller = AutoPlayControllerHolder.get(applicationContext)

        setContent {
            val settings by repo.settingsFlow.collectAsState(initial = SolverSettings())
            val scope = rememberCoroutineScope()

            LoopShotTheme {
                SettingsScreen(
                    settings = settings,
                    onBack = { finish() },
                    onConfidenceChange = { scope.launch { repo.updateConfidenceThreshold(it) } },
                    onAnimationDelayChange = { scope.launch { repo.updateAnimationWaitMs(it.toLong()) } },
                    onOverlayOpacityChange = { scope.launch { repo.updateOverlayOpacity(it) } },
                    onToggleRuleDiscovery = { scope.launch { repo.updateGeminiRuleDiscovery(it) } },
                    onToggleLowConfFallback = { scope.launch { repo.updateGeminiOnLowConfidence(it) } },
                    onResetLearnedRules = { controller.resetLearnedRules() },
                    onResetSettings = { scope.launch { repo.resetDefaults() } }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SolverSettings,
    onBack: () -> Unit,
    onConfidenceChange: (Float) -> Unit,
    onAnimationDelayChange: (Float) -> Unit,
    onOverlayOpacityChange: (Float) -> Unit,
    onToggleRuleDiscovery: (Boolean) -> Unit,
    onToggleLowConfFallback: (Boolean) -> Unit,
    onResetLearnedRules: () -> Unit,
    onResetSettings: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Solver & Overlay Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface),
                    border = BorderStroke(1.dp, SubtleVioletOutline),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Confidence & Timing", style = MaterialTheme.typography.titleMedium, color = NeonCyan)

                        Text(
                            "Safety Confidence Threshold: ${(settings.confidenceThreshold * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            "AI pauses instead of making uncertain moves below this score.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = settings.confidenceThreshold,
                            onValueChange = onConfidenceChange,
                            valueRange = 0.45f..0.95f,
                            modifier = Modifier.testTag("confidence_slider")
                        )

                        Text(
                            "Animation & Curtain Settle Delay: ${settings.animationWaitMs} ms",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Slider(
                            value = settings.animationWaitMs.toFloat(),
                            onValueChange = onAnimationDelayChange,
                            valueRange = 350f..1800f,
                            modifier = Modifier.testTag("animation_delay_slider")
                        )

                        Text(
                            "Floating Panel Opacity: ${(settings.overlayOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Slider(
                            value = settings.overlayOpacity,
                            onValueChange = onOverlayOpacityChange,
                            valueRange = 0.65f..1.0f,
                            modifier = Modifier.testTag("overlay_opacity_slider")
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = DeepIndigoSurface),
                    border = BorderStroke(1.dp, SubtleVioletOutline),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Gemini Vision Integration", style = MaterialTheme.typography.titleMedium, color = NeonCyan)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Rule & Curtain Sync", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Use Gemini Vision on level start and after red curtains open.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.useGeminiForRuleDiscovery,
                                onCheckedChange = onToggleRuleDiscovery,
                                modifier = Modifier.testTag("gemini_rules_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Low-Confidence AI Reasoning", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Consult Gemini when local search finds ambiguous or stalled moves.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.useGeminiOnLowConfidence,
                                onCheckedChange = onToggleLowConfFallback,
                                modifier = Modifier.testTag("gemini_fallback_switch")
                            )
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = ElevatedSlateViolet),
                    border = BorderStroke(1.dp, AiOnGreen.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Auto-stop safety",
                            tint = AiOnGreen
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Stop on Level Completion", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Always enforced. Automation stops automatically once a level victory screen is confirmed and never enters the next level.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onResetLearnedRules,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reset_learned_rules_button")
                    ) {
                        Text("Clear Learned Rules")
                    }
                    Button(
                        onClick = onResetSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reset_settings_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null)
                        Spacer(modifier = Modifier.padding(4.dp))
                        Text("Reset Defaults")
                    }
                }
            }
        }
    }
}
