package com.animekit.app

import com.animekit.app.data.IndeksCari
import com.animekit.app.data.Judul
import com.animekit.app.data.diffBaru
import com.animekit.app.data.gabungOverlay
import com.animekit.app.data.Ringkas
import com.animekit.app.data.gabungJudulBaru
import com.animekit.app.data.hashIsiKatalog
import com.animekit.app.data.teksOverlay
import com.animekit.app.data.uraiRingkas2
import com.animekit.app.data.terapkanOverlay
import com.animekit.app.data.uraiOverlay
import com.animekit.app.data.kebijakanJaringan
import com.animekit.app.data.teksKatalog
import com.animekit.app.data.terapkanDelta
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Delta katalog: tambah/ubah/hapus/episode naik diterapkan,
 *  semua keraguan jatuh ke katalog penuh (null) tanpa
 *  merusak cache sehat. */
class UjiDeltaTest {

    private fun judul(id: Int, episode: Int = 1) = Judul(
        id = id, judul = "Judul $id", poster = "p$id",
        episode = episode, subEpisode = (1..episode).toList(),
        urutanMasuk = id.toLong())

    private val cache = listOf(judul(1, 2), judul(2, 3), judul(3, 1))

    private fun delta(isi: String) =
        """{"status":true,"data":{$isi}}"""

    private fun item(id: Int, episode: Int) =
        """{"id":$id,"judul":"Judul $id","poster":"p$id",""" +
            """"episode":$episode,"subEpisode":[${(1..episode).joinToString(",")}],""" +
            """"urutanMasuk":$id,"sinopsis":"English text"}"""

    @Test
    fun tambahUbahEpisodeNaikDanHapus() {
        val hasil = terapkanDelta(delta(
            """"dari":434,"versi":435,"penuh":false,""" +
                """"tambah":[${item(4, 1)}],"ubah":[${item(2, 4)}],""" +
                """"hapus":[3],"total":3,"episode":7"""), 434, cache)!!
        assertEquals(435, hasil.versi)
        assertTrue(hasil.berubah)
        assertEquals(listOf(1, 2, 4), hasil.daftar.map { it.id })
        assertEquals(4, hasil.daftar.first { it.id == 2 }.episode)
        // Sinopsis delta tanpa bahasaDasar = English, tampil.
        assertEquals("en", hasil.daftar.first { it.id == 4 }.bahasaDasar)
        // Diff permukaan: judul baru + episode naik, hapus tidak.
        val diff = diffBaru(cache, hasil.daftar)
        assertEquals(setOf(2, 4), diff.map { it.id }.toSet())
        assertEquals(4, diff.first { it.id == 2 }.episodeBaru)
        assertEquals(0, diff.first { it.id == 4 }.episodeBaru)
    }

    @Test
    fun samaDanMundurTidakMengunduhPenuh() {
        val sama = terapkanDelta(delta(
            """"dari":434,"versi":434,"penuh":false,"tambah":[],""" +
                """"ubah":[],"hapus":[],"total":3,"episode":6"""),
            434, cache)!!
        assertFalse(sama.berubah)
        assertSame(cache, sama.daftar)
        val mundur = terapkanDelta(delta(
            """"dari":434,"versi":430,"penuh":false"""), 434, cache)!!
        assertFalse(mundur.berubah)
        assertSame(cache, mundur.daftar)
        assertEquals(434, mundur.versi)
    }

    @Test
    fun penuhDanDariTidakCocokJatuhKePenuh() {
        assertNull(terapkanDelta(delta(
            """"dari":434,"versi":435,"penuh":true"""), 434, cache))
        // Bentuk server lama perluPenuh juga berarti penuh.
        assertNull(terapkanDelta(delta(
            """"versi":434,"perluPenuh":true,"total":3"""), 434, cache))
        assertNull(terapkanDelta(delta(
            """"dari":430,"versi":435,"penuh":false,"tambah":[]"""),
            434, cache))
        assertNull(terapkanDelta(
            """{"status":false,"data":{"versi":435}}""", 434, cache))
    }

    @Test
    fun hashTokenVersiSamaWajibSamaVersiBaruDisimpan() {
        val hashBaru = "a".repeat(64)
        val hasil = terapkanDelta(delta(
            """"dari":434,"versi":435,"penuh":false,""" +
                """"tambah":[${item(4, 1)}],"ubah":[],"hapus":[],""" +
                """"total":4,"episode":7,"hash":"$hashBaru""""),
            434, cache, hashCache = "b".repeat(64))!!
        assertEquals(hashBaru, hasil.hash)
        // Versi sama tetapi hash beda dari token tersimpan:
        // isi cache timpang, sembuhkan katalog penuh.
        assertNull(terapkanDelta(delta(
            """"dari":434,"versi":434,"penuh":false,"tambah":[],""" +
                """"ubah":[],"hapus":[],"total":3,"episode":6,""" +
                """"hash":"$hashBaru""""),
            434, cache, hashCache = "b".repeat(64)))
        // Versi sama hash sama: terbukti terbaru.
        assertFalse(terapkanDelta(delta(
            """"dari":434,"versi":434,"penuh":false,"tambah":[],""" +
                """"ubah":[],"hapus":[],"total":3,"episode":6,""" +
                """"hash":"$hashBaru""""),
            434, cache, hashCache = hashBaru)!!.berubah)
    }

    @Test
    fun ringkas2TanpaSinopsisSubEpisodeSintesis() {
        val teks = """{"ringkas":2,"versi":436,"total":2,""" +
            """"totalEpisode":5,"hash":"abc","judul":[""" +
            """{"id":1,"judul":"Satu","poster":"p1","banner":"b1",""" +
            """"episode":2,"genre":["Action"],"baris":["tren"],""" +
            """"format":"TV","skor":8,"tahun":2020},""" +
            """{"id":2,"judul":"Dua","poster":"p2","banner":"", """ +
            """"episode":3,"genre":[],"format":"ONA"}]}"""
        val hasil = uraiRingkas2(teks)!!
        assertEquals(436, hasil.versi)
        assertEquals("abc", hasil.hash)
        assertEquals(listOf(1, 2), hasil.daftar[0].subEpisode)
        assertEquals(listOf(1, 2, 3), hasil.daftar[1].subEpisode)
        assertEquals("", hasil.daftar[0].sinopsisDasar)
        // Bentuk salah/total timpang/poster kosong: penuh lama.
        assertNull(uraiRingkas2(teks.replace(
            "\"ringkas\":2", "\"ringkas\":1")))
        assertNull(uraiRingkas2(teks.replace(
            "\"total\":2", "\"total\":9")))
        assertNull(uraiRingkas2(teks.replace(
            "\"poster\":\"p2\"", "\"poster\":\"\"")))
    }

    @Test
    fun hashIsiVektorEmasSamaDenganServer() {
        // Vektor yang sama dengan TestHashIsiVektorEmasDanUrutan
        // ServerGO: urutan daftar tidak berpengaruh.
        val daftar = listOf(
            Judul(id = 2, judul = "Dua", poster = "p2", episode = 3),
            Judul(id = 1, judul = "Satu é",
                poster = "https://x/p1.jpg", episode = 2))
        assertEquals(
            "v1.5943c389fbdd014466ec01400a83d3f29757fcebdc80f5b29d1212f0247de572",
            hashIsiKatalog(daftar))
        assertEquals(hashIsiKatalog(daftar),
            hashIsiKatalog(daftar.reversed()))
        // Field di luar proyeksi tidak mengubah sidik.
        assertEquals(hashIsiKatalog(daftar), hashIsiKatalog(
            daftar.map { it.copy(skor = 99.0, genre = listOf("Drama"),
                sinopsisDasar = "lain", banner = "b-lain") }))
    }

    @Test
    fun hashIsiDeltaBenarSalahDanVersiMundur() {
        val hashHasil =
            "v1.948f249d028a5020e99bed866d36acc2dde07910dae223f80e86321f1a68a4d1"
        val isiDelta = """"dari":434,"versi":435,"penuh":false,""" +
            """"tambah":[${item(4, 1)}],"ubah":[${item(2, 4)}],""" +
            """"hapus":[3],"total":3,"episode":7"""
        // Hasil terapan cocok sidik keadaan baru: diterima.
        val hasil = terapkanDelta(
            delta("""$isiDelta,"hashIsi":"$hashHasil""""), 434, cache)!!
        assertEquals(hashHasil, hasil.hashIsi)
        assertEquals(listOf(1, 2, 4), hasil.daftar.map { it.id })
        // Sidik salah: null = pemanggil ambil katalog penuh
        // sekali, cache sehat tidak ditimpa hasil setengah.
        assertNull(terapkanDelta(delta(
            """$isiDelta,"hashIsi":"v1.${"0".repeat(64)}""""), 434, cache))
        // Absen (server lama) dan bentuk versi masa depan:
        // tidak diverifikasi, perilaku lama persis.
        assertEquals(435, terapkanDelta(delta(isiDelta), 434, cache)!!.versi)
        assertEquals(435, terapkanDelta(delta(
            """$isiDelta,"hashIsi":"v2.${"0".repeat(64)}""""), 434, cache)!!.versi)
        // Versi sama: sidik membuktikan isi cache; timpang =
        // null (sembuhkan penuh), cocok = terbukti terbaru.
        val hashCache =
            "v1.f990820541076511c75df18eca0e8ab65e862093ec92a65b94e05b56c3eed9ef"
        val sama = """"dari":434,"versi":434,"penuh":false,"tambah":[],""" +
            """"ubah":[],"hapus":[],"total":3,"episode":6"""
        assertFalse(terapkanDelta(
            delta("""$sama,"hashIsi":"$hashCache""""), 434, cache)!!.berubah)
        assertNull(terapkanDelta(delta(
            """$sama,"hashIsi":"v1.${"0".repeat(64)}""""), 434, cache))
        // Versi mundur: sidik keadaan lama tidak diverifikasi
        // ke cache lebih baru dan tidak memicu unduh penuh.
        val mundur = terapkanDelta(delta(
            """"dari":434,"versi":430,"penuh":false,""" +
                """"hashIsi":"v1.${"0".repeat(64)}""""), 434, cache)!!
        assertFalse(mundur.berubah)
        assertSame(cache, mundur.daftar)
    }

    @Test
    fun hashIsiRingkas2DanDokumenRingkas() {
        val hashRingkas2 =
            "v1.ec3a0532836109f5354e9901b6c69cd6ad74c8ecb417654df31935b029cf2a1b"
        val teks = """{"ringkas":2,"versi":436,"total":2,""" +
            """"totalEpisode":5,"hash":"abc","hashIsi":"$hashRingkas2","judul":[""" +
            """{"id":1,"judul":"Satu","poster":"p1","episode":2},""" +
            """{"id":2,"judul":"Dua","poster":"p2","episode":3}]}"""
        assertEquals(hashRingkas2, uraiRingkas2(teks)!!.hashIsi)
        // Isi diubah tanpa sidik ikut berubah: ditolak, jatuh
        // ke katalog penuh; cache sehat tidak ditimpa.
        assertNull(uraiRingkas2(teks.replace(
            """"poster":"p2"""", """"poster":"p2-lain"""")))
        // Server lama tanpa hashIsi tetap diterima.
        assertEquals("", uraiRingkas2(
            teks.replace(""","hashIsi":"$hashRingkas2"""", ""))!!.hashIsi)

        // Dokumen katalog.ringkas (fallback penuh) terverifikasi
        // atas baris yang diterbitkan.
        val hashDok =
            "v1.10fe9c686e16de093d7fc5d9f35ea405650bd55e3ae1437c3ed85187d2603df8"
        val dok = """{"v":2,"versi":436,"total":1,"totalEpisode":2,""" +
            """"hashIsi":"$hashDok","awalan":["https://img.example/"],""" +
            """"kamus":{"genre":[],"format":[],"status":[],"baris":[]},""" +
            """"baris":[{"i":4,"j":"Baru","p":"\u00011\u0002p4.jpg","e":2,"se":"1-2"}]}"""
        assertTrue(Ringkas.keTeksPenuh(dok) != null)
        assertNull(Ringkas.keTeksPenuh(dok.replace("Baru", "Baru Lain")))
        assertTrue(Ringkas.keTeksPenuh(
            dok.replace(""","hashIsi":"$hashDok"""", "")) != null)
    }

    @Test
    fun gabungFieldAbsenTidakMenghapusCacheLama() {
        val lama = judul(1, 2).copy(
            sinopsisDasar = "The old English synopsis of the story", bahasaDasar = "en",
            urutanMasuk = 99, masukPadaMs = 123, banner = "b-lama",
            posterCadangan = "pc-lama")
        val baru = judul(1, 3).copy(urutanMasuk = 0, bahasaDasar = "en")
        val gabung = gabungJudulBaru(lama, baru)
        assertEquals(3, gabung.episode)
        assertEquals("The old English synopsis of the story", gabung.sinopsisDasar)
        assertEquals(99L, gabung.urutanMasuk)
        assertEquals("b-lama", gabung.banner)
        assertEquals("pc-lama", gabung.posterCadangan)
    }

    @Test
    fun totalTidakCocokDanParseRusakJatuhKePenuh() {
        assertNull(terapkanDelta(delta(
            """"dari":434,"versi":435,"tambah":[${item(4, 1)}],""" +
                """"total":99,"episode":7"""), 434, cache))
        assertNull(terapkanDelta(delta(
            """"dari":434,"versi":435,"tambah":[${item(4, 1)}],""" +
                """"total":4,"episode":99"""), 434, cache))
        assertNull(terapkanDelta("{bukan json", 434, cache))
        assertNull(terapkanDelta(delta(
            """"dari":434,"versi":435,"tambah":[{"id":0}]"""),
            434, cache))
        assertNull(terapkanDelta(delta(
            """"dari":434,"versi":435,"hapus":["x"]"""), 434, cache))
        // Tanpa cache delta tidak pernah dipakai.
        assertNull(terapkanDelta(delta(
            """"dari":0,"versi":435,"tambah":[${item(4, 1)}]"""),
            0, emptyList()))
    }

    @Test
    fun itemRingkasDenganKamus() {
        val teks = delta(
            """"dari":434,"versi":435,"penuh":false,""" +
                """"awalan":["https://img.example/"],""" +
                """"kamus":{"genre":["Action"],"format":["TV"],""" +
                """"status":[],"baris":["tren"]},"dasarMasuk":1000,""" +
                """"tambah":[{"i":4,"j":"Baru","p":"\u00011\u0002p4.jpg",""" +
                """"e":2,"se":"1-2","g":[0],"f":0,"br":[0],"u":4,""" +
                """"s":"English"}],"ubah":[],"hapus":[],"total":4,""" +
                """"episode":8""")
        val hasil = terapkanDelta(teks, 434, cache)!!
        val baru = hasil.daftar.first { it.id == 4 }
        assertEquals("https://img.example/p4.jpg", baru.poster)
        assertEquals(listOf("Action"), baru.genre)
        assertEquals(listOf(1, 2), baru.subEpisode)
        assertEquals("en", baru.bahasaDasar)
    }

    @Test
    fun teksKatalogBisaDibacaLagi() {
        val teks = teksKatalog(cache, 435)
        val akar = JSONObject(teks)
        assertEquals(435, akar.optInt("versi"))
        assertEquals(3, akar.optInt("total"))
        assertEquals(6, akar.optInt("totalEpisode"))
        assertEquals(3, akar.optJSONArray("judul")!!.length())
    }

    @Test
    fun overlayAkumulasiDanTerapkanKeDasar() {
        val satu = terapkanDelta(delta(
            """"dari":434,"versi":435,"tambah":[${item(4, 1)}],""" +
                """"ubah":[],"hapus":[3],"total":3,"episode":6"""),
            434, cache)!!
        val overlay1 = gabungOverlay(null, 434, satu)
        assertEquals(434, overlay1.dari)
        assertEquals(435, overlay1.versi)
        assertEquals(listOf(4), overlay1.item.map { it.id })
        assertEquals(listOf(3), overlay1.hapus)
        // Delta kedua di atas hasil pertama: overlay tetap
        // berakar versi dasar 434, item berubah diganti.
        val dua = terapkanDelta(delta(
            """"dari":435,"versi":436,"tambah":[],"ubah":[${item(4, 2)}],""" +
                """"hapus":[],"total":3,"episode":7"""),
            435, satu.daftar)!!
        val overlay2 = gabungOverlay(overlay1, 435, dua)
        assertEquals(434, overlay2.dari)
        assertEquals(436, overlay2.versi)
        assertEquals(2, overlay2.item.first { it.id == 4 }.episode)
        // Bila-balik teks overlay lalu terapkan ke dasar:
        // hasil persis daftar sesudah dua delta.
        val pulih = uraiOverlay(teksOverlay(overlay2))!!
        val hasil = terapkanOverlay(cache, 434, pulih)!!
        assertEquals(dua.daftar.map { it.id }, hasil.daftar.map { it.id })
        assertEquals(2, hasil.daftar.first { it.id == 4 }.episode)
        // Overlay untuk versi dasar lain tidak diterapkan.
        assertNull(terapkanOverlay(cache, 430, pulih))
        assertNull(uraiOverlay("{rusak"))
    }

    @Test
    fun indeksCariBertahapDanBahasa() {
        val indeks = IndeksCari()
        var labelDipanggil = 0
        val label = { g: String -> labelDipanggil++; "label-$g" }
        val awal = listOf(
            judul(1).copy(genre = listOf("Action")),
            judul(2).copy(genre = listOf("Drama")))
        val pertama = indeks.perbarui(awal, "id", label)
        assertEquals(2, labelDipanggil)
        assertTrue(pertama.getValue(1).semua.contains("label action"))
        // Delta: id1 objek sama persis, id2 berubah genre,
        // id3 baru. Hanya yang berubah diindeks ulang.
        val sesudah = listOf(awal[0],
            awal[1].copy(genre = listOf("Comedy")),
            judul(3).copy(genre = listOf("Action")))
        val kedua = indeks.perbarui(sesudah, "id", label)
        assertEquals(4, labelDipanggil)
        assertTrue(kedua.getValue(2).semua.contains("label comedy"))
        // Ganti bahasa: label genre berubah, indeks ulang semua.
        indeks.perbarui(sesudah, "en", label)
        assertEquals(7, labelDipanggil)
    }

    @Test
    fun kebijakanHematMengikutiJaringan() {
        val wifi = kebijakanJaringan(
            wifi = true, terukur = false, dataSaver = false,
            hematBaterai = false, turunKbps = 0)
        assertFalse(wifi.hemat)
        assertEquals(12, wifi.maksPraPoster)
        assertTrue(wifi.praEpisodeBerikut)
        val selulerLemah = kebijakanJaringan(
            wifi = false, terukur = false, dataSaver = false,
            hematBaterai = false, turunKbps = 800)
        assertTrue(selulerLemah.hemat)
        assertEquals(6, selulerLemah.maksPraPoster)
        assertFalse(selulerLemah.praEpisodeBerikut)
        assertTrue(kebijakanJaringan(
            wifi = true, terukur = true, dataSaver = false,
            hematBaterai = false, turunKbps = 0).hemat)
        assertTrue(kebijakanJaringan(
            wifi = true, terukur = false, dataSaver = true,
            hematBaterai = false, turunKbps = 0).hemat)
        assertTrue(kebijakanJaringan(
            wifi = true, terukur = false, dataSaver = false,
            hematBaterai = true, turunKbps = 0).hemat)
        // Seluler kencang tidak terukur tidak dipaksa hemat.
        assertFalse(kebijakanJaringan(
            wifi = false, terukur = false, dataSaver = false,
            hematBaterai = false, turunKbps = 50_000).hemat)
    }

    @Test
    fun durasiServerMenitCacheTetapDetik() {
        val o = org.json.JSONObject(
            """{"id":1,"judul":"A","poster":"p","episode":1,"durasi":3}""")
        val j = com.animekit.app.data.uraiJudul(o, bahasaBawaan = "en")
        assertEquals(180, j.durasiDetik)
        // Tulis-baca cache tidak boleh mengalikan dua kali.
        val ulang = com.animekit.app.data.uraiJudul(
            com.animekit.app.data.judulKeJson(j), bahasaBawaan = "en")
        assertEquals(180, ulang.durasiDetik)
    }
}
