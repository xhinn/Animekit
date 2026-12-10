package com.mkvplay.app.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mkvplay.app.data.PilihanKualitas
import com.mkvplay.app.data.PosisiStore
import com.mkvplay.app.tg.EpisodeGudang
import com.mkvplay.app.putar.Trek
import com.mkvplay.app.putar.adalahIndonesia
import com.mkvplay.app.putar.bacaTrek
import dev.jdtech.mpv.MPVLib
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val KECEPATAN = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0)

/** Font bawaan subtitle yang dibundel di assets/fonts. */
private val FONT_SUBTITLE = listOf(
    "NotoSans-Regular.ttf",
    "NotoSans-Bold.ttf",
    "NotoSans-Italic.ttf",
    "NotoSans-BoldItalic.ttf",
)

/**
 * Menyalin font subtitle dari assets ke penyimpanan aplikasi (sekali;
 * sesudahnya hanya memeriksa ukuran) dan mengembalikan foldernya
 * untuk opsi mpv `sub-fonts-dir`. Null bila penyalinan gagal —
 * pemutar tetap jalan, subtitle mengandalkan font lampiran MKV.
 */
private fun siapkanFontSubtitle(context: Context): File? = runCatching {
    val dir = File(context.filesDir, "subfonts")
    if (!dir.exists()) dir.mkdirs()
    for (nama in FONT_SUBTITLE) {
        val tujuan = File(dir, nama)
        val ukuranAsset = context.assets.openFd("fonts/$nama").use { it.length }
        if (tujuan.exists() && tujuan.length() == ukuranAsset) continue
        context.assets.open("fonts/$nama").use { masuk ->
            tujuan.outputStream().use { keluar -> masuk.copyTo(keluar) }
        }
    }
    dir
}.getOrNull()

private fun fmt(detik: Double): String {
    val s = detik.toInt().coerceAtLeast(0)
    return if (s >= 3600) {
        "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    } else {
        "%d:%02d".format(s / 60, s % 60)
    }
}

/**
 * Pemutar mpv untuk berkas MKV utuh.
 *
 * Pola mesinnya persis yang sudah terbukti di proyek pengguna:
 * satu MPVLib per layar, MPVLib.create -> setOptionString -> init(),
 * permukaan dari SurfaceView (attachSurface/detachSurface), posisi dan
 * durasi dari observeProperty + EventObserver, perintah lewat command().
 *
 * Berkasnya SATU MKV utuh yang dialirkan server lokal dalam aplikasi
 * dari kanal gudang; subtitle tertanam dipilih otomatis (Indonesia
 * diutamakan), dan posisi terakhir disimpan supaya bisa dilanjutkan.
 */
@Composable
fun LayarPemutar(
    judulTeks: String,
    subJudul: String,
    pilihanKualitas: List<PilihanKualitas>,
    kualitasAwal: PilihanKualitas,
    urlUntuk: (EpisodeGudang) -> String,
    kunciPosisi: String,
    onPilihKualitas: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val posisiStore = remember { PosisiStore(context.applicationContext) }

    var posisi by remember { mutableStateOf(0.0) }
    var durasi by remember { mutableStateOf(0.0) }
    var jeda by remember { mutableStateOf(true) }
    var kecepatan by remember { mutableStateOf(1.0) }
    var termuat by remember { mutableStateOf(false) }
    var gagal by remember { mutableStateOf<String?>(null) }
    var subStatus by remember { mutableStateOf<String?>(null) }
    var kontrolTampak by remember { mutableStateOf(true) }
    var sedangGeser by remember { mutableStateOf(false) }
    var nilaiGeser by remember { mutableStateOf(0f) }
    var permukaanSiap by remember { mutableStateOf(false) }
    var sudahMuat by remember { mutableStateOf(false) }
    var trekSub by remember { mutableStateOf<List<Trek>>(emptyList()) }
    var trekAudio by remember { mutableStateOf<List<Trek>>(emptyList()) }
    var subAktif by remember { mutableStateOf<Int?>(null) }
    var audioAktif by remember { mutableStateOf<Int?>(null) }
    var kualitasAktif by remember { mutableStateOf(kualitasAwal) }
    var posisiLanjut by remember { mutableStateOf<Double?>(null) }
    var muatKe by remember { mutableStateOf(0) }
    var menuKualitasBuka by remember { mutableStateOf(false) }
    var menuAudioBuka by remember { mutableStateOf(false) }
    var menuCepatBuka by remember { mutableStateOf(false) }

    val mpv = remember {
        MPVLib.create(context.applicationContext)?.also { m ->
            m.setOptionString("vo", "gpu")
            m.setOptionString("gpu-context", "android")
            // mediacodec-copy lebih dulu: bingkai hasil dekode perangkat
            // disalin balik sehingga subtitle pasti terkomposit di atas
            // video; mediacodec langsung jadi cadangan.
            m.setOptionString("hwdec", "mediacodec-copy,mediacodec")
            // Kompromi v1 (sama seperti proyek pengguna sebelumnya):
            // mpv tidak bisa membaca gudang sertifikat Android, jadi
            // verifikasi TLS dimatikan supaya berkas dari CDN bisa diputar.
            // Lihat CATATAN-BANGUN.md.
            m.setOptionString("tls-verify", "no")
            // Aliran datang dari server lokal dalam aplikasi; beri waktu
            // unduh rentang pertama yang cukup. 30 detik terlalu pendek:
            // di 4G lambat potongan pertama bisa lewat dari itu, mpv
            // memutus lalu mengulang dari awal tanpa pernah maju
            // (mentok 0:00, terjadi 2026-12-10).
            m.setOptionString("network-timeout", "120")
            m.setOptionString("cache", "yes")
            m.setOptionString("demuxer-max-bytes", "128MiB")
            m.setOptionString("demuxer-max-back-bytes", "64MiB")
            // Utamakan subtitle Indonesia sejak awal. "und" ikut
            // dicantumkan supaya trek tanpa penanda bahasa (umum di
            // berkas fansub) tetap terpilih otomatis oleh mpv.
            m.setOptionString("slang", "id,ind,und,en,eng")
            // Font subtitle: libmpv Android tidak membawa font dan
            // fontconfig-nya tidak menemukan font sistem yang bisa
            // dipakai libass, sehingga subtitle tertanam terpilih
            // tetapi tidak ter-render sama sekali (terbukti di HP:
            // menu menunjukkan Indonesia terpilih, layar kosong).
            // Pola yang benar (mpvKt/mpv-android): bundel font di
            // assets, salin ke penyimpanan aplikasi, arahkan
            // sub-fonts-dir ke sana, dan jadikan keluarga font itu
            // font bawaan subtitle. Font lampiran MKV tetap dipakai
            // libass bila gaya ASS menyebutnya persis.
            val dirFont = siapkanFontSubtitle(context.applicationContext)
            if (dirFont != null) {
                m.setOptionString("sub-fonts-dir", dirFont.absolutePath)
                m.setOptionString("sub-font", "Noto Sans")
            }
            m.setOptionString("sub-visibility", "yes")
            m.setOptionString("embeddedfonts", "yes")
            m.init()
        }
    }

    fun segarkanTrek() {
        val m = mpv ?: return
        val semua = bacaTrek(m)
        trekSub = semua.filter { it.type == "sub" }
        trekAudio = semua.filter { it.type == "audio" }
        subAktif = trekSub.firstOrNull { it.selected }?.id
        audioAktif = trekAudio.firstOrNull { it.selected }?.id
    }

    DisposableEffect(mpv) {
        if (mpv == null) {
            gagal = "Mesin mpv tidak bisa dibuat di perangkat ini."
            onDispose { }
        } else {
            val observer = object : MPVLib.EventObserver {
                override fun eventProperty(property: String) {}
                override fun eventProperty(property: String, value: Long) {}
                override fun eventProperty(property: String, value: Double) {
                    when (property) {
                        "time-pos" -> if (!sedangGeser) posisi = value
                        "duration" -> {
                            durasi = value
                            val target = posisiLanjut
                            if (target != null && value > 0 && target < value - 5) {
                                posisiLanjut = null
                                runCatching {
                                    mpv.command(arrayOf("seek", target.toString(), "absolute+keyframes"))
                                }
                            }
                        }
                    }
                }
                override fun eventProperty(property: String, value: Boolean) {
                    if (property == "pause") jeda = value
                }
                override fun eventProperty(property: String, value: String) {}
                override fun event(eventId: Int) {
                    if (eventId == MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED) {
                        termuat = true
                        scope.launch {
                            // Pilih subtitle Indonesia tertanam; ulangi
                            // beberapa kali karena trek kadang baru terbaca
                            // sesaat sesudah berkas termuat. Bila tidak
                            // ada trek yang bertanda Indonesia, pilih
                            // trek subtitle pertama — aturan kanal hanya
                            // Bahasa Indonesia, jadi trek tanpa penanda
                            // hampir pasti trek Indonesia itu (terjadi
                            // 2026-12-10: sub tidak tampil sama sekali
                            // padahal berkas punya trek sub).
                            for (coba in 0 until 4) {
                                delay(if (coba == 0) 600 else 1000)
                                segarkanTrek()
                                val subId = trekSub.firstOrNull { it.adalahIndonesia() }
                                    ?: trekSub.firstOrNull()
                                val m = mpv
                                if (subId != null && m != null) {
                                    if (subAktif != subId.id) {
                                        runCatching { m.setPropertyInt("sid", subId.id) }
                                        subAktif = subId.id
                                    }
                                    subStatus = null
                                    break
                                }
                            }
                            // Bila sesudah 4 kali coba tetap tidak ada trek
                            // subtitle sama sekali, beri tahu penonton —
                            // sebelumnya layar diam tanpa penjelasan.
                            if (trekSub.isEmpty()) {
                                subStatus = "Subtitle tidak ditemukan di berkas ini"
                            }
                            // Lanjutkan posisi: sesudah ganti kualitas pakai
                            // posisi sebelum ganti; selain itu posisi tersimpan.
                            val target = posisiLanjut
                            val m2 = mpv
                            if (target != null && m2 != null) {
                                if (durasi > 0 && target < durasi - 5) {
                                    posisiLanjut = null
                                    if (target > 1.0) {
                                        runCatching {
                                            m2.command(
                                                arrayOf("seek", target.toString(), "absolute+keyframes")
                                            )
                                        }
                                    }
                                }
                                // Bila durasi belum terbaca, pengamat durasi
                                // yang menyelesaikan lompatannya.
                            } else {
                                val simpan = posisiStore.ambil(kunciPosisi)
                                if (simpan > 10.0 && m2 != null && durasi > 0 &&
                                    simpan < durasi - 10
                                ) {
                                    runCatching {
                                        m2.command(
                                            arrayOf("seek", simpan.toString(), "absolute+keyframes")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            mpv.addObserver(observer)
            mpv.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            mpv.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            mpv.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            onDispose {
                // Simpan posisi terakhir; hapus bila sudah hampir tamat.
                if (durasi > 0 && posisi > durasi - 15) {
                    posisiStore.hapus(kunciPosisi)
                } else if (posisi > 5) {
                    posisiStore.simpan(kunciPosisi, posisi)
                }
                try { mpv.removeObserver(observer) } catch (e: Exception) { }
                try { mpv.destroy() } catch (e: Exception) { }
            }
        }
    }

    // Layar penuh: miring, bilah sistem sembunyi, layar tetap menyala.
    DisposableEffect(Unit) {
        val orientasiLama = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val jendela = activity?.window
        if (jendela != null) {
            val kontroler = WindowCompat.getInsetsController(jendela, jendela.decorView)
            kontroler.hide(WindowInsetsCompat.Type.systemBars())
            kontroler.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            if (orientasiLama != null) activity?.requestedOrientation = orientasiLama
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (jendela != null) {
                WindowCompat.getInsetsController(jendela, jendela.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Muat berkas MKV begitu permukaan siap.
    LaunchedEffect(permukaanSiap) {
        val m = mpv ?: return@LaunchedEffect
        if (!permukaanSiap || sudahMuat) return@LaunchedEffect
        sudahMuat = true
        termuat = false
        try {
            m.command(arrayOf("loadfile", urlUntuk(kualitasAktif.berkas)))
        } catch (e: Exception) {
            gagal = "Perintah putar gagal: ${e.message}"
        }
    }

    // Batas waktu muat (60 detik: selaras dengan network-timeout mpv
    // 120 detik dan batas unduh rentang 60 detik — potongan pertama di
    // 4G lambat boleh lama, tapi tidak boleh diam selamanya).
    LaunchedEffect(sudahMuat, muatKe) {
        if (!sudahMuat) return@LaunchedEffect
        delay(60_000)
        if (!termuat && gagal == null) {
            gagal = "Video belum juga mulai. Cek koneksi, lalu coba lagi."
        }
    }

    // Simpan posisi berkala selama menonton.
    LaunchedEffect(termuat) {
        if (!termuat) return@LaunchedEffect
        while (true) {
            delay(5_000)
            if (posisi > 5 && (durasi <= 0 || posisi < durasi - 15)) {
                posisiStore.simpan(kunciPosisi, posisi)
            }
        }
    }

    // Pengawas macet + subtitle (perbaikan 2026-12-11, build #59):
    // - Bila video jalan tapi posisi tidak maju 15 detik, tampilkan
    //   galat supaya bisa "Coba lagi" — sebelumnya gambar diam
    //   selamanya sesudah geser, tanpa pesan apa pun.
    // - Bila trek subtitle muncul belakangan tanpa ada yang terpilih,
    //   pilih Indonesia/pertama — sebelumnya pilihan subtitle hanya
    //   dicoba 4 kali sesaat sesudah berkas termuat.
    LaunchedEffect(termuat) {
        if (!termuat) return@LaunchedEffect
        var posisiTerakhir = -1.0
        var diamSejak = 0
        while (true) {
            delay(5_000)
            val m = mpv ?: break
            if (subAktif == null) {
                segarkanTrek()
                val subId = trekSub.firstOrNull { it.adalahIndonesia() }
                    ?: trekSub.firstOrNull()
                if (subId != null) {
                    runCatching { m.setPropertyInt("sid", subId.id) }
                    subAktif = subId.id
                    subStatus = null
                }
            }
            if (!jeda && durasi > 0 && posisi < durasi - 5) {
                if (posisi - posisiTerakhir < 0.5) {
                    diamSejak += 5
                    if (diamSejak >= 15) {
                        gagal = "Video macet saat memuat. Ketuk Coba lagi."
                        break
                    }
                } else {
                    diamSejak = 0
                }
                posisiTerakhir = posisi
            } else {
                diamSejak = 0
                posisiTerakhir = posisi
            }
        }
    }

    // Kontrol sembunyi sendiri saat video jalan.
    LaunchedEffect(kontrolTampak, jeda, sedangGeser, menuAudioBuka, menuCepatBuka, menuKualitasBuka) {
        if (kontrolTampak && !jeda && !sedangGeser && !menuAudioBuka && !menuCepatBuka && !menuKualitasBuka) {
            delay(3_500)
            kontrolTampak = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (mpv != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                try { mpv.attachSurface(holder.surface) } catch (e: Exception) { }
                                permukaanSiap = true
                            }

                            override fun surfaceChanged(
                                holder: SurfaceHolder,
                                format: Int,
                                width: Int,
                                height: Int,
                            ) {
                                try {
                                    mpv.setPropertyString(
                                        "android-surface-size", "${width}x$height"
                                    )
                                } catch (e: Exception) { }
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                permukaanSiap = false
                                try { mpv.detachSurface() } catch (e: Exception) { }
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Lapisan ketuk untuk memunculkan/menyembunyikan kontrol.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { kontrolTampak = !kontrolTampak },
        )

        if (!termuat && gagal == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
        }

        if (gagal != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = gagal!!,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = {
                    // Muat ulang di tempat: tanpa kembali ke daftar.
                    gagal = null
                    termuat = false
                    muatKe++
                    runCatching {
                        mpv?.command(arrayOf("loadfile", urlUntuk(kualitasAktif.berkas)))
                    }
                }) {
                    Text("Coba lagi")
                }
            }
        }

        if (kontrolTampak) {
            // Bilah atas: kembali + judul.
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = judulTeks,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = kualitasAktif.label?.let { "$subJudul • $it" } ?: subJudul,
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                // Menu kualitas (penonton yang memilih); ganti berkas
                // dengan posisi dipertahankan.
                if (pilihanKualitas.size > 1) {
                    Box {
                        IconButton(onClick = { menuKualitasBuka = true }) {
                            Icon(
                                Icons.Filled.HighQuality,
                                contentDescription = "Kualitas",
                                tint = Color.White,
                            )
                        }
                        DropdownMenu(
                            expanded = menuKualitasBuka,
                            onDismissRequest = { menuKualitasBuka = false },
                        ) {
                            pilihanKualitas.forEach { p ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${p.labelTampil} • ${fmtUkuran(p.berkas.ukuran)}")
                                    },
                                    onClick = {
                                        menuKualitasBuka = false
                                        if (p.berkas.pesanId != kualitasAktif.berkas.pesanId) {
                                            posisiLanjut = posisi
                                            if (posisi > 5) {
                                                posisiStore.simpan(kunciPosisi, posisi)
                                            }
                                            kualitasAktif = p
                                            p.label?.let(onPilihKualitas)
                                            termuat = false
                                            gagal = null
                                            muatKe++
                                            runCatching {
                                                mpv?.command(
                                                    arrayOf("loadfile", urlUntuk(p.berkas))
                                                )
                                            }
                                        }
                                    },
                                    trailingIcon = {
                                        if (p.berkas.pesanId == kualitasAktif.berkas.pesanId) {
                                            Icon(Icons.Filled.Check, contentDescription = null)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                // Menu kecepatan.
                Box {
                    IconButton(onClick = { menuCepatBuka = true }) {
                        Icon(Icons.Filled.Speed, contentDescription = "Kecepatan", tint = Color.White)
                    }
                    DropdownMenu(expanded = menuCepatBuka, onDismissRequest = { menuCepatBuka = false }) {
                        KECEPATAN.forEach { k ->
                            DropdownMenuItem(
                                text = { Text("${k}x") },
                                onClick = {
                                    kecepatan = k
                                    runCatching { mpv?.setPropertyDouble("speed", k) }
                                    menuCepatBuka = false
                                },
                                trailingIcon = {
                                    if (k == kecepatan) Icon(Icons.Filled.Check, contentDescription = null)
                                },
                            )
                        }
                    }
                }

                // Menu trek audio.
                Box {
                    IconButton(onClick = { segarkanTrek(); menuAudioBuka = true }) {
                        Icon(Icons.Filled.Audiotrack, contentDescription = "Suara", tint = Color.White)
                    }
                    DropdownMenu(expanded = menuAudioBuka, onDismissRequest = { menuAudioBuka = false }) {
                        if (trekAudio.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Tidak ada pilihan suara") },
                                onClick = { menuAudioBuka = false },
                            )
                        }
                        trekAudio.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.label) },
                                onClick = {
                                    runCatching { mpv?.setPropertyInt("aid", t.id) }
                                    audioAktif = t.id
                                    menuAudioBuka = false
                                },
                                trailingIcon = {
                                    if (t.id == audioAktif) Icon(Icons.Filled.Check, contentDescription = null)
                                },
                            )
                        }
                    }
                }

                // Tanpa menu subtitle: kanal hanya berisi subtitle
                // Indonesia, jadi subtitle selalu yang Indonesia dan
                // tidak perlu dipilih (perintah pengguna 2026-12-10).
            }

            // Bilah bawah: putar/jeda + geser + waktu.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (subStatus != null) {
                        Text(
                            text = subStatus!!,
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        text = fmt(if (sedangGeser) nilaiGeser.toDouble() else posisi),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = when {
                            durasi <= 0.0 -> 0f
                            sedangGeser -> nilaiGeser
                            else -> posisi.toFloat()
                        },
                        onValueChange = { v ->
                            sedangGeser = true
                            nilaiGeser = v
                        },
                        onValueChangeFinished = {
                            val tujuan = nilaiGeser.toDouble()
                            // Geser ke keyframe saja (bukan exact): di
                            // aliran lambat, exact seek mendekode maju dari
                            // keyframe dan bisa macet total sesudah geser
                            // (terjadi 2026-12-10). Keyframe kurang teliti
                            // beberapa detik, tapi langsung jalan.
                            runCatching {
                                mpv?.command(arrayOf("seek", tujuan.toString(), "absolute+keyframes"))
                            }
                            posisi = tujuan
                            sedangGeser = false
                        },
                        valueRange = 0f..(durasi.coerceAtLeast(1.0).toFloat()),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = fmt(durasi),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    IconButton(onClick = {
                        runCatching { mpv?.command(arrayOf("cycle", "pause")) }
                    }) {
                        Icon(
                            if (jeda) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (jeda) "Putar" else "Jeda",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}
