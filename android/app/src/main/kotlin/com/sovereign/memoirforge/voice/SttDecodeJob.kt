// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Owns the decode half of an STT turn: one cancellable job that feeds a vault
 * clip through an [AudioClipDecoder] into the recognizer pipe (m-05).
 *
 * The job is the unit the 500 ms unwind is pinned against: cancelling it
 * cancels the decoder coroutine, and the decoder polls with 1 ms dequeue
 * timeouts plus an [ensureActive] check after every dequeue return, so a
 * cancelled decode never lingers behind a blocking MediaCodec call.
 * Decode failures are reported through [onError] on the caller's thread —
 * this class never posts to a Handler itself.
 */
class SttDecodeJob(private val scope: CoroutineScope, private val decoder: AudioClipDecoder) {
    private var job: Job? = null

    fun start(
        filesDirectory: File, path: String, output: OutputStream, onError: (Exception) -> Unit
    ) {
        cancelImmediately()
        job = scope.launch(Dispatchers.IO) {
            try {
                output.use { decoder.decode(filesDirectory, path, it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                onError(failure)
            }
        }
    }

    fun cancelImmediately() {
        // The reference is kept (not nulled) so join() can still await the
        // unwind after a cancel; start() cancels and replaces it.
        job?.cancel()
    }

    suspend fun join() {
        job?.join()
    }
}
