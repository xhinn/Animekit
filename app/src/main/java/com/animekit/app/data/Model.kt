package com.animekit.app.data

data class Judul(
    val id: Int,
    val judul: String,
    val romaji: String = "",
    val poster: String = "",
    val banner: String = "",
    val skor: Double = 0.0,
    val tahun: Int = 0,
    val episode: Int = 0,
    val genre: List<String> = emptyList(),
    val status: String = "",
    val format: String = "",
    val sinopsis: String = "",
    // Sinopsis English dasar bila katalog menyediakannya;
    // bahasa global lain diminta saat Detail dibuka.
    val sinopsisEn: String = "",
    val baris: List<String> = emptyList(),
    val subEpisode: List<Int> = emptyList(),
    // Durasi episode dari katalog (detik), tampil seketika sebelum pemutar siap.
    val durasiDetik: Int = 0,
    // ID judul di sumber cadangan (disiapkan katalog Pages); 0 = cari lewat lookup.
    val cadanganId: Int = 0,
    // Rute bootstrap cadangan bila bukan settlar/<id>, mis. anilist/<id>.
    val cadanganRute: String = "",
    // Pengecualian penyedia per judul dari katalog Pages (gerbang frame
    // detik dialog per judul, 2026-12-15): penyedia di sini terbukti
    // bersih khusus judul ini walau aturan umum menolaknya.
    val bersihTambahan: List<String> = emptyList(),
    // Penyedia yang ditolak khusus judul ini (mis. durasi/sinkron salah),
    // mengalahkan aturan umum dan bersihTambahan.
    val tolakPenyedia: List<String> = emptyList(),
    // Episode yang boleh memakai sumber cadangan; kosong = semua episode
    // (perilaku lama). Di luar daftar, cadangan tidak dicoba sama sekali.
    val cadanganEpisode: List<Int> = emptyList(),
) {
    val jumlahEpisode: Int get() = if (episode > 0) episode else 1
    // Hanya episode bersub Indonesia yang tampil.
    val episodeTampil: List<Int> get() = subEpisode.ifEmpty { listOf(1) }
    val episodePertama: Int get() = episodeTampil.minOrNull() ?: 1
    fun episodeSesudah(ep: Int): Int? = episodeTampil.filter { it > ep }.minOrNull()
}

data class SubBerkas(val lang: String, val url: String)

data class Calon(
    val url: String,
    val referer: String,
    val label: String,
    val tinggi: Int = 0,
    // Semua tinggi varian nyata master HLS (<=1080p, terbesar dulu),
    // diisi validasi dari RESOLUTION playlist. Panel kualitas memakai
    // daftar ini sejak awal, tidak menunggu trek pemutar terbaca
    // (laporan pengguna 2026-12-16: pilihan kualitas tidak tampil).
    val kualitas: List<Int> = emptyList(),
    val subs: List<SubBerkas> = emptyList(),
    val dub: Boolean = false,
    // Header wajib dari penyedia (Referer + Origin dll). Tanpa Origin,
    // stream icarus menjawab 403 (penyebab AoT gagal di 4G).
    val headers: Map<String, String> = emptyMap(),
    // Waktu validasi master+segmen pertama di jaringan HP; tercepat dulu.
    val cepatMs: Long = Long.MAX_VALUE,
    // Penyedia di belakang layar; tidak pernah tampil ke penonton.
    val penyedia: String = "",
    // Server/encode di belakang layar; tidak pernah tampil ke penonton.
    val server: String = "",
    // Bersih = video tanpa sub menempel, terbukti frame detik dialog
    // (audit 2026-12-15). Bukan dari metadata sub terpisah saja.
    val bersih: Boolean = false,
    // Calon sumber cadangan: hanya dipakai bila sumber utama gagal/lambat.
    val cadangan: Boolean = false,
    // Geser timeline calon ini terhadap asal timing sub Indonesia (ms).
    // Timeline antarpenyedia bisa beda detik (Black Clover ep23: intro
    // anikoto 78 vs icarus-sub 81, sub tampil 3-5 dtk meleset di stream
    // icarus, laporan pengguna 2026-12-16). Overlay menggambar cue pada
    // posisi-geserSubMs. Hanya diisi bila intro start+end konsisten.
    val geserSubMs: Long = 0,
    // Selaras terbukti: offset diketahui (termasuk 0) dari intro konsisten.
    // Calon tidak terbukti tidak boleh menang atas calon selaras.
    val selaras: Boolean = false,
    // Sub Indonesia sudah menempel di video: overlay wajib mati untuk
    // calon ini, kalau tidak sub jadi ganda. Calon begini bersih=false
    // (ada sub menempel) tapi tetap boleh diputar karena subnya
    // tunggal Indonesia terbukti frame per judul.
    val subMenempel: Boolean = false,
    // Audio rendition banyak bahasa (sumber kelima): pemutar wajib
    // memilih trek Jepang eksplisit, bawaan bisa bahasa lain.
    val audioJpn: Boolean = false,
    // Kunci XOR playlist playlist ter-XOR (warisan, tidak dipakai sumber baru): master,
    // varian, dan playlist audio dikirim base64 ter-XOR kunci ini,
    // segmen AES-128 biasa. Pemutar membukanya di lapisan DataSource;
    // kosong = playlist polos seperti sumber lain.
    val kunciPlaylist: String = "",
    // Berkas audio pendamping unduhan offline (audio HLS
    // terpisah); kosong untuk streaming dan unduhan biasa.
    // Di akhir supaya pemanggil posisional lama tidak bergeser.
    val urlAudioLokal: String = "",
)

fun labelGenre(g: String): String = when (g.trim()) {
    "Action" -> "Aksi"; "Adventure" -> "Petualangan"; "Comedy" -> "Komedi"
    "Drama" -> "Drama"; "Fantasy" -> "Fantasi"; "Horror" -> "Horor"
    "Mystery" -> "Misteri"; "Romance" -> "Romantis"; "Sci-Fi" -> "Fiksi Ilmiah"
    "Slice of Life" -> "Kehidupan"; "Sports" -> "Olahraga"
    "Supernatural" -> "Supernatural"; "Thriller" -> "Thriller"
    "Award Winning" -> "Pemenang Penghargaan"; "Suspense" -> "Tegang"
    "Ecchi" -> "Ecchi"; "Mahou Shoujo" -> "Gadis Penyihir"
    "Mecha" -> "Mecha"; "Music" -> "Musik"
    "Psychological" -> "Psikologis"; "Isekai" -> "Isekai"
    "Shounen" -> "Shounen"; "Shoujo" -> "Shoujo"
    "Seinen" -> "Seinen"; "Josei" -> "Josei"
    "Martial Arts" -> "Bela Diri"; "School" -> "Sekolah"
    "Historical" -> "Sejarah"; "Military" -> "Militer"
    "Space" -> "Luar Angkasa"; "Vampire" -> "Vampir"
    "Demons" -> "Iblis"; "Magic" -> "Sihir"; "Game" -> "Permainan"
    "Parody" -> "Parodi"; "Samurai" -> "Samurai"; "Police" -> "Polisi"
    "Cars" -> "Mobil"; "Kids" -> "Anak"; "Dementia" -> "Psikologis"
    // Genre tak dikenal tidak tampil Inggris mentah ke penonton.
    // Audit bahasa di build menjaga daftar ini tetap lengkap.
    else -> "Lainnya"
}

fun labelFormat(f: String): String = when (f.uppercase()) {
    "TV" -> "Serial TV"; "TV_SHORT" -> "TV Pendek"; "MOVIE" -> "Film"
    "ONA" -> "ONA"; "OVA" -> "OVA"; "SPECIAL" -> "Spesial"; "MUSIC" -> "Musik"
    else -> f.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
}

fun labelStatus(s: String): String = when (s.uppercase()) {
    "FINISHED" -> "Selesai"; "RELEASING" -> "Sedang Tayang"
    "NOT_YET_RELEASED" -> "Belum Tayang"; "CANCELLED" -> "Dibatalkan"
    else -> s.lowercase().replaceFirstChar { it.uppercase() }
}



