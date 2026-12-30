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

abstract class HugeCatalog : DefaultTask() {
    @get:OutputDirectory abstract val outDir: DirectoryProperty
    @TaskAction fun run() {
        // Task 013 C: 16,000 drawables under 13 headings, 17,000 catalog rows. Each drawable is only a name (a resource
        // alias of one of the line glyphs), so the pack builds quickly and stays small.
        val first = ("amber azure basic bold brass bright calm cedar clay coral crisp dusk ember faint fern flint frost glad gold green " +
            "hazel indigo iron ivory jade keen lemon lilac mint moss navy ochre olive pearl plum quiet rose rust sage teal").split(" ")
        val second = ("anchor arch badge bell boat book bridge brush cabin candle cart chair cloud comb compass cup desk door drum fan " +
            "flag fork gate globe hammer harp hat horn key kite lamp leaf lens map mask oar pen ring rope tent").split(" ")
        val glyphs = listOf("alarm", "browser", "camera", "clock", "gallery", "gear", "mail", "notes", "phone", "taxi")
        val names = (0 until 16_000).map { i -> "${first[i % 40]}_${second[i / 40 % 40]}_${i / 1600}" }
        val values = outDir.get().asFile.resolve("values").apply { mkdirs() }
        val xml = outDir.get().asFile.resolve("xml").apply { mkdirs() }
        values.resolve("aliases.xml").writeText(buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
            names.forEachIndexed { i, n -> append("    <drawable name=\"$n\">@drawable/line_${glyphs[i % glyphs.size]}</drawable>\n") }
            append("</resources>\n")
        })
        val headings = listOf("New", "Accessories", "Books", "Communication", "Design", "Education", "Finance", "Games",
            "Health", "Media", "Productivity", "Tools", "Travel")
        xml.resolve("drawable.xml").writeText(buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n    <version>1</version>\n")
            headings.forEachIndexed { h, title ->
                append("    <category title=\"$title\" />\n")
                // "New" repeats every 16th icon (1,000 rows); the other twelve headings share all 16,000.
                val rows = if (h == 0) (0 until 1000).map { it * 16 } else ((h - 1) * 16_000 / 12 until h * 16_000 / 12).toList()
                rows.forEach { append("    <item drawable=\"${names[it]}\" />\n") }
            }
            append("</resources>\n")
        })
        xml.resolve("appfilter.xml").writeText(buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
            listOf("s00" to names[0], "s04" to names[1602], "s17" to names[3206]).forEach { (s, d) ->
                append("    <item component=\"ComponentInfo{dev.cleanroom.sample.$s/android.app.Activity}\" drawable=\"$d\" />\n")
            }
            append("</resources>\n")
        })
    }
}

val hugeCatalog = tasks.register<HugeCatalog>("hugeCatalog") {
    outDir.set(layout.buildDirectory.dir("generated/hugeCatalog"))
}

val bigAppfilter = tasks.register<BigAppfilter>("bigAppfilter") {
    outDir.set(layout.buildDirectory.dir("generated/bigAppfilter"))
    rows.set(51_000)
}

@Suppress("UNCHECKED_CAST") val devKey = rootProject.extra["devKey"] as (String) -> Pair<File, String>

android {
    namespace = "dev.cleanroom.testpack"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = testId; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    signingConfigs {
        // The test keys are made on this machine (root build.gradle.kts). Debug builds of the launcher accept its certificate in the install checks (010 D3), release builds do not.
        create("testpack") {
            val (store, word) = devKey("testpack")
            storeFile = store; storePassword = word; keyAlias = "testpack"; keyPassword = word
        }
        // A second test key that is never accepted (D3 item 4; the store-signed case of D5).
        create("other") {
            val (store, word) = devKey("testpack-other")
            storeFile = store; storePassword = word; keyAlias = "testpack-other"; keyPassword = word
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
        create("colors") { dimension = "pack"; applicationId = "$testId.colors"; resValue("string", "pack_label", "Test Many Colors") }
        create("big") { dimension = "pack"; applicationId = "$testId.big"; resValue("string", "pack_label", "Test Big Appfilter") }
        create("sizes") { dimension = "pack"; applicationId = "$testId.sizes"; resValue("string", "pack_label", "Test Sizes") }
        create("huge") { dimension = "pack"; applicationId = "$testId.huge"; resValue("string", "pack_label", "Test Huge Catalog") }
    }
    // Task 013 C. Camera's drawable is in every pack that maps it except lightNew, the update that drops it. The shapes and
    // the catalog belong to the three light builds; daynight carries its catalog only as assets/drawable.xml.
    sourceSets {
        for (f in listOf("light", "lightOtherKey", "dark", "daynight", "big")) getByName(f).res.srcDir("src/camera/res")
        for (f in listOf("light", "lightNew", "lightOtherKey", "daynight")) getByName(f).res.srcDir("src/shapes/res")
        for (f in listOf("light", "lightOtherKey")) getByName(f).res.srcDir("src/catalog/res")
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
    beforeVariants(selector().withBuildType("release")) { it.enable = false } // helpers: never released, and no release is signed with a development key
    onVariants(selector().withFlavor("pack" to "big")) { v ->
        v.sources.res?.addGeneratedSourceDirectory(bigAppfilter, BigAppfilter::outDir)
    }
    onVariants(selector().withFlavor("pack" to "huge")) { v ->
        v.sources.res?.addGeneratedSourceDirectory(hugeCatalog, HugeCatalog::outDir)
    }
}
