plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shieldguard.dns"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shieldguard.dns"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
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
    // Zero third-party analytics, ads, or tracking SDKs.
    // Built purely on the standard Android SDK and Kotlin stdlib.
}
