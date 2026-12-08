// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

/**
 * Types shared by the shared GGUF store, the suggester, the engine, and the UI
 * (spec ~/workspace/shared-gguf-store/SPEC.md §5–§8).
 *
 * [SharedModelSource] is the narrow seam the engine loads through: it hands the
 * engine a file descriptor path, never a file copy, so the engine can prove
 * (in a unit test, with a fake) that it loads via `/proc/self/fd/<n>` and closes
 * the descriptor on unload — and the real store is the only implementation that
 * touches SAF or the filesystem.
 */
enum class ModelInfoSource { INDEX, HEADER, BOTH }

data class ScannedModel(
    val fileName: String,
    val displayName: String,
    val architecture: String,
    val quant: String,
    val quantBitsPerParam: Double?,
    val paramsB: Double,
    val bytes: Long,
    val sha256: String,
    val verified: Boolean,
    val source: ModelInfoSource,
    val layers: Int? = null,
    val hidden: Int? = null,
    /** Trained context length from the header (`<arch>.context_length`), when read. */
    val contextLength: Long? = null,
    /** Attention heads from the header, when read. */
    val headCount: Int? = null,
    /** KV heads from the header, when read. */
    val headCountKv: Int? = null,
    /** Vocabulary size from the header (`tokenizer.ggml.tokens` count), when read. */
    val vocabSize: Int? = null,
    /** True when the header carried the model's own chat template. */
    val hasChatTemplate: Boolean = false,
    val unrecognized: Boolean = false
) {
    companion object {
        fun unrecognized(fileName: String, bytes: Long): ScannedModel = ScannedModel(
            fileName = fileName, displayName = fileName, architecture = "",
            quant = "", quantBitsPerParam = null, paramsB = 0.0, bytes = bytes,
            sha256 = "", verified = false, source = ModelInfoSource.HEADER,
            unrecognized = true
        )

        /** A catalog model as a download candidate (not present, not verified yet). */
        fun fromCatalog(spec: ApprovedModel): ScannedModel = ScannedModel(
            fileName = spec.fileName, displayName = spec.displayName, architecture = "",
            quant = GgufHeader.fileTypeName(spec.quantFileType),
            quantBitsPerParam = GgufHeader.quantBitsPerParam(spec.quantFileType),
            paramsB = spec.paramsB, bytes = spec.sizeBytes,
            sha256 = spec.sha256, verified = false, source = ModelInfoSource.INDEX
        )
    }
}

/** An open shared model: the fd path llama.cpp loads, closed on unload (D5). */
interface SharedModelHandle {
    /** `/proc/self/fd/<n>` — the only path the native loader ever sees. */
    val fdPath: String
    fun close()
}

/**
 * The engine's view of the shared store. Implementations verify SHA-256 before
 * the first load of any file the index does not already mark verified (D4) and
 * throw on mismatch — the engine never falls back to loading it anyway.
 */
interface SharedModelSource {
    fun openForLoad(model: ScannedModel): SharedModelHandle

    /** Record that this app loaded [sha256] (explicit user confirmation, §11). */
    fun recordLoaded(sha256: String) = Unit
}

/** A delete prompt the settings screen shows (D13): blocked by live leases, or the only-copy confirmation. */
data class SharedDeletePrompt(
    val fileName: String,
    val leasingPackages: List<String> = emptyList(),
    val onlyCopy: Boolean = false
)

/** What the settings screen shows for the shared store. */
data class SharedStoreUiState(
    val setup: Boolean = false,
    val folderLabel: String = "",
    val models: List<ScannedModel> = emptyList(),
    val unrecognized: List<String> = emptyList(),
    val suggestion: ModelSuggestion? = null,
    val suggestionNote: String? = null,
    val migrationCandidates: List<String> = emptyList(),
    val grantLost: Boolean = false,
    val downloadProgress: Float? = null,
    val lastScanError: String? = null,
    /** "/storage/emulated/0/.Sovereign_GGUFs" when a legacy root shared folder is known, else null. */
    val legacySharedFolderLabel: String? = null,
    /** True when the legacy folder can be moved now (canonical Documents folder is set up). */
    val legacyMoveAvailable: Boolean = false,
    /** A pending D13 delete prompt (blocked by a live lease, or only-copy confirmation), else null. */
    val deletePrompt: SharedDeletePrompt? = null,
    /** D14: catalog models missing from the shared folder, with fit info and the recommendation highlight. */
    val missing: List<MissingModelUi> = emptyList()
)
