// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Catalog-driven downloader into the shared folder (spec §7, D6).
 *
 * The download streams to a cache `.tmp` file with HTTP Range resume where the
 * host supports it, then the whole temp file is re-hashed (a resumed hash
 * cannot be trusted without the prefix bytes). On any mismatch the temp file
 * is deleted and the failure is reported — a tampered download never lands in
 * the shared folder. On success the verified temp file is handed to
 * [SharedGgufStore.installVerifiedFile], which copies it in and appends the
 * index entry; the temp file is deleted either way.
 *
 * The stream/verify core ([fetchToTemp]) takes an [InputStream] so the
 * tamper-rejection path is unit-testable without a network; only [download]
 * touches HTTP. A cancelled download leaves no partial file in the shared
 * folder (the temp file is deleted on every failure path, including
 * cancellation, which arrives as an exception from the stream).
 */
class SharedGgufDownloader(
    private val cacheDir: File,
    private val store: SharedGgufStore? = null
) {
    /**
     * Download [spec] into the shared folder. [onProgress] receives
     * (bytesReceived, totalBytes). Returns the installed shared model.
     */
    fun download(
        spec: ApprovedModel,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): ScannedModel {
        val store = store ?: error("Shared model store is unavailable")
        if (!store.hasGrant()) {
            error("Shared model folder is not set up — refusing a private download")
        }
        val tmp = tmpFile(spec)
        try {
            downloadToTemp(spec, tmp, onProgress)
            verifyTemp(tmp, spec)
            return store.installVerifiedFile(spec.fileName, tmp, spec)
        } finally {
            tmp.delete()
        }
    }

    /**
     * Stream [input] into [tmp], enforcing the exact expected size and
     * SHA-256 (verified by re-reading the whole file at the end, so a resumed
     * download is verified too). On any failure the temp file is deleted.
     * When [append] is true the stream continues an existing partial file.
     * Returns the temp file on success.
     */
    fun fetchToTemp(
        input: InputStream,
        tmp: File,
        expectedBytes: Long,
        expectedSha256: String,
        append: Boolean = false,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): File {
        tmp.parentFile?.mkdirs()
        if (!append) tmp.delete()
        try {
            var total = if (append) tmp.length() else 0L
            FileOutputStream(tmp, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    total += read
                    if (total > expectedBytes) {
                        throw IllegalArgumentException("Download is larger than the approved model")
                    }
                    output.write(buffer, 0, read)
                    onProgress(total, expectedBytes)
                }
                output.fd.sync()
            }
            verifyTemp(tmp, expectedBytes, expectedSha256)
            return tmp
        } catch (failure: Exception) {
            tmp.delete()
            throw failure
        }
    }

    private fun downloadToTemp(spec: ApprovedModel, tmp: File, onProgress: (Long, Long) -> Unit) {
        val already = if (tmp.exists()) tmp.length() else 0L
        val connection = (URL(spec.downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 60_000
            if (already in 1 until spec.sizeBytes) {
                setRequestProperty("Range", "bytes=$already-")
            }
        }
        connection.connect()
        val resumed = connection.responseCode == HttpURLConnection.HTTP_PARTIAL && already > 0
        if (!resumed) tmp.delete()
        connection.inputStream.use { input ->
            fetchToTemp(
                input = input,
                tmp = tmp,
                expectedBytes = spec.sizeBytes,
                expectedSha256 = spec.sha256,
                append = resumed,
                onProgress = onProgress
            )
        }
        // fetchToTemp verifies size+hash of the whole file after the stream ends,
        // which covers both the fresh and the resumed path (a resumed hash is
        // only trustworthy once the complete file is re-read).
    }

    private fun tmpFile(spec: ApprovedModel) = File(cacheDir, spec.fileName + ".download.tmp")

    private fun verifyTemp(tmp: File, spec: ApprovedModel) =
        verifyTemp(tmp, spec.sizeBytes, spec.sha256)

    private fun verifyTemp(tmp: File, expectedBytes: Long, expectedSha256: String) {
        if (!tmp.isFile || tmp.length() != expectedBytes) {
            throw IllegalArgumentException("Download size does not match the approved model")
        }
        val actual = tmp.inputStream().use { sha256Stream(it) }
        if (actual != expectedSha256) {
            throw IllegalArgumentException("Download failed SHA-256 verification")
        }
    }
}
