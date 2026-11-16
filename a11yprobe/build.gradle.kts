// Debug-only accessibility-service probe: logs events and nodes like a screen reader would (tag A11YP). Never part of the launcher APK.
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "dev.cleanroom.a11yprobe"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.a11yprobe"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    signingConfigs {
        // One throwaway development key for every build of every module, so each APK installs over the previous one.
        create("shared") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("shared") }
        release { signingConfig = signingConfigs.getByName("shared") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
