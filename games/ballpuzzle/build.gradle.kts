import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Ball Puzzle: its physics and rules (engine package, plain Kotlin) and its screen.
// The iOS framework is what that game's Xcode target links.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "BallPuzzle"
            isStatic = true
        }
    }
    jvm()

    androidLibrary {
        namespace = "com.akshayashokcode.pockettoys.game.ballpuzzle"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    // iOS and desktop both draw with Skia, so they share how bitmaps are made (skikoMain).
    applyDefaultHierarchyTemplate {
        common {
            group("skiko") {
                withJvm()
                group("ios") { withIos() }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
