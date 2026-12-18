package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.SolverSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.solverDataStore: DataStore<Preferences> by preferencesDataStore(name = "loopshot_solver_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CONFIDENCE_THRESHOLD = floatPreferencesKey("confidence_threshold")
        val ANIMATION_WAIT_MS = longPreferencesKey("animation_wait_ms")
        val GEMINI_RULE_DISCOVERY = booleanPreferencesKey("gemini_rule_discovery")
        val GEMINI_LOW_CONFIDENCE = booleanPreferencesKey("gemini_low_confidence")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val MAX_RETRIES = intPreferencesKey("max_retries")
    }

    val settingsFlow: Flow<SolverSettings> = context.solverDataStore.data.map { prefs ->
        SolverSettings(
            confidenceThreshold = (prefs[Keys.CONFIDENCE_THRESHOLD] ?: 0.68f).coerceIn(0.45f, 0.95f),
            animationWaitMs = (prefs[Keys.ANIMATION_WAIT_MS] ?: 700L).coerceIn(350L, 1800L),
            useGeminiForRuleDiscovery = prefs[Keys.GEMINI_RULE_DISCOVERY] ?: true,
            useGeminiOnLowConfidence = prefs[Keys.GEMINI_LOW_CONFIDENCE] ?: true,
            autoStopOnLevelComplete = true, // Mandatory safety invariant
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.94f).coerceIn(0.65f, 1.0f),
            maxConsecutiveRetries = (prefs[Keys.MAX_RETRIES] ?: 3).coerceIn(1, 5)
        )
    }

    suspend fun updateConfidenceThreshold(value: Float) {
        context.solverDataStore.edit { it[Keys.CONFIDENCE_THRESHOLD] = value.coerceIn(0.45f, 0.95f) }
    }

    suspend fun updateAnimationWaitMs(value: Long) {
        context.solverDataStore.edit { it[Keys.ANIMATION_WAIT_MS] = value.coerceIn(350L, 1800L) }
    }

    suspend fun updateGeminiRuleDiscovery(enabled: Boolean) {
        context.solverDataStore.edit { it[Keys.GEMINI_RULE_DISCOVERY] = enabled }
    }

    suspend fun updateGeminiOnLowConfidence(enabled: Boolean) {
        context.solverDataStore.edit { it[Keys.GEMINI_LOW_CONFIDENCE] = enabled }
    }

    suspend fun updateOverlayOpacity(value: Float) {
        context.solverDataStore.edit { it[Keys.OVERLAY_OPACITY] = value.coerceIn(0.65f, 1.0f) }
    }

    suspend fun resetDefaults() {
        context.solverDataStore.edit { it.clear() }
    }
}
