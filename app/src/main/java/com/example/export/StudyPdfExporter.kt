package com.example.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.ChatMessage
import com.example.data.model.StudyConcept
import com.example.ui.components.MarkdownBlock
import com.example.ui.components.parseMarkdownBlocks
import com.example.ui.components.stripMarkdownForPlainText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StudyPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 44f
    private const val MARGIN_TOP = 44f
    private const val MARGIN_BOTTOM = 48f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN_H * 2).toInt()

    private const val BRAND_INDIGO = 0xFF2D4FE0.toInt()
    private const val BRAND_DEEP = 0xFF161A24.toInt()
    private const val BRAND_MUTED = 0xFF5A6171.toInt()
    private const val BRAND_SAGE = 0xFF148F6B.toInt()
    private const val BRAND_AMBER = 0xFFD96B27.toInt()
    private const val CARD_FILL = 0xFFF4F6FB.toInt()
    private const val CODE_FILL = 0xFFEFF2F9.toInt()
    private const val DIVIDER_COLOR = 0xFFE0E4EE.toInt()

    suspend fun exportConceptGuideToUri(
        context: Context,
        uri: Uri,
        concept: StudyConcept,
        chatMessages: List<ChatMessage>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val document = PdfDocument()
            try {
                val writer = PdfPageWriter(document)
                writer.drawHeaderBanner(
                    title = concept.title.ifBlank { "AI Study Guide" },
                    subtitle = "${concept.subject.ifBlank { "General" }}  •  ${concept.difficulty}  •  Mastery ${concept.masteryPercent}%"
                )

                if (concept.summary.isNotBlank()) {
                    writer.drawSectionHeading("Overview & Core Explanation", BRAND_INDIGO)
                    writer.drawMarkdownBody(concept.summary)
                }

                if (concept.analogy.isNotBlank()) {
                    writer.drawSectionHeading("Intuitive Analogy", BRAND_SAGE)
                    writer.drawCalloutBox(
                        text = stripMarkdownForPlainText(concept.analogy),
                        accentColor = BRAND_SAGE
                    )
                }

                if (concept.keyPoints.isNotEmpty()) {
                    writer.drawSectionHeading("Key Principles", BRAND_INDIGO)
                    concept.keyPoints.forEachIndexed { idx, point ->
                        writer.drawBulletItem("${idx + 1}.", stripMarkdownForPlainText(point), BRAND_INDIGO)
                    }
                    writer.advance(6f)
                }

                if (concept.pitfalls.isNotEmpty()) {
                    writer.drawSectionHeading("Common Pitfalls to Avoid", BRAND_AMBER)
                    concept.pitfalls.forEach { pitfall ->
                        writer.drawBulletItem("!", stripMarkdownForPlainText(pitfall), BRAND_AMBER)
                    }
                    writer.advance(6f)
                }

                if (concept.visualNodes.isNotEmpty()) {
                    writer.drawSectionHeading("Concept Map Breakdown", BRAND_INDIGO)
                    concept.visualNodes.forEach { node ->
                        val detail = if (node.detail.isNotBlank()) " — ${stripMarkdownForPlainText(node.detail)}" else ""
                        writer.drawBulletItem("•", "${node.label} (${node.role})$detail", BRAND_INDIGO)
                    }
                    writer.advance(6f)
                }

                if (chatMessages.isNotEmpty()) {
                    writer.drawSectionHeading("AI Tutor Q&A Notes", BRAND_INDIGO)
                    chatMessages.forEach { message ->
                        val speaker = if (message.isUser) "You asked:" else "Gemini Tutor:"
                        val speakerColor = if (message.isUser) BRAND_DEEP else BRAND_INDIGO
                        writer.drawLabel(speaker, speakerColor)
                        message.attachedSourceName?.let { srcName ->
                            writer.drawBulletItem("•", "Attached Source: $srcName", BRAND_INDIGO)
                        }
                        writer.drawMarkdownBody(message.text)
                        message.audioOverview?.let { audio ->
                            writer.drawLabel("Audio Overview: ${audio.title}", BRAND_SAGE)
                            audio.segments.forEach { seg ->
                                writer.drawBulletItem("•", "${seg.speaker}: ${seg.line}", BRAND_SAGE)
                            }
                        }
                        message.videoOverview?.let { video ->
                            writer.drawLabel("Video Overview: ${video.title}", BRAND_AMBER)
                            video.scenes.forEach { scene ->
                                writer.drawBulletItem(
                                    "${scene.sceneNumber}.",
                                    "${scene.heading} — ${scene.narration}",
                                    BRAND_AMBER
                                )
                            }
                        }
                        writer.drawThinDivider()
                    }
                }

                writer.finishCurrentPage()

                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    document.writeTo(outputStream)
                    outputStream.flush()
                } ?: error("Unable to open destination file for writing.")
            } finally {
                document.close()
            }
        }
    }

    fun buildSuggestedFileName(title: String): String {
        val clean = title
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "study-guide" }
        return "$clean-guide.pdf"
    }

    private class PdfPageWriter(private val document: PdfDocument) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = MARGIN_TOP

        private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_DEEP
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        private val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_DEEP
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val subHeadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_DEEP
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_INDIGO
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_DEEP
            textSize = 9.8f
            typeface = Typeface.MONOSPACE
        }
        private val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_MUTED
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private val dateStamp = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())

        init {
            startNewPage()
        }

        private fun startNewPage() {
            finishCurrentPage()
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = document.startPage(pageInfo)
            canvas = currentPage?.canvas
            y = MARGIN_TOP
        }

        fun finishCurrentPage() {
            val page = currentPage ?: return
            val c = page.canvas
            // Draw page footer before closing
            val footerY = PAGE_HEIGHT - 22f
            val linePaint = Paint().apply {
                color = DIVIDER_COLOR
                strokeWidth = 1f
            }
            c.drawLine(MARGIN_H, footerY - 12f, PAGE_WIDTH - MARGIN_H, footerY - 12f, linePaint)
            c.drawText(
                "StudyPulse  •  Made By Gourab  •  Supported By Gemini - Google AI Studio",
                MARGIN_H,
                footerY,
                footerPaint
            )
            val pageLabel = "Page $pageNumber"
            val labelWidth = footerPaint.measureText(pageLabel)
            c.drawText(pageLabel, PAGE_WIDTH - MARGIN_H - labelWidth, footerY, footerPaint)

            document.finishPage(page)
            currentPage = null
            canvas = null
        }

        private fun ensureSpace(heightNeeded: Float) {
            if (y + heightNeeded > PAGE_HEIGHT - MARGIN_BOTTOM) {
                startNewPage()
            }
        }

        fun advance(points: Float) {
            y += points
        }

        fun drawHeaderBanner(title: String, subtitle: String) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 19f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE0E7FF.toInt()
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD2DBFF.toInt()
                textSize = 8.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            val innerWidth = (CONTENT_WIDTH - 32).coerceAtLeast(100)
            val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, innerWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.05f)
                .build()
            val subLayout = StaticLayout.Builder.obtain(subtitle, 0, subtitle.length, subPaint, innerWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()

            val bannerHeight = 16f + 14f + titleLayout.height + 6f + subLayout.height + 16f
            ensureSpace(bannerHeight + 14f)

            val c = canvas ?: return
            val rect = RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + bannerHeight)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_INDIGO }
            c.drawRoundRect(rect, 14f, 14f, bgPaint)

            var cursorY = y + 14f
            c.drawText("STUDYPULSE AI GUIDE  •  $dateStamp", MARGIN_H + 16f, cursorY + 8f, badgePaint)
            cursorY += 16f

            c.save()
            c.translate(MARGIN_H + 16f, cursorY)
            titleLayout.draw(c)
            c.restore()
            cursorY += titleLayout.height + 6f

            c.save()
            c.translate(MARGIN_H + 16f, cursorY)
            subLayout.draw(c)
            c.restore()

            y += bannerHeight + 18f
        }

        fun drawSectionHeading(title: String, color: Int) {
            ensureSpace(32f)
            val c = canvas ?: return
            sectionPaint.color = color
            c.drawText(title, MARGIN_H, y + 12f, sectionPaint)
            y += 18f
            val underlinePaint = Paint().apply {
                this.color = DIVIDER_COLOR
                strokeWidth = 1f
            }
            c.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, underlinePaint)
            y += 10f
        }

        fun drawLabel(label: String, color: Int) {
            ensureSpace(18f)
            boldBodyPaint.color = color
            canvas?.drawText(label, MARGIN_H, y + 10f, boldBodyPaint)
            boldBodyPaint.color = BRAND_DEEP
            y += 16f
        }

        fun drawThinDivider() {
            ensureSpace(14f)
            val paint = Paint().apply {
                color = DIVIDER_COLOR
                strokeWidth = 0.8f
            }
            canvas?.drawLine(MARGIN_H, y + 4f, PAGE_WIDTH - MARGIN_H, y + 4f, paint)
            y += 12f
        }

        fun drawCalloutBox(text: String, accentColor: Int) {
            val innerWidth = (CONTENT_WIDTH - 28).coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, bodyPaint, innerWidth)
                .setLineSpacing(2f, 1.15f)
                .build()
            val boxHeight = layout.height + 20f
            if (boxHeight < PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM) {
                ensureSpace(boxHeight + 8f)
                val c = canvas ?: return
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD_FILL }
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                c.drawRoundRect(
                    RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + boxHeight),
                    10f,
                    10f,
                    bgPaint
                )
                c.drawRoundRect(
                    RectF(MARGIN_H, y + 6f, MARGIN_H + 4f, y + boxHeight - 6f),
                    2f,
                    2f,
                    barPaint
                )
                c.save()
                c.translate(MARGIN_H + 14f, y + 10f)
                layout.draw(c)
                c.restore()
                y += boxHeight + 10f
            } else {
                drawPaginatedText(text, bodyPaint, MARGIN_H, CONTENT_WIDTH)
            }
        }

        fun drawBulletItem(marker: String, text: String, markerColor: Int) {
            val indent = 18f
            val textWidth = (CONTENT_WIDTH - indent.toInt()).coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, bodyPaint, textWidth)
                .setLineSpacing(1.5f, 1.15f)
                .build()

            if (layout.height + 6f < PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM) {
                ensureSpace(layout.height + 6f)
                val c = canvas ?: return
                boldBodyPaint.color = markerColor
                c.drawText(marker, MARGIN_H + 2f, y + 11f, boldBodyPaint)
                boldBodyPaint.color = BRAND_DEEP
                c.save()
                c.translate(MARGIN_H + indent, y)
                layout.draw(c)
                c.restore()
                y += layout.height + 6f
            } else {
                ensureSpace(16f)
                boldBodyPaint.color = markerColor
                canvas?.drawText(marker, MARGIN_H + 2f, y + 11f, boldBodyPaint)
                boldBodyPaint.color = BRAND_DEEP
                drawPaginatedText(text, bodyPaint, MARGIN_H + indent, textWidth)
            }
        }

        fun drawMarkdownBody(markdown: String) {
            val blocks = parseMarkdownBlocks(markdown)
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val clean = stripMarkdownForPlainText(block.text)
                        drawPaginatedText(clean, subHeadingPaint, MARGIN_H, CONTENT_WIDTH)
                        y += 2f
                    }
                    is MarkdownBlock.BulletItem -> {
                        drawBulletItem("•", stripMarkdownForPlainText(block.text), BRAND_INDIGO)
                    }
                    is MarkdownBlock.NumberedItem -> {
                        drawBulletItem("${block.number}.", stripMarkdownForPlainText(block.text), BRAND_INDIGO)
                    }
                    is MarkdownBlock.Quote -> {
                        drawCalloutBox(stripMarkdownForPlainText(block.text), BRAND_INDIGO)
                    }
                    is MarkdownBlock.CodeBlock -> {
                        drawCodeBlock(block.language, block.code)
                    }
                    MarkdownBlock.Divider -> {
                        drawThinDivider()
                    }
                    is MarkdownBlock.Paragraph -> {
                        drawPaginatedText(
                            text = stripMarkdownForPlainText(block.text),
                            paint = bodyPaint,
                            x = MARGIN_H,
                            width = CONTENT_WIDTH
                        )
                        y += 4f
                    }
                }
            }
        }

        private fun drawCodeBlock(language: String, code: String) {
            val header = if (language.isNotBlank()) "[${language.uppercase()}]\n$code" else code
            val innerWidth = (CONTENT_WIDTH - 20).coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(header, 0, header.length, codePaint, innerWidth)
                .setLineSpacing(1.5f, 1.12f)
                .build()
            val height = layout.height + 16f
            if (height < PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM) {
                ensureSpace(height + 6f)
                val c = canvas ?: return
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CODE_FILL }
                c.drawRoundRect(
                    RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + height),
                    8f,
                    8f,
                    bgPaint
                )
                c.save()
                c.translate(MARGIN_H + 10f, y + 8f)
                layout.draw(c)
                c.restore()
                y += height + 8f
            } else {
                drawPaginatedText(header, codePaint, MARGIN_H + 8f, innerWidth)
            }
        }

        private fun drawPaginatedText(
            text: String,
            paint: TextPaint,
            x: Float,
            width: Int
        ) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setLineSpacing(1.5f, 1.18f)
                .build()

            var lineIndex = 0
            while (lineIndex < layout.lineCount) {
                val lineHeight = (layout.getLineBottom(lineIndex) - layout.getLineTop(lineIndex)).toFloat()
                if (y + lineHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    startNewPage()
                }
                val c = canvas ?: return
                val start = layout.getLineStart(lineIndex)
                val end = layout.getLineEnd(lineIndex)
                val baseline = y - layout.getLineTop(lineIndex) + (layout.getLineBaseline(lineIndex))
                c.drawText(text, start, end, x, baseline, paint)
                y += lineHeight
                lineIndex++
            }
            y += 4f
        }
    }
}
