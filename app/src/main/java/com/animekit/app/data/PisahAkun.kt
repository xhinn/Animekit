package com.animekit.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Data lokal dipisah per akun. Data aktif tetap di tempat lama;
 * saat akun berganti, milik akun lama dipindah ke simpanannya
 * sendiri dan milik akun baru dikembalikan. Data tamu digabung
 * ke akun berikutnya yang masuk.
 */
object PisahAkun {
    private fun utama(ctx: Context) = ctx.getSharedPreferences("animekit", Context.MODE_PRIVATE)
    private fun sinkron(ctx: Context) = ctx.getSharedPreferences("sinkronAkun", Context.MODE_PRIVATE)
    private fun simpanan(ctx: Context, uid: String) =
        ctx.getSharedPreferences("akun_$uid", Context.MODE_PRIVATE)

    private fun milikAkun(k: String) = k in setOf("progres", "favorit", "terakhir",
        "pengingat", "nisanProgres", "favoritWaktu", "kotor") || k.startsWith("nilai:")

    fun pemilik(ctx: Context): String = sinkron(ctx).getString("pemilik", "").orEmpty()

    /** [uid] kosong = tamu. */
    @Synchronized
    fun ganti(ctx: Context, uid: String) {
        val lama = pemilik(ctx)
        if (lama == uid) return
        if (lama.isNotEmpty()) {
            val tujuan = simpanan(ctx, lama).edit().clear()
            for (asal in listOf(utama(ctx), sinkron(ctx))) {
                val hapus = asal.edit()
                asal.all.filterKeys { milikAkun(it) }.forEach { (k, v) ->
                    taruh(tujuan, k, v); hapus.remove(k)
                }
                hapus.commit()
            }
            tujuan.commit()
        }
        if (uid.isNotEmpty()) {
            val asal = simpanan(ctx, uid)
            val a = utama(ctx)
            val s = sinkron(ctx)
            val ea = a.edit()
            val es = s.edit()
            asal.all.forEach { (k, v) ->
                val diSinkron = k == "nisanProgres" || k == "favoritWaktu" || k == "kotor"
                val tamu = (if (diSinkron) s else a).all[k]
                taruh(if (diSinkron) es else ea, k, gabung(k, v, tamu))
            }
            ea.commit()
            es.commit()
            asal.edit().clear().commit()
        }
        sinkron(ctx).edit().putString("pemilik", uid).commit()
        Simpanan.segarkanProgres()
    }

    /** Akun dihapus: buang data lokalnya. */
    @Synchronized
    fun lupakan(ctx: Context, uid: String) {
        if (pemilik(ctx) == uid) ganti(ctx, "")
        simpanan(ctx, uid).edit().clear().commit()
    }

    private fun gabung(k: String, akun: Any?, tamu: Any?): Any? = when {
        tamu == null -> akun
        akun is Set<*> && tamu is Set<*> -> akun + tamu
        k == "progres" || k == "favoritWaktu" || k == "nisanProgres" -> runCatching {
            val hasil = JSONObject(akun as String)
            val baru = JSONObject(tamu as String)
            baru.keys().forEach { id ->
                fun waktu(o: JSONObject) =
                    o.optJSONObject(id)?.optLong("waktu") ?: o.optLong(id)
                if (!hasil.has(id) || waktu(baru) >= waktu(hasil)) hasil.put(id, baru.get(id))
            }
            hasil.toString()
        }.getOrDefault(tamu)
        k == "kotor" -> akun == true || tamu == true
        else -> tamu
    }

    private fun taruh(e: SharedPreferences.Editor, k: String, v: Any?) {
        when (v) {
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Long -> e.putLong(k, v)
            is Boolean -> e.putBoolean(k, v)
            is Float -> e.putFloat(k, v)
            is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toSet())
        }
    }
}
