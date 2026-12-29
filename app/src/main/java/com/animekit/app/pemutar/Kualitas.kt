package com.animekit.app.pemutar

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.animekit.app.data.Calon

/**
 * Kualitas dilebur dari SEMUA sumber (perintah pengguna
 * 2026-12-17: "Tidak bisa dilebur supaya ada 4 kualitas?").
 * Panel menampilkan ember 1080p/720p/480p yang NYATA ada
 * di salah satu calon bersih/selaras episode ini, sesudah
 * baris Otomatis. Otomatis adalah bawaan: ABR bebas naik/turun
 * mengikuti bandwidth dan kesehatan buffer (maks 1080p,
 * lantai 480p bila varian itu ada). Ember manual mengunci
 * kualitas itu sampai penonton kembali memilih Otomatis.
 * Ember yang tidak disediakan sumber mana pun tidak ditampilkan
 * (tidak mengarang kualitas). Memilih ember yang tidak ada di
 * jalur kini memindahkan pemutar ke calon sumber yang punya
 * ember itu (lihat calonUntuk + LayarPutar.onKualitas), posisi
 * dan sub dikoreksi geser timeline antarcalon.
 * Tinggi varian crop (mis. 1920x816) masuk ember 1080p.
 * Maksimal 1080p selalu, varian di atasnya tidak pernah dipilih.
 */
@UnstableApi
object Kualitas {
    val EMBER = listOf(1080, 720, 480) // 360p dibuang pengguna 2026-12-18: hanya 3 kualitas

    /** Mode Otomatis adaptif; ember manual adalah 1080/720/480. */
    const val OTOMATIS = 0

    /**
     * Bawaan Otomatis (perintah pengguna 2026-12-23: pemutar
     * jangan dikunci 720p, mengikuti kekuatan jaringan).
     * Mode/pilihan manual tersimpan persisten di Simpanan;
     * mulai aman dari tebakan bandwidth meter (sekitar 720p
     * di jaringan biasa, lebih rendah di jaringan lambat).
     */
    const val BAWAAN = OTOMATIS

    /**
     * Migrasi sekali aturan lama: simpanan 720p manual dari
     * zaman kunci-720 menjadi Otomatis. Sesudah migrasi
     * tercatat, pilihan manual baru (termasuk 720p) dihormati.
     * Nilai rusak/tidak dikenal jatuh ke Otomatis.
     */
    fun migrasiMode(tersimpan: Int?, sudahMigrasi: Boolean): Int =
        if (sudahMigrasi && (tersimpan == OTOMATIS || tersimpan in EMBER))
            tersimpan ?: OTOMATIS
        else OTOMATIS

    /** Label baris panel: mode + kualitas efektif yang jalan.
     *  Label "Otomatis" datang dari resource Bahasa Aplikasi.
     *  Manual yang embernya tidak ada di episode ini dan jalan
     *  di ember terdekat menampilkan keduanya ("720p • 480p"):
     *  pilihan penonton terlihat, kualitas efektif tidak
     *  diklaim sama dengan pilihan. */
    fun labelMode(labelOtomatis: String, pilih: Int, jalan: Int): String = when {
        pilih == OTOMATIS && jalan > 0 -> "$labelOtomatis • ${jalan}p"
        pilih == OTOMATIS -> labelOtomatis
        jalan > 0 && jalan != pilih -> "${pilih}p • ${jalan}p"
        else -> "${pilih}p"
    }

    /**
     * Ember tersedia terdekat dari [diminta]: sama persis dulu,
     * lalu terdekat di bawah (hemat kuota), lalu terdekat di atas.
     * Null bila [ada] kosong.
     */
    fun terdekat(diminta: Int, ada: Collection<Int>): Int? =
        if (diminta in ada) diminta
        else ada.filter { it < diminta }.maxOrNull() ?: ada.filter { it > diminta }.minOrNull()

    /** Ember kualitas dari tinggi varian nyata; null bila di luar. */
    fun ember(tinggi: Int, lebar: Int = 0): Int? = when (maxOf(tinggi, lebar * 9 / 16)) {
        in 900..1080 -> 1080
        in 600..899 -> 720
        in 400..599 -> 480
        // <400 (360p) bukan ember: tidak tampil, tidak dipilih;
        // fallback naik ke ember nyata terdekat di atasnya.
        else -> null
    }

    /** Ember nyata yang disediakan satu calon, hanya dari
     *  daftar kualitas varian manifest yang sudah dibaca
     *  (validasi/probe master). Tinggi calon sendirian tidak
     *  ikut: itu bisa label lama yang belum terbukti (calon
     *  hanya-480p pernah tampil berember 720p dari labelnya). */
    fun emberCalon(c: Calon): Set<Int> =
        c.kualitas.mapNotNull { ember(it) }.toSet()

    fun punya(c: Calon, ember: Int): Boolean = ember in emberCalon(c)

    /**
     * Lebur ember semua calon sub (bukan dub: memilih kualitas
     * tidak boleh diam-diam mengganti audio jadi dub) yang
     * bersih+selaras terbukti tanpa sub menempel. Calon dub
     * hanya ikut bila tidak ada calon sub sama sekali.
     */
    fun lebur(calon: List<Calon>, dub: Boolean? = null): List<Int> {
        // Audio kini diketahui: ember hanya dari keluarga audio
        // yang sama, memilih kualitas tidak mengganti dub/sub.
        if (dub != null) {
            val sama = calon.filter {
                it.dub == dub && it.bersih && it.selaras && !it.subMenempel }
            val adaSama = sama.flatMap { emberCalon(it) }.toSet()
            return EMBER.filter { it in adaSama }
        }
        val sub = calon.filter { !it.dub && it.bersih && it.selaras && !it.subMenempel }
        val pakai = sub.ifEmpty { calon.filter { it.bersih && it.selaras && !it.subMenempel } }
        val ada = pakai.flatMap { emberCalon(it) }.toSet()
        return EMBER.filter { it in ada }
    }

    /**
     * Indeks calon terbaik yang punya [ember]: jalur kini dulu
     * (tidak pindah sumber tanpa perlu), lalu bersih+selaras
     * terbukti, lalu tercepat. Dub tidak
     * dipilih untuk kualitas. Null bila tidak ada yang punya.
     */
    fun calonUntuk(calon: List<Calon>, ember: Int, indeksKini: Int,
                   dubKini: Boolean = false): Int? {
        calon.getOrNull(indeksKini)
            ?.takeIf { it.dub == dubKini && punya(it, ember) }
            ?.let { return indeksKini }
        // Gerbang bersih mutlak: pindah demi ember manual
        // hanya ke calon bersih+selaras tanpa sub menempel.
        return calon.withIndex()
            .filter { it.value.dub == dubKini &&
                it.value.bersih && it.value.selaras &&
                !it.value.subMenempel &&
                punya(it.value, ember) }
            .sortedWith(compareBy<IndexedValue<Calon>> {
                    !(it.value.bersih && it.value.selaras) }
                .thenBy { it.value.subMenempel }
                .thenBy { it.value.cepatMs })
            .firstOrNull()?.index
    }

    /**
     * Tujuan pindah demi ember MANUAL tersimpan (Bleach TYBW ep13 HP
     * 2026-12-20: calon megaplay hanya-1080p tiba duluan dan
     * diputar 1080p, padahal bawaan 720p dan calon vidtube
     * ber-720p tiba belakangan di daftar penuh). Jalur kini
     * terbukti tidak punya ember terpilih dan calon bersih+
     * selaras lain punya: pindah sekali di awal episode.
     * Pilihan manual penonton tidak pernah diganggu, dub
     * tidak diganti diam-diam jadi sub, calon tujuan wajib
     * bersih+selaras terbukti (gerbang tidak dilonggarkan).
     * Null = tetap di jalur kini.
     */
    fun tujuanBawaan(calon: List<Calon>, indeks: Int, pilih: Int,
                     manual: Boolean, sudahPindah: Boolean,
                     sejakMasukMs: Long): Int? {
        // Jendela 120 dtk: probe kualitas calon tak-diketahui
        // bisa perlu dua percobaan di jaringan lambat; pindah
        // telat di awal episode tetap lebih benar daripada
        // 1080p terus padahal 720p nyata ada.
        // Otomatis tidak pernah pindah calon demi kualitas:
        // ABR menyesuaikan di jalur kini mengikuti jaringan.
        if (pilih !in EMBER || manual || sudahPindah ||
            sejakMasukMs > 120_000) return null
        val kini = calon.getOrNull(indeks) ?: return null
        if (!kini.bersih || !kini.selaras) return null
        val emberKini = emberCalon(kini)
        if (emberKini.isEmpty() || pilih in emberKini) return null
        val tujuan = calonUntuk(calon, pilih, indeks, kini.dub) ?: return null
        if (tujuan == indeks) return null
        val c = calon[tujuan]
        return tujuan.takeIf { c.dub == kini.dub && c.bersih && c.selaras &&
            !c.subMenempel && punya(c, pilih) }
    }

    /** Ember varian yang disediakan stream saat ini, terbesar dulu. */
    fun tersedia(player: Player): List<Int> {
        val hasil = sortedSetOf<Int>(reverseOrder())
        for (grup in player.currentTracks.groups) {
            if (grup.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until grup.length) {
                grup.getTrackFormat(i).let { f -> ember(f.height, f.width) }?.let { hasil += it }
            }
        }
        return hasil.toList()
    }

    /**
     * Terapkan mode [tinggi] di jalur kini tanpa mengulang
     * putar: posisi dan sub tidak berubah.
     * Manual (1080/720/480): override satu ember, terkunci.
     * Otomatis (0): override berisi SEMUA ember nyata
     * 480..1080 di jalur ini, ABR bebas berpindah di dalam
     * kolam itu mengikuti bandwidth/buffer; 360p dan di atas
     * 1080p tidak ikut. Trek crop se-ember ikut (816 = 1080p).
     * Jalur tanpa ember dikenal: tanpa override, batas
     * 1920x1080 saja yang menjaga maks.
     */
    fun pilih(player: Player, pemilih: DefaultTrackSelector, tinggi: Int) {
        val b = pemilih.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        // Trek video yang sudah terbaca: tingginya menentukan
        // apakah batas maks boleh dilonggarkan. Semua trek
        // bertinggi dikenal dan tidak ada ember nyata (mis.
        // hanya 2160p) = batas keras, 2160 tidak dipilih
        // diam-diam. Trek belum terbaca / tanpa tinggi
        // (bandwidth saja) tetap longgar supaya jalur itu
        // tidak hitam; label efektifnya netral dari terpilih().
        val tinggiTrek = player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { grup ->
                (0 until grup.length).map {
                    grup.getTrackFormat(it).height } }
        val longgarTanpaEmber = tinggiTrek.isEmpty() ||
            tinggiTrek.any { it <= 0 }
        if (tinggi == OTOMATIS) {
            b.setMaxVideoSize(1920, 1080)
                .setMaxVideoBitrate(4_500_000)
            var adaKolam = false
            for (grup in player.currentTracks.groups) {
                if (grup.type != C.TRACK_TYPE_VIDEO) continue
                val indeks = (0 until grup.length).filter {
                    grup.getTrackFormat(it).let { f ->
                        ember(f.height, f.width) } in EMBER }
                if (indeks.isNotEmpty()) {
                    adaKolam = true
                    b.addOverride(TrackSelectionOverride(
                        grup.mediaTrackGroup, indeks))
                    break
                }
            }
            b.setExceedVideoConstraintsIfNecessary(
                adaKolam || longgarTanpaEmber)
        } else if (tinggi in EMBER) {
            // Jalur ini tidak punya ember yang diminta (mis. tanpa 720p):
            // pakai ember terdekat, jangan biarkan ABR bebas naik ke 1080p.
            val sasaran = terdekat(tinggi, tersedia(player)) ?: tinggi
            // Batas ukuran+bitrate ember sasaran tetap dipasang:
            // dulu pilih() membuka batas ke 1920x1080 tanpa batas
            // bitrate, ABR bisa memilih varian se-ember berbitrate
            // raksasa dan segmen membengkak (rebuffer di 4G).
            // Angka sama dengan batas prepare di LayarPutar.
            b.setMaxVideoSize(
                when (sasaran) { 1080 -> 1920; 480 -> 854; else -> 1280 },
                when (sasaran) { 1080 -> 1080; 480 -> 480; else -> 720 })
                .setMaxVideoBitrate(when (sasaran) {
                    1080 -> 4_500_000; 480 -> 1_300_000; else -> 2_100_000
                })
            var adaSasaran = false
            for (grup in player.currentTracks.groups) {
                if (grup.type != C.TRACK_TYPE_VIDEO) continue
                val indeks = (0 until grup.length).filter {
                    grup.getTrackFormat(it).let { f -> ember(f.height, f.width) } == sasaran }
                if (indeks.isNotEmpty()) {
                    adaSasaran = true
                    b.addOverride(TrackSelectionOverride(grup.mediaTrackGroup, indeks))
                    break
                }
            }
            b.setExceedVideoConstraintsIfNecessary(
                adaSasaran || longgarTanpaEmber)
        }
        pemilih.parameters = b.build()
    }

    /** Ember varian yang sedang diputar; 0 bila belum diketahui. */
    fun terpilih(player: Player): Int {
        for (grup in player.currentTracks.groups) {
            if (grup.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until grup.length) {
                if (grup.isTrackSelected(i)) {
                    val f = grup.getTrackFormat(i)
                    ember(f.height, f.width)?.let { return it }
                    // Trek terpilih di luar ember (360p, 2160p):
                    // label tinggi nyatanya apa adanya, bukan
                    // dibulatkan ke ember terdekat (360 dulu
                    // tampil 480p, 2160 tampil 1080p). Tanpa
                    // tinggi dikenal tetap 0 = netral.
                    if (f.height > 0) return f.height
                }
            }
        }
        return 0
    }
}

