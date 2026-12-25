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
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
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
    nama = namaSesi?.takeIf { it.isNotBlank() }
        ?: namaKredensial?.takeIf { it.isNotBlank() }
        ?: emailSesi?.substringBefore('@')?.takeIf { it.isNotBlank() }
        ?: emailKredensial?.substringBefore('@').orEmpty(),
    email = emailSesi?.takeIf { it.isNotBlank() }
        ?: emailKredensial.orEmpty(),
    avatar = avatarSesi?.takeIf { it.isNotBlank() }
        ?: avatarKredensial.orEmpty(),
)

/**
 * Masuk Google satu ketuk lewat Credential Manager, lalu token ID
 * ditukar menjadi sesi persisten. Konfigurasi di bawah adalah
 * konfigurasi publik proyek existing, bukan kunci privat.
 *
 * Catatan operator: aplikasi Android paket Animekit dan sidik jari
 * keystore kiriman belum ada di berkas konfigurasi existing, jadi
 * ID aplikasi lama dipakai sementara. Sesudah aplikasi Animekit
 * didaftarkan di konsol, ganti inisialisasi manual ini dengan
 * berkas konfigurasi baru dan plugin resminya.
 */
object MasukGoogle {
    private const val ID_KLIEN_WEB = "922679004228-n20qjo6p42qb6e67576a1g8u8156s40s.apps.googleusercontent.com"
    private const val ID_APLIKASI = "1:922679004228:android:1cec1f3495fa83ac17c011"
    private const val KUNCI_API = "AIzaSyBcGA4wx8ebOvHg05SRSI4tj0iw0EnoljM"
    private const val PROYEK = "anime-id-login"

    fun pastikan(ctx: Context) {
        val aplikasi = ctx.applicationContext
        if (FirebaseApp.getApps(aplikasi).isEmpty()) {
            FirebaseApp.initializeApp(
                aplikasi,
                FirebaseOptions.Builder()
                    .setApplicationId(ID_APLIKASI)
                    .setApiKey(KUNCI_API)
                    .setProjectId(PROYEK)
                    .build(),
            )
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
        return profilTampil(
            uid = u.uid,
            namaSesi = u.displayName,
            emailSesi = u.email,
            avatarSesi = u.photoUrl?.toString(),
            namaKredensial = kredensial?.displayName,
            emailKredensial = kredensial?.id,
            avatarKredensial = kredensial?.profilePictureUri?.toString(),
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
                .setServerClientId(ID_KLIEN_WEB)
                .setNonce(nonce())
                .build()
        } else {
            GetSignInWithGoogleOption.Builder(ID_KLIEN_WEB)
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

    suspend fun keluar(ctx: Context) {
        runCatching { auth(ctx).signOut() }
        runCatching {
            CredentialManager.create(ctx)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
