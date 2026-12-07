// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.persona

import com.sovereign.memoirforge.ai.PersonaPrefix
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class PersonaFile(val fileName: String) {
    SOUL("soul.md"), INTENT("intent.md"), MEMORY("memory.md")
}

class PersonaStore(private val directory: File, defaults: (PersonaFile) -> String) {
    private val journal = File(directory, ".apply-journal.json")
    // BR-21: the draft sidecar. Edits are buffered in memory until Apply;
    // without this file a process death loses them. The sidecar holds only
    // drafts — the applied files stay the source of truth, and Apply /
    // Discard delete the sidecar.
    private val draftsFile = File(directory, ".drafts.json")
    private val _applied: MutableStateFlow<Map<PersonaFile, String>>
    private val _drafts: MutableStateFlow<Map<PersonaFile, String>>

    init {
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create private persona directory" }
        if (journal.exists()) {
            val recovered = JSONObject(journal.readText(Charsets.UTF_8))
            PersonaFile.entries.forEach { atomicWrite(File(directory, it.fileName), recovered.getString(it.fileName)) }
            check(journal.delete()) { "Cannot finish persona recovery" }
        }
        val initial = PersonaFile.entries.associateWith { kind ->
            val file = File(directory, kind.fileName)
            if (!file.exists()) atomicWrite(file, defaults(kind))
            file.readText(Charsets.UTF_8)
        }
        _applied = MutableStateFlow(initial)
        _drafts = MutableStateFlow(restoreDrafts(initial))
    }

    val applied get() = _applied.asStateFlow()
    val drafts get() = _drafts.asStateFlow()
    val hasPendingChanges get() = _drafts.value != _applied.value

    @Synchronized
    fun edit(kind: PersonaFile, text: String) {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_FILE_BYTES) { "Keep each persona file under 64 KiB" }
        _drafts.value = _drafts.value + (kind to text)
        persistDrafts()
    }

    @Synchronized
    fun discard() {
        _drafts.value = _applied.value
        runCatching { draftsFile.delete() }
    }

    @Synchronized
    fun apply(): PersonaPrefix {
        if (hasPendingChanges) {
            val next = _drafts.value.toMap()
            atomicWrite(journal, JSONObject().apply {
                PersonaFile.entries.forEach { put(it.fileName, next.getValue(it)) }
            }.toString())
            PersonaFile.entries.forEach { atomicWrite(File(directory, it.fileName), next.getValue(it)) }
            check(journal.delete()) { "Cannot finish persona apply" }
            runCatching { draftsFile.delete() }
            _applied.value = next
        }
        return prefix()
    }

    @Synchronized
    fun prefix(): PersonaPrefix {
        val content = _applied.value
        val digest = MessageDigest.getInstance("SHA-256")
        PersonaFile.entries.forEach {
            val bytes = content.getValue(it).toByteArray(Charsets.UTF_8)
            digest.update(ByteBuffer.allocate(4).putInt(bytes.size).array())
            digest.update(bytes)
        }
        val hash = digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        return PersonaPrefix(content.getValue(PersonaFile.SOUL), content.getValue(PersonaFile.INTENT),
            content.getValue(PersonaFile.MEMORY), hash)
    }

    /**
     * BR-21: restore buffered drafts from the sidecar. A missing key falls
     * back to the applied text; a corrupt sidecar must not brick the
     * store, so it is dropped and the drafts fall back to applied.
     */
    private fun restoreDrafts(applied: Map<PersonaFile, String>): Map<PersonaFile, String> {
        if (!draftsFile.exists()) return applied
        return try {
            val saved = JSONObject(draftsFile.readText(Charsets.UTF_8))
            applied.mapValues { (kind, text) ->
                if (saved.has(kind.fileName)) saved.getString(kind.fileName) else text
            }
        } catch (failure: Exception) {
            runCatching { draftsFile.delete() }
            applied
        }
    }

    /** BR-21: persist the buffered drafts on every edit. */
    private fun persistDrafts() {
        val drafts = _drafts.value
        if (drafts == _applied.value) {
            runCatching { draftsFile.delete() }
            return
        }
        atomicWrite(draftsFile, JSONObject().apply {
            PersonaFile.entries.forEach { put(it.fileName, drafts.getValue(it)) }
        }.toString())
    }

    private fun atomicWrite(target: File, text: String) {
        val temporary = File(directory, target.name + ".tmp")
        try {
            FileOutputStream(temporary).use {
                it.write(text.toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
        }
    }

    companion object { const val MAX_FILE_BYTES = 65_536 }
}
