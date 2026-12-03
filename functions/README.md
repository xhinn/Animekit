# animekit-api — API sendiri Animekit (Cloudflare Pages Functions)

Servernya ADA dan hidup di Pages. Gratis, tanpa tidur, 100.000
permintaan/hari. BUKAN server yang nyala terus — fungsi ini jalan
tiap ada permintaan, lalu mati lagi.

Aplikasi memanggil API ini untuk katalog/cari/detail/episode/putar;
API yang mengambil dari ZokoAnime (HiAnime) + memakai cache edge,
supaya aplikasi tidak menyentuh situs lain langsung (terlihat
independent seperti AnibiPlay). API SAJA — tidak ada cadangan ambil
langsung di aplikasi (perintah pengguna "Jangan ada cadangan",
2026-12-03): bila API belum hidup, aplikasi menampilkan kosong.

## Endpoint (sesudah deploy: https://animekit-api.pages.dev)

- `GET /api/health` → `{"ok":true,"nama":"animekit-api","versi":1,...}`
- `GET /api/katalog?sumber=<id>` → `{"sumber":id,"judul":[...]}`
  (rilisan terbaru / sedang tayang satu sumber; cache 1 jam)
- `GET /api/cari?sumber=<id>&q=<kata>` → `{"sumber":id,"judul":[...]}`
  (cache 10 menit)
- `GET /api/detail?sumber=<id>&url=<alamat judul>`
  → `{"judul":{...},"sinopsis":"...","episode":[...]}`
  (cache 30 menit; gagal = `{"judul":null,"sinopsis":null,"episode":[]}`)
- `GET /api/episode?sumber=<id>&url=<alamat episode>`
  → `{"servers":[{"label","server","url"}]}` (sadar sumber; cache 10 menit)
- `GET /api/putar?sumber=zokoanime&mal=<id MAL>&ep=<n>`
  → master .m3u8 yang ditulis ulang: alamat varian dijadikan absolut
  + trek subtitle disisipkan (Indonesia `DEFAULT=YES` — penyedia bila
  ada, cache terjemahan pabrik bila tidak — lalu Inggris); cache 1 jam

Semua endpoint TIDAK PERNAH error 500: sumber mati / halaman berubah /
parse kosong = daftar kosong + kolom `galat`. Aplikasi menampilkan kosong
— API saja, tanpa cadangan (perintah "Jangan ada cadangan"). Tanpa data palsu.

Sumber: zokoanime (modul di `_sumber/`).
Alamat dasar tiap sumber dibaca dari server.json cermin data-aplikasi
(lihat `_daftar.js`); bila tidak bisa diambil, dipakai tabel bawaan
(alamat terakhir diketahui).

Bentuk jawaban SAMA PERSIS dengan kelas langsung di aplikasi (id judul
`zokoanime:<kitsuId>`, alamat episode `zokoanime:<kitsuId>:<malId>:<ep>`)
— jadi kartu API dari beberapa sumber bergabung jadi satu oleh
SumberGabungan, tanpa duplikat.

## Isi folder

- `_bantu.js` — pembantu bersama (fetch, cache edge, balasan JSON, CORS).
- `_daftar.js` — daftar modul sumber + alamat dasar dari server.json.
- `_sumber/<id>.js` — tiap sumber: `{beranda, cari, detail, video}`.
- `api/katalog.js`, `api/cari.js`, `api/detail.js`, `api/episode.js`,
  `api/putar.js`, `api/health.js` — rute (tiap berkas mengekspor
  `onRequest` untuk routing berkas Pages DAN `export default { fetch }`
  bentuk module Worker).
- Berkas/direktori berawalan `_` tidak jadi rute — hanya bisa diimpor.

## Deploy

Lihat `~/workspace/kerja-animekit/api-sendiri/LANGKAH-DEPLOY.md`
(ringkasan: cara 1 sambungkan repo di dashboard Cloudflare, project
name `animekit-api`, tanpa token; cara 2 workflow
`deploy-pages.yml` + secret `CLOUDFLARE_API_TOKEN` dan
`CLOUDFLARE_ACCOUNT_ID`).

Sesudah deploy, tulis ke `server.json` (repo `xhinn/data-aplikasi`):
`"apiUrl": "https://animekit-api.pages.dev"` — aplikasi lalu memakai
API tanpa update aplikasi. Tanpa kolom ini aplikasi jalan seperti dulu.

Uji sesudah deploy:

```
curl "https://animekit-api.pages.dev/api/health"
# {"ok":true,"nama":"animekit-api","versi":1,...}

curl "https://animekit-api.pages.dev/api/katalog?sumber=zokoanime"
# {"sumber":"zokoanime","judul":[...]}

curl "https://animekit-api.pages.dev/api/putar?sumber=zokoanime&mal=17895&ep=1"
# #EXTM3U ... #EXT-X-MEDIA:TYPE=SUBTITLES,...LANGUAGE="id",NAME="Indonesia",DEFAULT=YES...
```

## Batas gratis (paket Free)

- 100.000 permintaan/hari (reset tengah malam UTC; lewat dari itu
  balas Error 1027 sampai reset).
- 10 mdtk CPU per permintaan — waktu tunggu jaringan TIDAK dihitung.
  Alur putar (embed -> master -> tulis ulang) butuh 1-3 detik total
  tapi hampir semuanya menunggu situs; CPU-nya hanya regex ringan,
  jadi muat.
- Tanpa tidur, tanpa batas jam bulanan.
- Tidak ada larangan pemakaian non-komersial.

## Catatan

- Uji live HANYA bisa sesudah deploy: dari VM, Cloudflare memblokir
  IP VM (HTTP 403) bila mengambil halaman situs langsung.
- Katalog/cari/detail ZokoAnime diambil dari API Kitsu (judul, poster,
  jumlah episode, id MAL); video dari embed zokoanime.video
  (`window.__P` base64 + XOR `"otaku-embed-v1"`). Master .m3u8 asli
  TIDAK membawa trek subtitle — `/api/putar` menyisipkannya
  (Indonesia dari penyedia bila ada, dari cache terjemahan pabrik
  `sub/zoko/<mal>-e<ep>.vtt` di repo data-aplikasi bila tidak).
  Subtitle .vtt penyedia butuh header Referer = URL embed — pemutar
  aplikasi mengirimnya (VideoSumber.header).
- server/ (Node) dan api/ (Vercel) adalah salinan lama jalur video
  saja; canonical animekit-api adalah folder functions/ ini.
