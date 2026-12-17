pluginManagement {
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
    }
}

rootProject.name = "RoamShield"

// The decision engine is plain Kotlin. It builds and tests on its own with `./gradlew -p engine test`.
includeBuild("engine")
include(":app")
// Lock screen guard. A separate app because Play Protect blocks installing apps with an accessibility service from a file in some regions.
include(":guard")
