// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import com.sovereign.memoirforge.repositoryRoot
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class InterviewerActionJsonTest {
    private val schema get() = JSONObject(File(repositoryRoot, "manifests/interviewer_actions_schema.json").readText())

    @Test fun everyActionSerializesOnlyManifestPropertiesWithValidTypes() {
        val actions = listOf(
            InterviewerAction.ListenMore,
            InterviewerAction.Probe("Which winter?", "time"),
            InterviewerAction.EchoBack(EchoMode.RAW, "The cold porch."),
            InterviewerAction.LogMetadata(listOf(ExtractedEntity("PERSON", "Joe", 1990, 20)), null),
            InterviewerAction.FlagContradiction("Was that 1990 or 1995?", "Graduation", 1990, 1995)
        )
        val properties = schema.getJSONObject("properties")
        val allowed = properties.keySet()
        val actionEnum = properties.getJSONObject("action").getJSONArray("enum")
        val allowedActions = (0 until actionEnum.length()).map { actionEnum.getString(it) }.toSet()
        actions.forEach { action ->
            val json = action.toJson()
            assertTrue(allowed.containsAll(json.keySet()))
            assertTrue(json.getString("action") in allowedActions)
            if (json.has("spoken_text")) assertTrue(json.getString("spoken_text").length <= 240)
            if (json.has("echo_mode")) assertTrue(json.getString("echo_mode") in listOf("RAW", "POLISHED"))
            if (json.has("extracted_entities")) {
                val entity = json.getJSONArray("extracted_entities").getJSONObject(0)
                assertEquals("PERSON", entity.getString("type"))
                assertEquals("Joe", entity.getString("real_name"))
                assertEquals(1990, entity.getInt("mentioned_year"))
                assertTrue(json.isNull("new_open_loop"))
            }
        }
        assertEquals(allowedActions, actions.map { it.toJson().getString("action") }.toSet())
    }

    @Test fun rawReadbackChunksRoundTripWhitespaceAndSurrogatePairs() {
        val raw = "  Ain't nobody changing this. 🎙️\n".repeat(30)
        val chunks = echoChunks(raw, EchoMode.RAW)
        assertTrue(chunks.size > 1)
        assertEquals(raw, chunks.joinToString("") { it.spokenText })
        assertTrue(chunks.all { it.spokenText.length <= 240 && !it.spokenText.last().isHighSurrogate() })
        chunks.forEach { assertEquals("ECHO_BACK", it.toJson().getString("action")) }
    }

    @Test fun oversizedSpeechIsRejectedRatherThanSilentlyTruncatingRawSource() {
        assertThrows(IllegalArgumentException::class.java) {
            InterviewerAction.EchoBack(EchoMode.RAW, "x".repeat(241)).toJson()
        }
    }
}
