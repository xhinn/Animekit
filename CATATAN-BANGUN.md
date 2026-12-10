# Catatan Bangun — MkvPlay

Aplikasi Android BARU dan terpisah (bukan Anime.id, bukan Animekit).
Pemutar anime jalur MKV: memutar berkas MKV utuh langsung dari Hugging
Face memakai mpv; unduhan penonton berupa MP4 remux.

- Nama kerja: **MkvPlay** — hanya label kerja, mudah diganti.
- applicationId: `com.mkvplay.app`
- Deliverable proyek ini adalah KODE. APK dibuat oleh pembuat APK
  pengguna sendiri.

## Tumpukan (sama dengan yang sudah terbukti di proyek pengguna)

| Bagian       | Pilihan                                                        |
|--------------|----------------------------------------------------------------|
| Bahasa       | Kotlin 2.0.21                                                  |
| AGP          | 8.7.3                                                          |
| SDK          | minSdk 26, target/compileSdk 35                                |
| UI           | Jetpack Compose (BOM 2024.12.01, Material3)                   |
| Pemutar      | mpv lewat `io.github.midasvo:libmpv:1.2.0` (paket Kotlin `dev.jdtech.mpv`, mpv 0.42.0) |
| ABI          | hanya `arm64-v8a` (abiFilters)                                 |
| HTTP         | OkHttp 4.12.0                                                  |
| Gambar       | Coil 2.7.0                                                     |
| JSON         | kotlinx.serialization 1.7.3                                    |
| Unduh        | DownloadManager bawaan Android                                 |

Gradle wrapper (8.9) disalin utuh dari proyek Animekit setempat yang
sudah ada (`gradlew`, `gradlew.bat`, `gradle/wrapper/`).

## Cara membangun

Butuh JDK 17 + Android SDK 35 di mesin pembuat APK.

```
./gradlew assembleDebug      # APK debug
./gradlew assembleRelease    # APK release (minify mati secara bawaan)
```

Status di mesin asisten: **belum dikompilasi** — VM asisten tidak punya
Java/Android SDK, jadi tidak ada klaim kompilasi lulus. Kompilasi pertama
adalah pekerjaan pembuat APK; bila ada galat, kirim balik log-nya.

## Catatan penting

1. **Lisensi GPL.** libmpv membundel mpv + FFmpeg. Sesuai catatan proyek
   pengguna sebelumnya, konsekuensinya aplikasi ini berlisensi
   **GPL-3.0-or-later**. Ini sudah diketahui dan diterima pada proyek
   pemutar sebelumnya; dicatat lagi di sini supaya tidak hilang.

2. **tls-verify=no (kompromi v1).** mpv tidak bisa membaca gudang
   sertifikat Android, jadi pemutar memasang opsi `tls-verify=no` —
   kompromi yang sama yang sudah dipakai proyek pengguna sebelumnya —
   supaya berkas dari CDN/HF bisa diputar. Risikonya: sambungan ke server
   berkas tidak diverifikasi sertifikatnya. Jalan keluar yang benar di
   masa depan: bundel berkas CA sendiri dan arahkan opsi mpv
   `tls-ca-file` ke berkas itu, lalu kembalikan `tls-verify=yes`.

3. **Hanya arm64-v8a.** Perangkat 32-bit (armeabi-v7a) dan emulator x86
   tidak bisa memasang APK ini. Samsung A15 dan hampir semua HP modern
   adalah arm64.

4. **Katalog jarak jauh.** Alamat induk + cermin ada di
   `app/src/main/java/com/mkvplay/app/Konfig.kt`. Nilai yang tertulis
   sekarang mengikuti pola alamat yang sudah dipakai proyek pengguna;
   sesuaikan sesudah katalog MkvPlay diterbitkan. Bila kedua alamat
   gagal, aplikasi memakai `assets/katalog-contoh.json` (1 judul contoh
   dengan berkas nyata terverifikasi — lihat FORMAT-KATALOG.md).

5. **Posisi tonton** disimpan lokal (SharedPreferences `posisi_tonton`),
   per judul + nomor episode. Posisi dihapus otomatis bila penonton
   mencapai 15 detik terakhir.

## Mengganti nama / applicationId

1. Ganti `app_name` di `app/src/main/res/values/strings.xml`.
2. Ganti `applicationId` dan `namespace` di `app/build.gradle.kts`.
3. Pindahkan paket Kotlin `com.mkvplay.app` ke paket baru (folder
   `app/src/main/java/...` + baris `package` di tiap berkas).
4. Ganti `rootProject.name` di `settings.gradle.kts` bila mau.

## Struktur proyek

```
settings.gradle.kts, build.gradle.kts, gradle.properties
gradlew, gradlew.bat, gradle/wrapper/     (wrapper Gradle 8.9)
FORMAT-KATALOG.md                          (skema katalog + resep episode)
CATATAN-BANGUN.md                          (berkas ini)
app/
  build.gradle.kts
  src/main/
    AndroidManifest.xml
    assets/katalog-contoh.json
    java/com/mkvplay/app/
      MainActivity.kt        (navigasi Beranda -> Detail -> Putar)
      Konfig.kt              (alamat katalog induk + cermin)
      data/Model.kt          (skema katalog)
      data/KatalogRepository.kt  (ambil katalog: induk -> cermin -> contoh)
      data/PosisiStore.kt    (posisi tonton terakhir)
      putar/TrekMpv.kt       (baca trek subtitle/audio dari mpv)
      ui/LayarBeranda.kt
      ui/LayarDetail.kt      (daftar episode + tombol unduh MP4)
      ui/LayarPemutar.kt     (pemutar mpv: geser, kecepatan, trek, lanjut)
      unduh/UnduhHelper.kt   (DownloadManager untuk MP4)
    res/values/ (strings, themes)
```
