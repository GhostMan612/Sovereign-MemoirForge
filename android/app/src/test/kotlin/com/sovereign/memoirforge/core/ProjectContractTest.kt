// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import com.sovereign.memoirforge.data.SqlScript
import com.sovereign.memoirforge.repositoryRoot
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class ProjectContractTest {
    @Test fun manifestDisablesBackupsAndHasOnlyLocalVoicePermissions() {
        val manifest = File(repositoryRoot, "android/app/src/main/AndroidManifest.xml")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val xml = factory.newDocumentBuilder().parse(manifest)
        val android = "http://schemas.android.com/apk/res/android"
        val application = xml.getElementsByTagName("application").item(0) as org.w3c.dom.Element
        assertEquals("false", application.getAttributeNS(android, "allowBackup"))
        val nodes = xml.getElementsByTagName("uses-permission")
        val permissions = (0 until nodes.length).map {
            (nodes.item(it) as org.w3c.dom.Element).getAttributeNS(android, "name")
        }.toSet()
        assertEquals(setOf("android.permission.RECORD_AUDIO", "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_MICROPHONE"), permissions)
        assertFalse("android.permission.INTERNET" in permissions)
    }

    @Test fun schemaParserPreservesWholeFtsTriggers() {
        val statements = SqlScript.statements(File(repositoryRoot, "schema/memoir_v1.sql").readText())
        val triggers = statements.filter { it.startsWith("CREATE TRIGGER") }
        assertEquals(6, triggers.size)
        assertTrue(triggers.all { it.endsWith("END;") })
        assertTrue(triggers.single { it.contains("scenes_au") }.contains("'delete'"))
        assertEquals(2, statements.count { it.startsWith("CREATE VIRTUAL TABLE") })
    }

    @Test fun modernBackupRulesExcludeAllPrivateStorageAndDeviceTransfers() {
        val rules = File(repositoryRoot, "android/app/src/main/res/xml/data_extraction_rules.xml")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(rules)
        val domains = setOf("root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref")
        listOf("cloud-backup", "device-transfer").forEach { kind ->
            val group = document.getElementsByTagName(kind).item(0) as org.w3c.dom.Element
            val excluded = group.getElementsByTagName("exclude")
            val actual = (0 until excluded.length).map {
                val exclude = excluded.item(it) as org.w3c.dom.Element
                assertEquals(".", exclude.getAttribute("path"))
                exclude.getAttribute("domain")
            }.toSet()
            assertEquals(domains, actual)
        }
    }

    @Test fun allKotlinPythonCppAndHeaderSourcesCarrySovereignDnaAndNoNativeModelIsBundled() {
        val sources = repositoryRoot.walkTopDown().onEnter {
            it.name !in setOf(".git", ".gradle", "build", "out", "__pycache__")
        }.filter { it.isFile && it.extension in setOf("kt", "py", "cpp", "h") }.toList()
        assertTrue(sources.isNotEmpty())
        sources.forEach {
            val prefix = if (it.extension == "py") "#" else "//"
            val lines = it.readLines()
            assertEquals(it.path, "$prefix As Above, So Below. As Within, So Without.", lines[0])
            assertEquals(it.path, "$prefix The Future Dictates the Past and the Past is Always Present.", lines[1])
        }
        val assets = File(repositoryRoot, "android/app/src/main/assets").walkTopDown().filter { it.isFile }.toList()
        assertTrue(assets.any { it.name == "lexical_seed.db" })
        assertFalse(assets.any { it.extension == "gguf" })
        assertFalse(repositoryRoot.walkTopDown().onEnter {
            it.name !in setOf(".git", ".gradle", "build", "out", "__pycache__")
        }.any { it.isFile && it.extension == "gguf" })
        assertTrue(File(repositoryRoot, "android/app/src/main/cpp/jni.cpp").isFile)
    }

    @Test fun nativeBuildPinsLlamaCppAndDeclares16KbElfPages() {
        val cmake = File(repositoryRoot, "android/app/src/main/cpp/CMakeLists.txt").readText()
        assertTrue(cmake.contains("-Wl,-z,max-page-size=16384"))
        assertTrue(cmake.contains("-Wl,-z,common-page-size=16384"))
        assertTrue(cmake.contains("b1b770d90d94cad9e9ea5b993bdbc383a522fb28"))
        assertTrue(cmake.contains("MEMOIRFORGE_NATIVE_LOGS"))
        val gradle = File(repositoryRoot, "android/app/build.gradle.kts").readText()
        assertTrue(gradle.contains("ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"))
        assertTrue(gradle.contains("abiFilters += \"arm64-v8a\""))
    }

    @Test fun nativeCancellationEpochIsAdoptedBeforeSetup() {
        val jni = File(repositoryRoot, "android/app/src/main/cpp/jni.cpp").readText()
        val encode = jni.substringAfter("NativeMethods_encodePrefix")
            .substringBefore("NativeMethods_generateConstrained")
        val generate = jni.substringAfter("NativeMethods_generateConstrained")
        val encodeStore = encode.indexOf("operation_epoch.store(expected)")
        assertTrue(encodeStore >= 0)
        assertTrue(encodeStore < encode.indexOf("tokenize(prefix, true, true)"))
        val generateStore = generate.indexOf("operation_epoch.store(expected)")
        assertTrue(generateStore >= 0)
        assertTrue(generateStore < generate.indexOf("tokenize(bytes(env, suffix_bytes), false, true)"))
        assertTrue(generateStore < generate.indexOf("llama_sampler_init_grammar"))
    }

    @Test fun assetManifestReferencesOnlyShippedAssets() {
        val manifest = org.json.JSONObject(
            File(repositoryRoot, "manifests/assets_manifest.json").readText()
        )
        val paths = mutableListOf<String>()
        fun collect(value: Any?) {
            when (value) {
                is org.json.JSONObject -> value.keys().forEach { collect(value.get(it)) }
                is org.json.JSONArray -> (0 until value.length()).forEach { collect(value.get(it)) }
                is String -> if (value.startsWith("android/") || value.startsWith("store/")) paths += value
                else -> Unit
            }
        }
        collect(manifest)
        assertTrue(paths.isNotEmpty())
        paths.forEach { path -> assertTrue(path, File(repositoryRoot, path).isFile) }
    }

    @Test fun gradleFilesRejectFfmpegKitAndGplBuilds() {
        // m-13: MemoirForge is MIT and ships no FFmpeg. A GPL FFmpegKit build
        // would force a whole-app relicense to GPLv3 (Glenn's call), so the
        // guard fails the suite the moment ffmpeg_kit or a GPL flag appears in
        // any Gradle file. The META-INF/LGPL2.1 packaging exclusion is not a
        // dependency and must not trip this guard.
        val gradleFiles = repositoryRoot.walkTopDown().onEnter {
            it.name !in setOf(".git", ".gradle", "build", "out", "__pycache__")
        }.filter { it.isFile && (it.extension == "kts" || it.name.endsWith(".gradle")) }.toList()
        assertTrue(gradleFiles.isNotEmpty())
        val forbidden = Regex("ffmpeg_?kit|gpl:\\s*true", RegexOption.IGNORE_CASE)
        gradleFiles.forEach { file ->
            assertFalse("${file.path} must not adopt FFmpegKit or a GPL build",
                forbidden.containsMatchIn(file.readText()))
        }
    }

    @Test fun deepLinkValidationPrecedesAudioStopAndTrimMemoryUnloads() {
        val activity = File(
            repositoryRoot,
            "android/app/src/main/kotlin/com/sovereign/memoirforge/MainActivity.kt"
        ).readText()
        val onNewIntent = activity.substringAfter("override fun onNewIntent")
        assertTrue(onNewIntent.indexOf("DeepLinkDestination.fromUri") < onNewIntent.indexOf("model.pauseAudioForNavigation()"))
        val application = File(
            repositoryRoot,
            "android/app/src/main/kotlin/com/sovereign/memoirforge/MemoirApplication.kt"
        ).readText()
        assertTrue(application.contains("override fun onTrimMemory"))
        assertTrue(application.contains("MemoryPressurePolicy.shouldUnloadEngine"))
        assertTrue(application.contains("unloadEngine()"))
    }
}
