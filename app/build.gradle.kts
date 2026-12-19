plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing is read from gradle properties / environment so no keystore
// or password is committed to the repo:
//   CHARTIST_KEYSTORE (path), CHARTIST_KEYSTORE_PASSWORD,
//   CHARTIST_KEY_ALIAS, CHARTIST_KEY_PASSWORD
// Without them, builds fall back to the debug key (sideloading still works,
// Play Protect may warn because the app is outside the Play Store).
val keystorePath: String? = (project.findProperty("CHARTIST_KEYSTORE") as String?)
    ?: System.getenv("CHARTIST_KEYSTORE")
val hasReleaseKey = !keystorePath.isNullOrBlank() && file(keystorePath).exists()

android {
    namespace = "com.arash.chartist"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arash.chartist"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3"
    }
    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = (project.findProperty("CHARTIST_KEYSTORE_PASSWORD") as String?)
                    ?: System.getenv("CHARTIST_KEYSTORE_PASSWORD")
                keyAlias = (project.findProperty("CHARTIST_KEY_ALIAS") as String?)
                    ?: System.getenv("CHARTIST_KEY_ALIAS")
                keyPassword = (project.findProperty("CHARTIST_KEY_PASSWORD") as String?)
                    ?: System.getenv("CHARTIST_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release")
                else signingConfigs.getByName("debug")
        }
        debug {
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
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
