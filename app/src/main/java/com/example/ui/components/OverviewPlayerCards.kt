package com.example.ui.components

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AudioOverview
import com.example.data.model.VideoOverview
import com.example.data.model.VideoScene
import com.example.media.StudyAudioSynthesizer
import com.example.media.StudyVideoExporter
import com.example.ui.theme.FrauncesFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun AudioOverviewCard(
    overview: AudioOverview,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isPlaying by remember(overview.id) { mutableStateOf(false) }
    var positionMs by remember(overview.id) { mutableLongStateOf(0L) }
    var speedMultiplier by remember(overview.id) { mutableFloatStateOf(1.0f) }
    var showTranscript by remember(overview.id) { mutableStateOf(false) }
    var isExporting by remember(overview.id) { mutableStateOf(false) }

    val hasRealAudio = remember(overview.audioFilePath) {
        val path = overview.audioFilePath
        !path.isNullOrBlank() && File(path).exists()
    }
    val totalMs = overview.totalDurationMs.coerceAtLeast(1_000L)

    val mediaPlayer = remember(overview.id, overview.audioFilePath) {
        if (hasRealAudio) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(overview.audioFilePath!!)
                    prepare()
                }
            }.getOrNull()
        } else null
    }

    DisposableEffect(mediaPlayer) {
        mediaPlayer?.setOnCompletionListener {
            isPlaying = false
            positionMs = 0L
            runCatching { mediaPlayer.seekTo(0) }
        }
        onDispose {
            runCatching {
                if (mediaPlayer?.isPlaying == true) mediaPlayer.stop()
                mediaPlayer?.release()
            }
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer, speedMultiplier) {
        if (mediaPlayer != null) {
            runCatching {
                mediaPlayer.playbackParams = mediaPlayer.playbackParams.setSpeed(speedMultiplier)
            }
            if (isPlaying) {
                runCatching {
                    if (!mediaPlayer.isPlaying) mediaPlayer.start()
                }
                while (isPlaying) {
                    positionMs = runCatching { mediaPlayer.currentPosition.toLong() }.getOrDefault(positionMs)
                    delay(120L)
                }
            } else {
                runCatching {
                    if (mediaPlayer.isPlaying) mediaPlayer.pause()
                }
            }
        } else if (isPlaying) {
            // Timed fallback when local TTS voice data isn't installed on the device/emulator
            while (isPlaying) {
                delay(150L)
                val next = positionMs + (150L * speedMultiplier).toLong()
                if (next >= totalMs) {
                    positionMs = 0L
                    isPlaying = false
                } else {
                    positionMs = next
                }
            }
        }
    }

    val activeSegmentIdx = remember(positionMs, overview.segmentStartMs, overview.segments.size) {
        findActiveIndex(positionMs, overview.segmentStartMs, overview.segments.size)
    }

    val saveAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri: Uri? ->
        val path = overview.audioFilePath
        if (uri != null && !path.isNullOrBlank()) {
            isExporting = true
            scope.launch {
                val res = StudyAudioSynthesizer.exportAudioToUri(context, path, uri)
                isExporting = false
                onStatusMessage(
                    if (res.isSuccess) "Audio overview saved."
                    else res.exceptionOrNull()?.localizedMessage ?: "Failed to save audio file."
                )
            }
        }
    }

    val seekToMs: (Long) -> Unit = { targetMs ->
        val clamped = targetMs.coerceIn(0L, totalMs)
        positionMs = clamped
        runCatching { mediaPlayer?.seekTo(clamped.toInt()) }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .testTag("audio_overview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "AUDIO OVERVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = overview.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = formatDuration(totalMs),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Source: ${overview.sourceName}  •  ${overview.voiceEngineLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Animated Waveform + Playback Bar
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioWaveformBar(
                        isPlaying = isPlaying,
                        progressFraction = (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                        activeColor = MaterialTheme.colorScheme.primary,
                        inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                    )

                    Slider(
                        value = (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac -> seekToMs((frac * totalMs).toLong()) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatDuration(positionMs)} / ${formatDuration(totalMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val prevIdx = (activeSegmentIdx - 1).coerceAtLeast(0)
                                    val target = overview.segmentStartMs.getOrElse(prevIdx) { 0L }
                                    seekToMs(target)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous segment")
                            }
                            Surface(
                                onClick = { isPlaying = !isPlaying },
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("audio_overview_play_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause audio overview" else "Play audio overview",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val nextIdx = (activeSegmentIdx + 1).coerceAtMost(overview.segments.lastIndex.coerceAtLeast(0))
                                    val target = overview.segmentStartMs.getOrElse(nextIdx) { totalMs }
                                    seekToMs(target)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next segment")
                            }
                        }
                        Surface(
                            onClick = {
                                speedMultiplier = when (speedMultiplier) {
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    else -> 1.0f
                                }
                            },
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = "${speedMultiplier}x",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Current Speaker Spotlight
            val currentSegment = overview.segments.getOrNull(activeSegmentIdx)
            if (currentSegment != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SpeakerBadge(speaker = currentSegment.speaker)
                            if (currentSegment.keyTerm.isNotBlank()) {
                                Text(
                                    text = currentSegment.keyTerm,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = currentSegment.line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Action Row: Toggle Full Transcript + Download WAV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showTranscript = !showTranscript },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (showTranscript) "Hide Transcript" else "Transcript (${overview.segments.size} turns)"
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showTranscript) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (hasRealAudio) {
                    OutlinedButton(
                        onClick = {
                            val safeName = overview.title
                                .lowercase(Locale.US)
                                .replace(Regex("[^a-z0-9]+"), "-")
                                .trim('-')
                                .ifBlank { "audio-overview" }
                            saveAudioLauncher.launch("$safeName.wav")
                        },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("audio_overview_export_button")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isExporting) "Saving..." else "Save WAV", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (showTranscript) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (overview.summaryHighlights.isNotEmpty()) {
                        Text(
                            text = "Episode Takeaways",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        overview.summaryHighlights.forEach { hl ->
                            Text("• $hl", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    overview.segments.forEachIndexed { idx, seg ->
                        val isCurrent = idx == activeSegmentIdx
                        Surface(
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val target = overview.segmentStartMs.getOrElse(idx) { 0L }
                                    seekToMs(target)
                                    isPlaying = true
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SpeakerBadge(speaker = seg.speaker)
                                    Text(
                                        text = formatDuration(overview.segmentStartMs.getOrElse(idx) { 0L }),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(text = seg.line, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoOverviewCard(
    overview: VideoOverview,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isPlaying by remember(overview.id) { mutableStateOf(false) }
    var isMuted by remember(overview.id) { mutableStateOf(false) }
    var positionMs by remember(overview.id) { mutableLongStateOf(0L) }
    var showFullscreen by remember(overview.id) { mutableStateOf(false) }
    var isExportingMp4 by remember(overview.id) { mutableStateOf(false) }

    val hasRealAudio = remember(overview.narrationAudioPath) {
        val path = overview.narrationAudioPath
        !path.isNullOrBlank() && File(path).exists()
    }
    val totalMs = overview.totalDurationMs.coerceAtLeast(
        overview.scenes.sumOf { it.durationSeconds * 1000L }.coerceAtLeast(6_000L)
    )

    val mediaPlayer = remember(overview.id, overview.narrationAudioPath) {
        if (hasRealAudio) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(overview.narrationAudioPath!!)
                    prepare()
                }
            }.getOrNull()
        } else null
    }

    DisposableEffect(mediaPlayer) {
        mediaPlayer?.setOnCompletionListener {
            isPlaying = false
            positionMs = 0L
            runCatching { mediaPlayer.seekTo(0) }
        }
        onDispose {
            runCatching {
                if (mediaPlayer?.isPlaying == true) mediaPlayer.stop()
                mediaPlayer?.release()
            }
        }
    }

    LaunchedEffect(mediaPlayer, isMuted) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayer?.setVolume(vol, vol) }
    }

    LaunchedEffect(isPlaying, mediaPlayer) {
        if (mediaPlayer != null) {
            if (isPlaying) {
                runCatching {
                    if (!mediaPlayer.isPlaying) mediaPlayer.start()
                }
                while (isPlaying) {
                    positionMs = runCatching { mediaPlayer.currentPosition.toLong() }.getOrDefault(positionMs)
                    delay(120L)
                }
            } else {
                runCatching {
                    if (mediaPlayer.isPlaying) mediaPlayer.pause()
                }
            }
        } else if (isPlaying) {
            while (isPlaying) {
                delay(150L)
                val next = positionMs + 150L
                if (next >= totalMs) {
                    positionMs = 0L
                    isPlaying = false
                } else {
                    positionMs = next
                }
            }
        }
    }

    val activeSceneIdx = remember(positionMs, overview.sceneStartMs, overview.scenes.size) {
        findActiveIndex(positionMs, overview.sceneStartMs, overview.scenes.size)
    }
    val activeScene = overview.scenes.getOrNull(activeSceneIdx) ?: overview.scenes.firstOrNull()

    val saveMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri: Uri? ->
        if (uri != null) {
            isExportingMp4 = true
            scope.launch {
                val res = StudyVideoExporter.exportVideoOverviewToUri(context, overview, uri)
                isExportingMp4 = false
                onStatusMessage(
                    if (res.isSuccess) "Video overview MP4 saved."
                    else res.exceptionOrNull()?.localizedMessage ?: "Unable to export MP4 video."
                )
            }
        }
    }

    val seekToScene: (Int) -> Unit = { idx ->
        val safeIdx = idx.coerceIn(0, overview.scenes.lastIndex.coerceAtLeast(0))
        val targetMs = overview.sceneStartMs.getOrElse(safeIdx) {
            (safeIdx.toLong() * totalMs) / overview.scenes.size.coerceAtLeast(1)
        }
        positionMs = targetMs
        runCatching { mediaPlayer?.seekTo(targetMs.toInt()) }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .testTag("video_overview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "VIDEO OVERVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = overview.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { showFullscreen = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_overview_fullscreen_button")
                ) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = "Open fullscreen video")
                }
            }

            Text(
                text = "Source: ${overview.sourceName}  •  ${overview.scenes.size} visual scenes  •  ${formatDuration(totalMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (activeScene != null) {
                VideoSceneStage(
                    scene = activeScene,
                    sceneIndex = activeSceneIdx,
                    totalScenes = overview.scenes.size,
                    isPlaying = isPlaying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { isPlaying = !isPlaying }
                )
            }

            // Scene Scrubber & Controls
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Slider(
                    value = (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        val target = (frac * totalMs).toLong().coerceIn(0L, totalMs)
                        positionMs = target
                        runCatching { mediaPlayer?.seekTo(target.toInt()) }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatDuration(positionMs)} / ${formatDuration(totalMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { seekToScene(activeSceneIdx - 1) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous scene")
                        }
                        Surface(
                            onClick = { isPlaying = !isPlaying },
                            color = MaterialTheme.colorScheme.tertiary,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("video_overview_play_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause video overview" else "Play video overview",
                                    tint = MaterialTheme.colorScheme.onTertiary
                                )
                            }
                        }
                        IconButton(
                            onClick = { seekToScene(activeSceneIdx + 1) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next scene")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasRealAudio) {
                            IconButton(
                                onClick = { isMuted = !isMuted },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute narration" else "Mute narration"
                                )
                            }
                        }
                    }
                }
            }

            // Scene Pills + Export MP4
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    overview.scenes.forEachIndexed { idx, _ ->
                        val selected = idx == activeSceneIdx
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (selected) 22.dp else 8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.outline
                                )
                                .clickable { seekToScene(idx) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val safeName = overview.title
                            .lowercase(Locale.US)
                            .replace(Regex("[^a-z0-9]+"), "-")
                            .trim('-')
                            .ifBlank { "video-overview" }
                        saveMp4Launcher.launch("$safeName.mp4")
                    },
                    enabled = !isExportingMp4,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("video_overview_export_button")
                ) {
                    if (isExportingMp4) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isExportingMp4) "Rendering MP4..." else "Save MP4", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    if (showFullscreen && activeScene != null) {
        Dialog(
            onDismissRequest = { showFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color(0xFF0E121D),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = overview.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showFullscreen = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close fullscreen", tint = Color.White)
                        }
                    }

                    VideoSceneStage(
                        scene = activeScene,
                        sceneIndex = activeSceneIdx,
                        totalScenes = overview.scenes.size,
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { seekToScene(activeSceneIdx - 1) }) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous scene", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            onClick = { isPlaying = !isPlaying },
                            color = MaterialTheme.colorScheme.tertiary,
                            shape = CircleShape,
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        IconButton(onClick = { seekToScene(activeSceneIdx + 1) }) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next scene", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSceneStage(
    scene: VideoScene,
    sceneIndex: Int,
    totalScenes: Int,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val gradients = listOf(
        Color(0xFF141B33) to Color(0xFF2D4FE0),
        Color(0xFF0E2926) to Color(0xFF148F6B),
        Color(0xFF2B1B14) to Color(0xFFD96B27),
        Color(0xFF1D1836) to Color(0xFF6B4FE0)
    )
    val (c1, c2) = gradients[scene.accentIndex.coerceIn(0, gradients.lastIndex)]

    val pulseTransition = rememberInfiniteTransition(label = "scene_bg")
    val drift by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    Box(
        modifier = modifier
            .background(Brush.linearGradient(listOf(c1, c2)))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val shift = if (isPlaying) drift * 22.dp.toPx() else 0f
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.86f - shift, size.height * 0.20f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.14f + shift, size.height * 0.85f)
            )
        }

        AnimatedContent(
            targetState = scene,
            transitionSpec = { fadeIn(tween(360)) togetherWith fadeOut(tween(240)) },
            label = "scene_transition"
        ) { currentScene ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "SCENE ${sceneIndex + 1}/$totalScenes • ${currentScene.visualType}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (currentScene.highlightCallout.isNotBlank()) {
                        Surface(
                            color = Color(0xFFFFE082).copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = currentScene.highlightCallout,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFE082),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = currentScene.heading,
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    color = Color.White
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    currentScene.visualBullets.take(3).forEachIndexed { idx, bullet ->
                        Surface(
                            color = Color.White.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF90CAF9)
                                )
                                Text(
                                    text = bullet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = currentScene.narration,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF4F2EC),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeakerBadge(speaker: String) {
    val isHost = speaker.equals("Host", ignoreCase = true)
    Surface(
        color = if (isHost) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = speaker,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isHost) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun AudioWaveformBar(
    isPlaying: Boolean,
    progressFraction: Float,
    activeColor: Color,
    inactiveColor: Color
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        val barCount = 32
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        for (i in 0 until barCount) {
            val baseRatio = 0.25f + 0.55f * abs(sin(i * 0.65f))
            val animRatio = if (isPlaying) {
                (0.25f + 0.65f * abs(sin(i * 0.55f + phase))).coerceIn(0.2f, 1f)
            } else {
                baseRatio
            }
            val barH = size.height * animRatio
            val top = (size.height - barH) / 2f
            val x = i * (barWidth + gap)
            val barProgress = i.toFloat() / barCount.toFloat()
            val color = if (barProgress <= progressFraction) activeColor else inactiveColor
            drawRoundRect(
                color = color,
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

private fun findActiveIndex(positionMs: Long, startOffsets: List<Long>, count: Int): Int {
    if (count <= 0) return 0
    if (startOffsets.isEmpty()) return 0
    var active = 0
    for (i in startOffsets.indices) {
        if (positionMs >= startOffsets[i]) active = i else break
    }
    return active.coerceIn(0, count - 1)
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
