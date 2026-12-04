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

rootProject.name = "ajanda"
include(":app")
// Turne ayrı modül: onay kapısının `internal` kurucuları ancak modül sınırında koruma sağlar.
include(":turne")
