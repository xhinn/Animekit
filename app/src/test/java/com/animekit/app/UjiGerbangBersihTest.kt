package com.animekit.app

import androidx.media3.common.util.UnstableApi
import com.animekit.app.data.Calon
import com.animekit.app.data.Sumber
import com.animekit.app.pemutar.Kualitas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Gerbang bersih mutlak: calon tidak bersih / sub menempel
 * tidak pernah menang di pindah keluarga beda maupun pindah
 * demi ember manual, walau selaras dan kualitasnya cocok.
 * Tanpa calon bersih hasilnya null (gagal jujur), bukan
 * cadangan menempel.
 */
@UnstableApi
class UjiGerbangBersihTest {

    private fun calon(
        url: String,
        penyedia: String,
        bersih: Boolean,
        selaras: Boolean = true,
        subMenempel: Boolean = false,
        dub: Boolean = false,
    ) = Calon(
        url = url, referer = "", label = "",
        kualitas = listOf(1080, 720, 480),
        dub = dub, penyedia = penyedia,
        bersih = bersih, selaras = selaras,
        subMenempel = subMenempel,
    )

    @Test
    fun bedaKeluargaHanyaBersih() {
        val daftar = listOf(
            calon("https://a/1", "s1", bersih = true),
            // Keluarga beda tetapi tidak bersih: dilewati.
            calon("https://b/2", "s3", bersih = false),
            // Keluarga beda, bersih, tetapi menempel: dilewati.
            calon("https://c/3", "s4", bersih = true,
                subMenempel = true),
            // Keluarga beda bersih selaras: ini yang menang.
            calon("https://d/4", "s3", bersih = true),
        )
        assertEquals(3, Sumber.indeksBedaKeluarga(
            daftar, mulai = 1, penyediaGagal = "s1") { true })
    }

    @Test
    fun bedaKeluargaTanpaBersihNull() {
        val daftar = listOf(
            calon("https://a/1", "s1", bersih = true),
            calon("https://b/2", "s3", bersih = false),
            calon("https://c/3", "s4", bersih = false,
                selaras = false),
        )
        assertNull(Sumber.indeksBedaKeluarga(
            daftar, mulai = 1, penyediaGagal = "s1") { true })
    }

    @Test
    fun bedaKeluargaBersihTidakSelarasCadanganTerakhir() {
        // Bersih tetapi belum selaras masih boleh jadi
        // cadangan keluarga beda; tidak bersih tidak boleh.
        val daftar = listOf(
            calon("https://a/1", "s1", bersih = true),
            calon("https://b/2", "s3", bersih = false),
            calon("https://c/3", "s4", bersih = true,
                selaras = false),
        )
        assertEquals(2, Sumber.indeksBedaKeluarga(
            daftar, mulai = 1, penyediaGagal = "s1") { true })
    }

    @Test
    fun calonUntukEmberHanyaBersihSelaras() {
        val daftar = listOf(
            calon("https://a/1", "s1", bersih = true),
            calon("https://b/2", "s3", bersih = false),
            calon("https://c/3", "s4", bersih = true,
                subMenempel = true),
            calon("https://d/4", "s3", bersih = true,
                selaras = false),
        )
        // Indeks kini 0 tidak punya ember? Punya: tetap 0.
        assertEquals(0, Kualitas.calonUntuk(daftar, 720, 0))
        // Tanpa calon kini yang cocok dan tanpa bersih
        // selaras lain: null, bukan calon kotor.
        val tanpaKini = listOf(
            calon("https://b/2", "s3", bersih = false),
            calon("https://c/3", "s4", bersih = true,
                subMenempel = true),
        )
        assertNull(Kualitas.calonUntuk(tanpaKini, 720, 5))
    }
}
