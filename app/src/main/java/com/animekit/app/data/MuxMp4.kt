package com.animekit.app.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.animekit.app.pemutar.CueSub
import com.animekit.app.pemutar.Subtitel
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Gabung hasil unduhan jadi SATU berkas MP4: video + audio
 * bahasa pilihan + subtitel tertanam trek teks tx3g (bukan
 * dibakar, bisa dipilih/dimatikan di pemutar).
 *
 * Tanpa encode ulang: sampel H.264/H.265 + AAC disalin apa
 * adanya lewat MediaExtractor + MediaMuxer. MediaMuxer tidak
 * bisa menulis trek subtitel, jadi trek tx3g ditanam sesudahnya
 * dengan menulis ulang moov di akhir berkas (moov lama jadi
 * kotak free seukuran, offset chunk lama tidak berubah).
 *
 * Codec di luar yang didukung MP4 MediaMuxer (mis. VP9/Opus)
 * gagal jujur: pemanggil mempertahankan berkas pendamping.
 */
object MuxMp4 {

    data class SubTanam(val bahasa: String, val berkasVtt: File)

    private val VIDEO_DIDUKUNG = setOf(
        MediaFormat.MIMETYPE_VIDEO_AVC,
        MediaFormat.MIMETYPE_VIDEO_HEVC,
        "video/av01",
    )
    // Hanya AAC yang disalin apa adanya ke MP4. AC3/EAC3/Opus/
    // MP3/Vorbis/FLAC ditranscode ke AAC: treknya ada di berkas
    // tetapi banyak pemutar luar tidak bisa membunyikannya,
    // dan itu terbaca penonton sebagai "audio tidak ikut".
    private val AUDIO_DIDUKUNG = setOf(
        MediaFormat.MIMETYPE_AUDIO_AAC,
        "audio/mp4a-latm",
    )

    data class HasilProbe(
        val lebar: Int = 0,
        val tinggi: Int = 0,
        val mimeVideo: String = "",
        val mimeAudio: String = "",
        val bahasaAudio: String = "",
        val kanalAudio: Int = 0,
        val sampleRateAudio: Int = 0,
        val subBahasa: List<String> = emptyList(),
        val durasiMs: Long = 0,
        // Jumlah cue terbaca per bahasa sub tertanam.
        val cuePerBahasa: Map<String, Int> = emptyMap(),
    ) {
        val kelasKualitas: Int get() =
            UraiHls.kelasKualitas(lebar, tinggi)
        val labelAudio: String get() {
            val codec = when (mimeAudio.lowercase()) {
                "audio/mp4a-latm", "audio/aac" -> "AAC"
                "audio/ac3" -> "AC3"
                "audio/eac3" -> "EAC3"
                "audio/opus" -> "Opus"
                "audio/mpeg" -> "MP3"
                else -> mimeAudio.substringAfter("/")
                    .uppercase().ifBlank { "?" }
            }
            return codec + if (kanalAudio > 0) " ${kanalAudio}ch" else ""
        }
    }

    /** Probe trek berkas lokal; null bila tidak terbaca sama sekali. */
    fun probe(berkas: File): HasilProbe? {
        if (!berkas.exists() || berkas.length() == 0L) return null
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(berkas.absolutePath)
            probeExtractor(ex)
        } catch (e: Exception) {
            null
        } finally {
            ex.release()
        }
    }

    /** Probe trek dokumen folder pilihan SAF. */
    fun probeUri(ctx: Context, uri: Uri): HasilProbe? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(ctx, uri, null)
            probeExtractor(ex)
        } catch (e: Exception) {
            null
        } finally {
            ex.release()
        }
    }

    private fun probeExtractor(ex: MediaExtractor): HasilProbe {
        var lebar = 0; var tinggi = 0; var mimeVideo = ""
        var mimeAudio = ""; var bahasaAudio = ""
        var kanal = 0; var sampleRate = 0; var durasiMs = 0L
        val subs = mutableListOf<String>()
        val cuePerBahasa = mutableMapOf<String, Int>()
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            val durasi = runCatching {
                f.getLong(MediaFormat.KEY_DURATION) / 1000
            }.getOrDefault(0L)
            if (durasi > durasiMs) durasiMs = durasi
            when {
                mime.startsWith("video/") && mimeVideo.isEmpty() -> {
                    mimeVideo = mime
                    lebar = runCatching {
                        f.getInteger(MediaFormat.KEY_WIDTH)
                    }.getOrDefault(0)
                    tinggi = runCatching {
                        f.getInteger(MediaFormat.KEY_HEIGHT)
                    }.getOrDefault(0)
                    val rotasi = runCatching {
                        f.getInteger(MediaFormat.KEY_ROTATION)
                    }.getOrDefault(0)
                    if (rotasi == 90 || rotasi == 270) {
                        val t = lebar; lebar = tinggi; tinggi = t
                    }
                }
                mime.startsWith("audio/") && mimeAudio.isEmpty() -> {
                    mimeAudio = mime
                    bahasaAudio = runCatching {
                        f.getString(MediaFormat.KEY_LANGUAGE)
                    }.getOrNull() ?: ""
                    kanal = runCatching {
                        f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }.getOrDefault(0)
                    sampleRate = runCatching {
                        f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }.getOrDefault(0)
                }
                mime.contains("tx3g") || mime.contains("text") -> {
                    val lang = runCatching {
                        f.getString(MediaFormat.KEY_LANGUAGE)
                    }.getOrNull() ?: ""
                    if (lang.isNotBlank()) {
                        subs += lang
                        // Hitung cue nyata trek ini (sampel
                        // pertama saja cukup membuktikan >0,
                        // dibatasi 5 supaya probe tetap cepat).
                        val cue = runCatching {
                            ex.selectTrack(i)
                            var n = 0
                            while (n < 5 && ex.sampleTime >= 0) {
                                // getSampleSize API 28+;
                                // di bawah itu sampel trek
                                // sub tetap dihitung cue.
                                if (android.os.Build.VERSION.SDK_INT < 28 ||
                                    ex.sampleSize > 2) n++
                                if (!ex.advance()) break
                            }
                            ex.unselectTrack(i)
                            n
                        }.getOrDefault(0)
                        cuePerBahasa[lang] = cue
                    }
                }
            }
        }
        return HasilProbe(lebar, tinggi, mimeVideo, mimeAudio,
            bahasaAudio, kanal, sampleRate, subs, durasiMs,
            cuePerBahasa)
    }

    /**
     * Gerbang hasil akhir sebelum dinyatakan selesai/disalin:
     * trek video ada, resolusi nyata sekelas kualitas pilihan
     * (crop lebar dihitung kelasKualitas), trek audio AAC ada,
     * dan trek sub persis pilihan. Gagal = GalatUnduh jelas,
     * bukan berkas bisu/salah kualitas berstatus sukses.
     */
    fun verifikasi(berkas: File, kualitasMau: Int,
                   subMau: List<String>? = null,
                   durasiMauDetik: Int = 0,
                   audioBahasaMau: String = ""): HasilProbe {
        val hasil = probe(berkas) ?: throw GalatUnduh(
            "galat_hasil_tidak_terbaca")
        if (hasil.mimeVideo.isEmpty()) throw GalatUnduh(
            "galat_hasil_tanpa_video")
        if (kualitasMau > 0 && hasil.kelasKualitas != kualitasMau)
            throw GalatUnduh("galat_resolusi_hasil",
                "${hasil.lebar}x${hasil.tinggi}", kualitasMau)
        if (hasil.mimeAudio.isEmpty()) throw GalatUnduh(
            "galat_hasil_tanpa_audio")
        if (hasil.mimeAudio.lowercase() !in AUDIO_DIDUKUNG)
            throw GalatUnduh("galat_audio_belum_aac", hasil.labelAudio)
        if (audioMasihAdts(berkas)) throw GalatUnduh(
            "galat_hasil_tanpa_audio")
        if (subMau != null) {
            val mauIso = subMau.map { bahasaIso3(it) }.toSet()
            if (hasil.subBahasa.toSet() != mauIso) throw GalatUnduh(
                "galat_sub_hasil", hasil.subBahasa.toString(),
                subMau.toString())
            // Trek sub ada tetapi cue-nya kosong = sub bohong.
            for (iso in mauIso) {
                if ((hasil.cuePerBahasa[iso] ?: 0) <= 0)
                    throw GalatUnduh("galat_sub_kosong", iso)
            }
        }
        // Durasi hasil wajib dekat durasi episode katalog
        // (toleransi 2 menit atau 15%, yang lebih besar):
        // berkas terpotong tidak dinyatakan selesai.
        if (durasiMauDetik > 0 && hasil.durasiMs > 0) {
            val mauMs = durasiMauDetik * 1000L
            val toleransi = maxOf(120_000L, mauMs * 15 / 100)
            if (kotlin.math.abs(hasil.durasiMs - mauMs) >
                toleransi)
                throw GalatUnduh("galat_durasi_hasil",
                    hasil.durasiMs / 1000, durasiMauDetik)
        }
        // Bahasa audio metadata, bila ada, wajib cocok pilihan.
        if (audioBahasaMau.isNotBlank() &&
            hasil.bahasaAudio.isNotBlank()) {
            val aktual = UraiHls.normalisasiBahasaAudio(
                hasil.bahasaAudio)
            val mau = UraiHls.normalisasiBahasaAudio(
                audioBahasaMau)
            // Kode tak dikenal (und/zxx) tidak divonis.
            if (aktual in setOf("ja", "en") && aktual != mau)
                throw GalatUnduh("galat_audio_bahasa")
        }
        return hasil
    }

    private fun audioMasihAdts(berkas: File): Boolean {
        val s = cariTrek(berkas, "audio/") ?: return false
        return try {
            val buf = ByteBuffer.allocate(1024 * 1024)
            val n = s.extractor.readSampleData(buf, 0)
            n > 0 && awalAdts(buf, 0, n)
        } finally {
            s.extractor.release()
        }
    }

    /**
     * Gabung [berkasVideo] (+ [berkasAudio] terpisah bila ada,
     * kalau tidak audio diambil dari berkas video) dan
     * subtitel [subs] ke [tujuan] MP4 satu berkas.
     * Mengembalikan null sukses, atau galat berkunci sebab gagal.
     */
    fun gabung(berkasVideo: File, berkasAudio: File?,
               subs: List<SubTanam>, tujuan: File,
               kualitasMau: Int = 0,
               subMau: List<String>? = null,
               durasiMauDetik: Int = 0,
               audioBahasaMau: String = ""): GalatUnduh? {
        val sementara = File(tujuan.parentFile, tujuan.name + ".mux")
        val audioAac = File(tujuan.parentFile,
            tujuan.name + ".audio-aac.m4a")
        return try {
            // Resolusi sumber dicek sebelum mux panjang: varian
            // berlabel 1080p tetapi isinya 720p berhenti di sini.
            if (kualitasMau > 0) {
                val sumber = probe(berkasVideo) ?: throw GalatUnduh(
                    "galat_sumber_tidak_terbaca")
                if (sumber.mimeVideo.isEmpty()) throw GalatUnduh(
                    "galat_trek_video_hilang")
                if (sumber.kelasKualitas != kualitasMau)
                    throw GalatUnduh("galat_resolusi_sumber",
                        "${sumber.lebar}x${sumber.tinggi}", kualitasMau)
            }
            // Audio wajib: dari berkas terpisah bila ada, kalau
            // tidak dari berkas video. Tidak ada trek audio =
            // gagal jelas, bukan MP4 bisu.
            val berkasSumberAudio = berkasAudio
                ?.takeIf { it.exists() && it.length() > 0 }
                ?: berkasVideo
            val probeAudio = probe(berkasSumberAudio)
            if (probeAudio == null || probeAudio.mimeAudio.isEmpty())
                throw GalatUnduh("galat_trek_audio_hilang")
            val audioSiap = if (probeAudio.mimeAudio.lowercase()
                    in AUDIO_DIDUKUNG) berkasAudio
            else {
                transcodeAudioKeAac(berkasSumberAudio, audioAac)
                audioAac
            }
            muxVideoAudio(berkasVideo, audioSiap, sementara)
            if (subs.isNotEmpty()) tanamSub(sementara, subs)
            // Probe hasil akhir sebelum menggantikan tujuan.
            verifikasi(sementara, kualitasMau,
                subMau ?: subs.map { it.bahasa },
                durasiMauDetik = durasiMauDetik,
                audioBahasaMau = audioBahasaMau)
            if (tujuan.exists()) tujuan.delete()
            if (!sementara.renameTo(tujuan)) {
                sementara.copyTo(tujuan, overwrite = true)
                sementara.delete()
            }
            audioAac.delete()
            null
        } catch (e: GalatUnduh) {
            sementara.delete()
            audioAac.delete()
            e
        } catch (e: Exception) {
            sementara.delete()
            audioAac.delete()
            GalatUnduh("galat_unduh_umum",
                e.message ?: e.javaClass.simpleName)
        }
    }

    private class PotongPcm(val byte: ByteArray, val ptsUs: Long,
                            var offset: Int = 0)

    private class TrekSumber(
        val extractor: MediaExtractor,
        val indeksTrek: Int,
        val format: MediaFormat,
    )

    private fun cariTrek(berkas: File, awalanMime: String): TrekSumber? {
        val extractor = MediaExtractor()
        extractor.setDataSource(berkas.absolutePath)
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith(awalanMime)) {
                extractor.selectTrack(i)
                return TrekSumber(extractor, i, format)
            }
        }
        extractor.release()
        return null
    }

    private val LAJU_ADTS = intArrayOf(96000, 88200, 64000, 48000,
        44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)

    private fun awalAdts(buf: ByteBuffer, pos: Int, batas: Int) =
        pos + 7 <= batas && (buf.get(pos).toInt() and 0xFF) == 0xFF &&
            (buf.get(pos + 1).toInt() and 0xF6) == 0xF0

    /** Format AAC mentah (csd-0 dari header ADTS), tanpa is-adts.
     *  null bila sampel pertama bukan ADTS. */
    private fun formatAacMentah(s: TrekSumber): MediaFormat? {
        val buf = ByteBuffer.allocate(1024 * 1024)
        val n = s.extractor.readSampleData(buf, 0)
        if (n < 0 || !awalAdts(buf, 0, n)) return null
        val b2 = buf.get(2).toInt() and 0xFF
        val b3 = buf.get(3).toInt() and 0xFF
        val tipe = (b2 shr 6) + 1
        val idx = (b2 shr 2) and 0x0F
        val kanal = ((b2 and 1) shl 2) or (b3 shr 6)
        if (idx >= LAJU_ADTS.size || kanal == 0) throw GalatUnduh(
            "galat_codec_audio", "ADTS")
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC, LAJU_ADTS[idx], kanal)
        format.setByteBuffer("csd-0", ByteBuffer.wrap(byteArrayOf(
            ((tipe shl 3) or (idx shr 1)).toByte(),
            (((idx and 1) shl 7) or (kanal shl 3)).toByte())))
        runCatching { s.format.getString(MediaFormat.KEY_LANGUAGE) }
            .getOrNull()?.let {
                format.setString(MediaFormat.KEY_LANGUAGE, it) }
        return format
    }

    /** Satu sampel TS berisi banyak frame ADTS: tulis satu per
     *  satu tanpa header, waktu 1024 sampel per frame. */
    private fun tulisFrameAdts(muxer: MediaMuxer, trek: Int,
                               buf: ByteBuffer, ukuran: Int,
                               ptsUs: Long, laju: Int,
                               ptsTerakhir: Long): Long {
        var pos = 0
        var ke = 0
        var terakhir = ptsTerakhir
        val info = MediaCodec.BufferInfo()
        while (awalAdts(buf, pos, ukuran)) {
            val kepala = if (buf.get(pos + 1).toInt() and 1 == 0) 9 else 7
            val panjang =
                ((buf.get(pos + 3).toInt() and 0x03) shl 11) or
                ((buf.get(pos + 4).toInt() and 0xFF) shl 3) or
                ((buf.get(pos + 5).toInt() and 0xFF) shr 5)
            if (panjang <= kepala || pos + panjang > ukuran) break
            val pts = maxOf(ptsUs + ke * 1024L * 1_000_000L / laju,
                terakhir + 1)
            info.set(pos + kepala, panjang - kepala, pts,
                MediaCodec.BUFFER_FLAG_KEY_FRAME)
            muxer.writeSampleData(trek, buf, info)
            terakhir = pts
            pos += panjang
            ke++
        }
        return terakhir
    }

    private fun muxVideoAudio(berkasVideo: File, berkasAudio: File?,
                              tujuan: File) {
        val video = cariTrek(berkasVideo, "video/")
            ?: throw GalatUnduh("galat_trek_video_hilang")
        val audio = if (berkasAudio != null && berkasAudio.exists())
            cariTrek(berkasAudio, "audio/")
                ?: cariTrek(berkasVideo, "audio/")
        else cariTrek(berkasVideo, "audio/")
        if (audio == null) {
            video.extractor.release()
            throw GalatUnduh("galat_trek_audio_hilang")
        }
        try {
            val mimeVideo = video.format
                .getString(MediaFormat.KEY_MIME) ?: ""
            if (mimeVideo !in VIDEO_DIDUKUNG) throw GalatUnduh(
                "galat_codec_video", mimeVideo)
            val mimeAudio = audio.format
                .getString(MediaFormat.KEY_MIME) ?: ""
            if (mimeAudio.lowercase() !in AUDIO_DIDUKUNG)
                throw GalatUnduh("galat_codec_audio", mimeAudio)
            tujuan.parentFile?.mkdirs()
            if (tujuan.exists()) tujuan.delete()
            val muxer = MediaMuxer(tujuan.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val trekVideo = muxer.addTrack(video.format)
                val aacMentah = formatAacMentah(audio)
                val trekAudio = muxer.addTrack(aacMentah ?: audio.format)
                val laju = aacMentah
                    ?.getInteger(MediaFormat.KEY_SAMPLE_RATE) ?: 0
                var ptsAudio = -1L
                muxer.start()
                // Sampel ditulis urut waktu dari kedua sumber.
                val sumber = listOf(
                    video to trekVideo,
                    audio to trekAudio)
                val penyangga = sumber.map { (s, _) ->
                    val maks = runCatching {
                        s.format.getInteger(
                            MediaFormat.KEY_MAX_INPUT_SIZE)
                    }.getOrDefault(0)
                    ByteBuffer.allocate(maxOf(maks, 1024 * 1024))
                }.toMutableList()
                val info = MediaCodec.BufferInfo()
                val selesai = BooleanArray(sumber.size)
                val sampelTertulis = LongArray(sumber.size)
                while (selesai.any { !it }) {
                    var pilih = -1
                    var waktuPilih = Long.MAX_VALUE
                    sumber.forEachIndexed { idx, (s, _) ->
                        if (!selesai[idx]) {
                            val t = s.extractor.sampleTime
                            if (t < 0) selesai[idx] = true
                            else if (t < waktuPilih) {
                                waktuPilih = t; pilih = idx
                            }
                        }
                    }
                    if (pilih < 0) break
                    val (s, trekTujuan) = sumber[pilih]
                    var buf = penyangga[pilih]
                    var ukuran = s.extractor.readSampleData(buf, 0)
                    if (ukuran < 0) {
                        // Penyangga kurang besar: besarkan sekali.
                        buf = ByteBuffer.allocate(buf.capacity() * 4)
                        penyangga[pilih] = buf
                        ukuran = s.extractor.readSampleData(buf, 0)
                    }
                    if (ukuran < 0) { selesai[pilih] = true; continue }
                    if (pilih == 1 && aacMentah != null) {
                        ptsAudio = tulisFrameAdts(muxer, trekTujuan,
                            buf, ukuran,
                            s.extractor.sampleTime.coerceAtLeast(0),
                            laju, ptsAudio)
                        sampelTertulis[pilih]++
                        s.extractor.advance()
                        continue
                    }
                    info.offset = 0
                    info.size = ukuran
                    info.presentationTimeUs =
                        s.extractor.sampleTime.coerceAtLeast(0)
                    info.flags = if (s.extractor.sampleFlags and
                        MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                        MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(trekTujuan, buf, info)
                    sampelTertulis[pilih]++
                    s.extractor.advance()
                }
                if (sampelTertulis[0] == 0L)
                    throw GalatUnduh("galat_sampel_video_kosong")
                if (sampelTertulis[1] == 0L)
                    throw GalatUnduh("galat_sampel_audio_kosong")
                muxer.stop()
            } finally {
                runCatching { muxer.release() }
            }
        } finally {
            video.extractor.release()
            audio.extractor.release()
        }
    }

    /**
     * Transcode trek audio apa pun yang bisa didekode perangkat
     * (AC3/EAC3/Opus/MP3/Vorbis/FLAC) ke AAC-LC dalam MP4,
     * supaya pemutar luar umum benar membunyikannya. Decoder
     * tidak tersedia = GalatUnduh jelas, bukan video bisu.
     */
    private fun transcodeAudioKeAac(sumber: File, tujuan: File) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(sumber.absolutePath)
            var trekAudio = -1
            var formatMasuk: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trekAudio = i; formatMasuk = f; break
                }
            }
            val format = formatMasuk ?: throw GalatUnduh(
                "galat_trek_audio_transcode")
            extractor.selectTrack(trekAudio)
            val mimeMasuk = format.getString(MediaFormat.KEY_MIME) ?: ""
            val sampleRateAwal = runCatching {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }.getOrDefault(48000).coerceIn(8000, 96000)
            val kanalAwal = runCatching {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }.getOrDefault(2).coerceIn(1, 8)
            val kanalKeluar = minOf(kanalAwal, 2)
            decoder = try {
                MediaCodec.createDecoderByType(mimeMasuk)
            } catch (e: Exception) {
                throw GalatUnduh("galat_decoder_audio", mimeMasuk)
            }
            decoder.configure(format, null, null, 0)
            decoder.start()
            val formatEncoder = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, sampleRateAwal,
                kanalKeluar).apply {
                setInteger(MediaFormat.KEY_BIT_RATE,
                    if (kanalKeluar == 1) 96_000 else 160_000)
                setInteger(MediaFormat.KEY_AAC_PROFILE,
                    android.media.MediaCodecInfo.CodecProfileLevel
                        .AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(
                MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(formatEncoder, null, null,
                MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            tujuan.parentFile?.mkdirs()
            if (tujuan.exists()) tujuan.delete()
            muxer = MediaMuxer(tujuan.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trekMuxer = -1
            var muxerJalan = false
            var sampelAac = 0L
            // Antrean PCM 16-bit hasil decode, siap encode.
            val antrePcm = ArrayDeque<PotongPcm>()
            var sampleRatePcm = sampleRateAwal
            var kanalPcm = kanalAwal
            var pcmFloat = false
            var decoderEosMasuk = false
            var decoderEosKeluar = false
            var encoderEosMasuk = false
            var encoderEosKeluar = false
            var kemajuanTerakhir = System.currentTimeMillis()
            val info = MediaCodec.BufferInfo()
            fun konversiPcm(buf: ByteBuffer, ukuran: Int): ByteArray {
                buf.position(0)
                if (!pcmFloat && kanalPcm == kanalKeluar) {
                    val hasil = ByteArray(ukuran)
                    buf.get(hasil)
                    return hasil
                }
                val bytePerSampel = if (pcmFloat) 4 else 2
                val bingkai = ukuran / (bytePerSampel * kanalPcm)
                val hasil = ByteBuffer.allocate(
                    bingkai * kanalKeluar * 2)
                    .order(ByteOrder.LITTLE_ENDIAN)
                for (fr in 0 until bingkai) {
                    for (ch in 0 until kanalKeluar) {
                        val kanalSumber = minOf(ch, kanalPcm - 1)
                        val pos = (fr * kanalPcm + kanalSumber) *
                            bytePerSampel
                        val nilai = if (pcmFloat) {
                            val f = buf.order(ByteOrder.LITTLE_ENDIAN)
                                .getFloat(pos).coerceIn(-1f, 1f)
                            (f * 32767).toInt()
                        } else {
                            buf.order(ByteOrder.LITTLE_ENDIAN)
                                .getShort(pos).toInt()
                        }
                        hasil.putShort(nilai.toShort())
                    }
                }
                return hasil.array()
            }
            while (!encoderEosKeluar) {
                if (System.currentTimeMillis() - kemajuanTerakhir >
                        60_000)
                    throw GalatUnduh("galat_transcode_macet", mimeMasuk)
                // 1) Isi decoder dari extractor.
                if (!decoderEosMasuk) {
                    val idx = decoder.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val buf = decoder.getInputBuffer(idx)
                            ?: throw GalatUnduh("galat_penyangga_decoder")
                        val ukuran = extractor.readSampleData(buf, 0)
                        if (ukuran < 0) {
                            decoder.queueInputBuffer(idx, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decoderEosMasuk = true
                        } else {
                            decoder.queueInputBuffer(idx, 0, ukuran,
                                extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                        kemajuanTerakhir = System.currentTimeMillis()
                    }
                }
                // 2) Ambil PCM dari decoder.
                if (!decoderEosKeluar) {
                    val idx = decoder.dequeueOutputBuffer(info, 10_000)
                    when {
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val f = decoder.outputFormat
                            sampleRatePcm = runCatching {
                                f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }.getOrDefault(sampleRatePcm)
                            kanalPcm = runCatching {
                                f.getInteger(
                                    MediaFormat.KEY_CHANNEL_COUNT)
                            }.getOrDefault(kanalPcm).coerceIn(1, 8)
                            pcmFloat = runCatching {
                                f.getInteger(
                                    MediaFormat.KEY_PCM_ENCODING)
                            }.getOrDefault(2) == 4
                            kemajuanTerakhir =
                                System.currentTimeMillis()
                        }
                        idx >= 0 -> {
                            val buf = decoder.getOutputBuffer(idx)
                            if (buf != null && info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val potong = buf.slice()
                                antrePcm.addLast(PotongPcm(
                                    konversiPcm(potong, info.size),
                                    info.presentationTimeUs))
                            }
                            val eos = info.flags and
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            decoder.releaseOutputBuffer(idx, false)
                            if (eos) decoderEosKeluar = true
                            kemajuanTerakhir =
                                System.currentTimeMillis()
                        }
                    }
                }
                // 3) Isi encoder dari antrean PCM / EOS.
                if (!encoderEosMasuk &&
                        (antrePcm.isNotEmpty() || decoderEosKeluar)) {
                    val idx = encoder.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val buf = encoder.getInputBuffer(idx)
                            ?: throw GalatUnduh("galat_penyangga_encoder")
                        buf.clear()
                        if (antrePcm.isEmpty()) {
                            if (decoderEosKeluar) {
                                encoder.queueInputBuffer(idx, 0, 0, 0,
                                    MediaCodec
                                        .BUFFER_FLAG_END_OF_STREAM)
                                encoderEosMasuk = true
                            } else {
                                encoder.queueInputBuffer(idx, 0, 0, 0,
                                    MediaCodec
                                        .BUFFER_FLAG_END_OF_STREAM)
                                encoderEosMasuk = true
                            }
                        } else {
                            val kepala = antrePcm.first()
                            val sisa = kepala.byte.size - kepala.offset
                            val ambil = minOf(sisa, buf.capacity())
                            buf.put(kepala.byte, kepala.offset, ambil)
                            val bingkaiAwal = kepala.offset /
                                (2 * kanalKeluar)
                            val pts = kepala.ptsUs +
                                bingkaiAwal * 1_000_000L /
                                sampleRatePcm.coerceAtLeast(1)
                            kepala.offset += ambil
                            if (kepala.offset >= kepala.byte.size)
                                antrePcm.removeFirst()
                            encoder.queueInputBuffer(idx, 0, ambil,
                                pts, 0)
                        }
                        kemajuanTerakhir = System.currentTimeMillis()
                    }
                }
                // 4) Ambil AAC dari encoder ke muxer.
                val idxKeluar = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    idxKeluar ==
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (muxerJalan) throw GalatUnduh(
                            "galat_format_aac_berubah")
                        trekMuxer = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerJalan = true
                        kemajuanTerakhir = System.currentTimeMillis()
                    }
                    idxKeluar >= 0 -> {
                        val buf = encoder.getOutputBuffer(idxKeluar)
                        val eos = info.flags and
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        val config = info.flags and
                            MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (buf != null && info.size > 0 && !config) {
                            if (!muxerJalan) throw GalatUnduh(
                                "galat_encoder_format")
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(trekMuxer, buf, info)
                            sampelAac++
                        }
                        encoder.releaseOutputBuffer(idxKeluar, false)
                        if (eos) encoderEosKeluar = true
                        kemajuanTerakhir = System.currentTimeMillis()
                    }
                }
            }
            if (!muxerJalan || sampelAac == 0L) throw GalatUnduh(
                "galat_transcode_tanpa_sampel", mimeMasuk)
            muxer.stop()
            val hasil = probe(tujuan)
            if (hasil == null || hasil.mimeAudio.lowercase()
                    !in AUDIO_DIDUKUNG)
                throw GalatUnduh("galat_transcode_bukan_aac")
        } catch (e: GalatUnduh) {
            tujuan.delete()
            throw e
        } catch (e: Exception) {
            tujuan.delete()
            throw GalatUnduh("galat_transcode_gagal",
                e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.release() }
            extractor.release()
        }
    }

    // ---- Tanam trek subtitel tx3g ke moov ----

    private fun kotak(jenis: String, isi: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(8 + isi.size)
            .order(ByteOrder.BIG_ENDIAN)
        buf.putInt(8 + isi.size)
        buf.put(jenis.toByteArray(Charsets.US_ASCII))
        buf.put(isi)
        return buf.array()
    }

    private fun kotakPenuh(jenis: String, versi: Int, bendera: Int,
                           isi: ByteArray): ByteArray {
        val kepala = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
        kepala.put(versi.toByte())
        kepala.put((bendera shr 16).toByte())
        kepala.put((bendera shr 8).toByte())
        kepala.put(bendera.toByte())
        return kotak(jenis, kepala.array() + isi)
    }

    private data class KotakAtas(val jenis: String, val mulai: Long,
                                 val ukuran: Long)

    private fun bacaKotakAtas(raf: RandomAccessFile): List<KotakAtas> {
        val hasil = mutableListOf<KotakAtas>()
        var posisi = 0L
        val panjang = raf.length()
        while (posisi + 8 <= panjang) {
            raf.seek(posisi)
            val ukuran32 = raf.readInt().toLong() and 0xFFFFFFFFL
            val jenisByte = ByteArray(4); raf.readFully(jenisByte)
            val jenis = String(jenisByte, Charsets.US_ASCII)
            val ukuran = when (ukuran32) {
                1L -> raf.readLong()
                0L -> panjang - posisi
                else -> ukuran32
            }
            if (ukuran < 8) break
            hasil += KotakAtas(jenis, posisi, ukuran)
            posisi += ukuran
        }
        return hasil
    }

    private fun bahasaIso3(bahasa: String): String = when (
        UraiHls.normalisasiBahasaAudio(bahasa)) {
        "id" -> "ind"
        "en" -> "eng"
        "ja" -> "jpn"
        else -> bahasa.lowercase().take(3).padEnd(3, 'x')
    }

    private fun kodeBahasaMdhd(iso3: String): Int {
        var kode = 0
        for (c in iso3.take(3)) kode = (kode shl 5) or (c.code - 0x60)
        return kode and 0x7FFF
    }

    /** Sampel tx3g: panjang teks 16-bit + teks UTF-8 polos. */
    private fun sampelTx3g(teks: String): ByteArray {
        val bersih = teks.replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&nbsp;", " ")
            .trim()
        val byteTeks = bersih.toByteArray(Charsets.UTF_8)
            .copyOf(minOf(60_000,
                bersih.toByteArray(Charsets.UTF_8).size))
        val buf = ByteBuffer.allocate(2 + byteTeks.size)
            .order(ByteOrder.BIG_ENDIAN)
        buf.putShort(byteTeks.size.toShort())
        buf.put(byteTeks)
        return buf.array()
    }

    private class GarisWaktuSub(
        val waktuMs: List<Long>,
        val sampel: List<ByteArray>,
    )

    private fun garisWaktu(cues: List<CueSub>): GarisWaktuSub {
        // Peristiwa tampil/sembunyi; sampel kosong menutup cue
        // supaya sub hilang tepat saat dialog berhenti.
        val peristiwa = sortedMapOf<Long, String>()
        for (cue in cues) {
            val mulai = cue.mulaiMs.coerceAtLeast(0)
            val selesai = maxOf(cue.selesaiMs, mulai + 1)
            val lama = peristiwa[mulai]
            peristiwa[mulai] = if (lama.isNullOrBlank()) cue.teks
                else lama + "\n" + cue.teks
            if (selesai !in peristiwa) peristiwa[selesai] = ""
        }
        if (peristiwa.isEmpty() || peristiwa.firstKey() > 0)
            peristiwa[0L] = ""
        val waktu = mutableListOf<Long>()
        val sampel = mutableListOf<ByteArray>()
        var teksTerakhir: String? = null
        for ((t, teks) in peristiwa) {
            if (teks == teksTerakhir) continue
            waktu += t
            sampel += sampelTx3g(teks)
            teksTerakhir = teks
        }
        return GarisWaktuSub(waktu, sampel)
    }

    private fun entriTx3g(): ByteArray {
        // SampleEntry tx3g: displayFlags, justifikasi, warna
        // latar, kotak teks, font. Putih di atas transparan.
        val isi = ByteBuffer.allocate(6 + 2 + 4 + 1 + 1 + 4 + 8 +
            2 + 1 + 1 + 4 + 1 + 4)
            .order(ByteOrder.BIG_ENDIAN)
        isi.put(ByteArray(6))          // reserved
        isi.putShort(1)                // data reference index
        isi.putInt(0)                  // display flags
        isi.put(1)                     // horizontal justification: tengah
        isi.put(-1)                    // vertical justification: bawah
        isi.putInt(0)                  // background color RGBA
        isi.putShort(0); isi.putShort(0)   // text box top/left
        isi.putShort(0); isi.putShort(0)   // bottom/right
        isi.putShort(1)                // font ID
        isi.put(1)                     // font face: bold
        isi.put(18)                    // font size
        isi.putInt(-1)                 // text color RGBA putih
        isi.put(4)                     // panjang nama font
        isi.put("Sans".toByteArray(Charsets.US_ASCII))
        return kotak("tx3g", isi.array())
    }

    private fun buatTrakSub(idTrek: Int, bahasa: String,
                            garis: GarisWaktuSub,
                            offsetSampel: Long,
                            durasiMs: Long): ByteArray {
        val iso3 = bahasaIso3(bahasa)
        val durasi = maxOf(durasiMs,
            (garis.waktuMs.lastOrNull() ?: 0L) + 1000)
        // tkhd versi 0, bendera enabled|in_movie, bawaan Indonesia
        // ditandai enabled; trek lain tetap enabled supaya bisa
        // dipilih pemutar, preferensi bahasa memilihnya.
        val tkhdIsi = ByteBuffer.allocate(80).order(ByteOrder.BIG_ENDIAN)
        tkhdIsi.putInt(0)              // creation
        tkhdIsi.putInt(0)              // modification
        tkhdIsi.putInt(idTrek)
        tkhdIsi.putInt(0)              // reserved
        tkhdIsi.putInt(durasi.toInt())
        tkhdIsi.putLong(0)             // reserved 8
        tkhdIsi.putShort(0)            // layer
        tkhdIsi.putShort(0)            // alternate group
        tkhdIsi.putShort(0)            // volume
        tkhdIsi.putShort(0)            // reserved
        // Matriks identitas 3x3 fixed point.
        listOf(0x00010000, 0, 0, 0, 0x00010000, 0, 0, 0, 0x40000000)
            .forEach { tkhdIsi.putInt(it) }
        tkhdIsi.putInt(0)              // width
        tkhdIsi.putInt(0)              // height
        val tkhd = kotakPenuh("tkhd", 0, 0x3, tkhdIsi.array())

        val mdhdIsi = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
        mdhdIsi.putInt(0); mdhdIsi.putInt(0)
        mdhdIsi.putInt(1000)           // timescale ms
        mdhdIsi.putInt(durasi.toInt())
        mdhdIsi.putShort(kodeBahasaMdhd(iso3).toShort())
        mdhdIsi.putShort(0)
        val mdhd = kotakPenuh("mdhd", 0, 0, mdhdIsi.array())

        val namaHandler = "SubtitleHandler\u0000"
            .toByteArray(Charsets.US_ASCII)
        val hdlrIsi = ByteBuffer.allocate(20 + namaHandler.size)
            .order(ByteOrder.BIG_ENDIAN)
        hdlrIsi.putInt(0)              // pre_defined
        hdlrIsi.put("sbtl".toByteArray(Charsets.US_ASCII))
        hdlrIsi.putInt(0); hdlrIsi.putInt(0); hdlrIsi.putInt(0)
        hdlrIsi.put(namaHandler)
        val hdlr = kotakPenuh("hdlr", 0, 0, hdlrIsi.array())

        val nmhd = kotakPenuh("nmhd", 0, 0, ByteArray(0))
        val url = kotakPenuh("url ", 0, 1, ByteArray(0))
        val drefIsi = ByteBuffer.allocate(4 + url.size)
            .order(ByteOrder.BIG_ENDIAN)
        drefIsi.putInt(1); drefIsi.put(url)
        val dinf = kotak("dinf", kotakPenuh("dref", 0, 0, drefIsi.array()))

        val stsdIsi = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
        stsdIsi.putInt(1)
        val stsd = kotakPenuh("stsd", 0, 0, stsdIsi.array() + entriTx3g())

        // stts: durasi tiap sampel dari selisih waktu berikutnya.
        val sttsIsi = ByteBuffer.allocate(4 + garis.sampel.size * 8)
            .order(ByteOrder.BIG_ENDIAN)
        sttsIsi.putInt(garis.sampel.size)
        garis.waktuMs.forEachIndexed { i, t ->
            val berikut = garis.waktuMs.getOrNull(i + 1)
                ?: (t + 1000)
            sttsIsi.putInt(1)
            sttsIsi.putInt(maxOf(1L, berikut - t).toInt())
        }
        val stts = kotakPenuh("stts", 0, 0, sttsIsi.array())

        val stscIsi = ByteBuffer.allocate(4 + 12)
            .order(ByteOrder.BIG_ENDIAN)
        stscIsi.putInt(1)
        stscIsi.putInt(1)              // first chunk
        stscIsi.putInt(1)              // samples per chunk
        stscIsi.putInt(1)              // sample description
        val stsc = kotakPenuh("stsc", 0, 0, stscIsi.array())

        val stszIsi = ByteBuffer.allocate(8 + garis.sampel.size * 4)
            .order(ByteOrder.BIG_ENDIAN)
        stszIsi.putInt(0)              // sample size variabel
        stszIsi.putInt(garis.sampel.size)
        garis.sampel.forEach { stszIsi.putInt(it.size) }
        val stsz = kotakPenuh("stsz", 0, 0, stszIsi.array())

        // Offset chunk: satu sampel per chunk, berurutan di EOF.
        val pakai64 = offsetSampel > 0xFFFFFFFFL
        val stcoIsi = ByteBuffer.allocate(
            4 + garis.sampel.size * if (pakai64) 8 else 4)
            .order(ByteOrder.BIG_ENDIAN)
        stcoIsi.putInt(garis.sampel.size)
        var offset = offsetSampel
        for (sampel in garis.sampel) {
            if (pakai64) stcoIsi.putLong(offset)
            else stcoIsi.putInt(offset.toInt())
            offset += sampel.size
        }
        val stco = kotakPenuh(if (pakai64) "co64" else "stco",
            0, 0, stcoIsi.array())

        val stbl = kotak("stbl", stsd + stts + stsc + stsz + stco)
        val minf = kotak("minf", nmhd + dinf + stbl)
        val mdia = kotak("mdia", mdhd + hdlr + minf)
        return kotak("trak", tkhd + mdia)
    }

    private fun tanamSub(berkas: File, subs: List<SubTanam>) {
        val garisPerSub = subs.map { sub ->
            val cues = Subtitel.parseSemua(
                sub.berkasVtt.readText(Charsets.UTF_8))
            if (cues.isEmpty()) throw GalatUnduh(
                "galat_sub_kosong", sub.bahasa)
            sub to garisWaktu(cues)
        }
        RandomAccessFile(berkas, "rw").use { raf ->
            val kotakAtas = bacaKotakAtas(raf)
            val moov = kotakAtas.firstOrNull { it.jenis == "moov" }
                ?: throw GalatUnduh("galat_struktur_mp4")
            val isiMoov = ByteArray((moov.ukuran - 8).toInt())
            raf.seek(moov.mulai + 8)
            raf.readFully(isiMoov)
            // ID trek terbesar + durasi dari mvhd/tkhd lama.
            var idTerbesar = 0
            var durasiMs = 0L
            var pos = 0
            while (pos + 8 <= isiMoov.size) {
                val buf = ByteBuffer.wrap(isiMoov, pos,
                    isiMoov.size - pos).order(ByteOrder.BIG_ENDIAN)
                val ukuran = buf.int.toLong() and 0xFFFFFFFFL
                val jenis = String(isiMoov, pos + 4, 4,
                    Charsets.US_ASCII)
                if (ukuran < 8 || pos + ukuran > isiMoov.size) break
                if (jenis == "mvhd") {
                    val versi = isiMoov[pos + 8].toInt()
                    val skalaPos = pos + if (versi == 1) 8 + 4 + 16
                        else 8 + 4 + 8
                    val b = ByteBuffer.wrap(isiMoov)
                        .order(ByteOrder.BIG_ENDIAN)
                    val skala = b.getInt(skalaPos).toLong()
                    val durasi = if (versi == 1)
                        b.getLong(skalaPos + 4)
                    else b.getInt(skalaPos + 4).toLong()
                        .and(0xFFFFFFFFL)
                    if (skala > 0) durasiMs = durasi * 1000 / skala
                }
                if (jenis == "trak") {
                    // tkhd anak pertama trak.
                    val dalam = pos + 8
                    if (dalam + 8 <= isiMoov.size &&
                        String(isiMoov, dalam + 4, 4,
                            Charsets.US_ASCII) == "tkhd") {
                        val versi = isiMoov[dalam + 8].toInt()
                        val idPos = dalam + if (versi == 1)
                            8 + 4 + 16 else 8 + 4 + 8
                        val id = ByteBuffer.wrap(isiMoov)
                            .order(ByteOrder.BIG_ENDIAN).getInt(idPos)
                        if (id > idTerbesar) idTerbesar = id
                    }
                }
                pos += ukuran.toInt()
            }
            // Moov lama jadi free seukuran: offset chunk lama utuh.
            raf.seek(moov.mulai + 4)
            raf.write("free".toByteArray(Charsets.US_ASCII))
            // Sampel sub ditempel di akhir, moov baru sebelumya:
            // offset sampel harus diketahui sebelum moov ditulis,
            // jadi hitung ukuran moov baru lebih dulu dengan
            // offset sementara (ukuran kotak tidak berubah oleh
            // nilai offset selama stco/co64 sama).
            val akhirLama = raf.length()
            var idBerikut = idTerbesar + 1
            fun bangunMoov(offsetAwal: Long): ByteArray {
                var offset = offsetAwal
                val traks = mutableListOf<ByteArray>()
                var id = idTerbesar + 1
                for ((sub, garis) in garisPerSub) {
                    traks += buatTrakSub(id++, sub.bahasa, garis,
                        offset, durasiMs)
                    offset += garis.sampel.sumOf { it.size }
                }
                idBerikut = id
                // mvhd: next_track_ID di 4 byte terakhir mvhd.
                val isiBaru = isiMoov.copyOf()
                var p = 0
                while (p + 8 <= isiBaru.size) {
                    val ukuran = ByteBuffer.wrap(isiBaru, p, 4)
                        .order(ByteOrder.BIG_ENDIAN).int
                    val jenis = String(isiBaru, p + 4, 4,
                        Charsets.US_ASCII)
                    if (ukuran < 8) break
                    if (jenis == "mvhd") {
                        ByteBuffer.wrap(isiBaru)
                            .order(ByteOrder.BIG_ENDIAN)
                            .putInt(p + ukuran - 4, idBerikut)
                    }
                    p += ukuran
                }
                return kotak("moov",
                    traks.fold(isiBaru) { acc, trak -> acc + trak })
            }
            val moovSementara = bangunMoov(akhirLama)
            val offsetSampel = akhirLama + moovSementara.size
            val moovBaru = bangunMoov(offsetSampel)
            raf.seek(akhirLama)
            raf.write(moovBaru)
            for ((_, garis) in garisPerSub)
                for (sampel in garis.sampel) raf.write(sampel)
        }
    }

    /**
     * Baca cue sub tertanam tx3g bahasa tertentu dari berkas
     * atau URI folder pilihan, untuk overlay pemutar offline.
     */
    fun bacaSubTertanam(ctx: Context, alamat: String,
                        bahasa: String): List<CueSub> {
        val extractor = MediaExtractor()
        return try {
            if (alamat.startsWith("content:"))
                extractor.setDataSource(ctx, Uri.parse(alamat), null)
            else extractor.setDataSource(
                alamat.removePrefix("file://"))
            val mau = bahasaIso3(bahasa)
            var trek = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                val lang = runCatching {
                    format.getString(MediaFormat.KEY_LANGUAGE)
                }.getOrNull() ?: ""
                if ((mime.contains("tx3g") || mime.contains("text")) &&
                    (lang == mau || lang == bahasa)) {
                    trek = i; break
                }
            }
            if (trek < 0) return emptyList()
            extractor.selectTrack(trek)
            val cues = mutableListOf<CueSub>()
            val buf = ByteBuffer.allocate(64 * 1024)
            var teksBerjalan = ""
            var mulaiBerjalan = 0L
            while (true) {
                val waktuUs = extractor.sampleTime
                if (waktuUs < 0) break
                buf.clear()
                val ukuran = extractor.readSampleData(buf, 0)
                if (ukuran <= 0) break
                val byte = ByteArray(ukuran)
                buf.position(0); buf.get(byte)
                val teks = if (ukuran >= 2) {
                    val panjang = ((byte[0].toInt() and 0xFF) shl 8) or
                        (byte[1].toInt() and 0xFF)
                    String(byte, 2, minOf(panjang, ukuran - 2),
                        Charsets.UTF_8).trim()
                } else ""
                val waktuMs = waktuUs / 1000
                if (teksBerjalan.isNotBlank() &&
                    waktuMs > mulaiBerjalan) {
                    cues += CueSub(mulaiBerjalan, waktuMs, Subtitel.rapiTeks(teksBerjalan))
                }
                teksBerjalan = teks
                mulaiBerjalan = waktuMs
                extractor.advance()
            }
            if (teksBerjalan.isNotBlank())
                cues += CueSub(mulaiBerjalan, mulaiBerjalan + 2000,
                    Subtitel.rapiTeks(teksBerjalan))
            cues
        } catch (e: Exception) {
            emptyList()
        } finally {
            extractor.release()
        }
    }
}
