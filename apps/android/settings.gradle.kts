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
        maven {
            url = uri("https://jitpack.io")
            content { includeGroup("cz.adaptech.tesseract4android") }
        }
    }
}

rootProject.name = "TrainingPlus"
include(":app")
include(
    ":core:model",
    ":core:domain",
    ":core:database",
    ":core:featureflags",
    ":core:datastore",
    ":core:network",
    ":core:sync",
    ":core:designsystem",
    ":core:testing",
    ":feature:profile",
    ":feature:workouts",
    ":feature:session",
    ":feature:history",
    ":feature:records",
    ":feature:gps",
    ":feature:share",
    ":feature:community",
    ":feature:competition",
    ":feature:support",
    ":feature:health",
)
