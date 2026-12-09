// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.*
import org.junit.Test

/**
 * Documents-canonical tests (Glenn's reversal, 6 Dec 2026 22:13 CST): the
 * canonical shared folder is `Documents/.Sovereign_GGUFs` again — PR #40's
 * root re-point is reverted. The pick classifier is the pure half of
 * [SharedGgufStore.classifyPickedTree] — any parent is canonical, the
 * folder itself is the legacy root folder (accepted so the app can migrate
 * from it, never as the live store), and only an unresolvable pick is
 * refused.
 */
class SharedGgufStoreDocumentsTest {

    @Test fun canonicalPathIsDocuments() {
        assertEquals("Documents/.Sovereign_GGUFs", SharedGgufStore.CANONICAL_PATH)
        assertEquals(".Sovereign_GGUFs", SharedGgufStore.FOLDER_NAME)
        assertEquals("/storage/emulated/0/.Sovereign_GGUFs", SharedGgufStore.LEGACY_ROOT_PATH)
    }

    @Test fun pickingAParentIsCanonical() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.CANONICAL_PARENT,
            classifyPickedTreeByName("Documents")
        )
        assertEquals(
            SharedGgufStore.PickedTreeKind.CANONICAL_PARENT,
            classifyPickedTreeByName("Download")
        )
    }

    @Test fun pickingTheFolderItselfIsLegacyRoot() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.LEGACY_ROOT,
            classifyPickedTreeByName(".Sovereign_GGUFs")
        )
    }

    @Test fun unresolvableTreeIsUnsupported() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.UNSUPPORTED,
            classifyPickedTreeByName(null)
        )
    }

    // D10: the stored folder ID must resolve UNDER the persisted tree grant.
    // A bare document URI produces a DocumentFile that cannot list or create
    // children, which is exactly the rename-resilience failure this guards.
    @Test fun storedFolderIdResolvesUnderTheTreeGrant() {
        val tree = "content://com.android.externalstorage.documents/tree/primary%3ADocuments"
        assertEquals(
            "$tree/document/primary%3ADocuments%2F.Sovereign_GGUFs",
            treeDocumentUriString(tree, "primary:Documents/.Sovereign_GGUFs")
        )
    }

    @Test fun treeUriHelperRefusesABareDocumentUri() {
        assertThrows(IllegalArgumentException::class.java) {
            treeDocumentUriString(
                "content://com.android.externalstorage.documents/document/primary%3ADocuments",
                "primary:Documents/.Sovereign_GGUFs"
            )
        }
    }
}
