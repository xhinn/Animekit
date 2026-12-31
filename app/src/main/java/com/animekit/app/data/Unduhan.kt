package com.animekit.app.data

import android.content.Context
import com.animekit.app.R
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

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
    // Hasil probe berkas akhir: 0/kosong = belum terverifikasi
    // (item lama sebelum gerbang probe), wajib unduh ulang.
    val kualitasAktual: Int = 0,
    val lebarAktual: Int = 0,
    val tinggiAktual: Int = 0,
    val audioAktual: String = "",
    val namaBerkasAkhir: String = "",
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
    // Bukti resume aman per berkas: byte persis untuk indeks
    // tersimpan + sidik susunan segmen. Item lama bernilai
    // 0/kosong = bukti kurang, mesin mulai bersih.
    val byteVideoSebagian: Long = 0,
    val byteAudioSebagian: Long = 0,
    val sidikVideo: String = "",
    val sidikAudio: String = "",
    // Identitas MP4 langsung untuk resume beridentitas.
    val mp4Total: Long = 0,
    val mp4Etag: String = "",
    val mp4LastModified: String = "",
    val mp4Sidik: String = "",
    // Antre ulang otomatis kegagalan sementara.
    val percobaanAntreUlang: Int = 0,
    val antreUlangPada: Long = 0,
    // Bahasa audio aktual hasil probe berkas akhir.
    val audioBahasaAktual: String = "",
) {
    // Kunci memperhitungkan pilihan sub: antre ulang sub beda
    // sesudah selesai terverifikasi membuat item baru, bukan
    // menimpa hasil lama. Bawaan id+en mempertahankan kunci
    // lama supaya folder item lama tidak berpindah.
    val kunci: String get() = "$id-$episode-$kualitas-$audio" +
        if (subPilihan == "id+en") "" else "-$subPilihan"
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
        .put("kualitasAktual", kualitasAktual)
        .put("lebarAktual", lebarAktual)
        .put("tinggiAktual", tinggiAktual)
        .put("audioAktual", audioAktual)
        .put("namaBerkasAkhir", namaBerkasAkhir)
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
        .put("byteVideoSebagian", byteVideoSebagian)
        .put("byteAudioSebagian", byteAudioSebagian)
        .put("sidikVideo", sidikVideo)
        .put("sidikAudio", sidikAudio)
        .put("mp4Total", mp4Total)
        .put("mp4Etag", mp4Etag)
        .put("mp4LastModified", mp4LastModified)
        .put("mp4Sidik", mp4Sidik)
        .put("percobaanAntreUlang", percobaanAntreUlang)
        .put("antreUlangPada", antreUlangPada)
        .put("audioBahasaAktual", audioBahasaAktual)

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
                kualitasAktual = o.optInt("kualitasAktual"),
                lebarAktual = o.optInt("lebarAktual"),
                tinggiAktual = o.optInt("tinggiAktual"),
                audioAktual = o.optString("audioAktual"),
                namaBerkasAkhir = o.optString("namaBerkasAkhir"),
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
                byteVideoSebagian = o.optLong("byteVideoSebagian"),
                byteAudioSebagian = o.optLong("byteAudioSebagian"),
                sidikVideo = o.optString("sidikVideo"),
                sidikAudio = o.optString("sidikAudio"),
                mp4Total = o.optLong("mp4Total"),
                mp4Etag = o.optString("mp4Etag"),
                mp4LastModified = o.optString("mp4LastModified"),
                mp4Sidik = o.optString("mp4Sidik"),
                percobaanAntreUlang =
                    o.optInt("percobaanAntreUlang"),
                antreUlangPada = o.optLong("antreUlangPada"),
                audioBahasaAktual =
                    o.optString("audioBahasaAktual"),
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

fun formatSisaWaktu(ctx: Context, detik: Long): String = when {
    detik <= 0 -> ""
    detik < 60 -> ctx.getString(R.string.sisa_detik, detik)
    detik < 3600 -> ctx.getString(R.string.sisa_menit, detik / 60)
    else -> ctx.getString(R.string.sisa_jam_menit,
        detik / 3600, (detik % 3600) / 60)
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
    // FGS timeout: item jalan kembali ANTRE, bukan JEDA.
    @Volatile private var mintaTimeout: String? = null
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

    /**
     * Izin folder pilihan hilang: pilihan kembali ke folder
     * aplikasi, simpanan URI dibersihkan supaya dialog tidak
     * membuka pemilih lagi dan hasil tidak gagal folder.
     */
    fun bersihkanFolderHilang(ctx: Context) {
        if (Simpanan.folderUnduhanUri(ctx).isNotBlank() &&
            folderPilihan(ctx) == null)
            Simpanan.ubahFolderUnduhan(ctx, "", "")
    }

    /** Nama folder tujuan untuk ditampilkan di dialog/Akun. */
    fun namaFolderTujuan(ctx: Context): String {
        val uriTeks = Simpanan.folderUnduhanUri(ctx)
        if (uriTeks.isBlank())
            return ctx.getString(R.string.folder_khusus_aplikasi)
        val nama = Simpanan.namaFolderUnduhan(ctx)
        val dasar = nama.ifBlank { ctx.getString(R.string.folder_pilihan) }
        return if (folderPilihan(ctx) != null) dasar
        else ctx.getString(R.string.folder_izin_hilang, dasar)
    }

    private fun mimeBerkas(nama: String): String = when {
        nama.endsWith(".mp4") -> "video/mp4"
        nama.endsWith(".ts") -> "video/mp2t"
        nama.endsWith(".aac") -> "audio/aac"
        nama.endsWith(".vtt") -> "text/vtt"
        nama.endsWith(".img") -> "image/jpeg"
        else -> "application/octet-stream"
    }

    /**
     * Nama berkas akhir dari hasil aktual probe: kualitas
     * aktual, bahasa audio aktual (jatuh ke pilihan bila
     * metadata probe kosong), dan sub yang benar ikut
     * (subBahasa), bukan label pilihan yang belum terbukti.
     * Judul panjang dipotong judulnya saja; akhiran episode/
     * kualitas/audio/sub/.mp4 selalu utuh.
     */
    fun namaHasilUnduhan(item: ItemUnduhan): String {
        val kualitas = item.kualitasAktual.takeIf { it > 0 }
            ?: item.kualitas
        val bahasaAudio = UraiHls.normalisasiBahasaAudio(
            item.audioBahasaAktual.ifBlank { item.audio })
        val audio = "Audio " + if (bahasaAudio == "en") "EN"
            else "JA"
        val sub = when {
            item.subBahasa.isNotEmpty() -> "Sub " +
                item.subBahasa.map { it.uppercase() }
                    .joinToString("+")
            item.subPilihan == "off" -> "Sub OFF"
            else -> "Sub " + item.subPilihan.uppercase()
        }
        val akhiran = " Episode " + item.episode + " " +
            kualitas + "p " + audio + " " + sub + ".mp4"
        val judulBersih = item.judul
            .replace(Regex("[\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val maksJudul = (110 - akhiran.length).coerceAtLeast(1)
        return judulBersih.take(maksJudul).trimEnd() + akhiran
    }

    private fun hashBerkas(berkas: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        berkas.inputStream().use { masuk ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = masuk.read(buf)
                if (n == -1) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hashDokumenSaf(ctx: Context, uri: Uri): String {
        val md = MessageDigest.getInstance("SHA-256")
        ctx.contentResolver.openInputStream(uri)?.use { masuk ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = masuk.read(buf)
                if (n == -1) break
                md.update(buf, 0, n)
            }
        } ?: throw GalatUnduh("galat_salinan_tidak_terbaca")
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun namaDokumenSaf(ctx: Context, uri: Uri): String =
        runCatching {
            ctx.contentResolver.query(uri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null)?.use { kursor ->
                if (kursor.moveToFirst()) kursor.getString(0) else null
            }
        }.getOrNull() ?: ""

    /**
     * Hapus dokumen bernama persis sama di akar folder pilihan.
     * createDocument Android membuat "nama (1).mp4" bila nama
     * sudah ada; berkas lama salah kualitas/bisu lalu tetap
     * yang dibuka penonton dari folder.
     */
    private fun hapusNamaSamaSaf(ctx: Context, pohon: Uri,
                                 nama: String) {
        val resolver = ctx.contentResolver
        val anak = DocumentsContract.buildChildDocumentsUriUsingTree(
            pohon, DocumentsContract.getTreeDocumentId(pohon))
        val target = mutableListOf<Uri>()
        resolver.query(anak, arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null)?.use { kursor ->
            while (kursor.moveToNext()) {
                if (kursor.getString(1) == nama) {
                    target += DocumentsContract
                        .buildDocumentUriUsingTree(pohon,
                            kursor.getString(0))
                }
            }
        }
        target.forEach { uri ->
            runCatching {
                DocumentsContract.deleteDocument(resolver, uri)
            }
        }
    }

    private fun salinSatuKeSaf(ctx: Context, folderDokumen: Uri,
                               berkas: File, nama: String): Uri {
        val resolver = ctx.contentResolver
        val dokumen = DocumentsContract.createDocument(resolver,
            folderDokumen, mimeBerkas(nama), nama)
            ?: throw GalatUnduh("galat_dokumen_tidak_tercipta")
        try {
            resolver.openOutputStream(dokumen, "wt")?.use { keluar ->
                berkas.inputStream().use { masuk ->
                    masuk.copyTo(keluar) }
            } ?: throw GalatUnduh("galat_folder_tidak_bisa_ditulis")
            val ukuran = runCatching {
                resolver.openFileDescriptor(dokumen, "r")?.use {
                    it.statSize
                } ?: -1L
            }.getOrDefault(-1L)
            if (ukuran != berkas.length())
                throw GalatUnduh("galat_salinan_tidak_utuh_ukuran",
                    ukuran, berkas.length())
            if (hashDokumenSaf(ctx, dokumen) != hashBerkas(berkas))
                throw GalatUnduh("galat_salinan_hash")
        } catch (e: Exception) {
            // Salinan gagal tidak ditinggalkan sebagai berkas
            // setengah jadi yang bisa dibuka penonton.
            runCatching {
                DocumentsContract.deleteDocument(resolver, dokumen)
            }
            throw e
        }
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
    fun salinKeFolderPilihan(ctx: Context, item: ItemUnduhan): GalatUnduh? {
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
                val nama = namaHasilUnduhan(item)
                val namaLama = (item.judul + " Episode " +
                    item.episode + " " + item.kualitas + "p.mp4")
                    .map { c ->
                        if (c in "\\/:*?<>|") ' ' else c
                    }.joinToString("").trim().take(100)
                hapusDokumenSaf(ctx, item.uriVideo)
                hapusNamaSamaSaf(ctx, pohon, nama)
                if (namaLama != nama) hapusNamaSamaSaf(ctx, pohon,
                    namaLama)
                val uri = salinSatuKeSaf(ctx, akarDokumen, video, nama)
                val namaAktual = namaDokumenSaf(ctx, uri)
                    .ifBlank { nama }
                ubah(ctx, item.kunci) {
                    it.copy(uriVideo = uri.toString(),
                        namaBerkasAkhir = namaAktual)
                }
                video.delete()
                null
            }.getOrElse { e ->
                e as? GalatUnduh
                    ?: GalatUnduh("galat_folder_tidak_bisa_ditulis")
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
                ?: throw GalatUnduh("galat_folder_episode")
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
            e as? GalatUnduh
                ?: GalatUnduh("galat_folder_tidak_bisa_ditulis")
        }
    }

    fun berkasSub(ctx: Context, item: ItemUnduhan, bahasa: String): File =
        File(folderItem(ctx, item), "sub-$bahasa.vtt")

    fun berkasPoster(ctx: Context, item: ItemUnduhan): File =
        File(folderItem(ctx, item), "poster.img")

    private fun berkasIndeks(ctx: Context) =
        File(folder(ctx), "indeks.json")

    /** Muat antrean tersimpan; dipanggil saat aplikasi dibuka.
     *  Dikunci: layanan, WorkManager, dan layar bisa memanggil
     *  bersamaan lalu menimpa antrean yang baru berubah. */
    @Synchronized
    fun siapkan(ctx: Context) {
        val app = ctx.applicationContext
        konteks = app
        bersihkanFolderHilang(app)
        if (_daftar.value.isEmpty()) {
            // Indeks utama rusak: muat cadangan .bak rotasi
            // terakhir, antrean tidak hilang total.
            val terbaca = uraiIndeksAntrean(
                runCatching { berkasIndeks(app).readText() }
                    .getOrNull())
                ?: uraiIndeksAntrean(runCatching {
                    File(folder(app), "indeks.json.bak")
                        .readText() }.getOrNull())
                ?: emptyList()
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
            }) {
            jalankanPekerja(app)
            // Bangun lagi sesudah proses mati/restart walau
            // aplikasi tidak dibuka penonton.
            PekerjaUnduhan.jadwalkan(app)
        }
    }

    @Synchronized
    private fun simpan(ctx: Context) {
        val sekarang = System.currentTimeMillis()
        simpanTerakhir = sekarang
        runCatching {
            val arr = JSONArray()
            _daftar.value.forEach { arr.put(it.keJson()) }
            val tujuan = berkasIndeks(ctx)
            val sementara = File(tujuan.parentFile, "indeks.json.tmp")
            sementara.writeText(arr.toString())
            // Rotasi cadangan: indeks utama lama yang masih
            // sah jadi .bak sebelum diganti yang baru.
            if (tujuan.exists() &&
                uraiIndeksAntrean(runCatching {
                    tujuan.readText() }.getOrNull()) != null)
                runCatching {
                    tujuan.copyTo(File(tujuan.parentFile,
                        "indeks.json.bak"), overwrite = true)
                }
            if (!sementara.renameTo(tujuan)) {
                tujuan.writeText(arr.toString())
                sementara.delete()
            }
        }
    }

    private fun ubah(ctx: Context, kunci: String,
                     paksaSimpan: Boolean = true,
                     f: (ItemUnduhan) -> ItemUnduhan) {
        // Atomik: pekerja dan tombol di layar bisa mengubah bersamaan.
        _daftar.update { lama ->
            lama.map { if (it.kunci == kunci) f(it) else it }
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

    /**
     * Item selesai untuk putar offline: audio pilihan
     * penonton didahulukan, lalu kualitas aktual tertinggi.
     */
    fun selesaiEpisode(id: Int, episode: Int,
                       audioPilihan: String? = null): ItemUnduhan? =
        itemEpisode(id, episode)
            .filter { it.status == StatusUnduhan.SELESAI }
            .sortedWith(compareByDescending<ItemUnduhan> {
                    audioPilihan == null || it.audio == audioPilihan }
                .thenByDescending { it.kualitasAktual })
            .firstOrNull()

    /**
     * Masukkan ke antrean. Anti-dobel per judul+episode+kualitas+
     * audio: yang sudah ada dikembalikan apa adanya, tidak dibuat
     * dua. Mengembalikan item dan apakah baru dibuat.
     */
    fun antrekan(ctx: Context, baru: ItemUnduhan): Pair<ItemUnduhan, Boolean> {
        siapkan(ctx)
        val app = ctx.applicationContext
        // Sub beda pada item belum selesai (kunci lama sama
        // untuk bawaan): perbarui pilihan sub item itu,
        // jangan buat dobel dan jangan abaikan pilihan baru.
        _daftar.value.firstOrNull {
            // Kunci baru sudah ada: ditangani di bawah, tanpa dobel.
            item(baru.kunci) == null &&
            it.id == baru.id && it.episode == baru.episode &&
                it.kualitas == baru.kualitas &&
                it.audio == baru.audio &&
                it.subPilihan != baru.subPilihan &&
                (it.status in setOf(StatusUnduhan.ANTRE,
                    StatusUnduhan.TUNGGU_WIFI,
                    StatusUnduhan.JEDA, StatusUnduhan.GAGAL) ||
                    // Selesai belum terverifikasi: antre ulang
                    // item yang sama; selesai terverifikasi
                    // sub beda membuat item baru di bawah.
                    (it.status == StatusUnduhan.SELESAI &&
                        (!it.satuBerkas ||
                            it.kualitasAktual == 0 ||
                            it.audioAktual.isBlank())))
        }?.let { lama ->
            val diubah = lama.copy(subPilihan = baru.subPilihan,
                subBahasa = baru.subBahasa,
                status = StatusUnduhan.ANTRE,
                percobaanAntreUlang = 0,
                antreUlangPada = 0, pesan = "")
            // Kunci (dan nama folder) ikut pilihan sub: pindahkan
            // berkas sebagian supaya tetap tersambung.
            folderItem(app, lama).renameTo(folderItem(app, diubah))
            ubah(app, lama.kunci) { diubah }
            jalankanPekerja(app)
            PekerjaUnduhan.jadwalkan(app)
            return diubah to false
        }
        item(baru.kunci)?.let { lama ->
            // Item selesai lama sebelum gerbang probe (kualitas/
            // audio aktual kosong atau bukan satu berkas) tidak
            // dipercaya: antre ulang dari nol, salinan folder
            // lama diganti sesudah hasil baru terverifikasi.
            val belumTerverifikasi =
                lama.status == StatusUnduhan.SELESAI &&
                    (!lama.satuBerkas || lama.kualitasAktual == 0 ||
                        lama.audioAktual.isBlank())
            if (lama.status == StatusUnduhan.GAGAL ||
                lama.status == StatusUnduhan.JEDA ||
                belumTerverifikasi) {
                ubah(app, lama.kunci) {
                    if (belumTerverifikasi) it.copy(
                        status = StatusUnduhan.ANTRE,
                        subPilihan = baru.subPilihan,
                        subBahasa = baru.subBahasa,
                        indeksSegmen = 0, totalSegmen = 0,
                        indeksAudio = 0, totalAudio = 0,
                        byteVideoSebagian = 0, byteAudioSebagian = 0,
                        sidikVideo = "", sidikAudio = "",
                        ekstensiAudio = "", adaAudioTerpisah = false,
                        ekstensi = "", satuBerkas = false,
                        kualitasAktual = 0, lebarAktual = 0,
                        tinggiAktual = 0, audioAktual = "",
                        byteSelesai = 0,
                        pesan = Pesan.encode("galat_hasil_lama"))
                    else it.copy(status = StatusUnduhan.ANTRE,
                        subPilihan = baru.subPilihan,
                        subBahasa = baru.subBahasa, pesan = "",
                        percobaanAntreUlang = 0,
                        antreUlangPada = 0)
                }
                jalankanPekerja(app)
                PekerjaUnduhan.jadwalkan(app)
                return item(lama.kunci)!! to false
            }
            return lama to false
        }
        _daftar.update { tambahKeAntrean(it, baru).first }
        simpan(app)
        jalankanPekerja(app)
        PekerjaUnduhan.jadwalkan(app)
        return baru to true
    }

    fun jeda(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        if (kunciJalan == kunci) {
            mintaJeda = kunci
            // Layar berubah seketika; pekerja menyusul.
            ubah(app, kunci) {
                it.copy(status = StatusUnduhan.JEDA, kecepatanBps = 0)
            }
            MesinUnduh.putus()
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
            when {
                it.status == StatusUnduhan.JEDA ||
                    it.status == StatusUnduhan.GAGAL ||
                    it.status == StatusUnduhan.TUNGGU_WIFI ->
                    it.copy(status = StatusUnduhan.ANTRE, pesan = "",
                        percobaanAntreUlang = 0,
                        antreUlangPada = 0)
                // Selesai lama belum terverifikasi: Ulang benar
                // mengunduh ulang, bukan memutar berkas lama.
                it.status == StatusUnduhan.SELESAI &&
                    (!it.satuBerkas || it.kualitasAktual == 0 ||
                        it.audioAktual.isBlank()) ->
                    it.copy(status = StatusUnduhan.ANTRE,
                        indeksSegmen = 0, totalSegmen = 0,
                        indeksAudio = 0, totalAudio = 0,
                        byteVideoSebagian = 0, byteAudioSebagian = 0,
                        sidikVideo = "", sidikAudio = "",
                        ekstensiAudio = "", adaAudioTerpisah = false,
                        ekstensi = "", satuBerkas = false,
                        kualitasAktual = 0, lebarAktual = 0,
                        tinggiAktual = 0, audioAktual = "",
                        byteSelesai = 0,
                        pesan = Pesan.encode("galat_hasil_lama"))
                else -> it
            }
        }
        jalankanPekerja(app)
    }

    /** Batal: item dan berkas sebagian + sub dibersihkan. */
    fun batal(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        hapus(app, kunci)
    }

    /** Hapus item beserta video, sub pendamping, dan posternya. */
    fun hapus(ctx: Context, kunci: String) {
        val app = ctx.applicationContext
        // Tidak ada lagi yang berjalan: notifikasi jeda ikut hilang.
        if (_daftar.value.none { it.kunci != kunci && (
                it.status == StatusUnduhan.JALAN ||
                it.status == StatusUnduhan.ANTRE ||
                it.status == StatusUnduhan.TUNGGU_WIFI) })
            LayananUnduhan.hapusNotifikasi(app)
        if (kunciJalan == kunci) {
            // Hilang dari daftar seketika; berkas dibersihkan
            // pekerja sesudah berhenti menulis.
            mintaBatal = kunci
            _daftar.update { l -> l.filter { it.kunci != kunci } }
            simpan(app)
            MesinUnduh.putus()
            return
        }
        val item = item(kunci) ?: return
        _daftar.update { l -> l.filter { it.kunci != kunci } }
        simpan(app)
        // Hapus berkas di luar utas layar.
        lingkup.launch(Dispatchers.IO) { hapusBerkas(app, item) }
    }

    private fun hapusBerkas(app: Context, item: ItemUnduhan) {
        // Berkas di folder pilihan ikut dihapus lewat URI-nya.
        hapusDokumenSaf(app, item.uriVideo)
        hapusDokumenSaf(app, item.uriAudio)
        runCatching {
            val peta = JSONObject(item.uriSub)
            peta.keys().forEach { hapusDokumenSaf(app, peta.optString(it)) }
        }
        folderItem(app, item).deleteRecursively()
    }

    fun catatPosisi(ctx: Context, kunci: String, posisi: Long) {
        // Posisi 0 = reset titik lanjut offline episode ini.
        if (posisi < 0) return
        ubah(ctx.applicationContext, kunci, paksaSimpan = false) {
            it.copy(posisiTontonan = posisi)
        }
    }

    fun ruangKosong(ctx: Context): Long = runCatching {
        StatFs(ctx.filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    /**
     * Total ukuran unduhan yang ditampilkan: berkas lokal yang
     * masih ada DITAMBAH hasil selesai di folder pilihan SAF
     * (lokalnya sudah dihapus sesudah salin terverifikasi).
     * Dulu hanya folder lokal yang dihitung, jadi header
     * menampilkan 38 KB padahal item folder pilihan 169 MB.
     */
    fun totalTerpakai(ctx: Context): Long {
        val lokal = folder(ctx).walkTopDown().filter { it.isFile }
            .sumOf { it.length() }
        val diFolderPilihan = _daftar.value
            .filter { it.status == StatusUnduhan.SELESAI &&
                it.uriVideo.isNotBlank() &&
                !berkasVideo(ctx, it).exists() }
            .sumOf { maxOf(it.byteSelesai, it.bytePerkiraan) }
        return lokal + diFolderPilihan
    }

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
                        // Jaringan kembali: item antre ulang
                        // sementara yang menunggu jeda langsung
                        // jalan, gagal sementara yang masih
                        // punya jatah percobaan diantre lagi.
                        var berubah = false
                        _daftar.update { daftar ->
                            daftar.map { item ->
                                when {
                                    item.status ==
                                        StatusUnduhan.ANTRE &&
                                        item.antreUlangPada >
                                            System.currentTimeMillis() -> {
                                        berubah = true
                                        item.copy(antreUlangPada = 0)
                                    }
                                    item.status ==
                                        StatusUnduhan.GAGAL &&
                                        KebijakanAntreUlang
                                            .bolehAntreUlang(
                                                kunciGalatTersimpan(
                                                    item.pesan),
                                                item.percobaanAntreUlang) -> {
                                        berubah = true
                                        item.copy(
                                            status =
                                                StatusUnduhan.ANTRE,
                                            antreUlangPada = 0)
                                    }
                                    else -> item
                                }
                            }
                        }
                        if (berubah) simpan(ctx)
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

    // Dikunci: dipanggil dari utas UI, callback jaringan, dan
    // coroutine IO. Tanpa kunci dua pekerja bisa hidup sekaligus
    // dan menulis berkas unduhan yang sama.
    @Synchronized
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
                // Pilih item dan putuskan berhenti di bawah kunci
                // yang sama dengan jalankanPekerja: item yang masuk
                // tepat saat pekerja selesai tidak tertinggal.
                val berikut = synchronized(this@PengelolaUnduhan) {
                    val sekarang = System.currentTimeMillis()
                    val pilihan = _daftar.value.firstOrNull {
                        (it.status == StatusUnduhan.ANTRE &&
                            it.antreUlangPada <= sekarang) ||
                            // Sisa dari proses sebelumnya ikut dikerjakan.
                            it.status == StatusUnduhan.TUNGGU_WIFI
                    }
                    if (pilihan == null) {
                        pekerja = null
                        // Hanya item antre ulang berjeda yang sisa:
                        // bangun lagi saat jedanya habis.
                        val bangunPada = _daftar.value
                            .filter {
                                it.status == StatusUnduhan.ANTRE &&
                                    it.antreUlangPada > sekarang }
                            .minOfOrNull { it.antreUlangPada }
                        if (bangunPada != null) lingkup.launch {
                            delay(bangunPada - sekarang + 100)
                            jalankanPekerja(app)
                        }
                    }
                    pilihan
                } ?: break
                kerjakan(app, berikut)
            }
        }
    }

    /**
     * Kuota FGS habis: item yang sedang jalan kembali ANTRE
     * (lanjut sendiri sesudahnya), item antre lain tidak
     * dijeda semua.
     */
    fun antreUlangDariTimeout(ctx: Context) {
        val app = ctx.applicationContext
        val jalan = kunciJalan
        if (jalan != null) {
            mintaTimeout = jalan
            mintaJeda = jalan
            MesinUnduh.putus()
        } else {
            _daftar.update { daftar ->
                daftar.map {
                    if (it.status == StatusUnduhan.JALAN)
                        it.copy(status = StatusUnduhan.ANTRE,
                            kecepatanBps = 0)
                    else it
                }
            }
            simpan(app)
        }
        PekerjaUnduhan.jadwalkan(app)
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
                        pesan = Pesan.encode("galat_menunggu_wifi"))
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
                        pesan = Pesan.encode("galat_ruang_kurang",
                            formatUkuran(sisaPerkiraan),
                            formatUkuran(ruangKosong(ctx))))
                }
                return
            }
            ubah(ctx, kunci) {
                if (mintaJeda == kunci) it
                else it.copy(status = StatusUnduhan.JALAN, pesan = "")
            }
            // Calon segar tiap mulai/lanjut/ulang: tautan lama
            // tidak pernah disimpan, yang disimpan indeks segmen.
            var percobaanSegar = 0
            while (true) {
                percobaanSegar++
                val itemSegar = item(kunci) ?: return
                val calon = ambilCalonSegar(ctx, itemSegar)
                when (kontrol(ctx, kunci)) {
                    KontrolUnduh.JEDA -> throw JedaUnduh()
                    KontrolUnduh.BATAL -> throw BatalUnduh()
                    else -> Unit
                }
                if (calon.isEmpty()) throw GalatUnduh(
                    if (itemSegar.audio == "en")
                        "galat_dub_inggris_tidak_tersedia"
                    else "galat_sumber_tidak_ditemukan")
                // Calon yang benar punya kualitas pilihan; tidak
                // ada = gagal jujur, tidak turun diam-diam.
                var terpilih: Calon? = null
                var galatKualitas: GalatUnduh? = null
                for (c in calon) {
                    val cocok = withContext(Dispatchers.IO) {
                        runCatching {
                            MesinUnduh.probeKualitas(Katalog.http, c,
                                itemSegar.durasiDetik)
                        }.getOrElse { e ->
                            galatKualitas = e as? GalatUnduh
                                ?: GalatUnduh("galat_unduh_umum",
                                    e.message ?: e.javaClass.simpleName)
                            emptyMap()
                        }
                    }
                    if (itemSegar.kualitas in cocok) {
                        terpilih = c
                        val perkiraan = cocok[itemSegar.kualitas] ?: 0L
                        // Lanjutan unduhan sudah punya total dari
                        // ukuran nyata: jangan ditimpa tebakan.
                        if (perkiraan > 0) ubah(ctx, kunci) {
                            if (it.byteSelesai > 0) it else
                            it.copy(bytePerkiraan = perkiraan)
                        }
                        break
                    }
                }
                val calonPilih = terpilih ?: throw (
                    galatKualitas?.let {
                        GalatUnduh("galat_kualitas_pilih_lain_detail",
                            itemSegar.kualitas, it)
                    } ?: GalatUnduh("galat_kualitas_pilih_lain",
                        itemSegar.kualitas))
                try {
                    unduhSatu(ctx, item(kunci) ?: return, calonPilih)
                    break
                } catch (e: GalatUnduh) {
                    // Tautan basi di tengah jalan: ambil calon segar
                    // sekali lagi dan lanjut dari indeks segmen.
                    if (percobaanSegar >= 2 ||
                        e.kunci != "galat_tautan_kedaluwarsa")
                        throw e
                }
            }
        } catch (e: JedaUnduh) {
            val karenaTimeout = mintaTimeout == kunci
            // Sudah ditekan Lanjut lagi: jangan ditimpa jadi jeda.
            val dilanjutkan = !karenaTimeout && !e.karenaWifi &&
                mintaJeda != kunci
            if (!dilanjutkan) ubah(ctx, kunci) {
                it.copy(
                    status = when {
                        karenaTimeout -> StatusUnduhan.ANTRE
                        e.karenaWifi -> StatusUnduhan.TUNGGU_WIFI
                        else -> StatusUnduhan.JEDA
                    },
                    kecepatanBps = 0,
                    pesan = if (e.karenaWifi)
                        Pesan.encode("galat_menunggu_wifi") else "")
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
            // Dibersihkan di finally.
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val kunciGalat = (e as? GalatUnduh)?.kunci
                ?: "galat_unduh_umum"
            val pesanGalat = (e as? GalatUnduh)?.tersimpan()
                ?: Pesan.encode("galat_unduh_umum",
                    e.message ?: e.javaClass.simpleName)
            val percobaan = item(kunci)?.percobaanAntreUlang ?: 0
            if (KebijakanAntreUlang.bolehAntreUlang(
                    kunciGalat, percobaan)) {
                // Gagal sementara: antre ulang otomatis
                // 30 dtk/2 mnt/10 mnt, batas 3 percobaan.
                val jeda = KebijakanAntreUlang.jedaMs(percobaan)
                ubah(ctx, kunci) {
                    it.copy(status = StatusUnduhan.ANTRE,
                        kecepatanBps = 0, pesan = pesanGalat,
                        percobaanAntreUlang = percobaan + 1,
                        antreUlangPada =
                            System.currentTimeMillis() + jeda)
                }
                PekerjaUnduhan.jadwalkan(ctx)
                lingkup.launch {
                    delay(jeda + 100)
                    jalankanPekerja(ctx)
                }
            } else {
                ubah(ctx, kunci) {
                    it.copy(status = StatusUnduhan.GAGAL,
                        kecepatanBps = 0, pesan = pesanGalat)
                }
            }
        } finally {
            if (mintaBatal == kunci) hapusBerkas(ctx, awal)
            if (kunciJalan == kunci) kunciJalan = null
            if (mintaJeda == kunci) mintaJeda = null
            if (mintaBatal == kunci) mintaBatal = null
            if (mintaTimeout == kunci) mintaTimeout = null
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
            // Calon dengan sub wajib lengkap didahulukan.
            .sortedBy {
                subWajibHilang(item.subPilihan,
                    it.subs.map { s -> s.lang }.distinct())
                    .isNotEmpty() }
    }

    private fun pesanSelesai(item: ItemUnduhan): String {
        val resolusi = if (item.lebarAktual > 0)
            "${item.lebarAktual}x${item.tinggiAktual}" else
            "${item.kualitasAktual}p"
        val nama = item.namaBerkasAkhir.ifBlank {
            namaHasilUnduhan(item) }
        return Pesan.encode(
            if (item.uriVideo.isNotBlank()) "selesai_folder_pilihan"
            else "selesai_folder_aplikasi",
            resolusi, item.audioAktual.ifBlank { "AAC" }, nama)
    }

    /**
     * Salin hasil terverifikasi ke folder pilihan lalu tandai
     * selesai. Folder pilihan diatur tetapi salin gagal/izin
     * hilang = GAGAL jelas (berkas lokal terverifikasi tetap,
     * Ulang hanya menyalin), bukan selesai palsu di folder
     * yang isinya berkas lama.
     */
    private suspend fun selesaikanSalinFolder(
        ctx: Context, item: ItemUnduhan, subAkhir: List<String>) {
        val kunci = item.kunci
        val adaFolderPilihan =
            Simpanan.folderUnduhanUri(ctx).isNotBlank()
        val pesanFolder = withContext(Dispatchers.IO) {
            salinKeFolderPilihan(ctx, item(kunci) ?: item)
        }
        if (adaFolderPilihan &&
                (item(kunci)?.uriVideo.isNullOrBlank() ||
                    pesanFolder != null)) {
            throw GalatUnduh("galat_folder_hasil_tetap",
                pesanFolder
                    ?: GalatUnduh("galat_folder_tidak_bisa_ditulis"))
        }
        val akhir = item(kunci) ?: item
        ubah(ctx, kunci) {
            it.copy(status = StatusUnduhan.SELESAI,
                subBahasa = subAkhir, kecepatanBps = 0, sisaDetik = 0,
                pesan = pesanSelesai(akhir.copy(
                    uriVideo = it.uriVideo,
                    namaBerkasAkhir = it.namaBerkasAkhir)))
        }
        kabariSelesai(ctx, akhir)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun kabariSelesai(ctx: Context, item: ItemUnduhan) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx,
                android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) return
        runCatching {
            val teks = Simpanan.konteksBahasa(ctx)
            val nm = androidx.core.app.NotificationManagerCompat.from(ctx)
            nm.createNotificationChannel(android.app.NotificationChannel(
                "unduhan_selesai", teks.getString(com.animekit.app.R.string.notif_selesai),
                android.app.NotificationManager.IMPORTANCE_DEFAULT))
            val buka = android.app.PendingIntent.getActivity(ctx, 0,
                android.content.Intent(ctx, com.animekit.app.MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                    android.app.PendingIntent.FLAG_IMMUTABLE)
            nm.notify(item.kunci, 7102,
                androidx.core.app.NotificationCompat.Builder(ctx, "unduhan_selesai")
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(item.judul)
                    .setContentText(teks.getString(com.animekit.app.R.string.notif_selesai_isi, item.episode))
                    .setContentIntent(buka).setAutoCancel(true).build())
        }
    }

    private suspend fun unduhSatu(ctx: Context, itemAwal: ItemUnduhan,
                                  calon: Calon) {
        val kunci = itemAwal.kunci
        // Sub yang wajib ada di hasil akhir menurut pilihan.
        val tersediaAwal = calon.subs.map { it.lang }.distinct()
        // Sub wajib tidak ada = gagal jelas, bukan hasil
        // berlabel sub yang tidak ikut.
        val subHilang = subWajibHilang(
            itemAwal.subPilihan, tersediaAwal)
        if (subHilang.isNotEmpty()) throw GalatUnduh(
            "galat_sub_tidak_tersedia",
            subHilang.joinToString("+").uppercase())
        val bahasaWajib = MesinUnduh.bahasaSubUnduhanPilihan(
            itemAwal.subPilihan, tersediaAwal)
        // Hasil satu berkas yang sudah ada hanya dipercaya bila
        // probe membuktikan resolusi kelas pilihan + audio AAC
        // + sub pilihan. Gagal probe = berkas lokal dibuang dan
        // diunduh ulang dari calon segar; salinan folder lama
        // baru diganti sesudah hasil baru lulus gerbang.
        val lokalAwal = berkasVideo(ctx, itemAwal)
        if (itemAwal.satuBerkas && lokalAwal.exists() &&
                lokalAwal.length() > 0) {
            val probeLokal = withContext(Dispatchers.IO) {
                runCatching {
                    MuxMp4.verifikasi(lokalAwal, itemAwal.kualitas,
                        bahasaWajib,
                        durasiMauDetik = itemAwal.durasiDetik,
                        audioBahasaMau = itemAwal.audio)
                }.getOrNull()
            }
            if (probeLokal != null) {
                ubah(ctx, kunci) {
                    it.copy(kualitasAktual = probeLokal.kelasKualitas,
                        lebarAktual = probeLokal.lebar,
                        tinggiAktual = probeLokal.tinggi,
                        audioAktual = probeLokal.labelAudio,
                        audioBahasaAktual =
                            probeLokal.bahasaAudio,
                        subBahasa = bahasaWajib,
                        byteSelesai = lokalAwal.length(),
                        bytePerkiraan = lokalAwal.length())
                }
                selesaikanSalinFolder(ctx, item(kunci) ?: itemAwal,
                    bahasaWajib)
                return
            }
            lokalAwal.delete()
            berkasSebagian(ctx, itemAwal).delete()
            berkasAudioSebagian(ctx, itemAwal).delete()
            berkasAudio(ctx, itemAwal).delete()
            ubah(ctx, kunci) {
                it.copy(indeksSegmen = 0, totalSegmen = 0,
                    indeksAudio = 0, totalAudio = 0,
                    byteVideoSebagian = 0, byteAudioSebagian = 0,
                    sidikVideo = "", sidikAudio = "",
                    ekstensiAudio = "", adaAudioTerpisah = false,
                    ekstensi = "", satuBerkas = false,
                    kualitasAktual = 0, lebarAktual = 0,
                    tinggiAktual = 0, audioAktual = "",
                    byteSelesai = 0)
            }
        } else if (itemAwal.satuBerkas &&
                itemAwal.uriVideo.isNotBlank() &&
                itemAwal.kualitasAktual == itemAwal.kualitas &&
                itemAwal.audioAktual.isNotBlank()) {
            // Sudah tersalin dan terverifikasi sebelumnya.
            val probeSaf = withContext(Dispatchers.IO) {
                runCatching {
                    MuxMp4.probeUri(ctx,
                        android.net.Uri.parse(itemAwal.uriVideo))
                }.getOrNull()
            }
            if (probeSaf != null &&
                    probeSaf.kelasKualitas == itemAwal.kualitas &&
                    probeSaf.mimeAudio.isNotBlank()) {
                ubah(ctx, kunci) {
                    it.copy(status = StatusUnduhan.SELESAI,
                        kecepatanBps = 0, sisaDetik = 0,
                        pesan = pesanSelesai(itemAwal))
                }
                return
            }
            ubah(ctx, kunci) {
                it.copy(indeksSegmen = 0, totalSegmen = 0,
                    indeksAudio = 0, totalAudio = 0,
                    byteVideoSebagian = 0, byteAudioSebagian = 0,
                    sidikVideo = "", sidikAudio = "",
                    ekstensiAudio = "", adaAudioTerpisah = false,
                    ekstensi = "", satuBerkas = false,
                    kualitasAktual = 0, lebarAktual = 0,
                    tinggiAktual = 0, audioAktual = "",
                    byteSelesai = 0)
            }
        }
        val item = item(kunci) ?: itemAwal
        val sebagian = berkasSebagian(ctx, item)
        val sebagianAudio = berkasAudioSebagian(ctx, item)
        val sudahAda = berkasVideo(ctx, item)
        val audioSudahAda = berkasAudio(ctx, item)
        // URI folder lama TIDAK dihitung video utuh: berkas itu
        // bisa hasil lama salah kualitas/bisu.
        val videoUtuh = sudahAda.exists() && sudahAda.length() > 0
        val audioUtuh = !item.adaAudioTerpisah ||
            (audioSudahAda.exists() && audioSudahAda.length() > 0)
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
                        it.copy(
                            // Jeda lalu cepat Lanjut saat persiapan:
                            // status kembali Mengunduh.
                            status = if (it.status == StatusUnduhan.ANTRE)
                                StatusUnduhan.JALAN else it.status,
                            indeksSegmen = p.indeksVideo,
                            totalSegmen = p.totalVideo,
                            indeksAudio = p.indeksAudio,
                            totalAudio = p.totalAudio,
                            byteVideoSebagian = p.byteVideo,
                            byteAudioSebagian = p.byteAudio,
                            sidikVideo = p.sidikVideo,
                            sidikAudio = p.sidikAudio,
                            byteSelesai = p.byteSelesai,
                            bytePerkiraan = p.bytePerkiraan,
                            kecepatanBps = p.kecepatanBps,
                            sisaDetik = p.sisaDetik,
                            // Identitas MP4: progres tidak
                            // mengosongkan yang tersimpan.
                            mp4Total = p.identitasMp4.total
                                .takeIf { it > 0 } ?: it.mp4Total,
                            mp4Etag = p.identitasMp4.etag
                                .ifBlank { it.mp4Etag },
                            mp4LastModified =
                                p.identitasMp4.lastModified
                                    .ifBlank { it.mp4LastModified },
                            mp4Sidik = p.identitasMp4.sidikCalon
                                .ifBlank { it.mp4Sidik })
                    }
                    // Indeks segmen titik lanjut wajib tersimpan
                    // berkala, bukan hanya di memori.
                    if (p.indeksSelesai % 5 == 0) simpan(ctx)
                },
                berkasAudioSebagian = sebagianAudio,
                bahasaAudio = item.audio,
                mulaiIndeksAudio = item.indeksAudio,
                totalSegmenAudioDiketahui = item.totalAudio,
                byteVideoTersimpan = item.byteVideoSebagian,
                byteAudioTersimpan = item.byteAudioSebagian,
                sidikVideoTersimpan = item.sidikVideo,
                sidikAudioTersimpan = item.sidikAudio,
                identitasMp4Tersimpan = IdentitasMp4(
                    total = item.mp4Total, etag = item.mp4Etag,
                    lastModified = item.mp4LastModified,
                    sidikCalon = item.mp4Sidik,
                    kualitas = item.kualitas))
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
                byteVideoSebagian = hasil.byteTotal,
                byteAudioSebagian = hasil.byteAudio,
                sidikVideo = hasil.sidikVideo,
                sidikAudio = hasil.sidikAudio,
                byteSelesai = hasil.byteTotal + hasil.byteAudio,
                bytePerkiraan = hasil.byteTotal + hasil.byteAudio,
                mp4Total = hasil.identitasMp4.total
                    .takeIf { it > 0 } ?: it.mp4Total,
                mp4Etag = hasil.identitasMp4.etag
                    .ifBlank { it.mp4Etag },
                mp4LastModified = hasil.identitasMp4.lastModified
                    .ifBlank { it.mp4LastModified },
                mp4Sidik = hasil.identitasMp4.sidikCalon
                    .ifBlank { it.mp4Sidik },
                ekstensi = hasil.ekstensi,
                durasiDetik = if (hasil.durasiDetik > 0)
                    hasil.durasiDetik.toInt() else it.durasiDetik,
                kecepatanBps = 0, sisaDetik = 0)
        }
        // Poster pendamping supaya tab Unduhan tetap bergambar
        // tanpa jaringan.
        withContext(Dispatchers.IO) {
            cobaBatal {
                val alamat = item.poster.ifBlank { item.banner }
                if (alamat.isNotBlank() &&
                    !berkasPoster(ctx, item).exists()) {
                    Katalog.http.newCall(
                        okhttp3.Request.Builder().url(alamat).build()
                    ).batalBisa { r ->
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
        val subAkhir = (berhasil + item.subBahasa)
            .filter { it in bahasa }.distinct()
        if (subAkhir.toSet() != bahasa.toSet())
            throw GalatUnduh("galat_sub_belum_lengkap",
                subAkhir.toString(), bahasa.toString())
        ubah(ctx, kunci) {
            it.copy(subBahasa = subAkhir)
        }
        // Gabung jadi SATU berkas MP4 dan probe hasilnya.
        // Mux/verifikasi gagal = status GAGAL jelas. Tidak ada
        // lagi selesai pendamping video bisu/salah kualitas.
        val itemMux = item(kunci) ?: item
        if (!itemMux.satuBerkas) {
            val berkasV = berkasVideo(ctx, itemMux)
            val berkasA = berkasAudio(ctx, itemMux)
                .takeIf { itemMux.adaAudioTerpisah && it.exists() }
            val subTanam = subAkhir.mapNotNull { b ->
                berkasSub(ctx, itemMux, b)
                    .takeIf { it.exists() && it.length() > 0 }
                    ?.let { MuxMp4.SubTanam(b, it) }
            }
            if (subTanam.map { it.bahasa }.toSet() !=
                    subAkhir.toSet())
                throw GalatUnduh("galat_berkas_sub_tidak_lengkap")
            val ruangMux = berkasV.length() +
                (berkasA?.length() ?: 0L) + 50L * 1024 * 1024
            if (!berkasV.exists() || berkasV.length() == 0L)
                throw GalatUnduh("galat_berkas_video_hilang")
            if (ruangKosong(ctx) < ruangMux)
                throw GalatUnduh("galat_ruang_gabung")
            val hasilMux = File(folderItem(ctx, itemMux), "hasil.mp4")
            val galat = withContext(Dispatchers.IO) {
                MuxMp4.gabung(berkasV, berkasA, subTanam, hasilMux,
                    kualitasMau = itemMux.kualitas,
                    subMau = subAkhir,
                    durasiMauDetik = itemMux.durasiDetik,
                    audioBahasaMau = itemMux.audio)
            }
            if (galat != null) {
                hasilMux.delete()
                // Resolusi/audio sumber salah: buang sumber lokal
                // dan nolkan indeks supaya Ulang benar mengambil
                // calon segar lain, bukan mengulang berkas buruk
                // yang sama dari shortcut indeks lengkap.
                val sumberBuruk = galat.kunci in setOf(
                    "galat_resolusi_hasil", "galat_resolusi_sumber",
                    "galat_trek_audio_hilang",
                    "galat_sampel_audio_kosong",
                    "galat_hasil_tanpa_audio")
                if (sumberBuruk) {
                    berkasV.delete(); berkasA?.delete()
                    berkasSebagian(ctx, itemMux).delete()
                    berkasAudioSebagian(ctx, itemMux).delete()
                    ubah(ctx, kunci) {
                        it.copy(indeksSegmen = 0, totalSegmen = 0,
                            indeksAudio = 0, totalAudio = 0,
                            byteVideoSebagian = 0, byteAudioSebagian = 0,
                            sidikVideo = "", sidikAudio = "",
                            ekstensiAudio = "",
                            adaAudioTerpisah = false,
                            ekstensi = "", satuBerkas = false,
                            kualitasAktual = 0, lebarAktual = 0,
                            tinggiAktual = 0, audioAktual = "",
                            byteSelesai = 0)
                    }
                }
                throw GalatUnduh("galat_verifikasi", galat)
            }
            val tujuan = File(folderItem(ctx, itemMux), "video.mp4")
            if (berkasV != tujuan) berkasV.delete()
            berkasA?.delete()
            subTanam.forEach { it.berkasVtt.delete() }
            if (tujuan.exists()) tujuan.delete()
            if (!hasilMux.renameTo(tujuan)) {
                hasilMux.copyTo(tujuan, overwrite = true)
                hasilMux.delete()
            }
            // Probe sekali lagi di nama akhir sebelum salin.
            val probeAkhir = withContext(Dispatchers.IO) {
                MuxMp4.verifikasi(tujuan, itemMux.kualitas, subAkhir,
                    durasiMauDetik = itemMux.durasiDetik,
                    audioBahasaMau = itemMux.audio)
            }
            ubah(ctx, kunci) {
                it.copy(ekstensi = "mp4",
                    adaAudioTerpisah = false,
                    satuBerkas = true,
                    kualitasAktual = probeAkhir.kelasKualitas,
                    lebarAktual = probeAkhir.lebar,
                    tinggiAktual = probeAkhir.tinggi,
                    audioAktual = probeAkhir.labelAudio,
                    audioBahasaAktual = probeAkhir.bahasaAudio,
                    subBahasa = subAkhir,
                    namaBerkasAkhir = namaHasilUnduhan(
                        it.copy(
                            kualitasAktual =
                                probeAkhir.kelasKualitas,
                            audioBahasaAktual =
                                probeAkhir.bahasaAudio,
                            subBahasa = subAkhir)),
                    byteSelesai = tujuan.length(),
                    bytePerkiraan = tujuan.length())
            }
        }
        selesaikanSalinFolder(ctx, item(kunci) ?: item, subAkhir)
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

/**
 * Urai indeks antrean; null bila teks rusak/bukan larik
 * item, supaya pemanggil jatuh ke cadangan .bak.
 */
fun uraiIndeksAntrean(teks: String?): List<ItemUnduhan>? {
    if (teks.isNullOrBlank()) return null
    return runCatching {
        val arr = JSONArray(teks)
        List(arr.length()) {
            ItemUnduhan.dariJson(arr.getJSONObject(it)) }
    }.getOrNull()
}

/** Kunci galat dari pesan tersimpan Pesan.encode. */
fun kunciGalatTersimpan(pesan: String): String? {
    if (!pesan.startsWith("res:")) return null
    return pesan.removePrefix("res:")
        .substringBefore("\u001f").ifBlank { null }
}
