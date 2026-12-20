# Catatan Perbaikan

Riwayat setiap perubahan pada proyek ini, entri terbaru di atas.
Agen yang akan mengubah kode (misalnya Muse): baca bagian "Sengaja tidak diubah"
dan "Jangan dibalik" pada entri terkait sebelum bekerja.

<!-- ENTRI-BARU-DI-SINI -->

## #005 Ikon aplikasi: huruf A dengan titik kuning
- Tanggal: 2026-12-20
- Oleh: Claude
- Status: selesai
- Permintaan pengguna: Kanvas 512, A lebar 312 tinggi 374, margin kiri-kanan 100, atas-bawah 69, titik kuning diameter 128, latar hitam seperti di aplikasi
- Perubahan:
  - ic_launcher_foreground.xml diganti: A putih + titik kuning (sebelumnya tulisan kecil "animekit.")
  - ic_launcher_background.xml: #08080A -> #121212
  - PNG 512 dan SVG ada di desain/
- File: res/drawable/ic_launcher_foreground.xml, res/drawable/ic_launcher_background.xml, desain/
- Alasan: Permintaan pengguna
- Cara memeriksa: Ikon peluncur menampilkan A putih dengan titik kuning di kanan bawah di atas latar hitam
- Sengaja tidak diubah: Di ikon peluncur, A diskalakan 0,64 dari ukuran spesifikasi agar muat di area aman adaptive icon; ukuran penuh 512 hanya ada di PNG dan SVG
- Jangan dibalik: Ukuran 312x374, margin 100 dan 69, titik 128 adalah spesifikasi pengguna


## #004 Logo animekit di atas Beranda: perkecil, rapikan, font Outfit
- Tanggal: 2026-12-20
- Oleh: Claude
- Status: selesai
- Permintaan pengguna: Nama animekit di paling atas diperkecil sedikit supaya konsisten dengan ikon bawah dan rapikan; font paling atas (Outfit)
- Perubahan:
  - HeroAnimekit: "ANIMEKIT" 24sp putih -> "anime" putih + "kit" kuning, Outfit Bold 22sp
  - Padding: start 16dp, top 12dp (sebelumnya 20dp dan 14dp)
  - Logo layar masuk (LayarLain.kt) juga memakai Outfit Bold 40sp
  - Font ditambahkan: res/font/outfit_bold.ttf, lisensi OFL di assets/licenses
  - FontLogo didefinisikan di Tema.kt
- File: Aplikasi.kt, LayarLain.kt, Tema.kt, res/font/outfit_bold.ttf
- Alasan: Konsisten dengan ukuran ikon dan label bilah bawah
- Cara memeriksa: Logo di kiri atas hero tampak lebih kecil, huruf kecil dengan kit kuning
- Sengaja tidak diubah: Hanya Outfit Bold yang tersedia (bukan ExtraBold), tidak ada font lain yang diubah


## #003 Hapus bagian Paling Banyak Dicari dan Populer di Animekit
- Tanggal: 2026-12-20
- Oleh: Claude
- Status: selesai
- Permintaan pengguna: Paling banyak dicari hapus; Populer di animekit, hapus
- Perubahan:
  - Panggilan baris("Paling Banyak Dicari") dihapus
  - Baris tema "Populer di Animekit" dihapus dari daftarTema
- File: Aplikasi.kt (Beranda dan daftarTema)
- Alasan: Permintaan pengguna
- Cara memeriksa: Kedua judul bagian tidak muncul di Beranda
- Sengaja tidak diubah: Variabel dicari dan populer masih dihitung di data layer (populer dipakai untuk unggulan); kode tidak terpakai dibiarkan agar perubahan kecil
- Jangan dibalik: Jangan menambahkan kembali kedua bagian itu


## #002 Urutan bagian Beranda
- Tanggal: 2026-12-20
- Oleh: Claude
- Status: selesai
- Permintaan pengguna: Rilisan terbaru pindahkan di bawah sedang Trending; Episode terbaru di bawah Rilisan terbaru
- Perubahan:
  - Urutan sekarang: Sedang Trending
  - Rilisan Terbaru Tahun Ini
  - Episode Terbaru
  - Donghua
  - bagian tema
- File: Aplikasi.kt (blok baris(...) di akhir layar Beranda)
- Alasan: Permintaan pengguna
- Cara memeriksa: Gulir Beranda: Rilisan Terbaru tepat di bawah Trending, lalu Episode Terbaru
- Jangan dibalik: Urutan ini keputusan pengguna


## #001 Ganti tab Intip menjadi Cuplikan
- Tanggal: 2026-12-20
- Oleh: Claude
- Status: selesai
- Permintaan pengguna: Tulisan intip jadi, Cuplikan
- Perubahan:
  - Label tab ketiga: "Intip" -> "Cuplikan"
- File: app/src/main/java/com/animekit/app/ui/Aplikasi.kt (daftar TAB)
- Alasan: Permintaan pengguna
- Cara memeriksa: Tab ketiga di bilah bawah bertuliskan Cuplikan
- Sengaja tidak diubah: Nama internal IkonIntip, LayarIntip, VideoIntip tetap, karena hanya label yang tampil ke pengguna

