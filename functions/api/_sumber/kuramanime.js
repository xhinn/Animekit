'use strict';

/**
 * Sumber Kuramanime — port JS (zero-dep, Workers) dari KuramanimeSrc.kt.
 *
 * Beranda/cari/detail: uraikan HTML situs dengan regex (tidak ada DOM di
 * Workers) mengikuti pola Kotlin/Jsoup yang sama persis:
 * - kartu: tautan /anime/... yang bukan /episode/; poster div.set-bg +
 *   data-setbg DI DALAM tautan; judul div > h5 DI DALAM tautan.
 * - detail: poster div.anime__details__pic data-setbg, sinopsis
 *   p#synopsisField, episode dari tautan /episode/ langsung lalu
 *   a#episodeLists (data-content berisi HTML daftar).
 * - id judul: "kuramanime:<jalur>" — format SAMA PERSIS dengan Kotlin.
 *
 * Video: resolver KuramaDrive — PINDAHAN dari functions/api/video.js
 * (satu-satunya salinan; video.js kini hanya rute tipis yang memanggil
 * video() dari sini). Alur: halaman episode -> [data-kps] -> JS aset ->
 * window.process.env (MIX_*) -> GET auth dengan header khusus -> hash ->
 * halaman episode + param token & server -> video#player > source.
 * v1 HANYA KuramaDrive (kuramadrive, kuramadrive-v2), seperti sebelumnya.
 *
 * Bentuk jawaban (sama dengan modul _sumber lain):
 * - beranda(baseUrl)/cari(baseUrl, kata): [{id, judul, poster, alamat, info}]
 * - detail(baseUrl, alamatJudul): {judul, sinopsis, episode: [{nomor, judul, alamat}]} atau null
 * - video(baseUrl, alamatEpisode): [{label, server, url}] (bentuk SAMA dengan /api/video lama)
 *   video() juga tetap bisa dipanggil satu argumen video(alamatEpisode) —
 *   itu yang dipakai rute tipis /api/video lama; baseUrl lalu diambil
 *   dari origin alamat episode itu sendiri.
 *
 * ATURAN JUJUR: semua fungsi async dan TIDAK PERNAH throw — gagal di
 * langkah mana pun = [] (daftar) atau null (detail). Tanpa data palsu.
 */

import { ambilTeks, jadikanAbsolut, kualitasDari, bersihkanTeks } from '../_bantu.js';

/**
 * Rapikan baseUrl dari rute (server.json): buang garis miring akhir.
 * Alamat dasar TIDAK ditulis keras di sini — situs pindah alamat cukup
 * diubah di server.json. String kosong bila tidak ada.
 */
function rapikanDasar(baseUrl) {
  return String(baseUrl || '').trim().replace(/\/+$/, '');
}

const SERVER_DIDUKUNG = new Set(['kuramadrive', 'kuramadrive-v2']);

// ------------------------------------------------------------------ Beranda

/** Daftar rilisan terbaru dari halaman depan. */
export async function beranda(baseUrl) {
  try {
    const dasar = rapikanDasar(baseUrl);
    if (!dasar) return [];
    const html = await ambilTeks(dasar, { referer: dasar });
    return ekstrakKartu(html, dasar);
  } catch {
    return [];
  }
}

/** Cari judul berdasarkan kata kunci. */
export async function cari(baseUrl, kata) {
  try {
    const dasar = rapikanDasar(baseUrl);
    if (!dasar) return [];
    const q = String(kata || '').trim();
    if (!q) return [];
    const alamat = `${dasar}/anime?search=${encodeURIComponent(q)}`;
    const html = await ambilTeks(alamat, { referer: dasar });
    return ekstrakKartu(html, dasar);
  } catch {
    return [];
  }
}

/**
 * Kumpulkan kartu judul dari halaman daftar: tautan /anime/... yang bukan
 * episode. Port langsung ekstrakKartu() Kotlin (Jsoup -> regex).
 */
function ekstrakKartu(html, dasar) {
  const hasil = new Map();
  for (const m of String(html).matchAll(/<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)<\/a\s*>/gi)) {
    const href = jadikanAbsolut(m[1], dasar);
    if (!href || !href.includes('/anime/')) continue;
    if (href.includes('/episode/')) continue;
    if (hasil.has(href)) continue;
    const dalam = m[2];

    // Poster: div.set-bg + data-setbg DI DALAM tautan (pola resmi).
    let poster = rapikanUrlGambar(posterDariDalam(dalam), dasar);
    if (!poster) poster = rapikanUrlGambar(gambarDariImg(dalam), dasar);
    if (!poster) poster = rapikanUrlGambar(cariGambarLatar(dalam), dasar);

    // Judul: h5 DI DALAM tautan dulu (div > h5), baru heading terdekat.
    let judulTeks = teksDariTag(dalam, 'h5');
    if (!judulTeks) judulTeks = teksDariTag(dalam, 'h[1-6]');
    if (!judulTeks) judulTeks = atributDariTag(m[0], 'title');
    if (!judulTeks) judulTeks = atributDariTag(dalam, 'alt');
    if (!judulTeks) judulTeks = bersihkanTeks(dalam);
    if (!judulTeks) continue;

    const info = (/Episode\s*\d+/i.exec(dalam) || [])[0] || null;
    const jalur = href.replace(dasar, '').replace(/^\/+|\/+$/g, '');
    hasil.set(href, {
      id: `kuramanime:${jalur}`,
      judul: judulTeks.trim(),
      poster: poster || null,
      alamat: href,
      info,
    });
  }
  return [...hasil.values()];
}

/** data-setbg pertama di dalam kartu (poster div.set-bg). */
function posterDariDalam(dalam) {
  const m = /data-setbg\s*=\s*["']([^"']+)["']/i.exec(dalam);
  return m ? m[1].trim() : '';
}

/** src / data-src <img> pertama di dalam kartu. */
function gambarDariImg(dalam) {
  const img = /<img\b[^>]*>/i.exec(dalam);
  if (!img) return '';
  return atributDariTag(img[0], 'src') || atributDariTag(img[0], 'data-src') || '';
}

/**
 * Cadangan poster (port cariGambarLatar Kotlin): url(...) di style +
 * semua atribut data-* yang nilainya http atau diawali /. data: URI dilewati.
 */
function cariGambarLatar(dalam) {
  for (const m of dalam.matchAll(/url\(\s*['"]?([^'")\s]+)['"]?\s*\)/gi)) {
    if (m[1] && !m[1].startsWith('data:')) return m[1];
  }
  for (const m of dalam.matchAll(/data-[a-zA-Z-]+\s*=\s*["']([^"']+)["']/gi)) {
    const nilai = m[1].trim();
    if (nilai.startsWith('http') || nilai.startsWith('/')) return nilai;
  }
  return '';
}

/** Isi teks tag pertama yang cocok (tag boleh pola, mis. h[1-6]). */
function teksDariTag(html, tag) {
  const m = new RegExp(`<${tag}\\b[^>]*>([\\s\\S]*?)<\\/${tag}>`, 'i').exec(html);
  return m ? bersihkanTeks(m[1]) : '';
}

/** Nilai satu atribut dari sebuah tag pembuka. */
function atributDariTag(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*["']([^"']*)["']`, 'i').exec(tag);
  return m ? bersihkanTeks(m[1]) : '';
}

/** Jadikan alamat relatif absolut terhadap base; tolak data: URI dan yang bukan http(s). */
function rapikanUrlGambar(url, dasar) {
  let bersih = String(url || '').trim();
  if (!bersih || bersih.startsWith('data:')) return null;
  if (bersih.startsWith('//')) bersih = `https:${bersih}`;
  if (bersih.startsWith('/')) bersih = (dasar || '') + bersih;
  if (!bersih.startsWith('http')) return null;
  return bersih;
}

// ------------------------------------------------------------------ Detail

/**
 * Ambil sinopsis + daftar episode satu judul.
 * alamatJudul: STRING alamat halaman judul (dari rute); objek {alamat}
 * lama tetap diterima sebagai cadangan.
 */
export async function detail(baseUrl, alamatJudul) {
  try {
    const dasar = rapikanDasar(baseUrl);
    const alamat = typeof alamatJudul === 'string'
      ? alamatJudul.trim()
      : (alamatJudul && alamatJudul.alamat ? String(alamatJudul.alamat) : '');
    if (!alamat) return null;
    const posterLama = (alamatJudul && typeof alamatJudul === 'object' && alamatJudul.poster) || null;
    const html = await ambilTeks(alamat, { referer: dasar || alamat });

    let poster = rapikanUrlGambar(posterDetailDari(html), dasar);
    if (!poster) poster = rapikanUrlGambar(metaGambarDari(html), dasar);
    if (!poster) poster = posterLama;

    // Sinopsis: p#synopsisField dulu (teks asli berbahasa Indonesia).
    let sinopsis = teksDariId(html, 'synopsisField');
    if (!sinopsis) sinopsis = sinopsisDariTeksTerlihat(html);
    if (!sinopsis) sinopsis = atributDariTag(metaTagDari(html, 'description'), 'content') || null;

    const episode = episodeDariDetail(html, alamat);
    const jalur = alamat.replace(dasar, '').replace(/^\/+|\/+$/g, '');
    return {
      judul: {
        id: `kuramanime:${jalur}`,
        judul: judulDariHalaman(html, alamat),
        poster,
        alamat,
      },
      sinopsis: sinopsis || null,
      episode,
    };
  } catch {
    return null;
  }
}

/** Judul halaman detail: og:title, lalu h1, lalu slug alamat dirapikan. */
function judulDariHalaman(html, alamat) {
  const tagOg = metaTagDari(html, 'og:title');
  const og = tagOg ? atributDariTag(tagOg, 'content') : '';
  if (og) return og;
  const h1 = teksDariTag(html, 'h1');
  if (h1) return h1;
  const slug = String(alamat || '').split('/').filter(Boolean).pop() || '';
  return slug.replace(/[-_]+/g, ' ').trim() || null;
}

/** data-setbg div.anime__details__pic. */
function posterDetailDari(html) {
  const m = /<div\b[^>]*\bclass\s*=\s*["'][^"']*anime__details__pic[^"']*["'][^>]*\bdata-setbg\s*=\s*["']([^"']+)["']/i.exec(html)
    || /<div\b[^>]*\bdata-setbg\s*=\s*["']([^"']+)["'][^>]*\bclass\s*=\s*["'][^"']*anime__details__pic[^"']*["']/i.exec(html);
  return m ? m[1].trim() : '';
}

/** Tag <meta ...> pertama yang cocok dengan name/property yang dicari. */
function metaTagDari(html, nama) {
  const pola = new RegExp(`<meta\\b[^>]*(?:name|property)\\s*=\\s*["'](?:og:image|${nama})["'][^>]*>`, 'i');
  return (pola.exec(html) || [])[0] || '';
}

/** content meta og:image. */
function metaGambarDari(html) {
  const tag = /<meta\b[^>]*\bproperty\s*=\s*["']og:image["'][^>]*>/i.exec(html);
  return tag ? atributDariTag(tag[0], 'content') : '';
}

/** Isi teks elemen dengan id tertentu (mis. p#synopsisField). */
function teksDariId(html, id) {
  const m = new RegExp(`<\\w+\\b[^>]*\\bid\\s*=\\s*["']${id}["'][^>]*>([\\s\\S]*?)<\\/\\w+>`, 'i').exec(html);
  const teks = m ? bersihkanTeks(m[1]) : '';
  return teks || null;
}

/**
 * Daftar episode: tautan /episode/ langsung, lalu data-content
 * a#episodeLists, lalu pola alamat (port episodeDariDetail Kotlin).
 */
function episodeDariDetail(html, alamatJudul) {
  const peta = new Map();
  const tambah = (href, teks) => {
    const absolut = jadikanAbsolut(href, alamatJudul);
    if (!absolut || !absolut.includes('/episode/') || peta.has(absolut)) return;
    const nomor = nomorDariEpisode(absolut, teks);
    peta.set(absolut, {
      nomor,
      judul: (teks || '').trim() || `Episode ${nomor === null ? '?' : nomor}`,
      alamat: absolut,
    });
  };

  for (const m of html.matchAll(/<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)<\/a\s*>/gi)) {
    if (m[1].includes('/episode/')) tambah(m[1], bersihkanTeks(m[2]));
  }

  if (peta.size === 0) {
    // Daftar episode tampil di popup — di HTML mentah ia tersimpan sebagai
    // HTML di dalam atribut data-content a#episodeLists (entity-escaped).
    const isi = isiDataContent(html);
    if (isi) {
      const batas = [...isi.matchAll(/<a\b[^>]*\bclass\s*=\s*["'][^"']*btn-secondary[^"']*["'][^>]*>([\s\S]*?)<\/a\s*>/gi)];
      if (batas.length === 0) {
        // 12 episode atau kurang: semua tautan kecuali batch.
        for (const m of isi.matchAll(/<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)<\/a\s*>/gi)) {
          if (!m[1].includes('/episode/') || m[1].includes('batch')) continue;
          tambah(m[1], bersihkanTeks(m[2]));
        }
      } else {
        // Lebih dari 12 episode: dua batas pertama = awal & akhir.
        const angka = batas.slice(0, 2)
          .map((b) => Number(String(b[1]).replace(/\D/g, '')))
          .filter((n) => Number.isFinite(n) && n > 0);
        if (angka.length === 2) {
          const dasar = alamatJudul.replace(/\/+$/, '');
          for (let n = angka[1]; n >= angka[0]; n--) {
            const alamatEp = `${dasar}/episode/${n}`;
            peta.set(alamatEp, { nomor: n, judul: `Episode ${n}`, alamat: alamatEp });
          }
        }
      }
    }
  }

  if (peta.size === 0) {
    const maks = episodeTerakhirDariHalaman(html, alamatJudul);
    if (maks !== null) {
      const dasar = alamatJudul.replace(/\/+$/, '');
      for (let n = 1; n <= maks; n++) {
        const alamatEp = `${dasar}/episode/${n}`;
        peta.set(alamatEp, { nomor: n, judul: `Episode ${n}`, alamat: alamatEp });
      }
    }
  }

  return [...peta.values()].sort((a, b) => {
    if (a.nomor === null && b.nomor === null) return 0;
    if (a.nomor === null) return 1;
    if (b.nomor === null) return -1;
    return a.nomor - b.nomor;
  });
}

/** Nomor episode dari /episode/N di alamat, cadangan dari angka di teks tautan. */
function nomorDariEpisode(href, teks) {
  const m = /\/episode\/(\d+)/.exec(href);
  if (m) return Number(m[1]);
  const t = /\d+/.exec(teks || '');
  return t ? Number(t[0]) : null;
}

/** Isi atribut data-content a#episodeLists, dengan entity HTML di-decode. */
function isiDataContent(html) {
  const tag = /<a\b[^>]*\bid\s*=\s*["']episodeLists["'][^>]*>/i.exec(html);
  if (!tag) return '';
  const m = /data-content\s*=\s*"([^"]*)"/i.exec(tag[0]) || /data-content\s*=\s*'([^']*)'/i.exec(tag[0]);
  if (!m) return '';
  return m[1]
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#039;|&apos;/g, "'")
    .replace(/&amp;/g, '&');
}

/** Paragraf/blok teks terlihat terpanjang (>60 karakter), lewati yang berbau spam kata kunci. */
function sinopsisDariTeksTerlihat(html) {
  const kandidat = [];
  for (const m of html.matchAll(/<(?:p|div)\b[^>]*>([\s\S]*?)<\/(?:p|div)>/gi)) {
    const teks = bersihkanTeks(m[1]);
    if (teks.length > 60) kandidat.push(teks);
  }
  const bersih = kandidat.filter((t) => !tampakSpam(t));
  if (bersih.length === 0) return null;
  return bersih.reduce((a, b) => (b.length > a.length ? b : a));
}

/** Spam kata kunci: kata download/streaming/nonton/unduh berulang dalam satu teks. */
function tampakSpam(teks) {
  const kecil = String(teks).toLowerCase();
  let hitung = 0;
  for (const kata of ['download', 'streaming', 'nonton', 'unduh']) {
    hitung += (kecil.match(new RegExp(kata, 'g')) || []).length;
  }
  return hitung >= 4;
}

/** Nomor episode terakhir yang bisa dibaca dari halaman. */
function episodeTerakhirDariHalaman(html, alamatJudul) {
  const jalur = alamatJudul.replace(/^https?:\/\/[^/]+/, '').replace(/^\/+|\/+$/g, '');
  if (jalur) {
    const lolos = jalur.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const pola = new RegExp(`${lolos}/episode/(\\d+)`, 'g');
    let maks = null;
    for (const m of html.matchAll(pola)) {
      const n = Number(m[1]);
      if (maks === null || n > maks) maks = n;
    }
    if (maks !== null) return maks;
  }
  let maks = null;
  for (const m of String(html).matchAll(/(?:Ep|Episode)\s*(\d+)/gi)) {
    const n = Number(m[1]);
    if (maks === null || n > maks) maks = n;
  }
  return maks;
}

// ------------------------------------------------------------------- Video
// Resolver KuramaDrive — PINDAHAN dari functions/api/video.js (satu-satunya
// salinan). Logika SAMA PERSIS, hanya ambilTeks/jadikanAbsolut/kualitasDari
// kini dari _bantu.js. v1 HANYA KuramaDrive.

/** String acak [a-z0-9] untuk header X-Request-ID. */
function acak(panjang = 8) {
  const huruf = 'abcdefghijklmnopqrstuvwxyz0123456789';
  let hasil = '';
  for (let i = 0; i < panjang; i++) {
    hasil += huruf[Math.floor(Math.random() * huruf.length)];
  }
  return hasil;
}

/** Ekstrak alamat MP4 langsung dari teks HTML/JS satu halaman. */
function ekstrakMp4(teks) {
  const hasil = new Set();
  for (const m of teks.matchAll(/https?:\/\/[^\s"'<>]+\.mp4(?:\?[^\s"'<>]*)?/g)) {
    hasil.add(m[0]);
  }
  for (const m of teks.matchAll(/"file"\s*:\s*"([^"]+)"/g)) {
    if (m[1].includes('.mp4')) hasil.add(m[1]);
  }
  return [...hasil];
}

/** Nama skrip JS dari atribut [data-kps] di halaman episode. */
function namaSkripDari(html) {
  const m = /data-kps\s*=\s*["']([^"']+)["']/.exec(html);
  return m ? m[1].trim() : null;
}

/**
 * Baca nilai MIX_* dari JS aset: window.process = { env: {...} }.
 * Kembalikan { authPath, tokenId, tokenParam, serverParam } atau null.
 */
function bacaDataSkrip(js) {
  const cocok = /window\.process\s*=\s*\{[\s\S]*?env:\s*\{([\s\S]*?)\}[\s\S]*?\}/.exec(js);
  if (!cocok) return null;
  const nilai = {};
  for (const m of cocok[1].matchAll(/(\w+):\s*['"]([^'"]+)['"]/g)) {
    nilai[m[1]] = m[2];
  }
  const prefix = nilai.MIX_PREFIX_AUTH_ROUTE_PARAM || '';
  const suffix = nilai.MIX_AUTH_ROUTE_PARAM || '';
  const kunci = nilai.MIX_AUTH_KEY || '';
  const token = nilai.MIX_AUTH_TOKEN || '';
  const paramToken = nilai.MIX_PAGE_TOKEN_KEY || '';
  const paramServer = nilai.MIX_STREAM_SERVER_KEY || '';
  if (!suffix || !kunci || !token || !paramToken || !paramServer) return null;
  return {
    authPath: prefix + suffix,
    tokenId: `${kunci}:${token}`,
    tokenParam: paramToken,
    serverParam: paramServer,
  };
}

/** Token CSRF dari meta csrf-token (atribut csrf-token, cadangan content). */
function csrfDari(html) {
  const meta = /<meta\b[^>]*\bname\s*=\s*["']csrf-token["'][^>]*>/i.exec(html);
  if (!meta) return null;
  const langsung = /csrf-token\s*=\s*["']([^"']+)["']/i.exec(meta[0]);
  if (langsung && langsung[1]) return langsung[1];
  const isi = /content\s*=\s*["']([^"']+)["']/i.exec(meta[0]);
  return isi && isi[1] ? isi[1] : null;
}

/** Server pemutar dari select#changeServer — hanya KuramaDrive. */
function serverDari(html) {
  const pilih = /<select\b[^>]*\bid\s*=\s*["']changeServer["'][^>]*>([\s\S]*?)<\/select>/i.exec(html);
  if (!pilih) return [];
  const hasil = [];
  for (const m of pilih[1].matchAll(/<option\b[^>]*\bvalue\s*=\s*["']([^"']+)["'][^>]*>([^<]*)/gi)) {
    const idServer = m[1].trim();
    if (!SERVER_DIDUKUNG.has(idServer)) continue;
    const nama = m[2].split(' (')[0].trim() || idServer;
    hasil.push([idServer, nama]);
  }
  return hasil;
}

/** Minta hash auth: GET $base/<authPath> dengan header khusus situs. */
async function mintaHash(dasar, data, csrf, alamatEpisode) {
  const hash = await ambilTeks(`${dasar}/${data.authPath}`, {
    header: {
      Referer: alamatEpisode,
      'X-Requested-With': 'XMLHttpRequest',
      'X-CSRF-TOKEN': csrf,
      'X-Fuck-ID': data.tokenId,
      'X-Request-ID': acak(8),
      'X-Request-Index': '0',
    },
  });
  const bersih = hash.trim().replace(/^"+|"+$/g, '');
  return bersih || null;
}

/**
 * Baca video#player > source dari halaman pemutar (KuramaDrive).
 * Kembalikan [{ label, server, url }].
 */
function sumberDariPemutar(halaman, alamatPemutar, namaServer) {
  const video = /<video\b[^>]*\bid\s*=\s*["']player["'][^>]*>([\s\S]*?)<\/video>/i.exec(halaman);
  const isi = video ? video[1] : halaman;
  const hasil = [];
  for (const m of isi.matchAll(/<source\b[^>]*>/gi)) {
    const tag = m[0];
    const src = /src\s*=\s*["']([^"']+)["']/i.exec(tag);
    if (!src || !src[1]) continue;
    const url = jadikanAbsolut(src[1], alamatPemutar);
    if (!url) continue;
    const ukuran = (/size\s*=\s*["']([^"']*)["']/i.exec(tag) || [])[1] || '';
    const angka = ukuran || (kualitasDari(url) > 0 ? String(kualitasDari(url)) : '');
    const label = angka ? `${angka}p - ${namaServer}` : namaServer;
    hasil.push({ label, server: namaServer, url });
  }
  return hasil;
}

/**
 * Selesaikan satu halaman episode menjadi daftar aliran KuramaDrive.
 * TIDAK PERNAH throw — gagal di langkah mana pun = daftar kosong.
 * Dipanggil rute sebagai video(baseUrl, alamatEpisode); rute tipis
 * /api/video lama memanggil video(alamatEpisode) satu argumen — bentuk
 * itu tetap didukung, baseUrl lalu diambil dari origin alamat episode.
 */
export async function video(baseUrl, alamatEpisode) {
  if (alamatEpisode === undefined || alamatEpisode === null) {
    alamatEpisode = baseUrl;
    baseUrl = '';
  }
  let episode;
  try {
    episode = new URL(alamatEpisode);
    if (episode.protocol !== 'http:' && episode.protocol !== 'https:') return [];
  } catch {
    return [];
  }
  const dasar = rapikanDasar(baseUrl) || episode.origin;
  const terkumpul = new Map();
  const tambah = (url, server, label) => {
    if (!url || terkumpul.has(url)) return;
    const q = kualitasDari(url);
    terkumpul.set(url, {
      label: label || (q > 0 ? `${q}p` : 'SD'),
      server,
      url,
    });
  };

  try {
    const html = await ambilTeks(alamatEpisode, { referer: dasar });
    // Jalan pintas: MP4 yang sudah tertulis langsung di halaman episode.
    for (const url of ekstrakMp4(html)) tambah(url, 'KuramaDrive');
    if (terkumpul.size === 0) {
      const namaSkrip = namaSkripDari(html);
      const csrf = csrfDari(html);
      const server = serverDari(html);
      if (namaSkrip && csrf && server.length > 0) {
        const js = await ambilTeks(`${dasar}/assets/js/${namaSkrip}.js`, { referer: dasar });
        const data = bacaDataSkrip(js);
        if (data) {
          const hash = await mintaHash(dasar, data, csrf, alamatEpisode);
          if (hash) {
            for (const [idServer, namaServer] of server) {
              try {
                const pemutar = new URL(alamatEpisode);
                pemutar.searchParams.set(data.tokenParam, hash);
                pemutar.searchParams.set(data.serverParam, idServer);
                const halaman = await ambilTeks(pemutar.toString(), {
                  referer: alamatEpisode,
                  header: { 'X-Requested-With': 'XMLHttpRequest' },
                });
                for (const s of sumberDariPemutar(halaman, pemutar.toString(), namaServer)) {
                  tambah(s.url, s.server, s.label);
                }
              } catch {
                // Server ini gagal — lanjut ke server berikutnya.
              }
            }
          }
        }
      }
    }
  } catch {
    // Jatuh ke daftar kosong di bawah.
  }
  return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
}
