// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * The one shared SHA-256 helper (BR-01/BR-13). Extracted from
 * ModelStorageManager's streaming digest so backup manifests, model
 * verification, and seed checks all hash the same way.
 */
object Sha256 {
    fun bytes(bytes: ByteArray): String = digest { it.update(bytes) }

    fun file(file: File): String = file.inputStream().use(::stream)

    fun stream(input: InputStream): String = digest { digest ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }

    fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun digest(block: (MessageDigest) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        block(digest)
        return hex(digest.digest())
    }
}
