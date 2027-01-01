package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.KeadaanSinopsis
import com.animekit.app.data.keadaanSinopsis
import com.animekit.app.data.Ringkas
import com.animekit.app.data.gabungJudulBaru
import com.animekit.app.data.saringSinopsisDasar
import com.animekit.app.data.sinopsisDetailEnglish
import com.animekit.app.data.sinopsisEnglish
import com.animekit.app.data.teksSinopsisJelasIndonesia
import com.animekit.app.data.teksSinopsisNonLatin
import com.animekit.app.data.uraiRingkas2
import com.animekit.app.data.uraiSinopsisBatch
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sinopsis English saja: teks Indonesia tidak tampil
 *  walau terlabel "en" (cache lama), English asli tetap,
 *  placeholder menggantikan yang belum English. */
class UjiSinopsisTest {

    private val teksID = "Serial baru yang diproduksi oleh tim " +
        "yang sama dengan seri sebelumnya dan mengikuti " +
        "kehidupan seorang anak bersama keluarganya di kota kecil."
    private val teksEN = "A new series produced by the same " +
        "team as the original, following the life of a young " +
        "boy and his family in a small city."

    private fun judul(sinopsis: String, bahasa: String) = Judul(
        id = 8687, judul = "Doraemon (2005)", poster = "p",
        episode = 946, subEpisode = listOf(1),
        sinopsisDasar = sinopsis, bahasaDasar = bahasa)

    @Test
    fun klasifikasiBahasa() {
        assertTrue(teksSinopsisJelasIndonesia(teksID))
        assertTrue(teksSinopsisJelasIndonesia(
            "Musim kedua dari seri tersebut."))
        assertTrue(teksSinopsisJelasIndonesia(
            "Episode spesial yang disertakan dalam Blu-ray."))
        assertFalse(teksSinopsisJelasIndonesia(teksEN))
        // Nama Jepang di teks English tidak membuangnya.
        assertFalse(teksSinopsisJelasIndonesia(
            "Nobita is a young boy who lives with his family " +
                "in Tokyo, and Doraemon is the friend who helps " +
                "him through school and life."))
        // Nama Dan/di di teks English tidak membuangnya.
        assertFalse(teksSinopsisJelasIndonesia(
            "Dan and Di are two friends who travel through " +
                "the city together with their family and find " +
                "a new life beyond the school."))
        // Campuran Indonesia-Inggris ditolak (Lupin vs Conan).
        assertTrue(teksSinopsisJelasIndonesia(
            "Mereka mengatakan dibutuhkan seorang pencuri untuk " +
                "menangkap seorang pencuri, tetapi detektif " +
                "terhebat di dunia berpendapat berbeda! In this " +
                "sequel, Lupin once again faces off against the " +
                "tiny genius Conan, and the stakes have never " +
                "been higher for the family."))
        assertFalse(teksSinopsisJelasIndonesia(""))
        assertTrue(teksSinopsisNonLatin(
            "これはテストのあらすじです。主人公の物語です。"))
        assertFalse(teksSinopsisNonLatin(teksEN))
    }

    @Test
    fun gerbangTampilDanCacheLama() {
        // Cache lama teracuni: Indonesia berlabel en.
        assertNull(sinopsisEnglish(judul(teksID, "en")))
        assertNull(sinopsisEnglish(judul(teksID, "id")))
        assertNull(sinopsisEnglish(judul("", "en")))
        assertEquals(teksEN, sinopsisEnglish(judul(teksEN, "en")))
        // Saringan membersihkan pasangan teks+penanda.
        assertEquals("" to "id", saringSinopsisDasar(teksID, "en"))
        assertEquals("" to "id", saringSinopsisDasar(teksEN, "id"))
        assertEquals("" to "und", saringSinopsisDasar(teksEN, "und"))
        assertEquals(teksEN to "en", saringSinopsisDasar(teksEN, "en"))
        assertEquals("" to "id", saringSinopsisDasar("", "id"))
    }

    @Test
    fun gabungCacheLama() {
        val lamaID = judul(teksID, "en")
        // Server menyembunyikan (kosong + id/und): cache
        // lama ikut dibuang.
        val dariServer = judul("", "id")
        val gabung1 = gabungJudulBaru(lamaID, dariServer)
        assertEquals("", gabung1.sinopsisDasar)
        assertEquals("id", gabung1.bahasaDasar)
        assertNull(sinopsisEnglish(gabung1))
        val gabungUnd = gabungJudulBaru(lamaID, judul("", "und"))
        assertEquals("", gabungUnd.sinopsisDasar)
        // Katalog ringan kosong + en: sinopsis English
        // cache lama dipertahankan.
        val lamaEN = judul(teksEN, "en")
        val gabung2 = gabungJudulBaru(lamaEN, judul("", "en"))
        assertEquals(teksEN, gabung2.sinopsisDasar)
        assertEquals("en", gabung2.bahasaDasar)
        // English baru menang atas cache lama apa pun.
        val gabung3 = gabungJudulBaru(lamaID, judul(teksEN, "en"))
        assertEquals(teksEN, sinopsisEnglish(gabung3))
    }

    @Test
    fun ringkasTanpaPenandaIndonesiaDibuang() {
        fun dokumen(baris: String) = """{"v":2,"versi":438,""" +
            """"baris":[$baris]}"""
        fun baris(sinopsis: String, bd: String?) =
            """{"i":8687,"j":"Doraemon (2005)","p":"poster",""" +
                """"e":946,"s":${JSONObject.quote(sinopsis)}""" +
                (if (bd == null) "" else ""","bd":"$bd"""") + "}"
        // bd absen + teks Indonesia (keadaan live lama):
        // teks dibuang, penanda id, cache tertulis bersih.
        val lama = Ringkas.keTeksPenuh(dokumen(baris(teksID, null)))
        val judulLama = JSONObject(lama!!)
            .getJSONArray("judul").getJSONObject(0)
        assertEquals("", judulLama.optString("sinopsisDasar"))
        assertEquals("id", judulLama.optString("bahasaDasar"))
        // bd absen + teks English: tetap tampil.
        val en = Ringkas.keTeksPenuh(dokumen(baris(teksEN, null)))
        val judulEN = JSONObject(en!!)
            .getJSONArray("judul").getJSONObject(0)
        assertEquals(teksEN, judulEN.optString("sinopsisDasar"))
        assertEquals("en", judulEN.optString("bahasaDasar"))
        // bd und tanpa teks: penanda dipertahankan untuk
        // membersihkan cache lama saat gabung.
        val und = Ringkas.keTeksPenuh(dokumen(baris("", "und")))
        val judulUnd = JSONObject(und!!)
            .getJSONArray("judul").getJSONObject(0)
        assertEquals("und", judulUnd.optString("bahasaDasar"))
    }

    @Test
    fun ringkas2TanpaSinopsisTetap() {
        val teks = """{"ringkas":2,"versi":438,"total":1,""" +
            """"totalEpisode":946,"hash":"abc","judul":[""" +
            """{"id":8687,"judul":"Doraemon (2005)",""" +
            """"poster":"poster","episode":946}]}"""
        val hasil = uraiRingkas2(teks)
        assertTrue(hasil != null)
        assertEquals("", hasil!!.daftar[0].sinopsisDasar)
        assertNull(sinopsisEnglish(hasil.daftar[0]))
    }

    @Test
    fun detailEnglishSaja() {
        assertEquals(teksEN, sinopsisDetailEnglish(teksEN, "en"))
        assertEquals(teksEN, sinopsisDetailEnglish(teksEN, ""))
        assertNull(sinopsisDetailEnglish(teksID, "en"))
        assertNull(sinopsisDetailEnglish(teksID, ""))
        assertNull(sinopsisDetailEnglish(teksEN, "id"))
        assertNull(sinopsisDetailEnglish(teksEN, "und"))
        assertNull(sinopsisDetailEnglish("", "en"))
        assertNull(sinopsisDetailEnglish(
            "これはテストのあらすじです。主人公の物語です。", "en"))
    }

    @Test
    fun keadaanSelesaiKosongTidakMacetMenyiapkan() {
        // Sukses: teks tampil apa pun keadaan percobaan,
        // termasuk teks belakangan sesudah placeholder.
        assertEquals(KeadaanSinopsis.Siap,
            keadaanSinopsis(teksEN, percobaanSelesai = false))
        assertEquals(KeadaanSinopsis.Siap,
            keadaanSinopsis(teksEN, percobaanSelesai = true))
        // Masih mengambil: menyiapkan.
        assertEquals(KeadaanSinopsis.Menyiapkan,
            keadaanSinopsis(null, percobaanSelesai = false))
        assertEquals(KeadaanSinopsis.Menyiapkan,
            keadaanSinopsis("", percobaanSelesai = false))
        // Selesai kosong/gagal/batas waktu (Dandadan id
        // 132029 sinopsis server kosong sah): belum
        // tersedia, bukan menyiapkan selamanya.
        assertEquals(KeadaanSinopsis.BelumTersedia,
            keadaanSinopsis(null, percobaanSelesai = true))
        assertEquals(KeadaanSinopsis.BelumTersedia,
            keadaanSinopsis("", percobaanSelesai = true))
        assertEquals(KeadaanSinopsis.BelumTersedia,
            keadaanSinopsis("  ", percobaanSelesai = true))
    }

    @Test
    fun uraiBatchPrefetch() {
        val sah = "{\"status\":true,\"data\":{\"bahasa\":\"en\"," +
            "\"versi\":587,\"sinopsis\":{\"1\":" +
            JSONObject.quote(teksEN) + ",\"2\":" +
            JSONObject.quote(teksID) + ",\"99\":" +
            JSONObject.quote(teksEN) + "}}}"
        val hasil = uraiSinopsisBatch(sah, listOf(1, 2))
        assertTrue(hasil != null)
        assertEquals(587, hasil!!.second)
        assertEquals(mapOf(1 to teksEN), hasil.first)
        assertNull(uraiSinopsisBatch(
            sah.replace("\"en\"", "\"id\""), listOf(1)))
        assertNull(uraiSinopsisBatch(
            sah.replace("true", "false"), listOf(1)))
        assertNull(uraiSinopsisBatch("bukan json", listOf(1)))
    }
}
