// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * One file inside a backup archive (BR-04/BR-13). `path` is always a
 * relative, slash-separated archive path — never absolute, never containing
 * a parent segment.
 */
data class BackupManifestFile(val path: String, val bytes: Long, val sha256: String)

/**
 * The `manifest.json` written into every backup archive (BR-04/BR-13):
 * which app wrote it, which archive format, which DB schema version, and
 * the per-file size + SHA-256 that makes a truncated or tampered archive
 * detectable on restore. Serialized with kotlinx-serialization-json's
 * runtime JsonObject API (no codegen plugin).
 */
data class BackupManifest(
    val appId: String,
    val formatVersion: Int,
    val dbSchemaVersion: Int,
    val createdAt: Long,
    val files: List<BackupManifestFile>
) {
    fun toJson(): String = Json.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("app_id", JsonPrimitive(appId))
        put("format_version", JsonPrimitive(formatVersion))
        put("db_schema_version", JsonPrimitive(dbSchemaVersion))
        put("created_at", JsonPrimitive(createdAt))
        put("files", JsonArray(files.map { file ->
            buildJsonObject {
                put("path", JsonPrimitive(file.path))
                put("bytes", JsonPrimitive(file.bytes))
                put("sha256", JsonPrimitive(file.sha256))
            }
        }))
    })

    companion object {
        const val APP_ID = "com.sovereign.memoirforge"
        const val FORMAT_VERSION = 1
        private val SHA256_HEX = Regex("[0-9a-f]{64}")

        /** Strict parse: any missing field, bad digest, or unsafe path refuses. */
        fun parse(json: String): BackupManifest {
            val root = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrElse {
                throw IllegalArgumentException("Backup manifest is not valid JSON")
            }
            fun string(key: String): String = root[key]?.jsonPrimitive?.content
                ?: throw IllegalArgumentException("Backup manifest is missing '$key'")
            fun intValue(key: String): Int = runCatching { root[key]?.jsonPrimitive?.int }.getOrNull()
                ?: throw IllegalArgumentException("Backup manifest is missing '$key'")
            fun longValue(key: String): Long = runCatching { root[key]?.jsonPrimitive?.long }.getOrNull()
                ?: throw IllegalArgumentException("Backup manifest is missing '$key'")
            val files = runCatching { root["files"]?.jsonArray }.getOrNull()
                ?: throw IllegalArgumentException("Backup manifest is missing 'files'")
            return BackupManifest(
                appId = string("app_id"),
                formatVersion = intValue("format_version"),
                dbSchemaVersion = intValue("db_schema_version"),
                createdAt = longValue("created_at"),
                files = files.map { element ->
                    val file = element.jsonObject
                    val path = file["path"]?.jsonPrimitive?.content
                        ?: throw IllegalArgumentException("Backup manifest entry is missing 'path'")
                    require(path.isNotBlank() && !path.startsWith("/") && !path.contains("\\") &&
                        path.split("/").none { it == ".." }) {
                        "Backup manifest entry has an unsafe path: $path"
                    }
                    val bytes = runCatching { file["bytes"]?.jsonPrimitive?.long }.getOrNull()
                        ?: throw IllegalArgumentException("Backup manifest entry is missing 'bytes'")
                    require(bytes >= 0) { "Backup manifest entry has a negative size: $path" }
                    val sha256 = file["sha256"]?.jsonPrimitive?.content
                        ?: throw IllegalArgumentException("Backup manifest entry is missing 'sha256'")
                    require(sha256.matches(SHA256_HEX)) {
                        "Backup manifest entry has a malformed SHA-256: $path"
                    }
                    BackupManifestFile(path, bytes, sha256)
                }
            )
        }
    }
}
