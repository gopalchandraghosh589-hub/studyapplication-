package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiStudyService
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.GuestStudyRepository
import com.example.data.StudyDataRepository
import com.example.data.StudyRepository
import com.example.data.UiState
import com.example.data.model.StudyConcept
import com.example.firebase.configureAppCheck
import com.example.notifications.StudyReminderScheduler
import com.example.ui.StudyViewModel
import com.example.ui.screens.AnimatedSplashScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConceptsScreen
import com.example.ui.screens.PracticeScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.screens.TimetableScreen
import com.example.ui.theme.StudyPulseTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

private enum class AppTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    CONCEPTS(R.string.nav_concepts, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_tab_concepts"),
    PRACTICE(R.string.nav_practice, Icons.Rounded.Style, Icons.Outlined.Style, "nav_tab_practice"),
    TIMETABLE(R.string.nav_timetable, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_tab_timetable"),
    PROGRESS(R.string.nav_insights, Icons.Rounded.Insights, Icons.Outlined.Insights, "nav_tab_progress")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure App Check with launch intent before Compose UI or ViewModels
        configureAppCheck(this, intent)
        StudyReminderScheduler.ensureNotificationChannel(this)

        enableEdgeToEdge()
        setContent {
            StudyPulseTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppContent()
                        AnimatedVisibility(
                            visible = showSplash,
                            exit = fadeOut(animationSpec = tween(durationMillis = 480))
                        ) {
                            AnimatedSplashScreen(onFinished = { showSplash = false })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val auth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isEmpty()) null else Firebase.auth
        }.getOrNull()
    }
    val authFlow = remember(auth) { auth?.authStateFlow() ?: flowOf<FirebaseUser?>(null) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val user = currentUser
    var isGuestMode by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(user) {
        if (user != null) {
            isGuestMode = false
        }
    }

    if (user == null && !isGuestMode) {
        AuthScreen(
            onAuthSuccess = {},
            onContinueAsGuest = { isGuestMode = true }
        )
    } else {
        val isGuest = user == null
        val shellUserId = user?.uid ?: "guest_local"
        val shellDisplayName = user?.displayName
            ?: user?.email?.substringBefore("@")
            ?: if (isGuest) "Guest Learner" else "Learner"
        key(shellUserId) {
            AuthenticatedStudyShell(
                currentUserId = shellUserId,
                displayName = shellDisplayName,
                email = user?.email,
                isGuest = isGuest,
                onExitGuest = { isGuestMode = false }
            )
        }
    }
}

@Composable
private fun AuthenticatedStudyShell(
    currentUserId: String,
    displayName: String,
    email: String?,
    isGuest: Boolean,
    onExitGuest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudyViewModel = viewModel(
        key = "${currentUserId}_$isGuest",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repository: StudyDataRepository = if (isGuest) {
                    GuestStudyRepository(app.applicationContext)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    StudyRepository(db)
                }
                StudyViewModel(
                    repository = repository,
                    geminiService = GeminiStudyService(),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    initialEmail = email
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val conceptsState by viewModel.conceptsState.collectAsStateWithLifecycle()
    val decksState by viewModel.decksState.collectAsStateWithLifecycle()
    val selectedDeckId by viewModel.selectedDeckId.collectAsStateWithLifecycle()
    val selectedDeckCardsState by viewModel.selectedDeckCardsState.collectAsStateWithLifecycle()
    val quizAttemptsState by viewModel.quizAttemptsState.collectAsStateWithLifecycle()
    val timetableState by viewModel.timetableState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()

    val conceptGenState by viewModel.conceptGenState.collectAsStateWithLifecycle()
    val deckGenState by viewModel.deckGenState.collectAsStateWithLifecycle()
    val quizGenState by viewModel.quizGenState.collectAsStateWithLifecycle()
    val timetableGenState by viewModel.timetableGenState.collectAsStateWithLifecycle()
    val insightState by viewModel.insightState.collectAsStateWithLifecycle()

    val chatMap by viewModel.conceptChatMap.collectAsStateWithLifecycle()
    val attachedSourceMap by viewModel.attachedSourceMap.collectAsStateWithLifecycle()
    val overviewGenMap by viewModel.overviewGenMap.collectAsStateWithLifecycle()
    val streamingTutorReply by viewModel.streamingTutorReply.collectAsStateWithLifecycle()
    val tutorError by viewModel.tutorError.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var selectedConcept by remember { mutableStateOf<StudyConcept?>(null) }
    var openNewConceptDialog by remember { mutableStateOf(false) }
    var openSourceChat by remember { mutableStateOf(false) }
    var practiceInitialTab by remember { mutableIntStateOf(0) }
    var practicePrefillTopic by remember { mutableStateOf<String?>(null) }
    var practicePrefillSubject by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    // Keep Android AlarmManager reminders synchronized with Firestore timetable slots
    LaunchedEffect(timetableState) {
        val slots = (timetableState as? UiState.Success)?.data ?: return@LaunchedEffect
        StudyReminderScheduler.syncSlotAlarms(context, slots)
    }

    if (currentTab != AppTab.HOME && selectedConcept == null && selectedDeckId == null) {
        BackHandler { currentTab = AppTab.HOME }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    if (tab != AppTab.CONCEPTS) selectedConcept = null
                                    if (tab != AppTab.PRACTICE) viewModel.selectDeck(null)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    if (tab != AppTab.CONCEPTS) selectedConcept = null
                                    if (tab != AppTab.PRACTICE) viewModel.selectDeck(null)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        AppTab.HOME -> {
                            StudioHomeScreen(
                                profileState = profileState,
                                conceptsState = conceptsState,
                                decksState = decksState,
                                quizAttemptsState = quizAttemptsState,
                                timetableState = timetableState,
                                sessionsState = sessionsState,
                                fallbackDisplayName = displayName,
                                isGuest = isGuest,
                                onNavigateToConcepts = { openCreate ->
                                    selectedConcept = null
                                    openSourceChat = false
                                    openNewConceptDialog = openCreate
                                    currentTab = AppTab.CONCEPTS
                                },
                                onOpenSourceChat = {
                                    selectedConcept = null
                                    openNewConceptDialog = false
                                    openSourceChat = true
                                    currentTab = AppTab.CONCEPTS
                                },
                                onOpenConcept = { concept ->
                                    selectedConcept = concept
                                    openSourceChat = false
                                    currentTab = AppTab.CONCEPTS
                                },
                                onNavigateToPractice = { startQuiz ->
                                    viewModel.selectDeck(null)
                                    practiceInitialTab = if (startQuiz) 1 else 0
                                    currentTab = AppTab.PRACTICE
                                },
                                onNavigateToTimetable = { currentTab = AppTab.TIMETABLE },
                                onToggleSlotComplete = { slot -> viewModel.toggleSlotCompleted(slot) },
                                onSignOut = {
                                    if (isGuest) {
                                        onExitGuest()
                                    } else {
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    }
                                }
                            )
                        }

                        AppTab.CONCEPTS -> {
                            ConceptsScreen(
                                conceptsState = conceptsState,
                                conceptGenState = conceptGenState,
                                selectedConcept = selectedConcept,
                                openCreateInitially = openNewConceptDialog,
                                openSourceChatInitially = openSourceChat,
                                chatMap = chatMap,
                                attachedSourceMap = attachedSourceMap,
                                overviewGenMap = overviewGenMap,
                                streamingTutorReply = streamingTutorReply,
                                tutorError = tutorError,
                                onConsumeCreateFlag = { openNewConceptDialog = false },
                                onConsumeSourceChatFlag = { openSourceChat = false },
                                onSelectConcept = { selectedConcept = it },
                                onAnalyzeConcept = { topic, subj, diff ->
                                    viewModel.analyzeAndSaveConcept(topic, subj, diff)
                                },
                                onResetGenState = { viewModel.resetConceptGenState() },
                                onUpdateMastery = { id, m -> viewModel.updateConceptMastery(id, m) },
                                onDeleteConcept = { id -> viewModel.deleteConcept(id) },
                                onAttachSource = { key, src -> viewModel.attachSourceToChat(key, src) },
                                onClearSource = { key -> viewModel.clearSourceFromChat(key) },
                                onAskChatWithSource = { key, title, summary, q ->
                                    viewModel.askChatWithSource(key, title, summary, q)
                                },
                                onGenerateAudioOverview = { key, title, src ->
                                    viewModel.generateAudioOverviewInChat(context.applicationContext, key, title, src)
                                },
                                onGenerateVideoOverview = { key, title, src ->
                                    viewModel.generateVideoOverviewInChat(context.applicationContext, key, title, src)
                                },
                                onCreateFlashcardsFromConcept = { c ->
                                    practiceInitialTab = 0
                                    practicePrefillTopic = c.title
                                    practicePrefillSubject = c.subject
                                    selectedConcept = null
                                    currentTab = AppTab.PRACTICE
                                },
                                onStartQuizFromConcept = { c ->
                                    practiceInitialTab = 1
                                    practicePrefillTopic = c.title
                                    practicePrefillSubject = c.subject
                                    selectedConcept = null
                                    currentTab = AppTab.PRACTICE
                                },
                                onStatusMessage = { msg -> viewModel.postStatusMessage(msg) }
                            )
                        }

                        AppTab.PRACTICE -> {
                            PracticeScreen(
                                initialTab = practiceInitialTab,
                                prefillTopic = practicePrefillTopic,
                                prefillSubject = practicePrefillSubject,
                                decksState = decksState,
                                selectedDeckId = selectedDeckId,
                                selectedDeckCardsState = selectedDeckCardsState,
                                deckGenState = deckGenState,
                                quizAttemptsState = quizAttemptsState,
                                quizGenState = quizGenState,
                                onConsumePrefill = {
                                    practicePrefillTopic = null
                                    practicePrefillSubject = null
                                },
                                onSelectDeck = { viewModel.selectDeck(it) },
                                onGenerateAiDeck = { t, s, c -> viewModel.generateAiFlashcardDeck(t, s, c) },
                                onResetDeckGen = { viewModel.resetDeckGenState() },
                                onCreateManualDeck = { t, s, d -> viewModel.createManualDeck(t, s, d) },
                                onAddManualCard = { deckId, f, b, h -> viewModel.addManualCard(deckId, f, b, h) },
                                onReviewCard = { deckId, card, m -> viewModel.reviewCard(deckId, card, m) },
                                onLogPracticeMinutes = { subj, type, mins -> viewModel.logPracticeMinutes(subj, type, mins) },
                                onDeleteDeck = { viewModel.deleteDeck(it) },
                                onGenerateQuiz = { t, s, d, c -> viewModel.generateQuiz(t, s, d, c) },
                                onResetQuiz = { viewModel.resetQuizState() },
                                onRecordQuizAttempt = { t, s, d, tot, cor, sec ->
                                    viewModel.recordQuizAttempt(t, s, d, tot, cor, sec)
                                }
                            )
                        }

                        AppTab.TIMETABLE -> {
                            TimetableScreen(
                                timetableState = timetableState,
                                timetableGenState = timetableGenState,
                                onSaveSlot = { slot ->
                                    viewModel.saveTimetableSlot(slot) { saved ->
                                        if (saved.reminderEnabled) {
                                            StudyReminderScheduler.scheduleSlotAlarm(context, saved)
                                        }
                                    }
                                },
                                onGenerateAiTimetable = { subjs, win, mins ->
                                    viewModel.generateAiTimetable(subjs, win, mins) { savedSlots ->
                                        StudyReminderScheduler.syncSlotAlarms(context, savedSlots)
                                    }
                                },
                                onResetGenState = { viewModel.resetTimetableGenState() },
                                onToggleComplete = { slot -> viewModel.toggleSlotCompleted(slot) },
                                onToggleReminder = { slot ->
                                    viewModel.toggleSlotReminder(slot) { updated ->
                                        if (updated.reminderEnabled) {
                                            StudyReminderScheduler.scheduleSlotAlarm(context, updated)
                                        } else {
                                            StudyReminderScheduler.cancelSlotAlarm(context, updated.id)
                                        }
                                    }
                                },
                                onDeleteSlot = { slotId ->
                                    viewModel.deleteSlot(slotId) {
                                        StudyReminderScheduler.cancelSlotAlarm(context, slotId)
                                    }
                                }
                            )
                        }

                        AppTab.PROGRESS -> {
                            ProgressScreen(
                                profileState = profileState,
                                conceptsState = conceptsState,
                                decksState = decksState,
                                quizAttemptsState = quizAttemptsState,
                                sessionsState = sessionsState,
                                insightState = insightState,
                                onUpdateDailyGoal = { viewModel.updateDailyGoal(it) },
                                onGenerateInsights = { summary -> viewModel.generateStudyInsights(summary) }
                            )
                        }
                    }
                }
            }
        }
    }
}
