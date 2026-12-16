package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val dailyGoalMinutes: Long = 60L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VisualNode(
    val id: String = "",
    val label: String = "",
    val role: String = "",
    val detail: String = "",
    val tier: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class VisualEdge(
    val fromId: String = "",
    val toId: String = "",
    val relation: String = ""
)

@Keep
@IgnoreExtraProperties
data class StudyConcept(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val difficulty: String = "Intermediate",
    val summary: String = "",
    val analogy: String = "",
    val keyPoints: List<String> = emptyList(),
    val pitfalls: List<String> = emptyList(),
    val visualNodes: List<VisualNode> = emptyList(),
    val visualEdges: List<VisualEdge> = emptyList(),
    val masteryPercent: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FlashcardDeck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val description: String = "",
    val cardCount: Long = 0L,
    val masteredCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Flashcard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deckId: String = "",
    val front: String = "",
    val back: String = "",
    val hint: String = "",
    val mastered: Boolean = false,
    val reviewCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val topic: String = "",
    val subject: String = "",
    val difficulty: String = "Medium",
    val totalQuestions: Long = 0L,
    val correctCount: Long = 0L,
    val scorePercent: Long = 0L,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimetableSlot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val notes: String = "",
    val dayOfWeek: Long = 1L,
    val hour: Long = 9L,
    val minute: Long = 0L,
    val durationMinutes: Long = 45L,
    val reminderEnabled: Boolean = true,
    val completedToday: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudySession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val activityType: String = "CONCEPT",
    val durationMinutes: Long = 10L,
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class StudyInsight(
    val headline: String,
    val strengths: List<String>,
    val focusAreas: List<String>,
    val recommendedAction: String
)

data class ChatMessage(
    val isUser: Boolean,
    val text: String,
    val attachedSourceName: String? = null,
    val attachedSourceKind: SourceKind? = null,
    val audioOverview: AudioOverview? = null,
    val videoOverview: VideoOverview? = null
)
