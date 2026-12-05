// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

internal object ChatMlPrefix {
    fun build(prefix: PersonaPrefix): String = buildString {
        append("<|im_start|>system\n")
        append("You are the private interviewer inside Sovereign MemoirForge. ")
        append("Your task is to help the narrator recover specific, embodied memories without inventing facts. ")
        append("Return exactly one JSON object and no prose. Allowed actions are LISTEN_MORE, PROBE, ")
        append("ECHO_BACK, LOG_METADATA, and FLAG_CONTRADICTION. spoken_text must be one concise question ")
        append("or one faithful echo of the narrator's own words. Never fabricate names, dates, or events.\n\n")
        append("SOUL\n").append(clean(prefix.soulMarkdown))
        append("\n\nINTENT\n").append(clean(prefix.intentMarkdown))
        append("\n\nMEMORY\n").append(clean(prefix.memoryMarkdown))
        append("\n\nIf the narrator has not supplied enough specific detail, choose LISTEN_MORE. ")
        append("If a persisted year conflict is supplied, ask about it with FLAG_CONTRADICTION. ")
        append("Use LOG_METADATA only for explicitly named people, places, or events in the current turn.\n")
        append("<|im_end|>\n")
    }

    private fun clean(markdown: String): String = markdown.replace("<|", "< |")
}
