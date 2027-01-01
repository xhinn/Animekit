package com.animekit.app.ui

import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.shape.CircleShape
import com.animekit.app.R
import androidx.compose.ui.res.stringResource

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Notifications
import androidx.core.content.ContextCompat
import com.animekit.app.CekEpisode
import com.animekit.app.data.InfoTayang
import com.animekit.app.data.formatWaktuBerikut
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.animekit.app.data.DebugWaktu // DEBUG-WAKTU
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.animekit.app.data.judulDasar
import com.animekit.app.data.Judul
import com.animekit.app.data.Simpanan
import com.animekit.app.data.Sumber
import com.animekit.app.data.labelGenre
import com.animekit.app.data.labelFormat
import com.animekit.app.data.labelStatus

private const val PER_RENTANG = 30

@Composable
fun LayarDetail(judul: Judul, onKembali: () -> Unit, onPutar: (Int) -> Unit,
                semua: List<Judul> = emptyList(), onPindah: (Judul) -> Unit = {}) {
    val ctx = LocalContext.current
    // Info tayang + sinopsis Detail segar satu permintaan:
    // status/jumlah tersedia/episode berikutnya dari server
    // menimpa katalog bila terbukti, katalog tampil duluan
    // tanpa menunggu jaringan.
    var infoTayang by remember(judul.id) {
        mutableStateOf<InfoTayang?>(
            com.animekit.app.data.Katalog.detailMemori(judul.id)
                ?.infoTayang) }
    var sinopsisDetail by remember(judul.id) {
        mutableStateOf(
            com.animekit.app.data.SinopsisPrefetch.cache(judul.id)
                ?: com.animekit.app.data.Katalog.detailMemori(judul.id)
                    ?.sinopsis
                // Shard katalog di HP: tanpa jaringan.
                ?: com.animekit.app.data.Statis.detailLokal(judul.id)
                    ?.sinopsis) }
    // Percobaan ambil sinopsis selesai (kosong sah, gagal,
    // atau batas tunggu lewat): placeholder "belum tersedia"
    // menggantikan "Menyiapkan…", tidak macet selamanya.
    var sinopsisSelesai by remember(judul.id) {
        mutableStateOf(false) }
    LaunchedEffect(judul.id) {
        com.animekit.app.data.SinopsisPrefetch.antre(judul)
        fun terapkan(d: com.animekit.app.data.Katalog.DetailJudul) {
            infoTayang = d.infoTayang
            // Detail segar episode/status selalu dipakai;
            // sinopsis hanya menimpa bila terbukti ada.
            if (d.sinopsis != null) {
                sinopsisDetail = d.sinopsis
                com.animekit.app.data.SinopsisPrefetch
                    .catat(judul.id, d.sinopsis)
            }
        }
        // Cache HP tampil seketika, lalu disegarkan.
        com.animekit.app.data.Katalog.detailCache(judul.id)
            ?.let { terapkan(it) }
        // Batas tunggu sinopsis 12 detik: failover 5 server
        // bisa 8 detik per server, tulisan menyiapkan tidak
        // boleh menggantung selama itu. Permintaan Detail
        // tetap jalan di belakang untuk info tayang dan teks
        // belakangan tetap menggantikan placeholder.
        val tugasDetail = async {
            com.animekit.app.data.Katalog.detailJudul(judul.id) }
        val tepatWaktu = withTimeoutOrNull(12_000L) {
            tugasDetail.await() }
        if (tepatWaktu != null) {
            terapkan(tepatWaktu)
        } else if (!tugasDetail.isCompleted) {
            sinopsisSelesai = true
            tugasDetail.await()?.let { terapkan(it) }
        }
        // Selesai kosong/gagal pun ditandai: placeholder
        // bersih, bukan menyiapkan tanpa batas.
        sinopsisSelesai = true
    }
    // Thumbnail cuplikan per episode diambil malas per
    // judul (satu permintaan); sebelum/saat gagal, poster
    // seri seragam + teks Episode nomor. Judul episode
    // tidak ditampilkan (keputusan pengguna 2026-12-31).
    var thumbnailEp by remember(judul.id) {
        mutableStateOf<Map<Int, String>>(emptyMap()) }
    // Jumlah ditonton per episode dari server utama;
    // gagal tanpa simpanan = ikon mata tidak tampil, bukan angka
    // karangan.
    // null = belum ada jawaban server; peta kosong = sah,
    // semua episode 0. Simpanan HP tampil seketika.
    var ditontonEp by remember(judul.id) {
        mutableStateOf(com.animekit.app.data.Ditonton
            .tersimpan(ctx, judul.id)) }
    // Katalog ringan (ringkas=2) tidak membawa durasi:
    // diisi dari AniList bila katalog kosong.
    var durasiAniList by remember(judul.id) {
        mutableStateOf(com.animekit.app.data.Ditonton
            .durasiTersimpan(ctx, judul.id)) }
    LaunchedEffect(judul.id) {
        // Berjalan sendiri: ikon mata tidak menunggu AniList.
        launch {
            com.animekit.app.data.Ditonton.ambil(ctx, judul.id)
                ?.let { ditontonEp = it }
        }
        val info = com.animekit.app.data.AniList
            .infoEpisode(judul.id)
        if (judul.gambarEpisode.isEmpty())
            thumbnailEp = info.gambar
        // Gagal (0) tidak menghapus durasi tersimpan.
        if (info.durasiDetik > 0) {
            durasiAniList = info.durasiDetik
            com.animekit.app.data.Ditonton
                .simpanDurasi(ctx, judul.id, info.durasiDetik)
        }
    }
    val judulEfektif = remember(judul, infoTayang, thumbnailEp,
        durasiAniList) {
        val dasar = infoTayang?.let {
            judul.terapkanInfoTayang(it) } ?: judul
        val bergambar = if (thumbnailEp.isEmpty() ||
            dasar.gambarEpisode.isNotEmpty()) dasar
        else dasar.copy(gambarEpisode = thumbnailEp)
        if (bergambar.durasiDetik > 0) bergambar
        else bergambar.copy(durasiDetik = durasiAniList) }
    // Pra-ambil calon + segmen pertama selagi penonton membaca
    // detail, hanya bila ada episode terbukti bisa ditonton.
    LaunchedEffect(judul.id, judul.bisaDitonton) {
        if (!judul.bisaDitonton) return@LaunchedEffect
        val ep = com.animekit.app.data.targetLanjut(
            judul, Simpanan.progresJudul(ctx, judul.id))
            ?.episode ?: judul.episodeLayak(
                Simpanan.progresJudul(ctx, judul.id)?.episode
                    ?: judul.episodePertama)
        Sumber.praAmbil(judul.id, ep, judul.cadanganId, judul.cadanganRute,
            bersihTambahan = judul.bersihTambahan,
            tolakPenyedia = judul.tolakPenyedia,
            cadanganEpisode = judul.cadanganEpisode,
            judulTeks = judul.judul, donghua = "donghua" in judul.baris,
            ctx = ctx, segmenPertama = true)
        // Mirror episode berikut disiapkan metadata-nya saja
        // (calon+playlist+sub, tanpa unduh episode penuh) selagi
        // penonton di Detail, berurutan sesudah episode aktif
        // supaya tidak berebut kuota/bandwidth.
        // Jaringan hemat/seluler lemah: episode berikut tidak
        // disiapkan di muka; episode aktif di atas tetap.
        if (com.animekit.app.data.HematData.kebijakan(ctx)
                .praEpisodeBerikut)
        judul.episodeSesudah(ep)?.let { berikut ->
            Sumber.praAmbil(judul.id, berikut, judul.cadanganId,
                judul.cadanganRute,
                bersihTambahan = judul.bersihTambahan,
                tolakPenyedia = judul.tolakPenyedia,
                cadanganEpisode = judul.cadanganEpisode,
                judulTeks = judul.judul,
                donghua = "donghua" in judul.baris, ctx = ctx)
        }
    }
    // Header Detail: alamat gambar diputuskan sekali sebelum
    // muat (poster original katalog, banner hanya bila poster
    // kosong). Jalur lama menampilkan banner katalog, lalu
    // menggantinya banner HD async, lalu poster sesudah rasio
    // terbaca: berkedip/berganti sesudah tampil.
    var favorit by remember(judul.id) {
        mutableStateOf(judul.id in Simpanan.favorit(ctx)) }
    var pengingat by remember(judul.id) {
        mutableStateOf(judul.id in Simpanan.pengingat(ctx)) }
    val izinNotifikasi = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) {
        // Pengingat sudah tersimpan apa pun jawabannya;
        // notifikasi terkirim sesudah izin diberikan.
    }
    fun ubahPengingatDetail() {
        if (pengingat) {
            pengingat = Simpanan.ubahPengingat(ctx, judul.id, false)
            return
        }
        pengingat = Simpanan.ubahPengingat(ctx, judul.id, true)
        favorit = true
        // Mekanisme existing: Daftar Saya + cek episode
        // berkala 6 jam yang sama dengan pengaturan
        // notifikasi; memasang pengingat adalah izin
        // menyalakannya untuk judul ini.
        CekEpisode.atur(ctx, true)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) {
            izinNotifikasi.launch(
                Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var nilai by remember { mutableIntStateOf(Simpanan.nilai(ctx, judul.id)) }
    var unduhEpisode by remember { mutableStateOf<List<Int>?>(null) }
    var pesanUnduh by remember { mutableStateOf("") }
    var lembarNilai by remember { mutableStateOf(false) }
    val progres = remember(Simpanan.versiProgres) {
        Simpanan.progresJudul(ctx, judul.id) }
    val targetDetail = com.animekit.app.data
        .targetLanjut(judul, progres)
    val epAktif = targetDetail?.episode
        ?: judul.episodeLayak(progres?.episode
            ?: judul.episodePertama)
    val ctxUnduh = androidx.compose.ui.platform.LocalContext.current
    unduhEpisode?.let { daftarEp ->
        DialogUnduhEpisode(judul, daftarEp,
            onTutup = { unduhEpisode = null },
            onSelesai = { pesan ->
                unduhEpisode = null
                android.widget.Toast.makeText(ctxUnduh, pesan,
                    android.widget.Toast.LENGTH_LONG).show()
            })
    }
    if (pesanUnduh.isNotEmpty()) LembarDialog(
        onDismissRequest = { pesanUnduh = "" },
        title = { Text(stringResource(R.string.unduhan)) },
        text = { Text(pesanUnduh) },
        confirmButton = { TextButton({ pesanUnduh = "" }) { Text(stringResource(R.string.tutup)) } })
    if (lembarNilai) LembarDialog(
        onDismissRequest = { lembarNilai = false },
        title = { Text(stringResource(R.string.nilai)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { b ->
                    Icon(if (b <= nilai) Icons.Filled.Star
                        else Icons.Outlined.StarBorder,
                        stringResource(R.string.nilai_nomor, b), tint = if (b <= nilai) Kuning else Putih,
                        modifier = Modifier.size(32.dp).clickable {
                            nilai = if (nilai == b) 0 else b
                            Simpanan.ubahNilai(ctx, judul.id, nilai)
                            lembarNilai = false
                        })
                }
            }
        },
        confirmButton = { TextButton({ lembarNilai = false }) { Text(stringResource(R.string.tutup)) } })

    Box(Modifier.fillMaxSize().background(Hitam)) {
        val gulirDetail = rememberScrollState()
        // Banner tetap 360; gradasi bawah 171, gradasi atas 71 opacity 0,5.
        Column(Modifier.fillMaxSize().verticalScroll(gulirDetail)) {
            Box(Modifier.fillMaxWidth().height(360.dp).background(KremGelap)) {
                Gambar(urlDetailStabil(judul),
                    judul.judul, Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    cadangan = judul.posterCadangan.ifBlank {
                        judul.bannerCadangan.ifBlank { judul.banner } },
                    idJudul = judul.id, gambarVersi = judul.gambarVersi,
                    warnaPlaceholder = judul.warna, jenisBanner = false,
                    tahanGambar = true)
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(71.dp)
                    .background(Brush.verticalGradient(
                        0f to Color(0x80000000), 1f to Color.Transparent)))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(171.dp)
                    .background(Brush.verticalGradient(
                        0f to Color.Transparent, 1f to Hitam)))
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                // Lencana REA di atas judul: tinggi 16 radius 4 jarak 4.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 8.dp)) {
                    if (judul.skor > 0) LencanaDetail("★ %.1f".format(judul.skor))
                    if (judul.tahun > 0) LencanaDetail(judul.tahun.toString())
                    if (judul.format.isNotBlank())
                        LencanaDetail(labelFormat(ctx, judul.format))
                    // Urutan chip: nilai, tahun, tipe, status.
                    // Status tidak terbukti = tanpa chip.
                    val labelSt = labelStatus(ctx, judulEfektif.status)
                    if (labelSt.isNotBlank()) LencanaDetail(labelSt)
                }
                Text(judul.judul, color = Putih, fontWeight = FontWeight.Bold,
                    fontSize = 24.sp, lineHeight = 30.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp))
                // Sedang tayang: episode berikutnya + tanggal
                // terbukti, zona perangkat, bahasa aplikasi.
                judulEfektif.episodeBerikutnya(
                    System.currentTimeMillis())?.let { (nomor, pada) ->
                    Text(stringResource(
                        R.string.episode_berikutnya_tanggal, nomor,
                        formatWaktuBerikut(pada,
                            Simpanan.localeAplikasi(ctx),
                            java.util.TimeZone.getDefault())),
                        color = Color(0xFFABABAB), fontSize = 13.sp,
                        lineHeight = 19.5.sp)
                }
                Spacer(Modifier.height(12.dp))
                // Sudah bisa ditonton (sedang tayang maupun
                // tamat): Tonton Sekarang/Lanjut aktif. Belum
                // tayang/tidak ada episode terbukti: Ingatkan
                // Saya, bukan tombol putar palsu.
                if (judulEfektif.bisaDitonton) Row(
                    Modifier.fillMaxWidth().height(44.dp)
                    .clip(CircleShape).background(Putih)
                    .clickable { DebugWaktu.ketuk(); onPutar(epAktif) }, // DEBUG-WAKTU
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Hitam,
                        modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (targetDetail != null && progres != null)
                        androidx.compose.ui.res.stringResource(R.string.lanjut_episode, epAktif)
                    else androidx.compose.ui.res.stringResource(R.string.tonton_sekarang),
                        color = Hitam, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                } else Row(
                    Modifier.fillMaxWidth().height(44.dp)
                    .clip(CircleShape).background(Putih)
                    .clickable { ubahPengingatDetail() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (pengingat) Icons.Filled.Check
                        else Icons.Filled.Notifications,
                        null, tint = Hitam,
                        modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (pengingat)
                        R.string.pengingat_aktif
                        else R.string.ingatkan_saya),
                        color = Hitam, fontWeight = FontWeight.Bold,
                        fontSize = 14.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    AksiDetail(if (favorit) Icons.Filled.Check else Icons.Filled.Add,
                        androidx.compose.ui.res.stringResource(R.string.daftar_saya)) { favorit = Simpanan.ubahFavorit(ctx, judul.id) }
                    AksiDetail(if (nilai > 0) Icons.Filled.Star
                        else Icons.Outlined.StarBorder, androidx.compose.ui.res.stringResource(R.string.nilai)) { lembarNilai = true }
                    AksiDetail(Icons.Filled.Share, androidx.compose.ui.res.stringResource(R.string.bagikan)) {
                        val kirim = android.content.Intent(
                            android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT,
                                ctx.getString(R.string.bagikan_di_animekit, judul.judul))
                        }
                        ctx.startActivity(android.content.Intent.createChooser(
                            kirim, ctx.getString(R.string.bagikan)))
                    }
                }
                // Sinopsis tetap English saja (perintah
                // pengguna 2026-12-24): tanpa mesin terjemahan, tanpa
                // layanan/penerjemah sistem, tanpa cache.
                // Dasar English asli tampil apa pun Bahasa
                // Aplikasi; dasar bukan English/kosong =
                // placeholder mengikuti Bahasa Aplikasi,
                // teks Indonesia tidak ditampilkan.
                val sinopsisKatalog = remember(judul.id,
                    judul.sinopsisDasar, judul.bahasaDasar) {
                    com.animekit.app.data.sinopsisEnglish(judul) }
                // Sinopsis Detail diambil bersama info tayang
                // di atas (satu permintaan, cache terbatas).
                // Prefetch yang selesai sesudah Detail terbuka
                // langsung tampil, tanpa menunggu permintaan Detail.
                val sinopsis = sinopsisKatalog ?: sinopsisDetail
                    ?: com.animekit.app.data.SinopsisPrefetch.siap[judul.id]
                Spacer(Modifier.height(8.dp))
                // Tinggi 3 baris selalu disediakan: sinopsis yang
                // datang belakangan atau pendek tidak menggeser
                // daftar episode.
                Column(Modifier.padding(bottom = 13.dp).heightIn(min = with(
                    androidx.compose.ui.platform.LocalDensity
                        .current) { 54.sp.toDp() })) {
                    if (sinopsis != null) {
                        var buka by remember(sinopsis) {
                            mutableStateOf(false) }
                        // Diukur di frame yang sama: "Selengkapnya"
                        // tidak muncul belakangan lalu mendorong
                        // daftar episode.
                        val pengukur = androidx.compose.ui.text
                            .rememberTextMeasurer()
                        val gaya = androidx.compose.material3
                            .LocalTextStyle.current.merge(
                                androidx.compose.ui.text.TextStyle(
                                    fontSize = 12.sp, lineHeight = 18.sp))
                        androidx.compose.foundation.layout
                            .BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val lebar = constraints.maxWidth
                            val terpotong = remember(sinopsis, lebar, gaya) {
                                pengukur.measure(sinopsis, gaya,
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 2,
                                    constraints = androidx.compose.ui.unit
                                        .Constraints(maxWidth = lebar))
                                    .hasVisualOverflow
                            }
                            Column(Modifier.animateContentSize(tween(250))
                                .clickable { buka = !buka }) {
                                Text(sinopsis,
                                    color = Color(0xFFE2E2E2),
                                    fontSize = 12.sp, lineHeight = 18.sp,
                                    maxLines = if (buka) Int.MAX_VALUE
                                        else 2,
                                    overflow = TextOverflow.Ellipsis)
                                if (terpotong) Text(
                                    stringResource(
                                        if (buka) R.string.sembunyikan
                                        else R.string.selengkapnya),
                                    color = Putih,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp, lineHeight = 18.sp)
                            }
                        }
                    } else Text(
                        stringResource(
                            if (com.animekit.app.data.keadaanSinopsis(
                                    sinopsis, sinopsisSelesai) ==
                                com.animekit.app.data
                                    .KeadaanSinopsis.BelumTersedia)
                                R.string.sinopsis_belum_tersedia
                            else R.string.sinopsis_menyiapkan),
                        color = Color(0xFFABABAB),
                        fontSize = 12.sp, lineHeight = 18.sp)
                }
                // Daftar episode menunggu daftar musim, supaya tombol
                // Season tidak menyisip lalu mendorongnya ke bawah.
                val musim = muatMusim(judul, semua)
                if (musim != null) {
                    DaftarEpisode(judulEfektif, epAktif,
                        { PilihMusim(judul, musim, onPindah) },
                        ditontonEp, { unduhEpisode = it },
                        { DebugWaktu.ketuk(); onPutar(it) }) // DEBUG-WAKTU
                }
                Spacer(Modifier.navigationBarsPadding().height(32.dp))
            }
        }
        // Tanpa panah kembali: kembali lewat tombol/geser HP.
    }
}

private val POLA_BAGIAN = Regex("""(?i)(?:part|cour)\s*(\d+)""")

/** Daftar musim per judul; diingat supaya kembali dari Pemutar
 *  langsung lengkap di frame pertama. */
private val musimTersimpan =
    java.util.concurrent.ConcurrentHashMap<Int, List<Judul>>()

/** null = belum selesai dihitung. */
@Composable
private fun muatMusim(judul: Judul, semua: List<Judul>): List<Judul>? {
    // Di luar thread utama: katalog ±10 ribu judul.
    val musim by androidx.compose.runtime.produceState<List<Judul>?>(
        musimTersimpan[judul.id], judul.id, semua) {
        val hasil = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val dasar = judulDasar(judul.judul)
            if (dasar.isEmpty() || judul.format == "MOVIE" || judul.format == "MUSIC")
                emptyList()
            else (listOf(judul) + semua.filter {
                    it.id != judul.id && !it.sembunyi &&
                        it.format != "MOVIE" && it.format != "MUSIC" &&
                        it.format != "SPECIAL" && judulDasar(it.judul) == dasar
                })
                .distinctBy { it.judul.lowercase() }
                .sortedWith(compareBy<Judul> { if (it.tahun > 0) it.tahun else Int.MAX_VALUE }
                    .thenBy { it.judul.lowercase() })
        }
        musimTersimpan[judul.id] = hasil
        value = hasil
    }
    return musim
}

/** Tombol pindah musim: judul berjudul dasar sama, urut tahun.
 *  Hanya tampil bila ada lebih dari satu; film tidak ikut. */
@Composable
private fun PilihMusim(judul: Judul, musim: List<Judul>, onPindah: (Judul) -> Unit) {
    if (musim.size < 2) return
    // Label ringkas per judul. Nomor diambil dari judul; yang tanpa
    // nomor melanjutkan urutan. "Part 2" ikut season sebelumnya.
    val kata = musim.map { m ->
        val tertulis = POLA_MUSIM.firstNotNullOfOrNull {
            it.find(m.judul)?.groupValues?.get(1) }?.toIntOrNull()
        val bagian = POLA_BAGIAN.find(m.judul)?.groupValues?.get(1)?.toIntOrNull()
        tertulis to bagian
    }
    var nomor = 0
    val label = LinkedHashMap<Int, String>()
    musim.zip(kata).forEach { (m, k) ->
        val (tertulis, bagian) = k
        nomor = tertulis
            ?: if (bagian != null && bagian > 1 && nomor > 0) nomor else nomor + 1
        var teks = stringResource(R.string.musim_nomor, nomor)
        if (bagian != null && bagian > 1) teks += " Part $bagian"
        // Label harus unik karena dipakai memilih di lembar.
        if (teks in label.values) teks += " (${m.tahun.takeIf { it > 0 } ?: m.id})"
        // Tahun juga bisa sama: id menjamin label benar-benar unik.
        if (teks in label.values) teks += " #${m.id}"
        label[m.id] = teks
    }
    var buka by remember { mutableStateOf(false) }
    // Tanpa latar: tinggi sentuh 48 seperti tombol lain di baris, teks 13 tebal.
    Row(Modifier.padding(end = 12.dp).clip(CircleShape)
        .clickable { buka = true }
        .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // Judul sudah ada di atas: tombol cukup "Season N".
        Text(label[judul.id] ?: judul.judul,
            Modifier.weight(1f, fill = false), color = Putih,
            fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Putih,
            modifier = Modifier.size(16.dp))
    }
    if (buka) LembarPilihan(musim.map { label.getValue(it.id) },
        label[judul.id].orEmpty(),
        onPilih = { nama ->
            musim.firstOrNull { label[it.id] == nama && it.id != judul.id }
                ?.let(onPindah)
        },
        onTutup = { buka = false })
}

@Composable
internal fun LencanaDetail(teks: String) {
    Box(Modifier.height(16.dp).clip(CircleShape)
        .background(Color(0xFF1F1F1F)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center) {
        Text(teks, color = Putih, fontSize = 10.sp, lineHeight = 15.sp, maxLines = 1)
    }
}

@Composable
private fun AksiDetail(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                       label: String, onKlik: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onKlik() }.padding(vertical = 4.dp)) {
        Icon(ikon, label, tint = Putih, modifier = Modifier.size(24.dp))
        Text(label, color = Putih, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun DaftarEpisode(judul: Judul, aktif: Int,
                          tombolMusim: @Composable () -> Unit,
                          ditontonEp: Map<Int, Long>? = null,
                          onUnduh: (List<Int>) -> Unit,
                          onPutar: (Int) -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        com.animekit.app.data.PengelolaUnduhan.siapkan(ctx)
    }
    val unduhan by com.animekit.app.data.PengelolaUnduhan.daftar
        .collectAsState()
    val eps = judul.episodeTampil
    val rentang = remember(eps) { eps.chunked(PER_RENTANG) }
    var pilih by rememberSaveable(judul.id) {
        mutableIntStateOf(rentang.indexOfFirst { aktif in it }.coerceAtLeast(0))
    }
    var terbalik by rememberSaveable { mutableStateOf(false) }
    // Belum ada episode terbukti: daftar kosong tidak
    // ditampilkan dan tidak mengarang episode 1. Semua
    // remember di atas tetap jalan supaya transisi
    // kosong -> terbukti tidak merusak komposisi.
    if (eps.isEmpty()) {
        tombolMusim()
        return
    }
    Row(Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top) {
        // Tombol urut (garis tiga) di paling kiri; digeser agar rata tepi.
        Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.urut_episode), tint = Putih,
            modifier = Modifier.offset(x = (-12).dp, y = 5.dp).size(48.dp)
                .clickable { terbalik = !terbalik }.padding(12.dp))
        // Season di samping tombol urut.
        Box(Modifier.offset(x = (-12).dp)) { tombolMusim() }
        Spacer(Modifier.weight(1f))
        // Unduh Semua; jumlah episode di bawahnya dengan gaya yang sama.
        Column(Modifier.clickable { onUnduh(eps) },
            horizontalAlignment = Alignment.End) {
            Row(Modifier.height(48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.unduh_semua), color = Putih, fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                // Ukuran sama dengan ikon episode; diturunkan supaya berada di
                // tengah antara Unduh Semua dan jumlah episode.
                Icon(Icons.Filled.Download, null, tint = Putih,
                    modifier = Modifier.offset(y = 5.dp).size(24.dp))
            }
            // Rata kanan dengan teks di atasnya (ikon 24 + jarak 8).
            Text(stringResource(R.string.episode_jumlah, eps.size),
                color = Putih, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                lineHeight = 16.sp, maxLines = 1,
                modifier = Modifier.offset(y = (-15).dp).padding(end = 32.dp))
        }
    }
    if (rentang.size > 1) {
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(0.dp)) {
            items(rentang.indices.toList()) { i ->
                val on = i == pilih
                ChipApp("${rentang[i].first()}–${rentang[i].last()}", aktif = on,
                    ukuran = 12, sudut = 50, padH = 10, padV = 6) { pilih = i }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    AnimatedContent(pilih to terbalik,
        transitionSpec = { gantiHalaman() },
        label = "episode") { (bagian, balik) ->
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            (rentang[bagian.coerceIn(0, rentang.lastIndex)]
                    .let { if (balik) it.reversed() else it }).forEach { ep ->
                Row(Modifier.fillMaxWidth().clickable { onPutar(ep) },
                    verticalAlignment = Alignment.CenterVertically) {
                    // Daftar episode bawah: poster seri sama
                    // seragam semua judul. Banner atas tetap HD.
                    Box(Modifier.width(160.dp).height(90.dp)
                        .clip(RoundedCornerShape(12.dp))) {
                        UbinEpisode(judul, ep, Modifier.matchParentSize())
                        val ditonton = ditontonEp?.let { it[ep] ?: 0L }
                        // Durasi asli bila pernah diputar, selain itu
                        // perkiraan dari katalog.
                        val asli = remember(judul.id, ep, Simpanan.versiProgres) {
                            Simpanan.progresEpisode(ctx, judul.id, ep)?.durasi ?: 0L
                        }
                        val detik = asli / 1000
                        // Katalog/AniList kosong: pakai durasi episode
                        // lain judul ini yang pernah diputar.
                        val serupa = remember(judul.id, Simpanan.versiProgres) {
                            Simpanan.progresJudul(ctx, judul.id)?.durasi ?: 0L
                        } / 1000
                        val perkiraan = if (judul.durasiDetik > 0)
                            judul.durasiDetik.toLong() else serupa
                        val durasi = when {
                            detik > 0 -> "%d:%02d".format(detik / 60, detik % 60)
                            perkiraan > 0 -> stringResource(
                                R.string.menit_jumlah,
                                ((perkiraan + 30) / 60).toInt().coerceAtLeast(1))
                            else -> ""
                        }
                        val gayaLencana = androidx.compose.ui.text.TextStyle(
                                lineHeight = 11.sp,
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                                    includeFontPadding = false),
                                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None))
                        // Satu baris: durasi diukur dulu, lencana memakai
                        // sisa lebar sehingga keduanya tidak bertumpuk.
                        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom) {
                            Box(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(topEnd = 8.dp))
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .padding(start = 8.dp, end = 6.dp, top = 3.dp, bottom = 3.dp)) {
                                    Text(stringResource(R.string.ep_nomor, ep), color = Putih,
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                        style = gayaLencana)
                                    if (ditonton != null) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Filled.Visibility,
                                            stringResource(R.string.ditonton_label),
                                            tint = Putih, modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(com.animekit.app.data.formatDitonton(ditonton),
                                            color = Putih, fontSize = 11.sp, maxLines = 1,
                                            softWrap = false, style = gayaLencana)
                                    }
                                }
                            }
                            // Durasi tanpa latar; bayangan menjaga keterbacaan.
                            if (durasi.isNotEmpty()) Text(durasi,
                                color = Putih, fontSize = 11.sp, maxLines = 1,
                                softWrap = false,
                                style = gayaLencana.copy(shadow =
                                    androidx.compose.ui.graphics.Shadow(
                                        color = Color.Black, blurRadius = 6f)),
                                modifier = Modifier.padding(
                                    start = 4.dp, end = 6.dp, bottom = 3.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val itemEp = unduhan.filter {
                        it.id == judul.id && it.episode == ep }
                    val selesaiEp = itemEp.any {
                        it.status ==
                            com.animekit.app.data.StatusUnduhan.SELESAI }
                    val jalanEp = itemEp.firstOrNull {
                        it.status == com.animekit.app.data.StatusUnduhan.JALAN ||
                            it.status == com.animekit.app.data.StatusUnduhan.ANTRE ||
                            it.status ==
                                com.animekit.app.data.StatusUnduhan.TUNGGU_WIFI }
                    // Rata kanan supaya lurus dengan ikon Unduh Semua.
                    Column(horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.size(48.dp)
                            .clickable { onUnduh(listOf(ep)) }) {
                        Icon(if (selesaiEp) Icons.Filled.Check
                            else Icons.Filled.Download,
                            stringResource(if (selesaiEp) R.string.sudah_diunduh
                            else R.string.unduh_episode_label),
                            tint = Putih, modifier = Modifier.size(24.dp))
                        if (jalanEp != null) Text(
                            "${(jalanEp.progres * 100).toInt()}%",
                            color = TintaLembut, fontSize = 10.sp,
                            softWrap = false, modifier = Modifier.width(24.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}

// Pola bersama dikompilasi sekali di Sinopsis.kt
// (AK-1230-042543), bukan Regex baru per panggilan.
private fun bersihkanSinopsis(s: String): String =
    com.animekit.app.data.bersihkanTeksSinopsis(s)






