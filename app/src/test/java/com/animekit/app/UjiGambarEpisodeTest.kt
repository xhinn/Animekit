package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.uraiGambarEpisode
import com.animekit.app.data.formatDitonton
import com.animekit.app.data.uraiDitonton
import com.animekit.app.data.uraiNamaEpisode
import com.animekit.app.data.uraiNamaKitsu
import com.animekit.app.data.uraiTerjemahJudul
import com.animekit.app.data.uraiThumbnailStreaming
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Daftar episode: poster seri sama seragam semua judul,
 *  ubin nomor tidak pernah tampil. */
class UjiGambarEpisodeTest {

    @Test
    fun thumbnailAsliSajaYangLolos() {
        val o = JSONObject(
            """{"poster":"https://x/poster.jpg",
            "banner":"https://x/banner.jpg",
            "gambarEpisode":{
              "1":"https://x/ep1.jpg",
              "2":"https://x/banner.jpg",
              "3":"https://x/sama.jpg",
              "4":"https://x/sama.jpg",
              "5":"https://x/ep5.jpg"}}""")
        assertEquals(
            mapOf(1 to "https://x/ep1.jpg",
                5 to "https://x/ep5.jpg"),
            uraiGambarEpisode(o))
    }

    @Test
    fun cuplikanAsliStreamingEpisodes() {
        val a = JSONArray(
            """[{"title":"Episode 1 - A","thumbnail":"https://x/1.jpg"},
            {"title":"Episode 2 - B","thumbnail":"https://x/2.jpg"},
            {"title":"Episode 3 - C","thumbnail":"https://x/2.jpg"}]""")
        assertEquals(mapOf(1 to "https://x/1.jpg"),
            uraiThumbnailStreaming(a))
    }

    @Test
    fun judulEpisodeAsliDariStreaming() {
        val a = JSONArray(
            """[{"title":"Episode 4 - Sisa Vive","thumbnail":"https://x/4.jpg"},
            {"title":"Episode 5","thumbnail":"https://x/5.jpg"},
            {"title":"6: Wajah","thumbnail":"https://x/6.jpg"},
            {"title":"Episode 7 - Bukti - Bagian 2","thumbnail":"https://x/7.jpg"}]""")
        assertEquals(
            mapOf(4 to "Sisa Vive", 6 to "Wajah",
                7 to "Bukti - Bagian 2"),
            uraiNamaEpisode(a))
    }

    @Test
    fun judulEpisodeCadanganKitsu() {
        // Pola Black Clover Season 2: streamingEpisodes
        // kosong, judul asli ada di metadata Kitsu.
        val a = JSONArray(
            """[{"attributes":{"number":1,
              "canonicalTitle":"The Battle Begins",
              "titles":{"en":"The Battle Begins"}}},
            {"attributes":{"number":2,
              "canonicalTitle":"The Door to Hell",
              "titles":{}}},
            {"attributes":{"number":3,
              "canonicalTitle":"Episode 3","titles":{}}},
            {"attributes":{"number":4,
              "canonicalTitle":"","titles":{}}}]""")
        assertEquals(
            mapOf(1 to "The Battle Begins",
                2 to "The Door to Hell"),
            uraiNamaKitsu(a))
    }

    @Test
    fun judulKitsuBahasaJepangDanRomaji() {
        val a = JSONArray(
            """[{"attributes":{"number":1,
              "canonicalTitle":"",
              "titles":{"en_jp":"Hajimari",
                "ja_jp":"始まり"}}}]""")
        assertEquals(mapOf(1 to "Hajimari"),
            uraiNamaKitsu(a))
        assertEquals(mapOf(1 to "始まり"),
            uraiNamaKitsu(a, "ja"))
    }

    @Test
    fun uraiTerjemahanJudulEpisode() {
        assertEquals(
            listOf("Sampai jumpa sepulang sekolah",
                "Mereka Semua Hewan!"),
            uraiTerjemahJudul(
                """[["Sampai jumpa sepulang sekolah","en"],
                ["Mereka Semua Hewan!","en"]]""", 2))
        assertEquals(listOf("Halo"),
            uraiTerjemahJudul("""["Halo"]""", 1))
    }

    @Test
    fun hitunganDitontonDanFormatMata() {
        val o = JSONObject(
            """{"ok":true,"episode":{"4":16,"5":0,"x":9,"6":-1}}""")
        assertEquals(mapOf(4 to 16L, 5 to 0L), uraiDitonton(o))
        assertEquals("16", formatDitonton(16))
        assertEquals("1,2 rb", formatDitonton(1234))
        assertEquals("2 rb", formatDitonton(2000))
        assertEquals("3,4 jt", formatDitonton(3_400_000))
    }

    @Test
    fun ubinSelaluPosterSeriSeragam() {
        val j = Judul(id = 1, judul = "Apa Pun",
            poster = "p", banner = "b",
            gambarEpisode = mapOf(1 to "https://x/ep1.jpg"),
            episode = 500, subEpisode = (1..500).toList())
        // Ada/tidak ada thumbnail, semua episode poster sama.
        assertEquals("p", j.gambarUbinEpisode())
        val tanpaPoster = j.copy(poster = "",
            posterCadangan = "pc")
        assertEquals("pc", tanpaPoster.gambarUbinEpisode())
    }
}

