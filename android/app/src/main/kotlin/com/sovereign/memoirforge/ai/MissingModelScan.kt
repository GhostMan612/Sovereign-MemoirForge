// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.DeviceCapabilities

/**
 * Missing-model scan (spec ~/workspace/shared-gguf-store/SPEC.md D14, added
 * 7 Dec 2026 — Glenn's call).
 *
 * Pure diff logic — no I/O — so it is unit-testable on the JVM. The scanner
 * diffs the app's catalog ([ModelCatalog.approved]) against the shared-folder
 * inventory (the folder listing, as scanned models): a catalog model is
 * MISSING when it is absent from the folder, or present with a wrong size or
 * hash. A wrong size/hash counts as missing — re-download/verify — never as
 * present. A file the scanner could not parse (unrecognized) is absent from
 * the scanned list, so it counts as missing too. A present file whose size
 * and hash both match the catalog is not missing, whether or not the index
 * already marks it verified (the scan re-hashes on demand; the catalog hash
 * is the authority here, not the advisory index).
 *
 * The diff only ever produces a list. It never fetches anything: the app
 * holds no INTERNET permission, so acquisition happens in the browser via
 * the entry's exact GGUF file URL and the file returns through the SAF
 * import picker.
 */
enum class MissingReason { ABSENT, WRONG_SIZE, WRONG_HASH }

/** One catalog model the shared folder does not hold in verified form. */
data class MissingModel(
    val spec: ApprovedModel,
    val reason: MissingReason,
    /** The mismatched file in the folder (wrong size/hash), null when absent. */
    val presentFile: ScannedModel? = null
)

/** A missing model as the Models screen shows it, with fit info attached. */
data class MissingModelUi(
    val spec: ApprovedModel,
    val reason: MissingReason,
    val expectedRamBytes: Long,
    val fitsThisDevice: Boolean,
    /** True when this is the suggester's recommendation (SPEC.md §6). */
    val recommended: Boolean
)

/**
 * Diff [catalog] against the scanned folder inventory [present], matched by
 * filename. Hash takes precedence over size when both are wrong (a wrong
 * hash is the stronger signal — the file is not the catalog model at all).
 * Result follows catalog order (default first).
 */
fun findMissingModels(
    catalog: List<ApprovedModel>,
    present: List<ScannedModel>
): List<MissingModel> {
    val byFile = present.associateBy { it.fileName }
    return catalog.mapNotNull { spec ->
        val file = byFile[spec.fileName] ?: return@mapNotNull MissingModel(spec, MissingReason.ABSENT)
        when {
            file.sha256 != spec.sha256 -> MissingModel(spec, MissingReason.WRONG_HASH, file)
            file.bytes != spec.sizeBytes -> MissingModel(spec, MissingReason.WRONG_SIZE, file)
            else -> null
        }
    }
}

/**
 * Attach fit info and the recommendation highlight to a missing list, using
 * the same fit math the suggester uses ([ModelSuggester.fit] — SPEC.md §6).
 * [recommendedFileName] is the suggester's recommended model's filename, or
 * null when nothing is recommended. A model that does not fit this device
 * is still listed with its browser action: the shared folder serves every
 * Sovereign app, so a model may be wanted for another app even when this
 * device cannot run it here — the "does not fit" line says so plainly.
 */
fun toMissingUi(
    missing: List<MissingModel>,
    recommendedFileName: String?,
    capabilities: DeviceCapabilities,
    contextTokens: Int = 2048
): List<MissingModelUi> = missing.map { entry ->
    val candidate = ScannedModel.fromCatalog(entry.spec)
    val fit = ModelSuggester.fit(candidate, capabilities, contextTokens)
    MissingModelUi(
        spec = entry.spec,
        reason = entry.reason,
        expectedRamBytes = fit.expectedRamBytes,
        fitsThisDevice = fit.fits,
        recommended = entry.spec.fileName == recommendedFileName
    )
}
