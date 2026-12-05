// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import com.sovereign.memoirforge.ui.DeepLinkDestination
import org.junit.Assert.*
import org.junit.Test

class DeepLinkDestinationTest {
    @Test fun qaLinksResolveDeterministically() {
        assertEquals("Orb", DeepLinkDestination.fromUri("memoirforge://orb"))
        assertEquals("Vault", DeepLinkDestination.fromUri("memoirforge://vault"))
        assertEquals("Manuscript", DeepLinkDestination.fromUri("memoirforge://manuscript"))
        assertEquals("Settings", DeepLinkDestination.fromUri("memoirforge://settings"))
        assertEquals("Settings", DeepLinkDestination.fromUri("memoirforge://persona"))
    }
    @Test fun externalSchemesAndArbitraryPathsCannotOpenVaultFiles() {
        assertNull(DeepLinkDestination.fromUri("https://vault"))
        assertNull(DeepLinkDestination.fromUri("memoirforge://vault/private/file"))
        assertNull(DeepLinkDestination.fromUri("memoirforge://user@vault"))
    }
    @Test fun absentMalformedOrUnknownLinksAreIgnored() {
        assertNull(DeepLinkDestination.fromUri(null))
        assertNull(DeepLinkDestination.fromUri("broken uri"))
        assertNull(DeepLinkDestination.fromUri("memoirforge://unknown"))
    }
}
