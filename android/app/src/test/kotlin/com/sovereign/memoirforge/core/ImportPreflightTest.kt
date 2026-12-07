// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.ai.DeterministicInterviewerEngine
import com.sovereign.memoirforge.ai.ModelStorageManager
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * m-09 leg (2): MemoirStudio.importModel surfaces the free-space pre-flight
 * failure BEFORE the SAF stream is opened — the user is told before the copy
 * starts, and the picker stream is never consumed on a full disk.
 */
class ImportPreflightTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var studio: MemoirStudio

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        val models = ModelStorageManager(File(temporary.root, "models"), freeBytes = { 0L })
        studio = MemoirStudio(
            vault.memoir, vault.lexical, vault.persona,
            DeterministicInterviewerEngine(vault.memoir, vault.lexical), models = models
        )
    }

    @After fun tearDown() { vault.close() }

    @Test fun fullDiskIsReportedBeforeTheSafStreamIsOpened() = runTest {
        studio.initialize()
        var opened = false
        studio.importModel {
            opened = true
            ByteArrayInputStream(ByteArray(0))
        }
        assertFalse("The SAF stream must not be opened when the pre-flight fails", opened)
        assertTrue(studio.state.value.error?.contains("Not enough free space") == true)
        assertFalse(File(temporary.root, "models").walkTopDown().any { it.name.endsWith(".import") })
    }
}
