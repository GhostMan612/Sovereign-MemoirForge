// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.io.File

data class AudioClip(val sessionId: Long, val audioPath: String, val startMs: Long, val endMs: Long)

interface VoiceRecorder {
    fun start(sessionId: Long)
    fun finish(): AudioClip
    fun abort()
    /**
     * M-01: stop an in-progress recording without deleting it. Returns the
     * partial clip when the backend stopped cleanly and the file holds
     * audio; returns null (and deletes the file) when nothing is recording
     * or the partial is empty or unfinalised. Never throws.
     */
    fun finishInterrupted(): AudioClip?
    fun amplitude(): Int
}

interface RecorderBackend {
    fun start(file: File)
    fun stop()
    fun release()
    fun amplitude(): Int
}

object AudioVaultPolicy {
    const val MIN_FREE_BYTES = 64L * 1024 * 1024
    fun clipFile(filesDirectory: File, sessionId: Long, timestampMs: Long): File {
        require(sessionId > 0 && timestampMs >= 0)
        return File(filesDirectory, "memoir_vault/audio/session_${sessionId}_${timestampMs}.m4a")
    }
    fun requireStorage(freeBytes: Long) {
        check(freeBytes >= MIN_FREE_BYTES) { "At least 64 MiB of free private storage is required for recording." }
    }

    /**
     * m-08: the single confinement rule for vault audio clips. A vault clip
     * is a real `.m4a` file whose canonical parent is exactly
     * `filesDir/memoir_vault/audio/`. Everything that reads, plays, decodes,
     * or deletes a clip by path goes through here, so a `..` traversal or a
     * foreign absolute path can never reach a file outside the vault — the
     * check is on the canonical path, after symlink/`..` resolution, not on
     * the raw string.
     */
    fun vaultAudioDir(filesDirectory: File): File =
        File(filesDirectory, "memoir_vault/audio").canonicalFile

    fun isVaultClip(audioDirectory: File, path: String): Boolean = runCatching {
        val file = File(path).canonicalFile
        file.parentFile == audioDirectory.canonicalFile &&
            file.extension == "m4a" && file.isFile
    }.getOrDefault(false)

    fun requireVaultClip(audioDirectory: File, path: String): File {
        val file = File(path).canonicalFile
        require(file.parentFile == audioDirectory.canonicalFile &&
            file.extension == "m4a" && file.isFile) {
            "This original audio clip is unavailable in the private vault."
        }
        return file
    }
}

class AudioVaultRecorder(
    private val filesDirectory: File,
    private val backendFactory: () -> RecorderBackend,
    private val freeBytes: () -> Long = { filesDirectory.usableSpace },
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val elapsedClock: () -> Long = System::nanoTime
) : VoiceRecorder {
    constructor(context: Context) : this(
        context.filesDir, { AndroidRecorderBackend(context.applicationContext) },
        elapsedClock = { SystemClock.elapsedRealtime() * 1_000_000 }
    )

    private var backend: RecorderBackend? = null
    private var file: File? = null
    private var sessionId = 0L
    private var startedNs = 0L

    @Synchronized
    override fun start(sessionId: Long) {
        check(backend == null) { "A recording is already active." }
        AudioVaultPolicy.requireStorage(freeBytes())
        val target = AudioVaultPolicy.clipFile(filesDirectory, sessionId, wallClock())
        check(target.parentFile!!.isDirectory || target.parentFile!!.mkdirs()) { "Cannot create the audio vault." }
        check(target.createNewFile()) { "An audio clip with this timestamp already exists." }
        file = target
        this.sessionId = sessionId
        try {
            val recorder = backendFactory()
            backend = recorder
            startedNs = elapsedClock()
            recorder.start(target)
        } catch (failure: Exception) {
            abort()
            throw failure
        }
    }

    @Synchronized
    override fun finish(): AudioClip {
        val current = checkNotNull(backend) { "No recording is active." }
        val target = checkNotNull(file)
        try {
            current.stop()
            val duration = ((elapsedClock() - startedNs) / 1_000_000).coerceAtLeast(0)
            check(target.length() > 0 && duration > 0) { "The recording was empty; the partial clip was removed." }
            val clip = AudioClip(sessionId, target.canonicalPath, 0, duration)
            runCatching { current.release() }
            backend = null
            file = null
            return clip
        } catch (failure: Exception) {
            abort()
            throw failure
        }
    }

    @Synchronized
    override fun abort() {
        val current = backend
        backend = null
        if (current != null) {
            runCatching { current.stop() }
            runCatching { current.release() }
        }
        file?.let { check(it.delete() || !it.exists()) { "Cannot remove the partial audio clip." } }
        file = null
    }

    @Synchronized
    override fun finishInterrupted(): AudioClip? {
        val current = backend ?: return null
        val target = file ?: return null
        return try {
            current.stop()
            val duration = ((elapsedClock() - startedNs) / 1_000_000).coerceAtLeast(0)
            runCatching { current.release() }
            backend = null
            file = null
            if (target.length() > 0 && duration > 0) {
                AudioClip(sessionId, target.canonicalPath, 0, duration)
            } else {
                runCatching { target.delete() }
                null
            }
        } catch (failure: Exception) {
            // The backend could not be stopped cleanly (e.g. the clip is too
            // short to finalise): the file is unusable, so remove it like
            // abort() does rather than surfacing an untranscribable clip.
            runCatching { current.release() }
            backend = null
            file = null
            runCatching { target.delete() }
            null
        }
    }

    @Synchronized
    override fun amplitude(): Int = backend?.amplitude() ?: 0
}

private class AndroidRecorderBackend(private val context: Context) : RecorderBackend {
    private var recorder: MediaRecorder? = null

    override fun start(file: File) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            throw SecurityException("Microphone permission is unavailable.")
        @Suppress("DEPRECATION")
        val current = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        recorder = current
        current.setAudioSource(MediaRecorder.AudioSource.MIC)
        current.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        current.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        current.setAudioSamplingRate(16_000)
        current.setAudioChannels(1)
        current.setAudioEncodingBitRate(32_000)
        current.setOutputFile(file.absolutePath)
        current.prepare()
        current.start()
    }

    override fun stop() { recorder?.stop() }
    override fun release() { recorder?.release(); recorder = null }
    override fun amplitude(): Int = recorder?.maxAmplitude ?: 0
}
