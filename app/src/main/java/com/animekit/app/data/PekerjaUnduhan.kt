package com.animekit.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/**
 * Pembangun antrean unduhan sesudah proses mati/restart:
 * WorkManager satu kali dengan syarat jaringan memanggil
 * siapkan(), yang melanjutkan item ANTRE dari indeks
 * segmen tersimpan lewat layanan latar seperti biasa.
 * Bukan mesin unduh kedua.
 */
class PekerjaUnduhan(ctx: Context, p: WorkerParameters) :
    CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        PengelolaUnduhan.siapkan(applicationContext)
        return Result.success()
    }

    companion object {
        fun jadwalkan(ctx: Context) {
            runCatching {
                val syarat = Constraints.Builder()
                    .setRequiredNetworkType(
                        NetworkType.CONNECTED)
                    .build()
                WorkManager.getInstance(ctx.applicationContext)
                    .enqueueUniqueWork(
                        "unduhan-lanjut",
                        ExistingWorkPolicy.KEEP,
                        OneTimeWorkRequestBuilder<PekerjaUnduhan>()
                            .setConstraints(syarat)
                            .build())
            }
        }
    }
}
