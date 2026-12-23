package com.animekit.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Antrean unduhan Animekit target global: persisten, anti-dobel,
 * banyak episode antre jalan satu-satu, 3 sambungan segmen.
 * Yang disimpan hanya metadata judul/episode/kualitas/audio/sub
 * dan indeks segmen; tautan stream tidak pernah disimpan karena
 * cepat basi, lanjut selalu mengambil calon segar dari Altare.
 */

enum class StatusUnduhan { ANTRE, JALAN, JEDA, TUNGGU_WIFI, GAGAL, SELESAI }

data class ItemUnduhan(
    val id: Int,
    val episode: Int,
    val judul: String,
    val poster: String = "",
    val banner: String = "",
    val kualitas: Int = 720,
    val audio: String = "ja",
    val subBahasa: List<String> = emptyList(),
    val status: StatusUnduhan = StatusUnduhan.ANTRE,
    val indeksSegmen: Int = 0,
    val totalSegmen: Int = 0,
    // Audio HLS terpisah: indeks/total/ekstensi sendiri supaya
    // jeda-lanjut audio tidak mengulang video yang sudah utuh.
    val indeksAudio: Int = 0,
    val totalAudio: Int = 0,
    val ekstensiAudio: String = "",
    val adaAudioTerpisah: Boolean = false,
    // URI dokumen folder pilihan SAF sesudah hasil akhir
    // disalin; kosong = berkas masih di folder aplikasi.
    val uriVideo: String = "",
    val uriAudio: String = "",
    val uriSub: String = "{}", // JSON bahasa -> URI dokumen
    // Pilihan sub dialog: id+en / id / en / off.
    val subPilihan: String = "id+en",
    // Hasil akhir sudah digabung satu berkas MP4 berisi
    // video+audio+sub tertanam.
    val satuBerkas: Boolean = false,
    val byteSelesai: Long = 0,
    val bytePerkiraan: Long = 0,
    val kecepatanBps: Long = 0,
    val sisaDetik: Long = 0,
    val ekstensi: String = "",
    val durasiDetik: Int = 0,
    val pesan: String = "",
    val dibuatPada: Long = System.currentTimeMillis(),
    val posisiTontonan: Long = 0,
    // Bekal mengambil calon segar persis seperti pemutar.
    val cadanganId: Int = 0,
    val cadanganRute: String = "",
    val bersihTambahan: List<String> = emptyList(),
    val tolakPenyedia: List<String> = emptyList(),
    val cadanganEpisode: List<Int> = emptyList(),
    val donghua: Boolean = false,
) {
    val kunci: String get() = "$id-$episode-$kualitas-$audio"
    val namaFolder: String get() = kunci
    val progres: Float
        get() = when {
            status == StatusUnduhan.SELESAI -> 1f
            totalSegmen + totalAudio > 0 ->
                ((indeksSegmen + indeksAudio).toFloat() /
                    (totalSegmen + totalAudio)).coerceIn(0f, 1f)
            bytePerkiraan > 0 -> (byteSelesai.toFloat() / bytePerkiraan)
                .coerceIn(0f, 1f)
            else -> 0f
        }
    fun keJson(): JSONObject = JSONObject()
        .put("id", id).put("episode", episode).put("judul", judul)
        .put("poster", poster).put("banner", banner)
        .put("kualitas", kualitas).put("audio", audio)
        .put("subBahasa", JSONArray(subBahasa))
        .put("status", status.name)
        .put("indeksSegmen", indeksSegmen)
        .put("totalSegmen", totalSegmen)
        .put("indeksAudio", indeksAudio)
        .put("totalAudio", totalAudio)
        .put("ekstensiAudio", ekstensiAudio)
        .put("adaAudioTerpisah", adaAudioTerpisah)
        .put("uriVideo", uriVideo)
        .put("uriAudio", uriAudio)
        .put("uriSub", uriSub)
        .put("subPilihan", subPilihan)
        .put("satuBerkas", satuBerkas)
        .put("byteSelesai", byteSelesai)
        .put("bytePerkiraan", bytePerkiraan)
        .put("ekstensi", ekstensi)
        .put("durasiDetik", durasiDetik)
        .put("pesan", pesan)
        .put("dibuatPada", dibuatPada)
        .put("posisiTontonan", posisiTontonan)
        .put("cadanganId", cadanganId)
        .put("cadanganRute", cadanganRute)
        .put("bersihTambahan", JSONArray(bersihTambahan))
        .put("tolakPenyedia", JSONArray(tolakPenyedia))
        .put("cadanganEpisode", JSONArray(cadanganEpisode))
        .put("donghua", donghua)

    companion object {
        fun dariJson(o: JSONObject): ItemUnduhan {
            fun daftarTeks(nama: String): List<String> {
                val a = o.optJSONArray(nama) ?: return emptyList()
                return List(a.length()) { a.optString(it) }
                    .filter { it.isNotBlank() }
            }
            fun daftarAngka(nama: String): List<Int> {
                val a = o.optJSONArray(nama) ?: return emptyList()
                return List(a.length()) { a.optInt(it) }
            }
            return ItemUnduhan(
                id = o.optInt("id"), episode = o.optInt("episode", 1),
                judul = o.optString("judul"),
                poster = o.optString("poster"),
                banner = o.optString("banner"),
                kualitas = o.optInt("kualitas", 720),
                audio = o.optString("audio", "ja"),
                subBahasa = daftarTeks("subBahasa"),
                status = runCatching {
                    StatusUnduhan.valueOf(o.optString("status"))
                }.getOrDefault(StatusUnduhan.GAGAL),
                indeksSegmen = o.optInt("indeksSegmen"),
                totalSegmen = o.optInt("totalSegmen"),
                indeksAudio = o.optInt("indeksAudio"),
                totalAudio = o.optInt("totalAudio"),
                ekstensiAudio = o.optString("ekstensiAudio"),
                adaAudioTerpisah = o.optBoolean("adaAudioTerpisah"),
                uriVideo = o.optString("uriVideo"),
                uriAudio = o.optString("uriAudio"),
                uriSub = o.optString("uriSub", "{}"),
                subPilihan = o.optString("subPilihan", "id+en"),
                satuBerkas = o.optBoolean("satuBerkas"),
                byteSelesai = o.optLong("byteSelesai"),
                bytePerkiraan = o.optLong("bytePerkiraan"),
                ekstensi = o.optString("ekstensi"),
                durasiDetik = o.optInt("durasiDetik"),
                pesan = o.optString("pesan"),
                dibuatPada = o.optLong("dibuatPada"),
                posisiTontonan = o.optLong("posisiTontonan"),
                cadanganId = o.optInt("cadanganId"),
                cadanganRute = o.optString("cadanganRute"),
                bersihTambahan = daftarTeks("bersihTambahan"),
                tolakPenyedia = daftarTeks("tolakPenyedia"),
                cadanganEpisode = daftarAngka("cadanganEpisode"),
                donghua = o.optBoolean("donghua"),
            )
        }
    }
}

fun formatUkuran(byte: Long): String = when {
    byte <= 0 -> "0 MB"
    byte >= 1024L * 1024 * 1024 ->
        "%.1f GB".format(byte / (1024.0 * 1024 * 1024))
    byte >= 1024L * 1024 -> "%.0f MB".format(byte / (1024.0 * 1024))
    else -> "%.0f KB".format(byte / 1024.0)
}

fun formatSisaWaktu(detik: Long): String = when {
    detik <= 0 -> ""
    detik < 60 -> "sisa $detik dtk"
    detik < 3600 -> "sisa ${detik / 60} mnt"
    else -> "sisa ${detik / 3600} jam ${(detik % 3600) / 60} mnt"
}

object PengelolaUnduhan {
    private val lingkup = CoroutineScope(
        Dispatchers.IO + SupervisorJob() + LaporanGalat.penangkap)
    private val _daftar = MutableStateFlow<List<ItemUnduhan>>(emptyList())
    val daftar: StateFlow<List<ItemUnduhan>> = _daftar
    @Volatile private var konteks: Context? = null
    @Volatile private var pekerja: Job? = null
    @Volatile private var kunciJalan: String? = null
    // Permintaan jeda/batal untuk item yang sedang jalan.
    @Volatile private var mintaJeda: String? = null
    @Volatile private var mintaBatal: String? = null
    @Volatile private var pantauJaringan = false
    private var simpanTerakhir = 0L

    fun folder(ctx: Context): File =
        File(ctx.filesDir, "unduhan").apply { mkdirs() }

    fun folderItem(ctx: Context, item: ItemUnduhan): File =
        File(folder(ctx), item.namaFolder)

    fun berkasVideo(ctx: Context, item: ItemUnduhan): File {
        val ext = item.ekstensi.ifBlank { "ts" }
        return File(folderItem(ctx, item), "video.$ext")
    }

    fun berkasSebagian(ctx: Context, item: ItemUnduhan): File =
        File(folderItem(ctx, item), "video.part")

    fun berkasAudio(ctx: Context, item: ItemUnduhan): File {
        val ext = item.ekstensiAudio.ifBlank { "ts" }
        return File(folderItem(ctx, item), "audio.$ext")
    }

    fun berkasAudioSebagian(ctx: Context, item: ItemUnduhan): File =
        File(folderItem(ctx, item), "audio.part")

    /** URI folder pilihan yang izin tulisnya masih hidup. */
    fun folderPilihan(ctx: Context): Uri? {
        val teks = Simpanan.folderUnduhanUri(ctx)
        if (teks.isBlank()) return null
        val uri = runCatching { Uri.parse(teks) }.getOrNull()
            ?: return null
        val hidup = ctx.contentResolver.persistedUriPermissions
            .any { it.uri == uri && it.isWritePermission }
        return if (hidup) uri else null
    }

    /** Nama folder tujuan untuk ditampilkan di dialog/Akun. */
    fun namaFolderTujuan(ctx: Context): String {
        val uriTeks = Simpanan.folderUnduhanUri(ctx)
        if (uriTeks.isBlank()) return "Folder khusus aplikasi"
        val nama = Simpanan.namaFolderUnduhan(ctx)
        val dasar = nama.ifBlank { "Folder pilihan" }
        return if (folderPilihan(ctx) != null) dasar
        else "$dasar (izin hilang, pilih ulang)"
    }

    private fun mimeBerkas(nama: String): String = when {
        nama.endsWith(".mp4") -> "video/mp4"
        nama.endsWith(".ts") -> "video/mp2t"
        nama.endsWith(".aac") -> "audio/aac"
        nama.endsWith(".vtt") -> "text/vtt"
        nama.endsWith(".img") -> "image/jpeg"
        else -> "application/octet-stream"
    }

    private fun salinSatuKeSaf(ctx: Context, folderDokumen: Uri,
                               berkas: File, nama: String): Uri {
        val resolver = ctx.contentResolver
        val dokumen = DocumentsContract.createDocument(resolver,
            folderDokumen, mimeBerkas(nama), nama)
            ?: throw java.io.IOException("dokumen tidak tercipta")
        resolver.openOutputStream(dokumen, "w")?.use { keluar ->
            berkas.inputStream().use { masuk -> masuk.copyTo(keluar) }
        } ?: throw java.io.IOException("folder tidak bisa ditulis")
        val ukuran = runCatching {
            resolver.openFileDescriptor(dokumen, "r")?.use {
                it.statSize
            } ?: -1L
        }.getOrDefault(-1L)
        if (ukuran in 0 until berkas.length())
            throw java.io.IOException("salinan tidak utuh")
        return dokumen
    }

    private fun hapusDokumenSaf(ctx: Context, uriTeks: String) {
        if (uriTeks.isBlank()) return
        runCatching {
            DocumentsContract.deleteDocument(ctx.contentResolver,
                Uri.parse(uriTeks))
        }
    }

    /**
     * Salin hasil akhir ke folder pilihan SAF. Unduhan segmen
     * tetap berjalan di folder aplikasi supaya jeda/lanjut
     * indeks segmen aman; yang disalin hanya berkas utuh
     * video+audio+sub. Sukses: berkas lokal besar dihapus dan
     * URI dokumen disimpan. Gagal: berkas lokal dipertahankan,
     * pesan jelas dikembalikan, unduhan tidak dianggap gagal.
     * Mengembalikan null bila sukses/tidak ada folder pilihan.
     */
    fun salinKeFolderPilihan(ctx: Context, item: ItemUnduhan): String? {
        val pohon = folderPilihan(ctx) ?: return null
        val video = berkasVideo(ctx, item)
        if (item.satuBerkas && video.exists() && video.length() > 0) {
            // Satu berkas MP4 langsung di folder pilihan, nama
            // rapi judul episode kualitas.
            return runCatching {
                val resolver = ctx.contentResolver
                val akarDokumen = DocumentsContract
                    .buildDocumentUriUsingTree(pohon,
                        DocumentsContract.getTreeDocumentId(pohon))
                val nama = (item.judul + " Episode " + item.episode +
                    " " + item.kualitas + "p.mp4")
                    .replace(Regex("[\\\\/:*?\"<>|]"), " ")
                    .trim().take(100)
                hapusDokumenSaf(ctx, item.uriVideo)
                val uri = salinSatuKeSaf(ctx, akarDokumen, video, nama)
                ubah(ctx, item.kunci) {
                    it.copy(uriVideo = uri.toString())
                }
                video.delete()
                null
            }.getOrElse { e ->
                "Folder pilihan tidak bisa ditulis (" +
                    (e.message ?: "izin folder hilang") +
                    "). Berkas MP4 tetap di folder aplikasi; " +
                    "pilih ulang folder di Akun > Unduhan."
            }
        }
        val audio = berkasAudio(ctx, item)
        val adaLokal = video.exists() || audio.exists() ||
            item.subBahasa.any { berkasSub(ctx, item, it).exists() }
        if (!adaLokal) return null
        return runCatching {
            val resolver = ctx.contentResolver
            val akarDokumen = DocumentsContract
                .buildDocumentUriUsingTree(pohon,
                    DocumentsContract.getTreeDocumentId(pohon))
            val namaFolder = (item.judul + " Episode " + item.episode +
                " " + item.kualitas + "p")
                .replace(Regex("[\\\\/:*?\"<>|]"), " ")
                .trim().take(80)
            val folderItemSaf = DocumentsContract.createDocument(
                resolver, akarDokumen,
                DocumentsContract.Document.MIME_TYPE_DIR, namaFolder)
                ?: throw java.io.IOException("folder episode gagal dibuat")
            var uriVideoBaru = item.uriVideo
            var uriAudioBaru = item.uriAudio
            val petaSub = runCatching { JSONObject(item.uriSub) }
                .getOrDefault(JSONObject())
            if (video.exists() && video.length() > 0) {
                hapusDokumenSaf(ctx, item.uriVideo)
                uriVideoBaru = salinSatuKeSaf(ctx, folderItemSaf,
                    video, "video." + item.ekstensi.ifBlank { "ts" })
                    .toString()
            }
            if (item.adaAudioTerpisah && audio.exists() &&
                audio.length() > 0) {
                hapusDokumenSaf(ctx, item.uriAudio)
                uriAudioBaru = salinSatuKeSaf(ctx, folderItemSaf,
                    audio, "audio." +
                        item.ekstensiAudio.ifBlank { "ts" }).toString()
            }
            for (bahasa in item.subBahasa) {
                val sub = berkasSub(ctx, item, bahasa)
                if (sub.exists() && sub.length() > 0) {
                    hapusDokumenSaf(ctx, petaSub.optString(bahasa))
                    petaSub.put(bahasa, salinSatuKeSaf(ctx,
                        folderItemSaf, sub, "sub-$bahasa.vtt")
                        .toString())
                }
            }
            ubah(ctx, item.kunci) {
                it.copy(uriVideo = uriVideoBaru,
                    uriAudio = uriAudioBaru,
                    uriSub = petaSub.toString())
            }
            // Salinan terbukti utuh: berkas lokal besar dilepas,
            // poster lokal kecil tetap untuk daftar Unduhan.
            if (uriVideoBaru.isNotBlank()) video.delete()
            if (uriAudioBaru.isNotBlank()) audio.delete()
            item.subBahasa.forEach { bahasa ->
                if (petaSub.optString(bahasa).isNotBlank())
                    berkasSub(ctx, item, bahasa).delete()
            }
            null
        }.getOrElse { e ->
            "Folder pilihan tidak bisa ditulis (" +
                (e.message ?: "izin folder hilang") +
                "). Hasil tetap tersimpan di folder aplikasi; " +
                "pilih ulang folder di Akun > Unduhan."
        }
    }

    fun berkasSub(ctx: Context, item: ItemUnduhan, bahasa: String): File =
        File(folderItem(ctx, item), "sub-$bahasa.vtt")

    fun berkasPoster(ctx: Context, item: ItemUnduhan): File =
        File(folderItem(ctx, item), "poster.img")

    private fun berkasIndeks(ctx: Context) =
        File(folder(ctx), "indeks.json")

    /** Muat antrean tersimpan; dipanggil saat aplikasi dibuka. */
    fun siapkan(ctx: Context) {
        val app = ctx.applicationContext
        konteks = app
        if (_daftar.value.isEmpty()) {
            val terbaca = runCatching {
                val teks = berkasIndeks(app).readText()
                val arr = JSONArray(teks)
                List(arr.length()) { ItemUnduhan.dariJson(arr.getJSONObject(it)) }
            }.getOrDefault(emptyList())
            // Proses mati di tengah jalan: item JALAN kembali antre,
            // indeks segmennya tetap jadi titik lanjut.
            _daftar.value = terbaca.map {
                if (it.status == StatusUnduhan.JALAN)
                    it.copy(status = StatusUnduhan.ANTRE, kecepatanBps = 0)
                else it
            }
            if (terbaca.any { it.status == StatusUnduhan.JALAN }) simpan(app)
        }
        pantauJaringan(app)
        if (_daftar.value.any {
                it.status == StatusUnduhan.ANTRE ||
                    it.status == StatusUnduhan.TUNGGU_WIFI
            }) jalankanPekerja(app)
    }

    private fun simpan(ctx: Context) {
        val sekarang = System.currentTimeMillis()
        simpanTerakhir = sekarang
        runCatching {
            val arr = JSONArray()
            _daftar.value.forEach { arr.put(it.keJson()) }
            val tujuan = berkasIndeks(ctx)
            val sementara = File(tujuan.parentFile, "indeks.json.tmp")
            sementara.writeText(arr.toString())
            if (!sementara.renameTo(tujuan)) {
                tujuan.writeText(arr.toString())
                sementara.delete()
            }
        }
    }

    private fun ubah(ctx: Context, kunci: String,
                     paksaSimpan: Boolean = true,
                     f: (ItemUnduhan) -> ItemUnduhan) {
        _daftar.value = _daftar.value.map {
            if (it.kunci == kunci) f(it) else it
        }
        // Progres byte berubah tiap segmen; tulis indeks dibatasi
        // supaya disk tidak ditulis ratusan kali per episode.
        if (paksaSimpan ||
            System.currentTimeMillis() - simpanTerakhir > 2000) simpan(ctx)
    }

    fun item(kunci: String): ItemUnduhan? =
        _daftar.value.firstOrNull { it.kunci == kunci }

    fun itemEpisode(id: Int, episode: Int): List<ItemUnduhan> =
        _daftar.value.filter { it.id == id && it.episode == episode }

    fun selesaiEpisode(id: Int, episode: Int): ItemUnduhan? =
        itemEpisode(id, episode)
            .firstOrNull { it.status == StatusUnduhan.SELESAI }

    /**
     * Masukkan ke antrean. Anti-dobel per judul+episode+kualitas+
     * audio: yang sudah ada dikembalikan apa adanya, tidak dibuat
     * dua. Mengembalikan item dan apakah baru dibuat.
     */
    fun antrekan(ctx: Context, baru: ItemUnduhan): Pair<ItemUnduhan, Boolean> {
        siapkan(ctx)
        val app = ctx.applicationContext
        item(baru.kunci)?.let { lama ->
            if (lama.status == StatusUnduhan.GAGAL ||
                lama.status == StatusUnduhan.JEDA) {
                ubah(app, lama.kunci) {
                    it.copy(status = StatusUnduhan.ANTRE, pesan = "")
                }
                jalankanPekerja(app)
                return item(lama.kunci)!! to false
            }
            return lama to false
        }
        _daftar.value = tambahKeAntrean(_daftar.value, baru).first
        simpan(app)
        jalankanPekerja(app)
        return baru to true
    }

    fun jeda(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        if (kunciJalan == kunci) {
            mintaJeda = kunci
        } else {
            ubah(app, kunci) {
                if (it.status == StatusUnduhan.ANTRE ||
                    it.status == StatusUnduhan.TUNGGU_WIFI)
                    it.copy(status = StatusUnduhan.JEDA, kecepatanBps = 0)
                else it
            }
        }
    }

    fun lanjut(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        siapkan(app)
        if (mintaJeda == kunci) mintaJeda = null
        ubah(app, kunci) {
            if (it.status == StatusUnduhan.JEDA ||
                it.status == StatusUnduhan.GAGAL ||
                it.status == StatusUnduhan.TUNGGU_WIFI)
                it.copy(status = StatusUnduhan.ANTRE, pesan = "")
            else it
        }
        jalankanPekerja(app)
    }

    /** Batal: item dan berkas sebagian + sub dibersihkan. */
    fun batal(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        if (kunciJalan == kunci) {
            mintaBatal = kunci
        } else {
            hapus(app, kunci)
        }
    }

    /** Hapus item beserta video, sub pendamping, dan posternya. */
    fun hapus(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        if (kunciJalan == kunci) {
            mintaBatal = kunci
            return
        }
        val item = item(kunci) ?: return
        // Berkas di folder pilihan ikut dihapus lewat URI-nya.
        hapusDokumenSaf(app, item.uriVideo)
        hapusDokumenSaf(app, item.uriAudio)
        runCatching {
            val peta = JSONObject(item.uriSub)
            peta.keys().forEach { hapusDokumenSaf(app, peta.optString(it)) }
        }
        folderItem(app, item).deleteRecursively()
        _daftar.value = _daftar.value.filter { it.kunci != kunci }
        simpan(app)
    }

    fun catatPosisi(ctx: Context, kunci: String, posisi: Long) {
        if (posisi <= 0) return
        ubah(ctx.applicationContext, kunci, paksaSimpan = false) {
            it.copy(posisiTontonan = posisi)
        }
    }

    fun ruangKosong(ctx: Context): Long = runCatching {
        StatFs(ctx.filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    fun totalTerpakai(ctx: Context): Long =
        folder(ctx).walkTopDown().filter { it.isFile }
            .sumOf { it.length() }

    fun adaWifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
            ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun adaJaringan(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
            ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            ?: return false
        return caps.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun pantauJaringan(ctx: Context) {
        if (pantauJaringan) return
        pantauJaringan = true
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
            ?: return
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        // Wi-Fi kembali: yang menunggu jalan lagi
                        // sendiri tanpa penonton menekan apa pun.
                        if (_daftar.value.any {
                                it.status == StatusUnduhan.TUNGGU_WIFI ||
                                    it.status == StatusUnduhan.ANTRE
                            }) jalankanPekerja(ctx)
                    }
                    override fun onLost(network: Network) {
                        // Kontrol mesin memeriksa jaringan tiap
                        // segmen, jadi pindah ke seluler menjeda
                        // di sela segmen berikutnya.
                    }
                })
        }
    }

    private fun jalankanPekerja(ctx: Context) {
        val app = ctx.applicationContext
        konteks = app
        if (pekerja?.isActive == true) {
            LayananUnduhan.mulai(app)
            return
        }
        LayananUnduhan.mulai(app)
        pekerja = lingkup.launch {
            while (true) {
                val berikut = _daftar.value.firstOrNull {
                    it.status == StatusUnduhan.ANTRE
                } ?: break
                kerjakan(app, berikut)
            }
            kunciJalan = null
        }
    }

    private fun kontrol(ctx: Context, kunci: String): KontrolUnduh {
        if (mintaBatal == kunci) return KontrolUnduh.BATAL
        if (mintaJeda == kunci) return KontrolUnduh.JEDA
        if (Simpanan.wifiSajaUnduhan(ctx) && !adaWifi(ctx))
            return KontrolUnduh.JEDA_WIFI
        return KontrolUnduh.LANJUT
    }

    private suspend fun kerjakan(ctx: Context, awal: ItemUnduhan) {
        val kunci = awal.kunci
        kunciJalan = kunci
        mintaJeda = null
        mintaBatal = null
        try {
            if (Simpanan.wifiSajaUnduhan(ctx) && !adaWifi(ctx)) {
                ubah(ctx, kunci) {
                    it.copy(status = StatusUnduhan.TUNGGU_WIFI,
                        kecepatanBps = 0,
                        pesan = "Menunggu Wi-Fi. Unduhan lanjut sendiri " +
                            "saat Wi-Fi tersambung.")
                }
                // Tunggu di antrean pekerja sampai Wi-Fi kembali
                // atau penonton membatalkan/menjeda.
                while (true) {
                    delay(3000)
                    val kini = item(kunci) ?: return
                    if (kini.status != StatusUnduhan.TUNGGU_WIFI) return
                    if (mintaBatal == kunci) throw BatalUnduh()
                    if (mintaJeda == kunci) throw JedaUnduh()
                    if (!Simpanan.wifiSajaUnduhan(ctx) || adaWifi(ctx)) break
                }
            }
            // Cek ruang sebelum menghabiskan kuota.
            val itemKini = item(kunci) ?: return
            val sisaPerkiraan = (itemKini.bytePerkiraan -
                itemKini.byteSelesai).coerceAtLeast(0)
            if (sisaPerkiraan > 0 &&
                ruangKosong(ctx) < sisaPerkiraan + 50L * 1024 * 1024) {
                ubah(ctx, kunci) {
                    it.copy(status = StatusUnduhan.GAGAL, kecepatanBps = 0,
                        pesan = "Ruang kosong tidak cukup. Perkiraan " +
                            "butuh ${formatUkuran(sisaPerkiraan)}, " +
                            "tersisa ${formatUkuran(ruangKosong(ctx))}.")
                }
                return
            }
            ubah(ctx, kunci) {
                it.copy(status = StatusUnduhan.JALAN, pesan = "")
            }
            // Calon segar tiap mulai/lanjut/ulang: tautan lama
            // tidak pernah disimpan, yang disimpan indeks segmen.
            var percobaanSegar = 0
            while (true) {
                percobaanSegar++
                val itemSegar = item(kunci) ?: return
                val calon = ambilCalonSegar(ctx, itemSegar)
                if (calon.isEmpty()) throw GalatUnduh(
                    if (itemSegar.audio == "en")
                        "Dub Inggris tidak tersedia untuk episode ini."
                    else "Sumber video tidak ditemukan untuk episode ini.")
                // Calon yang benar punya kualitas pilihan; tidak
                // ada = gagal jujur, tidak turun diam-diam.
                var terpilih: Calon? = null
                var galatKualitas = ""
                for (c in calon) {
                    val cocok = withContext(Dispatchers.IO) {
                        runCatching {
                            MesinUnduh.probeKualitas(Katalog.http, c,
                                itemSegar.durasiDetik)
                        }.getOrElse { e ->
                            galatKualitas = e.message ?: ""
                            emptyMap()
                        }
                    }
                    if (itemSegar.kualitas in cocok) {
                        terpilih = c
                        val perkiraan = cocok[itemSegar.kualitas] ?: 0L
                        if (perkiraan > 0) ubah(ctx, kunci) {
                            it.copy(bytePerkiraan = perkiraan)
                        }
                        break
                    }
                }
                val calonPilih = terpilih ?: throw GalatUnduh(
                    "Kualitas ${itemSegar.kualitas}p tidak tersedia " +
                        "untuk episode ini. Hapus lalu pilih kualitas lain." +
                        if (galatKualitas.isNotBlank())
                            " ($galatKualitas)" else "")
                try {
                    unduhSatu(ctx, item(kunci) ?: return, calonPilih)
                    break
                } catch (e: GalatUnduh) {
                    // Tautan basi di tengah jalan: ambil calon segar
                    // sekali lagi dan lanjut dari indeks segmen.
                    if (percobaanSegar >= 2 ||
                        !(e.message ?: "").contains("kedaluwarsa"))
                        throw e
                }
            }
        } catch (e: JedaUnduh) {
            ubah(ctx, kunci) {
                it.copy(
                    status = if (e.karenaWifi)
                        StatusUnduhan.TUNGGU_WIFI else StatusUnduhan.JEDA,
                    kecepatanBps = 0,
                    pesan = if (e.karenaWifi)
                        "Menunggu Wi-Fi. Unduhan lanjut sendiri " +
                            "saat Wi-Fi tersambung." else "")
            }
            if (e.karenaWifi) {
                // Antre ulang di belakang supaya pekerja menunggu
                // lewat jalur tunggu Wi-Fi, bukan berhenti total.
                lingkup.launch {
                    delay(5000)
                    val kini = item(kunci)
                    if (kini?.status == StatusUnduhan.TUNGGU_WIFI) {
                        ubah(ctx, kunci) {
                            it.copy(status = StatusUnduhan.ANTRE)
                        }
                        jalankanPekerja(ctx)
                    }
                }
            }
        } catch (e: BatalUnduh) {
            val item = item(kunci)
            if (item != null) {
                hapusDokumenSaf(ctx, item.uriVideo)
                hapusDokumenSaf(ctx, item.uriAudio)
                folderItem(ctx, item).deleteRecursively()
            }
            _daftar.value = _daftar.value.filter { it.kunci != kunci }
            simpan(ctx)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            ubah(ctx, kunci) {
                it.copy(status = StatusUnduhan.GAGAL, kecepatanBps = 0,
                    pesan = e.message ?: "Unduhan gagal.")
            }
        } finally {
            if (kunciJalan == kunci) kunciJalan = null
            if (mintaJeda == kunci) mintaJeda = null
            if (mintaBatal == kunci) mintaBatal = null
        }
    }

    private suspend fun ambilCalonSegar(ctx: Context,
                                        item: ItemUnduhan): List<Calon> {
        val semua = withTimeoutOrNull(60_000) {
            Sumber.calon(item.id, item.episode, paksaSegar = true,
                cadanganId = item.cadanganId,
                cadanganRute = item.cadanganRute,
                bersihTambahan = item.bersihTambahan,
                tolakPenyedia = item.tolakPenyedia,
                cadanganEpisode = item.cadanganEpisode,
                judulTeks = item.judul, donghua = item.donghua,
                tungguSemua = true)
        } ?: emptyList()
        val mauDub = item.audio == "en"
        return Simpanan.urutSehat(ctx, semua)
            .filter { it.bersih && it.selaras && it.dub == mauDub }
    }

    private suspend fun unduhSatu(ctx: Context, item: ItemUnduhan,
                                  calon: Calon) {
        val kunci = item.kunci
        val sebagian = berkasSebagian(ctx, item)
        val sebagianAudio = berkasAudioSebagian(ctx, item)
        val sudahAda = berkasVideo(ctx, item)
        val audioSudahAda = berkasAudio(ctx, item)
        val videoUtuh = (sudahAda.exists() && sudahAda.length() > 0) ||
            item.uriVideo.isNotBlank()
        val audioUtuh = !item.adaAudioTerpisah ||
            (audioSudahAda.exists() && audioSudahAda.length() > 0) ||
            item.uriAudio.isNotBlank()
        val hasil: HasilMesin
        if (item.indeksSegmen >= item.totalSegmen &&
            item.totalSegmen > 0 && videoUtuh && audioUtuh &&
            item.totalAudio <= item.indeksAudio) {
            // Video+audio sudah utuh dari percobaan sebelumnya,
            // tinggal sub dan salin folder pilihan.
            hasil = HasilMesin(item.ekstensi.ifBlank { "ts" },
                item.totalSegmen,
                maxOf(item.byteSelesai, sudahAda.length()),
                item.durasiDetik.toDouble(),
                ekstensiAudio = item.ekstensiAudio,
                totalSegmenAudio = item.totalAudio,
                adaAudioTerpisah = item.adaAudioTerpisah)
        } else {
            hasil = MesinUnduh.unduh(Katalog.http, calon, item.kualitas,
                sebagian, item.indeksSegmen, item.totalSegmen,
                kontrol = { kontrol(ctx, kunci) },
                onProgres = { p ->
                    ubah(ctx, kunci, paksaSimpan = false) {
                        it.copy(indeksSegmen = p.indeksVideo,
                            totalSegmen = p.totalVideo,
                            indeksAudio = p.indeksAudio,
                            totalAudio = p.totalAudio,
                            byteSelesai = p.byteSelesai,
                            bytePerkiraan = p.bytePerkiraan,
                            kecepatanBps = p.kecepatanBps,
                            sisaDetik = p.sisaDetik)
                    }
                    // Indeks segmen titik lanjut wajib tersimpan
                    // berkala, bukan hanya di memori.
                    if (p.indeksSelesai % 5 == 0) simpan(ctx)
                },
                berkasAudioSebagian = sebagianAudio,
                bahasaAudio = item.audio,
                mulaiIndeksAudio = item.indeksAudio,
                totalSegmenAudioDiketahui = item.totalAudio)
            if (sebagian.exists()) {
                val tujuan = File(folderItem(ctx, item),
                    "video.${hasil.ekstensi}")
                if (tujuan.exists()) tujuan.delete()
                if (!sebagian.renameTo(tujuan)) {
                    sebagian.copyTo(tujuan, overwrite = true)
                    sebagian.delete()
                }
            }
            if (hasil.adaAudioTerpisah && sebagianAudio.exists()) {
                val tujuanAudio = File(folderItem(ctx, item),
                    "audio.${hasil.ekstensiAudio.ifBlank { "ts" }}")
                if (tujuanAudio.exists()) tujuanAudio.delete()
                if (!sebagianAudio.renameTo(tujuanAudio)) {
                    sebagianAudio.copyTo(tujuanAudio, overwrite = true)
                    sebagianAudio.delete()
                }
            }
        }
        ubah(ctx, kunci) {
            it.copy(indeksSegmen = hasil.totalSegmen,
                totalSegmen = hasil.totalSegmen,
                indeksAudio = hasil.totalSegmenAudio,
                totalAudio = hasil.totalSegmenAudio,
                ekstensiAudio = hasil.ekstensiAudio,
                adaAudioTerpisah = hasil.adaAudioTerpisah,
                byteSelesai = hasil.byteTotal + hasil.byteAudio,
                bytePerkiraan = hasil.byteTotal + hasil.byteAudio,
                ekstensi = hasil.ekstensi,
                durasiDetik = if (hasil.durasiDetik > 0)
                    hasil.durasiDetik.toInt() else it.durasiDetik,
                kecepatanBps = 0, sisaDetik = 0)
        }
        // Poster pendamping supaya tab Unduhan tetap bergambar
        // tanpa jaringan.
        withContext(Dispatchers.IO) {
            runCatching {
                val alamat = item.poster.ifBlank { item.banner }
                if (alamat.isNotBlank() &&
                    !berkasPoster(ctx, item).exists()) {
                    Katalog.http.newCall(
                        okhttp3.Request.Builder().url(alamat).build()
                    ).execute().use { r ->
                        if (r.isSuccessful) r.body?.bytes()?.let { isi ->
                            berkasPoster(ctx, item).writeBytes(isi)
                        }
                    }
                }
            }
        }
        // Sub 2-3 bahasa: pilihan penonton dulu, lalu Bahasa
        // Indonesia dan Inggris, hanya trek yang benar ada.
        val tersedia = calon.subs.map { it.lang }.distinct()
        val bahasa = MesinUnduh.bahasaSubUnduhanPilihan(
            item.subPilihan, tersedia)
        val berhasil = mutableListOf<String>()
        for (b in bahasa) {
            when (kontrol(ctx, kunci)) {
                KontrolUnduh.JEDA -> throw JedaUnduh()
                KontrolUnduh.JEDA_WIFI -> throw JedaUnduh(true)
                KontrolUnduh.BATAL -> throw BatalUnduh()
                KontrolUnduh.LANJUT -> Unit
            }
            val ok = withContext(Dispatchers.IO) {
                MesinUnduh.unduhSub(Katalog.http, calon, b,
                    berkasSub(ctx, item, b))
            }
            if (ok) berhasil += b
        }
        if (bahasa.isNotEmpty() && berhasil.isEmpty() &&
            item.subBahasa.isEmpty())
            throw GalatUnduh(
                "Video selesai, subtitel gagal diunduh. " +
                    "Tekan ulang untuk mengambil subtitelnya.")
        val subAkhir = (berhasil + item.subBahasa)
            .filter { it in bahasa }.distinct()
        ubah(ctx, kunci) {
            it.copy(subBahasa = subAkhir)
        }
        // Gabung jadi SATU berkas MP4: video+audio+sub tertanam
        // trek teks (bukan dibakar). Tanpa sub = video+audio
        // saja. Codec tidak bisa MP4 tanpa encode ulang =
        // pendamping dipertahankan, pesannya jujur.
        var pesanMux: String? = null
        val itemMux = item(kunci) ?: item
        if (!itemMux.satuBerkas && itemMux.uriVideo.isBlank()) {
            val berkasV = berkasVideo(ctx, itemMux)
            val berkasA = berkasAudio(ctx, itemMux)
                .takeIf { itemMux.adaAudioTerpisah && it.exists() }
            val subTanam = subAkhir.mapNotNull { b ->
                berkasSub(ctx, itemMux, b)
                    .takeIf { it.exists() && it.length() > 0 }
                    ?.let { MuxMp4.SubTanam(b, it) }
            }
            val ruangMux = berkasV.length() +
                (berkasA?.length() ?: 0L) + 50L * 1024 * 1024
            pesanMux = when {
                !berkasV.exists() -> "Berkas video tidak ditemukan " +
                    "untuk digabung."
                ruangKosong(ctx) < ruangMux ->
                    "Ruang kosong tidak cukup untuk menggabung " +
                        "satu berkas; tersimpan sebagai pendamping."
                else -> withContext(Dispatchers.IO) {
                    val hasilMux = File(folderItem(ctx, itemMux),
                        "hasil.mp4")
                    val galat = MuxMp4.gabung(berkasV, berkasA,
                        subTanam, hasilMux)
                    if (galat == null) {
                        val tujuan = File(folderItem(ctx, itemMux),
                            "video.mp4")
                        if (berkasV != tujuan) berkasV.delete()
                        berkasA?.delete()
                        subTanam.forEach { it.berkasVtt.delete() }
                        if (tujuan.exists()) tujuan.delete()
                        if (!hasilMux.renameTo(tujuan)) {
                            hasilMux.copyTo(tujuan, overwrite = true)
                            hasilMux.delete()
                        }
                        ubah(ctx, kunci) {
                            it.copy(ekstensi = "mp4",
                                adaAudioTerpisah = false,
                                satuBerkas = true,
                                byteSelesai = tujuan.length(),
                                bytePerkiraan = tujuan.length())
                        }
                        null
                    } else {
                        hasilMux.delete()
                        "Belum bisa digabung satu berkas: $galat " +
                            "Tersimpan video, audio, dan subtitel " +
                            "pendamping."
                    }
                }
            }
        }
        // Hasil akhir disalin ke folder pilihan SAF bila ada;
        // gagal salin tidak menggagalkan unduhan, berkas lokal
        // dipertahankan dan pesannya jelas.
        val pesanFolder = withContext(Dispatchers.IO) {
            salinKeFolderPilihan(ctx, item(kunci) ?: item)
        }
        ubah(ctx, kunci) {
            it.copy(status = StatusUnduhan.SELESAI,
                subBahasa = subAkhir, kecepatanBps = 0, sisaDetik = 0,
                pesan = listOfNotNull(
                    pesanMux,
                    pesanFolder,
                    if (bahasa.size > berhasil.size &&
                        subAkhir.size < bahasa.size)
                        "Sebagian subtitel tidak tersedia." else null,
                    if (pesanFolder == null &&
                        it.uriVideo.isNotBlank())
                        if (it.satuBerkas)
                            "Satu berkas MP4 di folder pilihan, " +
                                "audio dan subtitel tertanam."
                        else "Tersimpan di folder pilihan."
                    else if (it.satuBerkas)
                        "Satu berkas MP4, audio dan subtitel " +
                            "tertanam."
                    else null,
                ).joinToString(" "))
        }
    }
}


/**
 * Masukkan item ke antrean tanpa dobel kunci yang sama.
 * Murni supaya bisa diuji tanpa jaringan dan layanan.
 */
fun tambahKeAntrean(daftar: List<ItemUnduhan>,
                    baru: ItemUnduhan): Pair<List<ItemUnduhan>, Boolean> =
    if (daftar.any { it.kunci == baru.kunci }) daftar to false
    else (daftar + baru) to true
