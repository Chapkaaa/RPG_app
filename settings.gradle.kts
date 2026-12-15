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
    }
}

rootProject.name = "LifeRPG"

include(":app")
include(":core:design")
include(":core:data")
include(":game-engine")
include(":feature:hub")
include(":feature:hero")
include(":feature:game")
include(":feature:habits")
include(":feature:tasks")
include(":feature:finance")
include(":feature:notes")
include(":feature:reminders")
include(":feature:widgets")
include(":feature:stats")
include(":feature:debug")
include(":feature:settings")
include(":feature:external_app")
