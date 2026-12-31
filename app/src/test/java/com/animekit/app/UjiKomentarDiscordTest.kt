package com.animekit.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kunci regresi 31 Des 2026: komentar gagal terkirim karena
 * aturan Firestore live masih versi lama yang menolak semua
 * komentar, dan login Discord (token khusus, provider custom)
 * belum diterima aturan. Jangan hapus/lemahkan uji ini tanpa
 * perintah pengguna.
 */
class UjiKomentarDiscordTest {

    @Test
    fun aturanKomentarMenerimaDiscord() {
        val aturan = cariAturan().readText()
        // Ruang komentar wajib ada di aturan yang diterbitkan.
        assertTrue(aturan.contains("match /komentar/{ruang}/isi/{id}"))
        // Discord: provider custom + uid discord-<angka>.
        assertTrue(aturan.contains("== 'custom'"))
        assertTrue(aturan.contains("request.auth.uid.matches('discord-[0-9]+')"))
        // Klaim Discord nama/avatar, bukan name/picture.
        assertTrue(aturan.contains("request.auth.token.nama"))
        assertTrue(aturan.contains("request.auth.token.avatar"))
        // Profil pengguna aturan lama tidak boleh hilang.
        assertTrue(aturan.contains("match /pengguna/{uid}"))
        assertTrue(aturan.contains("match /blokir/{uid}"))
    }

    private fun cariAturan(): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val calon = File(dir, "firestore.rules")
            if (calon.isFile) return calon
            dir = dir.parentFile
        }
        throw AssertionError("firestore.rules tidak ditemukan")
    }
}
