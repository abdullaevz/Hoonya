import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Optional: gemini.api.key=... in local.properties, which Git ignores. It ends up readable inside the APK.
val geminiApiKey: String = Properties().run {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
    getProperty("gemini.api.key").orEmpty().trim()
}

android {
    namespace = "app.honya.browser"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.honya.browser"
        minSdk = 26
        targetSdk = 37
        versionCode = 19
        versionName = "0.10.1"
        buildConfigField("String", "GEMINI_API_KEY", "\"${geminiApiKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")

        externalNativeBuild {
            cmake {
                // The model needs a 64-bit phone, so 32-bit ones get the app without the engine.
                abiFilters("arm64-v8a", "x86_64")
                arguments(
                    "-DANDROID_STL=c++_shared",
                    "-DCMAKE_BUILD_TYPE=Release",
                    // Newer phones use 16 KB memory pages.
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                )
            }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    ndkVersion = "27.2.12479018"
    // The engine looks for the best version of its processor code among files, so they are unpacked.
    packaging { jniLibs { useLegacyPackaging = true } }

    // The reading engines are large, so every processor type gets its own APK. Phones use arm64-v8a.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.datastore)
    implementation(libs.webkit)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
    implementation(libs.mlkit.text.latin)
    implementation(libs.mlkit.text.japanese)
    implementation(libs.mlkit.text.chinese)
    implementation(libs.onnxruntime)
    implementation(libs.coroutines.play.services)
    testImplementation(libs.junit)
    // Android's own JSON classes are empty stubs in unit tests.
    testImplementation(libs.json)
}
