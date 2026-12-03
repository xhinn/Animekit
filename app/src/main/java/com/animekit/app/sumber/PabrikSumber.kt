package com.animekit.app.sumber

import com.animekit.app.config.Pintu
import com.animekit.app.config.SumberCfg

/**
 * Pabrik implementasi Sumber dari konfigurasi jauh.
 *
 * Rombak 2026-12-03: SATU sumber — ZokoAnime (HiAnime) — lewat API saja
 * (animekit-api). Tidak ada lagi ambil langsung dari HP, tidak ada kelas
 * sumber per-situs: tiap entri di server.json menjadi ApiSumber generik
 * yang bicara ke /api/katalog, /api/cari, /api/detail, /api/episode.
 * Video + subtitle Indonesia diselesaikan /api/putar (master ditulis
 * ulang dengan trek subtitle — penyedia bila ada, cache terjemahan
 * pabrik bila tidak).
 *
 * Bila server.json belum membawa kolom "apiUrl", tidak ada sumber yang
 * bisa dibuat — aplikasi kosong sampai apiUrl ditulis.
 *
 * Penggabungan judul tetap berlaku: SumberGabungan menggabungkan semua
 * sumber (satu anime di beberapa situs tampil satu kartu).
 */
fun buatSumber(cfg: SumberCfg, pintu: Pintu): Sumber? {
    val api = pintu.apiUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return ApiSumber(cfg, api)
}

/**
 * Gabungan semua sumber yang dikonfigurasi — satu anime di beberapa
 * situs tampil satu kartu (lihat SumberGabungan). Null bila tidak ada
 * satu pun sumber yang bisa dibuat (mis. apiUrl belum diisi).
 */
fun buatSemuaSumber(pintu: Pintu): Sumber? {
    val anak = pintu.sumber.mapNotNull { buatSumber(it, pintu) }
    if (anak.isEmpty()) return null
    return SumberGabungan(anak)
}
