package com.animekit.app.data

import android.content.Context
import com.animekit.app.R
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Masuk, daftar, dan atur ulang sandi lewat Firebase Auth. */
object MasukEmail {
    private fun auth(ctx: Context): FirebaseAuth {
        MasukGoogle.pastikan(ctx)
        val a = FirebaseAuth.getInstance()
        // Email verifikasi/reset mengikuti bahasa aplikasi.
        runCatching {
            val kode = Simpanan.pilihanBahasaAplikasi(ctx)
            a.setLanguageCode(when (kode) {
                "sistem" -> java.util.Locale.getDefault().language
                "zh-Hans" -> "zh-CN"
                "in" -> "id"
                else -> kode
            })
        }
        return a
    }

    private suspend fun <T> Task<T>.tunggu() { tungguHasil() }

    suspend fun masuk(ctx: Context, email: String, sandi: String) =
        auth(ctx).signInWithEmailAndPassword(email, sandi).tunggu()

    /** Daftar lalu kirim tautan verifikasi email. */
    suspend fun daftar(ctx: Context, email: String, sandi: String,
                       nama: String = "") {
        val hasil = auth(ctx)
            .createUserWithEmailAndPassword(email, sandi).tungguHasil()
        if (nama.isNotBlank()) runCatching {
            hasil.user?.updateProfile(
                com.google.firebase.auth.UserProfileChangeRequest
                    .Builder().setDisplayName(nama.trim().take(60))
                    .build())?.tungguHasil()
        }
        runCatching { hasil.user?.sendEmailVerification()?.tungguHasil() }
    }

    /**
     * Atur ulang sandi tanpa membocorkan email terdaftar atau
     * tidak: jawaban selalu sama.
     */
    suspend fun aturUlang(ctx: Context, email: String) {
        try {
            auth(ctx).sendPasswordResetEmail(email).tunggu()
        } catch (e: FirebaseAuthException) {
            if (e.errorCode != "ERROR_USER_NOT_FOUND") throw e
        }
    }

    /** Kirim ulang tautan verifikasi ke email akun yang masuk. */
    suspend fun kirimVerifikasi(ctx: Context) {
        val pengguna = auth(ctx).currentUser
            ?: throw IllegalStateException()
        pengguna.sendEmailVerification().tunggu()
    }

    /** Muat ulang keadaan akun (mis. sesudah klik tautan verifikasi). */
    suspend fun segarkan(ctx: Context) {
        runCatching { auth(ctx).currentUser?.reload()?.tungguHasil() }
    }

    /** Id teks galat yang tampil di bawah isian. */
    fun pesanGalat(e: Throwable): Int = when {
        e is FirebaseNetworkException -> R.string.masuk_google_jaringan
        e is FirebaseTooManyRequestsException -> R.string.email_terlalu_sering
        else -> when ((e as? FirebaseAuthException)?.errorCode) {
            "ERROR_INVALID_EMAIL" -> R.string.email_tidak_valid
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD",
            "ERROR_USER_NOT_FOUND" -> R.string.email_salah
            "ERROR_EMAIL_ALREADY_IN_USE" -> R.string.email_terpakai
            "ERROR_WEAK_PASSWORD" -> R.string.sandi_pendek
            "ERROR_OPERATION_NOT_ALLOWED" -> R.string.email_belum_aktif
            else -> R.string.masuk_google_gagal
        }
    }
}

/** Tunggu tugas Firebase; dipakai lapisan akun. */
internal suspend fun <T> Task<T>.tungguHasil(): T =
    suspendCancellableCoroutine { lanjut ->
        addOnCompleteListener { t ->
            if (t.isSuccessful) lanjut.resume(t.result)
            else lanjut.resumeWithException(
                t.exception ?: IllegalStateException())
        }
    }
