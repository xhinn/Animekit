package com.animekit.app.data

/**
 * Keputusan murni lanjut menonton + episode berikut +
 * pelebaran layar (pola CloudStream ditulis ulang mandiri,
 * tanpa salin kode). Semua fungsi di sini tanpa Android
 * supaya bisa diuji unit deterministik.
 */

/** Episode + posisi yang harus dibuka dari rail/Detail/hero. */
data class TargetLanjut(val episode: Int, val posisi: Long)

/**
 * Tamat hanya bila sisa di bawah 30 detik DAN sudah melewati
 * 90% durasi: episode pendek yang baru dibuka tidak langsung
 * dianggap selesai hanya karena sisanya kecil.
 */
fun tamatProgres(posisi: Long, durasi: Long): Boolean =
    durasi > 0 && posisi > 0 && durasi - posisi < 30_000 &&
        posisi * 10 >= durasi * 9

/**
 * Target lanjut dari progres TERBARU satu judul:
 * - belum ada progres: episode pertama terbukti, posisi 0;
 * - progres belum tamat: episode itu, posisi tersimpan;
 * - progres tamat dan ada episode sesudah: episode sesudah,
 *   posisi 0 (bukan mengulang yang tamat);
 * - progres tamat di episode terakhir: null, keluar rail
 *   Lanjut Menonton tetapi tetap ada di Riwayat;
 * - episode progres sudah dicabut server: episode layak
 *   terdekat, posisi 0;
 * - daftar episode kosong: null, tidak mengarang episode 1.
 */
fun targetLanjut(judul: Judul, progres: Progres?): TargetLanjut? {
    if (!judul.bisaDitonton) return null
    if (progres == null)
        return TargetLanjut(judul.episodePertama, 0L)
    val layak = judul.episodeLayak(progres.episode)
    if (layak != progres.episode) return TargetLanjut(layak, 0L)
    if (tamatProgres(progres.posisi, progres.durasi)) {
        val sesudah = judul.episodeSesudah(progres.episode)
            ?: return null
        return TargetLanjut(sesudah, 0L)
    }
    return TargetLanjut(progres.episode,
        progres.posisi.coerceAtLeast(0L))
}

/**
 * Posisi membuka calon tujuan dari posisi calon kini:
 * koreksi selisih geser timeline sub antarcalon, dijepit
 * 0..durasi-1000 supaya tidak mendarat persis di akhir
 * (yang langsung memicu episode berikut).
 */
fun posisiUntukCalon(posisi: Long, geserKiniMs: Long,
                     geserTujuanMs: Long, durasi: Long): Long {
    val terkoreksi = posisi + (geserTujuanMs - geserKiniMs)
    val atas = if (durasi > 1000) durasi - 1000 else Long.MAX_VALUE
    return terkoreksi.coerceIn(0L, atas)
}

/**
 * Ganti sub saja tidak perlu menyiapkan ulang video: overlay
 * cue dimuat ulang dari pilihan sub, trek video/audio dan
 * posisi tidak berubah. Siapkan ulang hanya bila audio
 * (dub/sub) benar berganti calon.
 */
fun perluSiapkanUlang(dubKini: Boolean, dubTujuan: Boolean,
                      subBerubah: Boolean): Boolean =
    dubKini != dubTujuan

/**
 * Keputusan menyimpan posisi kini. Posisi 0 (penonton
 * menggeser ke awal / putar ulang dari 0) = reset progres
 * episode itu, bukan menyimpan 0 yang menimpa titik lanjut
 * episode lain. Belum ada media = jangan sentuh simpanan.
 */
enum class KeputusanSimpanPosisi { SIMPAN, RESET, LEWATI }

fun keputusanSimpanPosisi(adaMedia: Boolean,
                          posisi: Long): KeputusanSimpanPosisi = when {
    !adaMedia -> KeputusanSimpanPosisi.LEWATI
    posisi <= 0L -> KeputusanSimpanPosisi.RESET
    else -> KeputusanSimpanPosisi.SIMPAN
}

/** Mode pelebaran layar video: Pas -> Penuhi -> Regang. */
enum class ModeLayarVideo { PAS, PENUHI, REGANG }

fun modeLayarBerikut(mode: ModeLayarVideo): ModeLayarVideo =
    when (mode) {
        ModeLayarVideo.PAS -> ModeLayarVideo.PENUHI
        ModeLayarVideo.PENUHI -> ModeLayarVideo.REGANG
        ModeLayarVideo.REGANG -> ModeLayarVideo.PAS
    }

fun modeLayarDariKode(kode: Int): ModeLayarVideo = when (kode) {
    1 -> ModeLayarVideo.PENUHI
    2 -> ModeLayarVideo.REGANG
    else -> ModeLayarVideo.PAS
}

fun kodeModeLayar(mode: ModeLayarVideo): Int = when (mode) {
    ModeLayarVideo.PAS -> 0
    ModeLayarVideo.PENUHI -> 1
    ModeLayarVideo.REGANG -> 2
}

/**
 * Hitung mundur episode berikut: batal hanya berlaku selama
 * penonton tetap di akhir episode. Seek mundur / meninggalkan
 * akhir mereset batal supaya tamat berikutnya menawarkan
 * episode berikut lagi.
 */
fun batalBerikutSesudahSeek(batal: Boolean, posisi: Long,
                            durasi: Long): Boolean =
    if (batal && durasi > 0 && durasi - posisi > 30_000)
        false else batal
