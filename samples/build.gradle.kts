// Tiny test apps for visual checks on the emulator: one flavor per label (see docs/BUILDING.md and docs/history/STATUS-r1-r14.md).
plugins { id("com.android.application") }

val labels = listOf(
    "Alarm", "Äpfel", "Bank", "Calendar", "Camera", "Clock", "Contacts", "Dropbox", "Éclair", "Files",
    "Gallery", "Google Maps", "Hue", "Ícone", "Jotter", "Kalender", "Lyrics", "Mail", "Notes", "Ölmühle",
    "Podcasts", "Quiz", "Radio", "Spotify", "Taxi", "Übersicht", "Video", "Weather", "Xylophone", "Yoga",
    "Zoom", "1Password", "2048", "7 Minutes", "Яндекс", "Ångström", "Zebra", "Banking Pro", "Sudoku", "Notes Plus",
    "Chess", "Maps Lite", "Photos", "Recorder", "Torch", "Wallet", "Translate", "News", "Sketch", "Timer",
)

val palette = listOf("#E57373", "#64B5F6", "#81C784", "#FFB74D", "#BA68C8", "#4DB6AC", "#F06292", "#A1887F")

@Suppress("UNCHECKED_CAST") val devKey = rootProject.extra["devKey"] as (String) -> Pair<File, String>

android {
    namespace = "dev.cleanroom.sample"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.sample"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    flavorDimensions += "app"
    productFlavors {
        labels.forEachIndexed { i, label ->
            create("s%02d".format(i)) {
                dimension = "app"
                applicationIdSuffix = ".s%02d".format(i)
                resValue("string", "app_label", label)
                // Distinct icon color per app.
                resValue("color", "icon_bg", palette[i % palette.size])
            }
        }
    }
    // Extra flavors (see docs/history/worker-notes/fixes.md): "many" = 130 launcher aliases in one APK (cold-start load test),
    // "storehost" = fake store whose filter names scheme market + host search (package-visibility test).
    productFlavors {
        create("many") { dimension = "app"; applicationIdSuffix = ".many"; resValue("string", "app_label", "Many"); resValue("color", "icon_bg", "#78909C") }
        create("storehost") { dimension = "app"; applicationIdSuffix = ".storehost"; resValue("string", "app_label", "Fake Store"); resValue("color", "icon_bg", "#FFD54F") }
    }
    // "webA", "webB": two test browsers handling https views and the web-search action (task 003 T50).
    productFlavors {
        create("webA") { dimension = "app"; applicationIdSuffix = ".webA"; resValue("string", "app_label", "Test Browser A"); resValue("color", "icon_bg", "#EF5350") }
        create("webB") { dimension = "app"; applicationIdSuffix = ".webB"; resValue("string", "app_label", "Test Browser B"); resValue("color", "icon_bg", "#42A5F5") }
    }
    // Task 035 F: an app that takes GitHub's addresses without being a browser (src/hub).
    productFlavors {
        create("hub") { dimension = "app"; applicationIdSuffix = ".hub"; resValue("string", "app_label", "Hub Reader"); resValue("color", "icon_bg", "#8D6E63") }
    }
    // Labels that start with a symbol (QA r9 visual 4: "#Tags" must not turn into "Tags#" in right-to-left rows).
    productFlavors {
        create("tags") { dimension = "app"; applicationIdSuffix = ".tags"; resValue("string", "app_label", "#Tags"); resValue("color", "icon_bg", "#26A69A") }
        create("athome") { dimension = "app"; applicationIdSuffix = ".athome"; resValue("string", "app_label", "@Home"); resValue("color", "icon_bg", "#7E57C2") }
    }
    // "bulk1..3": 160 launcher activities each (tools/gen-bulk.sh), for the cold-start tests with about 1,100 rows.
    productFlavors {
        for (n in 1..3) create("bulk$n") { dimension = "app"; applicationIdSuffix = ".bulk$n"; resValue("string", "app_label", "Bulk $n"); resValue("color", "icon_bg", "#5C6BC0") }
    }
    // Task 010 B3: "Monogram" has an adaptive icon with a monochrome layer and no test-pack row.
    productFlavors {
        create("mono") { dimension = "app"; applicationIdSuffix = ".mono"; resValue("string", "app_label", "Monogram"); resValue("color", "icon_bg", "#00897B") }
        // Task 021 T6a: a long name in the results.
        create("longname") { dimension = "app"; applicationIdSuffix = ".longname"; resValue("string", "app_label", "Weather and Calendar"); resValue("color", "icon_bg", "#26A69A") }
    }
    // Task 024 H: two apps that answer the weather category (src/category/weather.xml).
    productFlavors {
        create("weatherA") { dimension = "app"; applicationIdSuffix = ".weatherA"; resValue("string", "app_label", "Clear Skies"); resValue("color", "icon_bg", "#29B6F6") }
        create("weatherB") { dimension = "app"; applicationIdSuffix = ".weatherB"; resValue("string", "app_label", "Rain Radar"); resValue("color", "icon_bg", "#3949AB") }
    }
    // Answer 021: "Multi", an app with the entries One, Two and Three, and two updates of it without some of them (src/entries).
    productFlavors {
        for (n in listOf("multi", "multiWithoutOne", "multiOnlyThree")) create(n) { dimension = "app"; applicationIdSuffix = ".multi"; resValue("string", "app_label", "Multi"); resValue("color", "icon_bg", "#8D6E63") }
    }
    // Task 027: "Shapes", one app with an entry and an icon for each shape the dot button measures (src/shapes).
    productFlavors {
        create("shapes") { dimension = "app"; applicationIdSuffix = ".shapes"; resValue("string", "app_label", "Shapes"); resValue("color", "icon_bg", "#5E35B1") }
    }
    // Task 013 C: declared categories (android:appCategory), for the generic icon by category. The test packs leave these
    // apps out (Contacts, Radio, Video, Sudoku, Notes Plus, Maps Lite, Photos, Translate, News); the other samples declare none.
    sourceSets {
        listOf("social" to "s06", "audio" to "s22", "video" to "s26", "game" to "s38", "productivity" to "s39", "maps" to "s41", "image" to "s42", "accessibility" to "s46", "news" to "s47")
            .forEach { (category, flavor) -> getByName(flavor).manifest.srcFile("src/category/$category.xml") }
        for ((flavor, file) in listOf("multi" to "all", "multiWithoutOne" to "withoutOne", "multiOnlyThree" to "onlyThree")) getByName(flavor).manifest.srcFile("src/entries/$file.xml")
        listOf("weatherA", "weatherB").forEach { getByName(it).manifest.srcFile("src/category/weather.xml") }
    }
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
    buildFeatures { resValues = true }
    lint { abortOnError = false }
}
