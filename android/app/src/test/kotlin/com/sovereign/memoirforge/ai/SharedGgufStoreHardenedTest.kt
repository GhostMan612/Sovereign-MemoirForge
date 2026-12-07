// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.*
import org.junit.Test

/**
 * Hardened status quo (SPEC.md D9–D12, adopted 7 Dec 2026): JVM tests for
 * the pure halves — the picker URI construction (D9), the document-ID
 * folder resolution decision (D10), the grant-recovery selection (D11),
 * and the rescan-rebuild index rule (D12). The Android halves (picker
 * launch, DocumentFile resolution, persisted-grant enumeration, SAF writes)
 * are covered by device tests / device legs T1, T2, T7.
 */
class SharedGgufStoreHardenedTest {

    // -- D9: convergence hint -------------------------------------------------

    @Test fun encodeDecodeDocumentIdRoundTrip() {
        val id = "primary:Documents/.Sovereign_GGUFs"
        assertEquals(id, decodeDocumentId(encodeDocumentId(id)))
        assertEquals("primary%3ADocuments%2F.Sovereign_GGUFs", encodeDocumentId(id))
    }

    @Test fun canonicalFolderUriIsTheDocumentUri() {
        assertEquals(
            "content://com.android.externalstorage.documents/document/primary%3ADocuments%2F.Sovereign_GGUFs",
            documentUriString(canonicalFolderDocumentId())
        )
        assertEquals(
            "content://com.android.externalstorage.documents/document/primary%3ADocuments",
            documentUriString(documentsParentDocumentId())
        )
    }

    @Test fun initialPickerUriPointsAtTheFolderWhenItExists() {
        assertEquals(
            documentUriString(canonicalFolderDocumentId()),
            initialPickerUriString(folderExists = true)
        )
    }

    @Test fun initialPickerUriFallsBackToDocumentsWhenTheFolderDoesNotExist() {
        assertEquals(
            documentUriString(documentsParentDocumentId()),
            initialPickerUriString(folderExists = false)
        )
    }

    @Test fun documentIdParsedBackFromDocumentUri() {
        assertEquals(
            "primary:Documents/.Sovereign_GGUFs",
            documentIdFromUriString(
                "content://com.android.externalstorage.documents/document/primary%3ADocuments%2F.Sovereign_GGUFs"
            )
        )
        assertEquals(
            "primary:Documents",
            documentIdFromUriString(
                "content://com.android.externalstorage.documents/document/primary%3ADocuments"
            )
        )
    }

    @Test fun documentIdFromNonDocumentUriIsNull() {
        assertNull(documentIdFromUriString("file:///storage/emulated/0/Documents/.Sovereign_GGUFs"))
        assertNull(documentIdFromUriString("content://com.android.externalstorage.documents/tree/primary%3ADocuments"))
        assertNull(documentIdFromUriString("not a uri"))
        assertNull(documentIdFromUriString(""))
    }

    // -- D10: rename-resilient folder resolution ------------------------------

    @Test fun storedIdThatResolvesToTheFolderWins() {
        assertEquals(
            FolderResolution.BY_ID,
            decideFolderResolution(
                isLegacyRootGrant = false, storedDocId = "primary:Documents/.Sovereign_GGUFs",
                idDocExists = true, idDocIsFolder = true, nameDocExists = true
            )
        )
    }

    @Test fun staleIdFallsBackToNameLookup() {
        assertEquals(
            FolderResolution.BY_NAME,
            decideFolderResolution(
                isLegacyRootGrant = false, storedDocId = "primary:Documents/.Sovereign_GGUFs",
                idDocExists = false, idDocIsFolder = false, nameDocExists = true
            )
        )
    }

    @Test fun idPointingAtSomethingElseFallsBackToNameLookup() {
        assertEquals(
            FolderResolution.BY_NAME,
            decideFolderResolution(
                isLegacyRootGrant = false, storedDocId = "primary:Documents/.Sovereign_GGUFs",
                idDocExists = true, idDocIsFolder = false, nameDocExists = true
            )
        )
    }

    @Test fun noStoredIdAdoptsByName() {
        assertEquals(
            FolderResolution.BY_NAME,
            decideFolderResolution(
                isLegacyRootGrant = false, storedDocId = null,
                idDocExists = false, idDocIsFolder = false, nameDocExists = true
            )
        )
    }

    @Test fun nothingFoundMeansCreate() {
        assertEquals(
            FolderResolution.CREATE,
            decideFolderResolution(
                isLegacyRootGrant = false, storedDocId = null,
                idDocExists = false, idDocIsFolder = false, nameDocExists = false
            )
        )
        assertEquals(
            FolderResolution.CREATE,
            decideFolderResolution(
                isLegacyRootGrant = false, storedDocId = "primary:Documents/.Sovereign_GGUFs",
                idDocExists = false, idDocIsFolder = false, nameDocExists = false
            )
        )
    }

    @Test fun legacyRootGrantNeverResolvesToALiveFolder() {
        assertEquals(
            FolderResolution.NONE,
            decideFolderResolution(
                isLegacyRootGrant = true, storedDocId = "primary:.Sovereign_GGUFs",
                idDocExists = true, idDocIsFolder = true, nameDocExists = true
            )
        )
    }

    // -- D11: grant recovery ---------------------------------------------------

    private val isShared: (String) -> Boolean = { it.contains(".Sovereign_GGUFs") }

    @Test fun storedUriNeedsNoRecovery() {
        assertNull(
            findRecoverableGrantUri(
                storedUri = "content://x/tree/primary%3ADocuments",
                persistedUris = listOf("content://x/tree/primary%3ADocuments%2F.Sovereign_GGUFs"),
                isSharedFolderGrant = isShared
            )
        )
    }

    @Test fun noPersistedGrantMeansNoRecovery() {
        assertNull(
            findRecoverableGrantUri(
                storedUri = null, persistedUris = emptyList(), isSharedFolderGrant = isShared
            )
        )
    }

    @Test fun persistedSharedFolderGrantRecovers() {
        assertEquals(
            "content://x/tree/primary%3ADocuments%2F.Sovereign_GGUFs",
            findRecoverableGrantUri(
                storedUri = null,
                persistedUris = listOf("content://x/tree/primary%3ADocuments%2F.Sovereign_GGUFs"),
                isSharedFolderGrant = isShared
            )
        )
    }

    @Test fun unrelatedPersistedGrantsAreSkipped() {
        assertEquals(
            "content://x/tree/primary%3ADocuments%2F.Sovereign_GGUFs",
            findRecoverableGrantUri(
                storedUri = null,
                persistedUris = listOf(
                    "content://x/tree/primary%3ADownload",
                    "content://x/tree/primary%3ADocuments%2F.Sovereign_GGUFs"
                ),
                isSharedFolderGrant = isShared
            )
        )
        assertNull(
            findRecoverableGrantUri(
                storedUri = null,
                persistedUris = listOf("content://x/tree/primary%3ADownload"),
                isSharedFolderGrant = isShared
            )
        )
    }

    // -- D12: rescan-rebuild ---------------------------------------------------

    private fun entry(file: String, sha: String) = IndexEntry(
        file = file, name = file, sourceUrl = "", sha256 = sha, paramsB = 0.0,
        quant = "", bytes = 1L, addedBy = "", addedAt = "", verifiedAt = ""
    )

    @Test fun rebuildDedupesByShaAndSortsByFile() {
        val rebuilt = ModelsIndex.rebuildFromScan(
            listOf(
                entry("b.gguf", "a".repeat(64)),
                entry("a.gguf", "a".repeat(64)),
                entry("c.gguf", "b".repeat(64))
            )
        )
        assertEquals(listOf("a.gguf", "c.gguf"), rebuilt.map { it.file })
    }
}
