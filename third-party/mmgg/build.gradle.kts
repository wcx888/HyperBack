plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.leaf.hyperdragshare.codex"
    compileSdk = 37
    defaultConfig {
        minSdk = 31
        buildConfigField("String","APPLICATION_ID","\"dev.hyperback.gestures\"")
        buildConfigField("String","VERSION_NAME","\"2.0.3\"")
        buildConfigField("int","VERSION_CODE","324")
        buildConfigField("String","UPDATE_CHANNEL","\"embedded\"")
    }
    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    compileOnly(files("../../build/api-102.jar", "../../build/platform-stubs.jar"))
    implementation("io.github.libxposed:service:102.0.0")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation:1.12.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("me.zhanghai.android.appiconloader:appiconloader:1.5.0")
    implementation("androidx.navigation3:navigation3-runtime:1.1.4")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-navigation3-ui-android:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.3")
    implementation("org.luckypray:dexkit:2.2.0")
}
