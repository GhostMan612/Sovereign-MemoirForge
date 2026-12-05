// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.voice.*
import kotlinx.serialization.json.*

class InterviewerActionParser(schemaText: String) {
    private val schema = StrictJson.objectValue(schemaText)

    fun parse(raw: String): Result<InterviewerAction> = runCatching {
        val value = StrictJson.objectValue(raw)
        validate(value, schema)
        val action = value.requiredText("action")
        val expected = when (action) {
            "LISTEN_MORE" -> setOf("action")
            "PROBE", "FLAG_CONTRADICTION" -> setOf("action", "spoken_text", "target_gap")
            "ECHO_BACK" -> setOf("action", "spoken_text", "echo_mode")
            "LOG_METADATA" -> setOf("action", "extracted_entities", "new_open_loop")
            else -> error("Unsupported action")
        }
        require(value.keys.all { it in expected }) { "Unexpected fields for $action" }
        when (action) {
            "LISTEN_MORE" -> InterviewerAction.ListenMore
            "PROBE" -> InterviewerAction.Probe(value.requiredText("spoken_text").also {
                require(it.split(Regex("\\s+")).size <= 30 && it.count { c -> c == '?' } <= 1)
            }, value.requiredText("target_gap"))
            "ECHO_BACK" -> InterviewerAction.EchoBack(EchoMode.valueOf(value.requiredText("echo_mode")),
                value.requiredText("spoken_text"))
            "LOG_METADATA" -> InterviewerAction.LogMetadata(
                value.getValue("extracted_entities").jsonArray.map {
                    val entity = it.jsonObject
                    ExtractedEntity(entity.requiredText("type"), entity.requiredText("real_name"),
                        optionalInt(entity, "mentioned_year")?.also { year -> require(year in 1..9999) },
                        optionalInt(entity, "mentioned_age")?.also { age -> require(age in 0..130) })
                },
                value["new_open_loop"]?.takeUnless { it == JsonNull }?.jsonPrimitive?.content
            )
            else -> {
                val gap = Regex("""^(.+): (\d{1,4}) / (\d{1,4})$""")
                    .matchEntire(value.requiredText("target_gap")) ?: error("Invalid contradiction target_gap")
                InterviewerAction.FlagContradiction(value.requiredText("spoken_text"), gap.groupValues[1],
                    gap.groupValues[2].toInt().also { require(it in 1..9999) },
                    gap.groupValues[3].toInt().also { require(it in 1..9999) })
            }
        }
    }

    private fun optionalInt(value: JsonObject, key: String): Int? =
        value[key]?.takeUnless { it == JsonNull }?.jsonPrimitive?.intOrNull.also {
            require(value[key] == null || value[key] == JsonNull || it != null)
        }

    private fun validate(value: JsonElement, rule: JsonObject) {
        val type = rule.getValue("type")
        val types = if (type is JsonArray) type.map { it.jsonPrimitive.content } else listOf(type.jsonPrimitive.content)
        require(types.any { candidate ->
            when (candidate) {
                "null" -> value == JsonNull
                "object" -> value is JsonObject
                "array" -> value is JsonArray
                "string" -> value is JsonPrimitive && value.isString
                "integer" -> value is JsonPrimitive && !value.isString && value.intOrNull != null
                else -> false
            }
        }) { "JSON type mismatch" }
        rule["enum"]?.let { require(value in it.jsonArray) { "Unknown enum value" } }
        if (value is JsonPrimitive && value.isString) {
            rule["maxLength"]?.jsonPrimitive?.int?.let {
                require(value.content.codePointCount(0, value.content.length) <= it) { "Speech is too long" }
            }
        }
        if (value is JsonObject) {
            val properties = rule["properties"]?.jsonObject.orEmpty()
            rule["required"]?.jsonArray?.forEach { require(value.containsKey(it.jsonPrimitive.content)) }
            require(value.keys.all { it in properties }) { "Unknown JSON property" }
            value.forEach { (key, child) -> validate(child, properties.getValue(key).jsonObject) }
        }
        if (value is JsonArray) value.forEach { validate(it, rule.getValue("items").jsonObject) }
    }
}
