package com.example.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VioletAccent

/**
 * Lightweight, zero-dependency syntax highlighter for Kotlin, Java, XML,
 * Gradle KTS, JSON, Python, JavaScript, Markdown, and Shell.
 */
class CodeSyntaxVisualTransformation(private val extension: String) : VisualTransformation {

    private val keywords = setOf(
        "package", "import", "class", "interface", "object", "enum", "data", "sealed",
        "fun", "val", "var", "if", "else", "when", "for", "while", "return", "true",
        "false", "null", "private", "public", "internal", "protected", "override",
        "suspend", "inline", "companion", "try", "catch", "finally", "throw", "def",
        "async", "await", "function", "const", "let", "export", "plugins", "android",
        "dependencies", "implementation", "defaultConfig", "buildTypes", "namespace",
    )

    private val tokenRe = Regex(
        """(//[^\n]*|/\*[\s\S]*?\*/|#[^\n]*|<!--[\s\S]*?-->|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|@[A-Za-z_][A-Za-z0-9_]*|</?[A-Za-z0-9_.:-]+|/?>|\b\d+(?:\.\d+)?[fLl]?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
    )

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length > 60_000) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val highlighted = buildAnnotatedString {
            append(raw)
            addStyle(SpanStyle(color = TextPrimary), 0, raw.length)
            tokenRe.findAll(raw).forEach { match ->
                val tok = match.value
                val start = match.range.first
                val end = match.range.last + 1
                val style = when {
                    tok.startsWith("//") || tok.startsWith("/*") || tok.startsWith("<!--") ||
                        (tok.startsWith("#") && extension.lowercase() in setOf("py", "sh", "properties", "md")) ->
                        SpanStyle(color = TextMuted)
                    tok.startsWith("\"") || tok.startsWith("'") ->
                        SpanStyle(color = NeonGreen)
                    tok.startsWith("@") ->
                        SpanStyle(color = AmberGlow)
                    tok.startsWith("<") || tok == "/>" ->
                        SpanStyle(color = NeonCyan)
                    tok.first().isDigit() ->
                        SpanStyle(color = AmberGlow)
                    tok in keywords ->
                        SpanStyle(color = VioletAccent, fontWeight = FontWeight.Medium)
                    tok.first().isUpperCase() ->
                        SpanStyle(color = NeonCyan)
                    else -> null
                }
                if (style != null) addStyle(style, start, end)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
