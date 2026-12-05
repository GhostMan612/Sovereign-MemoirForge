// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.repositoryRoot
import com.sovereign.memoirforge.voice.EchoMode
import com.sovereign.memoirforge.voice.ExtractedEntity
import com.sovereign.memoirforge.voice.InterviewerAction
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class InterviewerActionParserTest {
    private val parser = InterviewerActionParser(
        File(repositoryRoot, "manifests/interviewer_actions_schema.json").readText()
    )

    @Test fun allManifestActionsParseStrictly() {
        assertEquals(InterviewerAction.ListenMore,
            parser.parse("""{"action":"LISTEN_MORE"}""").getOrThrow())
        assertEquals(InterviewerAction.Probe("Which kitchen was that?", "sensory detail"),
            parser.parse("""{"action":"PROBE","spoken_text":"Which kitchen was that?","target_gap":"sensory detail"}""")
                .getOrThrow())
        assertEquals(InterviewerAction.EchoBack(EchoMode.RAW, "The porch froze."),
            parser.parse("""{"action":"ECHO_BACK","spoken_text":"The porch froze.","echo_mode":"RAW"}""")
                .getOrThrow())
        assertEquals(InterviewerAction.LogMetadata(listOf(
            ExtractedEntity("PERSON", "Ada", 1974, 8)), "Ask about the letter"),
            parser.parse("""{"action":"LOG_METADATA","extracted_entities":[{"type":"PERSON","real_name":"Ada","mentioned_year":1974,"mentioned_age":8}],"new_open_loop":"Ask about the letter"}""")
                .getOrThrow())
        assertEquals(InterviewerAction.FlagContradiction("Was that 1995 or 1998?", "Graduation", 1995, 1998),
            parser.parse("""{"action":"FLAG_CONTRADICTION","spoken_text":"Was that 1995 or 1998?","target_gap":"Graduation: 1995 / 1998"}""")
                .getOrThrow())
    }

    @Test fun duplicateUnknownAndMistypedPropertiesAreRejected() {
        assertTrue(parser.parse("""{"action":"LISTEN_MORE","action":"PROBE"}""").isFailure)
        assertTrue(parser.parse("""{"action":"LISTEN_MORE","spoken_text":"extra"}""").isFailure)
        assertTrue(parser.parse("""{"action":"PROBE","spoken_text":7,"target_gap":"x"}""").isFailure)
        assertTrue(parser.parse("""{"action":"ECHO_BACK","spoken_text":"x","echo_mode":"LOUD"}""").isFailure)
        assertTrue(parser.parse("""{"action":"LISTEN_MORE"} trailing""").isFailure)
        assertTrue(parser.parse("""{"action":"LISTEN_MORE"}{"action":"LISTEN_MORE"}""").isFailure)
    }

    @Test fun oversizedSpeechAndMalformedContradictionsFallBack() {
        val longSpeech = "word ".repeat(31) + "?"
        assertTrue(parser.parse("""{"action":"PROBE","spoken_text":"$longSpeech","target_gap":"x"}""").isFailure)
        assertTrue(parser.parse("""{"action":"FLAG_CONTRADICTION","spoken_text":"Which?","target_gap":"no years"}""")
            .isFailure)
        assertTrue(parser.parse("""{"action":"FLAG_CONTRADICTION","spoken_text":"Which?","target_gap":"Ada: 0 / 1998"}""")
            .isFailure)
    }

    @Test fun unicodeEscapesAndSurrogatePairsRemainValid() {
        val action = parser.parse("""{"action":"ECHO_BACK","spoken_text":"Caf\u00e9 \ud83d\ude00","echo_mode":"POLISHED"}""")
            .getOrThrow() as InterviewerAction.EchoBack
        assertEquals("Café 😀", action.spokenText)
    }
}
