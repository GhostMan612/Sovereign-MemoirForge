// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioVaultPlayer(context: Context) {
    private val directory = File(context.filesDir, "memoir_vault/audio").canonicalFile
    private val focus = AndroidSpeechFocus(context) { stop() }
    private var player: MediaPlayer? = null
    private var generation = 0L
    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath = _playingPath.asStateFlow()

    fun play(path: String, onError: (String) -> Unit) {
        stop()
        try {
            val file = File(path).canonicalFile
            require(file.parentFile == directory && file.extension == "m4a" && file.isFile) {
                "This original audio clip is unavailable in the private vault."
            }
            check(focus.acquire()) { "Audio playback focus was not granted." }
            val token = generation
            val current = MediaPlayer()
            player = current
            current.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            current.setDataSource(file.absolutePath)
            current.setOnPreparedListener {
                if (generation == token) {
                    _playingPath.value = path
                    it.start()
                }
            }
            current.setOnCompletionListener { if (generation == token) stop() }
            current.setOnErrorListener { _, _, _ ->
                if (generation == token) {
                    stop()
                    onError("Cannot play the original audio clip.")
                }
                true
            }
            current.prepareAsync()
        } catch (failure: Exception) {
            stop()
            onError(failure.message ?: "Cannot play the original audio clip.")
        }
    }

    fun stop() {
        generation++
        val current = player
        player = null
        runCatching { current?.stop() }
        runCatching { current?.release() }
        _playingPath.value = null
        focus.release()
    }
}
