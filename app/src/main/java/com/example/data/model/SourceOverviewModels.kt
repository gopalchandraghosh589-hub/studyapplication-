package com.example.data.model

import java.util.UUID

enum class SourceKind(val label: String) {
    PDF("PDF"),
    IMAGE("Image"),
    AUDIO("Audio"),
    VIDEO("Video"),
    TEXT_DOCUMENT("Document"),
    PASTED_NOTES("Notes")
}

data class StudySource(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val mimeType: String,
    val kind: SourceKind,
    val sizeBytes: Long,
    val uriString: String? = null,
    val inlineBytes: ByteArray? = null,
    val textContent: String? = null
) {
    fun previewLabel(): String {
        val sizeText = when {
            sizeBytes <= 0L -> "${textContent?.length ?: 0} chars"
            sizeBytes < 1024L -> "$sizeBytes B"
            sizeBytes < 1024L * 1024L -> "${sizeBytes / 1024L} KB"
            else -> String.format(java.util.Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
        }
        return "${kind.label} • $sizeText"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StudySource) return false
        return id == other.id &&
            displayName == other.displayName &&
            mimeType == other.mimeType &&
            kind == other.kind &&
            sizeBytes == other.sizeBytes &&
            uriString == other.uriString &&
            textContent == other.textContent
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + kind.hashCode()
        result = 31 * result + sizeBytes.hashCode()
        return result
    }
}

data class AudioSegment(
    val speaker: String,
    val line: String,
    val keyTerm: String = ""
)

data class AudioOverview(
    val id: String = UUID.randomUUID().toString(),
    val sourceName: String,
    val title: String,
    val summaryHighlights: List<String>,
    val segments: List<AudioSegment>,
    val audioFilePath: String? = null,
    val segmentStartMs: List<Long> = emptyList(),
    val totalDurationMs: Long = 0L,
    val voiceEngineLabel: String = "Synthesized Speech"
)

data class VideoScene(
    val sceneNumber: Int,
    val heading: String,
    val visualType: String,
    val visualBullets: List<String>,
    val highlightCallout: String,
    val narration: String,
    val durationSeconds: Int,
    val accentIndex: Int = 0
)

data class VideoOverview(
    val id: String = UUID.randomUUID().toString(),
    val sourceName: String,
    val title: String,
    val scenes: List<VideoScene>,
    val narrationAudioPath: String? = null,
    val sceneStartMs: List<Long> = emptyList(),
    val totalDurationMs: Long = 0L
)
