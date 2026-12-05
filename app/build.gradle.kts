import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

// No key ships in the app: each user pastes their own YouTube and OpenAI keys (ARCHITECTURE "Keys are
// the user's own"). Only the debug build reads local.properties (git-ignored) for a developer YouTube
// key, its fallback when none is saved. Release and staging never read it and carry no key field.
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.isFile) file.inputStream().use { load(it) }
    }
val devYouTubeKey: String = localProperties.getProperty("YOUTUBE_API_KEY")?.trim().orEmpty()

// Release signing: the keystore lives outside the repo; its path and passwords are in the git-ignored
// keystore.properties. Without that file only release packaging fails (see checkReleaseSigning).
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties =
    Properties().apply {
        if (keystorePropertiesFile.isFile) keystorePropertiesFile.inputStream().use { load(it) }
    }

/** The app's version. Bump it for every release. */
val appVersion = "1.0.0"

/** "1.2.3" -> 10203. Each part must stay under 100 (minor, patch) so codes keep rising. */
fun versionCodeOf(version: String): Int {
    val (major, minor, patch) = version.split(".").map { it.toInt() }
    require(minor < 100 && patch < 100) { "Version parts must be under 100: $version" }
    return major * 10_000 + minor * 100 + patch
}

android {
    namespace = "dev.aladins.focustube"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.aladins.focustube"
        minSdk = 26
        targetSdk = 37
        // Version scheme (ARCHITECTURE "Secrets and build config"): code = major x 10000 + minor x 100 + patch.
        versionName = appVersion
        versionCode = versionCodeOf(appVersion)
        testInstrumentationRunner = "dev.aladins.focustube.HiltTestRunner"
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.isFile) {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Its own app id, so development and on-device tests never touch the real (release) app.
        debug {
            applicationIdSuffix = ".debug"
            val escapedKey = devYouTubeKey.replace("\\", "\\\\").replace("\"", "\\\"")
            buildConfigField("String", "DEV_YOUTUBE_KEY", "\"$escapedKey\"")
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Release settings (R8, not debuggable) signed with the debug key, installed next to the real
        // app: R8 checks and performance numbers. Profileable so `am start -W` and gfxinfo work.
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isProfileable = true
            matchingFallbacks += listOf("release")
        }
        // One-off helper, never shared: the release build signed with the release key but debuggable,
        // so `adb run-as` can copy data into or out of the real app. Install it over the release app
        // (same id and key, no uninstall), copy the data, then install the release APK over it again.
        // See RELEASING.md "Moving data in or out of the release app".
        create("releaseMove") {
            initWith(getByName("release"))
            isDebuggable = true
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Fakes used by both unit tests and on-device tests (written once).
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/java")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/java")
    }
}

// Room writes each database version's schema to app/schemas (committed to git). Migrations are
// generated or tested against these files, so existing ones must never change. See ARCHITECTURE.md.
room {
    schemaDirectory("$projectDir/schemas")
}

// Without keystore.properties only release packaging fails, with a clear message (debug, staging and
// the tests still build).
val checkReleaseSigning =
    tasks.register("checkReleaseSigning") {
        val hasKeystore = keystorePropertiesFile.isFile
        doLast {
            if (!hasKeystore) {
                throw GradleException(
                    "keystore.properties is missing, so the release APK can't be signed. Create it in the " +
                        "project root (storeFile, storePassword, keyAlias, keyPassword); see README.md."
                )
            }
        }
    }
tasks.matching {
    it.name in setOf("validateSigningRelease", "packageRelease", "validateSigningReleaseMove", "packageReleaseMove")
}.configureEach { dependsOn(checkReleaseSigning) }

/**
 * Fails if the APK of [variant] contains anything that looks like a key: an `AIza...` YouTube key, an
 * `sk-...` OpenAI key, or any key value from local.properties. Prints only counts, never a match.
 */
fun registerNoKeyCheck(variant: String) {
    val cap = variant.replaceFirstChar { it.uppercase() }
    val check =
        tasks.register("verify${cap}HasNoKey") {
            val apkDir = layout.buildDirectory.dir("outputs/apk/$variant")
            val buildConfig = layout.buildDirectory.dir("generated/source/buildConfig/$variant")
            val secrets =
                localProperties.stringPropertyNames()
                    .filter { it.contains("KEY", ignoreCase = true) }
                    .mapNotNull { localProperties.getProperty(it)?.trim()?.takeIf { v -> v.length >= 16 } }
            doLast {
                val apks = apkDir.get().asFile.walkTopDown().filter { it.extension == "apk" }.toList()
                if (apks.isEmpty()) throw GradleException("No $variant APK found. Run assemble$cap first.")
                // Only the debug build type has a key field (DEV_YOUTUBE_KEY); this build must have none.
                val configs = buildConfig.get().asFile.walkTopDown().filter { it.name == "BuildConfig.java" }.toList()
                if (configs.isEmpty()) throw GradleException("No $variant BuildConfig found.")
                if (configs.any { Regex("\\bString\\s+\\w*KEY\\w*\\s*=").containsMatchIn(it.readText()) }) {
                    throw GradleException("The $variant BuildConfig has a key field. Only debug may have one.")
                }
                val patterns = listOf(Regex("AIza[0-9A-Za-z_-]{30,}"), Regex("sk-[A-Za-z0-9_-]{20,}"))
                var hits = 0
                var entries = 0
                apks.forEach { apk ->
                    ZipFile(apk).use { zip ->
                        zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
                            entries++
                            val bytes = zip.getInputStream(entry).use { it.readBytes() }
                            // Dex and XML strings are ASCII/UTF-8; resources.arsc may hold UTF-16.
                            val texts = listOf(String(bytes, Charsets.ISO_8859_1), String(bytes, Charsets.UTF_16LE))
                            val found =
                                texts.any { text ->
                                    patterns.any { it.containsMatchIn(text) } ||
                                        secrets.any { text.contains(it) }
                                }
                            if (found) {
                                hits++
                                logger.error("A key-like string is in ${apk.name}!${entry.name} (not printed).")
                            }
                        }
                    }
                }
                if (hits > 0) throw GradleException("$hits file(s) in the $variant APK contain a key. Do not share it.")
                logger.lifecycle(
                    "verify${cap}HasNoKey: no key field in BuildConfig; ${apks.size} APK, $entries files scanned, " +
                        "0 keys (checked AIza..., sk-... and ${secrets.size} local.properties key value(s))."
                )
            }
        }
    tasks.matching { it.name == "assemble$cap" }.configureEach { finalizedBy(check) }
}
registerNoKeyCheck("release")
registerNoKeyCheck("staging")
registerNoKeyCheck("releaseMove")

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.tink.android)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    debugImplementation(libs.okhttp.logging)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.youtube.player)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.turbine)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.androidx.work.testing)
    kspAndroidTest(libs.hilt.compiler)
}
