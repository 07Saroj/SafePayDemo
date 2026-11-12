// Top-level build file.
//
// AGP 9 ships with built-in Kotlin, so the old "org.jetbrains.kotlin.android" plugin is
// intentionally NOT applied anywhere. AGP 9 bundles Kotlin Gradle plugin 2.2.10; this project
// uses Kotlin 2.4.10 (the Compose libraries are built with a recent Kotlin), so the newer KGP is
// pinned below, exactly as the AGP 9 release notes describe. The Compose compiler plugin must
// use the same version.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.10")
    }
}

plugins {
    id("com.android.application") version "9.2.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    id("com.android.legacy-kapt") version "9.2.1" apply false
}
