package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.model.SourceKind
import com.example.export.StudyPdfExporter
import com.example.media.SourceLoader
import com.example.ui.components.MarkdownBlock
import com.example.ui.components.parseInlineMarkdown
import com.example.ui.components.parseMarkdownBlocks
import com.example.ui.components.stripMarkdownForPlainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAndPdfTest {

    @Test
    fun parseMarkdownBlocks_parsesHeadingsListsCodeAndParagraphs() {
        val sample = """
            ### Quantum Tunneling
            Particles can **cross barriers** classically forbidden.
            - Wave function decays exponentially
            1. Compute transmission coefficient
            ```kotlin
            fun tunnelProb(kappa: Double, width: Double) = Math.exp(-2 * kappa * width)
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(3, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals("Quantum Tunneling", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(blocks[3] is MarkdownBlock.NumberedItem)
        assertTrue(blocks[4] is MarkdownBlock.CodeBlock)
        assertEquals("kotlin", (blocks[4] as MarkdownBlock.CodeBlock).language)
    }

    @Test
    fun parseInlineMarkdown_stripsFormattingAndHandlesStreamingPartialBold() {
        val annotated = parseInlineMarkdown(
            raw = "Use **momentum** and `hbar` for **streaming",
            codeBgColor = Color.LightGray,
            codeTextColor = Color.Blue,
            accentColor = Color.Blue
        )
        assertFalse(annotated.text.contains("**"))
        assertFalse(annotated.text.contains("`"))
        assertTrue(annotated.text.contains("momentum"))
        assertTrue(annotated.text.contains("hbar"))
        assertTrue(annotated.text.contains("streaming"))
    }

    @Test
    fun stripMarkdownForPlainText_removesRawMarkdownMarkers() {
        val md = "### Key Formula\nUse **E = mc^2** and `c = 3e8`."
        val clean = stripMarkdownForPlainText(md)
        assertFalse(clean.contains("###"))
        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("`"))
        assertTrue(clean.contains("Key Formula"))
        assertTrue(clean.contains("E = mc^2"))
    }

    @Test
    fun buildSuggestedFileName_sanitizesTitle() {
        assertEquals(
            "krebs-cycle-overview-guide.pdf",
            StudyPdfExporter.buildSuggestedFileName("Krebs Cycle: Overview!")
        )
    }

    @Test
    fun fromPastedNotes_buildsValidSourceWithPreviewLabel() {
        val source = SourceLoader.fromPastedNotes("Thermodynamics Lecture", "Entropy increases in isolated systems.")
        assertEquals("Thermodynamics Lecture", source.displayName)
        assertEquals(SourceKind.PASTED_NOTES, source.kind)
        assertTrue(source.previewLabel().startsWith("Notes •"))
        assertEquals("Entropy increases in isolated systems.", source.textContent)
    }
}
