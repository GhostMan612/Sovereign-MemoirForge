// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import android.net.Uri
import androidx.annotation.VisibleForTesting
import com.sovereign.memoirforge.ai.ApprovedModel
import com.sovereign.memoirforge.ai.EngineKind
import com.sovereign.memoirforge.ai.EngineStatus
import com.sovereign.memoirforge.ai.GgufMigration
import com.sovereign.memoirforge.ai.InterviewTurnContext
import com.sovereign.memoirforge.ai.MemoirLlmEngine
import com.sovereign.memoirforge.ai.ModelCatalog
import com.sovereign.memoirforge.ai.ModelStorageManager
import com.sovereign.memoirforge.ai.ModelSuggester
import com.sovereign.memoirforge.ai.ScannedModel
import com.sovereign.memoirforge.ai.SharedGgufDownloader
import com.sovereign.memoirforge.ai.SharedGgufStore
import com.sovereign.memoirforge.ai.SharedDeletePrompt
import com.sovereign.memoirforge.ai.SharedStoreUiState
import com.sovereign.memoirforge.ai.SuggestionResult
import com.sovereign.memoirforge.ai.findMissingModels
import com.sovereign.memoirforge.ai.toMissingUi
import com.sovereign.memoirforge.ai.sha256Stream
import com.sovereign.memoirforge.data.*
import com.sovereign.memoirforge.editor.MemoirExporter
import com.sovereign.memoirforge.editor.TrailingNewlineTrimmingAppendable
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.persona.PersonaStore
import com.sovereign.memoirforge.voice.*
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStreamWriter
import java.io.RandomAccessFile
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StudioState(
    val loading: Boolean = true,
    val orb: OrbState = OrbState.IDLE,
    val preset: GrillingPreset = GrillingPreset.SENSORY,
    val echoMode: EchoMode = EchoMode.RAW,
    val activeSessionId: Long? = null,
    val vault: VaultSnapshot = VaultSnapshot(),
    val personaDrafts: Map<PersonaFile, String> = emptyMap(),
    val personaDirty: Boolean = false,
    val prefixHash: String = "",
    val reply: String = "",
    val actionJson: String = "",
    val crutches: List<CrutchWord> = emptyList(),
    val sceneSearchResults: List<Scene> = emptyList(),
    val lexemeSearchResults: List<Lexeme> = emptyList(),
    val proseLexicon: ProseLexicon = ProseLexicon(),
    val proustPrompts: List<ProustPrompt> = emptyList(),
    val engine: EngineStatus = EngineStatus(),
    val sharedStore: SharedStoreUiState = SharedStoreUiState(),
    val error: String? = null
)

// P2 (R-06): a write-phase export failure — the destination may hold a partial file.
// Render-phase failures surface as plain exceptions; only this type means
// "the file may be incomplete", so the UI can word it differently.
class ExportWriteException(message: String, cause: Throwable? = null) : Exception(message, cause)

class MemoirStudio(
    private val memoir: MemoirDatabase,
    private val lexical: LexicalRefDatabase,
    private val persona: PersonaStore,
    private val engine: MemoirLlmEngine,
    private val models: ModelStorageManager? = null,
    private val conditions: DeviceConditions = DeviceConditions {
        DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, 0)
    },
    private val sharedModels: SharedGgufStore? = null,
    private val sharedCacheDir: File? = null,
    // M-04: the vault audio dir the delete operations unlink clips from.
    // Null only in tests that never delete audio; production always passes
    // filesDir/memoir_vault/audio via MemoirApplication.
    private val audioVaultDir: File? = null
) {
    private val mutex = Mutex()
    private val machine = OrbStateMachine()
    private val _state = MutableStateFlow(StudioState())
    val state = _state.asStateFlow()

    @Volatile
    private var closed = false

    /**
     * Quiesce hook (BR-02). Drains the operation mutex (any in-flight operation
     * finishes first), requires the orb IDLE, cancels inference, then closes
     * the memoir database. The lexical reference is NOT closed here: it lives
     * in a different file that is never swapped, and MemoirApplication owns it.
     * Idempotent. After close() every operation() fails closed.
     */
    suspend fun close() {
        mutex.withLock {
            check(machine.state.value == OrbState.IDLE) { "Finish the current turn before closing the studio" }
            engine.cancelInference()
            if (!closed) {
                closed = true
                memoir.close()
            }
        }
    }

    suspend fun initialize() = operation {
        val tier = HardwareGate.resolveTier(conditions.capabilities())
        // Prefer a shared-folder model the user has already confirmed (catalog
        // model, or one this app loaded before — SPEC.md §11). Anything else
        // in the folder waits for an explicit tap in Settings; it is never
        // auto-loaded. A scan failure never breaks init: fall back to legacy.
        val shared = refreshSharedStoreQuietly()
        if (shared != null) {
            engine.loadSharedModel(shared, minOf(tier.contextTokens, 2048),
                minOf(tier.cpuThreads, 2)).getOrThrow()
        } else {
            val installed = models?.installed()
            engine.loadModel(installed?.file?.absolutePath.orEmpty(),
                minOf(tier.contextTokens, 2048), minOf(tier.cpuThreads, 2)).getOrThrow()
        }
        engine.updatePersonaPrefix(persona.prefix()).getOrThrow()
        val active = memoir.sessions().firstOrNull { it.status == SessionStatus.RECORDING }
        _state.value = _state.value.copy(loading = false, activeSessionId = active?.id,
            preset = active?.preset ?: GrillingPreset.SENSORY,
            proseLexicon = lexical.proseLexicon(), proustPrompts = lexical.proustPrompts())
    }

    suspend fun importModel(open: () -> InputStream?) = operation(refreshVault = false) {
        check(machine.state.value == OrbState.IDLE) { "Finish the current turn before importing a model" }
        val manager = models ?: error("Private model storage is unavailable")
        // m-09: the free-space pre-flight runs BEFORE the SAF stream is opened,
        // so a full disk is reported before the copy starts instead of dying
        // mid-copy with a raw disk-full IOException. import() re-checks inside.
        manager.requireFreeSpace()
        val installed = (open() ?: error("Cannot open the selected GGUF file")).use { manager.import(it) }
        val tier = HardwareGate.resolveTier(conditions.capabilities())
        engine.loadModel(installed.file.absolutePath, minOf(tier.contextTokens, 2048),
            minOf(tier.cpuThreads, 2)).getOrThrow()
        val status = engine.status.value
        check(status.modelLoaded) { status.fallbackReason ?: "The imported model could not be loaded" }
        engine.updatePersonaPrefix(persona.prefix()).getOrThrow()
        _state.value = _state.value.copy(reply = "Imported ${installed.spec.displayName}. " +
            "The model is verified in private storage and the persona prefix was re-encoded without app restart.")
    }

    fun cancelInference() { engine.cancelInference() }

    // -- Shared GGUF store (SPEC.md §2, §9–§10) --------------------------------

    /**
     * Adopt the user-picked SAF tree: persist the grant, create or adopt
     * `.Sovereign_GGUFs` inside it, then scan. Never creates a second folder
     * when another Sovereign app already made one there. A pick of the
     * folder itself is the legacy root folder (PR #40 window) — it is
     * stored so the app can migrate from it, never adopted as the live
     * folder. Only an unresolvable pick is refused.
     */
    suspend fun adoptSharedFolder(treeUri: Uri) = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        when (store.classifyPickedTree(treeUri)) {
            SharedGgufStore.PickedTreeKind.UNSUPPORTED ->
                error("That folder can't be used — pick Documents, or the .Sovereign_GGUFs folder itself.")
            SharedGgufStore.PickedTreeKind.LEGACY_ROOT -> {
                store.persistGrant(treeUri)
                refreshSharedStoreLocked()
                _state.value = _state.value.copy(reply = "That's the old shared folder " +
                    "(/storage/emulated/0/.Sovereign_GGUFs). Pick Documents as the shared folder, " +
                    "then move your models over — nothing is lost.")
            }
            SharedGgufStore.PickedTreeKind.CANONICAL_PARENT -> {
                store.persistGrant(treeUri)
                store.adoptOrCreateFolder() ?: error("Cannot create the shared model folder")
                refreshSharedStoreLocked()
                _state.value = _state.value.copy(reply = "Shared model folder ready: " +
                    (store.folderLabel() ?: ".Sovereign_GGUFs"))
            }
        }
    }

    /** The picker input for the shared-folder setup flow (D9): the canonical folder URI when the folder exists, else the Documents parent URI. Null when the store is unavailable. */
    fun sharedFolderInitialUri(): Uri? = sharedModels?.initialPickerUri()

    /** Re-scan the shared folder (D12: rebuild the index from the folder scan + suggestion). */
    suspend fun rescanSharedStore() = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        if (store.hasGrant()) store.rebuildIndex()
        refreshSharedStoreLocked()
    }

    /**
     * Delete a shared model (D13). A live lease blocks the delete with a
     * prompt naming the file and the leasing app; the only copy of a catalog
     * entry prompts for explicit confirmation; otherwise the file is deleted
     * at once. The prompt lives in [StudioState.sharedStore] until confirmed
     * or dismissed.
     */
    suspend fun requestDeleteSharedModel(fileName: String) = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        when (val outcome = store.deleteModel(fileName)) {
            SharedGgufStore.DeleteOutcome.Deleted -> {
                refreshSharedStoreLocked()
                _state.value = _state.value.copy(
                    sharedStore = _state.value.sharedStore.copy(deletePrompt = null),
                    reply = "Deleted $fileName from the shared folder.")
            }
            is SharedGgufStore.DeleteOutcome.BlockedByLease -> {
                _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(
                    deletePrompt = SharedDeletePrompt(fileName, outcome.leasingPackages, onlyCopy = false)))
            }
            SharedGgufStore.DeleteOutcome.NeedsOnlyCopyConfirmation -> {
                _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(
                    deletePrompt = SharedDeletePrompt(fileName, emptyList(), onlyCopy = true)))
            }
        }
    }

    /** Confirm the pending only-copy delete (the prompt stays up if a lease has appeared since). */
    suspend fun confirmDeleteSharedModel() = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        val prompt = _state.value.sharedStore.deletePrompt ?: error("No delete to confirm")
        when (val outcome = store.deleteModel(prompt.fileName, confirmed = true)) {
            SharedGgufStore.DeleteOutcome.Deleted -> {
                refreshSharedStoreLocked()
                _state.value = _state.value.copy(
                    sharedStore = _state.value.sharedStore.copy(deletePrompt = null),
                    reply = "Deleted ${prompt.fileName} from the shared folder.")
            }
            is SharedGgufStore.DeleteOutcome.BlockedByLease -> {
                _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(
                    deletePrompt = prompt.copy(leasingPackages = outcome.leasingPackages, onlyCopy = false)))
            }
            SharedGgufStore.DeleteOutcome.NeedsOnlyCopyConfirmation -> {
                // Still needs confirmation (a lease appeared and was released
                // between prompts, or the file changed): keep the prompt up.
            }
        }
    }

    /** Dismiss the pending delete prompt without deleting anything. */
    suspend fun dismissDeletePrompt() = operation(refreshVault = false) {
        _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(deletePrompt = null))
    }

    /** Load a scanned shared model via its fd path (user tap — explicit confirmation). */
    suspend fun loadSharedModel(model: ScannedModel) = operation(refreshVault = false) {
        check(machine.state.value == OrbState.IDLE) { "Finish the current turn before switching models" }
        val tier = HardwareGate.resolveTier(conditions.capabilities())
        engine.loadSharedModel(model, minOf(tier.contextTokens, 2048),
            minOf(tier.cpuThreads, 2)).getOrThrow()
        val status = engine.status.value
        check(status.modelLoaded) { status.fallbackReason ?: "The shared model could not be loaded" }
        engine.updatePersonaPrefix(persona.prefix()).getOrThrow()
        _state.value = _state.value.copy(reply = "Loaded ${model.displayName} from the shared folder. " +
            "No copy was made into private storage.")
    }

    /**
     * Download an approved catalog model into the shared folder (verified
     * hash + index entry; a tampered download is rejected and leaves no file).
     * Refuses outright when the shared folder is not set up — never silently
     * downloads into private storage (SPEC.md §10). The D6 free-space gate
     * runs inside the downloader before any byte is written: below 2× the
     * model size the download is blocked with a message naming the space
     * needed and available. Never auto-downloads — the caller is a Download
     * button tap (D14).
     */
    suspend fun downloadSharedModel(spec: ApprovedModel = ModelCatalog.default) = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        val cache = sharedCacheDir ?: error("Shared download cache is unavailable")
        check(store.hasGrant()) {
            "Pick the shared model folder first — downloads never go to private storage"
        }
        val downloader = SharedGgufDownloader(cache, store)
        _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(downloadProgress = 0f))
        try {
            val installed = downloader.download(spec) { received, total ->
                if (total > 0) {
                    _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(
                        downloadProgress = received.toFloat() / total.toFloat()))
                }
            }
            refreshSharedStoreLocked()
            _state.value = _state.value.copy(
                sharedStore = _state.value.sharedStore.copy(downloadProgress = null),
                reply = "Downloaded ${installed.displayName} into the shared folder, SHA-256 verified.")
        } catch (failure: Exception) {
            _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(downloadProgress = null))
            throw failure
        }
    }

    /** Move one legacy private-dir model into the shared folder (copy + verify + delete). */
    suspend fun migrateLegacyModel(fileName: String) = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        check(store.hasGrant()) { "Pick the shared model folder first" }
        val file = store.legacyModels().firstOrNull { it.name == fileName }
            ?: error("Legacy model is no longer present: $fileName")
        val moved = store.migrateLegacy(file)
        refreshSharedStoreLocked()
        _state.value = _state.value.copy(reply = if (moved != null) {
            "Moved ${moved.displayName} to the shared folder. The private copy was deleted."
        } else {
            "$fileName was already moved."
        })
    }

    /** Move every migration candidate (one prompt per model in the UI; this is the "Move all" leg). */
    suspend fun migrateAllLegacy() = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        check(store.hasGrant()) { "Pick the shared model folder first" }
        var moved = 0
        store.legacyModels().forEach { file ->
            if (store.migrateLegacy(file) != null) moved++
        }
        refreshSharedStoreLocked()
        _state.value = _state.value.copy(reply = "Moved $moved legacy model(s) to the shared folder.")
    }

    /**
     * Move the legacy root shared folder's models
     * (`/storage/emulated/0/.Sovereign_GGUFs`, PR #40 window) back into the
     * canonical Documents folder (copy + SHA-256 verify + delete, once).
     * Files that could not be moved stay in the old folder and are named in
     * the reply — nothing is lost silently.
     */
    suspend fun migrateLegacySharedFolder() = operation(refreshVault = false) {
        val store = sharedModels ?: error("Shared model store is unavailable")
        check(store.hasGrant()) { "Pick the shared model folder first" }
        val result = store.migrateLegacySharedFolder()
        refreshSharedStoreLocked()
        _state.value = _state.value.copy(reply = when {
            result.failed.isEmpty() ->
                "Moved ${result.moved.size} model(s) from /storage/emulated/0/.Sovereign_GGUFs " +
                    "to the shared folder. The old copies were deleted."
            result.moved.isEmpty() ->
                "Could not move the old models (${result.failed.joinToString()}). " +
                    "They are still in /storage/emulated/0/.Sovereign_GGUFs."
            else ->
                "Moved ${result.moved.size} model(s); ${result.failed.size} could not be moved " +
                    "(${result.failed.joinToString()}) and are still in /storage/emulated/0/.Sovereign_GGUFs."
        })
    }

    /**
     * Refresh the shared-store UI state and return the auto-load candidate for
     * [initialize]: a verified model whose hash is catalog-known or was loaded
     * by this app before. Never throws — callers fall back to the legacy path.
     */
    private fun refreshSharedStoreQuietly(): ScannedModel? {
        val store = sharedModels ?: return null
        return try {
            val ui = buildSharedStoreUi(store)
            _state.value = _state.value.copy(sharedStore = ui)
            val catalogShas = ModelCatalog.approved.map { it.sha256 }.toSet()
            ui.models.firstOrNull {
                it.verified && !it.unrecognized &&
                    (it.sha256 in catalogShas || store.wasLoadedBefore(it.sha256))
            }
        } catch (failure: Exception) {
            _state.value = _state.value.copy(sharedStore = _state.value.sharedStore.copy(
                setup = store.hasGrant(), grantLost = store.grantLost(),
                lastScanError = failure.message))
            null
        }
    }

    private fun refreshSharedStoreLocked() {
        val store = sharedModels ?: return
        _state.value = _state.value.copy(sharedStore = buildSharedStoreUi(store))
    }

    private fun buildSharedStoreUi(store: SharedGgufStore): SharedStoreUiState {
        if (!store.hasGrant()) {
            // D11: the stored URI may be gone (app data cleared) while the
            // system grant survives — recover it instead of re-prompting.
            store.tryRecoverGrant()
        }
        if (!store.hasGrant()) {
            return SharedStoreUiState(setup = false, grantLost = store.grantLost(),
                migrationCandidates = store.legacyModels().map { it.name },
                legacySharedFolderLabel = store.legacySharedFolderLabel(),
                legacyMoveAvailable = store.legacyMoveAvailable(),
                deletePrompt = _state.value.sharedStore.deletePrompt)
        }
        val folder = store.adoptOrCreateFolder()
        if (folder == null) {
            // The stored grant is the legacy root folder itself: no canonical
            // folder is set up yet. The legacy card prompts the Documents pick.
            return SharedStoreUiState(setup = false, grantLost = false,
                migrationCandidates = store.legacyModels().map { it.name },
                legacySharedFolderLabel = store.legacySharedFolderLabel(),
                legacyMoveAvailable = false,
                deletePrompt = _state.value.sharedStore.deletePrompt)
        }
        val scan = runCatching { store.scan() }.getOrElse { error ->
            return SharedStoreUiState(setup = true, folderLabel = store.folderLabel().orEmpty(),
                grantLost = false, lastScanError = error.message,
                migrationCandidates = store.legacyModels().map { it.name },
                legacySharedFolderLabel = store.legacySharedFolderLabel(),
                legacyMoveAvailable = store.legacyMoveAvailable(),
                deletePrompt = _state.value.sharedStore.deletePrompt)
        }
        val capabilities = conditions.capabilities()
        val catalogCandidates = ModelCatalog.approved.map { ScannedModel.fromCatalog(it) }
        val suggestionResult = ModelSuggester.suggest(
            present = scan.models,
            catalog = catalogCandidates,
            capabilities = capabilities,
            cpuCores = Runtime.getRuntime().availableProcessors()
        )
        val suggestion = (suggestionResult as? SuggestionResult.Suggest)?.suggestion
        val suggestionNote = when (suggestionResult) {
            is SuggestionResult.Suggest -> suggestionResult.suggestion.reason
            is SuggestionResult.None -> suggestionResult.reason
        }
        // D14: catalog models missing from the shared folder (absent, or
        // present with a wrong size/hash), with fit info and the
        // recommendation highlighted when the recommended model is missing.
        // A list only — nothing here starts a download.
        val missing = toMissingUi(
            findMissingModels(ModelCatalog.approved, scan.models),
            suggestion?.model?.fileName,
            capabilities
        )
        val sharedHashes = scan.models.map { it.sha256 }.toSet()
        val movedHashes = store.legacyModels()
            .mapNotNull { runCatching { it.inputStream().use { stream -> sha256Stream(stream) } }.getOrNull() }
            .filter { store.isMigrated(it) }.toSet()
        val candidates = GgufMigration.plan(
            legacyFiles = store.legacyModels(),
            sharedHashes = sharedHashes,
            movedHashes = movedHashes
        )
        return SharedStoreUiState(
            setup = folder != null,
            folderLabel = store.folderLabel().orEmpty(),
            models = scan.models,
            unrecognized = scan.unrecognized,
            suggestion = suggestion,
            suggestionNote = suggestionNote,
            missing = missing,
            migrationCandidates = candidates.map { it.file.name },
            grantLost = false,
            legacySharedFolderLabel = store.legacySharedFolderLabel(),
            legacyMoveAvailable = store.legacyMoveAvailable(),
            deletePrompt = _state.value.sharedStore.deletePrompt
        )
    }

    suspend fun unloadEngine() = operation(refreshVault = false) { engine.unload() }

    suspend fun choosePreset(preset: GrillingPreset) = operation {
        check(_state.value.activeSessionId == null) { "End the active session before changing its preset" }
        _state.value = _state.value.copy(preset = preset)
    }

    suspend fun newSession(title: String) = operation {
        require(title.isNotBlank()) { "Give the session a title" }
        check(machine.state.value == OrbState.IDLE) { "Finish the current turn first" }
        _state.value.activeSessionId?.let { memoir.finishSession(it) }
        val id = memoir.createSession(title, _state.value.preset)
        _state.value = _state.value.copy(activeSessionId = id, reply = "")
    }

    /**
     * BR-10: ending the session while a recovered clip is waiting would
     * orphan it — no later scan looks at non-active sessions, and the
     * next launch's sweep would offer it again, but the session it
     * belongs to would already be finished. Block (do not carry): the
     * caller supplies whether a clip is pending — the studio itself
     * cannot see the orb controller's queue — and the session stays
     * active so the transcript can be saved or the clip discarded first.
     */
    suspend fun endSession(pendingClipPresent: Boolean = false) = operation {
        check(machine.state.value == OrbState.IDLE)
        check(!pendingClipPresent) {
            "A recovered clip is waiting — save or discard its transcript before ending the session"
        }
        _state.value.activeSessionId?.let { memoir.finishSession(it) }
        _state.value = _state.value.copy(activeSessionId = null)
    }

    @VisibleForTesting
    suspend fun beginListening() = operation { transition(OrbState.LISTENING) }

    suspend fun ensureRecordingSession() = operation {
        if (_state.value.activeSessionId == null) {
            val id = memoir.createSession("Untitled memory", _state.value.preset)
            _state.value = _state.value.copy(activeSessionId = id)
        }
    }

    suspend fun submit(text: String, clip: AudioClip? = null, voiceManaged: Boolean = false) = operation {
        require(text.isNotBlank()) { "Type or dictate a memory first" }
        check(text.length <= 16_384) { "Please split this memory into shorter turns" }
        check(machine.state.value in setOf(OrbState.IDLE, OrbState.LISTENING)) { "The orb is finishing another turn" }
        // F-04 (audit): a recovered clip may belong to a session that is no
        // longer active. Re-link it instead of forcing the user to discard:
        // a still-open recording session is re-activated; a finished or
        // missing one gets a recovery session so the transcript is saved.
        if (clip != null && clip.sessionId != _state.value.activeSessionId) {
            val existing = memoir.sessions().firstOrNull { it.id == clip.sessionId }
            val target = if (existing != null && existing.status == SessionStatus.RECORDING) existing.id
            else memoir.createSession("Recovered audio", _state.value.preset)
            _state.value = _state.value.copy(activeSessionId = target)
        }
        val sessionId = _state.value.activeSessionId ?: memoir.createSession(
            "Untitled memory", _state.value.preset
        ).also { _state.value = _state.value.copy(activeSessionId = it) }
        val effectiveClip = when {
            clip == null -> null
            clip.sessionId == sessionId -> clip
            else -> clip.copy(sessionId = sessionId)
        }
        if (!voiceManaged) {
            if (machine.state.value == OrbState.IDLE) transition(OrbState.LISTENING)
            transition(OrbState.EVALUATING)
        }
        val utteranceId = memoir.appendUtterance(sessionId, text, audioPath = effectiveClip?.audioPath,
            startMs = effectiveClip?.startMs ?: 0, endMs = effectiveClip?.endMs ?: 0,
            confidence = if (effectiveClip == null) Confidence.VERIFIED else Confidence.FUZZY)
        val conflicts = memoir.recordKnownMentions(utteranceId, text)
        val retrieved = memoir.searchUtterances(text, utteranceId)
        val recallOldestFirst = retrieved.sortedWith(compareBy<Utterance> { it.createdAt }.thenBy { it.id })
            .map { it.verbatimText }
        val crutches = lexical.scanCrutches(text)
        val action = try {
            engine.evaluateTurn(InterviewTurnContext(
                sessionId, text, recallOldestFirst, crutches.filter { it.category == "VAGUE_ANCHOR" }.map { it.phrase },
                emptyList(), conflicts, utteranceId, _state.value.preset
            )).getOrThrow()
        } catch (failure: Exception) {
            // F-03 (audit): the turn did not complete, so its utterance row
            // must not stay behind: a retry would insert a duplicate row for
            // the same clip, and discarding the clip would delete audio the
            // row still references. Only the row is removed; the audio file
            // is never touched here.
            runCatching { memoir.deleteUtterance(utteranceId) }
            throw failure
        }
        val reply = action.spokenTextOrNull()
        if (reply != null) {
            if (!voiceManaged) transition(OrbState.SPEAKING)
            memoir.appendUtterance(sessionId, reply, Speaker.ORB)
        }
        if (action is InterviewerAction.Probe || action is InterviewerAction.FlagContradiction) {
            if (memoir.openLoops().none { it.question == reply })
                memoir.createOpenLoop(reply!!, if (action is InterviewerAction.FlagContradiction) "timeline" else "recall")
        }
        if (action is InterviewerAction.LogMetadata) {
            action.entities.filter { text.contains(it.realName, ignoreCase = true) }.forEach { extracted ->
                val type = when (extracted.type) {
                    "PERSON" -> EntityType.PERSON
                    "PLACE" -> EntityType.PLACE
                    else -> EntityType.EVENT
                }
                val existing = memoir.entities().firstOrNull { it.type == type && it.realName == extracted.realName }
                memoir.upsertEntity(type, extracted.realName, existing?.pseudonym ?: extracted.realName,
                    existing?.relationship.orEmpty(), existing?.notesMd.orEmpty())
            }
            action.newOpenLoop?.takeIf { it.isNotBlank() }?.let { loop ->
                if (memoir.openLoops().none { it.question == loop }) memoir.createOpenLoop(loop, "metadata")
            }
        }
        _state.value = _state.value.copy(reply = reply ?: "Keep going. Your words are saved.",
            actionJson = action.toJson().toString(), crutches = crutches)
        if (!voiceManaged && reply == null) {
            transition(OrbState.LISTENING)
            machine.cancel()
        } else if (!voiceManaged) transition(OrbState.IDLE)
    }

    suspend fun chooseEchoMode(mode: EchoMode) = operation { _state.value = _state.value.copy(echoMode = mode) }

    suspend fun echo() = operation {
        val sessionId = _state.value.activeSessionId ?: _state.value.vault.sessions.firstOrNull()?.id
            ?: error("There is no session to read back yet")
        val sources = memoir.utterances(sessionId).filter { it.speaker == Speaker.USER }
        val mode = _state.value.echoMode
        val text = if (mode == EchoMode.RAW) sources.joinToString("\n") { it.verbatimText }
        else memoir.scenes().firstOrNull { scene -> scene.sourceUtteranceIds.any { id -> sources.any { it.id == id } } }
            ?.polishedMd ?: error("Distill this session before previewing POLISHED readback")
        require(text.isNotBlank()) { "No user turns have been captured yet" }
        check(machine.state.value == OrbState.IDLE)
        transition(OrbState.LISTENING)
        transition(OrbState.EVALUATING)
        transition(OrbState.SPEAKING)
        _state.value = _state.value.copy(reply = text,
            actionJson = echoChunks(text, mode).joinToString("\n") { it.toJson().toString() })
        transition(OrbState.IDLE)
    }

    suspend fun distill() = operation {
        val sessionId = _state.value.activeSessionId ?: memoir.sessions().firstOrNull {
            it.status == SessionStatus.TRANSCRIBED
        }?.id ?: error("Capture a session before distilling")
        check(machine.state.value == OrbState.IDLE)
        val sources = memoir.utterances(sessionId).filter { it.speaker == Speaker.USER }
        require(sources.isNotEmpty()) { "This session does not contain any memories yet" }
        transition(OrbState.LISTENING)
        transition(OrbState.EVALUATING)
        transition(OrbState.SPEAKING)
        transition(OrbState.DISTILL)
        val draft = engine.distillScene(sources.map { it.verbatimText }).getOrThrow()
        memoir.saveDistillation(sessionId, draft.suggestedTitle, draft.polishedMarkdown)
        val route = if (engine.status.value.lastTurnEngine == EngineKind.LLAMA_CPP)
            "Native title & open-loop extraction + deterministic voice-preserving prose" else "Deterministic distillation"
        _state.value = _state.value.copy(activeSessionId = null,
            reply = "Saved a source-linked scene with $route. Your original wording is unchanged; edit the scene in Vault.")
        transition(OrbState.IDLE)
    }

    suspend fun editPersona(kind: PersonaFile, text: String) = operation(refreshVault = false) { persona.edit(kind, text) }
    suspend fun discardPersona() = operation(refreshVault = false) { persona.discard() }
    suspend fun applyPersona() = operation(refreshVault = false) {
        check(machine.state.value == OrbState.IDLE) { "Finish the current turn before applying persona edits" }
        engine.updatePersonaPrefix(persona.apply()).getOrThrow()
    }

    suspend fun addEntity(type: EntityType, realName: String, pseudonym: String) = operation {
        val existing = memoir.entities().firstOrNull { it.type == type && it.realName == realName.trim() }
        memoir.upsertEntity(type, realName, pseudonym, existing?.relationship.orEmpty(), existing?.notesMd.orEmpty())
    }

    suspend fun updateEntity(entity: Entity) = operation { memoir.updateEntity(entity) }

    suspend fun createChapter(title: String, eraLabel: String, summaryMd: String) = operation {
        memoir.createChapter(title, eraLabel, summaryMd)
    }

    suspend fun updateChapter(chapter: Chapter) = operation { memoir.updateChapter(chapter) }
    suspend fun moveChapter(id: Long, offset: Int) = operation { memoir.moveChapter(id, offset) }

    suspend fun createScene(title: String, markdown: String, sources: List<Long>, chapterId: Long?,
                            yearStart: Int?, yearEnd: Int?) = operation {
        memoir.createScene(title, markdown, sources, chapterId, yearStart, yearEnd)
    }

    suspend fun saveScene(scene: Scene) = operation { memoir.updateScene(scene) }

    suspend fun editScene(id: Long, title: String, markdown: String) = operation {
        memoir.updateScene(memoir.scenes().single { it.id == id }.copy(title = title, polishedMd = markdown))
    }

    // P12 (R-20): the live export path. Renders chapter-by-chapter straight
    // into the staging file — the whole document never exists as one String —
    // then delivers the verified staging file the same way. Output bytes are
    // identical to MemoirExporter.export for the same input (pinned by
    // streamingExportMatchesStringExportByteForByte). The old String path
    // (writeExport) was removed with this wiring: it held the full String +
    // full byte[] in RAM alongside the staging file, and no caller may
    // reintroduce it — there is now exactly one export entry point.
    // Trade-off, recorded honestly: the String path SHA-256-verified the
    // staging file against the in-RAM bytes; that check cannot exist on a
    // streaming path (it would need the bytes in RAM). The staging file is
    // still fsync'd and verified non-empty with a trailing newline before
    // delivery (stageExport), and a write failure during render throws
    // before the sink is ever opened.
    suspend fun writeExportStreaming(request: MemoirExportRequest, cacheDir: File, write: (File) -> Unit) =
        operation(refreshVault = false) {
            val staging = stageExport(cacheDir) { out ->
                val writer = OutputStreamWriter(out, Charsets.UTF_8)
                val trimming = TrailingNewlineTrimmingAppendable(writer)
                MemoirExporter.exportTo(trimming, memoir.snapshot(), request)
                trimming.finish()
                writer.flush()
            }
            try {
                deliverStaged(staging, write)
            } finally {
                staging.delete()
            }
            _state.value = _state.value.copy(reply = "Exported ${request.title.ifBlank { "the memoir" }} " +
                "with ${request.chapterId?.let { "the selected chapter" } ?: "all chapters"}.")
        }

    // P2 (R-04): render to an app-cache staging file (cacheDir/export-<uuid>.tmp),
    // fsync, and verify it ends with a newline — before the first byte reaches the
    // user URI. SAF offers no cross-provider atomic rename, so the honest guarantee
    // is "verified bytes in a staging file before the first SAF byte, staging file
    // retained for retry" (the handbook's own Pack 2 prescription, and the pattern
    // already used by ModelStorageManager / PersonaStore / MemoirApplication).
    // The staging file is deleted by the caller in a finally block; this helper
    // deletes it itself if staging itself fails.
    private fun stageExport(cacheDir: File, render: (FileOutputStream) -> Unit): File {
        val staging = File(cacheDir, "export-${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(staging).use { out ->
                render(out)
                out.flush()
                out.fd.sync()
            }
            RandomAccessFile(staging, "r").use { staged ->
                require(staged.length() > 0) { "Export produced an empty staging file" }
                staged.seek(staged.length() - 1)
                require(staged.read() == '\n'.code) { "Export staging file does not end with a newline" }
            }
            return staging
        } catch (failure: Exception) {
            staging.delete()
            throw failure
        }
    }

    // P2 (R-06): write-phase failures are distinguished from render-phase failures.
    // A render failure means the user file was never touched; a write failure means
    // it may hold a partial export, so the message says so and no success reply is set.
    // Cancellation is never reworded or swallowed.
    private fun deliverStaged(staging: File, write: (File) -> Unit) {
        try {
            write(staging)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: IOException) {
            throw ExportWriteException(
                "Export did not complete — the file may be incomplete. Please export again.", failure)
        }
    }

    // m-18 contract: deleting a chapter never deletes its scenes — the
    // schema's ON DELETE SET NULL unparents them and they survive with a
    // null chapterId.
    suspend fun deleteChapter(id: Long) = operation { memoir.deleteChapter(id) }
    suspend fun deleteScene(id: Long) = operation { memoir.deleteScene(id) }
    suspend fun deleteEntity(id: Long) = operation { memoir.deleteEntity(id) }
    suspend fun deleteOpenLoop(id: Long) = operation { memoir.deleteOpenLoop(id) }

    // M-04: utterance/session deletion. The DB row goes first, then each
    // returned audio file is unlinked only when it is confined to the vault
    // audio dir (AudioVaultPolicy) — a stored path outside the vault is
    // never unlinked. An unlink failure after the row is gone is surfaced
    // as a studio error rather than swallowed: the recording is deleted,
    // the file may still be on the device, and the user is told so.
    suspend fun deleteUtterance(id: Long) = operation {
        deleteVaultAudioFiles(listOfNotNull(memoir.deleteUtterance(id)))
    }

    suspend fun deleteSession(id: Long) = operation {
        deleteVaultAudioFiles(memoir.deleteSession(id))
        if (_state.value.activeSessionId == id) _state.value = _state.value.copy(activeSessionId = null)
    }

    // The refusal-guarded variant of deleteSession: only an empty session
    // goes through here. Kept (rather than removed as dead API) because
    // deleteEmptySession refuses non-empty sessions instead of erasing
    // voice — the Studio operation is what wires the DB method to the UI.
    suspend fun deleteEmptySession(id: Long) = operation {
        memoir.deleteEmptySession(id)
        if (_state.value.activeSessionId == id) _state.value = _state.value.copy(activeSessionId = null)
    }

    private fun deleteVaultAudioFiles(paths: List<String>) {
        val unlinked = mutableListOf<String>()
        for (path in paths) {
            val dir = audioVaultDir
            // No vault dir configured (only in tests that never pass one):
            // the file cannot be confinement-checked, so it is never
            // unlinked — and the failure is surfaced, not swallowed.
            if (dir == null) {
                unlinked += path
                continue
            }
            if (!AudioVaultPolicy.isVaultClip(dir, path)) continue
            val file = File(path).canonicalFile
            if (!file.delete()) unlinked += path
        }
        check(unlinked.isEmpty()) {
            "The recording was deleted, but its audio file could not be removed. The file may still be on this device."
        }
    }

    /**
     * F-03 (audit): discard a pending or recovered clip's audio only when no
     * saved utterance references it. Returns true when the file was deleted;
     * false when it is still linked to a saved memory (or the delete failed,
     * which is surfaced through the studio error).
     */
    suspend fun discardPendingClipAudio(clip: AudioClip): Boolean {
        var deleted = false
        operation {
            val referenced = memoir.utterances().any { it.audioPath == clip.audioPath }
            if (!referenced) {
                deleteVaultAudioFiles(listOf(clip.audioPath))
                deleted = true
            }
        }
        return deleted
    }

    suspend fun renameSession(id: Long, title: String) = operation { memoir.renameSession(id, title) }

    suspend fun searchScenes(text: String) = operation(refreshVault = false) {
        _state.value = _state.value.copy(sceneSearchResults = memoir.searchScenes(text))
    }

    suspend fun searchLexemes(text: String) = operation(refreshVault = false) {
        _state.value = _state.value.copy(lexemeSearchResults = lexical.searchLexemes(text))
    }

    suspend fun resolveLoop(id: Long, utteranceId: Long) = operation { memoir.resolveOpenLoop(id, utteranceId) }
    suspend fun reportError(message: String) = operation { error(message) }
    suspend fun clearError() { mutex.withLock { _state.value = _state.value.copy(error = null) } }

    private suspend fun operation(refreshVault: Boolean = true, block: suspend () -> Unit) {
        mutex.withLock {
            try {
                check(!closed) { "The studio is closed" }
                _state.value = _state.value.copy(error = null)
                block()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                machine.cancel()
                throw cancelled
            } catch (failure: Exception) {
                machine.cancel()
                _state.value = _state.value.copy(loading = false, error = failure.message ?: "The operation failed")
            } finally {
                val refreshed = if (refreshVault) runCatching { memoir.snapshot() } else Result.success(_state.value.vault)
                _state.value = _state.value.copy(orb = machine.state.value,
                    vault = refreshed.getOrDefault(_state.value.vault),
                    error = _state.value.error ?: refreshed.exceptionOrNull()?.let { "Cannot refresh the private vault: ${it.message}" },
                    personaDrafts = persona.drafts.value, personaDirty = persona.hasPendingChanges,
                    prefixHash = persona.prefix().sha256Hash, engine = engine.status.value)
            }
        }
    }

    private fun transition(next: OrbState) {
        machine.transition(next)
        _state.value = _state.value.copy(orb = next)
    }
}
