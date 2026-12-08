pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        google()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        google()
        mavenCentral()
    }
}

rootProject.name = "FriendTrap"
include(":app", ":core:domain", ":core:designsystem")
