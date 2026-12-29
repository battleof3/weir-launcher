// Debug-only widget helpers (task 024 H), never part of the launcher: "Six Widgets" (flavor six, one widget per kind of preview) and
// twenty small apps with three widgets each (bulk01..bulk20) to fill the picker. See docs/BUILDING.md.
plugins { id("com.android.application") }

// App name, the names of its three widgets, its color.
val bulk = listOf(
    listOf("Amber Recipes", "Dinner idea", "Shopping list", "Week of meals", "#FFA000"),
    listOf("Birch Budget", "Balance", "Spending ring", "Month overview", "#6D4C41"),
    listOf("Cedar Steps", "Step count", "Daily goal", "Week chart", "#2E7D32"),
    listOf("Delta Transit", "Next bus", "Saved stops", "Departure board", "#1565C0"),
    listOf("Ember Timer", "Quick timer", "Stopwatch face", "Interval set", "#D84315"),
    listOf("Fern Garden", "Watering", "Plant of the day", "Garden plan", "#558B2F"),
    listOf("Glacier Tides", "High tide", "Moon phase", "Tide table", "#0097A7"),
    listOf("Harbor Notes", "Quick note", "Pinned note", "Note stack", "#455A64"),
    listOf("Iris Photos", "One photo", "Memory frame", "Photo strip", "#8E24AA"),
    listOf("Juniper Books", "Current page", "Reading streak", "Shelf", "#00695C"),
    listOf("Kite Weather", "Right now", "Wind rose", "Five days", "#0288D1"),
    listOf("Lumen Lights", "Light switch", "Room scenes", "Whole home", "#F9A825"),
    listOf("Mosaic Music", "Play button", "Now playing", "Recent albums", "#C2185B"),
    listOf("Nimbus Tasks", "Add task", "Today", "Project list", "#5E35B1"),
    listOf("Orchard Diary", "Mood check", "Today\\'s entry", "Month of moods", "#C62828"),
    listOf("Pebble Water", "One glass", "Water level", "Week of water", "#039BE5"),
    listOf("Quartz Clocks", "Small dial", "Two cities", "World times", "#37474F"),
    listOf("Ridge Trails", "Trail marker", "Distance", "Elevation", "#795548"),
    listOf("Tundra Sleep", "Bedtime", "Last night", "Sleep week", "#283593"),
    listOf("Willow Words", "Word today", "Review cards", "Progress board", "#00897B"),
)

@Suppress("UNCHECKED_CAST") val devKey = rootProject.extra["devKey"] as (String) -> Pair<File, String>

android {
    namespace = "dev.cleanroom.widgets"
    compileSdk = 36
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "dev.cleanroom.widgets"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1" }
    flavorDimensions += "app"
    productFlavors {
        create("six") { dimension = "app"; resValue("string", "app_label", "Six Widgets"); resValue("color", "app_color", "#00838F") }
        bulk.forEachIndexed { i, (label, first, second, third, color) ->
            create("bulk%02d".format(i + 1)) {
                dimension = "app"
                applicationIdSuffix = ".bulk%02d".format(i + 1)
                resValue("string", "app_label", label)
                resValue("string", "widget_small", first)
                resValue("string", "widget_medium", second)
                resValue("string", "widget_wide", third)
                resValue("color", "app_color", color)
            }
        }
    }
    // The twenty bulk flavors share one source set.
    sourceSets {
        for (n in 1..bulk.size) getByName("bulk%02d".format(n)) {
            manifest.srcFile("src/bulk/AndroidManifest.xml")
            java.srcDir("src/bulk/java")
            res.srcDir("src/bulk/res")
        }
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
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false }
}
