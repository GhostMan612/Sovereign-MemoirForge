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
import com.sovereign.memoirforge.persona.PersonaStore
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MemoirApplication : Application() {
    private var studio: MemoirStudio? = null
    private var lexical: LexicalRefDatabase? = null
    private val trimScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        // Startup last-good recovery (BR-03): a corrupt live vault is
        // swapped for its last-known-good copy before anything opens it.
        backup.restoreLastGoodIfCorrupt()
        val reference = File(dbDirectory, "lexical_ref.db")
        val seedBytes = assets.open("lexical_seed.db").use { it.readBytes() }
        fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        if (!reference.exists() || !digest(reference.readBytes()).contentEquals(digest(seedBytes))) {
            val staging = File(dbDirectory, "lexical_ref.db.tmp")
            FileOutputStream(staging).use { it.write(seedBytes); it.fd.sync() }
            Files.move(staging.toPath(), reference.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
        val lexicalDb = LexicalRefDatabase(BundledSqlConnection(reference, readOnly = true))
        lexical = lexicalDb
        try {
            val memoir = MemoirDatabase(BundledSqlConnection(getDatabasePath("memoir.db")),
                assets.open("schema/memoir_v1.sql").bufferedReader().use { it.readText() })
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
                    sharedModels = sharedModels, sharedCacheDir = cacheDir)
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
