package com.example.media

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.AudioOverview
import com.example.data.model.AudioSegment
import com.example.data.model.VideoOverview
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID

object StudyAudioSynthesizer {

    private const val TAG = "StudyAudioSynthesizer"
    private const val PAUSE_BETWEEN_MS = 280

    data class SynthesizedAudioResult(
        val audioFilePath: String?,
        val segmentStartMs: List<Long>,
        val totalDurationMs: Long,
        val engineLabel: String
    )

    suspend fun synthesizeAudioOverview(
        context: Context,
        overview: AudioOverview
    ): AudioOverview = withContext(Dispatchers.IO) {
        val pairs = overview.segments.map { seg ->
            val isHost = seg.speaker.equals("Host", ignoreCase = true)
            SpeechCue(
                text = seg.line,
                pitch = if (isHost) 1.06f else 0.90f,
                rate = if (isHost) 1.03f else 0.97f
            )
        }
        val result = synthesizeCues(
            context = context,
            cues = pairs,
            filePrefix = "audio_overview_${overview.id.take(8)}"
        )
        overview.copy(
            audioFilePath = result.audioFilePath,
            segmentStartMs = result.segmentStartMs,
            totalDurationMs = result.totalDurationMs,
            voiceEngineLabel = result.engineLabel
        )
    }

    suspend fun synthesizeVideoNarration(
        context: Context,
        overview: VideoOverview
    ): VideoOverview = withContext(Dispatchers.IO) {
        val cues = overview.scenes.map { scene ->
            SpeechCue(
                text = scene.narration,
                pitch = 1.0f,
                rate = 1.02f
            )
        }
        val result = synthesizeCues(
            context = context,
            cues = cues,
            filePrefix = "video_narration_${overview.id.take(8)}"
        )
        overview.copy(
            narrationAudioPath = result.audioFilePath,
            sceneStartMs = result.segmentStartMs,
            totalDurationMs = result.totalDurationMs
        )
    }

    suspend fun exportAudioToUri(
        context: Context,
        audioFilePath: String,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(audioFilePath)
            require(sourceFile.exists() && sourceFile.length() > 44L) {
                "Audio file is not available to export."
            }
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                out.flush()
            } ?: error("Unable to open destination file.")
            Unit
        }
    }

    private data class SpeechCue(
        val text: String,
        val pitch: Float,
        val rate: Float
    )

    private suspend fun synthesizeCues(
        context: Context,
        cues: List<SpeechCue>,
        filePrefix: String
    ): SynthesizedAudioResult {
        if (cues.isEmpty()) {
            return SynthesizedAudioResult(null, emptyList(), 0L, "No segments")
        }

        val outDir = File(context.cacheDir, "studypulse_overviews").apply { mkdirs() }
        val masterFile = File(outDir, "${filePrefix}_${UUID.randomUUID().toString().take(6)}.wav")

        val initDeferred = CompletableDeferred<Int>()
        var tts: TextToSpeech? = null
        try {
            tts = withContext(Dispatchers.Main) {
                TextToSpeech(context.applicationContext) { status ->
                    initDeferred.complete(status)
                }
            }
            val status = withTimeoutOrNull(8_000L) { initDeferred.await() } ?: TextToSpeech.ERROR
            if (status != TextToSpeech.SUCCESS) {
                return buildEstimatedFallback(cues, "Synced Visual Script (TTS unavailable)")
            }

            withContext(Dispatchers.Main) {
                tts.language = Locale.US
            }

            val tempFiles = mutableListOf<File>()
            try {
                cues.forEachIndexed { idx, cue ->
                    val segFile = File(outDir, "seg_${idx}_${System.nanoTime()}.wav")
                    val done = CompletableDeferred<Boolean>()
                    val utteranceId = "utt_$idx"
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) {
                            if (id == utteranceId) done.complete(true)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            if (id == utteranceId) done.complete(false)
                        }
                        override fun onError(id: String?, errorCode: Int) {
                            if (id == utteranceId) done.complete(false)
                        }
                    })

                    val synthResult = withContext(Dispatchers.Main) {
                        tts.setPitch(cue.pitch)
                        tts.setSpeechRate(cue.rate)
                        tts.synthesizeToFile(cue.text, Bundle(), segFile, utteranceId)
                    }

                    if (synthResult != TextToSpeech.SUCCESS) {
                        return buildEstimatedFallback(cues, "Synced Visual Script (TTS error)")
                    }
                    val ok = withTimeoutOrNull(20_000L) { done.await() } == true
                    if (!ok || !segFile.exists() || segFile.length() <= 44L) {
                        return buildEstimatedFallback(cues, "Synced Visual Script (TTS unavailable)")
                    }
                    tempFiles.add(segFile)
                }

                val merged = mergeWavFiles(tempFiles, masterFile)
                return if (merged != null) {
                    merged
                } else {
                    buildEstimatedFallback(cues, "Synced Visual Script")
                }
            } finally {
                tempFiles.forEach { runCatching { it.delete() } }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio synthesis fell back to timed script", e)
            return buildEstimatedFallback(cues, "Synced Visual Script")
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    tts?.stop()
                    tts?.shutdown()
                }
            }
        }
    }

    private fun buildEstimatedFallback(
        cues: List<SpeechCue>,
        label: String
    ): SynthesizedAudioResult {
        val starts = mutableListOf<Long>()
        var cursorMs = 0L
        cues.forEach { cue ->
            starts.add(cursorMs)
            val wordCount = cue.text.split(Regex("\\s+")).count { it.isNotBlank() }
            val estMs = ((wordCount / 2.4f) * 1000f).toLong().coerceIn(3_500L, 18_000L)
            cursorMs += estMs + PAUSE_BETWEEN_MS
        }
        return SynthesizedAudioResult(
            audioFilePath = null,
            segmentStartMs = starts,
            totalDurationMs = cursorMs.coerceAtLeast(4_000L),
            engineLabel = label
        )
    }

    private data class WavChunkInfo(
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val pcmData: ByteArray
    )

    private fun mergeWavFiles(segmentFiles: List<File>, outputFile: File): SynthesizedAudioResult? {
        val parsed = segmentFiles.mapNotNull { parseWav(it) }
        if (parsed.size != segmentFiles.size || parsed.isEmpty()) return null

        val ref = parsed.first()
        val bytesPerSample = (ref.bitsPerSample / 8).coerceAtLeast(1)
        val byteRate = ref.sampleRate * ref.channels * bytesPerSample
        if (byteRate <= 0) return null

        val silenceByteCount = ((ref.sampleRate * PAUSE_BETWEEN_MS) / 1000) * ref.channels * bytesPerSample
        val silenceBytes = ByteArray(silenceByteCount)

        val pcmStream = ByteArrayOutputStream()
        val startOffsets = mutableListOf<Long>()
        var totalPcmBytes = 0L

        parsed.forEachIndexed { idx, chunk ->
            val currentMs = (totalPcmBytes * 1000L) / byteRate
            startOffsets.add(currentMs)
            pcmStream.write(chunk.pcmData)
            totalPcmBytes += chunk.pcmData.size
            if (idx < parsed.lastIndex) {
                pcmStream.write(silenceBytes)
                totalPcmBytes += silenceBytes.size
            }
        }

        val allPcm = pcmStream.toByteArray()
        writeWavFile(
            file = outputFile,
            sampleRate = ref.sampleRate,
            channels = ref.channels,
            bitsPerSample = ref.bitsPerSample,
            pcmData = allPcm
        )

        val totalMs = (totalPcmBytes * 1000L) / byteRate
        return SynthesizedAudioResult(
            audioFilePath = outputFile.absolutePath,
            segmentStartMs = startOffsets,
            totalDurationMs = totalMs,
            engineLabel = "Multi-Voice Audio (${ref.sampleRate / 1000} kHz WAV)"
        )
    }

    private fun parseWav(file: File): WavChunkInfo? {
        val bytes = file.readBytes()
        if (bytes.size < 44) return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null

        var offset = 12
        var sampleRate = 22050
        var channels = 1
        var bitsPerSample = 16
        var pcmData: ByteArray? = null

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4)
            val chunkSize = bb.getInt(offset + 4)
            val dataStart = offset + 8
            if (chunkSize < 0 || dataStart + chunkSize > bytes.size) break

            when (chunkId) {
                "fmt " -> {
                    if (chunkSize >= 16) {
                        channels = bb.getShort(dataStart + 2).toInt()
                        sampleRate = bb.getInt(dataStart + 4)
                        bitsPerSample = bb.getShort(dataStart + 14).toInt()
                    }
                }
                "data" -> {
                    pcmData = bytes.copyOfRange(dataStart, dataStart + chunkSize)
                }
            }
            offset = dataStart + chunkSize + (chunkSize % 2)
        }

        val finalPcm = pcmData ?: return null
        return WavChunkInfo(sampleRate, channels, bitsPerSample, finalPcm)
    }

    private fun writeWavFile(
        file: File,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        pcmData: ByteArray
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + pcmData.size)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(pcmData.size)
        }.array()

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmData)
            out.flush()
        }
    }
}
