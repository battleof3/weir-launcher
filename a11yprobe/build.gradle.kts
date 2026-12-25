// Debug-only accessibility-service probe: logs events and nodes like a screen reader would (tag A11YP). Never part of the launcher APK.
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

@Suppress("UNCHECKED_CAST") val devKey = rootProject.extra["devKey"] as (String) -> Pair<File, String>

android {
    namespace = "dev.cleanroom.a11yprobe"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.a11yprobe"; minSdk = 30; targetSdk = 34; versionCode = 1; versionName = "1" }
    signingConfigs {
        // The development key of this machine (root build.gradle.kts), shared by every module, so each APK installs over the previous one.
        create("shared") {
            val (store, word) = devKey("shared")
            storeFile = store; storePassword = word; keyAlias = "shared"; keyPassword = word
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("shared") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
