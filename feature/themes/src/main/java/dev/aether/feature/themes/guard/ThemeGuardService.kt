package dev.aether.feature.themes.guard

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

class ThemeGuardService : AccessibilityService() {

    private val receiverRegistered = AtomicBoolean(false)

    private val revertInterceptReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            if (action == ACTION_CHECK_TIME_UP) {
                if (isOrderedBroadcast) {
                    runCatching { abortBroadcast() }
                }
                Log.i(TAG, "Intercepted and aborted $action (ordered=$isOrderedBroadcast)")
                ThemeGuardState.recordBlocked(applicationContext, action)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        registerGuardReceiver()
        ThemeGuardState.setServiceConnected(applicationContext, true)
        Log.i(TAG, "Aether Theme Guard connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: service only keeps the anti-revert receiver alive.
    }

    override fun onInterrupt() {
        // Intentionally no-op.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        unregisterGuardReceiver()
        ThemeGuardState.setServiceConnected(applicationContext, false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        unregisterGuardReceiver()
        ThemeGuardState.setServiceConnected(applicationContext, false)
        super.onDestroy()
    }

    private fun registerGuardReceiver() {
        if (!receiverRegistered.compareAndSet(false, true)) return
        val filter = IntentFilter().apply {
            priority = IntentFilter.SYSTEM_HIGH_PRIORITY - 1
            addAction(ACTION_CHECK_TIME_UP)
        }
        runCatching {
            ContextCompat.registerReceiver(
                applicationContext,
                revertInterceptReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure { err ->
            receiverRegistered.set(false)
            Log.e(TAG, "Failed to register CHECK_TIME_UP interceptor", err)
        }
    }

    private fun unregisterGuardReceiver() {
        if (!receiverRegistered.compareAndSet(true, false)) return
        runCatching {
            applicationContext.unregisterReceiver(revertInterceptReceiver)
        }
    }

    companion object {
        private const val TAG = "AetherThemeGuard"
        const val ACTION_CHECK_TIME_UP = "miui.intent.action.CHECK_TIME_UP"
    }
}
