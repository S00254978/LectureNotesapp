// Tell Gradle where to download plugins from
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// Tell Gradle where to download libraries from
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// Name of the whole project
rootProject.name = "LectureNotes"

// The project has one module called "app"
include(":app")
