package com.animekit.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Urai katalog ringkas Go (GET {basis}/katalog.ringkas, dokumen v2)
 * menjadi teks katalog format penuh lama
 * {"versi":N,"total":N,"totalEpisode":N,"judul":[{...}]}.
 *
 * Sengaja dikembalikan sebagai teks format penuh, bukan daftar
 * Judul langsung: cache disk katalog.json, dariCache, uraiKatalog,
 * diff baru-masuk, dan anti-turun versi tetap satu jalur lama yang
 * sudah terbukti, tidak ada jalur kedua yang bisa menyimpang.
 *
 * Kontrak v2 (rujukan: internal/ringkas ServerGO):
 * - alias i,j,r,p,b,e,g,f,t,y,k,d,br,m,u,se,bd,gv,w,ph,pc,bc,
 *   pu,bu,s,sd,ci,cr,bt,tp,ce,ks; field tak dikenal diteruskan
 *   hanya yang dikenal aplikasi (sembunyi).
 * - p/b/pc/bc/pu/bu bisa bertoken awalan "\u0001N\u0002sisa"
 *   dengan N 1-based ke daftar "awalan" dokumen.
 * - g/br daftar kode ke kamus genre/baris; f/t kode tunggal ke
 *   kamus format/status. String utuh juga diterima (toleran).
 * - se rentang string "1-64" atau daftar angka apa adanya.
 * - m selisih ms dari dasarMasuk dokumen; masukPada =
 *   dasarMasuk + m. Nilai m yang sudah epoch ms penuh
 *   (>= 1e12) diteruskan apa adanya.
 * - u urutanMasuk mutlak, kecuali dokumen menandai
 *   urutanDelta=true: baris pertama mutlak, berikutnya selisih
 *   yang diakumulasi.
 * - bd bahasa sinopsis; absen = "en" hanya untuk teks
 *   yang tidak jelas Indonesia (server menyembunyikan teks
 *   belum English). bd="id"/"und" tidak ditampilkan
 *   sebagai sinopsis English dan teksnya dibuang.
 * - Field kosong dibuang server, jadi absen = bawaan kosong/0.
 * - Status tayang: t kode kamus status atau string utuh
 *   (enum baru airing/finished/not_yet_released/hiatus/
 *   unknown dan status lama sama-sama diterima, unknown
 *   jadi kosong). Episode berikutnya/tersedia diterima
 *   sebagai field utuh next_episode_at/next_episode/
 *   available_episodes maupun alias ringkas na/ne/av;
 *   absen = tidak terbukti, tidak dikarang.
 *
 * Null bila dokumen bukan v2, baris kosong, atau tidak ada satu
 * pun baris sah: pemanggil jatuh ke basis/katalog cadangan,
 * tidak pernah menampilkan katalog setengah rusak.
 */
object Ringkas {

    fun keTeksPenuh(teksRingkas: String): String? = runCatching {
        val dok = JSONObject(teksRingkas)
        if (dok.optInt("v", 0) != 2) return null
        val baris = dok.optJSONArray("baris") ?: return null
        if (baris.length() == 0) return null
        val awalan = daftarString(dok.optJSONArray("awalan"))
        val kamus = dok.optJSONObject("kamus")
        val kamusGenre = daftarString(kamus?.optJSONArray("genre"))
        val kamusFormat = daftarString(kamus?.optJSONArray("format"))
        val kamusStatus = daftarString(kamus?.optJSONArray("status"))
        val kamusBaris = daftarString(kamus?.optJSONArray("baris"))
        val dasarMasuk = dok.optLong("dasarMasuk", 0L)
        val urutanDelta = dok.optBoolean("urutanDelta", false)

        val judul = JSONArray()
        // Proyeksi hash isi baris yang diterbitkan, untuk
        // verifikasi hashIsi dokumen sebelum teks penuh ini
        // boleh menimpa cache sehat.
        val entriHash = mutableListOf<EntriHashIsi>()
        var urutanKumulatif = 0L
        var totalEpisode = 0
        var berposter = 0
        for (idx in 0 until baris.length()) {
            val o = baris.optJSONObject(idx) ?: continue
            val id = o.optInt("i", 0)
            val nama = o.optString("j")
            if (id <= 0 || nama.isBlank()) continue
            val keluar = JSONObject()
            keluar.put("id", id)
            keluar.put("judul", nama)
            keluar.put("romaji", o.optString("r"))
            val poster = pulihToken(o.optString("p"), awalan)
                .ifBlank { pulihToken(o.optString("pu"), awalan) }
            if (poster.isNotBlank()) berposter++
            keluar.put("poster", poster)
            keluar.put("banner",
                pulihToken(o.optString("b"), awalan)
                    .ifBlank { pulihToken(o.optString("bu"), awalan) })
            keluar.put("posterCadangan", pulihToken(o.optString("pc"), awalan))
            keluar.put("bannerCadangan", pulihToken(o.optString("bc"), awalan))
            keluar.put("skor", o.optDouble("k", 0.0))
            keluar.put("tahun", o.optInt("y", 0))
            val episode = o.optInt("e", 0)
            keluar.put("episode", episode)
            totalEpisode += episode.coerceAtLeast(0)
            keluar.put("genre", JSONArray(kodeDaftar(o.opt("g"), kamusGenre)))
            keluar.put("status", normalisasiStatus(
                kodeTunggal(o.opt("t"), kamusStatus)
                    .ifBlank { o.optString("status") }))
            // Info tayang diteruskan apa adanya ke format
            // penuh; uraiJudul yang menafsirkan nilainya.
            for ((alias, utuh) in listOf(
                    "na" to "next_episode_at",
                    "next_episode_at" to "next_episode_at",
                    "nextEpisodeAt" to "next_episode_at",
                    "ne" to "next_episode",
                    "next_episode" to "next_episode",
                    "nextEpisode" to "next_episode",
                    "av" to "available_episodes",
                    "available_episodes" to "available_episodes",
                    "availableEpisodes" to "available_episodes")) {
                if (o.has(alias) && !o.isNull(alias) &&
                    !keluar.has(utuh)) keluar.put(utuh, o.opt(alias))
            }
            keluar.put("format", kodeTunggal(o.opt("f"), kamusFormat))
            // sd (sinopsisDasar) menang atas s (sinopsis); bd
            // absen hanya berarti English bila teksnya tidak
            // jelas Indonesia (server menyembunyikan teks
            // belum English berpenanda id/und; katalog lama
            // tanpa penanda berisi Indonesia disaring di
            // sini supaya cache disk yang tertulis bersih).
            val (sinopsisBersih, bahasaBersih) = saringSinopsisDasar(
                o.optString("sd").ifBlank { o.optString("s") },
                normalisasiBahasaDasar(o.optString("bd").ifBlank { "en" }))
            keluar.put("sinopsisDasar", sinopsisBersih)
            keluar.put("bahasaDasar", bahasaBersih)
            keluar.put("baris", JSONArray(kodeDaftar(o.opt("br"), kamusBaris)))
            keluar.put("subEpisode", JSONArray(subEpisode(o.opt("se"))))
            keluar.put("durasi", o.optInt("d", 0))
            // Pengecualian per judul: kosong dibuang server,
            // absen di sini jadi bawaan kosong/0 format penuh.
            keluar.put("cadanganId", o.optInt("ci", 0))
            keluar.put("cadanganRute", o.optString("cr"))
            keluar.put("bersihTambahan", JSONArray(daftarString(o.optJSONArray("bt"))))
            keluar.put("tolakPenyedia", JSONArray(daftarString(o.optJSONArray("tp"))))
            keluar.put("cadanganEpisode", JSONArray(daftarInt(o.optJSONArray("ce"))))
            keluar.put("kompiSlug", o.optString("ks"))
            keluar.put("sembunyi", o.optBoolean("sembunyi", false))
            keluar.put("gambarVersi", o.optInt("gv", 0))
            keluar.put("warna", o.optString("w"))
            keluar.put("placeholder", o.optString("ph"))
            if (o.has("u")) {
                val u = o.optLong("u", 0L)
                urutanKumulatif = when {
                    !urutanDelta -> u
                    idx == 0 -> u
                    else -> urutanKumulatif + u
                }
                keluar.put("urutanMasuk", urutanKumulatif)
            }
            if (o.has("m")) {
                val m = o.optLong("m", 0L)
                keluar.put("masukPada",
                    if (dasarMasuk > 0 && m in 0 until 1_000_000_000_000L)
                        dasarMasuk + m else m)
            }
            judul.put(keluar)
            entriHash += EntriHashIsi(id, episode, nama, poster)
        }
        // Tanpa satu pun poster dokumen ini bukan katalog
        // tampil; pemanggil jatuh ke basis/katalog cadangan.
        if (judul.length() == 0 || berposter == 0) return null
        // hashIsi sah wajib cocok dengan baris yang diterbitkan
        // (termasuk baris yang nanti disaring uraiKatalog:
        // server menghitung seluruh baris tampil). Baris rusak
        // yang dilewati di atas membuat hitungan tidak cocok
        // dan dokumen ditolak utuh, bukan setengah. Absen/
        // bentuk tak dikenal = server lama, tidak diverifikasi.
        val hashIsi = hashIsiDariDokumen(dok.optString("hashIsi"))
        if (hashIsi.isNotEmpty() && hashIsiEntri(entriHash) != hashIsi)
            return null
        JSONObject()
            .put("versi", dok.optInt("versi", 0))
            .put("total", judul.length())
            .put("totalEpisode",
                dok.optInt("totalEpisode", 0).takeIf { it > 0 } ?: totalEpisode)
            .put("judul", judul)
            .toString()
    }.getOrNull()

    /** Token awalan 1-based; token rusak = kosong supaya baris
     *  gugur di saringan poster uraiKatalog, bukan URL karangan. */
    internal fun pulihToken(nilai: String, awalan: List<String>): String {
        if (nilai.isEmpty() || nilai[0] != '\u0001') return nilai
        val akhir = nilai.indexOf('\u0002')
        if (akhir < 0) return ""
        val nomor = nilai.substring(1, akhir).toIntOrNull() ?: return ""
        if (nomor < 1 || nomor > awalan.size) return ""
        return awalan[nomor - 1] + nilai.substring(akhir + 1)
    }

    private fun daftarString(arr: JSONArray?): List<String> =
        if (arr == null) emptyList()
        else List(arr.length()) { arr.optString(it) }

    private fun daftarInt(arr: JSONArray?): List<Int> =
        if (arr == null) emptyList()
        else List(arr.length()) { arr.optInt(it) }

    /** Kode kamus tunggal atau string utuh; kode di luar kamus
     *  jadi kosong, bukan teks karangan. */
    private fun kodeTunggal(nilai: Any?, kamus: List<String>): String =
        when (nilai) {
            is String -> nilai
            is Number -> kamus.getOrNull(nilai.toInt()) ?: ""
            else -> ""
        }

    private fun kodeDaftar(nilai: Any?, kamus: List<String>): List<String> =
        when (nilai) {
            is JSONArray -> List(nilai.length()) { i ->
                kodeTunggal(nilai.opt(i), kamus)
            }.filter { it.isNotBlank() }
            is String -> listOf(nilai).filter { it.isNotBlank() }
            is Number -> listOfNotNull(kamus.getOrNull(nilai.toInt()))
            else -> emptyList()
        }

    /** se: rentang "awal-akhir", daftar angka, atau angka tunggal. */
    internal fun subEpisode(nilai: Any?): List<Int> = when (nilai) {
        is JSONArray -> daftarInt(nilai).filter { it > 0 }
        is Number -> listOf(nilai.toInt()).filter { it > 0 }
        is String -> {
            val bagian = nilai.trim().split("-")
            val awal = bagian.getOrNull(0)?.trim()?.toIntOrNull()
            val akhir = bagian.getOrNull(1)?.trim()?.toIntOrNull()
            when {
                bagian.size == 2 && awal != null && akhir != null &&
                    awal > 0 && akhir >= awal && akhir - awal <= 100_000 ->
                    (awal..akhir).toList()
                bagian.size == 1 && awal != null && awal > 0 -> listOf(awal)
                else -> emptyList()
            }
        }
        else -> emptyList()
    }
}
