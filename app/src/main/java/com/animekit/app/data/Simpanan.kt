package com.animekit.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import org.json.JSONObject
import java.util.Locale

data class Progres(val id: Int, val episode: Int, val posisi: Long, val durasi: Long, val judul: String, val poster: String, val waktu: Long = 0L)

object Simpanan {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("animekit", Context.MODE_PRIVATE)

    fun favorit(ctx: Context): Set<Int> =
        prefs(ctx).getStringSet("favorit", emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

    fun ubahFavorit(ctx: Context, id: Int): Boolean {
        val kini = favorit(ctx).toMutableSet()
        val masuk = if (id in kini) { kini.remove(id); false } else { kini.add(id); true }
        prefs(ctx).edit().putStringSet("favorit", kini.map { it.toString() }.toSet()).apply()
        SinkronAkun.catatFavorit(ctx, id, masuk)
        return masuk
    }

    /** Judul yang diminta diingatkan saat episode pertamanya
     *  terbukti tersedia (Ingatkan Saya di Detail). Tersimpan
     *  lokal; pekerja cek episode berkala yang mengabari. */
    fun pengingat(ctx: Context): Set<Int> =
        prefs(ctx).getStringSet("pengingat", emptySet())
            ?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

    /** Pasang/lepas pengingat; mengembalikan keadaan akhir.
     *  Memasang juga memasukkan judul ke Daftar Saya supaya
     *  cek episode berkala existing ikut memeriksanya;
     *  melepas pengingat tidak menghapus Daftar Saya. */
    fun ubahPengingat(ctx: Context, id: Int, aktif: Boolean): Boolean {
        val kini = pengingat(ctx).toMutableSet()
        if (aktif) kini.add(id) else kini.remove(id)
        val sunting = prefs(ctx).edit()
            .putStringSet("pengingat", kini.map { it.toString() }.toSet())
        if (aktif) {
            val fav = favorit(ctx).toMutableSet()
            if (fav.add(id)) sunting.putStringSet(
                "favorit", fav.map { it.toString() }.toSet())
        }
        sunting.apply()
        if (aktif) SinkronAkun.catatFavorit(ctx, id, true)
        return aktif
    }

    // Naik tiap progres disimpan, supaya layar tujuan membaca ulang
    // walau pemutar baru menyimpan sesudah layar itu tersusun.
    var versiProgres by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun segarkanProgres() { versiProgres++ }

    /** Kunci progres per episode: "$id:$episode". */
    fun kunciProgres(id: Int, episode: Int): String = "$id:$episode"

    /**
     * Baca semua progres per episode, memigrasi kunci lama
     * "$id" (satu progres per judul) ke "$id:$episode" sekali
     * jalan. Entri rusak dilewati, bukan mematikan rail.
     */
    private fun semuaProgres(ctx: Context): List<Progres> {
        val mentah = JSONObject(
            prefs(ctx).getString("progres", "{}") ?: "{}")
        var berubah = false
        val hasil = mutableListOf<Progres>()
        val kunciLama = mutableListOf<String>()
        mentah.keys().forEach { kunci ->
            val o = mentah.optJSONObject(kunci) ?: return@forEach
            val id = o.optInt("id")
            val ep = o.optInt("ep", 1)
            if (id <= 0 || ep <= 0) return@forEach
            if (kunci != kunciProgres(id, ep)) {
                berubah = true
                kunciLama += kunci
            }
            hasil += Progres(id, ep, o.optLong("pos"),
                o.optLong("dur"), o.optString("judul"),
                o.optString("poster"), o.optLong("waktu"))
        }
        if (berubah) {
            val bersih = JSONObject()
            hasil.forEach { pr ->
                bersih.put(kunciProgres(pr.id, pr.episode),
                    progresKeJson(pr))
            }
            prefs(ctx).edit()
                .putString("progres", bersih.toString()).apply()
        }
        return hasil
    }

    private fun progresKeJson(p: Progres): JSONObject =
        JSONObject().put("id", p.id).put("ep", p.episode)
            .put("pos", p.posisi).put("dur", p.durasi)
            .put("judul", p.judul).put("poster", p.poster)
            .put("waktu", p.waktu)

    /** Simpan progres satu episode; pangkas 100 terbaru. */
    @Synchronized
    fun simpanProgres(ctx: Context, p: Progres) {
        val kini = p.copy(waktu = System.currentTimeMillis())
        val semua = (semuaProgres(ctx).filter {
            !(it.id == p.id && it.episode == p.episode)
        } + kini).sortedByDescending { it.waktu }.take(100)
        val o = JSONObject()
        semua.forEach {
            o.put(kunciProgres(it.id, it.episode),
                progresKeJson(it))
        }
        prefs(ctx).edit().putString("progres", o.toString())
            .putInt("terakhir", p.id).apply()
        versiProgres++
        SinkronAkun.catatProgres(ctx)
    }

    /**
     * Rail/Riwayat: satu kartu per judul, progres TERBARU
     * judul itu, urut terbaru dulu.
     */
    fun progres(ctx: Context): List<Progres> {
        val terakhir = prefs(ctx).getInt("terakhir", 0)
        return semuaProgres(ctx)
            .groupBy { it.id }
            .map { (_, daftar) ->
                daftar.maxByOrNull { it.waktu }!! }
            .sortedWith(compareByDescending<Progres> { it.waktu }
                .thenByDescending { it.id == terakhir })
    }

    /** Progres terbaru satu judul (Detail episode terakhir). */
    fun progresJudul(ctx: Context, id: Int): Progres? =
        semuaProgres(ctx).filter { it.id == id }
            .maxByOrNull { it.waktu }

    /** Progres persis satu episode, untuk resume. */
    fun progresEpisode(ctx: Context, id: Int,
                       episode: Int): Progres? =
        semuaProgres(ctx).firstOrNull {
            it.id == id && it.episode == episode }

    /** Reset progres satu episode (posisi kembali 0). */
    @Synchronized
    fun resetProgresEpisode(ctx: Context, id: Int, episode: Int) {
        val sisa = semuaProgres(ctx).filter {
            !(it.id == id && it.episode == episode) }
        val o = JSONObject()
        sisa.forEach {
            o.put(kunciProgres(it.id, it.episode),
                progresKeJson(it))
        }
        prefs(ctx).edit().putString("progres", o.toString())
            .apply()
        versiProgres++
        SinkronAkun.catatHapusProgres(ctx, id, episode)
    }

    /** Hapus semua progres satu judul. */
    fun hapusProgres(ctx: Context, id: Int) {
        val sisa = semuaProgres(ctx).filter { it.id != id }
        val o = JSONObject()
        sisa.forEach {
            o.put(kunciProgres(it.id, it.episode),
                progresKeJson(it))
        }
        prefs(ctx).edit().putString("progres", o.toString())
            .apply()
        versiProgres++
        SinkronAkun.catatHapusProgres(ctx, id, null)
    }

    /** Semua progres per episode untuk sinkron akun. */
    fun semuaProgresUntukSinkron(ctx: Context): List<Progres> =
        semuaProgres(ctx)

    /**
     * Terapkan hasil gabungan sinkron akun ke lokal tanpa
     * memicu catatan perubahan baru. Pangkas 100 terbaru.
     */
    fun terapkanHasilSinkron(ctx: Context, progres: List<Progres>,
                             favoritBaru: Set<Int>) {
        val urut = progres.sortedByDescending { it.waktu }.take(100)
        val o = JSONObject()
        urut.forEach {
            o.put(kunciProgres(it.id, it.episode), progresKeJson(it))
        }
        prefs(ctx).edit().putString("progres", o.toString())
            .putStringSet("favorit",
                favoritBaru.map { it.toString() }.toSet())
            .apply()
        versiProgres++
    }

    // Kecepatan putar persisten lintas episode/judul.
    fun kecepatanPutar(ctx: Context): Float {
        val v = prefs(ctx).getFloat("kecepatanPutar", 1f)
        return if (v in listOf(0.5f, 1f, 1.2f, 1.5f, 2f)) v
            else 1f
    }

    fun ubahKecepatanPutar(ctx: Context, kecepatan: Float) =
        prefs(ctx).edit().putFloat("kecepatanPutar",
            if (kecepatan in listOf(0.5f, 1f, 1.2f, 1.5f, 2f))
                kecepatan else 1f).apply()

    // Mode pelebaran layar video persisten; bawaan Pas.
    fun modeLayarVideo(ctx: Context): ModeLayarVideo =
        modeLayarDariKode(prefs(ctx).getInt("modeLayarVideo", 0))

    fun ubahModeLayarVideo(ctx: Context, mode: ModeLayarVideo) =
        prefs(ctx).edit()
            .putInt("modeLayarVideo", kodeModeLayar(mode)).apply()

    // Nilai bintang penonton (1-5) per judul, lokal di HP.
    fun nilai(ctx: Context, id: Int): Int = prefs(ctx).getInt("nilai:$id", 0)
    fun ubahNilai(ctx: Context, id: Int, bintang: Int) =
        prefs(ctx).edit().putInt("nilai:$id", bintang.coerceIn(0, 5)).apply()
    fun semuaNilai(ctx: Context): Map<Int, Int> =
        prefs(ctx).all.entries.mapNotNull { (k, v) ->
            if (k.startsWith("nilai:") && v is Int && v > 0)
                k.removePrefix("nilai:").toIntOrNull()?.let { it to v } else null
        }.toMap()

    fun pengaturan(ctx: Context, kunci: String, bawaan: Boolean = true): Boolean =
        prefs(ctx).getBoolean(kunci, bawaan)

    fun ubahPengaturan(ctx: Context, kunci: String, nilai: Boolean) =
        prefs(ctx).edit().putBoolean(kunci, nilai).apply()

    fun detikKetukGanda(ctx: Context): Int =
        prefs(ctx).getInt("detikKetukGanda", 10)

    fun ubahDetikKetukGanda(ctx: Context, detik: Int) =
        prefs(ctx).edit().putInt("detikKetukGanda", detik).apply()

    // Pilihan bahasa penonton, persisten lintas episode dan judul.
    // Audio: "ja" (Jepang, bawaan) atau "en" (dub Inggris).
    // Sub: kode bahasa ternormalisasi, bawaan "id"
    // (Bahasa Indonesia), atau "off" (mati).
    // Episode yang tidak punya pilihan tersimpan jatuh aman ke
    // Jepang + sub Bahasa Indonesia TANPA menghapus pilihan ini.
    fun bahasaAudio(ctx: Context): String =
        if (prefs(ctx).getString("bahasaAudio", "ja") == "en") "en" else "ja"

    fun ubahBahasaAudio(ctx: Context, kode: String) =
        prefs(ctx).edit()
            .putString("bahasaAudio", if (kode == "en") "en" else "ja").apply()

    /**
     * Set bahasa aplikasi standar global ringkas (perintah
     * pengguna: jangan ambil 63 bahasa CloudStream):
     * Ikuti Sistem + 11 bahasa BCP 47. Bahasa sistem di luar
     * set jatuh konsisten ke English. Arab RTL didukung
     * supportsRtl + layout Compose start/end.
     */
    val BAHASA_GLOBAL = listOf(
        "en", "id", "es", "pt", "fr", "de",
        "ja", "ko", "zh-Hans", "hi", "ar")

    fun bahasaAplikasi(ctx: Context): String {
        // Belum memilih = otomatis: bahasa HP bila tersedia di
        // aplikasi, selain itu English. Hasilnya selalu kode yang
        // ada di daftar, jadi tidak perlu opsi "Ikuti Sistem".
        val v = prefs(ctx).getString("bahasaAplikasi", null)
        return if (v != null && v in BAHASA_GLOBAL) v
            else kodeLocaleAplikasi("sistem", bahasaHp(ctx))
    }

    /** Pilihan tersimpan untuk layar Bahasa; belum memilih = "sistem" (Otomatis). */
    fun pilihanBahasaAplikasi(ctx: Context): String =
        prefs(ctx).getString("bahasaAplikasi", null)
            ?.takeIf { it in BAHASA_GLOBAL } ?: "sistem"

    fun ubahBahasaAplikasi(ctx: Context, kode: String) {
        val nilai = if (kode == "sistem" || kode in BAHASA_GLOBAL)
            kode else "sistem"
        prefs(ctx).edit().putString("bahasaAplikasi", nilai).apply()
        // Bahasa per-aplikasi Android 13+: sinkron ke pengaturan
        // sistem; kosong berarti ikuti bahasa HP.
        if (Build.VERSION.SDK_INT >= 33) runCatching {
            val manajer = ctx.getSystemService(
                android.app.LocaleManager::class.java)
            manajer?.applicationLocales = if (nilai == "sistem")
                LocaleList.getEmptyLocaleList()
            else LocaleList.forLanguageTags(nilai)
        }
    }

    /** Kode locale efektif BCP 47: pilihan eksplisit dalam set
     *  menang; Ikuti Sistem mengikuti bahasa HP bila dalam set
     *  (in->id, zh->zh-Hans), di luar set jatuh ke English. */
    fun kodeLocaleAplikasi(pilihan: String,
                           bahasaSistem: String): String {
        if (pilihan in BAHASA_GLOBAL) return pilihan
        val sistem = when (bahasaSistem) {
            "in" -> "id"
            "zh" -> "zh-Hans"
            else -> bahasaSistem
        }
        return if (sistem in BAHASA_GLOBAL) sistem else "en"
    }

    /** Bahasa HP asli. Konfigurasi aplikasi tidak dipakai karena
     *  Android bisa memindahkan bahasa cadangan (mis. English) ke
     *  urutan pertama. Android 13+: pilihan bahasa per-aplikasi di
     *  pengaturan HP tetap dihormati. */
    private fun bahasaHp(ctx: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val manajer = ctx.getSystemService(
                android.app.LocaleManager::class.java)
            if (manajer != null) {
                val perAplikasi = manajer.applicationLocales
                val daftar = if (perAplikasi.isEmpty) manajer.systemLocales
                    else perAplikasi
                if (!daftar.isEmpty) return daftar[0].language
            }
        }
        return android.content.res.Resources.getSystem()
            .configuration.locales[0].language
    }

    /** Locale efektif aplikasi sesudah fallback English. */
    fun localeAplikasi(ctx: Context): Locale =
        Locale.forLanguageTag(kodeLocaleAplikasi(
            bahasaAplikasi(ctx), bahasaHp(ctx)))

    /** Bungkus konteks dengan locale pilihan (Android lama). */
    fun konteksBahasa(ctx: Context): Context {
        val locale = localeAplikasi(ctx)
        Locale.setDefault(locale)
        val konfigurasi = Configuration(ctx.resources.configuration)
        konfigurasi.setLocale(locale)
        konfigurasi.setLocales(LocaleList(locale))
        return ctx.createConfigurationContext(konfigurasi)
    }

    /**
     * Pilihan sub bawaan apa adanya: "sistem" bila penonton
     * belum pernah memilih eksplisit, selain itu pilihan lama
     * dihormati persis ("id"/"en"/"off"/kode lain).
     */
    fun pilihanBahasaSub(ctx: Context): String {
        // Sekali saja: "id" lama kebanyakan ditulis otomatis oleh
        // tombol Terapkan pemutar, kembalikan ke Ikuti Sistem.
        val p = prefs(ctx)
        if (!p.getBoolean("subMigrasiSistem", false)) {
            val e = p.edit().putBoolean("subMigrasiSistem", true)
            if (p.getString("bahasaSub", null) == "id") e.remove("bahasaSub")
            e.apply()
        }
        return pilihanSubDari(
            prefs(ctx).getString("bahasaSub", null),
            prefs(ctx).getString("subUntukBahasa", null),
            bahasaAplikasi(ctx))
    }

    /**
     * Pilihan sub mentah dari simpanan. "sistem" tersimpan =
     * ikut bahasa aplikasi, BUKAN kode bahasa: normalisasi
     * kode mengembalikan null untuknya dan dulu jatuh ke "id"
     * (akar sub Indonesia saat aplikasi Spanyol 2026-12-29:
     * ganti bahasa di Pengaturan menulis "sistem" berstempel
     * bahasa baru, lalu terbaca Indonesia). Pilihan eksplisit
     * hanya berlaku untuk bahasa aplikasi saat ia dibuat;
     * bahasa berganti = kembali ikut bahasa aplikasi.
     * "Mati" tetap dihormati lintas bahasa.
     */
    fun pilihanSubDari(tersimpan: String?, subUntukBahasa: String?,
                       bahasaAplikasi: String): String {
        if (tersimpan == null || tersimpan == "sistem") return "sistem"
        if (tersimpan == "off") return "off"
        if (subUntukBahasa != bahasaAplikasi) return "sistem"
        return normalisasiKodeBahasa(tersimpan) ?: "sistem"
    }

    /**
     * Sub efektif: "sistem" mengikuti bahasa aplikasi (id, en, ja,
     * zh, dst). Tanpa trek asli, pemutar menerjemahkan di HP atau
     * jatuh ke Indonesia.
     */
    fun bahasaSub(ctx: Context): String {
        val pilihan = pilihanBahasaSub(ctx)
        return bahasaSubEfektif(pilihan, bahasaAplikasi(ctx))
    }

    /** Sub efektif dari pilihan + bahasa aplikasi efektif:
     *  "sistem" mengikuti bahasa aplikasi apa adanya (11
     *  bahasa global), bukan jatuh ke Indonesia. */
    fun bahasaSubEfektif(pilihan: String,
                         bahasaAplikasi: String): String =
        if (pilihan != "sistem") pilihan
        else kodeLocaleAplikasi(bahasaAplikasi, bahasaAplikasi)
            .substringBefore('-')

    fun ubahBahasaSub(ctx: Context, kode: String) =
        prefs(ctx).edit().putBoolean("subMigrasiSistem", true)
            .putString("subUntukBahasa", bahasaAplikasi(ctx))
            .putString("bahasaSub",
            when (kode) {
                "sistem" -> "sistem"
                "off" -> "off"
                else -> normalisasiKodeBahasa(kode) ?: "id"
            }).apply()

    // Mode kualitas pemutar, persisten lintas episode/judul:
    // 0 = Otomatis adaptif (bawaan, mengikuti jaringan),
    // 1080/720/480/360 = manual terkunci sampai penonton kembali
    // memilih Otomatis. Simpanan lama 720p manual dari zaman
    // kunci-720 dimigrasikan SEKALI ke Otomatis (perintah
    // pengguna 2026-12-23); pilihan manual sesudah migrasi
    // dihormati, termasuk 720p lagi.
    fun modeKualitas(ctx: Context): Int {
        val p = prefs(ctx)
        val sudahMigrasi = p.getBoolean("kualitasMigrasiOtomatis", false)
        val tersimpan = when {
            p.contains("modeKualitas") -> p.getInt("modeKualitas", 0)
            // Kunci lama bila pernah ada dari versi percobaan.
            p.contains("kualitasPilih") -> p.getInt("kualitasPilih", 0)
            p.contains("kualitas") -> p.getInt("kualitas", 0)
            else -> null
        }
        val mode = com.animekit.app.pemutar.Kualitas
            .migrasiMode(tersimpan, sudahMigrasi)
        if (!sudahMigrasi || tersimpan != mode) p.edit()
            .putInt("modeKualitas", mode)
            .putBoolean("kualitasMigrasiOtomatis", true).apply()
        return mode
    }

    fun ubahModeKualitas(ctx: Context, mode: Int) =
        prefs(ctx).edit()
            .putInt("modeKualitas",
                if (mode in listOf(1080, 720, 480, 360)) mode else 0)
            .putBoolean("kualitasMigrasiOtomatis", true).apply()

    // Batas kualitas Otomatis per jenis jaringan, pilihan
    // penonton: 0 = tanpa batas, 1080/720/480/360 = ember maks
    // Otomatis di jaringan itu. Pilihan manual di pemutar
    // tidak diubah batas ini (manual persis). Bawaan tanpa
    // batas di kedua jaringan: tidak mengunci kualitas
    // diam-diam; Otomatis tetap adaptif di bawah batas.
    fun batasKualitasJaringan(ctx: Context, wifi: Boolean): Int {
        val v = prefs(ctx).getInt(
            if (wifi) "batasKualitasWifi" else "batasKualitasSelular",
            // Bawaan Wi-Fi Otomatis, seluler 720p; pilihan penonton
            // tetap dihormati.
            if (wifi) 0 else 720)
        return if (v in listOf(1080, 720, 480, 360)) v else 0
    }

    fun ubahBatasKualitasJaringan(ctx: Context, wifi: Boolean,
                                  batas: Int) =
        prefs(ctx).edit().putInt(
            if (wifi) "batasKualitasWifi" else "batasKualitasSelular",
            if (batas in listOf(1080, 720, 480, 360)) batas else 0).apply()

    // Kualitas unduhan pilihan penonton, tidak dikunci 720p:
    // 0 (Otomatis)/360/480/720/1080 (bawaan), pilihan diingat.
    fun kualitasUnduhan(ctx: Context): Int {
        // Sekali saja: 720 lama ditulis otomatis oleh dialog unduh,
        // kembalikan ke Otomatis.
        val p = prefs(ctx)
        if (!p.getBoolean("unduhMigrasiOtomatis", false)) {
            val e = p.edit().putBoolean("unduhMigrasiOtomatis", true)
            if (p.getInt("kualitasUnduhan", 0) == 720)
                e.remove("kualitasUnduhan")
            e.apply()
        }
        val v = p.getInt("kualitasUnduhan", 1080)
        // Pilihan "Otomatis" lama (0) dibaca sebagai 1080p.
        return if (v in listOf(360, 480, 720, 1080)) v else 1080
    }

    fun ubahKualitasUnduhan(ctx: Context, kualitas: Int) =
        prefs(ctx).edit().putBoolean("unduhMigrasiOtomatis", true)
            .putInt("kualitasUnduhan",
                if (kualitas in listOf(360, 480, 720, 1080)) kualitas else 0)
            .apply()

    /** Otomatis: tertinggi yang tersedia di bawah batas jaringan.
     *  Tanpa batas, Wi-Fi sampai 1080p dan seluler sampai 720p. */
    fun kualitasUnduhOtomatis(tersedia: Set<Int>, wifi: Boolean,
                              batas: Int): Int {
        val plafon = if (batas > 0) batas else if (wifi) 1080 else 720
        return tersedia.filter { it <= plafon }.maxOrNull()
            ?: tersedia.minOrNull() ?: plafon
    }

    // Sakelar "hanya Wi-Fi" sudah dihapus: nilai lama yang tersimpan
    // diabaikan supaya unduhan tidak tertahan tanpa cara mematikannya.
    fun wifiSajaUnduhan(ctx: Context): Boolean = false

    // Folder tujuan unduhan pilihan penonton lewat Storage Access
    // Framework: yang disimpan hanya URI pohon + nama tampilnya,
    // izinnya izin URI persisten dari pemilih folder Android.
    // Kosong = folder khusus aplikasi seperti sebelumnya.
    fun folderUnduhanUri(ctx: Context): String =
        prefs(ctx).getString("folderUnduhanUri", "") ?: ""

    fun namaFolderUnduhan(ctx: Context): String =
        prefs(ctx).getString("folderUnduhanNama", "") ?: ""

    // Pilihan subtitel unduhan: "id+en" bawaan, "id", "en",
    // atau "off" tanpa sub. Terakhir dipilih diingat.
    fun pilihanSubUnduhan(ctx: Context): String {
        val v = prefs(ctx).getString("pilihanSubUnduhan", "") ?: ""
        return if (v in listOf("id+en", "id", "en", "off")) v
        else if (bahasaSub(ctx) == "off") "off" else "id+en"
    }

    fun ubahPilihanSubUnduhan(ctx: Context, nilai: String) =
        prefs(ctx).edit().putString("pilihanSubUnduhan",
            if (nilai in listOf("id+en", "id", "en", "off")) nilai
            else "id+en").apply()

    fun ubahFolderUnduhan(ctx: Context, uri: String, nama: String) =
        prefs(ctx).edit().putString("folderUnduhanUri", uri)
            .putString("folderUnduhanNama", nama).apply()

    // Kesehatan host lokal (pola QoE Media3 PlaybackStatsListener):
    // host yang terbukti gagal di jaringan HP ini dicatat di HP saja,
    // tidak dikirim ke mana pun. Skor -6..6; sukses +1, gagal -2.
    // Catatan lebih dari 14 hari dianggap basi (host bisa pulih).
    fun catatHost(ctx: Context, host: String, sukses: Boolean) {
        if (host.isBlank()) return
        val kini = skorHost(ctx, host) + if (sukses) 1f else -2f
        prefs(ctx).edit()
            .putFloat("host:$host", kini.coerceIn(-6f, 6f))
            .putLong("hostw:$host", System.currentTimeMillis()).apply()
    }

    fun skorHost(ctx: Context, host: String): Float {
        val p = prefs(ctx)
        val umur = System.currentTimeMillis() - p.getLong("hostw:$host", 0L)
        if (umur > 14L * 24 * 3600 * 1000) return 0f
        return p.getFloat("host:$host", 0f)
    }

    // Kecepatan unduh terakhir (bit/dtk) per jenis jaringan ("wifi" /
    // "selular"): jadi tebakan awal ABR di sesi berikut, jadi segmen
    // pertama tidak salah ukuran. Catatan lebih dari 12 jam dianggap basi
    // (pindah tempat/sinyal).
    fun simpanBandwidth(ctx: Context, jenis: String, bps: Long) {
        if (bps <= 0) return
        prefs(ctx).edit().putLong("bw:$jenis", bps)
            .putLong("bww:$jenis", System.currentTimeMillis()).apply()
    }

    fun bandwidthTerakhir(ctx: Context, jenis: String): Long {
        val p = prefs(ctx)
        val umur = System.currentTimeMillis() - p.getLong("bww:$jenis", 0L)
        if (umur > 12L * 3600 * 1000) return 0L
        return p.getLong("bw:$jenis", 0L)
    }

    // Latensi penyedia sumber (ms sampai calon bersih tiba), rata-rata
    // bergerak. Dipakai mengurutkan calon dan menentukan "pintu cepat"
    // dari ukuran nyata di HP ini, bukan tebakan tetap. Baru dipercaya
    // sesudah 2 sampel; catatan lebih dari 14 hari dianggap basi.
    fun catatLatensi(ctx: Context, penyedia: String, ms: Long) {
        if (penyedia.isBlank() || ms <= 0) return
        val p = prefs(ctx)
        val lama = p.getLong("lat:$penyedia", 0L)
        val n = p.getInt("latn:$penyedia", 0)
        val baru = if (lama <= 0L) ms else (lama * 6 + ms * 4) / 10
        p.edit().putLong("lat:$penyedia", baru).putInt("latn:$penyedia", n + 1)
            .putLong("latw:$penyedia", System.currentTimeMillis()).apply()
    }

    /** 0 = belum ada ukuran yang cukup. */
    fun latensi(ctx: Context, penyedia: String): Long {
        val p = prefs(ctx)
        if (p.getInt("latn:$penyedia", 0) < 2) return 0L
        val umur = System.currentTimeMillis() - p.getLong("latw:$penyedia", 0L)
        if (umur > 14L * 24 * 3600 * 1000) return 0L
        return p.getLong("lat:$penyedia", 0L)
    }

    // Host terbukti gagal berulang (skor <= -3) turun ke belakang
    // antrean calon, urutan lain tidak diubah: calon bersih/selaras
    // tercepat tetap pertama, dub tetap sesudah sub. Skor hanya
    // mengurutkan, tidak pernah melewati gerbang bersih/selaras.
    fun urutSehat(ctx: Context, calon: List<Calon>): List<Calon> {
        if (calon.size < 2) return calon
        fun buruk(c: Calon): Boolean {
            val host = runCatching { java.net.URI(c.url).host }.getOrNull()
                ?: return false
            return skorHost(ctx, host) <= -3f
        }
        if (calon.none(::buruk)) return calon
        return calon.sortedWith(compareBy({ it.dub }, { buruk(it) }))
    }
}

