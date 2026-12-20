rootProject.name = "pocket-toys"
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

// Shared code every toy uses.
include(":core")

// One module per toy: its physics, rules and screen.
include(":games:ballpuzzle")
include(":games:ringtoss")
include(":games:carrom")
include(":games:marbles")
include(":games:spinningtop")
include(":games:copyme")

// Every toy behind one menu, for trying them out.
include(":playground")

// One Android app per toy, plus the playground app.
include(":apps:ballpuzzle")
include(":apps:ringtoss")
include(":apps:carrom")
include(":apps:marbles")
include(":apps:spinningtop")
include(":apps:copyme")
include(":apps:playground")
