plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    // Kotlin/R package. "private" is a Java keyword, so the code package differs from the applicationId.
    namespace = "file.manager.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "file.manager.private"
        minSdk = 26
        // 29 on purpose: apps targeting 30+ need the "all files access" screen, which Android TV does not have,
        // and they run in a stricter SELinux domain. Targeting 29 keeps classic storage permission and wider read access.
        targetSdk = 29
        versionCode = 1
        versionName = "1.0"
        resourceConfigurations += listOf("en", "ru")
    }

    // Optional release signing: set KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
    // (see README). Without them the release APK is signed with the debug key so it still installs.
    val keystorePath: String? = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (!keystorePath.isNullOrEmpty() && file(keystorePath).exists()) {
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/INDEX.LIST",
                "META-INF/versions/**",
                "META-INF/*.md",
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Network file systems
    implementation("commons-net:commons-net:3.11.1")          // FTP
    implementation("com.github.mwiede:jsch:0.2.20")           // SFTP
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")          // SMB (Windows shares / Samba / NAS)

    // Archives
    implementation("net.lingala.zip4j:zip4j:2.11.5")           // ZIP incl. password / AES
    implementation("org.apache.commons:commons-compress:1.27.1") // 7z, tar, gz, bz2, xz
    implementation("org.tukaani:xz:1.10")
    implementation("com.github.junrar:junrar:7.5.5")           // RAR

    // Built-in video / audio player and image viewer
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
}
