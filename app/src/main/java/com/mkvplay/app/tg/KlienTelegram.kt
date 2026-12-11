package com.mkvplay.app.tg

import android.content.Context
import android.os.Build
import com.mkvplay.app.BuildConfig
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Galat dari TDLib (kode + pesan mentah Telegram). */
class GalatTelegram(val kode: Int, pesan: String) : Exception(pesan) {
    /** Pesan ramah Bahasa Indonesia untuk layar masuk. */
    fun pesanRamah(): String {
        val p = message ?: ""
        return when {
            p.contains("PHONE_NUMBER_INVALID") -> "Nomor HP tidak dikenal. Periksa lagi nomornya."
            p.contains("PHONE_CODE_INVALID") -> "Kode masuk salah. Periksa lagi kodenya."
            p.contains("PHONE_CODE_EXPIRED") -> "Kode sudah kedaluwarsa. Minta kode baru."
            p.contains("PASSWORD_HASH_INVALID") -> "Kata sandi salah. Coba lagi."
            p.contains("FLOOD_WAIT") -> "Terlalu sering mencoba. Tunggu sebentar, lalu coba lagi."
            p.contains("WAKTU_HABIS") -> "Telegram tidak menjawab. Periksa internet, lalu coba lagi."
            p.contains("WAKTU_HABIS_UNDUH") -> "Unduhan video macet. Periksa internet, lalu coba lagi."
            p.contains("API_ID") -> "Identitas aplikasi ditolak Telegram ($p)."
            else -> "Gagal: $p"
        }
    }
}

/** Keadaan masuk yang dilihat layar. */
sealed interface KeadaanMasuk {
    data object Memuat : KeadaanMasuk
    data object MintaNomor : KeadaanMasuk
    data object MintaKode : KeadaanMasuk
    data class MintaKataSandi(val petunjuk: String) : KeadaanMasuk
    data object Siap : KeadaanMasuk
    data class Gagal(val pesan: String) : KeadaanMasuk
}

/** Satu episode = satu pesan video di kanal gudang. */
data class EpisodeGudang(
    val pesanId: Long,
    val fileId: Int,
    val namaBerkas: String,
    val ukuran: Long,
    val durasiDetik: Int,
    val keterangan: String,
) {
    /** Nama tampil: keterangan pesan bila ada, selain itu nama berkas dirapikan. */
    val judulTampil: String
        get() = keterangan.ifBlank {
            namaBerkas
                .removeSuffix(".mkv").removeSuffix(".mp4")
                .replace('.', ' ').replace('_', ' ')
                .trim()
                .ifBlank { "Episode" }
        }
}

/** Satu poster judul = satu pesan gambar berketerangan "Poster — <Judul>". */
data class PosterGudang(
    val pesanId: Long,
    val fileId: Int,
    val keterangan: String,
    val ukuran: Long,
)

/**
 * Pembungkus TDLib untuk rantai uji: masuk akun penonton -> bergabung
 * otomatis ke kanal gudang privat -> daftar episode -> unduh rentang byte.
 *
 * Penonton tidak pernah melihat kanal/chat apa pun; satu-satunya layar
 * yang menyebut Telegram adalah layar masuk.
 */
class KlienTelegram(context: Context) {

    private val appContext = context.applicationContext
    private val _keadaan = MutableStateFlow<KeadaanMasuk>(KeadaanMasuk.Memuat)
    val keadaan: StateFlow<KeadaanMasuk> = _keadaan

    @Volatile
    private var client: Client? = null

    /** Hidupkan TDLib. Aman dipanggil sekali dari layar utama. */
    fun mulai() {
        if (client != null) return
        // Log TDLib secukupnya untuk diagnosis di logcat.
        runCatching { Client.execute(TdApi.SetLogVerbosityLevel(1)) }
        client = Client.create(
            { objek -> tanganiPembaruan(objek) },
            { e -> /* galat pembaruan: abaikan, keadaan tetap jalan */ },
            { e -> /* galat bawaan */ },
        )
    }

    private fun tanganiPembaruan(objek: TdApi.Object) {
        if (objek is TdApi.UpdateAuthorizationState) {
            when (val s = objek.authorizationState) {
                is TdApi.AuthorizationStateWaitTdlibParameters -> kirimParameter()
                is TdApi.AuthorizationStateWaitPhoneNumber ->
                    _keadaan.value = KeadaanMasuk.MintaNomor
                is TdApi.AuthorizationStateWaitCode ->
                    _keadaan.value = KeadaanMasuk.MintaKode
                is TdApi.AuthorizationStateWaitPassword ->
                    _keadaan.value = KeadaanMasuk.MintaKataSandi(s.passwordHint ?: "")
                is TdApi.AuthorizationStateReady ->
                    _keadaan.value = KeadaanMasuk.Siap
                is TdApi.AuthorizationStateLoggingOut,
                is TdApi.AuthorizationStateClosing ->
                    _keadaan.value = KeadaanMasuk.Memuat
                is TdApi.AuthorizationStateClosed -> {
                    // Klien tertutup (mis. sesudah keluar): buat ulang supaya
                    // layar masuk bisa dipakai lagi tanpa membuka ulang app.
                    client = null
                    _keadaan.value = KeadaanMasuk.Memuat
                    mulai()
                }
                else -> {
                    // Keadaan lain (registrasi, email, konfirmasi perangkat
                    // lain) tidak didukung uji ini.
                    _keadaan.value = KeadaanMasuk.Gagal(
                        "Keadaan masuk tidak didukung aplikasi uji ini: " +
                            s.javaClass.simpleName
                    )
                }
            }
        }
    }

    private fun kirimParameter() {
        val basis = File(appContext.filesDir, "tdlib")
        val parameter = TdApi.SetTdlibParameters(
            false, // useTestDc
            File(basis, "db").absolutePath,
            File(basis, "berkas").absolutePath,
            ByteArray(0), // databaseEncryptionKey
            true, // useFileDatabase
            true, // useChatInfoDatabase
            true, // useMessageDatabase
            false, // useSecretChats
            BuildConfig.TG_API_ID,
            BuildConfig.TG_API_HASH,
            "id",
            Build.MODEL ?: "Android",
            Build.VERSION.RELEASE ?: "",
            // Identitas sesi yang tercatat di daftar perangkat akun penonton.
            "Animekit 0.3-uji",
        )
        client?.send(parameter) { hasil ->
            if (hasil is TdApi.Error) {
                _keadaan.value = KeadaanMasuk.Gagal(
                    GalatTelegram(hasil.code, hasil.message).pesanRamah()
                )
            }
        }
    }

    /** Kirim fungsi TDLib dan tunggu hasilnya sebagai korutin. */
    suspend fun kirim(fungsi: TdApi.Function<*>): TdApi.Object =
        suspendCancellableCoroutine { lanjut ->
            val c = client
            if (c == null) {
                lanjut.resumeWithException(IllegalStateException("Klien belum hidup"))
                return@suspendCancellableCoroutine
            }
            c.send(fungsi) { hasil ->
                if (!lanjut.isActive) return@send
                if (hasil is TdApi.Error) {
                    lanjut.resumeWithException(GalatTelegram(hasil.code, hasil.message))
                } else {
                    lanjut.resume(hasil)
                }
            }
        }

    suspend fun kirimNomor(nomor: String) {
        kirimMasuk(TdApi.SetAuthenticationPhoneNumber(nomor, null))
    }

    suspend fun kirimKode(kode: String) {
        kirimMasuk(TdApi.CheckAuthenticationCode(kode))
    }

    /**
     * Minta kode masuk baru (ResendAuthenticationCode). Dipakai bila kode
     * pertama tidak sampai — Telegram mencoba jalur kirim berikutnya
     * (mis. SMS bila yang pertama lewat pesan aplikasi). Hanya jalan
     * saat keadaan masih menunggu kode.
     */
    suspend fun kirimUlangKode() {
        kirimMasuk(TdApi.ResendAuthenticationCode())
    }

    suspend fun kirimKataSandi(kataSandi: String) {
        kirimMasuk(TdApi.CheckAuthenticationPassword(kataSandi))
    }

    /**
     * Kirim fungsi otentikasi dengan batas waktu 30 detik. Tanpa batas,
     * jawaban TDLib yang tidak kunjung datang membuat layar masuk mentok
     * di "Memeriksa…" selamanya tanpa galat (terjadi 2026-12-10).
     * Batas ini HANYA untuk otentikasi — unduhan rentang video
     * (unduhRentang) sengaja tanpa batas supaya putar tidak putus di 4G
     * lambat. Jawaban telat diabaikan penjaga `lanjut.isActive` di kirim().
     */
    private suspend fun kirimMasuk(fungsi: TdApi.Function<*>): TdApi.Object {
        return try {
            withTimeout(30_000L) { kirim(fungsi) }
        } catch (e: TimeoutCancellationException) {
            throw GalatTelegram(0, "WAKTU_HABIS")
        }
    }

    /** Kirim fungsi katalog dengan batas 20 detik supaya layar daftar
     *  tidak mentok memuat selamanya bila TDLib tidak menjawab. */
    private suspend fun kirimBerbatas(fungsi: TdApi.Function<*>): TdApi.Object {
        return try {
            withTimeout(20_000L) { kirim(fungsi) }
        } catch (e: TimeoutCancellationException) {
            throw GalatTelegram(0, "WAKTU_HABIS")
        }
    }

    suspend fun keluar() {
        kirim(TdApi.LogOut())
    }

    /**
     * Bergabung ke kanal gudang memakai tautan undangan tertanam.
     * Mengembalikan chatId kanal. Penonton tidak melihat proses ini.
     */
    suspend fun gabungGudang(): Long {
        val tautan = BuildConfig.TAUTAN_UNDANGAN
        try {
            val chat = kirimBerbatas(TdApi.JoinChatByInviteLink(tautan)) as TdApi.Chat
            return chat.id
        } catch (e: GalatTelegram) {
            // Sudah anggota (atau galat lain): tanya info tautan, chatId
            // terisi bila akun ini sudah anggota kanal tersebut.
            val info = kirimBerbatas(TdApi.CheckChatInviteLink(tautan)) as TdApi.ChatInviteLinkInfo
            if (info.chatId != 0L) return info.chatId
            throw e
        }
    }

    /**
     * Isi kanal gudang sekaligus: episode + poster, dibaca berhalaman
     * 100 pesan sampai habis (maksimal 3000 pesan). Cara lama hanya
     * membaca 100 pesan terbaru, jadi judul/episode lama hilang dari
     * daftar begitu kanal melewati 100 pesan. Satu bacaan untuk
     * episode dan poster, tidak dua kali seperti sebelumnya.
     */
    suspend fun daftarGudang(
        chatId: Long,
        onSebagian: ((List<EpisodeGudang>, List<PosterGudang>) -> Unit)? = null,
    ): Pair<List<EpisodeGudang>, List<PosterGudang>> {
        val episode = ArrayList<EpisodeGudang>()
        val poster = ArrayList<PosterGudang>()
        var dariPesan = 0L
        var halaman = 0
        while (halaman < 30) {
            halaman++
            val hasil = try {
                kirimBerbatas(
                    TdApi.GetChatHistory(chatId, dariPesan, 0, 100, false)
                ) as TdApi.Messages
            } catch (e: GalatTelegram) {
                if (e.message?.contains("WAKTU_HABIS") != true) throw e
                kirimBerbatas(
                    TdApi.GetChatHistory(chatId, dariPesan, 0, 100, false)
                ) as TdApi.Messages
            }
            val pesanList = hasil.messages ?: emptyArray()
            if (pesanList.isEmpty()) break
            for (pesan in pesanList) {
                when (val isi = pesan.content) {
                    is TdApi.MessageVideo -> {
                        val v = isi.video ?: continue
                        val berkas = v.video ?: continue
                        episode += EpisodeGudang(
                            pesanId = pesan.id,
                            fileId = berkas.id,
                            namaBerkas = v.fileName ?: "",
                            ukuran = berkas.size,
                            durasiDetik = v.duration,
                            keterangan = isi.caption?.text ?: "",
                        )
                    }
                    is TdApi.MessagePhoto -> {
                        val ukuranTerbesar = isi.photo?.sizes
                            ?.maxByOrNull { it.width.toLong() * it.height }
                            ?: continue
                        val berkas = ukuranTerbesar.photo ?: continue
                        poster += PosterGudang(
                            pesanId = pesan.id,
                            fileId = berkas.id,
                            keterangan = isi.caption?.text ?: "",
                            ukuran = berkas.size,
                        )
                    }
                    is TdApi.MessageDocument -> {
                        val d = isi.document ?: continue
                        val berkas = d.document ?: continue
                        val nama = d.fileName ?: ""
                        val mime = d.mimeType ?: ""
                        when {
                            mime.startsWith("video/") ||
                                nama.endsWith(".mkv", true) ||
                                nama.endsWith(".mp4", true) -> episode += EpisodeGudang(
                                pesanId = pesan.id,
                                fileId = berkas.id,
                                namaBerkas = nama,
                                ukuran = berkas.size,
                                durasiDetik = 0,
                                keterangan = isi.caption?.text ?: "",
                            )
                            mime.startsWith("image/") -> poster += PosterGudang(
                                pesanId = pesan.id,
                                fileId = berkas.id,
                                keterangan = isi.caption?.text ?: "",
                                ukuran = berkas.size,
                            )
                        }
                    }
                    else -> Unit
                }
            }
            val terakhir = pesanList.last().id
            if (terakhir == dariPesan) break
            dariPesan = terakhir
            // Tampilkan hasil sebagian tiap halaman: daftar tumbuh
            // bertahap, tidak menunggu seluruh riwayat selesai.
            onSebagian?.invoke(episode.reversed(), poster.reversed())
            if (pesanList.size < 100) break
        }
        // Riwayat datang terbaru dulu; tampilkan urut lama -> baru.
        return episode.reversed() to poster.reversed()
    }

    /**
     * Path lokal poster, di-cache di penyimpanan aplikasi per pesan
     * supaya bukaan berikutnya tidak mengunduh ulang. Poster yang
     * distok ulang adalah pesan baru, jadi cache lama tidak terpakai.
     */
    /**
     * Tukar nomor pesan katalog Pages menjadi berkas TDLib yang bisa
     * diputar. Katalog hanya menyimpan pesanId server; fileId TDLib
     * bersifat lokal per akun, jadi ditanyakan saat episode diketuk
     * (satu panggilan cepat, bukan membaca seluruh riwayat).
     * Id pesan TDLib di kanal = id server digeser 20 bit.
     */
    suspend fun berkasDariPesan(chatId: Long, pesanIdServer: Long): EpisodeGudang {
        val pesan = kirimBerbatas(
            TdApi.GetMessage(chatId, pesanIdServer shl 20)
        ) as TdApi.Message
        return when (val isi = pesan.content) {
            is TdApi.MessageVideo -> {
                val v = isi.video ?: throw GalatTelegram(0, "Video tidak ditemukan")
                val berkas = v.video ?: throw GalatTelegram(0, "Video tidak ditemukan")
                EpisodeGudang(
                    pesanId = pesan.id,
                    fileId = berkas.id,
                    namaBerkas = v.fileName ?: "",
                    ukuran = berkas.size,
                    durasiDetik = v.duration,
                    keterangan = isi.caption?.text ?: "",
                )
            }
            is TdApi.MessageDocument -> {
                val d = isi.document ?: throw GalatTelegram(0, "Video tidak ditemukan")
                val berkas = d.document ?: throw GalatTelegram(0, "Video tidak ditemukan")
                EpisodeGudang(
                    pesanId = pesan.id,
                    fileId = berkas.id,
                    namaBerkas = d.fileName ?: "",
                    ukuran = berkas.size,
                    durasiDetik = 0,
                    keterangan = isi.caption?.text ?: "",
                )
            }
            else -> throw GalatTelegram(0, "Pesan bukan video")
        }
    }

    suspend fun pathPoster(poster: PosterGudang): String? {
        val dir = File(appContext.filesDir, "poster")
        if (!dir.exists()) dir.mkdirs()
        val cache = File(dir, "${poster.pesanId}.jpg")
        if (cache.exists() && cache.length() > 0) return cache.absolutePath
        val berkas = kirim(
            TdApi.DownloadFile(poster.fileId, 16, 0L, 0L, true)
        ) as TdApi.File
        var path = berkas.local?.path ?: ""
        if (path.isBlank()) {
            val segar = kirim(TdApi.GetFile(poster.fileId)) as TdApi.File
            path = segar.local?.path ?: ""
        }
        if (path.isBlank()) return null
        val sumber = File(path)
        if (!sumber.exists()) return null
        runCatching { sumber.copyTo(cache, overwrite = true) }
        return if (cache.exists() && cache.length() > 0) {
            cache.absolutePath
        } else {
            path
        }
    }

    /**
     * Unduh satu rentang byte berkas secara sinkron; sesudah kembali,
     * byte pada [offset, offset+limit) dijamin ada di berkas lokal parsial.
     * Mengembalikan path berkas lokal TDLib untuk dibaca pemanggil.
     *
     * Catatan TDLib: hanya satu DownloadFile tertunda per berkas — permintaan
     * baru menggantikan yang lama. Karena itu pemanggil (server lokal)
     * menserialkan unduhan dengan kunci; TDLib sendiri mengunduh potongan
     * berkas secara sejajar di dalamnya.
     */
    suspend fun unduhRentang(fileId: Int, offset: Long, limit: Long): String {
        // Unduhan rentang yang macet (TDLib tidak menjawab) diganti
        // panggilan baru, sampai 5 kali, tiap coba 30 detik. Tanpa batas,
        // pemutar mentok di 0:00 selamanya menunggu byte pertama
        // (terjadi 2026-12-10). Batas 30 detik (dulu 60) + coba 5 kali
        // (dulu 3) supaya potongan yang macet diganti lebih cepat —
        // sesudah geser, potongan di posisi baru yang tidak kunjung
        // datang membuat gambar diam total (terjadi 2026-12-10).
        // Bagian yang sudah terunduh dipakai ulang TDLib dari berkas
        // parsial, jadi coba ulang tidak mengulang dari nol.
        repeat(5) {
            try {
                val berkas = withTimeout(30_000L) {
                    kirim(TdApi.DownloadFile(fileId, 32, offset, limit, true))
                } as TdApi.File
                val path = berkas.local?.path ?: ""
                if (path.isNotBlank()) return path
                // Path kadang baru terisi sesaat; tanya ulang keadaan berkas.
                val segar = withTimeout(30_000L) {
                    kirim(TdApi.GetFile(fileId))
                } as TdApi.File
                return segar.local?.path ?: ""
            } catch (e: TimeoutCancellationException) {
                // Coba lagi dengan panggilan DownloadFile baru.
            }
        }
        throw GalatTelegram(0, "WAKTU_HABIS_UNDUH")
    }
}
