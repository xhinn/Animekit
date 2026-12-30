package com.animekit.app.data

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Prefetch sinopsis English kartu yang terlihat/terdekat.
 *
 * Katalog ringan (ringkas=2) tidak membawa sinopsis, jadi
 * Detail dulu menunggu satu permintaan sebelum teks tampil.
 * Kartu yang terkomposisi (Lazy hanya mengomposisi yang
 * terlihat + jendela kecil) mengantre ID-nya di sini;
 * pengumpul tunggal menggabungkan maks 20 ID per permintaan
 * GET /api/sinopsis, menyimpan hasilnya di cache memori
 * (state, hero/intip ikut terisi) + disk per ID, dan Detail
 * memakainya seketika sambil tetap mengambil Detail segar
 * untuk episode/status. Teks hanya English (gerbang isi
 * Sinopsis.kt), ID absen dicatat negatif per versi katalog
 * supaya tidak diminta berulang, antrean dibatasi supaya
 * gulir cepat tidak membanjiri jaringan. Hemat data:
 * batch maks 10 dan jeda lebih panjang.
 */
object SinopsisPrefetch {
    /** Teks English per ID yang sudah siap tampil. */
    val siap = mutableStateMapOf<Int, String>()

    private val lingkup =
        CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val kunci = Any()
    private val antrean = LinkedHashSet<Int>()
    private val berjalan = HashSet<Int>()
    private val negatifVersi = HashMap<Int, Int>()
    private var pengumpulJalan = false
    private var diskDimuat = false
    private var versiDisk = 0

    private const val MAKS_ANTRE = 200
    private const val MAKS_DISK = 1500

    fun cache(id: Int): String? {
        muatDisk()
        return siap[id]
    }

    /** Antre judul yang sinopsis katalognya belum English. */
    fun antre(judul: Judul) {
        if (judul.id <= 0 || sinopsisEnglish(judul) != null) return
        antreId(judul.id)
    }

    fun antreId(id: Int) {
        if (id <= 0) return
        muatDisk()
        synchronized(kunci) {
            if (siap.containsKey(id) || id in berjalan) return
            if (negatifVersi[id] == Katalog.versiKatalog &&
                Katalog.versiKatalog > 0) return
            // Yang baru diminta (sedang di layar) pindah ke ujung
            // antrean dan diambil paling dulu.
            antrean.remove(id)
            antrean.add(id)
            while (antrean.size > MAKS_ANTRE) {
                antrean.remove(antrean.first())
            }
            if (pengumpulJalan) return
            pengumpulJalan = true
        }
        lingkup.launch { kumpulkan() }
    }

    /** Catat teks English terbukti (mis. dari Detail segar). */
    fun catat(id: Int, teks: String?) {
        val bersih = teks?.let { sinopsisDetailEnglish(it, "en") }
            ?: return
        if (id <= 0) return
        siap[id] = bersih
        simpanDiskTertunda()
    }

    private suspend fun kumpulkan() {
        try {
            while (true) {
                val hemat = Katalog.konteksAplikasi()
                    ?.let { HematData.kebijakan(it).hemat } ?: false
                delay(if (hemat) 900 else 100)
                val batch: List<Int>
                synchronized(kunci) {
                    if (antrean.isEmpty()) {
                        pengumpulJalan = false
                        return
                    }
                    batch = antrean.toList()
                        .takeLast(if (hemat) 10 else 20).asReversed()
                    antrean.removeAll(batch.toSet())
                    berjalan.addAll(batch)
                }
                ambilBatch(batch)
                synchronized(kunci) { berjalan.removeAll(batch.toSet()) }
            }
        } catch (e: Exception) {
            synchronized(kunci) { pengumpulJalan = false }
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    private suspend fun ambilBatch(batch: List<Int>) {
        val cepat = Katalog.http.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS).build()
        for (basis in Katalog.urutanBasis()) {
            val hasil = cobaBatal {
                cepat.newCall(Request.Builder()
                    .url("$basis/sinopsis?id=" +
                        batch.joinToString(",")).build())
                    .batalBisa { r ->
                        if (!r.isSuccessful) return@batalBisa null
                        uraiSinopsisBatch(r.body?.string() ?: "", batch)
                    }
            }.getOrNull() ?: continue
            Katalog.catatBasisAktif(basis)
            val versi = hasil.second
            for (id in batch) {
                val teks = hasil.first[id]
                if (teks != null) {
                    siap[id] = teks
                } else if (versi > 0) {
                    synchronized(kunci) { negatifVersi[id] = versi }
                }
            }
            if (versi > 0) versiDisk = versi
            simpanDiskTertunda()
            return
        }
    }

    // --- Cache disk: filesDir/sinopsis-cache.json ---
    // {versi, entri:{id:teks}} maks 300 entri, tulis atomik.

    private fun berkasDisk(): File? =
        Katalog.konteksAplikasi()?.let {
            File(it.filesDir, "sinopsis-cache.json")
        }

    private fun muatDisk() {
        // Ditandai termuat hanya bila konteks sudah ada; kalau
        // tidak, cache disk terlewat seumur proses lalu tertimpa.
        val berkas = synchronized(kunci) {
            if (diskDimuat) return
            val b = berkasDisk() ?: return
            diskDimuat = true
            b
        }
        runCatching {
            if (!berkas.isFile) return
            val o = JSONObject(berkas.readText())
            versiDisk = o.optInt("versi")
            val entri = o.optJSONObject("entri") ?: return
            val kunciId = entri.keys()
            while (kunciId.hasNext()) {
                val k = kunciId.next()
                val id = k.toIntOrNull() ?: continue
                sinopsisDetailEnglish(entri.optString(k), "en")
                    ?.let { siap[id] = it }
            }
        }
    }

    @Volatile private var simpanTerjadwal = false

    private fun simpanDiskTertunda() {
        synchronized(kunci) {
            if (simpanTerjadwal) return
            simpanTerjadwal = true
        }
        lingkup.launch {
            delay(2_000)
            synchronized(kunci) { simpanTerjadwal = false }
            val berkas = berkasDisk() ?: return@launch
            runCatching {
                val entri = JSONObject()
                for ((id, teks) in siap.entries.toList().takeLast(MAKS_DISK)) {
                    entri.put(id.toString(), teks)
                }
                val isi = JSONObject()
                    .put("versi", versiDisk)
                    .put("entri", entri).toString()
                val tmp = File(berkas.parentFile,
                    "sinopsis-cache.tmp")
                tmp.writeText(isi)
                tmp.renameTo(berkas)
            }
        }
    }
}
