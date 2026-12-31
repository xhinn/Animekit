package com.animekit.app.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.animekit.app.R
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Profil yang aman ditampilkan di Akun; token tidak pernah disimpan di sini. */
data class ProfilAkun(
    val uid: String,
    val nama: String,
    val email: String,
    val avatar: String,
    val emailTerverifikasi: Boolean = true,
    val penyedia: String = "google.com",
)

enum class GalatMasukGoogle {
    BATAL,
    TIDAK_ADA_AKUN,
    JARINGAN,
    KONFIGURASI,
    UMUM,
}

class MasukGoogleException(
    val galat: GalatMasukGoogle,
    sebab: Throwable? = null,
) : Exception(galat.name, sebab)

/** Pemetaan murni supaya keadaan batal/gagal bisa diuji tanpa akun nyata. */
fun galatMasukDariNamaKelas(namaKelas: String, kode: String = ""): GalatMasukGoogle =
    when {
        namaKelas.endsWith("GetCredentialCancellationException") ->
            GalatMasukGoogle.BATAL
        namaKelas.endsWith("NoCredentialException") ->
            GalatMasukGoogle.TIDAK_ADA_AKUN
        kode.contains("NETWORK", ignoreCase = true) ->
            GalatMasukGoogle.JARINGAN
        kode.contains("API_KEY", ignoreCase = true) ||
            kode.contains("APP_NOT_AUTHORIZED", ignoreCase = true) ||
            kode.contains("INVALID_CREDENTIAL", ignoreCase = true) ||
            kode.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
            GalatMasukGoogle.KONFIGURASI
        else -> GalatMasukGoogle.UMUM
    }

/** Nama/email/avatar sesi menang; data kredensial hanya mengisi yang kosong. */
fun profilTampil(
    uid: String,
    namaSesi: String?,
    emailSesi: String?,
    avatarSesi: String?,
    namaKredensial: String?,
    emailKredensial: String?,
    avatarKredensial: String?,
): ProfilAkun = ProfilAkun(
    uid = uid,
    // Potongan email tidak dipakai nama publik (bocor identitas).
    nama = namaSesi?.takeIf { it.isNotBlank() }
        ?: namaKredensial?.takeIf { it.isNotBlank() }
        ?: "",
    email = emailSesi?.takeIf { it.isNotBlank() }
        ?: emailKredensial.orEmpty(),
    avatar = avatarSesi?.takeIf { it.isNotBlank() }
        ?: avatarKredensial.orEmpty(),
)

/**
 * Alamat masuk Discord langsung: ketuk tombol langsung membuka
 * Discord, tidak singgah halaman api dulu. Client ID publik;
 * penukaran kode dan rahasia tetap di server utama.
 */
/** Foto bawaan Discord dari uid, bila akun tanpa foto. */
fun avatarBawaanDiscord(uid: String): String {
    val id = uid.removePrefix("discord-").toLongOrNull() ?: return ""
    return "https://cdn.discordapp.com/embed/avatars/" +
        ((id shr 22) % 6) + ".png"
}

fun urlMasukDiscord(state: String): String =
    "https://discord.com/oauth2/authorize" +
        "?client_id=1587748430015500464" +
        "&response_type=code" +
        "&redirect_uri=https%3A%2F%2Fapi.animekit.my.id%2Fapi%2Fdiscord%2Fkembali" +
        "&scope=identify+email" +
        "&state=" + state

/**
 * Masuk Google satu ketuk lewat Credential Manager, lalu token ID
 * ditukar menjadi sesi persisten. Konfigurasi Firebase Animekit
 * dibaca otomatis dari google-services.json oleh plugin resmi.
 */
object MasukGoogle {
    fun pastikan(ctx: Context) {
        val aplikasi = ctx.applicationContext
        if (FirebaseApp.getApps(aplikasi).isEmpty()) {
            FirebaseApp.initializeApp(aplikasi)
        }
    }

    private fun auth(ctx: Context): FirebaseAuth {
        pastikan(ctx)
        return FirebaseAuth.getInstance()
    }

    private fun profilDari(
        pengguna: FirebaseUser?,
        kredensial: GoogleIdTokenCredential? = null,
    ): ProfilAkun? {
        val u = pengguna ?: return null
        val dasar = profilTampil(
            uid = u.uid,
            namaSesi = u.displayName,
            emailSesi = u.email,
            // Foto di akun Firebase tidak ikut berganti saat foto
            // Google diganti; data penyedia Google diperbarui tiap masuk.
            avatarSesi = u.providerData
                .firstOrNull { it.providerId == "google.com" }
                ?.photoUrl?.toString() ?: u.photoUrl?.toString(),
            namaKredensial = kredensial?.displayName,
            emailKredensial = kredensial?.id,
            avatarKredensial = kredensial?.profilePictureUri?.toString(),
        )
        return dasar.copy(
            // Discord: email sudah terverifikasi di Discord,
            // sesi token khusus Firebase selalu false, jadi
            // label "email belum terverifikasi" tidak tampil.
            emailTerverifikasi = u.isEmailVerified ||
                u.uid.startsWith("discord-"),
            penyedia = if (u.uid.startsWith("discord-")) "discord" else u.providerData.map { it.providerId }
                .firstOrNull { it == "password" || it == "google.com" }
                ?: u.providerData.firstOrNull()?.providerId.orEmpty(),
        )
    }

    fun profil(ctx: Context): ProfilAkun? =
        runCatching { gabungDiscord(ctx, profilDari(auth(ctx).currentUser)) }
            .getOrNull()

    /**
     * Nama/foto Discord disimpan lokal per uid: token khusus
     * Firebase tidak membawa nama/foto ke sesi, dan pendengar
     * sesi menyala sebelum updateProfile selesai, jadi tanpa
     * simpanan ini Akun tampil tanpa nama dan foto.
     */
    private fun gabungDiscord(ctx: Context, profil: ProfilAkun?): ProfilAkun? {
        if (profil == null || !profil.uid.startsWith("discord-")) return profil
        val simpan = ctx.getSharedPreferences("discord_profil", Context.MODE_PRIVATE)
        if (simpan.getString("uid", "") != profil.uid) return profil
        return profil.copy(
            nama = profil.nama.ifBlank { simpan.getString("nama", "").orEmpty() },
            email = profil.email.ifBlank { simpan.getString("email", "").orEmpty() },
            avatar = profil.avatar.ifBlank { simpan.getString("avatar", "").orEmpty() }
                .ifBlank { avatarBawaanDiscord(profil.uid) },
            penyedia = "discord",
        )
    }

    private fun simpanDiscord(ctx: Context, profil: ProfilAkun) {
        ctx.getSharedPreferences("discord_profil", Context.MODE_PRIVATE)
            .edit()
            .putString("uid", profil.uid)
            .putString("nama", profil.nama)
            .putString("email", profil.email)
            .putString("avatar", profil.avatar)
            .apply()
    }

    // Pendengar sesi Firebase hanya menyala saat masuk/keluar, tidak
    // saat nama/foto berubah: layar yang tampil dikabari lewat ini.
    private val pengamatProfil =
        java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    /** Amati perubahan sesi; nilai balik melepas pendengar. */
    fun amati(ctx: Context, onUbah: (ProfilAkun?) -> Unit): () -> Unit {
        val a = runCatching { auth(ctx) }.getOrNull()
            ?: return {}
        val pendengar = FirebaseAuth.AuthStateListener {
            onUbah(gabungDiscord(ctx, profilDari(it.currentUser))) }
        a.addAuthStateListener(pendengar)
        val segarkan: () -> Unit = {
            onUbah(gabungDiscord(ctx, profilDari(a.currentUser))) }
        pengamatProfil.add(segarkan)
        return {
            a.removeAuthStateListener(pendengar)
            pengamatProfil.remove(segarkan)
        }
    }

    private fun aktivitas(ctx: Context): Activity {
        var kini: Context? = ctx
        while (kini is ContextWrapper) {
            if (kini is Activity) return kini
            kini = kini.baseContext
        }
        if (kini is Activity) return kini
        throw MasukGoogleException(GalatMasukGoogle.UMUM)
    }

    private fun nonce(): String {
        val acak = ByteArray(32)
        SecureRandom().nextBytes(acak)
        return Base64.encodeToString(
            acak,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }

    private suspend fun ambilKredensial(
        ctx: Context,
        satuKetuk: Boolean,
    ): GoogleIdTokenCredential {
        val manajer = CredentialManager.create(ctx)
        val opsi = if (satuKetuk) {
            GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .setServerClientId(ctx.getString(R.string.default_web_client_id))
                .setNonce(nonce())
                .build()
        } else {
            GetSignInWithGoogleOption.Builder(
                ctx.getString(R.string.default_web_client_id))
                .setNonce(nonce())
                .build()
        }
        val permintaan = GetCredentialRequest.Builder()
            .addCredentialOption(opsi)
            .build()
        val hasil = manajer.getCredential(aktivitas(ctx), permintaan)
        val kredensial = hasil.credential
        if (kredensial !is CustomCredential ||
            kredensial.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw MasukGoogleException(GalatMasukGoogle.UMUM)
        }
        return GoogleIdTokenCredential.createFrom(kredensial.data)
    }

    private suspend fun tukarToken(
        ctx: Context,
        kredensial: GoogleIdTokenCredential,
    ): ProfilAkun = suspendCancellableCoroutine { lanjut ->
        val auth = auth(ctx)
        val tugas = auth.signInWithCredential(
            GoogleAuthProvider.getCredential(kredensial.idToken, null),
        )
        tugas.addOnSuccessListener { hasil ->
            val profil = profilDari(hasil.user ?: auth.currentUser, kredensial)
            if (profil == null) {
                lanjut.resumeWithException(
                    MasukGoogleException(GalatMasukGoogle.UMUM),
                )
            } else {
                lanjut.resume(profil)
            }
        }
        tugas.addOnFailureListener { sebab ->
            val kode = (sebab as? FirebaseAuthException)?.errorCode.orEmpty()
            lanjut.resumeWithException(
                MasukGoogleException(
                    galatMasukDariNamaKelas(sebab.javaClass.name, kode),
                    sebab,
                ),
            )
        }
        tugas.addOnCanceledListener {
            lanjut.resumeWithException(
                MasukGoogleException(GalatMasukGoogle.BATAL),
            )
        }
    }

    /**
     * Urutan resmi: bottom sheet satu ketuk untuk akun yang pernah
     * mengizinkan aplikasi; bila tidak ada/tidak tersedia, tombol
     * Google membuka pemilih akun. Batal oleh pengguna tidak
     * memicu pemilih kedua.
     */
    suspend fun masuk(ctx: Context): ProfilAkun {
        val kredensial = try {
            ambilKredensial(ctx, satuKetuk = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            throw MasukGoogleException(GalatMasukGoogle.BATAL, e)
        } catch (e: NoCredentialException) {
            ambilKredensialCadangan(ctx)
        } catch (e: GetCredentialException) {
            ambilKredensialCadangan(ctx)
        } catch (e: MasukGoogleException) {
            throw e
        } catch (e: Exception) {
            throw MasukGoogleException(
                galatMasukDariNamaKelas(e.javaClass.name),
                e,
            )
        }
        return tukarToken(ctx, kredensial)
    }

    private suspend fun ambilKredensialCadangan(
        ctx: Context,
    ): GoogleIdTokenCredential = try {
        ambilKredensial(ctx, satuKetuk = false)
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        throw MasukGoogleException(GalatMasukGoogle.BATAL, e)
    } catch (e: NoCredentialException) {
        throw MasukGoogleException(GalatMasukGoogle.TIDAK_ADA_AKUN, e)
    } catch (e: MasukGoogleException) {
        throw e
    } catch (e: Exception) {
        throw MasukGoogleException(
            galatMasukDariNamaKelas(e.javaClass.name),
            e,
        )
    }

    // Penunggu hasil Discord: deep link animekit://discord dari api utama.
    @Volatile private var penungguDiscord: ((android.net.Uri?) -> Unit)? = null
    @Volatile private var negaraDiscord: String = ""

    /** Dipanggil MainActivity saat deep link Discord kembali. */
    fun terimaDiscord(uri: android.net.Uri?) {
        if (uri == null || uri.scheme != "animekit" || uri.host != "discord") return
        val penunggu = penungguDiscord ?: return
        penungguDiscord = null
        penunggu(uri)
    }

    /** Masuk Discord: ketuk -> Lanjutkan di Discord -> kembali masuk. */
    suspend fun masukDiscord(ctx: Context): ProfilAkun {
        val negara = nonce()
        negaraDiscord = negara
        val uri = suspendCancellableCoroutine<android.net.Uri> { lanjut ->
            penungguDiscord = { hasil ->
                if (hasil == null) {
                    if (lanjut.isActive) lanjut.resumeWithException(
                        MasukGoogleException(GalatMasukGoogle.BATAL))
                } else if (lanjut.isActive) lanjut.resume(hasil)
            }
            lanjut.invokeOnCancellation { penungguDiscord = null }
            // Langsung ke Discord, tanpa singgah halaman api dulu.
            // Client ID publik; rahasia tetap hanya di server utama
            // yang menukar kode di /api/discord/kembali.
            val mulai = android.net.Uri.parse(urlMasukDiscord(negara))
            try {
                aktivitas(ctx).startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, mulai))
            } catch (e: Exception) {
                penungguDiscord = null
                if (lanjut.isActive) lanjut.resumeWithException(
                    MasukGoogleException(GalatMasukGoogle.UMUM, e))
            }
        }
        if (uri.getQueryParameter("state") != negara) {
            throw MasukGoogleException(GalatMasukGoogle.UMUM)
        }
        val token = uri.getQueryParameter("token").orEmpty()
        if (token.isBlank()) throw MasukGoogleException(GalatMasukGoogle.UMUM)
        val auth = auth(ctx)
        val hasil = auth.signInWithCustomToken(token).tungguHasil()
        val pengguna = hasil.user ?: auth.currentUser
            ?: throw MasukGoogleException(GalatMasukGoogle.UMUM)
        val nama = uri.getQueryParameter("nama").orEmpty()
        val avatar = uri.getQueryParameter("avatar").orEmpty()
        if (nama.isNotBlank() || avatar.isNotBlank()) {
            runCatching {
                pengguna.updateProfile(
                    com.google.firebase.auth.UserProfileChangeRequest.Builder()
                        .setDisplayName(nama.ifBlank { pengguna.displayName })
                        .setPhotoUri(avatar.takeIf { it.isNotBlank() }
                            ?.let { android.net.Uri.parse(it) }
                            ?: pengguna.photoUrl)
                        .build()).tungguHasil()
            }
        }
        val dasar = profilDari(pengguna)
            ?: throw MasukGoogleException(GalatMasukGoogle.UMUM)
        val profilDiscord = dasar.copy(
            nama = dasar.nama.ifBlank { nama },
            email = dasar.email.ifBlank { uri.getQueryParameter("email").orEmpty() },
            // Foto yang baru dikirim Discord menang atas foto sesi lama.
            avatar = avatar.ifBlank { dasar.avatar }
                .ifBlank { avatarBawaanDiscord(dasar.uid) },
            penyedia = "discord",
        )
        simpanDiscord(ctx, profilDiscord)
        pengamatProfil.forEach { it() }
        // Sesi menyala sebelum nama/email terisi: catat lagi yang lengkap.
        RiwayatAkun.catat(ctx, profilDiscord)
        return profilDiscord
    }

    /**
     * Hapus akun permanen. Masuk ulang dulu (sandi untuk email,
     * pemilih Google untuk Google), komentar sendiri dihapus,
     * lalu akun dihapus. Batal masuk ulang = akun utuh.
     */
    suspend fun hapusAkun(ctx: Context, sandi: String? = null) {
        val auth = auth(ctx)
        val pengguna = auth.currentUser
            ?: throw MasukGoogleException(GalatMasukGoogle.UMUM)
        val penyedia = pengguna.providerData.map { it.providerId }
        when {
            "password" in penyedia && sandi != null -> pengguna
                .reauthenticate(
                    com.google.firebase.auth.EmailAuthProvider
                        .getCredential(pengguna.email.orEmpty(), sandi))
                .tungguHasil()
            "google.com" in penyedia -> pengguna.reauthenticate(
                GoogleAuthProvider.getCredential(
                    ambilKredensialCadangan(ctx).idToken, null))
                .tungguHasil()
            pengguna.uid.startsWith("discord-") -> masukDiscord(ctx)
        }
        // Masuk ulang dengan akun lain tidak boleh menghapus data apa pun.
        if (auth.currentUser?.uid != pengguna.uid)
            throw MasukGoogleException(GalatMasukGoogle.UMUM)
        // Kiriman tertunda dibatalkan supaya dokumen tidak dibuat lagi.
        SinkronAkun.batal()
        val db = runCatching {
            com.google.firebase.firestore.FirebaseFirestore.getInstance() }.getOrNull()
        // Komentar sendiri ikut dihapus, per 450 (batas batch 500).
        // Gagal di sini tidak menghalangi penghapusan akun.
        runCatching {
            val hasil = db!!.collectionGroup("isi")
                .whereEqualTo("uid", pengguna.uid).get().tungguHasil()
            hasil.documents.chunked(450).forEach { bagian ->
                val batch = db.batch()
                bagian.forEach { batch.delete(it.reference) }
                batch.commit().tungguHasil()
            }
        }
        // Data sinkron dihapus terpisah, tidak ikut gagal bersama komentar.
        runCatching {
            db!!.collection("pengguna").document(pengguna.uid)
                .collection("sinkron").document("utama")
                .delete().tungguHasil()
        }
        val uid = pengguna.uid
        pengguna.delete().tungguHasil()
        PisahAkun.lupakan(ctx.applicationContext, uid)
        RiwayatAkun.hapus(ctx.applicationContext, uid)
        runCatching {
            CredentialManager.create(ctx)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }

    suspend fun keluar(ctx: Context) {
        runCatching {
            ctx.getSharedPreferences("discord_profil", Context.MODE_PRIVATE)
                .edit().clear().apply() }
        runCatching { auth(ctx).signOut() }
        runCatching {
            CredentialManager.create(ctx)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }
}

