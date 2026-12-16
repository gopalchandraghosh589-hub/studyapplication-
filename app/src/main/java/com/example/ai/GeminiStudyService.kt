package com.example.ai

import android.util.Log
import com.example.data.model.AudioOverview
import com.example.data.model.AudioSegment
import com.example.data.model.ChatMessage
import com.example.data.model.QuizQuestion
import com.example.data.model.StudyConcept
import com.example.data.model.StudyInsight
import com.example.data.model.StudySource
import com.example.data.model.TimetableSlot
import com.example.data.model.VideoOverview
import com.example.data.model.VideoScene
import com.example.data.model.VisualEdge
import com.example.data.model.VisualNode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiStudyService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedFlashcardItem(
    val front: String,
    val back: String,
    val hint: String
)

class GeminiStudyService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        val result = buffer.toString()
        require(result.isNotBlank()) { "Gemini returned an empty response." }
        result
    }

    private suspend fun streamStructuredJsonContent(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: Content
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        val result = buffer.toString()
        require(result.isNotBlank()) { "Gemini returned an empty response." }
        result
    }

    private fun buildSourcePromptContent(
        source: StudySource,
        instructionText: String
    ): Content = content {
        val textBody = source.textContent
        val bytesBody = source.inlineBytes
        if (!textBody.isNullOrBlank()) {
            text("Attached Source (${source.displayName}, ${source.kind.label}):\n$textBody\n\n$instructionText")
        } else if (bytesBody != null && bytesBody.isNotEmpty()) {
            inlineData(bytesBody, source.mimeType)
            text("Attached Source: ${source.displayName} (${source.kind.label}).\n$instructionText")
        } else {
            text("Source: ${source.displayName}.\n$instructionText")
        }
    }

    // --- 1. Concept Breakdown & Visual Diagram ---

    private val conceptSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Refined title of the concept"),
            "subject" to Schema.string(description = "Academic subject category"),
            "summary" to Schema.string(description = "Clear, structured 2-3 paragraph explanation"),
            "analogy" to Schema.string(description = "Memorable real-world analogy"),
            "keyPoints" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 essential principles or takeaways"
            ),
            "pitfalls" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 common misconceptions to avoid"
            ),
            "visualNodes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Short unique node ID like n1, n2"),
                        "label" to Schema.string(description = "Concise 2-4 word node label"),
                        "role" to Schema.string(description = "Core, Pillar, Mechanism, or Application"),
                        "detail" to Schema.string(description = "1-2 sentence explanation when node is tapped"),
                        "tier" to Schema.integer(description = "Hierarchy level 0 (root), 1 (branches), or 2 (leaves)")
                    )
                ),
                description = "6 to 8 nodes representing the concept visually"
            ),
            "visualEdges" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "fromId" to Schema.string(description = "Source node id"),
                        "toId" to Schema.string(description = "Target node id"),
                        "relation" to Schema.string(description = "Short 1-3 word relationship label")
                    )
                ),
                description = "Directed connections linking the visual nodes"
            )
        )
    )

    private fun conceptModelConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = conceptSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryConceptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = conceptModelConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackConceptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = conceptModelConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun analyzeConcept(
        userId: String,
        topic: String,
        subject: String,
        difficulty: String
    ): StudyConcept {
        val prompt = """
            Teach the concept "$topic" in the subject "$subject" tailored for a $difficulty level learner.
            Provide a lucid summary, an intuitive real-world analogy, key takeaways, common pitfalls,
            and a clean 6-to-8 node visual concept map across tiers 0 (1 root node), 1 (2-3 pillar nodes), and 2 (3-4 detail/application nodes) with directed edges.
        """.trimIndent()

        val jsonText = streamStructuredJson(primaryConceptModel, fallbackConceptModel, prompt)
        val json = JSONObject(jsonText)

        val keyPointsArr = json.optJSONArray("keyPoints")
        val keyPoints = if (keyPointsArr != null) {
            (0 until keyPointsArr.length()).mapNotNull { keyPointsArr.optString(it).takeIf { s -> s.isNotBlank() } }
        } else emptyList()

        val pitfallsArr = json.optJSONArray("pitfalls")
        val pitfalls = if (pitfallsArr != null) {
            (0 until pitfallsArr.length()).mapNotNull { pitfallsArr.optString(it).takeIf { s -> s.isNotBlank() } }
        } else emptyList()

        val nodesArr = json.optJSONArray("visualNodes")
        val nodes = if (nodesArr != null) {
            (0 until nodesArr.length()).map { idx ->
                val obj = nodesArr.getJSONObject(idx)
                VisualNode(
                    id = obj.optString("id", "n${idx + 1}").ifBlank { "n${idx + 1}" },
                    label = obj.optString("label", "Concept").take(80),
                    role = obj.optString("role", "Pillar").take(40),
                    detail = obj.optString("detail", "").take(300),
                    tier = obj.optLong("tier", if (idx == 0) 0L else 1L).coerceIn(0L, 2L)
                )
            }
        } else emptyList()

        val edgesArr = json.optJSONArray("visualEdges")
        val edges = if (edgesArr != null) {
            (0 until edgesArr.length()).map { idx ->
                val obj = edgesArr.getJSONObject(idx)
                VisualEdge(
                    fromId = obj.optString("fromId", ""),
                    toId = obj.optString("toId", ""),
                    relation = obj.optString("relation", "relates to").take(80)
                )
            }.filter { it.fromId.isNotBlank() && it.toId.isNotBlank() }
        } else emptyList()

        return StudyConcept(
            userId = userId,
            title = json.optString("title", topic).ifBlank { topic }.take(120),
            subject = json.optString("subject", subject).ifBlank { subject }.take(60),
            difficulty = difficulty,
            summary = json.optString("summary", "").take(4000),
            analogy = json.optString("analogy", "").take(1500),
            keyPoints = keyPoints.take(15),
            pitfalls = pitfalls.take(10),
            visualNodes = nodes.take(16),
            visualEdges = edges.take(24),
            masteryPercent = 20L
        )
    }

    // --- 2. Concept Coach Streaming Chat ---

    private fun chatModelConfig(level: ThinkingLevel, conceptTitle: String, conceptSummary: String) =
        generationConfig {
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        }

    fun streamConceptFollowUp(
        conceptTitle: String,
        conceptSummary: String,
        priorMessages: List<ChatMessage>,
        userQuestion: String,
        attachedSource: StudySource? = null
    ): Flow<String> = flow {
        val sysInstruction = content {
            text(
                "You are an insightful, encouraging study tutor helping a student master '$conceptTitle'. " +
                    "Context summary: $conceptSummary. " +
                    "When the student attaches a source file or notes, ground your explanation directly in that attached source. " +
                    "Format responses cleanly using headings, bold key terms, bullet lists, or code blocks where helpful."
            )
        }
        val primaryChat = Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = chatModelConfig(ThinkingLevel.LOW, conceptTitle, conceptSummary),
            systemInstruction = sysInstruction
        )
        val fallbackChat = Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = chatModelConfig(ThinkingLevel.MINIMAL, conceptTitle, conceptSummary),
            systemInstruction = sysInstruction
        )

        val history: List<Content> = priorMessages.takeLast(10).map { msg ->
            content(role = if (msg.isUser) "user" else "model") {
                val prefix = msg.attachedSourceName?.let { "[Source attached: $it]\n" }.orEmpty()
                text(prefix + msg.text)
            }
        }

        val outgoingContent: Content = if (attachedSource != null) {
            buildSourcePromptContent(
                source = attachedSource,
                instructionText = "Student question:\n$userQuestion"
            )
        } else {
            content { text(userQuestion) }
        }

        val fullReply = runWithFallback(primaryChat, fallbackChat) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }
        if (fullReply.isBlank()) {
            throw IllegalStateException("Tutor returned an empty response.")
        }
    }

    // --- 3. Flashcard Generation ---

    private val flashcardsSchema = Schema.obj(
        properties = mapOf(
            "cards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "front" to Schema.string(description = "Question, term, or prompt on front"),
                        "back" to Schema.string(description = "Concise accurate answer or definition on back"),
                        "hint" to Schema.string(description = "Optional subtle clue without giving away the answer")
                    )
                ),
                description = "Generated study flashcards"
            )
        )
    )

    private fun flashcardsConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = flashcardsSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryFlashcardsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = flashcardsConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackFlashcardsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = flashcardsConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateFlashcards(
        topic: String,
        subject: String,
        count: Int
    ): List<GeneratedFlashcardItem> {
        val safeCount = count.coerceIn(3, 15)
        val prompt = """
            Generate $safeCount high-yield active-recall flashcards for the topic "$topic" in "$subject".
            Each card must test understanding rather than trivial memorization, with a clear front prompt, crisp back answer, and short helpful hint.
        """.trimIndent()

        val jsonText = streamStructuredJson(primaryFlashcardsModel, fallbackFlashcardsModel, prompt)
        val json = JSONObject(jsonText)
        val arr = json.getJSONArray("cards")
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            GeneratedFlashcardItem(
                front = obj.optString("front", "").trim().take(1000),
                back = obj.optString("back", "").trim().take(2000),
                hint = obj.optString("hint", "").trim().take(500)
            )
        }.filter { it.front.isNotBlank() && it.back.isNotBlank() }
    }

    // --- 4. Quiz Generation ---

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Clear multiple choice question"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 distinct answer choices"
                        ),
                        "correctIndex" to Schema.integer(description = "Zero-based index 0..3 of the correct option"),
                        "explanation" to Schema.string(description = "Why the correct answer is right and others are wrong")
                    )
                ),
                description = "Multiple choice quiz questions"
            )
        )
    )

    private fun quizConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = quizSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = quizConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = quizConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateQuiz(
        topic: String,
        subject: String,
        difficulty: String,
        count: Int
    ): List<QuizQuestion> {
        val safeCount = count.coerceIn(3, 12)
        val prompt = """
            Create a $safeCount-question $difficulty-difficulty multiple-choice quiz on "$topic" ($subject).
            Each question must have exactly 4 plausible options, a valid correctIndex (0 to 3), and a concise educational explanation.
        """.trimIndent()

        val jsonText = streamStructuredJson(primaryQuizModel, fallbackQuizModel, prompt)
        val json = JSONObject(jsonText)
        val arr = json.getJSONArray("questions")
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.getJSONObject(idx)
            val qText = obj.optString("question", "").trim()
            val optsArr = obj.optJSONArray("options") ?: return@mapNotNull null
            val opts = (0 until optsArr.length()).map { optsArr.optString(it).trim() }.filter { it.isNotBlank() }
            if (qText.isBlank() || opts.size < 2) return@mapNotNull null
            val correctIdx = obj.optInt("correctIndex", 0).coerceIn(0, opts.lastIndex)
            val explanation = obj.optString("explanation", "").trim()
            QuizQuestion(
                question = qText,
                options = opts.take(4),
                correctIndex = correctIdx,
                explanation = explanation
            )
        }
    }

    // --- 5. AI Study Timetable Generator ---

    private val timetableSchema = Schema.obj(
        properties = mapOf(
            "slots" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Focused study session title"),
                        "subject" to Schema.string(description = "Subject name"),
                        "notes" to Schema.string(description = "Actionable study goal for the block"),
                        "dayOfWeek" to Schema.integer(description = "1=Monday through 7=Sunday"),
                        "hour" to Schema.integer(description = "Start hour 0..23"),
                        "minute" to Schema.integer(description = "Start minute 0, 15, 30, or 45"),
                        "durationMinutes" to Schema.integer(description = "Duration in minutes between 25 and 90")
                    )
                ),
                description = "5 to 10 balanced weekly study blocks"
            )
        )
    )

    private fun timetableConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = timetableSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryTimetableModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = timetableConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTimetableModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = timetableConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateTimetable(
        userId: String,
        subjects: String,
        preferredWindow: String,
        dailyMinutes: Int
    ): List<TimetableSlot> {
        val prompt = """
            Design a realistic weekly study timetable (6 to 8 sessions spread across Monday=1 to Sunday=7)
            for these subjects: "$subjects".
            Learner preference: "$preferredWindow", aiming for roughly $dailyMinutes minutes on study days.
            Give each slot a concrete actionable title, subject, brief notes, dayOfWeek (1..7), hour (6..22), minute (0 or 30), and durationMinutes (25..90).
        """.trimIndent()

        val jsonText = streamStructuredJson(primaryTimetableModel, fallbackTimetableModel, prompt)
        val json = JSONObject(jsonText)
        val arr = json.getJSONArray("slots")
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.getJSONObject(idx)
            val title = obj.optString("title", "").trim().take(120)
            val subj = obj.optString("subject", "").trim().take(60)
            if (title.isBlank() || subj.isBlank()) return@mapNotNull null
            TimetableSlot(
                userId = userId,
                title = title,
                subject = subj,
                notes = obj.optString("notes", "").trim().take(500),
                dayOfWeek = obj.optLong("dayOfWeek", 1L).coerceIn(1L, 7L),
                hour = obj.optLong("hour", 18L).coerceIn(0L, 23L),
                minute = obj.optLong("minute", 0L).coerceIn(0L, 59L),
                durationMinutes = obj.optLong("durationMinutes", 45L).coerceIn(15L, 180L),
                reminderEnabled = true,
                completedToday = false
            )
        }
    }

    // --- 6. AI Study Progress Insights ---

    private val insightSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Encouraging 1-sentence synthesis of current progress"),
            "strengths" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 specific strengths observed from the learner's metrics"
            ),
            "focusAreas" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 targeted areas needing attention"
            ),
            "recommendedAction" to Schema.string(description = "One concrete 15-30 min next step to take today")
        )
    )

    private fun insightConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = insightSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = insightConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = insightConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateProgressInsight(statsSummary: String): StudyInsight {
        val prompt = """
            Analyze this student's actual study metrics and provide personalized, data-grounded coaching insights:
            $statsSummary
        """.trimIndent()

        val jsonText = streamStructuredJson(primaryInsightModel, fallbackInsightModel, prompt)
        val json = JSONObject(jsonText)

        val strengthsArr = json.optJSONArray("strengths")
        val strengths = if (strengthsArr != null) {
            (0 until strengthsArr.length()).mapNotNull { strengthsArr.optString(it).takeIf { s -> s.isNotBlank() } }
        } else emptyList()

        val focusArr = json.optJSONArray("focusAreas")
        val focusAreas = if (focusArr != null) {
            (0 until focusArr.length()).mapNotNull { focusArr.optString(it).takeIf { s -> s.isNotBlank() } }
        } else emptyList()

        return StudyInsight(
            headline = json.optString("headline", "Keep building steady study momentum."),
            strengths = strengths,
            focusAreas = focusAreas,
            recommendedAction = json.optString("recommendedAction", "Review one concept map and take a quick 5-question quiz.")
        )
    }

    // --- 7. Source-Grounded Audio Overview Generator ---

    private val audioOverviewSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Catchy, descriptive Audio Overview episode title"),
            "summaryHighlights" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 crisp takeaway bullets covered in the episode"
            ),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "speaker" to Schema.string(description = "Either Host or Expert"),
                        "line" to Schema.string(description = "Natural conversational spoken dialogue (2-3 clear sentences, no markdown symbols)"),
                        "keyTerm" to Schema.string(description = "1-3 word key term or topic tag for this turn")
                    )
                ),
                description = "6 to 9 conversational podcast turns unpacking the attached source"
            )
        )
    )

    private fun audioOverviewConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = audioOverviewSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryAudioOverviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = audioOverviewConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAudioOverviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = audioOverviewConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateAudioOverview(
        source: StudySource,
        contextTitle: String? = null
    ): AudioOverview {
        val contextHint = contextTitle?.takeIf { it.isNotBlank() }?.let { "Study topic context: $it.\n" }.orEmpty()
        val promptText = """
            $contextHint
            Create an engaging, deeply informative 2-speaker Audio Overview podcast episode ("Host" and "Expert")
            strictly grounded in the attached source "${source.displayName}".
            The Host asks sharp learner questions and summarizes; the Expert explains core mechanisms, concrete examples, and key takeaways clearly.
            Write plain spoken prose (no asterisks, hashtags, or markdown symbols) suitable for natural text-to-speech narration.
        """.trimIndent()

        val promptContent = buildSourcePromptContent(source, promptText)
        val jsonText = streamStructuredJsonContent(primaryAudioOverviewModel, fallbackAudioOverviewModel, promptContent)
        val json = JSONObject(jsonText)

        val highlightsArr = json.optJSONArray("summaryHighlights")
        val highlights = if (highlightsArr != null) {
            (0 until highlightsArr.length()).mapNotNull { highlightsArr.optString(it).trim().takeIf { s -> s.isNotBlank() } }
        } else emptyList()

        val segmentsArr = json.optJSONArray("segments")
        val segments = if (segmentsArr != null) {
            (0 until segmentsArr.length()).mapNotNull { idx ->
                val obj = segmentsArr.getJSONObject(idx)
                val line = obj.optString("line", "").trim()
                if (line.isBlank()) return@mapNotNull null
                val rawSpeaker = obj.optString("speaker", if (idx % 2 == 0) "Host" else "Expert").trim()
                val speaker = if (rawSpeaker.contains("expert", ignoreCase = true)) "Expert" else "Host"
                AudioSegment(
                    speaker = speaker,
                    line = line.take(800),
                    keyTerm = obj.optString("keyTerm", "").trim().take(40)
                )
            }
        } else emptyList()

        require(segments.isNotEmpty()) { "Gemini did not return any audio dialogue segments." }

        return AudioOverview(
            sourceName = source.displayName,
            title = json.optString("title", "Audio Overview: ${source.displayName}").ifBlank { "Audio Overview" }.take(120),
            summaryHighlights = highlights.take(5),
            segments = segments.take(12)
        )
    }

    // --- 8. Source-Grounded Video Overview Storyboard Generator ---

    private val videoOverviewSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Title of the visual Video Overview"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(description = "1-based scene number"),
                        "heading" to Schema.string(description = "Short punchy slide title (3 to 6 words)"),
                        "visualType" to Schema.string(description = "One of: DIAGRAM, FLOW, COMPARISON, FORMULA, TAKEAWAY"),
                        "visualBullets" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 3 concise visual card points shown on the video slide"
                        ),
                        "highlightCallout" to Schema.string(description = "Short standout metric, formula, or core rule badge"),
                        "narration" to Schema.string(description = "2 to 3 natural spoken sentences narrating this slide (plain text, no markdown)"),
                        "durationSeconds" to Schema.integer(description = "Estimated narration duration in seconds (6 to 12)"),
                        "accentIndex" to Schema.integer(description = "Color theme index 0, 1, 2, or 3")
                    )
                ),
                description = "5 to 7 visual explainer video scenes walking through the attached source"
            )
        )
    )

    private fun videoOverviewConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = videoOverviewSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryVideoOverviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = videoOverviewConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackVideoOverviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = videoOverviewConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateVideoOverview(
        source: StudySource,
        contextTitle: String? = null
    ): VideoOverview {
        val contextHint = contextTitle?.takeIf { it.isNotBlank() }?.let { "Study topic context: $it.\n" }.orEmpty()
        val promptText = """
            $contextHint
            Design a visual 5-to-7 scene Video Overview explainer strictly grounded in the attached source "${source.displayName}".
            Each scene should act like an animated study slide with a short heading, a visualType (DIAGRAM, FLOW, COMPARISON, FORMULA, or TAKEAWAY),
            3 crisp visual bullets, a standout highlight callout, and clear spoken narration (plain prose without markdown symbols).
        """.trimIndent()

        val promptContent = buildSourcePromptContent(source, promptText)
        val jsonText = streamStructuredJsonContent(primaryVideoOverviewModel, fallbackVideoOverviewModel, promptContent)
        val json = JSONObject(jsonText)

        val scenesArr = json.optJSONArray("scenes")
        val scenes = if (scenesArr != null) {
            (0 until scenesArr.length()).mapNotNull { idx ->
                val obj = scenesArr.getJSONObject(idx)
                val heading = obj.optString("heading", "").trim()
                val narration = obj.optString("narration", "").trim()
                if (heading.isBlank() || narration.isBlank()) return@mapNotNull null

                val bulletsArr = obj.optJSONArray("visualBullets")
                val bullets = if (bulletsArr != null) {
                    (0 until bulletsArr.length()).mapNotNull { bIdx ->
                        bulletsArr.optString(bIdx).trim().takeIf { it.isNotBlank() }?.take(120)
                    }.take(4)
                } else emptyList()

                val rawType = obj.optString("visualType", "DIAGRAM").uppercase()
                val visualType = if (rawType in setOf("DIAGRAM", "FLOW", "COMPARISON", "FORMULA", "TAKEAWAY")) {
                    rawType
                } else "DIAGRAM"

                VideoScene(
                    sceneNumber = idx + 1,
                    heading = heading.take(80),
                    visualType = visualType,
                    visualBullets = bullets,
                    highlightCallout = obj.optString("highlightCallout", "").trim().take(90),
                    narration = narration.take(600),
                    durationSeconds = obj.optInt("durationSeconds", 8).coerceIn(5, 18),
                    accentIndex = obj.optInt("accentIndex", idx % 4).coerceIn(0, 3)
                )
            }
        } else emptyList()

        require(scenes.isNotEmpty()) { "Gemini did not return any video scenes." }

        return VideoOverview(
            sourceName = source.displayName,
            title = json.optString("title", "Video Overview: ${source.displayName}").ifBlank { "Video Overview" }.take(120),
            scenes = scenes.take(8)
        )
    }
}
