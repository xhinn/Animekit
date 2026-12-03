package com.animekit.app.sumber

import com.animekit.app.config.Pintu
import com.animekit.app.config.SumberCfg

/**
 * Pabrik implementasi Sumber dari konfigurasi jauh.
 *
 * API SAJA (perintah pengguna 2026-12-03 "Jangan ada cadangan"):
 * aplikasi HANYA bicara ke animekit-api — katalog, cari, detail, episode,
 * video semuanya lewat ApiKit. TIDAK ADA cadangan ambil langsung dari
 * situs, TIDAK ADA WebView cadangan, TIDAK ADA lapisan repo JSON/Telegram
 * sebagai cadangan di rantai utama. Kelas langsung (KuramanimeSrc,
 * OtakudesuSrc, dst) masih ada di paket ini tapi TIDAK DIPAKAI di sini.
 *
 * Konsekuensi yang disengaja (tahap uji, sama seperti dulu mode
 * "Telegram saja"): bila server.json belum membawa kolom "apiUrl", atau
 * API belum hidup/belum di-deploy, buatSumber mengembalikan null untuk
 * semua sumber — aplikasi tidak menampilkan apa-apa dan tidak bisa
 * memutar apa-apa. Itu memang maunya tahap uji ini. Supaya hidup:
 * deploy animekit-api dulu (lihat LANGKAH-DEPLOY.md di
 * ~/workspace/kerja-animekit/api-sendiri/), lalu tulis
 * "apiUrl": "https://animekit-api.pages.dev" di server.json.
 *
 * Penggabungan judul tetap berlaku: SumberGabungan menggabungkan semua
 * sumber API (satu anime di beberapa situs tampil satu kartu) karena
 * bentuk jawaban API sama dengan kelas langsung.
 */
fun buatSumber(cfg: SumberCfg, pintu: Pintu): Sumber? {
    val api = pintu.apiUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (cfg.id !in setOf(
            "kuramanime", "otakudesu", "samehadaku", "oploverz",
            "nontonanimeid", "anichin", "kopidong", "kazefuri", "animein"
        )
    ) return null
    return ApiSumber(cfg, api)
}

/**
 * Gabungan semua sumber API yang dikonfigurasi — satu anime di beberapa
 * situs tampil satu kartu (lihat SumberGabungan). Null bila tidak ada
 * satu pun sumber API yang bisa dibuat (mis. apiUrl belum diisi).
 */
fun buatSemuaSumber(pintu: Pintu): Sumber? {
    val anak = pintu.sumber.mapNotNull { buatSumber(it, pintu) }
    if (anak.isEmpty()) return null
    return SumberGabungan(anak)
}
