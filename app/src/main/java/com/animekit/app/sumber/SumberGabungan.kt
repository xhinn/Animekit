package com.animekit.app.sumber

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Collections

/**
 * Sumber gabungan: menggabungkan SEMUA sumber yang dikonfigurasi menjadi
 * satu daftar tanpa duplikat judul.
 *
 * PILIHAN DESAIN (supaya tidak ada episode yang hilang):
 * - Kartu gabungan = satu anime di semua situs tampil SATU kartu. Urutan
 *   varian = prioritas konfigurasi (kuramanime dulu, lalu yang lain).
 * - Episode digabung dari SEMUA sumber asalnya: satu nomor episode = satu
 *   baris, varian prioritas tertinggi yang menang. Jadi episode yang hanya
 *   ada di sumber cadangan tetap tampil, bukan hilang.
 * - Bila detail sumber prioritas kosong/gagal, episode sumber lain tetap
 *   tampil (cadangan otomatis — tidak perlu pemilih sumber di layar detail).
 * - Video diselesaikan lewat sumber PEMILIK episode itu (dicatat saat
 *   detail diambil). Episode Kuramanime tetap lewat rantai lengkapnya
 *   (catatan repo -> Telegram -> buku catatan -> dapur -> ambil langsung),
 *   termasuk gerbang mode uji; sumber lain lewat selesaikanVideo-nya sendiri.
 * - Bila pemilik gagal (kosong/melempar), sumber LAIN yang membawa episode
 *   yang sama dicoba — masing-masing dengan alamat aslinya (dicatat saat
 *   detail diambil) — baru gagal sesudah semua dicoba. Dulu pemilik yang
 *   gagal langsung mengakhiri (tanpa mencoba sumber lain).
 * - Tahun/musim berbeda = kartu berbeda (lihat PenggabungJudul.kt).
 *
 * Keadaan dalam ingatan (peta kartu + peta episode) hilang bila aplikasi
 * ditutup; detail() punya cadangan: pemilik alamat dicari dari awalan
 * baseUrl, lalu judul yang sama dicari di sumber lain. Jadi favorit lama
 * tetap bisa dibuka sesudah restart, dengan episode dari semua sumber.
 */
class SumberGabungan(
    private val anak: List<Sumber>
) : Sumber {

    override val id: String = "semua"
    override val nama: String = "Semua Sumber"
    override val baseUrl: String = anak.firstOrNull()?.baseUrl.orEmpty()

    /** kelompok ("dasar|musim|bagian") -> kartu gabungan (diisi beranda()/cari()). */
    private val petaKartu: MutableMap<String, List<JudulGabungan>> =
        Collections.synchronizedMap(mutableMapOf())

    /** alamat episode -> sumber pemiliknya (diisi detail()). */
    private val petaEpisode: MutableMap<String, Sumber> =
        Collections.synchronizedMap(mutableMapOf())

    /**
     * alamat episode pemenang -> varian-varian episode itu (sumber +
     * episode aslinya), urut prioritas (diisi detail()). Dipakai
     * selesaikanVideo() untuk mencoba sumber lain bila pemilik gagal.
     */
    private val petaVarianEpisode: MutableMap<String, List<Pair<Sumber, Episode>>> =
        Collections.synchronizedMap(mutableMapOf())

    // ---------------------------------------------------------------- Beranda

    override suspend fun beranda(): List<Judul> {
        val semua = coroutineScope {
            anak.map { sumber ->
                async { runCatching { sumber.beranda() }.getOrElse { emptyList() } }
            }.awaitAll()
        }
        return gabungDanCatat(semua)
    }

    // ------------------------------------------------------------------- Cari

    override suspend fun cari(kata: String): List<Judul> {
        val semua = coroutineScope {
            anak.map { sumber ->
                async { runCatching { sumber.cari(kata) }.getOrElse { emptyList() } }
            }.awaitAll()
        }
        return gabungDanCatat(semua)
    }

    /** Gabung daftar tiap sumber jadi kartu-kartu; catat kartunya untuk detail() nanti. */
    private fun gabungDanCatat(daftarPerSumber: List<List<Judul>>): List<Judul> {
        val masukan = mutableListOf<VarianJudul>()
        for ((i, daftar) in daftarPerSumber.withIndex()) {
            val sumber = anak[i]
            for (judul in daftar) masukan.add(VarianJudul(sumber, judul))
        }
        val gabungan = gabungJudul(masukan)
        val perKelompok = LinkedHashMap<String, MutableList<JudulGabungan>>()
        for (g in gabungan) {
            val kelompok = kelompokDariId(g.judul.id) ?: continue
            perKelompok.getOrPut(kelompok) { mutableListOf() }.add(g)
        }
        petaKartu.putAll(perKelompok)
        return gabungan.map { it.judul }
    }

    // ----------------------------------------------------------------- Detail

    override suspend fun detail(judul: Judul): JudulDetail {
        val kandidat = calonVarian(judul)
        val hasilPerSumber = coroutineScope {
            kandidat.map { (sumber, varian) ->
                async { runCatching { sumber to sumber.detail(varian) }.getOrNull() }
            }.awaitAll().filterNotNull()
        }
        if (hasilPerSumber.isEmpty()) {
            throw IllegalStateException("Detail judul tidak bisa diambil dari sumber mana pun.")
        }
        // Kumpulkan varian per episode dulu: satu nomor = satu baris,
        // varian urut prioritas (urutan hasilPerSumber). Pemenang = varian
        // pertama; semua varian dicatat supaya video bisa mencoba sumber
        // lain bila pemilik gagal.
        val varianPerEpisode = LinkedHashMap<String, MutableList<Pair<Sumber, Episode>>>()
        for ((sumber, hasil) in hasilPerSumber) {
            for (ep in hasil.episode) {
                val kunciEp = if (ep.nomor != null) "nomor:${ep.nomor}" else "alamat:${ep.alamat}"
                varianPerEpisode.getOrPut(kunciEp) { mutableListOf() }.add(sumber to ep)
            }
        }
        val episodeGabung = ArrayList<Episode>()
        for ((_, daftar) in varianPerEpisode) {
            val (sumberMenang, epMenang) = daftar.first()
            episodeGabung.add(epMenang)
            petaEpisode[epMenang.alamat] = sumberMenang
            petaVarianEpisode[epMenang.alamat] = daftar.toList()
        }
        val episode = episodeGabung.sortedWith(
            compareBy<Episode> { it.nomor == null }.thenBy { it.nomor ?: Int.MAX_VALUE }
        )
        val sinopsis = hasilPerSumber.firstNotNullOfOrNull {
            it.second.sinopsis?.ifBlank { null }
        }
        val poster = hasilPerSumber.firstNotNullOfOrNull { it.second.judul.poster }
            ?: judul.poster
        val info = hasilPerSumber.firstNotNullOfOrNull { it.second.judul.info }
            ?: judul.info
        return JudulDetail(
            judul = judul.copy(poster = poster, info = info),
            sinopsis = sinopsis,
            episode = episode
        )
    }

    /**
     * Calon varian untuk satu judul, urut prioritas:
     * 1) kartu gabungan yang pernah dicatat beranda()/cari() (cocok kelompok
     *    + tahun bila tertulis di ID kartu);
     * 2) bila tidak dikenal (mis. favorit lama sesudah restart): pemilik
     *    alamatnya dulu (awalan baseUrl terpanjang), lalu judul yang sama
     *    dicari di sumber lain — supaya episode dari semua sumber tetap
     *    bisa dibuka walau kartunya tidak dicatat.
     */
    private suspend fun calonVarian(judul: Judul): List<VarianJudul> {
        val kelompok = kelompokDariId(judul.id)
        if (kelompok != null) {
            val kartu = petaKartu[kelompok].orEmpty()
            val tahun = tahunDariId(judul.id)
            val dipilih = if (tahun != null) {
                kartu.firstOrNull { it.tahun == tahun }
            } else {
                kartu.firstOrNull()
            }
            val varian = dipilih?.varian
            if (!varian.isNullOrEmpty()) return varian
            // Kartu dikenal tapi variannya hilang (mis. sesudah restart)
            // — jatuh ke pencocokan alamat + pencarian di bawah.
        }
        val pemilik = anak.filter { judul.alamat.startsWith(it.baseUrl) }
            .maxByOrNull { it.baseUrl.length }
        val utama = pemilik?.let { listOf(VarianJudul(it, judul)) }.orEmpty()
        val lain = anak.filter { it != pemilik }
        if (lain.isEmpty()) return utama
        // Cari judul yang sama di sumber lain (serentak; satu gagal tidak
        // menggagalkan yang lain). Hanya varian yang sekelompok dengan
        // judul yang diminta yang dipakai.
        val hasilCari = coroutineScope {
            lain.map { sumber ->
                async { runCatching { sumber to sumber.cari(judul.judul) }.getOrNull() }
            }.awaitAll().filterNotNull()
        }
        val semua = utama + hasilCari.flatMap { (sumber, daftar) ->
            daftar.map { VarianJudul(sumber, it) }
        }
        val gabungan = gabungJudul(semua)
        val cocok = gabungan.firstOrNull { g ->
            g.varian.any { it.judul.alamat == judul.alamat }
        } ?: return utama
        return cocok.varian
    }

    // ------------------------------------------------------------------ Video

    /**
     * Selesaikan video satu episode: coba varian-variannya urut prioritas
     * (pemilik dulu — dicatat detail()), masing-masing dengan alamat
     * aslinya. Bila pemilik gagal (kosong/melempar), sumber lain yang
     * membawa episode yang sama tetap dicoba; baru gagal sesudah semua
     * dicoba. Bila varian tidak tercatat (mis. favorit lama sesudah
     * restart), coba pemilik dari awalan alamat, lalu semua sumber.
     */
    override suspend fun selesaikanVideo(episode: Episode): List<VideoSumber> {
        val varian = petaVarianEpisode[episode.alamat]
        if (!varian.isNullOrEmpty()) {
            var galatTerakhir: Exception? = null
            for ((sumber, epAsli) in varian) {
                try {
                    val hasil = selesaikanDari(sumber, epAsli)
                    if (hasil.isNotEmpty()) return hasil
                } catch (e: Exception) {
                    galatTerakhir = e
                }
            }
            throw galatTerakhir
                ?: IllegalStateException("Tidak ada aliran yang bisa diselesaikan dari episode ini.")
        }
        val pemilik = petaEpisode[episode.alamat]
        var galatTerakhir: Exception? = null
        if (pemilik != null) {
            try {
                val hasil = selesaikanDari(pemilik, episode)
                if (hasil.isNotEmpty()) return hasil
            } catch (e: Exception) {
                galatTerakhir = e
            }
        }
        for (sumber in anak) {
            if (sumber == pemilik) continue
            try {
                val hasil = selesaikanDari(sumber, episode)
                if (hasil.isNotEmpty()) return hasil
            } catch (e: Exception) {
                galatTerakhir = e
            }
        }
        throw galatTerakhir
            ?: IllegalStateException("Tidak ada aliran yang bisa diselesaikan dari episode ini.")
    }

    /**
     * Kuramanime lewat rantai lengkapnya (catatan repo -> Telegram -> buku
     * catatan -> dapur -> ambil langsung, termasuk gerbang mode uji);
     * sumber lain lewat selesaikanVideo-nya sendiri.
     */
    private suspend fun selesaikanDari(sumber: Sumber, episode: Episode): List<VideoSumber> =
        (sumber as? KuramanimeSrc)?.selesaikanVideoLengkap(episode)
            ?: sumber.selesaikanVideo(episode)
}
