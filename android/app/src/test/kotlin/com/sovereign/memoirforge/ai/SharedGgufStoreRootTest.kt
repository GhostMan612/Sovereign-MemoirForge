// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.*
import org.junit.Test

/**
 * Root re-point tests (Glenn's call, 6 Dec 2026): the canonical shared
 * folder is the storage root, not Documents. The pick classifier is the
 * pure half of [SharedGgufStore.classifyPickedTree] — the folder itself is
 * canonical, a parent holding it is legacy, anything else is refused so a
 * second `.Sovereign_GGUFs` is never created.
 */
class SharedGgufStoreRootTest {

    @Test fun canonicalPathIsTheStorageRoot() {
        assertEquals("/storage/emulated/0/.Sovereign_GGUFs", SharedGgufStore.CANONICAL_PATH)
        assertEquals(".Sovereign_GGUFs", SharedGgufStore.FOLDER_NAME)
    }

    @Test fun pickingTheFolderItselfIsCanonical() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.CANONICAL_FOLDER,
            classifyPickedTreeByName(".Sovereign_GGUFs", false)
        )
    }

    @Test fun parentHoldingTheFolderIsLegacy() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.LEGACY_PARENT,
            classifyPickedTreeByName("Documents", true)
        )
    }

    @Test fun bareParentWithNoFolderIsUnsupported() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.UNSUPPORTED,
            classifyPickedTreeByName("Documents", false)
        )
        assertEquals(
            SharedGgufStore.PickedTreeKind.UNSUPPORTED,
            classifyPickedTreeByName("Download", false)
        )
    }

    @Test fun unresolvableTreeIsUnsupported() {
        assertEquals(
            SharedGgufStore.PickedTreeKind.UNSUPPORTED,
            classifyPickedTreeByName(null, false)
        )
    }
}
