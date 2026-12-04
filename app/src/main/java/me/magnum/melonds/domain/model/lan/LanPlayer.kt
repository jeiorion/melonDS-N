package me.magnum.melonds.domain.model.lan

/**
 * A player in a LAN multiplayer session. Instances are created from native code.
 */
data class LanPlayer(
    val id: Int,
    val name: String,
    private val statusValue: Int,
    val ping: Int,
    val address: String,
    val isLocalPlayer: Boolean,
) {
    enum class Status {
        NONE,
        CLIENT,
        HOST,
        CONNECTING,
        DISCONNECTED,
    }

    val status: Status get() = Status.entries.getOrElse(statusValue) { Status.NONE }
}
