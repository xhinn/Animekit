# Server Video Animekit v1

Server kecil (Node.js murni, tanpa dependensi npm) yang menyelesaikan halaman
episode Kuramanime menjadi alamat aliran video KuramaDrive — alur yang sama
dengan aplikasi (`KuramanimeSrc.kt`): `[data-kps]` -> JS aset
`window.process.env` -> GET auth berheader khusus -> hash -> halaman pemutar
-> `video#player > source`.

v1 HANYA KuramaDrive (yang sudah terbukti). Filemoon, StreamWish, StreamTape,
VidGuard adalah v2.

## Endpoint

| Endpoint | Hasil |
| --- | --- |
| `GET /health` | `{"ok":true}` |
| `GET /video?episode=<URL episode, url-encoded>` | `{"servers":[{"label","server","url"}]}` — daftar kosong bila tidak ada, tidak pernah error 500 |

## Jalan lokal

```sh
node server.js
# Server video Animekit v1 jalan di port 3000
```

Uji:

```sh
curl http://localhost:3000/health
curl "http://localhost:3000/video?episode=https%3A%2F%2Fv20.kuramanime.ing%2Fanime%2F5329%2Ffool-night%2Fepisode%2F1"
```

Port dari env `PORT` (bawaan 3000).

## Deploy ke Render (gratis, tanpa kartu)

1. Buat akun di [render.com](https://render.com) (daftar dengan GitHub).
2. Dashboard -> **New +** -> **Web Service** -> pilih repo **xhinn/Animekit**.
3. Isi:
   - **Root Directory**: `server`
   - **Build Command**: kosongkan (tidak ada build — Node murni, tanpa npm install)
   - **Start Command**: `node server.js`
   - **Instance Type**: Free
4. **Create Web Service**. Render memberi alamat `https://<nama>.onrender.com`.
5. Uji: `https://<nama>.onrender.com/health` harus balas `{"ok":true}`.
6. Uji video: `https://<nama>.onrender.com/video?episode=<URL episode, url-encoded>`.

Catatan:

- Paket gratis Render tidur sesudah 15 menit tanpa kunjungan; kunjungan
  berikutnya butuh ±30 detik untuk bangun. Trik penjaga: ping `/health`
  tiap 10 menit dari luar (mis. workflow GitHub Actions cron di repo ini
  atau UptimeRobot gratis) supaya server tidak tidur.
- Satu layanan jalan 24 jam memakai ±720 jam/bulan, pas di dalam jatah
  gratis Render (750 jam/bulan).
- Uji live dari VM tidak bisa (Cloudflare situs target memblokir IP VM);
  uji live harus dari server yang sudah ter-deploy.
