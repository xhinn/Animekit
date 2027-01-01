package com.animekit.app.ui

import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

import com.animekit.app.R
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.platform.LocalContext
import com.animekit.app.data.Judul
import com.animekit.app.data.Katalog
import androidx.compose.runtime.LaunchedEffect

/** Avatar/logo A kuning Animekit. */
@Composable
fun LogoAnimekit(ukuran: Int = 36) {
    Box(Modifier.size(ukuran.dp).clip(CircleShape).background(KremGelap),
        contentAlignment = Alignment.Center) {
        Text("A", color = Putih, fontWeight = FontWeight.ExtraBold,
            fontSize = (ukuran * 0.52).sp)
    }
}

/** Tulisan logo: "anime" putih + "kit" kuning, tanpa titik. Sama dengan ikon aplikasi. */
@Composable
fun TulisanLogo(ukuran: TextUnit, modifier: Modifier = Modifier) {
    Text(buildAnnotatedString {
        append("anime")
        withStyle(SpanStyle(color = Kuning)) { append("kit") }
    }, modifier, color = Putih, fontFamily = FontLogo,
        fontWeight = FontWeight.Bold, fontSize = ukuran,
        letterSpacing = 0.sp)
}

@Composable
fun JudulBagian(teks: String, modifier: Modifier = Modifier) {
    Text(teks, modifier.padding(horizontal = 16.dp),
        style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp,
            lineHeight = 30.sp), color = Putih,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Lencana kuning kecil di pojok poster (EP BARU / BARU / EKSKLUSIF). */
@Composable
fun Lencana(teks: String, modifier: Modifier = Modifier) {
    // Lencana REA: tinggi 20, bantalan mendatar 4, radius 4, huruf 10.
    Box(modifier.height(20.dp).clip(CircleShape).background(Kuning)
        .padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(teks, color = Hitam, fontSize = 10.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
    }
}


private class AngkaPeringkat(val lebar: Dp, val gambar: DrawScope.() -> Unit)

/** Angka peringkat: isi hitam, garis tepi putih. Diukur dari bentuk hurufnya,
 *  jadi dasar angka selalu tepat di dasar poster dan jaraknya seragam. */
@Composable
private fun rememberAngka(nomor: Int, tinggi: Dp): AngkaPeringkat {
    val density = LocalDensity.current
    return remember(nomor, tinggi, density) {
        with(density) {
            val teks = nomor.toString()
            val garis = 2.5.dp.toPx()
            val cat = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                textSize = 100f
                // Dua digit dirapatkan supaya "10" tidak terlalu lebar.
                if (teks.length > 1) { letterSpacing = -0.08f; textScaleX = 0.85f }
            }
            val kotak = Rect()
            cat.getTextBounds("0", 0, 1, kotak)
            cat.textSize = 100f * tinggi.toPx() / kotak.height()
            cat.getTextBounds(teks, 0, teks.length, kotak)
            val lebar = (kotak.width() + garis * 2).toDp()
            AngkaPeringkat(lebar) {
                val x = garis - kotak.left
                val y = size.height - garis - kotak.bottom
                drawIntoCanvas { kanvas ->
                    cat.style = Paint.Style.STROKE
                    cat.strokeWidth = garis * 2
                    cat.strokeJoin = Paint.Join.ROUND
                    cat.color = android.graphics.Color.WHITE
                    kanvas.nativeCanvas.drawText(teks, x, y, cat)
                    cat.style = Paint.Style.FILL
                    cat.color = android.graphics.Color.BLACK
                    kanvas.nativeCanvas.drawText(teks, x, y, cat)
                }
            }
        }
    }
}

/**
 * Ukuran poster bersama seluruh aplikasi, pola REA Laftel.
 * Satu sumber angka supaya rail Beranda, pra-ambil, Cari,
 * dan Pustaka tidak bisa membesar diam-diam sendiri-sendiri
 * (regresi tangkapan pengguna 2027-01-01: Sedang Tren terasa
 * besar). Dikunci UjiGambarHDTest.ukuranPosterBersamaTetap.
 */
object UkuranPoster {
    /** Poster rail Beranda dasar, diskalakan dari layar 360. */
    const val LEBAR_RAIL = 124
    const val TINGGI_RAIL = 176
    const val LEBAR_LAYAR_DASAR = 360
    /** Lanjut Menonton dan kartu mendatar Riwayat. */
    const val LEBAR_LANJUT = 196
    const val TINGGI_LANJUT = 110
    /** Poster episode Detail sejak zip 27. */
    const val LEBAR_EPISODE = 136
    const val TINGGI_EPISODE = 77

    fun lebarRailDp(lebarLayarDp: Int): Float =
        LEBAR_RAIL * lebarLayarDp / LEBAR_LAYAR_DASAR.toFloat()

    fun tinggiRailDp(lebarLayarDp: Int): Float =
        lebarRailDp(lebarLayarDp) * TINGGI_RAIL / LEBAR_RAIL

    fun rasioRail(): Float = LEBAR_RAIL.toFloat() / TINGGI_RAIL
}

@Composable
fun KartuPoster(judul: Judul, peringkat: Int = 0,
                lebar: Int = UkuranPoster.LEBAR_RAIL,
                lencana: String? = null, onKlik: () -> Unit) {
    // Prefetch sinopsis English kartu terlihat (batch maks 20).
    LaunchedEffect(judul.id) {
        com.animekit.app.data.SinopsisPrefetch.antre(judul)
    }
    // Pola REA Laftel: poster rail dasar 124x176 diskalakan dari
    // lebar layar 360 (layar 384 -> 132x188). Grid lebar lain tetap.
    val lebarLayar = LocalConfiguration.current.screenWidthDp
    val lebarSkala = if (lebar == UkuranPoster.LEBAR_RAIL)
        UkuranPoster.lebarRailDp(lebarLayar) else lebar.toFloat()
    val kerapatan = LocalDensity.current.density
    // Decode tepat ukuran kartu dalam piksel layar; cara lama
    // menurunkan decode di bawah ukuran tampil (buram saat
    // jaringan terukur) dibuang total.
    val lebarPx = (lebarSkala * kerapatan).toInt().coerceAtLeast(1)
    val tinggiPx = lebarPx * UkuranPoster.TINGGI_RAIL / UkuranPoster.LEBAR_RAIL
    if (peringkat > 0) {
        // Sedang Tren: angka berdiri sejajar dasar poster,
        // terpisah 6dp dari poster, tidak tumpang tindih.
        val tinggiPoster = (lebarSkala * UkuranPoster.TINGGI_RAIL /
            UkuranPoster.LEBAR_RAIL).dp
        val angka = rememberAngka(peringkat, 52.dp * (lebarSkala / 132f))
        val geser = angka.lebar + 6.dp
        Box(Modifier.clickable { onKlik() }) {
            Canvas(Modifier.size(angka.lebar, tinggiPoster)) {
                angka.gambar(this)
            }
            Column(Modifier.padding(start = geser)
                .width(lebarSkala.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(UkuranPoster.rasioRail())
                    .clip(RoundedCornerShape(12.dp)).background(KremGelap)) {
                    Gambar(judul.poster, judul.judul, Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                        cadangan = judul.posterCadangan.ifBlank { judul.banner },
                        idJudul = judul.id, gambarVersi = judul.gambarVersi,
                        warnaPlaceholder = judul.warna,
                        placeholderBuram = judul.placeholder,
                        lebarPx = lebarPx, tinggiPx = tinggiPx)
                }
                TeksKartu(judul)
            }
        }
        return
    }
    Column(Modifier.width(lebarSkala.dp).clickable { onKlik() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(UkuranPoster.rasioRail())
            .clip(RoundedCornerShape(12.dp)).background(KremGelap)) {
            Gambar(judul.poster, judul.judul, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                cadangan = judul.posterCadangan.ifBlank { judul.banner },
                idJudul = judul.id, gambarVersi = judul.gambarVersi,
                warnaPlaceholder = judul.warna,
                placeholderBuram = judul.placeholder,
                lebarPx = lebarPx, tinggiPx = tinggiPx)
        }
        TeksKartu(judul)
    }
}

/** Ubin episode seragam di seluruh aplikasi, semua judul
 *  dan semua daftar episode: poster seri yang sama.
 *  Bukan thumbnail, bukan ubin nomor, bukan banner. */
@Composable
fun UbinEpisode(judul: Judul, episode: Int,
                modifier: Modifier = Modifier,
                ukuranNomor: Int = 22) {
    Box(modifier.background(KremGelap)) {
        Gambar(judul.gambarUbinEpisode(), judul.judul,
            Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            cadangan = judul.posterCadangan.ifBlank { judul.banner },
            idJudul = judul.id, gambarVersi = judul.gambarVersi,
            warnaPlaceholder = judul.warna,
            placeholderBuram = judul.placeholder,
            // Ubin 136 dp: poster di bawah lebar tampil
            // (mis. 225 px) lanjut ke cadangan, bukan buram.
            minLebarPx = (UkuranPoster.LEBAR_EPISODE *
                LocalDensity.current.density).toInt(),
            tahanGambar = true)
    }
}

/** Teks di bawah poster, sama di seluruh aplikasi: judul saja maks 1 baris (tahun/format hanya di halaman Detail). */
@Composable
fun TeksKartu(j: Judul) {
    Spacer(Modifier.height(4.dp))
    Text(j.judul, color = Putih, fontSize = 14.sp, lineHeight = 21.sp,
        fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Ruang kosong bawah daftar. Scaffold sudah memberi inset menu bawah + navigasi sistem. */
@Composable
fun ruangBawah(): Dp = 24.dp

/** Gambar dengan crossfade, placeholder, dan latar saat gagal dimuat.
 *  Rantai cadangan berurutan: URL utama -> [cadangan] katalog ->
 *  kandidat berikutnya endpoint Go /gambar/{idJudul} (poster/
 *  banner cadangan lalu poster/banner endpoint, urutan sesuai
 *  [jenisBanner]) -> placeholder warna katalog. Endpoint hanya
 *  dipanggil sesudah dua URL katalog gagal, gagalnya diam-diam.
 *  Kunci cache Coil memuat [gambarVersi] supaya gambar yang
 *  diganti server tidak tertahan cache disk 256 MB lama. */
@Composable
fun Gambar(url: String, deskripsi: String?, modifier: Modifier = Modifier,
           contentScale: ContentScale = ContentScale.Fit,
           cadangan: String = "",
           onUkuran: ((Int, Int) -> Unit)? = null,
           idJudul: Int = 0,
           gambarVersi: Int = 0,
           warnaPlaceholder: String = "",
           // Blurhash placeholder katalog; kosong/rusak =
           // placeholder warna di bawah yang tampil.
           placeholderBuram: String = "",
           jenisBanner: Boolean = false,
           // Ukuran decode tepat kartu bila pemanggil tahu
           // ukurannya; 0 = Coil mengikuti ukuran layout.
           lebarPx: Int = 0, tinggiPx: Int = 0,
           // Ambang lebar hasil termuat; di bawahnya rantai
           // lanjut ke kandidat berikut (bukan hanya gagal).
           minLebarPx: Int = 0,
           // Ingat gambar yang sudah tampil: halaman yang disusun
           // ulang (kembali dari Pemutar) langsung menggambarnya.
           tahanGambar: Boolean = false) {
    val ctx = LocalContext.current
    // Varian terbesar dulu + alamat bersih (GambarHD); URL
    // katalog asal hanya cadangan bila varian terbesar 404.
    val rantaiKatalog = remember(url, cadangan, jenisBanner, lebarPx) {
        // Varian persis ukuran tampil dulu (kartu tidak
        // mengunduh original), kandidat lama cadangan 404.
        (com.animekit.app.data.GambarHD.kandidatUkuran(
            url, jenisBanner, lebarPx) +
            com.animekit.app.data.GambarHD.kandidatUkuran(
                cadangan, jenisBanner, lebarPx))
            .distinct()
    }
    val kunciTahan = "$idJudul|$gambarVersi|${rantaiKatalog.joinToString()}"
    val tertahan = remember(kunciTahan) {
        if (tahanGambar) gambarTertahan.get(kunciTahan) else null }
    // Tahap dikunci rantai alamat bersih, bukan URL mentah:
    // data segar isi sama (query/tanda tangan berubah) tidak
    // mengulang tahap dan tidak mengganti gambar yang tampil.
    var tahap by remember(rantaiKatalog, idJudul) { mutableStateOf(0) }
    var kandidatGo by remember(rantaiKatalog, idJudul) {
        mutableStateOf<List<String>>(emptyList()) }
    var goDiminta by remember(rantaiKatalog, idJudul) { mutableStateOf(false) }
    // Alamat yang terbukti berhasil dicoba paling dulu, supaya
    // kandidat yang 404 tidak diulang setiap kembali.
    val rantai = (listOfNotNull(tertahan?.url) + rantaiKatalog +
        kandidatGo).distinct()
    // URL utama kosong: langsung minta kandidat Go.
    LaunchedEffect(rantaiKatalog, idJudul, tahap) {
        if (idJudul > 0 && !goDiminta && tahap >= rantaiKatalog.size) {
            goDiminta = true
            val g = Katalog.gambarCadangan(idJudul)
            if (g != null) {
                kandidatGo = (if (jenisBanner)
                    listOf(g.bannerCadangan, g.posterCadangan, g.banner, g.poster)
                else
                    listOf(g.posterCadangan, g.bannerCadangan, g.poster, g.banner))
                    .filter { it.isNotBlank() }
            }
        }
    }
    // Semua alamat gagal (mis. internet putus): coba ulang dari awal
    // sesudah 5, 15, lalu 30 detik, kemudian berhenti (hemat kuota).
    var percobaan by remember(rantaiKatalog, idJudul) { mutableStateOf(0) }
    var habis by remember(rantaiKatalog, idJudul) { mutableStateOf(false) }
    LaunchedEffect(habis) {
        if (!habis || percobaan >= 3) return@LaunchedEffect
        kotlinx.coroutines.delay(longArrayOf(5_000, 15_000, 30_000)[percobaan])
        percobaan++
        tahap = 0
        goDiminta = false
        habis = false
    }
    val aktif = rantai.getOrNull(tahap) ?: rantai.lastOrNull() ?: ""
    val permintaan = remember(aktif, gambarVersi, lebarPx, tinggiPx) {
        val kunci = com.animekit.app.data.GambarHD.kunciCache(
            aktif, gambarVersi, lebarPx, tinggiPx)
        val pembangun = ImageRequest.Builder(ctx).data(aktif.ifBlank { null })
            .diskCacheKey(kunci).memoryCacheKey(kunci)
            .crossfade(if (tertahan != null) 0 else 300)
        if (lebarPx > 0 && tinggiPx > 0) pembangun.size(lebarPx, tinggiPx)
        pembangun.build()
    }
    val warnaDasar = remember(warnaPlaceholder) {
        if (warnaPlaceholder.isBlank()) KremGelap
        else runCatching {
            Color(android.graphics.Color.parseColor(warnaPlaceholder))
        }.getOrDefault(KremGelap)
    }
    // Placeholder buram katalog (blurhash) di atas warna:
    // kartu tidak berkedip kosong selagi poster tiba.
    val buram = remember(placeholderBuram) {
        com.animekit.app.data.BlurhashKecil.dekode(placeholderBuram)
            ?.let { (lebar, tinggi, piksel) ->
                runCatching {
                    androidx.compose.ui.graphics.painter.BitmapPainter(
                        android.graphics.Bitmap.createBitmap(
                            piksel, lebar, tinggi,
                            android.graphics.Bitmap.Config.ARGB_8888)
                            .asImageBitmap())
                }.getOrNull()
            }
    }
    val lama = remember(tertahan) { tertahan?.gambar?.asPainter(ctx) }
    val dasar = lama ?: buram ?: ColorPainter(warnaDasar)
    // key: percobaan baru memuat ulang walau alamatnya sama.
    androidx.compose.runtime.key(percobaan) {
    AsyncImage(permintaan, deskripsi, modifier, placeholder = dasar, error = dasar,
        fallback = dasar, contentScale = contentScale,
        onSuccess = { hasil ->
            habis = false
            val gambar = hasil.result.image
            if (gambar.width > 0 && gambar.height > 0)
                onUkuran?.invoke(gambar.width, gambar.height)
            // Berhasil dimuat tetapi terlalu kecil untuk ukuran
            // tampil: lanjut kandidat berikut/cadangan server.
            // Kandidat terakhir tetap diterima apa adanya.
            val ambang = maxOf(minLebarPx, lebarPx)
            if (com.animekit.app.data.GambarHD.terlaluKecil(
                    gambar.width, ambang) &&
                (tahap < rantai.size - 1 ||
                    (idJudul > 0 && !goDiminta))) {
                if (tahap < rantai.size - 1) tahap++
                else tahap = rantai.size
            } else if (tahanGambar) gambarTertahan.put(
                kunciTahan, GambarTertahan(aktif, gambar))
        },
        onError = {
            // Maju satu tahap rantai; tahap terakhir gagal =
            // placeholder warna katalog tetap tampil.
            if (tahap < rantai.size - 1) tahap++
            else {
                if (idJudul > 0 && !goDiminta) tahap = rantai.size
                if (rantai.isNotEmpty()) habis = true
            }
        })
    }
}

private class GambarTertahan(val url: String, val gambar: coil3.Image)

/** Paling banyak 32 MB gambar Detail; yang lama terbuang sendiri. */
private val gambarTertahan = object :
    android.util.LruCache<String, GambarTertahan>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: GambarTertahan) =
        value.gambar.size.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
}

val POLA_MUSIM = listOf(
    Regex("""(?i)season\s*(\d+)"""),
    Regex("""(?i)(\d+)(?:st|nd|rd|th)\s+season"""),
)

/** "Musim N Episode M" bila musim terbaca dari judul; selain itu "Episode M". */
fun labelEpisode(ctx: android.content.Context, judul: String, ep: Int): String {
    val musim = POLA_MUSIM.firstNotNullOfOrNull { it.find(judul)?.groupValues?.get(1) }
        ?.toIntOrNull()
    return if (musim != null) ctx.getString(R.string.musim_episode, musim, ep)
    else ctx.getString(R.string.episode_nomor, ep)
}


/**
 * Chip seragam seluruh aplikasi: teks SELALU putih di atas latar abu gelap.
 * Aktif = latar sedikit lebih terang + garis putih tipis + teks tebal
 * (kuning hanya aksen kecil di tempat lain). [bintang] menambah ikon skor.
 */
val LatarChip = Color(0xFF1F1F1F)
val LatarChipAktif = Color(0xFF505050)

@Composable
fun ChipApp(teks: String, modifier: Modifier = Modifier, aktif: Boolean = false,
            ukuran: Int = 13, sudut: Int = 50, padH: Int = 10, padV: Int = 5,
            bintang: Boolean = false, onKlik: (() -> Unit)? = null) {
    Row(modifier.clip(RoundedCornerShape(sudut.dp))
        .background(if (aktif) LatarChipAktif else LatarChip)
        .border(1.dp, if (aktif) Putih else Color.Transparent,
            RoundedCornerShape(sudut.dp))
        .then(if (onKlik != null) Modifier.clickable { onKlik() } else Modifier)
        .padding(horizontal = padH.dp, vertical = padV.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (bintang) {
            Icon(Icons.Filled.Star, null, tint = Kuning,
                modifier = Modifier.size((ukuran + 1).dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(teks, color = Putih, fontSize = ukuran.sp, maxLines = 1,
            fontWeight = if (aktif || bintang) FontWeight.SemiBold else FontWeight.Medium)
    }
}


/** Lembar bawah pilihan (Urutan, musim): meluncur dari bawah,
 *  pilihan aktif diberi centang di kanan, tanpa garis dan Batal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LembarPilihan(pilihan: List<String>, terpilih: String,
                  onPilih: (String) -> Unit, onTutup: () -> Unit,
                  keterangan: Map<String, String> = emptyMap()) {
    val lembar = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lingkup = rememberCoroutineScope()
    // Tutup dengan animasi turun dulu, baru lepas dari komposisi.
    val tutup: (String) -> Unit = { p ->
        lingkup.launch { lembar.hide() }.invokeOnCompletion {
            if (!lembar.isVisible) { onTutup(); onPilih(p) }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onTutup,
        sheetState = lembar,
        shape = androidx.compose.ui.graphics.RectangleShape,
        containerColor = Hitam,
        contentColor = Tinta,
        // Latar tidak diredupkan, cukup garis batas di atas.
        scrimColor = Color.Transparent,
        dragHandle = null) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF333333)))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 16.dp)) {
            pilihan.forEach { p ->
                val on = p == terpilih
                BarisLembar(p, if (on) Icons.Rounded.Check else null,
                    Modifier.selectable(selected = on, role = Role.RadioButton) {
                        tutup(p)
                    }, keterangan[p].orEmpty())
            }
        }
    }
}

/** Satu baris lembar: ruang ikon 24 dp tetap supaya teks sejajar. */
@Composable
private fun BarisLembar(teks: String, ikon: ImageVector?, modifier: Modifier,
                        keterangan: String = "") {
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp)
        .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // Teks di kiri, centang di kanan: semua baris sejajar.
        Column(Modifier.weight(1f)) {
            Text(teks, color = Tinta, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (keterangan.isNotEmpty()) Text(keterangan,
                color = Color(0xFFABABAB), fontSize = 11.sp)
        }
        Box(Modifier.padding(start = 12.dp).size(20.dp)) {
            if (ikon != null) Icon(ikon, null, tint = Tinta,
                modifier = Modifier.fillMaxSize())
        }
    }
}



/** Sakelar seragam: pil bergaris, bulatan berisi centang (aktif) atau silang (mati). */
@Composable
fun SaklarApp(nilai: Boolean, onUbah: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val geser by animateDpAsState(if (nilai) 19.dp else 3.dp, label = "saklar")
    Box(modifier.toggleable(value = nilai, role = Role.Switch, onValueChange = onUbah)
        .size(38.dp, 22.dp)
        .border(2.dp, if (nilai) Putih else TintaLembut, CircleShape)) {
        Box(Modifier.align(Alignment.CenterStart).offset(x = geser).size(16.dp)
            .clip(CircleShape).background(Putih),
            contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(
                if (nilai) Icons.Rounded.Check else Icons.Rounded.Close, null,
                tint = Hitam, modifier = Modifier.size(12.dp))
        }
    }
}

/** Ikon unduh tunggal aplikasi: panah dengan wadah, bergaris, ujung bulat. */
val IkonUnduh: ImageVector by lazy {
    ImageVector.Builder("ikon-unduh", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2M7 11l5 5l5-5M12 4v12"
            ).toNodes(),
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round)
    }.build()
}
