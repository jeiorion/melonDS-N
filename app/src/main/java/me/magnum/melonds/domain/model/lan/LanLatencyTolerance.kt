package me.magnum.melonds.domain.model.lan

import me.magnum.melonds.R

/**
 * How much network latency a LAN session tolerates. melonDS' LAN mode was designed for PCs on a stable network:
 * it waits [recvTimeoutMs] for each wireless frame and discards packets that wait in the queue for longer than
 * [staleThresholdMs]. Phones on Wi-Fi (power saving, jitter) and frames that take longer than 16ms easily exceed those
 * values, so the games see each other but never manage to connect. Higher values tolerate that, but the game stalls
 * for longer when a packet is lost. Each player chooses its own value; it does not need to match.
 */
enum class LanLatencyTolerance(val recvTimeoutMs: Int, val staleThresholdMs: Int, val textResource: Int) {
    // Same values as the desktop version of melonDS
    NORMAL(25, 16, R.string.lan_latency_tolerance_normal),
    HIGH(50, 40, R.string.lan_latency_tolerance_high),
    VERY_HIGH(100, 80, R.string.lan_latency_tolerance_very_high),
    ;

    companion object {
        val DEFAULT = HIGH
    }
}
