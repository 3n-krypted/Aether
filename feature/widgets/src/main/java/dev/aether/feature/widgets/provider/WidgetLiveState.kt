package dev.aether.feature.widgets.provider

import dev.aether.feature.widgets.engine.HomeSignalSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WidgetLiveSnapshot(
    val isRunning: Boolean = false,
    val isPausedScreenOff: Boolean = false,
    val isPausedBatterySaver: Boolean = false,
    val isPausedInApp: Boolean = false,
    val signalSource: HomeSignalSource = HomeSignalSource.NONE,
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
                    isPausedInApp = false,
                    secondWidgetCount = 0,
                    vitalWidgetCount = 0
                )
            }
        }
    }

    fun markPaused(
        screenOff: Boolean,
        batterySaver: Boolean,
        inApp: Boolean = _state.value.isPausedInApp
    ) {
        update {
            it.copy(
                isPausedScreenOff = screenOff,
                isPausedBatterySaver = batterySaver,
                isPausedInApp = inApp
            )
        }
    }

    fun markHomeState(pausedInApp: Boolean, signalSource: HomeSignalSource) {
        update {
            it.copy(
                isPausedInApp = pausedInApp,
                signalSource = signalSource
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
