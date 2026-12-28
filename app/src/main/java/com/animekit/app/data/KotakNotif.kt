package com.animekit.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ItemNotif(val id: Int, val episode: Int, val waktu: Long,
    val baru: Boolean,      // belum diketuk: titik pada item
    val dilihat: Boolean)   // belum dilihat: titik pada lonceng

/** Kotak masuk notifikasi episode baru, tersimpan lokal. */
object KotakNotif {
    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("kotak_notif", Context.MODE_PRIVATE)

    @Synchronized
    fun daftar(ctx: Context): List<ItemNotif> = runCatching {
        val a = JSONArray(prefs(ctx).getString("isi", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            ItemNotif(o.getInt("id"), o.getInt("ep"), o.getLong("waktu"),
                o.getBoolean("baru"), o.optBoolean("dilihat", !o.getBoolean("baru")))
        }
    }.getOrDefault(emptyList())

    private fun tulis(e: SharedPreferences.Editor, isi: List<ItemNotif>) {
        val a = JSONArray()
        isi.take(50).forEach {
            a.put(JSONObject().put("id", it.id).put("ep", it.episode)
                .put("waktu", it.waktu).put("baru", it.baru).put("dilihat", it.dilihat))
        }
        e.putString("isi", a.toString())
    }

    @Synchronized
    fun tambah(ctx: Context, id: Int, episode: Int) {
        val lama = daftar(ctx)
        if (lama.any { it.id == id && it.episode == episode }) return
        val e = prefs(ctx).edit()
        tulis(e, listOf(ItemNotif(id, episode, System.currentTimeMillis(), true, false)) + lama)
        e.apply()
    }

    @Synchronized
    fun tandaiDilihat(ctx: Context) {
        val e = prefs(ctx).edit()
        tulis(e, daftar(ctx).map { it.copy(dilihat = true) })
        e.apply()
    }

    @Synchronized
    fun tandaiDibaca(ctx: Context, id: Int, episode: Int) {
        val e = prefs(ctx).edit()
        tulis(e, daftar(ctx).map {
            if (it.id == id && it.episode == episode) it.copy(baru = false) else it })
        e.apply()
    }

    fun amati(ctx: Context, onUbah: () -> Unit): () -> Unit {
        val p = prefs(ctx)
        val pendengar = SharedPreferences.OnSharedPreferenceChangeListener { _, kunci ->
            if (kunci == "isi") onUbah()
        }
        p.registerOnSharedPreferenceChangeListener(pendengar)
        return { p.unregisterOnSharedPreferenceChangeListener(pendengar) }
    }
}
