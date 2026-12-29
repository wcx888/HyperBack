plugins {
    id("com.android.application") version "9.3.2"
    id("com.android.library") version "9.3.2" apply false
    id("com.android.kotlin.multiplatform.library") version "9.3.2" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10"
}

android {
    namespace = "dev.hyperback.gestures"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "dev.hyperback.gestures"
        minSdk = 31
        targetSdk = 32
        versionCode = 164
        versionName = "5.0.13"
    }

    sourceSets["main"].apply {

        jniLibs.srcDir("build/home413/libs")
        manifest.srcFile("AndroidManifest.xml")
        java.directories += "src"
        kotlin.directories += "src-kotlin"
        res.directories += "res"
        res.directories += "third-party/hyperceiler/res"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            // Hooks resolve host resources by name at runtime.
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    packaging.dex.useLegacyPackaging = true
    // BackPad starts the mapper as a process, so it needs a real executable path.
    // Keep libraries directly loadable from the APK by the module class loader too.
    packaging.jniLibs.useLegacyPackaging = true
    androidResources.noCompress += "so"
    buildFeatures.compose = true
    // This LSPosed module is distributed outside Google Play and retains its target behavior.
    lint.disable += "ExpiredTargetSdkVersion"
    packaging.resources.excludes += setOf(
        "DebugProbesKt.bin", "META-INF/DEPENDENCIES", "META-INF/LICENSE*",
        "META-INF/NOTICE*", "META-INF/*.version", "META-INF/**/LICENSE.txt"
    )
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    compileOnly(files("build/api-102.jar", "build/platform-stubs.jar"))
    implementation("io.github.libxposed:service:102.0.0")
    implementation(project(":backdrop"))
    implementation(project(":mmgg"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("org.jetbrains.compose.foundation:foundation:1.12.0")
    implementation("io.github.kyant0:shapes:1.2.1")
}
