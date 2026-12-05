// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.json.JSONArray
import org.json.JSONObject

data class BudgetedTurn(
    val prefix: String, val suffix: String, val inputTokens: Int,
    val reservedOutputTokens: Int, val shortened: Boolean, val retainedRecall: List<String>
)

object TokenBudgetTrimmer {
    const val CONTEXT = 2048
    const val OUTPUT = 192
    const val SAFETY = 16

    fun suffix(currentTurn: String, recallOldestFirst: List<String>, purpose: String = "interview"): String {
        val content = JSONObject().put("purpose", purpose).put("recall", JSONArray(recallOldestFirst))
            .put("current_turn", currentTurn).toString().replace("<|", "< |").replace("|>", "| >")
        return "<|im_start|>user\n$content<|im_end|>\n<|im_start|>assistant\n"
    }

    fun fit(
        prefix: String, currentTurn: String, recallOldestFirst: List<String>,
        maximumOutput: Int = OUTPUT, purpose: String = "interview",
        countTokens: (String, String) -> Int
    ): BudgetedTurn {
        require(maximumOutput in 1..512)
        val recall = recallOldestFirst.toMutableList()
        var suffix = suffix(currentTurn, recall, purpose)
        var count = countTokens(prefix, suffix)
        require(count >= 0) { "The model tokenizer is unavailable" }
        while (count + maximumOutput + SAFETY > CONTEXT && recall.isNotEmpty()) {
            recall.removeAt(0)
            suffix = suffix(currentTurn, recall, purpose)
            count = countTokens(prefix, suffix)
            require(count >= 0)
        }
        require(count + maximumOutput + SAFETY <= CONTEXT) {
            "The persona and current turn do not fit 2048 tokens; neither was silently truncated"
        }
        return BudgetedTurn(prefix, suffix, count, maximumOutput, recall.size != recallOldestFirst.size, recall)
    }
}
