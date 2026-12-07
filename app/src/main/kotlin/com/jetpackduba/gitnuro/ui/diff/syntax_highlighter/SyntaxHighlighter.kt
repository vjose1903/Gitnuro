package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.jetpackduba.gitnuro.domain.extensions.removeLineDelimiters
import com.jetpackduba.gitnuro.theme.diffAnnotation
import com.jetpackduba.gitnuro.theme.diffComment
import com.jetpackduba.gitnuro.theme.diffKeyword

private val STRING_COLOR = Color(0xFFE0975C)
private val NUMBER_COLOR = Color(0xFFB5CEA8)
private val TYPE_COLOR = Color(0xFF4EC9B0)
private val FUNCTION_COLOR = Color(0xFFDCDCAA)

private val STRING_REGEX = Regex("""'(?:[^'\\]|\\.)*'|"(?:[^"\\]|\\.)*"|`(?:[^`\\]|\\.)*`""")
private val NUMBER_REGEX = Regex("""\b\d[\d_]*(?:\.\d+)?\b""")
private val TYPE_REGEX = Regex("""\b(?:[A-Z][A-Za-z0-9_]*|string|number|boolean|unknown|any|void|never|object)\b""")
private val FUNCTION_REGEX = Regex("""\b([a-z_][A-Za-z0-9_]*)\s*(?:<[^>()]*>)?\(""")
private val INLINE_COMMENT_REGEX = Regex("""(?<![:'"`])(//.*)$""")

abstract class SyntaxHighlighter {
    private val keywords: List<String> by lazy {
        loadKeywords()
    }

    fun syntaxHighlight(
        annotatedString: AnnotatedString,
        commentColor: Color,
        keywordColor: Color,
        annotationColor: Color,
    ): AnnotatedString {
        val cleanText = annotatedString.text

        var iteratedCharsCount = 0
        val builder = AnnotatedString.Builder()
        builder.append(cleanText)

        for (spanStyleRange in annotatedString.spanStyles) {
            builder.addStyle(spanStyleRange.item, spanStyleRange.start, spanStyleRange.end)
        }

        if (isComment(cleanText.trimStart())) {
            builder.addStyle(
                style = SpanStyle(color = commentColor),
                start = 0,
                end = cleanText.count(),
            )
        } else {
            val words = cleanText.split(" ")
            val isCode = this !is DefaultSyntaxHighlighter

            if (isCode) {
                paint(builder, cleanText, TYPE_REGEX, TYPE_COLOR)
            }

            words.forEachIndexed { index, word ->
                val start = iteratedCharsCount
                val end = iteratedCharsCount + word.count()

                if (keywords.contains(word)) {
                    builder.addStyle(
                        style = SpanStyle(
                            color = keywordColor,
                        ),
                        start = start,
                        end = end,
                    )
                } else if (isAnnotation(word)) {
                    builder.addStyle(
                        style = SpanStyle(
                            color = annotationColor,
                        ),
                        start = start,
                        end = end,
                    )
                }

                iteratedCharsCount += word.count() + 1

                if (index == words.lastIndex) {
                    iteratedCharsCount--
                }
            }

            if (isCode) {
                paint(builder, cleanText, STRING_REGEX, STRING_COLOR)
                paint(builder, cleanText, INLINE_COMMENT_REGEX, commentColor, group = 1)
            }
        }

        return builder.toAnnotatedString()
    }

    private fun paint(
        builder: AnnotatedString.Builder,
        text: String,
        regex: Regex,
        color: Color,
        group: Int = 0,
    ) {
        for (match in regex.findAll(text)) {
            val range = match.groups[group]?.range ?: continue
            builder.addStyle(SpanStyle(color = color), range.first, range.last + 1)
        }
    }

    @Composable
    fun syntaxHighlight(text: String): AnnotatedString {
        val cleanText = text.replace(
            "\t",
            "    "
        ).removeLineDelimiters()

        return if (isComment(cleanText.trimStart())) {
            AnnotatedString(cleanText, spanStyle = SpanStyle(color = MaterialTheme.colors.diffComment))
        } else {
            val words = cleanText.split(" ")

            val builder = AnnotatedString.Builder()

            words.forEachIndexed { index, word ->
                if (keywords.contains(word)) {
                    builder.append(
                        AnnotatedString(
                            word,
                            spanStyle = SpanStyle(
                                color = MaterialTheme.colors.diffKeyword
                            )
                        )
                    )
                } else if (isAnnotation(word)) {
                    builder.append(
                        AnnotatedString(
                            word,
                            spanStyle = SpanStyle(
                                color = MaterialTheme.colors.diffAnnotation
                            )
                        )
                    )
                } else {
                    builder.append(word)
                }

                if (index < words.lastIndex) {
                    builder.append(" ")
                }
            }

            builder.toAnnotatedString()
        }
    }

    abstract fun isAnnotation(word: String): Boolean
    abstract fun isComment(line: String): Boolean
    abstract fun loadKeywords(): List<String>
}

fun getSyntaxHighlighterFromExtension(extension: String?): SyntaxHighlighter {
    val matchingHighlightLanguage = HighlightLanguagesSupported.entries.firstOrNull { language ->
        language.extensions.contains(extension)
    }

    return matchingHighlightLanguage?.highlighter?.invoke() ?: DefaultSyntaxHighlighter()
}

private enum class HighlightLanguagesSupported(val extensions: List<String>, val highlighter: () -> SyntaxHighlighter) {
    Kotlin(listOf("kt", "kts"), { KotlinSyntaxHighlighter() }),
    Rust(listOf("rs"), { RustSyntaxHighlighter() }),
    TypeScript(
        listOf("js", "jsx", "ts", "tsx", "vue", "astro", "svelte"),
        { TypeScriptSyntaxHighlighter() }
    ), // JS & various frameworks files also included
    Python(listOf("py"), { PythonSyntaxHighlighter() }),
    Java(listOf("java"), { JavaSyntaxHighlighter() }),
    CSharp(listOf("cs"), { CSharpSyntaxHighlighter() }),
    Cpp(listOf("c", "cpp", "c", "h", "hh", "hpp"), { CppSyntaxHighlighter() }), // C files also included
    PHP(listOf("php"), { PhpSyntaxHighlighter() }),
    SQL(listOf("sql"), { SQLSyntaxHighlighter() }),
    Ruby(listOf("rb"), { RubySyntaxHighlighter() }),
    Go(listOf("go"), { GoSyntaxHighlighter() }),
    Dart(listOf("dart"), { DartSyntaxHighlighter() }),
    Swift(listOf("swift"), { SwiftSyntaxHighlighter() }),
    Scala(listOf("scala", "sc"), { ScalaSyntaxHighlighter() }),
    Lua(listOf("lua"), { LuaSyntaxHighlighter() }),
    ObjectiveC(listOf("m", "mm"), { ObjectiveCSyntaxHighlighter() }),
    Bash(listOf("sh", "bash", "zsh"), { BashSyntaxHighlighter() }),
}