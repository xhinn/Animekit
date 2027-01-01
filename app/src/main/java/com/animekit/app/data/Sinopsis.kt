package com.animekit.app.data

/** Sinopsis tetap English saja (perintah pengguna
 *  2026-12-24): tanpa mesin/layanan terjemahan,
 *  tanpa penerjemah sistem, tanpa cache terjemahan.
 *  Detail menampilkan sinopsisDasar asli hanya bila
 *  bahasaDasar katalog = "en", apa pun Bahasa Aplikasi.
 *  Judul lama bahasaDasar bukan en / sinopsis kosong:
 *  teks dasar TIDAK ditampilkan (jangan tampilkan sinopsis
 *  Indonesia), UI menampilkan placeholder singkat mengikuti
 *  Bahasa Aplikasi bahwa sinopsis English sedang disiapkan.
 *  Bahasa UI tetap 11 bahasa resource aplikasi.
 *
 *  Temuan HP 2026-12-25: penanda bahasa katalog lama tidak
 *  selalu jujur (teks Indonesia tanpa penanda ditafsirkan
 *  "en", cache HP ikut teracuni label itu), jadi gerbang
 *  ini memeriksa isi teks juga: teks yang jelas Indonesia
 *  tidak pernah tampil walau bahasaDasar = "en", dan
 *  Detail terpisah yang membawa sinopsis English asli
 *  yang dipakai. Daftar kata pengklasifikasi sama persis
 *  dengan server supaya gerbang HP dan server tidak
 *  menyimpang; nama Jepang/Indonesia di teks English
 *  tidak membuang sinopsis English karena penanda
 *  English-nya jauh lebih banyak. */
// Pola dikompilasi sekali seumur proses: membuat Regex di
// jalur komposisi (hero/cuplikan/detail) mengompilasi ulang
// Pattern di main thread dan membuat layar macet
// (AK-1230-042543). Semua pola statis tinggal di sini.
private val polaTagSinopsis = Regex("<[^>]*>")
private val polaWrittenBy = Regex("\\s*\\[Written by [^\\]]*]")
private val polaSourceSinopsis = Regex("\\s*\\((Source|Sumber):[^)]*\\)")
private val polaKataSinopsis = Regex("[a-zà-ÿ']+")
private val polaSpasiSinopsis = Regex("\\s+")

fun bersihkanTeksSinopsis(s: String): String =
    s.replace(polaTagSinopsis, "")
        .replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace(polaWrittenBy, "")
        .replace(polaSourceSinopsis, "")
        .trim()

private val kataIndonesiaKuat = """
adalah adaptasi agar akan akhirnya akun antara atau bagi bagian
bahkan beberapa berdasarkan berkisah bersama biasanya bisa dalam dan
dari delapan dengan di dibundel diposting dirilis disertai
disertakan ditambahkan empat enam hanya harus hingga ingin ini itu
jika juga justru kadang karena ke kecuali kedelapan kedua keempat
keenam kehidupan kelima kemudian kesembilan kesepuluh ketiga ketika
ketujuh khususnya kini lagu lainnya lalu lebih lima masih melakukan
melalui melawan memang membawakan memberikan membuat memiliki
memperingati menampilkan mencari menceritakan mendapatkan menemukan
menggunakan mengikuti mengisahkan menjadi mereka merupakan meski
meskipun misalnya mungkin musik musim namun oleh pada padahal
pembuatan pemutaran perjalanan pernah pertama petualangan resmi saja
saluran sambil sampai sangat sebagai sebagian sebelum sebenarnya
sebuah sedangkan sehingga sejak selain selalu selama sembilan
seorang seperti sepuluh sering serta setelah setiap spesial sudah
supaya tambahan tanpa teater telah tentang tentu terakhir terhadap
termasuk tersebut terutama tidak tiga trilogi tujuh ulang untuk
walau yaitu yakni yang
""".trim().split(polaSpasiSinopsis).toSet()

private val kataIndonesiaLemah = """
anak anime baru besar cerita cinta datang depan desa dunia episode
film gadis hari hati hidup karya kecil kekuatan keluarga kembali
kerajaan kisah kota laki lalu manga masa mimpi muda musuh orang
panjang pemuda pendek perang perempuan pergi remaja sahabat sekolah
seri serial singkat tahun teman tua volume
""".trim().split(polaSpasiSinopsis).toSet()

private val kataEnglishSinopsis = """
about across adaptation after again against along although an and
are as at based be because before behind between beyond boy bundled
but by can city could day each episodes family fifth find first for
fourth friend friends from girl had has have he her here his how
however in included into is it just life man more most movie new not
of on once one only or other over people power school season seasons
second series she since special story than that the their them then
there they third this through to together too two under until upon
very volumes was what when where which while who will with within
without woman world would years young
""".trim().split(polaSpasiSinopsis).toSet()

private class NilaiSinopsis(
    val kuat: Int, val lemah: Int, val english: Int,
    val kata: Int, val nonLatin: Int, val kuatUnik: Int,
)

private fun nilaiBahasaSinopsis(teks: String): NilaiSinopsis {
    val kata = polaKataSinopsis.findAll(teks.lowercase())
        .map { it.value.trim('\'') }.filter { it.isNotEmpty() }
        .toList()
    val nonLatin = teks.count {
        it in '぀'..'ヿ' || it in '㐀'..'鿿' || it in '가'..'힯'
    }
    return NilaiSinopsis(
        kuat = kata.count { it in kataIndonesiaKuat },
        lemah = kata.count { it in kataIndonesiaLemah },
        english = kata.count { it in kataEnglishSinopsis },
        kata = kata.size, nonLatin = nonLatin,
        kuatUnik = kata.filter { it in kataIndonesiaKuat }
            .toSet().size)
}

/** Teks pasti Indonesia, apa pun penanda bahasanya. */
fun teksSinopsisJelasIndonesia(teks: String): Boolean {
    val n = nilaiBahasaSinopsis(teks)
    val id = n.kuat + n.lemah
    // Campuran Indonesia-Inggris: kata fungsi Indonesia
    // banyak+beragam tidak muncul di English asli (sama
    // persis aturan server, terukur katalog v585).
    return (n.kuat >= 4 && n.kuatUnik >= 3) ||
        (n.kuat >= 2 && id > n.english) ||
        (n.kuat >= 1 && n.english == 0 && n.kata >= 3) ||
        (id >= 3 && id > n.english + 1)
}

/** Aksara CJK/kana/hangul yang berarti: bukan English. */
fun teksSinopsisNonLatin(teks: String): Boolean =
    nilaiBahasaSinopsis(teks).nonLatin >= 8

/** Saring pasangan teks+penanda sinopsis dasar dari
 *  katalog/cache/delta/ringkas sebelum disimpan atau
 *  ditampilkan: teks jelas Indonesia dibuang berpenanda
 *  "id", non-Latin "und", penanda bukan "en" teksnya
 *  dibuang (penanda dipertahankan supaya gabungan cache
 *  lama ikut bersih), English asli tetap apa adanya.
 *  Cache lama berisi Indonesia berlabel "en" dengan ini
 *  bersih saat dibaca dan tertulis bersih pada sinkron
 *  berikut, tanpa menghapus data pengguna. */
fun saringSinopsisDasar(teks: String, bahasa: String): Pair<String, String> {
    val bersih = teks.trim()
    if (bersih.isEmpty()) return "" to bahasa
    if (teksSinopsisJelasIndonesia(bersih)) return "" to "id"
    if (teksSinopsisNonLatin(bersih))
        return "" to if (bahasa.isBlank() || bahasa == "en") "und" else bahasa
    if (bahasa != "en") return "" to bahasa
    return teks to "en"
}

/** Sinopsis English asli judul ini, atau null bila katalog
 *  belum membawa dasar English (placeholder UI yang tampil,
 *  bukan teks bahasa lain). Isi teks jelas Indonesia tetap
 *  ditolak walau penandanya "en" (cache lama teracuni). */
fun sinopsisEnglish(judul: Judul): String? =
    if (judul.bahasaDasar == "en")
        bersihkanTeksSinopsis(judul.sinopsisDasar)
            .takeIf {
                it.isNotBlank() &&
                    !teksSinopsisJelasIndonesia(it) &&
                    !teksSinopsisNonLatin(it)
            }
    else null

/** Sinopsis dari Detail terpisah: hanya teks English yang
 *  boleh tampil. Penanda bahasa payload (bila ada) bukan
 *  "en" = tolak; teks jelas Indonesia/non-Latin = tolak
 *  walau tanpa penanda. Null = placeholder Bahasa Aplikasi. */
fun sinopsisDetailEnglish(teks: String, bahasa: String): String? {
    val penanda = bahasa.trim().lowercase()
        .substringBefore('-').substringBefore('_')
    if (penanda.isNotBlank() && penanda != "en") return null
    return bersihkanTeksSinopsis(teks).takeIf {
        it.isNotBlank() &&
            !teksSinopsisJelasIndonesia(it) &&
            !teksSinopsisNonLatin(it)
    }
}

/** Keadaan tampil sinopsis Detail. Teks ada = Siap.
 *  Percobaan ambil belum selesai = Menyiapkan. Percobaan
 *  selesai tetapi kosong/gagal/batas waktu = BelumTersedia,
 *  bukan "Menyiapkan…" selamanya (bug Dandadan 2027-01-01:
 *  sinopsis server kosong sah, UI macet menyiapkan).
 *  Teks yang datang belakangan (prefetch/Detail lambat)
 *  tetap menang atas BelumTersedia karena teks diperiksa
 *  lebih dulu. */
enum class KeadaanSinopsis { Siap, Menyiapkan, BelumTersedia }

fun keadaanSinopsis(teks: String?, percobaanSelesai: Boolean):
    KeadaanSinopsis = when {
        !teks.isNullOrBlank() -> KeadaanSinopsis.Siap
        percobaanSelesai -> KeadaanSinopsis.BelumTersedia
        else -> KeadaanSinopsis.Menyiapkan
    }

/** Urai jawaban batch prefetch sinopsis: hanya status
 *  benar + penanda "en", tiap teks lolos gerbang isi,
 *  ID di luar permintaan dibuang. Hasil: peta ID->teks
 *  dan versi katalog jawaban (0 bila absen). */
fun uraiSinopsisBatch(
    teks: String, diminta: Collection<Int>,
): Pair<Map<Int, String>, Int>? {
    val o = runCatching { org.json.JSONObject(teks) }
        .getOrNull() ?: return null
    if (!o.optBoolean("status")) return null
    val d = o.optJSONObject("data") ?: return null
    if (d.optString("bahasa") != "en") return null
    val sinopsis = d.optJSONObject("sinopsis") ?: return null
    val hasil = HashMap<Int, String>()
    for (id in diminta) {
        sinopsisDetailEnglish(sinopsis.optString(id.toString()), "en")
            ?.let { hasil[id] = it }
    }
    return hasil to d.optInt("versi")
}
