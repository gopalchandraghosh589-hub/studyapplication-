package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiStudyService
import com.example.data.StudyDataRepository
import com.example.data.UiState
import com.example.data.model.ChatMessage
import com.example.data.model.Flashcard
import com.example.data.model.FlashcardDeck
import com.example.data.model.QuizAttempt
import com.example.data.model.QuizQuestion
import com.example.data.model.StudyConcept
import com.example.data.model.StudyInsight
import com.example.data.model.StudySession
import com.example.data.model.StudySource
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.example.media.StudyAudioSynthesizer
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiActionState<out T> {
    data object Idle : AiActionState<Nothing>
    data object Loading : AiActionState<Nothing>
    data class Success<T>(val data: T) : AiActionState<T>
    data class Error(val message: String) : AiActionState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModel(
    private val repository: StudyDataRepository,
    private val geminiService: GeminiStudyService,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName, initialEmail)
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(tagLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tagLabel", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tagLabel"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiStateFlow("profile")

    val conceptsState: StateFlow<UiState<List<StudyConcept>>> =
        repository.observeConcepts(currentUserId).toUiStateFlow("concepts")

    val decksState: StateFlow<UiState<List<FlashcardDeck>>> =
        repository.observeDecks(currentUserId).toUiStateFlow("decks")

    val quizAttemptsState: StateFlow<UiState<List<QuizAttempt>>> =
        repository.observeQuizAttempts(currentUserId).toUiStateFlow("quizAttempts")

    val timetableState: StateFlow<UiState<List<TimetableSlot>>> =
        repository.observeTimetableSlots(currentUserId).toUiStateFlow("timetable")

    val sessionsState: StateFlow<UiState<List<StudySession>>> =
        repository.observeStudySessions(currentUserId).toUiStateFlow("sessions")

    private val _selectedDeckId = MutableStateFlow<String?>(null)
    val selectedDeckId: StateFlow<String?> = _selectedDeckId.asStateFlow()

    val selectedDeckCardsState: StateFlow<UiState<List<Flashcard>>> =
        _selectedDeckId.flatMapLatest { deckId ->
            if (deckId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeCards(currentUserId, deckId)
                    .map<List<Flashcard>, UiState<List<Flashcard>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load cards"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    private val _conceptGenState = MutableStateFlow<AiActionState<StudyConcept>>(AiActionState.Idle)
    val conceptGenState: StateFlow<AiActionState<StudyConcept>> = _conceptGenState.asStateFlow()

    private val _deckGenState = MutableStateFlow<AiActionState<String>>(AiActionState.Idle)
    val deckGenState: StateFlow<AiActionState<String>> = _deckGenState.asStateFlow()

    private val _quizGenState = MutableStateFlow<AiActionState<List<QuizQuestion>>>(AiActionState.Idle)
    val quizGenState: StateFlow<AiActionState<List<QuizQuestion>>> = _quizGenState.asStateFlow()

    private val _timetableGenState = MutableStateFlow<AiActionState<List<TimetableSlot>>>(AiActionState.Idle)
    val timetableGenState: StateFlow<AiActionState<List<TimetableSlot>>> = _timetableGenState.asStateFlow()

    private val _insightState = MutableStateFlow<AiActionState<StudyInsight>>(AiActionState.Idle)
    val insightState: StateFlow<AiActionState<StudyInsight>> = _insightState.asStateFlow()

    private val _conceptChatMap = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val conceptChatMap: StateFlow<Map<String, List<ChatMessage>>> = _conceptChatMap.asStateFlow()

    private val _attachedSourceMap = MutableStateFlow<Map<String, StudySource>>(emptyMap())
    val attachedSourceMap: StateFlow<Map<String, StudySource>> = _attachedSourceMap.asStateFlow()

    private val _overviewGenMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val overviewGenMap: StateFlow<Map<String, String>> = _overviewGenMap.asStateFlow()

    private val _streamingTutorReply = MutableStateFlow<String?>(null)
    val streamingTutorReply: StateFlow<String?> = _streamingTutorReply.asStateFlow()

    private val _tutorError = MutableStateFlow<String?>(null)
    val tutorError: StateFlow<String?> = _tutorError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun postStatusMessage(message: String) {
        _statusBanner.value = message
    }

    fun selectDeck(deckId: String?) {
        _selectedDeckId.value = deckId
    }

    fun resetConceptGenState() {
        _conceptGenState.value = AiActionState.Idle
    }

    fun resetDeckGenState() {
        _deckGenState.value = AiActionState.Idle
    }

    fun resetQuizState() {
        _quizGenState.value = AiActionState.Idle
    }

    fun resetTimetableGenState() {
        _timetableGenState.value = AiActionState.Idle
    }

    // --- Profile ---

    fun updateDailyGoal(minutes: Long) {
        viewModelScope.launch {
            val res = repository.updateDailyGoal(currentUserId, minutes)
            _statusBanner.value = if (res.isSuccess) {
                "Daily study goal updated to $minutes min."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Unable to update goal."
            }
        }
    }

    // --- Concepts & AI Visual Analysis ---

    fun analyzeAndSaveConcept(
        topic: String,
        subject: String,
        difficulty: String,
        onSaved: (StudyConcept) -> Unit = {}
    ) {
        if (topic.isBlank() || subject.isBlank()) {
            _conceptGenState.value = AiActionState.Error("Please enter both a topic and subject.")
            return
        }
        viewModelScope.launch {
            _conceptGenState.value = AiActionState.Loading
            try {
                val analyzed = geminiService.analyzeConcept(
                    userId = currentUserId,
                    topic = topic.trim(),
                    subject = subject.trim(),
                    difficulty = difficulty
                )
                val saveRes = repository.createConcept(currentUserId, analyzed)
                if (saveRes.isSuccess) {
                    val savedId = saveRes.getOrThrow()
                    val finalConcept = analyzed.copy(id = savedId)
                    repository.logStudySession(currentUserId, analyzed.subject, "CONCEPT", 15)
                    _conceptGenState.value = AiActionState.Success(finalConcept)
                    onSaved(finalConcept)
                } else {
                    _conceptGenState.value = AiActionState.Error(
                        saveRes.exceptionOrNull()?.localizedMessage ?: "Failed to save concept."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Concept analysis failed", e)
                _conceptGenState.value = AiActionState.Error(
                    e.localizedMessage ?: "Could not analyze concept. Please try again."
                )
            }
        }
    }

    fun updateConceptMastery(conceptId: String, masteryPercent: Long) {
        viewModelScope.launch {
            val res = repository.updateConceptMastery(currentUserId, conceptId, masteryPercent)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update mastery."
            }
        }
    }

    fun deleteConcept(conceptId: String) {
        viewModelScope.launch {
            val res = repository.deleteConcept(currentUserId, conceptId)
            _statusBanner.value = if (res.isSuccess) "Concept removed." else "Failed to delete concept."
        }
    }

    fun attachSourceToChat(chatKey: String, source: StudySource) {
        _attachedSourceMap.value = _attachedSourceMap.value + (chatKey to source)
        _tutorError.value = null
    }

    fun clearSourceFromChat(chatKey: String) {
        _attachedSourceMap.value = _attachedSourceMap.value - chatKey
    }

    fun askConceptTutor(concept: StudyConcept, question: String) {
        val conceptKey = concept.id.ifBlank { concept.title }
        askChatWithSource(
            chatKey = conceptKey,
            contextTitle = concept.title,
            contextSummary = concept.summary,
            question = question
        )
    }

    fun askChatWithSource(
        chatKey: String,
        contextTitle: String,
        contextSummary: String,
        question: String
    ) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val attached = _attachedSourceMap.value[chatKey]
        val existingHistory = _conceptChatMap.value[chatKey].orEmpty()
        val updatedWithUser = existingHistory + ChatMessage(
            isUser = true,
            text = trimmed,
            attachedSourceName = attached?.displayName,
            attachedSourceKind = attached?.kind
        )
        _conceptChatMap.value = _conceptChatMap.value + (chatKey to updatedWithUser)
        _tutorError.value = null
        _streamingTutorReply.value = ""

        viewModelScope.launch {
            try {
                var latestText = ""
                geminiService.streamConceptFollowUp(
                    conceptTitle = contextTitle,
                    conceptSummary = contextSummary,
                    priorMessages = existingHistory,
                    userQuestion = trimmed,
                    attachedSource = attached
                ).collect { partial ->
                    latestText = partial
                    _streamingTutorReply.value = partial
                }
                if (latestText.isNotBlank()) {
                    val withModel = updatedWithUser + ChatMessage(isUser = false, text = latestText)
                    _conceptChatMap.value = _conceptChatMap.value + (chatKey to withModel)
                }
                _streamingTutorReply.value = null
            } catch (e: CancellationException) {
                _streamingTutorReply.value = null
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor chat failed", e)
                _streamingTutorReply.value = null
                _tutorError.value = e.localizedMessage ?: "Tutor response failed."
            }
        }
    }

    fun generateAudioOverviewInChat(
        appContext: Context,
        chatKey: String,
        contextTitle: String,
        source: StudySource
    ) {
        if (_overviewGenMap.value.containsKey(chatKey)) return
        val existingHistory = _conceptChatMap.value[chatKey].orEmpty()
        val userPromptMsg = ChatMessage(
            isUser = true,
            text = "Generate an Audio Overview of **${source.displayName}**.",
            attachedSourceName = source.displayName,
            attachedSourceKind = source.kind
        )
        _conceptChatMap.value = _conceptChatMap.value + (chatKey to (existingHistory + userPromptMsg))
        _tutorError.value = null
        _overviewGenMap.value = _overviewGenMap.value + (chatKey to "Analyzing source & writing Audio Overview...")

        viewModelScope.launch {
            try {
                val rawOverview = geminiService.generateAudioOverview(source, contextTitle)
                _overviewGenMap.value = _overviewGenMap.value + (chatKey to "Synthesizing spoken audio track...")
                val finalOverview = StudyAudioSynthesizer.synthesizeAudioOverview(appContext, rawOverview)

                val latestHistory = _conceptChatMap.value[chatKey].orEmpty()
                val modelMsg = ChatMessage(
                    isUser = false,
                    text = "Here is your **Audio Overview** for *${source.displayName}*.",
                    audioOverview = finalOverview
                )
                _conceptChatMap.value = _conceptChatMap.value + (chatKey to (latestHistory + modelMsg))
                _overviewGenMap.value = _overviewGenMap.value - chatKey
            } catch (e: CancellationException) {
                _overviewGenMap.value = _overviewGenMap.value - chatKey
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio overview generation failed", e)
                _overviewGenMap.value = _overviewGenMap.value - chatKey
                _tutorError.value = e.localizedMessage ?: "Failed to generate Audio Overview."
            }
        }
    }

    fun generateVideoOverviewInChat(
        appContext: Context,
        chatKey: String,
        contextTitle: String,
        source: StudySource
    ) {
        if (_overviewGenMap.value.containsKey(chatKey)) return
        val existingHistory = _conceptChatMap.value[chatKey].orEmpty()
        val userPromptMsg = ChatMessage(
            isUser = true,
            text = "Generate a Video Overview of **${source.displayName}**.",
            attachedSourceName = source.displayName,
            attachedSourceKind = source.kind
        )
        _conceptChatMap.value = _conceptChatMap.value + (chatKey to (existingHistory + userPromptMsg))
        _tutorError.value = null
        _overviewGenMap.value = _overviewGenMap.value + (chatKey to "Designing visual storyboard scenes...")

        viewModelScope.launch {
            try {
                val rawVideo = geminiService.generateVideoOverview(source, contextTitle)
                _overviewGenMap.value = _overviewGenMap.value + (chatKey to "Synthesizing scene narration audio...")
                val finalVideo = StudyAudioSynthesizer.synthesizeVideoNarration(appContext, rawVideo)

                val latestHistory = _conceptChatMap.value[chatKey].orEmpty()
                val modelMsg = ChatMessage(
                    isUser = false,
                    text = "Here is your **Video Overview** for *${source.displayName}*.",
                    videoOverview = finalVideo
                )
                _conceptChatMap.value = _conceptChatMap.value + (chatKey to (latestHistory + modelMsg))
                _overviewGenMap.value = _overviewGenMap.value - chatKey
            } catch (e: CancellationException) {
                _overviewGenMap.value = _overviewGenMap.value - chatKey
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video overview generation failed", e)
                _overviewGenMap.value = _overviewGenMap.value - chatKey
                _tutorError.value = e.localizedMessage ?: "Failed to generate Video Overview."
            }
        }
    }

    // --- Flashcards ---

    fun generateAiFlashcardDeck(
        topic: String,
        subject: String,
        count: Int,
        onCreated: (String) -> Unit = {}
    ) {
        if (topic.isBlank() || subject.isBlank()) {
            _deckGenState.value = AiActionState.Error("Topic and subject are required.")
            return
        }
        viewModelScope.launch {
            _deckGenState.value = AiActionState.Loading
            try {
                val cards = geminiService.generateFlashcards(topic.trim(), subject.trim(), count)
                if (cards.isEmpty()) {
                    _deckGenState.value = AiActionState.Error("No flashcards were generated. Try a clearer topic.")
                    return@launch
                }
                val triples = cards.map { Triple(it.front, it.back, it.hint) }
                val res = repository.createDeckWithCards(
                    userId = currentUserId,
                    title = topic.trim(),
                    subject = subject.trim(),
                    description = "AI-curated active recall deck (${triples.size} cards)",
                    cards = triples
                )
                if (res.isSuccess) {
                    val deckId = res.getOrThrow()
                    _deckGenState.value = AiActionState.Success(deckId)
                    onCreated(deckId)
                } else {
                    _deckGenState.value = AiActionState.Error(
                        res.exceptionOrNull()?.localizedMessage ?: "Failed to save flashcard deck."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Flashcard generation failed", e)
                _deckGenState.value = AiActionState.Error(
                    e.localizedMessage ?: "Failed to generate flashcards."
                )
            }
        }
    }

    fun createManualDeck(title: String, subject: String, description: String) {
        viewModelScope.launch {
            val res = repository.createDeckWithCards(
                userId = currentUserId,
                title = title,
                subject = subject,
                description = description,
                cards = emptyList()
            )
            _statusBanner.value = if (res.isSuccess) {
                "Deck created. Open it to add flashcards."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to create deck."
            }
        }
    }

    fun addManualCard(deckId: String, front: String, back: String, hint: String) {
        viewModelScope.launch {
            val res = repository.addCardToDeck(currentUserId, deckId, front, back, hint)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add card."
            }
        }
    }

    fun reviewCard(deckId: String, card: Flashcard, mastered: Boolean) {
        viewModelScope.launch {
            repository.recordCardReview(currentUserId, deckId, card, mastered)
        }
    }

    fun logPracticeMinutes(subject: String, activityType: String, minutes: Int) {
        viewModelScope.launch {
            repository.logStudySession(currentUserId, subject, activityType, minutes)
        }
    }

    fun deleteDeck(deckId: String) {
        viewModelScope.launch {
            if (_selectedDeckId.value == deckId) _selectedDeckId.value = null
            repository.deleteDeck(currentUserId, deckId)
        }
    }

    // --- Quizzes ---

    fun generateQuiz(topic: String, subject: String, difficulty: String, count: Int) {
        if (topic.isBlank() || subject.isBlank()) {
            _quizGenState.value = AiActionState.Error("Please specify a topic and subject.")
            return
        }
        viewModelScope.launch {
            _quizGenState.value = AiActionState.Loading
            try {
                val questions = geminiService.generateQuiz(
                    topic = topic.trim(),
                    subject = subject.trim(),
                    difficulty = difficulty,
                    count = count
                )
                if (questions.isEmpty()) {
                    _quizGenState.value = AiActionState.Error("Unable to generate quiz questions. Try again.")
                } else {
                    _quizGenState.value = AiActionState.Success(questions)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quiz generation failed", e)
                _quizGenState.value = AiActionState.Error(
                    e.localizedMessage ?: "Failed to generate quiz."
                )
            }
        }
    }

    fun recordQuizAttempt(
        topic: String,
        subject: String,
        difficulty: String,
        totalQuestions: Int,
        correctCount: Int,
        durationSeconds: Int
    ) {
        viewModelScope.launch {
            repository.saveQuizAttempt(
                userId = currentUserId,
                topic = topic,
                subject = subject,
                difficulty = difficulty,
                totalQuestions = totalQuestions,
                correctCount = correctCount,
                durationSeconds = durationSeconds
            )
            val mins = ((durationSeconds / 60).coerceAtLeast(5))
            repository.logStudySession(currentUserId, subject, "QUIZ", mins)
        }
    }

    // --- Timetable ---

    fun saveTimetableSlot(slot: TimetableSlot, onSaved: (TimetableSlot) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveTimetableSlot(currentUserId, slot)
            if (res.isSuccess) {
                val saved = res.getOrThrow()
                onSaved(saved)
                _statusBanner.value = "Study block scheduled."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save slot."
            }
        }
    }

    fun generateAiTimetable(
        subjects: String,
        preferredWindow: String,
        dailyMinutes: Int,
        onSavedBatch: (List<TimetableSlot>) -> Unit = {}
    ) {
        if (subjects.isBlank()) {
            _timetableGenState.value = AiActionState.Error("Enter at least one subject.")
            return
        }
        viewModelScope.launch {
            _timetableGenState.value = AiActionState.Loading
            try {
                val generated = geminiService.generateTimetable(
                    userId = currentUserId,
                    subjects = subjects.trim(),
                    preferredWindow = preferredWindow.trim(),
                    dailyMinutes = dailyMinutes
                )
                if (generated.isEmpty()) {
                    _timetableGenState.value = AiActionState.Error("No study slots generated.")
                    return@launch
                }
                val res = repository.saveTimetableSlotsBatch(currentUserId, generated)
                if (res.isSuccess) {
                    val saved = res.getOrThrow()
                    _timetableGenState.value = AiActionState.Success(saved)
                    onSavedBatch(saved)
                } else {
                    _timetableGenState.value = AiActionState.Error(
                        res.exceptionOrNull()?.localizedMessage ?: "Failed to save timetable."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Timetable generation failed", e)
                _timetableGenState.value = AiActionState.Error(
                    e.localizedMessage ?: "Failed to generate timetable."
                )
            }
        }
    }

    fun toggleSlotCompleted(slot: TimetableSlot) {
        viewModelScope.launch {
            val next = !slot.completedToday
            val res = repository.toggleSlotCompleted(currentUserId, slot.id, next)
            if (res.isSuccess && next) {
                repository.logStudySession(
                    userId = currentUserId,
                    subject = slot.subject,
                    activityType = "TIMETABLE",
                    durationMinutes = slot.durationMinutes.toInt()
                )
            }
        }
    }

    fun toggleSlotReminder(slot: TimetableSlot, onUpdated: (TimetableSlot) -> Unit) {
        viewModelScope.launch {
            val next = !slot.reminderEnabled
            val res = repository.toggleSlotReminder(currentUserId, slot.id, next)
            if (res.isSuccess) {
                onUpdated(slot.copy(reminderEnabled = next))
            }
        }
    }

    fun deleteSlot(slotId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteTimetableSlot(currentUserId, slotId)
            if (res.isSuccess) onDeleted()
        }
    }

    // --- Progress Insights ---

    fun generateStudyInsights(statsSummary: String) {
        viewModelScope.launch {
            _insightState.value = AiActionState.Loading
            try {
                val insight = geminiService.generateProgressInsight(statsSummary)
                _insightState.value = AiActionState.Success(insight)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Insight generation failed", e)
                _insightState.value = AiActionState.Error(
                    e.localizedMessage ?: "Could not analyze study statistics."
                )
            }
        }
    }

    private companion object {
        const val TAG = "StudyViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
