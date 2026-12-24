// Task 010 F1: test icon packs (debug helpers, never shipped). One flavor per pack; all share the line art in src/main
// (tools/gen-testpack-art.py), stroked in each flavor's @color/line. Packages light, dark, daynight and you form one
// family (the launcher's debug family table). See docs/BUILDING.md "Icon packs".
plugins { id("com.android.application") }

val testId = "dev.cleanroom.testpack"

abstract class BigAppfilter : DefaultTask() {
    @get:OutputDirectory abstract val outDir: DirectoryProperty
    @get:Input abstract val rows: Property<Int>
    @TaskAction fun run() {
        // A synthetic appfilter the size of Arcticons' (about 51,000 rows) for measuring the read time; made-up components,
        // with the sample apps' rows spread through it and the Calendar sample's calendar row at the very end.
        val dir = outDir.get().asFile.resolve("xml"); dir.mkdirs()
        val names = listOf("ic_alarm", "ic_camera", "ic_clock", "ic_gallery", "ic_mail", "ic_notes", "ic_taxi", "ic_gear", "ic_phone", "ic_browser")
        val real = listOf("s00" to "ic_alarm", "s04" to "ic_camera", "s05" to "ic_clock", "s10" to "ic_gallery", "s17" to "ic_mail",
            "s18" to "ic_notes", "s24" to "ic_taxi", "s30" to "ic_browser", "s40" to "ic_gear", "s47" to "ic_notes")
        val n = rows.get()
        val sb = StringBuilder(n * 110)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        val step = n / (real.size + 1)
        var r = 0
        for (i in 0 until n) {
            if (i > 0 && i % step == 0 && r < real.size) {
                val (s, d) = real[r++]
                sb.append("    <item component=\"ComponentInfo{dev.cleanroom.sample.").append(s).append("/android.app.Activity}\" drawable=\"").append(d).append("\" />\n")
            }
            sb.append("    <item component=\"ComponentInfo{org.example.app").append(i).append("/org.example.app").append(i)
                .append(".MainActivity}\" drawable=\"").append(names[i % names.size]).append("\" />\n")
        }
        sb.append("    <calendar component=\"ComponentInfo{dev.cleanroom.sample.s03/android.app.Activity}\" prefix=\"cal_\" />\n</resources>\n")
        dir.resolve("appfilter.xml").writeText(sb.toString())
    }
}

val bigAppfilter = tasks.register<BigAppfilter>("bigAppfilter") {
    outDir.set(layout.buildDirectory.dir("generated/bigAppfilter"))
    rows.set(51_000)
}

android {
    namespace = "dev.cleanroom.testpack"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = testId; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    signingConfigs {
        // The test key: debug builds of the launcher accept its certificate in the install checks (010 D3), release builds do not.
        create("testpack") {
            storeFile = rootProject.file("keystore/testpack.keystore")
            storePassword = "android"; keyAlias = "testpack"; keyPassword = "android"
        }
        // A second test key that is never accepted (D3 item 4; the store-signed case of D5).
        create("other") {
            storeFile = rootProject.file("keystore/testpack-other.keystore")
            storePassword = "android"; keyAlias = "other"; keyPassword = "android"
        }
    }
    flavorDimensions += "pack"
    productFlavors {
        create("light") { dimension = "pack"; applicationId = "$testId.light"; resValue("string", "pack_label", "Test Lines Light") }
        create("lightNew") { dimension = "pack"; applicationId = "$testId.light"; versionCode = 2; versionName = "2"; resValue("string", "pack_label", "Test Lines Light") }
        create("lightOtherKey") { dimension = "pack"; applicationId = "$testId.light"; versionCode = 3; versionName = "3-store"; resValue("string", "pack_label", "Test Lines Light"); signingConfig = signingConfigs.getByName("other") }
        create("dark") { dimension = "pack"; applicationId = "$testId.dark"; resValue("string", "pack_label", "Test Lines Dark") }
        create("daynight") { dimension = "pack"; applicationId = "$testId.daynight"; minSdk = 29; resValue("string", "pack_label", "Test Lines Day Night") }
        create("adaptive") { dimension = "pack"; applicationId = "$testId.you"; resValue("string", "pack_label", "Test Adaptive Palette") }
        create("big") { dimension = "pack"; applicationId = "$testId.big"; resValue("string", "pack_label", "Test Big Appfilter") }
    }
    buildTypes {
        debug { signingConfig = null }
        release { signingConfig = null }
    }
    buildFeatures { resValues = true }
    lint { abortOnError = false }
}

// Flavors without their own signing config use the accepted test key (a build type's config would win over the flavor's).

android.productFlavors.configureEach { if (signingConfig == null) signingConfig = android.signingConfigs.getByName("testpack") }

androidComponents {
    onVariants(selector().withFlavor("pack" to "big")) { v ->
        v.sources.res?.addGeneratedSourceDirectory(bigAppfilter, BigAppfilter::outDir)
    }
}
