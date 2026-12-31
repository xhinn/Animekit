package com.animekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Sinkron delta katalog: GET {basis}/katalog-delta?dari=<versi>
 * -> {status:true,data:{dari,versi,penuh,tambah,ubah,hapus,
 * total,episode,hash}}. Item tambah/ubah bentuk katalog penuh
 * (id/judul/poster/...) atau baris ringkas (i/j/p/...) lengkap
 * dengan kamus/awalan/dasarMasuk di data yang sama.
 *
 * Semua keraguan = null, dan pemanggil jatuh ke katalog penuh
 * yang sudah terbukti: delta 404/gagal, penuh/perluPenuh,
 * dari tidak cocok cache, versi mundur, item rusak, total atau
 * total episode hasil tidak cocok, hash tidak cocok, atau
 * perubahan terlalu besar (lebih murah ambil penuh). Cache
 * sehat tidak pernah dirusak delta yang setengah benar.
 *
 * Dua hash server, dua tugas:
 * - "hash" token keadaan katalog (sama di delta, katalog
 *   penuh, dan katalog ringan): algoritma kanonisnya bukan
 *   kontrak, aplikasi hanya membandingkan token versi yang
 *   sama dengan token tersimpan (beda = cache timpang, ambil
 *   penuh) dan menyimpan token versi baru.
 * - "hashIsi" sidik isi yang bisa dihitung ulang aplikasi
 *   ([hashIsiKatalog]): proyeksi id/episode/judul/poster yang
 *   otoritatif di katalog penuh, ringkas=2, item delta, dan
 *   hasil gabungan cache. Bila field ini ada dan berbentuk
 *   sah, isi ringkas=2 / hasil terapan delta / katalog
 *   ringkas wajib cocok; tidak cocok = null di sini, cache
 *   sehat tidak ditimpa, dan pemanggil jatuh ke katalog
 *   penuh sekali yang sudah ada di alur sinkron (delta ->
 *   ringkas=2 -> katalog.ringkas, masing-masing sekali,
 *   tanpa loop). Field absen (server lama) atau bentuk tak
 *   dikenal (versi hash masa depan) = tidak diverifikasi,
 *   perilaku lama persis, bukan kegagalan. Versi mundur
 *   tidak diverifikasi: cache lebih baru tetap tampil dan
 *   tidak memicu unduh penuh yang isinya juga mundur.
 */
data class HasilDelta(
    val daftar: List<Judul>,
    val versi: Int,
    /** Ada tambah/ubah/hapus nyata atau versi naik. */
    val berubah: Boolean,
    /** Item tambah/ubah delta ini, untuk overlay persisten. */
    val itemBerubah: List<Judul> = emptyList(),
    val hapusId: List<Int> = emptyList(),
    /** Token hash keadaan hasil dari server; kosong bila absen. */
    val hash: String = "",
    /** Sidik isi hasil terverifikasi; kosong bila absen. */
    val hashIsi: String = "",
)

/**
 * Overlay delta persisten di atas cache katalog dasar:
 * berkas kecil berisi akumulasi item berubah + id hapus dari
 * versi dasar [dari] ke [versi]. Menulis overlay jauh lebih
 * murah daripada menulis ulang katalog 10 MB tiap delta, dan
 * ganti atomik berkas kecil ini adalah titik commit-nya:
 * overlay rusak/tidak cocok versi dasar diabaikan dan cache
 * dasar sehat tetap tampil, sinkron berikut menyembuhkan.
 * Overlay yang membesar melewati batas perubahan dikompaksi
 * pemanggil menjadi katalog penuh baru.
 */
data class OverlayDelta(
    val dari: Int,
    val versi: Int,
    val item: List<Judul> = emptyList(),
    val hapus: List<Int> = emptyList(),
)

/** Gabung overlay lama dengan hasil delta berikutnya. */
fun gabungOverlay(
    lama: OverlayDelta?, versiCache: Int, hasil: HasilDelta,
): OverlayDelta {
    val itemPerId = LinkedHashMap<Int, Judul>()
    lama?.item?.forEach { itemPerId[it.id] = it }
    hasil.itemBerubah.forEach { itemPerId[it.id] = it }
    val hapus = ((lama?.hapus ?: emptyList()) + hasil.hapusId)
        .toMutableSet()
    hasil.hapusId.forEach { itemPerId.remove(it) }
    // Item yang ada lagi sesudah pernah dihapus bukan hapus.
    hapus.removeAll(itemPerId.keys)
    return OverlayDelta(
        dari = lama?.dari ?: versiCache,
        versi = hasil.versi,
        item = itemPerId.values.toList(),
        hapus = hapus.toList())
}

fun teksOverlay(overlay: OverlayDelta): String = JSONObject()
    .put("dari", overlay.dari).put("versi", overlay.versi)
    .put("item", JSONArray(overlay.item.map { judulKeJson(it) }))
    .put("hapus", JSONArray(overlay.hapus)).toString()

fun uraiOverlay(teks: String): OverlayDelta? = runCatching {
    val o = JSONObject(teks)
    val dari = o.optInt("dari", 0)
    val versi = o.optInt("versi", 0)
    if (dari <= 0 || versi < dari) return null
    val arr = o.optJSONArray("item") ?: JSONArray()
    val item = List(arr.length()) { uraiJudul(arr.getJSONObject(it)) }
    if (item.any { it.id <= 0 || it.judul.isBlank() }) return null
    val hapusArr = o.optJSONArray("hapus") ?: JSONArray()
    OverlayDelta(dari, versi, item,
        List(hapusArr.length()) { hapusArr.optInt(it) }
            .filter { it > 0 })
}.getOrNull()

/** Terapkan overlay ke cache dasar lewat jalur delta yang
 *  sama persis; null bila overlay bukan untuk versi dasar ini. */
fun terapkanOverlay(
    cache: List<Judul>, versiDasar: Int, overlay: OverlayDelta,
): HasilDelta? {
    if (overlay.dari != versiDasar) return null
    if (overlay.versi == versiDasar)
        return HasilDelta(cache, versiDasar, berubah = false)
    val data = JSONObject()
        .put("dari", overlay.dari).put("versi", overlay.versi)
        .put("penuh", false)
        .put("tambah", JSONArray(overlay.item.map { judulKeJson(it) }))
        .put("ubah", JSONArray())
        .put("hapus", JSONArray(overlay.hapus))
    return terapkanDelta(
        JSONObject().put("status", true).put("data", data).toString(),
        versiDasar, cache)
}

/** Batas perubahan delta; di atas ini katalog penuh lebih murah
 *  diurai daripada menambal cache (dan lebih terbukti). */
fun batasPerubahanDelta(jumlahCache: Int): Int =
    maxOf(1_000, jumlahCache / 3)

private fun hashTokenBersih(hash: String): String =
    hash.trim().trim('"').removePrefix("sha256:").lowercase()

/** Satu entri proyeksi hash isi: field yang otoritatif di
 *  semua bentuk katalog dan hasil gabungan cache. */
internal data class EntriHashIsi(
    val id: Int, val episode: Int,
    val judul: String, val poster: String,
)

/**
 * Hash isi katalog kanonis v1, persis hashIsiTampil/
 * hashIsiBaris ServerGO: item terurut id naik (seri dipecah
 * episode, judul, poster), byte "v1\n<total>\n" lalu per
 * item empat field berawalan panjang byte "<len>:<isi>"
 * (id desimal, episode desimal, judul UTF-8, poster UTF-8)
 * diakhiri "\n", SHA-256 hex berawalan "v1.". Urutan item
 * dan field JSON tidak berpengaruh; tambah/ubah/hapus judul
 * mengubahnya. Field di luar proyeksi (sinopsis, genre,
 * banner, skor, pengecualian, urutan masuk) sengaja tidak
 * ikut: sebagian dibuang ringkas=2 dan sebagian
 * dipertahankan dari cache lama oleh [gabungJudulBaru] bila
 * kosong, jadi memasukkannya membuat isi sah tampak salah.
 * Ini sidik integritas isi rusak/timpang, bukan autentikasi.
 */
internal fun hashIsiEntri(entri: List<EntriHashIsi>): String {
    // Seri judul/poster dibandingkan sebagai byte UTF-8
    // tak bertanda, persis urutan string Go, bukan urutan
    // unit UTF-16 Kotlin yang beda di luar BMP.
    fun bandingUtf8(a: String, b: String): Int {
        val ba = a.toByteArray(Charsets.UTF_8)
        val bb = b.toByteArray(Charsets.UTF_8)
        for (i in 0 until minOf(ba.size, bb.size)) {
            val selisih = (ba[i].toInt() and 0xFF) -
                (bb[i].toInt() and 0xFF)
            if (selisih != 0) return selisih
        }
        return ba.size - bb.size
    }
    val terurut = entri.sortedWith(
        compareBy<EntriHashIsi> { it.id }
            .thenBy { it.episode }
            .thenComparator { a, b -> bandingUtf8(a.judul, b.judul) }
            .thenComparator { a, b -> bandingUtf8(a.poster, b.poster) })
    val md = MessageDigest.getInstance("SHA-256")
    fun tulis(teks: String) = md.update(teks.toByteArray(Charsets.UTF_8))
    fun field(teks: String) {
        val byte = teks.toByteArray(Charsets.UTF_8)
        tulis(byte.size.toString() + ":")
        md.update(byte)
    }
    tulis("v1\n" + terurut.size + "\n")
    for (e in terurut) {
        field(e.id.toString())
        field(e.episode.toString())
        field(e.judul)
        field(e.poster)
        tulis("\n")
    }
    return "v1." + md.digest().joinToString("") { "%02x".format(it) }
}

fun hashIsiKatalog(daftar: List<Judul>): String =
    hashIsiEntri(daftar.map {
        EntriHashIsi(it.id, it.episode, it.judul, it.poster) })

private val polaHashIsi = Regex("^v1\\.[0-9a-f]{64}$")

/** Hash isi dari dokumen: hanya bentuk v1 sah yang
 *  diverifikasi. Absen/bentuk lain = "" (tidak diverifikasi,
 *  kompatibel server lama dan versi hash masa depan). */
internal fun hashIsiDariDokumen(nilai: String): String =
    nilai.trim().lowercase().takeIf { polaHashIsi.matches(it) } ?: ""

/** True bila tidak ada hash sah untuk diverifikasi, atau
 *  isinya cocok persis. */
internal fun hashIsiCocok(daftar: List<Judul>, hashIsi: String): Boolean =
    hashIsi.isEmpty() || hashIsiKatalog(daftar) == hashIsi

/** Satu judul dari objek katalog penuh. [bahasaBawaan] dipakai
 *  hanya bila bahasaDasar absen: cache lama null (perilaku lama
 *  persis, sinopsis lama dianggap Indonesia), delta "en"
 *  (sinopsis server sekarang English). */
internal fun uraiJudul(o: JSONObject, bahasaBawaan: String? = null): Judul {
    fun daftarString(nama: String): List<String> =
        o.optJSONArray(nama)?.let { g ->
            List(g.length()) { g.optString(it) }
        } ?: emptyList()
    fun daftarInt(nama: String): List<Int> =
        o.optJSONArray(nama)?.let { g ->
            List(g.length()) { g.optInt(it) }
        } ?: emptyList()
    val bahasaMentah = o.optString("bahasaDasar")
    // Sinopsis English saja: teks jelas Indonesia dibuang
    // di sini (katalog/cache/delta/ringkas2 satu jalur),
    // walau penandanya "en"/absen-ditafsir-en; cache lama
    // teracuni bersih saat dibaca, tertulis bersih pada
    // sinkron berikut, data pengguna tidak dihapus.
    val (sinopsisBersih, bahasaBersih) = saringSinopsisDasar(
        o.optString("sinopsisDasar")
            .ifBlank { o.optString("sinopsis") },
        if (bahasaMentah.isBlank() && bahasaBawaan != null)
            bahasaBawaan else normalisasiBahasaDasar(bahasaMentah))
    val statusTayang = normalisasiStatus(o.optString("status"))
    val tersedia = uraiEpisodeTersedia(o)
    return Judul(
        id = o.optInt("id"), judul = o.optString("judul"),
        romaji = o.optString("romaji"),
        poster = o.optString("poster")
            .ifBlank { o.optString("posterUtama") },
        banner = o.optString("banner")
            .ifBlank { o.optString("bannerUtama") },
        skor = o.optDouble("skor", 0.0).takeIf { it.isFinite() } ?: 0.0,
        tahun = o.optInt("tahun"), episode = o.optInt("episode"),
        genre = daftarString("genre"),
        status = statusTayang, format = o.optString("format"),
        sinopsisDasar = sinopsisBersih,
        bahasaDasar = bahasaBersih,
        baris = daftarString("baris"),
        // subEpisode daftar angka, rentang "1-64", atau absen
        // di katalog ringan: katalog terbukti subEpisode selalu
        // 1..episode, jadi rentang itu yang dipakai. Detail
        // terpisah hanya untuk sinopsis, bukan mengarang episode.
        // Pengecualian jujur: status belum tayang atau server
        // menyatakan available_episodes=0 berarti episode
        // metadata adalah rencana, bukan bukti bisa ditonton,
        // jadi rentang tidak disintesis. Daftar eksplisit
        // server tetap menang apa adanya.
        subEpisode = when {
            o.optJSONArray("subEpisode") != null ->
                daftarInt("subEpisode")
            o.has("subEpisode") -> Ringkas.subEpisode(o.opt("subEpisode"))
            statusTayang == "not_yet_released" ||
                tersedia == 0 -> emptyList()
            o.optInt("episode") in 1..100_000 ->
                (1..o.optInt("episode")).toList()
            else -> emptyList()
        },
        // Server mengirim "durasi" dalam MENIT; cache tulisan
        // aplikasi (judulKeJson) memakai "durasiDetik".
        durasiDetik = if (o.has("durasiDetik")) o.optInt("durasiDetik")
            else o.optInt("durasi").coerceIn(0, 600) * 60,
        cadanganId = o.optInt("cadanganId"),
        cadanganRute = o.optString("cadanganRute"),
        bersihTambahan = daftarString("bersihTambahan"),
        tolakPenyedia = daftarString("tolakPenyedia"),
        cadanganEpisode = daftarInt("cadanganEpisode"),
        sembunyi = o.optBoolean("sembunyi", false),
        urutanMasuk = o.optLong("urutanMasuk", 0),
        masukPadaMs = uraiMasukPadaMs(o.opt("masukPada")),
        gambarVersi = o.optInt("gambarVersi", 0),
        warna = o.optString("warna"),
        placeholder = o.optString("placeholder"),
        posterCadangan = o.optString("posterCadangan"),
        bannerCadangan = o.optString("bannerCadangan"),
        kompiSlug = o.optString("kompiSlug"),
        episodeBerikut = uraiEpisodeBerikut(o),
        episodeBerikutPadaMs = uraiWaktuBerikut(o),
        episodeTersedia = tersedia,
        gambarEpisode = uraiGambarEpisode(o),
    )
}

/** available_episodes server (beberapa ejaan field
 *  diterima); absen/rusak/negatif = -1. */
internal fun uraiEpisodeTersedia(o: JSONObject): Int {
    for (kunci in listOf("available_episodes",
            "availableEpisodes", "episodeTersedia")) {
        if (!o.has(kunci) || o.isNull(kunci)) continue
        val nilai = when (val v = o.opt(kunci)) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull()
            else -> null
        }
        // Negatif (termasuk -1 simpanan cache lama) =
        // absen, bukan pernyataan nol tersedia.
        if (nilai != null && nilai >= 0) return nilai
    }
    return -1
}

/** Nomor episode berikutnya eksplisit; absen = 0. */
internal fun uraiEpisodeBerikut(o: JSONObject): Int {
    for (kunci in listOf("next_episode", "nextEpisode",
            "episodeBerikut")) {
        if (!o.has(kunci) || o.isNull(kunci)) continue
        val nilai = when (val v = o.opt(kunci)) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull()
            else -> null
        }
        if (nilai != null && nilai > 0) return nilai
    }
    // Bentuk bersarang next_episode: {episode, airing_at}.
    val bersarang = o.optJSONObject("next_episode")
        ?: o.optJSONObject("nextEpisode")
    return bersarang?.optInt("episode", 0)
        ?.takeIf { it > 0 } ?: 0
}

/** Waktu episode berikutnya: ISO-8601, epoch detik/ms
 *  angka atau teks, termasuk bentuk bersarang. Gagal
 *  urai = 0, tanggal tidak dikarang. */
internal fun uraiWaktuBerikut(o: JSONObject): Long {
    for (kunci in listOf("next_episode_at", "nextEpisodeAt",
            "episodeBerikutPada", "episodeBerikutPadaMs")) {
        if (!o.has(kunci) || o.isNull(kunci)) continue
        val nilai = uraiMasukPadaMs(o.opt(kunci))
        if (nilai > 0) return nilai
    }
    val bersarang = o.optJSONObject("next_episode")
        ?: o.optJSONObject("nextEpisode") ?: return 0
    for (kunci in listOf("airing_at", "airingAt", "at",
            "next_episode_at")) {
        if (!bersarang.has(kunci) || bersarang.isNull(kunci))
            continue
        val nilai = uraiMasukPadaMs(bersarang.opt(kunci))
        if (nilai > 0) return nilai
    }
    return 0
}

/** Info tayang dari objek Detail server (data sudah
 *  dibuka pemanggil); field absen tetap tidak terbukti. */
internal fun uraiInfoTayang(o: JSONObject): InfoTayang =
    InfoTayang(
        status = normalisasiStatus(o.optString("status")),
        episodeBerikut = uraiEpisodeBerikut(o),
        episodeBerikutPadaMs = uraiWaktuBerikut(o),
        episodeTersedia = uraiEpisodeTersedia(o),
    )

/** Saringan tampil yang sama dengan katalog penuh. */
internal fun Judul.layakTampil(): Boolean =
    id > 0 && judul.isNotBlank() && poster.isNotBlank() &&
        subEpisode.isNotEmpty()

/** Teks katalog format penuh dari daftar hasil delta, supaya
 *  cache disk sesudah delta persis satu jalur dengan cache
 *  katalog penuh (dariCache/diff/anti-turun tidak bercabang). */
internal fun judulKeJson(j: Judul): JSONObject = JSONObject()
            .put("id", j.id).put("judul", j.judul)
            .put("romaji", j.romaji).put("poster", j.poster)
            .put("banner", j.banner)
            .put("skor", j.skor.takeIf { it.isFinite() } ?: 0.0)
            .put("tahun", j.tahun).put("episode", j.episode)
            .put("genre", JSONArray(j.genre))
            .put("status", j.status).put("format", j.format)
            .put("sinopsisDasar", j.sinopsisDasar)
            .put("bahasaDasar", j.bahasaDasar)
            .put("baris", JSONArray(j.baris))
            .put("subEpisode", JSONArray(j.subEpisode))
            .put("durasiDetik", j.durasiDetik)
            .put("cadanganId", j.cadanganId)
            .put("cadanganRute", j.cadanganRute)
            .put("bersihTambahan", JSONArray(j.bersihTambahan))
            .put("tolakPenyedia", JSONArray(j.tolakPenyedia))
            .put("cadanganEpisode", JSONArray(j.cadanganEpisode))
            .put("sembunyi", j.sembunyi)
            .put("urutanMasuk", j.urutanMasuk)
            .put("masukPada", j.masukPadaMs)
            .put("gambarVersi", j.gambarVersi)
            .put("warna", j.warna)
            .put("placeholder", j.placeholder)
            .put("posterCadangan", j.posterCadangan)
            .put("bannerCadangan", j.bannerCadangan)
            .put("kompiSlug", j.kompiSlug)
            .put("next_episode", j.episodeBerikut)
            .put("next_episode_at", j.episodeBerikutPadaMs)
            .put("available_episodes", j.episodeTersedia)

fun teksKatalog(daftar: List<Judul>, versi: Int): String {
    val arr = JSONArray(daftar.map { judulKeJson(it) })
    return JSONObject().put("versi", versi)
        .put("total", daftar.size)
        .put("totalEpisode", daftar.sumOf { it.episode.coerceAtLeast(0) })
        .put("judul", arr).toString()
}

/**
 * Gabung item baru (delta/katalog ringan) ke judul cache lama:
 * field yang absen/kosong di item baru tidak menghapus field
 * lama yang hanya ada di katalog penuh/cache (sinopsis,
 * urutan masuk, gambar cadangan, pengecualian per judul).
 * Field yang terisi di item baru selalu menang.
 */
fun gabungJudulBaru(lama: Judul?, baru: Judul): Judul {
    if (lama == null || lama.id != baru.id) return baru
    return baru.copy(
        romaji = baru.romaji.ifBlank { lama.romaji },
        banner = baru.banner.ifBlank { lama.banner },
        skor = if (baru.skor > 0) baru.skor else lama.skor,
        tahun = if (baru.tahun > 0) baru.tahun else lama.tahun,
        genre = baru.genre.ifEmpty { lama.genre },
        status = baru.status.ifBlank { lama.status },
        format = baru.format.ifBlank { lama.format },
        // Item baru kosong berpenanda bukan "en" = server
        // menyembunyikan sinopsis belum English judul ini:
        // teks cache lama ikut dibuang, bukan dipertahankan.
        // Kosong berpenanda "en" (katalog ringan) tetap
        // mempertahankan sinopsis English cache lama.
        sinopsisDasar = when {
            baru.sinopsisDasar.isNotBlank() -> baru.sinopsisDasar
            baru.bahasaDasar != "en" -> ""
            else -> lama.sinopsisDasar
        },
        bahasaDasar = if (baru.sinopsisDasar.isBlank() &&
            baru.bahasaDasar == "en" &&
            lama.sinopsisDasar.isNotBlank()) lama.bahasaDasar
            else baru.bahasaDasar,
        baris = baru.baris.ifEmpty { lama.baris },
        durasiDetik = if (baru.durasiDetik > 0) baru.durasiDetik
            else lama.durasiDetik,
        cadanganId = if (baru.cadanganId > 0) baru.cadanganId
            else lama.cadanganId,
        cadanganRute = baru.cadanganRute.ifBlank { lama.cadanganRute },
        bersihTambahan = baru.bersihTambahan
            .ifEmpty { lama.bersihTambahan },
        tolakPenyedia = baru.tolakPenyedia
            .ifEmpty { lama.tolakPenyedia },
        cadanganEpisode = baru.cadanganEpisode
            .ifEmpty { lama.cadanganEpisode },
        urutanMasuk = if (baru.urutanMasuk > 0) baru.urutanMasuk
            else lama.urutanMasuk,
        masukPadaMs = if (baru.masukPadaMs > 0) baru.masukPadaMs
            else lama.masukPadaMs,
        gambarVersi = if (baru.gambarVersi > 0) baru.gambarVersi
            else lama.gambarVersi,
        warna = baru.warna.ifBlank { lama.warna },
        placeholder = baru.placeholder.ifBlank { lama.placeholder },
        posterCadangan = baru.posterCadangan
            .ifBlank { lama.posterCadangan },
        bannerCadangan = baru.bannerCadangan
            .ifBlank { lama.bannerCadangan },
        kompiSlug = baru.kompiSlug.ifBlank { lama.kompiSlug },
        // Info tayang absen di item baru tidak menghapus
        // info cache; nilai baru terbukti selalu menang,
        // termasuk available_episodes=0 yang eksplisit.
        episodeBerikut = if (baru.episodeBerikut > 0)
            baru.episodeBerikut else lama.episodeBerikut,
        episodeBerikutPadaMs = if (baru.episodeBerikutPadaMs > 0)
            baru.episodeBerikutPadaMs else lama.episodeBerikutPadaMs,
        episodeTersedia = if (baru.episodeTersedia >= 0)
            baru.episodeTersedia else lama.episodeTersedia,
    )
}

/** Katalog ringan ringkas=2 terurai + tervalidasi. */
data class HasilRingkas2(
    val daftar: List<Judul>, val versi: Int, val hash: String,
    /** Sidik isi terverifikasi; kosong bila server lama. */
    val hashIsi: String = "",
)

/**
 * Urai GET katalog.json?ringkas=2: tanpa sinopsis/subEpisode/
 * durasi, poster/banner/genre/baris tetap. Null bila bentuk
 * bukan ringkas 2, total/total episode tidak cocok isi, atau
 * ada judul tanpa poster/judul: pemanggil jatuh ke katalog
 * lama yang utuh. Field detail judul lama dipertahankan
 * pemanggil lewat [gabungJudulBaru].
 */
fun uraiRingkas2(teks: String): HasilRingkas2? = runCatching {
    val akar = JSONObject(teks)
    if (akar.optInt("ringkas", 0) != 2) return null
    val versi = akar.optInt("versi", 0)
    val arr = akar.optJSONArray("judul") ?: return null
    if (versi <= 0 || arr.length() == 0) return null
    val daftar = List(arr.length()) {
        uraiJudul(arr.getJSONObject(it), bahasaBawaan = "en")
    }
    if (daftar.any { !it.layakTampil() }) return null
    if (daftar.distinctBy { it.id }.size != daftar.size) return null
    val total = akar.optInt("total", 0)
    if (total > 0 && total != daftar.size) return null
    val totalEpisode = akar.optInt("totalEpisode", 0)
        .takeIf { it > 0 } ?: akar.optInt("episode", 0)
    if (totalEpisode > 0 &&
        totalEpisode != daftar.sumOf { it.episode.coerceAtLeast(0) })
        return null
    val hashIsi = hashIsiDariDokumen(akar.optString("hashIsi"))
    // Isi tidak cocok sidiknya: jangan timpa cache sehat,
    // pemanggil jatuh ke katalog penuh sekali.
    if (!hashIsiCocok(daftar, hashIsi)) return null
    HasilRingkas2(daftar, versi,
        hashTokenBersih(akar.optString("hash")), hashIsi)
}.getOrNull()

/** Item tambah/ubah: bentuk penuh langsung, bentuk ringkas
 *  lewat pengurai ringkas yang sama dengan katalog penuh
 *  (kamus/awalan/dasarMasuk dari dokumen delta). Null bila
 *  satu item pun rusak: delta setengah benar tidak diterapkan. */
private fun uraiItemDelta(
    data: JSONObject, tambah: JSONArray, ubah: JSONArray,
): List<Judul>? {
    val semua = mutableListOf<JSONObject>()
    for (arr in listOf(tambah, ubah)) {
        for (i in 0 until arr.length()) {
            semua += arr.optJSONObject(i) ?: return null
        }
    }
    if (semua.isEmpty()) return emptyList()
    val ringkas = semua.any { it.has("i") || it.has("j") }
    if (!ringkas) {
        val hasil = semua.map { uraiJudul(it, bahasaBawaan = "en") }
        return hasil.takeIf { l -> l.all { it.id > 0 && it.judul.isNotBlank() } }
    }
    // Baris ringkas tanpa kamus/awalan tidak bisa dipulihkan
    // utuh (genre/poster bertoken); jangan tebak, ambil penuh.
    val dok = JSONObject()
        .put("v", 2).put("versi", data.optInt("versi", 0))
        .put("baris", JSONArray(semua))
    for (kunci in listOf("awalan", "kamus", "dasarMasuk", "urutanDelta")) {
        if (data.has(kunci)) dok.put(kunci, data.opt(kunci))
    }
    val teksPenuh = Ringkas.keTeksPenuh(dok.toString()) ?: return null
    val arr = JSONObject(teksPenuh).optJSONArray("judul") ?: return null
    if (arr.length() != semua.size) return null
    val hasil = List(arr.length()) {
        uraiJudul(arr.getJSONObject(it), bahasaBawaan = "en")
    }
    return hasil.takeIf { l -> l.all { it.id > 0 && it.judul.isNotBlank() } }
}

/**
 * Terapkan delta ke [cache]. Null = ambil katalog penuh.
 * Urutan hasil: urutan cache dipertahankan (ubah mengganti di
 * tempatnya), judul baru ditambah di akhir; permukaan baru
 * (Episode Terbaru urutan depan + lencana) datang dari diff
 * pemanggil, bukan dari mengacak urutan katalog.
 */
fun terapkanDelta(
    teks: String, versiCache: Int, cache: List<Judul>,
    hashCache: String = "",
): HasilDelta? =
    runCatching {
        if (cache.isEmpty() || versiCache <= 0) return null
        val akar = JSONObject(teks)
        if (akar.has("status") && !akar.optBoolean("status", false)) return null
        val data = akar.optJSONObject("data") ?: akar
        if (data.optBoolean("penuh", false) ||
            data.optBoolean("perluPenuh", false)) return null
        val versi = data.optInt("versi", 0)
        if (versi <= 0) return null
        // Delta disusun dari versi lain: menambalnya ke cache
        // ini bisa menghilangkan perubahan di antaranya.
        if (data.has("dari") && data.optInt("dari", -1) != versiCache) return null
        // Versi mundur tidak merusak cache dan tidak memicu
        // unduh penuh yang isinya juga mundur (anti-turun sama
        // dengan jalur penuh). Versi sama tanpa perubahan =
        // terbukti terbaru, selesai tanpa unduh apa pun.
        val hashServer = hashTokenBersih(data.optString("hash"))
        val hashIsi = hashIsiDariDokumen(data.optString("hashIsi"))
        // Versi mundur: cache lebih baru menang apa adanya,
        // hash keadaan lama tidak diverifikasi ke cache baru.
        if (versi < versiCache) return HasilDelta(
            cache, versiCache, false, hash = hashTokenBersih(hashCache))
        val tambah = data.optJSONArray("tambah") ?: JSONArray()
        val ubah = data.optJSONArray("ubah") ?: JSONArray()
        val hapusArr = data.optJSONArray("hapus") ?: JSONArray()
        val jumlahPerubahan = tambah.length() + ubah.length() + hapusArr.length()
        if (jumlahPerubahan > batasPerubahanDelta(cache.size)) return null
        if (versi == versiCache && jumlahPerubahan == 0) {
            val total = data.optInt("total", 0)
            // Total server tidak sama dengan cache padahal versi
            // sama: cache timpang, sembuhkan dengan katalog penuh.
            if (total > 0 && total != cache.size) return null
            // Hash versi sama wajib sama dengan token tersimpan;
            // beda = isi cache bukan keadaan versi itu.
            if (hashServer.isNotBlank() && hashCache.isNotBlank() &&
                hashServer != hashTokenBersih(hashCache)) return null
            // Sidik isi membuktikan cache benar-benar keadaan
            // versi ini walau token hash tidak tersimpan.
            if (!hashIsiCocok(cache, hashIsi)) return null
            return HasilDelta(cache, versi, false,
                hash = hashServer, hashIsi = hashIsi)
        }
        if (versi == versiCache) return null // perubahan tanpa versi naik: ragu
        val itemBaru = uraiItemDelta(data, tambah, ubah) ?: return null
        val hapus = mutableSetOf<Int>()
        for (i in 0 until hapusArr.length()) {
            val id = hapusArr.optInt(i, 0).takeIf { it > 0 }
                ?: hapusArr.optJSONObject(i)?.optInt("id", 0)
                    ?.takeIf { it > 0 }
                ?: return null
            hapus += id
        }
        val perId = LinkedHashMap<Int, Judul>()
        cache.forEach { perId[it.id] = it }
        hapus.forEach { perId.remove(it) }
        for (j in itemBaru) {
            // Item yang tidak layak tampil (poster/sub kosong)
            // sama dengan katalog penuh: tidak masuk daftar.
            // Bila server menghitungnya di total, cek total di
            // bawah menggagalkan delta dan jalur penuh yang
            // menyaring dengan aturan sama yang menang. Field
            // absen di item delta tidak menghapus field cache.
            val gabung = gabungJudulBaru(perId[j.id], j)
            if (gabung.layakTampil()) perId[j.id] = gabung
            else perId.remove(j.id)
        }
        val hasil = perId.values.toList()
        if (hasil.isEmpty()) return null
        val total = data.optInt("total", 0)
        if (total > 0 && total != hasil.size) return null
        val totalEpisode = data.optInt("episode", 0)
            .takeIf { it > 0 } ?: data.optInt("totalEpisode", 0)
        if (totalEpisode > 0 &&
            totalEpisode != hasil.sumOf { it.episode.coerceAtLeast(0) }) return null
        // Hasil terapan wajib cocok sidik isi keadaan baru;
        // delta setengah benar tidak menimpa cache sehat dan
        // pemanggil jatuh ke katalog penuh sekali.
        if (!hashIsiCocok(hasil, hashIsi)) return null
        HasilDelta(hasil, versi, berubah = true,
            itemBerubah = itemBaru, hapusId = hapus.toList(),
            hash = hashServer, hashIsi = hashIsi)
    }.getOrNull()

/** Thumbnail episode asli dari katalog: objek nomor->URL
 *  atau daftar URL urut episode. URL kosong, sama dengan
 *  banner/poster seri, atau berulang di banyak episode
 *  dibuang: itu bukan thumbnail asli dan membuat daftar
 *  episode tidak seragam (sebagian banner, sebagian
 *  poster saat gagal muat). Berlaku semua judul. */
internal fun uraiGambarEpisode(o: JSONObject): Map<Int, String> {
    val mentah = LinkedHashMap<Int, String>()
    for (nama in listOf("gambarEpisode", "episodeGambar",
            "episodeThumbnails", "thumbnails")) {
        val obj = o.optJSONObject(nama)
        if (obj != null) {
            val kunci = obj.keys()
            while (kunci.hasNext()) {
                val k = kunci.next()
                val ep = k.trim().toIntOrNull() ?: continue
                val url = obj.optString(k).trim()
                if (ep > 0 && url.isNotBlank()) mentah[ep] = url
            }
            if (mentah.isNotEmpty()) break
        }
        val arr = o.optJSONArray(nama)
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val url = arr.optString(i).trim()
                if (url.isNotBlank()) mentah[i + 1] = url
            }
            if (mentah.isNotEmpty()) break
        }
    }
    if (mentah.isEmpty()) return emptyMap()
    val seri = listOf("poster", "posterUtama", "banner",
        "bannerUtama", "posterCadangan", "bannerCadangan")
        .map { o.optString(it).substringBefore('?').trim().lowercase() }
        .filter { it.isNotEmpty() }.toSet()
    val hitung = mentah.values.groupingBy {
        it.substringBefore('?').trim().lowercase() }.eachCount()
    return mentah.filterValues { url ->
        val kunci = url.substringBefore('?').trim().lowercase()
        kunci !in seri && (hitung[kunci] ?: 0) == 1
    }
}
