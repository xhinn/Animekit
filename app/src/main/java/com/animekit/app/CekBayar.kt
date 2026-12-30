package com.animekit.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.animekit.app.data.SaweriaPremium
import com.animekit.app.data.Simpanan
import java.util.concurrent.TimeUnit

/** Pantau pembayaran walau halaman QR atau aplikasi sudah ditutup. */
class CekBayar(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val kode = inputData.getString("kode") ?: return Result.success()
        if (SaweriaPremium.cekStatus(applicationContext, kode)?.aktif == true) {
            kabari(applicationContext, kode)
            return Result.success()
        }
        // Jeda bertambah 10 detik tiap percobaan, total sekitar 2 jam.
        return if (runAttemptCount < 40) Result.retry() else Result.success()
    }

    companion object {
        fun mulai(ctx: Context, kode: String) {
            val kerja = OneTimeWorkRequestBuilder<CekBayar>()
                .setInputData(workDataOf("kode" to kode))
                .setConstraints(Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                "cek-bayar", ExistingWorkPolicy.REPLACE, kerja)
        }

        /** Sekali per pesanan; false bila notifikasi tidak diizinkan. */
        fun kabari(konteks: Context, kode: String): Boolean {
            val ctx = Simpanan.konteksBahasa(konteks)
            val nm = NotificationManagerCompat.from(ctx)
            if (!nm.areNotificationsEnabled()) return false
            val catatan = ctx.getSharedPreferences("premium", Context.MODE_PRIVATE)
            if (catatan.getString("dikabari", "") == kode) return true
            nm.createNotificationChannel(NotificationChannel("premium",
                ctx.getString(R.string.premium_judul),
                NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(ctx, 7201,
                Intent(ctx, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            return try {
                nm.notify("premium", 7201, NotificationCompat.Builder(ctx, "premium")
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentTitle(ctx.getString(R.string.premium_judul))
                    .setContentText(ctx.getString(R.string.premium_cek_aktif))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(pi).setAutoCancel(true).build())
                catatan.edit().putString("dikabari", kode).apply()
                true
            } catch (_: SecurityException) { false }
        }
    }
}
