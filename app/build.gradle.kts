plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Nama file APK bebas diganti di sini (hasil: <nama>-debug.apk)
base.archivesName.set("DuelZ")

android {
    namespace = "com.lightwars.ar"
    compileSdk = 34

    defaultConfig {
        // ID paket bebas diganti (huruf kecil, pakai titik), mis. "com.namamu.gameku"
        applicationId = "com.lightwars.ar"
        minSdk = 24
        targetSdk = 34
        versionCode = 10
        versionName = "9.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
}
