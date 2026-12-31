package com.animekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Akun yang pernah masuk di perangkat ini, terbaru di depan.
 * Hanya data tampilan; sandi dan token tidak pernah disimpan.
 */
object RiwayatAkun {
    private fun simpanan(ctx: Context) =
        ctx.getSharedPreferences("riwayatAkun", Context.MODE_PRIVATE)

    fun daftar(ctx: Context): List<ProfilAkun> = runCatching {
        val a = JSONArray(simpanan(ctx).getString("daftar", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            ProfilAkun(o.getString("uid"), o.optString("nama"), o.optString("email"),
                o.optString("avatar"), penyedia = o.optString("penyedia"))
        }
    }.getOrDefault(emptyList())

    fun catat(ctx: Context, akun: ProfilAkun) =
        simpan(ctx, listOf(akun) + daftar(ctx).filter { it.uid != akun.uid })

    fun hapus(ctx: Context, uid: String) =
        simpan(ctx, daftar(ctx).filter { it.uid != uid })

    private fun simpan(ctx: Context, isi: List<ProfilAkun>) {
        val a = JSONArray()
        isi.take(5).forEach {
            a.put(JSONObject().put("uid", it.uid).put("nama", it.nama)
                .put("email", it.email).put("avatar", it.avatar)
                .put("penyedia", it.penyedia))
        }
        simpanan(ctx).edit().putString("daftar", a.toString()).apply()
    }
}
