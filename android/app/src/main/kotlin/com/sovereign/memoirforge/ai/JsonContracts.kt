// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import kotlinx.serialization.json.*

object StrictJson {
    private val codec = Json { isLenient = false; allowSpecialFloatingPointValues = false }

    fun objectValue(raw: String): JsonObject {
        require(raw.length <= 65_536) { "JSON output is too large" }
        val value = codec.parseToJsonElement(raw)
        require(value is JsonObject) { "A JSON object is required" }
        DuplicateKeyScanner(raw).scan()
        validatePrimitives(value)
        return value
    }

    private fun validatePrimitives(value: JsonElement) {
        when (value) {
            is JsonObject -> value.forEach { (key, item) -> require(validUnicode(key)); validatePrimitives(item) }
            is JsonArray -> value.forEach(::validatePrimitives)
            is JsonPrimitive -> if (value.isString) require(validUnicode(value.content)) else require(
                value == JsonNull || value.content in setOf("true", "false") ||
                    Regex("""-?(0|[1-9]\d*)(\.\d+)?([eE][+-]?\d+)?""").matches(value.content)
            ) { "Invalid JSON primitive" }
        }
    }

    private fun validUnicode(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            if (text[index].isHighSurrogate()) {
                if (index + 1 >= text.length || !text[index + 1].isLowSurrogate()) return false
                index++
            } else if (text[index].isLowSurrogate()) return false
            index++
        }
        return true
    }

    private class DuplicateKeyScanner(private val raw: String) {
        private var position = 0
        fun scan() {
            value(0)
            whitespace()
            require(position == raw.length) { "Trailing JSON content" }
        }
        private fun whitespace() { while (position < raw.length && raw[position].isWhitespace()) position++ }
        private fun string(): String {
            whitespace()
            val start = position
            require(raw[position++] == '"')
            while (position < raw.length) {
                when (raw[position++]) {
                    '\\' -> position++
                    '"' -> return codec.parseToJsonElement(raw.substring(start, position)).jsonPrimitive.content
                }
            }
            error("Truncated JSON string")
        }
        private fun value(depth: Int) {
            require(depth <= 24) { "JSON nesting is too deep" }
            whitespace()
            when (raw[position]) {
                '{' -> {
                    position++
                    whitespace()
                    val keys = mutableSetOf<String>()
                    if (raw[position] == '}') { position++; return }
                    while (true) {
                        require(keys.add(string())) { "Duplicate JSON property" }
                        whitespace()
                        require(raw[position++] == ':')
                        value(depth + 1)
                        whitespace()
                        if (raw[position++] == '}') break
                        require(raw[position - 1] == ',')
                    }
                }
                '[' -> {
                    position++
                    whitespace()
                    if (raw[position] == ']') { position++; return }
                    while (true) {
                        value(depth + 1)
                        whitespace()
                        if (raw[position++] == ']') break
                        require(raw[position - 1] == ',')
                    }
                }
                '"' -> string()
                else -> while (position < raw.length && raw[position] !in ",]} \r\n\t") position++
            }
        }
    }
}

internal fun JsonObject.requiredText(key: String): String {
    val value = getValue(key).jsonPrimitive
    require(value.isString && value.content.isNotBlank()) { "Missing or blank $key" }
    return value.content
}
