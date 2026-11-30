package io.github.ziggornif.spooltag.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizedTextTest {
    @Test fun userFacingTextComesFromResources() {
        val sourceRoot = File("src/main/kotlin")
        val sources = sourceRoot.walkTopDown().filter { file ->
            file.extension == "kt" && "/ui/debug/" !in file.invariantSeparatorsPath
        }.toList()
        assertTrue("No Kotlin sources found at ${sourceRoot.absolutePath}", sources.isNotEmpty())

        val violations = sources.flatMap { file ->
            val source = file.readText()
            kotlinTokens.findAll(source).mapNotNull { token ->
                val literal = token.groups["string"]?.value ?: return@mapNotNull null
                val text = literal.removeSurrounding("\"\"\"").removeSurrounding("\"")
                val decoded = unicodeEscape.replace(text) { it.groupValues[1].toInt(16).toChar().toString() }
                if (decoded in allowed || !containsHardcodedText(source, token.range.first, decoded)) {
                    return@mapNotNull null
                }
                val line = source.take(token.range.first).count { it == '\n' } + 1
                "${file.relativeTo(sourceRoot)}:$line: $literal"
            }.toList()
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    private fun containsHardcodedText(source: String, offset: Int, text: String): Boolean =
        frenchLetters.containsMatchIn(text) ||
            (text.any(Char::isLetter) && directUiArgument.containsMatchIn(source.substring(0, offset)))

    private companion object {
        // Skip comments and character literals so quotes in them do not start a string.
        val kotlinTokens = Regex(
            "//[^\\n]*|/\\*[\\s\\S]*?\\*/|'(?:\\\\.|[^'\\\\])'|" +
                "(?<string>\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\")",
        )
        val unicodeEscape = Regex("\\\\u([0-9a-fA-F]{4})")
        val frenchLetters = Regex("[àâçéèêëîïôûùüÿœ]", RegexOption.IGNORE_CASE)
        val trivia = """(?:\s|//[^\n]*\n|/\*[\s\S]*?\*/)*"""
        val directUiArgument = Regex(
            """\b(?:Text$trivia\($trivia(?:text$trivia=$trivia)?|contentDescription$trivia=$trivia)\z""",
        )
        val allowed = setOf("g", "°C", "mm", "m", "min", "h", "dd/MM/uuuu", "HH:mm", "0x", "#")
    }
}
