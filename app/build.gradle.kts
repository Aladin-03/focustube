import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

// The YouTube key comes from local.properties (git-ignored), or the YOUTUBE_API_KEY
// environment variable. It is never committed. See README.md.
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.isFile) file.inputStream().use { load(it) }
    }
val youtubeApiKey: String =
    localProperties
        .getProperty("YOUTUBE_API_KEY")
        ?.trim()
        .orEmpty()
        .ifEmpty { providers.environmentVariable("YOUTUBE_API_KEY").orNull?.trim().orEmpty() }

if (youtubeApiKey.isEmpty()) {
    logger.warn(
        "WARNING: YOUTUBE_API_KEY is missing from local.properties. " +
            "Debug builds use an empty key and YouTube features will show \"YouTube key missing\". " +
            "Release builds will fail until the key is added."
    )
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

        val escapedKey = youtubeApiKey.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "YOUTUBE_API_KEY", "\"$escapedKey\"")
    }

    buildTypes {
        release {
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

// Release builds must carry a real key; debug builds only warn (see above).
val checkYoutubeKey =
    tasks.register("checkYoutubeKey") {
        val hasKey = youtubeApiKey.isNotEmpty()
        doLast {
            if (!hasKey) {
                throw GradleException(
                    "YOUTUBE_API_KEY is missing. Add YOUTUBE_API_KEY=... to local.properties before building a release."
                )
            }
        }
    }
tasks.matching {
    it.name == "preReleaseBuild" || it.name == "preStagingBuild"
}.configureEach { dependsOn(checkYoutubeKey) }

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
