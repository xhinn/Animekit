plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.animekit.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.animekit.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "1.2.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Bahasa aplikasi Indonesia; buang string pustaka bahasa lain.
        // ABI ditentukan splits di bawah saja: abiFilters ndk
        // bersama splits = konfigurasi konflik (gagal CI
        // 51456874866). Split arm64 kiriman pengguna, x86_64
        // emulator uji; tanpa split APK universal ~60 MB.
    }

    // Satu run release menghasilkan split ARM 32-bit + 64-bit.
    // x86_64 hanya untuk emulator CI. Universal ARM dibuat run yang
    // sama lewat -PuniversalArm=true: hanya armeabi-v7a + arm64-v8a,
    // tanpa x86/x86_64, supaya pilihan unduhan HP tidak membingungkan.
    val universalArm = providers.gradleProperty("universalArm")
        .map { it.toBoolean() }.getOrElse(false)
    splits {
        abi {
            isEnable = true
            reset()
            if (universalArm) {
                include("armeabi-v7a", "arm64-v8a")
                isUniversalApk = true
            } else {
                include("armeabi-v7a", "arm64-v8a", "x86_64")
                isUniversalApk = false
            }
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
            testProguardFiles("test-proguard-rules.pro")
        }
        release {
            // Rilis resmi: kunci release dari secret CI bila tersedia
            // (RELEASE_KEYSTORE berkas hasil decode secret, kata sandi
            // dari env). Tanpa secret jatuh ke keystore debug tetap
            // untuk uji lokal/CI biasa.
            val ksRilis = System.getenv("RELEASE_KEYSTORE")
            signingConfig = if (!ksRilis.isNullOrBlank()) {
                signingConfigs.create("rilis") {
                    storeFile = file(ksRilis)
                    storePassword = System.getenv("RELEASE_STORE_PASSWORD")
                    keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                    keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                }
            } else signingConfigs.getByName("debug")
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        // values-in sengaja hanya penanda; kelengkapan bahasa
        // sudah diperiksa tugas auditBahasa.
        disable += "MissingTranslation"
    }
    androidResources {
        localeFilters += listOf(
            "id", "in", "en", "es", "pt", "fr", "de",
            "ja", "ko", "b+zh+Hans", "hi", "ar")
    }
    if (universalArm) {
        // Universal hanya ARM: buang native lib x86/x86_64 dependensi.
        packaging {
            jniLibs {
                excludes += listOf("lib/x86/**", "lib/x86_64/**")
            }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "DebugProbesKt.bin"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    // core-ktx dicabut: ekstensi ktx-nya 0 pemakaian,
    // kelas androidx.core tetap transitif.
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // lifecycle-runtime-ktx dicabut: lifecycleScope/
    // repeatOnLifecycle 0 pemakaian, runtime transitif.

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")

    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // Masuk Google satu ketuk resmi: Credential Manager +
    // Google ID, token ditukar menjadi sesi persisten.
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")

    val media3 = "1.11.2"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    // Cronet Play Services untuk segmen video saja (HTTP/2,
    // QUIC/HTTP/3); tanpa embedded, APK hanya naik kecil dan
    // perangkat tanpa Play Services jatuh ke OkHttp.
    implementation("androidx.media3:media3-datasource-cronet:$media3")
    // Penyedia Cronet Play Services: transitif runtime saja
    // dari modul di atas, dinyatakan eksplisit supaya kelas
    // pemasangnya terlihat saat kompilasi. Artefak sama,
    // ukuran APK tidak berubah dari transitifnya.
    implementation("com.google.android.gms:play-services-cronet:18.0.1")
    implementation("androidx.media3:media3-database:$media3")


    testImplementation("junit:junit:4.13.2")
    // org.json asli untuk uji unit JVM parser katalog ringkas
    // (stub android.jar melempar "not mocked"); hanya tes,
    // tidak masuk APK.
    testImplementation("org.json:json:20261213")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core-ktx:1.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
}


// Penjaga sinkron bahasa total (2026-12-24): Beranda Indonesia
// dengan navigasi English tidak boleh terulang. Tiga gerbang:
// 1) kelengkapan resource 11 bahasa standar global + placeholder
//    format sama di semua locale;
// 2) kunci GalatUnduh/Pesan.encode yang dipakai kode benar ada di
//    resource (typo kunci = galat tampil mentah);
// 3) literal UI hardcoded baru (Indonesia ATAU Inggris) di
//    ui/pemutar/CekEpisode/jalur pesan tampil data menggagalkan
//    build. Pengecualian eksplisit hanya: nama judul katalog,
//    nama bahasa dalam bahasanya sendiri, merek Email/Google/
//    Apple/Animekit, DEBUG/DebugWaktu, ONA/OVA/HDR/Full HD/HD/EP,
//    kunci data katalog (genre/format/status/baris), URL/header/
//    JSON/preference/route key, regex, nama berkas hasil unduhan,
//    isi laporan teknis/log, string uji.
val auditBahasa = tasks.register("auditBahasa") {
    description = "Sinkron bahasa total: resource 11 bahasa, " +
        "kunci galat, dan literal UI hardcoded"
    doLast {
        val temuan = mutableListOf<String>()
        // --- 1) Kelengkapan resource ---
        val folderLocale = listOf("values", "values-en", "values-es",
            "values-pt", "values-fr", "values-de", "values-ja",
            "values-ko", "values-b+zh+Hans", "values-hi", "values-ar")
        val polaString = Regex(
            "<string name=\"([^\"]+)\">([^<]*)</string>")
        val polaPlaceholder = Regex("%(\\d+)\\$([ds])")
        val perLocale = folderLocale.associateWith { folder ->
            val teks = file("src/main/res/$folder/strings.xml")
                .readText()
            polaString.findAll(teks).associate {
                it.groupValues[1] to polaPlaceholder
                    .findAll(it.groupValues[2])
                    .map { p -> p.value }.toSet()
            }
        }
        val kunciDasar = perLocale.getValue("values").keys
        perLocale.forEach { (folder, isi) ->
            (kunciDasar - isi.keys).forEach {
                temuan += "$folder kekurangan kunci $it"
            }
            (isi.keys - kunciDasar).forEach {
                temuan += "$folder kunci ekstra $it"
            }
            isi.forEach { (kunci, placeholder) ->
                val dasar = perLocale.getValue("values")[kunci]
                if (dasar != null && dasar != placeholder)
                    temuan += "$folder placeholder $kunci " +
                        "$placeholder != values $dasar"
            }
        }
        // Teks UI tanpa titik di akhir.
        val polaTitik = Regex(
            "<string name=\"([^\"]+)\">[^<]*(?<!\\.\\.)[.。।]</string>")
        folderLocale.forEach { folder ->
            polaTitik.findAll(file("src/main/res/$folder/strings.xml")
                .readText()).forEach {
                    temuan += "$folder titik di akhir ${it.groupValues[1]}"
                }
        }
        // --- Berkas kode yang diaudit ---
        val akar = file("src/main/java/com/animekit/app")
        val berkas = (listOf("ui", "pemutar").flatMap { dir ->
            file("$akar/$dir").walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .toList()
        } + listOf(
            file("$akar/CekEpisode.kt"),
            file("$akar/data/LayananUnduhan.kt"),
            file("$akar/data/Unduhan.kt"),
            file("$akar/data/MesinUnduh.kt"),
            file("$akar/data/MuxMp4.kt"),
            file("$akar/data/Model.kt"),
            file("$akar/data/Bahasa.kt"),
        )).filter { !it.name.contains("DebugWaktu") }
        val polaLiteral = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        // --- 2) Kunci galat ada di resource ---
        val polaKunciGalat = Regex(
            "(?:GalatUnduh|Pesan\\.encode)\\(\\s*\"([a-z_]+)\"")
        berkas.forEach { f ->
            polaKunciGalat.findAll(f.readText()).forEach { m ->
                if (m.groupValues[1] !in kunciDasar)
                    temuan += "${f.name} kunci galat tidak ada " +
                        "di resource: ${m.groupValues[1]}"
            }
        }
        // --- 3) Literal UI hardcoded ---
        val kataUi = setOf(
            "Putar", "Jeda", "Kembali", "Tutup", "Hapus", "Simpan",
            "Batal", "Lanjut", "Masuk", "Keluar", "Cari", "Unduh",
            "Bagikan", "Nilai", "Detail", "Episode", "Sinopsis",
            "Jadwal", "Pustaka", "Akun", "Beranda", "Cuplikan",
            "Pengaturan", "Notifikasi", "Bahasa", "Versi",
            "Lisensi", "Salin", "Kirim", "Normal", "Mati", "Nyala",
            "Jepang", "Inggris", "Donghua", "Terakhir", "Semua",
            "Reset", "Play", "Pause", "Back", "Close", "Search",
            "Home", "Library", "Settings", "Cancel", "Delete",
            "Save", "Share", "Download", "Downloads", "Subtitle",
            "Quality", "Speed", "Loading", "Retry", "Trending",
            "Popular", "Latest", "Account", "Language", "History",
            "Favorites", "Comment", "Comments", "Send", "Edit",
            "Done", "Fullscreen", "Cast", "Apply", "Notifications",
            "Bookmark", "Report", "Feedback", "Previous")
        val izinPersis = setOf(
            // Nama berkas hasil unduhan (konvensi + pola hapus lama)
            "Dub Inggris", "Tanpa Sub", "Dub EN", "Audio JA",
            "Sub OFF", "Sub EN", "Sub ID",
            "Sub ID+EN", " Episode ",
            // Kunci genre katalog + heuristik cari genre
            "Slice of Life", "Award Winning", "Martial Arts",
            "Mahou Shoujo", "Boys Love", "Girls Love",
            "Another World",
            // Istilah tetap + merek + nama bahasa sendiri
            "Full HD", "Animekit 1.0.0", "Bahasa Indonesia",
            "English", "Español", "Português", "Français",
            "Deutsch", "日本語", "한국어", "中文（简体）",
            "हिन्दी", "العربية", "Google", "Apple", "A-Z",
            "BL/GL", "UTF-8", "Mozilla/5.0",
            // Nilai filter lama yang dinormalkan saat dibaca
            "Semua format", "Skor Tertinggi", "Judul A-Z",
            "Popularitas",
            // Label bahasa trek yang dinormalkan (data server)
            "bahasa indonesia", "bahasa indonesia ",
            "indonesian", "english", "inggris", "japanese",
            "jepang", "indonesia")
        // Pengecualian sah hanya di berkas itu: nama berkas hasil
        // unduhan, nilai filter lama, isi laporan teknis.
        val izinPerBerkas = mapOf(
            "Unduhan.kt" to setOf("Jepang"),
            "LayarLain.kt" to setOf("Semua"),
            // Judul laporan galat tersimpan (data lama) yang
            // dicocokkan untuk ditampilkan ulang via resource.
            "DialogLaporan.kt" to setOf(
                "Aplikasi berhenti", "Layar macet",
                "Dihentikan sistem", "Fungsi gagal",
                "Galat ringan", "Catatan galat"),
            "LayarPutar.kt" to setOf(
                "Berkas unduhan tidak ditemukan",
                "dari panel pemutar"))
        val teknis = listOf("://", "Mozilla", "animekit/", "{",
            "}", "\\", "/", ".json", ".mp4", ".ts", ".vtt", ".img",
            "_", "=", ":", "@", "#", "%", "[", "]", "(", ")", "|",
            "^", "$", "*", "+", "<", ">", ";", ".")
        val polaKata = Regex("[A-Za-zÀ-ÿ]{2,}")
        val polaKunciTeknis = Regex("^[A-Za-z0-9][A-Za-z0-9-]*$")
        berkas.forEach { f ->
            f.readLines().forEachIndexed { i, baris ->
                val t = baris.trim()
                if (t.startsWith("//") || t.startsWith("*") ||
                    t.startsWith("/**")) return@forEachIndexed
                // Isi laporan teknis/log bukan teks layar.
                if ("LaporanGalat." in baris || "Log." in baris)
                    return@forEachIndexed
                if ("ikonGaris(" in baris || "ikonMerek(" in baris)
                    return@forEachIndexed
                if ("label =" in baris && "Text(" !in baris)
                    return@forEachIndexed
                polaLiteral.findAll(baris).forEach { m ->
                    val teks = m.groupValues[1]
                    if (teks in izinPersis) return@forEach
                    if (teks in (izinPerBerkas[f.name]
                            ?: emptySet())) return@forEach
                    if (teknis.any { it in teks }) return@forEach
                    if (polaKunciTeknis.matches(teks) &&
                        teks !in kataUi) return@forEach
                    val kata = polaKata.findAll(teks)
                        .map { it.value }.toList()
                    if (kata.size >= 2 ||
                        (kata.size == 1 && kata[0] in kataUi &&
                            teks.trim() == kata[0]))
                        temuan += "${f.name}:${i + 1} \"$teks\" " +
                            "literal UI hardcoded; pindah ke " +
                            "resource 11 bahasa"
                }
            }
        }
        if (temuan.isNotEmpty()) throw GradleException(
            "Audit sinkron bahasa gagal:\n" +
                temuan.joinToString("\n"))
    }
}
tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(auditBahasa)
}

// APK kiriman = split arm64 saja. Workflow CI lama menyalin
// app/build/outputs/apk/debug/app-debug.apk; tugas ini
// menaruh split arm64 di nama itu sesudah assembleDebug,
// tanpa mengubah workflow. Split x86_64 tetap ada untuk
// connectedDebugAndroidTest emulator (AGP memilih split
// sesuai ABI perangkat dari metadata keluaran).
// Bukan tugas Copy terpisah: menulis ke folder keluaran APK
// dari tugas lain memicu validasi implicit dependency Gradle
// (gagal CI 51457381205). Salin di doLast assembleDebug.
tasks.matching { it.name == "assembleDebug" }.configureEach {
    doLast {
        val sumber = layout.buildDirectory.file(
            "outputs/apk/debug/app-arm64-v8a-debug.apk")
            .get().asFile
        val tujuan = layout.buildDirectory.file(
            "outputs/apk/debug/app-debug.apk").get().asFile
        check(sumber.exists()) {
            "Split arm64 tidak ada: ${sumber.path}" }
        sumber.copyTo(tujuan, overwrite = true)
        logger.lifecycle(
            "APK kiriman arm64 saja: ${tujuan.name} " +
                "${tujuan.length()} byte")
    }
}



