package com.mocriative.intelligence.automation

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.RoutineAction
import com.mocriative.intelligence.core.Schedule
import com.mocriative.intelligence.ui.MainActivity
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Lembretes e rotinas. Mantém um único alarme, para o próximo evento, em vez de um serviço ativo:
 * não consome RAM nem bateria entre um lembrete e outro. Os métodos usam o banco e rodam fora da thread principal.
 */
class Reminders(private val app: MoApp) {
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val notifications = app.getSystemService(NotificationManager::class.java)

    val canNotify: Boolean
        get() = (Build.VERSION.SDK_INT < 33 ||
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            notifications.areNotificationsEnabled()

    /** Sem esta autorização, o Android 12 ou superior pode atrasar o lembrete alguns minutos. */
    val isExact: Boolean get() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun schedule() {
        val next = app.database.openReminders().filter(::isPending).minOfOrNull { it.whenAt!! }
        val intent = PendingIntent.getBroadcast(app, 0, intent(ReminderReceiver.ACTION_DUE), FLAGS)
        if (next == null) {
            alarms.cancel(intent)
            return
        }
        val at = maxOf(next, System.currentTimeMillis() + 500)
        if (isExact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun isPending(record: Record) = record.type == RecordType.ROUTINE || record.notifiedAt < record.whenAt!!

    /** Dispara o que venceu, inclusive o que passou com o aparelho desligado, e agenda o próximo. */
    fun runDue(now: Long = System.currentTimeMillis()) {
        val zone = ZoneId.systemDefault()
        for (record in app.database.openReminders()) {
            val at = record.whenAt!!
            if (at > now || !isPending(record)) continue
            if (record.type == RecordType.ROUTINE) {
                val next = Schedule.next(
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(at), zone), record.repeat,
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone),
                ).atZone(zone).toInstant().toEpochMilli()
                // Uma rotina sem repetição roda uma vez e é pausada.
                app.database.save(
                    if (next > now) record.copy(whenAt = next, notifiedAt = now) else record.copy(status = "Pausada", notifiedAt = now),
                )
            } else {
                app.database.save(record.copy(notifiedAt = now))
            }
            notify(record)
        }
        schedule()
    }

    private fun notify(record: Record) {
        if (!canNotify) {
            app.database.log("Lembrete não exibido: notificações desativadas")
            return
        }
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        val routine = record.type == RecordType.ROUTINE
        val action = if (routine) RoutineAction.of(record.group) else RoutineAction.REMINDER
        val text = if (action == RoutineAction.REMINDER) record.body else app.conversation.summary(action)
        val open = PendingIntent.getActivity(
            app, record.id.toInt(),
            Intent(app, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_MODULE, (if (routine) Module.ROUTINES else Module.PLANNING).name),
            FLAGS,
        )
        val builder = Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(app.getColor(R.color.mo_gold))
            .setContentTitle(record.title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
        if (!routine) {
            builder.addAction(button(R.string.reminder_done, ReminderReceiver.ACTION_DONE, record.id))
            builder.addAction(button(R.string.reminder_snooze, ReminderReceiver.ACTION_SNOOZE, record.id))
        }
        notifications.notify(record.id.toInt(), builder.build())
    }

    private fun button(label: Int, action: String, id: Long): Notification.Action {
        val pending = PendingIntent.getBroadcast(app, id.toInt(), intent(action).putExtra(ReminderReceiver.EXTRA_ID, id), FLAGS)
        return Notification.Action.Builder(null, app.getString(label), pending).build()
    }

    private fun intent(action: String) = Intent(app, ReminderReceiver::class.java).setAction(action)

    fun complete(id: Long) {
        app.database.record(id)?.let { app.database.save(it.copy(status = it.type.statuses.last())) }
        dismiss(id)
        schedule()
    }

    fun snooze(id: Long, minutes: Long = 10) {
        app.database.record(id)?.let { app.database.save(it.copy(whenAt = System.currentTimeMillis() + minutes * 60_000)) }
        dismiss(id)
        schedule()
    }

    fun dismiss(id: Long) = notifications.cancel(id.toInt())

    private companion object {
        const val CHANNEL = "lembretes"
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
