pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = java.net.URI.create("https://jitpack.io") }
    }
}

rootProject.name = "podium"

// Pure Kotlin domain modules (ADR-012): no Android imports.
include(":core:model")
include(":core:common")
include(":core:lyrics")
include(":sources:api")
include(":player:api")

// Android modules
include(":player:service")
include(":player:remote")
include(":sources:test")
include(":sources:local")
include(":sources:youtubemusic")
include(":sources:spotify")
include(":sources:addon")
include(":pairfree-protocol")
include(":pairfree-core")
include(":pairfree-android")
project(":pairfree-protocol").projectDir = file("third_party/pairfree/android/protocol")
project(":pairfree-core").projectDir = file("third_party/pairfree/android/core")
project(":pairfree-android").projectDir = file("third_party/pairfree/android/android-lib")
include(":core:database")
include(":core:interaction")
include(":core:designsystem")
include(":feature:library")
include(":feature:online")
include(":feature:nowplaying")
include(":feature:settings")
include(":app")

// Isolated POC tools
include(":tools:newpipe-poc")

