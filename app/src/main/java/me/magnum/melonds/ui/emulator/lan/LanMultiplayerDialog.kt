package me.magnum.melonds.ui.emulator.lan

import android.content.Context
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.magnum.melonds.MelonLan
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.lan.LanLatencyTolerance
import me.magnum.melonds.domain.model.lan.LanPlayer
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Dialogs to host, join and manage a LAN multiplayer session. The emulator is expected to be paused while these
 * dialogs are visible. [onClosed] is invoked once the user is done with the dialogs, so that emulation can resume.
 */
class LanMultiplayerDialog(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
    private val onClosed: () -> Unit,
) {
    private companion object {
        const val PREFERENCES_NAME = "lan_multiplayer"
        const val KEY_PLAYER_NAME = "player_name"
        const val KEY_HOST_ADDRESS = "host_address"
        const val KEY_NUM_PLAYERS = "num_players"
        const val KEY_LATENCY_TOLERANCE = "latency_tolerance"
        const val MAX_PLAYER_NAME_LENGTH = 31
    }

    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private var latencyTolerance: LanLatencyTolerance
        get() = preferences.getString(KEY_LATENCY_TOLERANCE, null)
            ?.let { name -> LanLatencyTolerance.entries.firstOrNull { it.name == name } }
            ?: LanLatencyTolerance.DEFAULT
        set(value) = preferences.edit { putString(KEY_LATENCY_TOLERANCE, value.name) }

    fun show() {
        if (MelonLan.isSessionActive()) {
            showSessionDialog()
        } else {
            showSetupDialog()
        }
    }

    private fun showSetupDialog() {
        val padding = dp(20)
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, dp(8), padding, 0)
        }

        val nameInput = EditText(context).apply {
            hint = context.getString(R.string.lan_player_name)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
            setText(preferences.getString(KEY_PLAYER_NAME, null) ?: Build.MODEL.take(MAX_PLAYER_NAME_LENGTH))
        }

        val hostAddressInput = EditText(context).apply {
            hint = context.getString(R.string.lan_host_address)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setText(preferences.getString(KEY_HOST_ADDRESS, ""))
        }

        val numPlayersPicker = NumberPicker(context).apply {
            minValue = MelonLan.MIN_PLAYERS
            maxValue = MelonLan.MAX_PLAYERS
            value = preferences.getInt(KEY_NUM_PLAYERS, MelonLan.MIN_PLAYERS).coerceIn(MelonLan.MIN_PLAYERS, MelonLan.MAX_PLAYERS)
            wrapSelectorWheel = false
        }

        layout.addView(label(R.string.lan_player_name))
        layout.addView(nameInput)
        layout.addView(label(R.string.lan_join_section))
        layout.addView(hostAddressInput)
        layout.addView(label(R.string.lan_host_num_players))
        layout.addView(numPlayersPicker, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(label(R.string.lan_latency_tolerance))
        val toleranceGroup = latencyToleranceSelector()
        layout.addView(toleranceGroup)
        layout.addView(TextView(context).apply {
            text = context.getString(R.string.lan_setup_info, localAddresses().ifEmpty { listOf("-") }.joinToString(", "))
            setPadding(0, dp(12), 0, 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })

        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.lan_multiplayer)
            .setView(ScrollView(context).apply { addView(layout) })
            .setPositiveButton(R.string.lan_host_game, null)
            .setNeutralButton(R.string.lan_join_game, null)
            .setNegativeButton(R.string.cancel) { dialog, _ -> dialog.cancel() }
            .setOnCancelListener { onClosed() }
            .show()

        fun readPlayerName(): String? {
            val name = nameInput.text.toString().trim().take(MAX_PLAYER_NAME_LENGTH)
            if (name.isEmpty()) {
                nameInput.error = context.getString(R.string.lan_error_empty_player_name)
                return null
            }
            return name
        }

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = readPlayerName() ?: return@setOnClickListener
            val numPlayers = numPlayersPicker.value
            preferences.edit {
                putString(KEY_PLAYER_NAME, name)
                putInt(KEY_NUM_PLAYERS, numPlayers)
            }
            val tolerance = selectedTolerance(toleranceGroup)
            latencyTolerance = tolerance
            dialog.dismiss()
            runConnection(R.string.lan_starting_host) {
                MelonLan.startHost(name, numPlayers, tolerance)
            }
        }

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val name = readPlayerName() ?: return@setOnClickListener
            val hostAddress = hostAddressInput.text.toString().trim()
            if (hostAddress.isEmpty()) {
                hostAddressInput.error = context.getString(R.string.lan_error_empty_host_address)
                return@setOnClickListener
            }
            preferences.edit {
                putString(KEY_PLAYER_NAME, name)
                putString(KEY_HOST_ADDRESS, hostAddress)
            }
            val tolerance = selectedTolerance(toleranceGroup)
            latencyTolerance = tolerance
            dialog.dismiss()
            runConnection(R.string.lan_connecting, hostAddress) {
                MelonLan.startClient(name, hostAddress, tolerance)
            }
        }
    }

    private fun runConnection(messageRes: Int, hostAddress: String? = null, action: () -> Boolean) {
        val progressDialog = AlertDialog.Builder(context)
            .setTitle(R.string.lan_multiplayer)
            .setMessage(messageRes)
            .setCancelable(false)
            .show()

        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) { action() }
            progressDialog.dismiss()
            if (success) {
                showSessionDialog()
            } else {
                val message = if (hostAddress != null) {
                    context.getString(R.string.lan_error_connect, hostAddress)
                } else {
                    context.getString(R.string.lan_error_host)
                }
                AlertDialog.Builder(context)
                    .setTitle(R.string.lan_multiplayer)
                    .setMessage(message)
                    .setPositiveButton(R.string.ok) { _, _ -> showSetupDialog() }
                    .setOnCancelListener { onClosed() }
                    .show()
            }
        }
    }

    private fun showSessionDialog() {
        val padding = dp(20)
        val playersView = TextView(context).apply {
            setPadding(padding, dp(8), padding, 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }

        var refreshJob: Job? = null
        val title = if (MelonLan.isHost()) R.string.lan_session_host else R.string.lan_session_client

        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(ScrollView(context).apply { addView(playersView) })
            .setPositiveButton(R.string.close) { dialog, _ -> dialog.cancel() }
            .setNegativeButton(R.string.lan_leave_session, null)
            .setNeutralButton(R.string.lan_latency_tolerance_short, null)
            .setOnCancelListener { onClosed() }
            .setOnDismissListener { refreshJob?.cancel() }
            .show()

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            showToleranceDialog()
        }

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
            AlertDialog.Builder(context)
                .setMessage(R.string.lan_leave_session_confirm)
                .setPositiveButton(R.string.yes) { _, _ ->
                    dialog.dismiss()
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) { MelonLan.endSession() }
                        onClosed()
                    }
                }
                .setNegativeButton(R.string.no, null)
                .show()
        }

        val localAddresses = localAddresses().ifEmpty { listOf("-") }.joinToString(", ")
        refreshJob = coroutineScope.launch {
            while (isActive) {
                val (players, maxPlayers) = withContext(Dispatchers.IO) {
                    MelonLan.getPlayers() to MelonLan.getMaxPlayers()
                }
                if (!MelonLan.isSessionActive()) {
                    playersView.text = context.getString(R.string.lan_session_ended)
                } else {
                    playersView.text = buildString {
                        appendLine(context.getString(R.string.lan_players_count, players.count { it.status != LanPlayer.Status.DISCONNECTED }, maxPlayers))
                        appendLine()
                        players.sortedBy { it.id }.forEach { appendLine(describePlayer(it)) }
                        appendLine()
                        appendLine(context.getString(R.string.lan_current_latency_tolerance, context.getString(latencyTolerance.textResource)))
                        appendLine(context.getString(R.string.lan_ping_hint))
                        appendLine()
                        append(context.getString(R.string.lan_your_addresses, localAddresses))
                    }
                }
                delay(1000)
            }
        }
    }

    private fun showToleranceDialog() {
        val options = LanLatencyTolerance.entries
        val labels = options.map { context.getString(it.textResource) }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(R.string.lan_latency_tolerance)
            .setSingleChoiceItems(labels, options.indexOf(latencyTolerance)) { dialog, which ->
                val tolerance = options[which]
                latencyTolerance = tolerance
                coroutineScope.launch(Dispatchers.IO) { MelonLan.setLatencyTolerance(tolerance) }
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun latencyToleranceSelector(): RadioGroup {
        val current = latencyTolerance
        return RadioGroup(context).apply {
            orientation = RadioGroup.VERTICAL
            LanLatencyTolerance.entries.forEachIndexed { index, tolerance ->
                addView(RadioButton(context).apply {
                    id = index + 1
                    setText(tolerance.textResource)
                    isChecked = tolerance == current
                })
            }
        }
    }

    private fun selectedTolerance(group: RadioGroup): LanLatencyTolerance {
        return LanLatencyTolerance.entries.getOrNull(group.checkedRadioButtonId - 1) ?: LanLatencyTolerance.DEFAULT
    }

    private fun describePlayer(player: LanPlayer): String {
        val status = when (player.status) {
            LanPlayer.Status.HOST -> context.getString(R.string.lan_status_host)
            LanPlayer.Status.CLIENT -> context.getString(R.string.lan_status_client)
            LanPlayer.Status.CONNECTING -> context.getString(R.string.lan_status_connecting)
            LanPlayer.Status.DISCONNECTED -> context.getString(R.string.lan_status_disconnected)
            LanPlayer.Status.NONE -> "-"
        }
        val details = if (player.isLocalPlayer) {
            context.getString(R.string.lan_player_you)
        } else {
            "${player.ping} ms · ${player.address}"
        }
        return "${player.id + 1}. ${player.name} — $status — $details"
    }

    private fun label(textRes: Int): TextView {
        return TextView(context).apply {
            setText(textRes)
            setPadding(0, dp(12), 0, 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
    }

    /**
     * IPv4 addresses of this device (including VPN interfaces such as ZeroTier), so the host can tell them to others.
     */
    private fun localAddresses(): List<String> {
        return try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { networkInterface ->
                    networkInterface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .map { "${it.hostAddress} (${networkInterface.name})" }
                }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()
    }
}
