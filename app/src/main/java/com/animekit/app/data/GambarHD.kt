package com.animekit.app.data

/**
 * Cara poster/banner HD satu jalur (pola Kitshu, disesuaikan
 * kuota): varian terbesar yang sah per sumber, alamat bersih
 * tanpa token/kedaluwarsa, gambar besar diperkecil tampil,
 * bukan gambar kecil dibesarkan. Cara lama (varian kecil,
 * alamat bertanda tangan kedaluwarsa, decode di bawah ukuran
 * tampil) dibuang total, tidak dipertahankan sebagai cadangan
 * selain URL katalog asal bila varian terbesar 404.
 *
 * Bukti ukuran 2026-12-26: poster katalog 550x780 sudah
 * melebihi kartu 132dp (~343px di A15) jadi kartu memakai
 * varian itu; original poster lama 569x798 PNG +-1 MB hanya
 * untuk hero/detail layar penuh. Banner original 1920x1200
 * dan fanart original 1920x1080 selalu didahulukan.
 */
object GambarHD {

    /** Versi kunci cache gambar; naik = cache buram lama mati. */
    const val VERSI_CACHE = "hd3"

    // Pola varian dikompilasi sekali: kandidatUkuran dipanggil
    // dari komposisi tiap kartu poster (AK-1230-042543).
    private val polaCoverAniList =
        Regex("/cover/(small|medium|large|extraLarge)/")
    private val polaPosterKitsu =
        Regex("/(tiny|small|medium|large)\\.(jpg|png|webp)$")
    private val polaBannerKitsu =
        Regex("/(small|medium|large)\\.(jpg|png|webp)$")
    private val polaLebarTmdb = Regex("/w\\d+/")

    private val hostBersih = setOf(
        "media.kitsu.app", "s4.anilist.co", "artworks.thetvdb.com",
        "cdn.myanimelist.net",
    )

    /**
     * Alamat bersih tanpa query/fragmen untuk host metadata
     * yang polanya stabil terbukti. Alamat bertanda tangan
     * gudang media dipindah ke host CDN stabil dengan path
     * sama (terbukti 200 tanpa tanda tangan), karena tanda
     * tangannya kedaluwarsa 15 menit dan katalog menyimpannya.
     */
    fun bersihkan(url: String): String {
        val u = url.trim()
        if (u.isBlank()) return ""
        val host = u.substringAfter("://", "").substringBefore("/")
        val path = "/" + u.substringAfter("://", "").substringAfter("/", "")
            .substringBefore("?").substringBefore("#")
        return when {
            host == "kitsu-production-media.s3.us-west-002.backblazeb2.com" ->
                "https://media.kitsu.app$path"
            host in hostBersih -> "https://$host$path"
            else -> u
        }
    }

    /**
     * Kandidat URL dari terbesar ke asal katalog. [penuh]=true
     * untuk hero/detail layar penuh (poster original ikut),
     * false untuk kartu (varian katalog sudah melebihi kartu,
     * original PNG belasan kali byte tidak diambil).
     */
    fun kandidat(url: String, penuh: Boolean): List<String> {
        val bersih = bersihkan(url)
        if (bersih.isBlank()) return emptyList()
        val naik = when {
            // Banner katalog: original lebar asli, bukan large
            // ultra-lebar hasil perbesaran.
            "media.kitsu.app/anime/cover_images/" in bersih &&
                bersih.endsWith("/large.jpg") ->
                bersih.removeSuffix("/large.jpg") + "/original.jpg"
            // Poster hero/detail: original dulu, katalog cadangan.
            penuh && "media.kitsu.app/anime/poster_images/" in bersih &&
                bersih.endsWith("/large.jpg") ->
                bersih.removeSuffix("/large.jpg") + "/original.png"
            // Cover AniList: extraLarge adalah varian terbesar.
            "s4.anilist.co" in bersih && "/cover/" in bersih ->
                bersih.replace("/cover/large/", "/cover/extraLarge/")
                    .replace("/cover/medium/", "/cover/extraLarge/")
                    .replace("/cover/small/", "/cover/extraLarge/")
            else -> bersih
        }
        return listOf(naik, bersih).distinct()
    }

    /**
     * Varian persis kebutuhan tampil: kartu kecil tidak
     * mengunduh original besar, hero/detail tetap terbesar.
     * Hanya pola varian yang terbukti per host yang diubah;
     * host lain apa adanya. Hasil selalu diikuti alamat
     * bersih asal sebagai cadangan 404 oleh pemanggil.
     */
    fun varianPersis(url: String, lebarPx: Int): String {
        val bersih = bersihkan(url)
        if (bersih.isBlank() || lebarPx <= 0) return bersih
        return when {
            // AniList cover: small ~100, medium ~230,
            // large ~460, extraLarge terbesar.
            "s4.anilist.co" in bersih && "/cover/" in bersih -> {
                val ukuran = when {
                    lebarPx <= 120 -> "small"
                    lebarPx <= 280 -> "medium"
                    lebarPx <= 560 -> "large"
                    else -> "extraLarge"
                }
                bersih.replace(
                    polaCoverAniList,
                    "/cover/$ukuran/")
            }
            // Kitsu poster: tiny/small/medium/large/original.
            "media.kitsu.app/anime/poster_images/" in bersih -> {
                val ukuran = when {
                    lebarPx <= 160 -> "small"
                    // medium 390 px: cukup untuk kartu di HP umum.
                    lebarPx <= 400 -> "medium"
                    else -> "large"
                }
                bersih.replace(
                    polaPosterKitsu,
                    "/$ukuran.jpg")
            }
            // Kitsu banner: small/medium/large/original.
            "media.kitsu.app/anime/cover_images/" in bersih -> {
                val ukuran = when {
                    lebarPx <= 480 -> "small"
                    lebarPx <= 960 -> "medium"
                    else -> "large"
                }
                bersih.replace(
                    polaBannerKitsu,
                    "/$ukuran.jpg")
            }
            // Pola lebar TMDB /w185/ /w342/ /w500/ /original/.
            polaLebarTmdb.containsMatchIn(bersih) -> {
                val ukuran = listOf(92, 154, 185, 342, 500, 780)
                    .firstOrNull { it >= lebarPx }
                if (ukuran == null)
                    bersih.replace(polaLebarTmdb, "/original/")
                else bersih.replace(
                    polaLebarTmdb, "/w$ukuran/")
            }
            else -> bersih
        }
    }

    /** Kandidat ukuran persis dulu, lalu kandidat lama
     *  (terbesar/asal) sebagai cadangan berurutan. */
    fun kandidatUkuran(
        url: String, penuh: Boolean, lebarPx: Int,
    ): List<String> {
        val lama = kandidat(url, penuh)
        if (penuh || lebarPx <= 0) return lama
        return (listOf(varianPersis(url, lebarPx)) + lama)
            .filter { it.isNotBlank() }.distinct()
    }

    /**
     * Banner layak header Detail (zona hampir kotak 360 dp):
     * fanart TVDB 1280x720/1920x1080 menang poster 550 px.
     * Banner AniList dan cover Kitsu ultra-lebar (rasio >4)
     * di-crop kotak menyisakan irisan sempit, pasti buram,
     * jadi poster tetap dipakai. Host lain dicoba, ukuran
     * hasil tetap diperiksa rantai cadangan.
     */
    fun bannerLayakHeader(url: String): Boolean {
        val bersih = bersihkan(url)
        if (bersih.isBlank()) return false
        if ("s4.anilist.co" in bersih && "/banner/" in bersih)
            return false
        if ("media.kitsu.app/anime/cover_images/" in bersih)
            return false
        return true
    }

    /** Gambar header Detail: banner layak dulu, poster bila
     *  banner kosong/ultra-lebar. Bukan poster selalu. */
    fun pilihHeader(poster: String, banner: String): String =
        if (bannerLayakHeader(banner)) banner
        else poster.ifBlank { banner }

    /** Hasil termuat di bawah ambang tampil = terlalu kecil,
     *  rantai cadangan wajib lanjut ke kandidat berikut,
     *  bukan diterima hanya karena berhasil dimuat. */
    fun terlaluKecil(lebarGambar: Int, ambangPx: Int): Boolean =
        ambangPx > 0 && lebarGambar in 1 until ambangPx

    /** Kunci cache memuat versi + ukuran decode: bitmap kecil
     *  lama tidak pernah disajikan untuk permintaan besar. */
    fun kunciCache(url: String, gambarVersi: Int,
                   lebarPx: Int, tinggiPx: Int): String =
        "$VERSI_CACHE|$url|gv$gambarVersi|${lebarPx}x$tinggiPx"
}

/**
 * Dekode blurhash placeholder katalog menjadi piksel ARGB
 * kecil (tanpa dependensi baru). Null bila teks bukan
 * blurhash sah; pemanggil jatuh ke placeholder warna.
 * Algoritma blurhash baku: komponen DCT, basis83, sRGB.
 */
object BlurhashKecil {
    private const val BASIS83 =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ" +
            "abcdefghijklmnopqrstuvwxyz#\$%*+,-.:;=?@[]^_{|}~"

    private fun nilai83(teks: String, awal: Int, panjang: Int): Int {
        var hasil = 0
        for (i in awal until awal + panjang) {
            val v = BASIS83.indexOf(teks[i])
            if (v < 0) return -1
            hasil = hasil * 83 + v
        }
        return hasil
    }

    private fun srgbKeLinear(v: Int): Double {
        val x = v / 255.0
        return if (x <= 0.04045) x / 12.92
        else Math.pow((x + 0.055) / 1.055, 2.4)
    }

    private fun linearKeSrgb(v: Double): Int {
        val x = v.coerceIn(0.0, 1.0)
        val y = if (x <= 0.0031308) x * 12.92
        else 1.055 * Math.pow(x, 1 / 2.4) - 0.055
        return (y * 255 + 0.5).toInt().coerceIn(0, 255)
    }

    private fun tandaPangkat(nilai: Double, pangkat: Double): Double =
        if (nilai < 0) -Math.pow(-nilai, pangkat)
        else Math.pow(nilai, pangkat)

    /**
     * Hasil Triple(lebar, tinggi, piksel ARGB) atau null.
     * Ukuran keluar dibatasi kecil: placeholder memang buram.
     */
    fun dekode(
        teks: String, lebar: Int = 24, tinggi: Int = 34,
    ): Triple<Int, Int, IntArray>? {
        val hash = teks.trim()
        if (hash.length < 6 || lebar <= 0 || tinggi <= 0)
            return null
        val ukuran = nilai83(hash, 0, 1)
        if (ukuran < 0) return null
        val komponenY = ukuran / 9 + 1
        val komponenX = ukuran % 9 + 1
        if (hash.length != 4 + 2 * komponenX * komponenY)
            return null
        val maksAC = (nilai83(hash, 1, 1) + 1) / 166.0
        if (maksAC <= 0) return null
        val warna = Array(komponenX * komponenY) {
            DoubleArray(3)
        }
        val dc = nilai83(hash, 2, 4)
        if (dc < 0) return null
        warna[0][0] = srgbKeLinear(dc shr 16)
        warna[0][1] = srgbKeLinear((dc shr 8) and 255)
        warna[0][2] = srgbKeLinear(dc and 255)
        for (i in 1 until komponenX * komponenY) {
            val ac = nilai83(hash, 4 + i * 2, 2)
            if (ac < 0) return null
            val r = ac / (19 * 19)
            val g = (ac / 19) % 19
            val b = ac % 19
            warna[i][0] = tandaPangkat((r - 9) / 9.0, 2.0) * maksAC
            warna[i][1] = tandaPangkat((g - 9) / 9.0, 2.0) * maksAC
            warna[i][2] = tandaPangkat((b - 9) / 9.0, 2.0) * maksAC
        }
        val piksel = IntArray(lebar * tinggi)
        for (y in 0 until tinggi) {
            for (x in 0 until lebar) {
                var r = 0.0; var g = 0.0; var b = 0.0
                for (j in 0 until komponenY) {
                    for (i in 0 until komponenX) {
                        val dasar = Math.cos(
                            Math.PI * x * i / lebar) * Math.cos(
                            Math.PI * y * j / tinggi)
                        val w = warna[j * komponenX + i]
                        r += w[0] * dasar
                        g += w[1] * dasar
                        b += w[2] * dasar
                    }
                }
                piksel[y * lebar + x] = (0xFF shl 24) or
                    (linearKeSrgb(r) shl 16) or
                    (linearKeSrgb(g) shl 8) or linearKeSrgb(b)
            }
        }
        return Triple(lebar, tinggi, piksel)
    }
}
