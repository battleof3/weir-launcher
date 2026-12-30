// Task 030 item 2: small calendar apps that declare their screens in different ways (debug only, never part of the launcher APK). See docs/BUILDING.md.
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

@Suppress("UNCHECKED_CAST") val devKey = rootProject.extra["devKey"] as (String) -> Pair<File, String>

android {
    namespace = "dev.cleanroom.daybook"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.daybook"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    flavorDimensions += "way"
    productFlavors { for (n in listOf("apart", "forward", "once", "ontop", "ontopone", "nostart", "refuses")) create(n) { dimension = "way"; applicationIdSuffix = ".$n" } }
    signingConfigs {
        create("shared") {
            val (store, word) = devKey("shared")
            storeFile = store; storePassword = word; keyAlias = "shared"; keyPassword = word
        }
    }
    buildTypes { debug { signingConfig = signingConfigs.getByName("shared") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
