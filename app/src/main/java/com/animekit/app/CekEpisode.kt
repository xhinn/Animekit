package com.animekit.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.animekit.app.data.Katalog
import com.animekit.app.data.Simpanan
import com.animekit.app.data.perluKabariEpisode
import java.util.concurrent.TimeUnit

/** Izin notifikasi diminta sekali, tepat saat Beranda tampil. */
fun perluMintaIzinNotif(sdk: Int, diizinkan: Boolean,
        sudahDiminta: Boolean, diBeranda: Boolean): Boolean =
    sdk >= 33 && !diizinkan && !sudahDiminta && diBeranda

/** Cek berkala: episode bersub Indonesia baru untuk judul di Daftar Saya. */
class CekEpisode(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = Simpanan.konteksBahasa(applicationContext)
        val katalog = Katalog.muat(ctx)
        if (katalog.isEmpty()) return Result.retry()
        com.animekit.app.data.KotakNotif.periksa(ctx, katalog)
        val catatan = ctx.getSharedPreferences("episode_dikenal", Context.MODE_PRIVATE)
        val favorit = Simpanan.favorit(ctx)
        val pengingat = Simpanan.pengingat(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val episodeAktif = Simpanan.pengaturan(ctx, "notif", true)
        nm.createNotificationChannel(
            NotificationChannel("episode", ctx.getString(R.string.kanal_episode_baru), NotificationManager.IMPORTANCE_DEFAULT))
        katalog.filter { !it.sembunyi && (it.id in favorit || it.id in pengingat) }
            .forEach { j ->
            // Gerbang: hanya episode layak terbukti, daftar
            // kosong tidak mengarang episode 1.
            val kini = j.episodeTampil.maxOrNull()
                ?.let { j.episodeLayakAtauNull(it) }
                ?: return@forEach
            val lama = catatan.getInt(j.id.toString(), 0)
            // Pengingat judul belum tayang: episode pertama
            // terbukti (lama masih 0) wajib mengabari sekali.
            // Favorit biasa: hanya bila episode benar naik.
            val kabari = perluKabariEpisode(
                j.id in pengingat, lama, kini)
            val diizinkan = j.id in pengingat || episodeAktif
            if (kabari && diizinkan && nm.areNotificationsEnabled()) {
                val buka = Intent(ctx, MainActivity::class.java)
                    .putExtra("bukaId", j.id).putExtra("episode", kini)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                val pi = PendingIntent.getActivity(ctx, j.id, buka,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                try {
                    // Tag memisahkan dari notifikasi unduhan (id 7101).
                    nm.notify("episode", j.id, NotificationCompat.Builder(ctx, "episode")
                        .setSmallIcon(android.R.drawable.ic_media_play)
                        .setContentTitle(j.judul).setContentText(ctx.getString(R.string.episode_sudah_tersedia, kini))
                        .setContentIntent(pi).setAutoCancel(true).build())
                    // Sudah dikabari: pengingat selesai.
                    // Izin mati/gagal kirim: pengingat tetap
                    // tersimpan dan dicoba ronde berikut.
                    Simpanan.ubahPengingat(ctx, j.id, false)
                } catch (_: SecurityException) { }
            }
            // Hanya naik: katalog yang sempat mundur tidak boleh
            // membuat episode yang sama dikabarkan dua kali.
            if (kini > lama) catatan.edit().putInt(j.id.toString(), kini).apply()
        }
        return Result.success()
    }

    companion object {
        fun atur(ctx: Context, aktif: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (!aktif) { wm.cancelUniqueWork("cek-episode"); return }
            val syarat = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            wm.enqueueUniquePeriodicWork("cek-episode", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CekEpisode>(6, TimeUnit.HOURS)
                    .setConstraints(syarat).build())
        }
    }
}
