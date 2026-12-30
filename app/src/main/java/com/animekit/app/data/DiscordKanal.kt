package com.animekit.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * Server Discord Animekit: Hubungi Kami ke kanal #bantuan
 * (chat admin), Laporkan episode ke kanal #laporan.
 * Tautan langsung ke kanal, bukan tautan undang: tautan
 * undang hanya mendarat di kanal tujuan untuk anggota baru,
 * anggota lama diarahkan ke kanal terakhir yang dibuka
 * (Laporkan malah masuk #bantuan). Tautan kanal selalu
 * mendarat persis di kanal tujuan.
 * Discord tidak mendukung pesan terisi lewat tautan, jadi
 * pesan disalin ke papan klip agar ditempel di kanal tujuan.
 */
object DiscordKanal {
    const val UNDANGAN_BANTUAN =
        "https://discord.com/channels/1587774122870575233/1587774149588422818"
    const val UNDANGAN_LAPORAN =
        "https://discord.com/channels/1587774122870575233/1587774175874125886"

    /** Salin pesan, beri tahu kanal tujuan, buka Discord. */
    fun buka(ctx: Context, pesan: String, pemberitahuan: Int,
             undangan: String): Boolean {
        runCatching {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE)
                as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Animekit", pesan))
        }
        Toast.makeText(ctx, pemberitahuan, Toast.LENGTH_LONG).show()
        return runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(undangan))
                .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }.isSuccess
    }
}


