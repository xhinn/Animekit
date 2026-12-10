# Catatan Uji — Animekit (klien Telegram)

Aplikasi uji hasil perintah pengguna 2026-12-10 18:13 WITA, nama
**Animekit** (arahan 18:15 WITA). Salinan proyek MkvPlay v1
(`~/workspace/projects/mkvplay/`, tidak diubah) yang diganti rantai
sumbernya: bukan lagi katalog HF, melainkan klien Telegram di dalam
aplikasi.

- applicationId: `com.animekit.app` (berdampingan dengan MkvPlay lama
  `com.mkvplay.app`, tidak menimpa apa pun).
- APK uji: `~/workspace/animekit-uji.apk` (release minify, tanda tangan
  debug — bukan untuk sebar).

## Rantai yang dibuktikan

1. **Masuk**: penonton masuk akun Telegram-nya sendiri (nomor HP ->
   kode -> kata sandi 2FA bila ada). Sesi TDLib tersimpan di penyimpanan
   privat aplikasi. Ini satu-satunya layar yang menyebut Telegram.
2. **Gabung otomatis**: sesudah masuk, aplikasi bergabung ke kanal
   gudang privat memakai tautan undangan tertanam
   (`checkChatInviteLink`/`joinChatByInviteLink`). Penonton tidak
   pernah melihat nama kanal atau daftar chat.
3. **Daftar episode**: riwayat kanal gudang dibaca, pesan video tampil
   sebagai daftar tontonan berlabel Animekit.
4. **Putar**: server HTTP lokal dalam aplikasi (127.0.0.1, port acak,
   token acak per episode) melayani permintaan Range mpv dari unduhan
   rentang TDLib (`downloadFile` offset/limit sinkron, potongan
   256 KiB membesar ke 2 MiB). Beberapa sambungan Range bersamaan
   dilayani; unduhan TDLib diserialkan satu kunci (TDLib hanya menampung
   satu DownloadFile tertunda per berkas) tetapi TDLib mengunduh
   potongan secara sejajar di dalamnya. Pemutar mpv sama seperti v1.

## TDLib

- Artefak: `com.github.tdlibx:td:1.8.56` via JitPack (calon utama
  laporan riset `~/workspace/projects/telegram-jalur/uji-klien-telegram-2026-12.md`).
  API `org.drinkless.tdlib.Client`/`TdApi`, native `libtdjni.so`.
- Aturan keep R8: seluruh `org.drinkless.tdlib.**` + metode native.

## Rahasia

api_id/api_hash + tautan undangan dibaca saat bangun dari
`rahasia.properties` di akar proyek (izin 600, masuk .gitignore) dan
ditanam lewat BuildConfig. Nilainya tidak pernah ditulis di log,
catatan, atau laporan. Berkas asal: `.env` + `tautan-gudang.txt` di
`~/workspace/projects/telegram-jalur/`.

## Batas bukti

Kompilasi + isi APK dibuktikan di mesin asisten. Masuk akun + gabung
kanal + putar hanya bisa dibuktikan di HP pengguna (tidak ada
emulator/KVM di VM). Keputusan identitas api_id untuk sebar publik
belum diambil — api_id sekarang terikat nomor satu-satunya pengguna.

## Pemilih kualitas (0.2-uji, 2026-12-10)

- Pesan kanal berketerangan "Judul — Episode N [1080p|720p|480p]"
  dikelompokkan menjadi judul -> episode -> pilihan kualitas
  (`data/KatalogAnimekit.kt`); pesan tanpa label tetap tampil sebagai
  episode biasa satu berkas. Stok ulang kualitas sama: pesan terbaru
  yang dipakai.
- Ketuk episode berkualitas banyak membuka pemilih kualitas (label +
  ukuran berkas, centang pada pilihan terakhir); pilihan terakhir
  diingat di prefs `pilihan_kualitas` (bawaan awal 720p).
- Di pemutar ada menu kualitas: ganti berkas di tengah putar dengan
  posisi dipertahankan (posisi sama untuk semua kualitas satu episode).
- APK 0.2-uji versionCode 2 menimpa `~/workspace/animekit-uji.apk`.
  Batas bukti sama: tampilan pemilih dibuktikan di HP pengguna.
