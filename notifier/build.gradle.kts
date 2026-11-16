// Debug-only test notifier app (drives the notification acceptance criteria). Never part of the launcher APK.
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "dev.cleanroom.notifier"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.notifier"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
