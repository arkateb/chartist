plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Fixed signing key (v1.7): every CI build used to sign with a fresh random
// debug key, so updates conflicted with the installed package. The keystore
// is committed base64-encoded (app/keystore.b64, JKS, alias "chartist",
// password "chartist123" — personal app, kept in repo on purpose so the
// signature never changes) and decoded here at configuration time. Both
// debug and release use it, so updates always install over the previous
// version. One-time note: switching from the old random debug key to this
// fixed key required uninstalling the old version once.
val fixedKeystoreFile: java.io.File = run {
    val b64 = file("keystore.b64").readText().replace(Regex("\\s"), "")
    val bytes = java.util.Base64.getDecoder().decode(b64)
    val out = java.io.File(projectDir, "build/chartist-fixed.jks")
    out.parentFile.mkdirs()
    if (!out.exists() || !out.readBytes().contentEquals(bytes)) out.writeBytes(bytes)
    out
}

android {
    namespace = "com.arash.chartist"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arash.chartist"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.7"
    }
    signingConfigs {
        // Override the debug config itself with the fixed key: assembleDebug
        // (what CI builds) then always signs with the same key.
        getByName("debug") {
            storeFile = fixedKeystoreFile
            storeType = "JKS"
            storePassword = "chartist123"
            keyAlias = "chartist"
            keyPassword = "chartist123"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
