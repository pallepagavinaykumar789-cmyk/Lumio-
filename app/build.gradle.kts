plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val stableDebugKeystorePath: String? = System.getenv("LUMIO_DEBUG_KEYSTORE_PATH")
val stableDebugStorePassword: String? = System.getenv("LUMIO_DEBUG_STORE_PASSWORD")
val stableDebugKeyAlias: String? = System.getenv("LUMIO_DEBUG_KEY_ALIAS")
val stableDebugKeyPassword: String? = System.getenv("LUMIO_DEBUG_KEY_PASSWORD")
val hasStableDebugSigning =
    !stableDebugKeystorePath.isNullOrBlank() &&
        file(stableDebugKeystorePath).exists() &&
        !stableDebugStorePassword.isNullOrBlank() &&
        !stableDebugKeyAlias.isNullOrBlank() &&
        !stableDebugKeyPassword.isNullOrBlank()

android {
    namespace = "com.lumio.tvremote"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lumio.tvremote"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "0.14.0-tv-detection-ime-voice-fix"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasStableDebugSigning) {
            create("stableDebug") {
                storeFile = file(stableDebugKeystorePath!!)
                storePassword = stableDebugStorePassword
                keyAlias = stableDebugKeyAlias
                keyPassword = stableDebugKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            if (hasStableDebugSigning) {
                signingConfig = signingConfigs.getByName("stableDebug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core-recovery"))
    implementation(project(":wifi-remote"))

    val composeBom = platform("androidx.compose:compose-bom:2024.10.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
}
