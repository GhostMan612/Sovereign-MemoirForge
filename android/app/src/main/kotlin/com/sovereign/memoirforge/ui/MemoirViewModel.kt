// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sovereign.memoirforge.MemoirApplication
import com.sovereign.memoirforge.ai.ApprovedModel
import com.sovereign.memoirforge.ai.ScannedModel
import com.sovereign.memoirforge.core.MemoirStudio
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.MemoirExportRequest
import com.sovereign.memoirforge.voice.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

class MemoirViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(StudioState())
    val state = _state.asStateFlow()
    private val _voice = MutableStateFlow(VoiceOrbState())
    val voice = _voice.asStateFlow()
    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath = _playingPath.asStateFlow()
    private val _audioCues = MutableSharedFlow<OrbAudioCue>(extraBufferCapacity = 4)
    val audioCues = _audioCues.asSharedFlow()
    // m-16: buffer-1 + tryEmit is a deliberate decision, not an accident.
    // The hint text is identical for every busy orb state, so a burst of
    // dropped commands loses no information — the extras are duplicates of
    // the one hint that survives for the collector. A replay buffer would
    // instead re-deliver a stale hint to a late collector.
    private val _busyHints = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val busyHints = _busyHints.asSharedFlow()
    // F-05: a failed vault open ends the session loop, so the error banner's
    // Dismiss cannot be a queued studio command any more. This flag lets the
    // UI show Retry and lets run() refuse instead of queueing forever.
    private val _sessionFailed = MutableStateFlow(false)
    val sessionFailed = _sessionFailed.asStateFlow()
    // F-09: a persistent, dismissible notice (backup/restore outcome, startup
    // recovery). It lives outside StudioState so periodic studio/voice
    // emissions cannot overwrite it seconds after it is shown.
    private val _notice = MutableStateFlow<String?>(null)
    val notice = _notice.asStateFlow()
    private data class Command(val action: suspend MemoirStudio.() -> Unit)
    private val commands = Channel<Command>(Channel.UNLIMITED)
    private var foreground = false
    private var studio: MemoirStudio? = null
    private var controller: VoiceOrbController? = null
    private var player: AudioVaultPlayer? = null
    private var tts: AndroidVoiceTtsEngine? = null
    private var stt: AndroidVoiceSttEngine? = null
    private var sessionJob: Job? = null
    private var rebuildJob: Job? = null
    private var restoreJob: Job? = null
    var voiceAvailable = false
        private set

    init {
        sessionJob = viewModelScope.launch { runSession(this) }
    }

    /**
     * Rebuild path (BR-02): stops the current session (which quiesces and
     * closes the studio through MemoirApplication.closeStudio()), then opens
     * a fresh studio from the files on disk and re-points the controller and
     * turn-store at it. Used after a restore swaps memoir.db. A rebuild
     * already in flight is ignored.
     */
    fun rebuildStudio() {
        if (rebuildJob?.isActive == true) return
        rebuildJob = viewModelScope.launch {
            sessionJob?.cancelAndJoin()
            sessionJob = viewModelScope.launch { runSession(this) }
        }
    }

    // A plain member function, not a CoroutineScope extension: an extension
    // receiver hides the ViewModel's private `application` property from the
    // compiler (compile error on CI). Collectors are launched as children of
    // the passed session scope so a cancelled session ends them.
    private suspend fun runSession(scope: CoroutineScope) {
        // The constructor parameter `application` is only in scope in init
        // blocks, not in member functions; here the application comes from
        // the public getter instead.
        val application = getApplication<Application>()
        try {
            val opened = withContext(Dispatchers.IO) {
                (application as MemoirApplication).openStudio().also { it.initialize() }
            }
            studio = opened
            _sessionFailed.value = false
            // F-07/F-09: surface a startup recovery/rollback notice until the
            // user dismisses it.
            (application as MemoirApplication).startupNotice.value?.let { message ->
                _notice.value = message
                (application as MemoirApplication).startupNotice.value = null
            }
            val playback = AudioVaultPlayer(application)
            player = playback
            val input = AndroidVoiceSttEngine(application, viewModelScope)
            stt = input
            voiceAvailable = input.available
            val output = AndroidVoiceTtsEngine(application)
            tts = output
            val callState = AndroidVoiceCallState(application)
            val voiceController = VoiceOrbController(viewModelScope, AudioVaultRecorder(application), input,
                output, StudioVoiceTurnStore(opened),
                permissionGranted = {
                    ContextCompat.checkSelfPermission(application, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                },
                stopPlayback = playback::stop,
                onset = AndroidVoiceOnsetMonitor(application, viewModelScope),
                callActive = callState::invoke)
            controller = voiceController
            output.onError = voiceController::fail
            // M-01 orphan sweep + BR-10 recovery queue, every launch (not
            // only when a session is active). The sweep runs first: a dead
            // process's unfinalised .m4a (duration reads as 0) can never be
            // re-linked, so it is deleted best-effort instead of accumulating
            // forever. scanPending then recovers every remaining unlinked
            // clip across all sessions into the orb's queue (Retry/Discard)
            // and surfaces anything still damaged instead of silently
            // skipping it.
            val linked = opened.state.value.vault.utterances.mapNotNull { it.audioPath }.toSet()
            withContext(Dispatchers.IO) {
                AudioVaultRecovery.sweepOrphans(application.filesDir, linked)
            }
            val scan = withContext(Dispatchers.IO) {
                AudioVaultRecovery.scanPending(application.filesDir, linked)
            }
            val recoverable = scan.filterIsInstance<PendingClipResult.Recoverable>().map { it.clip }
            val damaged = scan.filterIsInstance<PendingClipResult.Damaged>().map { it.clip }
            if (recoverable.isNotEmpty()) voiceController.restorePendingClips(recoverable)
            if (damaged.isNotEmpty()) voiceController.restoreDamagedClips(damaged)
            if (foreground) voiceController.onForeground()
            scope.launch { voiceController.state.collect { _voice.value = it } }
            scope.launch { voiceController.audioCues.collect { _audioCues.emit(it) } }
            scope.launch { playback.playingPath.collect { _playingPath.value = it } }
            scope.launch {
                combine(opened.state, voiceController.state) { data, audio -> data.copy(orb = audio.orb) }
                    .collect { _state.value = it }
            }
            for (command in commands) {
                val orb = voiceController.state.value.orb
                if (CommandGate.shouldRun(orb)) {
                    withContext(Dispatchers.IO) { command.action.invoke(opened) }
                } else {
                    CommandGate.onBusy(orb)?.let { _busyHints.tryEmit(it) }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            _sessionFailed.value = true
            _state.value = StudioState(loading = false, error = failure.message ?: "Cannot open the private vault")
        } finally {
            // Stop voice first (it owns the recorder), then quiesce the studio.
            // Runs under NonCancellable so a cancelled session still closes
            // cleanly; closeStudio() is a no-op when nothing is open.
            controller?.onStop()
            player?.stop()
            runCatching { tts?.shutdown() }
            runCatching {
                withContext(NonCancellable + Dispatchers.IO) { (application as MemoirApplication).closeStudio() }
            }
            studio = null
            controller = null
            player = null
            tts = null
            stt = null
        }
    }

    fun run(action: suspend MemoirStudio.() -> Unit) {
        if (_sessionFailed.value && sessionJob?.isActive != true) {
            _state.value = _state.value.copy(error = "The vault is not open. Tap Retry or restore a backup.")
            return
        }
        commands.trySend(Command(action))
    }

    /** Dismisses the vault-open error without needing the (exited) session loop. */
    fun clearError() { _state.value = _state.value.copy(error = null) }

    /** F-05: restarts the studio session after a failed vault open. */
    fun retrySession() {
        if (sessionJob?.isActive == true) return
        _state.value = _state.value.copy(loading = true, error = null)
        sessionJob = viewModelScope.launch { runSession(this) }
    }

    /** F-09: dismisses the persistent notice banner. */
    fun dismissNotice() { _notice.value = null }
    fun importModel(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        run { importModel { resolver.openInputStream(uri) } }
    }

    // Shared GGUF store (SPEC.md §10): the folder picker hands the SAF tree
    // URI to the studio; everything else is a studio operation. A lost grant
    // re-prompts through the same picker — nothing here ever downloads
    // privately as a fallback.
    fun adoptSharedFolder(uri: Uri) { run { adoptSharedFolder(uri) } }
    fun rescanSharedStore() { run { rescanSharedStore() } }
    fun loadSharedModel(model: ScannedModel) { run { loadSharedModel(model) } }

    /**
     * Open a catalog model's exact GGUF file URL in the browser. The app
     * holds no INTERNET permission by design; acquisition happens outside
     * the app and the file comes back through the SAF import picker.
     */
    fun openModelPage(url: String) {
        val application = getApplication<Application>()
        try {
            application.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            _notice.value = "No browser is available to open the model page."
        }
    }
    fun migrateLegacyModel(fileName: String) { run { migrateLegacyModel(fileName) } }
    fun migrateAllLegacy() { run { migrateAllLegacy() } }
    fun migrateLegacySharedFolder() { run { migrateLegacySharedFolder() } }
    /** The D9 picker input (canonical folder URI, else the Documents parent); null before the studio opens. */
    fun sharedFolderInitialUri(): Uri? = studio?.sharedFolderInitialUri()
    /** D13: delete a shared model — live lease blocks with a prompt, only-copy confirms, else deletes at once. */
    fun requestDeleteSharedModel(fileName: String) { run { requestDeleteSharedModel(fileName) } }
    fun confirmDeleteSharedModel() { run { confirmDeleteSharedModel() } }
    fun dismissDeletePrompt() { run { dismissDeletePrompt() } }
    // P2 (R-04/R-06): the export is rendered and verified into an app-cache staging
    // file before the SAF stream is even opened, then stream-copied in bounded chunks
    // by ExportWriter (M-09: the SAF copy is an injectable seam, JVM-testable with
    // a fake OutputStream). The two failure kinds stay distinct: failing to open
    // the destination reports "Cannot open the selected export file" (nothing was
    // written), while a failure mid-copy is reworded by the studio as "Export did
    // not complete — the file may be incomplete" and the fresh document is
    // best-effort deleted so no partial file is left behind for the user to trust.
    // That cleanup runs only when newlyCreated — a pre-existing file the user chose
    // to replace is never deleted. The URI always comes from CreateDocument in this
    // app, so callers pass true.
    fun export(request: MemoirExportRequest, uri: Uri, newlyCreated: Boolean = true) {
        val application = getApplication<Application>()
        val resolver = application.contentResolver
        val cacheDir = application.cacheDir
        val writer = ExportWriter(
            openStream = { resolver.openOutputStream(uri) },
            deleteDestination = { DocumentsContract.deleteDocument(resolver, uri) }
        )
        run {
            writeExportStreaming(request, cacheDir) { staged -> writer.copy(staged, newlyCreated) }
        }
    }
    /**
     * Binary backup export (BR-01). Bypasses the orb command gate on purpose:
     * `VACUUM INTO` snapshots a consistent database while the studio stays
     * open, so a busy orb must not drop the user's only off-device copy
     * (BR-18 residual). Entry point (NEW-01): Settings → "Back up now"
     * (MainActivity backupExportPicker, `CreateDocument` with
     * [BackupRestoreManager.EXPORT_MIME_TYPE]).
     */
    fun exportBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val manager = com.sovereign.memoirforge.data.BackupRestoreManager(
                    app.getDatabasePath("memoir.db"), app.cacheDir)
                app.contentResolver.openOutputStream(uri)?.use { stream ->
                    manager.exportTo(stream)
                } ?: error("Cannot open the selected backup file")
                _notice.value =
                    "Backup written. Keep the file somewhere safe — uninstalling deletes the private vault."
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                _notice.value = "Backup failed: ${failure.message ?: "unknown error"}"
            }
        }
    }
    /**
     * Staged restore (BR-15). Cancels the session job first — its `finally`
     * stops voice and closes the studio — so no operation runs under the
     * file swap; the manager then validates, swaps, and reopens, rolling
     * back automatically on failure. The session restarts afterwards either
     * way, on the restored vault or on the untouched live one. A restore
     * already in flight is ignored. Entry point (NEW-01): Settings →
     * "Restore from backup" (MainActivity backupRestorePicker,
     * `OpenDocument`), behind a confirm dialog — restoring replaces the
     * current vault.
     */
    fun restoreBackup(uri: Uri) {
        if (restoreJob?.isActive == true) return
        restoreJob = viewModelScope.launch {
            sessionJob?.cancelAndJoin()
            try {
                withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val application = app as MemoirApplication
                    val manager = com.sovereign.memoirforge.data.BackupRestoreManager(
                        app.getDatabasePath("memoir.db"), app.cacheDir)
                    val hooks = object : com.sovereign.memoirforge.data.RestoreHooks {
                        override suspend fun quiesce() { application.closeStudio() }
                        override suspend fun reopen() { application.openStudio() }
                    }
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        manager.restore(stream, hooks)
                    } ?: error("Cannot open the selected backup file")
                }
                _notice.value = "Backup restored. Your vault is back to the backup's contents."
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                _notice.value = "Restore failed: ${failure.message ?: "unknown error"}"
            } finally {
                sessionJob = viewModelScope.launch { runSession(this) }
            }
        }
    }
    fun cancelInference() { studio?.cancelInference() }
    /**
     * BR-10: ending the session is gated on the pending-clip queue — the
     * studio refuses while a recovered clip waits, so the session stays
     * active until its transcript is saved or the clip is discarded.
     */
    fun endSession() {
        val pending = controller?.state?.value?.pendingClip != null
        run { endSession(pendingClipPresent = pending) }
    }
    fun discardPendingClip() { controller?.discardPendingClip() }
    fun discardDamagedClip(audioPath: String) { controller?.discardDamagedClip(audioPath) }
    fun onForeground() { foreground = true; controller?.onForeground() }
    fun onStop() {
        foreground = false
        studio?.cancelInference()
        controller?.onStop()
        player?.stop()
    }
    fun startVoice(handsFree: Boolean = false) { controller?.start(handsFree) }
    fun finishTurn() { controller?.finishTurn() }
    fun bargeIn() { controller?.bargeIn() }
    fun stopAudio() { studio?.cancelInference(); controller?.stopNow(); player?.stop() }
    /** #8 (M-01): tab/deep-link navigation keeps a partial clip instead of deleting it. */
    fun pauseAudioForNavigation() {
        studio?.cancelInference()
        controller?.pauseForNavigation()
        player?.stop()
    }
    fun handsFree(enabled: Boolean) { controller?.setHandsFree(enabled) }
    fun submit(text: String, onSaved: () -> Unit) { controller?.submitText(text, onSaved) }
    fun readback(mode: EchoMode) { controller?.readback(mode) }
    fun retryTranscription() { controller?.retryTranscription() }
    fun setupOfflineSpeech() {
        val current = controller ?: return
        if (current.state.value.orb == OrbState.IDLE) stt?.prepareOffline(current::notice)
    }
    fun distill() { controller?.distill() }
    fun clearVoiceError() { controller?.clearError() }
    fun playClip(path: String) {
        controller?.stopNow()
        if (_playingPath.value == path) player?.stop()
        else player?.play(path) { controller?.fail(it) }
    }

    override fun onCleared() {
        onStop()
        tts?.shutdown()
        commands.close()
    }
}

internal object CommandGate {
    /**
     * The command-loop gate decision, extracted as a testable function (M-09).
     * The loop in MemoirViewModel.runSession runs a command only when this is
     * true; otherwise it emits busyHint(orb) on _busyHints and performs no
     * write. A Robolectric MemoirViewModel test is still the only way to drive
     * the loop itself on the JVM (AndroidViewModel needs an Application);
     * this pins the decision the loop applies, for every OrbState.
     */
    fun shouldRun(orb: OrbState): Boolean = orb == OrbState.IDLE

    fun busyHint(orb: OrbState): String? =
        if (orb == OrbState.IDLE) null else "Voice Orb is busy — tap Stop to interrupt"

    /** The hint a dropped command surfaces, or null when the orb is IDLE. */
    fun onBusy(orb: OrbState): String? = busyHint(orb)
}
