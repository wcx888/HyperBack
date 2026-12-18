plugins {
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    android {
        namespace = "com.kyant.backdrop"
        compileSdk = 37
        minSdk = 31
    }

    sourceSets.commonMain.dependencies {
        implementation("org.jetbrains.compose.foundation:foundation:1.12.0")
        implementation("org.jetbrains.compose.ui:ui:1.12.0")
        implementation("org.jetbrains.compose.ui:ui-graphics:1.12.0")
        implementation("io.github.kyant0:shapes:1.2.1")
        implementation("org.jetbrains:annotations:26.1.0")
    }

    sourceSets.getByName("androidMain").dependencies {
        implementation("androidx.core:core-ktx:1.19.0")
        implementation("androidx.activity:activity-ktx:1.13.0")
    }
}
