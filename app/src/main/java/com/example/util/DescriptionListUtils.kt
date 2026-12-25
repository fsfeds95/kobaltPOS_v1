package com.example.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

object DescriptionListUtils {
    const val BULLET_PREFIX = "• "

    private val htmlBreakTagRegex = Regex("(?i)</?li\\s*>|<br\\s*/?>")
    private val htmlListWrapperRegex = Regex("(?i)</?(ul|ol|p|div)\\b[^>]*>")
    private val leadingBulletRegex = Regex("^[•\\-*◦▪]+\\s*")

    fun parseDescriptionLines(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val normalizedNewlines = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(htmlBreakTagRegex, "\n")
            .replace(htmlListWrapperRegex, "\n")

        return normalizedNewlines
            .split('\n')
            .map { line ->
                line.trim()
                    .replaceFirst(leadingBulletRegex, "")
                    .trim()
            }
            .filter { it.isNotBlank() }
    }

    fun formatForBulletEditor(raw: String?): String {
        val lines = parseDescriptionLines(raw)
        if (lines.isEmpty()) return ""
        return lines.joinToString("\n") { "$BULLET_PREFIX$it" }
    }

    fun serializeDescriptionLines(rawEditorText: String?): String? {
        val lines = parseDescriptionLines(rawEditorText)
        return if (lines.isEmpty()) null else lines.joinToString("\n")
    }

    fun applyBulletEditorChange(
        previous: TextFieldValue,
        incoming: TextFieldValue,
    ): TextFieldValue {
        val prevText = previous.text
        val nextText = incoming.text

        if (prevText == nextText) {
            return incoming
        }

        // Case 1: User backspaced the trailing space of an empty bullet ("• " -> "•")
        if (nextText.length < prevText.length && incoming.selection.collapsed) {
            val cursor = incoming.selection.start.coerceIn(0, nextText.length)
            val lineStart = nextText.lastIndexOf('\n', startIndex = (cursor - 1).coerceAtLeast(0))
                .let { if (it < 0) 0 else it + 1 }
            val lineEnd = nextText.indexOf('\n', startIndex = cursor).let { if (it < 0) nextText.length else it }
            val currentLine = nextText.substring(lineStart, lineEnd)

            if (currentLine == "•") {
                return if (lineStart > 0 && nextText[lineStart - 1] == '\n') {
                    // Remove the "\n•" together so one backspace removes an empty bullet line cleanly
                    val updated = nextText.removeRange(lineStart - 1, lineEnd)
                    val newCursor = (lineStart - 1).coerceIn(0, updated.length)
                    TextFieldValue(text = updated, selection = TextRange(newCursor))
                } else {
                    // First line only had "•" -> clear it completely
                    val updated = nextText.removeRange(lineStart, lineEnd).removePrefix("\n")
                    TextFieldValue(text = updated, selection = TextRange(0))
                }
            }
            return incoming
        }

        // Case 2: First character typed into an empty field (single-line insertion)
        if (prevText.isEmpty() && !nextText.contains('\n') && nextText.isNotEmpty() && !nextText.startsWith(BULLET_PREFIX)) {
            val cleaned = nextText.replaceFirst(leadingBulletRegex, "")
            val updated = "$BULLET_PREFIX$cleaned"
            val newCursor = (incoming.selection.start + BULLET_PREFIX.length).coerceIn(0, updated.length)
            return TextFieldValue(text = updated, selection = TextRange(newCursor))
        }

        // Case 3: User pressed Enter -> insert "• " automatically right after the newline
        val replacedCount = (previous.selection.max - previous.selection.min).coerceAtLeast(0)
        val netAdded = nextText.length - (prevText.length - replacedCount)
        if (incoming.selection.collapsed &&
            incoming.selection.start > 0 &&
            netAdded == 1 &&
            nextText[incoming.selection.start - 1] == '\n'
        ) {
            val insertAt = incoming.selection.start
            val updated = buildString(nextText.length + BULLET_PREFIX.length) {
                append(nextText, 0, insertAt)
                append(BULLET_PREFIX)
                append(nextText, insertAt, nextText.length)
            }
            return TextFieldValue(
                text = updated,
                selection = TextRange(insertAt + BULLET_PREFIX.length),
            )
        }

        // Case 4: Multi-line paste or external insertion -> ensure all lines start with "• "
        if (netAdded > 1 && nextText.contains('\n')) {
            val formatted = formatForBulletEditor(nextText)
            return TextFieldValue(
                text = formatted,
                selection = TextRange(formatted.length),
            )
        }

        return incoming
    }
}
