plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // m-19: coverage reporting (Kover), NON-gating by design — no thresholds,
    // no verification bound to `check`. Reports per-variant line/branch
    // coverage; promote to a per-module ratchet only after a baseline run.
    // Run on demand: ./gradlew koverXmlReportDebug (or koverHtmlReportDebug).
    id("org.jetbrains.kotlinx.kover")
}

val referenceAssets = tasks.register<Sync>("syncReferenceAssets") {
    from("../../schema") { into("schema") }
    from("../../persona_templates") { into("persona_templates") }
    from("../../manifests/interviewer_actions_schema.json")
    into(layout.buildDirectory.dir("generated/referenceAssets"))
}

android {
    namespace = "com.sovereign.memoirforge"
    compileSdk = 35
    ndkVersion = "27.0.12077973"
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.sovereign.memoirforge"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-alpha"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
                arguments += listOf("-DANDROID_STL=c++_shared", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
            buildStagingDirectory = layout.buildDirectory.dir("cxx").get().asFile
        }
    }
    packaging.jniLibs.useLegacyPackaging = false
    sourceSets["main"].assets.srcDir(referenceAssets.map { it.destinationDir })
    testOptions.unitTests.all {
        it.systemProperty("memoir.repo", rootProject.projectDir.parentFile.absolutePath)
    }
    packaging.resources.excludes += "META-INF/AL2.0"
    packaging.resources.excludes += "META-INF/LGPL2.1"
}

tasks.named("preBuild") { dependsOn(referenceAssets) }

// m-19: the coverage report rides along with the unit-test task so every CI
// run produces a baseline (build/reports/kover/). It never gates anything.
// matching/configureEach (not tasks.named): AGP creates testDebugUnitTest
// after this script is evaluated, so an eager lookup fails configuration
// with "Task with name 'testDebugUnitTest' not found".
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    finalizedBy("koverXmlReportDebug")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.sqlite:sqlite-bundled:2.5.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
