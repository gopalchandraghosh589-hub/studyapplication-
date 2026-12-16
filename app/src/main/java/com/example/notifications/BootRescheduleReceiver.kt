package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.example.data.model.TimetableSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dbId = context.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val snap = db.collection("users").document(uid)
                    .collection("timetable_slots")
                    .get()
                    .await()
                val slots = snap.toObjects(TimetableSlot::class.java)
                StudyReminderScheduler.syncSlotAlarms(context, slots)
            } catch (_: Exception) {
                // Ignore background boot errors safely
            } finally {
                pendingResult.finish()
            }
        }
    }
}
