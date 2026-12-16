package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.UiState
import com.example.data.model.Flashcard
import com.example.data.model.FlashcardDeck
import com.example.data.model.QuizAttempt
import com.example.data.model.QuizQuestion
import com.example.ui.AiActionState

@Composable
fun PracticeScreen(
    initialTab: Int,
    prefillTopic: String?,
    prefillSubject: String?,
    decksState: UiState<List<FlashcardDeck>>,
    selectedDeckId: String?,
    selectedDeckCardsState: UiState<List<Flashcard>>,
    deckGenState: AiActionState<String>,
    quizAttemptsState: UiState<List<QuizAttempt>>,
    quizGenState: AiActionState<List<QuizQuestion>>,
    onConsumePrefill: () -> Unit,
    onSelectDeck: (String?) -> Unit,
    onGenerateAiDeck: (topic: String, subject: String, count: Int) -> Unit,
    onResetDeckGen: () -> Unit,
    onCreateManualDeck: (title: String, subject: String, description: String) -> Unit,
    onAddManualCard: (deckId: String, front: String, back: String, hint: String) -> Unit,
    onReviewCard: (deckId: String, card: Flashcard, mastered: Boolean) -> Unit,
    onLogPracticeMinutes: (subject: String, activityType: String, minutes: Int) -> Unit,
    onDeleteDeck: (String) -> Unit,
    onGenerateQuiz: (topic: String, subject: String, difficulty: String, count: Int) -> Unit,
    onResetQuiz: () -> Unit,
    onRecordQuizAttempt: (topic: String, subject: String, difficulty: String, total: Int, correct: Int, durationSeconds: Int) -> Unit
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var showAiDeckDialog by remember { mutableStateOf(false) }
    var showManualDeckDialog by remember { mutableStateOf(false) }

    var quizTopic by remember { mutableStateOf("") }
    var quizSubject by remember { mutableStateOf("") }

    LaunchedEffect(prefillTopic, prefillSubject, initialTab) {
        if (!prefillTopic.isNullOrBlank()) {
            if (initialTab == 0) {
                showAiDeckDialog = true
            } else {
                quizTopic = prefillTopic
                quizSubject = prefillSubject.orEmpty()
                activeTab = 1
            }
            onConsumePrefill()
        }
    }

    LaunchedEffect(deckGenState) {
        if (deckGenState is AiActionState.Success) {
            showAiDeckDialog = false
            onSelectDeck(deckGenState.data)
            onResetDeckGen()
        }
    }

    // If studying a deck, show FlashcardRunner
    if (selectedDeckId != null) {
        val deck = ((decksState as? UiState.Success)?.data?.firstOrNull { it.id == selectedDeckId })
        FlashcardDeckStudyScreen(
            deck = deck,
            cardsState = selectedDeckCardsState,
            onBack = { onSelectDeck(null) },
            onAddCard = { f, b, h -> onAddManualCard(selectedDeckId, f, b, h) },
            onReviewCard = { card, mastered -> onReviewCard(selectedDeckId, card, mastered) },
            onCompleteSession = { mins ->
                onLogPracticeMinutes(deck?.subject ?: "Flashcards", "FLASHCARDS", mins)
            }
        )
        return
    }

    // If a quiz is active (Success), show QuizRunnerScreen
    if (quizGenState is AiActionState.Success) {
        QuizRunnerScreen(
            topic = quizTopic.ifBlank { "Study Quiz" },
            subject = quizSubject.ifBlank { "General" },
            questions = quizGenState.data,
            onExit = onResetQuiz,
            onFinish = { total, correct, durationSec ->
                onRecordQuizAttempt(
                    quizTopic.ifBlank { "Study Quiz" },
                    quizSubject.ifBlank { "General" },
                    "Medium",
                    total,
                    correct,
                    durationSec
                )
            }
        )
        return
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "ACTIVE RECALL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Flashcards & Quizzes",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("tab_flashcards")
                    ) {
                        Text("Flashcards")
                    }
                    SegmentedButton(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("tab_quizzes")
                    ) {
                        Text("AI Quizzes")
                    }
                }
            }

            if (activeTab == 0) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showAiDeckDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("ai_generate_deck_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI Deck")
                        }
                        OutlinedButton(
                            onClick = { showManualDeckDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("manual_create_deck_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manual Deck")
                        }
                    }
                }

                when (decksState) {
                    UiState.Loading -> {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    is UiState.Error -> {
                        item {
                            Text(decksState.message, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    is UiState.Success -> {
                        val decks = decksState.data
                        if (decks.isEmpty()) {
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
                                        Text("No flashcard decks yet", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Create an AI-generated deck on any subject or build your own custom cards.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(decks, key = { it.id }) { deck ->
                                val progress = if (deck.cardCount > 0L) {
                                    (deck.masteredCount.toFloat() / deck.cardCount.toFloat()).coerceIn(0f, 1f)
                                } else 0f

                                Surface(
                                    onClick = { onSelectDeck(deck.id) },
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                                        .testTag("deck_card_${deck.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = deck.subject,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteDeck(deck.id) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete deck",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(deck.title, style = MaterialTheme.typography.titleLarge)
                                        if (deck.description.isNotBlank()) {
                                            Text(
                                                text = deck.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            LinearProgressIndicator(
                                                progress = { progress },
                                                color = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(50))
                                            )
                                            Text(
                                                text = "${deck.masteredCount}/${deck.cardCount} mastered",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Quiz Generator Card + Quiz History
                item {
                    QuizBuilderCard(
                        topic = quizTopic,
                        subject = quizSubject,
                        onTopicChange = { quizTopic = it },
                        onSubjectChange = { quizSubject = it },
                        quizGenState = quizGenState,
                        onGenerate = onGenerateQuiz
                    )
                }

                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Recent Quiz Scores", style = MaterialTheme.typography.titleMedium)
                    }
                }

                when (quizAttemptsState) {
                    UiState.Loading -> {
                        item { CircularProgressIndicator() }
                    }
                    is UiState.Error -> {
                        item { Text(quizAttemptsState.message, color = MaterialTheme.colorScheme.error) }
                    }
                    is UiState.Success -> {
                        val attempts = quizAttemptsState.data
                        if (attempts.isEmpty()) {
                            item {
                                Text(
                                    text = "Your completed quiz attempts will appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(attempts.take(10), key = { it.id }) { attempt ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(attempt.topic, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${attempt.subject} • ${attempt.correctCount}/${attempt.totalQuestions} correct • ${attempt.difficulty}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            color = if (attempt.scorePercent >= 70) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "${attempt.scorePercent}%",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (attempt.scorePercent >= 70) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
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

    if (showAiDeckDialog) {
        AiFlashcardDeckDialog(
            initialTopic = prefillTopic.orEmpty(),
            initialSubject = prefillSubject.orEmpty(),
            deckGenState = deckGenState,
            onDismiss = {
                if (deckGenState !is AiActionState.Loading) {
                    showAiDeckDialog = false
                    onResetDeckGen()
                }
            },
            onGenerate = onGenerateAiDeck
        )
    }

    if (showManualDeckDialog) {
        ManualDeckDialog(
            onDismiss = { showManualDeckDialog = false },
            onCreate = { title, subj, desc ->
                onCreateManualDeck(title, subj, desc)
                showManualDeckDialog = false
            }
        )
    }
}

@Composable
private fun QuizBuilderCard(
    topic: String,
    subject: String,
    onTopicChange: (String) -> Unit,
    onSubjectChange: (String) -> Unit,
    quizGenState: AiActionState<List<QuizQuestion>>,
    onGenerate: (topic: String, subject: String, difficulty: String, count: Int) -> Unit
) {
    var difficulty by remember { mutableStateOf("Medium") }
    var count by remember { mutableIntStateOf(5) }
    val isLoading = quizGenState is AiActionState.Loading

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
            Text("Generate Adaptive Quiz", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = topic,
                onValueChange = onTopicChange,
                label = { Text("Quiz Topic") },
                placeholder = { Text("e.g., Newton's Laws of Motion") },
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().testTag("quiz_topic_input")
            )
            OutlinedTextField(
                value = subject,
                onValueChange = onSubjectChange,
                label = { Text("Subject") },
                placeholder = { Text("e.g., Physics") },
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().testTag("quiz_subject_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Difficulty", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Easy", "Medium", "Hard").forEach { lvl ->
                        FilterChip(
                            selected = difficulty == lvl,
                            onClick = { if (!isLoading) difficulty = lvl },
                            label = { Text(lvl) }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Questions", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 5, 8).forEach { qCount ->
                        FilterChip(
                            selected = count == qCount,
                            onClick = { if (!isLoading) count = qCount },
                            label = { Text("$qCount") }
                        )
                    }
                }
            }

            if (quizGenState is AiActionState.Error) {
                Text(
                    text = quizGenState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = { onGenerate(topic, subject, difficulty, count) },
                enabled = !isLoading && topic.isNotBlank() && subject.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_quiz_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Generating Questions...")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start AI Quiz")
                }
            }
        }
    }
}

@Composable
private fun FlashcardDeckStudyScreen(
    deck: FlashcardDeck?,
    cardsState: UiState<List<Flashcard>>,
    onBack: () -> Unit,
    onAddCard: (front: String, back: String, hint: String) -> Unit,
    onReviewCard: (Flashcard, Boolean) -> Unit,
    onCompleteSession: (minutes: Int) -> Unit
) {
    BackHandler(onBack = onBack)

    var currentIndex by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var reviewedCount by remember { mutableIntStateOf(0) }

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "cardFlip"
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to decks")
                    }
                    Column {
                        Text(
                            text = deck?.subject ?: "Flashcards",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = deck?.title ?: "Study Deck",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { showAddCardDialog = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("add_card_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add flashcard")
                }
            }

            when (cardsState) {
                UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Text(cardsState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val cards = cardsState.data
                    if (cards.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("This deck has no cards yet.", style = MaterialTheme.typography.titleMedium)
                                Button(onClick = { showAddCardDialog = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Add First Card")
                                }
                            }
                        }
                    } else {
                        val safeIdx = currentIndex.coerceIn(0, cards.lastIndex)
                        val card = cards[safeIdx]

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Card ${safeIdx + 1} of ${cards.size}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = if (card.mastered) "Mastered" else "Learning",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (card.mastered) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (safeIdx + 1).toFloat() / cards.size.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )

                        // 3D Flippable Flashcard
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .graphicsLayer {
                                    rotationY = rotation
                                    cameraDistance = 12f * density
                                }
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    if (rotation <= 90f) MaterialTheme.colorScheme.surface
                                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = if (rotation <= 90f) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(26.dp)
                                )
                                .clickable { flipped = !flipped }
                                .padding(26.dp)
                                .testTag("flashcard_flip_surface"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (rotation <= 90f) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "PROMPT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                    Text(
                                        text = card.front,
                                        style = MaterialTheme.typography.headlineSmall,
                                        textAlign = TextAlign.Center
                                    )
                                    if (showHint && card.hint.isNotBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(
                                                text = "Hint: ${card.hint}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Flip,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Tap card to reveal answer",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.graphicsLayer { rotationY = 180f },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "ANSWER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                    Text(
                                        text = card.back,
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        if (!flipped && card.hint.isNotBlank() && !showHint) {
                            TextButton(
                                onClick = { showHint = true },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Show Hint")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onReviewCard(card, false)
                                    reviewedCount++
                                    if (reviewedCount % 5 == 0) onCompleteSession(5)
                                    flipped = false
                                    showHint = false
                                    currentIndex = (safeIdx + 1) % cards.size
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(52.dp).testTag("card_review_again")
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Needs Review")
                            }
                            Button(
                                onClick = {
                                    onReviewCard(card, true)
                                    reviewedCount++
                                    if (reviewedCount % 5 == 0) onCompleteSession(5)
                                    flipped = false
                                    showHint = false
                                    currentIndex = (safeIdx + 1) % cards.size
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.weight(1f).height(52.dp).testTag("card_mastered")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Got It")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddCardDialog) {
        var front by remember { mutableStateOf("") }
        var back by remember { mutableStateOf("") }
        var hint by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCardDialog = false },
            title = { Text("Add Flashcard") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = front,
                        onValueChange = { front = it },
                        label = { Text("Front (Question/Term)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = back,
                        onValueChange = { back = it },
                        label = { Text("Back (Answer)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = { Text("Hint (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCard(front, back, hint)
                        showAddCardDialog = false
                    },
                    enabled = front.isNotBlank() && back.isNotBlank()
                ) {
                    Text("Add Card")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCardDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QuizRunnerScreen(
    topic: String,
    subject: String,
    questions: List<QuizQuestion>,
    onExit: () -> Unit,
    onFinish: (total: Int, correct: Int, durationSec: Int) -> Unit
) {
    BackHandler(onBack = onExit)

    var index by remember { mutableIntStateOf(0) }
    val selectedAnswers = remember { mutableStateMapOf<Int, Int>() }
    var checkedCurrent by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val startTimeMs = remember { mutableLongStateOf(System.currentTimeMillis()) }

    val total = questions.size.coerceAtLeast(1)
    val correctCount = selectedAnswers.count { (qIdx, ansIdx) ->
        questions.getOrNull(qIdx)?.correctIndex == ansIdx
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onExit, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit quiz")
                        }
                        Column {
                            Text(subject, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(topic, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!finished) {
                        Text("${index + 1}/$total", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (finished) {
                val pct = ((correctCount.toFloat() / total.toFloat()) * 100f).toInt()
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val ringColor = if (pct >= 70) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                            val trackColor = MaterialTheme.colorScheme.surfaceVariant
                            Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokeW = 12.dp.toPx()
                                    drawArc(
                                        color = trackColor,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = strokeW),
                                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                                        size = Size(size.width - strokeW, size.height - strokeW)
                                    )
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * (pct / 100f),
                                        useCenter = false,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                                        size = Size(size.width - strokeW, size.height - strokeW)
                                    )
                                }
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = if (pct >= 80) "Outstanding Mastery!" else if (pct >= 60) "Solid Progress!" else "Good Warm-Up!",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "You answered $correctCount out of $total questions correctly. Your score has been saved to Progress.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onExit,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("quiz_done_button")
                            ) {
                                Text("Back to Practice")
                            }
                        }
                    }
                }
            } else {
                val q = questions[index]
                val chosen = selectedAnswers[index]

                item {
                    LinearProgressIndicator(
                        progress = { (index + 1).toFloat() / total.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                    )
                }

                item {
                    Text(
                        text = q.question,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                items(q.options.size) { optIdx ->
                    val isSelected = chosen == optIdx
                    val isCorrect = optIdx == q.correctIndex
                    val borderColor = when {
                        checkedCurrent && isCorrect -> MaterialTheme.colorScheme.secondary
                        checkedCurrent && isSelected && !isCorrect -> MaterialTheme.colorScheme.error
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    }
                    val bgColor = when {
                        checkedCurrent && isCorrect -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        checkedCurrent && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surface
                    }

                    Surface(
                        onClick = { if (!checkedCurrent) selectedAnswers[index] = optIdx },
                        color = bgColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(if (isSelected || (checkedCurrent && isCorrect)) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
                            .testTag("quiz_option_$optIdx")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = q.options[optIdx],
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            if (checkedCurrent && isCorrect) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Correct", tint = MaterialTheme.colorScheme.secondary)
                            } else if (checkedCurrent && isSelected && !isCorrect) {
                                Icon(Icons.Rounded.Close, contentDescription = "Incorrect", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (checkedCurrent && q.explanation.isNotBlank()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Explanation", style = MaterialTheme.typography.titleSmall)
                                Text(q.explanation, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            if (!checkedCurrent) {
                                checkedCurrent = true
                            } else if (index < questions.lastIndex) {
                                index++
                                checkedCurrent = false
                            } else {
                                val elapsedSec = ((System.currentTimeMillis() - startTimeMs.longValue) / 1000L).toInt().coerceAtLeast(10)
                                onFinish(total, correctCount, elapsedSec)
                                finished = true
                            }
                        },
                        enabled = chosen != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("quiz_next_button")
                    ) {
                        Text(
                            when {
                                !checkedCurrent -> "Check Answer"
                                index < questions.lastIndex -> "Next Question"
                                else -> "Finish & Save Score"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiFlashcardDeckDialog(
    initialTopic: String,
    initialSubject: String,
    deckGenState: AiActionState<String>,
    onDismiss: () -> Unit,
    onGenerate: (topic: String, subject: String, count: Int) -> Unit
) {
    var topic by remember { mutableStateOf(initialTopic) }
    var subject by remember { mutableStateOf(initialSubject) }
    var count by remember { mutableIntStateOf(6) }
    val isLoading = deckGenState is AiActionState.Loading

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI Flashcard Deck") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Topic") },
                    placeholder = { Text("e.g., Macroeconomics Indicators") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    placeholder = { Text("e.g., Economics") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 8, 12).forEach { c ->
                        FilterChip(
                            selected = count == c,
                            onClick = { if (!isLoading) count = c },
                            label = { Text("$c cards") }
                        )
                    }
                }
                if (deckGenState is AiActionState.Error) {
                    Text(deckGenState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Generating cards...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(topic, subject, count) },
                enabled = !isLoading && topic.isNotBlank() && subject.isNotBlank()
            ) {
                Text(if (isLoading) "Generating..." else "Create Deck")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Cancel") }
        }
    )
}

@Composable
private fun ManualDeckDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, subject: String, description: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Flashcard Deck") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Deck Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, subject, description) },
                enabled = title.isNotBlank() && subject.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
