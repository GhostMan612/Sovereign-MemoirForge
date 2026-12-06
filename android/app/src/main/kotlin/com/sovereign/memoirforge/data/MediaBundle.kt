// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Media portability (BR-07), standalone module.
 *
 * Audio clips are the primary source for a voice-first memoir, and every
 * stored `audio_path` is an absolute device path — a restored DB on another
 * device would carry dead paths. This module is the mechanism P1's
 * `BackupRestoreManager` calls once this branch rebases onto it:
 * collect the live-referenced clips only, store them under relative
 * content-addressed keys, and on restore re-link by hash, skip clips that
 * are already present, prune orphans, and rewrite `audio_path` to the new
 * device's audio directory.
 *
 * Standalone on purpose: this branch is based on origin/main, which has no
 * `BackupRestoreManager`/`BackupManifest`/`Sha256` yet. The rebase wiring
 * (see the PR body) adds the export/restore call sites, the manifest
 * `media` mapping (old absolute path → content key), and switches
 * [sha256] to the shared `Sha256` helper.
 */
enum class BackupScope {
    /** The default: the archive holds the database only, no audio. */
    DATABASE_ONLY,

    /** The archive also bundles every live-referenced clip. */
    FULL_WITH_MEDIA
}

/** One live-referenced clip, keyed by content hash. */
data class MediaEntry(val sha256: String, val sourcePath: String, val bytes: Long) {
    /** Archive path: `media/<sha256>.m4a`. */
    val archivePath: String get() = "media/$sha256.m4a"
    /** Installed file name on any device: `<sha256>.m4a`. */
    val fileName: String get() = "$sha256.m4a"
}

object MediaBundle {
    const val MEDIA_DIR = "media"
    private val ARCHIVE_KEY = Regex("^media/([0-9a-f]{64})\\.m4a$")

    /**
     * SHA-256 of a file, streamed in 64 KB chunks. Delegates to the shared
     * `Sha256` helper once this branch rebases onto P1.
     */
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    /**
     * Bundle the live-referenced clips only (BR-07): every non-null
     * `audio_path` in the vault, resolved inside [audioDir] (canonical
     * containment — the same rule `AudioVaultPlayer` enforces), deduplicated
     * by SHA-256. A referenced clip that is missing, outside the vault, or
     * not a `.m4a` fails loudly instead of silently dropping audio.
     */
    fun collectLiveMedia(audioPaths: List<String?>, audioDir: File): List<MediaEntry> {
        val directory = audioDir.canonicalFile
        return audioPaths.filterNotNull().map { path ->
            val file = File(path).canonicalFile
            require(file.parentFile == directory) { "Audio clip is outside the private vault: $path" }
            require(file.extension == "m4a") { "Audio clip is not an .m4a file: $path" }
            check(file.isFile) { "Referenced audio clip is missing: $path" }
            MediaEntry(sha256(file), path, file.length())
        }.distinctBy { it.sha256 }
    }

    /**
     * Install staged media into [audioDir], keyed by content hash.
     * [stagedMedia] maps archive path (`media/<sha256>.m4a`) to the staged
     * file. Skip-present: a clip already installed with a matching hash is
     * left untouched; a present clip with a mismatched hash is replaced from
     * staging. Every installed file is re-verified by SHA-256 after copy.
     * Returns the installed entries.
     */
    fun restoreMedia(stagedMedia: Map<String, File>, audioDir: File): List<MediaEntry> {
        check(audioDir.isDirectory || audioDir.mkdirs()) { "Cannot create the audio vault" }
        return stagedMedia.map { (key, staged) ->
            val sha = ARCHIVE_KEY.matchEntire(key)?.groupValues?.get(1)
                ?: throw IllegalArgumentException("Invalid media archive key: $key")
            require(sha256(staged) == sha) { "Staged media file failed SHA-256 verification: $key" }
            val target = File(audioDir, "$sha.m4a")
            if (!target.isFile || sha256(target) != sha) {
                Files.copy(staged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                FileOutputStream(target, true).use { it.fd.sync() }
                check(sha256(target) == sha) { "Installed media file failed SHA-256 verification: $key" }
            }
            MediaEntry(sha, target.canonicalPath, target.length())
        }
    }

    /**
     * Rewrite `audio_path` in the restored DB from old-device absolute paths
     * to the new device's content-addressed files. [pathToKey] is the
     * manifest's media mapping (old absolute path → content hash). Any
     * utterance whose path is not in the mapping is dangling audio and fails
     * loudly — never silently dropped. Returns the number of rows rewritten.
     */
    fun rewriteAudioPaths(sql: SqlConnection, audioDir: File, pathToKey: Map<String, String>): Int =
        sql.transaction {
            val directory = audioDir.canonicalFile
            val stored = sql.query(
                "SELECT DISTINCT audio_path FROM utterances WHERE audio_path IS NOT NULL"
            ).map { it.values["audio_path"] as String }
            val dangling = stored.filter { it !in pathToKey }
            require(dangling.isEmpty()) {
                "Restored vault references audio with no bundled clip: ${dangling.first()}"
            }
            var rewritten = 0
            pathToKey.forEach { (oldPath, sha) ->
                val count = sql.query(
                    "SELECT COUNT(*) AS n FROM utterances WHERE audio_path = ?", listOf(oldPath)
                ).single().long("n").toInt()
                if (count > 0) {
                    val target = File(directory, "$sha.m4a").canonicalPath
                    sql.execute("UPDATE utterances SET audio_path = ? WHERE audio_path = ?",
                        listOf(target, oldPath))
                    rewritten += count
                }
            }
            rewritten
        }

    /**
     * Orphan prune (BR-07): delete `.m4a` files in [audioDir] that no
     * restored utterance references. [referencedKeys] holds content hashes
     * (file names without the extension). Non-`.m4a` files are untouched.
     * Returns the deleted files.
     */
    fun pruneOrphans(referencedKeys: Set<String>, audioDir: File): List<File> {
        if (!audioDir.isDirectory) return emptyList()
        return audioDir.listFiles()
            ?.filter { it.isFile && it.extension == "m4a" && it.nameWithoutExtension !in referencedKeys }
            .orEmpty()
            .filter { it.delete() || !it.exists() }
    }

    /**
     * Playback resolution: the stored [audioPath] resolves to a playable
     * clip exactly when it satisfies `AudioVaultPlayer`'s rule — parent is
     * the vault audio directory, extension `.m4a`, file present. Returns the
     * file, or null when the path does not resolve.
     */
    fun resolvePlaybackPath(audioPath: String?, audioDir: File): File? {
        if (audioPath == null) return null
        val file = runCatching { File(audioPath).canonicalFile }.getOrNull() ?: return null
        if (file.parentFile != audioDir.canonicalFile || file.extension != "m4a" || !file.isFile) return null
        return file
    }
}
