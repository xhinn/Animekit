package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.uraiGambarEpisode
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
