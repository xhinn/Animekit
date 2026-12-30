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
import com.google.firebase.auth.FacebookAuthProvider
import com.animekit.app.R
import androidx.activity.result.ActivityResultRegistryOwner
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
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
            avatarSesi = u.photoUrl?.toString(),
            namaKredensial = kredensial?.displayName,
            emailKredensial = kredensial?.id,
            avatarKredensial = kredensial?.profilePictureUri?.toString(),
        )
        return dasar.copy(
            emailTerverifikasi = u.isEmailVerified,
            penyedia = u.providerData.map { it.providerId }
                .firstOrNull { it == "password" || it == "google.com" || it == "facebook.com" }
                ?: u.providerData.firstOrNull()?.providerId.orEmpty(),
        )
    }

    fun profil(ctx: Context): ProfilAkun? =
        runCatching { profilDari(auth(ctx).currentUser) }.getOrNull()

    /** Amati perubahan sesi; nilai balik melepas pendengar. */
    fun amati(ctx: Context, onUbah: (ProfilAkun?) -> Unit): () -> Unit {
        val a = runCatching { auth(ctx) }.getOrNull()
            ?: return {}
        val pendengar = FirebaseAuth.AuthStateListener { onUbah(profilDari(it.currentUser)) }
        a.addAuthStateListener(pendengar)
        return { a.removeAuthStateListener(pendengar) }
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
    suspend fun masuk(ctx: Context, pilihAkun: Boolean = false): ProfilAkun {
        val kredensial = try {
            ambilKredensial(ctx, satuKetuk = !pilihAkun)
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

    /**
     * Ganti akun lewat pemilih akun resmi tanpa auto-select.
     * Sesi lama tidak dihapus lebih dulu, jadi batal atau gagal
     * memilih akun tidak mengeluarkan pengguna dari sesi lama.
     */
    suspend fun gantiAkun(ctx: Context): ProfilAkun =
        tukarToken(ctx, ambilKredensialCadangan(ctx))

    /** Token Facebook native resmi; alur Activity Result SDK. */
    private suspend fun tokenFacebook(ctx: Context): String =
        suspendCancellableCoroutine { lanjut ->
            val kegiatan = aktivitas(ctx)
            val pemilik = kegiatan as? ActivityResultRegistryOwner
                ?: throw MasukGoogleException(GalatMasukGoogle.UMUM)
            val manajerCallback = CallbackManager.Factory.create()
            val manajer = LoginManager.getInstance()
            manajer.registerCallback(
                manajerCallback,
                object : FacebookCallback<LoginResult> {
                    override fun onSuccess(hasil: LoginResult) {
                        manajer.unregisterCallback(manajerCallback)
                        val token = hasil.accessToken?.token.orEmpty()
                        if (token.isBlank()) {
                            if (lanjut.isActive) lanjut.resumeWithException(
                                MasukGoogleException(GalatMasukGoogle.UMUM))
                        } else if (lanjut.isActive) {
                            lanjut.resume(token)
                        }
                    }

                    override fun onCancel() {
                        manajer.unregisterCallback(manajerCallback)
                        if (lanjut.isActive) lanjut.resumeWithException(
                            MasukGoogleException(GalatMasukGoogle.BATAL))
                    }

                    override fun onError(sebab: FacebookException) {
                        manajer.unregisterCallback(manajerCallback)
                        if (lanjut.isActive) lanjut.resumeWithException(
                            MasukGoogleException(
                                galatMasukDariNamaKelas(sebab.javaClass.name),
                                sebab,
                            ))
                    }
                },
            )
            lanjut.invokeOnCancellation {
                manajer.unregisterCallback(manajerCallback)
            }
            manajer.logIn(
                pemilik,
                manajerCallback,
                listOf("email", "public_profile"),
            )
        }

    /** Masuk Facebook native, token ditukar menjadi sesi Firebase. */
    suspend fun masukFacebook(ctx: Context): ProfilAkun {
        val auth = auth(ctx)
        val hasil = auth.signInWithCredential(
            FacebookAuthProvider.getCredential(tokenFacebook(ctx)),
        ).tungguHasil()
        return profilDari(hasil.user ?: auth.currentUser)
            ?: throw MasukGoogleException(GalatMasukGoogle.UMUM)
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
            "facebook.com" in penyedia -> pengguna.reauthenticate(
                FacebookAuthProvider.getCredential(tokenFacebook(ctx)))
                .tungguHasil()
        }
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
        runCatching {
            CredentialManager.create(ctx)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }

    suspend fun keluar(ctx: Context) {
        runCatching { LoginManager.getInstance().logOut() }
        runCatching { auth(ctx).signOut() }
        runCatching {
            CredentialManager.create(ctx)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
