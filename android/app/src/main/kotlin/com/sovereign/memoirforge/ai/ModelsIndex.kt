// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * The shared `models.json` index (spec ~/workspace/shared-gguf-store/SPEC.md §4, §7).
 *
 * Pure parse/merge/serialize logic — no I/O — so it is unit-testable on the JVM.
 * Rules enforced here, per the spec:
 * - `sha256` is required for every entry; entries without one are ignored.
 * - `file` is a bare filename, never a path; entries with a separator are ignored.
 * - Unknown fields are ignored (forward-compatible).
 * - Merge is last-writer-wins keyed by sha256; entries only in the old index survive.
 * - The index is advisory only: the loader always verifies the hash itself (D4).
 */
data class IndexEntry(
    val file: String,
    val name: String,
    val sourceUrl: String,
    val sha256: String,
    val paramsB: Double,
    val quant: String,
    val bytes: Long,
    val addedBy: String,
    val addedAt: String,
    val verifiedAt: String
)

object ModelsIndex {
    const val CURRENT_VERSION = 1

    /** Parse index text. Malformed JSON yields an empty list, never a throw. */
    fun parse(text: String): List<IndexEntry> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val models = root.optJSONArray("models") ?: JSONArray()
        val entries = ArrayList<IndexEntry>()
        for (i in 0 until models.length()) {
            val entry = models.optJSONObject(i) ?: continue
            val sha = entry.optString("sha256").lowercase()
            if (!sha.matches(Regex("[0-9a-f]{64}"))) continue
            val file = entry.optString("file")
            if (file.isBlank() || file.contains('/') || file.contains('\\')) continue
            entries += IndexEntry(
                file = file,
                name = entry.optString("name").ifBlank { file },
                sourceUrl = entry.optString("source_url"),
                sha256 = sha,
                paramsB = entry.optDouble("params_b", 0.0),
                quant = entry.optString("quant"),
                bytes = entry.optLong("bytes", 0L),
                addedBy = entry.optString("added_by"),
                addedAt = entry.optString("added_at"),
                verifiedAt = entry.optString("verified_at")
            )
        }
        return entries
    }

    /**
     * Merge [incoming] over [existing], keyed by sha256: an incoming entry
     * replaces the existing entry with the same hash, everything else survives.
     * Result is sorted by filename for a stable, diffable file.
     */
    fun merge(existing: List<IndexEntry>, incoming: List<IndexEntry>): List<IndexEntry> {
        val bySha = LinkedHashMap<String, IndexEntry>()
        existing.forEach { bySha[it.sha256] = it }
        incoming.forEach { bySha[it.sha256] = it }
        return bySha.values.sortedBy { it.file }
    }

    /** Serialize the index. [updatedBy] is this app's package name. */
    fun serialize(entries: List<IndexEntry>, updatedBy: String, updatedAt: String): String {
        val root = JSONObject()
            .put("version", CURRENT_VERSION)
            .put("updated_at", updatedAt)
            .put("updated_by", updatedBy)
        val models = JSONArray()
        entries.sortedBy { it.file }.forEach { entry ->
            models.put(
                JSONObject()
                    .put("file", entry.file)
                    .put("name", entry.name)
                    .put("source_url", entry.sourceUrl)
                    .put("sha256", entry.sha256)
                    .put("params_b", entry.paramsB)
                    .put("quant", entry.quant)
                    .put("bytes", entry.bytes)
                    .put("added_by", entry.addedBy)
                    .put("added_at", entry.addedAt)
                    .put("verified_at", entry.verifiedAt)
            )
        }
        root.put("models", models)
        return root.toString(2)
    }
}
