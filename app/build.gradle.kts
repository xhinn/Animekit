import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Rahasia setempat (api_id/api_hash + tautan undangan kanal gudang) dibaca
// dari rahasia.properties di akar proyek — berkas itu TIDAK ikut terlapor
// dan nilainya tidak pernah ditulis di log/catatan. Ditulis oleh alat
// setempat dari berkas asal di folder telegram-jalur.
val rahasia = Properties().apply {
    val f = rootProject.file("rahasia.properties")
    require(f.exists()) { "rahasia.properties tidak ada di akar proyek" }
    f.inputStream().use { load(it) }
}

android {
    namespace = "com.mkvplay.app"
    compileSdk = 35

    // Keystore debug TETAP di repo supaya semua APK uji tanda tangannya
    // sama dan bisa dipasang menimpa tanpa hapus aplikasi dulu.
    // Kredensial standar android/android — BUKAN rahasia.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    defaultConfig {
        // Nama aplikasi: Animekit (arahan pengguna 2026-12-10 18:15 WITA).
        // applicationId berbeda dari MkvPlay lama (com.mkvplay.app) supaya
        // APK uji ini terpasang berdampingan dan tidak menimpa apa pun.
        applicationId = "com.animekit.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.3-uji"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        buildConfigField("int", "TG_API_ID", rahasia.getProperty("TG_API_ID"))
        buildConfigField("String", "TG_API_HASH", "\"${rahasia.getProperty("TG_API_HASH")}\"")
        buildConfigField(
            "String", "TAUTAN_UNDANGAN",
            "\"${rahasia.getProperty("TAUTAN_UNDANGAN")}\""
        )
    }

    buildTypes {
        release {
            // Pola APK kecil v1: minify + shrink, tanda tangan DEBUG supaya
            // bisa langsung dipasang di HP uji. Bukan untuk sebar.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        jniLibs {
            // Mampatkan pustaka asli (.so) di dalam APK — pola v1.
            useLegacyPackaging = true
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
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")

    // Pemutar mpv — sama persis dengan v1 yang terbukti.
    // CATATAN LISENSI: libmpv/FFmpeg membuat aplikasi ini GPL-3.0-or-later.
    implementation("io.github.midasvo:libmpv:1.2.0")

    // TDLib siap pakai (calon utama laporan riset 2026-12-10):
    // AAR tdlibx/td via JitPack, terbukti dipakai TeleDrive.
    // API-nya org.drinkless.tdlib.Client / TdApi.
    implementation("com.github.tdlibx:td:1.8.56")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// AAR libmpv 1.2.0 menyatakan minCompileSdk 37 di metadata-nya; pemeriksaan
// metadata AAR dimatikan seperti v1 supaya compileSdk 35 bisa dipakai.
tasks.configureEach {
    if (name.contains("AarMetadata")) {
        enabled = false
    }
}
