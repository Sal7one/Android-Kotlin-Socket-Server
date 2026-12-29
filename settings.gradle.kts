pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        val kotlinVersion = "2.3.21"
        kotlin("jvm") version kotlinVersion
        kotlin("android") version kotlinVersion
        kotlin("plugin.compose") version kotlinVersion
        id("com.android.application") version "8.13.2"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "sensor-socket"
include(":protocol", ":server")
project(":server").projectDir = file("Kotlin Server Socket")

// Desktop-only builds need neither an Android SDK nor the Android Gradle plugin.
if (providers.gradleProperty("desktopOnly").isPresent) {
    rootProject.buildFileName = "desktop.gradle.kts"
} else {
    include(":app")
    project(":app").projectDir = file("Android Client/app")
}
