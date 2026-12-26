package com.animekit.app

import com.animekit.app.data.EntriBaru
import com.animekit.app.data.InfoTayang
import com.animekit.app.data.Judul
import com.animekit.app.data.OverlayDelta
import com.animekit.app.data.Ringkas
import com.animekit.app.data.diffBaru
import com.animekit.app.data.formatWaktuBerikut
import com.animekit.app.data.gabungJudulBaru
import com.animekit.app.data.judulKeJson
import com.animekit.app.data.normalisasiStatus
import com.animekit.app.data.perluKabariEpisode
import com.animekit.app.data.teksOverlay
import com.animekit.app.data.terapkanDelta
import com.animekit.app.data.terapkanOverlay
import com.animekit.app.data.uraiInfoTayang
import com.animekit.app.data.uraiJudul
import com.animekit.app.data.uraiOverlay
import com.animekit.app.data.uraiRingkas2
import com.animekit.app.ui.susunBeranda
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/** Status tayang Detail + jalur rilisan terbaru:
 *  parser toleran field baru dan katalog lama, jumlah
 *  bisa ditonton tidak melewati bukti, episode berikut
 *  hanya tanggal masa depan terbukti, delta/overlay
 *  membawa info tayang, urutan depan Episode Terbaru,
 *  dan pengingat episode pertama. Tanpa jaringan. */
class UjiStatusTayangTest {

    private val sekarang = 1_798_000_000_000L
    private val masaDepan = sekarang + 7L * 24 * 3600 * 1000

    @Test
    fun normalisasiStatusBaruDanLama() {
        assertEquals("airing", normalisasiStatus("airing"))
        assertEquals("airing", normalisasiStatus("RELEASING"))
        assertEquals("finished", normalisasiStatus("finished"))
        assertEquals("finished", normalisasiStatus("FINISHED"))
        assertEquals("not_yet_released",
            normalisasiStatus("not_yet_released"))
        assertEquals("not_yet_released",
            normalisasiStatus("NOT_YET_RELEASED"))
        assertEquals("hiatus", normalisasiStatus("hiatus"))
        assertEquals("cancelled", normalisasiStatus("CANCELLED"))
        // Unknown/kosong/asing: tanpa chip palsu.
        assertEquals("", normalisasiStatus("unknown"))
        assertEquals("", normalisasiStatus(""))
        assertEquals("", normalisasiStatus("aneh"))
    }

    @Test
    fun bleachSepuluhTerbuktiSedangTayang() {
        val bleach = Judul(
            id = 185874, judul = "BLEACH Calamity",
            poster = "p", skor = 8.8, format = "TV",
            status = "airing", episode = 10,
            subEpisode = (1..10).toList(),
            episodeBerikutPadaMs = masaDepan,
            episodeTersedia = 10)
        assertTrue(bleach.bisaDitonton)
        assertEquals(10, bleach.jumlahBisaDitonton)
        // Nomor berikut sesudah episode terbukti terakhir.
        assertEquals(11 to masaDepan,
            bleach.episodeBerikutnya(sekarang))
    }

    @Test
    fun belumTayangDanTanpaBuktiTidakBisaDitonton() {
        val belum = Judul(
            id = 1, judul = "Belum", poster = "p",
            status = "not_yet_released", episode = 12,
            subEpisode = emptyList(), episodeTersedia = 0,
            episodeBerikutPadaMs = masaDepan)
        assertEquals(emptyList<Int>(), belum.episodeTampil)
        assertFalse(belum.bisaDitonton)
        assertEquals(0, belum.jumlahBisaDitonton)
        assertNull(belum.episodeBerikutnya(sekarang))
        // Metadata tayang tanpa episode terbukti sama saja.
        val metadata = belum.copy(status = "airing")
        assertFalse(metadata.bisaDitonton)
        assertEquals(0, metadata.jumlahBisaDitonton)
    }

    @Test
    fun jumlahTidakMelewatiBuktiDanFallbackLama() {
        val dasar = Judul(id = 2, judul = "A", poster = "p",
            status = "finished", subEpisode = listOf(1, 2, 3))
        // Katalog lama tanpa available: daftar terbukti.
        assertEquals(3, dasar.jumlahBisaDitonton)
        // Angka server lebih besar tidak mengarang.
        assertEquals(3, dasar.copy(episodeTersedia = 99)
            .jumlahBisaDitonton)
        // Angka server lebih kecil dipakai.
        assertEquals(2, dasar.copy(episodeTersedia = 2)
            .jumlahBisaDitonton)
        // Nol bertentangan daftar eksplisit tidak menghapus
        // bukti daftar itu.
        assertEquals(3, dasar.copy(episodeTersedia = 0)
            .jumlahBisaDitonton)
        assertTrue(dasar.bisaDitonton)
    }

    @Test
    fun episodeBerikutHanyaAiringTanggalMasaDepan() {
        val dasar = Judul(id = 3, judul = "A", poster = "p",
            status = "airing", subEpisode = listOf(1, 2),
            episodeBerikut = 5,
            episodeBerikutPadaMs = masaDepan)
        // Nomor eksplisit server menang atas turunan.
        assertEquals(5 to masaDepan,
            dasar.episodeBerikutnya(sekarang))
        assertNull(dasar.copy(
            episodeBerikutPadaMs = sekarang - 1)
            .episodeBerikutnya(sekarang))
        assertNull(dasar.copy(status = "finished")
            .episodeBerikutnya(sekarang))
        assertNull(dasar.copy(status = "hiatus")
            .episodeBerikutnya(sekarang))
        assertNull(dasar.copy(episodeBerikutPadaMs = 0)
            .episodeBerikutnya(sekarang))
    }

    @Test
    fun formatTanggalZonaDanBahasa() {
        // 2026-12-27T01:00:00Z: Makassar 27 Des pagi,
        // New York masih 26 Des malam.
        val ms = java.time.Instant
            .parse("2026-12-27T01:00:00Z").toEpochMilli()
        val makassar = formatWaktuBerikut(ms, Locale.ENGLISH,
            TimeZone.getTimeZone("Asia/Makassar"))
        val newYork = formatWaktuBerikut(ms, Locale.ENGLISH,
            TimeZone.getTimeZone("America/New_York"))
        assertTrue(makassar, "Dec 27" in makassar)
        assertTrue(newYork, "Dec 26" in newYork)
        val indonesia = formatWaktuBerikut(ms,
            Locale.forLanguageTag("id"),
            TimeZone.getTimeZone("Asia/Makassar"))
        assertTrue(indonesia, "27" in indonesia)
    }

    @Test
    fun uraiJudulFieldBaruDanCacheLama() {
        val baru = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":12,""" +
            """"status":"airing","subEpisode":[1,2],""" +
            """"available_episodes":2,"next_episode":3,""" +
            """"next_episode_at":"2027-01-03T01:00:00Z"}"""))
        assertEquals("airing", baru.status)
        assertEquals(2, baru.episodeTersedia)
        assertEquals(3, baru.episodeBerikut)
        assertEquals(java.time.Instant
            .parse("2027-01-03T01:00:00Z").toEpochMilli(),
            baru.episodeBerikutPadaMs)
        // Epoch detik juga diterima.
        val epoch = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":2,""" +
            """"status":"RELEASING","subEpisode":[1],""" +
            """"next_episode_at":1798000000}"""))
        assertEquals("airing", epoch.status)
        assertEquals(1_798_000_000_000L,
            epoch.episodeBerikutPadaMs)
        // Cache lama tanpa field baru tidak rusak.
        val lama = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":2,""" +
            """"subEpisode":[1,2]}"""))
        assertEquals("", lama.status)
        assertEquals(-1, lama.episodeTersedia)
        assertEquals(2, lama.jumlahBisaDitonton)
    }

    @Test
    fun sintesisEpisodeTidakUntukBelumTayangAtauNol() {
        // Ringkas=2 tanpa subEpisode: episode metadata
        // rencana judul belum tayang bukan bukti putar.
        val belum = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":12,""" +
            """"status":"not_yet_released"}"""))
        assertEquals(emptyList<Int>(), belum.subEpisode)
        assertFalse(belum.bisaDitonton)
        val nol = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":12,""" +
            """"status":"airing","available_episodes":0}"""))
        assertEquals(emptyList<Int>(), nol.subEpisode)
        // Tanpa penanda itu perilaku lama persis.
        val lama = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":3}"""))
        assertEquals(listOf(1, 2, 3), lama.subEpisode)
        // Daftar eksplisit selalu menang.
        val eksplisit = uraiJudul(JSONObject(
            """{"id":9,"judul":"A","poster":"p","episode":12,""" +
            """"status":"not_yet_released","subEpisode":[1]}"""))
        assertEquals(listOf(1), eksplisit.subEpisode)
    }

    @Test
    fun ringkasMembawaStatusBerikutTersedia() {
        val teks = """{"v":2,"versi":600,"total":1,""" +
            """"totalEpisode":10,"awalan":["https://x/"],""" +
            """"kamus":{"genre":[],"format":["TV"],""" +
            """"status":["airing"],"baris":[]},""" +
            """"baris":[{"i":185874,"j":"BLEACH",""" +
            """"p":"\u00011\u0002p.jpg","e":10,"f":0,"t":0,""" +
            """"se":"1-10","av":10,"ne":11,""" +
            """"na":"2027-01-03T01:00:00Z"}]}"""
        val dok = JSONObject(Ringkas.keTeksPenuh(teks)!!)
        val j = uraiJudul(dok.getJSONArray("judul")
            .getJSONObject(0))
        assertEquals("airing", j.status)
        assertEquals(10, j.jumlahBisaDitonton)
        assertEquals(11, j.episodeBerikut)
        assertTrue(j.episodeBerikutPadaMs > 0)
        // Field utuh juga diterima di baris ringkas.
        val utuh = teks.replace("\"av\":10",
            "\"available_episodes\":10")
            .replace("\"na\":", "\"next_episode_at\":")
        val j2 = uraiJudul(JSONObject(
            Ringkas.keTeksPenuh(utuh)!!)
            .getJSONArray("judul").getJSONObject(0))
        assertEquals(10, j2.episodeTersedia)
        assertTrue(j2.episodeBerikutPadaMs > 0)
    }

    @Test
    fun ringkas2MembawaFieldBaru() {
        val teks = """{"ringkas":2,"versi":600,"total":1,""" +
            """"totalEpisode":10,"judul":[{"id":9,""" +
            """"judul":"A","poster":"p","episode":10,""" +
            """"format":"TV","status":"hiatus",""" +
            """"available_episodes":4,""" +
            """"next_episode_at":1798000000}]}"""
        val j = uraiRingkas2(teks)!!.daftar[0]
        assertEquals("hiatus", j.status)
        assertEquals(4, j.episodeTersedia)
        assertEquals(1_798_000_000_000L,
            j.episodeBerikutPadaMs)
        // Tanpa subEpisode eksplisit daftar disintesis dari
        // episode katalog, jumlah tampil dijepit tersedia.
        assertEquals(4, j.jumlahBisaDitonton)
    }

    @Test
    fun cacheOverlayDanGabungMempertahankanInfo() {
        val j = Judul(id = 9, judul = "A", poster = "p",
            status = "airing", subEpisode = listOf(1, 2),
            episodeBerikut = 3,
            episodeBerikutPadaMs = masaDepan,
            episodeTersedia = 2)
        val pulang = uraiJudul(judulKeJson(j))
        assertEquals(j.status, pulang.status)
        assertEquals(3, pulang.episodeBerikut)
        assertEquals(masaDepan, pulang.episodeBerikutPadaMs)
        assertEquals(2, pulang.episodeTersedia)
        // Absen di item baru tidak menghapus info cache.
        val gabung = gabungJudulBaru(j,
            j.copy(status = "", episodeBerikut = 0,
                episodeBerikutPadaMs = 0, episodeTersedia = -1))
        assertEquals("airing", gabung.status)
        assertEquals(3, gabung.episodeBerikut)
        assertEquals(2, gabung.episodeTersedia)
        // Overlay delta persisten membawa info yang sama.
        val overlay = uraiOverlay(teksOverlay(
            OverlayDelta(dari = 10, versi = 11, item = listOf(j))))!!
        val dasar = listOf(j.copy(status = "finished",
            episodeTersedia = 1))
        val hasil = terapkanOverlay(dasar, 10, overlay)!!
        assertEquals("airing", hasil.daftar[0].status)
        assertEquals(2, hasil.daftar[0].jumlahBisaDitonton)
    }

    @Test
    fun deltaMengubahDetailTanpaKatalogPenuh() {
        val cache = listOf(Judul(id = 9, judul = "A",
            poster = "p", episode = 2, format = "TV",
            status = "airing", subEpisode = listOf(1, 2),
            episodeTersedia = 2))
        val delta = """{"status":true,"data":{"dari":10,""" +
            """"versi":11,"penuh":false,"tambah":[],""" +
            """"ubah":[{"id":9,"judul":"A","poster":"p",""" +
            """"episode":3,"format":"TV","status":"airing",""" +
            """"subEpisode":[1,2,3],"available_episodes":3,""" +
            """"next_episode":4,""" +
            """"next_episode_at":"2027-01-03T01:00:00Z"}],""" +
            """"hapus":[],"total":1,"totalEpisode":3}}"""
        val hasil = terapkanDelta(delta, 10, cache)!!
        assertTrue(hasil.berubah)
        val j = hasil.daftar[0]
        assertEquals(3, j.jumlahBisaDitonton)
        assertEquals(4, j.episodeBerikut)
        assertTrue(j.episodeBerikutPadaMs > 0)
        // Diff rilisan: episode terbukti naik ke 3.
        val diff = diffBaru(cache, hasil.daftar)
        assertEquals(listOf(EntriBaru(9, 3)), diff)
    }

    @Test
    fun diffMetadataNaikTanpaBuktiBukanEpisodeBaru() {
        val lama = listOf(Judul(id = 9, judul = "A",
            poster = "p", episode = 10,
            subEpisode = (1..10).toList()))
        val metadata = listOf(lama[0].copy(episode = 12))
        assertEquals(emptyList<EntriBaru>(),
            diffBaru(lama, metadata))
        val terbukti = listOf(lama[0].copy(episode = 12,
            subEpisode = (1..11).toList()))
        assertEquals(11, diffBaru(lama, terbukti)[0].episodeBaru)
    }

    @Test
    fun episodeTerbaruDiffDiUrutanDepan() {
        fun judul(id: Int, tren: Boolean = false) = Judul(
            id = id, judul = "J$id", poster = "p$id",
            banner = "b$id", episode = 5, format = "TV",
            baris = if (tren) listOf("tren") else emptyList(),
            subEpisode = (1..5).toList())
        // Sepuluh judul tren mengisi Unggulan; judul 11/12
        // urutan sumber lama, 13 baru dari diff katalog.
        val daftar = (1..10).map { judul(it, tren = true) } +
            listOf(judul(11), judul(12), judul(13))
        val data = susunBeranda(daftar, emptySet(),
            episodeIds = listOf(11 to 5, 12 to 5),
            donghuaIds = emptyList(),
            entriBaru = listOf(EntriBaru(13, 5, urutanMasuk = 30)))
        // Judul/episode baru dari diff di depan Episode
        // Terbaru, sebelum urutan sumber lama.
        assertEquals(listOf(13, 11, 12),
            data.episodeTerbaru.map { it.id })
        assertEquals(5, data.nomorEpisodeTerbaru[13])
    }

    @Test
    fun infoDetailMenimpaHanyaFieldTerbukti() {
        val katalog = Judul(id = 9, judul = "A", poster = "p",
            status = "airing", subEpisode = (1..10).toList(),
            episodeTersedia = 10)
        val info = uraiInfoTayang(JSONObject(
            """{"status":"finished","available_episodes":10}"""))
        val hasil = katalog.terapkanInfoTayang(info)
        assertEquals("finished", hasil.status)
        assertEquals(10, hasil.jumlahBisaDitonton)
        // Info kosong tidak menghapus katalog.
        assertEquals(katalog,
            katalog.terapkanInfoTayang(InfoTayang()))
        assertEquals("", uraiInfoTayang(
            JSONObject("""{"status":"unknown"}""")).status)
    }

    @Test
    fun pengingatEpisodePertamaDikabari() {
        // Belum pernah dikenal (0) lalu ep1 terbukti.
        assertTrue(perluKabariEpisode(true, 0, 1))
        assertTrue(perluKabariEpisode(true, 0, 3))
        // Favorit biasa tanpa pengingat tidak dikabari
        // pada cek pertama, hanya saat naik.
        assertFalse(perluKabariEpisode(false, 0, 1))
        assertTrue(perluKabariEpisode(false, 2, 3))
        assertFalse(perluKabariEpisode(false, 3, 3))
        assertFalse(perluKabariEpisode(true, 0, 0))
    }
}
