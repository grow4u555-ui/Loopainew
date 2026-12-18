package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.AccessibilityAutomationService
import com.example.automation.AutoPlayControllerHolder
import com.example.model.AutomationTelemetry
import com.example.overlay.FloatingOverlayService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PermissionReadiness(
    val overlayGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val screenCaptureReady: Boolean = false,
    val notificationsGranted: Boolean = true,
    val overlayServiceRunning: Boolean = false
) {
    val allCoreReady: Boolean
        get() = overlayGranted && accessibilityEnabled && screenCaptureReady
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = AutoPlayControllerHolder.get(application)

    val telemetry: StateFlow<AutomationTelemetry> = controller.telemetry

    private val _readiness = MutableStateFlow(PermissionReadiness())
    val readiness: StateFlow<PermissionReadiness> = _readiness.asStateFlow()

    private val _isInspectingPhoto = MutableStateFlow(false)
    val isInspectingPhoto: StateFlow<Boolean> = _isInspectingPhoto.asStateFlow()

    init {
        refreshPermissions()
        viewModelScope.launch {
            combine(
                AccessibilityAutomationService.isConnected,
                controller.screenCaptureManager.isReady,
                FloatingOverlayService.isOverlayRunning
            ) { a11y, capture, overlayRunning ->
                Triple(a11y, capture, overlayRunning)
            }.collect { (a11y, capture, overlayRunning) ->
                val ctx = getApplication<Application>()
                _readiness.value = PermissionReadiness(
                    overlayGranted = Settings.canDrawOverlays(ctx),
                    accessibilityEnabled = a11y || AccessibilityAutomationService.isAccessibilityEnabled(ctx),
                    screenCaptureReady = capture,
                    notificationsGranted = hasNotificationPermission(ctx),
                    overlayServiceRunning = overlayRunning
                )
            }
        }
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        _readiness.value = PermissionReadiness(
            overlayGranted = Settings.canDrawOverlays(ctx),
            accessibilityEnabled = AccessibilityAutomationService.isAccessibilityEnabled(ctx),
            screenCaptureReady = controller.screenCaptureManager.isReady.value,
            notificationsGranted = hasNotificationPermission(ctx),
            overlayServiceRunning = FloatingOverlayService.isOverlayRunning.value
        )
    }

    fun onScreenCaptureGranted(resultCode: Int, data: Intent) {
        FloatingOverlayService.startWithProjection(getApplication(), resultCode, data)
        refreshPermissions()
    }

    fun turnAiOn() = controller.turnAiOn()

    fun turnAiOff() = controller.turnAiOff()

    fun pauseOrResume() {
        if (telemetry.value.isPaused) controller.resume() else controller.pause()
    }

    fun stopOverlayService() {
        FloatingOverlayService.stop(getApplication())
        refreshPermissions()
    }

    fun inspectScreenshot(uri: Uri) {
        viewModelScope.launch {
            _isInspectingPhoto.value = true
            try {
                val bitmap = decodeUriToBitmap(uri)
                if (bitmap != null) {
                    controller.inspectStaticScreenshot(bitmap)
                    bitmap.recycle()
                }
            } finally {
                _isInspectingPhoto.value = false
            }
        }
    }

    private suspend fun decodeUriToBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasNotificationPermission(ctx: Application): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
