// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.File

/**
 * GGML (whisper.cpp `.bin`) model-file magic check — REA pass 3, item P3-7.
 *
 * The four magic bytes are `0x67676d6c`: on disk the first four bytes are
 * `6c 6d 67 67` ("lmgg"), which read little-endian is `0x67676d6c`.
 * Verified live in Voxscribe source 8 Dec 2026 (REA pass 3, Worker C):
 * `GGML_MODEL_MAGIC = 0x67676d6c` in `Keys.kt`, compared against the first
 * four bytes little-endian by `ModelHelper.kt`. Voxscribe's picker uses
 * magic-only validation; MemoirForge does NOT adopt that standard — this
 * check is format identification only. The catalog bar stays SHA-256 +
 * exact size (`ModelStorageManager.installed()` / `import()`), and no
 * whisper catalog entry exists yet: the whisper SHA-256 values are still
 * unrecorded and must not be invented.
 *
 * A live re-read of the Voxscribe source on 9 Dec 2026 was blocked by a
 * Codeberg HTTP 429 (the same failure Worker C hit on the tree leg in
 * pass 3); the 8 Dec live read stands as the verification. The constant
 * is a four-byte file-format value — no license question (Voxscribe is
 * MIT, confirmed in pass 3, but no Voxscribe code is copied here).
 *
 * Unwired by design (WhisperVadChunker precedent, PR #52): nothing calls
 * this yet. The D8 whisper leg is unbuilt and D8 itself is still Glenn's
 * call; when the whisper downloader / catalog entry lands
 * (`docs/specs/whisper-cpp-laptop-build.md` §4), it calls [hasGgmlMagic]
 * before publish, mirroring [ModelStorageManager]'s GGUF-magic check.
 */
object GgmlModelMagic {
    /** GGML model magic as a little-endian int: bytes `6c 6d 67 67` on disk. */
    const val GGML_MODEL_MAGIC: Int = 0x67676d6c

    /** The four magic bytes as they appear at the start of a GGML model file. */
    val MAGIC_BYTES: ByteArray = byteArrayOf(0x6c, 0x6d, 0x67, 0x67)

    /**
     * True when [file] is a readable file whose first four bytes are the
     * GGML magic. False (never throws) for a missing file, a short file,
     * or any other read failure — a failed check is a failed check, not a
     * crash in the caller's import path.
     */
    fun hasGgmlMagic(file: File): Boolean {
        if (!file.isFile || file.length() < MAGIC_BYTES.size) return false
        val header = ByteArray(MAGIC_BYTES.size)
        return try {
            file.inputStream().use { input ->
                var offset = 0
                while (offset < header.size) {
                    val read = input.read(header, offset, header.size - offset)
                    if (read < 0) return false
                    offset += read
                }
            }
            hasGgmlMagic(header)
        } catch (_: Exception) {
            false
        }
    }

    /** True when [header] starts with the four GGML magic bytes. */
    fun hasGgmlMagic(header: ByteArray): Boolean {
        if (header.size < MAGIC_BYTES.size) return false
        return header.copyOfRange(0, MAGIC_BYTES.size).contentEquals(MAGIC_BYTES)
    }
}
