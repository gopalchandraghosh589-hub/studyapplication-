package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.model.TimetableSlot

class StudyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slotId = intent.getStringExtra(EXTRA_SLOT_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Scheduled Study Session"
        val subject = intent.getStringExtra(EXTRA_SUBJECT) ?: "StudyPulse"
        val duration = intent.getIntExtra(EXTRA_DURATION, 45)
        val dayOfWeek = intent.getIntExtra(EXTRA_DAY_OF_WEEK, 1)
        val hour = intent.getIntExtra(EXTRA_HOUR, 9)
        val minute = intent.getIntExtra(EXTRA_MINUTE, 0)

        StudyReminderScheduler.sendNotificationNow(
            context = context,
            notificationId = if (slotId.isNotBlank()) slotId.hashCode() else System.currentTimeMillis().toInt(),
            title = title,
            subject = subject,
            durationMinutes = duration
        )

        if (slotId.isNotBlank()) {
            StudyReminderScheduler.scheduleSlotAlarm(
                context = context,
                slot = TimetableSlot(
                    id = slotId,
                    title = title,
                    subject = subject,
                    dayOfWeek = dayOfWeek.toLong(),
                    hour = hour.toLong(),
                    minute = minute.toLong(),
                    durationMinutes = duration.toLong(),
                    reminderEnabled = true
                )
            )
        }
    }
}
