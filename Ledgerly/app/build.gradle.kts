plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI sets VERSION_CODE to the build number so every APK installs over the previous one.
val ciVersionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()

android {
    namespace = "com.dronedirector.ledgerly"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dronedirector.ledgerly"
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = "1.0.$ciVersionCode"
    }

    // A fixed key kept in the repo so updates install over earlier builds.
    signingConfigs {
        create("ledgerly") {
            storeFile = file("../keystore/ledgerly.jks")
            storePassword = "ledgerly123"
            keyAlias = "ledgerly"
            keyPassword = "ledgerly123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("ledgerly")
        }
        debug {
            signingConfig = signingConfigs.getByName("ledgerly")
        }
    }

    lint { checkReleaseBuilds = false }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }

    // The code shared with the PC version: data, encryption, cloud, reports, translations and all screens.
    sourceSets["main"].java.srcDirs("../shared/core", "../shared/ui")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.fragment:fragment-ktx:1.8.8")
    implementation("androidx.biometric:biometric:1.1.0")
    // On-device text recognition for receipts (Google ML Kit via Google Play services: the reading
    // model is downloaded once by the phone, which keeps the app small; it then works offline).
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    // Daily payment-reminder check in the background.
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("com.google.zxing:core:3.5.3") // QR codes for online payment on invoices
}
