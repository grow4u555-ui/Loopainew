package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AccessibilityAutomationService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.i(TAG, "AccessibilityAutomationService connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen observation is driven cleanly via ScreenCaptureManager + GameObjectDetector.
    }

    override fun onInterrupt() {
        Log.w(TAG, "AccessibilityAutomationService interrupted.")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    suspend fun performTap(xPx: Float, yPx: Float, durationMs: Long = 55L): Boolean {
        val safeX = xPx.coerceAtLeast(1f)
        val safeY = yPx.coerceAtLeast(1f)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(30L, 250L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun performSwipe(
        startXPx: Float,
        startYPx: Float,
        endXPx: Float,
        endYPx: Float,
        durationMs: Long = 260L
    ): Boolean {
        val path = Path().apply {
            moveTo(startXPx.coerceAtLeast(1f), startYPx.coerceAtLeast(1f))
            lineTo(endXPx.coerceAtLeast(1f), endYPx.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(120L, 800L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { continuation ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) {
                            continuation.resume(true)
                        }
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        Log.w(TAG, "Gesture cancelled by system.")
                        if (continuation.isActive) {
                            continuation.resume(false)
                        }
                    }
                },
                null
            )
            if (!dispatched && continuation.isActive) {
                Log.e(TAG, "dispatchGesture returned false.")
                continuation.resume(false)
            }
        }

    companion object {
        private const val TAG = "LoopShotA11y"

        @Volatile
        var instance: AccessibilityAutomationService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isAccessibilityEnabled(context: Context): Boolean {
            if (_isConnected.value && instance != null) return true
            val expectedComponent = ComponentName(context, AccessibilityAutomationService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val componentName = ComponentName.unflattenFromString(splitter.next())
                if (componentName == expectedComponent) {
                    return true
                }
            }
            return false
        }
    }
}
