// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.time.Duration
import java.time.Instant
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
 * - Leases (D13, DECIDED 7 Dec 2026): one lease per (package, file) in a
 *   top-level "leases" array, written/refreshed on model open only. A lease
 *   is stale after 30 days with no open ([LEASE_STALE_DAYS] — spec value,
 *   Glenn can change it). A missing or corrupt "leases" array means no
 *   guard, never a load failure.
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

/** One D13 lease: an app that opened [file] most recently at [lastOpen] (ISO-8601 UTC). */
data class LeaseEntry(
    val packageName: String,
    val file: String,
    val lastOpen: String
)

/** A parsed `models.json` document: advisory entries plus D13 leases. */
data class IndexDocument(
    val entries: List<IndexEntry>,
    val leases: List<LeaseEntry>
) {
    companion object {
        val EMPTY = IndexDocument(emptyList(), emptyList())
    }
}

object ModelsIndex {
    const val CURRENT_VERSION = 1

    /**
     * Stale-lease window (D13 spec value — do NOT change the number in a PR;
     * Glenn can change it): a lease is stale after the model has not been
     * opened in this many days.
     */
    const val LEASE_STALE_DAYS = 30L

    /** Parse index text. Malformed JSON yields an empty list, never a throw. */
    fun parse(text: String): List<IndexEntry> = parseDocument(text).entries

    /** Parse a full document (entries + leases). Never throws. */
    fun parseDocument(text: String): IndexDocument {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return IndexDocument.EMPTY
        val entries = parseEntries(root)
        val leasesArray = root.optJSONArray("leases") ?: return IndexDocument(entries, emptyList())
        val leases = ArrayList<LeaseEntry>()
        for (i in 0 until leasesArray.length()) {
            val lease = leasesArray.optJSONObject(i) ?: continue
            val pkg = lease.optString("package")
            val file = lease.optString("file")
            val lastOpen = lease.optString("last_open")
            if (pkg.isBlank() || file.isBlank() || file.contains('/') || file.contains('\\')) continue
            if (runCatching { Instant.parse(lastOpen) }.isFailure) continue
            leases += LeaseEntry(pkg, file, lastOpen)
        }
        return IndexDocument(entries, leases)
    }

    private fun parseEntries(root: JSONObject): List<IndexEntry> {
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
    fun serialize(entries: List<IndexEntry>, updatedBy: String, updatedAt: String): String =
        serializeDocument(IndexDocument(entries, emptyList()), updatedBy, updatedAt)

    /** Serialize a full document (entries + leases; the "leases" key is omitted when empty). */
    fun serializeDocument(doc: IndexDocument, updatedBy: String, updatedAt: String): String {
        val root = JSONObject()
            .put("version", CURRENT_VERSION)
            .put("updated_at", updatedAt)
            .put("updated_by", updatedBy)
        val models = JSONArray()
        doc.entries.sortedBy { it.file }.forEach { entry ->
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
        if (doc.leases.isNotEmpty()) {
            val leases = JSONArray()
            doc.leases.sortedWith(compareBy({ it.file }, { it.packageName })).forEach { lease ->
                leases.put(
                    JSONObject()
                        .put("package", lease.packageName)
                        .put("file", lease.file)
                        .put("last_open", lease.lastOpen)
                )
            }
            root.put("leases", leases)
        }
        return root.toString(2)
    }

    /**
     * Rebuild the index purely from a folder scan (D12): only entries for
     * files present now survive — entries for deleted files are dropped.
     * Deduped by sha256 (first wins, files sorted), sorted by file.
     */
    fun rebuildFromScan(scanned: List<IndexEntry>): List<IndexEntry> {
        val bySha = LinkedHashMap<String, IndexEntry>()
        scanned.sortedBy { it.file }.forEach { bySha.putIfAbsent(it.sha256, it) }
        return bySha.values.sortedBy { it.file }
    }

    /** One lease per (package, file): refresh replaces the matching lease, others survive. */
    fun upsertLease(
        leases: List<LeaseEntry>,
        packageName: String,
        file: String,
        lastOpen: String
    ): List<LeaseEntry> {
        val updated = leases.filterNot { it.packageName == packageName && it.file == file } +
            LeaseEntry(packageName, file, lastOpen)
        return updated.sortedWith(compareBy({ it.file }, { it.packageName }))
    }

    /** Drop every lease for [file] (the file is gone, so its leases are moot). */
    fun removeLeasesForFile(leases: List<LeaseEntry>, file: String): List<LeaseEntry> =
        leases.filterNot { it.file == file }

    /**
     * True when [lastOpen] is more than [LEASE_STALE_DAYS] before [now].
     * Exactly 30 days is not yet stale ("stale after ... 30 days"). An
     * unparseable timestamp is treated as stale — it cannot prove a recent
     * open, and the spec's corrupt-lease-data rule is "no guard", not a block.
     */
    fun isLeaseStale(lastOpen: String, now: Instant): Boolean {
        val opened = runCatching { Instant.parse(lastOpen) }.getOrNull() ?: return true
        return Duration.between(opened, now) > Duration.ofDays(LEASE_STALE_DAYS)
    }

    /** The D13 deletion verdict for [file], given the index and the leases. */
    sealed interface DeleteVerdict {
        /** No live lease and another copy exists: delete at once. */
        data object Allowed : DeleteVerdict

        /** A live lease blocks silent deletion: prompt, naming the leasing apps. */
        data class BlockedByLease(val leasingPackages: List<String>) : DeleteVerdict

        /** No live lease, but this is the only copy: explicit confirmation required. */
        data object OnlyCopyConfirm : DeleteVerdict
    }

    fun deleteVerdict(
        entries: List<IndexEntry>,
        leases: List<LeaseEntry>,
        file: String,
        now: Instant
    ): DeleteVerdict {
        val live = leases
            .filter { it.file == file && !isLeaseStale(it.lastOpen, now) }
            .map { it.packageName }.distinct().sorted()
        if (live.isNotEmpty()) return DeleteVerdict.BlockedByLease(live)
        val entry = entries.firstOrNull { it.file == file }
        // No index entry: the file's hash is unproven, so no second copy can
        // be established — treat it as the only copy.
        val onlyCopy = entry == null ||
            entries.none { it.sha256 == entry.sha256 && it.file != file }
        return if (onlyCopy) DeleteVerdict.OnlyCopyConfirm else DeleteVerdict.Allowed
    }
}
