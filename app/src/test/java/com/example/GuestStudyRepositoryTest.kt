package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.GuestStudyRepository
import com.example.data.model.StudyConcept
import com.example.data.model.TimetableSlot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuestStudyRepositoryTest {

    private lateinit var context: Context

    @Before
    fun cleanStore() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "guest_study_store.json").delete()
    }

    @Test
    fun `guest repository persists profile concepts decks quizzes and timetable locally`() = runBlocking {
        val repo = GuestStudyRepository(context)
        val guestId = "guest_local"

        assertTrue(repo.ensureUserProfile(guestId, "Guest Learner", null).isSuccess)
        assertTrue(repo.updateDailyGoal(guestId, 90L).isSuccess)

        val conceptResult = repo.createConcept(
            guestId,
            StudyConcept(
                title = "Neural Networks",
                subject = "Machine Learning",
                summary = "Layered function approximators trained with backpropagation.",
                analogy = "Like tuning dials across a cascade of filters."
            )
        )
        assertTrue(conceptResult.isSuccess)
        val conceptId = conceptResult.getOrThrow()
        assertTrue(repo.updateConceptMastery(guestId, conceptId, 80L).isSuccess)

        val deckResult = repo.createDeckWithCards(
            userId = guestId,
            title = "ML Core",
            subject = "Machine Learning",
            description = "Foundational terms",
            cards = listOf(Triple("What is ReLU?", "max(0, x)", "Rectified linear unit"))
        )
        assertTrue(deckResult.isSuccess)
        val deckId = deckResult.getOrThrow()

        assertTrue(
            repo.saveQuizAttempt(
                userId = guestId,
                topic = "Neural Networks",
                subject = "Machine Learning",
                difficulty = "Intermediate",
                totalQuestions = 5,
                correctCount = 4,
                durationSeconds = 45
            ).isSuccess
        )

        val slotResult = repo.saveTimetableSlot(
            userId = guestId,
            slot = TimetableSlot(
                title = "Evening ML Review",
                subject = "Machine Learning",
                dayOfWeek = 1L,
                hour = 19L,
                minute = 0L,
                durationMinutes = 45L
            )
        )
        assertTrue(slotResult.isSuccess)

        // Recreate repository from disk to verify persistence across sessions
        val reloaded = GuestStudyRepository(context)
        val profile = reloaded.observeProfile(guestId).first()
        assertEquals("Guest Learner", profile?.displayName)
        assertEquals(90L, profile?.dailyGoalMinutes)

        val concepts = reloaded.observeConcepts(guestId).first()
        assertEquals(1, concepts.size)
        assertEquals(80L, concepts.first().masteryPercent)

        val decks = reloaded.observeDecks(guestId).first()
        assertEquals(1, decks.size)
        val cards = reloaded.observeCards(guestId, deckId).first()
        assertEquals(1, cards.size)

        val attempts = reloaded.observeQuizAttempts(guestId).first()
        assertEquals(1, attempts.size)
        assertEquals(4L, attempts.first().correctCount)

        val slots = reloaded.observeTimetableSlots(guestId).first()
        assertEquals(1, slots.size)
        assertEquals("Evening ML Review", slots.first().title)
    }
}
