plugins {
    id("com.android.application") version "8.7.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlinx.kover") version "0.8.3" apply false
}

providers.environmentVariable("MEMOIR_BUILD_ROOT").orNull?.let { directory ->
    layout.buildDirectory.set(file("$directory/root"))
    subprojects { layout.buildDirectory.set(file("$directory/$name")) }
}
