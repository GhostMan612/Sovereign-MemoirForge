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
        assertTrue(cmake.contains("v1.0.0-b12359-b1b770d"))
        assertTrue(cmake.contains("LLAMA_LOAD_MODE") || cmake.contains("LLAMA_BUILD_TESTS"))
        val gradle = File(repositoryRoot, "android/app/build.gradle.kts").readText()
        assertTrue(gradle.contains("ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"))
        assertTrue(gradle.contains("abiFilters += \"arm64-v8a\""))
    }
}
