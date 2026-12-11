plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.mrobis.studio"
    compileSdk = 35

    // Versi rilis disuntikkan workflow GitHub Actions dari tag;
    // nilai bawaan untuk build lokal.
    val releaseVersionName = System.getenv("VERSION_NAME") ?: "0.3.0-prototype"
    val releaseVersionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 3

    defaultConfig {
        applicationId = "id.mrobis.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseVersionCode
        versionName = releaseVersionName
    }

    // Kunci tanda tangan hanya dari environment (GitHub Actions Secrets
    // atau mesin Bos), tidak pernah masuk repo.
    val keystorePath = System.getenv("KEYSTORE_PATH")
    if (!keystorePath.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (!keystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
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
    implementation("androidx.webkit:webkit:1.12.1")
}
