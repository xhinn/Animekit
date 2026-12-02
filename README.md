# Animekit

Aplikasi Android untuk menonton anime sub Indonesia, model **AnibiPlay**:
aplikasi tipis (Kotlin + Jetpack Compose + Media3/ExoPlayer), video tidak
disimpan sendiri melainkan diambil dari situs sumber saat ditonton, dan seluruh
daftar sumber + aturan ambil hidup di berkas konfigurasi jauh **`pintu.json`**
yang disebar di banyak cermin (Hugging Face + GitLab, tanpa GitHub).

Akibatnya: situs sumber pindah alamat atau ganti pola -> cukup ubah
`pintu.json` di cermin; pengguna tidak perlu memasang ulang aplikasi.

## Isi repo

- `app/` — kode aplikasi (`com.animekit.app`): paket `config/` (konfigurasi jauh
  + penyimpanan lokal), `sumber/` (antarmuka sumber + Kuramanime), `ui/`
  (Beranda, Cari, Detail, Favorit, WebView), `putar/` (pemutar Media3).
- `CATATAN-BANGUN.md` — keadaan bangun yang jujur: apa yang selesai, apa yang
  belum terverifikasi, dan langkah uji berikutnya. **Baca berkas itu dulu**
  sebelum mengira aplikasi ini sudah terbukti jalan.

Sumber pertama yang diterapkan: Kuramanime (aliran KuramaDrive). Sumber lain
sudah tercatat di `pintu.json` dan menyusul satu per satu.
