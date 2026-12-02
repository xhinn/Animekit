# Catatan Bangun — Animekit v1

Ditulis 2026-12-02, bersama commit pertama kode aplikasi.

## Yang selesai

- Proyek Gradle Android lengkap: `settings.gradle.kts`, `build.gradle.kts` (akar + app),
  `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties`, `AndroidManifest.xml`.
- Aplikasi tipis model AnibiPlay: tidak ada daftar anime/video tertanam di aplikasi.
- Paket `config/`:
  - `Konfigurasi.kt` — model + parser `pintu.json` v2 (org.json), pengambilan dari
    banyak cermin berurutan, salinan sehat terakhir disimpan di HP dan dipakai bila
    semua cermin gagal. Daftar cermin awal (bootstrap) ditanam di kode; sesudah
    konfigurasi terbaca, daftar cermin dari berkas yang dipakai.
  - `TokoLokal.kt` — SharedPreferences: salinan konfigurasi, favorit, posisi putar
    per episode, riwayat tontonan (maks 20).
- Paket `sumber/`:
  - `Sumber.kt` — antarmuka sumber + model Judul/Episode/JudulDetail/VideoSumber.
  - `HttpKlien.kt` — OkHttp bersama + Jsoup.
  - `KuramanimeSrc.kt` — sumber pertama yang diterapkan penuh: beranda, cari,
    detail (sinopsis + episode), dan penyelesaian video lewat token MIX_* ->
    endpoint auth -> KuramaDrive -> MP4. Nama kunci token dibaca dari
    `pintu.json` (`aturan.kuramanime`), bukan ditulis keras di kode.
- Paket `ui/`: tema gelap Bahasa Indonesia, Beranda (rel Lanjut Menonton + kisi
  Sedang Tayang & Terbaru), Cari, Detail (poster, sinopsis, favorit, daftar
  episode), Favorit, WebView (pintu terakhir), navigasi tumpukan sederhana.
- Paket `putar/`: `LayarPutar` — ExoPlayer Media3 1.11.1 lewat PlayerView,
  pilihan kualitas/server, galat putar pindah ke aliran berikutnya, posisi
  terakhir disimpan dan dilanjutkan, semua pintu gagal -> tawarkan WebView.

## Yang BELUM terverifikasi (jujur)

1. **Kompilasi belum dibuktikan.** Di VM ini tidak ada SDK Android. Verifikasi kode
   sebatas baca-ulang konsistensi nama/tipe antar berkas dan keseimbangan kurung.
   `gradle-wrapper.jar` juga belum ada — buat dengan `gradle wrapper` atau buka
   proyek di Android Studio (wrapper dibuat otomatis) sebelum membangun.
2. **Alur ambil aliran Kuramanime BELUM diuji hidup.** Kode mengikuti pola
   ekstensi sumber terbuka (Aniyomi) + nama kunci dari konfigurasi, tetapi titik
   berikut adalah dugaan yang paling mungkin perlu disesuaikan sesudah uji pertama:
   - bentuk persis URL auth (`{base}/auth/{prefix}{route}`) dan pasangan
     parameter querynya;
   - anggapan bahwa nilai `MIX_AUTH_KEY` adalah nama parameter untuk nilai
     `MIX_AUTH_TOKEN`;
   - cara token halaman ditemukan (input/meta/variabel bernama nilai
     `MIX_PAGE_TOKEN_KEY`);
   - format respons auth (parser dibuat longgar: kumpulkan semua URL dari JSON
     secara rekursif — tetapi bila auth menuntut POST/kue khusus, alur ini gagal
     dan pemutar jatuh ke tawaran WebView).
3. **Penguraian daftar/detail memakai pola longgar** berbasis tautan `/anime/`
   dan `/episode/` (tahan ganti tema ringan), belum dicocokkan dengan HTML
   Kuramanime yang sebenarnya. Jalur cari mengandaikan `/anime?search=<kata>`.
4. Sumber selain Kuramanime (Otakudesu, Samehadaku, dll.) baru berupa data di
   `pintu.json`; kelas sumbernya belum ditulis.
5. Unduhan belum diterapkan (di rancangan: menyusul sesudah putar terbukti).

## Langkah uji berikutnya

1. Buka proyek di Android Studio / CodeAssist, buat wrapper, bangun APK debug.
2. Pasang di HP, buka aplikasi: pastikan konfigurasi termuat dari cermin
   (matikan internet sesudah muat pertama -> salinan HP harus mengambil alih).
3. Uji beranda -> cari -> detail satu judul -> putar satu episode Kuramanime.
4. Bila putar gagal: tangkap HTML halaman episode + lalu lintas auth yang
   sebenarnya, sesuaikan `KuramanimeSrc` (dan `aturan.kuramanime` di
   `pintu.json` bila nama kunci berubah) — tanpa mengubah layar/pemutar.
