package com.animekit.app.data

import android.content.Context
import com.animekit.app.R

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
    // Sinopsis dasar katalog + bahasanya. Sinopsis tetap
    // English saja: hanya dasar bahasaDasar="en" yang
    // ditampilkan; dasar lain/kosong = placeholder UI.
    val sinopsisDasar: String = "",
    val bahasaDasar: String = "id",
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
    // Server menandai judul tanpa sumber terbukti / ditarik:
    // sembunyi=true tidak tampil di Beranda/Cari/Cuplikan/
    // daftar terkait Detail. Riwayat/unduhan Pustaka tidak
    // dihapus, jadi data pengguna tetap aman.
    val sembunyi: Boolean = false,
    // Urutan masuk resmi server (makin besar makin baru);
    // 0 = katalog lama belum membawa metadata ini.
    val urutanMasuk: Long = 0,
    // Waktu masuk resmi server epoch ms; 0 = tidak ada.
    val masukPadaMs: Long = 0,
    // Gambar Go: versi gambar untuk kunci cache Coil (gambar
    // berubah = kunci berubah, cache lama tidak menahan gambar
    // basi), warna placeholder katalog (#RRGGBB), placeholder
    // buram ringkas server, dan kandidat gambar berikutnya.
    // Semua bawaan kosong: katalog lama/Pages tidak membawanya.
    val gambarVersi: Int = 0,
    val warna: String = "",
    val placeholder: String = "",
    val posterCadangan: String = "",
    val bannerCadangan: String = "",
    // Slug sumber donghua per judul dari katalog Go; kosong =
    // tidak ada pengecualian rute khusus judul ini.
    val kompiSlug: String = "",
    // Status tayang ternormalisasi server: airing, finished,
    // not_yet_released, hiatus, cancelled, atau kosong =
    // tidak terbukti (chip tidak tampil, tidak dikarang).
    // Field status di atas membawa nilai ini; status lama
    // RELEASING/FINISHED/dll dinormalisasi saat diurai.
    // Episode berikutnya terbukti server; 0 = tidak ada.
    val episodeBerikut: Int = 0,
    // Waktu episode berikutnya epoch ms; 0 = tidak ada.
    val episodeBerikutPadaMs: Long = 0,
    // Jumlah episode tersedia menurut server; -1 = field
    // absen (katalog/cache lama), 0 = server menyatakan
    // belum ada yang tersedia. Tidak pernah menaikkan
    // jumlah tampil melewati episodeTampil terbukti.
    val episodeTersedia: Int = -1,
    // Thumbnail asli per episode (nomor -> URL) bila katalog
    // membawanya; kosong = ubin nomor seragam di Detail.
    // URL sama berulang/banner/poster seri dibuang saat urai.
    val gambarEpisode: Map<Int, String> = emptyMap(),
) {
    /** Alias lama: teks sinopsis dasar apa adanya. */
    val sinopsis: String get() = sinopsisDasar
    val jumlahEpisode: Int get() = if (episode > 0) episode else 1
    // Hanya episode yang ditawarkan server yang tampil.
    // Daftar bisa jarang: episode yang terbukti tidak punya
    // sumber bersih bersub Indonesia dicabut server dari
    // subEpisode (mis. mulai dari episode 2), jadi Detail,
    // episode pertama, dan Next Episode mengikuti daftar
    // ini apa adanya, bukan rentang 1..episode.
    // Kosong berarti belum ada episode terbukti bisa
    // ditonton: jangan dikarang episode 1 (judul belum
    // tayang/metadata saja wajib Ingatkan Saya, bukan
    // Tonton Sekarang). Katalog tampil menyaring judul
    // begini, Detail tetap aman bila judulnya dibuka.
    val episodeTampil: List<Int>
        get() = subEpisode.filter { it > 0 }.distinct().sorted()

    /** Ada episode terbukti yang bisa diputar sekarang. */
    val bisaDitonton: Boolean get() = episodeTampil.isNotEmpty()

    /** Jumlah yang benar-benar bisa ditonton: daftar
     *  terbukti adalah langit-langitnya. Angka server
     *  yang lebih kecil dipakai, yang lebih besar/absen/
     *  nol bertentangan daftar eksplisit tidak menaikkan
     *  atau menghapus bukti daftar itu. */
    val jumlahBisaDitonton: Int
        get() = when {
            episodeTampil.isEmpty() -> 0
            episodeTersedia > 0 ->
                minOf(episodeTersedia, episodeTampil.size)
            else -> episodeTampil.size
        }

    /** Episode berikutnya + waktunya, hanya untuk status
     *  sedang tayang dengan tanggal masa depan terbukti.
     *  Nomor eksplisit server menang; tanpa nomor, nomor
     *  berikutnya adalah sesudah episode terbukti terakhir
     *  (aritmetika daftar, bukan tanggal karangan).
     *  Tanggal lewat/absen/status lain = null. */
    fun episodeBerikutnya(sekarangMs: Long): Pair<Int, Long>? {
        if (normalisasiStatus(status) != "airing") return null
        if (episodeBerikutPadaMs <= sekarangMs) return null
        val nomor = when {
            episodeBerikut > 0 -> episodeBerikut
            episodeTampil.isNotEmpty() -> episodeTampil.max() + 1
            else -> return null
        }
        return nomor to episodeBerikutPadaMs
    }

    /** Terapkan info tayang Detail segar di atas katalog:
     *  field kosong/absen tidak menghapus data katalog. */
    fun terapkanInfoTayang(info: InfoTayang): Judul = copy(
        status = info.status.ifBlank { status },
        episodeBerikut = if (info.episodeBerikut > 0)
            info.episodeBerikut else episodeBerikut,
        episodeBerikutPadaMs = if (info.episodeBerikutPadaMs > 0)
            info.episodeBerikutPadaMs else episodeBerikutPadaMs,
        episodeTersedia = if (info.episodeTersedia >= 0)
            info.episodeTersedia else episodeTersedia,
    )
    fun gambarEpisodeAsli(ep: Int): String =
        gambarEpisode[ep]?.trim().orEmpty()
    /** Ubin daftar episode semua judul: poster seri yang
     *  sama seragam, bukan thumbnail/ubin nomor/banner. */
    fun gambarUbinEpisode(): String =
        poster.ifBlank { posterCadangan }.ifBlank { banner }
    val episodePertama: Int get() = episodeTampil.minOrNull() ?: 1
    fun episodeSesudah(ep: Int): Int? = episodeTampil.filter { it > ep }.minOrNull()
    fun episodeSebelum(ep: Int): Int? = episodeTampil.filter { it < ep }.maxOrNull()

    /** Episode layak putar terdekat dari [ep] (progres lama
     *  bisa menunjuk episode yang sudah dicabut server):
     *  [ep] sendiri bila masih ditawarkan, selain itu episode
     *  ditawarkan berikutnya, atau episode pertama. */
    fun episodeLayak(ep: Int): Int =
        if (ep in episodeTampil) ep
        else episodeTampil.firstOrNull { it > ep } ?: episodePertama

    /** Seperti [episodeLayak], tetapi daftar kosong = null:
     *  tidak mengarang episode 1 untuk judul belum tayang. */
    fun episodeLayakAtauNull(ep: Int): Int? =
        if (episodeTampil.isEmpty()) null else episodeLayak(ep)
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

/** Info tayang satu judul dari Detail server; bawaan
 *  kosong/-1 = tidak terbukti, tidak menimpa katalog. */
data class InfoTayang(
    val status: String = "",
    val episodeBerikut: Int = 0,
    val episodeBerikutPadaMs: Long = 0,
    val episodeTersedia: Int = -1,
)

/** Normalisasi status server lama dan baru ke satu enum
 *  teks; tidak dikenal/unknown = kosong (tanpa chip). */
fun normalisasiStatus(s: String): String =
    when (s.trim().lowercase().replace("-", "_").replace(" ", "_")) {
        "airing", "releasing", "currently_airing", "ongoing" -> "airing"
        "finished", "completed", "complete" -> "finished"
        "not_yet_released", "not_yet_aired", "upcoming",
            "belum_tayang" -> "not_yet_released"
        "hiatus", "on_hiatus", "paused" -> "hiatus"
        "cancelled", "canceled" -> "cancelled"
        else -> ""
    }

/** Format waktu episode berikutnya mengikuti locale
 *  Bahasa Aplikasi dan zona waktu perangkat penonton. */
fun formatWaktuBerikut(
    padaMs: Long,
    locale: java.util.Locale,
    zona: java.util.TimeZone,
): String {
    val format = java.text.DateFormat.getDateTimeInstance(
        java.text.DateFormat.MEDIUM,
        java.text.DateFormat.SHORT, locale)
    format.timeZone = zona
    return format.format(java.util.Date(padaMs))
}

/** Pengingat judul yang belum bisa ditonton wajib
 *  mengabari saat episode pertama terbukti tersedia,
 *  walau catatan lama masih 0; judul favorit biasa
 *  hanya dikabari bila episodenya benar naik. */
fun perluKabariEpisode(
    pengingat: Boolean, dikenal: Int, kini: Int,
): Boolean = kini > 0 &&
    (pengingat || dikenal in 1 until kini)

/** Label genre mengikuti Bahasa Aplikasi; kunci genre katalog
 *  (Inggris) adalah data pembanding, bukan teks tampil. Genre tak
 *  dikenal tampil "Lainnya" dalam bahasa aplikasi, tidak mentah. */
fun labelGenre(ctx: Context, g: String): String = ctx.getString(when (g.trim()) {
    "Action" -> R.string.genre_aksi
    "Adventure" -> R.string.genre_petualangan
    "Comedy" -> R.string.genre_komedi
    "Drama" -> R.string.genre_drama
    "Fantasy" -> R.string.genre_fantasi
    "Horror" -> R.string.genre_horor
    "Mystery" -> R.string.genre_misteri
    "Romance" -> R.string.genre_romantis
    "Sci-Fi" -> R.string.genre_fiksi_ilmiah
    "Slice of Life" -> R.string.genre_kehidupan
    "Sports" -> R.string.genre_olahraga
    "Supernatural" -> R.string.genre_supernatural
    "Thriller" -> R.string.genre_thriller
    "Award Winning" -> R.string.genre_pemenang_penghargaan
    "Suspense" -> R.string.genre_tegang
    "Ecchi" -> R.string.genre_ecchi
    "Mahou Shoujo" -> R.string.genre_gadis_penyihir
    "Mecha" -> R.string.genre_mecha
    "Music" -> R.string.genre_musik
    "Psychological" -> R.string.genre_psikologis
    "Isekai" -> R.string.genre_isekai
    "Shounen" -> R.string.genre_shounen
    "Shoujo" -> R.string.genre_shoujo
    "Seinen" -> R.string.genre_seinen
    "Josei" -> R.string.genre_josei
    "Martial Arts" -> R.string.genre_bela_diri
    "School" -> R.string.genre_sekolah
    "Historical" -> R.string.genre_sejarah
    "Military" -> R.string.genre_militer
    "Space" -> R.string.genre_luar_angkasa
    "Vampire" -> R.string.genre_vampir
    "Demons" -> R.string.genre_iblis
    "Magic" -> R.string.genre_sihir
    "Game" -> R.string.genre_permainan
    "Parody" -> R.string.genre_parodi
    "Samurai" -> R.string.genre_samurai
    "Police" -> R.string.genre_polisi
    "Cars" -> R.string.genre_mobil
    "Kids" -> R.string.genre_anak
    "Dementia" -> R.string.genre_psikologis
    else -> R.string.genre_lainnya
})

fun labelFormat(ctx: Context, f: String): String = when (f.uppercase()) {
    "TV" -> ctx.getString(R.string.format_serial_tv)
    "TV_SHORT" -> ctx.getString(R.string.format_tv_pendek)
    "MOVIE" -> ctx.getString(R.string.format_film)
    "ONA" -> "ONA"; "OVA" -> "OVA"
    "SPECIAL" -> ctx.getString(R.string.format_spesial)
    "MUSIC" -> ctx.getString(R.string.format_musik)
    else -> f.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
}

fun labelStatus(ctx: Context, s: String): String =
    when (normalisasiStatus(s)) {
        "finished" -> ctx.getString(R.string.status_selesai)
        "airing" -> ctx.getString(R.string.status_tayang)
        "not_yet_released" ->
            ctx.getString(R.string.status_belum_tayang)
        "hiatus" -> ctx.getString(R.string.status_hiatus)
        "cancelled" -> ctx.getString(R.string.status_dibatalkan)
        // Unknown/tidak terbukti: tanpa chip palsu.
        else -> ""
    }





/** Judul dasar tanpa penanda musim/bagian: "Attack on Titan
 *  Final Season Part 2" dan "Attack on Titan Season 3" sama-sama
 *  "attack on titan". Dipakai supaya satu waralaba tidak tampil
 *  dua kartu berposter sama di Beranda/Cuplikan. */
/** Cache judul dasar terbatas: Beranda menyaring katalog
 *  ±10 ribu judul berkali-kali; tanpa cache + regex baru tiap
 *  panggilan, thread utama macet >4 detik (ANR AK-1227-035202).
 *  Fungsi ini kini tanpa regex sama sekali, masukan dibatasi,
 *  hasil di-cache. Penyusunan Beranda sendiri juga dipindah
 *  ke Dispatchers.Default di Aplikasi.kt. */
private val cacheJudulDasar = object :
    LinkedHashMap<String, String>(512, 0.75f, true) {
    override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<String, String>?,
    ): Boolean = size > 4096
}

/** Buang akhiran " <kata> <angka>" (mis. " season 3",
 *  " part 2", " cour 1"); null bila tidak cocok/kosong. */
private fun buangAkhiranAngka(t: String, kata: String): String? {
    var i = t.length
    while (i > 0 && t[i - 1] in '0'..'9') i--
    if (i == t.length) return null
    val awalan = " $kata "
    if (!t.regionMatches(i - awalan.length, awalan, 0, awalan.length))
        return null
    val sisa = t.substring(0, i - awalan.length)
    return sisa.ifBlank { null }
}

private fun hitungJudulDasar(judul: String): String {
    // Batas masukan: judul katalog wajar jauh di bawah ini;
    // teks raksasa tidak boleh membuat penyaringan lambat.
    val sumber = if (judul.length > 512) judul.substring(0, 512)
        else judul
    val sb = StringBuilder(sumber.length)
    var spasi = true
    for (c in sumber) {
        val k = when {
            c in 'a'..'z' || c in '0'..'9' -> c
            c in 'A'..'Z' -> c.lowercaseChar()
            else -> ' '
        }
        if (k == ' ') {
            if (!spasi) { sb.append(' '); spasi = true }
        } else { sb.append(k); spasi = false }
    }
    var t = sb.toString().trim()
    var berubah = true
    while (berubah && t.isNotEmpty()) {
        berubah = false
        // "… final season/chapter(s) [part N]" dan
        // "… the final season/chapter(s) [part N]".
        val tanpaPart = buangAkhiranAngka(t, "part") ?: t
        for (akhiran in arrayOf(
            " the" + " final" + " season",
            " the" + " final" + " chapters",
            " the" + " final" + " chapter",
            " final" + " season",
            " final" + " chapters",
            " final" + " chapter",
        )) {
            if (tanpaPart.endsWith(akhiran) &&
                tanpaPart.length > akhiran.length) {
                t = tanpaPart.dropLast(akhiran.length).trim()
                berubah = true; break
            }
        }
        if (berubah) continue
        for (kata in arrayOf("season", "part", "cour")) {
            val baru = buangAkhiranAngka(t, kata)
            if (baru != null) { t = baru.trim(); berubah = true; break }
        }
        if (berubah) continue
        for (akhiran in arrayOf(
            " 2nd" + " season", " 3rd" + " season",
            " 4th" + " season", " 5th" + " season",
            " 6th" + " season",
        )) {
            if (t.endsWith(akhiran) && t.length > akhiran.length) {
                t = t.dropLast(akhiran.length).trim()
                berubah = true; break
            }
        }
        if (berubah) continue
        // Akhiran " s<angka>" (mis. "… s2").
        var i = t.length
        while (i > 0 && t[i - 1] in '0'..'9') i--
        if (i < t.length && i >= 2 && t[i - 1] == 's' &&
            t[i - 2] == ' ' && i > 2) {
            t = t.substring(0, i - 2).trim(); berubah = true
        }
    }
    return t
}

fun judulDasar(judul: String): String {
    synchronized(cacheJudulDasar) {
        cacheJudulDasar[judul]?.let { return it }
    }
    val hasil = hitungJudulDasar(judul)
    synchronized(cacheJudulDasar) { cacheJudulDasar[judul] = hasil }
    return hasil
}

/** Kunci kartu: poster persis sama = kartu sama, walau ID musim
 *  berbeda (poster seri dipakai ulang semua musim). */
fun Judul.kunciPoster(): String =
    poster.substringBefore('?').trim().lowercase()

/** Buang kartu sama: ID sama, poster sama, atau judul dasar
 *  (waralaba/musim) sama. Urutan asal dipertahankan. */
fun List<Judul>.tanpaKartuSama(): List<Judul> {
    val id = HashSet<Int>(); val poster = HashSet<String>()
    val dasar = HashSet<String>(); val keluar = ArrayList<Judul>()
    for (j in this) {
        val p = j.kunciPoster(); val d = judulDasar(j.judul)
        if (j.id in id || (p.isNotEmpty() && p in poster) ||
            (d.isNotEmpty() && d in dasar)) continue
        id += j.id; if (p.isNotEmpty()) poster += p
        if (d.isNotEmpty()) dasar += d
        keluar += j
    }
    return keluar
}
