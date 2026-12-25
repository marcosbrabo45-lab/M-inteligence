package com.mocriative.intelligence.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mocriative.intelligence.MoApp

/** Recebe o alarme, os botões da notificação e os avisos do sistema que invalidam alarmes. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MoApp
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val pending = goAsync()
        app.background.execute {
            try {
                when (intent.action) {
                    ACTION_DONE -> app.reminders.complete(id)
                    ACTION_SNOOZE -> app.reminders.snooze(id)
                    else -> app.reminders.runDue()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DUE = "com.mocriative.intelligence.DUE"
        const val ACTION_DONE = "com.mocriative.intelligence.DONE"
        const val ACTION_SNOOZE = "com.mocriative.intelligence.SNOOZE"
        const val EXTRA_ID = "id"
    }
}
