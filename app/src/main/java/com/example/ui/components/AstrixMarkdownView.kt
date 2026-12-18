package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
    data class TextBlock(val markdown: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
}

@Composable
fun AstrixMarkdownView(
    text: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.CodeBlock -> CodeBlockCard(
                        language = block.language,
                        code = block.code,
                    )
                    is MarkdownBlock.TextBlock -> RichTextParagraphs(markdown = block.markdown)
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
) {
    val colors = AstrixTheme.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    val highlighted = remember(code, colors.isDark) {
        highlightCode(
            code = code,
            keywordColor = if (colors.isDark) Color(0xFFC084FC) else Color(0xFF7C3AED),
            stringColor = if (colors.isDark) Color(0xFF34D399) else Color(0xFF059669),
            commentColor = colors.textSecondary,
            numberColor = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
            defaultColor = colors.textPrimary,
        )
    }

    Surface(
        color = colors.codeBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    }
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "Copy code",
                        tint = if (copied) colors.success else colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Surface(
                color = colors.border.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp),
            ) {}
            Text(
                text = highlighted,
                fontFamily = MonoFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

@Composable
private fun RichTextParagraphs(markdown: String) {
    val colors = AstrixTheme.colors
    val primary = MaterialTheme.colorScheme.primary
    val lines = remember(markdown) { markdown.lines() }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("### ") -> Text(
                    text = parseInlineMarkdown(line.removePrefix("### "), colors.codeBackground, primary),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
                line.startsWith("## ") -> Text(
                    text = parseInlineMarkdown(line.removePrefix("## "), colors.codeBackground, primary),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
                line.startsWith("# ") -> Text(
                    text = parseInlineMarkdown(line.removePrefix("# "), colors.codeBackground, primary),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                line.startsWith("- ") || line.startsWith("* ") -> Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 4.dp),
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyLarge,
                        color = primary,
                    )
                    Text(
                        text = parseInlineMarkdown(line.drop(2), colors.codeBackground, primary),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                    )
                }
                else -> Text(
                    text = parseInlineMarkdown(line, colors.codeBackground, primary),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

private fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val regex = Regex("```([a-zA-Z0-9_+\\-#.]*)\\n([\\s\\S]*?)```")
    var lastIndex = 0
    regex.findAll(input).forEach { match ->
        if (match.range.first > lastIndex) {
            val prose = input.substring(lastIndex, match.range.first).trim()
            if (prose.isNotEmpty()) blocks.add(MarkdownBlock.TextBlock(prose))
        }
        val lang = match.groupValues[1]
        val code = match.groupValues[2].trimEnd()
        blocks.add(MarkdownBlock.CodeBlock(lang, code))
        lastIndex = match.range.last + 1
    }
    if (lastIndex < input.length) {
        val tail = input.substring(lastIndex).trim()
        if (tail.isNotEmpty()) blocks.add(MarkdownBlock.TextBlock(tail))
    }
    if (blocks.isEmpty() && input.isNotBlank()) {
        blocks.add(MarkdownBlock.TextBlock(input))
    }
    return blocks
}

private fun parseInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    accentColor: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = MonoFontFamily,
                            background = inlineCodeBg,
                            color = accentColor,
                            fontSize = 13.sp,
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '*' && (i + 1 >= text.length || text[i + 1] != '*') -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private fun highlightCode(
    code: String,
    keywordColor: Color,
    stringColor: Color,
    commentColor: Color,
    numberColor: Color,
    defaultColor: Color,
): AnnotatedString {
    val keywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when",
        "for", "while", "import", "package", "private", "public", "suspend", "const", "data",
        "def", "async", "await", "function", "let", "export", "from", "try", "catch", "throw",
        "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "true", "false", "null",
    )
    return buildAnnotatedString {
        withStyle(SpanStyle(color = defaultColor)) {
            append(code)
        }
        val tokenRegex = Regex("""(//.*|#.*|"(?:\\.|[^"])*"|'(?:\\.|[^'])*'|\b\d+(?:\.\d+)?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)""")
        tokenRegex.findAll(code).forEach { match ->
            val token = match.value
            val color = when {
                token.startsWith("//") || token.startsWith("#") -> commentColor
                token.startsWith("\"") || token.startsWith("'") -> stringColor
                token.first().isDigit() -> numberColor
                token in keywords -> keywordColor
                else -> null
            }
            if (color != null) {
                addStyle(SpanStyle(color = color), match.range.first, match.range.last + 1)
            }
        }
    }
}
