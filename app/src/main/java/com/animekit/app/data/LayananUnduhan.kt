package com.animekit.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.animekit.app.MainActivity
import com.animekit.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Layanan latar unduhan: aplikasi ditutup, unduhan tetap jalan
 * dan notifikasi menampilkan persen, kecepatan, sisa waktu,
 * dengan tombol Jeda, Lanjut, Batal.
 */
class LayananUnduhan : Service() {
    private val lingkup = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Notifikasi ikut Bahasa Aplikasi, juga di bawah Android 13.
    override fun attachBaseContext(baru: android.content.Context) {
        super.attachBaseContext(Simpanan.konteksBahasa(baru))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        PengelolaUnduhan.siapkan(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(
            KANAL, getString(R.string.unduhan), NotificationManager.IMPORTANCE_LOW).apply {
            description = getString(R.string.kanal_unduhan_ket)
            setShowBadge(false)
        })
        mulaiPantau()
    }

    private var pantau: kotlinx.coroutines.Job? = null

    // Dipanggil juga dari onStartCommand: layanan yang belum sempat
    // hancur sesudah stopSelf harus kembali ke latar depan.
    private fun mulaiPantau() {
        if (pantau?.isActive == true) return
        mulaiDepan(notifikasiAwal())
        pantau = lingkup.launch {
            while (true) {
                val daftar = PengelolaUnduhan.daftar.value
                val aktif = daftar.firstOrNull {
                    it.status == StatusUnduhan.JALAN
                } ?: daftar.firstOrNull {
                    it.status == StatusUnduhan.ANTRE ||
                        it.status == StatusUnduhan.TUNGGU_WIFI
                } ?: daftar.firstOrNull {
                    it.status == StatusUnduhan.JEDA
                }
                if (aktif == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                val nm2 = getSystemService(NotificationManager::class.java)
                nm2?.notify(ID_NOTIF, notifikasi(aktif, daftar))
                delay(1000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int,
                                startId: Int): Int {
        val aksi = intent?.getStringExtra("aksi") ?: ""
        val kunci = intent?.getStringExtra("kunci") ?: ""
        if (kunci.isNotBlank()) when (aksi) {
            "jeda" -> PengelolaUnduhan.jeda(this, kunci)
            "lanjut" -> PengelolaUnduhan.lanjut(this, kunci)
            "batal" -> PengelolaUnduhan.batal(this, kunci)
        }
        mulaiPantau()
        return START_STICKY
    }

    // Android 15+ (targetSdk 35+): FGS dataSync punya kuota waktu;
    // saat habis sistem memanggil ini dan layanan wajib berhenti.
    // Unduhan dijeda (berkas parsial tetap, lanjut memakai tautan
    // segar) supaya tidak dibunuh paksa di tengah jalan.
    override fun onTimeout(startId: Int, fgsType: Int) {
        PengelolaUnduhan.daftar.value
            .filter {
                it.status == StatusUnduhan.JALAN ||
                    it.status == StatusUnduhan.ANTRE ||
                    it.status == StatusUnduhan.TUNGGU_WIFI
            }
            .forEach { PengelolaUnduhan.jeda(this, it.kunci) }
        pantau?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        lingkup.cancel()
        super.onDestroy()
    }

    private fun mulaiDepan(notif: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_NOTIF, notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(ID_NOTIF, notif)
        }
    }

    private fun maksudAksi(aksi: String, kunci: String): PendingIntent {
        val intent = Intent(this, LayananUnduhan::class.java)
            .putExtra("aksi", aksi).putExtra("kunci", kunci)
        return PendingIntent.getService(this,
            (aksi + kunci).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notifikasiAwal(): Notification =
        NotificationCompat.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.menyiapkan_unduhan))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun notifikasi(item: ItemUnduhan,
                           daftar: List<ItemUnduhan>): Notification {
        val antre = daftar.count { it.status == StatusUnduhan.ANTRE }
        val persen = (item.progres * 100).toInt()
        val rincian = buildString {
            append(getString(R.string.notif_episode_kualitas, item.episode, item.kualitas))
            if (item.status == StatusUnduhan.TUNGGU_WIFI)
                append(" · " + getString(R.string.notif_menunggu_wifi))
            else if (item.status == StatusUnduhan.ANTRE)
                append(" · " + getString(R.string.notif_antre))
            else if (item.status == StatusUnduhan.JEDA)
                append(" · " + getString(R.string.notif_jeda) + " · $persen%")
            else {
                append(" · $persen%")
                if (item.kecepatanBps > 0)
                    append(" · ${formatUkuran(item.kecepatanBps)}/s")
                val sisa = formatSisaWaktu(this@LayananUnduhan, item.sisaDetik)
                if (sisa.isNotEmpty()) append(" · $sisa")
            }
            if (antre > 0) append(" · " + getString(R.string.notif_antre_jumlah, antre))
        }
        val buka = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
        val pembangun = NotificationCompat.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.judul)
            .setContentText(rincian)
            .setContentIntent(buka)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, persen,
                item.status != StatusUnduhan.JALAN)
        if (item.status == StatusUnduhan.JEDA) {
            pembangun.addAction(0, getString(R.string.lanjut),
                maksudAksi("lanjut", item.kunci))
        } else {
            pembangun.addAction(0, getString(R.string.jeda),
                maksudAksi("jeda", item.kunci))
        }
        pembangun.addAction(0, getString(R.string.batal), maksudAksi("batal", item.kunci))
        return pembangun.build()
    }

    companion object {
        private const val KANAL = "unduhan"
        private const val ID_NOTIF = 7101

        fun mulai(ctx: Context) {
            runCatching {
                ContextCompat.startForegroundService(ctx,
                    Intent(ctx, LayananUnduhan::class.java))
            }
        }
    }
}
