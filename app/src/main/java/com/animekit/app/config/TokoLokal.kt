package com.animekit.app.config

import android.content.Context
import android.content.SharedPreferences
import com.animekit.app.sumber.Episode
import com.animekit.app.sumber.Judul
import org.json.JSONArray
import org.json.JSONObject

/** Satu catatan riwayat tontonan. */
data class CatatanRiwayat(
    val judul: Judul,
    val episode: Episode,
    val kapan: Long
)

/**
 * Penyimpanan lokal sederhana (SharedPreferences): salinan konfigurasi sehat,
 * favorit, posisi putar terakhir, dan riwayat tontonan.
 */
class TokoLokal(konteks: Context) {

    private val prefs: SharedPreferences =
        konteks.getSharedPreferences("animekit", Context.MODE_PRIVATE)

    // --- Salinan konfigurasi sehat terakhir ---------------------------------

    fun simpanKonfigurasi(teks: String) {
        prefs.edit().putString(KUNCI_KONFIG, teks).apply()
    }

    fun bacaKonfigurasi(): String? = prefs.getString(KUNCI_KONFIG, null)

    // --- Sumber terpilih -----------------------------------------------------

    fun simpanSumber(id: String) {
        prefs.edit().putString(KUNCI_SUMBER, id).apply()
    }

    fun bacaSumber(): String? = prefs.getString(KUNCI_SUMBER, null)

    // --- Favorit -------------------------------------------------------------

    fun daftarFavorit(): List<Judul> {
        val mentah = prefs.getString(KUNCI_FAVORIT, null) ?: return emptyList()
        return try {
            val arr = JSONArray(mentah)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { judulDariJson(it) }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun adalahFavorit(id: String): Boolean = daftarFavorit().any { it.id == id }

    /** Tambah bila belum ada, buang bila sudah ada. Mengembalikan keadaan baru. */
    fun alihFavorit(judul: Judul): Boolean {
        val kini = daftarFavorit().toMutableList()
        val sudah = kini.any { it.id == judul.id }
        if (sudah) {
            kini.removeAll { it.id == judul.id }
        } else {
            kini.add(0, judul)
        }
        val arr = JSONArray()
        kini.forEach { arr.put(judulKeJson(it)) }
        prefs.edit().putString(KUNCI_FAVORIT, arr.toString()).apply()
        return !sudah
    }

    // --- Posisi putar ----------------------------------------------------------

    fun simpanPosisi(alamatEpisode: String, posisiMs: Long) {
        prefs.edit().putLong(KUNCI_POSISI + alamatEpisode, posisiMs).apply()
    }

    fun bacaPosisi(alamatEpisode: String): Long =
        prefs.getLong(KUNCI_POSISI + alamatEpisode, 0L)

    // --- Riwayat -----------------------------------------------------------------

    fun catatRiwayat(judul: Judul, episode: Episode) {
        val kini = daftarRiwayat().toMutableList()
        kini.removeAll { it.episode.alamat == episode.alamat }
        kini.add(0, CatatanRiwayat(judul, episode, System.currentTimeMillis()))
        val arr = JSONArray()
        kini.take(MAKS_RIWAYAT).forEach { c ->
            val o = JSONObject()
            o.put("judul", judulKeJson(c.judul))
            val e = JSONObject()
            e.put("nomor", c.episode.nomor ?: -1)
            e.put("judul", c.episode.judul)
            e.put("alamat", c.episode.alamat)
            o.put("episode", e)
            o.put("kapan", c.kapan)
            arr.put(o)
        }
        prefs.edit().putString(KUNCI_RIWAYAT, arr.toString()).apply()
    }

    fun daftarRiwayat(): List<CatatanRiwayat> {
        val mentah = prefs.getString(KUNCI_RIWAYAT, null) ?: return emptyList()
        return try {
            val arr = JSONArray(mentah)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val j = o.optJSONObject("judul")?.let { judulDariJson(it) } ?: return@mapNotNull null
                val eo = o.optJSONObject("episode") ?: return@mapNotNull null
                val nomorMentah = eo.optInt("nomor", -1)
                CatatanRiwayat(
                    judul = j,
                    episode = Episode(
                        nomor = if (nomorMentah < 0) null else nomorMentah,
                        judul = eo.optString("judul"),
                        alamat = eo.optString("alamat")
                    ),
                    kapan = o.optLong("kapan", 0L)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // --- Pembantu JSON -----------------------------------------------------------

    private fun judulKeJson(j: Judul): JSONObject {
        val o = JSONObject()
        o.put("id", j.id)
        o.put("judul", j.judul)
        o.put("poster", j.poster ?: JSONObject.NULL)
        o.put("alamat", j.alamat)
        o.put("info", j.info ?: JSONObject.NULL)
        return o
    }

    private fun judulDariJson(o: JSONObject): Judul = Judul(
        id = o.optString("id"),
        judul = o.optString("judul"),
        poster = if (o.isNull("poster")) null else o.optString("poster").ifBlank { null },
        alamat = o.optString("alamat"),
        info = if (o.isNull("info")) null else o.optString("info").ifBlank { null }
    )

    companion object {
        private const val KUNCI_KONFIG = "konfigurasi_sehat"
        private const val KUNCI_SUMBER = "sumber_terpilih"
        private const val KUNCI_FAVORIT = "favorit"
        private const val KUNCI_RIWAYAT = "riwayat"
        private const val KUNCI_POSISI = "posisi:"
        private const val MAKS_RIWAYAT = 20
    }
}
