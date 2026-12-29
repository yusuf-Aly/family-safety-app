plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nextgen.familysafety"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.nextgen.familysafety"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "2.4"
    }

    signingConfigs {
        getByName("debug") {
            // Fixed debug key so every GitHub build has the SAME signature
            // and installs as an update without uninstalling.
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Intentionally minimal: plain Android Views, no exotic dependencies.
    // Firebase is OPTIONAL and not required to compile. See README + SyncStub.kt.
    implementation("androidx.core:core-ktx:1.13.1")
}
