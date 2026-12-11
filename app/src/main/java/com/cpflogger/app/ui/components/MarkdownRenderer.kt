package com.cpflogger.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String, val anchor: String?) : MdBlock
    data class Paragraph(val text: String, val anchor: String?) : MdBlock
    data class Quote(val lines: List<String>, val anchor: String?) : MdBlock
    data class BulletList(val items: List<String>, val anchor: String?) : MdBlock
    data class CodeBlock(val language: String, val code: String, val anchor: String?) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>, val anchor: String?) : MdBlock
    data object Divider : MdBlock
}

fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.lines()
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    var pendingAnchor: String? = null

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }
        if (trimmed.startsWith("<!--")) {
            if (trimmed.startsWith("<!-- cpf:anchor=") && trimmed.endsWith("-->")) {
                pendingAnchor = trimmed.removePrefix("<!-- cpf:anchor=").removeSuffix("-->").trim()
            }
            i++
            continue
        }
        if (trimmed == "---" || trimmed == "***") {
            blocks += MdBlock.Divider
            i++
            continue
        }
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val buf = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                buf += lines[i]
                i++
            }
            if (i < lines.size) i++
            blocks += MdBlock.CodeBlock(lang, buf.joinToString("\n"), pendingAnchor)
            pendingAnchor = null
            continue
        }
        if (trimmed.startsWith("#")) {
            val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 6)
            val title = trimmed.drop(level).trim()
            blocks += MdBlock.Heading(level, title, pendingAnchor)
            pendingAnchor = null
            i++
            continue
        }
        if (trimmed.startsWith("|") && i + 1 < lines.size && lines[i + 1].trim().startsWith("|") && lines[i + 1].contains("---")) {
            fun splitRow(r: String): List<String> =
                r.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }
            val headers = splitRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows += splitRow(lines[i])
                i++
            }
            blocks += MdBlock.Table(headers, rows, pendingAnchor)
            pendingAnchor = null
            continue
        }
        if (trimmed.startsWith(">")) {
            val qLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                qLines += lines[i].trim().removePrefix(">").trim()
                i++
            }
            blocks += MdBlock.Quote(qLines, pendingAnchor)
            pendingAnchor = null
            continue
        }
        if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || Regex("^\\d+\\.\\s+").containsMatchIn(trimmed)) {
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i].trim()
                if (cur.startsWith("- ") || cur.startsWith("* ")) {
                    items += cur.drop(2).trim()
                    i++
                } else if (Regex("^\\d+\\.\\s+").containsMatchIn(cur)) {
                    items += cur.replaceFirst(Regex("^\\d+\\.\\s+"), "")
                    i++
                } else if (cur.startsWith("• ")) {
                    items += cur.drop(2).trim()
                    i++
                } else {
                    break
                }
            }
            blocks += MdBlock.BulletList(items, pendingAnchor)
            pendingAnchor = null
            continue
        }

        val pLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() || cur.startsWith("#") || cur.startsWith("```") ||
                cur.startsWith(">") || cur.startsWith("- ") || cur.startsWith("* ") ||
                cur.startsWith("|") || cur == "---" || cur.startsWith("<!--")
            ) {
                break
            }
            pLines += cur
            i++
        }
        if (pLines.isNotEmpty()) {
            blocks += MdBlock.Paragraph(pLines.joinToString("\n"), pendingAnchor)
            pendingAnchor = null
        } else {
            i++
        }
    }
    return blocks
}

private val INLINE_TOKEN_REGEX = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\[[^\\]]+\\]\\([^)]+\\))")

fun buildRichInline(
    text: String,
    primaryColor: Color,
    codeBgColor: Color,
    highlightKeyword: String = "",
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (m in INLINE_TOKEN_REGEX.findAll(text)) {
        if (m.range.first > cursor) {
            appendHighlightedPlain(text.substring(cursor, m.range.first), highlightKeyword, primaryColor)
        }
        val token = m.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendHighlightedPlain(token.substring(2, token.length - 2), highlightKeyword, primaryColor)
                }
            }
            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor,
                        fontWeight = FontWeight.Medium,
                    )
                ) {
                    append(" ")
                    append(token.substring(1, token.length - 1))
                    append(" ")
                }
            }
            token.startsWith("[") -> {
                val closeBracket = token.indexOf("](")
                if (closeBracket > 0) {
                    val label = token.substring(1, closeBracket)
                    val url = token.substring(closeBracket + 2, token.length - 1)
                    pushStringAnnotation(tag = "URL", annotation = url)
                    withStyle(
                        SpanStyle(
                            color = primaryColor,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline,
                        )
                    ) {
                        append(label)
                    }
                    pop()
                } else {
                    append(token)
                }
            }
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) {
        appendHighlightedPlain(text.substring(cursor), highlightKeyword, primaryColor)
    }
}

private fun AnnotatedString.Builder.appendHighlightedPlain(
    plain: String,
    keyword: String,
    primaryColor: Color,
) {
    val k = keyword.trim()
    if (k.isEmpty()) {
        append(plain)
        return
    }
    var idx = 0
    val lowerPlain = plain.lowercase()
    val lowerKey = k.lowercase()
    while (idx < plain.length) {
        val found = lowerPlain.indexOf(lowerKey, idx)
        if (found < 0) {
            append(plain.substring(idx))
            break
        }
        if (found > idx) append(plain.substring(idx, found))
        withStyle(SpanStyle(background = primaryColor.copy(alpha = 0.22f), fontWeight = FontWeight.Bold)) {
            append(plain.substring(found, found + k.length))
        }
        idx = found + k.length
    }
}

@Composable
fun RichMarkdownText(
    text: String,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    highlightKeyword: String = "",
    onLinkClick: ((String) -> Unit)? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val annotated = remember(text, primary, codeBg, highlightKeyword) {
        buildRichInline(text, primary, codeBg, highlightKeyword)
    }
    if (onLinkClick != null && annotated.getStringAnnotations("URL", 0, annotated.length).isNotEmpty()) {
        @Suppress("DEPRECATION")
        ClickableText(
            text = annotated,
            style = style.copy(color = color),
            onClick = { offset ->
                annotated.getStringAnnotations("URL", offset, offset).firstOrNull()?.let {
                    onLinkClick(it.item)
                }
            },
        )
    } else {
        Text(text = annotated, style = style, color = color)
    }
}

@Composable
fun MarkdownBlockView(
    block: MdBlock,
    highlightKeyword: String = "",
    highlightedWeightColHeader: String? = null,
    onTableRowClick: ((List<String>, List<String>) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
) {
    when (block) {
        is MdBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
                3 -> MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.primary)
                else -> MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            }
            RichMarkdownText(
                text = block.text,
                style = style,
                highlightKeyword = highlightKeyword,
                onLinkClick = onLinkClick,
            )
        }
        is MdBlock.Paragraph -> {
            RichMarkdownText(
                text = block.text,
                highlightKeyword = highlightKeyword,
                onLinkClick = onLinkClick,
            )
        }
        is MdBlock.Quote -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp)) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .heightIn(min = 20.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.lines.forEach { qLine ->
                            RichMarkdownText(
                                text = qLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                highlightKeyword = highlightKeyword,
                                onLinkClick = onLinkClick,
                            )
                        }
                    }
                }
            }
        }
        is MdBlock.BulletList -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.items.forEach { item ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "• ",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(Modifier.weight(1f)) {
                            RichMarkdownText(
                                text = item,
                                highlightKeyword = highlightKeyword,
                                onLinkClick = onLinkClick,
                            )
                        }
                    }
                }
            }
        }
        is MdBlock.CodeBlock -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = block.code,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                )
            }
        }
        is MdBlock.Table -> {
            ScrollableMarkdownTable(
                headers = block.headers,
                rows = block.rows,
                highlightKeyword = highlightKeyword,
                highlightedColHeader = highlightedWeightColHeader,
                onRowClick = onTableRowClick,
                onLinkClick = onLinkClick,
            )
        }
        MdBlock.Divider -> {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ScrollableMarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    highlightKeyword: String,
    highlightedColHeader: String?,
    onRowClick: ((List<String>, List<String>) -> Unit)?,
    onLinkClick: ((String) -> Unit)?,
) {
    // Reorder weight column right next to label columns if highlightedColHeader matches (Sheet 16 narrow-screen sticky weight column!)
    val reorderedIndices = remember(headers, highlightedColHeader) {
        val targetIdx = if (highlightedColHeader != null) headers.indexOf(highlightedColHeader) else -1
        if (targetIdx > 2 && headers.size >= 8) {
            val headCols = listOf(0, 1)
            val rest = headers.indices.filter { it !in headCols && it != targetIdx }
            headCols + targetIdx + rest
        } else {
            headers.indices.toList()
        }
    }

    val isWideSheet = headers.size >= 6
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Column {
                Row(
                    Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(vertical = 8.dp, horizontal = 6.dp)
                ) {
                    reorderedIndices.forEach { colIdx ->
                        val h = headers.getOrElse(colIdx) { "" }
                        val isHighlighted = h == highlightedColHeader
                        val width = when {
                            !isWideSheet && headers.size <= 3 -> if (colIdx == 0) 130.dp else 190.dp
                            colIdx == 0 -> 130.dp
                            colIdx == 1 -> 125.dp
                            else -> 68.dp
                        }
                        Box(
                            Modifier
                                .width(width)
                                .background(
                                    if (isHighlighted) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isHighlighted) "★ $h" else h,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isHighlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                rows.forEachIndexed { rIdx, row ->
                    val rowBg = if (rIdx % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f) else Color.Transparent
                    Surface(
                        color = rowBg,
                        onClick = { onRowClick?.invoke(headers, row) },
                        enabled = onRowClick != null,
                    ) {
                        Row(Modifier.padding(vertical = 7.dp, horizontal = 6.dp)) {
                            reorderedIndices.forEach { colIdx ->
                                val cell = row.getOrElse(colIdx) { "" }
                                val h = headers.getOrElse(colIdx) { "" }
                                val isHighlighted = h == highlightedColHeader
                                val width = when {
                                    !isWideSheet && headers.size <= 3 -> if (colIdx == 0) 130.dp else 190.dp
                                    colIdx == 0 -> 130.dp
                                    colIdx == 1 -> 125.dp
                                    else -> 68.dp
                                }
                                Box(
                                    Modifier
                                        .width(width)
                                        .background(
                                            if (isHighlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                                            RoundedCornerShape(6.dp),
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    RichMarkdownText(
                                        text = cell,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        highlightKeyword = highlightKeyword,
                                        onLinkClick = onLinkClick,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
