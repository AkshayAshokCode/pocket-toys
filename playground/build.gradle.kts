import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The playground: every toy behind one menu, for trying them before they ship alone.
// The desktop JVM target is only for rendering tests (screenshots, allocation checks).
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    jvm()

    androidLibrary {
        namespace = "com.akshayashokcode.pockettoys.playground.ui"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.games.ballpuzzle)
            api(projects.games.ringtoss)
            api(projects.games.carrom)
            api(projects.games.marbles)
            api(projects.games.spinningtop)
            api(projects.games.copyme)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(compose.desktop.currentOs)
        }
    }
}
