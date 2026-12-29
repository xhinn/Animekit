package com.animekit.app

import com.animekit.app.data.ArtefakStatis
import com.animekit.app.data.BlurhashKecil
import com.animekit.app.data.GambarHD
import com.animekit.app.data.Judul
import com.animekit.app.data.ManifestStatis
import com.animekit.app.data.cariLokalStatis
import com.animekit.app.data.gabungShardStatis
import com.animekit.app.data.selesaikanUrlStatis
import com.animekit.app.data.shardBerubahStatis
import com.animekit.app.data.uraiBundleSubStatis
import com.animekit.app.data.uraiIndeksStatis
import com.animekit.app.data.uraiManifestStatis
import com.animekit.app.data.uraiRailsStatis
import com.animekit.app.data.uraiShardStatis
import com.animekit.app.data.urutanCerminStatis
import com.animekit.app.data.verifikasiHashStatis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

/** Katalog statis immutable: manifest/shard/hash/cermin/
 *  Cari lokal offline/bundle sub/varian poster. */
class UjiStatisTest {

    private fun sha256(isi: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(isi)
            .joinToString("") { "%02x".format(it) }

    @Test fun manifestKontrakTerurai() {
        val m = uraiManifestStatis(
            """{"versi":627,"waktu":1790000000000,
            "shard":[{"nama":"s0","hash":"abc","url":"/statis/a/abc.json","byte":123,"judul":40},
                     {"nama":"s1","hash":"def","url":"/statis/a/def.json.gz","byte":99,"judul":41}],
            "rails":{"nama":"rails","hash":"r1","url":"/statis/a/r1.json","byte":10},
            "indeks":[{"nama":"i0","hash":"i1","url":"/statis/a/i1.json","byte":10}],
            "subPopuler":[{"id":7,"episode":0,"bahasa":"id","hash":"b1","url":"/statis/a/b1.json","byte":10}],
            "pages":"https://contoh.pages.dev"}""")
        assertNotNull(m)
        assertEquals(627, m!!.versi)
        assertEquals(2, m.shard.size)
        assertEquals(40, m.shard[0].judul)
        assertEquals(1, m.rails.size)
        assertEquals(1, m.indeks.size)
        assertEquals(7, m.subPopuler[0].id)
        assertEquals(listOf("https://contoh.pages.dev"), m.cermin)
    }

    @Test fun manifestRusakDitolak() {
        assertNull(uraiManifestStatis("{}"))
        assertNull(uraiManifestStatis(
            """{"versi":1,"shard":[]}"""))
        assertNull(uraiManifestStatis("bukan json"))
    }

    @Test fun hanyaShardBerubahDiunduh() {
        val manifest = ManifestStatis(versi = 2, shard = listOf(
            ArtefakStatis(nama = "s0", hash = "aaa", url = "/statis/a/aaa.json"),
            ArtefakStatis(nama = "s1", hash = "bbb", url = "/statis/a/bbb.json"),
            ArtefakStatis(nama = "s2", hash = "ccc", url = "/statis/a/ccc.json"),
        ))
        val berubah = shardBerubahStatis(
            manifest, setOf("aaa", "ccc"))
        assertEquals(listOf("s1"), berubah.map { it.nama })
        assertTrue(shardBerubahStatis(
            manifest, setOf("aaa", "bbb", "ccc")).isEmpty())
    }

    @Test fun hashArtefakDiverifikasi() {
        val isi = "shard katalog".toByteArray()
        assertTrue(verifikasiHashStatis(isi, sha256(isi)))
        assertTrue(verifikasiHashStatis(
            isi, "sha256:" + sha256(isi).uppercase()))
        assertFalse(verifikasiHashStatis(
            "rusak".toByteArray(), sha256(isi)))
        assertFalse(verifikasiHashStatis(isi, ""))
        assertFalse(verifikasiHashStatis(isi, "bukan-hash"))
    }

    @Test fun cerminUtamaDuluCadanganDeterministik() {
        val cermin = listOf(
            "https://cdn.animekit.my.id",
            "https://api.animekit.my.id",
            "https://api2.animekit.my.id",
            "https://api3.animekit.my.id",
            "https://api4.animekit.my.id",
            "https://api5.animekit.my.id")
        val a = urutanCerminStatis("hash-shard-1", cermin)
        val b = urutanCerminStatis("hash-shard-1", cermin)
        assertEquals(a, b)
        assertEquals("https://cdn.animekit.my.id", a.first())
        assertEquals(cermin.toSet(), a.toSet())
        // Kunci berbeda boleh mulai cadangan berbeda, utama tetap.
        for (k in listOf("x", "y", "z", "shard-9")) {
            assertEquals("https://cdn.animekit.my.id",
                urutanCerminStatis(k, cermin).first())
        }
    }

    @Test fun urlArtefakDiselesaikanPerCermin() {
        assertEquals(
            "https://cdn.animekit.my.id/statis/a/abc.json",
            selesaikanUrlStatis("/statis/a/abc.json",
                "https://cdn.animekit.my.id"))
        assertEquals(
            "https://api.animekit.my.id/statis/a/abc.json",
            selesaikanUrlStatis("a/abc.json",
                "https://api.animekit.my.id/"))
        assertEquals("https://lain.example/x.json",
            selesaikanUrlStatis("https://lain.example/x.json",
                "https://cdn.animekit.my.id"))
        assertEquals("", selesaikanUrlStatis("",
            "https://cdn.animekit.my.id"))
    }

    private fun judulJson(id: Int, judul: String) =
        """{"id":$id,"judul":"$judul","romaji":"$judul romaji",
        "poster":"https://img.example/p$id.jpg","episode":12,
        "subEpisode":[1,2,3],"genre":["Action"],
        "sinopsisDasar":"An English synopsis for title $id.",
        "bahasaDasar":"en","status":"airing"}"""

    @Test fun shardFormatPenuhDanGzipTerurai() {
        val teks = """{"versi":627,"judul":[${judulJson(1, "Alpha")},
            ${judulJson(2, "Beta")}]}"""
        val daftar = uraiShardStatis(teks)
        assertEquals(listOf(1, 2), daftar.map { it.id })
        assertEquals("An English synopsis for title 1.",
            daftar[0].sinopsisDasar)
        // Gzip artefak dibuka sebelum urai.
        val keluar = ByteArrayOutputStream()
        GZIPOutputStream(keluar).use {
            it.write(teks.toByteArray())
        }
        val dibuka = String(
            com.animekit.app.data.bukaKompresiStatis(
                keluar.toByteArray()), Charsets.UTF_8)
        assertEquals(2, uraiShardStatis(dibuka).size)
        // Shard rusak/kosong tidak mengarang judul.
        assertTrue(uraiShardStatis("{}").isEmpty())
        assertTrue(uraiShardStatis("[]").isEmpty())
    }

    @Test fun gabungShardRailsDanLabel() {
        fun j(id: Int) = Judul(id = id, judul = "Judul $id",
            poster = "p$id", episode = 1, subEpisode = listOf(1))
        val rails = uraiRailsStatis(
            """{"tren":[3,1],"populer":[2]}""")
        val daftar = gabungShardStatis(
            listOf(listOf(j(1), j(2)), listOf(j(3), j(2))), rails)
        // Ganda dibuang, urutan rails di depan.
        assertEquals(listOf(3, 1, 2), daftar.map { it.id })
        assertTrue("tren" in daftar[0].baris)
        assertTrue("populer" in daftar[2].baris)
    }

    @Test fun cariLokalOfflineDenganIndeks() {
        fun j(id: Int, judul: String, sembunyi: Boolean = false) =
            Judul(id = id, judul = judul, poster = "p$id",
                episode = 1, subEpisode = listOf(1),
                genre = listOf("Action"), sembunyi = sembunyi)
        val daftar = listOf(
            j(1, "Attack on Titan"),
            j(2, "Titan Quest"),
            j(3, "Attack Hidden", sembunyi = true),
            j(4, "Frieren"))
        val indeks = uraiIndeksStatis(
            """{"attack":[1,3],"titan":[1,2],"frieren":[4]}""")
        assertEquals(listOf(1),
            cariLokalStatis(daftar, "attack titan", indeks)
                .map { it.id })
        assertEquals(listOf(1, 2),
            cariLokalStatis(daftar, "titan", indeks).map { it.id })
        // Tanpa indeks pun lokal dari judul/genre.
        assertEquals(listOf(4),
            cariLokalStatis(daftar, "frieren").map { it.id })
        assertTrue(cariLokalStatis(daftar, "zzz", indeks).isEmpty())
        assertTrue(cariLokalStatis(daftar, "").isEmpty())
    }

    @Test fun bundleSubFinalPerEpisode() {
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHalo\n"
        assertEquals(vtt, uraiBundleSubStatis(vtt, 1))
        val peta = """{"id":7,"bahasa":"id","episode":
            {"1":${org.json.JSONObject.quote(vtt)}}}"""
        assertEquals(vtt, uraiBundleSubStatis(peta, 1))
        assertNull(uraiBundleSubStatis(peta, 2))
        val cue = """{"episode":3,"cue":[
            {"mulaiMs":1000,"selesaiMs":2500,"teks":"Halo dunia"}]}"""
        val hasil = uraiBundleSubStatis(cue, 3)
        assertNotNull(hasil)
        assertTrue(hasil!!.startsWith("WEBVTT"))
        assertTrue("Halo dunia" in hasil)
        assertNull(uraiBundleSubStatis("{}", 1))
    }

    @Test fun varianPosterPersisUkuranKartu() {
        val anilist =
            "https://s4.anilist.co/file/anilistcdn/media/anime/cover/extraLarge/bx1.jpg"
        assertTrue(GambarHD.varianPersis(anilist, 200)
            .contains("/cover/medium/"))
        assertTrue(GambarHD.varianPersis(anilist, 400)
            .contains("/cover/large/"))
        assertTrue(GambarHD.varianPersis(anilist, 900)
            .contains("/cover/extraLarge/"))
        val kitsu =
            "https://media.kitsu.app/anime/poster_images/1/large.jpg"
        assertTrue(GambarHD.varianPersis(kitsu, 200)
            .endsWith("/medium.jpg"))
        assertTrue(GambarHD.varianPersis(kitsu, 372)
            .endsWith("/medium.jpg"))
        assertTrue(GambarHD.varianPersis(kitsu, 500)
            .endsWith("/large.jpg"))
        // Kandidat kartu: persis dulu, asal tetap cadangan.
        val kandidat = GambarHD.kandidatUkuran(kitsu, false, 200)
        assertTrue(kandidat.first().endsWith("/medium.jpg"))
        assertTrue(kandidat.any { it.endsWith("/large.jpg") })
        // Penuh/hero tidak diperkecil.
        assertEquals(GambarHD.kandidat(kitsu, true),
            GambarHD.kandidatUkuran(kitsu, true, 200))
    }

    @Test fun blurhashPlaceholderTerdekode() {
        // Contoh blurhash sah 4x3 komponen.
        val hasil = BlurhashKecil.dekode(
            "LEHV6nWB2yk8pyo0adR*.7kCMdnj", 8, 8)
        assertNotNull(hasil)
        assertEquals(64, hasil!!.third.size)
        assertNull(BlurhashKecil.dekode(""))
        assertNull(BlurhashKecil.dekode("bukan blurhash!"))
        assertNull(BlurhashKecil.dekode("#RRGGBB"))
    }
}
