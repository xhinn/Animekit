# Dapur Bersama — catatan bersama untuk tautan video Animekit

## Ide dalam satu kalimat

Tidak ada server pusat yang mengambil video.

HP pertama mengambil tautan video dari situs seperti biasa, lalu menitipkan
hasilnya di catatan bersama. HP berikutnya yang mau episode yang sama tinggal
membaca catatan — tanpa mengambil lagi.

## Kenapa ini trik baru

Server video biasa (lihat folder `server/`) mengerjakan alur ambil video di
server: buka halaman episode, baca skrip, minta hash, buka halaman pemutar.
Itu berat dan gampang kena batas gratis.

Penjaga catatan ini TIDAK PERNAH mengambil video. Tugasnya hanya dua:
menyimpan dan membaca. Karena itu pekerjaannya ringan sekali dan muat di
batas gratis Cloudflare Workers: 100.000 permintaan/hari, 10 milidetik CPU
per permintaan (menunggu jaringan tidak dihitung), KV gratis 100.000
baca/hari + 1.000 tulis/hari + 1 GB.

## Cara kerja

| Endpoint | Guna |
| --- | --- |
| `GET /` | Cek hidup: `{"ok":true,"nama":"animekit-cache"}` |
| `GET /ambil?episode=<URL episode>` | Baca catatan. Ada: `{"ada":true,"tautan":[...],"umurDetik":N}`. Tidak ada: `{"ada":false}` |
| `POST /simpan {"episode":...,"tautan":[...]}` | Tulis catatan. Berhasil: `{"ok":true}`. Gagal validasi: 400 `{"ok":false,"galat":...}` |

- **Kunci catatan** = SHA-256 (hex) dari URL episode. URL episode tidak
  pernah disimpan apa adanya.
- **Isi catatan** = `{"disimpan":<ms sejak epoch>,"tautan":[...]}`.
- **Validasi tulis** (supaya catatan tidak diisi sampah): episode harus URL
  http(s) milik situs yang dikenal (`kuramanime.ing` atau subdomainnya);
  tiap tautan harus alamat http(s) biasa — `data:`, `javascript:`, dan
  sejenisnya ditolak; paling banyak 10 tautan; tautan ganda dibuang.
  Yang tidak lolos validasi TIDAK PERNAH disimpan.

## Deploy lewat dashboard Cloudflare (tanpa wrangler, tanpa kartu)

1. Masuk ke dash.cloudflare.com (akun yang sama dengan katalog Pages).
2. **Buat catatan (KV):** Workers & Pages -> KV -> Create a namespace,
   nama `animekit-cache` -> Create. Catat ID-nya.
3. **Buat Worker:** Workers & Pages -> Create -> Worker -> nama
   `animekit-cache` -> Deploy. Lalu Edit code -> hapus isi contoh ->
   tempel seluruh isi `worker.js` -> Save and Deploy.
4. **Sambungkan catatan:** di halaman Worker -> Settings -> Variables ->
   KV Namespace Bindings -> Add binding: Variable name `CACHE`,
   pilih namespace `animekit-cache` -> Save and deploy.
5. **(Sangat disarankan) Pasang penjaga tulis:** Settings -> Variables ->
   Secrets -> Add secret: nama `KUNCI_TULIS`, isi kata sandi bersama.
   Sesudah ini, `POST /simpan` hanya diterima bila header
   `X-Animekit-Kunci` cocok. Tanpa ini, siapa pun bisa menulis catatan.
6. **Uji:** buka `https://animekit-cache.<subdomain>.workers.dev/` ->
   harus balas `{"ok":true,"nama":"animekit-cache"}`. Lalu
   `/ambil?episode=https://v20.kuramanime.ing/anime/5329/fool-night/episode/1`
   -> harus balas `{"ada":false}` (belum ada catatan).

## Rancangan integrasi aplikasi (belum dikerjakan — ini prototipe servernya)

1. Aplikasi mau memutar episode -> cek `GET /ambil?episode=<URL>` dulu.
2. Bila `ada:true` dan `umurDetik < 1800` (30 menit) -> pakai `tautan`
   itu langsung, tidak usah mengambil dari situs.
3. Bila `ada:false` atau sudah basi -> aplikasi mengambil sendiri dari
   situs seperti sekarang (alur di `KuramanimeSrc.kt`), lalu
   `POST /simpan` dengan hasil itu, supaya HP berikutnya tinggal baca.
4. Bila Worker mati / tidak terjangkau -> aplikasi mengambil sendiri
   seperti biasa. Catatan adalah jalan pintas, bukan ketergantungan.

## JUJUR — dua hal yang belum terbukti

1. **Umur aman 30 menit masih DUGAN.** Tautan video bertanda tangan bisa
   kedaluwarsa lebih cepat dari 30 menit, atau justru tahan lebih lama.
   Angka ini belum dites live dan hanya bisa dibuktikan dari Worker yang
   sudah ter-deploy, dengan episode asli. Bila ternyata basi, ambang
   30 menit diturunkan di aplikasi (bukan di Worker).
2. **Tulis dari HP butuh penjaga.** Prototipe ini membiarkan `POST /simpan`
   terbuka supaya mudah dites. Sebelum dibuka ke publik, pasang
   `KUNCI_TULIS` (langkah 5 di atas) dan simpan kata sandinya di aplikasi.
   Bila suatu hari catatan dirusak, ganti kata sandinya dan bersihkan KV.

## v2 — Pramasak (perbaikan untuk tiga keluhan atas v1)

Pengguna menilai v1 "kurang enak" di semua bagiannya: (1) yang nonton
pertama tetap menunggu, (2) catatan cepat basi, (3) kalau sepi tidak ada
yang membantu. v2 menjawab ketiganya:

1. **Pramasak — tidak ada lagi "yang pertama menunggu".**
   Job terjadwal `pramasak.yml` (GitHub Actions, tiap jam + bisa dijalankan
   manual) memasak episode-episode di `daftar-episode.txt` SEBELUM ada
   yang nonton: ia menjalankan server video v1 (`server/server.js`) di
   runner, meminta `/video` untuk tiap episode, lalu `POST /simpan`
   hasilnya ke Worker ini (logika di `pramasak.js`). Penonton pertama
   pun tinggal membaca catatan.
2. **Umur catatan diukur, bukan diduga.**
   `probe-umur.js` mengukur berapa lama sebuah tautan video benar-benar
   hidup (HEAD, jatuh ke GET Range 1 KB; Referer bila diberi):
   `node probe-umur.js <URL> [--referer <URL>] [--sekali]`
   atau berulang: `[--interval <detik>] [--maks <detik>]`.
   Angka hasil ukur inilah yang dipakai sebagai ambang segar catatan di
   aplikasi — menggantikan dugaan 30 menit dari v1. Sampai diukur, ambang
   tetap 30 menit.
3. **Tetap jalan saat sepi.**
   Bila catatan kosong atau basi, aplikasi tetap mengambil sendiri dari
   situs seperti sekarang, lalu menulis hasilnya ke catatan untuk HP
   berikutnya. Bila pramasak gagal mengambil (mis. situs memblokir IP
   runner), episode itu hanya dicatat di log dan dilewati — job tidak
   gagal, dan aplikasi tetap jalan seperti biasa.

### Menambahkan workflow pramasak (HARUS lewat web GitHub)

Berkas workflow **TIDAK BISA** di-push lewat API GitHub (konektor ditolak
403 untuk `.github/workflows/*`). Caranya:

1. Buka github.com/xhinn/Animekit -> Add file -> Create new file.
2. Nama berkas: `.github/workflows/pramasak.yml`.
3. Tempel isi `server-cache/pramasak.yml` (salinan dokumentasi — isi
   yang sama ada di `~/workspace/kerja-animekit/pramasak-workflow.yml`).
4. Pasang secrets (Settings -> Secrets and variables -> Actions):
   `WORKER_CACHE_URL` (alamat Worker, wajib) dan `KUNCI_TULIS`
   (kata sandi tulis Worker, bila dipasang).
5. Jalankan manual sekali (Actions -> Pramasak Dapur Bersama ->
   Run workflow) untuk membuktikan job hijau.

### Isi daftar episode

`daftar-episode.txt` baru berisi 1 episode yang URL-nya terverifikasi
(Fool Night Ep 1). Boruto: Naruto the Movie Ep 1 + satu judul populer
lain BELUM terverifikasi URL-nya dari sumber mana pun — jangan mengarang
ID/slug. Cara menambah: buka judul di situs/aplikasi, salin URL halaman
episodenya, tempel di baris baru.

### JUJUR v2 — yang belum terbukti

1. Pramasak live belum terbukti: runner GitHub mungkin juga diblokir
   Cloudflare seperti IP VM. Bila begitu, `/video` balas daftar kosong
   dan episode dilewati — job tetap hijau, tapi catatan tidak terisi.
   Pembuktiannya hanya dari run workflow pertama.
2. Umur tautan yang aman masih menunggu hasil `probe-umur.js` terhadap
   tautan video asli (dari cache Worker). Probe hanya mengukur — tautan
   yang sudah mati tidak bisa dihidupkan lagi, hanya bisa dimasak ulang.

## Batas yang perlu diingat

- Tulis KV gratis: 1.000/hari. Satu episode yang ramai ditonton berkali-kali
  hanya menulis sekali (yang pertama), sisanya membaca — jadi jatah tulis
  aman. Bila suatu hari tulis habis, HP tetap mengambil sendiri seperti
  biasa; yang hilang hanya jalan pintasnya.
- Baca KV gratis: 100.000/hari. Satu putar = satu baca. Bila habis,
  aplikasi mengambil sendiri seperti biasa.
