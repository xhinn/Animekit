package com.animekit.app.data

/**
 * Cache playlist HLS di memori, berumur singkat dan sekali pakai.
 * Pra-ambil menyimpan master + playlist varian; pemutar mengambilnya
 * lewat PlaylistLangsung tanpa permintaan jaringan. Segmen TIDAK
 * pernah disimpan di sini (segmen setengah jadi pernah meracuni
 * pemutaran). Sekali pakai: percobaan ulang/ganti jalur selalu ke
 * jaringan, jadi playlist basi tidak bisa terpakai berulang.
 */
object CachePlaylist {
    private class Isi(val waktu: Long, val teks: String)

    // 90 dtk: penonton membaca Detail lebih lama dari 45 dtk lama
    // membuat playlist pra-ambil basi dan diunduh ulang saat
    // Putar. Playlist VOD tetap; sekali pakai tetap berlaku.
    private const val UMUR_MS = 90_000L
    private const val MAKS = 16

    private val peta = object : LinkedHashMap<String, Isi>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Isi>?) =
            size > MAKS
    }

    fun simpan(url: String, teks: String) {
        if (!teks.startsWith("#EXTM3U")) return
        // Master (tanpa ENDLIST) atau playlist VOD lengkap saja;
        // playlist live berubah terus.
        if (!teks.contains("#EXT-X-STREAM-INF") && !teks.contains("#EXT-X-ENDLIST")) return
        synchronized(peta) { peta[url] = Isi(System.currentTimeMillis(), teks) }
    }

    /** Ambil dan hapus; null bila tidak ada atau sudah basi. */
    fun ambil(url: String): String? = synchronized(peta) {
        val isi = peta.remove(url) ?: return null
        if (System.currentTimeMillis() - isi.waktu > UMUR_MS) null else isi.teks
    }
}
