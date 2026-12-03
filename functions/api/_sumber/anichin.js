'use strict';

/**
 * Sumber Anichin — port JS (zero-dep, Cloudflare Workers) dari AnichinSrc.kt.
 *
 * Situs WordPress (anichin.co): kartu judul = tautan /donghua/<slug>/.
 * Beranda + cari (GET /?s=<kata>) memakai pemindaian tautan yang sama.
 * CATATAN: paginasi /donghua/page/N/ RUSAK di situs ini (semua halaman
 * menampilkan 20 kartu yang sama) — modul ini TIDAK memakai paginasi,
 * sama seperti Kotlin yang memakai list-mode untuk daftar lengkap.
 * Daftar lengkap list-mode TIDAK diport di sini (butuh halaman khusus);
 * beranda mengembalikan kartu halaman depan saja.
 *
 * Detail: /donghua/<slug>/ — sinopsis paragraf pertama
 * .bixbox.synp .entry-content; poster meta og:image; episode lengkap
 * di .eplister (alamat -episode-<n>-subtitle-indonesia/, varian -tamat-
 * untuk episode terakhir, nomor boleh ber-nol di depan).
 *
 * Video — HANYA jalan pintas best-effort (sesuai tugas):
 * .m3u8/.mp4 yang tertulis langsung di halaman episode + src iframe
 * dari <select class="mirror"> (nilai option = iframe HTML di-Base64)
 * + iframe #pembed sebagai cadangan. Tiap embed dikembalikan apa adanya
 * sebagai "Embed".
 * Yang TIDAK diport: alur penuh OK.ru (fetch halaman embed ->
 * hlsManifestUrl -> HLS + progresif vkuser.net) dan resolver host lain
 * (Dailymotion, Rumble, morencius, play.d.tube). Tanpa cadangan:
 * yang tidak diekstrak API, tidak bisa diputar di aplikasi.
 *
 * Format id SAMA PERSIS dengan Kotlin: "anichin:<slug>".
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 *
 * BATAS REGEX (tidak bisa dicerminkan dari Jsoup):
 * - Induk kartu .bsx tidak bisa dicari ke atas dengan regex, jadi info
 *   kartu (Ongoing/Completed + "Sub") hanya dibaca dari teks DI DALAM
 *   tautan, bukan dari blok kartu di sekitarnya.
 * - Gambar latar CSS slider (.backdrop background-image) dibaca dari
 *   url(...) di dalam tautan; induk di luar tautan tidak terjangkau.
 */

import {
  ambilTeks,
  bersihkanTeks,
  ekstrakMediaLangsung,
  jadikanAbsolut,
  kualitasDari,
} from '../_bantu.js';
import { selesaikanEmbed } from '../_ekstraktor.js';

const ID = 'anichin';

function rapikanBase(baseUrl) {
  return String(baseUrl || '').replace(/\/+$/, '');
}

/** Ambil nilai atribut dari potongan tag pembuka. */
function attr(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*(?:"([^"]*)"|'([^']*)')`, 'i').exec(tag || '');
  return m ? (m[1] ?? m[2] ?? '') : '';
}

/** Semua tautan <a ...>...</a> di HTML: {attrs, dalam}. */
function* semuaTautan(html) {
  const pola = /<a\b([^>]*)>([\s\S]*?)<\/a\s*>/gi;
  for (const m of html.matchAll(pola)) {
    yield { attrs: m[1], dalam: m[2] };
  }
}

/** Poster dari <img> di dalam kartu, lalu gambar latar CSS. */
function posterDari(dalam, base) {
  const img = /<img\b([^>]*)>/i.exec(dalam);
  if (img) {
    const src = attr(img[1], 'src') || attr(img[1], 'data-src');
    if (src) return jadikanAbsolut(src, base);
  }
  const latar = /background-image[^;]*url\(\s*['"]?([^'")\s]+)['"]?\s*\)/i.exec(dalam);
  if (latar && !latar[1].startsWith('data:')) {
    return jadikanAbsolut(latar[1], base);
  }
  return null;
}

function ekstrakKartu(html, base) {
  const hasil = new Map();
  for (const a of semuaTautan(html)) {
    const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
    if (!href || !href.startsWith(`${base}/donghua/`)) continue;
    const slug = href.slice(`${base}/donghua/`.length).replace(/^\/+|\/+$/g, '');
    if (!slug || slug.includes('/') || slug.includes('?')) continue;
    if (slug === 'list-mode') continue;
    if (hasil.has(href)) continue;

    const img = /<img\b([^>]*)>/i.exec(a.dalam);
    let judulTeks = attr(a.attrs, 'title');
    if (!judulTeks) judulTeks = /<h2[^>]*>([\s\S]*?)<\/h2>/i.exec(a.dalam)?.[1] || '';
    if (!judulTeks && img) judulTeks = attr(img[1], 'alt');
    if (!judulTeks) judulTeks = bersihkanTeks(a.dalam);
    judulTeks = bersihkanTeks(judulTeks);
    if (!judulTeks) continue;

    const teksKartu = bersihkanTeks(a.dalam);
    const status = /(Ongoing|Completed)/.exec(teksKartu)?.[1] || null;
    const sub = teksKartu.includes('Sub') ? 'Sub' : null;
    const info = [status, sub].filter(Boolean).join(' • ') || null;

    hasil.set(href, {
      id: `${ID}:${slug}`,
      judul: judulTeks,
      poster: posterDari(a.dalam, base),
      alamat: href,
      info,
    });
  }
  return [...hasil.values()];
}

export async function beranda(baseUrl) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(base, { referer: baseUrl });
    return ekstrakKartu(html, base);
  } catch {
    return [];
  }
}

export async function cari(baseUrl, kata) {
  try {
    const base = rapikanBase(baseUrl);
    const q = encodeURIComponent(String(kata || '').trim());
    if (!q) return [];
    const html = await ambilTeks(`${base}/?s=${q}`, { referer: baseUrl });
    return ekstrakKartu(html, base);
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- detail

function ogImage(html) {
  const m =
    /<meta[^>]*property=["']og:image["'][^>]*content=["']([^"']+)["']/i.exec(html) ||
    /<meta[^>]*content=["']([^"']+)["'][^>]*property=["']og:image["']/i.exec(html);
  return m ? m[1] : null;
}

function metaDescription(html) {
  const m =
    /<meta[^>]*name=["']description["'][^>]*content=["']([^"']+)["']/i.exec(html) ||
    /<meta[^>]*content=["']([^"']+)["'][^>]*name=["']description["']/i.exec(html);
  return m ? bersihkanTeks(m[1]) : null;
}

/** Paragraf pertama sesudah penanda kelas "synp". */
function sinopsisDari(html) {
  const i = html.search(/class=["'][^"']*\bsynp\b[^"']*["']/i);
  const wilayah = i >= 0 ? html.slice(i, i + 20000) : html;
  const paragraf = [...wilayah.matchAll(/<p[^>]*>([\s\S]*?)<\/p>/gi)]
    .map((m) => bersihkanTeks(m[1]))
    .filter(Boolean);
  if (paragraf.length) return paragraf[0];
  return metaDescription(html);
}

export async function detail(baseUrl, alamatJudul) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(alamatJudul, { referer: baseUrl });
    const judul =
      /<meta[^>]*property=["']og:title["'][^>]*content=["']([^"']+)["']/i.exec(html)?.[1] ||
      /<title[^>]*>([^<]*)<\/title>/i.exec(html)?.[1]?.trim() ||
      null;

    // Sinopsis: paragraf pertama .synp; bila kosong, paragraf terpanjang > 60.
    let sinopsis = sinopsisDari(html);
    if (!sinopsis) {
      const i = html.search(/class=["'][^"']*\bsynp\b[^"']*["']/i);
      const wilayah = i >= 0 ? html.slice(i, i + 20000) : '';
      const panjang = [...wilayah.matchAll(/<p[^>]*>([\s\S]*?)<\/p>/gi)]
        .map((m) => bersihkanTeks(m[1]))
        .filter((t) => t.length > 60)
        .sort((a, b) => b.length - a.length);
      sinopsis = panjang[0] || null;
    }
    // Kotlin membuang awalan judul yang terulang di awal sinopsis; di sini
    // detail hanya menerima alamat (bukan objek judul), jadi awalan itu
    // TIDAK bisa dibuang — dicatat, bukan disembunyikan.

    const status =
      /Status:\s*(Ongoing|Completed)/i.exec(bersihkanTeks(html))?.[0] || null;

    const peta = new Map();
    for (const a of semuaTautan(html)) {
      const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
      if (!href || !href.startsWith(base)) continue;
      if (!/-episode-/.test(href)) continue;
      if (peta.has(href)) continue;
      const nomor =
        Number(/-episode-0*(\d+)/.exec(href)?.[1]) ||
        Number(/\d+/.exec(/<[^>]*class=["'][^"']*epl-num[^"']*["'][^>]*>([^<]*)</i.exec(a.dalam)?.[1] || '')?.[0]) ||
        Number((/\d+/.exec(bersihkanTeks(a.dalam)) || [])[0]) ||
        null;
      const judulEp =
        bersihkanTeks(/<[^>]*class=["'][^"']*epl-title[^"']*["'][^>]*>([\s\S]*?)<\/[^>]+>/i.exec(a.dalam)?.[1] || '') ||
        bersihkanTeks(a.dalam);
      peta.set(href, {
        nomor: nomor || null,
        judul: judulEp || `Episode ${nomor ?? '?'}`,
        alamat: href,
      });
    }
    const episode = [...peta.values()].sort((a, b) => {
      if (a.nomor === null && b.nomor === null) return 0;
      if (a.nomor === null) return 1;
      if (b.nomor === null) return -1;
      return a.nomor - b.nomor;
    });
    return {
      judul,
      poster: ogImage(html),
      sinopsis: sinopsis || null,
      info: status,
      episode,
    };
  } catch {
    return null;
  }
}

// ------------------------------------------------------------------ video

/** Pasangan (nama server -> src iframe) dari select.mirror (Base64). */
function kumpulkanEmbed(html, base) {
  const hasil = [];
  const terlihat = new Set();
  const pilih = /<select\b[^>]*class=["'][^"']*mirror[^"']*["'][^>]*>([\s\S]*?)<\/select>/i.exec(html);
  if (pilih) {
    const polaOpsi = /<option\b[^>]*value=["']([^"']+)["'][^>]*>([\s\S]*?)<\/option>/gi;
    for (const o of pilih[1].matchAll(polaOpsi)) {
      const nama = bersihkanTeks(o[2]) || 'Server';
      let src = null;
      try {
        const bingkai = atob(o[1].trim());
        src = /src\s*=\s*["']([^"']+)["']/i.exec(bingkai)?.[1] || null;
      } catch {
        src = null;
      }
      if (!src || terlihat.has(src)) continue;
      terlihat.add(src);
      hasil.push({ server: nama, src: jadikanAbsolut(src, base) || src });
    }
  }
  if (!hasil.length) {
    // Cadangan Kotlin: iframe pemutar bawaan #pembed.
    const m = /id=["']pembed["'][\s\S]{0,2000}?<iframe\b[^>]*src=["']([^"']+)["']/i.exec(html);
    if (m?.[1]) hasil.push({ server: 'Pemutar', src: jadikanAbsolut(m[1], base) || m[1] });
  }
  return hasil;
}

export async function video(baseUrl, alamatEpisode) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(alamatEpisode, { referer: baseUrl });
    const terkumpul = new Map();
    const tambah = (v) => {
      if (v.url && !terkumpul.has(v.url)) terkumpul.set(v.url, v);
    };
    // Jalan pintas: media langsung yang tertulis di halaman episode.
    // mirrored.to dikecualikan: alamatnya tampak .mp4 tapi HEAD-nya
    // text/html (halaman arahan + captcha), bukan berkas video.
    for (const url of ekstrakMediaLangsung(html)) {
      if (url.includes('mirrored.to')) continue;
      tambah({
        label: url.includes('.m3u8') ? 'HLS' : 'MP4',
        server: 'Anichin',
        url,
      });
    }
    // Embed dari pemilih server — diuraikan paralel menjadi alamat
    // langsung; yang tidak terurai disimpan mentah sebagai jalan terakhir.
    const daftarEmbed = kumpulkanEmbed(html, base);
    const hasilUrai = await Promise.all(
      daftarEmbed.map(async (e) => ({ ...e, langsung: await selesaikanEmbed(e.src, alamatEpisode) })),
    );
    for (const e of hasilUrai) for (const v of e.langsung) tambah(v);
    for (const e of hasilUrai) {
      if (e.langsung.length === 0) tambah({ label: 'Embed', server: e.server, url: e.src });
    }
    return [...terkumpul.values()].sort((a, b) => {
      if ((a.label === 'HLS') !== (b.label === 'HLS')) return a.label === 'HLS' ? -1 : 1;
      const k = kualitasDari(b.url) - kualitasDari(a.url);
      if (k) return k;
      return (a.label === 'Embed') - (b.label === 'Embed');
    });
  } catch {
    return [];
  }
}
