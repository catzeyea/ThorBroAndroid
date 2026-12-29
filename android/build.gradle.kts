import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

/**
 * The release key, from environment variables or the untracked file `signing.properties` in the
 * repository root (see docs/BUILD.md, "Release signing"). Nothing secret is in git. Without a key, the release APK
 * stays unsigned, so a build with the wrong key can never be published by mistake.
 */
data class ReleaseKey(val storeFile: File, val storePassword: String, val keyAlias: String, val keyPassword: String)

fun releaseKey(): ReleaseKey? {
    val file = rootProject.file("signing.properties")
    val props = Properties().apply { if (file.isFile) file.inputStream().use { load(it) } }
    fun value(env: String, key: String): String? = System.getenv(env)?.takeIf { it.isNotBlank() } ?: props.getProperty(key)?.takeIf { it.isNotBlank() }
    val store = value("THORBRO_KEYSTORE", "storeFile") ?: return null
    return ReleaseKey(
        storeFile = File(store),
        storePassword = value("THORBRO_KEYSTORE_PASSWORD", "storePassword") ?: return null,
        keyAlias = value("THORBRO_KEY_ALIAS", "keyAlias") ?: return null,
        keyPassword = value("THORBRO_KEY_PASSWORD", "keyPassword") ?: return null,
    )
}

val releaseKey = releaseKey()
if (releaseKey == null) {
    logger.warn("ThorBro: no release key (signing.properties or THORBRO_KEYSTORE…), the release APK will be UNSIGNED.")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

android {
    // namespace = Kotlin package where the generated R class lives.
    // applicationId = the app's unique ID on the device (used by adb and `am start -n`).
    namespace = "dev.catzeyea.thorbro.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.catzeyea.thorbro"
        // The Thor runs Android 13 = API 33.
        minSdk = 33
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // CI builds (nightly and release) pass THORBRO_VERSION_CODE (minutes since 1970), so every
        // build is newer than the one before and `adb install -r` / the system installer accept it as
        // an update. THORBRO_VERSION_SUFFIX ("+<commit>") tells ThorBro (PC) which commit a nightly is.
        versionCode = System.getenv("THORBRO_VERSION_CODE")?.toIntOrNull() ?: 3
        versionName = "0.3.0" + (System.getenv("THORBRO_VERSION_SUFFIX") ?: "")
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = releaseKey.storeFile
                storePassword = releaseKey.storePassword
                keyAlias = releaseKey.keyAlias
                keyPassword = releaseKey.keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // The dedicated release key (since 0.2.0). Android only installs an update signed with the
            // same key as the installed app, so this key must never change or get lost.
            signingConfig = if (releaseKey != null) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)
    // Unpacks .7z (and zip) in the scan.
    implementation(libs.commons.compress)
    implementation(libs.xz)

    // Local unit tests (run on the PC's JVM, no device needed): ./gradlew :android:testDebugUnitTest
    testImplementation(libs.junit)
}
