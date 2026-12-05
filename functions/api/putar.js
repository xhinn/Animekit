'use strict';

/**
 * GET /api/putar?sumber=zokoanime&mal=<id MAL>&ep=<nomor>
 *   -> master .m3u8 yang DITULIS ULANG (teks, bukan JSON).
 *
 * Dipakai pemutar aplikasi sebagai alamat aliran ZokoAnime (lihat
 * _sumber/zokoanime.js video(): episode.js mengganti url server
 * dengan alamat endpoint ini).
 *
 * Yang ditulis ulang dari master asli:
 * 1) Semua URI relatif (varian + media) dijadikan ABSOLUT terhadap
 *    alamat master — master disajikan dari API kita, jadi URI relatif
 *    akan salah arah bila tidak diubah.
 * 2) Disisipi trek SUBTITLES (GROUP-ID "subs") + SUBTITLES="subs"
 *    pada tiap #EXT-X-STREAM-INF. Master mentah TIDAK memuat trek
 *    subtitle sama sekali (teruji 0 TYPE=SUBTITLES) — tanpa sisipan
 *    ini pemutar tidak menampilkan subtitle apa pun.
 *
 * Urutan trek Indonesia (jujur, tanpa karangan):
 * 1) Sub penyedia bila ada (cek LABEL "Indonesian", BUKAN lang —
 *    jebakan: entri Indo bisa ber-lang "en").
 * 2) Terjemahan cache pabrik bila ada (sub/index.json di data-aplikasi
 *    -> sub/zoko/<mal>-e<ep>.vtt). Bila keduanya tidak ada, episode
 *    itu TIDAK punya trek Indo (hanya Inggris bila ada).
 * Trek Inggris penyedia juga disisipkan (DEFAULT=NO) supaya bisa
 * dipilih di pemutar.
 *
 * Cache edge 1 jam (TTL.video) — master stabil selama itu; tiap MISS
 * mengambil embed segar (tautan bertanda tangan tidak disimpan).
 * .vtt penyedia WAJIB Referer = alamat embed (403 tanpa Referer) —
 * pemutar mengirim header Referer dari VideoSumber.header ke semua
 * permintaan, termasuk subtitle.
 */

import { balasan, preflight, denganCache, TTL, ambilTeks, indeksTelegram } from './_bantu.js';
import { ambilEmbed } from './_sumber/zokoanime.js';

/** Indeks terjemahan cache: { "<mal>": [ep, ...] }. */
const SUB_INDEX =
  'https://raw.githubusercontent.com/xhinn/data-aplikasi/main/sub/index.json';
/** Pola alamat .vtt cache (mal + nomor episode). */
const SUB_CACHE =
  'https://raw.githubusercontent.com/xhinn/data-aplikasi/main/sub/zoko/';

/** Ambil indeks sub cache (cache edge 10 menit); {} bila gagal. */
async function indeksSub() {
  try {
    const cache = typeof caches !== 'undefined' ? caches.default : null;
    const kunci = new Request(SUB_INDEX);
    if (cache) {
      const kena = await cache.match(kunci).catch(() => null);
      if (kena) {
        const data = await kena.json().catch(() => null);
        if (data && typeof data === 'object') return data;
      }
    }
    const res = await fetch(SUB_INDEX, {
      headers: { 'User-Agent': 'Mozilla/5.0' },
      signal: AbortSignal.timeout(10000),
    });
    if (!res.ok) return {};
    const data = await res.json().catch(() => null);
    if (!data || typeof data !== 'object') return {};
    if (cache) {
      const simpan = new Response(JSON.stringify(data), {
        headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=600' },
      });
      await cache.put(kunci, simpan).catch(() => {});
    }
    return data;
  } catch {
    return {};
  }
}

/** Pilih trek subtitle penyedia: label Indonesia dulu, lalu Inggris. */
function pilihTrek(subtitles) {
  const daftar = Array.isArray(subtitles) ? subtitles : [];
  const bersih = (s) => {
    const label = String((s && s.label) || '');
    if (/forced|dubtitle/i.test(label)) return false;
    return typeof (s && s.src) === 'string' && s.src.startsWith('http');
  };
  const indo = daftar.find(
    (s) => bersih(s) && (/indonesian/i.test(String(s.label || '')) || s.lang === 'id'),
  );
  const inggris = daftar.find(
    (s) => bersih(s) && (/^english$/i.test(String(s.label || '').trim()) || (s.lang === 'en' && /english/i.test(String(s.label || '')))),
  );
  return { indo: indo || null, inggris: inggris || null };
}

/** Tulis ulang master: absolutkan URI + sisipkan trek SUBTITLES. */
function tulisUlangMaster(teksMaster, dasarMaster, rendisi) {
  const garis = String(teksMaster || '').split(/\r?\n/);
  const keluar = [];
  let mediaDisisip = false;
  const sisipMedia = () => {
    if (mediaDisisip) return;
    mediaDisisip = true;
    for (const r of rendisi) keluar.push(r);
  };
  for (const g of garis) {
    const baris = g.trim();
    if (!baris) continue;
    if (baris.startsWith('#EXT-X-STREAM-INF')) {
      sisipMedia();
      keluar.push(rendisi.length > 0 && !/SUBTITLES=/.test(baris) ? `${baris},SUBTITLES="subs"` : baris);
      continue;
    }
    if (baris.startsWith('#')) {
      // Absolutkan URI="..." di baris #EXT-X-MEDIA (audio dsb.) bila ada.
      const ubah = baris.replace(/URI="([^"]+)"/g, (_, u) => {
        try {
          return `URI="${new URL(u, dasarMaster).toString()}"`;
        } catch {
          return `URI="${u}"`;
        }
      });
      keluar.push(ubah);
      continue;
    }
    // Baris URI (varian / segmen daftar) -> absolut.
    try {
      keluar.push(new URL(baris, dasarMaster).toString());
    } catch {
      keluar.push(baris);
    }
  }
  // Master tanpa STREAM-INF (bukan master) — sisipkan media di akhir.
  if (!mediaDisisip && rendisi.length > 0) {
    for (const r of rendisi) keluar.push(r);
  }
  return keluar.join('\n') + '\n';
}

/** Bangun playlist media Telegram segar (Cara 1).
 * Segmen diurai lewat /api/tg-seg 40 per panggilan, paralel — satu
 * putar = 1 (putar) + 6 (tg-seg) pemanggilan. Batch 40 karena tg-seg
 * memakai 1 ambil indeks + 40 getFile per pemanggilan; 50 melebihi
 * batas 50 subrequest paket gratis (kuota ikut cache.match/put).
 * Tiap batch dicoba 2x (lihat ambilBatch): tg-seg 502 bila 1 dari
 * 40 getFile gagal, dan tanpa ulang itu menggagalkan seluruh putar.
 * Panggilan tg-seg ke asal sendiri butuh compatibility flag
 * global_fetch_strictly_public (tanpa itu Error 1042). Playlist
 * di-cache tepi 10 menit (TTL.telegram): tautan file dijamin minimal
 * 1 jam, jadi playlist dari cache tidak pernah basi. */
async function bangunTelegram(request, mal, ep) {
  const indeks = await indeksTelegram(mal, ep);
  const daftar = Array.isArray(indeks && indeks.segmen) ? indeks.segmen : [];
  if (daftar.length === 0) {
    return new Response('episode telegram tidak ditemukan', { status: 502 });
  }
  const asal = new URL(request.url).origin;
  // Ambil satu batch tg-seg; gagal (batas waktu, 502, isi tidak
  // lengkap) = lempar supaya bisa dicoba ulang oleh pemanggil.
  async function ambilBatch(dari, sampai) {
    const res = await fetch(
      `${asal}/api/tg-seg?mal=${mal}&ep=${ep}&dari=${dari}&sampai=${sampai}`,
      { signal: AbortSignal.timeout(12000) },
    );
    if (!res.ok) throw new Error('tg-seg ' + res.status);
    const data = await res.json().catch(() => null);
    const potong = Array.isArray(data && data.segmen) ? data.segmen : [];
    if (potong.length !== sampai - dari) throw new Error('tg-seg tidak lengkap');
    return potong;
  }
  // Tiap batch dicoba 2x: satu getFile yang lambat sesaat membuat
  // tg-seg 502 (1 dari 40 gagal = seluruh batch gagal) — itu tidak
  // boleh menggagalkan seluruh playlist. Ulang hanya batch yang
  // gagal, bukan semuanya. Batas 12 dtk/percobaan: getFile di tg-seg
  // batasnya 10 dtk, jadi 2 percobaan paling lama ~24 dtk.
  const kelompok = [];
  for (let dari = 0; dari < daftar.length; dari += 40) {
    const sampai = Math.min(dari + 40, daftar.length);
    kelompok.push((async () => {
      try {
        return await ambilBatch(dari, sampai);
      } catch {
        return await ambilBatch(dari, sampai);
      }
    })());
  }
  let hasilBatch;
  try {
    hasilBatch = await Promise.all(kelompok);
  } catch {
    return new Response('gagal mengurai segmen', { status: 502 });
  }
  const alamat = hasilBatch.flat();
  if (alamat.length !== daftar.length) {
    return new Response('segmen tidak lengkap', { status: 502 });
  }
  let maksDur = 0;
  for (const s of daftar) {
    const d = Number(s.dur) || 0;
    if (d > maksDur) maksDur = d;
  }
  const baris = [
    '#EXTM3U',
    '#EXT-X-VERSION:3',
    `#EXT-X-TARGETDURATION:${Math.max(1, Math.ceil(maksDur))}`,
    '#EXT-X-MEDIA-SEQUENCE:0',
    '#EXT-X-PLAYLIST-TYPE:VOD',
  ];
  // SENGAJA tanpa #EXT-X-MEDIA sub di playlist media ini (2026-12-05):
  // ExoPlayer di HP langsung keluar (crash) saat memutar playlist
  // media yang membawa rendisi SUBTITLES tapi tanpa #EXT-X-STREAM-INF.
  // Sub ID/EN tetap ada di indeks (indeks.subId/subEn) dan akan
  // dipasang lagi sebagai trek sub luar oleh aplikasi, bukan di sini.
  for (let i = 0; i < daftar.length; i++) {
    baris.push(`#EXTINF:${(Number(daftar[i].dur) || 0).toFixed(6)},`);
    baris.push(alamat[i]);
  }
  baris.push('#EXT-X-ENDLIST');
  return new Response(baris.join('\n') + '\n', {
    status: 200,
    headers: {
      'Content-Type': 'application/vnd.apple.mpegurl; charset=utf-8',
      'Access-Control-Allow-Origin': '*',
      'Cache-Control': `public, max-age=${TTL.telegram}`,
    },
  });
}

async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') {
    return new Response('hanya GET', { status: 405 });
  }
  const param = new URL(request.url).searchParams;
  const sumber = (param.get('sumber') || '').trim();
  const mal = Number(param.get('mal') || 0);
  const ep = Number(param.get('ep') || 0);
  if (sumber === 'telegram') {
    if (!mal || !ep) {
      return new Response('parameter tidak lengkap', { status: 400 });
    }
    // media=1 = playlist media (237 segmen). Tanpa itu = master satu
    // varian yang menunjuk ke playlist media. Master adalah struktur
    // HLS baku; ExoPlayer diduga lebih tahan terhadap master daripada
    // playlist media telanjang (yang membuat aplikasi langsung keluar
    // di HP, 2026-12-05). Master murah (teks saja) jadi tidak di-cache.
    if (param.get('media') === '1') {
      return denganCache(request, TTL.telegram, () => bangunTelegram(request, mal, ep));
    }
    const asal = new URL(request.url).origin;
    const mediaUrl = `${asal}/api/putar?sumber=telegram&mal=${mal}&ep=${ep}&media=1`;
    const master = [
      '#EXTM3U',
      '#EXT-X-VERSION:3',
      '#EXT-X-STREAM-INF:BANDWIDTH=5300000,RESOLUTION=1920x1080',
      mediaUrl,
      '',
    ].join('\n');
    return new Response(master, {
      status: 200,
      headers: {
        'Content-Type': 'application/vnd.apple.mpegurl; charset=utf-8',
        'Access-Control-Allow-Origin': '*',
        'Cache-Control': `public, max-age=${TTL.telegram}`,
      },
    });
  }
  if (sumber !== 'zokoanime' || !mal || !ep) {
    return new Response('parameter tidak lengkap', { status: 400 });
  }
  return denganCache(request, TTL.video, async () => {
    try {
      const embed = await ambilEmbed(mal, ep);
      if (!embed) return new Response('embed tidak ditemukan', { status: 502 });
      let teksMaster;
      try {
        teksMaster = await ambilTeks(embed.master, { referer: embed.embed });
      } catch {
        return new Response('master tidak bisa diambil', { status: 502 });
      }
      const { indo, inggris } = pilihTrek(embed.subtitles);
      const rendisi = [];
      // Indonesia: penyedia dulu, bila tidak ada pakai cache pabrik.
      let urlIndo = indo ? indo.src : null;
      if (!urlIndo) {
        const indeks = await indeksSub();
        const daftar = Array.isArray(indeks[String(mal)]) ? indeks[String(mal)] : [];
        if (daftar.includes(ep)) {
          urlIndo = `${SUB_CACHE}${mal}-e${ep}.vtt`;
        }
      }
      if (urlIndo) {
        rendisi.push(
          '#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",LANGUAGE="id",NAME="Indonesia",DEFAULT=YES,AUTOSELECT=YES,URI="' +
            urlIndo + '"',
        );
      }
      if (inggris) {
        rendisi.push(
          '#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",LANGUAGE="en",NAME="English",DEFAULT=NO,AUTOSELECT=YES,URI="' +
            inggris.src + '"',
        );
      }
      const dasarMaster = embed.master.split('?')[0].replace(/[^/]*$/, '');
      const hasil = tulisUlangMaster(teksMaster, dasarMaster, rendisi);
      return new Response(hasil, {
        status: 200,
        headers: {
          'Content-Type': 'application/vnd.apple.mpegurl; charset=utf-8',
          'Access-Control-Allow-Origin': '*',
          'Cache-Control': `public, max-age=${TTL.video}`,
        },
      });
    } catch {
      return new Response('gagal menulis ulang master', { status: 502 });
    }
  });
}

export async function onRequest(context) {
  return tangani(context.request);
}

export default {
  async fetch(request) {
    return tangani(request);
  },
};
