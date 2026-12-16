package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UiState
import com.example.data.model.ChatMessage
import com.example.data.model.StudyConcept
import com.example.data.model.StudySource
import com.example.export.StudyPdfExporter
import com.example.ui.AiActionState
import com.example.ui.components.ConceptVisualDiagram
import com.example.ui.components.MarkdownText
import com.example.ui.components.StudySourceChatPanel
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

private const val GENERAL_SOURCE_CHAT_KEY = "general_source_studio"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConceptsScreen(
    conceptsState: UiState<List<StudyConcept>>,
    conceptGenState: AiActionState<StudyConcept>,
    selectedConcept: StudyConcept?,
    openCreateInitially: Boolean,
    openSourceChatInitially: Boolean,
    chatMap: Map<String, List<ChatMessage>>,
    attachedSourceMap: Map<String, StudySource>,
    overviewGenMap: Map<String, String>,
    streamingTutorReply: String?,
    tutorError: String?,
    onConsumeCreateFlag: () -> Unit,
    onConsumeSourceChatFlag: () -> Unit,
    onSelectConcept: (StudyConcept?) -> Unit,
    onAnalyzeConcept: (topic: String, subject: String, difficulty: String) -> Unit,
    onResetGenState: () -> Unit,
    onUpdateMastery: (conceptId: String, mastery: Long) -> Unit,
    onDeleteConcept: (conceptId: String) -> Unit,
    onAttachSource: (chatKey: String, source: StudySource) -> Unit,
    onClearSource: (chatKey: String) -> Unit,
    onAskChatWithSource: (chatKey: String, contextTitle: String, contextSummary: String, question: String) -> Unit,
    onGenerateAudioOverview: (chatKey: String, contextTitle: String, source: StudySource) -> Unit,
    onGenerateVideoOverview: (chatKey: String, contextTitle: String, source: StudySource) -> Unit,
    onCreateFlashcardsFromConcept: (StudyConcept) -> Unit,
    onStartQuizFromConcept: (StudyConcept) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var isSourceChatOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var subjectFilter by remember { mutableStateOf("All") }

    LaunchedEffect(openCreateInitially) {
        if (openCreateInitially) {
            isSourceChatOpen = false
            showCreateDialog = true
            onConsumeCreateFlag()
        }
    }

    LaunchedEffect(openSourceChatInitially) {
        if (openSourceChatInitially) {
            onSelectConcept(null)
            isSourceChatOpen = true
            onConsumeSourceChatFlag()
        }
    }

    LaunchedEffect(conceptGenState) {
        if (conceptGenState is AiActionState.Success) {
            showCreateDialog = false
            isSourceChatOpen = false
            onSelectConcept(conceptGenState.data)
            onResetGenState()
        }
    }

    if (selectedConcept != null) {
        val liveConcept = ((conceptsState as? UiState.Success)?.data
            ?.firstOrNull { it.id == selectedConcept.id }) ?: selectedConcept
        val chatKey = liveConcept.id.ifBlank { liveConcept.title }

        ConceptDetailScreen(
            concept = liveConcept,
            messages = chatMap[chatKey].orEmpty(),
            attachedSource = attachedSourceMap[chatKey],
            streamingReply = streamingTutorReply,
            overviewGenStatus = overviewGenMap[chatKey],
            tutorError = tutorError,
            onBack = { onSelectConcept(null) },
            onUpdateMastery = { m -> onUpdateMastery(liveConcept.id, m) },
            onDelete = {
                onDeleteConcept(liveConcept.id)
                onSelectConcept(null)
            },
            onAttachSource = { src -> onAttachSource(chatKey, src) },
            onClearSource = { onClearSource(chatKey) },
            onAskTutor = { q ->
                onAskChatWithSource(chatKey, liveConcept.title, liveConcept.summary, q)
            },
            onGenerateAudioOverview = { src ->
                onGenerateAudioOverview(chatKey, liveConcept.title, src)
            },
            onGenerateVideoOverview = { src ->
                onGenerateVideoOverview(chatKey, liveConcept.title, src)
            },
            onCreateFlashcards = { onCreateFlashcardsFromConcept(liveConcept) },
            onStartQuiz = { onStartQuizFromConcept(liveConcept) },
            onStatusMessage = onStatusMessage
        )
        return
    }

    if (isSourceChatOpen) {
        SourceStudioChatScreen(
            messages = chatMap[GENERAL_SOURCE_CHAT_KEY].orEmpty(),
            attachedSource = attachedSourceMap[GENERAL_SOURCE_CHAT_KEY],
            streamingReply = streamingTutorReply,
            overviewGenStatus = overviewGenMap[GENERAL_SOURCE_CHAT_KEY],
            tutorError = tutorError,
            onBack = { isSourceChatOpen = false },
            onAttachSource = { src -> onAttachSource(GENERAL_SOURCE_CHAT_KEY, src) },
            onClearSource = { onClearSource(GENERAL_SOURCE_CHAT_KEY) },
            onSendMessage = { q ->
                onAskChatWithSource(
                    GENERAL_SOURCE_CHAT_KEY,
                    "Study Source Studio",
                    "Help the student understand their attached documents, notes, slides, audio, or video.",
                    q
                )
            },
            onGenerateAudioOverview = { src ->
                onGenerateAudioOverview(GENERAL_SOURCE_CHAT_KEY, "Study Source Studio", src)
            },
            onGenerateVideoOverview = { src ->
                onGenerateVideoOverview(GENERAL_SOURCE_CHAT_KEY, "Study Source Studio", src)
            },
            onStatusMessage = onStatusMessage
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (conceptsState) {
            UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = conceptsState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is UiState.Success -> {
                val allConcepts = conceptsState.data
                val subjects = remember(allConcepts) {
                    listOf("All") + allConcepts.map { it.subject }.distinct().sorted()
                }
                val filtered = remember(allConcepts, searchQuery, subjectFilter) {
                    allConcepts.filter { c ->
                        val matchesSubj = subjectFilter == "All" || c.subject == subjectFilter
                        val q = searchQuery.trim()
                        val matchesQuery = q.isEmpty() ||
                            c.title.contains(q, ignoreCase = true) ||
                            c.subject.contains(q, ignoreCase = true)
                        matchesSubj && matchesQuery
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "CONCEPT STUDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Visual Concept Library",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                            }
                            OutlinedButton(
                                onClick = { isSourceChatOpen = true },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("open_source_chat_button")
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Source Chat")
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search concepts or subjects...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (subjects.size > 1) {
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                subjects.forEach { subj ->
                                    FilterChip(
                                        selected = subjectFilter == subj,
                                        onClick = { subjectFilter = subj },
                                        label = { Text(subj) }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_empty_concepts),
                                        contentDescription = "Concept map illustration",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Text(
                                        text = if (allConcepts.isEmpty()) "Turn Any Topic into a Visual Map" else "No matching concepts",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Enter a concept like Quantum Tunneling, Krebs Cycle, or Dynamic Programming and Gemini will generate a visual node diagram, intuitive analogy, and AI tutor.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        modifier = Modifier.testTag("empty_create_concept_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Analyze First Concept")
                                    }
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { concept ->
                            Surface(
                                onClick = { onSelectConcept(concept) },
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                                    .testTag("concept_card_${concept.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = concept.subject,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = concept.difficulty,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(
                                                imageVector = Icons.Rounded.AccountTree,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "${concept.visualNodes.size} nodes",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }

                                    Text(
                                        text = concept.title,
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = concept.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        LinearProgressIndicator(
                                            progress = { (concept.masteryPercent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(50))
                                        )
                                        Text(
                                            text = "${concept.masteryPercent}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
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
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_concept_fab")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = "Analyze new concept with AI")
        }
    }

    if (showCreateDialog) {
        AnalyzeConceptDialog(
            genState = conceptGenState,
            onDismiss = {
                if (conceptGenState !is AiActionState.Loading) {
                    showCreateDialog = false
                    onResetGenState()
                }
            },
            onAnalyze = onAnalyzeConcept
        )
    }
}

@Composable
private fun AnalyzeConceptDialog(
    genState: AiActionState<StudyConcept>,
    onDismiss: () -> Unit,
    onAnalyze: (topic: String, subject: String, difficulty: String) -> Unit
) {
    var topic by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var difficulty by remember { mutableStateOf("Intermediate") }
    val isLoading = genState is AiActionState.Loading

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("AI Visual Concept Studio")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Gemini will craft a layered explanation, real-world analogy, and interactive concept diagram.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Concept or Topic") },
                    placeholder = { Text("e.g., CRISPR Gene Editing") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().testTag("concept_topic_input")
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    placeholder = { Text("e.g., Molecular Biology") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().testTag("concept_subject_input")
                )
                Text("Learner Level", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Beginner", "Intermediate", "Advanced").forEach { level ->
                        FilterChip(
                            selected = difficulty == level,
                            onClick = { if (!isLoading) difficulty = level },
                            label = { Text(level) }
                        )
                    }
                }
                if (genState is AiActionState.Error) {
                    Text(
                        text = genState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Generating concept diagram...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAnalyze(topic, subject, difficulty) },
                enabled = !isLoading && topic.isNotBlank() && subject.isNotBlank(),
                modifier = Modifier.testTag("generate_concept_button")
            ) {
                Text(if (isLoading) "Analyzing..." else "Generate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ConceptDetailScreen(
    concept: StudyConcept,
    messages: List<ChatMessage>,
    attachedSource: StudySource?,
    streamingReply: String?,
    overviewGenStatus: String?,
    tutorError: String?,
    onBack: () -> Unit,
    onUpdateMastery: (Long) -> Unit,
    onDelete: () -> Unit,
    onAttachSource: (StudySource) -> Unit,
    onClearSource: () -> Unit,
    onAskTutor: (String) -> Unit,
    onGenerateAudioOverview: (StudySource) -> Unit,
    onGenerateVideoOverview: (StudySource) -> Unit,
    onCreateFlashcards: () -> Unit,
    onStartQuiz: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var sliderMastery by remember(concept.masteryPercent) { mutableFloatStateOf(concept.masteryPercent.toFloat()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }

    val pdfCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            isExportingPdf = true
            scope.launch {
                val res = StudyPdfExporter.exportConceptGuideToUri(
                    context = context,
                    uri = uri,
                    concept = concept,
                    chatMessages = messages
                )
                isExportingPdf = false
                if (res.isSuccess) {
                    onStatusMessage("Study guide PDF saved.")
                } else {
                    onStatusMessage(
                        res.exceptionOrNull()?.localizedMessage ?: "Could not save PDF file."
                    )
                }
            }
        }
    }

    val launchPdfExport = {
        if (!isExportingPdf) {
            pdfCreateLauncher.launch(StudyPdfExporter.buildSuggestedFileName(concept.title))
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("concept_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to concepts")
                        }
                        Column {
                            Text(
                                text = "${concept.subject} • ${concept.difficulty}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = concept.title,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = launchPdfExport,
                            enabled = !isExportingPdf,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("export_pdf_header_button")
                        ) {
                            if (isExportingPdf) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = "Save study guide as PDF",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete concept",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Action Shortcuts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCreateFlashcards,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).testTag("concept_to_flashcards_button")
                    ) {
                        Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Cards", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = launchPdfExport,
                        enabled = !isExportingPdf,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).testTag("export_concept_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (isExportingPdf) "Saving" else "PDF Guide", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = onStartQuiz,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).testTag("concept_to_quiz_button")
                    ) {
                        Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Quiz Me", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Tabs: Visual Map / Deep Dive / AI Tutor
            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Visual Map") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Deep Dive") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("AI Tutor") }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    item {
                        ConceptVisualDiagram(
                            nodes = concept.visualNodes,
                            edges = concept.visualEdges
                        )
                    }
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Concept Mastery", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${sliderMastery.roundToLong()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = sliderMastery,
                                    onValueChange = { sliderMastery = it },
                                    onValueChangeFinished = { onUpdateMastery(sliderMastery.roundToLong()) },
                                    valueRange = 0f..100f
                                )
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Concept Summary", style = MaterialTheme.typography.titleMedium)
                                MarkdownText(
                                    markdown = concept.summary,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    baseStyle = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }

                    if (concept.analogy.isNotBlank()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lightbulb,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Intuitive Analogy", style = MaterialTheme.typography.titleSmall)
                                        MarkdownText(
                                            markdown = concept.analogy,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            baseStyle = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (concept.keyPoints.isNotEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Key Principles", style = MaterialTheme.typography.titleMedium)
                                    concept.keyPoints.forEachIndexed { idx, pt ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "${idx + 1}.",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            MarkdownText(
                                                markdown = pt,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                baseStyle = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (concept.pitfalls.isNotEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text("Common Pitfalls", style = MaterialTheme.typography.titleSmall)
                                    }
                                    concept.pitfalls.forEach { pitfall ->
                                        MarkdownText(
                                            markdown = "- $pitfall",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            baseStyle = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (messages.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = launchPdfExport,
                                        enabled = !isExportingPdf && streamingReply == null,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("tutor_export_pdf_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PictureAsPdf,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isExportingPdf) "Creating PDF..." else "Download Guide & Chat PDF")
                                    }
                                }
                            }
                            StudySourceChatPanel(
                                emptyHintText = "Ask Gemini anything about ${concept.title}, or attach a PDF, image, audio, video, or notes directly to generate Audio & Video Overviews.",
                                messages = messages,
                                attachedSource = attachedSource,
                                streamingReply = streamingReply,
                                overviewGenStatus = overviewGenStatus,
                                tutorError = tutorError,
                                onAttachSource = onAttachSource,
                                onClearSource = onClearSource,
                                onSendMessage = onAskTutor,
                                onGenerateAudioOverview = onGenerateAudioOverview,
                                onGenerateVideoOverview = onGenerateVideoOverview,
                                onStatusMessage = onStatusMessage
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Concept?") },
            text = { Text("Remove \"${concept.title}\" and its visual map permanently?") },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SourceStudioChatScreen(
    messages: List<ChatMessage>,
    attachedSource: StudySource?,
    streamingReply: String?,
    overviewGenStatus: String?,
    tutorError: String?,
    onBack: () -> Unit,
    onAttachSource: (StudySource) -> Unit,
    onClearSource: () -> Unit,
    onSendMessage: (String) -> Unit,
    onGenerateAudioOverview: (StudySource) -> Unit,
    onGenerateVideoOverview: (StudySource) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("source_chat_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to concepts")
                    }
                    Column {
                        Text(
                            text = "SOURCE STUDIO CHAT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Audio & Video Overviews",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }
            }

            item {
                StudySourceChatPanel(
                    emptyHintText = "Attach any PDF, slide photo, lecture notes, audio, or video source below. Ask questions grounded directly in it, or generate a 2-speaker Audio Overview or animated Video Overview.",
                    messages = messages,
                    attachedSource = attachedSource,
                    streamingReply = streamingReply,
                    overviewGenStatus = overviewGenStatus,
                    tutorError = tutorError,
                    onAttachSource = onAttachSource,
                    onClearSource = onClearSource,
                    onSendMessage = onSendMessage,
                    onGenerateAudioOverview = onGenerateAudioOverview,
                    onGenerateVideoOverview = onGenerateVideoOverview,
                    onStatusMessage = onStatusMessage
                )
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}
