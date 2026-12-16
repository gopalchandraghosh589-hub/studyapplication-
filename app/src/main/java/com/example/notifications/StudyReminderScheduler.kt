package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.TimetableSlot
import java.util.Calendar

private const val TAG = "StudyReminderScheduler"
const val EXTRA_SLOT_ID = "extra_slot_id"
const val EXTRA_TITLE = "extra_title"
const val EXTRA_SUBJECT = "extra_subject"
const val EXTRA_DURATION = "extra_duration"
const val EXTRA_DAY_OF_WEEK = "extra_day_of_week"
const val EXTRA_HOUR = "extra_hour"
const val EXTRA_MINUTE = "extra_minute"

object StudyReminderScheduler {

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelId = context.getString(R.string.notification_channel_id)
            val name = context.getString(R.string.notification_channel_name)
            val desc = context.getString(R.string.notification_channel_desc)
            val channel = NotificationChannel(
                channelId,
                name,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = desc
                enableVibration(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun syncSlotAlarms(context: Context, slots: List<TimetableSlot>) {
        ensureNotificationChannel(context)
        slots.forEach { slot ->
            if (slot.reminderEnabled) {
                scheduleSlotAlarm(context, slot)
            } else {
                cancelSlotAlarm(context, slot.id)
            }
        }
    }

    fun scheduleSlotAlarm(context: Context, slot: TimetableSlot) {
        if (slot.id.isBlank()) return
        ensureNotificationChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val triggerAtMillis = computeNextWeeklyTriggerMillis(
            dayOfWeekIso = slot.dayOfWeek.toInt(),
            hour = slot.hour.toInt(),
            minute = slot.minute.toInt()
        )

        val pendingIntent = buildPendingIntent(context, slot)
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm permission denied; falling back to inexact alarm", e)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelSlotAlarm(context: Context, slotId: String) {
        if (slotId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, StudyReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            slotId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    fun sendNotificationNow(
        context: Context,
        notificationId: Int,
        title: String,
        subject: String,
        durationMinutes: Int
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) {
            return false
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = context.getString(R.string.notification_channel_id)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$subject: $title")
            .setContentText("Scheduled $durationMinutes-minute study session is starting now.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing POST_NOTIFICATIONS permission", e)
            false
        }
    }

    private fun buildPendingIntent(context: Context, slot: TimetableSlot): PendingIntent {
        val intent = Intent(context, StudyReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT_ID, slot.id)
            putExtra(EXTRA_TITLE, slot.title)
            putExtra(EXTRA_SUBJECT, slot.subject)
            putExtra(EXTRA_DURATION, slot.durationMinutes.toInt())
            putExtra(EXTRA_DAY_OF_WEEK, slot.dayOfWeek.toInt())
            putExtra(EXTRA_HOUR, slot.hour.toInt())
            putExtra(EXTRA_MINUTE, slot.minute.toInt())
        }
        return PendingIntent.getBroadcast(
            context,
            slot.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun computeNextWeeklyTriggerMillis(dayOfWeekIso: Int, hour: Int, minute: Int): Long {
        // ISO 1=Monday..7=Sunday -> Calendar.MONDAY=2..Calendar.SUNDAY=1
        val targetCalendarDay = when (dayOfWeekIso.coerceIn(1, 7)) {
            1 -> Calendar.MONDAY
            2 -> Calendar.TUESDAY
            3 -> Calendar.WEDNESDAY
            4 -> Calendar.THURSDAY
            5 -> Calendar.FRIDAY
            6 -> Calendar.SATURDAY
            else -> Calendar.SUNDAY
        }
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, targetCalendarDay)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (next.timeInMillis <= now.timeInMillis + 1000L) {
            next.add(Calendar.WEEK_OF_YEAR, 1)
        }
        return next.timeInMillis
    }
}
