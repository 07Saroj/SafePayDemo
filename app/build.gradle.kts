import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.legacy-kapt")
}

android {
    namespace = "com.example.safepaydemo"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.safepaydemo"
        // DJL's Android artifacts (ai.djl.android:core) and DJL's java.nio.file usage
        // require API 26+, so minSdk is 26 rather than 24.
        applicationIdSuffix = ".textmode1"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        externalNativeBuild {
            cmake {
                cppFlags("-O3", "-fno-finite-math-only", "-flto")
                arguments("-DANDROID_STL=c++_shared", "-DCMAKE_BUILD_TYPE=Release")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // Keep the ONNX model uncompressed so the APK can be built/installed quickly.
        noCompress += "onnx"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
        }
        jniLibs {
            // Safety net in case two native AARs ship the same C++ runtime.
            pickFirsts += "**/libc++_shared.so"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // --- Jetpack Compose (versions managed by the BOM) ---
    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // --- ONNX Runtime ---
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.0")

    // --- HuggingFace tokenizer via DJL ---
    // All three DJL artifacts must share one version. 0.33.0 is the only release that
    // has a published Android native tokenizer (tokenizer-native); 0.31.1 does not exist
    // for ai.djl.android:core / tokenizer-native on Maven Central.
    implementation("ai.djl.huggingface:tokenizers:0.33.0")
    implementation("ai.djl.android:core:0.33.0")
    implementation("ai.djl.android:tokenizer-native:0.33.0") // libdjl_tokenizer.so for Android

    // Provides libc++_shared.so needed by libdjl_tokenizer.so
    implementation("com.facebook.fbjni:fbjni:0.7.0")

    // --- Room Database ---
    val roomVersion = "2.7.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    "kapt"("androidx.room:room-compiler:$roomVersion")
    "kapt"("org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.10")
}
