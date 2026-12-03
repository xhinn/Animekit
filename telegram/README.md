# Ambil Telegram — "Telegram saja"

Telegram sebagai satu-satunya catatan: yang mengambil menulis tautan ke
channel privat, aplikasi membaca dari channel itu. Tanpa server lain di
jalur tonton; yang bekerja di sini hanya GitHub Actions (jadwal tiap jam)
+ Bot API Telegram.

## Cara kerja

1. `ambil-telegram.js` membaca `daftar-episode.txt` (satu URL halaman
   episode per baris).
2. Tiap URL diambil alur KuramaDrive-nya (disalin dari `server/server.js`):
   halaman episode -> `[data-kps]` -> JS aset -> auth -> hash -> halaman
   pemutar -> `video#player > source`. Jalan pintas MP4 langsung tetap ada.
3. Hasilnya dikirim sebagai SATU pesan per episode ke channel lewat
   `POST /bot<TOKEN>/sendMessage`. Isi pesan:
   - baris pertama = URL halaman episode
   - baris berikut = JSON
     `{episode, sumber: "kuramanime", diambil: <ISO>, servers: [{label, url, header?}]}`
4. Sesudah semua pesan per episode, dikirim SATU pesan indeks (pesan
   terbaru di channel). Isi pesan:
   - baris pertama = `INDEKS`
   - baris berikut = JSON
     `{diperbarui: <ISO>, episode: {<URL episode>: {servers: [...]}, ...}}`
   Indeks memuat SEMUA episode di daftar yang berhasil diambil di jalan
   itu, masing-masing hanya 3 server terbaik (hemat tempat). Inilah yang
   mengatasi batas 100 pembaruan `getUpdates`: pesan terbaru selalu
   memuat seluruh daftar, jadi episode lama tidak lagi tenggelam.
   Bila indeks tidak muat dalam satu pesan (4096 karakter), episode dari
   akhir daftar dipotong — episode yang terpotong tetap terbaca lewat
   pesan per episode-nya sendiri.
5. Aplikasi (`TelegramCatatan.kt`) membaca pesan itu lewat
   `GET /bot<TOKEN>/getUpdates` (100 pembaruan terbaru, hanya
   `channel_post`): pesan TERBARU dicek dulu — bila itu pesan indeks dan
   memuat episode yang diminta, pakai isinya langsung; bila bukan indeks
   atau episode tidak ada di indeks, cari pesan per episode yang baris
   pertamanya = URL episode yang diminta, lalu pakai daftar server-nya.
   Pesan dianggap segar di bawah 2 jam; bila tidak ada pesan yang
   cocok/segar, aplikasi lanjut ke lapisan berikut (ambil langsung dari
   situs, lalu WebView).

Episode yang gagal diambil hanya dicatat dan dilewati — job tidak pernah
gagal karena satu episode.

## Menyiapkan bot + channel (sekali saja)

1. Di Telegram, buka `@BotFather` -> `/newbot` -> ikuti langkahnya sampai
   dapat token (bentuk `123456:ABC-DEF...`). Simpan token itu.
2. Buat channel privat baru (nama bebas, mis. `animekit-catatan`).
3. Tambahkan bot sebagai admin channel (buka info channel -> Admins ->
   tambah bot). Tanpa ini bot tidak bisa mengirim pesan.
4. Cari ID channel: kirim satu pesan apa pun ke channel, lalu buka di
   browser (ganti `<TOKEN>` dengan token bot):
   `https://api.telegram.org/bot<TOKEN>/getUpdates`
   Cari `channel_post` -> `chat` -> `id` (bentuk `-100...`). Itulah
   `CHANNEL_ID`.
5. Isi secret GitHub di repo (Settings -> Secrets and variables ->
   Actions): `BOT_TOKEN` = token bot, `CHANNEL_ID` = ID channel.
6. Tulis token + ID channel ke `server.json` (kolom `telegramToken` +
   `telegramChannel`) supaya aplikasi memakainya. Token DISIMPAN DI
   `server.json`, bukan di dalam aplikasi — supaya token bisa diganti
   tanpa update aplikasi.

## Keamanan token

- Token bot HANYA ada di dua tempat: secret GitHub (`BOT_TOKEN`) dan
  `server.json` (kolom `telegramToken`). JANGAN pernah menulis token di
  kode, di commit, di log, atau di chat.
- Bot HANYA admin di SATU channel ini dan tidak diberi kuasa lain
  (bukan admin grup lain, bukan pemilik apa pun). Bila token bocor,
  kerusakan terburuknya hanya pesan spam ke channel ini saja.
- Bila token bocor: buka `@BotFather` -> `/revoke` -> pilih bot -> token
  lama langsung mati; buat token baru, perbarui secret GitHub +
  `server.json`. TIDAK perlu build baru — token dibaca aplikasi dari
  `server.json`, bukan dari dalam aplikasi.

## Batas yang berlaku

- Pesan Telegram maksimal 4096 karakter: `ambil-telegram.js` hanya
  memasukkan server sampai pesan muat (maks 10 server per episode;
  indeks hanya 3 server terbaik per episode).
- `getUpdates` hanya mengembalikan 100 pembaruan terbaru — tapi pesan
  indeks (selalu yang terbaru di channel) memuat seluruh daftar episode,
  jadi episode lama tidak lagi tenggelam. Daftar tetap dijaga secukupnya
  (puluhan, bukan ratusan): bila indeks tidak muat satu pesan, episode
  dari akhir daftar mengandalkan pesan per episode-nya sendiri.
- Bot API gratis; batas umum ~30 pesan/detik — skrip mengirim 1 pesan
  per 0,5 detik, jauh di bawah batas.

## Uji lokal

```sh
BOT_TOKEN=<token> CHANNEL_ID=<id> node telegram/ambil-telegram.js telegram/daftar-episode.txt
```

Uji kirim ke server tiruan (tanpa menyentuh Telegram asli):

```sh
TELEGRAM_API=http://localhost:9000 BOT_TOKEN=uji CHANNEL_ID=-1001 node telegram/ambil-telegram.js
```
