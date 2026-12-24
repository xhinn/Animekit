package com.animekit.app.data

import org.json.JSONArray
import org.json.JSONObject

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
 * Hash server adalah token keadaan katalog (sama di delta,
 * katalog penuh, dan katalog ringan): algoritma kanonisnya
 * tidak bagian kontrak, jadi aplikasi tidak mengarang
 * hitungan sendiri. Yang diverifikasi: rantai dari=versi
 * cache, total, total episode, dan hash pada versi yang sama
 * wajib sama dengan hash tersimpan untuk versi itu (beda =
 * keadaan cache timpang, ambil penuh). Hash versi baru
 * disimpan pemanggil sebagai token keadaan hasil.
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
        status = o.optString("status"), format = o.optString("format"),
        sinopsisDasar = o.optString("sinopsisDasar")
            .ifBlank { o.optString("sinopsis") },
        bahasaDasar = if (bahasaMentah.isBlank() && bahasaBawaan != null)
            bahasaBawaan else normalisasiBahasaDasar(bahasaMentah),
        baris = daftarString("baris"),
        // subEpisode daftar angka, rentang "1-64", atau absen
        // di katalog ringan: katalog terbukti subEpisode selalu
        // 1..episode, jadi rentang itu yang dipakai. Detail
        // terpisah hanya untuk sinopsis, bukan mengarang episode.
        subEpisode = when {
            o.optJSONArray("subEpisode") != null ->
                daftarInt("subEpisode")
            o.has("subEpisode") -> Ringkas.subEpisode(o.opt("subEpisode"))
            o.optInt("episode") in 1..100_000 ->
                (1..o.optInt("episode")).toList()
            else -> emptyList()
        },
        durasiDetik = o.optInt("durasi"),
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
    )
}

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
            .put("durasi", j.durasiDetik)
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
        sinopsisDasar = baru.sinopsisDasar
            .ifBlank { lama.sinopsisDasar },
        bahasaDasar = if (baru.sinopsisDasar.isBlank() &&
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
    )
}

/** Katalog ringan ringkas=2 terurai + tervalidasi. */
data class HasilRingkas2(
    val daftar: List<Judul>, val versi: Int, val hash: String,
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
    HasilRingkas2(daftar, versi,
        hashTokenBersih(akar.optString("hash")))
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
            return HasilDelta(cache, versi, false, hash = hashServer)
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
        HasilDelta(hasil, versi, berubah = true,
            itemBerubah = itemBaru, hapusId = hapus.toList(),
            hash = hashServer)
    }.getOrNull()
