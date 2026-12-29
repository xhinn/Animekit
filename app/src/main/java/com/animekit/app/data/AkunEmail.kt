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
        return FirebaseAuth.getInstance()
    }

    private suspend fun <T> Task<T>.tunggu() =
        suspendCancellableCoroutine<Unit> { lanjut ->
            addOnCompleteListener { t ->
                if (t.isSuccessful) lanjut.resume(Unit)
                else lanjut.resumeWithException(
                    t.exception ?: IllegalStateException())
            }
        }

    suspend fun masuk(ctx: Context, email: String, sandi: String) =
        auth(ctx).signInWithEmailAndPassword(email, sandi).tunggu()

    suspend fun daftar(ctx: Context, email: String, sandi: String) =
        auth(ctx).createUserWithEmailAndPassword(email, sandi).tunggu()

    suspend fun aturUlang(ctx: Context, email: String) =
        auth(ctx).sendPasswordResetEmail(email).tunggu()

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
