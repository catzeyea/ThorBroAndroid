rootProject.name = "ThorBro"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// The Thor app (APK). The PC app is a separate project: https://github.com/catzeyea/ThorBro
include(":android")
