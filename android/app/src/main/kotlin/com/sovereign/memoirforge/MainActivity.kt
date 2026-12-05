// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereign.memoirforge.ui.*
import com.sovereign.memoirforge.voice.OrbState
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private lateinit var model: MemoirViewModel
    private val destination = MutableStateFlow("Orb")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[MemoirViewModel::class.java]
        destination.value = DeepLinkDestination.fromUri(intent.dataString) ?: savedInstanceState?.getString("page") ?: "Orb"
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFE5B985), secondary = Color(0xFF94C9C3),
                background = Color(0xFF12151C), surface = Color(0xFF1C202A)
            )) {
                val state by model.state.collectAsStateWithLifecycle()
                val voice by model.voice.collectAsStateWithLifecycle()
                val playing by model.playingPath.collectAsStateWithLifecycle()
                val page by destination.collectAsStateWithLifecycle()
                var draft by rememberSaveable { mutableStateOf("") }
                var requestedHandsFree by remember { mutableStateOf(false) }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    if (it) model.startVoice(requestedHandsFree)
                    else model.run { reportError("Microphone permission denied. Text input remains available.") }
                }
                val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) model.importModel(uri)
                    else model.run { reportError("No GGUF file was selected.") }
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
                Scaffold(bottomBar = {
                    NavigationBar {
                        listOf("Orb", "Vault", "Persona").forEach { target ->
                            NavigationBarItem(selected = page == target,
                                onClick = { model.stopAudio(); destination.value = target },
                                icon = { Text(when (target) { "Orb" -> "◉"; "Vault" -> "▤"; else -> "◇" }) },
                                label = { Text(target) })
                        }
                    }
                }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        (voice.error ?: state.error)?.let { error ->
                            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                                Row(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                                    TextButton(onClick = { model.clearVoiceError(); model.run { clearError() } }) { Text("Dismiss") }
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
                                onHandsFree = { if (it) startVoice(true) else model.handsFree(false) },
                                onStop = model::stopAudio,
                                onSetupSpeech = model::setupOfflineSpeech,
                                onRetry = model::retryTranscription,
                                onPreset = { model.run { choosePreset(it) } },
                                onNewSession = { model.run { newSession(it) } },
                                onEndSession = { model.run { endSession() } },
                                onDistill = model::distill,
                                onEchoMode = { model.run { chooseEchoMode(it) } },
                                onEcho = { model.readback(state.echoMode) }
                            )
                            "Vault" -> VaultScreen(state,
                                onEntity = { type, name, pseudo -> model.run { addEntity(type, name, pseudo) } },
                                onScene = { id, title, body -> model.run { editScene(id, title, body) } },
                                onResolve = { loop, utterance -> model.run { resolveLoop(loop, utterance) } },
                                playingPath = playing, onPlay = model::playClip)
                            else -> PersonaSettingsScreen(state,
                                onEdit = { kind, text -> model.run { editPersona(kind, text) } },
                                onApply = { model.run { applyPersona() } },
                                onDiscard = { model.run { discardPersona() } },
                                onImportModel = { modelPicker.launch(arrayOf("application/octet-stream", "*/*")) })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.stopAudio()
        DeepLinkDestination.fromUri(intent.dataString)?.let { destination.value = it }
    }

    override fun onStart() { super.onStart(); model.onForeground() }
    override fun onStop() { model.onStop(); super.onStop() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", destination.value)
        super.onSaveInstanceState(outState)
    }
}
