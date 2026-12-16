package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.Flashcard
import com.example.data.model.FlashcardDeck
import com.example.data.model.QuizAttempt
import com.example.data.model.StudyConcept
import com.example.data.model.StudySession
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class StudyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : StudyDataRepository {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.handleSnapshotErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- User Profile ---

    override fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleSnapshotErrors(userId, OperationType.GET, path)
        )
    }

    override suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val safeName = displayName.trim().ifEmpty { "Learner" }.take(80)
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "dailyGoalMinutes" to 60L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!email.isNullOrBlank()) {
                    payload["email"] = email.trim().take(160)
                }
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateDailyGoal(userId: String, minutes: Long): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val clamped = minutes.coerceIn(5L, 720L)
            userDoc(uid).update(
                mapOf(
                    "dailyGoalMinutes" to clamped,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Concepts ---

    override fun observeConcepts(userId: String): Flow<List<StudyConcept>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/concepts"
        emitAll(
            userDoc(userId).collection("concepts")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StudyConcept::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleSnapshotErrors(userId, OperationType.LIST, path)
        )
    }

    override suspend fun createConcept(userId: String, concept: StudyConcept): Result<String> {
        var path = "users/$userId/concepts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val title = concept.title.trim().take(120)
            val subject = concept.subject.trim().take(60)
            require(title.isNotEmpty()) { "Concept title cannot be empty" }
            require(subject.isNotEmpty()) { "Subject cannot be empty" }

            val difficulty = when (concept.difficulty) {
                "Beginner", "Intermediate", "Advanced" -> concept.difficulty
                else -> "Intermediate"
            }

            val docRef = userDoc(uid).collection("concepts").document()
            path = docRef.path

            val nodesPayload = concept.visualNodes.take(16).map { node ->
                mapOf(
                    "id" to node.id.take(40),
                    "label" to node.label.take(80),
                    "role" to node.role.take(40),
                    "detail" to node.detail.take(300),
                    "tier" to node.tier.coerceIn(0L, 4L)
                )
            }
            val edgesPayload = concept.visualEdges.take(24).map { edge ->
                mapOf(
                    "fromId" to edge.fromId.take(40),
                    "toId" to edge.toId.take(40),
                    "relation" to edge.relation.take(80)
                )
            }

            val payload = mapOf(
                "userId" to uid,
                "title" to title,
                "subject" to subject,
                "difficulty" to difficulty,
                "summary" to concept.summary.trim().ifEmpty { "Core concept overview." }.take(4000),
                "analogy" to concept.analogy.trim().take(1500),
                "keyPoints" to concept.keyPoints.take(15).map { it.trim().take(300) },
                "pitfalls" to concept.pitfalls.take(10).map { it.trim().take(300) },
                "visualNodes" to nodesPayload,
                "visualEdges" to edgesPayload,
                "masteryPercent" to concept.masteryPercent.coerceIn(0L, 100L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateConceptMastery(
        userId: String,
        conceptId: String,
        masteryPercent: Long
    ): Result<Unit> {
        val path = "users/$userId/concepts/$conceptId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(conceptId.isNotBlank())
            userDoc(uid).collection("concepts").document(conceptId).update(
                mapOf(
                    "masteryPercent" to masteryPercent.coerceIn(0L, 100L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteConcept(userId: String, conceptId: String): Result<Unit> {
        val path = "users/$userId/concepts/$conceptId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("concepts").document(conceptId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Flashcard Decks & Cards ---

    override fun observeDecks(userId: String): Flow<List<FlashcardDeck>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/decks"
        emitAll(
            userDoc(userId).collection("decks")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(FlashcardDeck::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleSnapshotErrors(userId, OperationType.LIST, path)
        )
    }

    override fun observeCards(userId: String, deckId: String): Flow<List<Flashcard>> = flow {
        require(userId.isNotBlank() && deckId.isNotBlank())
        val path = "users/$userId/decks/$deckId/cards"
        emitAll(
            userDoc(userId).collection("decks").document(deckId).collection("cards")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(Flashcard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleSnapshotErrors(userId, OperationType.LIST, path)
        )
    }

    override suspend fun createDeckWithCards(
        userId: String,
        title: String,
        subject: String,
        description: String,
        cards: List<Triple<String, String, String>>
    ): Result<String> {
        var path = "users/$userId/decks"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeTitle = title.trim().take(120)
            val safeSubject = subject.trim().take(60)
            require(safeTitle.isNotEmpty()) { "Deck title cannot be empty" }
            require(safeSubject.isNotEmpty()) { "Deck subject cannot be empty" }

            val deckRef = userDoc(uid).collection("decks").document()
            path = deckRef.path
            val batch = db.batch()
            val boundedCards = cards.take(50).filter { it.first.isNotBlank() && it.second.isNotBlank() }

            batch.set(
                deckRef,
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "subject" to safeSubject,
                    "description" to description.trim().take(500),
                    "cardCount" to boundedCards.size.toLong(),
                    "masteredCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            for ((front, back, hint) in boundedCards) {
                val cardRef = deckRef.collection("cards").document()
                batch.set(
                    cardRef,
                    mapOf(
                        "userId" to uid,
                        "deckId" to deckRef.id,
                        "front" to front.trim().take(1000),
                        "back" to back.trim().take(2000),
                        "hint" to hint.trim().take(500),
                        "mastered" to false,
                        "reviewCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(deckRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun addCardToDeck(
        userId: String,
        deckId: String,
        front: String,
        back: String,
        hint: String
    ): Result<Unit> {
        val path = "users/$userId/decks/$deckId/cards"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(front.isNotBlank() && back.isNotBlank())
            val deckRef = userDoc(uid).collection("decks").document(deckId)
            val cardRef = deckRef.collection("cards").document()
            val batch = db.batch()
            batch.set(
                cardRef,
                mapOf(
                    "userId" to uid,
                    "deckId" to deckId,
                    "front" to front.trim().take(1000),
                    "back" to back.trim().take(2000),
                    "hint" to hint.trim().take(500),
                    "mastered" to false,
                    "reviewCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                deckRef,
                mapOf(
                    "cardCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordCardReview(
        userId: String,
        deckId: String,
        card: Flashcard,
        mastered: Boolean
    ): Result<Unit> {
        val path = "users/$userId/decks/$deckId/cards/${card.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val deckRef = userDoc(uid).collection("decks").document(deckId)
            val cardRef = deckRef.collection("cards").document(card.id)
            val deltaMastered = when {
                !card.mastered && mastered -> 1L
                card.mastered && !mastered -> -1L
                else -> 0L
            }
            val batch = db.batch()
            batch.update(
                cardRef,
                mapOf(
                    "mastered" to mastered,
                    "reviewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (deltaMastered != 0L) {
                // Keep masteredCount safely >= 0
                val deckSnap = deckRef.get().await()
                val currentMastered = (deckSnap.getLong("masteredCount") ?: 0L)
                val nextMastered = (currentMastered + deltaMastered).coerceIn(0L, 500L)
                batch.update(
                    deckRef,
                    mapOf(
                        "masteredCount" to nextMastered,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDeck(userId: String, deckId: String): Result<Unit> {
        val path = "users/$userId/decks/$deckId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val deckRef = userDoc(uid).collection("decks").document(deckId)
            val cardsSnap = deckRef.collection("cards").get().await()
            val batch = db.batch()
            cardsSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(deckRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Quiz Attempts ---

    override fun observeQuizAttempts(userId: String): Flow<List<QuizAttempt>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/quiz_attempts"
        emitAll(
            userDoc(userId).collection("quiz_attempts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(QuizAttempt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleSnapshotErrors(userId, OperationType.LIST, path)
        )
    }

    override suspend fun saveQuizAttempt(
        userId: String,
        topic: String,
        subject: String,
        difficulty: String,
        totalQuestions: Int,
        correctCount: Int,
        durationSeconds: Int
    ): Result<Unit> {
        var path = "users/$userId/quiz_attempts"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val total = totalQuestions.coerceIn(1, 50)
            val correct = correctCount.coerceIn(0, total)
            val scorePercent = ((correct.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            val safeDiff = when (difficulty) {
                "Easy", "Medium", "Hard" -> difficulty
                else -> "Medium"
            }
            val docRef = userDoc(uid).collection("quiz_attempts").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "topic" to topic.trim().ifEmpty { "General Quiz" }.take(140),
                    "subject" to subject.trim().ifEmpty { "General" }.take(60),
                    "difficulty" to safeDiff,
                    "totalQuestions" to total.toLong(),
                    "correctCount" to correct.toLong(),
                    "scorePercent" to scorePercent.toLong(),
                    "durationSeconds" to durationSeconds.coerceIn(0, 7200).toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Timetable Slots ---

    override fun observeTimetableSlots(userId: String): Flow<List<TimetableSlot>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/timetable_slots"
        emitAll(
            userDoc(userId).collection("timetable_slots")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TimetableSlot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.hour }.thenBy { it.minute })
                }
                .handleSnapshotErrors(userId, OperationType.LIST, path)
        )
    }

    override suspend fun saveTimetableSlot(userId: String, slot: TimetableSlot): Result<TimetableSlot> {
        var path = "users/$userId/timetable_slots"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val title = slot.title.trim().take(120)
            val subject = slot.subject.trim().take(60)
            require(title.isNotEmpty()) { "Slot title cannot be empty" }
            require(subject.isNotEmpty()) { "Subject cannot be empty" }

            val col = userDoc(uid).collection("timetable_slots")
            val docRef = if (slot.id.isNotBlank()) col.document(slot.id) else col.document()
            path = docRef.path

            val day = slot.dayOfWeek.coerceIn(1L, 7L)
            val hour = slot.hour.coerceIn(0L, 23L)
            val minute = slot.minute.coerceIn(0L, 59L)
            val duration = slot.durationMinutes.coerceIn(5L, 360L)
            val notes = slot.notes.trim().take(500)

            if (slot.id.isNotBlank()) {
                docRef.update(
                    mapOf(
                        "title" to title,
                        "subject" to subject,
                        "notes" to notes,
                        "dayOfWeek" to day,
                        "hour" to hour,
                        "minute" to minute,
                        "durationMinutes" to duration,
                        "reminderEnabled" to slot.reminderEnabled,
                        "completedToday" to slot.completedToday,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "subject" to subject,
                        "notes" to notes,
                        "dayOfWeek" to day,
                        "hour" to hour,
                        "minute" to minute,
                        "durationMinutes" to duration,
                        "reminderEnabled" to slot.reminderEnabled,
                        "completedToday" to slot.completedToday,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(slot.copy(id = docRef.id, userId = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveTimetableSlotsBatch(userId: String, slots: List<TimetableSlot>): Result<List<TimetableSlot>> {
        val path = "users/$userId/timetable_slots"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val col = userDoc(uid).collection("timetable_slots")
            val batch = db.batch()
            val saved = mutableListOf<TimetableSlot>()
            for (slot in slots.take(21)) {
                val title = slot.title.trim().take(120)
                val subject = slot.subject.trim().take(60)
                if (title.isEmpty() || subject.isEmpty()) continue
                val docRef = col.document()
                val day = slot.dayOfWeek.coerceIn(1L, 7L)
                val hour = slot.hour.coerceIn(0L, 23L)
                val minute = slot.minute.coerceIn(0L, 59L)
                val duration = slot.durationMinutes.coerceIn(5L, 360L)
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "subject" to subject,
                        "notes" to slot.notes.trim().take(500),
                        "dayOfWeek" to day,
                        "hour" to hour,
                        "minute" to minute,
                        "durationMinutes" to duration,
                        "reminderEnabled" to slot.reminderEnabled,
                        "completedToday" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                saved.add(slot.copy(id = docRef.id, userId = uid, dayOfWeek = day, hour = hour, minute = minute, durationMinutes = duration))
            }
            batch.commit().await()
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleSlotCompleted(userId: String, slotId: String, completedToday: Boolean): Result<Unit> {
        val path = "users/$userId/timetable_slots/$slotId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("timetable_slots").document(slotId).update(
                mapOf(
                    "completedToday" to completedToday,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleSlotReminder(userId: String, slotId: String, reminderEnabled: Boolean): Result<Unit> {
        val path = "users/$userId/timetable_slots/$slotId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("timetable_slots").document(slotId).update(
                mapOf(
                    "reminderEnabled" to reminderEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTimetableSlot(userId: String, slotId: String): Result<Unit> {
        val path = "users/$userId/timetable_slots/$slotId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("timetable_slots").document(slotId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Study Sessions (Progress Analytics) ---

    override fun observeStudySessions(userId: String): Flow<List<StudySession>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/study_sessions"
        emitAll(
            userDoc(userId).collection("study_sessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StudySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleSnapshotErrors(userId, OperationType.LIST, path)
        )
    }

    override suspend fun logStudySession(
        userId: String,
        subject: String,
        activityType: String,
        durationMinutes: Int
    ): Result<Unit> {
        var path = "users/$userId/study_sessions"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeType = when (activityType) {
                "CONCEPT", "FLASHCARDS", "QUIZ", "TIMETABLE" -> activityType
                else -> "CONCEPT"
            }
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val docRef = userDoc(uid).collection("study_sessions").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "subject" to subject.trim().ifEmpty { "General" }.take(60),
                    "activityType" to safeType,
                    "durationMinutes" to durationMinutes.coerceIn(1, 360).toLong(),
                    "dateKey" to dateKey,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
