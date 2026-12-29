package com.animekit.app.pemutar

import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.chunk.MediaChunk
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.upstream.BandwidthMeter
import com.google.common.collect.ImmutableList

/**
 * Ganti kualitas tanpa memuat ulang. Parameter pemilih trek
 * tidak diubah saat pindah kualitas (mengubahnya membuang
 * buffer); batas dibaca dari sini tiap kali pemutar memilih
 * segmen berikutnya.
 */
object BatasEmber {
    /** Otomatis: ember tertinggi yang boleh; 0 = bebas. */
    @Volatile var maks = 0
    /** Manual: ember yang dikunci; 0 = Otomatis. */
    @Volatile var kunci = 0
}

/** Media yang dipertahankan di depan saat kualitas manual diganti. */
private const val SISA_SAAT_GANTI_US = 8_000_000L

@UnstableApi
class PabrikPilihanMulus :
    AdaptiveTrackSelection.Factory(15_000, 30_000, 30_000, 0.75f) {
    override fun createAdaptiveTrackSelection(
        group: TrackGroup,
        tracks: IntArray,
        type: Int,
        bandwidthMeter: BandwidthMeter,
        adaptationCheckpoints:
            ImmutableList<AdaptiveTrackSelection.AdaptationCheckpoint>
    ): AdaptiveTrackSelection = PilihanMulus(
        group, tracks, type, bandwidthMeter, adaptationCheckpoints)
}

@UnstableApi
private class PilihanMulus(
    group: TrackGroup,
    tracks: IntArray,
    type: Int,
    bandwidthMeter: BandwidthMeter,
    checkpoints: List<AdaptiveTrackSelection.AdaptationCheckpoint>
) : AdaptiveTrackSelection(
    group, tracks, type, bandwidthMeter,
    15_000L, 30_000L, 30_000L,
    AdaptiveTrackSelection.DEFAULT_MAX_WIDTH_TO_DISCARD,
    AdaptiveTrackSelection.DEFAULT_MAX_HEIGHT_TO_DISCARD,
    0.75f,
    AdaptiveTrackSelection
        .DEFAULT_BUFFERED_FRACTION_TO_LIVE_EDGE_FOR_QUALITY_INCREASE,
    checkpoints, Clock.DEFAULT) {

    private fun emberDari(f: Format) = Kualitas.ember(f.height, f.width)

    /** Indeks ember kunci; null = Otomatis atau jalur ini tidak punya. */
    private fun indeksKunci(): Int? {
        val sasaran = BatasEmber.kunci
        if (sasaran == 0) return null
        return (0 until length()).firstOrNull {
            emberDari(getFormat(it)) == sasaran }
    }

    override fun canSelectFormat(format: Format, trackBitrate: Int,
                                 effectiveBitrate: Long): Boolean {
        val maks = BatasEmber.maks
        val ember = emberDari(format)
        if (maks > 0 && ember != null && ember > maks) return false
        // Lantai 480p Otomatis/manual: 360p (ember null)
        // tidak dipilih bila grup ini punya ember nyata.
        val adaNyata = (0 until length()).any {
            emberDari(getFormat(it)) != null }
        if (!AdaptifPutar.bolehFormatOtomatis(ember, adaNyata))
            return false
        return super.canSelectFormat(format, trackBitrate, effectiveBitrate)
    }

    override fun getSelectedIndex(): Int =
        indeksKunci() ?: super.getSelectedIndex()

    override fun evaluateQueueSize(playbackPositionUs: Long,
                                   queue: List<MediaChunk>): Int {
        val kunci = indeksKunci()
            ?: return super.evaluateQueueSize(playbackPositionUs, queue)
        // Manual: buang antrean berkualitas lain yang masih jauh,
        // supaya pilihan baru terlihat dalam beberapa detik.
        val sasaran = emberDari(getFormat(kunci))
        val buang = queue.indexOfFirst {
            it.startTimeUs - playbackPositionUs >= SISA_SAAT_GANTI_US &&
                emberDari(it.trackFormat) != sasaran }
        return if (buang >= 0) buang else queue.size
    }
}
