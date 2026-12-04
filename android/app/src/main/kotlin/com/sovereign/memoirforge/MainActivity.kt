// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge

import android.Manifest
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sovereign.memoirforge.ui.*
import com.sovereign.memoirforge.voice.OrbState
import com.sovereign.memoirforge.voice.PushToTalkInput

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFE5B985), secondary = Color(0xFF94C9C3),
                background = Color(0xFF12151C), surface = Color(0xFF1C202A)
            )) {
                val model: MemoirViewModel = viewModel()
                val state by model.state.collectAsStateWithLifecycle()
                var page by rememberSaveable { mutableStateOf("Orb") }
                var draft by rememberSaveable { mutableStateOf("") }
                var capturing by remember { mutableStateOf(false) }
                val voice = remember {
                    PushToTalkInput(this,
                        onPartial = { draft = it },
                        onFinal = { text ->
                            capturing = false
                            draft = text
                            model.run { cancelListening() }
                        },
                        onError = {
                            capturing = false
                            model.run { reportError(it) }
                        })
                }
                fun startVoice() {
                    if (state.orb != OrbState.IDLE || state.loading) return
                    capturing = true
                    model.run { beginListening() }
                    voice.start()
                }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    if (it) startVoice()
                    else model.run { reportError("Microphone permission denied. Text input remains available.") }
                }
                val owner = LocalLifecycleOwner.current
                DisposableEffect(owner, voice) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) {
                            voice.cancel()
                            capturing = false
                            model.run { cancelListening() }
                        }
                    }
                    owner.lifecycle.addObserver(observer)
                    onDispose {
                        owner.lifecycle.removeObserver(observer)
                        voice.cancel()
                    }
                }
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            listOf("Orb", "Vault", "Persona").forEach { destination ->
                                NavigationBarItem(
                                    selected = page == destination,
                                    onClick = {
                                        if (capturing) {
                                            voice.cancel()
                                            capturing = false
                                            model.run { cancelListening() }
                                        }
                                        page = destination
                                    },
                                    icon = { Text(when (destination) { "Orb" -> "◉"; "Vault" -> "▤"; else -> "◇" }) },
                                    label = { Text(destination) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.error?.let { error ->
                            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                                    TextButton(onClick = { model.run { clearError() } }) { Text("Dismiss") }
                                }
                            }
                        }
                        when (page) {
                            "Orb" -> OrbScreen(
                                state = state, draft = draft, capturing = capturing, voiceAvailable = voice.available,
                                onDraft = { draft = it },
                                onSubmit = {
                                    val submitted = draft
                                    model.run(onSuccess = { if (draft == submitted) draft = "" }) { submit(submitted) }
                                },
                                onMic = {
                                    if (capturing) voice.stop()
                                    else if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED) startVoice()
                                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onPreset = { model.run { choosePreset(it) } },
                                onNewSession = { model.run { newSession(it) } },
                                onEndSession = { model.run { endSession() } },
                                onDistill = { model.run { distill() } },
                                onEchoMode = { model.run { chooseEchoMode(it) } },
                                onEcho = { model.run { echo() } }
                            )
                            "Vault" -> VaultScreen(state,
                                onEntity = { type, name, pseudo -> model.run { addEntity(type, name, pseudo) } },
                                onScene = { id, title, body -> model.run { editScene(id, title, body) } },
                                onResolve = { loop, utterance -> model.run { resolveLoop(loop, utterance) } })
                            else -> PersonaSettingsScreen(state,
                                onEdit = { kind, text -> model.run { editPersona(kind, text) } },
                                onApply = { model.run { applyPersona() } },
                                onDiscard = { model.run { discardPersona() } })
                        }
                    }
                }
            }
        }
    }
}
