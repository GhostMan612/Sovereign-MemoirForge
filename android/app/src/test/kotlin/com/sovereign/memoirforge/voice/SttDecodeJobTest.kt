// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SttDecodeJobTest {
    @get:Rule val temporary = TemporaryFolder()

    // Mirrors the real decoder's poll shape: a blocking dequeue slice, then
    // an ensureActive check — the shape the 1 ms timeouts + post-dequeue
    // ensureActive in AacPcmDecoder bound.
    private class BlockingDecoder : AudioClipDecoder {
        val started = CompletableDeferred<Unit>()
        override suspend fun decode(filesDirectory: File, path: String, output: OutputStream) {
            started.complete(Unit)
            while (true) {
                currentCoroutineContext().ensureActive()
                delay(1_000)
            }
        }
    }

    @Test fun cancelImmediatelyUnwindsTheDecodeJobWithin500ms() {
        val decoder = BlockingDecoder()
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val job = SttDecodeJob(scope, decoder)
            var reported: Exception? = null
            job.start(temporary.newFolder("files"), "session_1_1.m4a", ByteArrayOutputStream()) {
                reported = it
            }
            runBlocking { withTimeout(5_000) { decoder.started.await() } }
            val elapsed = measureTimeMillis {
                job.cancelImmediately()
                runBlocking { withTimeout(5_000) { job.join() } }
            }
            assertTrue("Decode job took ${elapsed}ms to unwind after cancel", elapsed < 500)
            assertNull(reported)
        } finally {
            scope.cancel()
        }
    }

    @Test fun decodeFailureIsReportedInsteadOfCrashingTheJob() {
        val failing = AudioClipDecoder { _, _, _ -> error("Cannot decode") }
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val job = SttDecodeJob(scope, failing)
            var reported: Exception? = null
            job.start(temporary.newFolder("files"), "session_1_1.m4a", ByteArrayOutputStream()) {
                reported = it
            }
            runBlocking { withTimeout(5_000) { job.join() } }
            assertEquals("Cannot decode", reported?.message)
        } finally {
            scope.cancel()
        }
    }
}
