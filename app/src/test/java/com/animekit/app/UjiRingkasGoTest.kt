package com.animekit.app

import com.animekit.app.data.Katalog
import com.animekit.app.data.Ringkas
import com.animekit.app.pemutar.Subtitel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Uji murni jalur Go fase A: urai katalog ringkas v2 (cuplikan
 * live 2026-12-24 judul 5114 + satu baris bd=id, sinopsis
 * dipotong dan URL bertanda tangan dibersihkan), normalisasi
 * penyiap aturan, dan basis sub-terjemah. Tanpa jaringan.
 */
class UjiRingkasGoTest {

    // Cuplikan live ringkas: token awalan dipetakan ulang 1-based
    // ke 4 awalan yang benar-benar dipakai dua baris ini.
    private val cuplikanLive = """
    {"v":2,"versi":431,"total":2,"totalEpisode":65,
     "dasarMasuk":1798064954967,
     "awalan":[
       "https://artworks.thetvdb.com/banners/fanart/original/852",
       "https://media.kitsu.app/anime/poster_images/393",
       "https://s4.anilist.co/file/anilistcdn/media/anime/banner/202",
       "https://kitsu-production-media.s3.us-west-002.backblazeb2.com/anime/poster_image/"],
     "kamus":{
       "baris":["tren","populer","terbaru"],
       "format":["TV","MOVIE","SPECIAL","OVA","ONA","MUSIC","TV_SHORT"],
       "genre":["Action","Adventure","Drama","Fantasy","Comedy"],
       "status":[]},
     "baris":[
       {"b":"\u00011\u000249-1.jpg","br":[0,1],"e":64,"f":0,
        "g":[0,1,2,3],"i":5114,
        "j":"Fullmetal Alchemist: Brotherhood","k":9,
        "m":52042288,"p":"\u00012\u00026/large.jpg",
        "r":"Hagane no Renkinjutsushi: FULLMETAL ALCHEMIST",
        "s":"In order for something to be obtained",
        "se":"1-64","u":1,"y":2009},
       {"b":"\u00013\u0002282-LY333a7emvcx.jpg","bd":"id","br":[2],
        "e":1,"f":4,"g":[1,3],"i":202282,
        "j":"Disney Twisted-Wonderland: The Animation",
        "p":"\u00014\u00021884c313.jpg",
        "r":"Disney Twisted-Wonderland: THE ANIMATION",
        "s":"The second season","se":"1-1","u":10167,"y":2027}]}
    """.trimIndent()

    @Test
    fun ringkasLive5114DanBdId() {
        val penuh = Ringkas.keTeksPenuh(cuplikanLive)
        assertTrue(penuh != null)
        val dok = JSONObject(penuh!!)
        assertEquals(431, dok.optInt("versi"))
        val judul = dok.getJSONArray("judul")
        assertEquals(2, judul.length())

        val fma = judul.getJSONObject(0)
        assertEquals(5114, fma.optInt("id"))
        // Token 1-based: awalan[1] + "6/large.jpg".
        assertEquals(
            "https://media.kitsu.app/anime/poster_images/3936/large.jpg",
            fma.optString("poster"))
        assertEquals(
            "https://artworks.thetvdb.com/banners/fanart/original/85249-1.jpg",
            fma.optString("banner"))
        assertEquals("TV", fma.optString("format"))
        assertEquals(
            listOf("Action", "Adventure", "Drama", "Fantasy"),
            List(fma.getJSONArray("genre").length()) {
                fma.getJSONArray("genre").optString(it) })
        assertEquals(
            listOf("tren", "populer"),
            List(fma.getJSONArray("baris").length()) {
                fma.getJSONArray("baris").optString(it) })
        // se rentang "1-64" mengembang penuh.
        val se = fma.getJSONArray("subEpisode")
        assertEquals(64, se.length())
        assertEquals(1, se.optInt(0))
        assertEquals(64, se.optInt(63))
        // m offset dari dasarMasuk.
        assertEquals(1798064954967L + 52042288L, fma.optLong("masukPada"))
        assertEquals(1L, fma.optLong("urutanMasuk"))
        // bd absen = English.
        assertEquals("en", fma.optString("bahasaDasar"))
        assertEquals("In order for something to be obtained",
            fma.optString("sinopsisDasar"))

        val bdId = judul.getJSONObject(1)
        assertEquals(202282, bdId.optInt("id"))
        assertEquals("id", bdId.optString("bahasaDasar"))
        assertEquals("ONA", bdId.optString("format"))
        assertEquals(10167L, bdId.optLong("urutanMasuk"))
        assertEquals(
            "https://kitsu-production-media.s3.us-west-002.backblazeb2.com" +
                "/anime/poster_image/1884c313.jpg",
            bdId.optString("poster"))
    }

    @Test
    fun ringkasPengecualianDeltaDanTokenRusak() {
        val teks = """
        {"v":2,"versi":432,"dasarMasuk":1000000000000,
         "urutanDelta":true,"awalan":["https://cdn.contoh/poster/"],
         "kamus":{"genre":[],"format":["TV"],"status":["RELEASING"],
                  "baris":[]},
         "baris":[
           {"i":10,"j":"A","p":"\u00011\u0002a.jpg","e":2,"se":[1,3],
            "f":0,"t":0,"u":100,"m":5000,"ci":99,"cr":"anilist/99",
            "bt":["anixo"],"tp":["megaplay"],"ce":[2],
            "ks":"slug-a","gv":7,"w":"#112233","ph":"PH5VBU",
            "pc":"https://cdn.contoh/pc.jpg",
            "bc":"https://cdn.contoh/bc.jpg","sembunyi":true},
           {"i":11,"j":"B","p":"\u00019\u0002rusak.jpg","e":1,"se":"1",
            "u":1,"m":6000}]}
        """.trimIndent()
        val dok = JSONObject(Ringkas.keTeksPenuh(teks)!!)
        val a = dok.getJSONArray("judul").getJSONObject(0)
        assertEquals(99, a.optInt("cadanganId"))
        assertEquals("anilist/99", a.optString("cadanganRute"))
        assertEquals("anixo",
            a.getJSONArray("bersihTambahan").optString(0))
        assertEquals("megaplay",
            a.getJSONArray("tolakPenyedia").optString(0))
        assertEquals(2, a.getJSONArray("cadanganEpisode").optInt(0))
        assertEquals("slug-a", a.optString("kompiSlug"))
        assertEquals(7, a.optInt("gambarVersi"))
        assertEquals("#112233", a.optString("warna"))
        assertEquals("PH5VBU", a.optString("placeholder"))
        assertEquals("https://cdn.contoh/pc.jpg",
            a.optString("posterCadangan"))
        assertEquals("https://cdn.contoh/bc.jpg",
            a.optString("bannerCadangan"))
        assertEquals("RELEASING", a.optString("status"))
        assertTrue(a.optBoolean("sembunyi"))
        assertEquals(listOf(1, 3),
            List(a.getJSONArray("subEpisode").length()) {
                a.getJSONArray("subEpisode").optInt(it) })
        // urutanDelta: baris kedua 100 + 1.
        val b = dok.getJSONArray("judul").getJSONObject(1)
        assertEquals(101L, b.optLong("urutanMasuk"))
        // Token di luar daftar awalan = poster kosong, bukan karangan.
        assertEquals("", b.optString("poster"))
    }

    @Test
    fun ringkasBukanV2Ditolak() {
        assertNull(Ringkas.keTeksPenuh("bukan json"))
        assertNull(Ringkas.keTeksPenuh(
            """{"v":1,"baris":[{"i":1,"j":"A"}]}"""))
        assertNull(Ringkas.keTeksPenuh("""{"v":2,"baris":[]}"""))
    }

    @Test
    fun penyiapAturanSelaluDuaBasis() {
        val utama = Katalog.basisUtama
        val cadangan = Katalog.basisCadangan
        // Aturan lama: Altare + Zerops. Zerops ditolak, domain
        // utama tidak boleh hilang, utama tetap di depan.
        assertEquals(listOf(utama, cadangan),
            Katalog.normalisasiPenyiap(listOf(
                "https://animekit.go.altare.global",
                "https://cadangan-3e18-3000.prg1.zerops.app")))
        // Varian bayangan dinormalkan sama.
        assertEquals(listOf(utama, cadangan),
            Katalog.normalisasiPenyiap(listOf(cadangan)))
        assertEquals(listOf(utama, cadangan),
            Katalog.normalisasiPenyiap(listOf(Katalog.API_UTAMA)))
        // Aturan menyebut utama sesudah cadangan: urutan aturan
        // dihormati.
        assertEquals(listOf(cadangan, utama),
            Katalog.normalisasiPenyiap(listOf(
                Katalog.API_CADANGAN, Katalog.API_UTAMA)))
        // Asing semua / kosong: bawaan utama->cadangan.
        assertEquals(listOf(utama, cadangan),
            Katalog.normalisasiPenyiap(listOf("https://jahat.contoh")))
        assertEquals(listOf(utama, cadangan),
            Katalog.normalisasiPenyiap(emptyList()))
    }

    @Test
    fun subTerjemahIkutBasisAktif() {
        val basis = Katalog.basisCadangan
        // URL Go akar /api/sub-terjemah -> basis bayangan aktif.
        assertEquals(
            "$basis/sub-terjemah?u=https%3A%2F%2Fcdn.contoh%2Fa.vtt&tl=id",
            Subtitel.normalisasiUrl(
                "https://animekit.go.altare.global/api/sub-terjemah" +
                    "?u=https%3A%2F%2Fcdn.contoh%2Fa.vtt&tl=id", basis))
        assertEquals(
            "$basis/sub-terjemah?u=x&tl=id",
            Subtitel.normalisasiUrl(
                "http://sg-sgp07.altare.global:29470/api/sub-terjemah?u=x&tl=id",
                basis))
        assertEquals(
            "${Katalog.basisUtama}/sub-terjemah?u=x&tl=id",
            Subtitel.normalisasiUrl(
                "https://api.animekit.my.id/api/sub-terjemah?u=x&tl=id",
                Katalog.basisUtama))
        // Host internal Go 127.0.0.1:18080 (belakang tunnel)
        // wajib dipindah ke basis aktif, dua bentuk jalur.
        assertEquals(
            "$basis/sub-terjemah?u=x&tl=id&sl=en",
            Subtitel.normalisasiUrl(
                "http://127.0.0.1:18080/api/sub-terjemah?u=x&tl=id&sl=en",
                basis))
        assertEquals(
            "$basis/sub-terjemah?u=x&tl=id",
            Subtitel.normalisasiUrl(
                "http://localhost:18080/sub-terjemah?u=x&tl=id", basis))
        // Host lokal bukan sub-terjemah tidak disentuh.
        assertEquals("http://127.0.0.1:8123/sub-id.vtt",
            Subtitel.normalisasiUrl("http://127.0.0.1:8123/sub-id.vtt",
                basis))
        // URL penyedia lain tidak disentuh.
        assertEquals("https://cdn.contoh/a.vtt",
            Subtitel.normalisasiUrl("https://cdn.contoh/a.vtt", basis))
        // urlTerjemahId membangun di basis yang sama.
        val hasil = Subtitel.urlTerjemahId("https://cdn.contoh/a.vtt", basis)
        assertTrue(hasil != null &&
            hasil.startsWith("$basis/sub-terjemah?u=") &&
            hasil.endsWith("&tl=id&sl=auto"))
        assertNull(Subtitel.urlTerjemahId("https://cdn.contoh/a.jpeg", basis))
    }
}
