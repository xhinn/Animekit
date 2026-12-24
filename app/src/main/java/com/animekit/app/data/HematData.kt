package com.animekit.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager

/**
 * Kebijakan hemat data/baterai mengikuti jaringan nyata:
 * jaringan terukur (metered), Data Saver membatasi latar,
 * mode hemat baterai, atau seluler lemah (tautan turun
 * <= 1,5 Mbps menurut sistem) = hemat. Wi-Fi/ethernet tidak
 * terukur = longgar. Kebijakan hanya mengatur pra-ambil dan
 * ukuran poster pra-ambil/decode kartu; pilihan kualitas
 * manual penonton dan kualitas Otomatis adaptif pemutar
 * tidak diubah kebijakan ini.
 */
data class KebijakanJaringan(
    val hemat: Boolean,
    val wifi: Boolean,
    /** Poster pra-ambil yang boleh diambil di muka. */
    val maksPraPoster: Int,
    val lebarPraPoster: Int,
    val tinggiPraPoster: Int,
    /** Banner unggulan pra-ambil di muka. */
    val maksPraBanner: Int,
    val ukuranPraBanner: Int,
    /** Pra-ambil calon video di Beranda (lanjut + unggulan). */
    val maksPraVideo: Int,
    /** Episode berikut boleh disiapkan di Detail. */
    val praEpisodeBerikut: Boolean,
    /** Faktor ukuran decode poster kartu (1 = tepat ukuran kartu). */
    val faktorPoster: Float,
)

fun kebijakanJaringan(
    wifi: Boolean, terukur: Boolean, dataSaver: Boolean,
    hematBaterai: Boolean, turunKbps: Int,
): KebijakanJaringan {
    val selulerLemah = !wifi && turunKbps in 1..1_500
    val hemat = terukur || dataSaver || hematBaterai || selulerLemah
    return if (hemat) KebijakanJaringan(
        hemat = true, wifi = wifi,
        maksPraPoster = 8, lebarPraPoster = 248, tinggiPraPoster = 352,
        maksPraBanner = 3, ukuranPraBanner = 720,
        maksPraVideo = 1, praEpisodeBerikut = false,
        faktorPoster = 0.66f,
    ) else KebijakanJaringan(
        hemat = false, wifi = wifi,
        maksPraPoster = 24, lebarPraPoster = 372, tinggiPraPoster = 528,
        maksPraBanner = 10, ukuranPraBanner = 1080,
        maksPraVideo = 5, praEpisodeBerikut = true,
        faktorPoster = 1f,
    )
}

object HematData {
    // Dibaca banyak kartu poster: cache 30 dtk supaya gulir
    // tidak memanggil layanan sistem per kartu. Jaringan yang
    // berubah terbaca paling lambat 30 dtk kemudian, cukup
    // untuk kebijakan pra-ambil (bukan keputusan putar).
    @Volatile private var cache: KebijakanJaringan? = null
    @Volatile private var cachePadaMs: Long = 0L

    fun kebijakan(ctx: Context): KebijakanJaringan {
        val sekarang = System.currentTimeMillis()
        cache?.takeIf { sekarang - cachePadaMs < 30_000L }?.let { return it }
        val hasil = runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            val wifi = caps != null && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            val terukur = caps != null &&
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            val dataSaver = cm != null &&
                cm.restrictBackgroundStatus ==
                ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
            val hematBaterai = ctx.getSystemService(PowerManager::class.java)
                ?.isPowerSaveMode == true
            kebijakanJaringan(
                wifi = wifi, terukur = terukur, dataSaver = dataSaver,
                hematBaterai = hematBaterai,
                turunKbps = caps?.linkDownstreamBandwidthKbps ?: 0)
        }.getOrDefault(kebijakanJaringan(
            wifi = false, terukur = false, dataSaver = false,
            hematBaterai = false, turunKbps = 0))
        cache = hasil; cachePadaMs = sekarang
        return hasil
    }
}
