package com.animekit.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

// Pemeriksa pembaruan aplikasi. Berkas kecil di web resmi
// memuat kode versi terbaru, ukuran, sidik jari, dan alamat
// APK universal. Nomor versi tidak pernah ditampilkan.
data class InfoPembaruan(
    val versionCode: Int,
    val ukuran: Long,
    val sha256: String,
    val alamatApk: String,
)

object Pembaruan {
    private const val ALAMAT_INFO = "https://animekit.my.id/update.json"
    private const val KUNCI_TUNDA = "pembaruan_ditunda_ms"
    const val TUNDA_MS = 24L * 60 * 60 * 1000

    private val klien by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    fun uraiInfo(teks: String): InfoPembaruan? = try {
        val o = JSONObject(teks)
        val info = InfoPembaruan(
            versionCode = o.optInt("versionCode", 0),
            ukuran = o.optLong("ukuran", 0),
            sha256 = o.optString("sha256").lowercase(),
            alamatApk = o.optString("apk"),
        )
        info.takeIf {
            it.versionCode > 0 && it.ukuran > 0 &&
                it.sha256.length == 64 &&
                it.alamatApk.startsWith("https://animekit.my.id/")
        }
    } catch (_: Exception) {
        null
    }

    fun perluPembaruan(info: InfoPembaruan?, versionCodeKini: Int): Boolean =
        info != null && info.versionCode > versionCodeKini

    fun bolehTampil(ditundaMs: Long, kiniMs: Long): Boolean =
        kiniMs - ditundaMs >= TUNDA_MS

    fun versionCodeKini(ctx: Context): Int = try {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    } catch (_: Exception) {
        0
    }

    suspend fun periksa(ctx: Context): InfoPembaruan? {
        val prefs = ctx.getSharedPreferences("animekit", Context.MODE_PRIVATE)
        if (!bolehTampil(prefs.getLong(KUNCI_TUNDA, 0), System.currentTimeMillis()))
            return null
        val info = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url(ALAMAT_INFO)
                    .header("Cache-Control", "no-cache").build()
                klien.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else uraiInfo(resp.body?.string().orEmpty())
                }
            } catch (_: Exception) {
                null
            }
        }
        return info?.takeIf { perluPembaruan(it, versionCodeKini(ctx)) }
    }

    fun tunda(ctx: Context) {
        ctx.getSharedPreferences("animekit", Context.MODE_PRIVATE)
            .edit().putLong(KUNCI_TUNDA, System.currentTimeMillis()).apply()
    }

    // Hasil: true = pemasang/izin dibuka, false = gagal.
    suspend fun unduhDanPasang(ctx: Context, info: InfoPembaruan): Boolean {
        if (Build.VERSION.SDK_INT >= 26 &&
            !ctx.packageManager.canRequestPackageInstalls()) {
            return try {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: Exception) {
                false
            }
        }
        val berkas = withContext(Dispatchers.IO) {
            try {
                val folder = File(ctx.cacheDir, "pembaruan").apply { mkdirs() }
                val tujuan = File(folder, "Animekit.apk")
                val req = Request.Builder().url(info.alamatApk)
                    .header("Cache-Control", "no-cache").build()
                klien.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val badan = resp.body ?: return@use null
                    tujuan.outputStream().use { keluar ->
                        badan.byteStream().copyTo(keluar)
                    }
                }
                if (tujuan.length() != info.ukuran) null
                else if (sha256(tujuan) != info.sha256) null
                else tujuan
            } catch (_: Exception) {
                null
            }
        } ?: return false
        return try {
            val uri = FileProvider.getUriForFile(
                ctx, ctx.packageName + ".berkas", berkas)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri,
                        "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun sha256(berkas: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        berkas.inputStream().use { masuk ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = masuk.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
