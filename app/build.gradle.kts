plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.animekit.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.animekit.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // Keystore debug TETAP (kredensial standar android/android — BUKAN rahasia):
    // semua APK debug dari CI memakai tanda tangan yang sama, bisa diperbarui
    // tanpa hapus aplikasi. JANGAN hapus/ganti berkas app/debug.keystore.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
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
    buildFeatures {
        compose = true
    }
}

dependencies {
    // Compose (BOM menyelaraskan versi antar artefak Compose)
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")

    // Pemutar Media3 / ExoPlayer 1.7.1 — 1.11.1 butuh compileSdk 36
    // (checkDebugAarMetadata gagal di run #1: 8 isu AAR), sementara proyek
    // ini compileSdk 35 + AGP 8.7.3. 1.7.1 versi terakhir yang cukup
    // compileSdk 35; API yang dipakai (ExoPlayer.Builder, MediaItem,
    // Player.Listener, PlayerView) sama di kedua versi. Naik ke 1.11.1
    // lagi hanya bila compileSdk + AGP ikut naik.
    implementation("androidx.media3:media3-exoplayer:1.7.1")
    implementation("androidx.media3:media3-ui:1.7.1")
    implementation("androidx.media3:media3-common:1.7.1")

    // HTTP, HTML, gambar, korutin
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Mesin JS Rhino — pengekstrak VidGuard menjalankan skrip halaman
    // untuk membaca alamat daftar putar (port VidGuardExtractor).
    implementation("org.mozilla:rhino:1.7.14")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
