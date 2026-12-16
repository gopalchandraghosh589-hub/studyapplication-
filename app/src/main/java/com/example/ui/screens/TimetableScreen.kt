package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.UiState
import com.example.data.model.TimetableSlot
import com.example.notifications.StudyReminderScheduler
import com.example.ui.AiActionState
import java.util.Calendar
import java.util.Locale

private val DAY_LABELS = listOf(
    1L to "Mon",
    2L to "Tue",
    3L to "Wed",
    4L to "Thu",
    5L to "Fri",
    6L to "Sat",
    7L to "Sun"
)

@Composable
fun TimetableScreen(
    timetableState: UiState<List<TimetableSlot>>,
    timetableGenState: AiActionState<List<TimetableSlot>>,
    onSaveSlot: (TimetableSlot) -> Unit,
    onGenerateAiTimetable: (subjects: String, window: String, dailyMinutes: Int) -> Unit,
    onResetGenState: () -> Unit,
    onToggleComplete: (TimetableSlot) -> Unit,
    onToggleReminder: (TimetableSlot) -> Unit,
    onDeleteSlot: (String) -> Unit
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(StudyReminderScheduler.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    val initialDay = remember {
        when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1L
            Calendar.TUESDAY -> 2L
            Calendar.WEDNESDAY -> 3L
            Calendar.THURSDAY -> 4L
            Calendar.FRIDAY -> 5L
            Calendar.SATURDAY -> 6L
            else -> 7L
        }
    }
    var selectedDay by remember { mutableLongStateOf(initialDay) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAiGenDialog by remember { mutableStateOf(false) }
    var notifFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(timetableGenState) {
        if (timetableGenState is AiActionState.Success) {
            showAiGenDialog = false
            onResetGenState()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMART SCHEDULE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = "Study Timetable",
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    OutlinedButton(
                        onClick = { showAiGenDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("ai_timetable_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI Plan")
                    }
                }
            }

            // Notification Permission & Test Card
            item {
                Surface(
                    color = if (hasNotifPermission) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (hasNotifPermission) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = if (hasNotifPermission) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasNotifPermission) "Timetable Reminders Active" else "Enable Study Notifications",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = notifFeedback ?: if (hasNotifPermission) {
                                    "Scheduled blocks automatically alert you at their start time."
                                } else {
                                    "Allow notifications so StudyPulse can remind you on schedule."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("grant_notif_permission_button")
                            ) {
                                Text("Allow")
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    val sent = StudyReminderScheduler.sendNotificationNow(
                                        context = context,
                                        notificationId = 9001,
                                        title = "Study Block Ready",
                                        subject = "StudyPulse",
                                        durationMinutes = 45
                                    )
                                    notifFeedback = if (sent) "Test reminder notification sent!" else "Permission required to show notifications."
                                },
                                modifier = Modifier.testTag("test_notification_button")
                            ) {
                                Text("Test Alert")
                            }
                        }
                    }
                }
            }

            // Day Selector
            item {
                val allSlots = (timetableState as? UiState.Success)?.data.orEmpty()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DAY_LABELS) { (dayIso, shortName) ->
                        val count = allSlots.count { it.dayOfWeek == dayIso }
                        val isSelected = selectedDay == dayIso
                        Surface(
                            onClick = { selectedDay = dayIso },
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("day_chip_$dayIso")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = shortName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (count > 0) "$count" else "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            when (timetableState) {
                UiState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item { Text(timetableState.message, color = MaterialTheme.colorScheme.error) }
                }
                is UiState.Success -> {
                    val daySlots = timetableState.data.filter { it.dayOfWeek == selectedDay }
                    if (daySlots.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("No blocks on this day", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Add a study slot manually or let Gemini design a balanced weekly timetable.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(daySlots, key = { it.id }) { slot ->
                            val timeStr = String.format(Locale.US, "%02d:%02d", slot.hour, slot.minute)
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                                    .testTag("timetable_slot_${slot.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    IconButton(
                                        onClick = { onToggleComplete(slot) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (slot.completedToday) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = "Toggle session completed",
                                            tint = if (slot.completedToday) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(12.dp))
                                                    Text(timeStr, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            Text(
                                                text = "${slot.durationMinutes}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = slot.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = slot.subject + if (slot.notes.isNotBlank()) " • ${slot.notes}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = { onToggleReminder(slot) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (slot.reminderEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                            contentDescription = "Toggle reminder notification",
                                            tint = if (slot.reminderEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteSlot(slot.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete timetable block",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_timetable_slot_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add study block")
        }
    }

    if (showAddDialog) {
        AddTimetableSlotDialog(
            initialDay = selectedDay,
            onDismiss = { showAddDialog = false },
            onSave = { slot ->
                if (slot.reminderEnabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onSaveSlot(slot)
                selectedDay = slot.dayOfWeek
                showAddDialog = false
            }
        )
    }

    if (showAiGenDialog) {
        AiTimetableDialog(
            genState = timetableGenState,
            onDismiss = {
                if (timetableGenState !is AiActionState.Loading) {
                    showAiGenDialog = false
                    onResetGenState()
                }
            },
            onGenerate = { subjects, window, mins ->
                if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onGenerateAiTimetable(subjects, window, mins)
            }
        )
    }
}

@Composable
private fun AddTimetableSlotDialog(
    initialDay: Long,
    onDismiss: () -> Unit,
    onSave: (TimetableSlot) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableLongStateOf(initialDay) }
    var hour by remember { mutableIntStateOf(18) }
    var minute by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(45) }
    var reminder by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Study Block") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task / Focus Title") },
                    placeholder = { Text("e.g., Linear Algebra Review") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("slot_title_input")
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("slot_subject_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Day of Week", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DAY_LABELS) { (d, lbl) ->
                        FilterChip(
                            selected = dayOfWeek == d,
                            onClick = { dayOfWeek = d },
                            label = { Text(lbl) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.US, "Start: %02d:%02d", hour, minute),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { hour = (hour + 23) % 24 }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text("-1h")
                        }
                        OutlinedButton(onClick = { hour = (hour + 1) % 24 }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text("+1h")
                        }
                        OutlinedButton(onClick = { minute = (minute + 15) % 60 }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text("+15m")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Duration", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 45, 60).forEach { d ->
                            FilterChip(
                                selected = duration == d,
                                onClick = { duration = d },
                                label = { Text("${d}m") }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notify at start time", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = reminder, onCheckedChange = { reminder = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        TimetableSlot(
                            title = title.trim(),
                            subject = subject.trim(),
                            notes = notes.trim(),
                            dayOfWeek = dayOfWeek,
                            hour = hour.toLong(),
                            minute = minute.toLong(),
                            durationMinutes = duration.toLong(),
                            reminderEnabled = reminder
                        )
                    )
                },
                enabled = title.isNotBlank() && subject.isNotBlank(),
                modifier = Modifier.testTag("save_slot_button")
            ) {
                Text("Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AiTimetableDialog(
    genState: AiActionState<List<TimetableSlot>>,
    onDismiss: () -> Unit,
    onGenerate: (subjects: String, window: String, dailyMinutes: Int) -> Unit
) {
    var subjects by remember { mutableStateOf("") }
    var window by remember { mutableStateOf("Evenings 6pm - 9pm & Weekends") }
    var mins by remember { mutableIntStateOf(60) }
    val isLoading = genState is AiActionState.Loading

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI Weekly Timetable") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subjects,
                    onValueChange = { subjects = it },
                    label = { Text("Subjects to balance") },
                    placeholder = { Text("e.g., Calculus, Organic Chem, World History") },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = window,
                    onValueChange = { window = it },
                    label = { Text("Preferred study hours") },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(45, 60, 90).forEach { m ->
                        FilterChip(
                            selected = mins == m,
                            onClick = { if (!isLoading) mins = m },
                            label = { Text("${m}m/day") }
                        )
                    }
                }
                if (genState is AiActionState.Error) {
                    Text(genState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Planning weekly schedule...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(subjects, window, mins) },
                enabled = !isLoading && subjects.isNotBlank()
            ) {
                Text(if (isLoading) "Planning..." else "Generate Week")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Cancel") }
        }
    )
}
