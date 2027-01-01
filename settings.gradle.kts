pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "launcher"
include(":app", ":samples", ":notifier", ":a11yprobe", ":testpacks", ":color", ":widgets", ":calendars", ":helpers")
