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
    private val AUDIO_DIDUKUNG = setOf(
        MediaFormat.MIMETYPE_AUDIO_AAC,
        "audio/ac3", "audio/eac3", "audio/mp4a-latm",
    )

    /**
     * Gabung [berkasVideo] (+ [berkasAudio] terpisah bila ada,
     * kalau tidak audio diambil dari berkas video) dan
     * subtitel [subs] ke [tujuan] MP4 satu berkas.
     * Mengembalikan null sukses, atau pesan sebab gagal.
     */
    fun gabung(berkasVideo: File, berkasAudio: File?,
               subs: List<SubTanam>, tujuan: File): String? {
        val sementara = File(tujuan.parentFile, tujuan.name + ".mux")
        return try {
            muxVideoAudio(berkasVideo, berkasAudio, sementara)
            if (subs.isNotEmpty()) tanamSub(sementara, subs)
            if (tujuan.exists()) tujuan.delete()
            if (!sementara.renameTo(tujuan)) {
                sementara.copyTo(tujuan, overwrite = true)
                sementara.delete()
            }
            null
        } catch (e: Exception) {
            sementara.delete()
            e.message ?: "penggabungan gagal"
        }
    }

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

    private fun muxVideoAudio(berkasVideo: File, berkasAudio: File?,
                              tujuan: File) {
        val video = cariTrek(berkasVideo, "video/")
            ?: throw GalatUnduh("Trek video tidak ditemukan untuk digabung.")
        val audio = if (berkasAudio != null && berkasAudio.exists())
            cariTrek(berkasAudio, "audio/")
        else cariTrek(berkasVideo, "audio/")
        try {
            val mimeVideo = video.format
                .getString(MediaFormat.KEY_MIME) ?: ""
            if (mimeVideo !in VIDEO_DIDUKUNG) throw GalatUnduh(
                "Codec video $mimeVideo belum bisa digabung ke MP4 " +
                    "tanpa encode ulang.")
            val mimeAudio = audio?.format
                ?.getString(MediaFormat.KEY_MIME) ?: ""
            if (audio != null && mimeAudio !in AUDIO_DIDUKUNG)
                throw GalatUnduh(
                    "Codec audio $mimeAudio belum bisa digabung ke " +
                        "MP4 tanpa encode ulang.")
            tujuan.parentFile?.mkdirs()
            if (tujuan.exists()) tujuan.delete()
            val muxer = MediaMuxer(tujuan.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val trekVideo = muxer.addTrack(video.format)
                val trekAudio = audio?.let { muxer.addTrack(it.format) }
                muxer.start()
                // Sampel ditulis urut waktu dari kedua sumber.
                val sumber = listOfNotNull(
                    video to trekVideo,
                    audio?.let { it to trekAudio!! })
                val penyangga = sumber.map { (s, _) ->
                    val maks = runCatching {
                        s.format.getInteger(
                            MediaFormat.KEY_MAX_INPUT_SIZE)
                    }.getOrDefault(0)
                    ByteBuffer.allocate(maxOf(maks, 1024 * 1024))
                }.toMutableList()
                val info = MediaCodec.BufferInfo()
                val selesai = BooleanArray(sumber.size)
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
                    info.offset = 0
                    info.size = ukuran
                    info.presentationTimeUs =
                        s.extractor.sampleTime.coerceAtLeast(0)
                    info.flags = if (s.extractor.sampleFlags and
                        MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                        MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(trekTujuan, buf, info)
                    s.extractor.advance()
                }
                muxer.stop()
            } finally {
                runCatching { muxer.release() }
            }
        } finally {
            video.extractor.release()
            audio?.extractor?.release()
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
        val tkhdIsi = ByteBuffer.allocate(84).order(ByteOrder.BIG_ENDIAN)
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

        val mdhdIsi = ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
        mdhdIsi.putInt(0); mdhdIsi.putInt(0)
        mdhdIsi.putInt(1000)           // timescale ms
        mdhdIsi.putInt(durasi.toInt())
        mdhdIsi.putShort(kodeBahasaMdhd(iso3).toShort())
        mdhdIsi.putShort(0)
        val mdhd = kotakPenuh("mdhd", 0, 0, mdhdIsi.array())

        val namaHandler = "SubtitleHandler\u0000"
            .toByteArray(Charsets.US_ASCII)
        val hdlrIsi = ByteBuffer.allocate(24 + namaHandler.size)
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
                "Subtitel ${sub.bahasa} kosong, tidak bisa ditanam.")
            sub to garisWaktu(cues)
        }
        RandomAccessFile(berkas, "rw").use { raf ->
            val kotakAtas = bacaKotakAtas(raf)
            val moov = kotakAtas.firstOrNull { it.jenis == "moov" }
                ?: throw GalatUnduh("Struktur MP4 tidak terbaca (moov).")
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
                    cues += CueSub(mulaiBerjalan, waktuMs, teksBerjalan)
                }
                teksBerjalan = teks
                mulaiBerjalan = waktuMs
                extractor.advance()
            }
            if (teksBerjalan.isNotBlank())
                cues += CueSub(mulaiBerjalan, mulaiBerjalan + 2000,
                    teksBerjalan)
            cues
        } catch (e: Exception) {
            emptyList()
        } finally {
            extractor.release()
        }
    }
}
