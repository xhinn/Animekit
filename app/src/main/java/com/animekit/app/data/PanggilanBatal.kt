package com.animekit.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Jalankan panggilan; pembatalan coroutine membatalkan
 *  panggilan jaringannya juga. */
internal suspend fun <T> Call.batalBisa(blok: (Response) -> T): T =
    suspendCancellableCoroutine { lanjut ->
        lanjut.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                lanjut.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    lanjut.resume(response.use(blok))
                } catch (e: Throwable) {
                    lanjut.resumeWithException(e)
                }
            }
        })
    }

/** Seperti runCatching, tetapi pembatalan coroutine diteruskan,
 *  tidak dianggap gagal jaringan lalu dicoba ulang. */
internal inline fun <T> cobaBatal(blok: () -> T): Result<T> =
    try {
        Result.success(blok())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
