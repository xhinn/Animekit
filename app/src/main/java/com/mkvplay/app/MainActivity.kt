package com.mkvplay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mkvplay.app.data.EpisodeKelompok
import com.mkvplay.app.data.JudulKelompok
import com.mkvplay.app.data.KualitasStore
import com.mkvplay.app.data.PilihanKualitas
import com.mkvplay.app.data.kelompokkan
import com.mkvplay.app.tg.EpisodeGudang
import com.mkvplay.app.tg.GalatTelegram
import com.mkvplay.app.tg.KeadaanMasuk
import com.mkvplay.app.tg.KlienTelegram
import com.mkvplay.app.tg.PosterGudang
import com.mkvplay.app.tg.ServerLokal
import com.mkvplay.app.ui.LayarDaftar
import com.mkvplay.app.ui.LayarMasuk
import com.mkvplay.app.ui.LayarPemutar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Animekit (uji klien Telegram): penonton masuk akun Telegram-nya sendiri,
 * aplikasi bergabung otomatis ke kanal gudang privat, episode diambil dari
 * kanal dan diputar mpv lewat server lokal dalam aplikasi.
 * Tampilan independen penuh; kata "Telegram" hanya di layar masuk.
 * Episode berkelompok per judul dengan pilihan kualitas 1080p/720p/480p
 * yang dipilih penonton; pilihan terakhir diingat.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AplikasiAnimekit()
                }
            }
        }
    }
}

/** Episode + kualitas yang sedang diputar. */
private data class PutarPilihan(
    val episode: EpisodeKelompok,
    val kualitas: PilihanKualitas,
)

/**
 * Cache daftar tontonan di penyimpanan aplikasi. Beranda tampil
 * seketika dari cache, lalu disegarkan di latar belakang. Tanpa
 * cache, tiap buka aplikasi penonton menunggu TDLib siap dan
 * riwayat kanal selesai dibaca, dan daftar tampak hilang-hilang.
 */
private object CacheKatalog {
    private const val NAMA = "cache-katalog"
    private const val KUNCI = "isi"

    fun simpan(
        context: android.content.Context,
        episode: List<EpisodeGudang>,
        poster: List<PosterGudang>,
    ) {
        runCatching {
            val arrEpisode = JSONArray()
            for (e in episode) {
                arrEpisode.put(
                    JSONObject()
                        .put("pesanId", e.pesanId)
                        .put("fileId", e.fileId)
                        .put("namaBerkas", e.namaBerkas)
                        .put("ukuran", e.ukuran)
                        .put("durasiDetik", e.durasiDetik)
                        .put("keterangan", e.keterangan)
                )
            }
            val arrPoster = JSONArray()
            for (pt in poster) {
                arrPoster.put(
                    JSONObject()
                        .put("pesanId", pt.pesanId)
                        .put("fileId", pt.fileId)
                        .put("keterangan", pt.keterangan)
                        .put("ukuran", pt.ukuran)
                )
            }
            val isi = JSONObject()
                .put("episode", arrEpisode)
                .put("poster", arrPoster)
                .toString()
            context.getSharedPreferences(NAMA, android.content.Context.MODE_PRIVATE)
                .edit().putString(KUNCI, isi).apply()
        }
    }

    fun muat(context: android.content.Context): List<JudulKelompok>? {
        return runCatching {
            val teks = context
                .getSharedPreferences(NAMA, android.content.Context.MODE_PRIVATE)
                .getString(KUNCI, null) ?: return null
            val obj = JSONObject(teks)
            val arrEpisode = obj.optJSONArray("episode") ?: JSONArray()
            val episode = ArrayList<EpisodeGudang>()
            for (i in 0 until arrEpisode.length()) {
                val e = arrEpisode.getJSONObject(i)
                episode += EpisodeGudang(
                    pesanId = e.optLong("pesanId"),
                    fileId = e.optInt("fileId"),
                    namaBerkas = e.optString("namaBerkas"),
                    ukuran = e.optLong("ukuran"),
                    durasiDetik = e.optInt("durasiDetik"),
                    keterangan = e.optString("keterangan"),
                )
            }
            val arrPoster = obj.optJSONArray("poster") ?: JSONArray()
            val poster = ArrayList<PosterGudang>()
            for (i in 0 until arrPoster.length()) {
                val pt = arrPoster.getJSONObject(i)
                poster += PosterGudang(
                    pesanId = pt.optLong("pesanId"),
                    fileId = pt.optInt("fileId"),
                    keterangan = pt.optString("keterangan"),
                    ukuran = pt.optLong("ukuran"),
                )
            }
            kelompokkan(episode, poster).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }
}

/**
 * Katalog dari Pages (CDN), meniru cara Anime.id: satu berkas kecil
 * tersamar berisi daftar episode. Beranda tampil seketika dan
 * stabil untuk ribuan pengguna; riwayat kanal tidak dibaca lagi.
 * Berkas katalog hanya menyimpan pesanId server — fileId ditukar
 * lewat TDLib saat episode diketuk.
 */
private object KatalogPages {
    private const val URL =
        "https://animekit-pages.pages.dev/p/0f7fb91b221f5bed.txt"
    private val KUNCI = "animekit-katalog-v1".toByteArray(Charsets.UTF_8)

    suspend fun muat(): List<EpisodeGudang>? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = java.net.URL(URL).openConnection()
                as java.net.HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "Animekit")
            val teks = try {
                if (conn.responseCode != 200) return@runCatching null
                conn.inputStream.use { it.readBytes().decodeToString() }
            } finally {
                conn.disconnect()
            }
            val mentah = android.util.Base64.decode(teks, android.util.Base64.DEFAULT)
            val isi = ByteArray(mentah.size) { i ->
                (mentah[i].toInt() xor KUNCI[i % KUNCI.size].toInt()).toByte()
            }.decodeToString()
            val arr = JSONObject(isi).optJSONArray("episode")
                ?: return@runCatching null
            val hasil = ArrayList<EpisodeGudang>()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                hasil += EpisodeGudang(
                    pesanId = e.optLong("pesanId"),
                    fileId = 0,
                    namaBerkas = e.optString("namaBerkas"),
                    ukuran = e.optLong("ukuran"),
                    durasiDetik = e.optInt("durasiDetik"),
                    keterangan = e.optString("keterangan"),
                )
            }
            hasil.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }
}

@Composable
private fun AplikasiAnimekit() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val klien = remember { KlienTelegram(context.applicationContext) }
    val server = remember { ServerLokal(klien) }
    val kualitasStore = remember { KualitasStore(context.applicationContext) }
    val keadaan by klien.keadaan.collectAsState()

    var daftar by remember {
        mutableStateOf<List<JudulKelompok>?>(CacheKatalog.muat(context.applicationContext))
    }
    var galatDaftar by remember { mutableStateOf<String?>(null) }
    var putar by remember { mutableStateOf<PutarPilihan?>(null) }
    var kualitasTerakhir by remember { mutableStateOf(kualitasStore.ambil()) }
    var pemicuMuat by remember { mutableIntStateOf(0) }
    var chatGudang by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) { klien.mulai() }

    // Muat ulang otomatis tiap aplikasi kembali ke depan: episode/poster
    // baru yang masuk kanal langsung tampil tanpa tutup-buka aplikasi.
    // Resume pertama dilewati supaya tidak muat ganda saat pertama buka.
    val pemilikSiklus = LocalLifecycleOwner.current
    var lewatiResumePertama by remember { mutableStateOf(true) }
    DisposableEffect(pemilikSiklus) {
        val pengamat = LifecycleEventObserver { _, peristiwa ->
            if (peristiwa == Lifecycle.Event.ON_RESUME) {
                if (lewatiResumePertama) {
                    lewatiResumePertama = false
                } else {
                    pemicuMuat++
                }
            }
        }
        pemilikSiklus.lifecycle.addObserver(pengamat)
        onDispose { pemilikSiklus.lifecycle.removeObserver(pengamat) }
    }

    // Sesudah masuk: gabung kanal gudang (tak terlihat penonton) lalu
    // ambil daftar episode dan kelompokkan per judul/kualitas.
    LaunchedEffect(keadaan, pemicuMuat) {
        if (keadaan !is KeadaanMasuk.Siap) {
            // Jangan kosongkan daftar: keadaan TDLib bisa berubah
            // sesaat dan daftar yang sudah tampil tidak boleh hilang.
            // Layar masuk yang tampil selama belum siap.
            if (keadaan is KeadaanMasuk.MintaNomor) putar = null
            return@LaunchedEffect
        }
        try {
            // Anti-menyusut: hasil bacaan yang jauh lebih sedikit
            // dari daftar yang sudah tampil tidak boleh menghapus
            // judul/episode.
            fun totalEpisode(d: List<JudulKelompok>?) =
                d?.sumOf { it.episode.size } ?: 0
            fun terima(episode: List<EpisodeGudang>, poster: List<PosterGudang>) {
                val baru = kelompokkan(episode, poster)
                val lamaTotal = totalEpisode(daftar)
                if (baru.isNotEmpty() &&
                    (lamaTotal == 0 || totalEpisode(baru) * 5 >= lamaTotal * 4)
                ) {
                    daftar = baru
                    CacheKatalog.simpan(
                        context.applicationContext, episode, poster)
                }
            }
            // Utama: katalog Pages (CDN), seperti Anime.id.
            val dariPages = KatalogPages.muat()
            if (dariPages != null) {
                terima(dariPages, emptyList())
            }
            // Gabung kanal tetap perlu untuk memutar; riwayat hanya
            // dibaca bila katalog Pages gagal.
            val chatId = klien.gabungGudang()
            chatGudang = chatId
            if (dariPages == null) {
                val (episode, poster) = klien.daftarGudang(chatId) { ep, pt ->
                    val sebagian = kelompokkan(ep, pt)
                    if (totalEpisode(sebagian) >= totalEpisode(daftar)) {
                        daftar = sebagian
                    }
                }
                terima(episode, poster)
            }
            galatDaftar = null
        } catch (e: GalatTelegram) {
            // Gagal menyegarkan tidak menghapus daftar lama/cache.
            if (daftar.isNullOrEmpty()) galatDaftar = e.pesanRamah()
        } catch (e: Exception) {
            if (daftar.isNullOrEmpty()) {
                galatDaftar = "Gagal menyiapkan daftar tontonan: ${e.message}"
            }
        }
    }

    val episodePutar = putar
    when {
        keadaan !is KeadaanMasuk.Siap -> {
            LayarMasuk(klien = klien, keadaan = keadaan)
        }

        episodePutar != null -> {
            BackHandler { putar = null }
            LayarPemutar(
                judulTeks = episodePutar.episode.judul,
                subJudul = episodePutar.episode.namaEpisode,
                pilihanKualitas = episodePutar.episode.pilihan,
                kualitasAwal = episodePutar.kualitas,
                urlUntuk = { berkas -> server.daftarkan(berkas) },
                kunciPosisi = episodePutar.episode.kunciPosisi,
                onPilihKualitas = { label ->
                    kualitasStore.simpan(label)
                    kualitasTerakhir = label
                },
                onBack = { putar = null },
            )
        }

        else -> {
            LayarDaftar(
                daftar = daftar,
                galat = galatDaftar,
                kualitasTerakhir = kualitasTerakhir,
                muatPoster = { poster -> klien.pathPoster(poster) },
                onPutar = { episode, kualitas ->
                    kualitas.label?.let { label ->
                        kualitasStore.simpan(label)
                        kualitasTerakhir = label
                    }
                    if (kualitas.berkas.fileId != 0 || chatGudang == 0L) {
                        putar = PutarPilihan(episode, kualitas)
                    } else {
                        // Berkas katalog: tukar semua pilihan kualitas
                        // episode ini jadi fileId TDLib, lalu putar.
                        scope.launch {
                            runCatching {
                                val pilihanBaru = episode.pilihan.map { p ->
                                    if (p.berkas.fileId != 0) {
                                        p
                                    } else {
                                        PilihanKualitas(
                                            p.label,
                                            klien.berkasDariPesan(
                                                chatGudang, p.berkas.pesanId),
                                        )
                                    }
                                }
                                val episodeBaru =
                                    episode.copy(pilihan = pilihanBaru)
                                val kualitasBaru = pilihanBaru.firstOrNull {
                                    it.label == kualitas.label
                                } ?: pilihanBaru.first()
                                putar = PutarPilihan(episodeBaru, kualitasBaru)
                            }.onFailure {
                                galatDaftar =
                                    "Gagal menyiapkan video. Coba lagi ya."
                            }
                        }
                    }
                },
                onKeluar = {
                    scope.launch {
                        runCatching { klien.keluar() }
                    }
                },
                onMuatUlang = { pemicuMuat++ },
            )
        }
    }
}
