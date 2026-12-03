package com.animekit.app.sumber

import com.animekit.app.config.SumberCfg

/**
 * Sumber lewat animekit-api — satu sumber yang sama, tapi diambil
 * lewat API sendiri, bukan langsung dari situsnya.
 *
 * Bentuk jawaban API SAMA PERSIS dengan bentuk kelas langsung (id judul
 * "zokoanime:<kitsuId>", alamat episode "zokoanime:<kitsuId>:<malId>:<ep>")
 * — jadi kartu API dari beberapa sumber bergabung jadi satu oleh
 * SumberGabungan, dan episode dari API diselesaikan videonya lewat
 * /api/episode di sini.
 *
 * baseUrl tetap alamat situs aslinya (bukan alamat API) supaya
 * pencocokan pemilik alamat di SumberGabungan tetap jalan.
 * id sumber ini "api:<id>" supaya tidak tertukar dengan kelas langsung.
 */
class ApiSumber(
    private val cfg: SumberCfg,
    private val apiUrl: String
) : Sumber {

    override val id: String = "api:${cfg.id}"
    override val nama: String = "${cfg.nama} (API)"
    override val baseUrl: String = cfg.baseUrl

    override suspend fun beranda(): List<Judul> =
        ApiKit.katalog(apiUrl, cfg.id)

    override suspend fun cari(kata: String): List<Judul> =
        ApiKit.cari(apiUrl, cfg.id, kata)

    override suspend fun detail(judul: Judul): JudulDetail =
        ApiKit.detail(apiUrl, cfg.id, judul.alamat)
            ?: throw IllegalStateException("Detail tidak bisa diambil dari API untuk ${judul.alamat}.")

    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val hasil = ApiKit.video(apiUrl, cfg.id, episode.alamat)
        if (hasil.isNotEmpty()) return hasil
        throw IllegalStateException("Tidak ada aliran dari API untuk ${episode.alamat}.")
    }
}
