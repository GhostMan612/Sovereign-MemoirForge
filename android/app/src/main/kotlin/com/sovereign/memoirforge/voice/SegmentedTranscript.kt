// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

class SegmentedTranscript {
    private val committed = mutableListOf<String>()
    fun addSegment(text: String) { if (text.isNotBlank()) committed += text.trim() }
    fun finalText(): String = committed.joinToString(" ")
}
