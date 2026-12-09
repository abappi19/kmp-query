rootProject.name = "kmp-query-sample"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":shared")
include(":androidApp")
include(":desktopApp")
include(":webApp")

// Use the library from this repository, the way an app would use the published artifacts.
includeBuild("..") {
    dependencySubstitution {
        substitute(module("dev.axonpack.kmp-query:kmp-query")).using(project(":library"))
        substitute(module("dev.axonpack.kmp-query:kmp-query-compose")).using(project(":compose"))
    }
}
