package com.animekit.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Katalog statis immutable (rancangan maksimal 2026-12-29):
 * manifest kecil ber-ETag menunjuk shard/rails/indeks/bundle
 * sub ber-hash isi di /statis/a/<hash>.<ext>. Cermin utama
 * cdn.animekit.my.id (pilihan pengguna), cadangan api..api5
 * dan alamat statis tambahan dari konfigurasi manifest/aturan
 * bila tersedia. Hanya shard yang hash-nya belum ada di HP
 * yang diunduh; hash diverifikasi sebelum artefak dipakai;
 * satu cermin gagal pindah cermin berikut. Semua statis gagal
 * = null dan pemanggil jatuh ke jalur API lama persis seperti
 * sebelum statis ada. Katalog lokal terakhir (shard di disk +
 * katalog.json) tetap bisa dijelajah/dicari/dibuka Detail-nya
 * tanpa server.
 */
data class ArtefakStatis(
    val nama: String = "",
    val hash: String = "",
    val url: String = "",
    val byte: Long = 0,
    val judul: Int = 0,
    val id: Int = 0,
    val episode: Int = 0,
    val bahasa: String = "",
)

data class ManifestStatis(
    val versi: Int,
    val waktu: Long = 0,
    val shard: List<ArtefakStatis> = emptyList(),
    val rails: List<ArtefakStatis> = emptyList(),
    val indeks: List<ArtefakStatis> = emptyList(),
    val subPopuler: List<ArtefakStatis> = emptyList(),
    /** Cermin tambahan dari konfigurasi manifest (mis. Pages). */
    val cermin: List<String> = emptyList(),
    /** Rails/indeks sebaris di manifest, bila bukan artefak. */
    val railsSebaris: String = "",
    val indeksSebaris: String = "",
)

data class HasilStatis(
    val daftar: List<Judul>,
    val versi: Int,
    /** Manifest 304 / versi sama dengan cache: tidak berubah. */
    val tidakBerubah: Boolean,
    val shardDiunduh: Int,
    val byteDiunduh: Long,
)

/** Hash bersih: buang awalan algoritma/kutip, huruf kecil. */
fun hashStatisBersih(hash: String): String =
    hash.trim().trim('"').lowercase()
        .removePrefix("sha256:").removePrefix("sha1:")
        .removePrefix("md5:")

/** Verifikasi isi artefak terhadap hash manifest. Panjang
 *  hash menentukan algoritma (64=SHA-256, 40=SHA-1, 32=MD5);
 *  hash kosong/bentuk asing tidak pernah dipercaya. */
fun verifikasiHashStatis(isi: ByteArray, hash: String): Boolean {
    val bersih = hashStatisBersih(hash)
    val algoritma = when (bersih.length) {
        64 -> "SHA-256"; 40 -> "SHA-1"; 32 -> "MD5"
        else -> return false
    }
    if (!bersih.all { it in '0'..'9' || it in 'a'..'f' }) return false
    val hitung = MessageDigest.getInstance(algoritma).digest(isi)
        .joinToString("") { "%02x".format(it) }
    return hitung == bersih
}

/** Hash stabil sederhana (FNV-1a) untuk urutan cermin
 *  deterministik: shard yang sama selalu mencoba cadangan
 *  dalam urutan yang sama, cache tiap host tetap panas. */
fun hashStabilStatis(kunci: String): Int {
    var h = -375076303 // 2166136261 sebagai Int bertanda
    for (c in kunci) {
        h = h xor c.code
        h *= 16777619
    }
    return h and Int.MAX_VALUE
}

/**
 * Urutan cermin satu artefak: cermin utama statis selalu
 * pertama (pilihan pengguna), cadangan berikutnya dirotasi
 * deterministik menurut kunci artefak supaya beban gagal
 * tersebar tetap, bukan acak tiap percobaan.
 */
fun urutanCerminStatis(
    kunci: String, cermin: List<String>,
): List<String> {
    val bersih = cermin.map { it.trim().trimEnd('/') }
        .filter { it.startsWith("https://") }.distinct()
    if (bersih.size <= 1) return bersih
    val utama = bersih.first()
    val cadangan = bersih.drop(1)
    val geser = hashStabilStatis(kunci) % cadangan.size
    return listOf(utama) + cadangan.drop(geser) + cadangan.take(geser)
}

/** URL artefak: mutlak apa adanya, "/statis/..." ditempel
 *  basis cermin, relatif "a/<hash>..." dianggap di bawah
 *  /statis/. Kosong = kosong, tidak dikarang. */
fun selesaikanUrlStatis(url: String, basis: String): String {
    val u = url.trim()
    if (u.isBlank()) return ""
    if (u.startsWith("https://") || u.startsWith("http://")) return u
    val b = basis.trim().trimEnd('/')
    return when {
        u.startsWith("//") -> "https:$u"
        u.startsWith("/") -> b + u
        u.startsWith("statis/") -> "$b/$u"
        else -> "$b/statis/$u"
    }
}

/** Shard yang harus diunduh: hash-nya belum ada di HP. */
fun shardBerubahStatis(
    manifest: ManifestStatis, hashLokal: Set<String>,
): List<ArtefakStatis> = manifest.shard.filter {
    hashStatisBersih(it.hash) !in hashLokal
}

private fun artefakDariJson(o: JSONObject): ArtefakStatis =
    ArtefakStatis(
        nama = o.optString("nama").ifBlank { o.optString("name") },
        hash = hashStatisBersih(
            o.optString("hash").ifBlank { o.optString("sha256") }),
        url = o.optString("url").ifBlank { o.optString("path") },
        byte = o.optLong("byte", o.optLong("bytes",
            o.optLong("ukuran", 0))),
        judul = o.optInt("judul", o.optInt("total",
            o.optInt("count", 0))),
        id = o.optInt("id", o.optInt("judulId",
            o.optInt("animeId", 0))).takeIf { it > 0 }
            ?: Regex("(\\d+)").find(
                o.optString("nama").ifBlank {
                    o.optString("name") })
                ?.groupValues?.get(1)?.toIntOrNull() ?: 0,
        episode = o.optInt("episode", 0),
        bahasa = o.optString("bahasa")
            .ifBlank { o.optString("lang") }.lowercase(),
    )

/** Daftar artefak dari array, atau satu objek artefak, atau
 *  kosong bila isinya sebaris (bukan artefak ber-url/hash). */
private fun daftarArtefak(nilai: Any?): List<ArtefakStatis> =
    when (nilai) {
        is JSONArray -> List(nilai.length()) {
            nilai.optJSONObject(it)?.let { o -> artefakDariJson(o) }
        }.filterNotNull().filter { it.url.isNotBlank() }
        is JSONObject -> artefakDariJson(nilai)
            .takeIf { it.url.isNotBlank() && it.hash.isNotBlank() }
            ?.let { listOf(it) } ?: emptyList()
        else -> emptyList()
    }

/**
 * Urai manifest {versi,waktu,shard:[{nama,hash,url,byte,
 * judul}],rails,indeks,subPopuler}. Bentuk {data:{...}}
 * dibuka. Null bila versi/shard tidak sah: manifest rusak
 * tidak pernah mengganti katalog sehat.
 */
fun uraiManifestStatis(teks: String): ManifestStatis? =
    runCatching {
        var o = JSONObject(teks)
        o.optJSONObject("data")?.let { d ->
            if (d.has("shard") || d.has("versi")) o = d
        }
        val versi = o.optInt("versi", 0)
        val shard = daftarArtefak(o.opt("shard"))
            .filter { it.hash.isNotBlank() }
        if (versi <= 0 || shard.isEmpty()) return null
        val railsMentah = o.opt("rails")
        val indeksMentah = o.opt("indeks")
        val cermin = mutableListOf<String>()
        o.optJSONArray("cermin")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).ifBlank {
                    arr.optJSONObject(i)?.optString("url") ?: ""
                }
                if (s.isNotBlank()) cermin += s
            }
        }
        for (kunci in listOf("pages", "statisUrl", "cdn")) {
            val s = o.optString(kunci).ifBlank {
                o.optJSONObject(kunci)?.optString("url") ?: ""
            }
            if (s.isNotBlank()) cermin += s
        }
        ManifestStatis(
            versi = versi,
            waktu = uraiMasukPadaMs(o.opt("waktu")),
            shard = shard,
            rails = daftarArtefak(railsMentah),
            indeks = daftarArtefak(indeksMentah),
            subPopuler = daftarArtefak(
                o.opt("subPopuler") ?: o.opt("sub_populer")),
            cermin = cermin.distinct(),
            railsSebaris = if (railsMentah is JSONObject &&
                daftarArtefak(railsMentah).isEmpty())
                railsMentah.toString() else "",
            indeksSebaris = if (indeksMentah is JSONObject &&
                daftarArtefak(indeksMentah).isEmpty())
                indeksMentah.toString() else "",
        )
    }.getOrNull()

/** Buka kompresi artefak: gzip dikenali dari magic byte.
 *  Isi polos apa adanya. Brotli tanpa decoder tidak
 *  dikarang: byte-nya dikembalikan dan urai JSON akan
 *  gagal jujur, lalu jalur API lama yang bekerja. */
fun bukaKompresiStatis(isi: ByteArray): ByteArray =
    if (isi.size >= 2 && isi[0] == 0x1f.toByte() &&
        isi[1] == 0x8b.toByte()) {
        runCatching {
            GZIPInputStream(ByteArrayInputStream(isi))
                .use { it.readBytes() }
        }.getOrDefault(isi)
    } else isi

/**
 * Urai satu shard katalog. Bentuk yang diterima: dokumen
 * ringkas v2 {v:2,baris:[...]}, {judul:[...]} format penuh,
 * {data:{judul:[...]}}, array judul langsung, {baris:[...]}
 * format penuh. Judul disaring gerbang tampil yang sama
 * dengan katalog lama (poster + episode terbukti), sembunyi
 * dipertahankan supaya saringan Beranda/Cari tetap berlaku.
 */
fun uraiShardStatis(teks: String): List<Judul> = runCatching {
    val bersih = teks.trim()
    val arr: JSONArray? = when {
        bersih.startsWith("[") -> JSONArray(bersih)
        else -> {
            var o = JSONObject(bersih)
            if (o.optInt("v", 0) == 2 && o.has("baris")) {
                val penuh = Ringkas.keTeksPenuh(bersih)
                    ?: return emptyList()
                o = JSONObject(penuh)
            }
            o.optJSONObject("data")?.let { d ->
                if (d.has("judul") || d.has("baris")) o = d
            }
            o.optJSONArray("judul") ?: o.optJSONArray("baris")
                ?: o.optJSONArray("items")
        }
    }
    if (arr == null) return emptyList()
    val hasil = mutableListOf<Judul>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val j = uraiJudul(o)
        if (j.layakTampil()) hasil += j
    }
    hasil.distinctBy { it.id }
}.getOrDefault(emptyList())

/** Rails {tren:[id...],populer:[...],...} atau
 *  [{nama,ids:[...]}]; kunci dinormalisasi huruf kecil. */
fun uraiRailsStatis(teks: String): Map<String, List<Int>> =
    runCatching {
        val hasil = LinkedHashMap<String, List<Int>>()
        fun daftarId(arr: JSONArray?): List<Int> =
            if (arr == null) emptyList()
            else List(arr.length()) { i ->
                arr.optInt(i).takeIf { it > 0 }
                    ?: arr.optJSONObject(i)?.optInt("id", 0)
                        ?.takeIf { it > 0 } ?: 0
            }.filter { it > 0 }
        val bersih = teks.trim()
        if (bersih.startsWith("[")) {
            val arr = JSONArray(bersih)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val nama = o.optString("nama")
                    .ifBlank { o.optString("name") }.lowercase()
                val ids = daftarId(o.optJSONArray("ids")
                    ?: o.optJSONArray("id")
                    ?: o.optJSONArray("judul"))
                if (nama.isNotBlank() && ids.isNotEmpty())
                    hasil[nama] = ids
            }
        } else {
            var o = JSONObject(bersih)
            o.optJSONObject("data")?.let { o = it }
            o.optJSONObject("rails")?.let { o = it }
            val kunci = o.keys()
            while (kunci.hasNext()) {
                val k = kunci.next()
                val ids = daftarId(o.optJSONArray(k))
                if (ids.isNotEmpty()) hasil[k.lowercase()] = ids
            }
        }
        hasil
    }.getOrDefault(emptyMap())

/**
 * Gabung shard jadi satu katalog: id ganda pertama menang,
 * label baris dari rails ditempel (tren/populer/donghua
 * yang dikenal Beranda), urutan judul rails didahulukan
 * sesuai urutan rails supaya rail Beranda tidak acak oleh
 * pembagian shard; sisanya urutan shard apa adanya.
 */
fun gabungShardStatis(
    perShard: List<List<Judul>>,
    rails: Map<String, List<Int>> = emptyMap(),
): List<Judul> {
    val perId = LinkedHashMap<Int, Judul>()
    for (daftar in perShard) for (j in daftar) {
        if (j.id !in perId) perId[j.id] = j
    }
    if (rails.isEmpty()) return perId.values.toList()
    val labelPerId = HashMap<Int, MutableSet<String>>()
    val urutanRails = mutableListOf<Int>()
    val prioritas = listOf(
        "tren", "populer", "terbaru", "episode", "donghua")
    val railsUrut = rails.entries.sortedBy {
        prioritas.indexOf(it.key).takeIf { i -> i >= 0 }
            ?: prioritas.size
    }
    for ((nama, ids) in railsUrut) {
        for (id in ids) {
            if (id !in perId) continue
            if (nama in setOf("tren", "populer", "donghua"))
                labelPerId.getOrPut(id) { mutableSetOf() } += nama
            if (id !in urutanRails) urutanRails += id
        }
    }
    fun berlabel(j: Judul): Judul {
        val tambah = labelPerId[j.id] ?: return j
        val baru = (j.baris + tambah).distinct()
        return if (baru == j.baris) j else j.copy(baris = baru)
    }
    val depan = urutanRails.mapNotNull { perId[it] }.map { berlabel(it) }
    val sisa = perId.values.filter { it.id !in urutanRails }
        .map { berlabel(it) }
    return depan + sisa
}

/** Indeks Cari {token:[id...]} / {indeks:{...}} /
 *  [{token,ids:[...]}]. Token huruf kecil. */
fun uraiIndeksStatis(teks: String): Map<String, List<Int>> =
    runCatching {
        val hasil = HashMap<String, List<Int>>()
        fun daftarId(arr: JSONArray?): List<Int> =
            if (arr == null) emptyList()
            else List(arr.length()) { arr.optInt(it) }
                .filter { it > 0 }
        val bersih = teks.trim()
        if (bersih.startsWith("[")) {
            val arr = JSONArray(bersih)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val token = o.optString("token").lowercase()
                val ids = daftarId(o.optJSONArray("ids")
                    ?: o.optJSONArray("id"))
                if (token.isNotBlank() && ids.isNotEmpty())
                    hasil[token] = ids
            }
        } else {
            var o = JSONObject(bersih)
            o.optJSONObject("data")?.let { o = it }
            o.optJSONObject("indeks")?.let { o = it }
            val kunci = o.keys()
            while (kunci.hasNext()) {
                val k = kunci.next()
                val ids = daftarId(o.optJSONArray(k))
                if (ids.isNotEmpty()) hasil[k.lowercase()] = ids
            }
        }
        hasil
    }.getOrDefault(emptyMap())

/**
 * Cari lokal nol server di atas katalog shard: semua kata
 * kueri harus cocok sebagai awalan token indeks (bila ada)
 * atau potongan judul/romaji/genre. Judul sembunyi tidak
 * pernah tampil. Urutan katalog dipertahankan.
 */
fun cariLokalStatis(
    daftar: List<Judul>, kueri: String,
    indeks: Map<String, List<Int>> = emptyMap(),
): List<Judul> {
    val kata = kueri.lowercase().split(Regex("[^a-z0-9]+"))
        .filter { it.isNotBlank() }
    if (kata.isEmpty()) return emptyList()
    val idIndeks: Set<Int>? = if (indeks.isEmpty()) null else {
        var irisan: Set<Int>? = null
        for (k in kata) {
            val cocok = HashSet<Int>()
            for ((token, ids) in indeks) {
                if (token.startsWith(k)) cocok += ids
            }
            irisan = irisan?.intersect(cocok) ?: cocok
            if (irisan.isEmpty()) break
        }
        irisan
    }
    return daftar.filter { j ->
        if (j.sembunyi) return@filter false
        if (idIndeks != null && j.id in idIndeks) return@filter true
        val teks = (j.judul + "\n" + j.romaji + "\n" +
            j.genre.joinToString("\n")).lowercase()
        kata.all { it in teks }
    }
}

private fun cueKeVtt(arr: JSONArray): String? {
    val sb = StringBuilder("WEBVTT\n\n")
    var ada = false
    fun waktuMs(o: JSONObject, vararg kunci: String): Long {
        for (k in kunci) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.optDouble(k, -1.0)
            if (v < 0) continue
            // Nilai kecil = detik, besar = ms.
            return if (v < 100_000) (v * 1000).toLong()
            else v.toLong()
        }
        return -1
    }
    fun cap(ms: Long): String {
        val j = ms / 3_600_000
        val m = (ms % 3_600_000) / 60_000
        val d = (ms % 60_000) / 1000
        val mili = ms % 1000
        return "%02d:%02d:%02d.%03d".format(j, m, d, mili)
    }
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val mulai = waktuMs(o, "mulaiMs", "mulai", "startMs",
            "start", "awal")
        val selesai = waktuMs(o, "selesaiMs", "selesai",
            "endMs", "end", "akhir")
        val teks = o.optString("teks").ifBlank {
            o.optString("text") }.trim()
        if (mulai < 0 || selesai <= mulai || teks.isBlank()) continue
        sb.append(cap(mulai)).append(" --> ")
            .append(cap(selesai)).append('\n')
            .append(teks).append("\n\n")
        ada = true
    }
    return if (ada) sb.toString() else null
}

/**
 * Sub final satu episode dari bundle artefak. Bentuk yang
 * diterima: teks VTT langsung, {vtt:"..."}, peta episode
 * {episode:{"1":"WEBVTT..."}}, daftar episode
 * {episodes:[{episode,vtt|cue:[...]}]}, cue langsung
 * {cue:[{mulaiMs,selesaiMs,teks}]}. Null bila episode itu
 * tidak ada di bundle: pemanggil lanjut jalur sub lama.
 */
fun uraiBundleSubStatis(teks: String, episode: Int): String? =
    runCatching {
        val bersih = teks.trim()
        if (bersih.startsWith("WEBVTT")) return teks
        if (!bersih.startsWith("{") && !bersih.startsWith("["))
            return null
        if (bersih.startsWith("[")) {
            val arr = JSONArray(bersih)
            // Array cue langsung, atau array episode.
            cueKeVtt(arr)?.let { return it }
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optInt("episode", -1) == episode)
                    return uraiBundleSubStatis(o.toString(), episode)
            }
            return null
        }
        var o = JSONObject(bersih)
        o.optJSONObject("data")?.let { o = it }
        for (kunci in listOf("vtt", "isi", "teks")) {
            val v = o.optString(kunci)
            if (v.trimStart().startsWith("WEBVTT")) return v
        }
        o.optJSONArray("cue")?.let { cueKeVtt(it)?.let { v -> return v } }
        o.optJSONArray("cues")?.let { cueKeVtt(it)?.let { v -> return v } }
        for (kunci in listOf("episode", "episodes", "sub")) {
            val nilai = o.opt(kunci) ?: continue
            when (nilai) {
                is JSONObject -> {
                    val v = nilai.optString(episode.toString())
                    if (v.trimStart().startsWith("WEBVTT")) return v
                    nilai.optJSONObject(episode.toString())?.let {
                        return uraiBundleSubStatis(it.toString(), episode)
                    }
                    nilai.optJSONArray(episode.toString())?.let {
                        cueKeVtt(it)?.let { vtt -> return vtt }
                    }
                }
                is JSONArray -> return uraiBundleSubStatis(
                    nilai.toString(), episode)
            }
        }
        // Objek episode tunggal {episode:1, cue:[...]} sudah
        // tertangani cue di atas; nomor tidak cocok = null.
        null
    }.getOrNull()

object Statis {
    /** Cermin utama statis pilihan pengguna. */
    const val CDN_UTAMA = "https://cdn.animekit.my.id"
    private const val JEDA_GAGAL_MS = 5 * 60_000L
    private const val MAKS_BYTE_ARTEFAK = 64L * 1024 * 1024

    @Volatile var manifestTerakhir: ManifestStatis? = null
        private set
    @Volatile private var judulPerId: Map<Int, Judul> = emptyMap()
    @Volatile private var indeksToken: Map<String, List<Int>> =
        emptyMap()
    @Volatile private var konteks: Context? = null
    @Volatile private var gagalPadaMs: Long = 0
    @Volatile private var sudahPanaskan = false
    private val lingkupLatar =
        CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** Cermin bawaan: cdn utama, lalu api..api5 (alamat
     *  cadangan tertanam samar yang sama dengan failover). */
    fun cerminBawaan(): List<String> = listOf(
        CDN_UTAMA,
        Katalog.API_UTAMA,
        "https://" + hostCadangan(),
        "https://" + hostCadanganKedua(),
        "https://" + hostCadanganKetiga(),
        "https://" + hostCadanganKeempat(),
    )

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("statis", Context.MODE_PRIVATE)

    /** Cermin tambahan dari konfigurasi (manifest/aturan,
     *  mis. Pages): disimpan dan dipakai sesudah cdn utama. */
    fun gantiCerminTambahan(
        ctx: Context, sumber: String, daftar: List<String>,
    ) {
        // Daftar tiap sumber diganti utuh: alamat yang dicabut
        // konfigurasi ikut hilang. Kunci lama "cermin" dibuang.
        val bersih = daftar.map { it.trim().trimEnd('/') }
            .filter { it.startsWith("https://") }.toSet()
        prefs(ctx).edit().remove("cermin")
            .putStringSet("cermin_$sumber", bersih).apply()
    }

    private fun semuaCermin(
        ctx: Context, manifest: ManifestStatis? = null,
    ): List<String> {
        val tambahan = (manifest?.cermin ?: emptyList()) +
            listOf("aturan", "manifest").flatMap {
                prefs(ctx).getStringSet("cermin_$it", emptySet())
                    ?: emptySet()
            }
        val bawaan = cerminBawaan()
        // cdn tetap pertama, tambahan konfigurasi berikutnya,
        // lalu api..api5.
        return (listOf(bawaan.first()) + tambahan +
            bawaan.drop(1)).distinct()
    }

    /** Klien khusus artefak: cache HTTP disk 64 MB untuk
     *  artefak immutable, kolam koneksi bersama katalog,
     *  tanpa interceptor failover (pindah cermin eksplisit
     *  di sini, kegagalan statis tidak menggeser jalur API). */
    @Volatile private var klienCache: OkHttpClient? = null
    private fun klien(ctx: Context): OkHttpClient =
        klienCache ?: synchronized(this) {
            klienCache ?: OkHttpClient.Builder()
                .cache(Cache(
                    File(ctx.cacheDir, "statis-http"),
                    64L * 1024 * 1024))
                .connectionPool(Katalog.http.connectionPool)
                .dispatcher(Katalog.http.dispatcher)
                // Cermin menggantung cepat ditinggal; unduhan
                // besar yang terus mengalir tidak terputus.
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build().also { klienCache = it }
        }

    /** Preconnect secukupnya: DNS + jabat tangan TLS ke
     *  cermin utama dan satu cadangan saat aplikasi dibuka,
     *  bukan ke semua host. Sekali per proses, di latar. */
    fun panaskan(ctx: Context) {
        konteks = ctx.applicationContext
        if (sudahPanaskan) return
        sudahPanaskan = true
        lingkupLatar.launch {
            for (basis in listOf(CDN_UTAMA, Katalog.API_UTAMA)) {
                // Lewat OkHttp supaya koneksinya masuk kolam
                // bersama dan dipakai ulang.
                runCatching {
                    klien(ctx.applicationContext).newCall(
                        Request.Builder().url(basis).head().build())
                        .execute().close()
                }
            }
        }
    }

    private fun folder(ctx: Context) =
        File(ctx.filesDir, "statis").apply { mkdirs() }

    private fun berkasManifest(ctx: Context) =
        File(folder(ctx), "manifest.json")

    private fun berkasArtefak(
        ctx: Context, artefak: ArtefakStatis,
    ): File {
        val hash = hashStatisBersih(artefak.hash)
        val ext = artefak.url.substringBefore('?')
            .substringAfterLast('.', "json")
            .lowercase().filter { it.isLetterOrDigit() }
            .takeIf { it.length in 1..8 } ?: "json"
        return File(File(folder(ctx), "a").apply { mkdirs() },
            "$hash.$ext")
    }

    private fun hashLokal(ctx: Context): Set<String> =
        File(folder(ctx), "a").listFiles()
            ?.map { it.name.substringBefore('.') }
            ?.toSet() ?: emptySet()

    private fun manifestLokal(ctx: Context): ManifestStatis? =
        runCatching {
            berkasManifest(ctx).takeIf { it.exists() }
                ?.readText()?.let { uraiManifestStatis(it) }
        }.getOrNull()

    /**
     * Unduh satu artefak dari cermin berurutan deterministik
     * (cdn dulu). Isi mentah diminta apa adanya
     * (Accept-Encoding: gzip mematikan dekompresi transparan
     * OkHttp) supaya hash manifest diverifikasi atas byte
     * artefak persis; hash tidak cocok = cermin berikut,
     * artefak rusak tidak pernah disimpan. Sudah ada di disk
     * dengan hash cocok = nol jaringan.
     */
    private suspend fun pastikanArtefak(
        ctx: Context, artefak: ArtefakStatis,
        cermin: List<String>,
    ): Pair<File, Long>? {
        val tujuan = berkasArtefak(ctx, artefak)
        if (tujuan.exists() && tujuan.length() > 0) {
            val isi = runCatching { tujuan.readBytes() }.getOrNull()
            if (isi != null &&
                verifikasiHashStatis(isi, artefak.hash))
                return tujuan to 0L
            runCatching { tujuan.delete() }
        }
        val klien = klien(ctx).newBuilder()
            .callTimeout(25, TimeUnit.SECONDS).build()
        for (basis in urutanCerminStatis(
            artefak.hash.ifBlank { artefak.nama }, cermin)) {
            val url = selesaikanUrlStatis(artefak.url, basis)
            if (url.isBlank()) continue
            // URL mutlak di manifest menunjuk host tertentu:
            // tetap dicoba apa adanya sekali, cermin lain
            // memakai jalur yang sama di host mereka.
            val calonUrl = if (artefak.url.startsWith("https://")) {
                val jalur = "/" + artefak.url
                    .substringAfter("://").substringAfter("/", "")
                selesaikanUrlStatis(jalur, basis)
            } else url
            val isi = cobaBatal {
                klien.newCall(Request.Builder().url(calonUrl)
                    .header("Accept-Encoding", "gzip")
                    .build())
                    .batalBisa { r ->
                        if (!r.isSuccessful) null
                        else r.body?.bytes()?.takeIf {
                            it.size <= MAKS_BYTE_ARTEFAK }
                    }
            }.getOrNull() ?: continue
            if (!verifikasiHashStatis(isi, artefak.hash)) continue
            val tertulis = runCatching {
                val sementara = File(tujuan.parentFile,
                    tujuan.name + ".tmp")
                sementara.writeBytes(isi)
                check(sementara.renameTo(tujuan))
                true
            }.getOrDefault(false)
            if (tertulis) return tujuan to isi.size.toLong()
        }
        return null
    }

    private fun bacaArtefakTeks(berkas: File): String? =
        runCatching {
            String(bukaKompresiStatis(berkas.readBytes()),
                Charsets.UTF_8)
        }.getOrNull()

    /** Susun katalog dari manifest + artefak lokal; null
     *  bila satu shard pun absen/rusak (tidak setengah). */
    private fun susunLokal(
        ctx: Context, manifest: ManifestStatis,
    ): List<Judul>? {
        val perShard = mutableListOf<List<Judul>>()
        for (shard in manifest.shard) {
            val berkas = berkasArtefak(ctx, shard)
            if (!berkas.exists()) return null
            val teks = bacaArtefakTeks(berkas) ?: return null
            perShard += uraiShardStatis(teks)
        }
        var rails = if (manifest.railsSebaris.isNotBlank())
            uraiRailsStatis(manifest.railsSebaris) else emptyMap()
        for (artefak in manifest.rails) {
            val berkas = berkasArtefak(ctx, artefak)
            if (berkas.exists()) bacaArtefakTeks(berkas)?.let {
                rails = rails + uraiRailsStatis(it)
            }
        }
        var indeks = if (manifest.indeksSebaris.isNotBlank())
            uraiIndeksStatis(manifest.indeksSebaris) else emptyMap()
        for (artefak in manifest.indeks) {
            val berkas = berkasArtefak(ctx, artefak)
            if (berkas.exists()) bacaArtefakTeks(berkas)?.let {
                indeks = indeks + uraiIndeksStatis(it)
            }
        }
        val daftar = gabungShardStatis(perShard, rails)
        if (daftar.isEmpty()) return null
        manifestTerakhir = manifest
        judulPerId = daftar.associateBy { it.id }
        indeksToken = indeks
        return daftar
    }

    /** Katalog statis lokal tanpa jaringan (offline):
     *  Beranda/Cari/Detail dari shard terakhir yang utuh. */
    suspend fun dariLokal(ctx: Context): List<Judul>? =
        withContext(Dispatchers.IO) {
            konteks = ctx.applicationContext
            manifestLokal(ctx)?.let { susunLokal(ctx, it) }
        }

    /** Indeks Cari lokal terakhir untuk pencarian offline. */
    fun indeksCariLokal(): Map<String, List<Int>> = indeksToken

    /**
     * Sinkron statis: manifest ETag/304 dari cdn lalu
     * cadangan, hanya shard berubah diunduh (paralel maks 4),
     * hash diverifikasi, manifest baru hanya disimpan sesudah
     * semua shard utuh. Null = statis gagal/lebih tua dari
     * cache, pemanggil memakai jalur API lama.
     */
    suspend fun sinkron(
        ctx: Context, versiCache: Int, paksa: Boolean = false,
    ): HasilStatis? = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        if (!paksa && gagalPadaMs > 0 &&
            System.currentTimeMillis() - gagalPadaMs < JEDA_GAGAL_MS)
            return@withContext null
        val manifestLama = manifestLokal(ctx)
        val etag = if (manifestLama != null)
            prefs(ctx).getString("etagManifest", "") ?: "" else ""
        var manifestBaru: ManifestStatis? = null
        var teksManifestBaru: String? = null
        var etagBaru: String? = null
        var tidakBerubah304 = false
        val klienManifest = klien(ctx).newBuilder()
            .callTimeout(5, TimeUnit.SECONDS).build()
        for (basis in urutanCerminStatis(
            "manifest", semuaCermin(ctx, manifestLama))) {
            val hasil = cobaBatal {
                val permintaan = Request.Builder()
                    .url("$basis/statis/manifest.json")
                if (etag.isNotBlank())
                    permintaan.header("If-None-Match", etag)
                klienManifest.newCall(permintaan.build())
                    .batalBisa { r ->
                        when {
                            r.code == 304 -> Triple(
                                null as String?, null as String?,
                                true)
                            r.isSuccessful -> {
                                val teks = r.body?.string()
                                if (teks != null &&
                                    uraiManifestStatis(teks) != null)
                                    Triple(teks,
                                        r.header("ETag"), false)
                                else null
                            }
                            else -> null
                        }
                    }
            }.getOrNull() ?: continue
            if (hasil.third) {
                tidakBerubah304 = true
                manifestBaru = manifestLama
            } else {
                teksManifestBaru = hasil.first
                etagBaru = hasil.second
                manifestBaru = hasil.first?.let {
                    uraiManifestStatis(it) }
            }
            break
        }
        val manifest = manifestBaru
        if (manifest == null) {
            gagalPadaMs = System.currentTimeMillis()
            return@withContext null
        }
        // Anti-turun: manifest lebih tua dari cache tidak
        // menimpa; jalur lama yang memutuskan.
        if (manifest.versi < versiCache) {
            gagalPadaMs = System.currentTimeMillis()
            return@withContext null
        }
        gantiCerminTambahan(ctx, "manifest", manifest.cermin)
        val cermin = semuaCermin(ctx, manifest)
        val berubah = shardBerubahStatis(manifest, hashLokal(ctx))
        // Shard berubah + rails/indeks yang belum ada, paralel
        // terbatas. Rails/indeks gagal tidak fatal, shard gagal
        // fatal untuk ronde ini (manifest lama tetap berlaku).
        val tambahan = (manifest.rails + manifest.indeks)
            .filter { hashStatisBersih(it.hash) !in hashLokal(ctx) }
        var byteDiunduh = 0L
        val semaphore = Semaphore(4)
        val hasilUnduh = coroutineScope {
            (berubah + tambahan).map { artefak ->
                async {
                    semaphore.withPermit {
                        artefak to pastikanArtefak(
                            ctx, artefak, cermin)
                    }
                }
            }.awaitAll()
        }
        for ((artefak, hasil) in hasilUnduh) {
            if (hasil == null) {
                if (artefak in berubah) {
                    gagalPadaMs = System.currentTimeMillis()
                    return@withContext null
                }
            } else byteDiunduh += hasil.second
        }
        val daftar = susunLokal(ctx, manifest)
        if (daftar == null) {
            gagalPadaMs = System.currentTimeMillis()
            return@withContext null
        }
        // Commit manifest + ETag hanya sesudah shard utuh.
        if (teksManifestBaru != null) {
            runCatching {
                val sementara = File(folder(ctx), "manifest.tmp")
                sementara.writeText(teksManifestBaru)
                check(sementara.renameTo(berkasManifest(ctx)))
            }
            prefs(ctx).edit()
                .putString("etagManifest", etagBaru ?: "")
                .apply()
            // Buang artefak di luar manifest kini + sebelumnya
            // (satu versi rollback tetap disimpan).
            val simpan = (manifest.shard + manifest.rails +
                manifest.indeks + manifest.subPopuler +
                (manifestLama?.let {
                    it.shard + it.rails + it.indeks + it.subPopuler
                } ?: emptyList()))
                .map { hashStatisBersih(it.hash) }.toSet()
            File(folder(ctx), "a").listFiles()?.forEach { f ->
                if (f.name.substringBefore('.') !in simpan)
                    runCatching { f.delete() }
            }
        }
        gagalPadaMs = 0
        // Pra-ambil bundle sub populer terbatas, hanya
        // jaringan longgar; gagal diam, jalur sub lama utuh.
        if (manifest.subPopuler.isNotEmpty() &&
            !HematData.kebijakan(ctx).hemat) {
            lingkupLatar.launch {
                for (artefak in manifest.subPopuler.take(12)) {
                    runCatching {
                        pastikanArtefak(ctx, artefak, cermin)
                    }
                }
            }
        }
        HasilStatis(
            daftar = daftar,
            versi = manifest.versi,
            // Hanya 304 yang berarti isi persis sama; versi
            // sama dengan manifest baru tetap diterapkan.
            tidakBerubah = tidakBerubah304,
            shardDiunduh = berubah.size,
            byteDiunduh = byteDiunduh,
        )
    }

    /**
     * Detail lokal dari shard: sinopsis English + info tayang
     * judul itu tanpa server. Null bila judul tidak ada di
     * katalog statis atau shard tidak membawa sinopsis
     * English (pemanggil lanjut Detail API lama).
     */
    fun detailLokal(id: Int): Katalog.DetailJudul? {
        val j = judulPerId[id] ?: return null
        val sinopsis = sinopsisEnglish(j) ?: return null
        return Katalog.DetailJudul(
            sinopsis = sinopsis,
            infoTayang = InfoTayang(
                status = j.status,
                episodeBerikut = j.episodeBerikut,
                episodeBerikutPadaMs = j.episodeBerikutPadaMs,
                episodeTersedia = j.episodeTersedia,
            ),
        )
    }

    private fun entriBundle(
        ctx: Context, id: Int, episode: Int, bahasa: String,
    ): ArtefakStatis? {
        val manifest = manifestTerakhir ?: manifestLokal(ctx)
            ?: return null
        fun normalBahasa(kode: String): String =
            when (kode.lowercase()) {
                "in", "ind" -> "id"; "eng" -> "en"
                else -> kode.lowercase().substringBefore('-')
            }
        return manifest.subPopuler.firstOrNull { a ->
            a.id == id &&
                (a.episode == 0 || a.episode == episode) &&
                (a.bahasa.isBlank() ||
                    normalBahasa(a.bahasa) ==
                        normalBahasa(bahasa))
        }
    }

    /**
     * Teks sub final (VTT) episode ini dari bundle statis,
     * mengunduh artefaknya dari cdn/cadangan bila belum ada.
     * Null bila bundle judul ini tidak diterbitkan: jalur
     * sub progresif/terjemah lama yang bekerja.
     */
    suspend fun subFinalTeks(
        ctx: Context, id: Int, episode: Int, bahasa: String,
    ): String? = withContext(Dispatchers.IO) {
        konteks = ctx.applicationContext
        val artefak = entriBundle(ctx, id, episode, bahasa)
            ?: return@withContext null
        val hasil = pastikanArtefak(
            ctx, artefak, semuaCermin(ctx, manifestTerakhir))
            ?: return@withContext null
        bacaArtefakTeks(hasil.first)?.let {
            uraiBundleSubStatis(it, episode)
        }
    }

    /** Pra-ambil bundle episode berikut selagi episode kini
     *  diputar/disiapkan; hanya artefak, tanpa memutar apa
     *  pun. Gagal diam. */
    suspend fun praAmbilBundle(
        ctx: Context, id: Int, episodeBerikut: Int,
        bahasa: String,
    ) {
        withContext(Dispatchers.IO) {
            try {
                val artefak = entriBundle(
                    ctx, id, episodeBerikut, bahasa)
                    ?: return@withContext
                pastikanArtefak(ctx, artefak,
                    semuaCermin(ctx, manifestTerakhir))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Gagal diam: jalur sub lama tetap bekerja.
            }
        }
    }
}
