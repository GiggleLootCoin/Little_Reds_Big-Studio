import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
}

fun readEnvValue(key: String): String {
    val envValue = System.getenv(key)
    if (!envValue.isNullOrBlank()) return envValue.trim()
    val envFile = rootProject.file(".env")
    if (envFile.exists()) {
        val props = Properties()
        envFile.inputStream().use { props.load(it) }
        val fileValue = props.getProperty(key)
        if (!fileValue.isNullOrBlank()) return fileValue.trim().trim('"')
    }
    return ""
}

val supabaseUrl = readEnvValue("SUPABASE_URL").ifBlank { readEnvValue("VITE_SUPABASE_URL") }
val supabaseKey = readEnvValue("SUPABASE_PUBLISHABLE_KEY").ifBlank {
    readEnvValue("VITE_SUPABASE_PUBLISHABLE_KEY")
}

fun escapeBuildConfigString(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\r", "\\r")
        .replace("\n", "\\n")

android {
    namespace = "com.littleredbigstudio"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.littleredbigstudio"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"

        buildConfigField("String", "SUPABASE_URL", "\"${escapeBuildConfigString(supabaseUrl)}\"")
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"${escapeBuildConfigString(supabaseKey)}\"",
        )
    }

    val debugKeystoreFile = rootProject.file("debug.keystore")
    val releaseStorePath = readEnvValue("ANDROID_RELEASE_KEYSTORE_PATH")
        .ifBlank { readEnvValue("RELEASE_STORE_FILE") }
    val releaseStorePassword = readEnvValue("ANDROID_RELEASE_KEYSTORE_PASSWORD")
        .ifBlank { readEnvValue("RELEASE_STORE_PASSWORD") }
    val releaseKeyAlias = readEnvValue("ANDROID_RELEASE_KEY_ALIAS")
        .ifBlank { readEnvValue("RELEASE_KEY_ALIAS") }
    val releaseKeyPassword = readEnvValue("ANDROID_RELEASE_KEY_PASSWORD")
        .ifBlank { readEnvValue("RELEASE_KEY_PASSWORD") }
    val hasReleaseSigning = releaseStorePath.isNotBlank() &&
        file(releaseStorePath).exists() &&
        releaseStorePassword.isNotBlank() &&
        releaseKeyAlias.isNotBlank() &&
        releaseKeyPassword.isNotBlank()

    signingConfigs {
        if (debugKeystoreFile.exists()) {
            create("debugConfig") {
                storeFile = debugKeystoreFile
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isDebuggable = true
            if (debugKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("debugConfig")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth) {
        version {
            strictly("24.0.1")
        }
    }
    implementation(libs.firebase.appcheck.recaptcha)
    implementation(libs.firebase.appcheck.debug)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
