package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.UiState
import com.example.data.model.FlashcardDeck
import com.example.data.model.QuizAttempt
import com.example.data.model.StudyConcept
import com.example.data.model.StudyInsight
import com.example.data.model.StudySession
import com.example.data.model.UserProfile
import com.example.ui.AiActionState
import com.example.ui.components.DayStudyPoint
import com.example.ui.components.MarkdownText
import com.example.ui.components.QuizAccuracyLineChart
import com.example.ui.components.SubjectMasteryDonutChart
import com.example.ui.components.SubjectShare
import com.example.ui.components.WeeklyStudyBarChart
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun ProgressScreen(
    profileState: UiState<UserProfile?>,
    conceptsState: UiState<List<StudyConcept>>,
    decksState: UiState<List<FlashcardDeck>>,
    quizAttemptsState: UiState<List<QuizAttempt>>,
    sessionsState: UiState<List<StudySession>>,
    insightState: AiActionState<StudyInsight>,
    onUpdateDailyGoal: (Long) -> Unit,
    onGenerateInsights: (String) -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val dailyGoal = (profile?.dailyGoalMinutes ?: 60L).toInt().coerceAtLeast(10)
    val concepts = (conceptsState as? UiState.Success)?.data.orEmpty()
    val decks = (decksState as? UiState.Success)?.data.orEmpty()
    val quizzes = (quizAttemptsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()

    var showGoalDialog by remember { mutableStateOf(false) }

    // Build last 7 days data
    val last7Days = remember(sessions) {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance()
        val totalsByKey = sessions.groupBy { it.dateKey }.mapValues { entry ->
            entry.value.sumOf { it.durationMinutes.toInt() }
        }
        (6 downTo 0).map { daysAgo ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val key = dateFmt.format(c.time)
            DayStudyPoint(
                label = dayFmt.format(c.time),
                minutes = totalsByKey[key] ?: 0
            )
        }
    }

    val totalMinutes = remember(sessions) { sessions.sumOf { it.durationMinutes.toInt() } }
    val streakDays = remember(sessions) {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val activeDates = sessions.map { it.dateKey }.toSet()
        var streak = 0
        val cal = Calendar.getInstance()
        while (true) {
            val key = dateFmt.format(cal.time)
            if (key in activeDates) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        streak
    }

    val avgQuizScore = remember(quizzes) {
        if (quizzes.isEmpty()) 0 else quizzes.map { it.scorePercent.toInt() }.average().toInt()
    }
    val masteredCards = remember(decks) { decks.sumOf { it.masteredCount.toInt() } }
    val totalCards = remember(decks) { decks.sumOf { it.cardCount.toInt() } }

    val quizTrend = remember(quizzes) {
        quizzes.take(7).reversed().map { it.subject.ifBlank { it.topic } to it.scorePercent.toInt() }
    }

    val paletteColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFF7E57C2),
        Color(0xFF0097A7)
    )

    val subjectShares = remember(sessions, paletteColors) {
        sessions.groupBy { it.subject.ifBlank { "General" } }
            .entries
            .map { (subj, list) -> subj to list.sumOf { it.durationMinutes.toInt() } }
            .sortedByDescending { it.second }
            .take(5)
            .mapIndexed { idx, (subj, mins) ->
                SubjectShare(subj, mins, paletteColors[idx % paletteColors.size])
            }
    }

    val statsSummaryText = remember(
        totalMinutes,
        streakDays,
        dailyGoal,
        concepts.size,
        masteredCards,
        totalCards,
        avgQuizScore,
        quizzes.size,
        subjectShares
    ) {
        val subjText = if (subjectShares.isEmpty()) "None logged yet"
        else subjectShares.joinToString { "${it.subject}: ${it.totalMinutes}m" }
        """
            Total study time logged: $totalMinutes minutes
            Daily goal: $dailyGoal minutes
            Current study streak: $streakDays days
            Concepts created: ${concepts.size} (avg mastery ${if (concepts.isEmpty()) 0 else concepts.map { it.masteryPercent }.average().toInt()}%)
            Flashcards mastered: $masteredCards of $totalCards
            Quizzes completed: ${quizzes.size}, average score: $avgQuizScore%
            Time by subject: $subjText
        """.trimIndent()
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ANALYTICS & INSIGHTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Study Progress",
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    IconButton(
                        onClick = { showGoalDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_goal_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Set daily goal")
                    }
                }
            }

            // KPI Grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            label = "Study Time",
                            value = "${totalMinutes}m",
                            icon = Icons.Rounded.Timer,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Streak",
                            value = "${streakDays}d",
                            icon = Icons.Rounded.LocalFireDepartment,
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            label = "Quiz Avg",
                            value = if (quizzes.isEmpty()) "—" else "$avgQuizScore%",
                            icon = Icons.Rounded.Quiz,
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Mastered Cards",
                            value = "$masteredCards/$totalCards",
                            icon = Icons.Rounded.MenuBook,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Weekly Bar Chart Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Weekly Study Activity", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Goal ${dailyGoal}m/day",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        WeeklyStudyBarChart(
                            points = last7Days,
                            dailyGoalMinutes = dailyGoal
                        )
                    }
                }
            }

            // Quiz Accuracy Line Chart Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Quiz Accuracy Trend", style = MaterialTheme.typography.titleMedium)
                        QuizAccuracyLineChart(scores = quizTrend)
                    }
                }
            }

            // Subject Distribution Donut Chart Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Subject Focus Breakdown", style = MaterialTheme.typography.titleMedium)
                        SubjectMasteryDonutChart(shares = subjectShares)
                    }
                }
            }

            // Gemini Study Coach Insights
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("Gemini Study Coach", style = MaterialTheme.typography.titleMedium)
                            }
                            Button(
                                onClick = { onGenerateInsights(statsSummaryText) },
                                enabled = insightState !is AiActionState.Loading,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("analyze_progress_button")
                            ) {
                                Text(if (insightState is AiActionState.Loading) "Analyzing..." else "Analyze")
                            }
                        }

                        when (insightState) {
                            AiActionState.Idle -> {
                                Text(
                                    text = "Tap Analyze to get personalized coaching insights based on your concepts, flashcards, quiz accuracy, and study hours.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AiActionState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("Reviewing your study patterns...", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            is AiActionState.Error -> {
                                Text(
                                    text = insightState.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            is AiActionState.Success -> {
                                val insight = insightState.data
                                MarkdownText(
                                    markdown = insight.headline,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    baseStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                if (insight.strengths.isNotEmpty()) {
                                    Text("Strengths", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                                    insight.strengths.forEach { s ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            MarkdownText(
                                                markdown = s,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                baseStyle = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                if (insight.focusAreas.isNotEmpty()) {
                                    Text("Focus Next", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                                    insight.focusAreas.forEach { f ->
                                        MarkdownText(
                                            markdown = "- $f",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            baseStyle = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Recommended Next Session", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        MarkdownText(
                                            markdown = insight.recommendedAction,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            baseStyle = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    if (showGoalDialog) {
        var goalSlider by remember(dailyGoal) { mutableFloatStateOf(dailyGoal.toFloat()) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Daily Study Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${goalSlider.roundToLong()} minutes per day",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = goalSlider,
                        onValueChange = { goalSlider = it },
                        valueRange = 15f..240f,
                        steps = 14
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateDailyGoal(goalSlider.roundToLong())
                    showGoalDialog = false
                }) {
                    Text("Save Goal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
