// Debug-only test helpers (tasks 025 K and 032 G): an app that offers wallpapers, a second launcher in a bright color, and an empty app that only
// carries a package name. Never part of the launcher APK.
plugins { id("com.android.application") }

@Suppress("UNCHECKED_CAST") val devKey = rootProject.extra["devKey"] as (String) -> Pair<File, String>

android {
    namespace = "dev.cleanroom.helpers"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    flavorDimensions += "what"
    productFlavors {
        create("wallpapers") { applicationId = "dev.cleanroom.wallpapers" }
        create("bright") { applicationId = "dev.cleanroom.brighthome" }
        create("screenoff") { applicationId = "com.zst.xposed.screenoffanimation" }
    }
    signingConfigs {
        create("shared") {
            val (store, word) = devKey("shared")
            storeFile = store; storePassword = word; keyAlias = "shared"; keyPassword = word
        }
    }
    buildTypes { debug { signingConfig = signingConfigs.getByName("shared") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
