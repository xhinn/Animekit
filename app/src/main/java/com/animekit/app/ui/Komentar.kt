@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.animekit.app.ui

import androidx.compose.foundation.border
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import com.animekit.app.data.MasukGoogleException
import com.animekit.app.data.GalatMasukGoogle
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.animekit.app.R
import com.animekit.app.data.MasukGoogle
import com.animekit.app.pemutar.KolomKomentar
import coil3.compose.AsyncImage
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Dikompilasi sekali (AK-1230-042543).
private val polaTautanKomentar =
    Regex("(https?://|www\\.)", RegexOption.IGNORE_CASE)

private data class Komen(val id: String, val uid: String, val nama: String,
    val teks: String, val induk: String, val spoiler: Boolean,
    val suka: List<String>, val waktu: Long, val foto: String = "")

private val Abu = Color(0xFFABABAB)

// Hemat kuota: 30 komentar per halaman; realtime hanya untuk halaman terbaru.
// Cache proses menampilkan isi terakhir seketika saat ruang dibuka lagi.
private const val UKURAN_HALAMAN = 30L
private const val TUNDA_SUKA_MS = 2_500L

private data class CacheRuang(val daftar: List<Komen>, val kursor: DocumentSnapshot?,
    val habis: Boolean)

private object CacheKomentar {
    private val isi = LinkedHashMap<String, CacheRuang>()
    @Synchronized fun ambil(ruang: String) = isi[ruang]
    @Synchronized fun simpan(ruang: String, cache: CacheRuang) {
        isi.remove(ruang); isi[ruang] = cache
        while (isi.size > 20) isi.remove(isi.keys.first())
    }
}

// Suka yang ditunda tetap terkirim walau layar komentar ditutup.
private val ruangLatar = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private val pekerjaanSuka = mutableMapOf<String, Job>()
private val sukaServer = mutableMapOf<String, Boolean>()

/**
 * Area gulir di bawah pemutar: [atas] diikuti komentar episode, lalu kolom
 * tulis yang menempel di bawah. Menulis komentar hanya untuk yang sudah masuk.
 */
@Composable
fun ColumnScope.KomentarEpisode(idJudul: Int, episode: Int,
    atas: @Composable ColumnScope.() -> Unit) {
    val ruang = "${idJudul}_$episode"
    val ctx = LocalContext.current
    MasukGoogle.pastikan(ctx)
    val db = remember {
        FirebaseFirestore.getInstance().also { fs ->
            runCatching {
                fs.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder()
                        .setSizeBytes(20L * 1024 * 1024).build())
                    .build()
            }
        }
    }
    val koleksi = remember(ruang) { db.collection("komentar").document(ruang).collection("isi") }
    var profil by remember { mutableStateOf(MasukGoogle.profil(ctx)) }
    DisposableEffect(Unit) {
        val lepas = MasukGoogle.amati(ctx) { profil = it }
        onDispose { lepas() }
    }
    LaunchedEffect(Unit) {
        com.animekit.app.data.MasukEmail.segarkan(ctx)
        profil = MasukGoogle.profil(ctx)
    }
    val cacheAwal = remember(ruang) { CacheKomentar.ambil(ruang) }
    var daftar by remember(ruang) { mutableStateOf(cacheAwal?.daftar) }
    var kursor by remember(ruang) { mutableStateOf(cacheAwal?.kursor) }
    var habis by remember(ruang) { mutableStateOf(cacheAwal?.habis ?: false) }
    var memuat by remember(ruang) { mutableStateOf(false) }
    var galat by remember(ruang) { mutableStateOf("") }
    val teksGagalMuat = stringResource(R.string.komentar_gagal_muat)
    val teksTunggu = stringResource(R.string.komentar_tunggu)
    val teksTautanDilarang = stringResource(R.string.komentar_tautan_dilarang)
    val teksGagalKirim = stringResource(R.string.komentar_gagal_kirim)
    val teksLaporanGagal = stringResource(R.string.komentar_laporan_gagal)
    fun petakan(dokumen: List<DocumentSnapshot>) = dokumen.map { d ->
        Komen(d.id, d.getString("uid").orEmpty(),
            d.getString("nama").orEmpty(), d.getString("teks").orEmpty(),
            d.getString("induk").orEmpty(), d.getBoolean("spoiler") == true,
            (d.get("suka") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            d.getTimestamp("waktu")?.toDate()?.time ?: System.currentTimeMillis(),
            d.getString("foto").orEmpty())
    }

    fun simpanCache() {
        daftar?.let { CacheKomentar.simpan(ruang,
            CacheRuang(it, kursor, habis)) }
    }

    // Halaman lama, hanya saat tombol halaman berikut diketuk.
    fun muatLanjut() {
        val dari = kursor ?: return
        if (memuat || habis) return
        memuat = true
        koleksi.orderBy("waktu", Query.Direction.DESCENDING).startAfter(dari)
            .limit(UKURAN_HALAMAN).get().addOnSuccessListener { hasil ->
                // Saat offline, cache kosong bukan akhir daftar.
                if (hasil.isEmpty && hasil.metadata.isFromCache) {
                    galat = teksGagalMuat; memuat = false
                    return@addOnSuccessListener
                }
                if (galat == teksGagalMuat) galat = ""
                daftar = (daftar.orEmpty() + petakan(hasil.documents))
                    .distinctBy { it.id }.sortedByDescending { it.waktu }
                kursor = hasil.documents.lastOrNull() ?: kursor
                habis = hasil.size() < UKURAN_HALAMAN
                memuat = false
                simpanCache()
            }.addOnFailureListener { galat = teksGagalMuat; memuat = false }
    }

    // Halaman terbaru diperbarui otomatis, hanya selama layar ini terlihat.
    val pemilik = ctx as LifecycleOwner
    var terlihat by remember { mutableStateOf(true) }
    DisposableEffect(pemilik) {
        val pengamat = LifecycleEventObserver { _, _ ->
            terlihat = pemilik.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        pemilik.lifecycle.addObserver(pengamat)
        onDispose { pemilik.lifecycle.removeObserver(pengamat) }
    }
    // Gagal muat tidak ditampilkan: coba lagi diam-diam, maks 5 kali.
    var cobaUlang by remember(ruang) { mutableStateOf(0) }
    var gagalMuat by remember(ruang) { mutableStateOf(false) }
    LaunchedEffect(gagalMuat, terlihat) {
        if (gagalMuat && terlihat && cobaUlang < 5) {
            kotlinx.coroutines.delay(5_000)
            gagalMuat = false
            cobaUlang++
        }
    }
    DisposableEffect(ruang, terlihat, cobaUlang) {
        val pendengar = if (!terlihat) null else koleksi
            .orderBy("waktu", Query.Direction.DESCENDING).limit(UKURAN_HALAMAN)
            .addSnapshotListener { hasil, e ->
                if (e != null) { galat = teksGagalMuat; gagalMuat = true }
                // Cache kosong saat offline bukan berarti belum ada komentar.
                if (hasil == null || (hasil.isEmpty && hasil.metadata.isFromCache))
                    return@addSnapshotListener
                // Berhasil dimuat: pesan gagal yang lama dihapus.
                if (e == null && galat == teksGagalMuat) galat = ""
                val sebelumnya = daftar.orEmpty().associateBy { it.id }
                val uidKu = profil?.uid
                val baru = petakan(hasil.documents).map { k ->
                    // Suka yang belum terkirim jangan tertimpa data server.
                    val tunda = uidKu != null && synchronized(pekerjaanSuka) {
                        "${k.id}/$uidKu" in sukaServer }
                    val lokal = sebelumnya[k.id]
                    if (!tunda || uidKu == null || lokal == null) k
                    else k.copy(suka = if (uidKu in lokal.suka)
                        (k.suka + uidKu).distinct() else k.suka - uidKu)
                }
                // Komentar dari halaman lama tetap dipertahankan.
                val penuh = hasil.size() >= UKURAN_HALAMAN
                val batas = baru.lastOrNull()?.waktu ?: 0L
                val lama = if (!penuh) emptyList() else
                    daftar.orEmpty().filter { it.waktu < batas }
                daftar = (baru + lama).distinctBy { it.id }
                if (lama.isEmpty()) {
                    kursor = hasil.documents.lastOrNull()
                    habis = !penuh
                }
                simpanCache()
            }
        onDispose { pendengar?.remove() }
    }

    val prefs = remember { ctx.getSharedPreferences("komentar", Context.MODE_PRIVATE) }
    var blokir by remember {
        mutableStateOf(prefs.getStringSet("blokir", emptySet()).orEmpty().toSet()) }
    var baruKirim by remember(ruang) { mutableStateOf(setOf<String>()) }
    var totalServer by remember(ruang) { mutableStateOf(0L) }
    // Jumlah seluruh komentar, bukan hanya halaman yang sudah dimuat.
    LaunchedEffect(ruang, daftar?.size) {
        koleksi.count().get(AggregateSource.SERVER)
            .addOnSuccessListener { totalServer = it.count }
    }
    var terbuka by remember(ruang) { mutableStateOf(setOf<String>()) }
    val draf = remember(ruang) { mutableStateOf("") }
    var teks by draf
    var spoiler by remember(ruang) { mutableStateOf(false) }
    var balas by remember(ruang) { mutableStateOf<Komen?>(null) }
    var kirimTerakhir by remember { mutableLongStateOf(0L) }

    fun kirim() {
        val p = profil ?: return
        val isi = teks.trim()
        val kini = System.currentTimeMillis()
        galat = when {
            isi.isEmpty() -> return
            kini - kirimTerakhir < 10_000 -> teksTunggu
            polaTautanKomentar.containsMatchIn(isi) ->
                teksTautanDilarang
            else -> ""
        }
        if (galat.isNotEmpty()) return
        kirimTerakhir = kini
        val indukKirim = balas
        val spoilerKirim = spoiler
        teks = ""; balas = null; spoiler = false
        val ref = koleksi.document()
        baruKirim = baruKirim + ref.id
        val namaKirim = p.nama.ifBlank { ctx.getString(R.string.nama_pengguna) }
        val lokal = Komen(ref.id, p.uid, namaKirim.take(60), isi,
            indukKirim?.id ?: "", spoilerKirim, emptyList(), kini, p.avatar.orEmpty())
        daftar = (listOf(lokal) + daftar.orEmpty()).distinctBy { it.id }
        simpanCache()
        val data = mapOf("uid" to p.uid, "nama" to namaKirim.take(60), "teks" to isi,
            "induk" to (indukKirim?.id ?: ""), "spoiler" to spoilerKirim,
            "suka" to emptyList<String>(), "waktu" to FieldValue.serverTimestamp())
        val foto = p.avatar.orEmpty()
        val kiriman = if (foto.isBlank()) ref.set(data)
            // Rules lama menolak kolom "foto": kirim ulang tanpa foto.
            else ref.set(data + ("foto" to foto))
                .continueWithTask { if (it.isSuccessful) it else ref.set(data) }
        // Saat offline Firestore mengantre kiriman; jeda 10 detik sudah
        // mencegah kiriman ganda.
        kiriman.addOnFailureListener {
                daftar = daftar.orEmpty().filterNot { it.id == ref.id }
                simpanCache()
                // Jangan menimpa draf baru yang sedang diketik.
                if (teks.isBlank()) { teks = isi; balas = indukKirim; spoiler = spoilerKirim }
                galat = teksGagalKirim
            }
    }

    // Balasan yang induknya sudah dihapus tetap tampil sebagai komentar biasa.
    val idAda = daftar.orEmpty().mapTo(HashSet()) { it.id }
    val tampil = daftar.orEmpty().filter { it.uid !in blokir }
        .map { if (it.induk.isNotEmpty() && it.induk !in idAda) it.copy(induk = "") else it }
    val utama = tampil.filter { it.induk.isEmpty() }
        // Otomatis: kiriman sendiri yang baru, lalu suka terbanyak,
        // lalu yang terbaru.
        .sortedWith(compareByDescending<Komen> { it.id in baruKirim }
            .thenByDescending { it.suka.size }
            .thenByDescending { it.waktu })
    val urut = utama.flatMap { u ->
        listOf(u) + tampil.filter { it.induk == u.id }.sortedBy { it.waktu } }

    val gulir = rememberScrollState()
    // Kolom tulis melayang di atas daftar, tanpa latar hitam di belakangnya.
    var tinggiBawah by remember { mutableStateOf(0) }
    val kepadatan = androidx.compose.ui.platform.LocalDensity.current
    // Untuk menaruh "Belum ada komentar" di tengah sisa ruang bawah.
    var tinggiArea by remember { mutableStateOf(0) }
    var atasKosong by remember(ruang) { mutableStateOf(0) }
    Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { tinggiArea = it.height }) {
    Column(Modifier.fillMaxSize().verticalScroll(gulir)
        .padding(horizontal = 16.dp, vertical = 16.dp)) {
        atas()
        val jumlah = maxOf(totalServer, tampil.size.toLong())
        Text("${stringResource(R.string.komentar_jumlah)} ($jumlah)", color = Putih,
            fontWeight = FontWeight.Bold, fontSize = 18.sp,
            modifier = Modifier.padding(bottom = 4.dp))
        if (daftar != null && urut.isEmpty()) {
            // Sisa layar sampai kolom tulis; 40 dp = jarak bawah daftar.
            val sisa = with(kepadatan) {
                (tinggiArea - atasKosong - tinggiBawah).toDp() } - 40.dp
            Box(Modifier.fillMaxWidth()
                // Ditambah gulir supaya posisi tidak berubah saat digeser.
                .onGloballyPositioned {
                    atasKosong = it.positionInParent().y.toInt() + gulir.value }
                .height(sisa.coerceAtLeast(64.dp)),
                contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.belum_ada_komentar),
                    color = Abu, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
        urut.filter { it.induk.isEmpty() || it.induk in terbuka }.forEach { k -> key(k.id) {
            var lihat by remember { mutableStateOf(false) }
            var menu by remember { mutableStateOf(false) }
            // Laporan terkirim cukup ditandai centang di tombolnya.
            var terlapor by remember { mutableStateOf(false) }
            LaunchedEffect(terlapor) {
                if (terlapor) { delay(1_200); menu = false; terlapor = false }
            }
            // Komentar baru disembunyikan sesudah centang sempat terlihat.
            var terblokir by remember { mutableStateOf(false) }
            LaunchedEffect(terblokir) {
                if (terblokir) { delay(800); menu = false; blokir = blokir + k.uid }
            }
            var tanyaHapus by remember { mutableStateOf(false) }
            if (tanyaHapus) LembarDialog(
                onDismissRequest = { tanyaHapus = false },
                title = { Text(stringResource(R.string.hapus_komentar_judul)) },
                text = {},
                confirmButton = {
                    TextButton({
                        tanyaHapus = false
                        val sebelum = daftar
                        daftar = daftar.orEmpty().filterNot { it.id == k.id }
                        simpanCache()
                        koleksi.document(k.id).delete()
                        .addOnFailureListener { daftar = sebelum; simpanCache() }
                    }) { Text(stringResource(R.string.hapus)) }
                },
                dismissButton = {
                    TextButton({ tanyaHapus = false }) { Text(stringResource(R.string.batal)) }
                },
                bahaya = true)
            val uid = profil?.uid
            Row(Modifier.fillMaxWidth().padding(
                start = if (k.induk.isEmpty()) 0.dp else 46.dp, top = 16.dp)) {
            // Foto sendiri selalu memakai foto akun yang sedang masuk.
            FotoKomentar(if (k.uid == uid) profil?.avatar.orEmpty() else k.foto,
                k.nama, if (k.induk.isEmpty()) 36.dp else 28.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(k.nama, color = Putih, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    Text(" · " + DateUtils.getRelativeTimeSpanString(k.waktu),
                        color = Abu, fontSize = 12.sp, maxLines = 1)
                    if (k.spoiler) Text(stringResource(R.string.komentar_spoiler), color = Putih,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp).clip(CircleShape)
                            .background(Color(0xFF1F1F1F)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                if (k.spoiler) KartuSpoiler(k.teks, lihat) { lihat = !lihat }
                else Text(k.teks, color = Color(0xFFF1F1F1), fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.padding(top = 2.dp))
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    val disukai = uid != null && uid in k.suka
                    Row(Modifier.heightIn(min = 36.dp).clickable(enabled = uid != null) {
                        val u = uid ?: return@clickable
                        val mau = !disukai
                        // Tampilan berubah seketika; tulis ditunda dan
                        // ketukan bolak-balik dalam jeda tidak menulis sama sekali.
                        daftar = daftar.orEmpty().map {
                            if (it.id == k.id) it.copy(suka =
                                if (mau) (it.suka + u).distinct()
                                else it.suka - u) else it }
                        simpanCache()
                        val kunciSuka = k.id + "/" + u
                        synchronized(pekerjaanSuka) {
                            if (kunciSuka !in sukaServer)
                                sukaServer[kunciSuka] = disukai
                            pekerjaanSuka.remove(kunciSuka)?.cancel()
                            pekerjaanSuka[kunciSuka] = ruangLatar.launch {
                                delay(TUNDA_SUKA_MS)
                                val awalServer = synchronized(pekerjaanSuka) {
                                    sukaServer.remove(kunciSuka) }
                                if (awalServer == null || mau == awalServer)
                                    return@launch
                                koleksi.document(k.id).update("suka",
                                    if (mau) FieldValue.arrayUnion(u)
                                    else FieldValue.arrayRemove(u))
                            }
                        }
                    }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (disukai) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            null, tint = if (disukai) Putih else Abu, modifier = Modifier.size(16.dp))
                        if (k.suka.isNotEmpty()) Text(" ${k.suka.size}", color = Abu, fontSize = 12.sp)
                    }
                    if (uid != null) Text(stringResource(R.string.komentar_balas), color = Abu,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            balas = if (k.induk.isEmpty()) k
                            else utama.firstOrNull { it.id == k.induk }
                        }.padding(vertical = 10.dp, horizontal = 4.dp))
                }
            }
            // Titik tiga sejajar nama, rapat ke tepi kanan.
            if (uid != null) Box(Modifier.offset(x = 12.dp, y = (-8).dp)) {
                Icon(Icons.Filled.MoreVert, null, tint = Abu,
                    modifier = Modifier.clip(CircleShape).clickable { menu = true }
                        .padding(8.dp).size(18.dp))
                // Menu berupa pil ikon putih di samping titik tiga.
                if (menu) androidx.compose.ui.window.Popup(
                    alignment = Alignment.CenterEnd,
                    offset = androidx.compose.ui.unit.IntOffset(
                        -with(kepadatan) { 34.dp.roundToPx() }, 0),
                    onDismissRequest = { menu = false },
                    properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
                    // Pil putih setinggi titik tiga; area ketuk tetap 34 dp.
                    Row(Modifier.drawBehind {
                        val tinggi = 18.dp.toPx()
                        drawRoundRect(Color.White,
                            topLeft = androidx.compose.ui.geometry.Offset(0f, (size.height - tinggi) / 2),
                            size = androidx.compose.ui.geometry.Size(size.width, tinggi),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(tinggi / 2))
                    }.padding(horizontal = 2.dp)) {
                        if (uid == k.uid) ItemMenuKomentar(Icons.Outlined.Delete,
                            stringResource(R.string.hapus)) {
                            menu = false; tanyaHapus = true }
                        else {
                            ItemMenuKomentar(
                                if (terlapor) Icons.Filled.Check else Icons.Outlined.Flag,
                                stringResource(R.string.laporkan)) {
                                val kunciLapor = "$ruang/${k.id}/$uid"
                                val sudah = prefs.getStringSet("lapor", emptySet())
                                    .orEmpty()
                                if (kunciLapor in sudah) terlapor = true
                                else db.collection("laporan")
                                    .document("${ruang}_${k.id}_$uid")
                                    .set(mapOf("uid" to uid,
                                        "ruang" to ruang, "komentar" to k.id,
                                        "waktu" to FieldValue.serverTimestamp()))
                                    .addOnSuccessListener {
                                        prefs.edit().putStringSet("lapor",
                                            sudah + kunciLapor).apply()
                                        terlapor = true }
                                    .addOnFailureListener { menu = false; galat = teksLaporanGagal }
                            }
                            ItemMenuKomentar(
                                if (terblokir) Icons.Filled.Check else Icons.Outlined.Block,
                                stringResource(R.string.komentar_blokir)) {
                                terblokir = true
                                // Disimpan langsung agar tetap berlaku bila layar ditutup.
                                prefs.edit().putStringSet("blokir", blokir + k.uid).apply()
                            }
                        }
                    }
                }
            }
            }
            val jumlahBalasan = if (k.induk.isEmpty()) tampil.count { it.induk == k.id } else 0
            if (jumlahBalasan > 0) Text(
                if (k.id in terbuka) stringResource(R.string.sembunyikan)
                else stringResource(R.string.komentar_lihat_balasan, jumlahBalasan),
                color = Putih, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 46.dp)
                    .clickable { terbuka = if (k.id in terbuka) terbuka - k.id else terbuka + k.id }
                    .padding(vertical = 6.dp))
        }}
        if (memuat) Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
            Pemuatan()
        } else if (!habis && !daftar.isNullOrEmpty()) {
            TextButton({ muatLanjut() },
                modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.genre_lainnya) + " +30", color = Putih)
            }
        }
        // Ruang di akhir daftar agar isi terakhir tidak tertutup kolom tulis.
        Spacer(Modifier.height(24.dp + with(kepadatan) { tinggiBawah.toDp() }))
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        .onSizeChanged { tinggiBawah = it.height }) {
    val bawah = Modifier.imePadding().navigationBarsPadding()
    // Pemberitahuan hilang sendiri; galat muat dibiarkan untuk tombol coba lagi.
    LaunchedEffect(galat) {
        if (galat.isNotEmpty() && galat != teksGagalMuat) {
            delay(2_500)
            galat = ""
        }
    }
    // Pemberitahuan tampil di tengah layar lalu hilang sendiri.
    val posisiTengah = remember {
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: androidx.compose.ui.unit.IntRect,
                windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                popupContentSize: androidx.compose.ui.unit.IntSize
            ) = androidx.compose.ui.unit.IntOffset(
                (windowSize.width - popupContentSize.width) / 2,
                (windowSize.height - popupContentSize.height) / 2)
        }
    }
    if (galat.isNotEmpty() && galat != teksGagalMuat) androidx.compose.ui.window.Popup(posisiTengah) {
    Row(
        Modifier.padding(horizontal = 16.dp)
            .clip(CircleShape).background(Color.White)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Info,
            null, tint = Color.Black, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(6.dp))
        Text(galat, color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
    }
    val lingkup = rememberCoroutineScope()
    val teksGagalMasuk = stringResource(R.string.masuk_google_gagal)
    var mintaMasuk by remember { mutableStateOf(false) }
    var mintaVerifikasi by remember { mutableStateOf(false) }
    var sedangMasuk by remember { mutableStateOf(false) }
    // Tamu melihat kolom yang sama (foto + isian); ketuk = dialog masuk.
    if (profil == null) Box(bawah) {
        KolomKomentar(draf, onKirim = {}, onSpoiler = {})
        Box(Modifier.matchParentSize()
            .clickable(enabled = !sedangMasuk) { mintaMasuk = true })
        if (sedangMasuk) Pemuatan(Modifier.align(Alignment.Center))
    }
    // Email belum terverifikasi: kolom tertutup sampai verifikasi.
    if (profil != null && profil?.emailTerverifikasi == false)
        Box(bawah) {
            KolomKomentar(draf, onKirim = {}, onSpoiler = {})
            Box(Modifier.matchParentSize()
                .clickable { mintaVerifikasi = true })
        }
    if (mintaVerifikasi) LembarDialog(
        onDismissRequest = { mintaVerifikasi = false },
        title = { Text(stringResource(R.string.email_belum_terverifikasi)) },
        text = { Text(stringResource(R.string.komentar_verifikasi_dulu)) },
        confirmButton = {
            TextButton(onClick = {
                mintaVerifikasi = false
                lingkup.launch {
                    galat = try {
                        com.animekit.app.data.MasukEmail
                            .kirimVerifikasi(ctx)
                        ctx.getString(R.string.verifikasi_terkirim)
                    } catch (e: Exception) {
                        teksGagalMasuk
                    }
                }
            }) { Text(stringResource(R.string.kirim_ulang_verifikasi)) }
        },
        dismissButton = {
            TextButton(onClick = { mintaVerifikasi = false }) {
                Text(stringResource(R.string.batal)) }
        })
    if (mintaMasuk && profil == null) LembarDialog(
        onDismissRequest = { mintaMasuk = false },
        title = { Text(stringResource(R.string.komentar_dialog_judul)) },
        text = { Text(stringResource(R.string.komentar_dialog_masuk)) },
        confirmButton = {
            TextButton(onClick = {
                mintaMasuk = false
                sedangMasuk = true
                lingkup.launch {
                    try {
                        profil = MasukGoogle.masuk(ctx)
                        galat = ""
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Batal oleh pengguna bukan kegagalan.
                        if ((e as? MasukGoogleException)?.galat != GalatMasukGoogle.BATAL)
                            galat = teksGagalMasuk
                    } finally {
                        sedangMasuk = false
                    }
                }
            }) { Text(stringResource(R.string.masuk)) }
        },
        dismissButton = {
            TextButton(onClick = { mintaMasuk = false }) {
                Text(stringResource(R.string.batal)) }
        })
    if (profil != null && profil?.emailTerverifikasi != false)
        Column(bawah) {
        balas?.let { b ->
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                Pil(stringResource(R.string.komentar_membalas, b.nama) + "  ✕", false) { balas = null }
            }
        }
        // kirim() sendiri yang mengosongkan draf, agar teks tidak hilang saat ditolak.
        KolomKomentar(draf, onKirim = {
            val induk = balas?.id
            kirim()
            if (galat.isEmpty()) {
                // Balasan dibuka; komentar baru otomatis ada di atas.
                if (induk != null) terbuka = terbuka + induk
            }
        }, spoiler = spoiler, onSpoiler = { spoiler = !spoiler })
    }
    }
    }
}

/** Isi spoiler: buram sampai diketuk, ketuk lagi untuk menutup.
 *  Modifier.blur hanya bekerja mulai Android 12; di bawahnya teks
 *  diganti balok abu-abu supaya tidak bocor. */
@Composable
private fun KartuSpoiler(teks: String, terbukaIsi: Boolean, onKlik: () -> Unit) {
    val bisaBuram = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    Box(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 60.dp)
        .clip(RoundedCornerShape(16.dp)).background(Color(0xFF1F1F1F))
        .clickable(onClick = onKlik).animateContentSize(),
        contentAlignment = Alignment.CenterStart) {
        val isi = Modifier.fillMaxWidth().padding(14.dp)
        if (terbukaIsi) Text(teks, isi, color = Color(0xFFF1F1F1), fontSize = 14.sp, lineHeight = 20.sp)
        else {
            if (bisaBuram) Text(teks, isi.blur(8.dp).clearAndSetSemantics {},
                color = Abu, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3)
            else Column(isi, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.9f, 0.6f).forEach { lebar ->
                    Box(Modifier.fillMaxWidth(lebar).height(10.dp)
                        .clip(CircleShape).background(Color(0xFF3A3A3A)))
                }
            }
            Text(stringResource(R.string.komentar_spoiler_lihat), color = Hitam,
                fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.Center).clip(CircleShape)
                    .background(Putih).padding(horizontal = 14.dp, vertical = 7.dp))
        }
    }
}

/** Tombol pil kecil, gaya sama dengan pilihan audio di pemutar. */
@Composable
private fun Pil(teks: String, aktif: Boolean, onKlik: () -> Unit) {
    Text(teks, color = if (aktif) Hitam else Putih, fontSize = 12.sp,
        fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(CircleShape)
            .background(if (aktif) Putih else Color(0xFF1F1F1F))
            .clickable(onClick = onKlik).padding(horizontal = 14.dp, vertical = 7.dp))
}

/** Tombol ikon di pil menu komentar; [teks] dibacakan pembaca layar. */
@Composable
private fun ItemMenuKomentar(ikon: androidx.compose.ui.graphics.vector.ImageVector,
                             teks: String, aksi: () -> Unit) {
    Box(Modifier.size(width = 30.dp, height = 34.dp).clickable(onClick = aksi),
        contentAlignment = Alignment.Center) {
        Icon(ikon, teks, tint = Color.Black, modifier = Modifier.size(13.dp))
    }
}

/** Foto profil bulat; huruf awal nama bila tanpa foto atau gagal dimuat. */
@Composable
private fun FotoKomentar(url: String, nama: String, ukuran: Dp) {
    Box(Modifier.size(ukuran).clip(CircleShape).background(Color(0xFF505050)),
        contentAlignment = Alignment.Center) {
        Text(nama.trim().take(1).uppercase(), color = Putih,
            fontWeight = FontWeight.Bold, fontSize = 13.sp)
        if (url.isNotBlank()) AsyncImage(model = url, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}
