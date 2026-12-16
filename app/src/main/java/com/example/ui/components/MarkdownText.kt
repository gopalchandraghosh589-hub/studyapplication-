package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class BulletItem(val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    baseStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    isUserBubble: Boolean = false
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val codeBgColor = if (isUserBubble) {
        Color.White.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val codeTextColor = if (isUserBubble) {
        color
    } else {
        MaterialTheme.colorScheme.primary
    }
    val accentColor = if (isUserBubble) color else MaterialTheme.colorScheme.primary
    val quoteBarColor = if (isUserBubble) color.copy(alpha = 0.65f) else MaterialTheme.colorScheme.primary

    SelectionContainer(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val headingStyle = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = parseInlineMarkdown(
                                raw = block.text,
                                codeBgColor = codeBgColor,
                                codeTextColor = codeTextColor,
                                accentColor = accentColor
                            ),
                            style = headingStyle,
                            color = color,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    is MarkdownBlock.BulletItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indentLevel * 12).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = baseStyle.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = parseInlineMarkdown(
                                    raw = block.text,
                                    codeBgColor = codeBgColor,
                                    codeTextColor = codeTextColor,
                                    accentColor = accentColor
                                ),
                                style = baseStyle,
                                color = color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.NumberedItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indentLevel * 12).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = baseStyle.copy(fontWeight = FontWeight.SemiBold),
                                color = accentColor
                            )
                            Text(
                                text = parseInlineMarkdown(
                                    raw = block.text,
                                    codeBgColor = codeBgColor,
                                    codeTextColor = codeTextColor,
                                    accentColor = accentColor
                                ),
                                style = baseStyle,
                                color = color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = if (isUserBubble) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .background(quoteBarColor, RoundedCornerShape(2.dp))
                            )
                            Text(
                                text = parseInlineMarkdown(
                                    raw = block.text,
                                    codeBgColor = codeBgColor,
                                    codeTextColor = codeTextColor,
                                    accentColor = accentColor
                                ),
                                style = baseStyle.copy(fontStyle = FontStyle.Italic),
                                color = color.copy(alpha = 0.92f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.CodeBlock -> {
                        CodeBlockCard(
                            language = block.language,
                            code = block.code,
                            isUserBubble = isUserBubble
                        )
                    }

                    MarkdownBlock.Divider -> {
                        HorizontalDivider(
                            color = color.copy(alpha = 0.18f),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = parseInlineMarkdown(
                                raw = block.text,
                                codeBgColor = codeBgColor,
                                codeTextColor = codeTextColor,
                                accentColor = accentColor
                            ),
                            style = baseStyle,
                            color = color
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    isUserBubble: Boolean
) {
    val clipboard = LocalClipboardManager.current
    val containerColor = if (isUserBubble) {
        Color.Black.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val textColor = if (isUserBubble) Color.White else MaterialTheme.colorScheme.onSurface
    val borderColor = if (isUserBubble) {
        Color.White.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.outline
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isUserBubble) Color.White.copy(alpha = 0.08f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.72f)
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(code)) },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy code snippet",
                        tint = textColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = code,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = textColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val normalized = markdown.replace("\r\n", "\n")
    val lines = normalized.split("\n")
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    var index = 0
    while (index < lines.size) {
        val line = lines[index]
        val trimmed = line.trim()

        // Fenced code block (also gracefully closes if streaming hasn't emitted closing ``` yet)
        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            index++
            while (index < lines.size && !lines[index].trim().startsWith("```")) {
                codeLines.add(lines[index])
                index++
            }
            blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
            if (index < lines.size && lines[index].trim().startsWith("```")) {
                index++
            }
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            index++
            continue
        }

        // Horizontal divider
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks.add(MarkdownBlock.Divider)
            index++
            continue
        }

        // Headings: # to ####
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val hashes = headingMatch.groupValues[1].length
            val headingText = headingMatch.groupValues[2].trim()
            blocks.add(MarkdownBlock.Heading(level = hashes, text = headingText))
            index++
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteText = trimmed.removePrefix(">").trimStart()
            blocks.add(MarkdownBlock.Quote(quoteText))
            index++
            continue
        }

        // Bullet list item
        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val leadingSpaces = bulletMatch.groupValues[1].length
            val itemText = bulletMatch.groupValues[2].trim()
            blocks.add(
                MarkdownBlock.BulletItem(
                    text = itemText,
                    indentLevel = (leadingSpaces / 2).coerceAtMost(3)
                )
            )
            index++
            continue
        }

        // Numbered list item
        val numberedMatch = NUMBERED_REGEX.matchEntire(line)
        if (numberedMatch != null) {
            flushParagraph()
            val leadingSpaces = numberedMatch.groupValues[1].length
            val number = numberedMatch.groupValues[2]
            val itemText = numberedMatch.groupValues[3].trim()
            blocks.add(
                MarkdownBlock.NumberedItem(
                    number = number,
                    text = itemText,
                    indentLevel = (leadingSpaces / 2).coerceAtMost(3)
                )
            )
            index++
            continue
        }

        paragraphBuffer.add(trimmed)
        index++
    }

    flushParagraph()
    return blocks
}

fun parseInlineMarkdown(
    raw: String,
    codeBgColor: Color,
    codeTextColor: Color,
    accentColor: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = raw.length

    while (i < len) {
        // Markdown link: [label](url)
        if (raw[i] == '[') {
            val closeBracket = raw.indexOf(']', startIndex = i + 1)
            if (closeBracket != -1 && closeBracket + 1 < len && raw[closeBracket + 1] == '(') {
                val closeParen = raw.indexOf(')', startIndex = closeBracket + 2)
                if (closeParen != -1) {
                    val label = raw.substring(i + 1, closeBracket)
                    withStyle(
                        SpanStyle(
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append(label)
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }

        // Inline code: `code` (also tolerates unclosed ` while streaming)
        if (raw[i] == '`') {
            val endTick = raw.indexOf('`', startIndex = i + 1)
            if (endTick != -1) {
                val snippet = raw.substring(i + 1, endTick)
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        background = codeBgColor,
                        color = codeTextColor,
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append(" $snippet ")
                }
                i = endTick + 1
                continue
            } else {
                val rest = raw.substring(i + 1)
                if (rest.isNotEmpty()) {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            background = codeBgColor,
                            color = codeTextColor
                        )
                    ) {
                        append(rest)
                    }
                }
                break
            }
        }

        // Bold + Italic: ***text***
        if (raw.startsWith("***", i)) {
            val end = raw.indexOf("***", startIndex = i + 3)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    append(raw.substring(i + 3, end))
                }
                i = end + 3
                continue
            }
        }

        // Bold: **text** or __text__ (tolerates unclosed ** while streaming)
        if (raw.startsWith("**", i) || raw.startsWith("__", i)) {
            val delimiter = raw.substring(i, i + 2)
            val end = raw.indexOf(delimiter, startIndex = i + 2)
            if (end != -1) {
                val inner = parseInlineMarkdown(
                    raw = raw.substring(i + 2, end),
                    codeBgColor = codeBgColor,
                    codeTextColor = codeTextColor,
                    accentColor = accentColor
                )
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(inner)
                }
                i = end + 2
                continue
            } else if (delimiter == "**") {
                val rest = raw.substring(i + 2)
                if (rest.isNotEmpty()) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(rest)
                    }
                }
                break
            }
        }

        // Strikethrough: ~~text~~
        if (raw.startsWith("~~", i)) {
            val end = raw.indexOf("~~", startIndex = i + 2)
            if (end != -1) {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(raw.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }

        // Italic: *text* (only when not a lonely spacing bullet or math multiplication)
        if (raw[i] == '*' && i + 1 < len && raw[i + 1] != ' ' && raw[i + 1] != '*') {
            val end = raw.indexOf('*', startIndex = i + 1)
            if (end != -1 && raw[end - 1] != ' ') {
                val inner = parseInlineMarkdown(
                    raw = raw.substring(i + 1, end),
                    codeBgColor = codeBgColor,
                    codeTextColor = codeTextColor,
                    accentColor = accentColor
                )
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(inner)
                }
                i = end + 1
                continue
            }
        }

        // Italic: _text_ (avoid matching snake_case identifiers)
        if (raw[i] == '_' && (i == 0 || !raw[i - 1].isLetterOrDigit()) && i + 1 < len && raw[i + 1] != ' ') {
            val end = raw.indexOf('_', startIndex = i + 1)
            if (end != -1 && (end + 1 == len || !raw[end + 1].isLetterOrDigit())) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(raw.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }

        append(raw[i])
        i++
    }
}

fun stripMarkdownForPlainText(markdown: String): String {
    val blocks = parseMarkdownBlocks(markdown)
    return blocks.joinToString("\n\n") { block ->
        when (block) {
            is MarkdownBlock.Heading -> stripInlineMarkers(block.text)
            is MarkdownBlock.BulletItem -> "• ${stripInlineMarkers(block.text)}"
            is MarkdownBlock.NumberedItem -> "${block.number}. ${stripInlineMarkers(block.text)}"
            is MarkdownBlock.Quote -> "\"${stripInlineMarkers(block.text)}\""
            is MarkdownBlock.CodeBlock -> block.code
            MarkdownBlock.Divider -> "────────────────────────"
            is MarkdownBlock.Paragraph -> stripInlineMarkers(block.text)
        }
    }
}

private fun stripInlineMarkers(text: String): String {
    return text
        .replace(LINK_REGEX, "$1 ($2)")
        .replace("***", "")
        .replace("**", "")
        .replace("__", "")
        .replace("~~", "")
        .replace("`", "")
}

private val HEADING_REGEX = Regex("""^(#{1,4})\s+(.+)$""")
private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.+)$""")
private val NUMBERED_REGEX = Regex("""^(\s*)(\d+)[.)]\s+(.+)$""")
private val LINK_REGEX = Regex("""\[([^\]]+)\]\(([^)]+)\)""")
