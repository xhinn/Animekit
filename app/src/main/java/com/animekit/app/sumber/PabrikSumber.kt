package com.animekit.app.sumber

import com.animekit.app.config.Pintu
import com.animekit.app.config.SumberCfg

/**
 * Pabrik implementasi Sumber dari konfigurasi jauh.
 *
 * API untuk 8 sumber, LANGSUNG dari HP untuk Kuramanime (perintah
 * pengguna 2026-12-03 "Ya, izinkan HP ambil Kuramanime langsung"):
 * API diblokir Cloudflare situs Kuramanime (403 "Just a moment..."),
 * begitu juga semua proxy gratis yang dicoba — hanya internet HP yang
 * lolos. Jadi Kuramanime diambil langsung di HP lewat KuramanimeSrc
 * (alur sama persis dengan API: daftar, episode, lalu video KuramaDrive),
 * 8 sumber lain tetap lewat ApiKit. TIDAK ADA WebView cadangan, TIDAK
 * ADA lapisan repo JSON/Telegram sebagai cadangan di rantai utama.
 *
 * Konsekuensi yang disengaja: bila server.json belum membawa kolom
 * "apiUrl", 8 sumber API mengembalikan null — tapi Kuramanime tetap
 * jalan langsung dari HP. Supaya 8 sumber lain hidup: deploy
 * animekit-api dulu, lalu tulis "apiUrl" di server.json.
 *
 * Penggabungan judul tetap berlaku: SumberGabungan menggabungkan semua
 * sumber (satu anime di beberapa situs tampil satu kartu) karena bentuk
 * jawaban API sama dengan kelas langsung (id "kuramanime:<jalur>").
 */
fun buatSumber(cfg: SumberCfg, pintu: Pintu): Sumber? {
    if (cfg.id !in setOf(
            "kuramanime", "otakudesu", "samehadaku", "oploverz",
            "nontonanimeid", "anichin", "kopidong", "kazefuri", "animein"
        )
    ) return null
    // Kuramanime langsung dari HP: API diblokir situsnya.
    if (cfg.id == "kuramanime") return KuramanimeSrc(cfg, pintu.aturanKuramanime)
    val api = pintu.apiUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return ApiSumber(cfg, api)
}

/**
 * Gabungan semua sumber yang dikonfigurasi — satu anime di beberapa
 * situs tampil satu kartu (lihat SumberGabungan). Null bila tidak ada
 * satu pun sumber yang bisa dibuat (mis. apiUrl belum diisi dan
 * Kuramanime tidak ada di konfigurasi).
 */
fun buatSemuaSumber(pintu: Pintu): Sumber? {
    val anak = pintu.sumber.mapNotNull { buatSumber(it, pintu) }
    if (anak.isEmpty()) return null
    return SumberGabungan(anak)
}
