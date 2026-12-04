// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import org.json.JSONArray
import org.json.JSONObject

fun InterviewerAction.toJson(): JSONObject = JSONObject().also { json ->
    when (this) {
        InterviewerAction.ListenMore -> json.put("action", "LISTEN_MORE")
        is InterviewerAction.Probe -> {
            require(spokenQuestion.length <= 240)
            json.put("action", "PROBE").put("spoken_text", spokenQuestion).put("target_gap", targetGap)
        }
        is InterviewerAction.EchoBack -> {
            require(spokenText.length <= 240)
            json.put("action", "ECHO_BACK").put("spoken_text", spokenText).put("echo_mode", mode.name)
        }
        is InterviewerAction.LogMetadata -> {
            val extracted = JSONArray()
            entities.forEach {
                require(it.type in setOf("PERSON", "PLACE", "EVENT"))
                extracted.put(JSONObject().put("type", it.type).put("real_name", it.realName)
                    .put("mentioned_year", it.mentionedYear ?: JSONObject.NULL)
                    .put("mentioned_age", it.mentionedAge ?: JSONObject.NULL))
            }
            json.put("action", "LOG_METADATA").put("extracted_entities", extracted)
                .put("new_open_loop", newOpenLoop ?: JSONObject.NULL)
        }
        is InterviewerAction.FlagContradiction -> {
            require(spokenQuestion.length <= 240)
            json.put("action", "FLAG_CONTRADICTION").put("spoken_text", spokenQuestion)
                .put("target_gap", "$entityName: $priorYear / $newYear")
        }
    }
}

fun InterviewerAction.spokenTextOrNull(): String? = when (this) {
    is InterviewerAction.Probe -> spokenQuestion
    is InterviewerAction.EchoBack -> spokenText
    is InterviewerAction.FlagContradiction -> spokenQuestion
    else -> null
}

fun echoChunks(text: String, mode: EchoMode): List<InterviewerAction.EchoBack> {
    val chunks = mutableListOf<InterviewerAction.EchoBack>()
    var start = 0
    while (start < text.length) {
        var end = (start + 240).coerceAtMost(text.length)
        if (end < text.length && text[end - 1].isHighSurrogate()) end--
        chunks += InterviewerAction.EchoBack(mode, text.substring(start, end))
        start = end
    }
    return chunks
}
