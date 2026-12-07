plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    android {
        namespace = "com.cassiadev.harmonysyncer.shared"
        compileSdk = 37
        minSdk = 29
        androidResources.enable = true
    }

    iosArm64 {
        binaries.framework {
            baseName = "HarmonySyncerShared"
            isStatic = true
        }
    }

    jvmToolchain(21)

    sourceSets.commonMain.dependencies {
        implementation(libs.compose.multiplatform.foundation)
        implementation(libs.compose.multiplatform.material3)
        implementation(libs.compose.multiplatform.resources)
        implementation(libs.compose.multiplatform.preview)
        implementation(libs.kotlinx.coroutines.core)
    }
}

compose.resources {
    packageOfResClass = "com.cassiadev.harmonysyncer.resources"
    publicResClass = true
}
