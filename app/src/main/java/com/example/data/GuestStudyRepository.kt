package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.model.Flashcard
import com.example.data.model.FlashcardDeck
import com.example.data.model.QuizAttempt
import com.example.data.model.StudyConcept
import com.example.data.model.StudySession
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.example.data.model.VisualEdge
import com.example.data.model.VisualNode
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class GuestStudyRepository(context: Context) : StudyDataRepository {

    private val storeFile = File(context.applicationContext.filesDir, "guest_study_store.json")
    private val mutex = Mutex()

    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val conceptsFlow = MutableStateFlow<List<StudyConcept>>(emptyList())
    private val decksFlow = MutableStateFlow<List<FlashcardDeck>>(emptyList())
    private val cardsByDeckFlow = MutableStateFlow<Map<String, List<Flashcard>>>(emptyMap())
    private val quizzesFlow = MutableStateFlow<List<QuizAttempt>>(emptyList())
    private val timetableFlow = MutableStateFlow<List<TimetableSlot>>(emptyList())
    private val sessionsFlow = MutableStateFlow<List<StudySession>>(emptyList())

    init {
        loadFromDisk()
    }

    override fun observeProfile(userId: String): Flow<UserProfile?> = profileFlow

    override suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?
    ): Result<Unit> = runCatching {
        mutex.withLock {
            if (profileFlow.value == null) {
                profileFlow.value = UserProfile(
                    id = userId,
                    userId = userId,
                    displayName = displayName.trim().ifEmpty { "Guest Learner" },
                    email = null,
                    dailyGoalMinutes = 60L,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
                persistLocked()
            }
        }
    }

    override suspend fun updateDailyGoal(userId: String, minutes: Long): Result<Unit> = runCatching {
        mutex.withLock {
            val clamped = minutes.coerceIn(5L, 720L)
            val current = profileFlow.value ?: UserProfile(
                id = userId,
                userId = userId,
                displayName = "Guest Learner"
            )
            profileFlow.value = current.copy(
                dailyGoalMinutes = clamped,
                updatedAt = Timestamp.now()
            )
            persistLocked()
        }
    }

    override fun observeConcepts(userId: String): Flow<List<StudyConcept>> = conceptsFlow

    override suspend fun createConcept(userId: String, concept: StudyConcept): Result<String> = runCatching {
        val title = concept.title.trim().take(120)
        val subject = concept.subject.trim().take(60)
        require(title.isNotEmpty()) { "Concept title cannot be empty" }
        require(subject.isNotEmpty()) { "Subject cannot be empty" }

        val difficulty = when (concept.difficulty) {
            "Beginner", "Intermediate", "Advanced" -> concept.difficulty
            else -> "Intermediate"
        }
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val saved = concept.copy(
            id = id,
            userId = userId,
            title = title,
            subject = subject,
            difficulty = difficulty,
            summary = concept.summary.trim().ifEmpty { "Core concept overview." }.take(4000),
            analogy = concept.analogy.trim().take(1500),
            keyPoints = concept.keyPoints.take(15).map { it.trim().take(300) },
            pitfalls = concept.pitfalls.take(10).map { it.trim().take(300) },
            visualNodes = concept.visualNodes.take(16).map { node ->
                node.copy(
                    id = node.id.take(40),
                    label = node.label.take(80),
                    role = node.role.take(40),
                    detail = node.detail.take(300),
                    tier = node.tier.coerceIn(0L, 4L)
                )
            },
            visualEdges = concept.visualEdges.take(24).map { edge ->
                edge.copy(
                    fromId = edge.fromId.take(40),
                    toId = edge.toId.take(40),
                    relation = edge.relation.take(80)
                )
            },
            masteryPercent = concept.masteryPercent.coerceIn(0L, 100L),
            createdAt = now,
            updatedAt = now
        )
        mutex.withLock {
            conceptsFlow.value = listOf(saved) + conceptsFlow.value
            persistLocked()
        }
        id
    }

    override suspend fun updateConceptMastery(
        userId: String,
        conceptId: String,
        masteryPercent: Long
    ): Result<Unit> = runCatching {
        require(conceptId.isNotBlank())
        val clamped = masteryPercent.coerceIn(0L, 100L)
        mutex.withLock {
            conceptsFlow.value = conceptsFlow.value.map { item ->
                if (item.id == conceptId) {
                    item.copy(masteryPercent = clamped, updatedAt = Timestamp.now())
                } else {
                    item
                }
            }
            persistLocked()
        }
    }

    override suspend fun deleteConcept(userId: String, conceptId: String): Result<Unit> = runCatching {
        mutex.withLock {
            conceptsFlow.value = conceptsFlow.value.filterNot { it.id == conceptId }
            persistLocked()
        }
    }

    override fun observeDecks(userId: String): Flow<List<FlashcardDeck>> = decksFlow

    override fun observeCards(userId: String, deckId: String): Flow<List<Flashcard>> =
        cardsByDeckFlow.map { map -> map[deckId].orEmpty() }

    override suspend fun createDeckWithCards(
        userId: String,
        title: String,
        subject: String,
        description: String,
        cards: List<Triple<String, String, String>>
    ): Result<String> = runCatching {
        val safeTitle = title.trim().take(120)
        val safeSubject = subject.trim().take(60)
        require(safeTitle.isNotEmpty()) { "Deck title cannot be empty" }
        require(safeSubject.isNotEmpty()) { "Deck subject cannot be empty" }

        val deckId = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val boundedCards = cards.take(50)
            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
            .map { (front, back, hint) ->
                Flashcard(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    deckId = deckId,
                    front = front.trim().take(1000),
                    back = back.trim().take(2000),
                    hint = hint.trim().take(500),
                    mastered = false,
                    reviewCount = 0L,
                    createdAt = now,
                    updatedAt = now
                )
            }

        val deck = FlashcardDeck(
            id = deckId,
            userId = userId,
            title = safeTitle,
            subject = safeSubject,
            description = description.trim().take(500),
            cardCount = boundedCards.size.toLong(),
            masteredCount = 0L,
            createdAt = now,
            updatedAt = now
        )

        mutex.withLock {
            decksFlow.value = listOf(deck) + decksFlow.value
            cardsByDeckFlow.value = cardsByDeckFlow.value + (deckId to boundedCards)
            persistLocked()
        }
        deckId
    }

    override suspend fun addCardToDeck(
        userId: String,
        deckId: String,
        front: String,
        back: String,
        hint: String
    ): Result<Unit> = runCatching {
        require(front.isNotBlank() && back.isNotBlank())
        val now = Timestamp.now()
        val newCard = Flashcard(
            id = UUID.randomUUID().toString(),
            userId = userId,
            deckId = deckId,
            front = front.trim().take(1000),
            back = back.trim().take(2000),
            hint = hint.trim().take(500),
            mastered = false,
            reviewCount = 0L,
            createdAt = now,
            updatedAt = now
        )
        mutex.withLock {
            val currentCards = cardsByDeckFlow.value[deckId].orEmpty() + newCard
            cardsByDeckFlow.value = cardsByDeckFlow.value + (deckId to currentCards)
            decksFlow.value = decksFlow.value.map { deck ->
                if (deck.id == deckId) {
                    deck.copy(
                        cardCount = currentCards.size.toLong(),
                        updatedAt = now
                    )
                } else {
                    deck
                }
            }
            persistLocked()
        }
    }

    override suspend fun recordCardReview(
        userId: String,
        deckId: String,
        card: Flashcard,
        mastered: Boolean
    ): Result<Unit> = runCatching {
        val now = Timestamp.now()
        mutex.withLock {
            val updatedCards = cardsByDeckFlow.value[deckId].orEmpty().map { item ->
                if (item.id == card.id) {
                    item.copy(
                        mastered = mastered,
                        reviewCount = item.reviewCount + 1L,
                        updatedAt = now
                    )
                } else {
                    item
                }
            }
            cardsByDeckFlow.value = cardsByDeckFlow.value + (deckId to updatedCards)
            val masteredTotal = updatedCards.count { it.mastered }.toLong()
            decksFlow.value = decksFlow.value.map { deck ->
                if (deck.id == deckId) {
                    deck.copy(masteredCount = masteredTotal, updatedAt = now)
                } else {
                    deck
                }
            }
            persistLocked()
        }
    }

    override suspend fun deleteDeck(userId: String, deckId: String): Result<Unit> = runCatching {
        mutex.withLock {
            decksFlow.value = decksFlow.value.filterNot { it.id == deckId }
            cardsByDeckFlow.value = cardsByDeckFlow.value - deckId
            persistLocked()
        }
    }

    override fun observeQuizAttempts(userId: String): Flow<List<QuizAttempt>> = quizzesFlow

    override suspend fun saveQuizAttempt(
        userId: String,
        topic: String,
        subject: String,
        difficulty: String,
        totalQuestions: Int,
        correctCount: Int,
        durationSeconds: Int
    ): Result<Unit> = runCatching {
        val total = totalQuestions.coerceIn(1, 50)
        val correct = correctCount.coerceIn(0, total)
        val scorePercent = ((correct.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val safeDiff = when (difficulty) {
            "Easy", "Medium", "Hard" -> difficulty
            else -> "Medium"
        }
        val attempt = QuizAttempt(
            id = UUID.randomUUID().toString(),
            userId = userId,
            topic = topic.trim().ifEmpty { "General Quiz" }.take(140),
            subject = subject.trim().ifEmpty { "General" }.take(60),
            difficulty = safeDiff,
            totalQuestions = total.toLong(),
            correctCount = correct.toLong(),
            scorePercent = scorePercent.toLong(),
            durationSeconds = durationSeconds.coerceIn(0, 7200).toLong(),
            createdAt = Timestamp.now()
        )
        mutex.withLock {
            quizzesFlow.value = listOf(attempt) + quizzesFlow.value
            persistLocked()
        }
    }

    override fun observeTimetableSlots(userId: String): Flow<List<TimetableSlot>> = timetableFlow

    override suspend fun saveTimetableSlot(userId: String, slot: TimetableSlot): Result<TimetableSlot> = runCatching {
        val title = slot.title.trim().take(120)
        val subject = slot.subject.trim().take(60)
        require(title.isNotEmpty()) { "Slot title cannot be empty" }
        require(subject.isNotEmpty()) { "Subject cannot be empty" }

        val id = slot.id.ifBlank { UUID.randomUUID().toString() }
        val now = Timestamp.now()
        val saved = slot.copy(
            id = id,
            userId = userId,
            title = title,
            subject = subject,
            notes = slot.notes.trim().take(500),
            dayOfWeek = slot.dayOfWeek.coerceIn(1L, 7L),
            hour = slot.hour.coerceIn(0L, 23L),
            minute = slot.minute.coerceIn(0L, 59L),
            durationMinutes = slot.durationMinutes.coerceIn(5L, 360L),
            createdAt = slot.createdAt ?: now,
            updatedAt = now
        )
        mutex.withLock {
            val filtered = timetableFlow.value.filterNot { it.id == id }
            timetableFlow.value = (filtered + saved).sortedWith(
                compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.hour }.thenBy { it.minute }
            )
            persistLocked()
        }
        saved
    }

    override suspend fun saveTimetableSlotsBatch(
        userId: String,
        slots: List<TimetableSlot>
    ): Result<List<TimetableSlot>> = runCatching {
        val now = Timestamp.now()
        val saved = slots.take(21).mapNotNull { slot ->
            val title = slot.title.trim().take(120)
            val subject = slot.subject.trim().take(60)
            if (title.isEmpty() || subject.isEmpty()) return@mapNotNull null
            slot.copy(
                id = UUID.randomUUID().toString(),
                userId = userId,
                title = title,
                subject = subject,
                notes = slot.notes.trim().take(500),
                dayOfWeek = slot.dayOfWeek.coerceIn(1L, 7L),
                hour = slot.hour.coerceIn(0L, 23L),
                minute = slot.minute.coerceIn(0L, 59L),
                durationMinutes = slot.durationMinutes.coerceIn(5L, 360L),
                completedToday = false,
                createdAt = now,
                updatedAt = now
            )
        }
        mutex.withLock {
            timetableFlow.value = (timetableFlow.value + saved).sortedWith(
                compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.hour }.thenBy { it.minute }
            )
            persistLocked()
        }
        saved
    }

    override suspend fun toggleSlotCompleted(
        userId: String,
        slotId: String,
        completedToday: Boolean
    ): Result<Unit> = runCatching {
        mutex.withLock {
            timetableFlow.value = timetableFlow.value.map { slot ->
                if (slot.id == slotId) {
                    slot.copy(completedToday = completedToday, updatedAt = Timestamp.now())
                } else {
                    slot
                }
            }
            persistLocked()
        }
    }

    override suspend fun toggleSlotReminder(
        userId: String,
        slotId: String,
        reminderEnabled: Boolean
    ): Result<Unit> = runCatching {
        mutex.withLock {
            timetableFlow.value = timetableFlow.value.map { slot ->
                if (slot.id == slotId) {
                    slot.copy(reminderEnabled = reminderEnabled, updatedAt = Timestamp.now())
                } else {
                    slot
                }
            }
            persistLocked()
        }
    }

    override suspend fun deleteTimetableSlot(userId: String, slotId: String): Result<Unit> = runCatching {
        mutex.withLock {
            timetableFlow.value = timetableFlow.value.filterNot { it.id == slotId }
            persistLocked()
        }
    }

    override fun observeStudySessions(userId: String): Flow<List<StudySession>> = sessionsFlow

    override suspend fun logStudySession(
        userId: String,
        subject: String,
        activityType: String,
        durationMinutes: Int
    ): Result<Unit> = runCatching {
        val safeType = when (activityType) {
            "CONCEPT", "FLASHCARDS", "QUIZ", "TIMETABLE" -> activityType
            else -> "CONCEPT"
        }
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val session = StudySession(
            id = UUID.randomUUID().toString(),
            userId = userId,
            subject = subject.trim().ifEmpty { "General" }.take(60),
            activityType = safeType,
            durationMinutes = durationMinutes.coerceIn(1, 360).toLong(),
            dateKey = dateKey,
            createdAt = Timestamp.now()
        )
        mutex.withLock {
            sessionsFlow.value = listOf(session) + sessionsFlow.value
            persistLocked()
        }
    }

    private suspend fun persistLocked() {
        withContext(Dispatchers.IO) {
            runCatching {
                val root = JSONObject().apply {
                    profileFlow.value?.let { p ->
                        put("profile", JSONObject().apply {
                            put("id", p.id)
                            put("userId", p.userId)
                            put("displayName", p.displayName)
                            put("dailyGoalMinutes", p.dailyGoalMinutes)
                        })
                    }
                    put("concepts", JSONArray().apply {
                        conceptsFlow.value.forEach { c ->
                            put(JSONObject().apply {
                                put("id", c.id)
                                put("userId", c.userId)
                                put("title", c.title)
                                put("subject", c.subject)
                                put("difficulty", c.difficulty)
                                put("summary", c.summary)
                                put("analogy", c.analogy)
                                put("keyPoints", JSONArray(c.keyPoints))
                                put("pitfalls", JSONArray(c.pitfalls))
                                put("visualNodes", JSONArray().apply {
                                    c.visualNodes.forEach { n ->
                                        put(JSONObject().apply {
                                            put("id", n.id)
                                            put("label", n.label)
                                            put("role", n.role)
                                            put("detail", n.detail)
                                            put("tier", n.tier)
                                        })
                                    }
                                })
                                put("visualEdges", JSONArray().apply {
                                    c.visualEdges.forEach { e ->
                                        put(JSONObject().apply {
                                            put("fromId", e.fromId)
                                            put("toId", e.toId)
                                            put("relation", e.relation)
                                        })
                                    }
                                })
                                put("masteryPercent", c.masteryPercent)
                                put("createdAtMs", c.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                            })
                        }
                    })
                    put("decks", JSONArray().apply {
                        decksFlow.value.forEach { d ->
                            put(JSONObject().apply {
                                put("id", d.id)
                                put("userId", d.userId)
                                put("title", d.title)
                                put("subject", d.subject)
                                put("description", d.description)
                                put("cardCount", d.cardCount)
                                put("masteredCount", d.masteredCount)
                                put("createdAtMs", d.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                            })
                        }
                    })
                    put("cardsByDeck", JSONObject().apply {
                        cardsByDeckFlow.value.forEach { (deckId, list) ->
                            put(deckId, JSONArray().apply {
                                list.forEach { card ->
                                    put(JSONObject().apply {
                                        put("id", card.id)
                                        put("userId", card.userId)
                                        put("deckId", card.deckId)
                                        put("front", card.front)
                                        put("back", card.back)
                                        put("hint", card.hint)
                                        put("mastered", card.mastered)
                                        put("reviewCount", card.reviewCount)
                                    })
                                }
                            })
                        }
                    })
                    put("quizzes", JSONArray().apply {
                        quizzesFlow.value.forEach { q ->
                            put(JSONObject().apply {
                                put("id", q.id)
                                put("userId", q.userId)
                                put("topic", q.topic)
                                put("subject", q.subject)
                                put("difficulty", q.difficulty)
                                put("totalQuestions", q.totalQuestions)
                                put("correctCount", q.correctCount)
                                put("scorePercent", q.scorePercent)
                                put("durationSeconds", q.durationSeconds)
                                put("createdAtMs", q.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                            })
                        }
                    })
                    put("timetable", JSONArray().apply {
                        timetableFlow.value.forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id)
                                put("userId", s.userId)
                                put("title", s.title)
                                put("subject", s.subject)
                                put("notes", s.notes)
                                put("dayOfWeek", s.dayOfWeek)
                                put("hour", s.hour)
                                put("minute", s.minute)
                                put("durationMinutes", s.durationMinutes)
                                put("reminderEnabled", s.reminderEnabled)
                                put("completedToday", s.completedToday)
                            })
                        }
                    })
                    put("sessions", JSONArray().apply {
                        sessionsFlow.value.forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id)
                                put("userId", s.userId)
                                put("subject", s.subject)
                                put("activityType", s.activityType)
                                put("durationMinutes", s.durationMinutes)
                                put("dateKey", s.dateKey)
                                put("createdAtMs", s.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                            })
                        }
                    })
                }
                storeFile.writeText(root.toString())
            }.onFailure { err ->
                Log.w(TAG, "Failed to persist guest study store", err)
            }
        }
    }

    private fun loadFromDisk() {
        if (!storeFile.exists()) return
        runCatching {
            val root = JSONObject(storeFile.readText())
            root.optJSONObject("profile")?.let { p ->
                profileFlow.value = UserProfile(
                    id = p.optString("id"),
                    userId = p.optString("userId"),
                    displayName = p.optString("displayName", "Guest Learner"),
                    email = null,
                    dailyGoalMinutes = p.optLong("dailyGoalMinutes", 60L)
                )
            }
            root.optJSONArray("concepts")?.let { arr ->
                conceptsFlow.value = (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val nodesArr = o.optJSONArray("visualNodes")
                    val nodes = if (nodesArr != null) {
                        (0 until nodesArr.length()).mapNotNull { nIdx ->
                            nodesArr.optJSONObject(nIdx)?.let { n ->
                                VisualNode(
                                    id = n.optString("id"),
                                    label = n.optString("label"),
                                    role = n.optString("role"),
                                    detail = n.optString("detail"),
                                    tier = n.optLong("tier", 0L)
                                )
                            }
                        }
                    } else emptyList()
                    val edgesArr = o.optJSONArray("visualEdges")
                    val edges = if (edgesArr != null) {
                        (0 until edgesArr.length()).mapNotNull { eIdx ->
                            edgesArr.optJSONObject(eIdx)?.let { e ->
                                VisualEdge(
                                    fromId = e.optString("fromId"),
                                    toId = e.optString("toId"),
                                    relation = e.optString("relation")
                                )
                            }
                        }
                    } else emptyList()
                    val kpArr = o.optJSONArray("keyPoints")
                    val keyPoints = if (kpArr != null) {
                        (0 until kpArr.length()).map { kpArr.optString(it) }
                    } else emptyList()
                    val pitArr = o.optJSONArray("pitfalls")
                    val pitfalls = if (pitArr != null) {
                        (0 until pitArr.length()).map { pitArr.optString(it) }
                    } else emptyList()
                    val ts = o.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }
                    StudyConcept(
                        id = o.optString("id"),
                        userId = o.optString("userId"),
                        title = o.optString("title"),
                        subject = o.optString("subject"),
                        difficulty = o.optString("difficulty", "Intermediate"),
                        summary = o.optString("summary"),
                        analogy = o.optString("analogy"),
                        keyPoints = keyPoints,
                        pitfalls = pitfalls,
                        visualNodes = nodes,
                        visualEdges = edges,
                        masteryPercent = o.optLong("masteryPercent", 0L),
                        createdAt = ts,
                        updatedAt = ts
                    )
                }
            }
            root.optJSONArray("decks")?.let { arr ->
                decksFlow.value = (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val ts = o.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }
                    FlashcardDeck(
                        id = o.optString("id"),
                        userId = o.optString("userId"),
                        title = o.optString("title"),
                        subject = o.optString("subject"),
                        description = o.optString("description"),
                        cardCount = o.optLong("cardCount", 0L),
                        masteredCount = o.optLong("masteredCount", 0L),
                        createdAt = ts,
                        updatedAt = ts
                    )
                }
            }
            root.optJSONObject("cardsByDeck")?.let { obj ->
                val map = mutableMapOf<String, List<Flashcard>>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val deckId = keys.next()
                    val arr = obj.optJSONArray(deckId) ?: continue
                    map[deckId] = (0 until arr.length()).mapNotNull { idx ->
                        val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                        Flashcard(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            deckId = o.optString("deckId"),
                            front = o.optString("front"),
                            back = o.optString("back"),
                            hint = o.optString("hint"),
                            mastered = o.optBoolean("mastered", false),
                            reviewCount = o.optLong("reviewCount", 0L)
                        )
                    }
                }
                cardsByDeckFlow.value = map
            }
            root.optJSONArray("quizzes")?.let { arr ->
                quizzesFlow.value = (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val ts = o.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }
                    QuizAttempt(
                        id = o.optString("id"),
                        userId = o.optString("userId"),
                        topic = o.optString("topic"),
                        subject = o.optString("subject"),
                        difficulty = o.optString("difficulty", "Medium"),
                        totalQuestions = o.optLong("totalQuestions", 0L),
                        correctCount = o.optLong("correctCount", 0L),
                        scorePercent = o.optLong("scorePercent", 0L),
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        createdAt = ts
                    )
                }
            }
            root.optJSONArray("timetable")?.let { arr ->
                timetableFlow.value = (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    TimetableSlot(
                        id = o.optString("id"),
                        userId = o.optString("userId"),
                        title = o.optString("title"),
                        subject = o.optString("subject"),
                        notes = o.optString("notes"),
                        dayOfWeek = o.optLong("dayOfWeek", 1L),
                        hour = o.optLong("hour", 9L),
                        minute = o.optLong("minute", 0L),
                        durationMinutes = o.optLong("durationMinutes", 45L),
                        reminderEnabled = o.optBoolean("reminderEnabled", true),
                        completedToday = o.optBoolean("completedToday", false)
                    )
                }
            }
            root.optJSONArray("sessions")?.let { arr ->
                sessionsFlow.value = (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val ts = o.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }
                    StudySession(
                        id = o.optString("id"),
                        userId = o.optString("userId"),
                        subject = o.optString("subject"),
                        activityType = o.optString("activityType", "CONCEPT"),
                        durationMinutes = o.optLong("durationMinutes", 10L),
                        dateKey = o.optString("dateKey"),
                        createdAt = ts
                    )
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load guest study store from disk", err)
        }
    }

    private companion object {
        const val TAG = "GuestStudyRepository"
    }
}
