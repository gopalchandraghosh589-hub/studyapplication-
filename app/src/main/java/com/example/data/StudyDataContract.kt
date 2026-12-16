package com.example.data

import com.example.data.model.Flashcard
import com.example.data.model.FlashcardDeck
import com.example.data.model.QuizAttempt
import com.example.data.model.StudyConcept
import com.example.data.model.StudySession
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface StudyDataRepository {
    fun observeProfile(userId: String): Flow<UserProfile?>
    suspend fun ensureUserProfile(userId: String, displayName: String, email: String?): Result<Unit>
    suspend fun updateDailyGoal(userId: String, minutes: Long): Result<Unit>

    fun observeConcepts(userId: String): Flow<List<StudyConcept>>
    suspend fun createConcept(userId: String, concept: StudyConcept): Result<String>
    suspend fun updateConceptMastery(userId: String, conceptId: String, masteryPercent: Long): Result<Unit>
    suspend fun deleteConcept(userId: String, conceptId: String): Result<Unit>

    fun observeDecks(userId: String): Flow<List<FlashcardDeck>>
    fun observeCards(userId: String, deckId: String): Flow<List<Flashcard>>
    suspend fun createDeckWithCards(
        userId: String,
        title: String,
        subject: String,
        description: String,
        cards: List<Triple<String, String, String>>
    ): Result<String>
    suspend fun addCardToDeck(
        userId: String,
        deckId: String,
        front: String,
        back: String,
        hint: String
    ): Result<Unit>
    suspend fun recordCardReview(
        userId: String,
        deckId: String,
        card: Flashcard,
        mastered: Boolean
    ): Result<Unit>
    suspend fun deleteDeck(userId: String, deckId: String): Result<Unit>

    fun observeQuizAttempts(userId: String): Flow<List<QuizAttempt>>
    suspend fun saveQuizAttempt(
        userId: String,
        topic: String,
        subject: String,
        difficulty: String,
        totalQuestions: Int,
        correctCount: Int,
        durationSeconds: Int
    ): Result<Unit>

    fun observeTimetableSlots(userId: String): Flow<List<TimetableSlot>>
    suspend fun saveTimetableSlot(userId: String, slot: TimetableSlot): Result<TimetableSlot>
    suspend fun saveTimetableSlotsBatch(userId: String, slots: List<TimetableSlot>): Result<List<TimetableSlot>>
    suspend fun toggleSlotCompleted(userId: String, slotId: String, completedToday: Boolean): Result<Unit>
    suspend fun toggleSlotReminder(userId: String, slotId: String, reminderEnabled: Boolean): Result<Unit>
    suspend fun deleteTimetableSlot(userId: String, slotId: String): Result<Unit>

    fun observeStudySessions(userId: String): Flow<List<StudySession>>
    suspend fun logStudySession(
        userId: String,
        subject: String,
        activityType: String,
        durationMinutes: Int
    ): Result<Unit>
}
