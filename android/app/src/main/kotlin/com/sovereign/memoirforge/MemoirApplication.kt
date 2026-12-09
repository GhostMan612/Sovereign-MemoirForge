// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge

import android.app.Application
import com.sovereign.memoirforge.ai.DeterministicInterviewerEngine
import com.sovereign.memoirforge.ai.JniMemoirBridge
import com.sovereign.memoirforge.ai.LlamaCppMemoirEngine
import com.sovereign.memoirforge.ai.ModelStorageManager
import com.sovereign.memoirforge.ai.SharedGgufStore
import com.sovereign.memoirforge.core.AndroidDeviceConditions
import com.sovereign.memoirforge.core.MemoryPressurePolicy
import com.sovereign.memoirforge.core.MemoirStudio
import com.sovereign.memoirforge.data.BundledSqlConnection
import com.sovereign.memoirforge.data.BackupRestoreManager
import com.sovereign.memoirforge.data.LexicalRefDatabase
import com.sovereign.memoirforge.data.MemoirDatabase
import com.sovereign.memoirforge.data.SeedInstaller
import com.sovereign.memoirforge.persona.PersonaStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MemoirApplication : Application() {
    private var studio: MemoirStudio? = null
    private var lexical: LexicalRefDatabase? = null
    private val trimScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * One-shot data-safety notice produced while opening the vault: an
     * interrupted restore was recovered, or a corrupt vault was rolled back
     * to its last-good copy. The UI must show it until dismissed (F-06/F-07);
     * silence here would hide lost or rolled-back memories.
     */
    val startupNotice = MutableStateFlow<String?>(null)

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val running = studio ?: return
        if (MemoryPressurePolicy.shouldCancelInference(level)) running.cancelInference()
        if (MemoryPressurePolicy.shouldUnloadEngine(level)) {
            trimScope.launch { runCatching { running.unloadEngine() } }
        }
    }

    @Synchronized
    fun openStudio(): MemoirStudio {
        studio?.let { return it }
        val dbDirectory = getDatabasePath("memoir.db").parentFile!!
        check(dbDirectory.isDirectory || dbDirectory.mkdirs())
        val backup = backupManager()
        // Startup data-safety recovery (F-06/F-07): finish an interrupted
        // restore first, then fall back to the last-good copy if the live
        // vault is still corrupt. Both outcomes are surfaced to the UI
        // instead of silently presenting a different vault.
        val restoredInterrupted = runCatching { backup.recoverInterruptedRestore() }.getOrDefault(false)
        val rolledBack = runCatching { backup.restoreLastGoodIfCorrupt() }.getOrDefault(false)
        startupNotice.value = when {
            restoredInterrupted -> "An interrupted restore was recovered. Your vault is back to its last consistent state."
            rolledBack -> "Your vault was corrupt and has been restored from the last good copy."
            else -> startupNotice.value
        }
        val seedBytes = assets.open("lexical_seed.db").use { it.readBytes() }
        val lexicalDb = SeedInstaller(dbDirectory).install(seedBytes)
        lexical = lexicalDb
        try {
            val memoirConnection = BundledSqlConnection(getDatabasePath("memoir.db"))
            val memoir = try {
                MemoirDatabase(memoirConnection,
                    assets.open("schema/memoir_v1.sql").bufferedReader().use { it.readText() })
            } catch (failure: Exception) {
                // Refusal path (BR-22): a leaked connection would hold the DB
                // file handle and -shm open while the app sits on the error
                // screen and stack a second connection on retry.
                runCatching { memoirConnection.close() }
                throw failure
            }
            try {
                val persona = PersonaStore(File(filesDir, "persona")) {
                    assets.open("persona_templates/${it.fileName}").bufferedReader().use { reader -> reader.readText() }
                }
                val models = ModelStorageManager(File(filesDir, "models"))
                val deterministic = DeterministicInterviewerEngine(memoir, lexicalDb)
                val schema = assets.open("interviewer_actions_schema.json").bufferedReader().use { it.readText() }
                val sharedModels = SharedGgufStore(this, File(filesDir, "models"))
                val engine = LlamaCppMemoirEngine(JniMemoirBridge(), deterministic,
                    AndroidDeviceConditions(this), models, schema, sharedModels = sharedModels)
                return MemoirStudio(memoir, lexicalDb, persona, engine, models, AndroidDeviceConditions(this),
                    sharedModels = sharedModels, sharedCacheDir = cacheDir,
                    audioVaultDir = File(filesDir, "memoir_vault/audio"))
                    .also {
                        studio = it
                        // Seed the last-good copy on first launch (BR-03); it is
                        // refreshed on every clean close instead.
                        if (!backup.lastGoodFile().exists()) runCatching { backup.refreshLastGood() }
                    }
            } catch (failure: Exception) {
                memoir.close()
                throw failure
            }
        } catch (failure: Exception) {
            lexicalDb.close()
            lexical = null
            throw failure
        }
    }

    /**
     * Quiesce entry point (BR-02). Closes the cached studio (draining its
     * operation mutex, requiring the orb IDLE) and the lexical reference it
     * was built with, then nulls both so a later openStudio() rebuilds from
     * the files on disk — including a swapped memoir.db. Throws when the
     * studio cannot be closed (orb busy); the cached studio stays live so
     * the caller can retry after the turn finishes.
     *
     * Single-owner contract: only the MemoirViewModel session job calls
     * openStudio()/closeStudio(), never concurrently, so no lock is held
     * across the suspending close.
     */
    suspend fun closeStudio() {
        val current = studio ?: return
        current.close()
        runCatching { lexical?.close() }
        // Clean close (BR-03): snapshot the last-known-good copy while the
        // vault is verified healthy. Best-effort — a snapshot failure must
        // not fail the close.
        runCatching { backupManager().refreshLastGood() }
        studio = null
        lexical = null
    }

    private fun backupManager() = BackupRestoreManager(getDatabasePath("memoir.db"), cacheDir)
}
