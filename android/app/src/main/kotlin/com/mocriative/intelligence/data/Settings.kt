package com.mocriative.intelligence.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.mocriative.intelligence.core.BatterySample
import com.mocriative.intelligence.core.CrashState
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.StartHistory

/** Preferências locais. O código do servidor fica em [Vault]; conversas e registros, em [Database]. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("mo_settings", Context.MODE_PRIVATE)

    var mode: ProfileMode
        get() = prefs.getString(MODE, null)
            ?.let { saved -> ProfileMode.entries.firstOrNull { it.name == saved } }
            ?: ProfileMode.AUTO
        set(value) = prefs.edit().putString(MODE, value.name).apply()

    var crashes: CrashState
        get() = CrashState(prefs.getInt(CRASH_COUNT, 0), prefs.getLong(CRASH_AT, 0L))
        @SuppressLint("ApplySharedPref")
        set(value) {
            // Gravação síncrona: é chamada quando o processo está prestes a morrer.
            prefs.edit().putInt(CRASH_COUNT, value.count).putLong(CRASH_AT, value.lastAtMillis).commit()
        }

    var starts: StartHistory
        get() = StartHistory.decode(prefs.getString(STARTS, "").orEmpty())
        set(value) = prefs.edit().putString(STARTS, value.encode()).apply()

    var batteryStart: BatterySample?
        get() = if (prefs.contains(BATTERY_AT)) {
            BatterySample(prefs.getInt(BATTERY_PERCENT, 0), prefs.getLong(BATTERY_AT, 0L))
        } else {
            null
        }
        set(value) {
            val editor = prefs.edit()
            if (value == null) {
                editor.remove(BATTERY_AT).remove(BATTERY_PERCENT)
            } else {
                editor.putInt(BATTERY_PERCENT, value.percent).putLong(BATTERY_AT, value.atMillis)
            }
            editor.apply()
        }

    var serverUrl: String
        get() = prefs.getString(SERVER, "").orEmpty()
        set(value) = prefs.edit().putString(SERVER, value).apply()

    /** Envia à IA os resumos de agenda, finanças e empresa. Desligado até o usuário permitir. */
    var shareSummaries: Boolean
        get() = prefs.getBoolean(SHARE, false)
        set(value) = prefs.edit().putBoolean(SHARE, value).apply()

    /** Lê todas as respostas em voz alta; perguntas feitas por voz são sempre respondidas por voz. */
    var alwaysSpeak: Boolean
        get() = prefs.getBoolean(SPEAK, false)
        set(value) = prefs.edit().putBoolean(SPEAK, value).apply()

    var askedNotifications: Boolean
        get() = prefs.getBoolean(ASKED, false)
        set(value) = prefs.edit().putBoolean(ASKED, value).apply()

    var lockEnabled: Boolean
        get() = prefs.getBoolean(LOCK, false)
        set(value) = prefs.edit().putBoolean(LOCK, value).apply()

    /** Grava e relê um valor de teste; usado pelo autoteste. */
    fun selfCheck(): Boolean {
        val token = System.nanoTime()
        val written = prefs.edit().putLong(CHECK, token).commit()
        return written && prefs.getLong(CHECK, 0L) == token
    }

    private companion object {
        const val MODE = "profile_mode"
        const val CRASH_COUNT = "crash_count"
        const val CRASH_AT = "crash_at"
        const val STARTS = "cold_starts"
        const val BATTERY_PERCENT = "battery_percent"
        const val BATTERY_AT = "battery_at"
        const val SERVER = "server_url"
        const val SHARE = "share_summaries"
        const val SPEAK = "always_speak"
        const val LOCK = "lock"
        const val ASKED = "asked_notifications"
        const val CHECK = "self_check"
    }
}
