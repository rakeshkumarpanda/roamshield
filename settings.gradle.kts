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
