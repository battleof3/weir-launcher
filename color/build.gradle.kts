// Task 014 D2: part of Google's Material Color Utilities, unchanged (see NOTICE.md). A module of its own, so that the sources
// stay apart from the launcher's.
plugins { `java-library` }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-nowarn") }
