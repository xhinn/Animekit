# Catatan Perbaikan

Riwayat setiap perubahan pada proyek ini, entri terbaru di atas.
Agen yang akan mengubah kode (misalnya Muse): baca bagian "Sengaja tidak diubah"
dan "Jangan dibalik" pada entri terkait sebelum bekerja.

<!-- ENTRI-BARU-DI-SINI -->

## Klik iklan dimatikan
- Tanggal: 2027-01-02
- Oleh: Claude
- Status: belum diuji di perangkat
- Permintaan pengguna: matikan klik iklan
- Perubahan: ketuk video iklan tidak lagi membuka browser
- File: pemutar/Iklan.kt
- Cara memeriksa: ketuk iklan; tidak terjadi apa-apa

## Kontrol episode disembunyikan selama iklan
- Tanggal: 2027-01-02
- Oleh: Claude
- Status: belum diuji di perangkat
- Permintaan pengguna: perbaiki kontrol yang menimpa iklan
- Perubahan: judul, tombol, garis waktu, dan gestur pemutar tidak tampil selama iklan; ketukan membuka tautan iklan; ada lingkaran memuat
- File: pemutar/LayarPutar.kt, pemutar/Iklan.kt
- Cara memeriksa: putar episode; saat iklan hanya video dan label, tombol Kembali HP tetap berfungsi, sesudahnya kontrol normal

## Iklan dijeda di latar dan tidak menahan episode saat macet
- Tanggal: 2027-01-02
- Oleh: Claude
- Status: belum diuji di perangkat
- Permintaan pengguna: perbaiki bug nomor 1 dan 3
- Perubahan: iklan dijeda saat aplikasi di latar, macet 8 detik dilewati, label dan laporan tayang hanya saat video tampil
- File: pemutar/Iklan.kt, pemutar/LayarPutar.kt
- Cara memeriksa: tekan Home saat iklan (suara berhenti, lanjut saat kembali); jaringan lambat, iklan macet dilewati

## Iklan lebih tahan terhadap variasi respons
- Tanggal: 2027-01-02
- Oleh: Claude
- Status: belum diuji di perangkat
- Permintaan pengguna: iklan tidak muncul
- Perubahan: CDATA berbaris baru terbaca, respons Wrapper diikuti, MP4 didahulukan, penyebab gagal dicatat ke Logcat (IklanAK)
- File: pemutar/Iklan.kt, UjiIklanTest.kt
- Cara memeriksa: akun gratis, putar episode online; bila iklan tidak tampil, lihat Logcat dengan tag IklanAK

## Iklan penuh tanpa Lewati
- Tanggal: 2027-01-02
- Oleh: Muse
- Status: selesai
- Permintaan pengguna: iklan penuh, ditonton sampai habis baru episode mulai
- Perubahan: tombol Lewati dan hitung mundur dihapus; iklan selesai saat video habis (batas keras 35 detik tetap), gagal/kosong langsung lewat; string Lewati dihapus 11 bahasa
- File: pemutar/Iklan.kt, strings.xml 11 bahasa
- Cara memeriksa: akun gratis, putar episode; iklan tampil tanpa Lewati, sesudah habis video jalan sendiri. Premium dan offline tetap bebas iklan
- Jangan dibalik: tanpa tombol Lewati atas perintah pengguna; batas keras dan jalan gagal/kosong wajib tetap supaya episode tidak terhalang

## Iklan tidak pernah tampil diperbaiki
- Tanggal: 2027-01-02
- Oleh: Muse
- Status: selesai
- Permintaan pengguna: perbaiki bug iklan dan rilis 1.2.3
- Perubahan: pembaca respons iklan membatasi nama tag persis, tag pembungkus tidak lagi tertangkap sebagai isi; berkas video iklan terbaca, iklan tampil sebelum episode
- File: pemutar/Iklan.kt, UjiIklanTest.kt
- Cara memeriksa: akun gratis, putar episode; iklan tampil, Lewati muncul sesudah 5 detik, sesudah selesai/dilewati video jalan sendiri. Premium dan offline tetap bebas iklan
- Jangan dibalik: regex isi() dan Tracking wajib memakai batas nama tag (?=[\s>]); fixture tes wajib berstruktur pembungkus seperti respons asli

## Video langsung mulai sesudah iklan
- Tanggal: 2027-01-01
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: Perbaiki kenapa menekan putar video tidak langsung mulai
- Perubahan: niat putar tidak lagi dimatikan selama iklan; iklan yang habis saat aplikasi di latar tidak memutar video
- File: pemutar/LayarPutar.kt
- Cara memeriksa: akun gratis, putar episode; sesudah iklan selesai atau dilewati video jalan sendiri. Ulangi dengan tekan Home saat iklan
- Jangan dibalik: "ingin" hanya disalin dari player sesudah iklanSelesai

## Judul Masuk di kiri atas
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: judul Masuk, konsisten dengan halaman lain
- Perubahan: kepala halaman Masuk (tampilan daftar: Buat akun) dengan garis bawah; formulir tetap di tengah
- File: ui/LayarMasukEmail.kt
- Cara memeriksa: build; buka masuk email, buka keyboard, pindah ke Daftar

## Kata Daftar dibedakan
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: bedakan tulisan Daftar supaya tidak bingung
- Perubahan: kata aksi (Daftar/Masuk) putih tebal, pertanyaan tetap abu-abu; teks Jepang diberi tanda tanya
- File: ui/LayarMasukEmail.kt, res/values-ja/strings.xml
- Cara memeriksa: build; buka masuk email, pindah ke Daftar

## Judul Masuk dengan Email dihapus
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: hapus tulisan Masuk dengan Email
- Perubahan: judul di layar masuk email dihapus beserta teksnya; judul Buat akun di tampilan Daftar tetap ada
- File: ui/LayarMasukEmail.kt, res/values*/strings.xml
- Cara memeriksa: build; buka masuk email, pindah ke Daftar

## Halaman masuk email di tengah
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: posisikan halaman masuk dengan email di tengah
- Perubahan: judul dan formulir di tengah layar (juga tampilan Daftar); tetap bisa digulir saat keyboard terbuka
- File: ui/LayarMasukEmail.kt
- Cara memeriksa: build; buka Masuk dengan Email, buka keyboard, pindah ke Daftar

## Dialog Keluar diringkas
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: dialog keluar diringkas, tombol Keluar, konsisten di aplikasi
- Perubahan: foto, nama, dan email di dialog dihapus; tombol menjadi Keluar
- File: ui/LayarLain.kt
- Cara memeriksa: build; Kelola akun, tekan Keluar

## Ikon cara masuk tanpa latar
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: ikon Discord, email, Google tanpa latar
- Perubahan: lingkaran latar dihapus; ikon 20 dp di akun aktif dan riwayat
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun

## Tombol kembali di Kelola akun dihapus
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: hapus tombol < supaya konsisten dengan aplikasi
- Perubahan: kepala halaman memakai KepalaHalaman; kembali lewat tombol/gestur HP
- File: ui/LayarLain.kt, res/values*/strings.xml
- Cara memeriksa: build; buka Kelola akun lalu geser kembali
- Jangan dibalik: jangan tambah tombol kembali lagi

## Garis di bawah nama akun dihapus
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: hapus garis di bawah nama lalu rapikan
- Perubahan: garis pemisah di bawah akun aktif dihapus; Keluar dirapatkan ke nama
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun

## Login Discord tanpa email
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: login Discord tanpa menampilkan email
- Perubahan: email akun Discord tidak tampil di tab Akun, Kelola akun, riwayat, dan dialog Keluar
- File: ui/LayarLain.kt
- Cara memeriksa: build; masuk Discord, buka tab Akun, Kelola akun, dan tekan Keluar
- Jangan dibalik: akun Google dan email tetap menampilkan email

## Keluar merah dan Hapus akun lebih kecil
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: Hapus akun lebih kecil, Keluar juga merah
- Perubahan: teks Keluar di Kelola akun merah D93A3F; Hapus akun 14 sp menjadi 12 sp
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun

## Kelola akun diringkas
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: buat lebih ringkas dan rapi
- Perubahan: ikon, nama, dan email jadi satu baris; label Email dihapus; Riwayat akun disembunyikan bila kosong
- File: ui/LayarLain.kt, res/values*/strings.xml
- Cara memeriksa: build; buka Kelola akun dengan dan tanpa riwayat

## Hapus akun berwarna merah
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: Hapus akun merah
- Perubahan: teks Hapus akun dari abu-abu menjadi merah D93A3F, sama dengan tombol bahaya di dialog
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun

## Riwayat Discord hanya nama
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: riwayat Discord hanya nama, tanpa email
- Perubahan: baris riwayat akun Discord tidak menampilkan email
- File: ui/LayarLain.kt
- Cara memeriksa: masuk Discord, Keluar, masuk akun lain, buka Kelola akun
- Sengaja tidak diubah: bagian akun aktif di atas tetap menampilkan email

## Riwayat akun Discord menyimpan nama dan email
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: menanyakan tampilan riwayat akun Discord
- Perubahan: akun Discord dicatat ulang sesudah nama dan email terisi, supaya baris riwayat tidak kosong
- File: data/AkunGoogle.kt
- Cara memeriksa: masuk Discord, Keluar, masuk akun lain, buka Kelola akun

## Ikon riwayat akun disamakan
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: ikon riwayat jangan besar, samakan
- Perubahan: ikon riwayat 36 dp menjadi 28 dp, sama dengan ikon di label Email
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun dengan riwayat akun

## Ikon besar di Kelola akun dihapus
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: tidak perlu ikon besar
- Perubahan: ikon besar di samping nama dihapus; ikon cara masuk kini kecil di samping label Email
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun

## Ikon cara masuk menggantikan foto di Kelola akun
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: tidak usah foto, cukup ikon sesuai cara masuk
- Perubahan: akun aktif dan riwayat memakai ikon Google, Discord, atau email
- File: ui/LayarLain.kt
- Cara memeriksa: build; buka Kelola akun dengan akun Google dan email
- Jangan dibalik: foto di tab Akun tetap ada

## Foto dan riwayat akun di Kelola akun
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: tampilkan ikon/akun dan riwayat akun yang pernah login
- Perubahan: foto dan nama akun aktif; daftar maksimal 4 akun sebelumnya di perangkat ini (tanpa sandi/token); akun yang dihapus keluar dari riwayat
- File: data/RiwayatAkun.kt, data/AkunGoogle.kt, ui/LayarLain.kt, res/values*/strings.xml
- Cara memeriksa: masuk akun A, buka tab Akun, Keluar, masuk akun B, buka Kelola akun
- Sengaja tidak diubah: baris riwayat hanya tampilan, belum bisa diketuk

## Desain ulang Kelola akun
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: desain seperti contoh, konsisten dengan aplikasi
- Perubahan: tombol kembali, email sesi, baris Keluar, Hapus akun di dasar layar (dengan konfirmasi; akun email isi sandi); teks ganti_akun dihapus; hapusAkun menolak bila masuk ulang memakai akun lain
- File: ui/LayarLain.kt, data/AkunGoogle.kt, res/values*/strings.xml
- Cara memeriksa: build; uji Keluar, batal hapus, dan hapus dengan akun percobaan (Google, email, Discord)
- Sengaja tidak diubah: "Keluar dari semua perangkat" tidak dibuat karena butuh endpoint server

## Halaman Kelola akun dikosongkan
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: kosongkan halaman Kelola akun, mau desain ulang
- Perubahan: baris Ganti akun dan Keluar dihapus, tinggal judul; SEMENTARA tidak ada tombol keluar akun di aplikasi
- File: ui/LayarLain.kt
- Cara memeriksa: build; masuk, buka tab Akun, ketuk nama
- Sengaja tidak diubah: parameter onGanti/onKeluar, LembarKeluar, dan teks ganti_akun/keluar_akun tetap ada untuk desain baru

## Sinopsis Detail siap saat judul diklik
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: judul saat diklik sinopsis memuat, harusnya langsung siap
- Perubahan: semua kartu judul menyiapkan sinopsis; yang sedang di layar diambil dulu (jeda 350 -> 100 md, antrean 60 -> 200, simpanan 300 -> 1500); Detail memakai shard lokal dan hasil prefetch yang baru tiba
- File: data/SinopsisPrefetch.kt, ui/LayarDetail.kt, ui/Aplikasi.kt, ui/LayarJadwal.kt, ui/LayarLain.kt
- Cara memeriksa: tunggu Beranda tampil 1-2 detik, ketuk judul; sinopsis langsung ada

## Poster dan sinopsis Detail tidak loncat saat kembali
- Tanggal: 2026-12-31
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: perbaiki bug poster loncat dan sinopsis
- Perubahan: daftar musim diingat dan daftar episode menunggunya; gambar atas dan ubin episode diingat (maks 32 MB) sehingga tidak abu-abu saat kembali; tinggi sinopsis 3 baris selalu disediakan; sinopsis Pemutar memakai info di memori
- File: ui/Komponen.kt, ui/LayarDetail.kt, pemutar/LayarPutar.kt
- Cara memeriksa: buka Detail, putar episode, kembali; poster langsung tampil dan daftar episode tidak bergeser

## Dialog seragam
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: dialog seragam
- Perubahan: bahasa dialog diseragamkan formal dan konsisten (Indonesia dan Inggris); tombol dialog tanpa tebal/warna/ukuran khusus; tombol Mengerti menjadi Tutup; keterangan keluar akun dihapus
- File: ui/Komentar.kt, ui/LayarDetail.kt, ui/LayarLain.kt, ui/LayarUnduhan.kt, res/values*/strings.xml
- Cara memeriksa: buka dialog masuk komentar, hapus akun, unduhan, dan Premium; bahasa dan tombol seragam

## Promo hanya sekali beli
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai di aplikasi (belum di-build, tes belum dijalankan); server belum diubah
- Permintaan pengguna: promo hanya sekali beli
- Perubahan: akun yang pernah Premium melihat Reguler Rp15.000, bukan Promo; pesanan promo tidak disiapkan untuknya
- File: data/Premium.kt, ui/LayarLain.kt
- Cara memeriksa: akun baru melihat Promo; akun dengan Premium habis melihat Rp15.000
- Belum: server (ServerGO) harus menolak promo30 untuk akun yang pernah membeli

## Paket ganda di halaman Premium
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: perbaiki bug di halaman Premium (tangkapan layar)
- Perubahan: baris Bebas iklan 30 hari Rp15.000 disembunyikan; harga itu tetap tampil dicoret di baris Promo
- File: ui/LayarLain.kt
- Cara memeriksa: Akun > Premium; hanya ada Promo 30 hari dan 2 bulan

## Bug Cuplikan: ketuk lanjut dan audio dub
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: periksa bug di Cuplikan
- Perubahan: satu ketuk melanjutkan video yang dijeda sistem; dub tidak dipilih sebelum daftar sumber lengkap diterima
- File: ui/Aplikasi.kt
- Cara memeriksa: putar musik aplikasi lain lalu kembali dan ketuk video sekali; geser judul yang punya audio Jepang dan Inggris

## Samakan halaman dengan Beranda dan transisi halus
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: semua halaman konsisten seperti Beranda dan lebih mulus
- Perubahan: pindah tab, halaman Akun, dan kotak notifikasi memudar 150 ms; judul halaman 20 sp seperti judul bagian Beranda; sudut gambar Unduhan 12 dp seperti poster
- File: ui/Aplikasi.kt, ui/LayarLain.kt, ui/LayarUnduhan.kt
- Cara memeriksa: build; pindah antar tab dan buka halaman di Akun

## Baris Ganti akun dihapus dari Akun
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: Hapus barisan ganti akun
- Perubahan: baris Ganti akun dan kode serta teks yang hanya dipakainya dihapus; untuk berganti akun pengguna Keluar lalu Masuk lagi
- File: ui/LayarLain.kt, data/AkunGoogle.kt, res/values*/strings.xml
- Cara memeriksa: masuk, buka tab Akun; Hapus akun tepat di bawah Bahasa; Keluar lalu Masuk dengan Google

## Bersihkan kode layar Tampilan
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: bersihkan yang tidak dipakai
- Perubahan: LayarTampilan, komponen pembantunya, dan teks yang hanya dipakainya (semua bahasa) dihapus; menggantikan "Sengaja tidak diubah" pada entri di bawah
- File: ui/Tampilan.kt, res/values*/strings.xml
- Cara memeriksa: build; tab Akun terbuka, avatar dan bingkai premium tampil
- Sengaja tidak diubah: AvatarSaya, AvatarBingkai, bingkaiTerpilih, tampilkanEmail masih dipakai

## Baris Tampilan dihapus dari Akun
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, belum dicoba di HP)
- Permintaan pengguna: Hapus barisan tampilan
- Perubahan: baris Tampilan di tab Akun dan jalur navigasinya dihapus; pilihan bingkai, animasi bingkai, dan tampilkan email tidak bisa diubah lagi dari aplikasi (nilai tersimpan tetap dipakai)
- File: ui/LayarLain.kt
- Cara memeriksa: tab Akun; bagian Pengaturan dimulai dari Notifikasi
- Sengaja tidak diubah: LayarTampilan di ui/Tampilan.kt dan teksnya tetap ada supaya mudah dikembalikan

## Anti-buffering: cadangan lebih tebal, ulang muat lebih sabar
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: buat anti buffering
- Perubahan: buffer minimum naik (Wi-Fi 60 ke 100 dtk, seluler 50 ke 75 dtk, heap kecil 40 ke 50 dtk), maksimum tetap; segmen gagal diulang dengan jeda 0,5-1-2-4-5 dtk (sebelumnya 0,5-1-1-1-1)
- File: pemutar/LayarPutar.kt, UjiBufferPutarTest.kt, UjiPutarTest.kt
- Cara memeriksa: putar episode, tunggu 1 menit, matikan data 10 detik lalu nyalakan; video terus jalan

## Tombol lebar dan layar penuh di pemutar diperbesar
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, belum dicoba di HP)
- Permintaan pengguna: tombol pembesar dan pelebar terlalu kecil
- Perubahan: ikon 20 jadi 28 dp, area ketuk 36 jadi 48 dp, potret dan lanskap; Lewati Opening di potret naik dari 40 ke 52 dp supaya tidak menempel
- Lewati Opening: tepi kanan sejajar ikon layar penuh, teks semi tebal satu baris
- File: pemutar/LayarPutar.kt
- Cara memeriksa: putar episode, cek potret dan lanskap; tombol tidak menimpa Lewati Opening

## Layar Masuk tidak lagi mental
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, belum dicoba di HP)
- Permintaan pengguna: masuk ke layar Masuk terasa mental, perbaiki
- Perubahan: Masuk dari Akun dan Pustaka jadi lapisan pudar 150 ms di atas tab; bar navigasi tidak dicabut; video latar disiapkan sesudah pudar selesai
- File: ui/Aplikasi.kt, ui/LayarLain.kt
- Cara memeriksa: Akun > Masuk, tutup; ulangi dari Pustaka; tombol kembali dari Masuk, form email, dan Ketentuan; masuk dengan Google lalu layar menutup

## Pindah halaman lebih ringan: Beranda tetap hidup di bawah Detail
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: perbaiki perpindahan halaman, Muse yang build APK
- Perubahan: Detail jadi lapisan di atas halaman tab, pudar masuk dan keluar 150 ms (permintaan pengguna, bukan geser); halaman di bawahnya diam (video Cuplikan, geser hero, pra-ambil Beranda berhenti); Daftar Saya dan Dinilai dibaca ulang sepulang dari Detail; profil awal baseline-prof.txt
- File: ui/Aplikasi.kt, ui/LayarLain.kt, app/src/main/baseline-prof.txt
- Cara memeriksa: build release; gulir Beranda, buka Detail, kembali (posisi tetap, tanpa kedip); buka Detail dari Cuplikan (tidak ada suara); ubah Daftar Saya di Detail lalu kembali; putar episode lalu kembali

## Saringan Cari macet dan label musim kembar (nomor disesuaikan saat digabung)
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: periksa bug lalu perbaiki
- Perubahan: urutan "Baru diperbarui" tanpa data (mis. offline) tidak lagi membuat genre/pencarian macet; label musim selalu unik sehingga pilihan tidak membuka judul yang salah
- File: ui/LayarLain.kt, ui/LayarDetail.kt
- Cara memeriksa: hapus data aplikasi atau pakai HP tanpa daftar tersimpan, matikan jalur ke sumber episode, pilih Baru diperbarui, lalu ganti genre

## Perbaikan bug Beranda (nomor disesuaikan saat digabung)
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, tes belum dijalankan)
- Permintaan pengguna: periksa bug beranda, perbaiki semua
- Perubahan: judul tamat tidak lagi hilang dari Beranda; simpanan Episode Terbaru dan Donghua punya waktu sendiri; Episode Terbaru mengikuti urutan sumber (entri diff tetap di depan); Rilisan dilengkapi tahun lalu bila kurang, judul barisnya jadi "Rilisan Terbaru", lencana BARU hanya tahun berjalan
- File: ui/Aplikasi.kt, res/values*/strings.xml

## Pilih musim di Detail (nomor disesuaikan saat digabung)
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: tombol pindah musim seperti contoh screenshot
- Perubahan: tombol judul di atas daftar episode membuka lembar bawah berisi musim lain (judul dasar sama, urut tahun); film, spesial, musik tidak ikut
- File: ui/LayarDetail.kt, ui/Aplikasi.kt
- Catatan: pengelompokan lewat judul; musim bernama sangat berbeda tidak ikut

## Urutan "Baru diperbarui" di Cari (nomor disesuaikan saat digabung)
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: tambah pilihan seperti "Recently updated"
- Perubahan: pilihan urut baru memakai daftar episode terbaru dari sumber, sisanya menurut urutan masuk katalog
- File: ui/LayarLain.kt, ui/Aplikasi.kt, res/values*/strings.xml
- Lalu (permintaan pengguna "yang lain hapus"): pilihan Skor, Terbaru, A-Z dihapus; tersisa Populer dan Baru diperbarui
- Perbaikan cakupan: daftar diambil sampai 10 halaman (maks 1000 per ambil), disimpan 30 menit; paginasi sumber belum diuji dari sini. Belum ada tanggal update per judul untuk seluruh katalog

## Urutkan jadi lembar bawah (nomor disesuaikan saat digabung)
- Tanggal: 2026-12-30
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: ubah jadi slide dari bawah
- Perubahan: pilihan Urutkan tidak lagi dialog tengah, sekarang meluncur dari bawah (ModalBottomSheet); bisa ditutup dengan geser ke bawah, ketuk luar, atau Batal; tampilan mengikuti contoh pengguna (tanpa judul dan pegangan, centang di kiri, garis, Batal berikon X, latar belakang lebih gelap)
- File: ui/Komponen.kt, ui/LayarLain.kt
- Sengaja tidak diubah: dialog lain (LembarDialog)
- Koreksi 2026-12-30 (menggantikan uraian tampilan di atas): yang benar TANPA garis dan TANPA tombol Batal; centang di kanan seperti kode sekarang. Tutup dengan geser ke bawah atau ketuk luar
- Jangan dibalik: jangan menambahkan garis atau Batal

## Perbaikan bug unduhan, notifikasi, sinopsis (nomor disesuaikan saat digabung)
- Tanggal: 2026-12-29
- Oleh: Claude
- Status: selesai (belum di-build, unit test belum dijalankan)
- Permintaan pengguna: perbaiki bug
- Perubahan: antrean unduhan dikunci supaya pekerja tidak dobel; notifikasi episode memakai tag dan melewati judul sembunyi; cache sinopsis disk tidak lagi terlewat
- File: data/Unduhan.kt, CekEpisode.kt, data/SinopsisPrefetch.kt

## #100 Bawaan Wi-Fi kembali Otomatis
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Wi-Fi otomatis
- Perubahan: bawaan Wi-Fi Otomatis lagi; Data Seluler tetap 720p
- File: data/Simpanan.kt

## #099 Kualitas video bawaan 720p
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: kualitas video default 720
- Perubahan: bawaan batas kualitas Wi-Fi (dulu Otomatis) dan Data Seluler (dulu 480p) jadi 720p
- File: data/Simpanan.kt
- Sengaja tidak diubah: pilihan yang sudah tersimpan, kualitas unduhan

## #098 Garis pemisah di Unduhan dan Pemutaran
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: garis di atas pilih folder dan kualitas video
- Perubahan: garis 1dp (warna sama dengan garis judul) di atas Folder Penyimpanan dan Kualitas Video
- File: ui/LayarLain.kt

## #097 Bahasa Indonesia jadi Indonesia
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, unit test belum dijalankan)
- Permintaan pengguna: hapus kata bahasa, jadi Indonesia
- Perubahan: label di pengaturan bahasa dan panel pemutar; harapan test disesuaikan
- File: ui/LayarLain.kt, res/values*/strings.xml, androidTest
- Sengaja tidak diubah: pengenalan label "Bahasa Indonesia" dari sumber subtitel

## #096 Nama bahasa Terjemahkan sama dengan Bahasa aplikasi
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: nama bahasa disamakan dengan Bahasa aplikasi
- Perubahan: daftar Terjemahkan memakai nama asli tiap bahasa dengan urutan yang sama
- File: ui/LayarLain.kt
- Sengaja tidak diubah: nama bahasa di panel pemutar

## #095 Terjemahkan ke semua bahasa aplikasi
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: tambah bahasa yang tersedia di aplikasi pada layar Terjemahkan
- Perubahan: 11 bahasa + Otomatis + Mati; trek yang tidak tersedia diterjemahkan di HP
- File: ui/LayarLain.kt, pemutar/LayarPutar.kt, pemutar/Subtitel.kt
- Sengaja tidak diubah: aturan Otomatis (Inggris bila HP Inggris, selain itu Indonesia), subtitel Unduhan dan Cuplikan, jalur Indonesia

## #094 Ikuti Sistem jadi Otomatis
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Ikuti Sistem jadi Otomatis
- Perubahan: teks string ikuti_sistem diganti di semua bahasa
- File: res/values*/strings.xml
- Sengaja tidak diubah: nama string dan perilaku (tetap mengikuti bahasa HP)

## #093 Label Bahasa aplikasi
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: label Aplikasi jadi Bahasa aplikasi
- Perubahan: string bahasa_aplikasi diganti di semua bahasa (baris pengaturan dan judul layar pilihannya)
- File: res/values*/strings.xml
- Sengaja tidak diubah: label Terjemahkan

## #092 Hanya Wi-Fi bawaan mati
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Hanya Wi-Fi bawaan mati
- Perubahan: nilai bawaan unduhWifiSaja jadi false; pilihan yang sudah tersimpan tetap
- File: data/Simpanan.kt

## #091 Label tanpa Pilih dan Lihat
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: hapus kata Pilih dan Lihat
- Perubahan: baris jadi Folder Penyimpanan dan Daftar Unduhan di semua bahasa
- File: res/values*/strings.xml

## #090 Baris Pilih Folder Penyimpanan
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: tambah baris Pilih Folder Penyimpanan
- Perubahan: label dan tombol folder digabung jadi satu baris berpanah; berlaku juga di dialog unduh
- File: ui/LayarUnduhan.kt, res/values*/strings.xml

## #089 Baris ruang terpakai dibuang
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: hapus baris ruang terpakai
- Perubahan: baris dan string terpakai_ruang dihapus dari pengaturan Unduhan
- File: ui/LayarLain.kt, res/values*/strings.xml
- Sengaja tidak diubah: ringkasan penyimpanan di daftar unduhan

## #088 Layar Unduhan diringkas
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: hapus tulisan Penyimpanan; Folder Tujuan jadi Folder Penyimpanan
- Perubahan: judul bagian dan string penyimpanan dihapus; label folder diganti di semua bahasa
- File: ui/LayarLain.kt, res/values*/strings.xml
- Sengaja tidak diubah: baris ruang terpakai/kosong

## #087 Layar Bahasa: Aplikasi dan Terjemahkan
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: label jadi Aplikasi dan Terjemahkan; buang Audio Bawaan
- Perubahan: dua label diganti di semua bahasa; baris Audio Bawaan dan string audio_bawaan dihapus
- File: ui/LayarLain.kt, res/values*/strings.xml
- Sengaja tidak diubah: pilihan audio di pemutar dan Unduhan, simpanan bahasaAudio

## #086 Server cadangan tidak melompat tingkat
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, unit test belum dijalankan)
- Permintaan pengguna: Sempurnakan server cadangan
- Perubahan: hasil permintaan dari tingkat lama tidak lagi dihitung ke tingkat aktif; klaim probe dilepas saat galat tak terduga; satu unit test baru
- File: data/JalurLayanan.kt, UjiJalurLayananTest.kt
- Sengaja tidak diubah: alamat cadangan, ambang 3 gagal, jeda probe, masa tinggal minimum

## #085 Sisa panggilan API bisa dibatalkan
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Tuntaskan semua dan sempurnakan
- Perubahan: sinopsis, Anikoto, AniList Beranda, subtitle dan terjemahan pratinjau, validasi calon, cek kualitas, pemanasan koneksi, dan poster unduhan memakai batalBisa
- File: ui/Aplikasi.kt, data/SinopsisPrefetch.kt, data/Sumber.kt, data/Unduhan.kt
- Sengaja tidak diubah: MesinUnduh (punya kendali jeda/batal sendiri), LaporPutar (kirim lalu lupakan, batas 4 detik), probe di JalurLayanan (di dalam interceptor, harus sinkron)

## #084 Alur panggilan API bisa dibatalkan
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Sempurnakan alur semua api
- Perubahan: katalog, delta, detail, gambar, calon stream, subtitle, terjemahan, AniList, dan AniSkip memakai batalBisa + cobaBatal; AniList/AniSkip diberi batas 10 detik
- File: data/PanggilanBatal.kt, data/Katalog.kt, data/AniList.kt, data/Sumber.kt, pemutar/LayarPutar.kt
- Sengaja tidak diubah: unduhan (MesinUnduh), LaporPutar, pemanasan koneksi, validasi calon, alamat server, jumlah coba ulang, cache

## #083 Pemeriksaan arti semua bahasa
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP; belum diperiksa penutur asli)
- Permintaan pengguna: Periksa total
- Perubahan: semua teks dibaca terhadap Indonesia; diperbaiki arti, istilah, dan campuran dialek yang ditemukan
- File: res/values-*/strings.xml
- Jangan dibalik: Indonesia menjadi patokan arti

## #082 Arti teks disamakan dengan Indonesia
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Konsisten di semua bahasa, patokan Indonesia
- Perubahan: "source" menjadi "video" pada pesan video; "Default" dan "otomatis" tambahan dihapus; Inggris memakai "Sign in"
- File: res/values-*/strings.xml
- Sengaja tidak diubah: arti bahasa non-Inggris baru dibandingkan untuk kunci yang diubah

## #081 Ajakan banner semua bahasa sama dengan Indonesia
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Bahasa Inggris supaya sama dengan Indonesia
- Perubahan: "anime journey" menjadi padanan "Tingkatkan pengalaman Anda" di 10 bahasa
- File: res/values-*/strings.xml
- Jangan dibalik: Indonesia menjadi patokan arti

## #080 Kualitas unduhan bawaan 1080p
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Kualitas unduhan default 1080
- Perubahan: bawaan dari Otomatis menjadi 1080p; pilihan yang sudah disimpan pengguna tetap dipakai
- File: data/Simpanan.kt
- Jangan dibalik: bawaan unduhan 1080p; bila 1080p tidak tersedia, dialog unduh memakai Otomatis

## #079 Teks "Folder Khusus Aplikasi" dihapus
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Tulisan folder khusus aplikasi hapus
- Perubahan: teks folder bawaan di bawah "Folder Tujuan" tidak ditampilkan; nama folder pilihan tetap tampil
- File: ui/LayarUnduhan.kt
- Jangan dibalik: folder bawaan tidak diberi keterangan di layar Unduhan

## #078 Tombol izin notifikasi dihapus
- Tanggal: 2026-12-28
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Tulisan izin notifikasi dan tombol ke pengaturan itu hapus
- Perubahan: judul "Izinkan notifikasi perangkat" dan tombol "Ke Pengaturan" dihapus beserta teks semua bahasa
- File: ui/LayarLain.kt, res/values*/strings.xml
- Jangan dibalik: izin diminta lewat saklar Pembaruan Konten (ditolak = pengaturan sistem terbuka)

## #077 Judul dan info di bawah pemutar dihapus (v11 #053)
- Tanggal: 2026-12-28
- Oleh: Claude (zip Animekit-v11), digabung ke HEAD hasil v9
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Hapus judul, episode, skor, tahun, dan sebagainya di bawah pemutar
- Perubahan: judul, nomor episode, dan chip skor/tahun/format/status/genre dihapus
- File: pemutar/LayarPutar.kt
- Jangan dibalik: judul dan episode cukup di bilah atas pemutar

## #076 Beranda tidak loncat saat kembali (v11 #052)
- Tanggal: 2026-12-28
- Oleh: Claude (zip Animekit-v11), digabung ke HEAD hasil v9
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Dari Cari pindah ke Beranda loncat
- Perubahan: susunan Beranda terakhir disimpan di memori; susunan pertama menampilkan kerangka
- File: ui/Aplikasi.kt
- Cara memeriksa: Beranda > Cari > Beranda: banner langsung ada, posisi gulir tetap
- Anti-regresi: desain v4, banner Premium, kolom komentar pil berfoto,
  failover api-api5, PiP, unduhan, panel DEBUG dari HEAD dipertahankan

## #075 Jeda tetap jeda dan label kecepatan (v9 #051)
- Tanggal: 2026-12-28
- Oleh: Claude (zip Animekit-v9), digabung ke HEAD hasil v4
- Status: diterapkan penuh, menunggu bukti HP
- Perubahan: ganti subtitel/audio/kualitas tidak memutar video yang
  dijeda; menu kecepatan menampilkan Normal, bukan x 1.0

## #074 Ganti bahasa tanpa memulai ulang (v9 #050)
- Tanggal: 2026-12-28
- Status: diterapkan penuh, menunggu bukti HP
- Perubahan: recreate() diganti pembaruan konfigurasi di tempat;
  locale dan layoutDirection masuk configChanges

## #073 Detail tidak loncat saat dibuka (v9 #049)
- Tanggal: 2026-12-28
- Status: diterapkan penuh, menunggu bukti HP
- Perubahan: "Selengkapnya" dihitung di frame yang sama; tinggi
  3 baris disediakan; info dari memori langsung dipakai

## #072 Cari tidak loncat saat dibuka (v9 #048)
- Tanggal: 2026-12-28
- Status: diterapkan penuh, menunggu bukti HP
- Perubahan: tinggi baris hasil diukur di frame yang sama;
  posisi baris tersembunyi diingat saat pindah tab

## #071 Bug jendela kecil dan lewati otomatis (v9 #047)
- Tanggal: 2026-12-28
- Status: diterapkan penuh, menunggu bukti HP
- Perubahan: menu/panel/dialog ditutup saat masuk jendela kecil;
  Lewati Intro/Outro otomatis jalan di jendela kecil dan layar
  terkunci; Android 8-11 Bagikan/Laporkan tidak memicu jendela kecil
- Anti-regresi: desain v4, banner Premium, kolom komentar pil
  berfoto, Beranda tidak loncat, failover, panel DEBUG dipertahankan

## #070 Desain v4: sudut pil, Laporkan, episode sebelum/berikut
- Tanggal: 2026-12-28
- Oleh: Claude (zip Animekit-v4), digabung tiga arah ke HEAD segar
- Status: diterapkan penuh, menunggu bukti HP
- Perubahan: tombol pil, gambar/kartu sudut 12 dp, dialog 16 dp;
  tombol utama 36 dp; aksi Laporkan di bawah pemutar; tombol
  Episode Sebelumnya/Berikutnya; sub naik di atas seek saat kontrol
  tampil; label bahasa/notifikasi bentuk lengkap di semua bahasa
- Anti-regresi: banner Premium, kolom komentar pil berfoto profil,
  Beranda tidak loncat, failover api-api5, PiP, unduhan, panel DEBUG
  dari HEAD dipertahankan

## #069 Ujung kanan kolom komentar ikut membulat
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Kanan dibuat bulat juga
- Perubahan: kedua ujung radius 24 dp
- File: pemutar/Komentar.kt

## #068 Posisi kolom komentar dipresisikan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Presisikan
- Perubahan: pusat tombol kirim 24 dp dari tepi kanan, sama dengan pusat foto dari tepi kiri
- File: pemutar/Komentar.kt

## #067 Ujung kiri kolom komentar membulat mengikuti foto
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: hanya sebelah kiri membulat, menyatu rapi dengan foto profil yang presisi
- Perubahan: satu kotak; kiri radius 24 dp, kanan 4 dp; foto 40 dp berjarak sama 4 dp dari atas, bawah, dan kiri
- File: pemutar/Komentar.kt

## #066 Kolom komentar modern, foto tanpa kotak
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: tanpa terlihat kotak di sebelah kiri, rapi dan modern
- Perubahan: foto bulat 36 dp berdiri sendiri; kolom ketik berbentuk pil
- File: pemutar/Komentar.kt

## #065 Foto profil menyatu dengan kolom komentar
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Buat menyatu yang rapi
- Perubahan: foto (32 dp) berada di dalam kotak komentar
- File: pemutar/Komentar.kt

## #064 Foto profil di kolom komentar
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: lingkaran foto profil di kiri kolom ketik komentar
- Perubahan: lingkaran 36 dp berisi foto akun Google; ikon orang bila belum masuk atau tanpa foto
- File: pemutar/Komentar.kt

## #063 Nama bahasa dan nomor versi di Akun dihilangkan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Tampilan "Indonesia" hapus, nomor versi hapus
- Perubahan: baris Bahasa dan Versi tanpa teks di kanan
- File: ui/LayarLain.kt
- Sengaja tidak diubah: judul dialog Tentang masih "Animekit 1.0.0"

## #062 "0 B" di baris Unduhan dihilangkan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Di Unduhan "0 B" hapus
- Perubahan: ukuran hanya tampil bila unduhan lebih dari 0
- File: ui/LayarLain.kt

## #061 Ajakan banner memakai "Anda"
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: kata "anime" diubah menjadi "Anda"
- Perubahan: "Tingkatkan pengalaman Anda"
- File: res/values/strings.xml
- Sengaja tidak diubah: bahasa lain

## #060 Tombol Keluar di kanan profil
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Keluar akun taruh sebelah kanan
- Perubahan: baris "Keluar" di Pengaturan diganti tombol kecil di kanan nama akun; konfirmasi tetap
- File: ui/LayarLain.kt

## #059 "Go Premium" diterjemahkan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Bahasa Indonesia jangan memakai teks Inggris
- Perubahan: "Jadi Premium" (Indonesia); bahasa lain disesuaikan, Inggris tetap "Go Premium"
- File: res/values*/strings.xml

## #058 Ajakan di banner diperkecil
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: tulisan "Tingkatkan pengalaman" dikecilkan
- Perubahan: ukuran huruf ajakan 13 sp menjadi 12 sp
- File: ui/LayarLain.kt

## #057 Label Premium dan banner dirapikan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: "VIP Bebas Iklan" ganti "Premium" kalau sudah login, dan rapikan
- Perubahan: status berbayar bernama Premium; banner 56 dp, ukuran huruf dan ikon diseragamkan
- Sengaja tidak diubah: masuk akun tidak otomatis menjadi Premium
- File: ui/LayarLain.kt, res/values*/strings.xml

## #056 Teks banner meniru contoh
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: teks ditiru dari tangkapan layar contoh
- Perubahan: akun Gratis menampilkan ajakan di kiri dan "Go Premium" di kanan (semua bahasa)
- File: res/values*/strings.xml

## #055 Kartu Langganan bergaya banner
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: seperti tangkapan layar contoh (banner gradasi)
- Perubahan: gradasi biru penuh, status di kiri, "Upgrade" teks tebal di kanan, seluruh banner bisa diketuk; keterangan tambahan dihapus
- File: ui/LayarLain.kt, res/values*/strings.xml

## #054 Kartu Langganan lebih ramping, tombol seperti di aplikasi
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Masih terlalu lebar; tombol Upgrade jangan besar, konsisten dengan aplikasi
- Perubahan: kartu lebih pendek; tombol putih 32 dp sudut 4 dp, teks hitam tebal (gaya Coba Lagi)
- File: ui/LayarLain.kt

## #053 Kartu Langganan dibuat lebih pendek
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Jangan terlalu lebar ke bawah
- Perubahan: label Status Akun dihapus; jarak dalam, huruf status, dan tombol diperkecil
- File: ui/LayarLain.kt, res/values*/strings.xml

## #052 Keterangan Kartu Langganan diringkas
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Lebih ringkas
- File: res/values*/strings.xml

## #051 Keterangan profesional di Kartu Langganan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: kata-kata menarik bergaya profesional
- Perubahan: keterangan di bawah status (Gratis dan VIP), semua bahasa
- File: ui/LayarLain.kt, res/values*/strings.xml

## #050 Kartu Langganan di layar Akun
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Kartu beraksen biru langit ikon aplikasi berisi status akun (Gratis atau VIP Bebas Iklan) dan tombol Upgrade
- Perubahan: KartuLangganan di bawah profil; warna BiruLangit/BiruTua; teks baru di semua bahasa
- File: ui/LayarLain.kt, ui/Tema.kt, res/values*/strings.xml
- Sengaja tidak diubah: belum ada pembayaran, iklan, atau penyimpanan status VIP; vip selalu false dan Upgrade membuka dialog Segera Hadir
- Cara memeriksa: buka tab Akun (sudah dan belum masuk); ketuk Upgrade

## #049 Beranda tidak loncat saat aplikasi ditutup dan dibuka
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: diterapkan penuh, menunggu bukti HP
- Permintaan pengguna: Halaman Beranda loncat saat buka tutup aplikasi
- Perubahan:
  - Kerangka tampil sampai susunan Beranda siap
  - Episode Terbaru dan Donghua langsung dibaca dari simpanan HP
  - Item daftar dan halaman banner diberi kunci stabil
- File: ui/Aplikasi.kt
- Cara memeriksa: tutup dari aplikasi terbaru lalu buka; gulir, tekan Home, buka lagi

## #048 Terapkan penuh zip 80
- Tanggal: 2026-12-27
- Status: diterapkan penuh atas perintah pengguna, menunggu bukti HP
- Perubahan: Audio Bawaan dihapus dari pengaturan bahasa; overlay
  sub tetap dekat tepi bawah saat kontrol tampil maupun hilang
- Catatan: menggantikan penolakan selektif pada #047; seluruh isi
  zip 80 kini diterapkan tanpa ditahan
- File: pemutar/LayarPutar.kt, pemutar/Subtitel.kt, ui/LayarLain.kt,
  UjiSubTotalTest.kt

## #047 Ringkas pemutar dan posisi gulir
- Tanggal: 2026-12-27
- Status: digabung selektif ke HEAD segar, menunggu bukti HP
- Perubahan: info judul/sinopsis di bawah pemutar, teks perangkat
  komentar, dan lencana Terakhir di Detail dihapus; susunan Beranda
  dan Cuplikan terakhir dipertahankan agar posisi gulir tidak loncat;
  label bahasa dan notifikasi diringkas di semua bahasa
- Ditolak: penghapusan Audio Bawaan dan sub tetap di bawah kontrol,
  agar pilihan bahasa terpisah dan sub di atas seek dipertahankan
- File: pemutar/LayarPutar.kt, pemutar/Komentar.kt, ui/Aplikasi.kt,
  ui/LayarDetail.kt, res/values*/strings.xml

## #046 Pesan tanpa kata sumber
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: kata "sumber" diganti "video" di pesan Bahasa Indonesia
- File: res/values/strings.xml

## #045 Pesan file video tanpa kata sumber
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: "File video sumber tidak terbaca" menjadi "File video tidak terbaca"
- File: res/values/strings.xml

## #044 Istilah seragam
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: "File" menggantikan "Berkas", "Subtitel" menggantikan "Sub", sapaan "Anda"; nama Putar Otomatis, Lewati Intro/Outro, dan Wi-Fi sama di pemutar dan Akun untuk semua bahasa
- File: res/values*/strings.xml

## #043 Nama pengaturan sama di pemutar dan Akun
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: Putar Otomatis, Lewati Intro & Outro, Kecepatan Pemutaran, Kualitas Unduhan, Hanya Wi-Fi
- File: res/values/strings.xml
- Sengaja tidak diubah: bahasa lain

## #042 Judul Kualitas Video
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: judul "Batas Kualitas Otomatis" menjadi "Kualitas Video" di semua bahasa
- File: res/values*/strings.xml

## #041 Data Seluler bawaan 480p
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Data seluler supaya hemat
- Perubahan: batas kualitas seluler bawaan 480p bila belum pernah dipilih; Wi-Fi tetap Otomatis
- File: data/Simpanan.kt
- Cara memeriksa: Akun > Pemutaran: Data Seluler menampilkan 480p

## #040 Tanpa Batas menjadi Otomatis
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Ubah tanpa batas jadi Otomatis
- Perubahan: pilihan batas kualitas bernilai 0 tampil sebagai Otomatis (semua bahasa); teks tanpa_batas dihapus
- File: ui/LayarLain.kt, res/values*/strings.xml

## #039 Kapitalisasi label seragam
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: label menu, tombol, dan pilihan berbahasa Indonesia memakai huruf kapital tiap kata (kata hubung kecil)
- File: res/values/strings.xml
- Sengaja tidak diubah: kalimat pesan, status, galat, dan keterangan; bahasa lain

## #038 Kapitalisasi Tanpa Batas
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Perubahan: "Tanpa batas" menjadi "Tanpa Batas"
- File: res/values*/strings.xml

## #037 Batas kualitas Wi-Fi/Data seluler pindah ke Pemutaran
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Pindahkan Wi-Fi/data seluler ke halaman Pemutaran
- File: ui/LayarLain.kt
- Sengaja tidak diubah: nilai tersimpan; batas tetap berlaku untuk pemutaran dan unduhan Otomatis; sakelar Unduh hanya lewat Wi-Fi tetap di Unduhan

## #036 Picture in picture
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Tambah Picture in picture, posisi paling atas
- Perubahan: sakelar paling atas di Akun > Pemutaran (bawaan nyala); video jadi jendela kecil saat keluar app
- File: pemutar/Pip.kt, pemutar/LayarPutar.kt, ui/LayarLain.kt, AndroidManifest.xml, values/strings.xml
- Cara memeriksa: putar video, tekan Home: jendela kecil hanya video dan subtitle

## #035 Menu Pemutaran, menu Lisensi dihapus
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Ubah Putar jadi Pemutaran, hapus Lisensi
- Perubahan: baris menu dan judul halaman Akun memakai teks pemutaran; baris Lisensi dihapus
- File: ui/LayarLain.kt, res/values*/strings.xml
- Sengaja tidak diubah: tombol Putar video; berkas lisensi font di assets/licenses (wajib disertakan)

## #034 Unduhan tidak macet di Menunggu Wi-Fi, antrean aman
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Periksa total lalu perbaiki
- Perubahan:
  - Pekerja juga mengambil item TUNGGU_WIFI
  - Perubahan daftar unduhan dibuat atomik; penulisan indeks.json disinkronkan
- File: data/Unduhan.kt
- Alasan: item Menunggu Wi-Fi tidak pernah lanjut setelah app ditutup; perubahan bersamaan bisa saling menimpa
- Cara memeriksa: unduh tanpa Wi-Fi (Wi-Fi saja aktif), tutup app, buka lagi, nyalakan Wi-Fi: unduhan jalan

## #033 Layanan unduhan selalu masuk latar depan
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Periksa
- Perubahan: pemantau notifikasi dipindah ke mulaiPantau(), dipanggil dari onCreate dan onStartCommand
- File: data/LayananUnduhan.kt
- Alasan: unduhan baru yang masuk tepat saat layanan berhenti bisa tanpa notifikasi atau membuat app tertutup
- Cara memeriksa: selesaikan satu unduhan lalu segera unduh lagi: notifikasi muncul, app tidak tertutup

## #032 Pemutar tidak tertutup saat ukuran jendela berubah
- Tanggal: 2026-12-27
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Perbaiki bug
- Perubahan: tambah smallestScreenSize ke configChanges MainActivity
- File: app/src/main/AndroidManifest.xml
- Alasan: tanpa ini, split screen atau buka/tutup HP lipat membuat ulang activity dan menutup pemutar/Detail
- Cara memeriksa: saat video jalan, masuk split screen: pemutar tetap terbuka

## #031 Gabungan modern zip 53 ke HEAD segar
- Tanggal: 2026-12-26
- Status: digabung selektif, menunggu bukti HP
- Perubahan: #026-#030 diambil; regresi basis lama zip ditolak
  (Cronet, bahasa HP, buffer 0,5 detik, tahan jaringan, teks tanpa
  titik akhir, values-in, audit bahasa dipertahankan dari HEAD)
- File: ui/Aplikasi.kt, ui/Komponen.kt, ui/LayarLain.kt,
  ui/LayarUnduhan.kt, pemutar/LayarPutar.kt, res/values*/strings.xml

## #030 Halaman Akun tanpa ikon dan seragam
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: digabung selektif ke HEAD segar, menunggu bukti HP
- Permintaan pengguna: Di Akun tanpa ikon dan buat konsisten
- Perubahan: ikon baris menu dihapus; teks baris 14, panah 16; Notifikasi: judul 14, tombol Ke Pengaturan 32 sudut 4, lebar penuh tetap
- File: ui/LayarLain.kt
- Sengaja tidak diubah: foto profil

## #029 Sakelar kecil bersudut
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: digabung selektif ke HEAD segar, menunggu bukti HP
- Permintaan pengguna: Sakelar jangan bulat, konsisten, dan kecil
- Perubahan: SaklarApp 36x20 sudut 4 menggantikan Switch Material di semua layar
- File: ui/Komponen.kt, ui/LayarLain.kt, ui/LayarUnduhan.kt

## #028 Ringkas tab Unduhan
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: digabung selektif ke HEAD segar, menunggu bukti HP
- Permintaan pengguna: Ringkas dan setarakan dengan aplikasi besar
- Perubahan: ringkasan penyimpanan satu baris; keadaan kosong ikon 24, teks 12
- File: ui/LayarUnduhan.kt, res/values*/strings.xml

## #027 Hapus sakelar Wi-Fi saja di tab Unduhan
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: digabung selektif ke HEAD segar, menunggu bukti HP
- Permintaan pengguna: Hapus Wi-Fi saja di halaman ini
- File: ui/LayarUnduhan.kt
- Sengaja tidak diubah: pengaturan di Akun > Unduhan dan dialog unduh tetap ada

## #026 Layar gagal muat baru
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: digabung selektif ke HEAD segar, menunggu bukti HP
- Permintaan pengguna: Percantik tampilan gagal muat saja
- Perubahan:
  - Gaya sama dengan ajakan masuk Pustaka: ikon 32, teks 14 abu, tombol sudut 4; dibuat kecil, hanya tombol Coba Lagi
  - Pustaka dan Akun tetap terbuka saat katalog kosong
- File: ui/Aplikasi.kt, res/values*/strings.xml
- Sengaja tidak diubah: Beranda, kartu, skeleton, navigasi bawah


## #032 Video lebih cepat tampil
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Video tampil 1 detik, optimalkan
- Perubahan: mulai putar sesudah 0,5 detik terkumpul (sebelumnya 0,8); potongan awal episode berikut disimpan (maks 2 MB, tidak di jaringan hemat)
- File: pemutar/LayarPutar.kt

## #031 Pemutar tahan sinyal putus
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Video lancar dan stabil
- Perubahan: saat HP tanpa jaringan, tunggu maksimal 60 detik lalu lanjut di sumber yang sama; buffer sesudah tersendat 3 -> 5 detik
- File: pemutar/LayarPutar.kt

## #030 Video tidak lagi dianggap gagal saat aplikasi di latar
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Perbaiki bug media player
- Perubahan: penghitung tanpa frame berhenti saat aplikasi di latar, sehingga sumber sehat tidak dilewati atau dicatat mati
- File: pemutar/LayarPutar.kt

## #029 Teks ringkas tanpa titik, muat ulang katalog
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Lebih ringkas dan tanpa titik setara aplikasi besar
- Perubahan: titik akhir dihapus di semua bahasa; pesan katalog gagal diringkas; Coba Lagi menampilkan kerangka Beranda; tombol putih
- File: ui/Aplikasi.kt, res/values*/strings.xml
- Jangan dibalik: teks UI tanpa titik di akhir

## #028 Layar galat pemutar ringkas
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: Rapikan media player, tulisan ringkas
- Perubahan: ikon dan judul galat dihapus; sebab satu baris; tombol putih; chip kosong disaring
- File: pemutar/LayarPutar.kt, res/values*/strings.xml

## #027 Notifikasi ikut Bahasa Aplikasi
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Perubahan: notifikasi unduhan dan episode baru memakai konteks bahasa aplikasi
- File: data/LayananUnduhan.kt, CekEpisode.kt

## #026 Ikuti Sistem tetap Indonesia di HP berbahasa Indonesia
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build, menunggu bukti HP)
- Permintaan pengguna: HP bahasa Indonesia, aplikasi tampil bahasa lain
- Perubahan:
  - Ikuti Sistem membaca daftar bahasa HP, bukan konfigurasi aplikasi
  - Tambah res/values-in sebagai penanda dukungan Indonesia
- File: data/Simpanan.kt, res/values-in/strings.xml, app/build.gradle.kts
- Jangan dibalik: values-in jangan dihapus

## #025 Rapikan halaman Detail
- Tanggal: 2026-12-26
- Oleh: Claude (zip ringkas), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Rapikan
- Perubahan:
  - Panah kembali dihapus (menumpuk di atas My List saat digulir); kembali lewat tombol/geser HP
  - Status bar tetap transparan (pengguna menolak latar hitam)
  - Ikon unduh tiap episode 24 dp dalam kolom 48 dp, lurus dengan ikon unduh semua
- File: ui/LayarDetail.kt
- Sengaja tidak diubah: #019 header Detail stabil tidak berkedip, badge LAST, thumbnail episode

## #024 Kualitas unduhan bawaan Otomatis
- Tanggal: 2026-12-26
- Oleh: Claude (zip ringkas), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Bawaan Auto, jangan 720
- Perubahan:
  - Bawaan Otomatis: tertinggi tersedia di bawah batas jaringan (tanpa batas: Wi-Fi 1080p, seluler 720p)
  - Simpanan 720 lama dipindah sekali ke Otomatis; dialog hanya menyimpan bila kualitas diketuk
- File: data/Simpanan.kt, ui/LayarUnduhan.kt, ui/LayarLain.kt

## #023 Tanpa tanda seru
- Tanggal: 2026-12-26
- Oleh: Claude (zip ringkas), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Tulisan di atas tombol login tanpa "!" dan konsisten
- Perubahan: tanda seru dihapus dari teks aplikasi di 11 berkas string
- File: res/values*/strings.xml

## #022 Pustaka meminta masuk
- Tanggal: 2026-12-26
- Oleh: Claude (zip ringkas), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Pustaka seperti contoh, isi hanya muncul saat sudah masuk, warna tidak diikuti
- Perubahan:
  - Belum masuk: ikon, ajakan, tombol Masuk (Google) di tab Terakhir Ditonton, Daftar Saya, Dinilai
  - Tab Unduhan tetap terbuka tanpa akun
  - Judul Library dan semua halaman pengaturan seragam di kiri atas (KepalaHalaman), tanpa tombol panah kembali
  - Data lokal tidak dihapus; kunci string 371 -> 373 per bahasa
- File: ui/LayarLain.kt, res/values*/strings.xml
- Cara memeriksa: Keluar akun, buka Pustaka; masuk, isi kembali tampil
- Sengaja tidak diubah: #015 Cari tidak melompat dan Terakhir Ditonton tanpa sel kosong

## #021 Gaya ringkas di semua pengaturan, subtitel Ikuti Sistem
- Tanggal: 2026-12-26
- Oleh: Claude (zip ringkas), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Sub bawaan sistem; konsisten ringkas di semua aplikasi
- Perubahan:
  - Bahasa (3 baris) dan Unduhan (3 baris) memakai baris nilai + daftar pilihan
  - Keterangan di Unduhan, Notifikasi, dan folder unduhan dihapus beserta string-nya (382 -> 371 kunci per bahasa)
  - Tombol Terapkan pemutar tidak lagi menyimpan subtitel yang tidak diganti
  - Simpanan "id" lama dikembalikan sekali ke Ikuti Sistem
  - Sub Ikuti Sistem membaca bahasa HP, bukan bahasa aplikasi
- File: ui/LayarLain.kt, ui/LayarUnduhan.kt, pemutar/LayarPutar.kt, data/Simpanan.kt, res/values*/strings.xml
- Cara memeriksa: Buka Akun > Bahasa, Unduhan, Notifikasi; ganti audio di pemutar lalu cek subtitel bawaan tetap Ikuti Sistem
- Sengaja tidak diubah: #015 alur tonton/pustaka/cari, #016 angka peringkat 52 dp tanpa label poster, #017-#018 teks ringkas, #019 header Detail stabil

## #020 Layar Bahasa diringkas
- Tanggal: 2026-12-26
- Oleh: Claude (zip ringkas), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Desain ringkas; tulisan yang tidak perlu jangan ditampilkan
- Perubahan:
  - Bahasa Aplikasi jadi satu baris; 11 bahasa tampil setelah diketuk
  - Tiga teks keterangan di layar Bahasa dihapus beserta string-nya
  - Ikuti Sistem membaca bahasa konteks dasar, bukan Locale default yang sudah ditimpa
- File: ui/LayarLain.kt, data/Simpanan.kt, res/values*/strings.xml
- Cara memeriksa: Akun > Bahasa; ketuk Bahasa Aplikasi, pilih bahasa, lalu pilih Ikuti Sistem lagi

## #019 Header Detail tidak berkedip berganti gambar
- Tanggal: 2026-12-26
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Banner halaman Detail juga berkedip berganti poster?
- Perubahan:
  - Alamat header Detail diputuskan sekali sebelum muat: poster original katalog, banner original hanya bila poster kosong
  - Jalur banner katalog -> banner HD async -> poster sesudah rasio terbaca dibuang; pemanggil gambar HD async lama dihapus
  - Tahap cadangan gambar dikunci rantai alamat bersih, data segar isi sama tidak mengulang/mengganti gambar tampil
  - Pra-ambil hero, kartu, dan Cuplikan memakai alamat + kunci cache persis gambar yang ditampilkan
- File: ui/LayarDetail.kt, ui/Aplikasi.kt, ui/Komponen.kt, data/AniList.kt, UjiHeroTest.kt
- Cara memeriksa: Buka Detail judul berbanner ultra-lebar; gambar pertama yang tampil adalah gambar final, tidak berganti

## #018 Teks aplikasi diringkas (Indonesia dan Inggris)
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Teks konsisten ringkas dan profesional di seluruh aplikasi
- Perubahan:
  - 61 teks panjang diringkas; sapaan Indonesia memakai "Anda"
  - Lanjutan: 9 bahasa lain ikut diringkas
- File: res/values*/strings.xml

## #017 Teks kosong halaman Pustaka diringkas
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Teks di halaman Library ringkas dan profesional
- Perubahan:
  - Empat teks keadaan kosong (riwayat, daftar, unduhan, dinilai) jadi satu kalimat pendek, 11 bahasa
- File: res/values*/strings.xml

## #016 Angka peringkat diperkecil, label NEW/EP di poster dihapus
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Angka 1 2 3 diperkecil; NEW dan angka episode di poster dihapus
- Perubahan:
  - Tinggi angka peringkat 80 -> 52 dp
  - Label NEW dan EP tidak lagi digambar di KartuPoster
- File: ui/Komponen.kt
- Jangan dibalik: Poster tanpa label adalah keputusan pengguna

## #015 Perbaikan empat bug alur tonton, Pustaka, dan Cari
- Tanggal: 2026-12-26
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Perbaiki bug
- Perubahan:
  - Tombol putar hero dan Cuplikan memakai episodeLayak (tidak membuka episode yang sudah dicabut)
  - Label "Lanjut episode" di Detail sama dengan episode yang benar-benar diputar
  - Tombol kembali HP dari pemutar offline ikut mengosongkan putarLokal
  - Terakhir Ditonton: judul di luar katalog tidak dihitung dan tidak jadi sel kosong
  - Cari: ganti genre/urutan/kata kunci kembali ke atas daftar
- File: ui/Aplikasi.kt, ui/LayarLain.kt, ui/LayarDetail.kt
- Cara memeriksa: Unduhan -> putar -> kembali; ganti urutan setelah menggulir Cari

## #014 Menu titik tiga pemutar di dalam video
- Tanggal: 2026-12-25
- Oleh: Claude (zip menu-fix v10), digabung selektif
- Status: selesai (menunggu bukti HP)
- Permintaan pengguna: Perbaiki menu pemutar
- Perubahan:
  - Panel pengaturan jadi kolom kanan di dalam kotak video: potret 164 dp, lanskap 240 dp, latar hitam pekat, tanpa tombol X di halaman utama panel
  - Kontrol pemutar tetap tampil saat panel terbuka; ketuk video, area bawah video (potret), mundur/maju/jeda/seek/layar penuh menutup panel
  - Panel audio & subtitel jadi kotak kecil di tengah (maks 280x190 dp lanskap), hitam pekat garis abu, teks 13 sp, baris trek ringkas, centang 18 dp, pilihan aktif tebal putih dan nonaktif abu
- File: app/src/main/java/com/animekit/app/pemutar/LayarPutar.kt
- Alasan: Menu tidak menutupi seluruh video dan tombol tetap di posisi asli
- Cara memeriksa: Putar episode, ketuk titik tiga di potret dan lanskap; menu di kanan dalam video, ketuk video menutup menu; buka Audio & Subtitel, kotak kecil di tengah
- Sengaja tidak diubah: Badge LAST, thumbnail episode, panah Detail, Google login, workflow artifact app-*


## #013 Kotak abu-abu di tab masih muncul
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: belum dipastikan (belum di-build)
- Permintaan pengguna: Kotak abu-abu masih muncul di tab genre pada build baru
- Perubahan:
  - Tab genre (Cari) dan tab Pustaka: indication = null langsung di komponen, tanpa efek redup
- File: app/src/main/java/com/animekit/app/ui/LayarLain.kt
- Alasan: Efek global di tema (#010, #011) dilaporkan tidak berlaku; penyebabnya belum diketahui
- Cara memeriksa: Tekan tab genre, tidak ada kotak. Pemutar harus tanpa panah kembali (penanda build terbaru)

## #012 Seragamkan ukuran ikon
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Ukuran ikon diseragamkan
- Perubahan:
  - Ikon tombol/menu 24 dp; ikon kecil di samping teks 16 dp; avatar kosong 32 dp
  - Info, urutkan, unduh semua, dan sebagian tombol kembali: area sentuh 48 dp
- File: ui/Aplikasi.kt, ui/LayarDetail.kt, ui/LayarLain.kt, ui/LayarUnduhan.kt, pemutar/LayarPutar.kt
- Alasan: Permintaan pengguna, patokan Material Design
- Cara memeriksa: Buka Detail, Cari, Akun, Unduhan; pastikan tidak ada baris yang jadi terlalu renggang
- Sengaja tidak diubah: Tombol pemutar, bintang berukuran dinamis, centang di kotak pilihan; area sentuh ikon di kolom cari

## #011 Efek meredup saat ditekan
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Sedikit meredup saat ditekan
- Perubahan:
  - Area clickable meredup 30% saat ditekan (melengkapi #010, tanpa sorotan abu-abu)
- File: app/src/main/java/com/animekit/app/ui/Tema.kt
- Alasan: Permintaan pengguna
- Cara memeriksa: Tekan tab genre atau poster: isinya meredup sebentar
- Sengaja tidak diubah: Komponen dengan indication = null; komponen bawaan Material3 (tanpa efek)

## #010 Hilangkan efek abu-abu saat ditekan di semua halaman
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Saat ditekan tanpa hitam transparan, konsisten di semua halaman
- Perubahan:
  - Ripple/sorotan sentuh dimatikan secara global di tema
- File: app/src/main/java/com/animekit/app/ui/Tema.kt (TemaAnimekit)
- Alasan: Permintaan pengguna
- Cara memeriksa: Tekan tab genre, poster, tombol, menu bawah: tidak muncul kotak abu-abu
- Jangan dibalik: Jangan pasang ripple() langsung di komponen


## #009 Ukuran ikon pemutar ikut patokan Material Design
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Samakan dengan ukuran app besar
- Perubahan:
  - Potret: area sentuh ikon 40 -> 48 dp, ikon 22 -> 24 dp, area mundur/maju 44 -> 48 dp, teks waktu 11 -> 12 sp
  - Ikon layar penuh di kedua mode: 24 dp
- File: app/src/main/java/com/animekit/app/pemutar/LayarPutar.kt (UkPotret, KontrolPutar)
- Alasan: Patokan Material Design (sentuh 48 dp, ikon 24 dp); ukuran resmi YouTube/Netflix tidak diterbitkan
- Cara memeriksa: Potret: ikon pinggir sedikit lebih besar dan mudah diketuk
- Sengaja tidak diubah: Tombol putar, ikon mundur/maju, bulatan seek bar

## #008 Hapus panah kembali di pemutar
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Panah < di pemutar dihapus
- Perubahan:
  - Panah kembali di bilah atas dihapus (potret dan layar penuh); judul rata kiri
- File: app/src/main/java/com/animekit/app/pemutar/LayarPutar.kt (KontrolPutar)
- Alasan: Permintaan pengguna
- Cara memeriksa: Tidak ada panah; tombol/gestur kembali HP tetap keluar dari layar penuh, lalu dari pemutar
- Sengaja tidak diubah: Tombol X di layar galat dan BackHandler

## #007 Judul anime di bilah atas pemutar potret
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Bagian episode di potret konsisten dengan lanskap, lengkap dengan nama judul
- Perubahan:
  - Potret menampilkan judul (tebal 16) dan nomor episode (13, putih redup), sama seperti layar penuh
- File: app/src/main/java/com/animekit/app/pemutar/LayarPutar.kt (KontrolPutar)
- Alasan: Permintaan pengguna
- Cara memeriksa: Mode potret: judul di atas "Episode 1"
- Jangan dibalik: Tampilan judul sama di kedua mode adalah keputusan pengguna

## #006 Hapus tombol lanjut di baris seek bar pemutar
- Tanggal: 2026-12-25
- Oleh: Claude
- Status: selesai (belum di-build)
- Permintaan pengguna: Di media player, tombol >| lanjut dihapus
- Perubahan:
  - Ikon >| di sebelah waktu (mode potret) dihapus; seek bar jadi lebih panjang
  - Posisi kotak pratinjau seek disesuaikan
- File: app/src/main/java/com/animekit/app/pemutar/LayarPutar.kt (KontrolPutar)
- Alasan: Permintaan pengguna
- Cara memeriksa: Mode potret: baris bawah hanya seek bar, waktu, dan layar penuh
- Sengaja tidak diubah: Tombol besar Next Episode di bawah video, menu Episode Berikutnya di layar penuh, hitung mundur episode berikut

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


