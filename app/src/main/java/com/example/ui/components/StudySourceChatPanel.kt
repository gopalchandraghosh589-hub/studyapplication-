package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.SourceKind
import com.example.data.model.StudySource
import com.example.media.SourceLoader
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudySourceChatPanel(
    emptyHintText: String,
    messages: List<ChatMessage>,
    attachedSource: StudySource?,
    streamingReply: String?,
    overviewGenStatus: String?,
    tutorError: String?,
    onAttachSource: (StudySource) -> Unit,
    onClearSource: () -> Unit,
    onSendMessage: (String) -> Unit,
    onGenerateAudioOverview: (StudySource) -> Unit,
    onGenerateVideoOverview: (StudySource) -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var chatInput by remember { mutableStateOf("") }
    var showAttachChooser by remember { mutableStateOf(false) }
    var showPasteNotesDialog by remember { mutableStateOf(false) }
    var isLoadingSource by remember { mutableStateOf(false) }

    val handleSelectedUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            isLoadingSource = true
            scope.launch {
                val res = SourceLoader.loadFromUri(context, uri)
                isLoadingSource = false
                if (res.isSuccess) {
                    val src = res.getOrThrow()
                    onAttachSource(src)
                    onStatusMessage("Attached ${src.displayName}")
                } else {
                    onStatusMessage(
                        res.exceptionOrNull()?.localizedMessage ?: "Failed to read selected source."
                    )
                }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handleSelectedUri
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handleSelectedUri
    )

    val isBusy = streamingReply != null || overviewGenStatus != null || isLoadingSource

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (messages.isEmpty() && streamingReply == null && overviewGenStatus == null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = emptyHintText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        messages.forEach { msg ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .widthIn(max = 540.dp)
                            .then(
                                if (!msg.isUser) {
                                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                } else Modifier
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (msg.attachedSourceName != null) {
                                Surface(
                                    color = if (msg.isUser) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = sourceIconFor(msg.attachedSourceKind ?: SourceKind.TEXT_DOCUMENT),
                                            contentDescription = null,
                                            tint = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = msg.attachedSourceName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            val bubbleTextColor = if (msg.isUser) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            MarkdownText(
                                markdown = msg.text,
                                color = bubbleTextColor,
                                baseStyle = MaterialTheme.typography.bodyMedium,
                                isUserBubble = msg.isUser,
                                modifier = Modifier.testTag(if (msg.isUser) "tutor_user_message" else "tutor_ai_message")
                            )
                        }
                    }
                }

                if (msg.audioOverview != null) {
                    AudioOverviewCard(
                        overview = msg.audioOverview,
                        onStatusMessage = onStatusMessage
                    )
                }

                if (msg.videoOverview != null) {
                    VideoOverviewCard(
                        overview = msg.videoOverview,
                        onStatusMessage = onStatusMessage
                    )
                }
            }
        }

        if (streamingReply != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            ) {
                MarkdownText(
                    markdown = streamingReply.ifEmpty { "Thinking..." },
                    color = MaterialTheme.colorScheme.onSurface,
                    baseStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .padding(14.dp)
                        .testTag("tutor_streaming_message")
                )
            }
        }

        if (overviewGenStatus != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                    Column {
                        Text(
                            text = overviewGenStatus,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Gemini is processing your source into an interactive overview.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (tutorError != null) {
            Text(
                text = tutorError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        // Attached Source Card & Direct Overview Generators
        if (attachedSource != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .testTag("attached_source_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = sourceIconFor(attachedSource.kind),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = attachedSource.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = attachedSource.previewLabel(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onClearSource,
                            enabled = !isBusy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_attached_source_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove attached source")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onGenerateAudioOverview(attachedSource) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generate_audio_overview_button")
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Audio Overview", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = { onGenerateVideoOverview(attachedSource) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generate_video_overview_button")
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Video Overview", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else {
            // Quick Source Attachment Bar when no source is attached yet
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Attach a source to chat or generate Audio & Video Overviews",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                documentPickerLauncher.launch(
                                    arrayOf("application/pdf", "text/*", "image/*", "audio/*", "video/*")
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("attach_file_source_button")
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PDF / File / Media", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("attach_image_source_button")
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Photo / Slide", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { showPasteNotesDialog = true },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("attach_notes_source_button")
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Paste Notes", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (isLoadingSource) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Loading source...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Chat Composer Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { showAttachChooser = true },
                enabled = !isBusy,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .testTag("chat_attach_source_icon")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AttachFile,
                    contentDescription = "Attach source to chat",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = chatInput,
                onValueChange = { chatInput = it },
                placeholder = {
                    Text(
                        if (attachedSource != null) "Ask about ${attachedSource.displayName}..."
                        else "Ask a question or attach a source..."
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tutor_chat_input"),
                shape = RoundedCornerShape(16.dp),
                maxLines = 3
            )

            IconButton(
                onClick = {
                    val q = chatInput.trim()
                    if (q.isNotEmpty() && !isBusy) {
                        onSendMessage(q)
                        chatInput = ""
                    }
                },
                enabled = chatInput.isNotBlank() && !isBusy,
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("tutor_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send question",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }

    if (showAttachChooser) {
        AlertDialog(
            onDismissRequest = { showAttachChooser = false },
            title = { Text("Attach Source to Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose a file, photo, or paste lecture notes to ground Gemini's answers and generate Audio or Video Overviews.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            showAttachChooser = false
                            documentPickerLauncher.launch(
                                arrayOf("application/pdf", "text/*", "image/*", "audio/*", "video/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick PDF, Document, Audio, or Video")
                    }
                    OutlinedButton(
                        onClick = {
                            showAttachChooser = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Slide or Note Photo")
                    }
                    OutlinedButton(
                        onClick = {
                            showAttachChooser = false
                            showPasteNotesDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Paste Notes or Excerpt")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAttachChooser = false }) { Text("Close") }
            }
        )
    }

    if (showPasteNotesDialog) {
        var noteTitle by remember { mutableStateOf("") }
        var noteBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteNotesDialog = false },
            title = { Text("Paste Study Source") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Source Title (e.g., Chapter 4 Notes)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("paste_source_title_input")
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Paste lecture text, article, or notes") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth().testTag("paste_source_body_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val src = SourceLoader.fromPastedNotes(noteTitle, noteBody)
                        onAttachSource(src)
                        onStatusMessage("Attached ${src.displayName}")
                        showPasteNotesDialog = false
                    },
                    enabled = noteBody.isNotBlank(),
                    modifier = Modifier.testTag("confirm_paste_source_button")
                ) {
                    Text("Attach Source")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteNotesDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun sourceIconFor(kind: SourceKind): ImageVector = when (kind) {
    SourceKind.PDF -> Icons.Rounded.PictureAsPdf
    SourceKind.IMAGE -> Icons.Rounded.Image
    SourceKind.AUDIO -> Icons.Rounded.AudioFile
    SourceKind.VIDEO -> Icons.Rounded.VideoFile
    SourceKind.TEXT_DOCUMENT -> Icons.Rounded.Description
    SourceKind.PASTED_NOTES -> Icons.Rounded.EditNote
}
