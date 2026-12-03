package com.animekit.app.config

import android.content.Context
import com.animekit.app.sumber.HttpKlien
import org.json.JSONArray
import org.json.JSONObject

/**
 * Model berkas konfigurasi jauh "server.json" (versi 2).
 *
 * Seluruh alamat sumber dan aturan ambil datang dari berkas ini, BUKAN dari kode.
 * Situs pindah alamat / ganti nama kunci -> cukup ubah berkas ini di cermin,
 * aplikasi tidak perlu diperbarui.
 */
data class SumberCfg(
    val id: String,
    val nama: String,
    val baseUrl: String,
    val bentuk: String,
    val prioritas: Int
)

/** Nama-nama kunci token Kuramanime — nilainya dibaca dari konfigurasi. */
data class AturanKuramanime(
    val kunciAuth: String,
    val kunciKey: String,
    val kunciParamServer: String,
    val kunciParamToken: String,
    val kunciPrefixAuth: String,
    val kunciToken: String,
    val serverDidukung: List<String>
)

data class Pintu(
    val versi: Int,
    val cermin: List<String>,
    val sumber: List<SumberCfg>,
    val aturanKuramanime: AturanKuramanime?,
    val pindahOtomatis: Boolean,
    /** URL dasar dapur video (server /video) — null = lapisan dapur dilewati. */
    val serverVideo: String?,
    /** URL dasar buku catatan (Worker /ambil + /simpan) — null = lapisan catatan dilewati. */
    val cacheVideo: String?,
    /**
     * URL dasar animekit-api (Cloudflare Pages Functions) — WAJIB untuk
     * tahap uji ini (perintah "Jangan ada cadangan"): aplikasi HANYA bicara
     * ke API. Null = tidak ada sumber sama sekali — aplikasi kosong dan
     * tidak bisa memutar apa-apa. Ditulis ke server.json sesudah API
     * ter-deploy ("apiUrl": "https://animekit-api.pages.dev").
     */
    val apiUrl: String?,
    /** Token bot Telegram (dari server.json, bukan dari kode) — null = lapisan Telegram dilewati. */
    val telegramToken: String?,
    /** ID channel Telegram tempat pesan tautan ditulis — null = lapisan Telegram dilewati. */
    val telegramChannel: String?,
    /** Mode uji: true = HANYA Telegram yang dipakai, tanpa cadangan apa pun. */
    val ujiTelegramSaja: Boolean = false
) {
    fun sumberUtama(): SumberCfg? =
        sumber.filter { it.id == "kuramanime" }.minByOrNull { it.prioritas }
            ?: sumber.minByOrNull { it.prioritas }
}

/** Ubah teks JSON server.json menjadi model. Melempar bila bentuknya rusak. */
fun parseServer(teks: String): Pintu {
    val akar = JSONObject(teks)

    val cermin = mutableListOf<String>()
    val arrCermin = akar.optJSONArray("cermin_konfigurasi") ?: JSONArray()
    for (i in 0 until arrCermin.length()) {
        val alamat = arrCermin.optString(i)
        if (alamat.isNotBlank()) cermin.add(alamat)
    }

    val sumber = mutableListOf<SumberCfg>()
    val arrSumber = akar.optJSONArray("sumber") ?: JSONArray()
    for (i in 0 until arrSumber.length()) {
        val o = arrSumber.optJSONObject(i) ?: continue
        val base = o.optString("baseUrl")
        if (base.isBlank()) continue
        sumber.add(
            SumberCfg(
                id = o.optString("id"),
                nama = o.optString("nama", o.optString("id")),
                baseUrl = base.trimEnd('/'),
                bentuk = o.optString("bentuk"),
                prioritas = o.optInt("prioritas", 99)
            )
        )
    }

    var aturan: AturanKuramanime? = null
    val oAturan = akar.optJSONObject("aturan")?.optJSONObject("kuramanime")
    if (oAturan != null) {
        val server = mutableListOf<String>()
        val arrServer = oAturan.optJSONArray("serverDidukung") ?: JSONArray()
        for (i in 0 until arrServer.length()) server.add(arrServer.optString(i))
        aturan = AturanKuramanime(
            kunciAuth = oAturan.optString("kunciAuth"),
            kunciKey = oAturan.optString("kunciKey"),
            kunciParamServer = oAturan.optString("kunciParamServer"),
            kunciParamToken = oAturan.optString("kunciParamToken"),
            kunciPrefixAuth = oAturan.optString("kunciPrefixAuth"),
            kunciToken = oAturan.optString("kunciToken"),
            serverDidukung = server
        )
    }

    val global = akar.optJSONObject("aturan_global")
    // Alamat dapur + buku catatan + Telegram: kolom opsional; bila tidak ada
    // di server.json, nilainya null dan lapisan itu dilewati.
    return Pintu(
        versi = akar.optInt("versi", 0),
        cermin = cermin,
        sumber = sumber.sortedBy { it.prioritas },
        aturanKuramanime = aturan,
        pindahOtomatis = global?.optBoolean("pindah_otomatis", true) ?: true,
        serverVideo = akar.optString("serverVideo").trim().ifBlank { null },
        cacheVideo = akar.optString("cacheVideo").trim().ifBlank { null },
        apiUrl = akar.optString("apiUrl").trim().trimEnd('/').ifBlank { null },
        telegramToken = akar.optString("telegramToken").trim().ifBlank { null },
        telegramChannel = akar.optString("telegramChannel").trim().ifBlank { null },
        ujiTelegramSaja = akar.optBoolean("ujiTelegramSaja", false)
    )
}

object KonfigurasiPintu {

    /**
     * Daftar cermin AWAL yang ditanam di aplikasi — hanya dipakai untuk mengambil
     * server.json pertama kali. Sesudah konfigurasi terbaca, daftar cermin dari
     * berkas itulah yang dipakai pada pengambilan berikutnya.
     */
    val CERMIN_BOOTSTRAP = listOf(
        "https://raw.githubusercontent.com/xhinn/data-aplikasi/main/server.json",
        "https://huggingface.co/datasets/Adityaan/fxymph9nl8qv/resolve/main/konfigurasi/server.json",
        "https://gitlab.com/adiyth-projects-group/animeid-pintu/-/raw/main/server.json"
    )

    @Volatile
    private var terakhir: Pintu? = null

    fun kini(): Pintu? = terakhir

    /**
     * Muat konfigurasi: coba tiap cermin berurutan; yang berhasil diparse menjadi
     * salinan sehat baru dan disimpan di HP. Bila semua cermin gagal, pakai salinan
     * sehat terakhir dari HP. Melempar hanya bila belum pernah ada salinan sehat.
     */
    suspend fun muat(konteks: Context): Pintu {
        val toko = TokoLokal(konteks)
        val daftarCermin = terakhir?.cermin?.takeIf { it.isNotEmpty() } ?: CERMIN_BOOTSTRAP
        for (alamat in daftarCermin) {
            try {
                val teks = HttpKlien.ambilTeks(alamat)
                val server = parseServer(teks)
                if (server.sumber.isEmpty()) continue
                toko.simpanKonfigurasi(teks)
                terakhir = server
                return server
            } catch (e: Exception) {
                // Cermin ini gagal — coba cermin berikutnya.
            }
        }
        val cache = toko.bacaKonfigurasi()
        if (cache != null) {
            try {
                val server = parseServer(cache)
                terakhir = server
                return server
            } catch (e: Exception) {
                // Salinan rusak; lanjut ke pelemparan di bawah.
            }
        }
        throw IllegalStateException("Konfigurasi tidak bisa diambil dari semua cermin dan belum ada salinan di HP.")
    }
}
