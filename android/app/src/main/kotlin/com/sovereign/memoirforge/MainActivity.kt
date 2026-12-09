// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereign.memoirforge.data.BackupRestoreManager
import com.sovereign.memoirforge.data.MemoirExportRequest
import com.sovereign.memoirforge.ui.*
import com.sovereign.memoirforge.voice.OrbState
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private lateinit var model: MemoirViewModel
    private val destination = MutableStateFlow("Orb")

    override fun onCreate(savedInstanceState: Bundle?) {
        // Layer 2 — SplashScreen API, called before super.onCreate() as
        // documented. Kept on screen while the vault loads, bounded by
        // SplashPolicy.MAX_KEEP_MS; the in-app loading screen takes over
        // after that (startup model load can take seconds).
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        val splashStartedAt = SystemClock.uptimeMillis()
        model = ViewModelProvider(this)[MemoirViewModel::class.java]
        splashScreen.setKeepOnScreenCondition {
            SplashPolicy.shouldKeepSplash(
                model.state.value.loading,
                SystemClock.uptimeMillis() - splashStartedAt
            )
        }
        val savedPage = savedInstanceState?.getString("page")?.let { if (it == "Persona") "Settings" else it }
        destination.value = DeepLinkDestination.fromUri(intent.dataString) ?: savedPage ?: "Orb"
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFE2B466), secondary = Color(0xFFF29E38),
                background = Color(0xFF121318), surface = Color(0xFF1B1917)
            )) {
                val state by model.state.collectAsStateWithLifecycle()
                val voice by model.voice.collectAsStateWithLifecycle()
                val playing by model.playingPath.collectAsStateWithLifecycle()
                val page by destination.collectAsStateWithLifecycle()
                val sessionFailed by model.sessionFailed.collectAsStateWithLifecycle()
                val notice by model.notice.collectAsStateWithLifecycle()
                var draft by rememberSaveable { mutableStateOf("") }
                var requestedHandsFree by remember { mutableStateOf(false) }
                var hasPendingExport by rememberSaveable { mutableStateOf(false) }
                var pendingExportTitle by rememberSaveable { mutableStateOf("") }
                var pendingChapterId by rememberSaveable { mutableLongStateOf(-1L) }
                var pendingUsePseudonyms by rememberSaveable { mutableStateOf(false) }
                var pendingIncludeAppendix by rememberSaveable { mutableStateOf(false) }
                var pendingIncludeMetadata by rememberSaveable { mutableStateOf(true) }
                var pendingIncludeOpenLoops by rememberSaveable { mutableStateOf(false) }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    if (it) model.startVoice(requestedHandsFree)
                    else model.run { reportError("Microphone permission denied. Text input remains available.") }
                }
                val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) model.importModel(uri)
                    else model.run { reportError("No GGUF file was selected.") }
                }
                val sharedFolderPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) model.adoptSharedFolder(uri)
                    else model.run { reportError("No shared model folder was selected.") }
                }
                // NEW-01: binary backup entry points. The export picker
                // creates the plaintext ZIP the manager writes (Database
                // Only — the memoir database, no audio; BR-07's media scope
                // is a separate decision). The restore picker opens a
                // previously exported backup; restore itself is confirmed
                // in Settings before this launches.
                val backupExportPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument(BackupRestoreManager.EXPORT_MIME_TYPE)
                ) { uri ->
                    if (uri != null) model.exportBackup(uri)
                    else model.run { reportError("No backup file was selected.") }
                }
                val backupRestorePicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) model.restoreBackup(uri)
                    else model.run { reportError("No backup file was selected.") }
                }
                val exportPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/markdown")
                ) { uri ->
                    val request = if (hasPendingExport) MemoirExportRequest(
                        pendingExportTitle,
                        pendingChapterId.takeIf { it >= 0 },
                        pendingUsePseudonyms,
                        pendingIncludeAppendix,
                        pendingIncludeMetadata,
                        pendingIncludeOpenLoops
                    ) else null
                    hasPendingExport = false
                    if (uri != null && request != null) model.export(request, uri, newlyCreated = true)
                    else if (uri != null) model.run { reportError("The export request was lost. Please export again.") }
                }
                fun startVoice(handsFree: Boolean = false) {
                    if (state.loading) return
                    requestedHandsFree = handsFree
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        model.startVoice(handsFree)
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                }
                LaunchedEffect(voice.error, voice.pendingClip) {
                    if (voice.error != null && voice.pendingClip != null && draft.isBlank())
                        draft = voice.partialTranscript
                }
                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(model.busyHints) {
                    model.busyHints.collect { snackbarHostState.showSnackbar(it) }
                }
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                    NavigationBar {
                        listOf("Orb", "Vault", "Manuscript", "Settings").forEach { target ->
                            NavigationBarItem(selected = page == target,
                                onClick = { model.pauseAudioForNavigation(); destination.value = target },
                                icon = { Text(when (target) {
                                    "Orb" -> "◉"
                                    "Vault" -> "▤"
                                    "Manuscript" -> "▦"
                                    else -> "◇"
                                }) },
                                label = { Text(target) })
                        }
                    }
                }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
                        Column(Modifier.fillMaxSize()) {
                        notice?.let { message ->
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                                Row(Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(message, Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    TextButton(onClick = { model.dismissNotice() }) { Text("Dismiss") }
                                }
                            }
                        }
                        (voice.error ?: state.error)?.let { error ->
                            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                                Row(Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                                    if (sessionFailed) {
                                        TextButton(onClick = { model.retrySession() }) { Text("Retry") }
                                    }
                                    TextButton(onClick = { model.clearVoiceError(); model.clearError() }) { Text("Dismiss") }
                                }
                            }
                        }
                        when (page) {
                            "Orb" -> OrbScreen(
                                state, voice, draft, model.voiceAvailable,
                                onDraft = { draft = it },
                                onSubmit = {
                                    val submitted = draft
                                    model.submit(submitted) { if (draft == submitted) draft = "" }
                                },
                                onMic = {
                                    if (voice.recording) model.finishTurn()
                                    else if (voice.orb == OrbState.SPEAKING) model.bargeIn()
                                    else startVoice()
                                },
                                onOrbTap = {
                                    when (voice.orb) {
                                        OrbState.SPEAKING -> model.bargeIn()
                                        OrbState.IDLE -> startVoice()
                                        OrbState.LISTENING -> model.finishTurn()
                                        else -> Unit
                                    }
                                },
                                onStop = model::stopAudio,
                                onRetry = model::retryTranscription,
                                onDiscardPendingClip = model::discardPendingClip,
                                onDiscardDamagedClip = model::discardDamagedClip,
                                onPreset = { model.run { choosePreset(it) } },
                                onNewSession = { model.run { newSession(it) } },
                                onEndSession = model::endSession,
                                onDistill = model::distill,
                                onEcho = { model.readback(state.echoMode) },
                                audioCues = model.audioCues
                            )
                            "Vault" -> VaultScreen(state,
                                onEntity = { type, name, pseudo -> model.run { addEntity(type, name, pseudo) } },
                                onScene = { id, title, body -> model.run { editScene(id, title, body) } },
                                onResolve = { loop, utterance -> model.run { resolveLoop(loop, utterance) } },
                                playingPath = playing, onPlay = model::playClip,
                                onRenameSession = { id, title -> model.run { renameSession(id, title) } },
                                onDeleteOpenLoop = { id -> model.run { deleteOpenLoop(id) } },
                                onDeleteUtterance = { id -> model.run { deleteUtterance(id) } },
                                onDeleteSession = { id -> model.run { deleteSession(id) } },
                                onSearchScenes = { query -> model.run { searchScenes(query) } },
                                onSearchLexemes = { query -> model.run { searchLexemes(query) } })
                            "Manuscript" -> ManuscriptScreen(state,
                                playingPath = playing, onPlay = model::playClip,
                                onCreateChapter = { title, era, summary -> model.run { createChapter(title, era, summary) } },
                                onMoveChapter = { id, offset -> model.run { moveChapter(id, offset) } },
                                onUpdateChapter = { chapter -> model.run { updateChapter(chapter) } },
                                onCreateScene = { title, body, sources, chapterId, start, end ->
                                    model.run { createScene(title, body, sources, chapterId, start, end) }
                                },
                                onSaveScene = { scene -> model.run { saveScene(scene) } },
                                onUpdateEntity = { entity -> model.run { updateEntity(entity) } },
                                onGrill = { question ->
                                    draft = question
                                    destination.value = "Orb"
                                },
                                onExport = { request ->
                                    pendingExportTitle = request.title
                                    pendingChapterId = request.chapterId ?: -1L
                                    pendingUsePseudonyms = request.usePseudonyms
                                    pendingIncludeAppendix = request.includeAppendix
                                    pendingIncludeMetadata = request.includeMetadata
                                    pendingIncludeOpenLoops = request.includeOpenLoops
                                    hasPendingExport = true
                                    exportPicker.launch("memoirforge-export.md")
                                },
                                onDeleteChapter = { id -> model.run { deleteChapter(id) } },
                                onDeleteScene = { id -> model.run { deleteScene(id) } },
                                onDeleteEntity = { id -> model.run { deleteEntity(id) } },
                                onDeleteOpenLoop = { id -> model.run { deleteOpenLoop(id) } },
                                onSearchScenes = { query -> model.run { searchScenes(query) } })
                            else -> PersonaSettingsScreen(state, voice, model.voiceAvailable,
                                onHandsFree = { if (it) startVoice(true) else model.handsFree(false) },
                                onEchoMode = { model.run { chooseEchoMode(it) } },
                                onSetupSpeech = model::setupOfflineSpeech,
                                onEdit = { kind, text -> model.run { editPersona(kind, text) } },
                                onApply = { model.run { applyPersona() } },
                                onDiscard = { model.run { discardPersona() } },
                                onImportModel = { modelPicker.launch(arrayOf("application/octet-stream", "*/*")) },
                                onSetupSharedFolder = { sharedFolderPicker.launch(model.sharedFolderInitialUri()) },
                                onRescanSharedFolder = model::rescanSharedStore,
                                onLoadSharedModel = model::loadSharedModel,
                                onOpenModelPage = model::openModelPage,
                                onDeleteSharedModel = model::requestDeleteSharedModel,
                                onConfirmDeleteSharedModel = model::confirmDeleteSharedModel,
                                onDismissDeletePrompt = model::dismissDeletePrompt,
                                onMigrateLegacyModel = model::migrateLegacyModel,
                                onMigrateAllLegacy = model::migrateAllLegacy,
                                onMigrateLegacySharedFolder = model::migrateLegacySharedFolder,
                                onExportBackup = { backupExportPicker.launch(BackupRestoreManager.EXPORT_FILE_NAME) },
                                onRestoreBackup = { backupRestorePicker.launch(BackupRestoreManager.RESTORE_MIME_TYPES.toTypedArray()) })
                        }
                        }
                        // Layer 3 — in-app loading screen, kept mounted over
                        // the content and faded out (SplashPolicy.FADE_OUT_MS)
                        // when loading ends, instead of a hard cut.
                        AnimatedVisibility(
                            visible = state.loading,
                            enter = fadeIn(),
                            exit = fadeOut(tween(SplashPolicy.FADE_OUT_MS)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            SplashLoading(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinkDestination.fromUri(intent.dataString)?.let { target ->
            model.pauseAudioForNavigation()
            destination.value = target
        }
    }

    override fun onStart() { super.onStart(); model.onForeground() }
    override fun onStop() {
        // M-01: a config change (rotation) recreates the activity but the
        // ViewModel — and the voice turn — survive it, so do not tear the
        // turn down; the recording continues across it. Only a real
        // backgrounding stops the orb, and even then the partial clip is
        // kept (VoiceOrbController.onStop finishes it, never deletes it).
        if (!isChangingConfigurations) model.onStop()
        super.onStop()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", destination.value)
        super.onSaveInstanceState(outState)
    }
}

@Composable
private fun SplashLoading(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.bg_loading_transition),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(R.drawable.ic_splash_emblem),
                contentDescription = null,
                modifier = Modifier.size(132.dp)
            )
            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(color = Color(0xFFE2B466))
            Spacer(Modifier.height(12.dp))
            Text("Preparing your vault", color = Color(0xFFF4EDE1), style = MaterialTheme.typography.titleMedium)
        }
    }
}
