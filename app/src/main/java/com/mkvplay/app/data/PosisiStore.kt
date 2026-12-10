package com.mkvplay.app.data

import android.content.Context

/**
 * Menyimpan posisi tonton terakhir per episode (detik) di
 * SharedPreferences, supaya penonton bisa melanjutkan dari tempat terakhir.
 * Kunci bebas dari pemanggil (mis. "tg|<idPesan>").
 */
class PosisiStore(context: Context) {

    private val prefs = context.getSharedPreferences("posisi_tonton", Context.MODE_PRIVATE)

    /** Posisi tersimpan dalam detik; 0 bila belum ada. */
    fun ambil(kunci: String): Double =
        prefs.getFloat("pos|$kunci", 0f).toDouble()

    fun simpan(kunci: String, detik: Double) {
        prefs.edit().putFloat("pos|$kunci", detik.toFloat()).apply()
    }

    fun hapus(kunci: String) {
        prefs.edit().remove("pos|$kunci").apply()
    }
}
