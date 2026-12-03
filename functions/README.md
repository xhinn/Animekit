# Server video Animekit v1 — Cloudflare Pages Functions

Servernya ADA dan hidup di Pages. Gratis, tanpa tidur, 100.000
permintaan/hari. BUKAN server yang nyala terus: fungsi jalan tiap ada
permintaan, lalu mati lagi.

## Isi

- `api/video.js` — `GET /api/video?episode=<URL episode>` → daftar
  aliran KuramaDrive `{"servers":[...]}`; kosong bila tidak ada.
  Logika sama persis dengan `server/server.js` (dan `api/video.js`
  versi Vercel). v1 HANYA KuramaDrive.
- `api/health.js` — `GET /api/health` → `{"ok":true}`.

Kedua berkas mengekspor `onRequest` (routing berkas Pages) DAN
`export default { fetch }` (bentuk module Worker seperti
`server-cache/worker.js`), keduanya ke penangan yang sama. Runtime
Workers, bukan Node: hanya fetch bawaan, tanpa modul `http`.

## Deploy — cara 1: sambung repo (paling enak)

1. Buka dashboard Cloudflare → Workers & Pages → Create → Pages →
   Connect to Git → pilih repo `xhinn/Animekit`.
2. Project name: mis. `animekit-server` → alamat jadi
   `https://animekit-server.pages.dev`.
3. Framework preset: None. Build command: kosong. Build output
   directory: kosong (tidak ada situs statis — hanya Functions).
4. Save and Deploy. Tunggu build selesai (1-2 menit).

Uji sesudah deploy:

```
curl "https://animekit-server.pages.dev/api/health"
# {"ok":true}

curl "https://animekit-server.pages.dev/api/video?episode=<URL episode Kuramanime>"
# {"servers":[{"label":"1080p - KuramaDrive","server":"KuramaDrive","url":"..."}]}
```

## Deploy — cara 2: wrangler (dari VM, bila wrangler terpasang)

```
npx wrangler pages deploy --project-name animekit-server .
```

Perintah ini mengunggah folder proyek (termasuk `functions/`) dari
komputer yang menjalankannya. Token Cloudflare dibutuhkan
(`wrangler login` dulu).

## Batas gratis (paket Free)

- 100.000 permintaan/hari (reset tengah malam UTC; lewat dari itu
  balas Error 1027 sampai reset).
- 10 mdtk CPU per permintaan — waktu tunggu jaringan TIDAK dihitung.
  Alur KuramaDrive butuh 2-5 detik total tapi hampir semuanya
  menunggu situs; CPU-nya hanya regex ringan, jadi muat.
- Tanpa tidur, tanpa batas jam bulanan.
- Tidak ada larangan pemakaian non-komersial.

## Catatan

- Uji live HANYA bisa sesudah deploy: dari VM, Cloudflare memblokir
  IP VM (HTTP 403) bila mengambil halaman situs langsung.
- Alamat fungsi sesudah deploy ditulis ke `server.json` (kolom
  `serverVideo`) supaya aplikasi memakainya tanpa update aplikasi.
- v2 (nanti): Filemoon, StreamWish, StreamTape, VidGuard.
