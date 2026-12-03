package com.animekit.app.sumber

import org.json.JSONObject
import java.time.Instant

/**
 * Pembaca catatan repo — berkas JSON di repo yang memuat tautan episode.
 *
 * Kenapa repo, bukan Telegram: Telegram sengaja tidak mengirimkan pesan bot
 * itu sendiri lewat getUpdates (terverifikasi langsung 2026-12-03: dua pesan
 * manual terkirim ok:true tapi tidak pernah muncul di getUpdates, sementara
 * pesan manusia muncul) — jadi tautan yang ditulis workflow/bot ke channel
 * TIDAK PERNAH terlihat aplikasi. Berkas repo ini yang dibaca aplikasi;
 * Telegram tinggal jadi pengumuman buat manusia + cadangan pesan manusia
 * (lewat lapisan TelegramCatatan).
 *
 * Format berkas (telegram/daftar-terisi.json):
 *   {"diperbarui": "<ISO>", "episode": {"<URL episode>":
 *     {"servers": [{label, server, url, header?}]}}}
 *
 * Segar: kolom "diperbarui" di bawah 7 hari. Tautan berkas langsung tidak
 * cepat basi seperti aliran server video — karena itu batasnya lebih longgar
 * dari 2 jam di lapisan Telegram. Bila kolom waktu kosong/tidak bisa dibaca,
 * anggap segar bila servers ada. Semua kegagalan (HTTP galat, JSON rusak,
 * basi, episode tidak ada) = daftar kosong — pemanggil lanjut ke lapisan
 * berikutnya tanpa pesan galat.
 */
object CatatanRepo {

    /** Alamat berkas catatan di repo (raw GitHub, tanpa login). */
    const val ALAMAT_CATATAN =
        "https://raw.githubusercontent.com/xhinn/Animekit/main/telegram/daftar-terisi.json"

    /** Catatan repo dianggap segar di bawah umur ini (7 hari). */
    private const val UMUR_CATATAN_SEGAR_DETIK = 7L * 24 * 3600

    /** Baca tautan episode dari berkas catatan repo. Tidak pernah throw. */
    suspend fun ambil(alamatEpisode: String): List<VideoSumber> {
        return try {
            val teks = HttpKlien.ambilTeks(ALAMAT_CATATAN)
            cariDariTeks(teks, alamatEpisode.trim())
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Cari tautan episode di dalam isi berkas catatan (fungsi murni — bisa
     * diuji tanpa jaringan). Daftar kosong bila berkas basi, episode tidak
     * ada di berkas, atau servers rusak.
     */
    internal fun cariDariTeks(teks: String, alamatEpisode: String): List<VideoSumber> {
        val json = try {
            JSONObject(teks)
        } catch (e: Exception) {
            return emptyList()
        }
        if (!pesanSegar(json)) return emptyList()
        val peta = json.optJSONObject("episode") ?: return emptyList()
        val entri = peta.optJSONObject(alamatEpisode) ?: return emptyList()
        val arrServer = entri.optJSONArray("servers") ?: return emptyList()
        // Pakai ulang uraian server Telegram (label, header, urut kualitas);
        // nama server diganti "Repo" supaya pemilih di pemutar jujur asalnya.
        return TelegramCatatan.serverDariJson(arrServer).map { it.copy(server = "Repo") }
    }

    /** Segar bila kolom waktu ("diperbarui" / "diambil") kosong/tidak bisa dibaca, atau umurnya < 7 hari. */
    internal fun pesanSegar(json: JSONObject): Boolean {
        val diperbarui = json.optString("diperbarui").trim()
            .ifBlank { json.optString("diambil").trim() }
        if (diperbarui.isBlank()) return true
        val saat = TelegramCatatan.parseWaktuIso(diperbarui) ?: return true
        val umurDetik = Instant.now().epochSecond - saat
        return umurDetik < UMUR_CATATAN_SEGAR_DETIK
    }
}
