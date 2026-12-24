plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Application id and app name each live in exactly one place: here and res/values/strings.xml.
val appId = "dev.cleanroom.launcher"

android {
    // The launcher's own languages. The libraries' texts in 80 others would only take room, more with every new string.
    androidResources { localeFilters += listOf("en", "en-rGB", "iw") }
    namespace = "dev.cleanroom.launcher"
    compileSdk = 36
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.4.0"
        // Message search (READ_SMS) can be left out: ./gradlew assembleDebug -PnoSms. The setting is then hidden.
        val sms = !project.hasProperty("noSms")
        buildConfigField("boolean", "SMS_SEARCH", sms.toString())
        // Task 010 D7: the Arcticons installer can be left out: ./gradlew assembleDebug -PnoInstaller (no install permission, no
        // download code, no requests to GitHub; Get Arcticons then opens F-Droid). The default build includes it.
        buildConfigField("boolean", "INSTALLER", (!project.hasProperty("noInstaller")).toString())
        // Task 008 B3: steps and screen time can be left out the same way: -PnoSteps, -PnoScreenTime (their settings then say so).
        buildConfigField("boolean", "STEPS", (!project.hasProperty("noSteps")).toString())
        buildConfigField("boolean", "SCREEN_TIME", (!project.hasProperty("noScreenTime")).toString())
        // Task 005 B3: the project's address in the weather requests' User-Agent (the services' identification rule).
        val projectUrl = (project.findProperty("projectUrl") as String?) ?: "https://example.org/weir" // placeholder until the owner names the project page (docs/QUESTIONS.md)
        buildConfigField("String", "PROJECT_URL", "\"$projectUrl\"")
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        // One throwaway development key for every build of every module, so each APK installs over the previous one.
        create("shared") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android"
        }
    }
    buildTypes {
        // Debug builds may reach the local weather stand-in over http (res/xml/net_debug.xml); release builds: https only.
        debug { signingConfig = signingConfigs.getByName("shared"); manifestPlaceholders["netConfig"] = "@xml/net_debug" }
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("shared"); manifestPlaceholders["netConfig"] = "@xml/net_release" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets {
        // READ_SMS and the install permission live in a manifest overlay so a build can leave them out (-PnoSms, -PnoInstaller).
        val installer = !project.hasProperty("noInstaller")
        val overlay = "src/overlay/" + (if (project.hasProperty("noSms")) "nosms" else "sms") + "-" + (if (installer) "installer" else "noinstaller") + "/AndroidManifest.xml"
        getByName("debug").manifest.srcFile(overlay)
        getByName("release").manifest.srcFile(overlay)
        getByName("main").java.srcDir("src/main/kotlin")
        // Task 010 D7: the installer's code exists only in builds with it.
        getByName("main").java.srcDir(if (installer) "src/installer/kotlin" else "src/noinstaller/kotlin")
        getByName("debug").java.srcDir("src/debug/kotlin")
        getByName("release").java.srcDir("src/release/kotlin")
        getByName("test").java.srcDir("src/test/kotlin")
        if (installer) getByName("test").java.srcDir("src/testInstaller/kotlin")
    }
    // Task 008: the bundled font is read in place (memory-mapped), not unpacked.
    testOptions { unitTests.all { it.maxParallelForks = 4 } }
    androidResources { noCompress += "ttf" }
    lint { abortOnError = true; disable += "MissingTranslation" } // en-rGB overrides only the few strings that differ
    testOptions { unitTests { isReturnDefaultValues = true; all { it.maxParallelForks = 3; it.maxHeapSize = "512m" } } }
}

// Task 008 B3: the permissions of steps and screen time live in their own manifest overlays, added unless left out.
androidComponents {
    // Debug builds run straight from the APK (nothing is compiled ahead), so compressed code is unpacked at every process start and
    // cold start grew with the code. Stored uncompressed it is mapped instead. Release builds are compiled at install and stay small.
    onVariants(selector().withBuildType("debug")) { v ->
        v.packaging.dex.useLegacyPackaging.set(false)
        // The debug-only components (the strip command): the debug source set's own manifest is taken by the overlay above.
        v.sources.manifests.addStaticManifestFile("src/debug/AndroidManifest.xml")
    }
    onVariants { v ->
        if (!project.hasProperty("noSteps")) v.sources.manifests.addStaticManifestFile("src/steps/AndroidManifest.xml")
        if (!project.hasProperty("noScreenTime")) v.sources.manifests.addStaticManifestFile("src/screentime/AndroidManifest.xml")
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":color")) // task 014 D2: hue, chroma and tone (theme/Legibility.kt)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // the platform's org.json is a stub in local unit tests
}

// Task 007 B2 / T9: the theme check (NoHardcodedLookTest) also runs with every assemble, so a color, font family or corner
// radius spelled out outside the theme definitions fails the build itself, not only the unit-test run.
val lookCheck = tasks.register<Test>("lookCheck") {
    description = "Fails when a color, a font family or a corner radius is hard-coded outside the theme definitions."
    group = "verification"
    val unit = tasks.getByName<Test>("testDebugUnitTest")
    testClassesDirs = unit.testClassesDirs
    classpath = unit.classpath
    workingDir = unit.workingDir
    filter.includeTestsMatching("dev.cleanroom.launcher.theme.NoHardcodedLookTest")
}
tasks.matching { it.name == "assembleDebug" || it.name == "assembleRelease" }.configureEach { dependsOn(lookCheck) }
