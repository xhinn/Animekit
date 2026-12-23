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
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Bahasa aplikasi Indonesia; buang string pustaka bahasa lain.
        resourceConfigurations += listOf(
            "id", "en", "es", "pt", "fr", "de",
            "ja", "ko", "b+zh+Hans", "hi", "ar")
        ndk {
            // HP pengguna arm64; x86_64 untuk emulator uji CI.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        getByName("debug") {
            // Keystore debug tetap milik proyek ini (kredensial standar
            // android/android) supaya APK antar-build CI bisa dipasang
            // menimpa tanpa galat tanda tangan.
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        // APK yang dikirim dibangun CI sebagai debug (tanda tangan keystore
        // tetap). R8 DIMATIKAN di debug sejak 2026-12-23: tiga crash
        // beruntun AK-1223-133450/134605/135241 (state null di loop sub
        // pemutar, metode IsiPutar 301 register) bertahan sesudah holder
        // eksplisit + -dontoptimize. APK kiriman tidak lagi lewat R8 sama
        // sekali; ukuran naik, kebenaran menang. Release tetap R8.
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // APK instrumentasi ikut diminify; aturan yang sama berlaku.
            testProguardFiles("proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "DebugProbesKt.bin"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    implementation("androidx.work:work-runtime-ktx:2.10.0")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-database:$media3")


    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}


// Penjaga audit bahasa: tulisan UI Inggris baru di layar/pemutar
// menggagalkan build. Istilah wajar yang sudah ada (DEBUG, Email,
// Google, Apple, ONA, OVA, HDR, Intro, Outro, Audio, Episode,
// Detail, genre kunci katalog) tidak dilarang; yang dijaga adalah
// kata UI Inggris yang seharusnya Bahasa Indonesia.
val auditBahasa = tasks.register("auditBahasa") {
    description = "Menolak tulisan UI Inggris baru di ui dan pemutar"
    doLast {
        val terlarang = listOf(
            "Settings", "Search", "Home", "Library", "Downloads",
            "Subtitle", "Subtitles", "Quality", "Speed", "Cancel",
            "Apply", "Loading", "Retry", "Trending", "Popular",
            "Latest", "Watch Now", "Play Now", "Pause", "Back",
            "Close", "Next Episode", "Previous", "Account",
            "Notifications", "Language", "History", "Favorites",
            "Bookmark", "Share", "Report", "Feedback", "Comment",
            "Comments", "Send", "Delete", "Edit", "Save", "Done",
            "Skip Intro", "Skip Outro", "Fullscreen", "Cast")
        val akar = file("src/main/java/com/animekit/app")
        val berkas = listOf("ui", "pemutar").flatMap { dir ->
            file("$akar/$dir").walkTopDown()
                .filter { it.isFile && it.extension == "kt" }.toList()
        }
        val temuan = mutableListOf<String>()
        val polaTeks = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        berkas.forEach { f ->
            f.readLines().forEachIndexed { i, baris ->
                val kode = baris.substringBefore("//")
                polaTeks.findAll(kode).forEach { m ->
                    val teks = m.groupValues[1]
                    terlarang.forEach { kata ->
                        if (Regex("(?i)(?<![A-Za-z])" +
                                Regex.escape(kata) +
                                "(?![A-Za-z])").containsMatchIn(teks))
                            temuan += "${f.name}:${i + 1} \"$teks\" ($kata)"
                    }
                }
            }
        }
        if (temuan.isNotEmpty()) throw GradleException(
            "Audit bahasa: tulisan UI Inggris ditemukan, " +
                "terjemahkan ke Bahasa Indonesia:\n" +
                temuan.joinToString("\n"))
    }
}
tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(auditBahasa)
}
