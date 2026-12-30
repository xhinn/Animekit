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
 * Tautan undang permanen membuka server; Discord tidak
 * mendukung pesan terisi lewat tautan, jadi pesan disalin
 * ke papan klip agar ditempel di kanal tujuan.
 */
object DiscordKanal {
    const val UNDANGAN = "https://discord.gg/ecyngPjEDh"

    /** Salin pesan, beri tahu kanal tujuan, buka Discord. */
    fun buka(ctx: Context, pesan: String, pemberitahuan: Int): Boolean {
        runCatching {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE)
                as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Animekit", pesan))
        }
        Toast.makeText(ctx, pemberitahuan, Toast.LENGTH_LONG).show()
        return runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UNDANGAN))
                .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }.isSuccess
    }
}
