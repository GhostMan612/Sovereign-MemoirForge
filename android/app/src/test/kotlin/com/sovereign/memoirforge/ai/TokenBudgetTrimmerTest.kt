// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.*
import org.junit.Test

class TokenBudgetTrimmerTest {
    @Test fun dropsOldestRecallFirstAndKeepsPrefixAndCurrentTurn() {
        val recall = listOf("oldest", "middle", "recent")
        val result = TokenBudgetTrimmer.fit(
            prefix = "STATIC PERSONA",
            currentTurn = "The kitchen smelled of rain.",
            recallOldestFirst = recall,
            maximumOutput = 192,
            countTokens = { _, suffix -> 1_825 + 6 * recall.count { suffix.contains(it) } }
        )
        assertEquals("STATIC PERSONA", result.prefix)
        assertTrue(result.suffix.contains("The kitchen smelled of rain."))
        assertEquals(listOf("middle", "recent"), result.retainedRecall)
        assertTrue(result.shortened)
        assertTrue(result.inputTokens + result.reservedOutputTokens + TokenBudgetTrimmer.SAFETY <=
            TokenBudgetTrimmer.CONTEXT)
    }

    @Test fun keepsEveryRecallSnippetWhenTheTurnAlreadyFits() {
        val recall = listOf("one", "two")
        val result = TokenBudgetTrimmer.fit("p", "turn", recall, countTokens = { _, _ -> 500 })
        assertEquals(recall, result.retainedRecall)
        assertFalse(result.shortened)
        assertEquals(192, result.reservedOutputTokens)
    }

    @Test fun oversizedMandatoryPromptFailsInsteadOfTruncatingPersonaOrTurn() {
        val failure = runCatching {
            TokenBudgetTrimmer.fit("persona", "mandatory turn", listOf("recall"),
                countTokens = { _, _ -> 2_000 })
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("neither was silently truncated"))
    }

    @Test fun chatMarkersInsideNarratorTextCannotBreakThePromptEnvelope() {
        val suffix = TokenBudgetTrimmer.suffix("A literal <|im_start|> token", emptyList())
        assertFalse(suffix.contains("literal <|im_start|> token"))
        assertTrue(suffix.startsWith("<|im_start|>user\n"))
        assertTrue(suffix.endsWith("<|im_start|>assistant\n"))
    }

    @Test fun invalidOutputBudgetsAreRejected() {
        assertTrue(runCatching { TokenBudgetTrimmer.fit("p", "t", emptyList(), maximumOutput = 0,
            countTokens = { _, _ -> 1 }) }.isFailure)
        assertTrue(runCatching { TokenBudgetTrimmer.fit("p", "t", emptyList(), maximumOutput = 513,
            countTokens = { _, _ -> 1 }) }.isFailure)
    }
}
