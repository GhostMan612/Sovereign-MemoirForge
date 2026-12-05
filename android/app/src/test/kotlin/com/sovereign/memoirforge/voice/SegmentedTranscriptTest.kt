// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import org.junit.Assert.*
import org.junit.Test

class SegmentedTranscriptTest {
    @Test fun committedSegmentsAreJoinedInArrivalOrder() {
        val transcript = SegmentedTranscript()
        transcript.addSegment("Back then,")
        transcript.addSegment("the garage smelled like oil.")
        assertEquals("Back then, the garage smelled like oil.", transcript.finalText())
    }
    @Test fun emptySegmentsNeverProduceAFabricatedFinalUtterance() {
        val transcript = SegmentedTranscript()
        transcript.addSegment(" ")
        assertEquals("", transcript.finalText())
    }
    @Test fun completedSegmentsAreNotDeduplicatedOrRewritten() {
        val transcript = SegmentedTranscript()
        transcript.addSegment("No.")
        transcript.addSegment("No.")
        assertEquals("No. No.", transcript.finalText())
    }
}
