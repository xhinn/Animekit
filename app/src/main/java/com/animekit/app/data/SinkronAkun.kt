package com.animekit.app.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Sinkron progres akun (pola Animeko ditulis ulang mandiri):
 * posisi per episode, episode selesai, dan daftar tontonan
 * tersimpan di satu dokumen Firestore milik pengguna sendiri.
 *
 * Hemat kuota Spark: satu baca + satu tulis per putaran
 * sinkron, tulisan digabung (debounce 45 detik) walau posisi
 * disimpan lokal tiap 5 detik. Antrean offline: perubahan
 * ditandai kotor di HP dan cache persisten Firestore ikut
 * mengantre; putaran berikut sesudah jaringan pulih
 * mengirimnya. Konflik antar perangkat: entri berwaktu
 * terbaru menang per episode/judul, hapus memakai batu nisan
 * berwaktu supaya tidak bangkit lagi dari perangkat lain.
 * Tamu tetap lokal penuh; saat login, lokal dan akun
 * digabung (union terbaru) tanpa ada yang hilang.
 */
data class EntriProgresSinkron(
    val progres: Progres?,
    val waktu: Long,
)

data class EntriFavoritSinkron(
    val aktif: Boolean,
    val waktu: Long,
)

/** Gabung progres lokal+jauh: terbaru menang per episode. */
fun gabungProgresSinkron(
    lokal: Map<String, EntriProgresSinkron>,
    jauh: Map<String, EntriProgresSinkron>,
): Map<String, EntriProgresSinkron> {
    val hasil = lokal.toMutableMap()
    jauh.forEach { (kunci, entri) ->
        val kini = hasil[kunci]
        hasil[kunci] = when {
            kini == null -> entri
            entri.waktu > kini.waktu -> entri
            entri.waktu < kini.waktu -> kini
            // Seri waktu: yang selesai / posisi lebih jauh menang,
            // batu nisan kalah dari progres nyata pada waktu sama.
            kini.progres == null -> entri
            entri.progres == null -> kini
            tamatProgres(entri.progres.posisi, entri.progres.durasi) &&
                !tamatProgres(kini.progres.posisi, kini.progres.durasi) -> entri
            entri.progres.posisi > kini.progres.posisi -> entri
            else -> kini
        }
    }
    // Batu nisan judul "id:*" menimpa episode judul itu yang
    // lebih tua, termasuk episode yang hanya ada di jauh.
    hasil.filterKeys { it.endsWith(":*") }.forEach { (kunci, nisan) ->
        val id = kunci.removeSuffix(":*")
        hasil.keys.filter {
            it != kunci && it.substringBefore(':') == id &&
                (hasil[it]?.waktu ?: 0) < nisan.waktu
        }.forEach { hasil[it] = EntriProgresSinkron(null, nisan.waktu) }
    }
    // Pangkas 200 entri terbaru (termasuk batu nisan).
    return hasil.entries.sortedByDescending { it.value.waktu }
        .take(200).associate { it.key to it.value }
}

/** Gabung daftar tontonan: terbaru menang per judul. */
fun gabungFavoritSinkron(
    lokal: Map<Int, EntriFavoritSinkron>,
    jauh: Map<Int, EntriFavoritSinkron>,
): Map<Int, EntriFavoritSinkron> {
    val hasil = lokal.toMutableMap()
    jauh.forEach { (id, entri) ->
        val kini = hasil[id]
        if (kini == null || entri.waktu > kini.waktu ||
            (entri.waktu == kini.waktu && entri.aktif && !kini.aktif)
        ) hasil[id] = entri
    }
    return hasil.entries.sortedByDescending { it.value.waktu }
        .take(500).associate { it.key to it.value }
}

object SinkronAkun {
    private val ruang = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pekerjaanTunda: Job? = null
    private var uidTerakhir: String? = null
    @Volatile private var sedangSinkron = false

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("sinkronAkun", Context.MODE_PRIVATE)

    /** Mulai mengamati sesi; login/ganti akun = sinkron sekali. */
    fun mulai(ctx: Context) {
        val aplikasi = ctx.applicationContext
        runCatching {
            MasukGoogle.pastikan(aplikasi)
            FirebaseAuth.getInstance().addAuthStateListener { auth ->
                val uid = auth.currentUser?.uid
                // Pisahkan data lokal dulu, sebelum layar/sinkron membacanya.
                if (uid.orEmpty() != PisahAkun.pemilik(aplikasi)) batal()
                PisahAkun.ganti(aplikasi, uid.orEmpty())
                if (uid != null && uid != uidTerakhir) {
                    uidTerakhir = uid
                    ruang.launch { sinkronSekarang(aplikasi) }
                } else if (uid == null) {
                    uidTerakhir = null
                }
            }
        }
    }

    /** Batalkan kiriman tertunda (ganti/hapus akun). */
    fun batal() { pekerjaanTunda?.cancel() }

    // ---- Catatan perubahan lokal (antrean offline) ----

    private fun tandaiKotor(ctx: Context) {
        prefs(ctx).edit().putBoolean("kotor", true).apply()
        jadwalkan(ctx)
    }

    fun catatProgres(ctx: Context) = tandaiKotor(ctx)

    fun catatHapusProgres(ctx: Context, id: Int, episode: Int?) {
        val p = prefs(ctx)
        val nisan = JSONObject(p.getString("nisanProgres", "{}") ?: "{}")
        val kini = System.currentTimeMillis()
        if (episode != null) {
            nisan.put(Simpanan.kunciProgres(id, episode), kini)
        } else {
            // Hapus semua episode judul: nisan per episode yang
            // dikenal lokal + penanda judul untuk episode jauh.
            nisan.put("$id:*", kini)
        }
        p.edit().putString("nisanProgres", nisan.toString()).apply()
        tandaiKotor(ctx)
    }

    fun catatFavorit(ctx: Context, id: Int, aktif: Boolean) {
        val p = prefs(ctx)
        val waktu = JSONObject(p.getString("favoritWaktu", "{}") ?: "{}")
        waktu.put(id.toString(), JSONObject()
            .put("aktif", aktif)
            .put("waktu", System.currentTimeMillis()))
        p.edit().putString("favoritWaktu", waktu.toString()).apply()
        tandaiKotor(ctx)
    }

    /** Gabung tulisan: posisi disimpan tiap 5 detik, kirim
     *  paling cepat 45 detik sesudah perubahan terakhir. */
    private fun jadwalkan(ctx: Context) {
        val aplikasi = ctx.applicationContext
        pekerjaanTunda?.cancel()
        pekerjaanTunda = ruang.launch {
            delay(45_000)
            sinkronSekarang(aplikasi)
        }
    }

    // ---- Keadaan lokal sebagai entri sinkron ----

    private fun progresLokal(ctx: Context): Map<String, EntriProgresSinkron> {
        val hasil = mutableMapOf<String, EntriProgresSinkron>()
        Simpanan.semuaProgresUntukSinkron(ctx).forEach { pr ->
            hasil[Simpanan.kunciProgres(pr.id, pr.episode)] =
                EntriProgresSinkron(pr, pr.waktu)
        }
        val nisan = JSONObject(
            prefs(ctx).getString("nisanProgres", "{}") ?: "{}")
        nisan.keys().forEach { kunci ->
            val waktu = nisan.optLong(kunci)
            if (waktu <= 0) return@forEach
            if (kunci.endsWith(":*")) {
                val id = kunci.removeSuffix(":*").toIntOrNull()
                    ?: return@forEach
                // Nisan judul menimpa episode jauh yang lebih tua.
                hasil.keys.filter {
                    it.substringBefore(':').toIntOrNull() == id
                }.forEach { k ->
                    if ((hasil[k]?.waktu ?: 0) < waktu)
                        hasil[k] = EntriProgresSinkron(null, waktu)
                }
                hasil[kunci] = EntriProgresSinkron(null, waktu)
            } else {
                val kini = hasil[kunci]
                if (kini == null || waktu > kini.waktu)
                    hasil[kunci] = EntriProgresSinkron(null, waktu)
            }
        }
        return hasil
    }

    private fun favoritLokal(ctx: Context): Map<Int, EntriFavoritSinkron> {
        val hasil = mutableMapOf<Int, EntriFavoritSinkron>()
        val waktu = JSONObject(
            prefs(ctx).getString("favoritWaktu", "{}") ?: "{}")
        waktu.keys().forEach { kunci ->
            val id = kunci.toIntOrNull() ?: return@forEach
            val o = waktu.optJSONObject(kunci) ?: return@forEach
            hasil[id] = EntriFavoritSinkron(
                o.optBoolean("aktif"), o.optLong("waktu"))
        }
        // Favorit lama tanpa catatan waktu: aktif waktu 0,
        // union saat login pertama, kalah dari nisan jauh.
        Simpanan.favorit(ctx).forEach { id ->
            if (id !in hasil) hasil[id] = EntriFavoritSinkron(true, 0L)
        }
        return hasil
    }

    // ---- Dokumen jauh ----

    private fun progresDariDokumen(
        mentah: Any?,
    ): Map<String, EntriProgresSinkron> {
        val peta = mentah as? Map<*, *> ?: return emptyMap()
        val hasil = mutableMapOf<String, EntriProgresSinkron>()
        peta.forEach { (k, v) ->
            val kunci = k as? String ?: return@forEach
            val o = v as? Map<*, *> ?: return@forEach
            val waktu = (o["waktu"] as? Number)?.toLong() ?: 0L
            if (o["hapus"] == true) {
                hasil[kunci] = EntriProgresSinkron(null, waktu)
                return@forEach
            }
            val id = (o["id"] as? Number)?.toInt() ?: return@forEach
            val ep = (o["ep"] as? Number)?.toInt() ?: return@forEach
            if (id <= 0 || ep <= 0) return@forEach
            hasil[kunci] = EntriProgresSinkron(
                Progres(id, ep,
                    (o["pos"] as? Number)?.toLong() ?: 0L,
                    (o["dur"] as? Number)?.toLong() ?: 0L,
                    o["judul"] as? String ?: "",
                    o["poster"] as? String ?: "",
                    waktu),
                waktu)
        }
        return hasil
    }

    private fun favoritDariDokumen(
        mentah: Any?,
    ): Map<Int, EntriFavoritSinkron> {
        val peta = mentah as? Map<*, *> ?: return emptyMap()
        val hasil = mutableMapOf<Int, EntriFavoritSinkron>()
        peta.forEach { (k, v) ->
            val id = (k as? String)?.toIntOrNull() ?: return@forEach
            val o = v as? Map<*, *> ?: return@forEach
            hasil[id] = EntriFavoritSinkron(
                o["aktif"] == true,
                (o["waktu"] as? Number)?.toLong() ?: 0L)
        }
        return hasil
    }

    private fun dokumenDari(
        progres: Map<String, EntriProgresSinkron>,
        favorit: Map<Int, EntriFavoritSinkron>,
    ): Map<String, Any> = mapOf(
        "progres" to progres.mapValues { (_, e) ->
            val pr = e.progres
            if (pr == null) mapOf("hapus" to true, "waktu" to e.waktu)
            else mapOf(
                // Long: Firestore mengembalikan Long, Int selalu dianggap beda.
                "id" to pr.id.toLong(), "ep" to pr.episode.toLong(),
                "pos" to pr.posisi, "dur" to pr.durasi,
                "judul" to pr.judul.take(200),
                "poster" to pr.poster.take(500),
                "selesai" to tamatProgres(pr.posisi, pr.durasi),
                "waktu" to e.waktu)
        },
        "favorit" to favorit.mapKeys { it.key.toString() }
            .mapValues { (_, e) ->
                mapOf("aktif" to e.aktif, "waktu" to e.waktu)
            },
        "diperbarui" to System.currentTimeMillis(),
    )

    /**
     * Satu putaran: baca dokumen akun, gabung dengan lokal
     * (terbaru menang), terapkan hasil ke lokal, tulis balik
     * hanya bila gabungan berbeda dari dokumen jauh atau ada
     * perubahan lokal kotor. Gagal jaringan = tetap kotor,
     * dicoba lagi putaran berikutnya; lokal tidak disentuh
     * sebelum gabungan utuh.
     */
    suspend fun sinkronSekarang(ctx: Context) {
        if (sedangSinkron) return
        val pengguna = runCatching {
            MasukGoogle.pastikan(ctx)
            FirebaseAuth.getInstance().currentUser
        }.getOrNull() ?: return
        if (!pengguna.isEmailVerified) return
        sedangSinkron = true
        try {
            val dokumen = FirebaseFirestore.getInstance()
                .collection("pengguna").document(pengguna.uid)
                .collection("sinkron").document("utama")
            val jauh = dokumen.get().tungguHasil()
            // Akun berganti selagi membaca: jangan campur data.
            val (kotor, isiBaru) = synchronized(PisahAkun) {
                if (PisahAkun.pemilik(ctx) != pengguna.uid) return
                val progresGabung = gabungProgresSinkron(
                    progresLokal(ctx),
                    progresDariDokumen(jauh.get("progres")))
                val favoritGabung = gabungFavoritSinkron(
                    favoritLokal(ctx),
                    favoritDariDokumen(jauh.get("favorit")))
                // Terapkan ke lokal: progres nyata + favorit aktif.
                Simpanan.terapkanHasilSinkron(ctx,
                    progresGabung.values.mapNotNull { it.progres },
                    favoritGabung.filterValues { it.aktif }.keys)
                // Simpan nisan + waktu favorit hasil gabungan lokal
                // supaya hapus dari perangkat lain tidak bangkit.
                val nisan = JSONObject()
                progresGabung.forEach { (kunci, e) ->
                    if (e.progres == null) nisan.put(kunci, e.waktu)
                }
                val favWaktu = JSONObject()
                favoritGabung.forEach { (id, e) ->
                    favWaktu.put(id.toString(), JSONObject()
                        .put("aktif", e.aktif).put("waktu", e.waktu))
                }
                prefs(ctx).edit()
                    .putString("nisanProgres", nisan.toString())
                    .putString("favoritWaktu", favWaktu.toString())
                    .apply()
                val kotor = prefs(ctx).getBoolean("kotor", false)
                val isiBaru = dokumenDari(progresGabung, favoritGabung)
                kotor to isiBaru
            }
            if (kotor || !jauh.exists() ||
                jauh.get("progres") != isiBaru["progres"] ||
                jauh.get("favorit") != isiBaru["favorit"]
            ) {
                // Ganti isi field utuh: merge() biasa menyisakan "hapus"
                // lama dan entri yang sudah dipangkas.
                dokumen.set(isiBaru, SetOptions.mergeFields(
                    "progres", "favorit", "diperbarui")).tungguHasil()
            }
            prefs(ctx).edit().putBoolean("kotor", false).apply()
        } catch (e: Exception) {
            // Offline/ditolak: antrean kotor tetap, lokal utuh.
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            sedangSinkron = false
            // Akun berganti selagi sinkron: jalankan untuk akun baru.
            val kini = PisahAkun.pemilik(ctx)
            if (kini.isNotEmpty() && kini != pengguna.uid)
                ruang.launch { sinkronSekarang(ctx) }
        }
    }
}
