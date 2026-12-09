// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant

/**
 * The shared GGUF model store (spec ~/workspace/shared-gguf-store/SPEC.md).
 *
 * One hidden folder `.Sovereign_GGUFs` inside a user-picked parent (canonical
 * parent Documents — canonical path `Documents/.Sovereign_GGUFs`), reached
 * only through SAF (D3) — no MANAGE_EXTERNAL_STORAGE, no Android/data
 * sharing. The folder holds `*.gguf` files plus a `models.json` index (D7,
 * advisory only). The folder is untrusted input (D4): SHA-256 is verified
 * before the first load of any file the index does not already mark
 * verified, and the loader never falls back to loading a failed file.
 *
 * History: Glenn briefly called the storage root canonical (6 Dec 2026
 * 21:42 CST) and PR #40 re-pointed the store there; he reversed it the
 * same evening (22:13 CST — keep Documents, root work stopped) and this
 * build reverts PR #40. Installs that adopted the root folder
 * (`/storage/emulated/0/.Sovereign_GGUFs`) in the PR #40 window are the
 * legacy case now: see [legacySharedFolder] and
 * [migrateLegacySharedFolder] — the old folder is detected, its models
 * are copied + verified back into the Documents folder, and the old grant
 * is released. Never a second folder.
 *
 * Loading is via file descriptor (D5): [openForLoad] opens the SAF document
 * with `ContentResolver.openFileDescriptor` and hands the engine
 * `/proc/self/fd/<n>`; the descriptor stays open for the model's lifetime and
 * is closed on unload. No copy of the model is ever made into app-private
 * storage for loading.
 *
 * Downloads land in the shared folder only (D6); legacy private-dir models are
 * moved once, never re-downloaded (D8), with a per-model moved marker so the
 * app never re-prompts.
 *
 * Hardened status quo (SPEC.md D9–D13, adopted 7 Dec 2026): the picker is
 * launched with an `EXTRA_INITIAL_URI` convergence hint (D9); the folder is
 * resolved by stored document ID with a name-lookup fallback (D10); a
 * surviving system grant is recovered on startup instead of re-prompting
 * (D11); the index keeps temp+rename atomic publish and merge-on-read with
 * a single-writer convention and a rescan-rebuild path (D12); and model
 * deletion is guarded by leases in `models.json` (D13) — a live lease
 * blocks silent deletion, a lease is stale after 30 days, deleting the only
 * copy needs explicit confirmation. There is no cross-process lock in SAF;
 * none is pretended here.
 */
class SharedGgufStore(
    context: Context,
    private val legacyDir: File,
    /** The picked SAF tree in tests (a parent in the canonical flow, the folder itself in the legacy-root flow). */
    private val testTree: DocumentFile? = null,
    /** The legacy root folder in tests (`.Sovereign_GGUFs` at the storage root, from the PR #40 window). */
    private val legacyTestTree: DocumentFile? = null
) : SharedModelSource {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** True when the persisted SAF grant is still held (or a test tree is set). */
    fun hasGrant(): Boolean {
        if (testTree != null) return true
        val uri = storedTreeUri() ?: return false
        return resolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
    }

    /** True when a grant was stored before but is no longer held (revoked/cleared). */
    fun grantLost(): Boolean = storedTreeUri() != null && !hasGrant()

    /**
     * Grant-recovery on startup (D11): if the stored tree URI is gone (app
     * data cleared) but the system still lists the persisted grant,
     * re-store the URI and skip the re-prompt. Returns true when a grant
     * was recovered. Re-prompt only when no persisted grant exists. Never
     * silently falls back to an app-private download.
     */
    fun tryRecoverGrant(): Boolean {
        if (storedTreeUri() != null) return false
        val persisted = resolver.persistedUriPermissions
            .filter { it.isReadPermission && it.isWritePermission }
            .map { it.uri.toString() }
        val recovered = findRecoverableGrantUri(null, persisted, ::isSharedFolderTree) ?: return false
        prefs.edit().putString(KEY_TREE_URI, recovered).apply()
        return true
    }

    /** True when a persisted tree URI is the shared folder (or a parent holding it). */
    private fun isSharedFolderTree(uriString: String): Boolean = runCatching {
        val root = DocumentFile.fromTreeUri(appContext, Uri.parse(uriString)) ?: return false
        root.exists() && (root.name == FOLDER_NAME || root.findFile(FOLDER_NAME) != null)
    }.getOrDefault(false)

    /**
     * The picker input for the shared-folder setup flow (D9): the canonical
     * folder URI when the folder already exists, else the Documents parent
     * URI so the picker opens at Documents. `EXTRA_INITIAL_URI` is a display
     * hint only — it grants nothing and does not force the pick.
     */
    fun initialPickerUri(): Uri = Uri.parse(initialPickerUriString(resolveFolder() != null))

    /** "Documents/.Sovereign_GGUFs", or null when no folder is set up. */
    fun folderLabel(): String? {
        val folder = resolveFolder() ?: return null
        val parent = treeRoot()?.name ?: return FOLDER_NAME
        return "$parent/$FOLDER_NAME"
    }

    /** True when the stored grant points at a parent (the canonical Documents flow). */
    fun isCanonicalGrant(): Boolean {
        val root = treeRoot() ?: return false
        return root.name != FOLDER_NAME
    }

    /** True when the stored grant points at the `.Sovereign_GGUFs` folder itself (the PR #40 root flow — legacy now). */
    fun isLegacyRootGrant(): Boolean = treeRoot()?.name == FOLDER_NAME

    /** What a user-picked SAF tree is: a canonical parent, the legacy root folder itself, or neither. */
    enum class PickedTreeKind { CANONICAL_PARENT, LEGACY_ROOT, UNSUPPORTED }

    /**
     * Classify a picked tree before it is persisted: a parent is canonical
     * (the folder is created or adopted inside it); the folder itself is the
     * legacy root folder — accepted so the app can adopt it as the migration
     * source, never as the live store. Anything unresolvable is refused by
     * the caller so nothing is persisted for a pick that cannot be used.
     */
    fun classifyPickedTree(treeUri: Uri): PickedTreeKind {
        val root = runCatching { DocumentFile.fromTreeUri(appContext, treeUri) }.getOrNull()
            ?: return PickedTreeKind.UNSUPPORTED
        return classifyPickedTreeByName(root.name)
    }

    /**
     * Persist the user's SAF tree grant and adopt (or create) `.Sovereign_GGUFs`
     * inside it. If the folder already exists there (created by another
     * Sovereign app), it is adopted — never a second one (D2). A pick of the
     * folder itself (the legacy root folder) is only stored, never adopted
     * as the live folder — see [legacySharedFolder].
     */
    fun persistGrant(treeUri: Uri) {
        // Stash the outgoing grant when it is a legacy root grant with
        // models under it: the migration needs that grant after the new one
        // is stored. The stash is written once and cleared when the
        // migration completes.
        if (isLegacyRootGrant() && prefs.getString(KEY_LEGACY_TREE_URI, null) == null) {
            storedTreeUri()?.let { old ->
                prefs.edit().putString(KEY_LEGACY_TREE_URI, old.toString()).apply()
            }
        }
        resolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        prefs.edit().putString(KEY_TREE_URI, treeUri.toString()).apply()
    }

    /** Release the grant (settings "Change folder" / grant-loss handling). */
    fun clearGrant() {
        // Keep the migration path alive: if the grant being cleared IS the
        // legacy root folder, stash it first so picking Documents afterwards
        // still finds the old models.
        if (isLegacyRootGrant() && prefs.getString(KEY_LEGACY_TREE_URI, null) == null) {
            storedTreeUri()?.let { old ->
                prefs.edit().putString(KEY_LEGACY_TREE_URI, old.toString()).apply()
            }
        }
        val uri = storedTreeUri()
        if (uri != null) {
            runCatching {
                resolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        prefs.edit().remove(KEY_TREE_URI).apply()
    }

    /**
     * The shared folder, creating it when absent; null when no grant is held
     * — and null when the stored grant is the legacy root folder itself,
     * which is never the live folder: the user must pick a parent first.
     * Resolves by stored document ID first (D10), so a rename in the Files
     * app does not orphan the models into a second empty folder; falls back
     * to name lookup + adopt, and stores the document ID whenever a folder
     * is found or created.
     */
    fun adoptOrCreateFolder(): DocumentFile? {
        val probe = probeFolder() ?: return null
        return when (decideFolderResolution(
            probe.isLegacyRootGrant, storedFolderDocId(),
            probe.idDoc != null, probe.idDoc?.name == FOLDER_NAME, probe.nameDoc != null
        )) {
            FolderResolution.BY_ID -> probe.idDoc
            FolderResolution.BY_NAME -> probe.nameDoc?.also { storeFolderDocId(it) }
            FolderResolution.CREATE ->
                probe.root.createDirectory(FOLDER_NAME)?.also { storeFolderDocId(it) }
            FolderResolution.NONE -> null
        }
    }

    /**
     * The legacy shared folder (`/storage/emulated/0/.Sovereign_GGUFs`,
     * from the PR #40 window) when one is known: either the current grant
     * is itself the root folder, or an earlier root grant was stashed by
     * [persistGrant]/[clearGrant] when the user re-picked. Null once the
     * migration is recorded done.
     */
    fun legacySharedFolder(): DocumentFile? {
        if (prefs.getBoolean(KEY_LEGACY_MIGRATED, false)) return null
        legacyTestTree?.takeIf { it.exists() }?.let { return it }
        storedLegacyTreeUri()?.let { uri ->
            runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
                ?.takeIf { it.exists() && it.name == FOLDER_NAME }?.let { return it }
        }
        val root = treeRoot() ?: return null
        if (root.name == FOLDER_NAME) return root.takeIf { it.exists() }
        return null
    }

    /** "/storage/emulated/0/.Sovereign_GGUFs" when a legacy root folder is known, else null. */
    fun legacySharedFolderLabel(): String? {
        if (legacySharedFolder() == null) return null
        return LEGACY_ROOT_PATH
    }

    /** True when a legacy root folder is known AND the canonical Documents folder is set up, so the Move button can run. */
    fun legacyMoveAvailable(): Boolean = legacySharedFolder() != null && resolveFolder() != null

    /** Result of [migrateLegacySharedFolder]: moved and failed filenames; whether the legacy folder itself was removed. */
    data class LegacyFolderMigration(
        val moved: List<String>,
        val failed: List<String>,
        val legacyFolderRemoved: Boolean
    )

    /**
     * Move the legacy root folder's models back into the canonical Documents
     * folder: copy each `*.gguf` + verify the copy's SHA-256 against the
     * original, delete the legacy file only on a verified copy. `models.json`
     * is NOT copied — the index is advisory and [scan] rebuilds it from the
     * moved files. A same-name file already in the Documents folder is kept
     * when its hash matches (the legacy copy is deleted as a duplicate);
     * when the hashes differ the file is left in place and reported failed,
     * never overwritten. On a fully clean move the legacy folder is removed
     * when empty and the legacy grant is released, so the move never
     * re-prompts.
     */
    fun migrateLegacySharedFolder(): LegacyFolderMigration {
        val legacy = legacySharedFolder() ?: error("No legacy shared folder to move")
        val target = resolveFolder() ?: error("Shared model folder is not set up")
        check(legacy.uri != target.uri) { "The legacy folder is already the shared folder" }
        val moved = ArrayList<String>()
        val failed = ArrayList<String>()
        legacy.listFiles()
            .filter { it.isFile && it.name.orEmpty().endsWith(".gguf", ignoreCase = true) }
            .sortedBy { it.name.orEmpty() }
            .forEach { doc ->
                val name = doc.name ?: return@forEach
                runCatching {
                    val expected = hashDocument(doc)
                    val existing = target.findFile(name)
                    if (existing != null) {
                        if (hashDocument(existing) == expected) {
                            doc.delete()
                            moved += name
                        } else {
                            failed += name
                        }
                        return@forEach
                    }
                    val created = target.createFile("application/octet-stream", name)
                        ?: error("Cannot create the shared model file: $name")
                    try {
                        resolver.openOutputStream(created.uri)?.use { out ->
                            resolver.openInputStream(doc.uri)?.use { input ->
                                input.copyTo(out, 64 * 1024)
                            } ?: error("Cannot read the legacy model: $name")
                        } ?: error("Cannot write the shared model file: $name")
                        val actual = hashDocument(created)
                        check(actual == expected) { "Model failed verification: $name" }
                    } catch (failure: Exception) {
                        runCatching { created.delete() }
                        throw failure
                    }
                    doc.delete()
                    moved += name
                }.onFailure { failed += name }
            }
        runCatching { scan() }
        val removed = legacy.listFiles().isEmpty() &&
            runCatching { legacy.delete() }.getOrDefault(false)
        if (failed.isEmpty()) {
            releaseLegacyGrant()
            prefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
        }
        return LegacyFolderMigration(moved, failed, removed)
    }

    /** Read the index document (entries + D13 leases); missing or malformed reads as empty. Never throws. */
    private fun readDocument(): IndexDocument {
        val folder = resolveFolder() ?: return IndexDocument.EMPTY
        val file = folder.findFile(INDEX_FILE) ?: return IndexDocument.EMPTY
        val text = resolver.openInputStream(file.uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: return IndexDocument.EMPTY
        return ModelsIndex.parseDocument(text)
    }

    /** Read the index; a missing or malformed index reads as empty (advisory). */
    fun readIndex(): List<IndexEntry> = readDocument().entries

    /** Read the D13 leases; a missing or corrupt "leases" array reads as empty, never a throw. */
    fun readLeases(): List<LeaseEntry> = readDocument().leases

    /**
     * Write the index atomically (temp + rename, D7), preserving the D13
     * leases already in the file. Callers that only change entries use this;
     * callers that change leases use [writeDocument] directly.
     */
    fun writeIndex(entries: List<IndexEntry>) {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        writeDocument(folder, entries, readDocument().leases)
    }

    /** Publish the whole index document atomically (temp + rename, D7). */
    private fun writeDocument(folder: DocumentFile, entries: List<IndexEntry>, leases: List<LeaseEntry>) {
        val text = ModelsIndex.serializeDocument(
            IndexDocument(entries, leases), appContext.packageName, Instant.now().toString()
        )
        folder.findFile(INDEX_TMP)?.delete()
        val tmp = folder.createFile("application/json", INDEX_TMP)
            ?: error("Cannot write the shared model index")
        try {
            resolver.openOutputStream(tmp.uri)?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open the shared model index for writing")
        } catch (failure: Exception) {
            tmp.delete()
            throw failure
        }
        if (!tmp.renameTo(INDEX_FILE)) {
            // Most providers refuse to rename over an existing file: remove the
            // old index and retry once. The window is small; the index is
            // advisory and is rebuilt from the folder on the next scan.
            folder.findFile(INDEX_FILE)?.delete()
            check(tmp.renameTo(INDEX_FILE)) { "Cannot publish the shared model index" }
        }
    }

    /**
     * Publish index updates with a fresh re-read merge (D12): another app
     * may have written since this scan read, so merge against the current
     * on-disk index, not a stale snapshot. The single-writer convention:
     * only the app that downloads a model writes its entry; other apps merge
     * on read and only write back hash-cache updates through here.
     */
    private fun publishIndex(updates: List<IndexEntry>) {
        writeIndex(ModelsIndex.merge(readIndex(), updates))
    }

    /**
     * Refresh this app's D13 lease for [file] (merge-on-read + atomic
     * publish of the leases array). A lease is written on model open only —
     * never on scan or download. Never throws: a lost lease refresh is
     * metadata, never a lost model (rescan-rebuild stays the recovery).
     * A lease refresh is the one sanctioned exception to the single-writer
     * convention: every app refreshes only its own lease.
     */
    fun refreshLease(file: String) {
        runCatching {
            val folder = resolveFolder() ?: return@runCatching
            val doc = readDocument()
            val leases = ModelsIndex.upsertLease(
                doc.leases, appContext.packageName, file, Instant.now().toString()
            )
            if (leases != doc.leases) writeDocument(folder, doc.entries, leases)
        }
    }

    /** The D13 deletion verdict for [file]: live lease, only-copy, or allowed. */
    fun checkDelete(fileName: String): ModelsIndex.DeleteVerdict {
        val doc = readDocument()
        return ModelsIndex.deleteVerdict(doc.entries, doc.leases, fileName, Instant.now())
    }

    /** Outcome of [deleteModel]: deleted, blocked by a live lease, or needing only-copy confirmation. */
    sealed interface DeleteOutcome {
        data object Deleted : DeleteOutcome
        data class BlockedByLease(val leasingPackages: List<String>) : DeleteOutcome
        data object NeedsOnlyCopyConfirmation : DeleteOutcome
    }

    /**
     * Delete a shared model (D13). A live lease blocks the delete (the
     * caller prompts, naming the file and the leasing app's package); the
     * only copy of a catalog entry needs [confirmed] = true, naming the
     * file; otherwise the file is deleted at once. On delete, the index
     * entry and every lease for the file are removed (a stale lease never
     * blocks a later delete). Returns the outcome; the caller decides what
     * to show for the non-deleted cases.
     */
    fun deleteModel(fileName: String, confirmed: Boolean = false): DeleteOutcome {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val doc = readDocument()
        return when (val verdict = ModelsIndex.deleteVerdict(doc.entries, doc.leases, fileName, Instant.now())) {
            is ModelsIndex.DeleteVerdict.BlockedByLease ->
                DeleteOutcome.BlockedByLease(verdict.leasingPackages)
            ModelsIndex.DeleteVerdict.OnlyCopyConfirm -> {
                if (!confirmed) return DeleteOutcome.NeedsOnlyCopyConfirmation
                performDelete(folder, doc, fileName)
            }
            ModelsIndex.DeleteVerdict.Allowed -> performDelete(folder, doc, fileName)
        }
    }

    private fun performDelete(folder: DocumentFile, doc: IndexDocument, fileName: String): DeleteOutcome {
        val target = folder.findFile(fileName)
        if (target != null) {
            check(target.delete()) { "Could not delete $fileName" }
        }
        writeDocument(
            folder,
            doc.entries.filterNot { it.file == fileName },
            ModelsIndex.removeLeasesForFile(doc.leases, fileName)
        )
        return DeleteOutcome.Deleted
    }

    /** Scan result: recognized models plus filenames that could not be parsed. */
    data class ScanResult(val models: List<ScannedModel>, val unrecognized: List<String>)

    /** One walked file: its scan result, the index update scan() would write (null when unchanged), and the entry a rebuild would write. */
    private data class WalkedFile(
        val model: ScannedModel,
        val indexUpdate: IndexEntry?,
        val freshEntry: IndexEntry
    )

    private data class WalkOutcome(
        val models: List<ScannedModel>,
        val unrecognized: List<String>,
        val walked: List<WalkedFile>
    )

    /**
     * Enumerate `*.gguf` in the shared folder, parse each header, and
     * cross-check against the index (SPEC.md §5). Files with no index entry
     * are stream-hashed once and the result is cached in the index, so later
     * scans do not re-hash gigabytes. Unparseable files are listed as
     * unrecognized and are never suggested or loaded. A file whose bytes
     * changed under its index entry is reported unverified and gets no index
     * update from a plain scan — the index is never silently re-blessed.
     */
    fun scan(): ScanResult {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val outcome = walkFolder(folder, readIndex())
        val updates = outcome.walked.mapNotNull { it.indexUpdate }
        if (updates.isNotEmpty()) {
            runCatching { publishIndex(updates) }
        }
        return ScanResult(outcome.models, outcome.unrecognized)
    }

    /**
     * Rebuild the index from the folder scan (D12): entries are written for
     * exactly the files present now, so an entry lost to a concurrent write
     * (or a stale entry for a deleted file) is repaired — a lost entry is
     * metadata, never a lost model. Unrecognized files still get no entry.
     */
    fun rebuildIndex(): ScanResult {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val outcome = walkFolder(folder, readIndex())
        writeIndex(ModelsIndex.rebuildFromScan(outcome.walked.map { it.freshEntry }))
        return ScanResult(outcome.models, outcome.unrecognized)
    }

    private fun walkFolder(folder: DocumentFile, index: List<IndexEntry>): WalkOutcome {
        val byFile = index.associateBy { it.file }
        val bySha = index.associateBy { it.sha256 }
        val models = ArrayList<ScannedModel>()
        val unrecognized = ArrayList<String>()
        val walked = ArrayList<WalkedFile>()
        folder.listFiles()
            .filter { it.isFile && it.name.orEmpty().endsWith(".gguf", ignoreCase = true) }
            .sortedBy { it.name.orEmpty() }
            .forEach { doc ->
                val fileName = doc.name ?: return@forEach
                val bytes = doc.length()
                val catalog = ModelCatalog.approved.firstOrNull { it.fileName == fileName }
                val header = resolver.openInputStream(doc.uri)?.use { stream ->
                    GgufHeader.parse(stream, catalog?.paramsB)
                } ?: GgufHeaderResult.Unrecognized("Cannot open $fileName")
                if (header is GgufHeaderResult.Unrecognized) {
                    unrecognized += fileName
                    return@forEach
                }
                val info = (header as GgufHeaderResult.Parsed).info
                val indexed = byFile[fileName]
                when {
                    indexed != null && indexed.bytes == bytes -> {
                        walked += WalkedFile(
                            toScanned(fileName, info, bytes, indexed.sha256, verified = true,
                                source = ModelInfoSource.BOTH),
                            indexUpdate = null,
                            freshEntry = indexed
                        )
                    }
                    indexed != null -> {
                        // The file changed under the index: re-hash and compare.
                        val actual = hashDocument(doc)
                        if (actual == indexed.sha256) {
                            val updated = indexed.copy(bytes = bytes)
                            walked += WalkedFile(
                                toScanned(fileName, info, bytes, actual, verified = true,
                                    source = ModelInfoSource.BOTH),
                                indexUpdate = updated,
                                freshEntry = updated
                            )
                        } else {
                            walked += WalkedFile(
                                toScanned(fileName, info, bytes, actual, verified = false,
                                    source = ModelInfoSource.HEADER),
                                indexUpdate = null,
                                freshEntry = indexed.copy(
                                    sha256 = actual, bytes = bytes,
                                    verifiedAt = Instant.now().toString()
                                )
                            )
                        }
                    }
                    else -> {
                        val actual = hashDocument(doc)
                        val known = bySha[actual]
                        if (known != null) {
                            val renamed = known.copy(file = fileName, bytes = bytes)
                            walked += WalkedFile(
                                toScanned(fileName, info, bytes, actual, verified = true,
                                    source = ModelInfoSource.BOTH),
                                indexUpdate = renamed,
                                freshEntry = renamed
                            )
                        } else {
                            val entry = IndexEntry(
                                file = fileName,
                                name = info.name ?: catalog?.displayName ?: fileName,
                                sourceUrl = catalog?.downloadUrl.orEmpty(),
                                sha256 = actual,
                                paramsB = info.paramsB ?: catalog?.paramsB ?: 0.0,
                                quant = info.quantName.orEmpty(),
                                bytes = bytes,
                                addedBy = appContext.packageName,
                                addedAt = Instant.now().toString(),
                                verifiedAt = Instant.now().toString()
                            )
                            walked += WalkedFile(
                                toScanned(fileName, info, bytes, actual, verified = true,
                                    source = ModelInfoSource.HEADER),
                                indexUpdate = entry,
                                freshEntry = entry
                            )
                        }
                    }
                }
                models += walked.last().model
            }
        return WalkOutcome(models.sortedBy { it.fileName }, unrecognized.sorted(), walked)
    }

    /**
     * Open a scanned model for loading (SPEC.md §8). A file the index does not
     * already mark verified is stream-hashed first; on mismatch loading is
     * refused with the filename — never loaded anyway. Returns a handle whose
     * [SharedModelHandle.fdPath] is `/proc/self/fd/<n>`; the caller holds it
     * open for the model's lifetime and closes it on unload.
     */
    override fun openForLoad(model: ScannedModel): SharedModelHandle {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val doc = folder.findFile(model.fileName)
            ?: error("Shared model is no longer in the folder: ${model.fileName}")
        if (!model.verified) {
            if (model.sha256.isBlank()) {
                error("Shared model has no known SHA-256 and cannot be verified: ${model.fileName}")
            }
            val actual = hashDocument(doc)
            if (actual != model.sha256) {
                error("Model failed verification: ${model.fileName}")
            }
            runCatching {
                publishIndex(
                    listOf(
                        IndexEntry(
                            file = model.fileName, name = model.displayName,
                            sourceUrl = "", sha256 = actual, paramsB = model.paramsB,
                            quant = model.quant, bytes = model.bytes,
                            addedBy = appContext.packageName,
                            addedAt = Instant.now().toString(),
                            verifiedAt = Instant.now().toString()
                        )
                    )
                )
            }
        }
        val pfd = resolver.openFileDescriptor(doc.uri, "r")
            ?: error("Cannot open the shared model: ${model.fileName}")
        // D13: opening the model refreshes this app's lease. A failed lease
        // write never fails the load (see refreshLease).
        refreshLease(model.fileName)
        return PfdHandle(pfd)
    }

    /**
     * Install an already-verified file into the shared folder (SPEC.md §6–§7):
     * copy in, verify the copy's hash, then append the index entry. On any
     * failure the partial file is deleted — a tampered download never lands.
     */
    fun installVerifiedFile(fileName: String, source: File, spec: ApprovedModel): ScannedModel {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val existing = folder.findFile(fileName)
        if (existing != null) {
            val existingHash = runCatching { hashDocument(existing) }.getOrNull()
            if (existingHash == spec.sha256) {
                publishIndex(listOf(indexEntry(fileName, spec, existingHash)))
                return scanned(fileName, spec, existingHash)
            }
        }
        // Copy into a staging document and verify it BEFORE touching any
        // existing model of the same name: a failed copy, hash or publish
        // never destroys the working model.
        val stagingName = "$fileName.installing"
        folder.findFile(stagingName)?.delete()
        val staging = folder.createFile("application/octet-stream", stagingName)
            ?: error("Cannot create the shared model file: $stagingName")
        var aside: DocumentFile? = null
        try {
            resolver.openOutputStream(staging.uri)?.use { out ->
                FileInputStream(source).use { input -> input.copyTo(out, 64 * 1024) }
            } ?: error("Cannot write the shared model file: $fileName")
            val actual = hashDocument(staging)
            if (actual != spec.sha256) error("Model failed verification: $fileName")
            val installedBytes = staging.length()
            if (existing != null) {
                val asideName = "$fileName.superseded"
                folder.findFile(asideName)?.delete()
                check(existing.renameTo(asideName)) { "Cannot set the existing model aside: $fileName" }
                aside = folder.findFile(asideName)
            }
            check(staging.renameTo(fileName)) { "Cannot publish the verified shared model: $fileName" }
            aside?.delete()
            aside = null
            publishIndex(listOf(indexEntry(fileName, spec, actual, installedBytes)))
            return scanned(fileName, spec, actual, installedBytes)
        } catch (failure: Exception) {
            runCatching { staging.delete() }
            // Best-effort rollback: put the previous model back under its name.
            val previous = aside
            if (previous != null) runCatching { previous.renameTo(fileName) }
            throw failure
        }
    }

    private fun indexEntry(
        fileName: String,
        spec: ApprovedModel,
        sha256: String,
        bytes: Long = spec.sizeBytes
    ) = IndexEntry(
        file = fileName, name = spec.displayName,
        sourceUrl = spec.downloadUrl, sha256 = sha256,
        paramsB = spec.paramsB, quant = GgufHeader.fileTypeName(spec.quantFileType),
        bytes = bytes, addedBy = appContext.packageName,
        addedAt = Instant.now().toString(),
        verifiedAt = Instant.now().toString()
    )

    private fun scanned(
        fileName: String,
        spec: ApprovedModel,
        sha256: String,
        bytes: Long = spec.sizeBytes
    ) = ScannedModel(
        fileName = fileName, displayName = spec.displayName, architecture = "",
        quant = GgufHeader.fileTypeName(spec.quantFileType),
        quantBitsPerParam = GgufHeader.quantBitsPerParam(spec.quantFileType),
        paramsB = spec.paramsB, bytes = bytes, sha256 = sha256,
        verified = true, source = ModelInfoSource.BOTH
    )

    /** SHA-256 values this app has loaded before (explicit user confirmation, §11). */
    fun wasLoadedBefore(sha256: String): Boolean =
        prefs.getString(KEY_LAST_LOADED_SHA, null) == sha256

    override fun recordLoaded(sha256: String) {
        prefs.edit().putString(KEY_LAST_LOADED_SHA, sha256).apply()
    }

    private fun toScanned(
        fileName: String,
        info: GgufHeaderInfo,
        bytes: Long,
        sha256: String,
        verified: Boolean,
        source: ModelInfoSource
    ): ScannedModel {
        val catalog = ModelCatalog.approved.firstOrNull { it.fileName == fileName }
        return ScannedModel(
            fileName = fileName,
            displayName = info.name ?: catalog?.displayName ?: fileName,
            architecture = info.architecture.orEmpty(),
            quant = info.quantName.orEmpty(),
            quantBitsPerParam = info.quantBitsPerParam,
            paramsB = info.paramsB ?: catalog?.paramsB ?: 0.0,
            bytes = bytes, sha256 = sha256, verified = verified, source = source,
            layers = info.layers, hidden = info.hidden,
            contextLength = info.contextLength, headCount = info.headCount,
            headCountKv = info.headCountKv, vocabSize = info.vocabSize,
            hasChatTemplate = info.chatTemplate != null
        )
    }

    /** Legacy private-dir `.gguf` files (migration source, SPEC.md §9). */
    fun legacyModels(): List<File> =
        legacyDir.listFiles()?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
            ?.sortedBy { it.name }.orEmpty()

    fun isMigrated(sha256: String): Boolean = prefs.getBoolean(KEY_MIGRATED_PREFIX + sha256, false)

    private fun markMigrated(sha256: String) {
        prefs.edit().putBoolean(KEY_MIGRATED_PREFIX + sha256, true).apply()
    }

    /**
     * Migrate one legacy model (SPEC.md §9): copy + verify + delete the
     * original, once. A model whose hash is already in the shared folder is
     * not copied again — the original is deleted and the move is recorded.
     * Returns the shared model, or null when this file was already migrated.
     */
    fun migrateLegacy(file: File): ScannedModel? {
        if (!file.isFile) return null
        val sha = sha256File(file)
        if (isMigrated(sha)) return null
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val existing = readIndex().firstOrNull { it.sha256 == sha }
        if (existing != null) {
            if (file.delete()) markMigrated(sha)
            return ScannedModel(
                fileName = existing.file, displayName = existing.name, architecture = "",
                quant = existing.quant, quantBitsPerParam = null, paramsB = existing.paramsB,
                bytes = existing.bytes, sha256 = sha, verified = true,
                source = ModelInfoSource.INDEX
            )
        }
        val spec = ModelCatalog.approved.firstOrNull { it.sha256 == sha }
            ?: ApprovedModel(
                id = "migrated-${file.nameWithoutExtension}", displayName = file.name,
                fileName = file.name, sizeBytes = file.length(), sha256 = sha,
                license = "", sourceRevision = "", downloadUrl = "",
                paramsB = 0.0, quantFileType = 15
            )
        val installed = installVerifiedFile(file.name, file, spec)
        if (file.delete()) markMigrated(sha)
        return installed
    }

    private fun storedTreeUri(): Uri? =
        prefs.getString(KEY_TREE_URI, null)?.let { Uri.parse(it) }

    private fun storedLegacyTreeUri(): Uri? =
        prefs.getString(KEY_LEGACY_TREE_URI, null)?.let { Uri.parse(it) }

    private fun releaseLegacyGrant() {
        val uri = storedLegacyTreeUri() ?: return
        runCatching {
            resolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        prefs.edit().remove(KEY_LEGACY_TREE_URI).apply()
    }

    private fun treeRoot(): DocumentFile? {
        testTree?.let { return it }
        val uri = storedTreeUri() ?: return null
        return runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
            ?.takeIf { it.exists() }
    }

    /** The probed facts D10 resolution decides on. */
    private data class FolderProbe(
        val root: DocumentFile,
        val isLegacyRootGrant: Boolean,
        val idDoc: DocumentFile?,
        val nameDoc: DocumentFile?
    )

    /**
     * Probe the folder once: the tree root, whether the stored grant is the
     * legacy root folder itself, the folder resolved by stored document ID
     * (null when no ID is stored or it no longer resolves), and the folder
     * found by name (null when absent). Null when no grant is held.
     */
    private fun probeFolder(): FolderProbe? {
        val root = treeRoot() ?: return null
        val isLegacy = root.name == FOLDER_NAME
        val idDoc = if (isLegacy) null else storedFolderDocId()?.let { documentFileForId(it) }
        val nameDoc = if (isLegacy) null else root.findFile(FOLDER_NAME)
        return FolderProbe(root, isLegacy, idDoc, nameDoc)
    }

    private fun storedFolderDocId(): String? = prefs.getString(KEY_FOLDER_DOC_ID, null)

    private fun storeFolderDocId(doc: DocumentFile) {
        documentIdFromUriString(doc.uri.toString())?.let { id ->
            prefs.edit().putString(KEY_FOLDER_DOC_ID, id).apply()
        }
    }

    /**
     * The folder document for a stored document ID, or null when it no longer
     * resolves. Resolved UNDER the persisted tree grant (D10): a bare
     * single-document URI yields a DocumentFile that cannot list or create
     * children, so it must never be used for the shared folder.
     */
    private fun documentFileForId(docId: String): DocumentFile? {
        val tree = storedTreeUri()?.toString() ?: return null
        val uri = runCatching { Uri.parse(treeDocumentUriString(tree, docId)) }.getOrNull() ?: return null
        return runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
            ?.takeIf { it.exists() }
    }

    /**
     * The shared folder, by stored document ID first (D10) with a name
     * fallback; null when no grant is held or the grant is the legacy root
     * folder itself. A folder found by name adopts the stored document ID
     * on the way (legacy installs pick it up with no user action).
     */
    private fun resolveFolder(): DocumentFile? {
        val probe = probeFolder() ?: return null
        val storedId = storedFolderDocId()
        return when (decideFolderResolution(
            probe.isLegacyRootGrant, storedId,
            probe.idDoc != null, probe.idDoc?.name == FOLDER_NAME, probe.nameDoc != null
        )) {
            FolderResolution.BY_ID -> probe.idDoc
            FolderResolution.BY_NAME -> probe.nameDoc?.also { storeFolderDocId(it) }
            FolderResolution.CREATE, FolderResolution.NONE -> null
        }
    }

    private fun hashDocument(doc: DocumentFile): String {
        val stream = resolver.openInputStream(doc.uri) ?: error("Cannot read ${doc.name}")
        return stream.use { sha256Stream(it) }
    }

    private fun sha256File(file: File): String = FileInputStream(file).use { sha256Stream(it) }

    private class PfdHandle(private val pfd: ParcelFileDescriptor) : SharedModelHandle {
        override val fdPath: String = "/proc/self/fd/${pfd.fd}"
        override fun close() {
            runCatching { pfd.close() }
        }
    }

    companion object {
        const val FOLDER_NAME = ".Sovereign_GGUFs"
        /** Canonical path of the shared folder: inside Documents (Glenn's reversal, 6 Dec 2026). */
        const val CANONICAL_PATH = "Documents/.Sovereign_GGUFs"
        /** Path of the legacy root folder from the PR #40 window (reverted 6 Dec 2026). */
        const val LEGACY_ROOT_PATH = "/storage/emulated/0/.Sovereign_GGUFs"
        /** Authority of the external-storage documents provider (primary volume). */
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        const val INDEX_FILE = "models.json"
        private const val INDEX_TMP = "models.json.tmp"
        private const val PREFS_NAME = "shared_gguf_store"
        private const val KEY_TREE_URI = "tree_uri"
        private const val KEY_LEGACY_TREE_URI = "legacy_tree_uri"
        private const val KEY_LEGACY_MIGRATED = "legacy_folder_migrated"
        private const val KEY_LAST_LOADED_SHA = "last_loaded_sha256"
        private const val KEY_MIGRATED_PREFIX = "migrated_"
        /** Stored document ID of the `.Sovereign_GGUFs` folder (D10). */
        private const val KEY_FOLDER_DOC_ID = "folder_doc_id"
    }
}

/** Pure half of [SharedGgufStore.classifyPickedTree]: any parent is canonical, the folder itself is the legacy root folder, an unresolvable tree is unsupported. JVM-testable. */
internal fun classifyPickedTreeByName(
    treeName: String?
): SharedGgufStore.PickedTreeKind = when {
    treeName == null -> SharedGgufStore.PickedTreeKind.UNSUPPORTED
    treeName == SharedGgufStore.FOLDER_NAME -> SharedGgufStore.PickedTreeKind.LEGACY_ROOT
    else -> SharedGgufStore.PickedTreeKind.CANONICAL_PARENT
}

/** Percent-encode a SAF document ID (`:` and `/` are the only metacharacters in this ID space). JVM-testable. */
internal fun encodeDocumentId(documentId: String): String =
    documentId.replace("%", "%25").replace(":", "%3A").replace("/", "%2F")

/** Inverse of [encodeDocumentId]. JVM-testable. */
internal fun decodeDocumentId(encoded: String): String =
    encoded.replace("%2F", "/").replace("%3A", ":").replace("%25", "%")

/** The content URI of a document ID under [authority]. JVM-testable. */
internal fun documentUriString(
    documentId: String,
    authority: String = SharedGgufStore.EXTERNAL_STORAGE_AUTHORITY
): String = "content://$authority/document/${encodeDocumentId(documentId)}"

/**
 * The tree-scoped document URI for [documentId] under a persisted SAF
 * [treeUri]: `content://<authority>/tree/<treeId>/document/<docId>`.
 * A DocumentFile created from this URI can list and create children because
 * it stays inside the tree grant; a bare `.../document/<id>` URI cannot (D10).
 * JVM-testable.
 */
internal fun treeDocumentUriString(treeUri: String, documentId: String): String {
    val base = treeUri.trimEnd('/')
    require(!base.contains("/document/")) { "Expected a SAF tree URI, got: $treeUri" }
    return "$base/document/${encodeDocumentId(documentId)}"
}

/** The document ID of the canonical folder: `primary:Documents/.Sovereign_GGUFs`. JVM-testable. */
internal fun canonicalFolderDocumentId(): String =
    "primary:Documents/${SharedGgufStore.FOLDER_NAME}"

/** The document ID of the Documents parent. JVM-testable. */
internal fun documentsParentDocumentId(): String = "primary:Documents"

/**
 * The `EXTRA_INITIAL_URI` value (D9) for the tree picker: the canonical
 * folder URI when the folder already exists, else the Documents parent URI
 * so the picker opens at Documents. The exact URI construction is
 * assumed/untested on device (device leg T1) — this is the string the
 * picker receives. JVM-testable.
 */
internal fun initialPickerUriString(folderExists: Boolean): String =
    documentUriString(if (folderExists) canonicalFolderDocumentId() else documentsParentDocumentId())

/**
 * The document ID carried by a document URI string, or null when the string
 * is not a document URI (tree URIs, `file://` URIs, anything else).
 * JVM-testable.
 */
internal fun documentIdFromUriString(uriString: String): String? {
    val marker = "/document/"
    val index = uriString.lastIndexOf(marker)
    if (index < 0) return null
    val encoded = uriString.substring(index + marker.length)
    if (encoded.isBlank()) return null
    return decodeDocumentId(encoded)
}

/** Which source a D10 folder resolution uses. */
internal enum class FolderResolution { BY_ID, BY_NAME, CREATE, NONE }

/**
 * Pure half of the D10 folder resolution: which source wins given the probed
 * facts. A stored ID that resolves to the folder wins (rename-resilient);
 * otherwise the name lookup wins (stale ID, or no ID yet on a legacy
 * install); with neither, the caller creates the folder; a legacy root
 * grant never resolves to a live folder. JVM-testable.
 */
internal fun decideFolderResolution(
    isLegacyRootGrant: Boolean,
    storedDocId: String?,
    idDocExists: Boolean,
    idDocIsFolder: Boolean,
    nameDocExists: Boolean
): FolderResolution = when {
    isLegacyRootGrant -> FolderResolution.NONE
    storedDocId != null && idDocExists && idDocIsFolder -> FolderResolution.BY_ID
    nameDocExists -> FolderResolution.BY_NAME
    else -> FolderResolution.CREATE
}

/**
 * Pure half of the D11 grant recovery: pick the recoverable persisted grant.
 * A stored URI needs no recovery; otherwise the first persisted grant that
 * is the shared folder (or a parent holding it) recovers. JVM-testable.
 */
internal fun findRecoverableGrantUri(
    storedUri: String?,
    persistedUris: List<String>,
    isSharedFolderGrant: (String) -> Boolean
): String? {
    if (storedUri != null) return null
    return persistedUris.firstOrNull { isSharedFolderGrant(it) }
}

/** Stream SHA-256; shared by the store, the downloader, and migration. */
internal fun sha256Stream(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(1024 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
    }
    return digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
