// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.ai.ApprovedModel
import com.sovereign.memoirforge.ai.MissingReason
import com.sovereign.memoirforge.ai.ModelCatalog
import com.sovereign.memoirforge.ai.ModelSuggester
import com.sovereign.memoirforge.ai.ScannedModel
import com.sovereign.memoirforge.ai.SuggestionAction
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.voice.EchoMode
import com.sovereign.memoirforge.voice.OrbState
import com.sovereign.memoirforge.voice.VoiceOrbState

@Composable
fun PersonaSettingsScreen(
    state: StudioState, voice: VoiceOrbState, voiceAvailable: Boolean,
    onHandsFree: (Boolean) -> Unit, onEchoMode: (EchoMode) -> Unit, onSetupSpeech: () -> Unit,
    onEdit: (PersonaFile, String) -> Unit,
    onApply: () -> Unit, onDiscard: () -> Unit, onImportModel: () -> Unit,
    onSetupSharedFolder: () -> Unit = {},
    onRescanSharedFolder: () -> Unit = {},
    onLoadSharedModel: (ScannedModel) -> Unit = {},
    onDownloadSharedModel: (ApprovedModel) -> Unit = {},
    onDeleteSharedModel: (String) -> Unit = {},
    onConfirmDeleteSharedModel: () -> Unit = {},
    onDismissDeletePrompt: () -> Unit = {},
    onMigrateLegacyModel: (String) -> Unit = {},
    onMigrateAllLegacy: () -> Unit = {},
    onMigrateLegacySharedFolder: () -> Unit = {},
    // NEW-01: binary backup entry points (MainActivity SAF launchers).
    onExportBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {}
) {
    // NEW-01: restore is confirmed before the SAF picker launches.
    var showRestoreConfirm by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().paint(painterResource(com.sovereign.memoirforge.R.drawable.bg_tab_settings), contentScale = ContentScale.Crop),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Mind · Body · Soul", style = MaterialTheme.typography.headlineMedium)
            Text("Edits stay buffered until Apply. The resident engine is not unloaded or restarted.")
            Text("Apply re-encodes only the static KV prefix. Keystrokes never touch model weights.",
                style = MaterialTheme.typography.bodySmall)
        }
        // BR-19: the uninstall warning belongs in Settings too, not only on
        // the export card — this is where a user looks before removing the app.
        // NEW-01: the backup buttons live here, next to the warning that
        // tells the user to take a binary backup — previously the copy told
        // them to, with no way to do it.
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("PRIVATE VAULT", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Text("Uninstalling MemoirForge permanently deletes your private vault — memoir, audio, " +
                        "cast, and persona drafts. There is no cloud backup. Take a binary backup " +
                        "regularly and keep the file somewhere safe.",
                        style = MaterialTheme.typography.bodySmall)
                    // Database Only is the implemented default (BR-07's media
                    // scope is a separate decision): the backup holds the
                    // memoir database — chapters, scenes, cast, utterances,
                    // open questions — and no audio clips. It is a plaintext
                    // ZIP, not encrypted (BR-14, decision-gated), so keep it
                    // somewhere only you can reach.
                    Text("Binary backup (Database Only): the memoir database, no audio clips. " +
                        "The file is an unencrypted ZIP — keep it somewhere only you can reach.",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onExportBackup, enabled = !state.loading) {
                            Text("Back up now")
                        }
                        OutlinedButton(onClick = { showRestoreConfirm = true }, enabled = !state.loading) {
                            Text("Restore from backup")
                        }
                    }
                }
            }
        }
        item {
            if (showRestoreConfirm) {
                AlertDialog(
                    onDismissRequest = { showRestoreConfirm = false },
                    title = { Text("Restore from backup?") },
                    text = {
                        Text("This replaces your current vault with the backup's contents. " +
                            "Anything recorded since that backup was taken will be lost. " +
                            "Take a fresh backup first if you want to keep it.")
                    },
                    confirmButton = {
                        Button(onClick = { showRestoreConfirm = false; onRestoreBackup() }) {
                            Text("Restore")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRestoreConfirm = false }) { Text("Cancel") }
                    }
                )
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("INTERVIEW & READBACK", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Hands-free interview", Modifier.weight(1f))
                        Switch(checked = voice.handsFree, onCheckedChange = onHandsFree,
                            enabled = !state.loading && (voiceAvailable || voice.handsFree))
                    }
                    Text("Echo mode", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EchoMode.entries.forEach { mode ->
                            FilterChip(state.echoMode == mode, { onEchoMode(mode) },
                                enabled = !state.loading && state.orb == OrbState.IDLE,
                                label = { Text(mode.name) })
                        }
                    }
                    Text("RAW reads original words. POLISHED reads the separate scene.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onSetupSpeech, enabled = !state.loading && state.orb == OrbState.IDLE) {
                        Text("Offline speech setup")
                    }
                }
            }
        }
        item {
            val engine = state.engine
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("RESIDENT ENGINE", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Text(engine.badge, style = MaterialTheme.typography.titleMedium)
                    Text(engine.modelName)
                    if (engine.modelBytes > 0) Text("${engine.modelBytes} bytes · ${engine.tier.name}")
                    Text("ctx ${engine.contextTokens} · threads ${engine.cpuThreads} · thermal ${engine.thermalStatus}")
                    Text("prefix ${engine.prefixTokens} tokens · ${engine.prefixMs} ms · cache " +
                        (if (engine.prefixCacheHit) "hit" else "miss") + " · loads ${engine.modelLoadCount}")
                    if (engine.lastTokensPerSecond > 0) Text(
                        "last turn ${engine.lastGeneratedTokens} tokens · ${engine.lastTokensPerSecond.format1()} tok/s · " +
                            "${engine.lastFirstTokenMs} ms first token · ${engine.lastSuffixMs} ms prefill · " +
                            "peak RSS ${engine.peakRssKiB} KiB"
                    )
                    engine.fallbackReason?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = onImportModel,
                        enabled = !state.loading && state.orb == OrbState.IDLE) {
                        Text("Import approved GGUF")
                    }
                    val approved = ModelCatalog.default
                    Text("${approved.displayName} · ${approved.license} · ${approved.sizeBytes} bytes",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Import verifies GGUF magic, exact size, and SHA-256 before an atomic move into private storage.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            // Shared GGUF store (SPEC.md §10): one hidden .Sovereign_GGUFs folder
            // picked once via SAF, shared by every Sovereign GGUF app. Models are
            // SHA-256 verified before load and loaded via file descriptor — no
            // copy is ever made into private storage for loading.
            val shared = state.sharedStore
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SHARED MODEL FOLDER", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    if (!shared.setup) {
                        Text("Your Sovereign apps share one model folder — Documents/.Sovereign_GGUFs — " +
                            "so you download each model once. In the picker, pick Documents and the app " +
                            "will create or adopt the hidden .Sovereign_GGUFs folder inside it.",
                            style = MaterialTheme.typography.bodySmall)
                        if (shared.grantLost) {
                            Text("The shared folder permission was lost. Pick Documents again — " +
                                "the shared folder is Documents/.Sovereign_GGUFs — nothing is " +
                                "downloaded privately as a fallback.",
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = onSetupSharedFolder,
                            enabled = !state.loading && state.orb == OrbState.IDLE) {
                            Text(if (shared.grantLost) "Pick shared folder again" else "Set up shared model folder")
                        }
                    } else {
                        Text(shared.folderLabel, style = MaterialTheme.typography.titleMedium)
                        shared.lastScanError?.let {
                            Text("Scan failed: $it", color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        shared.suggestionNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        shared.models.forEach { scanned ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(scanned.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("${scanned.quant} · ${scanned.paramsB}B params · " +
                                        "${scanned.bytes} bytes · " +
                                        if (scanned.verified) "verified" else "not verified",
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                if (scanned.verified) {
                                    Button(onClick = { onLoadSharedModel(scanned) },
                                        enabled = !state.loading && state.orb == OrbState.IDLE) {
                                        Text("Load")
                                    }
                                }
                                OutlinedButton(onClick = { onDeleteSharedModel(scanned.fileName) },
                                    enabled = !state.loading && state.orb == OrbState.IDLE) {
                                    Text("Delete")
                                }
                            }
                        }
                        if (shared.models.isEmpty()) {
                            Text("No models in the shared folder yet.", style = MaterialTheme.typography.bodySmall)
                        }
                        // D14 missing-model scan: catalog models absent from the
                        // shared folder, or present with a wrong size/hash
                        // (re-download/verify — never shown as present). Each
                        // entry shows fit info and has its own Download
                        // button; the suggester's recommendation is
                        // highlighted when it is missing. Nothing here
                        // downloads without a tap.
                        if (shared.missing.isNotEmpty()) {
                            Text("Missing from the shared folder:", style = MaterialTheme.typography.titleSmall)
                            shared.missing.forEach { entry ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            entry.spec.displayName +
                                                if (entry.recommended) " · Recommended" else "",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            when (entry.reason) {
                                                MissingReason.ABSENT ->
                                                    "Not in the shared folder."
                                                MissingReason.WRONG_SIZE ->
                                                    "In the shared folder with the wrong size — re-download."
                                                MissingReason.WRONG_HASH ->
                                                    "In the shared folder but failed verification — re-download."
                                            } + " ${ModelSuggester.formatBytes(entry.spec.sizeBytes)} download · " +
                                                "~${ModelSuggester.formatBytes(entry.expectedRamBytes)} RAM · " +
                                                if (entry.fitsThisDevice) "fits this device"
                                                else "does not fit this device",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Button(onClick = { onDownloadSharedModel(entry.spec) },
                                        enabled = !state.loading && state.orb == OrbState.IDLE) {
                                        Text("Download")
                                    }
                                }
                            }
                        }
                        shared.unrecognized.forEach { name ->
                            Text("$name: unrecognized — never suggested or loaded.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (shared.suggestion?.action == SuggestionAction.DOWNLOAD) {
                            val downloadSuggestion = shared.suggestion
                            if (downloadSuggestion != null) {
                                val spec = ModelCatalog.approved.firstOrNull {
                                    it.fileName == downloadSuggestion.model.fileName
                                }
                                if (spec != null) {
                                    Button(onClick = { onDownloadSharedModel(spec) },
                                        enabled = !state.loading && state.orb == OrbState.IDLE) {
                                        Text("Download ${downloadSuggestion.model.displayName}")
                                    }
                                }
                            }
                            shared.downloadProgress?.let { progress ->
                                Text("Downloading… ${(progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onRescanSharedFolder,
                                enabled = !state.loading) { Text("Rescan") }
                            OutlinedButton(onClick = onSetupSharedFolder,
                                enabled = !state.loading && state.orb == OrbState.IDLE) { Text("Change folder") }
                        }
                    }
                    if (shared.migrationCandidates.isNotEmpty()) {
                        Text("Private models that can move to the shared folder (one-time move, " +
                            "copy + verify + delete — never re-downloaded):",
                            style = MaterialTheme.typography.bodySmall)
                        shared.migrationCandidates.forEach { name ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { onMigrateLegacyModel(name) },
                                    enabled = !state.loading && state.orb == OrbState.IDLE) { Text("Move") }
                            }
                        }
                        if (shared.migrationCandidates.size > 1) {
                            OutlinedButton(onClick = onMigrateAllLegacy,
                                enabled = !state.loading && state.orb == OrbState.IDLE) { Text("Move all") }
                        }
                    }
                    if (shared.legacySharedFolderLabel != null) {
                        Text("Your models are still in the old shared folder " +
                            "(${shared.legacySharedFolderLabel}). The shared folder is back in Documents " +
                            "— move them there so every Sovereign app sees the same models.",
                            style = MaterialTheme.typography.bodySmall)
                        if (shared.legacyMoveAvailable) {
                            Button(onClick = onMigrateLegacySharedFolder,
                                enabled = !state.loading && state.orb == OrbState.IDLE) {
                                Text("Move models to the shared folder")
                            }
                            Text("Copy + SHA-256 verify + delete, once — the old folder is removed when empty.",
                                style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("First pick the new folder: tap \"Set up shared model folder\" and pick Documents.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        // D13 delete prompt: a live lease blocks the delete (names the file
        // and the leasing app); the only copy of a model needs explicit
        // confirmation naming the file.
        item {
            val prompt = state.sharedStore.deletePrompt
            if (prompt != null) {
                AlertDialog(
                    onDismissRequest = onDismissDeletePrompt,
                    title = {
                        Text(if (prompt.onlyCopy) "Delete ${prompt.fileName}?"
                        else "Can't delete ${prompt.fileName}")
                    },
                    text = {
                        Text(if (prompt.onlyCopy) {
                            "${prompt.fileName} is the only copy of this model in the shared folder. " +
                                "Deleting it removes the model from every Sovereign app — " +
                                "you would have to download it again."
                        } else {
                            "${prompt.fileName} is in use by " +
                                prompt.leasingPackages.joinToString(", ") +
                                ". Delete is blocked while another Sovereign app holds a lease on it."
                        })
                    },
                    confirmButton = {
                        if (prompt.onlyCopy) {
                            Button(onClick = onConfirmDeleteSharedModel) { Text("Delete") }
                        } else {
                            TextButton(onClick = onDismissDeletePrompt) { Text("OK") }
                        }
                    },
                    dismissButton = {
                        if (prompt.onlyCopy) {
                            TextButton(onClick = onDismissDeletePrompt) { Text("Cancel") }
                        }
                    }
                )
            }
        }
        PersonaFile.entries.forEach { kind ->
            item(key = kind.name) {
                OutlinedTextField(
                    value = state.personaDrafts[kind].orEmpty(),
                    onValueChange = { onEdit(kind, it) },
                    label = { Text(kind.fileName) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5, maxLines = 12, enabled = !state.loading
                )
            }
        }
        item {
            Text(if (state.personaDirty) "Unapplied edits" else "Persona applied", color = MaterialTheme.colorScheme.secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onApply, enabled = !state.loading && state.personaDirty && state.orb == OrbState.IDLE) { Text("Apply") }
                OutlinedButton(onClick = onDiscard, enabled = state.personaDirty) { Text("Discard edits") }
            }
            Text("Prefix SHA-256\n${state.prefixHash}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun Double.format1(): String = ((this * 10).toLong() / 10.0).toString()
