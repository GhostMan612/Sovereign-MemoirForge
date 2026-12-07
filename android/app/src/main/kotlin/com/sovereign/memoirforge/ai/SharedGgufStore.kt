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
 * One hidden folder `.Sovereign_GGUFs` at the top of internal storage —
 * canonical path `/storage/emulated/0/.Sovereign_GGUFs` (Glenn's call,
 * 6 Dec 2026; Documents is out) — reached only through SAF (D3): no
 * MANAGE_EXTERNAL_STORAGE, no Android/data sharing. Android 11+ forbids
 * the SAF picker from granting the storage root itself, so the user
 * creates the folder in their file manager and picks THAT folder in the
 * picker; the stored grant points at the folder itself, never at a
 * parent. The folder holds `*.gguf` files plus a `models.json` index (D7,
 * advisory only). The folder is untrusted input (D4): SHA-256 is verified
 * before the first load of any file the index does not already mark
 * verified, and the loader never falls back to loading a failed file.
 *
 * Legacy installs granted a parent (Documents) with the folder inside it;
 * see [legacySharedFolder] and [migrateLegacySharedFolder] — the old
 * folder is detected, its models are copied + verified into the root
 * folder, and the old grant is released. Never a second folder.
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
 */
class SharedGgufStore(
    context: Context,
    private val legacyDir: File,
    /** The picked SAF tree in tests (the folder itself in the root flow, a parent in the legacy flow). */
    private val testTree: DocumentFile? = null,
    /** The legacy parent tree in tests (e.g. Documents) holding a `.Sovereign_GGUFs` child. */
    private val legacyTestTree: DocumentFile? = null
) : SharedModelSource {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** True when the persisted SAF grant is still held (or a test folder is set). */
    fun hasGrant(): Boolean {
        if (testFolder != null) return true
        val uri = storedTreeUri() ?: return false
        return resolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
    }

    /** True when a grant was stored before but is no longer held (revoked/cleared). */
    fun grantLost(): Boolean = storedTreeUri() != null && !hasGrant()

    /** The canonical path, or "Documents/.Sovereign_GGUFs" for a legacy grant. Null when no folder is set up. */
    fun folderLabel(): String? {
        if (resolveFolder() == null) return null
        if (isCanonicalGrant()) return CANONICAL_PATH
        val parent = treeRoot()?.name ?: return FOLDER_NAME
        return "$parent/$FOLDER_NAME"
    }

    /** True when the stored grant points at the `.Sovereign_GGUFs` folder itself (the root flow). */
    fun isCanonicalGrant(): Boolean = treeRoot()?.name == FOLDER_NAME

    /** True when the stored grant points at a parent holding a `.Sovereign_GGUFs` child (the pre-root flow). */
    fun isLegacyParentGrant(): Boolean {
        val root = treeRoot() ?: return false
        if (root.name == FOLDER_NAME) return false
        return root.findFile(FOLDER_NAME)?.exists() == true
    }

    /** What a user-picked SAF tree is: the folder itself, a legacy parent holding it, or neither. */
    enum class PickedTreeKind { CANONICAL_FOLDER, LEGACY_PARENT, UNSUPPORTED }

    /**
     * Classify a picked tree before it is persisted: only the folder itself
     * ([PickedTreeKind.CANONICAL_FOLDER]) or a legacy parent holding it
     * ([PickedTreeKind.LEGACY_PARENT]) may be stored. Anything else (a bare
     * parent with no folder under it — Documents on a fresh install, the
     * storage root if the picker ever allowed it) is refused by the caller
     * so a second `.Sovereign_GGUFs` is never created.
     */
    fun classifyPickedTree(treeUri: Uri): PickedTreeKind {
        val root = runCatching { DocumentFile.fromTreeUri(appContext, treeUri) }.getOrNull()
            ?: return PickedTreeKind.UNSUPPORTED
        return classifyPickedTreeByName(root.name, root.findFile(FOLDER_NAME)?.exists() == true)
    }

    /**
     * Persist the user's SAF tree grant — the `.Sovereign_GGUFs` folder
     * itself in the root flow, or a legacy parent holding it. The caller
     * classifies the pick first; this only stores it.
     */
    fun persistGrant(treeUri: Uri) {
        // Stash the outgoing grant when it is a legacy parent grant with a
        // shared folder under it: the migration needs that grant after the
        // new one is stored. The stash is written once and cleared when the
        // migration completes.
        if (isLegacyParentGrant() && prefs.getString(KEY_LEGACY_TREE_URI, null) == null) {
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
     * The shared folder, creating it when absent; null when no grant is held.
     * When the grant points at the folder itself (the root flow) the grant
     * IS the folder. When it points at a legacy parent, the child is
     * adopted — or created, for installs whose folder was deleted out from
     * under them — until the legacy migration moves it to the root folder.
     */
    fun adoptOrCreateFolder(): DocumentFile? {
        val root = treeRoot() ?: return null
        if (root.name == FOLDER_NAME) return root.takeIf { it.exists() }
        return root.findFile(FOLDER_NAME) ?: root.createDirectory(FOLDER_NAME)
    }

    /**
     * The legacy shared folder (`Documents/.Sovereign_GGUFs`) when one is
     * known: either the current grant is itself a legacy parent grant, or
     * an earlier parent grant was stashed by [persistGrant] when the user
     * re-picked the root folder. Null once the migration is recorded done.
     */
    fun legacySharedFolder(): DocumentFile? {
        if (prefs.getBoolean(KEY_LEGACY_MIGRATED, false)) return null
        legacyTestTree?.findFile(FOLDER_NAME)?.takeIf { it.exists() }?.let { return it }
        storedLegacyTreeUri()?.let { uri ->
            val root = runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
            root?.findFile(FOLDER_NAME)?.takeIf { it.exists() }?.let { return it }
        }
        val root = treeRoot() ?: return null
        if (root.name == FOLDER_NAME) return null
        return root.findFile(FOLDER_NAME)?.takeIf { it.exists() }
    }

    /** "Documents/.Sovereign_GGUFs" (or "<parent>/.Sovereign_GGUFs") when a legacy folder is known, else null. */
    fun legacySharedFolderLabel(): String? {
        if (legacySharedFolder() == null) return null
        val parent = legacyTreeRoot()?.name ?: "Documents"
        return "$parent/$FOLDER_NAME"
    }

    /** True when a legacy folder is known AND the canonical root folder is set up, so the Move button can run. */
    fun legacyMoveAvailable(): Boolean = legacySharedFolder() != null && isCanonicalGrant()

    /** Result of [migrateLegacySharedFolder]: moved and failed filenames; whether the legacy folder itself was removed. */
    data class LegacyFolderMigration(
        val moved: List<String>,
        val failed: List<String>,
        val legacyFolderRemoved: Boolean
    )

    /**
     * Move the legacy shared folder's models into the canonical root folder:
     * copy each `*.gguf` + verify the copy's SHA-256 against the original,
     * delete the legacy file only on a verified copy. `models.json` is NOT
     * copied — the index is advisory and [scan] rebuilds it from the moved
     * files. A same-name file already in the root folder is kept when its
     * hash matches (the legacy copy is deleted as a duplicate); when the
     * hashes differ the file is left in place and reported failed, never
     * overwritten. On a fully clean move the legacy folder is removed when
     * empty and the legacy grant is released, so the move never re-prompts.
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

    /** Read the index; a missing or malformed index reads as empty (advisory). */
    fun readIndex(): List<IndexEntry> {
        val folder = resolveFolder() ?: return emptyList()
        val file = folder.findFile(INDEX_FILE) ?: return emptyList()
        val text = resolver.openInputStream(file.uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: return emptyList()
        return ModelsIndex.parse(text)
    }

    /** Write the index atomically (temp + rename, D7). */
    fun writeIndex(entries: List<IndexEntry>) {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val text = ModelsIndex.serialize(entries, appContext.packageName, Instant.now().toString())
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

    /** Scan result: recognized models plus filenames that could not be parsed. */
    data class ScanResult(val models: List<ScannedModel>, val unrecognized: List<String>)

    /**
     * Enumerate `*.gguf` in the shared folder, parse each header, and
     * cross-check against the index (SPEC.md §5). Files with no index entry
     * are stream-hashed once and the result is cached in the index, so later
     * scans do not re-hash gigabytes. Unparseable files are listed as
     * unrecognized and are never suggested or loaded.
     */
    fun scan(): ScanResult {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        val index = readIndex()
        val byFile = index.associateBy { it.file }
        val bySha = index.associateBy { it.sha256 }
        val models = ArrayList<ScannedModel>()
        val unrecognized = ArrayList<String>()
        val indexUpdates = ArrayList<IndexEntry>()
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
                val model = if (indexed != null && indexed.bytes == bytes) {
                    toScanned(fileName, info, bytes, indexed.sha256, verified = true,
                        source = ModelInfoSource.BOTH)
                } else if (indexed != null) {
                    // The file changed under the index: re-hash and compare.
                    val actual = hashDocument(doc)
                    if (actual == indexed.sha256) {
                        indexUpdates += indexed.copy(bytes = bytes)
                        toScanned(fileName, info, bytes, actual, verified = true,
                            source = ModelInfoSource.BOTH)
                    } else {
                        toScanned(fileName, info, bytes, actual, verified = false,
                            source = ModelInfoSource.HEADER)
                    }
                } else {
                    val actual = hashDocument(doc)
                    val known = bySha[actual]
                    if (known != null) {
                        if (known.file != fileName) {
                            // Same bytes under a new name: record this name too so the
                            // next scan does not re-hash the file.
                            indexUpdates += known.copy(file = fileName, bytes = bytes)
                        }
                        toScanned(fileName, info, bytes, actual, verified = true,
                            source = ModelInfoSource.BOTH)
                    } else {
                        indexUpdates += IndexEntry(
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
                        toScanned(fileName, info, bytes, actual, verified = true,
                            source = ModelInfoSource.HEADER)
                    }
                }
                models += model
            }
        if (indexUpdates.isNotEmpty()) {
            runCatching { writeIndex(ModelsIndex.merge(index, indexUpdates)) }
        }
        return ScanResult(models.sortedBy { it.fileName }, unrecognized.sorted())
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
                writeIndex(
                    ModelsIndex.merge(
                        readIndex(),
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
                )
            }
        }
        val pfd = resolver.openFileDescriptor(doc.uri, "r")
            ?: error("Cannot open the shared model: ${model.fileName}")
        return PfdHandle(pfd)
    }

    /**
     * Install an already-verified file into the shared folder (SPEC.md §6–§7):
     * copy in, verify the copy's hash, then append the index entry. On any
     * failure the partial file is deleted — a tampered download never lands.
     */
    fun installVerifiedFile(fileName: String, source: File, spec: ApprovedModel): ScannedModel {
        val folder = resolveFolder() ?: error("Shared model folder is not set up")
        folder.findFile(fileName)?.delete()
        val doc = folder.createFile("application/octet-stream", fileName)
            ?: error("Cannot create the shared model file: $fileName")
        try {
            resolver.openOutputStream(doc.uri)?.use { out ->
                FileInputStream(source).use { input -> input.copyTo(out, 64 * 1024) }
            } ?: error("Cannot write the shared model file: $fileName")
            val actual = hashDocument(doc)
            if (actual != spec.sha256) {
                doc.delete()
                error("Model failed verification: $fileName")
            }
            writeIndex(
                ModelsIndex.merge(
                    readIndex(),
                    listOf(
                        IndexEntry(
                            file = fileName, name = spec.displayName,
                            sourceUrl = spec.downloadUrl, sha256 = actual,
                            paramsB = spec.paramsB, quant = GgufHeader.fileTypeName(spec.quantFileType),
                            bytes = spec.sizeBytes, addedBy = appContext.packageName,
                            addedAt = Instant.now().toString(),
                            verifiedAt = Instant.now().toString()
                        )
                    )
                )
            )
            return ScannedModel(
                fileName = fileName, displayName = spec.displayName, architecture = "",
                quant = GgufHeader.fileTypeName(spec.quantFileType),
                quantBitsPerParam = GgufHeader.quantBitsPerParam(spec.quantFileType),
                paramsB = spec.paramsB, bytes = spec.sizeBytes, sha256 = actual,
                verified = true, source = ModelInfoSource.BOTH
            )
        } catch (failure: Exception) {
            runCatching { doc.delete() }
            throw failure
        }
    }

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
            layers = info.layers, hidden = info.hidden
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

    /** The legacy parent tree: the test seam, the stashed grant, or the current grant when it is itself a legacy parent. */
    private fun legacyTreeRoot(): DocumentFile? {
        legacyTestTree?.let { return it }
        storedLegacyTreeUri()?.let { uri ->
            runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
                ?.takeIf { it.exists() }?.let { return it }
        }
        return treeRoot()?.takeIf { it.name != FOLDER_NAME }
    }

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

    private fun resolveFolder(): DocumentFile? {
        val root = treeRoot() ?: return null
        if (root.name == FOLDER_NAME) return root.takeIf { it.exists() }
        return root.findFile(FOLDER_NAME)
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
        /** Canonical path of the shared folder (Glenn's call, 6 Dec 2026): the storage root, not Documents. */
        const val CANONICAL_PATH = "/storage/emulated/0/.Sovereign_GGUFs"
        const val INDEX_FILE = "models.json"
        private const val INDEX_TMP = "models.json.tmp"
        private const val PREFS_NAME = "shared_gguf_store"
        private const val KEY_TREE_URI = "tree_uri"
        private const val KEY_LEGACY_TREE_URI = "legacy_tree_uri"
        private const val KEY_LEGACY_MIGRATED = "legacy_folder_migrated"
        private const val KEY_LAST_LOADED_SHA = "last_loaded_sha256"
        private const val KEY_MIGRATED_PREFIX = "migrated_"
    }
}

/** Pure half of [SharedGgufStore.classifyPickedTree]: the folder itself is canonical, a parent holding it is legacy, anything else is unsupported. JVM-testable. */
internal fun classifyPickedTreeByName(
    treeName: String?,
    hasFolderChild: Boolean
): SharedGgufStore.PickedTreeKind = when {
    treeName == SharedGgufStore.FOLDER_NAME -> SharedGgufStore.PickedTreeKind.CANONICAL_FOLDER
    hasFolderChild -> SharedGgufStore.PickedTreeKind.LEGACY_PARENT
    else -> SharedGgufStore.PickedTreeKind.UNSUPPORTED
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
