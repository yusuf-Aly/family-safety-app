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
        versionCode = 12
        versionName = "3.4"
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
    // Plain Android Views UI + Firebase (V3 remote sync).
    // Firebase is initialized manually in Sync.kt with FirebaseOptions —
    // no google-services.json / google-services plugin needed.
    implementation("androidx.core:core-ktx:1.13.1")
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
}
