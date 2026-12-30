package com.animekit.app.data

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Premium manual DANA/GoPay: penonton membayar QR pemilik,
 * lalu mengirim bukti (metode, nama pengirim, 4 digit terakhir
 * nomor, catatan waktu transaksi).
 * Permintaan: premiumPermintaan/{uid}
 * Status:     premiumStatus/{uid} {status, aktifSampai, diperbarui}
 * Hanya pemilik (email pemilik, ditegakkan rules) yang bisa
 * membaca semua permintaan dan menulis status dari panel
 * pemilik di aplikasi. Penonton tidak bisa mengaktifkan sendiri.
 * Notifikasi email ke pemilik dikirim best-effort sesudah bukti
 * terkirim; panel pemilik tetap sumber kebenaran.
 */
enum class StatusPremium { TIDAK_ADA, MENUNGGU, AKTIF, DITOLAK }

data class KeadaanPremium(
    val status: StatusPremium = StatusPremium.TIDAK_ADA,
    val aktifSampai: Long = 0L,
) {
    val aktif: Boolean get() = status == StatusPremium.AKTIF
}

data class PermintaanPremium(
    val uid: String,
    val metode: String,
    val namaPengirim: String,
    val digitTerakhir: String,
    val catatan: String,
    val nominal: Long,
    val waktu: Long,
)

/** Vonis status dari dokumen status + waktu permintaan terakhir. */
fun vonisPremium(
    statusDokumen: String?,
    aktifSampai: Long,
    statusDiperbarui: Long,
    permintaanWaktu: Long,
    sekarang: Long,
): KeadaanPremium = when {
    aktifSampai > sekarang ->
        KeadaanPremium(StatusPremium.AKTIF, aktifSampai)
    permintaanWaktu > 0L && permintaanWaktu > statusDiperbarui ->
        KeadaanPremium(StatusPremium.MENUNGGU, aktifSampai)
    statusDokumen == "ditolak" ->
        KeadaanPremium(StatusPremium.DITOLAK, aktifSampai)
    else -> KeadaanPremium(StatusPremium.TIDAK_ADA, aktifSampai)
}

/**
 * Boleh memakai Premium: email terverifikasi, atau login Discord
 * (email sudah terverifikasi di Discord; sesi token khusus
 * Firebase selalu isEmailVerified=false, jadi tanpa ini pesanan
 * QR login Discord selalu gagal mengirim).
 */
fun bolehPremium(uid: String, emailTerverifikasi: Boolean): Boolean =
    emailTerverifikasi || uid.startsWith("discord-")

/**
 * Email untuk pesanan QR. Login Discord bisa tanpa email di sesi
 * Firebase; Saweria menolak QR dengan email kosong/tidak sah,
 * jadi diganti email sah Animekit. Email asli tetap dipakai
 * bila bentuknya sah.
 */
fun emailQrPremium(email: String?): String {
    val bersih = email?.trim().orEmpty()
    val sah = bersih.count { it == '@' } == 1 &&
        bersih.substringBefore('@').isNotBlank() &&
        bersih.substringAfter('@').contains('.') &&
        bersih.none { it.isWhitespace() }
    return if (sah) bersih else "noreply@animekit.my.id"
}

object Premium {
    const val HARGA = 15_000
    const val HARGA_PROMO = 9_900
    const val HARI = 30
    const val EMAIL_PEMILIK = "adiyth.arpansa@gmail.com"

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("premium", Context.MODE_PRIVATE)

    fun pemilik(ctx: Context): Boolean =
        MasukGoogle.profil(ctx)?.email.equals(EMAIL_PEMILIK, true)

    /** Cache lokal per akun supaya bebas iklan tetap jalan offline. */
    fun cacheAktif(ctx: Context): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        return prefs(ctx).getLong("aktifSampai_$uid", 0L) >
            System.currentTimeMillis()
    }

    /** Promo hanya sekali beli: akun yang pernah Premium tidak
     *  ditawari lagi. Tanda disimpan supaya tidak hilang. */
    fun pernahBeli(ctx: Context): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        val p = prefs(ctx)
        if (p.getBoolean("pernah_$uid", false)) return true
        if (p.getLong("aktifSampai_$uid", 0L) <= 0L) return false
        p.edit().putBoolean("pernah_$uid", true).apply()
        return true
    }

    private fun db() = FirebaseFirestore.getInstance()

    suspend fun muat(ctx: Context): KeadaanPremium {
        val pengguna = FirebaseAuth.getInstance().currentUser
            ?: return KeadaanPremium()
        if (!bolehPremium(pengguna.uid, pengguna.isEmailVerified)) return KeadaanPremium()
        return try {
            val status = db().collection("premiumStatus")
                .document(pengguna.uid).get().tungguHasil()
            val minta = db().collection("premiumPermintaan")
                .document(pengguna.uid).get().tungguHasil()
            val aktifSampai = (status.get("aktifSampai") as? Number)
                ?.toLong() ?: 0L
            val diperbarui = (status.get("diperbarui") as? Number)
                ?.toLong() ?: 0L
            val waktuMinta = (minta.get("waktu") as? Timestamp)
                ?.toDate()?.time ?: 0L
            prefs(ctx).edit()
                .putLong("aktifSampai_${pengguna.uid}", aktifSampai).apply()
            vonisPremium(status.getString("status"), aktifSampai,
                diperbarui, waktuMinta, System.currentTimeMillis())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val sampai = prefs(ctx)
                .getLong("aktifSampai_${pengguna.uid}", 0L)
            vonisPremium(null, sampai, 0L, 0L, System.currentTimeMillis())
        }
    }

    suspend fun kirimBukti(
        metode: String,
        namaPengirim: String,
        digitTerakhir: String,
        catatan: String,
    ): Boolean {
        val pengguna = FirebaseAuth.getInstance().currentUser ?: return false
        if (!bolehPremium(pengguna.uid, pengguna.isEmailVerified)) return false
        val nama = namaPengirim.trim().take(60)
        val digit = digitTerakhir.filter { it.isDigit() }.takeLast(4)
        val cara = if (metode == "gopay") "gopay" else "dana"
        if (nama.isEmpty() || digit.length != 4) return false
        return try {
            db().collection("premiumPermintaan").document(pengguna.uid).set(
                mapOf(
                    "uid" to pengguna.uid,
                    "email" to (pengguna.email ?: ""),
                    "metode" to cara,
                    "namaPengirim" to nama,
                    "digitTerakhir" to digit,
                    "catatan" to catatan.trim().take(200),
                    "nominal" to HARGA_PROMO,
                    "status" to "menunggu",
                    "waktu" to FieldValue.serverTimestamp(),
                )).tungguHasil()
            notifikasiEmail(cara, nama, digit, catatan.trim().take(200),
                pengguna.email ?: "")
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

    /** Email pemberitahuan ke pemilik; gagal tidak menggagalkan bukti. */
    private suspend fun notifikasiEmail(
        metode: String, nama: String, digit: String,
        catatan: String, emailPengguna: String,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val isi = JSONObject()
                .put("_subject", "Premium: bukti $metode baru")
                .put("metode", metode)
                .put("namaPengirim", nama)
                .put("digitTerakhir", digit)
                .put("catatan", catatan)
                .put("emailPengguna", emailPengguna)
                .put("nominal", HARGA_PROMO)
                .toString()
            val koneksi = URL("https://formsubmit.co/ajax/$EMAIL_PEMILIK")
                .openConnection() as HttpURLConnection
            koneksi.requestMethod = "POST"
            koneksi.doOutput = true
            koneksi.connectTimeout = 10_000
            koneksi.readTimeout = 10_000
            koneksi.setRequestProperty("Content-Type", "application/json")
            koneksi.setRequestProperty("Accept", "application/json")
            koneksi.outputStream.use { it.write(isi.toByteArray()) }
            koneksi.inputStream.use { it.readBytes() }
            koneksi.disconnect()
        }
        Unit
    }

    // ---- Panel pemilik ----

    suspend fun daftarPermintaan(): List<PermintaanPremium> = try {
        db().collection("premiumPermintaan").get().tungguHasil()
            .documents.mapNotNull { d ->
                if (d.getString("status") != "menunggu") null
                else PermintaanPremium(
                    uid = d.id,
                    metode = d.getString("metode") ?: "dana",
                    namaPengirim = d.getString("namaPengirim") ?: "",
                    digitTerakhir = d.getString("digitTerakhir") ?: "",
                    catatan = d.getString("catatan") ?: "",
                    nominal = (d.get("nominal") as? Number)?.toLong() ?: 0L,
                    waktu = (d.get("waktu") as? Timestamp)
                        ?.toDate()?.time ?: 0L,
                )
            }.sortedByDescending { it.waktu }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        emptyList()
    }

    /** Aktifkan/perpanjang 30 hari dari sisa masa aktif. */
    suspend fun aktifkan(uid: String): Boolean = try {
        val statusRef = db().collection("premiumStatus").document(uid)
        val lama = (statusRef.get().tungguHasil()
            .get("aktifSampai") as? Number)?.toLong() ?: 0L
        val mulai = maxOf(lama, System.currentTimeMillis())
        val sampai = mulai + HARI * 24L * 60 * 60 * 1000
        statusRef.set(mapOf(
            "status" to "aktif",
            "aktifSampai" to sampai,
            "diperbarui" to System.currentTimeMillis(),
        )).tungguHasil()
        db().collection("premiumPermintaan").document(uid)
            .update("status", "aktif").tungguHasil()
        true
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        false
    }

    suspend fun tolak(uid: String): Boolean = try {
        db().collection("premiumStatus").document(uid).set(mapOf(
            "status" to "ditolak",
            "aktifSampai" to 0L,
            "diperbarui" to System.currentTimeMillis(),
        )).tungguHasil()
        db().collection("premiumPermintaan").document(uid)
            .update("status", "ditolak").tungguHasil()
        true
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        false
    }
}


data class KonfigurasiSaweria(val aktif: Boolean, val username: String)

data class PesananSaweria(val kode: String, val qr: String)

/** Paket Premium. Server menentukan masa aktif dari [id]. */
enum class PaketPremium(val id: String, val harga: Int) {
    PROMO_30("promo30", 9900),
    REGULER_30("reguler30", 15000),
    DUA_BULAN("bulan2", 30000)
}

/** Kunci cache QR per akun + paket: tiga paket tidak saling menimpa. */
fun kunciQrPremium(uid: String, paket: PaketPremium): String =
    uid + "|" + paket.id

/** Checkout Saweria lewat ServerGO: pesanan, status, webhook di server. */
object SaweriaPremium {
    private const val BASIS = "https://api.animekit.my.id/api/premium"
    /** Cache memori per akun+paket: QR tiga paket siap semua. */
    private val cache =
        java.util.concurrent.ConcurrentHashMap<String, PesananSaweria>()
    private val kunciPaket = PaketPremium.values().associateWith {
        kotlinx.coroutines.sync.Mutex() }

    fun pesananTersimpan(ctx: Context,
            paket: PaketPremium = PaketPremium.PROMO_30): PesananSaweria? {
        val uid = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance()
                .currentUser?.uid }.getOrNull() ?: return null
        cache[kunciQrPremium(uid, paket)]?.let { return it }
        val sp = ctx.getSharedPreferences("premium", Context.MODE_PRIVATE)
        var kode = sp.getString("kode_${paket.id}_$uid", "") ?: ""
        var qr = sp.getString("qr_${paket.id}_$uid", "") ?: ""
        if ((kode.isEmpty() || qr.isEmpty()) &&
            paket == PaketPremium.PROMO_30) {
            // Cache promo format lama tetap dipakai.
            kode = sp.getString("kode_$uid", "") ?: ""
            qr = sp.getString("qr_$uid", "") ?: ""
        }
        if (kode.isEmpty() || qr.isEmpty()) return null
        return PesananSaweria(kode, qr).also {
            cache[kunciQrPremium(uid, paket)] = it }
    }

    /**
     * Pra-ambil QR TIGA paket sejak aplikasi dibuka dan sesudah
     * login, sejajar, supaya paket mana pun yang diketuk langsung
     * tampil tanpa loading. Yang sudah tersimpan tidak dibuat ulang.
     */
    suspend fun praAmbilSemua(ctx: Context): List<PesananSaweria> {
        if (Premium.cacheAktif(ctx)) return emptyList()
        val konfig = konfigurasi()
        if (!konfig.aktif) return PaketPremium.values()
            .mapNotNull { pesananTersimpan(ctx, it) }
        return coroutineScope {
            val pernah = Premium.pernahBeli(ctx)
            PaketPremium.values().filter {
                !(pernah && it == PaketPremium.PROMO_30)
            }.map { paket ->
                async { pesananPaket(ctx, paket, konfig.username) }
            }.awaitAll().filterNotNull()
        }
    }

    /** Pra-ambil QR sejak aplikasi dibuka dan sesudah login. */
    suspend fun praAmbil(ctx: Context): PesananSaweria? =
        praAmbilSemua(ctx).firstOrNull()

    /** Satu pesanan per paket: pra-ambil dan ketukan tidak dobel. */
    suspend fun pesananPaket(ctx: Context, paket: PaketPremium,
            usernameCadangan: String? = null): PesananSaweria? =
        kunciPaket.getValue(paket).withLock {
            pesananTersimpan(ctx, paket)
                ?: buatPesanan(ctx, paket, usernameCadangan) }

    suspend fun pesananPromo(ctx: Context): PesananSaweria? =
        pesananPaket(ctx, PaketPremium.PROMO_30)

    private suspend fun ambil(path: String): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val k = URL(BASIS + path).openConnection()
                    as HttpURLConnection
                k.connectTimeout = 10_000
                k.readTimeout = 10_000
                k.useCaches = false
                k.setRequestProperty("Cache-Control", "no-cache")
                val kodeHttp = k.responseCode
                val isi = (if (kodeHttp in 200..299) k.inputStream
                    else k.errorStream)?.bufferedReader()?.readText()
                k.disconnect()
                if (kodeHttp !in 200..299 || isi.isNullOrBlank()) null
                else JSONObject(isi)
            }.getOrNull()
        }

    suspend fun konfigurasi(): KonfigurasiSaweria {
        val j = ambil("/konfigurasi")
            ?: return KonfigurasiSaweria(false, "")
        return KonfigurasiSaweria(
            j.optBoolean("aktif"), j.optString("username"))
    }

    suspend fun buatPesanan(ctx: Context? = null,
            paket: PaketPremium = PaketPremium.PROMO_30,
            usernameSiap: String? = null): PesananSaweria? {
        val pengguna = FirebaseAuth.getInstance().currentUser ?: return null
        if (!bolehPremium(pengguna.uid, pengguna.isEmailVerified)) return null
        val email = emailQrPremium(pengguna.email)
        // Cadangan username bila balasan pesanan tidak membawanya;
        // pra-ambil tiga paket cukup mengambil konfigurasi sekali.
        val usernameCadangan = usernameSiap
            ?: runCatching { konfigurasi().username }.getOrDefault("")
        return withContext(Dispatchers.IO) {
            runCatching {
                val k = URL("$BASIS/pesanan").openConnection()
                    as HttpURLConnection
                k.requestMethod = "POST"
                k.doOutput = true
                k.connectTimeout = 10_000
                k.readTimeout = 10_000
                k.setRequestProperty("Content-Type", "application/json")
                val isi = JSONObject()
                    .put("uid", pengguna.uid)
                    .put("email", email)
                    .put("paket", paket.id)
                    .toString()
                k.outputStream.use { it.write(isi.toByteArray()) }
                val jawab = JSONObject(
                    k.inputStream.bufferedReader().readText())
                k.disconnect()
                // Selain promo, server wajib membalas nominal yang sama,
                // supaya pembeli tidak membayar paket yang belum didukung.
                val cocok = paket == PaketPremium.PROMO_30 ||
                    jawab.optInt("nominal") == paket.harga
                jawab.optString("kode").ifBlank { null }
                    ?.takeIf { cocok }?.let { kode ->
                    // Server datacenter bisa ditolak Saweria (QR kosong):
                    // HP mengambil QR langsung, kode tetap dari server
                    // supaya webhook mengaktifkan akun yang benar.
                    val qrServer = jawab.optString("qr")
                    val usernameJawab = jawab.optString("username")
                    val qr = qrServer.ifBlank {
                        buatQrSaweria(
                            usernameJawab.ifBlank { usernameCadangan },
                            kode, email, paket.harga)
                    }.ifBlank {
                        // Coba ulang sekali dengan username konfigurasi
                        // bila username balasan pesanan yang bermasalah.
                        if (usernameCadangan.isNotBlank() &&
                            usernameCadangan != usernameJawab)
                            buatQrSaweria(usernameCadangan, kode,
                                email, paket.harga)
                        else ""
                    }
                    PesananSaweria(kode, qr).also { p ->
                        // QR semua paket disimpan per paket supaya
                        // ketukan berikutnya langsung tampil.
                        if (p.qr.isNotEmpty()) {
                            cache[kunciQrPremium(pengguna.uid, paket)] = p
                            ctx?.getSharedPreferences(
                                "premium", Context.MODE_PRIVATE)?.edit()
                                ?.putString(
                                    "kode_${paket.id}_${pengguna.uid}",
                                    p.kode)
                                ?.putString(
                                    "qr_${paket.id}_${pengguna.uid}", p.qr)
                                ?.apply()
                        }
                    } }
            }.getOrNull()
        }
    }

    /** QRIS Saweria langsung dari HP; "" bila gagal. */
    private fun buatQrSaweria(username: String, kode: String,
            email: String, nominal: Int): String {
        if (username.isBlank()) return ""
        val ua = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
        repeat(3) { percobaan ->
            val hasil = runCatching {
                val halaman = URL("https://saweria.co/" + username)
                    .openConnection() as HttpURLConnection
                halaman.connectTimeout = 15_000
                halaman.readTimeout = 15_000
                halaman.setRequestProperty("User-Agent", ua)
                halaman.setRequestProperty("Accept",
                    "text/html,application/xhtml+xml")
                halaman.setRequestProperty("Accept-Language",
                    "id-ID,id;q=0.9,en;q=0.8")
                val isi = halaman.inputStream.bufferedReader()
                    .readText()
                halaman.disconnect()
                val awal = isi.indexOf("__NEXT_DATA__")
                if (awal < 0) return@runCatching ""
                val id = Regex(
                    "\"id\"\\s*:\\s*\"([0-9a-fA-F-]{36})\"")
                    .find(isi.substring(awal))?.groupValues?.get(1)
                    ?: return@runCatching ""
                val nama = email.substringBefore("@")
                    .ifBlank { "Penonton" }
                val badan = JSONObject()
                    .put("agree", true).put("notUnderage", true)
                    .put("message", kode).put("amount", nominal)
                    .put("payment_type", "qris").put("vote", "")
                    .put("currency", "IDR")
                    .put("customer_info", JSONObject()
                        .put("first_name", nama)
                        .put("email", emailQrPremium(email))
                        .put("phone", ""))
                    .toString()
                val k = URL("https://backend.saweria.co/donations/" + id)
                    .openConnection() as HttpURLConnection
                k.requestMethod = "POST"; k.doOutput = true
                k.connectTimeout = 15_000; k.readTimeout = 15_000
                k.setRequestProperty("Content-Type", "application/json")
                k.setRequestProperty("User-Agent", ua)
                k.setRequestProperty("Origin", "https://saweria.co")
                k.setRequestProperty("Referer",
                    "https://saweria.co/" + username)
                k.outputStream.use { it.write(badan.toByteArray()) }
                val jawab = JSONObject(
                    k.inputStream.bufferedReader().readText())
                k.disconnect()
                jawab.optJSONObject("data")?.optString("qr_string") ?: ""
            }.getOrDefault("")
            if (hasil.isNotBlank()) return hasil
            if (percobaan < 2) Thread.sleep(1200)
        }
        return ""
    }


    /**
     * Cek status pesanan tertentu; null bila jaringan/server gagal
     * supaya UI bisa memberi tahu, bukan diam seolah tombol mati.
     * Tiga percobaan dengan jeda singkat.
     */
    suspend fun cekStatus(ctx: Context, kode: String): KeadaanPremium? {
        val pengguna = FirebaseAuth.getInstance().currentUser
            ?: return null
        repeat(3) { percobaan ->
            val j = ambil("/status?uid=" +
                java.net.URLEncoder.encode(pengguna.uid, "UTF-8") +
                "&kode=" + java.net.URLEncoder.encode(kode, "UTF-8") +
                "&t=" + System.currentTimeMillis())
            if (j != null) {
                val sampai = j.optLong("aktifSampai")
                ctx.getSharedPreferences("premium", Context.MODE_PRIVATE)
                    .edit()
                    .putLong("aktifSampai_${pengguna.uid}", sampai)
                    .apply()
                val status = when {
                    j.optString("status") == "aktif" ||
                        j.optBoolean("lunas") ->
                        StatusPremium.AKTIF
                    j.optString("status") == "menunggu" ->
                        StatusPremium.MENUNGGU
                    else -> StatusPremium.TIDAK_ADA
                }
                if (status == StatusPremium.AKTIF) {
                    // Pesanan lunas: QR tiga paket tidak tampil lagi.
                    PaketPremium.values().forEach { paket ->
                        cache.remove(kunciQrPremium(pengguna.uid, paket))
                    }
                    val editor = ctx.getSharedPreferences(
                        "premium", Context.MODE_PRIVATE).edit()
                        .remove("kode_${pengguna.uid}")
                        .remove("qr_${pengguna.uid}")
                    PaketPremium.values().forEach { paket ->
                        editor.remove("kode_${paket.id}_${pengguna.uid}")
                            .remove("qr_${paket.id}_${pengguna.uid}")
                    }
                    editor.apply()
                }
                return KeadaanPremium(status, sampai)
            }
            if (percobaan < 2)
                kotlinx.coroutines.delay(1200)
        }
        return null
    }

    suspend fun muat(ctx: Context): KeadaanPremium {
        val pengguna = FirebaseAuth.getInstance().currentUser
            ?: return KeadaanPremium()
        val j = ambil("/status?uid=" +
            java.net.URLEncoder.encode(pengguna.uid, "UTF-8") +
            "&t=" + System.currentTimeMillis())
        if (j == null) {
            val sampai = ctx.getSharedPreferences(
                "premium", Context.MODE_PRIVATE)
                .getLong("aktifSampai_${pengguna.uid}", 0L)
            return vonisPremium(null, sampai, 0L, 0L,
                System.currentTimeMillis())
        }
        val sampai = j.optLong("aktifSampai")
        ctx.getSharedPreferences("premium", Context.MODE_PRIVATE).edit()
            .putLong("aktifSampai_${pengguna.uid}", sampai).apply()
        val status = when (j.optString("status")) {
            "aktif" -> StatusPremium.AKTIF
            "menunggu" -> StatusPremium.MENUNGGU
            else -> StatusPremium.TIDAK_ADA
        }
        return KeadaanPremium(status, sampai)
    }
}
