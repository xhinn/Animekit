package com.animekit.app.sumber

import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max

/**
 * Pengekstrak Filemoon — port penuh dari aniyomi.lib.filemoonextractor
 * (FilemoonExtractor.kt), dengan org.json sebagai pengganti
 * kotlinx.serialization. Alur: details (URL embed) -> challenge ->
 * attest (tanda tangan ECDSA) -> captcha (bukti kerja/PoW) -> verify ->
 * playback (AES-GCM bila terenkripsi).
 *
 * Mengembalikan daftar kosong bila gagal — pemanggil mencoba server
 * berikutnya. PoW bisa memakan detik; panggil dari Dispatchers.IO
 * (selesaikanVideo sudah membungkusnya).
 */
object EkstraktorFilemoon {

    suspend fun videosFromUrl(url: String, referer: String? = null): List<VideoSumber> {
        return try {
            videosFromUrlInternal(url, referer)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun videosFromUrlInternal(url: String, referer: String?): List<VideoSumber> {
        val httpUrl = url.toHttpUrl()
        val host = httpUrl.host
        val mediaId = extractMediaId(httpUrl)
        if (mediaId.isBlank()) return emptyList()

        val userAgent = HttpKlien.AGEN_PENGGUNA
        val baseHeaders = mapOf(
            "User-Agent" to userAgent,
            "Accept" to "*/*",
            "Accept-Language" to "en-US,en;q=0.9",
            "Cache-Control" to "no-cache",
            "Pragma" to "no-cache"
        )

        val embedUrl = getEmbedUrl(host, mediaId, baseHeaders) ?: url
        val embedHost = embedUrl.toHttpUrl().host
        val pageReferer = referer ?: embedUrl
        val origin = "https://$embedHost"

        val apiHeaders = baseHeaders + mapOf(
            "Referer" to pageReferer,
            "Origin" to origin
        )

        val data = challengeFlow(mediaId, apiHeaders, origin, userAgent, url) ?: return emptyList()
        val sources = extractSources(data) ?: return emptyList()

        val headerPutar = mapOf("Referer" to origin)
        return sources.mapNotNull { source ->
            val streamUrl = source.url?.ifBlank { null } ?: source.file?.ifBlank { null }
            if (streamUrl.isNullOrBlank()) return@mapNotNull null
            VideoSumber(
                label = source.label?.ifBlank { null } ?: "Filemoon",
                server = "Filemoon",
                url = streamUrl,
                header = headerPutar
            )
        }
    }

    private suspend fun getEmbedUrl(host: String, mediaId: String, headers: Map<String, String>): String? {
        val detailsUrl = "https://$host/api/videos/$mediaId/embed/details"
        return try {
            val body = HttpKlien.ambilTeks(detailsUrl, header = headers)
            val dariJson = try {
                JSONObject(body).optString("embed_frame_url")
            } catch (e: Exception) {
                ""
            }
            val hasil = dariJson.ifBlank {
                body.substringAfter("embed_frame_url", "")
                    .substringAfter(":")
                    .substringAfter('"')
                    .substringBefore('"')
            }
            hasil.ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractMediaId(httpUrl: okhttp3.HttpUrl): String {
        val segments = httpUrl.pathSegments
        if (segments.size > 1 && (segments[0] == "e" || segments[0] == "eyi" || segments[0] == "d" || segments[0] == "download" || segments[0].startsWith("j"))) {
            return segments[1]
        }
        return segments.lastOrNull { it.isNotEmpty() } ?: ""
    }

    private suspend fun challengeFlow(
        mediaId: String,
        apiHeaders: Map<String, String>,
        origin: String,
        userAgent: String,
        pageUrl: String
    ): JSONObject? {
        // Langkah 1: Challenge
        val challengeUrl = "$origin/api/videos/access/challenge"
        val challenge = try {
            JSONObject(HttpKlien.ambilTeksPost(challengeUrl, "{}", apiHeaders))
        } catch (e: Exception) {
            return null
        }
        val challengeId = challenge.optString("challenge_id")
        val nonce = challenge.optString("nonce")
        if (challengeId.isBlank() || nonce.isBlank()) return null

        // Langkah 2: Attest (tanda tangan ECDSA atas nonce + sidik jari)
        val (privateKey, publicKeyJwk) = generateEcKeyPair()
        val signature = signNonce(privateKey, nonce)
        val clientFingerprint = generateClientFingerprint(userAgent)

        val attestUrl = "$origin/api/videos/access/attest"
        val attestBody = JSONObject()
            .put("viewer_id", "")
            .put("device_id", "")
            .put("challenge_id", challengeId)
            .put("nonce", nonce)
            .put("signature", signature)
            .put("public_key", publicKeyJwk)
            .put("client", clientFingerprint)
            .put("storage", JSONObject())
            .put("attributes", JSONObject().put("entropy", "low"))
        val attest = try {
            JSONObject(HttpKlien.ambilTeksPost(attestUrl, attestBody.toString(), apiHeaders))
        } catch (e: Exception) {
            return null
        }
        val token = attest.optString("token")
        val viewerId = attest.optString("viewer_id")
        val deviceId = attest.optString("device_id")
        val confidence = attest.optDouble("confidence", 0.0)
        if (token.isBlank()) return null

        val fingerprint = JSONObject()
            .put("token", token)
            .put("viewer_id", viewerId)
            .put("device_id", deviceId)
            .put("confidence", confidence)
        val fingerprintPayload = JSONObject().put("fingerprint", fingerprint)

        // Langkah 3: Captcha (minta tantangan PoW)
        val captchaUrl = "$origin/api/videos/$mediaId/embed/captcha"
        val refererUrl = apiHeaders["Referer"] ?: pageUrl
        val refererHttpUrl = try {
            refererUrl.toHttpUrl()
        } catch (e: Exception) {
            pageUrl.toHttpUrl()
        }
        val refererHost = refererHttpUrl.host
        val refererOrigin = "${refererHttpUrl.scheme}://$refererHost"

        val captchaHeaders = apiHeaders + mapOf(
            "X-Embed-Origin" to refererHost,
            "X-Embed-Referer" to "$refererOrigin/",
            "X-Embed-Parent" to pageUrl,
            "Cookie" to "byse_viewer_id=$viewerId; byse_device_id=$deviceId"
        )

        val captcha = try {
            JSONObject(
                HttpKlien.ambilTeksPost(
                    captchaUrl,
                    fingerprintPayload.toString(),
                    captchaHeaders
                )
            )
        } catch (e: Exception) {
            return null
        }
        val powNonce = captcha.optString("pow_nonce")
        val powDifficulty = captcha.optInt("pow_difficulty", 0)
        val powToken = captcha.optString("pow_token")
        if (powNonce.isBlank() || powToken.isBlank()) return null

        // Langkah 4: Pecahkan PoW lalu verifikasi
        val solution = try {
            solvePow(powNonce, powDifficulty)
        } catch (e: Exception) {
            return null
        }
        val verifyUrl = "$origin/api/videos/$mediaId/embed/captcha/verify"
        val verifyBody = JSONObject()
            .put("pow_token", powToken)
            .put("solution", solution)
            .put("fingerprint", fingerprint)
        val verify = try {
            JSONObject(HttpKlien.ambilTeksPost(verifyUrl, verifyBody.toString(), captchaHeaders))
        } catch (e: Exception) {
            return null
        }
        if (verify.optString("status") != "ok") return null
        val captchaToken = verify.optString("token")
        if (captchaToken.isBlank()) return null

        // Langkah 5: Minta playback dengan token captcha
        val playbackUrl = "$origin/api/videos/$mediaId/embed/playback"
        val playbackHeaders = captchaHeaders + mapOf("X-Captcha-Token" to captchaToken)
        return try {
            JSONObject(
                HttpKlien.ambilTeksPost(
                    playbackUrl,
                    fingerprintPayload.toString(),
                    playbackHeaders
                )
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun extractSources(data: JSONObject): List<SumberFilemoon>? {
        val langsung = data.optJSONArray("sources")?.let { parseSources(it) }
        if (!langsung.isNullOrEmpty()) return langsung
        val playback = data.optJSONObject("playback") ?: return null
        return try {
            val decrypted = decrypt(playback)
            parseSources(JSONObject(decrypted).optJSONArray("sources"))
        } catch (e: Exception) {
            null
        }
    }

    private fun parseSources(arr: JSONArray?): List<SumberFilemoon>? {
        if (arr == null) return null
        val hasil = ArrayList<SumberFilemoon>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            hasil.add(
                SumberFilemoon(
                    file = o.optString("file").ifBlank { null },
                    url = o.optString("url").ifBlank { null },
                    label = o.optString("label").ifBlank { null }
                )
            )
        }
        return hasil.ifEmpty { null }
    }

    private data class SumberFilemoon(
        val file: String?,
        val url: String?,
        val label: String?
    )

    private fun decrypt(input: JSONObject): String {
        val keyParts = ArrayList<String>()
        val arrKunci = input.optJSONArray("key_parts")
        if (arrKunci != null) {
            for (i in 0 until arrKunci.length()) keyParts.add(arrKunci.optString(i))
        }
        val keyBytes = if (!input.has("version") || input.isNull("version")) {
            keyParts.map { decodeBase64Url(it) }.fold(ByteArray(0)) { acc, bytes -> acc + bytes }
        } else {
            val v = input.optString("version").toIntOrNull() ?: 1
            if (keyParts.size >= v) {
                listOf(keyParts[v - 1], keyParts[keyParts.size - v])
                    .map { decodeBase64Url(it) }
                    .fold(ByteArray(0)) { acc, bytes -> acc + bytes }
            } else {
                keyParts.map { decodeBase64Url(it) }.fold(ByteArray(0)) { acc, bytes -> acc + bytes }
            }
        }
        val ivBytes = decodeBase64Url(input.optString("iv"))
        val payloadBytes = decodeBase64Url(input.optString("payload"))
        if (payloadBytes.size < 16) return ""
        val ciphertext = payloadBytes.copyOfRange(0, payloadBytes.size - 16)
        val tag = payloadBytes.copyOfRange(payloadBytes.size - 16, payloadBytes.size)
        val encrypted = ciphertext + tag
        val secretKey = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, ivBytes))
        return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    private fun decodeBase64Url(input: String): ByteArray {
        val base64 = input.replace('-', '+').replace('_', '/')
        val padding = when (base64.length % 4) {
            2 -> "=="
            3 -> "="
            else -> ""
        }
        return Base64.decode(base64 + padding, Base64.DEFAULT)
    }

    private fun encodeBase64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    // --- Kunci EC + tanda tangan ---

    private fun generateEcKeyPair(): Pair<java.security.PrivateKey, JSONObject> {
        val keyPairGenerator = KeyPairGenerator.getInstance("EC")
        keyPairGenerator.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val keyPair = keyPairGenerator.generateKeyPair()
        val publicKey = keyPair.public as ECPublicKey
        val x = publicKey.w.affineX.toByteArray()
        val y = publicKey.w.affineY.toByteArray()
        val xPadded = if (x.size < 32) ByteArray(32 - x.size) + x else x.copyOfRange(max(0, x.size - 32), x.size)
        val yPadded = if (y.size < 32) ByteArray(32 - y.size) + y else y.copyOfRange(max(0, y.size - 32), y.size)
        val jwk = JSONObject()
            .put("alg", "ES256")
            .put("crv", "P-256")
            .put("ext", true)
            .put("key_ops", JSONArray(listOf("verify")))
            .put("kty", "EC")
            .put("x", encodeBase64Url(xPadded))
            .put("y", encodeBase64Url(yPadded))
        return keyPair.private to jwk
    }

    private fun signNonce(privateKey: java.security.PrivateKey, nonce: String): String {
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(privateKey)
        signature.update(nonce.toByteArray(StandardCharsets.UTF_8))
        return encodeBase64Url(signature.sign())
    }

    private fun generateClientFingerprint(userAgent: String): JSONObject {
        val random = SecureRandom()
        fun randHash(): String {
            val bytes = ByteArray(32)
            random.nextBytes(bytes)
            return encodeBase64Url(bytes)
        }
        return JSONObject()
            .put("user_agent", userAgent)
            .put("pixel_ratio", 1)
            .put("screen_width", 1920)
            .put("screen_height", 1080)
            .put("color_depth", 24)
            .put("languages", JSONArray(listOf("en-US", "en")))
            .put("timezone", "America/New_York")
            .put("hardware_concurrency", 8)
            .put("touch_points", 0)
            .put("webgl_vendor", "Google Inc. (Intel)")
            .put("webgl_renderer", "ANGLE (Intel, Intel(R) UHD Graphics 630, OpenGL 4.5)")
            .put("canvas_hash", randHash())
            .put("audio_hash", randHash())
            .put("webgl_params_hash", randHash())
            .put("fonts_hash", randHash())
            .put("codecs_hash", randHash())
            .put("media_devices", "ai0ao0vi0")
            .put("pointer_type", "fine,hover")
            .put("extra", JSONObject().put("vendor", "").put("appVersion", "5.0 (X11)"))
    }

    // --- Pemecah PoW (hash memory-hard, port dari Python referensi) ---

    private fun solvePow(nonce: String, difficulty: Int, maxIterations: Int = 200000): String {
        val prefix = ("$nonce:").toByteArray(Charsets.ISO_8859_1)
        val bufferSize = 512
        val bufferMask = 511
        val initConst = 2654435761L
        val finalConst = 2246822519L
        val mask32 = 0xFFFFFFFFL

        fun rotl(value: Long, shift: Int): Long = ((value shl shift) or (value ushr (32 - shift))) and mask32

        val buf = LongArray(bufferSize)
        for (counter in 0..maxIterations) {
            val counterBytes = counter.toString().toByteArray(Charsets.ISO_8859_1)
            val input = prefix + counterBytes

            var s0 = 1779033703L
            var s1 = 3144134277L
            var s2 = 1013904242L
            var s3 = 2773480762L

            for (b in input) {
                s0 = (s0 + (b.toInt() and 0xFF)) and mask32
                s0 = rotl(s0, 7)
                s0 = (s0 + s1) and mask32
                s3 = rotl(s3 xor s0, 16)
                s2 = (s2 + s3) and mask32
                s1 = rotl(s1 xor s2, 12)
                s0 = (s0 + s1) and mask32
                s3 = rotl(s3 xor s0, 8)
                s2 = (s2 + s3) and mask32
                s1 = rotl(s1 xor s2, 7)
            }

            repeat(8) {
                s0 = (s0 + s1) and mask32
                s3 = rotl(s3 xor s0, 16)
                s2 = (s2 + s3) and mask32
                s1 = rotl(s1 xor s2, 12)
                s0 = (s0 + s1) and mask32
                s3 = rotl(s3 xor s0, 8)
                s2 = (s2 + s3) and mask32
                s1 = rotl(s1 xor s2, 7)
            }

            for (i in 0 until bufferSize) {
                s0 = (s0 + s1) and mask32
                s3 = rotl(s3 xor s0, 16)
                s2 = (s2 + s3) and mask32
                s1 = rotl(s1 xor s2, 12)
                s0 = (s0 + s1) and mask32
                s3 = rotl(s3 xor s0, 8)
                s2 = (s2 + s3) and mask32
                s1 = rotl(s1 xor s2, 7)
                buf[i] = (s0 xor s2) and mask32
            }

            repeat(2) {
                for (si in 0 until bufferSize) {
                    val a = (buf[si] and bufferMask.toLong()).toInt()
                    var c = (buf[si] + buf[a]) and mask32
                    c = rotl(c, 13)
                    c = (c xor ((buf[(si + 1) and bufferMask] * initConst) and mask32)) and mask32
                    buf[si] = c
                    s0 = (s0 xor c) and mask32
                    s0 = (s0 + s1) and mask32
                    s3 = rotl(s3 xor s0, 16)
                    s2 = (s2 + s3) and mask32
                    s1 = rotl(s1 xor s2, 12)
                    s0 = (s0 + s1) and mask32
                    s3 = rotl(s3 xor s0, 8)
                    s2 = (s2 + s3) and mask32
                    s1 = rotl(s1 xor s2, 7)
                }
            }

            s0 = (s0 + s1) and mask32
            s3 = rotl(s3 xor s0, 16)
            s2 = (s2 + s3) and mask32
            s1 = rotl(s1 xor s2, 12)
            s0 = (s0 + s1) and mask32
            s3 = rotl(s3 xor s0, 8)
            s2 = (s2 + s3) and mask32
            s1 = rotl(s1 xor s2, 7)

            var outVal = s0
            for (ci in 0 until 64) {
                val d = buf[ci]
                outVal = (outVal + d) and mask32
                outVal = rotl(outVal, 5)
                outVal = (outVal xor ((d * finalConst) and mask32)) and mask32
            }
            outVal = (outVal xor s2) and mask32

            val leading = outVal.toInt().countLeadingZeroBits()
            if (leading >= difficulty) {
                return counter.toString()
            }
        }
        throw RuntimeException("PoW solver: no solution found in $maxIterations iterations")
    }
}
