# Animekit

Aplikasi Android: pemutar anime dari kanal Telegram gudang privat.

Penonton masuk akun Telegram-nya sendiri di aplikasi, aplikasi
bergabung otomatis ke kanal gudang, lalu daftar judul dan episode
dibaca dari riwayat pesan kanal itu.

- Cara membangun + catatan: **CATATAN-BANGUN.md**
- Catatan uji klien Telegram: **CATATAN-UJI.md**
- Isi proyek bersih ini: **BACA-DULU.md**

Build di GitHub Actions memakai secret repo `TG_API_ID`,
`TG_API_HASH`, dan `TAUTAN_UNDANGAN` untuk membuat
`rahasia.properties` saat build. Berkas rahasia itu tidak ikut
ter-commit.
