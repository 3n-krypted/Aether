package dev.aether.core.shizuku

sealed interface ShizukuState {
    data object Unavailable : ShizukuState
    data object Unauthorized : ShizukuState
    data object Connecting : ShizukuState
    data class Connected(val uid: Int) : ShizukuState {
        val uidLabel: String
            get() = when (uid) {
                0 -> "0 (Root)"
                2000 -> "2000 (ADB)"
                else -> uid.toString()
            }
    }
}

data class SelfSetupReport(
    val batteryWhitelistOk: Boolean,
    val appOpsOk: Boolean,
    val detail: String
)
