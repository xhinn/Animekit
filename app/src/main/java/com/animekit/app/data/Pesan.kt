package com.animekit.app.data

import android.content.Context

// Galat unduhan berkunci stabil: pesan tersimpan tidak terikat
// bahasa saat dibuat dan tidak terikat resource id antar-build.
// Bentuk tersimpan: "res:<kunci>\u001f<i:403|s:teks|g:<galat>>"
// Galat bersarang (sebab di dalam sebab) memakai pemisah \u001e
// supaya tidak bertabrakan dengan pemisah luar; kedalaman yang
// dipakai aplikasi maks 2 (verifikasi/folder + sebabnya).
// Pesan lama teks polos tetap ditampilkan apa adanya (jujur).
class GalatUnduh(val kunci: String, vararg val argumen: Any) :
    Exception("$kunci ${argumen.joinToString(" ")}") {
    fun tersimpan(): String = encodeDengan("\u001f")
    internal fun encodeDengan(pemisah: String): String =
        "res:" + kunci + pemisah + argumen.joinToString(pemisah) { a ->
            when (a) {
                is Int, is Long -> "i:$a"
                is GalatUnduh -> "g:" + a.encodeDengan("\u001e")
                else -> "s:$a"
            }
        }
}

object Pesan {
    fun encode(kunci: String, vararg argumen: Any): String =
        GalatUnduh(kunci, *argumen).tersimpan()

    fun tampil(ctx: Context, tersimpan: String): String =
        tampilDengan(ctx, tersimpan, "\u001f")

    private fun tampilDengan(ctx: Context, tersimpan: String,
                             pemisah: String): String {
        if (!tersimpan.startsWith("res:")) return tersimpan
        val bagian = tersimpan.removePrefix("res:").split(pemisah)
        val kunci = bagian.firstOrNull().orEmpty()
        val id = ctx.resources.getIdentifier(kunci, "string",
            ctx.packageName)
        if (id == 0) return tersimpan
        val args: List<Any> = bagian.drop(1).filter { it.isNotEmpty() }.map { a ->
            when {
                a.startsWith("i:") ->
                    a.removePrefix("i:").toLongOrNull() ?: 0L
                a.startsWith("g:") ->
                    tampilDengan(ctx, a.removePrefix("g:"), "\u001e")
                a.startsWith("s:") -> a.removePrefix("s:")
                else -> a
            }
        }
        return runCatching {
            if (args.isEmpty()) ctx.getString(id)
            else ctx.getString(id, *args.toTypedArray())
        }.getOrElse { tersimpan }
    }
}
