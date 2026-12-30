import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Shared by every toy: HUD, progress, sound synthesis, tilt maths, and the platform glue
// (sensors, audio, haptics, storage) for Android and iOS.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    iosArm64()
    iosSimulatorArm64()
    jvm()

    androidLibrary {
        namespace = "com.akshayashokcode.pockettoys.core"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    // iOS and desktop both draw with Skia, so they share how the glass shader runs (skikoMain).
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
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
        }
        androidMain.dependencies {
            api(libs.androidx.activity.compose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
