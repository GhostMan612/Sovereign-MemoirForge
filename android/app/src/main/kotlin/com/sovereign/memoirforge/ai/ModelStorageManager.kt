// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import org.json.JSONObject

data class ApprovedModel(
    val id: String,
    val displayName: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val license: String,
    val sourceRevision: String,
    val downloadUrl: String,
    /** Billions of parameters, from the model card (drives the fit estimate). */
    val paramsB: Double = 0.0,
    /** GGUF `general.file_type` value (15 = MOSTLY_Q4_K_M); drives quant bits. */
    val quantFileType: Int = 15
)

object ModelCatalog {
    /**
     * Default catalog model (Glenn's call, 6 Dec 2026). Pinned to the
     * bartowski community build — Qwen ships SafeTensors only, so there is
     * no publisher GGUF to pin. File, size, and SHA-256 verified live from
     * the HuggingFace tree API + file resolve endpoint, 6 Dec 2026:
     * bartowski/Qwen_Qwen3.5-0.8B-GGUF, Qwen_Qwen3.5-0.8B-Q4_K_M.gguf,
     * 579,615,840 bytes, LFS oid fb044e93…d9526, repo commit
     * f36b1ea49a332ede8fe5f389bbf5b3575ef71f48. imatrix Q4_K_M.
     * general.architecture in the file header is "qwen35".
     */
    val QWEN_3_5_0_8B = ApprovedModel(
        id = "qwen3.5-0.8b-q4_k_m",
        displayName = "Qwen3.5 0.8B · Q4_K_M",
        fileName = "Qwen_Qwen3.5-0.8B-Q4_K_M.gguf",
        sizeBytes = 579_615_840L,
        sha256 = "fb044e93939a70469c905781334f5de1e6c8b608ced6cbc8c9249bd4127d9526",
        license = "Apache-2.0",
        sourceRevision = "f36b1ea49a332ede8fe5f389bbf5b3575ef71f48",
        downloadUrl = "https://huggingface.co/bartowski/Qwen_Qwen3.5-0.8B-GGUF/resolve/main/Qwen_Qwen3.5-0.8B-Q4_K_M.gguf",
        paramsB = 0.8,
        quantFileType = 15 // MOSTLY_Q4_K_M
    )

    val QWEN_2_5_0_5B_INSTRUCT = ApprovedModel(
        id = "qwen2.5-0.5b-instruct-q4_k_m",
        displayName = "Qwen2.5 0.5B Instruct · Q4_K_M",
        fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
        sizeBytes = 491_400_032L,
        sha256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",
        license = "Apache-2.0",
        sourceRevision = "9217f5db79a29953eb74d5343926648285ec7e67",
        downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
        paramsB = 0.5,
        quantFileType = 15 // MOSTLY_Q4_K_M
    )

    /** Default first: Qwen3.5-0.8B. Qwen2.5-0.5B stays approved, not default. */
    val approved: List<ApprovedModel> = listOf(QWEN_3_5_0_8B, QWEN_2_5_0_5B_INSTRUCT)

    /** The default catalog model: the first entry of [approved]. */
    val default: ApprovedModel get() = approved.first()
}

data class InstalledModel(
    val spec: ApprovedModel,
    val file: File,
    val sha256: String
)

class ModelStorageManager(
    private val directory: File,
    /** Bytes free in [directory], injectable so tests can fake a full disk. Defaults to the real usable space. */
    private val freeBytes: () -> Long = { directory.usableSpace }
) {
    init {
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create the private model directory" }
    }

    fun installed(spec: ApprovedModel = ModelCatalog.default): InstalledModel? {
        val target = File(directory, spec.fileName)
        val metadata = File(directory, sidecarName(spec))
        if (!target.isFile || target.length() != spec.sizeBytes || !metadata.isFile) return null
        val recorded = runCatching { JSONObject(metadata.readText(Charsets.UTF_8)) }.getOrNull() ?: return null
        if (recorded.optString("sha256") != spec.sha256 ||
            recorded.optLong("size_bytes") != spec.sizeBytes ||
            recorded.optString("model_id") != spec.id
        ) return null
        if (!hasGgufMagic(target)) return null
        val candidate = InstalledModel(spec, target, spec.sha256)
        if (!verifyHash(candidate)) return null
        return candidate
    }

    /**
     * Pre-import free-space gate (m-09). The disk gate in HardwareGate.canLoadModel
     * runs only at engine load, after the copy; without this check an import on a
     * nearly-full disk streams for minutes and then dies with a raw disk-full
     * IOException. This runs before the SAF stream is opened (see
     * MemoirStudio.importModel) and before any byte is written here.
     *
     * The rule is Pack 7's stricter 2× model bytes. The Local AI book says 1.5×;
     * the two books disagree and Glenn has not called it — 2× fails safe, and the
     * multiplier is a named constant (REQUIRED_FREE_SPACE_MULTIPLIER) so Glenn
     * can adjust it to 1.5× with a one-line change. Do NOT present 2× as Glenn's
     * decision; it is the audit's recommendation, recorded here.
     */
    fun requireFreeSpace(spec: ApprovedModel = ModelCatalog.default) {
        val required = spec.sizeBytes * REQUIRED_FREE_SPACE_MULTIPLIER
        val free = freeBytes()
        check(free >= required) {
            "Not enough free space to import ${spec.displayName}: requires $required bytes free " +
                "(${REQUIRED_FREE_SPACE_MULTIPLIER}× the ${spec.sizeBytes}-byte model), " +
                "but only $free bytes are available. Free space and try again."
        }
    }

    fun import(source: InputStream, spec: ApprovedModel = ModelCatalog.default): InstalledModel {
        require(spec.sizeBytes in 1..MAX_MODEL_BYTES) { "The approved model size exceeds compact storage" }
        require(spec.sha256.matches(Regex("[0-9a-f]{64}"))) { "The approved model needs a lowercase SHA-256" }
        requireFreeSpace(spec)
        val target = File(directory, spec.fileName)
        val staging = File(directory, spec.fileName + ".import")
        staging.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var header = ByteArray(0)
        try {
            FileOutputStream(staging).use { output ->
                source.use { input ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        total += read
                        if (total > spec.sizeBytes) throw IllegalArgumentException(
                            "The selected file is larger than the approved model"
                        )
                        if (header.size < 4) {
                            header += buffer.copyOfRange(0, minOf(read, 4 - header.size))
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
                output.fd.sync()
            }
            require(total == spec.sizeBytes) {
                "The selected model size does not match the approved ${spec.sizeBytes} bytes"
            }
            require(header.contentEquals(GGUF_MAGIC)) { "The selected file is not a GGUF model" }
            val actual = com.sovereign.memoirforge.data.Sha256.hex(digest.digest())
            require(actual == spec.sha256) { "The selected model failed SHA-256 verification" }
            Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
            val metadata = JSONObject()
                .put("model_id", spec.id)
                .put("display_name", spec.displayName)
                .put("file_name", spec.fileName)
                .put("size_bytes", spec.sizeBytes)
                .put("sha256", actual)
                .put("license", spec.license)
                .put("source_revision", spec.sourceRevision)
            writeMetadata(File(directory, sidecarName(spec)), metadata)
            return InstalledModel(spec, target, actual)
        } finally {
            if (staging.exists()) staging.delete()
        }
    }

    fun verifyHash(installed: InstalledModel): Boolean {
        if (!installed.file.isFile || installed.file.length() != installed.spec.sizeBytes) return false
        return com.sovereign.memoirforge.data.Sha256.file(installed.file) == installed.spec.sha256
    }

    fun isManaged(file: File): Boolean = try {
        file.canonicalFile.parentFile == directory.canonicalFile && file.isFile
    } catch (_: Exception) {
        false
    }

    private fun writeMetadata(target: File, value: JSONObject) {
        val staging = File(directory, target.name + ".tmp")
        try {
            FileOutputStream(staging).use {
                it.write(value.toString().toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
        } finally {
            staging.delete()
        }
    }

    private fun hasGgufMagic(file: File): Boolean {
        if (file.length() < 4) return false
        val header = ByteArray(4)
        file.inputStream().use { input ->
            var offset = 0
            while (offset < header.size) {
                val read = input.read(header, offset, header.size - offset)
                if (read < 0) return false
                offset += read
            }
        }
        return header.contentEquals(GGUF_MAGIC)
    }

    private fun sidecarName(spec: ApprovedModel) = spec.fileName + ".verified.json"

    companion object {
        const val MAX_MODEL_BYTES = 1_100_000_000L
        /**
         * Pre-import free-space multiplier (m-09): the import refuses unless
         * [freeBytes] is at least this many times the model size. Pack 7 says
         * 2×; the Local AI book says 1.5×. Glenn-adjustable: change this one
         * constant (and the [requireFreeSpace] message above stays accurate).
         */
        const val REQUIRED_FREE_SPACE_MULTIPLIER = 2L
        private val GGUF_MAGIC = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte())
    }
}
