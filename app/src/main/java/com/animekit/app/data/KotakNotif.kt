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
    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("kotak_notif", Context.MODE_PRIVATE)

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

    /** Catat episode baru untuk Daftar Saya dan pengingat. Pertemuan
     *  pertama dengan favorit hanya jadi patokan, bukan notifikasi. */
    @Synchronized
    fun periksa(ctx: Context, katalog: List<Judul>) {
        val favorit = Simpanan.favorit(ctx)
        val pengingat = Simpanan.pengingat(ctx)
        val p = prefs(ctx)
        val e = p.edit()
        var isi = daftar(ctx)
        katalog.filter { !it.sembunyi && (it.id in favorit || it.id in pengingat) }
            .forEach { j ->
                // Gerbang: hanya episode layak terbukti, daftar
            // kosong tidak mengarang episode 1.
            val kini = j.episodeTampil.maxOrNull()
                ?.let { j.episodeLayakAtauNull(it) }
                ?: return@forEach
                val kunci = "ep_${j.id}"
                val lama = p.getInt(kunci, 0)
                if (kini <= lama) return@forEach
                if (perluKabariEpisode(j.id in pengingat, lama, kini))
                    isi = listOf(ItemNotif(j.id, kini, System.currentTimeMillis(), true, false)) + isi
                e.putInt(kunci, kini)
            }
        tulis(e, isi)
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

    /** Panggil [ubah] tiap isi berubah; kembaliannya melepas pengamat. */
    fun amati(ctx: Context, ubah: () -> Unit): () -> Unit {
        val p = prefs(ctx)
        val pengamat = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> ubah() }
        p.registerOnSharedPreferenceChangeListener(pengamat)
        return { p.unregisterOnSharedPreferenceChangeListener(pengamat) }
    }
}
