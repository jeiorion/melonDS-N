package me.magnum.melonds

import me.magnum.melonds.domain.model.lan.LanLatencyTolerance
import me.magnum.melonds.domain.model.lan.LanPlayer

/**
 * LAN multiplayer (emulated local wireless over the network). Compatible with the LAN mode of the desktop version of
 * melonDS (UDP port 7064). All blocking functions must be called outside of the main thread.
 */
object MelonLan {
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 16

    /**
     * Starts hosting a session. Blocks until the emulator thread processes the request.
     */
    fun startHost(playerName: String, numPlayers: Int, tolerance: LanLatencyTolerance): Boolean {
        return startHost(playerName, numPlayers, tolerance.recvTimeoutMs, tolerance.staleThresholdMs)
    }

    /**
     * Connects to the host at [hostAddress] (IP or hostname). Blocks for up to 5 seconds.
     */
    fun startClient(playerName: String, hostAddress: String, tolerance: LanLatencyTolerance): Boolean {
        return startClient(playerName, hostAddress, tolerance.recvTimeoutMs, tolerance.staleThresholdMs)
    }

    /**
     * Changes the latency tolerance of the current session. Blocks until the emulator thread processes the request.
     */
    fun setLatencyTolerance(tolerance: LanLatencyTolerance) {
        setTimings(tolerance.recvTimeoutMs, tolerance.staleThresholdMs)
    }

    private external fun startHost(playerName: String, numPlayers: Int, recvTimeoutMs: Int, staleThresholdMs: Int): Boolean

    private external fun startClient(playerName: String, hostAddress: String, recvTimeoutMs: Int, staleThresholdMs: Int): Boolean

    private external fun setTimings(recvTimeoutMs: Int, staleThresholdMs: Int)

    external fun endSession()

    /**
     * Non-blocking. Safe to call from the main thread.
     */
    external fun isSessionActive(): Boolean

    /**
     * Non-blocking. Safe to call from the main thread.
     */
    external fun isHost(): Boolean

    external fun getMaxPlayers(): Int

    external fun getPlayers(): Array<LanPlayer>
}
