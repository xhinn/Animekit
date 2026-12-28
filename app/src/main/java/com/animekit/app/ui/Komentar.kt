@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.animekit.app.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.R
import com.animekit.app.data.MasukGoogle
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Komen(val id: String, val uid: String, val nama: String,
    val teks: String, val induk: String, val spoiler: Boolean,
    val suka: List<String>, val waktu: Long)

private val Abu = Color(0xFFABABAB)

// Hemat kuota: 30 komentar per halaman, tanpa listener realtime.
// Buka ulang ruang yang sama dalam 5 menit memakai cache proses (0 baca server).
private const val UKURAN_HALAMAN = 30L
private const val CACHE_SEGAR_MS = 5 * 60_000L
private const val JEDA_SEGARKAN_MS = 60_000L
private const val TUNDA_SUKA_MS = 2_500L

private data class CacheRuang(val daftar: List<Komen>, val kursor: DocumentSnapshot?,
    val habis: Boolean, val waktu: Long)

private object CacheKomentar {
    private val isi = LinkedHashMap<String, CacheRuang>()
    @Synchronized fun ambil(ruang: String) = isi[ruang]
    @Synchronized fun simpan(ruang: String, cache: CacheRuang) {
        isi.remove(ruang); isi[ruang] = cache
        while (isi.size > 20) isi.remove(isi.keys.first())
    }
}

// Suka yang ditunda tetap terkirim walau lembar komentar ditutup.
private val ruangLatar = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private val pekerjaanSuka = mutableMapOf<String, Job>()
private val sukaServer = mutableMapOf<String, Boolean>()

/** Baris pembuka di bawah pemutar; isi dimuat baru saat lembar dibuka. */
@Composable
fun BarKomentar(idJudul: Int, episode: Int) {
    var buka by remember(idJudul, episode) { mutableStateOf(false) }
    Text(stringResource(R.string.komentar_episode, episode), color = Putih,
        fontWeight = FontWeight.Bold, fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().clickable { buka = true }
            .padding(horizontal = 16.dp, vertical = 14.dp))
    if (buka) ModalBottomSheet(onDismissRequest = { buka = false },
        containerColor = Hitam) { IsiKomentar("${idJudul}_$episode") }
}

@Composable
private fun IsiKomentar(ruang: String) {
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
    val cacheAwal = remember(ruang) { CacheKomentar.ambil(ruang) }
    var daftar by remember(ruang) { mutableStateOf(cacheAwal?.daftar) }
    var kursor by remember(ruang) { mutableStateOf(cacheAwal?.kursor) }
    var habis by remember(ruang) { mutableStateOf(cacheAwal?.habis ?: false) }
    var terakhirMuat by remember(ruang) { mutableLongStateOf(cacheAwal?.waktu ?: 0L) }
    var memuat by remember(ruang) { mutableStateOf(false) }
    var galat by remember { mutableStateOf("") }
    val teksGagalMuat = stringResource(R.string.komentar_gagal_muat)
    val teksTunggu = stringResource(R.string.komentar_tunggu)
    val teksTautanDilarang = stringResource(R.string.komentar_tautan_dilarang)
    val teksGagalKirim = stringResource(R.string.komentar_gagal_kirim)
    val teksLaporanTerkirim = stringResource(R.string.komentar_laporan_terkirim)
    val teksLaporanGagal = stringResource(R.string.komentar_laporan_gagal)
    fun petakan(dokumen: List<DocumentSnapshot>) = dokumen.map { d ->
        Komen(d.id, d.getString("uid").orEmpty(),
            d.getString("nama").orEmpty(), d.getString("teks").orEmpty(),
            d.getString("induk").orEmpty(), d.getBoolean("spoiler") == true,
            (d.get("suka") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            d.getTimestamp("waktu")?.toDate()?.time ?: System.currentTimeMillis())
    }

    fun simpanCache() {
        daftar?.let { CacheKomentar.simpan(ruang,
            CacheRuang(it, kursor, habis, terakhirMuat)) }
    }

    // Satu-satunya jalur baca server: halaman 30, hanya saat dibuka,
    // disegarkan manual, atau tombol halaman berikut diketuk.
    fun muat(awal: Boolean, paksa: Boolean = false) {
        if (memuat) return
        val kini = System.currentTimeMillis()
        if (awal && !paksa && daftar != null && kini - terakhirMuat < CACHE_SEGAR_MS) return
        if (paksa && kini - terakhirMuat < JEDA_SEGARKAN_MS) return
        if (!awal && (habis || kursor == null)) return
        memuat = true
        var q = koleksi.orderBy("waktu", Query.Direction.DESCENDING).limit(UKURAN_HALAMAN)
        if (!awal) kursor?.let { q = q.startAfter(it) }
        q.get(Source.SERVER).addOnSuccessListener { hasil ->
            val baru = petakan(hasil.documents)
            daftar = if (awal) baru else
                (daftar.orEmpty() + baru).distinctBy { it.id }
                    .sortedByDescending { it.waktu }
            kursor = hasil.documents.lastOrNull() ?: if (awal) null else kursor
            habis = hasil.size() < UKURAN_HALAMAN
            terakhirMuat = System.currentTimeMillis()
            memuat = false
            simpanCache()
        }.addOnFailureListener {
            // Gagal server: pakai cache disk Firestore, tidak menambah baca server.
            if (awal) q.get(Source.CACHE).addOnSuccessListener { hasil ->
                if (hasil.isEmpty) galat = teksGagalMuat else {
                    daftar = petakan(hasil.documents)
                    kursor = hasil.documents.lastOrNull()
                    habis = hasil.size() < UKURAN_HALAMAN
                }
                memuat = false
            }.addOnFailureListener { galat = teksGagalMuat; memuat = false }
            else { galat = teksGagalMuat; memuat = false }
        }
    }
    LaunchedEffect(ruang) { muat(awal = true) }

    val prefs = remember { ctx.getSharedPreferences("komentar", Context.MODE_PRIVATE) }
    var blokir by remember {
        mutableStateOf(prefs.getStringSet("blokir", emptySet()).orEmpty().toSet()) }
    var teratas by remember { mutableStateOf(true) }
    var teks by remember { mutableStateOf("") }
    var spoiler by remember { mutableStateOf(false) }
    var balas by remember { mutableStateOf<Komen?>(null) }
    var kirimTerakhir by remember { mutableLongStateOf(0L) }
    var mengirim by remember { mutableStateOf(false) }

    fun kirim() {
        val p = profil ?: return
        val isi = teks.trim()
        val kini = System.currentTimeMillis()
        galat = when {
            isi.isEmpty() -> return
            kini - kirimTerakhir < 10_000 -> teksTunggu
            Regex("(https?://|www\\.)", RegexOption.IGNORE_CASE).containsMatchIn(isi) ->
                teksTautanDilarang
            else -> ""
        }
        if (galat.isNotEmpty()) return
        kirimTerakhir = kini
        if (mengirim) return
        mengirim = true
        val indukKirim = balas
        val spoilerKirim = spoiler
        teks = ""; balas = null; spoiler = false
        val ref = koleksi.document()
        val lokal = Komen(ref.id, p.uid, p.nama.take(60), isi,
            indukKirim?.id ?: "", spoilerKirim, emptyList(), kini)
        daftar = (listOf(lokal) + daftar.orEmpty()).distinctBy { it.id }
        simpanCache()
        ref.set(mapOf("uid" to p.uid, "nama" to p.nama.take(60), "teks" to isi,
            "induk" to (indukKirim?.id ?: ""), "spoiler" to spoilerKirim,
            "suka" to emptyList<String>(), "waktu" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { mengirim = false }
            .addOnFailureListener {
                mengirim = false
                daftar = daftar.orEmpty().filterNot { it.id == ref.id }
                simpanCache()
                teks = isi; balas = indukKirim; spoiler = spoilerKirim
                galat = teksGagalKirim
            }
    }

    val tampil = daftar.orEmpty().filter { it.uid !in blokir }
    val utama = tampil.filter { it.induk.isEmpty() }
        .let { l -> if (teratas) l.sortedByDescending { it.suka.size } else l }
    val urut = utama.flatMap { u ->
        listOf(u) + tampil.filter { it.induk == u.id }.sortedBy { it.waktu } }

    Column(Modifier.fillMaxHeight(0.85f).padding(horizontal = 16.dp).imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.komentar_jumlah, tampil.size), color = Putih, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButton({ muat(awal = true, paksa = true) }, enabled = !memuat) {
                Text("↻", color = Abu, fontSize = 18.sp) }
            TextButton({ teratas = true }) {
                Text(stringResource(R.string.komentar_teratas), color = if (teratas) BiruLangit else Abu) }
            TextButton({ teratas = false }) {
                Text(stringResource(R.string.urut_terbaru), color = if (teratas) Abu else BiruLangit) }
        }
        LazyColumn(Modifier.weight(1f)) {
            if (urut.isEmpty()) item {
                Text(if (daftar == null) stringResource(R.string.komentar_memuat) else stringResource(R.string.komentar_pertama),
                    color = Abu, modifier = Modifier.padding(vertical = 24.dp))
            }
            items(urut, key = { it.id }) { k ->
                var lihat by remember { mutableStateOf(false) }
                var menu by remember { mutableStateOf(false) }
                val uid = profil?.uid
                Column(Modifier.fillMaxWidth().padding(
                    start = if (k.induk.isEmpty()) 0.dp else 32.dp, top = 10.dp)) {
                    Text(k.nama + " · " + DateUtils.getRelativeTimeSpanString(k.waktu),
                        color = Abu, fontSize = 12.sp)
                    if (k.spoiler && !lihat) Text(stringResource(R.string.komentar_spoiler_lihat), color = Abu,
                        modifier = Modifier.padding(top = 4.dp)
                            .clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))
                            .clickable { lihat = true }.padding(12.dp, 8.dp))
                    else Text(k.teks, color = Putih, fontSize = 14.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val disukai = uid != null && uid in k.suka
                        TextButton({
                            val u = uid ?: return@TextButton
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
                        }, enabled = uid != null) {
                            Text((if (disukai) "♥ " else "♡ ") + k.suka.size,
                                color = if (disukai) BiruLangit else Abu)
                        }
                        if (uid != null) TextButton({
                            balas = if (k.induk.isEmpty()) k
                            else utama.firstOrNull { it.id == k.induk }
                        }) { Text(stringResource(R.string.komentar_balas), color = Abu) }
                        if (uid != null) Box {
                            TextButton({ menu = true }) { Text("⋯", color = Abu) }
                            DropdownMenu(menu, { menu = false }) {
                                if (uid == k.uid) DropdownMenuItem({ Text(stringResource(R.string.hapus)) }, {
                                    menu = false
                                    val sebelum = daftar
                                    daftar = daftar.orEmpty().filterNot { it.id == k.id }
                                    simpanCache()
                                    koleksi.document(k.id).delete()
                                        .addOnFailureListener { daftar = sebelum; simpanCache() } })
                                else {
                                    DropdownMenuItem({ Text(stringResource(R.string.laporkan)) }, {
                                        menu = false
                                        val kunciLapor = "$ruang/${k.id}/$uid"
                                        val sudah = prefs.getStringSet("lapor", emptySet())
                                            .orEmpty()
                                        if (kunciLapor in sudah) galat = teksLaporanTerkirim
                                        else db.collection("laporan")
                                            .document("${ruang}_${k.id}_$uid")
                                            .set(mapOf("uid" to uid,
                                                "ruang" to ruang, "komentar" to k.id,
                                                "waktu" to FieldValue.serverTimestamp()))
                                            .addOnSuccessListener {
                                                prefs.edit().putStringSet("lapor",
                                                    sudah + kunciLapor).apply()
                                                galat = teksLaporanTerkirim }
                                            .addOnFailureListener { galat = teksLaporanGagal }
                                    })
                                    DropdownMenuItem({ Text(stringResource(R.string.komentar_blokir)) }, {
                                        menu = false; blokir = blokir + k.uid
                                        prefs.edit().putStringSet("blokir", blokir).apply()
                                    })
                                }
                            }
                        }
                    }
                }
            }
            if (!habis && !daftar.isNullOrEmpty()) item {
                TextButton({ muat(awal = false) }, enabled = !memuat,
                    modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.genre_lainnya) + " +30", color = BiruLangit)
                }
            }
        }
        if (galat.isNotEmpty()) Text(galat, color = BiruLangit, fontSize = 12.sp)
        if (profil == null) Text(stringResource(R.string.komentar_masuk_dulu), color = Abu,
            modifier = Modifier.padding(vertical = 16.dp))
        else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(spoiler, { spoiler = it })
                Text(stringResource(R.string.komentar_spoiler), color = Abu, fontSize = 13.sp)
                balas?.let { b -> TextButton({ balas = null }) { Text(stringResource(R.string.komentar_membalas, b.nama)) } }
            }
            OutlinedTextField(teks, { teks = it.take(500) },
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                placeholder = { Text(stringResource(R.string.komentar_tulis)) }, maxLines = 4,
                trailingIcon = { TextButton({ kirim() }) { Text(stringResource(R.string.kirim), color = BiruLangit) } })
        }
    }
}

