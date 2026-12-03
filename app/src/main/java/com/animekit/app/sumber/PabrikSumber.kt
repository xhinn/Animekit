package com.animekit.app.sumber

import com.animekit.app.config.Pintu
import com.animekit.app.config.SumberCfg

/**
 * Pabrik implementasi Sumber dari konfigurasi jauh.
 *
 * Tiap id di pintu.json dipetakan ke satu kelas di paket ini. Id yang belum
 * punya kelas mengembalikan null — pemanggil memakai sumber dikenal pertama.
 * Alamat situs TIDAK ditulis keras di sini; semuanya datang dari cfg.baseUrl.
 */
fun buatSumber(cfg: SumberCfg, pintu: Pintu): Sumber? = when (cfg.id) {
    "kuramanime" -> KuramanimeSrc(cfg, pintu.aturanKuramanime)
    "otakudesu" -> OtakudesuSrc(cfg)
    "samehadaku" -> SamehadakuSrc(cfg)
    "oploverz" -> OploverzSrc(cfg)
    "nontonanimeid" -> NontonanimeidSrc(cfg)
    "anichin" -> AnichinSrc(cfg)
    "kopidong" -> KopidongSrc(cfg)
    "kazefuri" -> KazefuriSrc(cfg)
    "animein" -> AnimeinSrc(cfg)
    else -> null
}

/**
 * Gabungan semua sumber yang dikonfigurasi — satu anime di beberapa situs
 * tampil satu kartu (lihat SumberGabungan). Null bila tidak ada satu pun
 * sumber yang bisa dibuat.
 */
fun buatSemuaSumber(pintu: Pintu): Sumber? {
    val anak = pintu.sumber.mapNotNull { buatSumber(it, pintu) }
    if (anak.isEmpty()) return null
    return SumberGabungan(anak)
}
