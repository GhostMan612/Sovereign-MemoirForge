// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

/**
 * Deletion guard (SPEC.md D13, DECIDED 7 Dec 2026 — lease/refcount in
 * `models.json`, 30-day stale lease): JVM tests for the pure lease logic —
 * write/refresh per (package, file), the 30-day stale boundary, the live
 * lease block, the only-copy confirmation, stale-lease removal on delete,
 * and the missing/corrupt-leases fallback. The store halves (lease write on
 * open, delete through SAF) are covered by device tests.
 */
class ModelsIndexLeaseTest {

    private val now: Instant = Instant.parse("2026-12-07T00:00:00Z")
    private fun daysAgo(days: Long): String = now.minusSeconds(days * 86_400L).toString()

    private fun entry(file: String, sha: String) = IndexEntry(
        file = file, name = file, sourceUrl = "", sha256 = sha, paramsB = 0.0,
        quant = "", bytes = 1L, addedBy = "", addedAt = "", verifiedAt = ""
    )

    // -- lease write / refresh --------------------------------------------------

    @Test fun upsertCreatesOneLeasePerPackageAndFile() {
        val leases = ModelsIndex.upsertLease(
            emptyList(), "com.sovereign.memoirforge", "a.gguf", daysAgo(0)
        )
        assertEquals(1, leases.size)
        assertEquals("com.sovereign.memoirforge", leases[0].packageName)
        assertEquals("a.gguf", leases[0].file)
    }

    @Test fun refreshUpdatesLastOpenInsteadOfDuplicating() {
        val first = ModelsIndex.upsertLease(
            emptyList(), "com.sovereign.memoirforge", "a.gguf", daysAgo(5)
        )
        val refreshed = ModelsIndex.upsertLease(
            first, "com.sovereign.memoirforge", "a.gguf", daysAgo(0)
        )
        assertEquals(1, refreshed.size)
        assertEquals(daysAgo(0), refreshed[0].lastOpen)
    }

    @Test fun differentPackagesAndFilesCoexist() {
        val leases = ModelsIndex.upsertLease(
            ModelsIndex.upsertLease(
                ModelsIndex.upsertLease(emptyList(), "com.a", "a.gguf", daysAgo(0)),
                "com.b", "a.gguf", daysAgo(0)
            ),
            "com.a", "b.gguf", daysAgo(0)
        )
        assertEquals(3, leases.size)
    }

    // -- parse / serialize ------------------------------------------------------

    @Test fun leasesParseAndRoundTrip() {
        val doc = IndexDocument(
            entries = listOf(entry("a.gguf", "a".repeat(64))),
            leases = listOf(
                LeaseEntry("com.a", "a.gguf", daysAgo(1)),
                LeaseEntry("com.b", "a.gguf", daysAgo(2))
            )
        )
        val text = ModelsIndex.serializeDocument(doc, "com.sovereign.memoirforge", "2026-12-07T00:00:00Z")
        assertEquals(doc, ModelsIndex.parseDocument(text))
    }

    @Test fun serializeWithoutLeasesOmitsTheKey() {
        val text = ModelsIndex.serializeDocument(
            IndexDocument(listOf(entry("a.gguf", "a".repeat(64))), emptyList()),
            "com.sovereign.memoirforge", "2026-12-07T00:00:00Z"
        )
        assertFalse(text.contains("\"leases\""))
        assertEquals(emptyList<LeaseEntry>(), ModelsIndex.parseDocument(text).leases)
    }

    @Test fun missingLeasesArrayReadsAsEmpty() {
        val doc = ModelsIndex.parseDocument(
            """{"version":1,"models":[{"file":"a.gguf","sha256":"${"a".repeat(64)}"}]}"""
        )
        assertEquals(1, doc.entries.size)
        assertEquals(emptyList<LeaseEntry>(), doc.leases)
    }

    @Test fun corruptLeasesArrayReadsAsEmptyAndNeverFailsTheLoad() {
        val doc = ModelsIndex.parseDocument(
            """{"version":1,"models":[{"file":"a.gguf","sha256":"${"a".repeat(64)}"}],"leases":"not-an-array"}"""
        )
        assertEquals(1, doc.entries.size)
        assertEquals(emptyList<LeaseEntry>(), doc.leases)
    }

    @Test fun corruptLeaseEntriesAreSkipped() {
        val doc = ModelsIndex.parseDocument(
            """{"version":1,"models":[],"leases":[
                |{"package":"com.a","file":"a.gguf","last_open":"not-a-timestamp"},
                |{"package":"","file":"b.gguf","last_open":"2026-12-07T00:00:00Z"},
                |{"package":"com.c","file":"c.gguf","last_open":"2026-12-07T00:00:00Z"}
                |]}""".trimMargin()
        )
        assertEquals(listOf(LeaseEntry("com.c", "c.gguf", "2026-12-07T00:00:00Z")), doc.leases)
    }

    @Test fun malformedDocumentNeverThrows() {
        assertEquals(IndexDocument.EMPTY, ModelsIndex.parseDocument("this is not json"))
        assertEquals(IndexDocument.EMPTY, ModelsIndex.parseDocument(""))
    }

    // -- stale boundary ---------------------------------------------------------

    @Test fun lease29DaysOldIsLive() {
        assertFalse(ModelsIndex.isLeaseStale(daysAgo(29), now))
    }

    @Test fun lease31DaysOldIsStale() {
        assertTrue(ModelsIndex.isLeaseStale(daysAgo(31), now))
    }

    @Test fun leaseExactly30DaysOldIsNotYetStale() {
        assertFalse(ModelsIndex.isLeaseStale(daysAgo(30), now))
    }

    @Test fun futureLeaseIsLive() {
        assertFalse(ModelsIndex.isLeaseStale(now.plusSeconds(86_400).toString(), now))
    }

    // -- deletion verdict --------------------------------------------------------

    @Test fun liveLeaseBlocksDeletionAndNamesTheLeasingPackage() {
        val verdict = ModelsIndex.deleteVerdict(
            entries = listOf(entry("a.gguf", "a".repeat(64)), entry("b.gguf", "a".repeat(64))),
            leases = listOf(LeaseEntry("com.huntingdog", "a.gguf", daysAgo(0))),
            file = "a.gguf", now = now
        )
        assertEquals(
            ModelsIndex.DeleteVerdict.BlockedByLease(listOf("com.huntingdog")),
            verdict
        )
    }

    @Test fun liveLeaseBeatsOnlyCopy() {
        val verdict = ModelsIndex.deleteVerdict(
            entries = listOf(entry("a.gguf", "a".repeat(64))),
            leases = listOf(LeaseEntry("com.huntingdog", "a.gguf", daysAgo(0))),
            file = "a.gguf", now = now
        )
        assertTrue(verdict is ModelsIndex.DeleteVerdict.BlockedByLease)
    }

    @Test fun staleLeaseDoesNotBlockDeletion() {
        val verdict = ModelsIndex.deleteVerdict(
            entries = listOf(entry("a.gguf", "a".repeat(64)), entry("b.gguf", "a".repeat(64))),
            leases = listOf(LeaseEntry("com.huntingdog", "a.gguf", daysAgo(31))),
            file = "a.gguf", now = now
        )
        assertEquals(ModelsIndex.DeleteVerdict.Allowed, verdict)
    }

    @Test fun onlyCopyNeedsConfirmationWithNoLiveLease() {
        val verdict = ModelsIndex.deleteVerdict(
            entries = listOf(entry("a.gguf", "a".repeat(64))),
            leases = emptyList(), file = "a.gguf", now = now
        )
        assertEquals(ModelsIndex.DeleteVerdict.OnlyCopyConfirm, verdict)
    }

    @Test fun secondCopyMeansAllowed() {
        val verdict = ModelsIndex.deleteVerdict(
            entries = listOf(entry("a.gguf", "a".repeat(64)), entry("b.gguf", "a".repeat(64))),
            leases = emptyList(), file = "a.gguf", now = now
        )
        assertEquals(ModelsIndex.DeleteVerdict.Allowed, verdict)
    }

    @Test fun fileWithNoIndexEntryIsTreatedAsOnlyCopy() {
        val verdict = ModelsIndex.deleteVerdict(
            entries = listOf(entry("b.gguf", "a".repeat(64))),
            leases = emptyList(), file = "a.gguf", now = now
        )
        assertEquals(ModelsIndex.DeleteVerdict.OnlyCopyConfirm, verdict)
    }

    @Test fun staleLeaseRemovedOnDelete() {
        val leases = listOf(
            LeaseEntry("com.huntingdog", "a.gguf", daysAgo(31)),
            LeaseEntry("com.huntingdog", "b.gguf", daysAgo(0))
        )
        assertEquals(
            listOf(LeaseEntry("com.huntingdog", "b.gguf", daysAgo(0))),
            ModelsIndex.removeLeasesForFile(leases, "a.gguf")
        )
    }
}
