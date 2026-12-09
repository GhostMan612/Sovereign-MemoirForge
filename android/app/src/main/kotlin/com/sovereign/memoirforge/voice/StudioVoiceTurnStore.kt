// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import com.sovereign.memoirforge.core.MemoirStudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class StudioVoiceTurnStore(private val studio: MemoirStudio) : VoiceTurnStore {
    override suspend fun ensureSession(): Long = withContext(Dispatchers.IO) {
        studio.ensureRecordingSession()
        requireSuccess()
        checkNotNull(studio.state.value.activeSessionId)
    }

    override suspend fun evaluate(text: String, clip: AudioClip?): String? = withContext(Dispatchers.IO) {
        studio.submit(text, clip, voiceManaged = true)
        requireSuccess()
        if (JSONObject(studio.state.value.actionJson).getString("action") == "LISTEN_MORE") null
        else studio.state.value.reply
    }

    override suspend fun readback(mode: EchoMode): String = withContext(Dispatchers.IO) {
        studio.chooseEchoMode(mode)
        studio.echo()
        requireSuccess()
        studio.state.value.reply
    }

    override suspend fun distill() = withContext(Dispatchers.IO) {
        studio.distill()
        requireSuccess()
    }

    override suspend fun discard(clip: AudioClip): Boolean = withContext(Dispatchers.IO) {
        val deleted = studio.discardPendingClipAudio(clip)
        requireSuccess()
        deleted
    }

    private fun requireSuccess() {
        studio.state.value.error?.let { error(it) }
    }
}
