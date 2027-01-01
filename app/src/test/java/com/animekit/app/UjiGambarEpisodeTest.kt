package com.animekit.app

import com.animekit.app.data.Judul
import com.animekit.app.data.uraiGambarEpisode
import com.animekit.app.data.formatDitonton
import com.animekit.app.data.uraiDitonton
import com.animekit.app.data.uraiDurasiDetik
import com.animekit.app.data.durasiPlaylistDetik
import com.animekit.app.data.uraiThumbnailStreaming
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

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

    @Test
    fun durasiAniListMenitJadiDetik() {
        assertEquals(1200, uraiDurasiDetik(JSONObject("""{"duration":20}""")))
        assertEquals(0, uraiDurasiDetik(JSONObject("""{"duration":null}""")))
        assertEquals(0, uraiDurasiDetik(JSONObject("{}")))
    }

    @Test
    fun durasiPlaylistDariExtinf() {
        // Pola Daxia: 241 segmen, total 1201,4 detik = 20 mnt.
        val daftar = "#EXTM3U\n#EXTINF:5.0,\na.ts\n#EXTINF:1196.4,\nb.ts\n"
        assertEquals(1201, durasiPlaylistDetik(daftar))
        assertEquals(0, durasiPlaylistDetik("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\n720/index.m3u8\n"))
        assertEquals(0, durasiPlaylistDetik(""))
    }

    @Test
    fun durasiTidakTampilDiBarisEpisode() {
        // Batal tampilan durasi 2027-01-01: overlay Detail dan
        // panel episode pemutar tanpa label menit; EP+mata tetap.
        val detail = File(
            "src/main/java/com/animekit/app/ui/LayarDetail.kt")
            .readText()
        val putar = File(
            "src/main/java/com/animekit/app/pemutar/LayarPutar.kt")
            .readText()
        assertEquals(false, "menit_jumlah" in detail)
        assertEquals(false, "menit_singkat" in putar)
        assertEquals(true, "\"EP \$ep\"" in detail)
        assertEquals(true, "Icons.Outlined.Visibility" in detail)
    }
}
