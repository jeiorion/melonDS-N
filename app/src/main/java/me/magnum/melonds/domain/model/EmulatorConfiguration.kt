package me.magnum.melonds.domain.model

import android.net.Uri

data class EmulatorConfiguration(
        val useCustomBios: Boolean,
        val showBootScreen: Boolean,
        val dsBios7Uri: Uri?,
        val dsBios9Uri: Uri?,
        val dsFirmwareUri: Uri?,
        val dsiBios7Uri: Uri?,
        val dsiBios9Uri: Uri?,
        val dsiFirmwareUri: Uri?,
        val dsiNandUri: Uri?,
        val internalDirectory: String,
        val fastForwardSpeedMultiplier: Float,
        val rewindEnabled: Boolean,
        val rewindPeriodSeconds: Int,
        val rewindWindowSeconds: Int,
        val useJit: Boolean,
        val syncRtcOnResume: Boolean,
        val consoleType: ConsoleType,
        val soundEnabled: Boolean,
        val audioInterpolation: AudioInterpolation,
        val audioBitrate: AudioBitrate,
        val volume: Int,
        val audioLatency: AudioLatency,
        val micSource: MicSource,
        val firmwareConfiguration: FirmwareConfiguration,
        val rendererConfiguration: RendererConfiguration,
        /**
         * Frameskip: [FRAME_SKIP_AUTO] skips frames only when emulation falls behind, 0 disables it, and 1-3 always skip
         * that many frames after each drawn frame. Only applies to the software renderer.
         */
        val frameSkip: Int = 0,
        /**
         * Maximum number of cycles the two DS CPUs run before being synchronized. [CPU_SYNC_ACCURATE] is the original
         * melonDS behaviour; higher values trade accuracy for speed.
         */
        val cpuSyncCycles: Int = CPU_SYNC_ACCURATE,
        /**
         * IPv4 address of a custom WFC server (for example, a self-hosted WiiLink WFC server reached through
         * ZeroTier). Empty to use the regular internet.
         */
        val customWfcServer: String = "",
) {
    companion object {
        const val FRAME_SKIP_AUTO = -1
        const val CPU_SYNC_ACCURATE = 64
    }
}
