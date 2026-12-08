// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.CancellationException

/**
 * The SAF side of a Markdown export, extracted out of MemoirViewModel.export
 * (M-09) so the JVM suite can drive it with a fake OutputStream — no
 * Robolectric, no ContentResolver needed.
 *
 * The studio owns the staging + verification half
 * (MemoirStudio.writeExportStreaming renders chapter-by-chapter into an
 * app-cache staging file, fsyncs, verifies non-empty + trailing newline,
 * and only then calls [copy]); this class owns
 * the copy from the verified staging file into the user-picked SAF stream.
 * The two failure kinds stay distinct, matching the P2 (R-04/R-06) contract:
 * failing to open the destination reports "Cannot open the selected export
 * file" (nothing was written), while a failure mid-copy propagates so the
 * studio can reword it as "Export did not complete — the file may be
 * incomplete" and set no success reply.
 */
class ExportWriter(
    /** Opens the destination stream; null means the provider refused to open it. */
    private val openStream: () -> OutputStream?,
    /** Best-effort cleanup of a freshly created destination after a mid-copy failure. */
    private val deleteDestination: () -> Unit = {}
) {
    fun copy(staged: File, newlyCreated: Boolean) {
        val stream = openStream() ?: error("Cannot open the selected export file")
        try {
            stream.use { out ->
                staged.inputStream().use { input -> input.copyTo(out, 8192) }
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (newlyCreated) runCatching { deleteDestination() }
            throw failure
        }
    }
}
