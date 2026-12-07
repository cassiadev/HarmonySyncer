plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    android {
        namespace = "com.cassiadev.harmonysyncer.sharedtests"
        compileSdk = 37
        minSdk = 29
        androidResources.enable = true
    }

    iosArm64 {
        binaries.framework {
            baseName = "HarmonySyncerSharedTests"
            isStatic = true
            freeCompilerArgs += "-Xbinary=bundleId=com.cassiadev.harmonysyncer.sharedtests"
        }
    }

    jvmToolchain(21)

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.compose.multiplatform.foundation)
            implementation(libs.compose.multiplatform.material3)
            implementation(libs.compose.multiplatform.resources)
            implementation(libs.compose.multiplatform.ui.test)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.coroutines.test)
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.espresso.core)
            implementation(libs.androidx.junit)
        }
    }
}
