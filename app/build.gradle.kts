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
        applicationId = "com.duelz.game"
        minSdk = 24
        targetSdk = 34
        versionCode = 12
        versionName = "9.3"
    }

    // Kunci tanda tangan tetap diambil dari GitHub Secrets (tidak disimpan di repo).
    // Tanpa itu APK ditandatangani kunci debug, yang berbeda di tiap build CI.
    val kunci = System.getenv("KUNCI_FILE")?.let { file(it) }?.takeIf { it.length() > 0 }
    if (kunci != null) {
        signingConfigs.create("rilis") {
            storeFile = kunci
            storePassword = System.getenv("KUNCI_SANDI")
            keyAlias = "duelz"
            keyPassword = System.getenv("KUNCI_SANDI")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (kunci != null) "rilis" else "debug")
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
                if (project.hasProperty("emuAbi")) abiFilters += "x86_64"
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
}

dependencies {
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    implementation("com.google.ar:core:1.44.0")
}
