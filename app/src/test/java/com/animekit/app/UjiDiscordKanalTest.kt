package com.animekit.app

import com.animekit.app.data.DiscordKanal
import com.animekit.app.data.avatarBawaanDiscord
import com.animekit.app.data.urlMasukDiscord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kunci regresi 30 Des 2026: Hubungi Kami chat admin di
 * kanal #bantuan dan Laporkan episode ke kanal #laporan
 * server Discord Animekit, bukan Telegram lagi.
 * Jangan hapus/lemahkan uji ini tanpa perintah pengguna.
 */
class UjiDiscordKanalTest {

    @Test
    fun undanganDiscordTetap() {
        // Tautan langsung per kanal (bukan undang, anggota lama
        // diarahkan ke kanal terakhir): bantuan dan laporan beda,
        // jangan kembali ke satu tautan server.
        assertEquals("https://discord.com/channels/1587774122870575233/1587774149588422818",
            DiscordKanal.UNDANGAN_BANTUAN)
        assertEquals("https://discord.com/channels/1587774122870575233/1587774175874125886",
            DiscordKanal.UNDANGAN_LAPORAN)
    }

    @Test
    fun kabelHubungiDanLaporkanTidakHilang() {
        val lain = cari("ui/LayarLain.kt").readText()
        assertTrue(lain.contains("DiscordKanal.buka"))
        assertTrue(lain.contains("R.string.pesan_discord_bantuan"))
        assertTrue(lain.contains("R.string.pesan_bantuan"))
        assertTrue(lain.contains("UNDANGAN_BANTUAN"))
        val putar = cari("pemutar/LayarPutar.kt").readText()
        assertTrue(putar.contains("DiscordKanal.buka"))
        assertTrue(putar.contains("R.string.pesan_discord_laporan"))
        assertTrue(putar.contains("R.string.pesan_lapor"))
        assertTrue(putar.contains("UNDANGAN_LAPORAN"))
        // Telegram tidak boleh kembali di dua jalur ini.
        assertFalse(lain.contains("t.me/"))
        assertFalse(putar.contains("t.me/"))
    }

    @Test
    fun masukDiscordLangsungTanpaApiDulu() {
        // Ketuk Discord langsung membuka discord.com, bukan
        // singgah halaman api dulu (keluhan HP 30 Des 2026).
        val url = urlMasukDiscord("negara-uji_123456")
        assertTrue(url.startsWith("https://discord.com/oauth2/authorize?"))
        assertTrue(url.contains("client_id=1587748430015500464"))
        assertTrue(url.contains("scope=identify+email"))
        assertTrue(url.contains("state=negara-uji_123456"))
        assertFalse(url.contains("/api/discord/mulai"))
        // Nama/foto Discord wajib disimpan lokal per uid supaya
        // Akun tidak tampil kosong sesudah masuk.
        val akun = cari("data/AkunGoogle.kt").readText()
        assertTrue(akun.contains("simpanDiscord(ctx, profilDiscord)"))
        assertTrue(akun.contains("gabungDiscord(ctx, profilDari"))
        assertFalse(akun.contains("api.animekit.my.id/api/discord/mulai"))
        // Discord tidak boleh kena label email belum terverifikasi.
        assertTrue(akun.contains("u.isEmailVerified ||"))
        assertTrue(akun.contains("u.uid.startsWith(\"discord-\")"))
        assertTrue(avatarBawaanDiscord("discord-1587774122870575233")
            .startsWith("https://cdn.discordapp.com/embed/avatars/"))
    }

    private fun cari(relatif: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            for (calon in listOf(
                File(dir, "src/main/java/com/animekit/app/$relatif"),
                File(dir, "app/src/main/java/com/animekit/app/$relatif"),
            )) if (calon.isFile) return calon
            dir = dir.parentFile
        }
        throw AssertionError("$relatif tidak ditemukan")
    }
}



