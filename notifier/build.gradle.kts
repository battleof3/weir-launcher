// Debug-only test notifier app (drives the notification acceptance criteria). Never part of the launcher APK.
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "dev.cleanroom.notifier"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.notifier" + (project.findProperty("notifierSuffix")?.let { ".$it" } ?: ""); minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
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
