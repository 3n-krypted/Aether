package dev.aether.feature.widgets.provider

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WidgetLiveSnapshot(
    val isRunning: Boolean = false,
    val isPausedScreenOff: Boolean = false,
    val isPausedBatterySaver: Boolean = false,
    val isStartRestricted: Boolean = false,
    val lastRestrictedReason: String? = null,
    val secondWidgetCount: Int = 0,
    val vitalWidgetCount: Int = 0
)

object WidgetLiveState {
    private val _state = MutableStateFlow(WidgetLiveSnapshot())
    val state: StateFlow<WidgetLiveSnapshot> = _state.asStateFlow()

    val current: WidgetLiveSnapshot
        get() = _state.value

    fun update(transform: (WidgetLiveSnapshot) -> WidgetLiveSnapshot) {
        _state.value = transform(_state.value)
    }

    fun markRunning(running: Boolean) {
        update {
            if (running) {
                it.copy(
                    isRunning = true,
                    isStartRestricted = false,
                    lastRestrictedReason = null
                )
            } else {
                it.copy(
                    isRunning = false,
                    isPausedScreenOff = false,
                    isPausedBatterySaver = false,
                    secondWidgetCount = 0,
                    vitalWidgetCount = 0
                )
            }
        }
    }

    fun markPaused(screenOff: Boolean, batterySaver: Boolean) {
        update {
            it.copy(
                isPausedScreenOff = screenOff,
                isPausedBatterySaver = batterySaver
            )
        }
    }

    fun markCounts(secondCount: Int, vitalCount: Int) {
        update {
            it.copy(
                secondWidgetCount = secondCount,
                vitalWidgetCount = vitalCount
            )
        }
    }

    fun markStartRestricted(reason: String) {
        update {
            it.copy(
                isRunning = false,
                isStartRestricted = true,
                lastRestrictedReason = reason.trim().ifEmpty { "Foreground service start restricted by OS" }
            )
        }
    }
}
