// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.io.File

/**
 * The single confinement rule for vault audio clips (m-08).
 *
 * A vault clip is a real `.m4a` file whose canonical parent is exactly
 * `filesDir/memoir_vault/audio/`. Everything that reads, plays, decodes, or
 * deletes a clip by path goes through here, so a `..` traversal or a foreign
 * absolute path can never reach a file outside the vault — the check is on
 * the canonical path, after symlink/`..` resolution, not on the raw string.
 */
object AudioVaultPolicy {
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
