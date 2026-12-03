'use strict';

/**
 * Sumber Oploverz — port JS (zero-dep, Cloudflare Workers) dari OploverzSrc.kt.
 *
 * Beranda/cari/detail: kartu div.xrelated > a dan tautan
 * /anime/...-episode-NN-subtitle-indonesia/.
 * Format id judul: "oploverz:<slug>" — SAMA PERSIS dengan kelas Kotlin,
 * supaya penggabungan judul aplikasi jalan.
 *
 * KEADAAN SITUS 2026-12-03 (dari Kotlin, diukur dari VM):
 * - Beranda, /ongoing/, /complete/, /anime-list/ dan halaman judul hidup,
 *   HTTP 200, tanpa Cloudflare. Beranda: 24 kartu (12 ongoing + 12
 *   completed), markup tidak berubah.
 * - /anime-list/: 314 judul via ul.maxullink, TAPI daftarnya basi (judul
 *   musim terbaru tidak ada) dan tanpa poster.
 * - Poster: SEMUA berkas /assets/covers/ yang diuji menjawab 301 ke
 *   beranda — poster di beranda saat ini rusak. Poster tetap diambil
 *   dari atribut src apa adanya; kalau situs memulihkan berkasnya,
 *   poster muncul.
 * - Halaman episode MATI: semua URL episode yang diuji menjawab 301 ke
 *   beranda — termasuk URL asli dari halaman judul. video() mendeteksi
 *   pengalihan ini (panel "Anime On-Going" + "Anime Completed" di badan
 *   beranda) dan mengembalikan [] dengan jujur, bukan menebak.
 * - Pencarian: formulir GET /search/?q= TIDAK menyaring; saran langsung
 *   POST /ajax/search_suggests.php juga 301 dari VM. cari() tetap mencoba
 *   saran dulu (mungkin hidup di HP), lalu menyaring /anime-list/.
 *
 * Yang TIDAK bisa dicerminkan dengan regex (dicatat di tempatnya):
 * - Selektor Jsoup berdasar leluhur (div.xrelated > a, ul.maxullink a,
 *   div.sinops p): regex tidak melihat pohon DOM. Kartu dideteksi dari
 *   tautan satu-segmen (/{slug}/) yang berisi img/.titlelist; daftar cari
 *   diambil dari blok <ul class="maxullink"> pertama; sinopsis dari
 *   <div class="sinops"> pertama. Perhatian Kotlin dipertahankan: hanya
 *   kartu On-Going yang memakai class "rt" — jadi selektornya a[href]
 *   mana pun, BUKAN a.rt.
 * - Tautan episode berbentuk /anime/{slug}-episode-{NN}-.../ : "episode-"
 *   didahului tanda hubung, BUKAN garis miring — "/episode-" tidak pernah
 *   cocok dan semua episode terbuang.
 *
 * VIDEO — best-effort saja (sesuai tugas): media langsung + iframe cermin
 * streaming (diambil halamannya, dicari MP4/HLS di sana) + tag
 * <video>/<source>. Tabel unduh (Google Drive / GOFILE / dsb.) sengaja
 * TIDAK dipakai: itu tautan unduh berkas, bukan aliran yang bisa diputar.
 *
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 */

import {
  ambilTeks,
  jadikanAbsolut,
  kualitasDari,
  bersihkanTeks,
  ekstrakMediaLangsung,
} from '../_bantu.js';
import { selesaikanEmbed } from '../_ekstraktor.js';

// ------------------------------------------------------------------ bantu

/** Slug halaman situs di /anime-list/ yang bukan judul anime. */
const SLUG_NAVIGASI = new Set(['complete', 'faqs', 'movie', 'ongoing']);

/** Nilai atribut dari potongan tag pembuka, '' bila tidak ada. */
function atribut(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*["']([^"']*)["']`, 'i').exec(tag || '');
  return m ? m[1] : '';
}

/** Semua tautan <a>...</a> di HTML. */
function semuaTautan(html) {
  const hasil = [];
  for (const m of String(html).matchAll(/<a\b([^>]*)>([\s\S]*?)<\/a>/gi)) {
    const href = atribut(m[1], 'href');
    if (!href) continue;
    hasil.push({ href, atribut: m[1], isi: m[2] });
  }
  return hasil;
}

/** Poster dari <img> di dalam potongan HTML (src lalu data-src). */
function posterDari(isi, dasar) {
  const img = /<img\b[^>]*>/i.exec(isi || '');
  if (!img) return null;
  const src = atribut(img[0], 'src') || atribut(img[0], 'data-src');
  return src ? jadikanAbsolut(src, dasar) : null;
}

/** Teks di dalam tag pertama yang cocok pola, dibersihkan. */
function teksTag(isi, pola) {
  const m = pola.exec(isi || '');
  return m ? bersihkanTeks(m[1]) : '';
}

/** Isi meta (og:image, description) dari HTML. */
function isiMeta(html, kunci, namaAtribut = 'property') {
  const m = new RegExp(
    `<meta\\b[^>]*\\b${namaAtribut}\\s*=\\s*["']${kunci}["'][^>]*>`,
    'i',
  ).exec(html);
  if (!m) return null;
  return atribut(m[0], 'content') || null;
}

/** Samakan teks untuk cari: huruf kecil, tanda baca jadi spasi. */
function normalisasi(teks) {
  return String(teks || '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim();
}

// ----------------------------------------------------------------- beranda

/**
 * Kartu beranda (/ongoing/ dan /complete/ markup sama): div.xrelated > a
 * berisi <img>, div.eplist ("Episode 01 - 26"), div.starlist (skor),
 * div.titlelist (judul). Regex: tautan satu-segmen /{slug}/ yang berisi
 * img atau .titlelist.
 */
function ekstrakKartu(html, baseUrl) {
  const hasil = new Map();
  const dasar = String(baseUrl).replace(/\/+$/, '');
  for (const a of semuaTautan(html)) {
    const href = jadikanAbsolut(a.href, baseUrl);
    if (!href || !href.startsWith(dasar)) continue;
    const slug = href.slice(dasar.length).replace(/^\/+|\/+$/g, '');
    if (!slug || slug.includes('/') || SLUG_NAVIGASI.has(slug)) continue;
    if (slug.startsWith('anime/')) continue;
    if (hasil.has(href)) continue;
    if (!/<img\b/i.test(a.isi) && !/titlelist/i.test(a.isi)) continue;

    let judul = teksTag(a.isi, /class=["'][^"']*titlelist[^"']*["'][^>]*>([^<]*)/i);
    if (!judul) {
      const img = /<img\b[^>]*>/i.exec(a.isi);
      judul = img ? bersihkanTeks(atribut(img[0], 'alt')) : '';
    }
    if (!judul) judul = bersihkanTeks(atribut(a.atribut, 'title'));
    if (!judul) judul = bersihkanTeks(a.isi);
    if (!judul) continue;

    const rentang = teksTag(a.isi, /class=["'][^"']*eplist[^"']*["'][^>]*>([^<]*)/i);
    const skor = teksTag(a.isi, /class=["'][^"']*starlist[^"']*["'][^>]*>([^<]*)/i);
    const info = [rentang, skor].filter(Boolean).join(' • ') || null;

    hasil.set(href, {
      id: `oploverz:${slug}`,
      judul: judul.trim(),
      poster: posterDari(a.isi, href),
      alamat: href,
      info,
    });
  }
  return [...hasil.values()];
}

export async function beranda(baseUrl) {
  try {
    const html = await ambilTeks(baseUrl);
    return ekstrakKartu(html, baseUrl);
  } catch {
    return [];
  }
}

// ------------------------------------------------------------------- cari

/** Saran langsung situs: POST /ajax/search_suggests.php {kw} -> JSON. */
async function cariLewatSaran(baseUrl, kata) {
  const res = await fetch(`${baseUrl}/ajax/search_suggests.php`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/x-www-form-urlencoded',
      'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36',
      Referer: baseUrl,
      'X-Requested-With': 'XMLHttpRequest',
    },
    body: new URLSearchParams({ kw: kata }).toString(),
    redirect: 'follow',
    signal: AbortSignal.timeout(20000),
  });
  if (!res.ok) return [];
  const json = await res.json();
  if (!json || json.status !== 1 || !Array.isArray(json.data)) return [];
  const hasil = [];
  for (const item of json.data) {
    const slug = String(item.slug || '').trim();
    const judul = String(item.title || '').trim();
    if (!slug || !judul) continue;
    const img = String(item.img || '').trim();
    hasil.push({
      id: `oploverz:${slug}`,
      judul,
      poster: img ? `${baseUrl}/assets/covers/${img}` : null,
      alamat: `${baseUrl}/${slug}/`,
      info: null,
    });
  }
  return hasil;
}

export async function cari(baseUrl, kata) {
  // Jalan 1: saran langsung situs (belum terverifikasi dari VM — 301).
  try {
    const hasil = await cariLewatSaran(baseUrl, kata);
    if (hasil.length > 0) return hasil;
  } catch {
    // Saran mati; lanjut ke cadangan di bawah.
  }
  // Jalan 2 (terverifikasi): saring /anime-list/ di sisi aplikasi.
  // Catatan: daftarnya basi dan tanpa poster.
  try {
    const kunci = normalisasi(kata);
    if (!kunci) return [];
    const html = await ambilTeks(`${baseUrl}/anime-list/`, { referer: baseUrl });
    const daftar = /<ul\b[^>]*class=["'][^"']*maxullink[^"']*["'][^>]*>([\s\S]*?)<\/ul>/i.exec(html);
    const sumber = daftar ? daftar[1] : html;
    const hasil = new Map();
    const dasar = String(baseUrl).replace(/\/+$/, '');
    for (const a of semuaTautan(sumber)) {
      const href = jadikanAbsolut(a.href, baseUrl);
      if (!href || hasil.has(href)) continue;
      const slug = href.slice(dasar.length).replace(/^\/+|\/+$/g, '');
      if (SLUG_NAVIGASI.has(slug)) continue;
      const judul = bersihkanTeks(a.isi);
      if (!judul) continue;
      if (!normalisasi(judul).includes(kunci)) continue;
      hasil.set(href, {
        id: `oploverz:${slug}`,
        judul,
        poster: null,
        alamat: href,
        info: null,
      });
    }
    return [...hasil.values()];
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- detail

export async function detail(baseUrl, alamatJudul) {
  let html;
  try {
    html = await ambilTeks(alamatJudul, { referer: baseUrl });
  } catch {
    return null;
  }
  try {
    const judul = isiMeta(html, 'og:title')
      || teksTag(html, /<h1\b[^>]*>([\s\S]*?)<\/h1>/i)
      || '';

    let poster = null;
    const cover = /<img\b[^>]*class=["'][^"']*cover[^"']*["'][^>]*>/i.exec(html);
    if (cover) poster = jadikanAbsolut(atribut(cover[0], 'src'), alamatJudul);
    if (!poster) poster = isiMeta(html, 'og:image');

    // Sinopsis: paragraf di dalam div.sinops.
    let sinopsis = null;
    const kotakSin = /<div\b[^>]*class=["'][^"']*sinops[^"']*["'][^>]*>([\s\S]*?)<\/div>/i.exec(html);
    if (kotakSin) {
      sinopsis = teksTag(kotakSin[1], /<p\b[^>]*>([\s\S]*?)<\/p>/i) || null;
    }
    if (!sinopsis) sinopsis = isiMeta(html, 'description', 'name');

    // Episode: tautan a.othereps ke /anime/{slug}-episode-{NN}-.../
    // (nomor dua digit; sebagian bersufiks "-bersambung").
    const petaEp = new Map();
    for (const a of semuaTautan(html)) {
      const href = jadikanAbsolut(a.href, alamatJudul);
      if (!href) continue;
      if (!href.includes('-episode-')) continue;
      if (petaEp.has(href)) continue;
      const nomor = Number((/episode-(\d+)/.exec(href) || [])[1]
        || (/\d+/.exec(bersihkanTeks(a.isi)) || [])[0]
        || NaN) || null;
      const teks = bersihkanTeks(a.isi);
      petaEp.set(href, {
        nomor,
        judul: teks || `Episode ${nomor ?? '?'}`,
        alamat: href,
      });
    }
    const episode = [...petaEp.values()].sort((a, b) => {
      if ((a.nomor === null) !== (b.nomor === null)) return a.nomor === null ? 1 : -1;
      return (a.nomor ?? Infinity) - (b.nomor ?? Infinity);
    });

    if (!judul && !sinopsis && episode.length === 0) return null;
    return { judul, poster, sinopsis: sinopsis || null, info: null, episode };
  } catch {
    return null;
  }
}

// ------------------------------------------------------------------ video

/** Beranda memuat panel "Anime On-Going" dan "Anime Completed". */
function terlihatSepertiBeranda(html) {
  return /Anime On-Going/i.test(html) && /Anime Completed/i.test(html);
}

/** Aliran .mp4/.m3u8 dari teks HTML/JS (langsung + pola file/source/src). */
function ekstrakAliran(teks) {
  const hasil = new Set(ekstrakMediaLangsung(teks));
  for (const m of String(teks).matchAll(/["']?(?:file|source|src)["']?\s*[:=]\s*["']([^"']+\.(?:mp4|m3u8)[^"']*)["']/g)) {
    if (m[1].startsWith('http')) hasil.add(m[1]);
  }
  return [...hasil];
}

function namaCermin(src) {
  try {
    return new URL(src).hostname.replace(/^www\./, '') || 'Cermin';
  } catch {
    return 'Cermin';
  }
}

export async function video(baseUrl, alamatEpisode) {
  let html;
  try {
    html = await ambilTeks(alamatEpisode, { referer: baseUrl });
  } catch {
    return [];
  }
  // Halaman episode yang dialihkan ke beranda: jangan menebak dari beranda.
  if (terlihatSepertiBeranda(html)) return [];

  const terkumpul = new Map();
  const tambah = (url, server) => {
    if (!url || terkumpul.has(url)) return;
    const q = kualitasDari(url);
    const label = url.includes('.m3u8')
      ? (q > 0 ? `HLS ${q}p` : 'HLS')
      : (q > 0 ? `${q}p` : 'SD');
    terkumpul.set(url, {
      label,
      server,
      url,
      header: { Referer: alamatEpisode },
    });
  };
  try {
    // Jalan 1: aliran langsung di halaman episode.
    for (const url of ekstrakAliran(html)) tambah(url, 'Oploverz');

    // Jalan 2: iframe cermin streaming -> uraikan embednya (paralel).
    if (terkumpul.size === 0) {
      const daftarCermin = [];
      for (const m of String(html).matchAll(/<iframe\b[^>]*>/gi)) {
        const src = jadikanAbsolut(atribut(m[0], 'src'), alamatEpisode);
        if (!src || /oploverz\.org/i.test(src)) continue;
        if (!daftarCermin.includes(src)) daftarCermin.push(src);
      }
      const hasilUrai = await Promise.all(
        daftarCermin.map(async (src) => ({ src, langsung: await selesaikanEmbed(src, alamatEpisode) })),
      );
      for (const e of hasilUrai) {
        for (const v of e.langsung) tambah(v.url, v.server);
        if (terkumpul.size > 0) break;
      }
    }

    // Jalan 3: tag <video>/<source> di halaman episode.
    if (terkumpul.size === 0) {
      for (const m of String(html).matchAll(/<(?:video|source)\b[^>]*>/gi)) {
        const src = jadikanAbsolut(atribut(m[0], 'src'), alamatEpisode);
        if (src) tambah(src, 'Oploverz');
      }
    }
  } catch {
    // Jatuh ke daftar yang terkumpul (bisa kosong).
  }
  return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
}
