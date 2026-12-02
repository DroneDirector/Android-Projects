import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.2.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20"
    id("org.jetbrains.compose") version "1.9.0"
}

// CI sets VERSION_CODE to the build number.
val versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
version = "1.0.$versionCode"

// The same code as the phone app: data, encryption, cloud, reports, translations and all screens.
sourceSets["main"].kotlin.srcDirs("src/main/kotlin", "../shared/core", "../shared/ui")

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.json:json:20240303")            // the same JSON API Android has built in
    implementation("org.apache.pdfbox:pdfbox:3.0.3")    // PDFs (Apache 2.0)
    implementation("com.google.zxing:core:3.5.3")       // QR codes for online payment on invoices
    implementation("net.java.dev.jna:jna-platform:5.15.0") // Windows data protection for "Stay signed in"
}

compose.desktop {
    application {
        mainClass = "com.dronedirector.ledgerly.desktop.MainKt"
        jvmArgs += listOf("-Dledgerly.version=1.0.$versionCode", "-Dledgerly.build=$versionCode")
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Ledgerly Pro"
            packageVersion = "1.0.$versionCode"
            vendor = "Pixel Norma"
            description = "Invoices, quotes and bookkeeping"
            copyright = "© Pixel Norma"
            modules("java.sql", "java.naming", "jdk.crypto.ec", "jdk.unsupported", "java.prefs", "java.desktop")
            windows {
                menu = true
                menuGroup = "Ledgerly Pro"
                shortcut = true
                perUserInstall = true
                dirChooser = false
                upgradeUuid = "a5d7c0e2-4b8e-4c9f-9a61-3f2b6c1d8e47"
                iconFile.set(project.file("icon.ico"))
            }
        }
    }
}
