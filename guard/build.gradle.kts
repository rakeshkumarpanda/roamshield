plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}

// Same signing setup as the main app. See docs/BUILD.md.
val keystorePath: String? = System.getenv("RS_KEYSTORE_PATH")

android {
    namespace = "com.roamshield.guard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.roamshield.guard"
        minSdk = 29
        targetSdk = 36
        versionCode = (System.getenv("RS_VERSION_CODE") ?: "1").toInt()
        versionName = "0.3.1"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("RS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RS_KEY_ALIAS")
                keyPassword = System.getenv("RS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = if (keystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
