// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterviewGrammarTest {
    @Test
    fun `rules use llama compatible names`() {
        grammars().forEach { grammar ->
            val names = definitions(grammar)
            assertTrue(names.contains("root"))
            assertEquals(names.size, names.distinct().size)
            assertTrue(names.all { name -> name.matches(Regex("[A-Za-z][A-Za-z0-9-]*")) })
        }
    }

    @Test
    fun `every referenced rule is defined`() {
        grammars().forEach { grammar ->
            val names = definitions(grammar).toSet()
            references(grammar).forEach { reference ->
                assertTrue("Undefined grammar rule $reference", reference in names)
            }
        }
    }

    @Test
    fun `interview grammar exposes every action`() {
        val grammar = InterviewGrammar.INTERVIEW
        listOf("LISTEN_MORE", "PROBE", "ECHO_BACK", "LOG_METADATA", "FLAG_CONTRADICTION").forEach {
            assertTrue(grammar.contains(it))
        }
        assertFalse(grammar.contains("TODO"))
    }

    private fun grammars() = listOf(InterviewGrammar.INTERVIEW, InterviewGrammar.DISTILLATION)

    private fun definitions(grammar: String): List<String> =
        Regex("(?m)^\\s*([A-Za-z][A-Za-z0-9-]*)\\s*::=").findAll(grammar)
            .map { it.groupValues[1] }.toList()

    private fun references(grammar: String): List<String> {
        val withoutLiterals = grammar
            .replace(Regex("\"(?:\\\\.|[^\"\\\\])*\""), " ")
            .replace(Regex("\\[(?:\\\\.|[^\\]\\\\])*]"), " ")
            .replace(Regex("#.*"), " ")
        return withoutLiterals.lineSequence()
            .mapNotNull { line -> line.substringAfter("::=", missingDelimiterValue = "").takeIf { it.isNotEmpty() } }
            .flatMap { body -> Regex("[A-Za-z][A-Za-z0-9-]*").findAll(body).map { it.value }.asSequence() }
            .filterNot { it == "true" || it == "false" || it == "null" || it == "u" }
            .toList()
    }
}
